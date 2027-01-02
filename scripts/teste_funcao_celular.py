#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""O celular como controle num jogo aberto pelo emulador de reserva (o de mentira, de prova-funcao): o app, o navegador, o movimento, dois jogadores, sair e voltar, e uma função antiga, que não o
conhece. Uso: teste_funcao_celular.py forja.apk saida/ , com os ZIPs em ./funcoes"""
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_celular_todos.py"), encoding="utf8").read().split("\nregistro = subprocess.Popen")[0])
JG, PASTA = RAIZ + "/Jogos", RAIZ + "/Adicionar funções"
def prova(): return [x.split("ForjaProva: ")[-1] for x in adb("logcat", "-d", "-s", "ForjaProva", ok=False).decode(errors="replace").splitlines() if "ForjaProva" in x]
def ultimo(c): l = [x for x in prova() if x.startswith(c)]; return l[-1] if l else ""
def ve(nome): return ultimo("apertados")
def no_menu(nome): foto(nome + "-menu"); return toca("Menu do jogo", False, 3)
def zip_(nome, frase):
    sh(f"rm -f '{PASTA}'/*.zip", ok=False); adb("push", "funcoes/" + nome, f"{PASTA}/emulador.zip"); sh(f"touch '{PASTA}/emulador.zip'"); recomeca()
    for _ in range(20):
        if any(frase in x for x in textos()): break
        time.sleep(2)
    else: certo(f"{nome}: o emulador ligou", False)
    toca("OK", False, 3)
def abre(nome):
    recomeca(); time.sleep(8); toca("Switch", False, 6); toca(nome + ".*", espera=6); toca("Emular", False, 10); return jogo_na_tela("funcao")
def sai(): volta(); toca("Sair", False, 6)

registro = subprocess.Popen(["adb", "logcat"], stdout=open(f"{SAIDA}/logcat.txt", "wb"), stderr=subprocess.DEVNULL)
try:
    adb("root", ok=False); time.sleep(4); adb("wait-for-device"); diz(adb("install", "-r", APK, t=600).decode())
    sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global hide_error_dialogs 1; settings put secure immersive_mode_confirmations confirmed; settings put system accelerometer_rotation 0", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False); recomeca()
    sh(f"mkdir -p {JG} {RAIZ}/Sistema '{PASTA}'"); adb("push", "mentira/novas.keys", RAIZ + "/Sistema/prod.keys"); poe(f"{JG}/Jogo de Prova [0100ABCDABC00000][v0].nsp", os.urandom(90000)); poe(f"{JG}/Nintendo Switch Sports [0100D2F00D5C0000][v0].nsp", os.urandom(90001))
    adb("push", "prova.dex", "/data/local/tmp/ponte.dex"); ponte = subprocess.Popen(["adb", "shell", "CLASSPATH=/data/local/tmp/ponte.dex app_process / PonteUdp 47900 47813"], stdout=subprocess.PIPE); ponte.stdout.readline(); adb("forward", "tcp:47900", "tcp:47900")
    zip_("boa.zip", "Emulador de prova ligado")

    # um jogo sem movimento: todos os botões, e o celular deitado
    if abre("Jogo de Prova"):
        certo("sem celular, o jogo abre com zero deles", ultimo("celulares") == "celulares 0 botoes ajuda"); c = liga("prova", C_COMPLETO := 8)
        if c:
            certo(f"o emulador sabe de um, com botões: {ultimo('celulares')}", ultimo("celulares") == "celulares 1 botoes ajuda"); certo(f"e que ele ligou: {ultimo('ligados')}", ultimo("ligados") == "ligados [true]")
            v = aperta(c, "a", ve, b="A ZL cima"); certo(f"A, ZL e seta: {v}", v == "apertados {0=[A, DPAD_UP, L2]}"); certo(f"e soltam: {ve('')}", ve("") == "apertados {0=[]}")
            v = aperta(c, "1", ve, b="1 2 - + C Z ZR clique clique2 B"); certo(f"os outros: {v}", v == "apertados {0=[B, L1, R1, R2, SELECT, START, THUMBL, THUMBR, X, Y]}")
            v = aperta(c, "dir", lambda n: [x for x in prova() if x.startswith("direcional")], x=1, y=-.5, x2=-.5, y2=1); certo(f"os direcionais: {v[-2:]}", any(x == "direcional 0.0 1.0 -0.5" for x in v) and any(x == "direcional 0.1 -0.5 1.0" for x in v)); certo(f"e voltam ao meio: {ultimo('direcional')}", ultimo("direcional").endswith(" 0.0 0.0") or ultimo("direcional").endswith("-0.0"))
            # sai para a tela inicial e volta; depois fecha o jogo e abre de novo: o celular entra sozinho
            sh("input keyevent 3"); time.sleep(3); certo(f"fora do jogo, ele solta: {ultimo('ligados')}", ultimo("ligados") == "ligados [false]"); c.fim = True; sh(f"am start -n {PAC}/dev.peanuts.app.MainActivity", ok=False); time.sleep(4); foto("voltou"); sai() if sh(f"pidof {PAC}:funcao", ok=False).strip() and any("Menu do jogo" in x for x in textos()) else None
            if abre("Jogo de Prova"): c = entra(1, "de novo"); certo(f"na segunda vez o jogo já abre com ele: {ultimo('celulares')}", ultimo("celulares") == "celulares 1 botoes ajuda"); desliga("prova", "funcao", c); certo(f"desligado: {ultimo('celulares')}", ultimo("celulares") == "celulares 0 botoes ajuda")
            por_ip("funcao", "funcao", ve, lambda v: "0=[A]" in str(v)); foto("fim-ip")
        sai()
    # um jogo de movimento: os Joy-Con, com o giro, e dois jogadores
    if abre("Nintendo Switch Sports"):
        c = liga("sports", 3)
        if c:
            certo(f"o emulador sabe que ele se mexe: {ultimo('celulares')}", ultimo("celulares") == "celulares 1 mexe ajuda"); n = len([x for x in prova() if x.startswith("movimento 0")]); time.sleep(5); m = [x for x in prova() if x.startswith("movimento 0")]; certo(f"as medidas chegam sem parar: {n}, {len(m)}; {m[-1:]}", len(m) > n); certo("parado: só a gravidade, para fora da tela", bool(re.search(r"força -?0\.\d -?0\.\d (9|10)\.\d giro 0\.\d", m[-1] if m else "")))
            c.mexe = lambda t: (0, 0, 9.81, 0, 6 * __import__("math").sin(t * 12), 0); time.sleep(5); m = ultimo("movimento 0"); certo(f"o balanço chega com a força dele: {m}", float((m.split("giro ") + ["0"])[1] or 0) > 4.5)
            no_menu("sports-dois"); toca("Celulares", False, 2); toca("Dois, um por jogador", False, 2); sh("input swipe 1200 620 1200 250 400"); time.sleep(1); foto("sports-escolhas"); toca("Controle ligado", False, 2); toca("É outro jogador", False, 2); toca("Pronto|PRONTO", False, 3); c.fim = True
            certo(f"dois, e o controle é outro jogador: {ultimo('celulares')}", ultimo("celulares") == "celulares 2 mexe outro"); c, d = entra(1, "com dois"), entra(2, "com dois"); foto("dois")
            if c and d: v = aperta(d, "dois-b", ve, b="B"); certo(f"o B do segundo é do jogador 2: {v}", "1=[B]" in v); [setattr(x, "fim", True) for x in (c, d)]
        sai()
    certo("o processo acaba com o jogo", not sh(f"pidof {PAC}:funcao", ok=False).strip())
    # uma função de antes do celular: o jogo abre, e o app diz que falta o ZIP novo
    zip_("antiga.zip", "Emulador de prova ligado"); adb("logcat", "-c", ok=False)
    if abre("Nintendo Switch Sports"): certo("a função antiga abre o jogo, sem o celular", any("quadro" in x for x in prova()) and not any(x.startswith("celulares") for x in prova())); foto("antiga"); sai()
    ponte.kill()
except Exception as e:
    import traceback; diz(traceback.format_exc()); falhas.append(f"parou: {e!r}"); foto("parou")
registro.kill(); t = open(f"{SAIDA}/logcat.txt", errors="replace").read()
quedas = [l for l in t.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|UnsatisfiedLinkError|Process: app\.forja|ANR in app\.forja", l)]
diz("\n".join([l for l in t.splitlines() if re.search(r"Forja *: (celular|função)", l)][-60:])); certo("nada fechou sozinho", not quedas); diz(f"\n{len(falhas)} falha(s): {falhas}\nquedas: {quedas[:20]}"); open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
