#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""O código QR do controle por IP está mesmo na tela do jogo, lido da foto como a câmera de um celular o leria, e o endereço que ele leva responde: ao ligar a chave no menu e em Ajustes com o
jogo aberto, pelo botão do aviso, depois de sair e voltar, de o jogo cair, com a porta presa por outro programa e com um segundo celular. Uso: teste_qr.py forja.apk saida/"""
import os
_t = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_celular_todos.py"), encoding="utf8").read(); exec(_t.split("\nregistro = ")[0])
import cv2

def le_qr():
    im = cv2.imread(tira("qr"), cv2.IMREAD_GRAYSCALE)
    for k in (1, 2, .5):
        t = cv2.QRCodeDetector().detectAndDecode(cv2.resize(im, None, fx=k, fy=k, interpolation=cv2.INTER_NEAREST))[0]
        if t: return t
    return ""
def tem_qr(o, prazo=25, porta="47813"):
    """O código está na tela, leva ao endereço certo, e a página responde nele"""
    fim = time.time() + prazo; t = ""
    while not t and time.time() < fim: t = le_qr() or (time.sleep(1) or "")
    m = re.match(r"http://10\.0\.2\.\d+:(\d+)/#k=\w+$", t); bom = bool(m) and (m[1] == porta if porta else m[1] != "47813"); pagina = ""
    if m:
        adb("forward", "tcp:47950", "tcp:" + m[1])
        try: pagina = urllib.request.urlopen("http://127.0.0.1:47950/", timeout=10).read().decode()
        except OSError as e: pagina = repr(e)
    if not m: diz(f"      na tela: {textos()[:12]}")
    return certo(f"{o}: o código QR está na tela e a página responde: {t or 'nenhum código'}", bom and "Controle do Forja" in pagina)
def diz_na_tela(o, x): v = " ".join(textos()); return certo(f"{o}: a tela diz \"{x}\"", x in v)
def ligada(aba): return "celular-ip" in sh(f"su 0 sh -c 'cat /data/data/{PAC}/files/mais/{aba.lower().replace(' ', '')}*.json'", ok=False)
def chave_no_menu(o, aba, quer):
    if ligada(aba) != quer: no_menu(o); toca("Controle por IP", False, 2); toca("Pronto|PRONTO", False, 4)
    certo(f"{o}: a chave ficou {'ligada' if quer else 'desligada'}", ligada(aba) == quer)
def abre_de_novo(aba, jogo, proc, espera):
    """Pela lista, sem fechar nada antes, como a pessoa faz"""
    sh(f"am start -W -n {PAC}/dev.peanuts.app.MainActivity", ok=False); time.sleep(6)
    for _ in range(3):
        if acha("Jogar|Continuar de onde parou", False): break
        toca(aba, False, 3)
        if toca(jogo, espera=4): break
    toca("Jogar|Continuar de onde parou", False, espera); return jogo_na_tela(proc)
def ajustes(nome, console):
    """A chave na página Controles, com o jogo aberto atrás"""
    sh("input keyevent 3"); time.sleep(2); sh(f"am start -W -n {PAC}/dev.peanuts.app.MainActivity", ok=False); time.sleep(4); sh(f"su 0 am start -n {PAC}/app.forja.tela.PaginaControles", ok=False); time.sleep(4); toca(console, True, 2); foto(nome + "-ajustes")
def pid(proc): return sh(f"pidof {PAC}:{proc}", ok=False).strip()

def prova(nome, aba, jogo, proc, espera, tudo):
    if not abre_jogo(aba, jogo, proc, espera): return
    time.sleep(5); no_menu(nome + "-liga"); time.sleep(4)   # o celular, sem a chave do navegador
    if tudo: diz_na_tela(nome + ": chave desligada", "Ligar o controle pelo navegador")
    toca("Ligar o controle pelo navegador", False, 1); tem_qr(nome + ": pelo botão do aviso")
    chave_no_menu(nome + "-desliga", aba, False); certo(nome + ": desligada no menu, o código some", not le_qr())
    chave_no_menu(nome + "-menu", aba, True); tem_qr(nome + ": ligada no menu do jogo")
    # a chave muda em Ajustes, com o jogo aberto atrás
    chave_no_menu(nome + "-desliga-2", aba, False); antes = pid(proc); ajustes(nome, aba); abre_de_novo(aba, jogo, proc, 10)
    tem_qr(nome + ": ligada em Ajustes com o jogo aberto"); diz(f"      o jogo é o mesmo: {antes == pid(proc)}")
    for k in range(4 if tudo else 1):   # sai e volta depressa
        sh("input keyevent 3"); time.sleep(.3 + k); sh("input keyevent 187; sleep .4; input keyevent 187" if k % 2 else f"su 0 am start --activity-reorder-to-front -n {PAC}/dev.peanuts.app.MainActivity", ok=False)
        if k % 2 == 0: abre_de_novo(aba, jogo, proc, 1)
        else: time.sleep(3); certo(f"{nome}: voltou pelos recentes", proc in sh("dumpsys activity activities | grep -m1 topResumedActivity", ok=False).lower()) or abre_de_novo(aba, jogo, proc, 2)
        tem_qr(f"{nome}: saiu e voltou, {k + 1}")
    # com um celular no jogo ele cai de repente, e a pessoa abre outra vez
    for a, b in ((47913, 47813), (47914, 47814)): adb("forward", f"tcp:{a}", f"tcp:{b}")
    senha = re.search(r"senha-ip=(\w+)", sh(f"su 0 cat /data/data/{PAC}/files/celulares.properties"))[1]
    p = PaginaWs(False, "1" * 32, senha); time.sleep(.3); p.diz("entra\t0,0,9.8"); certo(nome + ": um navegador entrou", p.entrou())
    sh(f"su 0 kill -9 {pid(proc)}", ok=False); time.sleep(1); abre_de_novo(aba, jogo, proc, espera); tem_qr(nome + ": depois de o jogo cair com um celular ligado")
    p.fecha()
    # de um lugar para dois: os dois entram, e quando um sai o código volta
    def entra_ws(eu):
        fim = time.time() + 40
        while time.time() < fim:
            try:
                q = PaginaWs(False, eu, senha); time.sleep(.3); q.diz("entra\t0,0,9.8")
                if q.entrou(15): return q
                q.fecha()
            except OSError: pass
            time.sleep(1)
    l = {}
    for _ in range(3):   # o segundo abre outro lugar, e o primeiro cai por um instante
        for eu in "12":
            if not l.get(eu) or l[eu].fim: l[eu] = entra_ws(eu * 32)
        time.sleep(4)
        if all(x and not x.fim for x in l.values()): break
    if certo(f"{nome}: dois navegadores entraram", all(x and not x.fim for x in l.values())): l["2"].fecha(); time.sleep(5); tem_qr(nome + ": um de dois saiu")
    for x in l.values(): x and x.fecha()
    sai_do_jogo(proc)
    if not tudo: return
    # outro programa está com a porta de sempre, e não a larga
    for porta in (47813, 47814): subprocess.Popen(["adb", "shell", f"su 0 toybox nc -L -p {porta} cat"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(2); diz("      presas: " + sh("su 0 toybox netstat -ltn | grep 4781", ok=False).strip())
    if abre_jogo(aba, jogo, proc, espera): tem_qr(nome + ": com a porta presa por outro programa", 30, None)
    sh("su 0 pkill -f 'nc -L'", ok=False); time.sleep(1); sh("input keyevent 3"); time.sleep(3); abre_de_novo(aba, jogo, proc, 2); tem_qr(nome + ": com a porta livre de novo")
    # sem rede, o aviso diz isso, e o código volta sozinho com ela
    sh("su 0 sh -c 'svc wifi disable; svc data disable; ip link set eth0 down; ip link set wlan0 down'", ok=False); time.sleep(4); sh("input keyevent 3"); time.sleep(2); abre_de_novo(aba, jogo, proc, 2); foto(nome + "-sem-rede"); diz(f"      sem rede: {textos()[:6]}")
    sh("su 0 sh -c 'ip link set eth0 up; ip link set wlan0 up; svc wifi enable; svc data enable'", ok=False); time.sleep(25); tem_qr(nome + ": a rede voltou", 30)
    sai_do_jogo(proc)

registro = subprocess.Popen(["adb", "logcat"], stdout=open(f"{SAIDA}/logcat.txt", "wb"), stderr=subprocess.DEVNULL)
try:
    diz(adb("install", "-r", APK, t=600).decode()); sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global hide_error_dialogs 1; settings put secure immersive_mode_confirmations confirmed; settings put system accelerometer_rotation 0", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    sh(f"mkdir -p {RAIZ}/Jogos {RAIZ}/Sistema '{D}/Wii/Jogos' '{D}/Wii U/Jogos'"); recomeca(); adb("push", f"{PROVAS}/Quatro jogadores so com botoes.dol", f"{D}/Wii/Jogos/"); adb("push", AQUI + "/prova-wiiu/saida/Quatro jogadores", D + "/Wii U/Jogos/", t=300, ok=False)
    for x in (("wii", "Wii", "Quatro jogadores so com botoes, Wii", "dolphin", 35, True), ("wiiu", "Wii U", "Quatro jogadores, Wii U", "wiiu", 45, False)):
        try: prova(*x)
        except Exception as e: import traceback; diz(traceback.format_exc()); falhas.append(f"{x[0]} parou: {e!r}"); foto("parou"); sai_do_jogo(x[3])
except Exception as e:
    import traceback; diz(traceback.format_exc()); falhas.append(f"parou: {e!r}")
registro.kill(); t = open(f"{SAIDA}/logcat.txt", errors="replace").read()
quedas = [l for l in t.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|UnsatisfiedLinkError|Process: app\.forja|ANR in app\.forja", l)]
open(f"{SAIDA}/quedas.txt", "w").write("\n".join(l for l in t.splitlines() if re.search(r" [EF] (AndroidRuntime|libc|DEBUG)\b|Forja", l))[-300000:])
diz("\n".join([l for l in t.splitlines() if re.search(r"Forja *: (celular|movimento)", l)][-80:])); diz(f"\n{len(falhas)} falha(s): {falhas}\nquedas: {quedas[:20]}"); open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
