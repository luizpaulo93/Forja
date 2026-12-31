#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""O seletor de driver de vídeo, com drivers de mentira (arquivos sem código nenhum): o que cada motor guardava antes da atualização continua valendo, há uma cópia só de
cada driver, a escolha de um jogo ou de um console não passa para outro, e um driver que derruba o jogo sai sozinho. Uso: teste_drivers.py forja.apk saida/"""
import json, os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_consoles.py"), encoding="utf8").read().split("\nDANCA = ")[0])
import subprocess

D = f"/data/data/{PAC}/files"
def nome(n, lib, fab="Mesa"): return json.dumps({"schemaVersion": 1, "name": n, "description": "de mentira", "author": "teste", "packageVersion": "1", "vendor": fab, "driverVersion": "Vulkan 1.3", "minApi": 28, "libraryName": lib})
def pacote(onde, n, lib, conteudo):
    sh(f"mkdir -p '{onde}'"); poe(f"{onde}/meta.json", nome(n, lib).encode()); poe(f"{onde}/{lib}", conteudo)
def escolhas():
    try: return json.loads(sh(f"cat {D}/mais/driver.json", ok=False))
    except ValueError: return {}
def quer(o_que, tem, certo):
    bom = tem == certo; diz(f"{'ok   ' if bom else 'FALHA'} {o_que}: {tem!r}" + ("" if bom else f", quer {certo!r}"))
    if not bom: falhas.append(f"{o_que}: {tem!r}, quer {certo!r}")
def linha(titulo):
    if not acha(titulo): return None
    t = textos(); i = t.index(titulo) if titulo in t else -1
    return t[i + 1] if 0 <= i < len(t) - 1 else None
def pagina(aba, jogo): recomeca(); toca(aba, False, 3); return toca(jogo, espera=4)
def joga(alvo, espera):   # o botão fica no alto da página, e a linha do driver, no fim dela
    for _ in range(6): sh("input swipe 540 700 540 1900 120")
    time.sleep(1.5); return toca(alvo, False, espera)
def registros(p): return [l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(p, l)]


registro = subprocess.Popen(["adb", "logcat"], stdout=open(f"{SAIDA}/logcat.txt", "wb"), stderr=subprocess.DEVNULL)
try:
    diz("instalar: " + adb("install", "-r", APK, t=600).decode().strip()); adb("root", ok=False); time.sleep(5); adb("wait-for-device")
    registro.kill(); registro = subprocess.Popen(["adb", "logcat"], stdout=open(f"{SAIDA}/logcat.txt", "wb"), stderr=subprocess.DEVNULL)
    sh("settings put system accelerometer_rotation 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put secure immersive_mode_confirmations confirmed; settings put global hide_error_dialogs 1", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    # ---- como a versão anterior deixava cada motor ----
    A, B, C = os.urandom(300_000), os.urandom(300_000), os.urandom(200_000)
    TUR, OUT, DOL = "libvulkan_freedreno.so", "vulkan.ad07xx.so", "vulkan.turnip.so"
    WU, WI = RAIZ + "/Wii U/Dados", RAIZ + "/Wii/Dados"
    pacote(f"{D}/gpu_drivers/Turnip_T30", "Turnip T30", TUR, A)                             # Switch: escolhido, em gpu_drivers
    pacote(f"{D}/drivers/purpleturnip-t30", "Turnip T30 do PS2", TUR, A)                    # PS2: o mesmo arquivo, e outro
    pacote(f"{D}/drivers/qualcomm-v1", "Qualcomm v1", OUT, B); sh(f"mkdir -p {D}/drivers/qualcomm-v1/cache; echo x > {D}/drivers/qualcomm-v1/cache/x")
    pacote(f"{WU}/customDrivers/driver-aaaa", "Qualcomm do Wii U", OUT, B)                  # Wii U: o de todos é o mesmo do PS2; um jogo usa sempre o do aparelho
    sh(f"mkdir -p '{WU}/gameProfiles' '{WI}/Config'")
    poe(f"{WU}/settings.xml", f"<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<content>\n    <custom_driver_path>{WU}/customDrivers/driver-aaaa</custom_driver_path>\n</content>\n".encode())
    poe(f"{WU}/gameProfiles/000500001010ec00.ini", b"[AndroidDriver]\nmode = 1\n\n")
    pacote(f"{D}/dolphin-drivers/Extracted", "Turnip do Dolphin", DOL, C)                   # GameCube e Wii: um só
    poe(f"{WI}/Config/GFX.ini", f"[Settings]\nDriverLibName = {DOL}\n".encode())
    P = f"/data/data/{PAC}/shared_prefs"; sh(f"mkdir -p {P}")
    esc = lambda x: json.dumps(x).replace("&", "&amp;").replace('"', "&quot;")
    poe(f"{P}/ARMSX2.xml", ("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n" + "".join(f"<string name=\"{k}\">{esc(v)}</string>\n" for k, v in (
        ("config.global", {"customDriverId": "qualcomm-v1"}), ("config.game.SLUS-20312", {"customDriverId": "purpleturnip-t30"}), ("config.game.SLUS-21134", {"customDriverId": ""}), ("config.game.SLUS-20001", {"autoTune": True}))) + "</map>\n").encode())
    poe(f"{P}/launcher.xml", b"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n<string name=\"gpu_driver\">Turnip_T30</string>\n</map>\n")
    u = sh(f"stat -c %u:%g /data/data/{PAC}").strip(); sh(f"chown -R {u} {D} {P}; restorecon -RF /data/data/{PAC}", ok=False)
    G, W = RAIZ + "/GameCube/Jogos", RAIZ + "/Wii/Jogos"; sh(f"mkdir -p '{G}' '{W}' '{RAIZ}/Wii U/Jogos'")
    adb("push", PROVAS + "/Prova de GameCube.dol", G + "/", t=300); adb("push", PROVAS + "/Prova de Wii.dol", W + "/", t=300); adb("push", PROVA, RAIZ + "/Wii U/Jogos/", t=300)

    # ---- a primeira abertura traz tudo ----
    recomeca(); textos(); recomeca(); textos(); toca(r"Ajustes \(X\)", False, 6); foto("ajustes"); x = escolhas(); diz(json.dumps(x, indent=1))
    g = x.get("geral", {}); casa = lambda k: x.get("jogo " + k, {}).get("driver")
    inst = sorted(sh(f"ls {D}/gpu_drivers", ok=False).split()); diz(f"no app: {inst}")
    quer("uma cópia de cada driver", len(inst), 3); quer("o do Switch ficou onde estava", "Turnip_T30" in inst, True)
    quer("geral", g.get("driver"), None); quer("PS2 inteiro", g.get("driver PS2"), "qualcomm-v1")
    quer("um jogo de PS2 com o mesmo driver do Switch", casa("PS2 SLUS-20312"), "Turnip_T30"); quer("um jogo de PS2 no do aparelho", casa("PS2 SLUS-21134"), "sistema"); quer("um jogo de PS2 sem escolha", casa("PS2 SLUS-20001"), None)
    quer("Wii U", g.get("driver WIIU"), "qualcomm-v1"); quer("um jogo de Wii U no do aparelho", casa("WIIU 000500001010EC00"), "sistema")
    dol = g.get("driver GAMECUBE"); quer("GameCube e Wii", dol is not None and dol == g.get("driver WII") and dol in inst, True)
    for f in (f"{D}/drivers", f"{WU}/customDrivers", f"{D}/dolphin-drivers/Extracted/meta.json"): quer("saiu de " + f.replace(D, ""), sh(f"ls -d '{f}' 2>/dev/null", ok=False).strip(), "")
    recomeca(); quer("a segunda abertura não muda nada", escolhas(), x)

    # ---- as telas ----
    toca(r"Ajustes \(X\)", False, 5); v = linha("Driver de vídeo"); foto("ajustes-linha"); diz(f"      linha: {v!r}"); toca("Driver de vídeo", espera=4)
    confere("geral", "Todos os consoles", "Automático", "Sistema", "Turnip T30", "Só em um console|Adicionar um driver"); acha("PlayStation 2"); foto("geral-consoles"); diz(f"      {textos()[:80]}")
    quer("PS2 na lista dos consoles", linha("PlayStation 2"), "Qualcomm v1"); quer("Switch na lista", linha("Nintendo Switch"), "Turnip T30")
    toca("Wii", espera=4); confere("wii", "Jogos de Wii", r"Padrão \(Automático\)"); toca(r"Padrão \(Automático\)", espera=2); quer("Wii volta ao geral", escolhas()["geral"].get("driver WII"), None); quer("e o GameCube fica", escolhas()["geral"].get("driver GAMECUBE"), dol)
    pagina("GameCube", "Prova de GameCube, GameCube"); toca("Driver de vídeo", espera=4); confere("gc-jogo", "Prova de GameCube", r"Padrão \(Turnip do Dolphin\)", "Só|vale só para este jogo"); toca("Turnip T30", espera=2); foto("gc-jogo-escolhido")
    x = escolhas(); do_jogo = [k for k, v in x.items() if k.startswith("jogo GAMECUBE")]; quer("só este jogo", [x[k].get("driver") for k in do_jogo], ["Turnip_T30"]); quer("o console fica", x["geral"].get("driver GAMECUBE"), dol)
    pagina("Wii", "Prova de Wii, Wii"); quer("outro console não herda", linha("Driver de vídeo"), "Automático, como o padrão"); foto("wii-jogo")

    # ---- abrir com ele, e voltar ao do aparelho sem apagar o driver ----
    pagina("GameCube", "Prova de GameCube, GameCube"); joga("Jogar", 9); alvo = sh(f"readlink {D}/dolphin-drivers/Extracted", ok=False).strip(); quer("o motor recebeu o atalho", alvo.endswith("/gpu_drivers/Turnip_T30"), True)
    quer("a marca está lá enquanto abre", sh(f"head -3 {D}/driver-abrindo-dolphin", ok=False).split()[-1:], ["Turnip_T30"]); time.sleep(35); jogo_na_tela("dolphin"); foto("gc-aberto"); quer("e sai com o jogo andando", sh(f"ls {D}/driver-abrindo-dolphin 2>/dev/null", ok=False).strip(), "")
    volta(); toca("Sair do jogo", False, 14); sh("input keyevent 3; wm user-rotation lock 0", ok=False); time.sleep(2)
    pagina("GameCube", "Prova de GameCube, GameCube"); toca("Driver de vídeo", espera=4); toca("Sistema", espera=2); volta(); joga("Jogar|Continuar de onde parou", 30); jogo_na_tela("dolphin")
    quer("sem atalho", sh(f"readlink {D}/dolphin-drivers/Extracted", ok=False).strip(), ""); quer("o driver continua no app", sh(f"stat -c %s {D}/gpu_drivers/Turnip_T30/{TUR}", ok=False).strip(), "300000"); volta(); toca("Sair do jogo", False, 14); sh("input keyevent 3; wm user-rotation lock 0", ok=False)

    # ---- um driver que derruba o jogo ao abrir ----
    pagina("Wii", "Prova de Wii, Wii"); toca("Driver de vídeo", espera=4); toca("Qualcomm v1", espera=2); volta(); joga("Jogar", 1)
    for _ in range(40):
        if sh(f"pidof {PAC}:dolphin", ok=False).strip(): break
        time.sleep(.3)
    sh(f"am crash $(pidof {PAC}:dolphin)", ok=False); time.sleep(5); foto("caiu"); quer("a marca ficou", bool(sh(f"ls {D}/driver-abrindo-dolphin 2>/dev/null", ok=False).strip()), True)
    pagina("Wii", "Prova de Wii, Wii"); joga("Jogar|Continuar de onde parou", 3); foto("aviso"); time.sleep(25); jogo_na_tela("dolphin")
    quer("o jogo voltou para o do aparelho", [v.get("driver") for k, v in escolhas().items() if k.startswith("jogo WII ")], ["sistema"]); quer("sem atalho depois da queda", sh(f"readlink {D}/dolphin-drivers/Extracted", ok=False).strip(), "")
    volta(); toca("Sair do jogo", False, 14); sh("input keyevent 3; wm user-rotation lock 0", ok=False)

    # ---- Wii U: o motor tem a guarda dele. O driver de mentira não abre, e o jogo segue com o do aparelho ----
    pagina("Wii U", "Prova do Forja, Wii U"); v = linha("Driver de vídeo"); foto("wiiu-pagina"); quer("Wii U na página", v, "Qualcomm v1, como o padrão")
    joga("Jogar|Continuar de onde parou", 40); jogo_na_tela("wiiu"); foto("wiiu-1"); diz(sh(f"ls -l /data/data/{PAC}/custom_driver_* 2>/dev/null; cat /data/data/{PAC}/custom_driver_* 2>/dev/null", ok=False))
    pagina("Wii U", "Prova do Forja, Wii U"); joga("Jogar|Continuar de onde parou", 40); vivo = jogo_na_tela("wiiu"); a = conta(tira("wiiu-2")); time.sleep(10); b = conta(tira("wiiu-3")); diz(f"wiiu: conta {a} e {b}")
    if not b > a >= 0: falhas.append("wiiu: depois do driver que não abre, o jogo não anda")
    diz(json.dumps(escolhas(), indent=1)); quer("o jogo de Wii U voltou para o do aparelho", sorted({v.get("driver") for k, v in escolhas().items() if k.startswith("jogo WIIU ")}), ["sistema"])

    # ---- PS2: dentro do núcleo, o caminho é para a mesma tela ----
    recomeca(); toca("PS2", False, 3); toca(r"Ajustes \(X\)", False, 4); quer("PS2 nos ajustes", linha("Driver de vídeo"), "Qualcomm v1, só neste console"); toca("Imagem", espera=14); foto("ps2-imagem"); diz(f"      {textos()[:60]}")
    # ---- tirar um driver ----
    recomeca(); toca(r"Ajustes \(X\)", False, 5); toca("Driver de vídeo", espera=4); acha("Qualcomm v1"); foto("tirar"); r = telas(); y = None
    for e in r.iter("node"):
        if e.get("text") == "Qualcomm v1": y = list(map(int, re.findall(r"\d+", e.get("bounds"))))
    for e in r.iter("node"):
        c = list(map(int, re.findall(r"\d+", e.get("bounds") or "")))
        if e.get("text") == "Tirar" and y and c[1] - 80 < (y[1] + y[3]) // 2 < c[3] + 80: sh(f"input tap {(c[0] + c[2]) // 2} {(c[1] + c[3]) // 2}"); time.sleep(2); break
    foto("tirar-pergunta"); toca("Tirar driver", False, 3); quer("saiu do app", "qualcomm-v1" in sh(f"ls {D}/gpu_drivers", ok=False).split(), False)
    recomeca(); toca("PS2", False, 3); toca(r"Ajustes \(X\)", False, 4); quer("quem usava volta ao padrão", (linha("Driver de vídeo") or "").split(",")[0], "Automático"); foto("ps2-depois")
except Exception as e:
    falhas.append(f"parou: {e!r}"); diz(f"FALHA parou: {e!r}")
    try: foto("parou")
    except Exception: pass
time.sleep(1); registro.kill(); t = open(f"{SAIDA}/logcat.txt", errors="replace").read()
diz("".join(l for l in t.splitlines(True) if re.search(r"Forja *: (driver|dolphin: driver|wiiu: driver)|adrenotools|Custom driver", l))[-9000:])
quedas = [l for l in t.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|UnsatisfiedLinkError|Process: app\.forja|ANR in app\.forja", l)]
open(f"{SAIDA}/quedas.txt", "w").write("\n".join(l for l in t.splitlines() if re.search(r" [EF] (AndroidRuntime|libc|DEBUG)\b|Forja", l))[-300000:])
diz(f"\n{len(falhas)} falha(s): {falhas}\nquedas: {quedas[:20]}")
open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
