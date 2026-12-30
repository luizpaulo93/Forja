#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""O PS3 num emulador de Android: a demonstração que vem no app abre, anda, obedece aos botões, para no menu e volta; um programa protegido é recusado com o motivo.
Nenhum jogo de verdade. Uso: teste_ps3.py forja.apk saida/"""
import io, os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_consoles.py"), encoding="utf8").read().split("\ndef anda(")[0].split("\ndef efeitos_wiiu")[0])
def fps():
    l = re.findall(r"ps3 \S+: (\d+) quadros/s, (\d+x\d+), faltas de som (\d+), quadros (\d+)", open(f"{SAIDA}/logcat.txt", errors="replace").read()); return l[-1] if l else None
def aba(): recomeca(); toca("PS3", False, 4)
def abre(jogo, espera=14): return toca(jogo + ", PS3", espera=4) and toca("Jogar", False, espera)
def cor(foto_, r):
    from PIL import Image, ImageStat
    im = Image.open(foto_).convert("RGB"); w, h = im.size; return [round(v) for v in ImageStat.Stat(im.crop((int(w * r[0]), int(h * r[1]), int(w * r[2]), int(h * r[3])))).mean]
def anda(nome):
    """A imagem muda sozinha: o fogo e a cena se mexem"""
    a = tira(nome + "-1"); time.sleep(4); b = tira(nome + "-2"); d = igual(a, b); diz(f"{nome}: difere {d:.2f}, medida {fps()}")
    if d < .05: falhas.append(f"{nome}: a imagem não anda")
    return b
def no_menu(alvo, espera=2):
    """O painel do jogo, com a tela deitada: rola do lado direito, dentro dele"""
    for _ in range(6):
        p = acha(alvo, False)
        if p and p[1] < 1040: sh(f"input tap {p[0]} {p[1]}"); time.sleep(espera); return True
        sh("input swipe 1800 900 1800 500 300"); time.sleep(1)
    falhas.append(f"menu: não achei '{alvo}'"); diz(f"FALHA menu: não achei '{alvo}'; na tela: {textos()[:40]}"); foto("nao-achei"); return False
import subprocess
registro = subprocess.Popen(["adb", "logcat"], stdout=open(f"{SAIDA}/logcat.txt", "wb"), stderr=subprocess.DEVNULL)
try:
    diz("abis " + sh("getprop ro.product.cpu.abilist").strip()); diz("instalar: " + adb("install", "-r", APK, t=600).decode().strip())
    sh("settings put system accelerometer_rotation 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put secure immersive_mode_confirmations confirmed", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    recomeca(); textos(); recomeca()
    J = RAIZ + "/PS3/Jogos"; demo = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "../ps3/src/main/assets/ps3/demonstracao.elf"), "rb").read()
    aba(); procura(6); confere("ps3-aba", "PS3 é experimental", "Demonstração do Forja")
    toca("Demonstração do Forja, PS3", espera=4); confere("ps3-pagina", "PS3 é experimental", "Jogar", "Qualidade", "Pastas deste jogo")
    toca("Jogar", False, 14)
    if jogo_na_tela("ps3"):
        b = anda("ps3-demo"); m = fps()
        if not m or int(m[3]) < 5: falhas.append(f"ps3: poucos quadros, {m}")
        claro = cor(b, (.3, .2, .7, .9)); diz(f"ps3: cor no meio {claro}")
        if max(claro) < 12: falhas.append(f"ps3: tela escura, {claro}")
        sh("input swipe 330 850 480 850 3500", ok=False); foto("ps3-analogico"); sh("input keyevent --longpress 96", ok=False); time.sleep(1); foto("ps3-martelo")
        volta(); confere("ps3-menu", "Voltar ao jogo", "Sair do jogo", "Qualidade")
        um = fps(); time.sleep(12); dois = fps(); diz(f"ps3 no menu: {um} e {dois}")
        if int(dois[3]) - int(um[3]) > 60: falhas.append("ps3: o programa não parou no menu")
        no_menu("Controle"); foto("ps3-menu-controle"); volta(); no_menu("Geral"); no_menu("Mostrar quadros por segundo"); volta()
        no_menu("Qualidade"); no_menu("Fluido: .*"); foto("ps3-menu-fluido"); fecha_menu(); time.sleep(16); jogo_na_tela("ps3"); anda("ps3-480"); m = fps(); diz(f"ps3 em 480p: {m}")
        if not m or not m[1].endswith("x480"): falhas.append(f"ps3: pediu 480p e ficou em {m}")
        sh("input keyevent 3"); time.sleep(3); sh(f"am start -W -n {PAC}/dev.peanuts.app.MainActivity", ok=False); time.sleep(4); foto("ps3-inicio-de-novo")
    recomeca(); toca("Todos", False, 3); foto("ps3-todos")
    # um programa solto na pasta, um protegido, e um que não é de PS3
    poe(J + "/Meu programa.elf", demo); poe(J + "/protegido.self", b"SCE\0" + (2).to_bytes(4, "big") + (0x1C).to_bytes(2, "big") + b"\0" * 4000); poe(J + "/nota.elf", b"\x7fELF" + b"\1" * 200)
    aba(); procura(8); confere("ps3-lista", "Demonstração do Forja", "Meu [Pp]rograma", "[Pp]rotegido")
    if acha("Nota, PS3", False): falhas.append("ps3: um arquivo que não é de PS3 entrou na lista")
    if abre("[Pp]rotegido", 8): confere("ps3-protegido", "Este programa não abriu", "protegido"); toca("Fechar", False, 4)
    aba()
    if abre("Meu [Pp]rograma"): jogo_na_tela("ps3"); anda("ps3-solto"); volta(); no_menu("Sair do jogo", 5); foto("ps3-saiu")
    aba(); toca(r"Ajustes \(X\)", False, 3); confere("ps3-ajustes", "Ajustes do PS3", "Pasta de jogos", "Imagem", "Som")
    diz(sh(f"ls -R {RAIZ}/PS3 | head -40", ok=False))
except Exception as e:
    falhas.append(f"parou: {e!r}"); diz(f"FALHA parou: {e!r}")
    try: foto("parou")
    except Exception: pass
time.sleep(1); registro.kill(); t = open(f"{SAIDA}/logcat.txt", errors="replace").read()
quedas = [l for l in t.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|UnsatisfiedLinkError|Process: app\.forja|ANR in app\.forja", l)]
open(f"{SAIDA}/quedas.txt", "w").write("\n".join(l for l in t.splitlines() if re.search(r" [EF] (AndroidRuntime|libc|DEBUG)\b|Forja|forja-ps3", l))[-300000:])
diz(f"\n{len(falhas)} falha(s): {falhas}\nquedas: {quedas[:20]}")
open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
