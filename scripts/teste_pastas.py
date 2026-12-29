#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Um jogo posto na pasta com o Forja já aberto aparece sozinho, no PS2, no Super Nintendo, no Wii U e no Switch, e o que saiu da pasta sai da lista. Uma cópia
pela metade espera, com um jogo na tela nada é lido, e parado o app não relê à toa. Só arquivos de mentira. Uso: teste_pastas.py forja.apk saida/"""
import os, subprocess, sys, urllib.request
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_emulador.py"), encoding="utf8").read().split("\ndef dados()")[0])
P2, SN, WU, SW = f"{RAIZ}/PS2/Jogos", f"{RAIZ}/Super Nintendo/Jogos", f"{RAIZ}/Wii U/Jogos", f"{RAIZ}/Switch/Jogos"
ABRE = f"am start -W -n {PAC}/dev.peanuts.app.MainActivity"
def sai(): sh("input keyevent 3"); time.sleep(2)
def entra(): sh(ABRE, ok=False); time.sleep(3)
def mudou(): return adb("logcat", "-d", "-s", "Forja", ok=False).decode(errors="replace").count("a pasta de jogos mudou")
def espera(nome, tem=(), falta=(), ate=30):
    """Até o que se espera estar na tela, sem tocar em nada"""
    t0 = time.time()
    while True:
        t = textos(); la = lambda x: any(re.search(x, y, re.S) for y in t)
        if all(map(la, tem)) and not any(map(la, falta)): foto(nome); diz(f"ok    {nome}: em {time.time() - t0:.0f} s"); return True
        if time.time() - t0 > ate: foto(nome); falhas.append(f"{nome}: faltou {[x for x in tem if not la(x)]}, sobrou {[x for x in falta if la(x)]}"); diz(f"FALHA {falhas[-1]}; na tela: {t[:60]}"); return False
        time.sleep(2)


try:
    diz("instalar: " + adb("install", "-r", APK, t=600).decode().strip())
    sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put secure immersive_mode_confirmations confirmed; settings put global hide_error_dialogs 1; settings put system accelerometer_rotation 0", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    sh(ABRE, ok=False); time.sleep(12); textos()
    poe(f"{RAIZ}/Sistema/scph-teste.bin", bios()); poe(f"{P2}/Jogo de teste.iso", iso("SCUS_974.81"))
    sh(f"am force-stop {PAC}"); entra(); time.sleep(8); textos(); toca("PS2", False, 3); espera("ps2-um", ["^1 jogo$", "God of War II"])
    # o caso do LP: copia pelo gerenciador de arquivos, com data antiga, e volta
    sai(); poe(f"{P2}/Need for Speed - Carbon (USA) [Black Box Company].iso", iso("SLUS_214.94")); sh(f"touch -d 2014-07-25T08:39:00 '{P2}/'Need*"); entra()
    espera("ps2-copiado", ["^2 jogos$", "Need for Speed", "God of War II"])
    # com o app na tela: um sai, e a lista acompanha
    sh(f"rm '{P2}/Jogo de teste.iso'"); espera("ps2-tirado", ["^1 jogo$", "Need for Speed"], ["God of War II"])
    toca("Todos", False, 4); espera("todos", ["Need for Speed", "Procurar jogos novos na pasta"], ["God of War II"]); toca("PS2", False, 3)
    # uma cópia lenta: só entra quando termina
    d = iso("SLUS_212.05"); poe("/sdcard/Download/parte", d)
    sai(); c = subprocess.Popen(["adb", "shell", f"cat /sdcard/Download/parte > '{P2}/Lento.iso'; for i in $(seq 25); do head -c 1000000 /dev/zero >> '{P2}/Lento.iso'; sleep 1; done"]); time.sleep(2); entra()
    time.sleep(6); t = textos(); andando = c.poll() is None; diz(f"copiando: {andando}, na tela: {[x for x in t if 'jogo' in x][:4]}")
    if not andando or "2 jogos" in t: falhas.append("copia-lenta: entrou na lista antes de terminar")
    c.wait(60); espera("ps2-copia-terminada", ["^2 jogos$"])
    # parado, não lê de novo
    n = mudou(); time.sleep(40)
    if mudou() != n: falhas.append("parado: leu as pastas sem nada ter mudado")
    diz(f"leituras até aqui: {n}, parado por 40 s: {mudou()}")
    # os outros consoles
    for v in range(8):
        try: rom = urllib.request.urlopen("https://raw.githubusercontent.com/PeterLemon/SNES/master/PPU/Mode7/Perspective/Perspective.sfc", timeout=60).read(); break
        except OSError as e: diz(f"baixar: {e!r}"); time.sleep(5 * (v + 1))
    toca("SNES", False, 3); sai(); poe(f"{SN}/perspectiva.sfc", rom); entra(); espera("snes-copiado", ["[Pp]erspectiva"])
    toca("Wii U", False, 3); sai()
    sh(f"mkdir -p '{WU}/Prova/code' '{WU}/Prova/content' '{WU}/Prova/meta'"); poe(f"{WU}/Prova/code/app.rpx", b"nada" * 200)
    poe(f"{WU}/Prova/meta/meta.xml", b'<?xml version="1.0"?><menu><title_id type="hexBinary" length="8">00050000F0F0F0F0</title_id><longname_en type="string" length="512">Prova de pasta</longname_en><region type="hexBinary" length="4">00000002</region></menu>')
    entra(); espera("wiiu-copiado", ["Prova de pasta"])
    if os.path.isdir("mentira/jogo"):
        toca("Switch", False, 3); foto("switch-antes"); sai()
        for x in sorted(os.listdir("mentira/jogo")): adb("push", "mentira/jogo/" + x, SW + "/")
        diz(sh(f"ls -l '{SW}'")); entra(); espera("switch-copiado", ["010015100B514000|Wonder|jogo"], ate=40)
        n = mudou(); time.sleep(30); diz(f"Switch, parado por 30 s: {n} e {mudou()}")
        if mudou() != n: falhas.append("switch parado: leu as pastas sem nada ter mudado")
    # com um jogo na tela nada é lido; ao voltar, sim
    toca("SNES", False, 3)
    if toca("[Pp]erspectiva, Super Nintendo", espera=4) and toca("Jogar", False, 12):
        n = mudou(); poe(f"{SN}/Outra.sfc", rom[:-1] + b"\x01"); time.sleep(20)
        diz(f"com o jogo na tela ({vivo(PAC + ':snes') or 'morto'}): {n} e {mudou()}")
        if mudou() != n: falhas.append("leu as pastas com um jogo na tela")
        volta(); toca("Sair do jogo", espera=5); volta(); espera("snes-depois-do-jogo", ["[Oo]utra", "[Pp]erspectiva"])
except Exception as e:
    falhas.append(f"parou: {e!r}"); diz(f"FALHA parou: {e!r}")
    try: foto("parou")
    except Exception: pass
t = adb("logcat", "-d", ok=False).decode(errors="replace"); open(f"{SAIDA}/logcat.txt", "w").write(t)
quedas = [l for l in t.splitlines() if re.search(r"Process: app\.forja", l)]
for l in quedas: falhas.append(l[-60:])
diz(f"\n{len(falhas)} falha(s): {falhas}\nquedas: {quedas[:20]}")
open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
