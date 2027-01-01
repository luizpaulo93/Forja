#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Quem tem o Forja 0.1.8 cheio de jogos instala o novo por cima: o que muda de lugar, o que fica, e nada se perde. Depois, tudo misturado em Forja/Jogos: nomes trocados,
duas regiões do mesmo jogo, o mesmo jogo em dois consoles e arquivos sem dono. Só arquivos de mentira. Uso: teste_mistura.py forja.apk saida/ forja-0.1.8.apk"""
import gzip, hashlib, os, re, shlex, struct, subprocess, sys, urllib.request, zipfile
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_emulador.py"), encoding="utf8").read().split("\ndef dados()")[0])
VELHO, J = sys.argv[3], f"{RAIZ}/Jogos"
CONSOLES = ("PS2", "Super Nintendo", "Nintendo 64", "Wii U", "GameCube", "Wii", "Switch")
P2, SN, N6, WU, GC, WI, SW = (f"{RAIZ}/{c}/Jogos" for c in CONSOLES)   # onde o 0.1.8 as tem
def abre(espera=12): sh(f"am force-stop {PAC}"); sh(f"am start -W -n {PAC}/dev.peanuts.app.MainActivity", ok=False); time.sleep(espera)
def certo(o, bom):
    diz(f"{'ok   ' if bom else 'FALHA'} {o}")
    if not bom: falhas.append(o)
    return bom
def baixa(u):
    for v in range(8):
        try: return urllib.request.urlopen("https://raw.githubusercontent.com/PeterLemon/" + u, timeout=60).read()
        except OSError as e: diz(f"baixar: {e!r}"); time.sleep(5 * (v + 1))
def conteudos(fora=()):
    """O que há em cada arquivo da pasta, sem os nomes: mudar de lugar não pode mudar nada disto"""
    t = sh(f"cd {RAIZ}; find . -type f -exec sha256sum {{}} +", ok=False).splitlines()
    return sorted(l.split(" ")[0] for l in t if len(l) > 64 and not re.search(r"  \./(Saves/|LEIA-ME|\S*\.nomedia)|/(LEIA-ME\.txt|nsp-direct\.tsv)$|/\.nomedia$|\.log$", l) and not any(x in l for x in fora))
def lista(d): return [x for x in sh(f"ls {shlex.quote(d)} 2>/dev/null", ok=False).splitlines() if x]
def cabeca(i, n, wii):
    b = bytearray(0x10000); b[:6] = i; struct.pack_into(">I", b, 0x18 if wii else 0x1C, 0x5D1C9EA3 if wii else 0xC2339F3D); b[0x20:0x20 + len(n)] = n; return bytes(b)
def rvz(i, n): r = bytearray(0x58); struct.pack_into(">I", r, 0, 0x52565A01); return bytes(r) + cabeca(i, n, False)
def wbfs(i, n): w = bytearray(512); struct.pack_into(">I", w, 0, 0x57424653); w[8] = 9; return bytes(w) + cabeca(i, n, True)
META = '<?xml version="1.0"?><menu><title_id type="hexBinary" length="8">%s</title_id><longname_en type="string" length="512">%s</longname_en><region type="hexBinary" length="4">00000002</region></menu>'
def vai(aba): return toca(aba, False, 4)
def ate(nome, *alvos, t=40):
    t0 = time.time()
    while time.time() - t0 < t and not all(any(re.search(a, x, re.S | re.I) for x in textos()) for a in alvos): time.sleep(3)
    confere(nome, *alvos)


def de_antes():
    global PERGUNTA, P2, SN, N6, WU, GC, WI, SW
    diz("instalar o 0.1.8: " + adb("install", "-r", VELHO, t=600).decode().strip())
    sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put secure immersive_mode_confirmations confirmed; settings put global hide_error_dialogs 1; settings put system accelerometer_rotation 0", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    abre(); sh("input keyevent 4"); time.sleep(2); abre(8)
    poe(f"{RAIZ}/Sistema/scph-teste.bin", bios())
    if os.path.isdir("mentira/jogo"):
        adb("push", "mentira/novas.keys", f"{RAIZ}/Sistema/prod.keys"); adb("push", "mentira/fw", f"{RAIZ}/Sistema/Firmware.23.6.0")
        for f in sorted(os.listdir("mentira/jogo")): adb("push", "mentira/jogo/" + f, SW + "/")
    snes = baixa("SNES/master/PPU/Mode7/Perspective/Perspective.sfc"); poe(SN + "/Minhas fitas/perspectiva.sfc", snes)
    poe(N6 + "/coordenadas.n64", baixa("N64/master/RDP/TextureCoordinates/TextureCoordinates.N64"))
    poe(P2 + "/God of War II (USA).iso", iso("SCUS_974.81")); poe(P2 + "/God of War II (Dublado PT-BR).iso", iso("SCUS_974.81")); poe(P2 + "/Meus/Carbon.iso", iso("SLUS_214.94")); poe(P2 + "/leia.txt", b"meu")
    poe(GC + "/smash.rvz", rvz(b"GALE01", b"SMASH")); poe(WI + "/kart.wbfs", wbfs(b"RMCP01", b"KART"))
    poe(WU + "/Prova/code/app.rpx", b"nada" * 200); poe(WU + "/Prova/content/x", b"x"); poe(WU + "/Prova/meta/meta.xml", (META % ("00050000F0F0F0F0", "Prova de pasta")).encode())
    poe(f"{RAIZ}/PS2/Dados/memcards/SCUS-97481.ps2", b"Sony PS2 Memory Card Format 1.2.0.0" + os.urandom(8 << 20))
    # um jogo de Switch montado sem copiar o NSP: a lista dele guarda o caminho inteiro do arquivo. E uma lista de discos com o caminho inteiro
    poe(SW + "/Montado/nsp-direct.tsv", f"format\t1\ntitle_id\t0100ABCDABCD0000\nversion\t0\nbase\t{SW}/montado-base.nsp\n".encode()); poe(SW + "/montado-base.nsp", b"PFS0" + os.urandom(3000))
    poe(f"{RAIZ}/PS2/Dados/inis/prova.ini", f"Pasta = {P2}\nOutra = /storage/emulated/0/Download\n".encode()); poe(f"{RAIZ}/DLL/Lossless.dll", b"MZ" + bytes(3000))
    abre(25); abre(20); vai("PS2"); ate("velho-ps2", "God of War II", "Need for Speed")
    # joga um pouco e muda um ajuste só de um jogo, no 0.1.8
    vai("SNES"); toca("[Pp]erspectiva, Super Nintendo", espera=4)
    if toca("Imagem", espera=3) and toca("Proporção da tela", espera=2): toca("Preencher a tela", espera=2)
    foto("velho-ajuste"); volta(); volta(); abre(10); vai("SNES"); toca("[Pp]erspectiva, Super Nintendo", espera=4); toca("Jogar", False, 14); foto("velho-jogo"); volta(); toca("Sair do jogo", espera=6)
    abre(20); poe([x for x in sh(f"ls -d '{RAIZ}/PS2/Por jogo/'*SCUS-97481*").splitlines()][0] + "/Traducoes/legenda.xdelta", b"x" * 50); abre(15)
    sh(f"cd '{P2}'; i=0; while [ $i -lt 900 ]; do echo $i > nota$i.txt; i=$((i+1)); done"); abre(15)
    antes = conteudos(("prova.ini",)); diz(f"no 0.1.8: {len(antes)} arquivos"); diz(sh(f"find {RAIZ} -type f | grep -v 'nota[0-9]' | sort"))

    PERGUNTA = True
    diz("instalar o novo por cima: " + adb("install", "-r", APK, t=600).decode().strip()); sh(f"am start -W -n {PAC}/dev.peanuts.app.MainActivity", ok=False); time.sleep(2); foto("arrumando"); time.sleep(26)
    diz(sh("logcat -d -s Forja | grep -i arruma", ok=False)); v = sorted(sh(f"ls {RAIZ}").splitlines()); certo(f"à vista em Forja só as três: {v}", v == ["Adicionar funções", "Jogos", "Saves", "Sistema"])
    P2, SN, N6, WU, GC, WI, SW = (f"{D}/{c}/Jogos" for c in CONSOLES)
    x = sh(f"cat '{SW}/Montado/nsp-direct.tsv'", ok=False); certo("o jogo montado acha o arquivo dele no lugar novo", f"base\t{SW}/montado-base.nsp" in x); certo("o ajuste do motor fala do lugar novo", sh(f"cat '{D}/PS2/Dados/inis/prova.ini'", ok=False) == f"Pasta = {P2}\nOutra = /storage/emulated/0/Download\n")
    certo("a DLL foi para Sistema", "Lossless.dll" in lista(RAIZ + "/Sistema"))
    adb("root", ok=False); time.sleep(5); adb("wait-for-device"); x = sh(f"cd /data/data/{PAC}; grep -rlE 'Forja.{{1,2}}(PS2|Switch|Wii|GameCube|Nintendo 64|Super Nintendo|DLL)' shared_prefs files 2>/dev/null | head -20", ok=False).strip(); certo(f"nada guardado no app fala do lugar antigo: {x}", not x); adb("unroot", ok=False); time.sleep(5); adb("wait-for-device")
    ate("oferta", "Juntar os jogos numa pasta só", "Levar agora", "Vai para Forja/Jogos", "Nada é copiado nem apagado", "PS2: \\d+ itens")
    sh("input swipe 540 1700 540 900 300"); time.sleep(1); foto("oferta-mais"); diz(f"      {textos()}")
    toca("Agora não", False, 4); certo("Agora não: nada mudou de lugar", not lista(J)); certo("nada se perdeu na arrumação", conteudos(("Saves antigos", "prova.ini")) == antes)
    abre(20); certo("a pergunta não volta sozinha", not any("Juntar os jogos" in t for t in textos())); vai("PS2"); ate("sem-levar", "God of War II", "Need for Speed"); vai("SNES")
    # pelos ajustes, e o app fechado no meio
    vai("Switch"); toca(r"Ajustes \(X\)", False, 5)
    toca("Avançado", espera=3)
    if toca("Levar os jogos para Forja/Jogos", espera=6):
        ate("pelos-ajustes", "Levar agora"); toca("Levar agora", False, 1); sh(f"am force-stop {PAC}"); m = len(lista(J)); diz(f"fechado no meio: {m} em Jogos, {len(lista(P2))} ainda em PS2/Jogos"); foto("no-meio")
        certo("fechado no meio: todos os arquivos continuam em algum lugar", conteudos(("Saves antigos", "prova.ini")) == antes)
        abre(45)
    sobra = {c: lista(d) for c, d in (("PS2", P2), ("SNES", SN), ("N64", N6), ("Wii U", WU), ("GameCube", GC), ("Wii", WI), ("Switch", SW))}; diz(f"nas pastas antigas: {sobra}"); diz(sh(f"find {J} -maxdepth 2 | grep -v 'nota[0-9]' | sort"))
    certo("levado: nenhum arquivo se perdeu nem mudou", conteudos(("Saves antigos", "prova.ini")) == antes)
    certo("levado: as pastas antigas ficaram vazias", not any(v for k, v in sobra.items() if k != "Switch") and set(sobra["Switch"]) <= {"Montado", "montado-base.nsp"})
    PERGUNTA = False; vai("Todos"); ate("levado-todos", "God of War II"); vai("SNES"); ate("levado-snes", "^1 jogo$", "[Pp]erspectiva")
    toca("[Pp]erspectiva, Super Nintendo", espera=4); confere("levado-pagina", "Continuar de onde parou"); toca("Imagem", espera=3); confere("levado-ajuste", "Preencher a tela"); volta(); volta()
    abre(10); vai("SNES"); toca("[Pp]erspectiva, Super Nintendo", espera=4); toca("Continuar de onde parou", False, 14); foto("levado-jogo"); certo("o jogo abre da pasta nova", bool(sh(f"pidof {PAC}:snes", ok=False).strip())); volta(); toca("Sair do jogo", espera=6)
    abre(10); vai("PS2"); ate("levado-ps2", "^2 jogos$"); toca("God of War II, PlayStation 2", espera=4); confere("levado-ps2-pagina", "Versão"); toca("O que abre no Jogar", espera=3); confere("levado-ps2-versao", "Original", "Dublado"); diz(f"      {textos()[:40]}"); volta()
    abre(10)
    for aba, n in (("N64", "[Cc]oordenadas|Texture"), ("Wii U", "Prova de pasta"), ("GameCube", "Smash"), ("Wii", "Mario Kart")): vai(aba); ate("levado-" + aba.lower().replace(" ", ""), n)
    if os.path.isdir("mentira/jogo"): vai("Switch"); ate("levado-switch", "Super Mario Bros")
    sh(f"cd {J}; rm -f nota*.txt")


def misturado():
    """Tudo na mesma pasta, com nomes que enganam. Cada arquivo tem de ir para o jogo certo, ou esperar a pessoa"""
    global PERGUNTA
    poe(J + "/Need for Speed (nome errado).iso", iso("SLUS_211.34")); poe(J + "/re4.rvz", rvz(b"G4BE08", b"RE4"))          # Resident Evil 4, com nome de outro no PS2, e no GameCube
    poe(J + "/okami usa.iso", iso("SLUS_211.15")); poe(J + "/okami europa.iso", iso("SLES_544.39"))                         # duas regiões
    poe(J + "/coisas/Traducao SLUS-21134.xdelta", b"a" * 60); poe(J + "/Resident Evil 4 PT-BR.xdelta", b"b" * 60); poe(J + "/Resident Evil 4 GameCube legenda.xdelta", b"c" * 60)
    poe(J + "/Okami legendado.xdelta", b"d" * 60); poe(J + "/patch.ips", b"PATCHEOF"); poe(J + "/60fps.pnach", b"gametitle=Okami (SLUS-21115)\npatch=1\n"); poe(J + "/scph1.bin", bios())
    with zipfile.ZipFile("x.zip", "w") as z: z.writestr("Load/Textures/G4BE08/a.png", b"x")
    adb("push", "x.zip", J + "/texturas.zip"); poe(J + "/programa.exe", b"x")
    poe(J + "/upd/code/app.rpx", b"nada"); poe(J + "/upd/content/x", b"x"); poe(J + "/upd/meta/meta.xml", (META % ("0005000EF0F0F0F0", "Prova de pasta")).encode())
    sh(f"touch -d 2026-01-02T03:04:05 {J}/* {J}/*/*"); abre(35); vai("Todos"); ate("misturado", "Resident Evil 4", "Okami")
    ate("perguntas", "patch.ips", "Toque para escolher o jogo", t=60); arv = sh(f"cd {RAIZ}; find . -path '*Por jogo*' -type f; find ./Jogos | sort"); diz(arv)
    tem = lambda *p: any(all(x in l for x in p) for l in arv.splitlines())
    certo("pelo código no nome: PS2", tem("PS2/Por jogo", "SLUS-21134", "Traducao SLUS-21134.xdelta")); certo("pelo console no nome: GameCube", tem("GameCube/Por jogo", "G4BE08", "legenda.xdelta"))
    certo("o mesmo jogo em dois consoles: pergunta", tem("Jogos/Resident Evil 4 PT-BR.xdelta")); certo("duas regiões: pergunta", tem("Jogos/Okami legendado.xdelta")); certo("sem dono: pergunta", tem("Jogos/patch.ips"))
    certo("pelo que está dentro: pnach do Okami americano", tem("SLUS-21115", "60fps.pnach")); certo("pelo que está dentro do ZIP: texturas do GameCube", tem("GameCube/Por jogo", "G4BE08", "Texturas"))
    certo("atualização de Wii U", tem("Wii U/Por jogo", "F0F0F0F0", "Updates")); certo("o que não serve fica", tem("Jogos/programa.exe"))
    vai("PS2"); ate("misturado-ps2", "Resident Evil 4", "Okami"); vai("GameCube"); ate("misturado-gamecube", "Resident Evil 4"); vai("Wii U"); ate("misturado-wiiu", "Prova de pasta")
    # a pessoa escolhe
    vai("Todos"); sh("input swipe 540 700 540 1900 200")
    PERGUNTA = True
    if toca("Okami legendado.xdelta", espera=4):
        confere("escolher", "De que jogo é Okami legendado.xdelta", "Okami · PS2 · americano, SLUS-21115 · parecido", "Okami · PS2 · europeu, SLES-54439", "Não perguntar mais"); toca(r"Okami · PS2 · europeu.*", False, 8); foto("escolhido")
        certo("escolhido: foi para o jogo", "SLES-54439" in sh(f"find '{D}/PS2/Por jogo' -name 'Okami leg*'"))
    if toca("patch.ips", espera=4): toca("Não perguntar mais", False, 4); abre(20); vai("Todos"); foto("calado"); certo("Não perguntar mais: não volta a perguntar", not any(t == "patch.ips" for t in textos()) and "patch.ips" in lista(J))
    PERGUNTA = False; toca("Atualizar", False, 12); foto("atualizar"); diz(f"      {textos()[:80]}"); t = list(textos())
    for _ in range(4): sh("input swipe 540 1500 540 800 300"); time.sleep(1); t += textos()
    foto("atualizar-mais"); certo("Atualizar diz o que não entrou", any("programa.exe" in x for x in t)); certo("a BIOS em Jogos: diz onde pôr", any("Forja/Sistema" in x for x in t))


try:
    de_antes(); misturado()
except Exception as e:
    falhas.append(f"parou: {e!r}"); diz(f"FALHA parou: {e!r}")
    try: foto("parou")
    except Exception: pass
t = adb("logcat", "-d", ok=False).decode(errors="replace"); open(f"{SAIDA}/logcat.txt", "w").write(t)
quedas = [l for l in t.splitlines() if re.search(r"Process: app\.forja", l)]
for l in quedas: falhas.append(l[-60:])
diz(f"\n{len(falhas)} falha(s): {falhas}\nquedas: {quedas[:20]}")
open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
