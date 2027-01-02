#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Quem tem a versão anterior, com jogos, um ajuste e um save, instala a nova por cima: nada se perde e tudo abre. Uso: teste_por_cima.py forja.apk saida/ anterior.apk"""
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_mistura.py"), encoding="utf8").read().split("\ndef de_antes()")[0])
versao = lambda: re.search(r"versionCode=(\d+)[\s\S]*?versionName=(\S+)", sh(f"dumpsys package {PAC}")).groups()
SO = ("/Saves antigos",)
def guardado():
    adb("root", ok=False); time.sleep(4); adb("wait-for-device"); r = {}
    for f in sh(f"cd /data/data/{PAC}; find shared_prefs files -type f \\( -name '*.xml' -o -name '*.json' -o -name '*.properties' -o -name '*.ini' \\) -size -200k", ok=False).splitlines():
        if f.strip(): r[f] = sh(f"cat '/data/data/{PAC}/{f}'", ok=False)
    return r
try:
    diz("instalar a anterior: " + adb("install", "-r", VELHO, t=600).decode().strip()); diz(f"antes: {versao()}")
    sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put secure immersive_mode_confirmations confirmed; settings put global hide_error_dialogs 1; settings put system accelerometer_rotation 0", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    abre(); sh("input keyevent 4"); time.sleep(2); abre(8)
    poe(f"{RAIZ}/Sistema/scph-teste.bin", bios()); poe(J + "/God of War II (USA).iso", iso("SCUS_974.81")); poe(J + "/Carbon.iso", iso("SLUS_214.94"))
    poe(J + "/perspectiva.sfc", baixa("SNES/master/PPU/Mode7/Perspective/Perspective.sfc")); poe(J + "/coordenadas.n64", baixa("N64/master/RDP/TextureCoordinates/TextureCoordinates.N64")); poe(J + "/smash.rvz", rvz(b"GALE01", b"SMASH"))
    poe(f"{D}/PS2/Dados/memcards/SCUS-97481.ps2", b"Sony PS2 Memory Card Format 1.2.0.0" + os.urandom(8 << 20))
    abre(25); abre(15); vai("PS2"); ate("antes-ps2", "God of War II", "Need for Speed"); vai("SNES")
    toca("[Pp]erspectiva, Super Nintendo", espera=4)
    if toca("Imagem", espera=3) and toca("Proporção da tela", espera=2): toca("Preencher a tela", espera=2)
    foto("antes-ajuste"); volta(); volta(); abre(10); vai("SNES"); toca("[Pp]erspectiva, Super Nintendo", espera=4); toca("Jogar", False, 14); foto("antes-jogo"); volta(); toca("Sair do jogo", espera=6)
    vai("PS2"); toca("God of War II.*", espera=4); toca("Jogar", False, 12); foto("antes-jogo-ps2"); abre(12)
    sh(f"am force-stop {PAC}"); antes, pa = conteudos(), guardado(); va = versao(); diz(f"antes: {len(antes)} arquivos em Forja, {len(pa)} de ajustes"); adb("unroot", ok=False); time.sleep(5); adb("wait-for-device"); sh("logcat -c", ok=False)
    r = adb("install", "-r", APK, t=600).decode().strip(); vd = versao(); certo(f"instala por cima: {r.splitlines()[-2:]} {va} vira {vd}", "Success" in r and int(vd[0]) > int(va[0]))
    sh(f"am start -W -n {PAC}/dev.peanuts.app.MainActivity", ok=False); time.sleep(25); foto("depois"); abre(10)
    depois = conteudos(); falta = [x for x in antes if x not in depois]; certo(f"nenhum arquivo de Forja mudou nem sumiu: {len(falta)} de {len(antes)}", not falta)
    for h in falta: diz("      " + str(sh(f"cd {RAIZ}; find . -type f -mmin -6", ok=False).splitlines()[:30])); break
    vai("PS2"); ate("depois-ps2", "God of War II", "Need for Speed"); toca("God of War II.*", espera=5); ate("depois-pagina-ps2", "Jogar"); toca("Jogar", False, 14); foto("depois-jogo-ps2"); diz("processos: " + sh("ps -A -o NAME | grep forja", ok=False).replace("\n", " ")); abre(12)
    vai("SNES"); toca("[Pp]erspectiva, Super Nintendo", espera=4); toca("Jogar", False, 14); foto("depois-jogo"); certo("o jogo de SNES abre", ":retro" in (p := sh("ps -A -o NAME | grep forja", ok=False)) or ":snes" in p or p.count("forja") > 1); volta(); toca("Sair do jogo", espera=6)
    vai("N64"); ate("depois-n64", "coordenadas"); vai("GameCube"); ate("depois-gc", "SMASH|Smash")
    pd = guardado()
    for f in sorted(pa):
        if f not in pd: certo(f"o ajuste guardado em {f} continua", False); continue
        a, b = set(pa[f].splitlines()), set(pd[f].splitlines())
        if a != b: diz(f"mudou {f}: saiu {sorted(a - b)[:12]} entrou {sorted(b - a)[:12]}"[:1500])
    l = adb("logcat", "-d", t=60).decode(errors="replace"); open(f"{SAIDA}/logcat.txt", "w").write(l)
    q = [x for x in l.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|ANR in app.forja", x)]; diz(f"quedas: {q[:8]}"); i = [m for m in re.findall(r"FATAL EXCEPTION: .*\n.*Process: (app\.forja\S*),", l)]; certo(f"nenhuma tela do app fechou: {i}", not i)
except Exception as e: falhas.append(f"parou: {e!r}"); foto("parou")
diz(f"{len(falhas)} falha(s): {falhas}"); open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
