#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Trocar de jogo e andar pelas telas sem travar nem piscar. trocas: sair de um jogo de Wii e abrir outro, muitas vezes e de todos os jeitos, também quando o motor do jogo de antes
fica preso; pisca: um vídeo das abas e das páginas, procurando um instante em que o conteúdo some. Com programas de teste livres, nenhum jogo de verdade. Uso: teste_estavel.py forja.apk saida/"""
import os, re, subprocess, sys, time
_s = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_consoles.py"), encoding="utf8").read()
exec(_s[:_s.index("def anda(nome, arquivo")])
_e = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_emulador.py"), encoding="utf8").read()
exec(_e[_e.index("def le(b, o, v)"):_e.index("def poe(caminho")])
P = os.environ.get("PARTE", "trocas")
PROVAS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "prova-dolphin", "saida")

def escuta(modo="ab", *desde): return subprocess.Popen(["adb", "logcat", *desde], stdout=open(f"{SAIDA}/logcat.txt", modo), stderr=subprocess.DEVNULL)
registro = escuta("wb")
def vira_root():
    """O adb recomeça, e o registro que estava aberto para de ouvir"""
    global registro
    adb("root", ok=False); time.sleep(6); adb("wait-for-device"); registro.kill(); registro = escuta("ab", "-T", "1"); time.sleep(1)
def registro_todo(): return open(f"{SAIDA}/logcat.txt", errors="replace").read()
def certo(o, bom):
    diz(("ok    " if bom else "FALHA ") + o)
    if not bom: falhas.append(o)
def biblioteca(): sh(f"am start -W -n {PAC}/dev.peanuts.app.MainActivity -a android.intent.action.MAIN -c android.intent.category.LAUNCHER", ok=False); time.sleep(3)
def pagina(aba, jogo):
    """Da biblioteca, sem reiniciar o app"""
    for _ in range(4):
        if acha(r"Ajustes \(X\)", False): break   # a página do jogo também tem o nome do console, no alto
        volta()
    toca(aba, False, 3); return toca(jogo, espera=3)

CHAVES = {}
def joga(nome, aba, jogo, proc="dolphin", prazo=45):
    """Abre o jogo e espera o motor dizer que abriu este, e não o de antes. Devolve em quantos segundos"""
    if not pagina(aba, jogo): falhas.append(f"{nome}: sem {jogo}"); return None
    antes = len(registro_todo()); t0 = time.time(); toca("Jogar|Continuar de onde parou", False, 0)
    achou = None
    while time.time() - t0 < prazo:
        novo = registro_todo()[antes:]
        if proc == "dolphin":
            l = re.findall(r"dolphin: abrindo (\w+),", novo)
            if l: achou = l[-1]; break
        elif sh(f"pidof {PAC}:{proc}", ok=False).strip(): achou = proc; break
        time.sleep(.5)
    s = round(time.time() - t0, 1); foto(f"{nome}-abriu")
    if proc == "dolphin" and achou: bom = CHAVES.setdefault(jogo, achou) == achou and list(CHAVES.values()).count(achou) == 1
    else: bom = achou is not None
    certo(f"{nome}: {jogo} abriu em {s} s ({achou})", bom)
    time.sleep(12); v = sh(f"pidof {PAC}:{proc}", ok=False).strip(); certo(f"{nome}: continua aberto depois ({v})", bool(v))
    ult = re.findall(r"dolphin: abrindo (\w+),", registro_todo()[antes:])
    if proc == "dolphin" and ult: certo(f"{nome}: nenhum outro jogo entrou no lugar {ult}", set(ult) == {achou})
    return s
def sai(nome, proc="dolphin", preso=False):
    """Pelo menu do jogo. Conta quanto a biblioteca demora a voltar"""
    volta(); time.sleep(1); p = sh(f"pidof {PAC}:{proc}", ok=False).strip(); t0 = time.time(); toca("Sair do jogo", espera=0)
    if preso: sh(f"kill -STOP {p}", ok=False); diz(f"      {proc} parado de propósito ({p})"); return
    while time.time() - t0 < 40 and p and p in sh(f"pidof {PAC}:{proc}", ok=False).split(): time.sleep(.3)
    s = round(time.time() - t0, 1); certo(f"{nome}: saiu em {s} s", s < 25); time.sleep(2); foto(f"{nome}-saiu")

def com_celular(A, B):
    """Um celular ligado, mandando movimento sem parar, enquanto a pessoa sai de um jogo e abre o outro"""
    import celular_de_mentira as C
    for x in (A, B):
        if not (pagina(*x) and toca("Celular como controle", espera=3) and acha("Celulares")): falhas.append(f"celular: não deu para ligar em {x[1]}"); return
    joga("celular-1", *B); adb("push", "prova.dex", "/data/local/tmp/ponte.dex"); ponte = subprocess.Popen(["adb", "shell", "CLASSPATH=/data/local/tmp/ponte.dex app_process / PonteUdp 47900 47813"], stdout=subprocess.PIPE)
    diz("ponte: " + ponte.stdout.readline().decode().strip()); adb("forward", "tcp:47900", "tcp:47900"); c = C.Celular(); achou = c.acha(); certo("celular: o jogo respondeu", achou)
    if not achou: return
    n = []
    def olha():
        if not n and any("como controle?" in x for x in textos()): n.append(1); toca("Usar|USAR", False, 1)
    certo("celular: aceito", c.pede(90, olha)); time.sleep(5); sai("celular-1")
    for i, x in enumerate((A, B, A)):
        joga(f"celular-{i + 2}", *x); foto(f"celular-{i + 2}-jogo"); sai(f"celular-{i + 2}")

def trocas(so_celular=False):
    A, B, G = ("Wii", "Prova de Wii, Wii"), ("Wii", "Prova Wii Sports, Wii"), ("GameCube", "Prova de GameCube, GameCube")
    for a, n in (("Wii", "Prova de Wii"), ("Wii", "Prova Wii Sports"), ("GameCube", "Prova de GameCube")):
        sh(f"mkdir -p '{D}/{a}/Jogos'"); adb("push", f"{PROVAS}/{n}.dol", f"{D}/{a}/Jogos/", t=300)
    poe(f"{D}/Super Nintendo/Jogos/perspectiva.sfc", baixa("snes", "PPU/Mode7/Perspective/Perspective.sfc"))
    recomeca(); toca("Wii", False, 3); procura(12)
    vira_root()
    if so_celular: return com_celular(A, B)
    # o caminho comum, várias vezes seguidas
    for i, x in enumerate((A, B, A, G, B, A)): joga(f"seguida-{i + 1}", *x); sai(f"seguida-{i + 1}")
    # de um console para outro
    joga("outro-console-1", *A); sai("outro-console-1"); joga("outro-console-2", "SNES", "[Pp]erspectiva, Super Nintendo", "snes"); sai("outro-console-2", "snes"); joga("outro-console-3", *B)
    # sem sair: a pessoa volta ao início e escolhe outro
    sh("input keyevent 3"); time.sleep(4); biblioteca(); joga("sem-sair", *A)
    # no fundo, o Android fecha o jogo de antes para liberar memória
    sh("input keyevent 3"); time.sleep(12); sh(f"kill -9 $(pidof {PAC}:dolphin)", ok=False); time.sleep(3); biblioteca(); joga("fechado-no-fundo", *B)
    # o motor preso com o jogo no fundo, e preso bem na hora de sair
    sh("input keyevent 3"); time.sleep(6); sh(f"kill -STOP $(pidof {PAC}:dolphin)", ok=False); biblioteca(); joga("preso-no-fundo", *A, prazo=60)
    sai("preso-saindo", preso=True); time.sleep(3); biblioteca(); joga("preso-saindo", *B, prazo=60); sai("fim")
    diz("\n".join(l for l in registro_todo().splitlines() if re.search(r"Forja *: dolphin: (motor|ponto)|não acabou sozinho|foi cortado", l))[-6000:])

def grava(nome, *passos):
    """Filma os passos e procura o instante em que o conteúdo some e volta"""
    from PIL import Image, ImageStat
    p = subprocess.Popen(["adb", "shell", "screenrecord --bit-rate 16000000 --time-limit 120 /sdcard/v.mp4"]); time.sleep(3)
    for f in passos: f()
    time.sleep(2); sh("pkill -2 screenrecord", ok=False); p.wait(); time.sleep(3); adb("pull", "/sdcard/v.mp4", f"{SAIDA}/{nome}.mp4")
    d = f"/tmp/q-{nome}"; os.makedirs(d, exist_ok=True)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", f"{SAIDA}/{nome}.mp4", "-vf", "fps=30,scale=270:-1", f"{d}/%05d.png"], check=False)
    fs = sorted(os.listdir(d)); tinta = []
    for f in fs:
        im = Image.open(f"{d}/{f}").convert("L"); w, h = im.size; tinta.append(ImageStat.Stat(im.crop((0, int(h * .12), w, int(h * .95)))).stddev[0])
    some, i = [], 3
    while i < len(tinta) - 3:   # some e volta em menos de 0,6 s
        a, b = max(tinta[max(0, i - 6):i]), max(tinta[i + 1:i + 18])
        if tinta[i] < .55 * min(a, b): some.append(i); i += 18
        else: i += 1
    diz(f"{nome}: {len(fs)} quadros, tinta de {min(tinta):.1f} a {max(tinta):.1f}")
    for k in some[:6]:
        q = [Image.open(f"{d}/{fs[j]}") for j in range(max(0, k - 3), min(len(fs), k + 6))]; w, h = q[0].size; t = Image.new("RGB", (w * len(q), h))
        for j, im in enumerate(q): t.paste(im, (j * w, 0))
        t.save(f"{SAIDA}/pisca-{nome}-{k:05d}.png")
    certo(f"{nome}: o conteúdo não some em nenhum instante {some}", not some)

def pisca():
    for i, s in enumerate(("SCUS_974.81", "SLUS_210.50", "SCES_533.26")): poe(f"{D}/PS2/Jogos/Jogo {i + 1}.iso", iso(s))
    poe(f"{D}/Super Nintendo/Jogos/perspectiva.sfc", baixa("snes", "PPU/Mode7/Perspective/Perspective.sfc")); poe(f"{RAIZ}/Sistema/scph-teste.bin", bios())
    recomeca(); time.sleep(8); textos(); recomeca()
    onde = {}
    for x in ("Todos", "Switch", "Wii U", "PS2", "Wii", "SNES", r"Ajustes \(X\)"):
        q = acha(x, False)
        if q: onde[x] = q[:2]
    diz(f"abas: {onde}")
    def bate(x, espera=1.6): return lambda: (sh(f"input tap {onde[x][0]} {onde[x][1]}"), time.sleep(espera))
    grava("abas", *[bate(x) for v in range(2) for x in ("PS2", "SNES", "Wii", "Todos", "PS2", "Todos") if x in onde])
    recomeca(); toca("PS2", False, 3); q = acha("Jogo 1, PlayStation 2|.*, PlayStation 2")
    n0 = registro_todo().count("página: mudou"); abre = lambda: (sh(f"input tap {q[0]} {q[1]}"), time.sleep(5)); fecha = lambda: (sh("input keyevent 4"), time.sleep(2))
    grava("pagina-ps2", abre, fecha, abre, fecha); n = registro_todo().count("página: mudou") - n0; diz(f"      páginas refeitas: {n}")
    recomeca(); toca("SNES", False, 3); q = acha("[Pp]erspectiva, Super Nintendo"); grava("pagina-snes", abre, fecha, abre, fecha)
    recomeca(); toca(r"Ajustes \(X\)", False, 3); foto("ajustes"); t = []
    for x in ("Aparelho ou cartão SD", "BIOS, chaves e firmware", "Saves", "Controles"):
        r = acha(x)
        if r: t.append(r[:2])
    def linha(r): return lambda: (sh(f"input tap {r[0]} {r[1]}"), time.sleep(3.5), sh("input keyevent 4"), time.sleep(1.5))
    if t: grava("ajustes", *[linha(r) for r in t])
    recomeca(); q = acha("Tutorial"); grava("tutorial", abre, fecha)
    # o tablet deitado, onde a lista e a página dos ajustes ficam lado a lado
    sh("wm size 1600x2560; wm density 320; wm user-rotation lock 1; wm set-fix-to-user-rotation enabled", ok=False); time.sleep(4); recomeca(); foto("tablet"); onde.clear()
    for x in ("Todos", "PS2", "SNES", r"Ajustes \(X\)"):
        r = acha(x, False)
        if r: onde[x] = r[:2]
    grava("tablet-abas", *[bate(x) for x in ("PS2", "SNES", "Todos", "PS2", "Todos") if x in onde])
    bate(r"Ajustes \(X\)", 3)(); foto("tablet-ajustes"); sh("wm size reset; wm density reset; wm user-rotation lock 0", ok=False)
    diz("\n".join(l[l.index("página:"):][:220] for l in registro_todo().splitlines() if "página: mudou" in l)[-5000:])

def visual():
    """As telas principais no tablet deitado e no celular, com uma biblioteca de mentira: só o nome e o código são de jogo, para provar as capas"""
    c = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_consoles.py"), encoding="utf8").read(); i = c.index("def cabeca("); exec(c[i:c.index("\n\n", i)], globals())
    for n, x in (("God of War II", "SCUS_974.81"), ("Shadow of the Colossus", "SCUS_974.72"), ("Okami", "SLUS_211.15"), ("Aeon Flux", "SLUS_212.04"), ("Jak 3", "SCUS_973.30"), ("Ico", "SCUS_971.13"), ("Ratchet", "SCUS_971.99")): poe(f"{D}/PS2/Jogos/{n}.iso", iso(x))
    for p, n, x, w in (("Wii", "Wii Sports", "RSPE01", 1), ("Wii", "Mario Kart Wii", "RMCE01", 1), ("Wii", "Just Dance 2020", "S3BEP1", 1), ("GameCube", "Metroid Prime", "GM8E01", 0), ("GameCube", "Mario Kart Double Dash", "GM4E01", 0)): sh(f"mkdir -p '{D}/{p}/Jogos'"); poe(f"{D}/{p}/Jogos/{n}.iso", cabeca(x, n, w))
    sh(f"mkdir -p '{D}/Nintendo 64/Jogos'")
    for n in ("Super Mario World (USA)", "Chrono Trigger (USA)", "Super Metroid (Japan, USA) (En,Ja)"): poe(f"{D}/Super Nintendo/Jogos/{n}.sfc", baixa("snes", "PPU/Rings/Rings.sfc") + n.encode())
    for n in ("Super Mario 64 (USA)", "Mario Kart 64 (USA)"): poe(f"{D}/Nintendo 64/Jogos/{n}.z64", baixa("n64", "RDP/AlphaCompare/AlphaCompare.N64") + n.encode().ljust(64))
    adb("push", "mentira/novas.keys", RAIZ + "/Sistema/prod.keys"); adb("push", "mentira/fw", RAIZ + "/Sistema/Firmware.23.6.0"); [adb("push", "mentira/jogo/" + x, RAIZ + "/Jogos/") for x in sorted(os.listdir("mentira/jogo"))]
    poe(f"{RAIZ}/Sistema/scph-teste.bin", bios()); recomeca(); time.sleep(40); textos()
    toca("PS2", False, 3); p = acha("God of War II, PlayStation 2")
    if p: sh(f"input tap {p[0]} {p[1]}"); time.sleep(3); toca("Jogar", False, 8)   # para haver o cartão Continuar
    vira_root()
    def tela(a): sh(f"am start -W -n {PAC}/app.forja.tela.{a}", ok=False); time.sleep(3)
    for nome, tam, dens, giro, noite in (("tablet", "1600x2560", 340, 1, "yes"), ("celular", "1080x2340", 450, 0, "yes"), ("celular-dia", "1080x2340", 450, 0, "no"), ("tablet-dia", "1600x2560", 340, 1, "no")):
        sh(f"cmd uimode night {noite}; wm size {tam}; wm density {dens}; wm user-rotation lock {giro}; wm set-fix-to-user-rotation enabled", ok=False); time.sleep(4); recomeca()
        sh(f"wm user-rotation lock {giro}", ok=False); time.sleep(3)   # de novo: o tamanho novo às vezes desfaz o giro
        for x in ("Todos", "PS2", "Wii", "SNES", "Switch"): toca(x, False, 3); foto(f"v-{nome}-aba-{x}")
        if nome.startswith("celular"):   # a barra de baixo fica acima da linha de gestos, na primeira tela também
            recomeca(); q = acha("Montar todos", False); certo(f"{nome}: a barra de baixo não cobre a linha de gestos {q}", bool(q) and q[1] < 2240)
        toca("Wii", False, 3); toca("Wii Sports, Wii", False, 4); foto(f"v-{nome}-jogo-wii"); volta()
        toca("PS2", False, 3); toca("God of War II, PlayStation 2", False, 4); foto(f"v-{nome}-jogo-ps2"); toca("Qualidade", False, 3); foto(f"v-{nome}-qualidade"); volta(); volta()
        toca(r"Ajustes \(X\)", False, 4); foto(f"v-{nome}-ajustes"); volta()
        for t in ("Tutorial", "PaginaSistema", "PaginaSaves", "PaginaControles", "PaginaLugar", "AjustesPs2", "JogosAceitos"): tela(t); foto(f"v-{nome}-{t}"); volta()

try:
    diz("instalar: " + adb("install", "-r", APK, t=600).decode().strip()[-200:])
    sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global animator_duration_scale 1; settings put secure immersive_mode_confirmations confirmed; settings put global hide_error_dialogs 1", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    recomeca(); textos(); recomeca()
    {"trocas": trocas, "trocas-celular": lambda: trocas(True), "pisca": pisca, "visual": visual}[P]()
except Exception as e:
    import traceback
    falhas.append(f"parou: {e!r}"); diz(f"FALHA parou: {e!r}\n{traceback.format_exc()[-900:]}")
    try: foto("parou")
    except Exception: pass
registro.kill(); t = registro_todo()
quedas = [l for l in t.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|UnsatisfiedLinkError|Process: app\.forja|ANR in app\.forja", l)]
open(f"{SAIDA}/quedas.txt", "w").write("\n".join(l for l in t.splitlines() if re.search(r" [EF] (AndroidRuntime|libc|DEBUG)\b|Forja", l))[-300000:])
diz(f"\n{len(falhas)} falha(s): {falhas}\nquedas: {quedas[:20]}")
open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
