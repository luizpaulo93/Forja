#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Passa saves de mentira entre dois celulares virtuais ligados ao mesmo tempo. Uso: teste_saves.py forja.apk saida/ serial1 serial2"""
import hashlib, os, re, struct, subprocess, sys, tempfile, time
import xml.etree.ElementTree as ET

APK, SAIDA = sys.argv[1], sys.argv[2]
PAC, RAIZ = "app.forja.emu", "/storage/emulated/0/Forja"
CARTAO = RAIZ + "/PS2/Dados/memcards/SCUS-97481.ps2"
WONDER = "010015100B514000"
os.makedirs(SAIDA, exist_ok=True)
linhas, falhas, fotos = [], [], [0]


def diz(s): print(s, flush=True); linhas.append(s)


class Celular:
    def __init__(s, serial, nome): s.serial, s.nome = serial, nome; s.w = s.h = 0
    def adb(s, *a, ok=True, t=300):
        r = subprocess.run(["adb", "-s", s.serial, *a], capture_output=True, timeout=t)
        if ok and r.returncode: raise RuntimeError(f"{s.nome} adb {a}: {r.stderr.decode()[:300]}")
        return r.stdout
    def sh(s, c, **k): return s.adb("shell", c, **k).decode(errors="replace")
    def foto(s, nome):
        fotos[0] += 1
        open(f"{SAIDA}/{fotos[0]:02d}-{s.nome}-{nome}.png", "wb").write(s.adb("exec-out", "screencap", "-p"))
    def telas(s):
        for _ in range(6):
            s.sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml >/dev/null 2>&1", ok=False)
            x = s.sh("cat /sdcard/ui.xml 2>/dev/null", ok=False)
            if x.strip().startswith("<?xml"):
                r = ET.fromstring(x[x.index("<?xml"):].strip()); fora = False
                for e in r.iter("node"):
                    if e.get("text") in ("Depois", "Agora não", "Wait"): s.toque(e); time.sleep(3); fora = True; break   # Wait: o próprio Android virtual demorou a responder
                if not fora and any(e.get("text") == "Do APK até o jogo aberto" for e in r.iter("node")): s.sh("input keyevent 4"); time.sleep(3); fora = True
                if not fora: return r
            time.sleep(2)
        return ET.Element("vazio")
    def toque(s, e):
        a = list(map(int, re.findall(r"\d+", e.get("bounds")))); s.sh(f"input tap {(a[0] + a[2]) // 2} {(a[1] + a[3]) // 2}")
    def textos(s): return [t for e in s.telas().iter("node") for t in (e.get("text"), e.get("content-desc")) if t]
    def toca(s, alvo, rola=True, espera=3):
        for _ in range(10 if rola else 1):
            for e in s.telas().iter("node"):
                if any(re.fullmatch(alvo, t or "", re.S) for t in (e.get("text"), e.get("content-desc"))):
                    a = list(map(int, re.findall(r"\d+", e.get("bounds"))))
                    if a[3] > a[1] and (not rola or a[3] < s.h * 0.94): s.toque(e); time.sleep(espera); return True
            if rola: s.sh(f"input swipe {s.w // 2} {int(s.h * .7)} {s.w // 2} {int(s.h * .4)} 300"); time.sleep(1)
        falhas.append(f"{s.nome}: não achei {alvo}"); diz(f"FALHA {s.nome}: não achei '{alvo}'; na tela: {s.textos()[:40]}"); s.foto("nao-achei"); return False
    def confere(s, nome, *alvos):
        s.foto(nome); t = "\n".join(s.textos())
        for a in alvos: certo(f"{s.nome}/{nome}: {a}", re.search(a, t, re.I) is not None)
        diz(f"      na tela: {t.splitlines()[:50]}")
    def poe(s, caminho, dados, hora=None):
        with tempfile.NamedTemporaryFile(delete=False) as f: f.write(dados)
        s.sh(f"mkdir -p '{os.path.dirname(caminho)}'"); s.adb("push", f.name, caminho); os.unlink(f.name)
        if hora: s.sh(f"touch -d {time.strftime('%Y-%m-%dT%H:%M:%SZ', time.gmtime(hora))} '{caminho}'")
    def sha(s, caminho): return s.sh(f"sha256sum '{caminho}' 2>/dev/null", ok=False).split(" ")[0].strip()
    def abre(s, espera=14): s.sh(f"am force-stop {PAC}"); s.sh(f"am start -W -n {PAC}/dev.peanuts.app.MainActivity", ok=False); time.sleep(espera)
    def instala(s):
        s.w, s.h = map(int, re.findall(r"(\d+)x(\d+)", s.sh("wm size"))[-1])
        diz(f"{s.nome}: {s.w}x{s.h} " + s.adb("install", "-r", APK, t=600).decode().strip())
        s.sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; cmd uimode night yes; settings put global hide_error_dialogs 1; settings put secure immersive_mode_confirmations confirmed", ok=False)
        s.sh(f"cmd locale set-app-locales {PAC} --locales pt-BR", ok=False)
        s.sh(f"appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    def saves(s): return s.toca(r"Ajustes \(X\)", False, 4) and s.toca("Saves", True, 6)
    def zips(s, d=RAIZ): return [x for x in s.sh(f"ls {d}", ok=False).split("\n") if x.strip().startswith("savesforja")]


def certo(o_que, bom):
    diz(f"{'ok   ' if bom else 'FALHA'} {o_que}")
    if not bom: falhas.append(o_que)
    return bom


def le(b, o, v): b[o:o + 4] = struct.pack("<I", v)


def iso(boot):
    e = os.urandom(5003); d = bytearray((32 + len(e) // 2048 + 1) * 2048); p = 16 * 2048
    d[p:p + 6] = b"\x01CD001"; le(d, p + 158, 20); le(d, p + 166, 2048)
    cnf = f"BOOT2 = cdrom0:\\{boot};1\r\nVER = 1.00\r\n".encode(); o = 20 * 2048
    for nome, lba, tam, dir_ in (("\0", 20, 2048, 1), ("\1", 20, 2048, 1), ("SYSTEM.CNF;1", 24, len(cnf), 0), (boot + ";1", 30, len(e), 0)):
        k = 33 + len(nome) + (len(nome) % 2 == 0)
        d[o] = k; le(d, o + 2, lba); le(d, o + 10, tam); d[o + 25] = 2 * dir_; d[o + 32] = len(nome); d[o + 33:o + 33 + len(nome)] = nome.encode("latin1"); o += k
    d[24 * 2048:24 * 2048 + len(cnf)] = cnf; d[30 * 2048:30 * 2048 + len(e)] = e
    return bytes(d)


def cartao(saves, texto):
    """Um cartão de memória formatado, com o número de saves e um conteúdo que muda"""
    b = bytearray(b"\xff" * (16384 * 528)); b[0:512] = bytes(512)
    b[0:35] = b"Sony PS2 Memory Card Format 1.2.0.0"; b[0x28:0x2C] = struct.pack("<HH", 512, 2); le(b, 0x30, 8192); le(b, 0x34, 0x29); le(b, 0x3C, 0)
    o = 0x29 * 2 * 528; b[o:o + 512] = bytes(512); b[o:o + 2] = b"\x27\x84"; le(b, o + 4, 2 + saves); b[o + 0x40] = ord(".")
    t = texto.encode(); b[2000000:2000000 + len(t)] = t
    return bytes(b)


def sha(b): return hashlib.sha256(b).hexdigest()


try:
    a, b = Celular(sys.argv[3], "celular"), Celular(sys.argv[4], "tablet")
    agora = int(time.time())
    c1, c2, c3, branco = cartao(2, "fase 1"), cartao(2, "fase 2"), cartao(3, "fase 3, no tablet"), cartao(0, "")
    for x in (a, b):
        x.instala()
        x.abre(10)
        x.poe(f"{RAIZ}/PS2/Jogos/Jogo de teste.iso", iso("SCUS_974.81"))
        x.sh(f"mkdir -p {RAIZ}/Sistema {RAIZ}/Switch/Jogos"); x.adb("push", "mentira/novas.keys", RAIZ + "/Sistema/prod.keys"); x.adb("push", "mentira/fw", RAIZ + "/Sistema/Firmware.23.6.0")
        for f in sorted(os.listdir("mentira/jogo")): x.adb("push", "mentira/jogo/" + f, RAIZ + "/Switch/Jogos/")
    a.poe(f"{RAIZ}/PS2/Jogos/Outro.iso", iso("SLUS_212.05"))   # só no celular
    b.poe(CARTAO, branco, agora)   # um cartão em branco, mais novo que qualquer save: não pode ganhar
    a.poe(CARTAO, c1, agora - 7200); a.poe(CARTAO.replace("SCUS-97481", "SLUS-21205"), cartao(1, "outro jogo"), agora - 7000)
    a.abre(30); a.abre(20)
    pj = a.sh(f"ls -d {RAIZ}/Switch/Por*/*{WONDER}* 2>/dev/null", ok=False).strip().split("\n")[0]
    diz("pasta do Wonder: " + pj)
    if certo("celular: a pasta do jogo de Switch existe", bool(pj)):
        a.poe(pj + "/Saves/dados/progresso.sav", b"mundo 1" * 100, agora - 3600); a.sh(f"mkdir -p '{pj}/Saves/vazia'")
    a.abre(20); a.saves(); a.confere("saves", "Criar arquivo de saves", "Sincronizar sozinho", "God of War", "1 save guardado")
    a.poe(CARTAO, c2, agora - 600)
    a.abre(20); a.saves(); a.confere("saves-2", "2 saves guardados")
    if a.toca("God of War.*", True, 5): a.confere("historia", "no jogo agora", "Cartão de memória")
    a.sh("input keyevent 4"); time.sleep(2)
    # o ponto exato: um mais novo que o cartão aparece na página do jogo e no cartão Continuar; um mais velho não
    PONTO = f"{RAIZ}/PS2/Dados/sstates/SCUS-97481 (2F123FD8).autosave.p2s"; a.sh(f"mkdir -p {RAIZ}/PS2/Dados/sstates")
    a.poe(PONTO, b"ponto de mentira" * 500, agora - 60); a.abre(14); a.toca("God of War II, PlayStation 2", True, 4); a.confere("ponto-exato", "Continuar de onde parou", "Abrir pelo save do jogo", "Ponto guardado")
    a.poe(PONTO, b"ponto de mentira" * 500, agora - 90000); a.abre(14); a.toca("God of War II, PlayStation 2", True, 4); certo("celular: um ponto mais velho que o save não é oferecido", not any("Continuar de onde parou" in t for t in a.textos())); a.foto("ponto-velho")
    a.poe(PONTO, b"ponto de mentira" * 500, agora - 60); a.abre(20); a.saves()
    if a.toca("Criar arquivo de saves", True, 12): a.confere("arquivo", "Arquivo de saves pronto", r"savesforja-\d{4}-\d\d-\d\d_\d\d-\d\d\.zip", "Compartilhar"); a.toca("Fechar", False)
    z = a.zips(); certo(f"um arquivo só na pasta Forja: {z}", len(z) == 1)
    a.adb("pull", f"{RAIZ}/{z[0].strip()}", "levar.zip"); diz("no arquivo: " + str([x for x in subprocess.run(["unzip", "-l", "levar.zip"], capture_output=True, text=True).stdout.split("\n") if x.strip()][:40]))
    # no outro aparelho: primeiro um arquivo estragado, depois o certo com o nome que o Android dá a uma cópia
    d = open("levar.zip", "rb").read()
    b.poe("/sdcard/Download/savesforja-2026-01-01_00-00.zip", d[:len(d) // 2])
    b.abre(30); certo("tablet: um arquivo estragado não muda o jogo", b.sha(CARTAO) == sha(branco))
    b.poe("/sdcard/Download/savesforja-2026-12-28_14-47 (1).zip", d)
    b.abre(35); b.foto("chegou")
    certo("tablet: o save mais recente do PS2 entrou sozinho", b.sha(CARTAO) == sha(c2))
    pb = b.sh(f"ls -d {RAIZ}/Switch/Por*/*{WONDER}* 2>/dev/null", ok=False).strip().split("\n")[0]
    certo("tablet: o save do Switch entrou", b.sha(pb + "/Saves/dados/progresso.sav") == sha(b"mundo 1" * 100))
    certo("tablet: a pasta vazia do save veio junto", "vazia" in b.sh(f"ls '{pb}/Saves'", ok=False) and ".forja" not in b.sh(f"ls -A '{pb}/Saves/vazia'", ok=False))
    b.saves(); b.confere("saves", "God of War", "3 saves guardados", "jogos que não estão neste aparelho")
    certo("tablet: não mostra o jogo que não está nele", not re.search("SLUS-21205|Outro", "\n".join(b.textos())))
    # joga no tablet e volta; no celular alguém também jogou, antes: o do tablet vale e o outro fica guardado
    b.poe(CARTAO, c3, agora + 60 if agora + 60 < time.time() else int(time.time()) - 5)
    a.poe(CARTAO, cartao(2, "fase 2 e meia"), agora - 300)
    b.abre(20); b.saves()
    if b.toca("Criar arquivo de saves", True, 12): b.toca("Fechar", False)
    z = b.zips(); b.adb("pull", f"{RAIZ}/{z[-1].strip()}", "volta.zip")
    a.adb("push", "volta.zip", "/sdcard/Download/" + z[-1].strip())
    a.abre(35); a.foto("voltou")
    certo("celular: ficou com o save do tablet, o mais recente", a.sha(CARTAO) == sha(c3))
    certo("celular: a cópia na pasta do jogo também", a.sh(f"cat {RAIZ}/PS2/Por*/*SCUS-97481*/Saves/Cartao*.ps2 | sha256sum", ok=False).split(" ")[0] == sha(c3))
    a.saves(); a.confere("saves-4", "5 saves guardados")
    # voltar ao primeiro de todos
    if a.toca("God of War.*", True, 5):
        a.confere("historia-4", "no jogo agora")
        linhas_ = [e for e in a.telas().iter("node") if re.search(r", em .*", e.get("content-desc") or "") and "no jogo agora" not in e.get("content-desc")]
        if certo("celular: a lista tem os outros saves", len(linhas_) >= 3):
            a.toque(linhas_[2]); time.sleep(3); a.confere("voltar", "Voltar para este save", "Apagar")
            a.toca("Voltar para este save", False, 8); a.confere("voltou-ao-antigo", "Você voltou para este save")
            certo("celular: o save antigo está no jogo", a.sha(CARTAO) == sha(c1))
            # o ponto exato ficou de fora por causa do save mais novo, e dá para voltar a ele
            linhas_ = [e for e in a.telas().iter("node") if re.search(r", em .*", e.get("content-desc") or "") and "no jogo agora" not in e.get("content-desc")]
            a.toque(linhas_[-1]); time.sleep(3); a.toca("Voltar para este save", False, 8); a.foto("ponto-de-volta")
            a.abre(14); a.toca("God of War II, PlayStation 2", True, 4); a.confere("ponto-de-volta-na-pagina", "Continuar de onde parou")
            certo("celular: voltar ao ponto não mexe no cartão", a.sha(CARTAO) == sha(c1))
    # um .zip qualquer aberto com o Forja
    subprocess.run("echo oi > oi.txt; rm -f outro.zip; zip -q outro.zip oi.txt", shell=True, check=True)
    a.adb("push", "outro.zip", "/sdcard/Download/outro.zip"); a.sh("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/outro.zip; content call --uri content://media --method scan_file --arg /storage/emulated/0/Download/outro.zip", ok=False); time.sleep(4)
    i = re.search(r"_id=(\d+)", a.sh("content query --uri content://media/external/downloads --projection _id:_display_name --where \"_display_name='outro.zip'\"", ok=False))
    if i:
        a.sh(f"am start -W --grant-read-uri-permission -a android.intent.action.VIEW -t application/zip -d content://media/external/downloads/{i.group(1)} -n {PAC}/app.forja.tela.RecebeSaves", ok=False); time.sleep(10)
        a.confere("zip-de-fora", "não é um arquivo de saves|O arquivo não entrou"); certo("celular: o save continua o mesmo", a.sha(CARTAO) == sha(c1))
    else: diz("sem id de mídia para o zip de fora")
    # com internet, o app busca sozinho a lista assinada dos kits no GitHub do Forja
    b.adb("root", ok=False); time.sleep(6); b.adb("wait-for-device")
    f = b.sh(f"cat /data/data/{PAC}/shared_prefs/pnk_feed.xml", ok=False); diz("kits: " + re.sub(r"\s+", " ", f)[:900])
    diz("kits no aparelho: " + b.sh(f"find /data/data/{PAC}/files -iname '*pnk*' | head -20", ok=False).replace("\n", "; "))
    certo("tablet: a lista de kits veio do GitHub", re.search(r'last_feed_serial" value="[1-9]', f) is not None)
    # desinstalar e instalar: a história volta da pasta Forja
    a.adb("uninstall", PAC); a.instala(); a.abre(30); a.abre(20); a.saves(); a.confere("reinstalado", "God of War", "saves guardados")
except Exception as e:
    falhas.append(f"parou: {e!r}"); diz(f"FALHA parou: {e!r}")
    for x in (a, b):
        try: x.foto("parou")
        except Exception: pass
for x in (a, b):
    try:
        t = x.adb("logcat", "-d", ok=False).decode(errors="replace")
        open(f"{SAIDA}/logcat-{x.nome}.txt", "w").write("\n".join(l for l in t.splitlines() if re.search(r"Forja|AndroidRuntime|DEBUG", l))[-300000:])
        q = [l for l in t.splitlines() if re.search(r"Process: app\.forja|ANR in app\.forja", l)]
        if q: falhas.append(f"{x.nome}: queda {q[:5]}")
    except Exception as e: diz(repr(e))
diz(f"\n{len(falhas)} falha(s): {falhas}")
open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
