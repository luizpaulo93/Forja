#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""O controle por IP com navegadores de verdade: o Chromium, que é o do Android, e o WebKit, que é o do iPhone, abrem a página que vem do jogo aberto no Android virtual, pelo mesmo caminho
da pessoa: o código QR, a página segura, o movimento e o Entrar. O jogo é o mesmo processo do começo ao fim. Uso: teste_navegador.py forja.apk saida/"""
import os
_t = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_celular_todos.py"), encoding="utf8").read(); exec(_t.split("\nregistro = ")[0])
from playwright.sync_api import sync_playwright
ANDOU = {}   # o processo em que cada jogo começou

SENSORES = """(() => { const apple = %s; window.__m = [0, 0, 9.80665, 0, 0, 0];
  const E = function DeviceMotionEvent() {}; if (apple) E.requestPermission = async () => "granted";
  Object.defineProperty(window, "DeviceMotionEvent", { value: E, configurable: true });
  if (location.protocol === "https:") setInterval(() => { const m = window.__m, s = apple ? -1 : 1, e = new Event("devicemotion");
    Object.defineProperties(e, { accelerationIncludingGravity: { value: { x: s * m[0], y: s * m[1], z: s * m[2] } }, rotationRate: { value: { alpha: m[3], beta: m[4], gamma: m[5] } } }); window.dispatchEvent(e); }, 16);
  if (window.WebSocket) { const W = window.WebSocket; window.__ws = []; window.WebSocket = class extends W { constructor(u) { super(u); window.__ws.push(u); this.addEventListener("open", () => window.__abriu = (window.__abriu || 0) + 1); } }; }
})();"""
TOCA = """([tipo, x, y]) => { const c = document.getElementById("tela"), t = [{ identifier: 1, clientX: x, clientY: y, target: c }], e = new Event(tipo, { cancelable: true, bubbles: true });
  Object.defineProperties(e, { changedTouches: { value: t }, touches: { value: tipo === "touchend" ? [] : t }, targetTouches: { value: tipo === "touchend" ? [] : t } }); c.dispatchEvent(e); }"""
ONDE = """n => { let c; for (const q of pecas) for (const u of q.um) if (u.n === n) c = [(u.r[0] + u.r[2]) / 2, (u.r[1] + u.r[3]) / 2]; const a = c[0] + L.x, b = c[1] + L.y; return giro === 90 ? [innerWidth - b, a] : giro === -90 ? [b, innerHeight - a] : [a, b]; }"""

def o_mesmo(nome, proc, o):
    """O jogo é o mesmo processo de quando abriu: não fechou, nem fechou e voltou"""
    v = sh(f"pidof {PAC}:{proc}", ok=False).strip(); return certo(f"{nome}: {o}: o jogo segue aberto ({v or 'fechou'})", bool(v) and v == ANDOU[nome])
def senha_ip(): return re.search(r"senha-ip=(\w+)", sh(f"su 0 cat /data/data/{PAC}/files/celulares.properties", ok=False)).group(1)

class Nav:
    def __init__(s, motor, pw, apple):
        s.apple = apple; s.nome = "iPhone" if apple else "Android"
        s.c = motor.new_context(**pw.devices["iPhone 14" if apple else "Pixel 7"], ignore_https_errors=True); s.c.add_init_script(SENSORES % ("true" if apple else "false")); s.erros = []; s.nova()
    def nova(s): s.p = s.c.new_page(); s.p.on("pageerror", lambda e: s.erros.append(str(e)))
    def foto(s, f):
        global n
        n += 1; s.p.screenshot(path=f"{SAIDA}/{n:02d}-{f}.png")
    def botao(s, t, prazo=15000): s.p.get_by_role("button", name=t, exact=True).tap(timeout=prazo)
    def abre(s, k): s.p.goto(f"http://127.0.0.1:47813/#k={k}", timeout=20000)
    def entra(s, movimento):
        if movimento:
            s.botao("Continuar"); s.p.wait_for_url(re.compile("^https:"), timeout=20000)
            if s.apple: s.botao("Liberar o movimento")
        else:
            try: s.botao("Jogar só com os botões", 6000)
            except Exception: pass
        s.botao("Entrar"); return s.dentro()
    def dentro(s, prazo=25):
        fim = time.time() + prazo
        while time.time() < fim:
            try:
                if s.p.evaluate("dentro"): return True
            except Exception: pass
            time.sleep(.3)
        return False
    def ve(s, x): return s.p.evaluate(x)
    def segura(s, b, f):
        x, y = s.p.evaluate(ONDE, b); s.p.evaluate(TOCA, ["touchstart", x, y]); time.sleep(2.5)
        try: return f()
        finally: s.p.evaluate(TOCA, ["touchend", x, y]); time.sleep(1)

def liga_ip(nome):
    """A chave do console no menu do jogo, como a pessoa faz"""
    no_menu(nome + "-liga"); time.sleep(3); no_menu(nome + "-liga-2"); toca("Controle por IP", False, 2); toca("Pronto|PRONTO", False, 8); foto(nome + "-codigo")
    return certo(f"{nome}: o endereço aparece na tela do jogo", "abra no navegador http://10.0.2.1" in " ".join(textos()))

def joga(nome, proc, navs, ve, quer):
    """quer: o que a tela mostra com o A do jogador 1 e com o do 2"""
    if not liga_ip(nome): return
    for a, b in ((47813, 47813), (47814, 47814)): adb("forward", f"tcp:{a}", f"tcp:{b}")
    k = senha_ip(); um, dois = navs
    um.abre(k); time.sleep(2); o_mesmo(nome, proc, "o navegador abriu a página")
    certo(f"{nome}: {um.nome} entrou", um.entra(True)); um.foto(nome + "-controle"); time.sleep(6); foto(nome + "-ligado")
    diz(f"{nome}: {um.nome}, pedidos curtos: {um.ve('curto')}, WebSocket aberto: {um.ve('window.__abriu || 0')}, atraso na página: {um.ve('atraso')} ms")
    if not um.apple: certo(f"{nome}: a conversa do Android é um WebSocket", um.ve("window.__abriu > 0 && !curto"))
    if not o_mesmo(nome, proc, "o controle entrou"): return False
    for q in range(4):
        v = um.segura("A", lambda: ve(f"{nome}-a-{q}"))
        if quer(v, 1): break
    certo(f"{nome}: o A do navegador chega ao jogo: {v!r}", quer(v, 1))
    if proc == "dolphin":   # os botões mudam com o jogo aberto
        for w in range(4):
            antes = um.ve("desenho"); volta(); time.sleep(1); toca("Ligar o Nunchuk|Tirar o Nunchuk", espera=5)
            if acha("Ligar o Nunchuk|Tirar o Nunchuk", False) and acha("Celular como controle.*", False): volta()
            d = um.ve("desenho"); certo(f"{nome}: o Nunchuk muda o desenho na página, {w + 1}: {antes} e depois {d}", {antes, d} == {0, 1}); o_mesmo(nome, proc, "trocou o Nunchuk")
        um.foto(nome + "-nunchuk")
    dois.abre(k); certo(f"{nome}: o segundo, {dois.nome}, entrou", dois.entra(False)); time.sleep(6); certo(f"{nome}: e os lugares são {um.ve('jogador')} e {dois.ve('jogador')}", um.dentro() and (um.ve("jogador"), dois.ve("jogador")) == (1, 2)); foto(nome + "-dois"); o_mesmo(nome, proc, "o segundo entrou")
    for q in range(4):
        v = dois.segura("A", lambda: ve(f"{nome}-b-{q}"))
        if quer(v, 2): break
    certo(f"{nome}: o A do segundo é do jogador 2: {v!r}", quer(v, 2))
    volta(); time.sleep(4); foto(nome + "-menu-aberto"); volta(); time.sleep(3); certo(f"{nome}: depois do menu os dois seguem no jogo", um.dentro() and dois.dentro()); o_mesmo(nome, proc, "abriu e fechou o menu")
    for w in range(6):   # entra e sai muitas vezes, pelo botão, fechando a página e recarregando
        if w % 3 == 0: um.p.evaluate("sai()"); time.sleep(1); um.botao("Entrar")
        elif w % 3 == 1: um.p.close(); time.sleep(1); um.nova(); um.abre(k); um.entra(True)
        else: um.p.reload(); um.botao("Liberar o movimento") if um.apple else None; um.botao("Entrar")
        certo(f"{nome}: entrou de novo, {w + 1}", um.dentro()); time.sleep(3)
        if not o_mesmo(nome, proc, f"entrou de novo, {w + 1}"): return False
    sh("input keyevent 3"); time.sleep(5); sh("input keyevent 187", ok=False); time.sleep(2); sh("input keyevent 187", ok=False); time.sleep(8); foto(nome + "-voltou"); o_mesmo(nome, proc, "foi ao início e voltou")
    return True

def wii(navs):
    if not abre_jogo("Wii", "Quatro jogadores so com botoes, Wii", "dolphin", 35): return
    time.sleep(10); ANDOU["wii"] = sh(f"pidof {PAC}:dolphin", ok=False).strip(); joga("wii", "dolphin", navs, lambda n: acesos(tira(n)), lambda v, j: str(j) in v)
    sai_do_jogo("dolphin")

def wiiu(navs):
    if not os.path.isdir(AQUI + "/prova-wiiu/saida/Quatro jogadores"): falhas.append("wiiu: a prova não compilou"); return
    if not abre_jogo("Wii U", "Quatro jogadores, Wii U", "wiiu", 45): return
    ANDOU["wiiu"] = sh(f"pidof {PAC}:wiiu", ok=False).strip(); joga("wiiu", "wiiu", navs, cor, lambda v, j: j == 2 or min(v[1]) > 180); sai_do_jogo("wiiu")

registro = subprocess.Popen(["adb", "logcat"], stdout=open(f"{SAIDA}/logcat.txt", "wb"), stderr=subprocess.DEVNULL)
try:
    diz(adb("install", "-r", APK, t=600).decode()); sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global hide_error_dialogs 1; settings put secure immersive_mode_confirmations confirmed; settings put system accelerometer_rotation 0", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    sh(f"mkdir -p {RAIZ}/Jogos {RAIZ}/Sistema '{D}/Wii/Jogos' '{D}/Wii U/Jogos'"); recomeca(); adb("push", f"{PROVAS}/Quatro jogadores so com botoes.dol", f"{D}/Wii/Jogos/"); adb("push", AQUI + "/prova-wiiu/saida/Quatro jogadores", D + "/Wii U/Jogos/", t=300, ok=False)
    with sync_playwright() as pw:
        ch, wk = pw.chromium.launch(), pw.webkit.launch()
        # o celular de LP é Android; na segunda volta o iPhone é o primeiro
        for volta_, (a, b, f) in enumerate(((False, True, wii), (True, False, wii), (False, True, wiiu))):
            navs = [Nav(wk if x else ch, pw, x) for x in (a, b)]
            try: diz(f"--- volta {volta_ + 1}: {navs[0].nome} e {navs[1].nome}"); f(navs)
            except Exception as e: import traceback; diz(traceback.format_exc()); falhas.append(f"{f.__name__} parou: {e!r}"); foto("parou"); sai_do_jogo("dolphin" if f is wii else "wiiu")
            for x in navs: certo(f"{x.nome}: nenhum erro na página: {x.erros[:3]}", not x.erros); x.c.close()
            sh(f"su 0 sh -c 'rm -f /data/data/{PAC}/files/mais/wii*.json /data/data/{PAC}/files/celulares.properties'", ok=False)
except Exception as e:
    import traceback; diz(traceback.format_exc()); falhas.append(f"parou: {e!r}")
registro.kill(); t = open(f"{SAIDA}/logcat.txt", errors="replace").read()
quedas = [l for l in t.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|UnsatisfiedLinkError|Process: app\.forja|ANR in app\.forja|NetworkOnMainThread", l)]
open(f"{SAIDA}/quedas.txt", "w").write("\n".join(l for l in t.splitlines() if re.search(r" [EF] (AndroidRuntime|libc|DEBUG)\b|Forja", l))[-300000:])
diz("\n".join([l for l in t.splitlines() if re.search(r"Forja *: (celular|movimento|controle)", l)][-60:])); diz(f"\n{len(falhas)} falha(s): {falhas}\nquedas: {quedas[:20]}"); open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
if quedas: falhas.append("quedas")
