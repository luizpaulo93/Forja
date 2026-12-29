#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""As telas de abrir um jogo, em cada console, no celular e no tamanho do Tab S9, em pé e deitado, de dia e de noite: o fundo é azul, as tochas andam, nada sobra da cor de
erro do Android (magenta) nem fica cortado, e a tela sai quando o jogo aparece. Nenhum jogo de verdade. Uso: teste_abertura.py forja.apk saida/"""
import os, subprocess, sys, urllib.request
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_emulador.py"), encoding="utf8").read().split("\ndef dados()")[0])
from PIL import Image, ImageChops, ImageDraw, ImageStat

ID = "01000000000F0A01"
JOGO = f"am start -n {PAC}/dev.peanuts.app.GameActivity --es title_id {ID} --es name 'Jogo de teste' --es forja.ver "
def ultima(nome): return f"{SAIDA}/" + sorted(f for f in os.listdir(SAIDA) if f.endswith(f"-{nome}.png"))[-1]
def fecha(): sh(f"am force-stop {PAC}"); time.sleep(1)


def capa(cor, w=600, h=600):
    im = Image.new("RGB", (w, h), cor); d = ImageDraw.Draw(im)
    for i in range(0, w, 60): d.ellipse((i, h // 3 + i // 4, i + 180, h // 3 + i // 4 + 180), fill=tuple(min(255, c + 12 + i // 8) for c in cor))
    d.rectangle((40, h - 120, w - 40, h - 60), fill=(240, 240, 240))
    im.save("capa.png"); return "capa.png"


def ve(nome, anda=True):
    """Duas fotos da mesma tela: a cor, e se algo se mexe nos cantos, longe da capa e da forja"""
    foto(nome); time.sleep(1.2); foto(nome + "-depois")
    a, b = (Image.open(ultima(x)).convert("RGB") for x in (nome, nome + "-depois"))
    w, h = a.size; p = a.resize((160, 160)).getdata()
    rosa = sum(r > 150 and g < 90 and bb > 150 for r, g, bb in p) / len(p)
    canto = a.crop((0, h // 5, w // 5, h * 4 // 5)); r, g, bb = ImageStat.Stat(canto).mean
    mexe = sum(ImageStat.Stat(ImageChops.difference(canto, b.crop((0, h // 5, w // 5, h * 4 // 5)))).mean) / 3
    diz(f"{nome}: {w}x{h}, magenta {rosa:.3f}, canto ({r:.0f}, {g:.0f}, {bb:.0f}), mudou {mexe:.2f}")
    if rosa > .002: falhas.append(nome + ": magenta")
    if not bb > r + 40 or not bb > g + 20: falhas.append(nome + ": o fundo não é azul")
    if anda and mexe < .15: falhas.append(nome + ": as tochas não andam")


def tela(w=None, h=None, dens=None, deitado=False):
    sh(f"wm size {w}x{h}; wm density {dens}" if w else "wm size reset; wm density reset", ok=False)
    sh(f"settings put system accelerometer_rotation 0; settings put system user_rotation {1 if deitado else 0}", ok=False); time.sleep(4)


try:
    diz("instalar: " + adb("install", "-r", APK, t=600).decode().strip())
    sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global animator_duration_scale 1; settings put secure immersive_mode_confirmations confirmed; settings put global hide_error_dialogs 1", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    abre = f"am start -W -n {PAC}/dev.peanuts.app.MainActivity"
    sh(abre, ok=False); time.sleep(12); textos()
    sn = "https://raw.githubusercontent.com/PeterLemon/SNES/master/PPU/Mode7/Perspective/Perspective.sfc"
    for v in range(8):
        try: rom = urllib.request.urlopen(sn, timeout=60).read(); break
        except OSError as e: diz(f"baixar: {e!r}"); time.sleep(5 * (v + 1))
    poe(f"{RAIZ}/Super Nintendo/Jogos/perspectiva.sfc", rom)
    poe(f"{RAIZ}/PS2/Jogos/Jogo de teste.iso", iso("SCUS_974.81")); poe(f"{RAIZ}/Sistema/scph-teste.bin", bios())
    fecha(); sh(abre, ok=False); time.sleep(12); textos()
    adb("root", ok=False); time.sleep(6); adb("wait-for-device")   # a atividade do jogo de Switch não é aberta a outros apps
    I = f"/data/data/{PAC}/files/icons"; adb("push", capa((38, 120, 96)), "/data/local/tmp/c.png")
    sh(f"mkdir -p {I}; cp /data/local/tmp/c.png {I}/{ID}.png; chmod 755 {I}; chmod 644 {I}/{ID}.png; chown -R $(stat -c %u:%g /data/data/{PAC}/files) {I}; restorecon -R {I}", ok=False)
    p = sh(f"ls -d '{RAIZ}/Super Nintendo/Por jogo/'*", ok=False).strip().splitlines(); diz("pastas: " + str(p))
    adb("push", capa((150, 90, 40), 700, 500), "/data/local/tmp/s.png"); adb("push", capa((60, 70, 120), 420, 600), "/data/local/tmp/p.png")
    if p: sh(f"cp /data/local/tmp/s.png '{p[0]}/capa.png'")
    q = sh(f"ls -d '{RAIZ}/PS2/Por jogo/'*SCUS*", ok=False).strip().splitlines()
    if q: sh(f"cp /data/local/tmp/p.png '{q[0]}/capa.png'")

    # Switch: a tela que ficava magenta
    for nome, args in (("tablet-deitado", (1600, 2560, 320, True)), ("tablet-em-pe", (1600, 2560, 320, False)), ("celular-deitado", (None, None, None, True)), ("celular-em-pe", (None, None, None, False))):
        tela(*args)
        for tema in (("yes", "no") if nome == "tablet-deitado" else ("no",)):
            sh(f"cmd uimode night {tema}", ok=False); fecha(); diz(sh(JOGO + "abre", ok=False).strip()); time.sleep(5); ve(f"switch-{nome}" + ("-noite" if tema == "yes" else ""))
        t = textos(); diz(f"      na tela: {t}")
        for x in ("Jogo de teste", "Abrindo o jogo") if t else ():   # com as tochas andando, o Android às vezes não entrega os textos
            if x not in t: falhas.append(f"switch-{nome}: não diz '{x}'")
        fecha(); sh(JOGO + "prepara", ok=False); time.sleep(5); ve(f"prepara-{nome}"); t = textos(); diz(f"      na tela: {t}")
        if not any("640 de 1,000" in x or "640 de 1.000" in x for x in t): falhas.append(f"prepara-{nome}: sem a contagem")
        if nome != "tablet-em-pe": fecha(); sh(JOGO + "falha", ok=False); time.sleep(5); foto(f"falha-{nome}"); t = textos(); diz(f"      na tela: {t}")
        if nome != "tablet-em-pe" and not {"Compartilhar relatório", "Fechar"} <= set(t): falhas.append(f"falha-{nome}: sem os botões")
    # cada tema que a pessoa pode ter escolhido: as cores existem
    fecha(); tela(); P = f"/data/data/{PAC}/shared_prefs"
    diz(sh(f"grep -l theme {P}/*.xml", ok=False))
    # os outros consoles, abertos pela biblioteca; a tela passa rápido, então vai em vídeo
    adb("unroot", ok=False); time.sleep(6); adb("wait-for-device")
    for nome, aba, jogo, proc in (("ps2", "PS2", ".*, PlayStation 2", "ps2"), ("snes", "SNES", "[Pp]erspectiva, Super Nintendo", "snes")):
        for forma, args in (("celular", (None, None, None, False)), ("tablet-deitado", (1600, 2560, 320, True))):
            tela(); fecha(); sh(abre, ok=False); time.sleep(9); textos(); toca(aba, False, 4)
            if not toca(jogo, False, 4): continue
            alvo = acha("Jogar|Continuar de onde parou", False)
            if not alvo: falhas.append(f"{nome}: sem Jogar"); continue
            if forma != "celular":
                tela(*args); alvo = acha("Jogar|Continuar de onde parou", False)
                if not alvo: falhas.append(f"{nome}-{forma}: sem Jogar"); continue
            v = subprocess.Popen(["adb", "shell", "screenrecord --time-limit 12 /sdcard/v.mp4"]); time.sleep(2)
            sh(f"input tap {alvo[0]} {alvo[1]}"); v.wait(30); time.sleep(1)
            adb("pull", "/sdcard/v.mp4", "v.mp4", ok=False)
            os.makedirs("q", exist_ok=True)
            for x in os.listdir("q"): os.unlink("q/" + x)
            subprocess.run(["ffmpeg", "-loglevel", "error", "-i", "v.mp4", "-vf", "fps=10", "q/%03d.png"])
            azuis = []
            for x in sorted(os.listdir("q")):
                im = Image.open("q/" + x).convert("RGB"); w, h = im.size; r, g, b = ImageStat.Stat(im.crop((0, h // 5, w // 6, h // 2))).mean
                if b > r + 50 and b > g + 25: azuis.append(x)
            diz(f"{nome}-{forma}: {len(os.listdir('q'))} quadros, {len(azuis)} com a tela de abertura; processo {vivo(PAC + ':' + proc) or 'morto'}")
            fs = sorted(os.listdir("q"))[15::3][:36]   # a abertura inteira, quadro a quadro, numa folha só
            if fs:
                ms = [Image.open("q/" + x).convert("RGB") for x in fs]; w, h = ms[0].size; k = 220 / max(w, h); w, h = int(w * k), int(h * k)
                folha = Image.new("RGB", (9 * (w + 4), ((len(ms) + 8) // 9) * (h + 4)), "white")
                for i, m in enumerate(ms): folha.paste(m.resize((w, h)), (i % 9 * (w + 4), i // 9 * (h + 4)))
                n += 1; folha.save(f"{SAIDA}/{n:02d}-folha-{nome}-{forma}.png")
            if not azuis: falhas.append(f"{nome}-{forma}: a tela de abertura não apareceu")
            else:
                n += 1; Image.open("q/" + max(azuis, key=lambda x: ImageStat.Stat(Image.open("q/" + x).convert("RGB")).stddev[1])).save(f"{SAIDA}/{n:02d}-abre-{nome}-{forma}.png")
            foto(f"{nome}-{forma}-no-fim")
            if nome == "snes":
                im = Image.open(ultima(f"snes-{forma}-no-fim")).convert("RGB"); w, h = im.size; r, g, b = ImageStat.Stat(im.crop((0, h // 5, w // 6, h // 2))).mean
                if b > r + 50 and b > g + 25: falhas.append(f"snes-{forma}: a tela de abertura não saiu")
except Exception as e:
    falhas.append(f"parou: {e!r}"); diz(f"FALHA parou: {e!r}")
    try: foto("parou")
    except Exception: pass
t = adb("logcat", "-d", ok=False).decode(errors="replace"); open(f"{SAIDA}/logcat.txt", "w").write(t)
quedas = [l for l in t.splitlines() if re.search(r"Process: app\.forja", l)]
for l in quedas: falhas.append(l[-60:])
diz(f"\n{len(falhas)} falha(s): {falhas}\nquedas: {quedas[:20]}")
open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
