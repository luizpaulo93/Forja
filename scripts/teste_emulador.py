#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Abre o Forja num emulador de Android, com arquivos de mentira (nenhum jogo, BIOS ou chave de verdade), anda pelas telas e guarda uma foto de cada.
Uso: teste_emulador.py forja.apk saida/ [versão anterior.apk]"""
import os, re, struct, subprocess, sys, tempfile, time
import xml.etree.ElementTree as ET

APK, SAIDA = sys.argv[1], sys.argv[2]
PARTE = os.environ.get("PARTE", "")   # "base": instalar por cima, kits, firmware e reinstalar; "telas": o resto; vazio: tudo
PAC = "app.forja.emu"
RAIZ = "/storage/emulated/0/Forja"
D = RAIZ + "/Sistema/Dados do app"   # as pastas dos consoles, que são do app
os.makedirs(SAIDA, exist_ok=True)
linhas, falhas, n = [], [], 0


def adb(*a, ok=True, t=120):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=t)
    if ok and r.returncode:
        raise RuntimeError(f"adb {a}: {r.stderr.decode()[:300]}")
    return r.stdout


def sh(c, **k): return adb("shell", c, **k).decode(errors="replace")


def diz(s): print(s, flush=True); linhas.append(s)


def foto(nome):
    global n
    n += 1
    open(f"{SAIDA}/{n:02d}-{nome}.png", "wb").write(adb("exec-out", "screencap", "-p"))


ALTO = 740   # até onde as abas vão, embaixo do botão do tutorial
PERGUNTA = False   # deixa na tela a pergunta de levar os jogos para a pasta nova
TUTORIAL = "O que o Forja precisa, onde pôr os jogos e como fazer cada coisa"
VISTOS, NO_TUTORIAL = {}, False   # todos os textos vistos, com a primeira foto; e se o tutorial está aberto de propósito


def telas():
    for _ in range(6):
        sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml >/dev/null 2>&1", ok=False)
        x = sh("cat /sdcard/ui.xml 2>/dev/null", ok=False)
        if x.strip().startswith("<?xml"):
            r = ET.fromstring(x[x.index("<?xml"):].strip())
            for e in r.iter("node"):   # as perguntas do primeiro uso ficam para depois
                if e.get("text") in ("Depois", "Agora não") and not any(x.get("text") in (("Trocar", "Levar agora", "Não perguntar mais") if PERGUNTA else ("Trocar",)) for x in r.iter("node")):   # a da tela larga é do teste
                    a = list(map(int, re.findall(r"\d+", e.get("bounds")))); foto("pergunta")
                    sh(f"input tap {(a[0] + a[2]) // 2} {(a[1] + a[3]) // 2}"); time.sleep(3); r = None
                    break
            if r is not None and not NO_TUTORIAL and any(e.get("text") == TUTORIAL for e in r.iter("node")):   # a primeira abertura
                foto("tutorial-sozinho"); sh("input keyevent 4"); time.sleep(3); r = None
            if r is not None:
                for e in r.iter("node"):
                    for t in (e.get("text"), e.get("content-desc")):
                        if t: VISTOS.setdefault(t, n)
                return r
        time.sleep(2)
    return ET.Element("vazio")


def textos(r=None):
    return [t for e in (r if r is not None else telas()).iter("node") for t in (e.get("text"), e.get("content-desc")) if t]


def acha(alvo, rola=True):
    for passo in range(14 if rola else 1):
        alto = False
        for e in telas().iter("node"):
            if any(re.fullmatch(alvo, t or "", re.S) for t in (e.get("text"), e.get("content-desc"))):
                a = list(map(int, re.findall(r"\d+", e.get("bounds"))))
                if rola and a[3] > a[1] and (a[1] + a[3]) // 2 < 190: alto = True; continue   # embaixo da barra do alto: o toque não chega
                if a[3] > a[1] and a[2] > a[0] and (not rola or a[3] < 2150):   # não na beira de baixo, que é do gesto de voltar
                    return (a[0] + a[2]) // 2, (a[1] + a[3]) // 2
        if rola and passo == 6:   # não está daqui para baixo: volta ao alto e desce de novo
            for _ in range(5): sh("input swipe 540 700 540 1900 120")
            time.sleep(1)
        elif rola:
            sh("input swipe 540 900 540 1300 300" if alto else "input swipe 540 1700 540 900 300")
            time.sleep(1)


ABAS = ("Todos", "Switch", "Wii U", "PS2", "Wii", "GameCube", "N64", "SNES")


SETORES = ("Começar", "O que cada console precisa", "Pôr jogos", "Atualizações, DLC, traduções e mods", "Saves e jogar em dois aparelhos", "Qualidade e desempenho", "Controles e celular", "Resolver problemas")


def etiqueta(p):
    """A etiqueta do console no cartão Continuar tem o mesmo texto da aba, na mesma linha da palavra Continuar"""
    q = acha("Continuar", False); return bool(p and (p[1] > ALTO or q and abs(q[1] - p[1]) < 30))


def toca(alvo, rola=True, espera=3):
    aba = alvo in ABAS and not rola; p = acha(alvo, rola)
    if aba and p and etiqueta(p): p = None
    if not p and aba:   # a fila de abas anda para os lados
        for vez in range(5):
            y = next((q[1] for q in (acha(x, False) for x in ABAS) if q and q[1] <= ALTO), None)
            if y is None: sh("input swipe 540 900 540 1900 200"); time.sleep(1); continue   # a página desceu, e as abas ficaram para cima
            de, ate = (900, 250) if vez < 3 else (250, 1000)
            sh(f"input swipe {de} {y} {ate} {y} 500"); time.sleep(2.5); p = acha(alvo, rola)   # espera a fila parar
            if p and etiqueta(p): p = None
            if p: break
    if not p:
        falhas.append(f"não achei '{alvo}'")
        diz(f"FALHA não achei '{alvo}'; na tela: {textos()[:40]}")
        foto("nao-achei")
        return False
    sh(f"input tap {p[0]} {p[1]}")
    time.sleep(espera)
    return True


def explica(titulo, *alvos):
    """O "i" de um cartão ou de uma linha: abre, confere e fecha"""
    if toca("O que é: " + titulo): confere("i-" + titulo.split()[0].lower(), *alvos); toca("Entendi", False)


def confere(nome, *alvos):
    foto(nome)
    t = "\n".join(textos())
    for a in alvos:
        bom = re.search(a, t, re.I | re.M) is not None
        diz(f"{'ok   ' if bom else 'FALHA'} {nome}: {a}")
        if not bom:
            falhas.append(f"{nome}: {a}")
    diz(f"      na tela: {t.splitlines()[:60]}")


def le(b, o, v): b[o:o + 4] = struct.pack("<I", v)


def iso(boot):
    e = os.urandom(5003)
    d = bytearray((32 + len(e) // 2048 + 1) * 2048)
    p = 16 * 2048
    d[p:p + 6] = b"\x01CD001"
    le(d, p + 158, 20); le(d, p + 166, 2048)
    cnf = f"BOOT2 = cdrom0:\\{boot};1\r\nVER = 1.00\r\n".encode()
    o = 20 * 2048
    for nome, lba, tam, dir_ in (("\0", 20, 2048, 1), ("\1", 20, 2048, 1), ("SYSTEM.CNF;1", 24, len(cnf), 0), (boot + ";1", 30, len(e), 0)):
        k = 33 + len(nome) + (len(nome) % 2 == 0)
        d[o] = k; le(d, o + 2, lba); le(d, o + 10, tam); d[o + 25] = 2 * dir_; d[o + 32] = len(nome)
        d[o + 33:o + 33 + len(nome)] = nome.encode("latin1")
        o += k
    d[24 * 2048:24 * 2048 + len(cnf)] = cnf
    d[30 * 2048:30 * 2048 + len(e)] = e
    return bytes(d)


def bios():
    b = bytearray(4 << 20); o = 0x2700
    for i, (nome, t) in enumerate((("RESET", o), ("ROMDIR", 0x50), ("EXTINFO", 0x25), ("ROMVER", 14))):
        b[o + i * 16:o + i * 16 + len(nome)] = nome.encode(); le(b, o + i * 16 + 12, t)
    b[o + 0x80:o + 0x8e] = b"0230EC20080220"
    return bytes(b)


def poe(caminho, dados):
    with tempfile.NamedTemporaryFile(delete=False) as f: f.write(dados)
    adb("push", f.name, caminho); os.unlink(f.name)


def vivo(proc): return sh(f"pidof {proc}", ok=False).strip()


def volta(): sh("input keyevent 4"); time.sleep(2)


def dados():
    """O que o app guardou no celular (menos os caches), com o SHA-256 de cada arquivo"""
    adb("root", ok=False); time.sleep(6); adb("wait-for-device")
    t = sh(f"cd /data/user/0/{PAC} && find . -type f -not -path './cache/*' -not -path './code_cache/*' -print0 | xargs -0 sha256sum; "
           f"cd /data/media/0 && find Forja Android/data/{PAC} -type f -print0 | xargs -0 sha256sum", ok=False)
    adb("unroot", ok=False); time.sleep(6); adb("wait-for-device")
    return dict((l.split("  ", 1)[1], l.split("  ", 1)[0]) for l in t.splitlines() if "  " in l)


def sem_internet():
    """Instala a versão anterior, chega até o Build de um jogo de Switch sem internet, instala a nova por cima e monta de novo"""
    antiga = sys.argv[3] if len(sys.argv) > 3 and os.path.isfile(sys.argv[3]) else None
    abre = f"am start -W -n {PAC}/dev.peanuts.app.MainActivity"
    S, J = RAIZ + "/Sistema", RAIZ + "/Switch/Jogos"
    sh(f"cmd connectivity airplane-mode enable; svc wifi disable; svc data disable; mkdir -p {S} {J}"); time.sleep(4)
    diz("modo avião: " + sh("settings get global airplane_mode_on").strip() + "; ping: " + sh("ping -c1 -W3 8.8.8.8 2>&1 | tail -1", ok=False).strip())
    adb("push", "mentira/fw", S + "/Firmware.23.6.0"); adb("push", "mentira/novas.keys", S + "/prod.keys"); poe(f"{S}/scph-teste.bin", bios())
    for f in sorted(os.listdir("mentira/jogo")): adb("push", "mentira/jogo/" + f, J + "/")

    def monta(nome, *alvos, aperta=True):
        adb("logcat", "-c", ok=False)
        sh(f"am force-stop {PAC}"); sh(abre, ok=False); time.sleep(20); foto(nome + "-inicio"); diz(f"      na tela: {textos()[:40]}")
        toca("Switch", False, 6)
        for _ in range(3):   # a versão antiga lê a pasta uma vez só, e num Android virtual ocupado a permissão às vezes chega depois: abre de novo
            if any("Super Mario Bros. Wonder" in t for t in textos()): break
            sh(f"am force-stop {PAC}"); sh(abre, ok=False); time.sleep(25); toca("Switch", False, 6)
        if not toca(r"Super Mario Bros\. Wonder.*", espera=6): return
        foto(nome + "-pagina"); diz(f"      na tela: {textos()[:60]}")
        if not aperta: return
        # "Montar" é o título da página e o botão de baixo: o toque vai no de baixo
        b = [list(map(int, re.findall(r"\d+", e.get("bounds")))) for e in telas().iter("node") if "Montar" in (e.get("text"), e.get("content-desc"))]
        if not b: falhas.append(nome + ": sem o botão Montar")
        else:
            b = max(b, key=lambda r: r[1]); sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}"); time.sleep(2)
            for i in range(4): foto(nome + "-montando"); diz(f"      montando: {textos()[:40]}"); time.sleep(4)
            time.sleep(15); confere(nome, *alvos)
        kits = [l for l in adb("logcat", "-d", ok=False).decode(errors="replace").splitlines() if re.search(r"build kits?:|import:|Forja", l)]
        diz("\n".join(kits[-25:])); return "\n".join(kits)

    if antiga:
        diz("instalar a anterior: " + adb("install", "-r", antiga, t=600).decode().strip())
        sh(f"cmd locale set-app-locales {PAC} --locales pt-BR", ok=False)
        sh(f"appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
        monta("antes-build", aperta=False)
        sh(f"am force-stop {PAC}"); time.sleep(2); a = dados()
        diz("instalar por cima: " + adb("install", "-r", APK, t=600).decode().strip()); time.sleep(3); b = dados()
        mudou = [k for k in a if b.get(k) != a[k]]
        diz(f"dados do app: {len(a)} arquivos antes, {len(b)} depois, mudaram ou sumiram: {mudou}")
        if not a or mudou: falhas.append(f"instalar por cima mexeu em {mudou or 'nada lido'}")
        diz("chaves, fontes e BIOS guardadas: " + str([k for k in b if re.search(r"keys|bfttf|\.ttf|bios", k, re.I)][:12]))
    else:
        diz("instalar: " + adb("install", "-r", APK, t=600).decode().strip())
        sh(f"appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    k = monta("kit-do-app") or ""
    if "from the APK, checked" not in k: falhas.append("Montar não usou o kit do app")
    if re.search("Permitir baixar kits", "\n".join(textos())): falhas.append("ainda pede download")
    adb("push", "prova.dex", "/data/local/tmp/prova.dex")
    t = sh("rm -rf /data/local/tmp/kits; mkdir -p /data/local/tmp/kits; CLASSPATH=/data/local/tmp/prova.dex app_process /system/bin ProvaKits /data/local/tmp/kits 2>&1; echo saiu $?; rm -rf /data/local/tmp/kits", ok=False, t=900)
    diz(t[-3000:])
    if "kits certos: 198 de 198" not in t: falhas.append("nem todos os kits saíram do app")
    adb("uninstall", PAC, ok=False); sh(f"rm -rf {RAIZ}; cmd connectivity airplane-mode disable; svc wifi enable; svc data enable", ok=False)


try:
    diz("abis " + sh("getprop ro.product.cpu.abilist").strip() + ", Android " + sh("getprop ro.build.version.release").strip())
    diz("instalar: " + adb("install", "-r", APK, t=600).decode().strip())
    sh("settings put system accelerometer_rotation 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put secure immersive_mode_confirmations confirmed", ok=False)
    if PARTE != "telas" and os.path.isdir("mentira/jogo"):
        adb("uninstall", PAC)   # a versão anterior entra primeiro, e a nova por cima
        try: sem_internet()
        except Exception as e: falhas.append(f"sem internet parou: {e!r}"); foto("parou-sem-internet"); adb("uninstall", PAC, ok=False); sh(f"rm -rf {RAIZ}", ok=False)
        diz("instalar: " + adb("install", "-r", APK, t=600).decode().strip())
    adb("logcat", "-c", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR", ok=False)
    abre = f"am start -W -n {PAC}/dev.peanuts.app.MainActivity"
    diz(sh(abre, ok=False).strip()); time.sleep(12)
    confere("sem-permissao", "Forja", "Falta uma permissão")
    if not any(re.search("tutorial-sozinho", x) for x in os.listdir(SAIDA)): falhas.append("o tutorial não abriu sozinho")
    sh(f"appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow"); sh(f"pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    sh(f"am force-stop {PAC}"); diz(sh(abre, ok=False).strip()); time.sleep(12)
    confere("inicio", "Todos", "Switch", "PS2")
    arv = sh(f"find {RAIZ} | sort"); diz(arv)
    so = sorted(sh(f"ls {RAIZ}").splitlines()); diz(f"      à vista em Forja: {so}")
    if so != ["Adicionar funções", "Jogos", "Saves", "Sistema"]: falhas.append(f"à vista em Forja: {so}")
    for p in ("Sistema", "Jogos", "Saves", *("Sistema/Dados do app/" + x for x in ("PS2/Por jogo", "Switch/Jogos", "Switch/Por jogo", "Wii/Por jogo")), "Sistema/LEIA-ME.txt"):
        if f"{RAIZ}/{p}" not in arv: falhas.append("pasta " + p)
    NO_TUTORIAL = True
    toca("Tutorial", False, 4); confere("tutorial", "Começar", "O que cada console precisa", "Forja/Sistema", "Forja/Jogos", "Forja/Saves")
    for c in SETORES:
        if not toca(c, espera=4): continue
        confere("tutorial-" + c.split()[0].lower().strip(","), "."); caps = [x.get("text") for x in telas().iter("node") if x.get("text")]
        sh("input swipe 540 1700 540 500 300"); time.sleep(1); foto("tutorial-mais"); volta()
        for _ in range(5): sh("input swipe 540 700 540 1900 200")
    for setor, cap in (("Começar", "As três pastas"), ("Saves e jogar em dois aparelhos", "Copiar a pasta Saves"), ("Atualizações, DLC, traduções e mods", "Tudo numa pasta só")):
        if toca(setor, espera=4) and toca(cap, espera=4): confere("tutorial-cap-" + cap.split()[-1].lower(), "."); sh("input swipe 540 1700 540 500 300"); time.sleep(1); foto("tutorial-cap-mais"); volta()
        volta()
        for _ in range(5): sh("input swipe 540 700 540 1900 200")
    volta(); NO_TUTORIAL = False
    if PARTE == "base":
        poe(f"{RAIZ}/Jogos/Jogo de teste.iso", iso("SCUS_974.81")); poe(f"{RAIZ}/Jogos/Outro.iso", iso("SLUS_212.05")); poe(f"{RAIZ}/Sistema/scph-teste.bin", bios())
    else:
        toca("PS2", False); confere("ps2-vazio", "Coloque seus jogos")
        poe(f"{RAIZ}/Jogos/Jogo de teste.iso", iso("SCUS_974.81"))
        poe(f"{RAIZ}/Jogos/Outro.iso", iso("SLUS_212.05"))
        time.sleep(12); (toca("Procurar", False, 10) if acha("Procurar", False) else None); confere("ps2-lista", "God of War", "2 jogos", "BIOS")
        arv = sh(f"find '{D}/PS2/Por jogo' | sort"); diz(arv)
        for p in ("Saves", "Mods", "Texturas", "Traducoes", "Dublagem"):
            if arv.count("/" + p) < 2: falhas.append("pasta por jogo " + p)
        toca("Falta: BIOS do PS2", False); confere("sistema-vazio", "Falta a BIOS", "Faltam as chaves e o firmware")
        poe(f"{RAIZ}/Sistema/scph-teste.bin", bios())
        toca("Conferir", False, 6); confere("sistema-bios", "Pronto para jogar", "v2.30 Europa")
        explica("BIOS", "Que arquivos são", "Forja/Sistema", "biosdrain", "Ver o passo a passo")
        for i in range(3): sh("input swipe 540 700 540 1900 150")
        volta(); confere("ps2-com-bios", "God of War")
        toca("God of War II, PlayStation 2", False); confere("pagina-ps2", "Jogar", "Pastas deste jogo", "SCUS-97481")
        p = acha("Updates e DLC"); foto("pagina-ps2-pastas")
        explica("Mods", "pnach", "Forja/Sistema/Dados do app/PS2/Por jogo, na pasta do jogo")
        explica("Qualidade", "Automático", "passa para Avançado")
        if toca("Qualidade", espera=4): confere("qualidade-ps2", "Economia: .*", "Máximo: .*", "Avançado: .*"); toca("Fluido: .*", False, 4); confere("qualidade-ps2-fluido", r"Fluido\. 2 vezes.*")
        toca("Mods"); confere("pasta-mods", "Adicionar arquivo", "Forja/Sistema/Dados do app/PS2/Por jogo/"); toca("Fechar", False)
        if toca("Imagem", espera=25): confere("nucleo-ps2-imagem", "."); diz("processo :ps2 " + (vivo(PAC + ":ps2") or "morto"))
        foto("nucleo-ps2-imagem-2")
        volta(); time.sleep(4); confere("depois-do-nucleo", "Pastas deste jogo|Ajustes só deste jogo")
        for r, espera in (("Cartões de memória", 15), ("Patches e trapaças", 15), ("Informações na tela", 15)):
            if toca(r, espera=espera): confere("nucleo-ps2-" + r.split()[0].lower(), "."); volta(); time.sleep(4); confere("volta", "Pastas deste jogo|Ajustes só deste jogo")
        sh(f"am force-stop {PAC}"); sh(abre, ok=False); time.sleep(8)
        toca("God of War II, PlayStation 2", False)
        if toca("Jogar", espera=30): foto("nucleo-ps2-jogo"); diz("qualidade no núcleo: " + sh(f"grep -rho 'forja.qualidade[^<]*' /data/data/{PAC}/shared_prefs/ARMSX2.xml; logcat -d | grep 'qualidade ' | tail -3", ok=False)); diz("processo :ps2 " + (vivo(PAC + ":ps2") or "morto")); diz(f"na tela: {textos()[:40]}")
        sh(f"am force-stop {PAC}"); sh(abre, ok=False); time.sleep(8)
        # a segunda vez que um jogo de PS2 fecha: o cartão da pasta é velho, o do núcleo é novo, e os dois têm o mesmo tamanho
        velho = "/sdcard/forja-velho.ps2"; sh(f"am force-stop {PAC}"); time.sleep(2)
        da_pasta = sh(f"ls -d '{D}/PS2/Por jogo/'*SCUS-97481*").strip() + "/Saves/Cartao de memoria.ps2"; do_nucleo = f"{D}/PS2/Dados/memcards/SCUS-97481.ps2"
        sh(f"mkdir -p '{D}/PS2/Dados/memcards'"); poe(velho, b"velho" + bytes(8 << 20)); sh(f"cp {velho} '{da_pasta}'; touch -d 2026-01-02T03:04:05 '{da_pasta}'; rm {velho}"); poe(do_nucleo, b"novo." + bytes(8 << 20))
        adb("root", ok=False); time.sleep(6); adb("wait-for-device")
        P = f"/data/data/{PAC}/shared_prefs/forja.xml"; sh(f"grep -q ps2_aberto {P} || sed -i 's#</map>#<string name=\"ps2_aberto\">SCUS-97481</string></map>#' {P}", ok=False)
        adb("unroot", ok=False); time.sleep(6); adb("wait-for-device")
        sh(abre, ok=False); time.sleep(12)
        diz("cartão de volta à pasta: " + sh(f"head -c5 '{da_pasta}'; echo; head -c5 '{da_pasta}.antes'", ok=False).replace("\n", " ") + "; processo " + (vivo(PAC) or "morto"))
        if "novo." not in sh(f"head -c5 '{da_pasta}'", ok=False) or not vivo(PAC): falhas.append("o save do PS2 não voltou para a pasta na segunda vez")
        # o cartão Continuar e as cores: no celular e no tamanho do Tab S9, de noite e de dia, em pé e deitado
        for r in range(3): sh("input swipe 540 700 540 1900 150")
        confere("continuar", "Continuar", "hoje, ")
        for tema in ("yes", "no"):
            sh(f"cmd uimode night {tema}", ok=False); time.sleep(5); foto("celular-" + ("noite" if tema == "yes" else "dia"))
        sh("cmd uimode night yes; wm size 1600x2560; wm density 320", ok=False); time.sleep(3)
        sh(f"am force-stop {PAC}"); sh(abre, ok=False); time.sleep(10); textos(); foto("tablet-noite")
        toca(r"Ajustes \(X\)", False, 5); foto("tablet-ajustes"); volta()
        sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1", ok=False); time.sleep(6); foto("tablet-deitado")
        sh("wm size reset; wm density reset", ok=False); time.sleep(5); sh(f"am force-stop {PAC}"); sh(abre, ok=False); time.sleep(9); textos()
        toca("Switch", False, 5); toca(r"Ajustes \(X\)", False, 5); confere("celular-deitado-ajustes", "BIOS, chaves e firmware", "Aparelho ou cartão SD", "Imagem e som de cada console")   # em pé eles ficam no alto; deitado, na Biblioteca
        sh("cmd uimode night no; settings put system user_rotation 0; wm size reset; wm density reset", ok=False); time.sleep(4)
        for _ in range(8):   # às vezes o Android fica deitado
            if "ROTATION_0" in sh("dumpsys window displays | grep -m1 -o 'mCurrentRotation=[A-Z0-9_]*'", ok=False): break
            sh("settings put system user_rotation 1", ok=False); time.sleep(2); sh("settings put system user_rotation 0", ok=False); time.sleep(3)
        sh(f"am force-stop {PAC}"); sh(abre, ok=False); time.sleep(8)
        toca("PS2", False); toca(r"Ajustes \(X\)", False); toca("Ajustes do PS2", espera=4); confere("ajustes-ps2", "Ajustes do PS2")
        for i in range(3): sh("input swipe 540 1800 540 500 300"); time.sleep(1); foto("ajustes-ps2")
        volta(); volta(); toca("Switch", False, 6); confere("switch", "Faltam 2 arquivos", "Jogos de Switch aceitos", "A lista completa, com a versão.*")
        if toca("Jogos de Switch aceitos", False, 4):   # a lista, a busca pelo nome, uma busca sem resultado e a volta
            confere("aceitos", r"5\d\d jogos\.", r"Versão \d"); sh("input swipe 540 1800 540 500 300"); time.sleep(1); foto("aceitos-desce")
            toca("Buscar pelo nome do jogo", False, 2); sh("input text sonic%sracing"); time.sleep(2); confere("aceitos-busca", "Sonic Racing CrossWorlds", "Team Sonic Racing", "Versão 2.00", "^2 jogos\\.")
            toca("Limpar", False, 2); sh("input text xyzxyz"); time.sleep(2); confere("aceitos-nada", "Nenhum jogo combina com .xyzxyz.")
            toca("Limpar", False, 2); certo_lista = any(re.match(r"5\d\d jogos", x) for x in textos()); diz(f"{'ok   ' if certo_lista else 'FALHA'} aceitos: limpar traz todos de volta"); certo_lista or falhas.append("aceitos: limpar")
            for _ in range(3):   # o primeiro Voltar pode só fechar o teclado
                volta()
                if "Todos" in textos(): break
        toca(r"Ajustes \(X\)", False, 5); confere("ajustes-switch", "BIOS, chaves e firmware")
        if "Biblioteca" not in textos(): toca("Avançado", espera=3)   # as seções ficam guardadas ali
        explica("Gráficos", "Quando mexer", "Recomendado")
        for sec in ("Biblioteca", "Console", "Gráficos", "Controles", "Telas", "Usuários", "App", "Ajuda"):
            if not toca(sec, espera=4): continue
            if sec == "Console": explica("Firmware", "TegraExplorer", "Forja/Sistema")
            if sec == "Gráficos":
                explica("Driver de vídeo", "Turnip")
                if toca("Qualidade", espera=4): confere("qualidade-switch", "Automático: .*", "Fluido: .*"); volta()
            for i in range(4): textos(); foto("ajustes-" + sec.lower()); sh("input swipe 540 1800 540 500 300"); time.sleep(1)
            volta()
            for i in range(3): sh("input swipe 540 700 540 1900 150")
            time.sleep(1)
        toca("Sobre|.*licenças.*", espera=4); confere("sobre", "Procurar atualizações", "Forja " + re.escape(re.search(r"versionName=(\S+)", sh(f"dumpsys package {PAC}"))[1]) + "$")
        if toca("Procurar atualizações", False, 8): confere("atualizacoes", "Você tem a versão mais nova|Saiu o Forja"); toca("OK|Depois", False, 2)
        NO_TUTORIAL = True
        if toca("Tutorial", False, 5): confere("sobre-tutorial", "Aprenda por setor|Forja/Jogos"); volta(); confere("sobre-volta", "Procurar atualizações")
        NO_TUTORIAL = False
        if toca("Jogos", False, 4): confere("sobre-jogos", "13 Sentinels")
        if toca("Licenças", False, 4): confere("sobre-licencas", "GPL")
        volta(); acha("Todos", False) or volta(); toca("Todos", False, 5); confere("todos", "PlayStation 2"); falhas.extend([] if any(re.fullmatch("(?i)Nintendo Switch", t) for t in textos()) or acha("(?i)Nintendo Switch") else ["todos: sem o Nintendo Switch"])
    # firmware e chaves de mentira, do jeito que chegam: pasta, zip e soltos ao mesmo tempo, com chaves de uma versão antes
    if PARTE != "telas" and os.path.isdir("mentira/fw"):
        import zipfile
        with zipfile.ZipFile("fw.zip", "w", zipfile.ZIP_DEFLATED) as z:
            for f in sorted(os.listdir("mentira/fw")): z.write("mentira/fw/" + f, f)
        S = RAIZ + "/Sistema"
        abre_sistema = lambda: (sh(f"am force-stop {PAC}"), sh(abre, ok=False), time.sleep(8), toca(r"Ajustes \(X\)", False, 4), toca("BIOS, chaves e firmware", False, 4), toca("Conferir", False, 15))
        adb("push", "mentira/fw", S + "/Firmware.23.6.0"); adb("push", "fw.zip", S + "/Firmware.23.6.0.zip"); adb("push", "mentira/fw/.", S + "/")
        adb("push", "mentira/velhas.keys", S + "/prod.keys")
        sh(f"am force-stop {PAC}"); sh(abre, ok=False); time.sleep(20); confere("firmware-aviso", "O firmware do Switch não abriu", "mais antigas")
        abre_sistema(); confere("firmware-recusado", "até as do firmware 22", "precisa das chaves do firmware 23", "só vai até as do firmware 22", "Há 3 cópias")
        adb("push", "mentira/novas.keys", S + "/prod.keys")
        abre_sistema(); confere("firmware-aceito", "até as do firmware 23", "Firmware.23.6.0 lido e guardado", "Pronto para jogar")
        # cada jeito sozinho, e as chaves do 22 com um firmware 22 ao lado do 23
        limpa = lambda: (sh(f"am force-stop {PAC}"), time.sleep(2), sh(f"pm clear {PAC}"), time.sleep(5), sh(f"appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow"), sh(f"pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False))
        sh(f"mkdir -p /sdcard/guarda; mv {S}/Firmware.23.6.0 /sdcard/guarda/; rm -f {S}/*.nca"); limpa(); time.sleep(3); abre_sistema(); confere("so-zip", "Firmware.23.6.0.zip lido e guardado")
        sh(f"rm -f {S}/Firmware.23.6.0.zip; cp /sdcard/guarda/Firmware.23.6.0/*.nca {S}/"); limpa(); time.sleep(3); abre_sistema(); confere("so-soltos", "Firmware lido e guardado")
        adb("push", "mentira/fw22", S + "/Firmware.22"); adb("push", "mentira/velhas.keys", S + "/prod.keys"); limpa(); time.sleep(3); abre_sistema(); confere("dois-firmwares", "Firmware.22 lido e guardado")
        sh(f"rm -rf {RAIZ}/Sistema/Firmware.22; rm -f {S}/*.nca {S}/prod.keys"); limpa(); sh(f"cmd locale set-app-locales {PAC} --locales pt-BR", ok=False)
        sh(f"am force-stop {PAC}"); sh(abre, ok=False); time.sleep(12)
    sh("cmd uimode night yes; settings put system accelerometer_rotation 0; settings put system user_rotation 1; wm set-fix-to-user-rotation enabled", ok=False); time.sleep(6); foto("deitado-escuro")
    toca("PS2", False, 5); foto("deitado-ps2")
    sh("cmd uimode night no; settings put system user_rotation 0", ok=False); time.sleep(4)
    # desinstalar e instalar de novo: a pasta Forja fica, e o app relê a BIOS dela
    adb("uninstall", PAC); diz("depois de desinstalar:\n" + sh(f"ls {RAIZ} {RAIZ}/Sistema '{D}/PS2/Por jogo'", ok=False))
    adb("install", APK, t=600); sh(abre, ok=False); time.sleep(12); confere("reinstalado-sem-permissao", "Falta uma permissão")
    sh(f"appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow"); sh(f"am force-stop {PAC}"); sh(abre, ok=False); time.sleep(14)
    toca("PS2", False, 5); confere("reinstalado", "2 jogos", "God of War")
    if acha("Falta: BIOS do PS2", False): falhas.append("a BIOS não foi relida depois de reinstalar")
except Exception as e:  # o que deu para ver ainda sai
    falhas.append(f"parou: {e!r}"); diz(f"FALHA parou: {e!r}")
    try: foto("parou")
    except Exception: pass
log = adb("logcat", "-d", ok=False)
open(f"{SAIDA}/logcat.txt", "wb").write(log)
t = log.decode(errors="replace")
quedas = [l for l in t.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|UnsatisfiedLinkError|Process: app\.forja|ANR in app\.forja", l)]
open(f"{SAIDA}/quedas.txt", "w").write("\n".join(l for l in t.splitlines() if re.search(r" [EF] (AndroidRuntime|libc|DEBUG)\b|Forja", l))[-200000:])
diz(f"\n{len(falhas)} falha(s): {falhas}\nquedas: {quedas[:20]}")
open(f"{SAIDA}/textos.txt", "w").write("\n".join(f"{k}\t{t!r}" for t, k in sorted(VISTOS.items(), key=lambda x: x[1])))
open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
