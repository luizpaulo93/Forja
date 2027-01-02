#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Um, dois e quatro controles virtuais, iguais entre si, ligando e desligando com o jogo aberto: a página Controles, um jogo de Super Nintendo feito aqui, os programas de teste de
GameCube, Wii e Wii U, e o motor de PS2. Uso: teste_controles.py forja.apk saida/"""
import json, os, struct, subprocess, sys, time
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_consoles.py"), encoding="utf8").read().split("\ndef anda(")[0])
exec("PROVAS = " + open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_consoles.py"), encoding="utf8").read().split("\nPROVAS = ")[1].split("\ndef azul(")[0])
def acesos(f): return "".join(str(i + 1) for i in range(4) if min(ponto(f, 200 + i * 80, 200)) > 180)
AQUI = os.path.dirname(os.path.abspath(__file__))
_s = open(AQUI + "/teste_saves.py", encoding="utf8").read(); exec(_s[_s.index("def le(b, o, v)"):_s.index("def cartao(saves")])
_s = open(AQUI + "/teste_emulador.py", encoding="utf8").read(); exec("def bios():" + _s.split("\ndef bios():")[1].split("\n\n\n")[0])
def certo(o, bom):
    diz(("ok    " if bom else "FALHA ") + o)
    if not bom: falhas.append(o)
    return bom
A, B, X, Y, L1, R1, SELECT, START = 304, 305, 307, 308, 310, 311, 314, 315


class Pad:
    """Um controle de Xbox com cabo, feito pelo uinput. Enquanto o processo vive, ele está ligado"""
    n = 0
    def __init__(s, nome="Controle de prova"):   # os de nome Prova 1 a 4 são modelos diferentes, como quatro controles que o Android sabe distinguir
        Pad.n += 1; s.id = Pad.n; s.p = subprocess.Popen(["adb", "shell", "uinput", "-"], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        eixo = lambda c, a, b: {"code": c, "info": {"value": 0, "minimum": a, "maximum": b, "fuzz": 0, "flat": 0, "resolution": 0}}
        s.manda({"id": s.id, "command": "register", "name": nome, "vid": 0x045E, "pid": {"Prova 2": 0x02D1, "Prova 3": 0x02DD, "Prova 4": 0x02EA}.get(nome, 0x028E), "bus": "usb",
                 "configuration": [{"type": 100, "data": [1, 3]}, {"type": 101, "data": [304, 305, 307, 308, 310, 311, 314, 315, 316, 317, 318]}, {"type": 103, "data": [0, 1, 2, 3, 4, 5, 16, 17]}],
                 "abs_info": [eixo(c, -32768, 32767) for c in (0, 1, 3, 4)] + [eixo(c, 0, 255) for c in (2, 5)] + [eixo(c, -1, 1) for c in (16, 17)]}); time.sleep(3)
    def manda(s, o): s.p.stdin.write((json.dumps(o) + "\n").encode()); s.p.stdin.flush()
    def poe(s, tipo, codigo, v): s.manda({"id": s.id, "command": "inject", "events": [tipo, codigo, v, 0, 0, 0]})
    def segura(s, b): s.poe(1, b, 1)
    def larga(s, b): s.poe(1, b, 0)
    def cruz(s, y): s.poe(3, 17, y); time.sleep(.12); s.poe(3, 17, 0); time.sleep(.3)
    def toca(s, b): s.segura(b); time.sleep(.15); s.larga(b); time.sleep(.4)
    def tira(s): s.p.stdin.close(); s.p.wait(20); time.sleep(3)


def rom():
    """Um cartucho de Super Nintendo com a tela da cor de quem aperta o B: 1 vermelho, 2 verde, 3 azul e 4 rosa. Os dois últimos passam pelo adaptador de cinco jogadores"""
    c = bytearray(); marcas, saltos = {}, []
    def b(*x): c.extend(x)
    def salta(op, m): b(op, 0); saltos.append((len(c) - 1, m))
    b(0x78, 0xA9, 0x8F, 0x8D, 0x00, 0x21, 0x9C, 0x2C, 0x21, 0x9C, 0x2D, 0x21, 0x9C, 0x30, 0x21, 0x9C, 0x31, 0x21)
    b(0xA9, 0x01, 0x8D, 0x00, 0x42, 0xA9, 0x80, 0x8D, 0x01, 0x42, 0xA9, 0x0F, 0x8D, 0x00, 0x21)
    marcas["quadro"] = len(c); b(0xAD, 0x12, 0x42); salta(0x10, "quadro")          # espera o fim do quadro
    marcas["comeca"] = len(c); b(0xAD, 0x12, 0x42, 0x4A); salta(0x90, "comeca")    # a leitura automática começou
    marcas["acaba"] = len(c); b(0xAD, 0x12, 0x42, 0x4A); salta(0xB0, "acaba")      # e acabou
    b(0xA9, 0x00, 0x8D, 0x01, 0x42, 0xA9, 0x01, 0x8D, 0x16, 0x40, 0x9C, 0x16, 0x40, 0xAD, 0x17, 0x40, 0x29, 0x01, 0x85, 0x00, 0xA9, 0x80, 0x8D, 0x01, 0x42)   # o quarto, do outro lado do adaptador
    b(0xA2, 0x84, 0xA0, 0x10, 0xAD, 0x19, 0x42); salta(0x10, "n1"); b(0xA2, 0x1F, 0xA0, 0x00); marcas["n1"] = len(c)
    b(0xAD, 0x1B, 0x42); salta(0x10, "n2"); b(0xA2, 0x00, 0xA0, 0x03); marcas["n2"] = len(c)
    b(0xAD, 0x1F, 0x42); salta(0x10, "n3"); b(0xA2, 0x00, 0xA0, 0x7C); marcas["n3"] = len(c)
    b(0xA5, 0x00); salta(0xF0, "n4"); b(0xA2, 0x1F, 0xA0, 0x7C); marcas["n4"] = len(c)
    b(0x9C, 0x21, 0x21, 0x8E, 0x22, 0x21, 0x8C, 0x22, 0x21)
    marcas["sai"] = len(c); b(0xAD, 0x12, 0x42); salta(0x30, "sai"); salta(0x80, "quadro")
    for i, m in saltos: d = marcas[m] - i - 1; assert -128 <= d < 128; c[i] = d & 255
    r = bytearray(b"\xEA" * 0x8000); r[:len(c)] = c; r[0x100] = 0x40
    r[0x7FC0:0x7FD5] = b"QUATRO JOGADORES".ljust(21); r[0x7FD5:0x7FE0] = bytes((0x20, 0, 5, 0, 1, 0x33, 0, 0xFF, 0xFF, 0, 0))
    for v in range(0x7FE4, 0x8000, 2): struct.pack_into("<H", r, v, 0x8100)
    struct.pack_into("<H", r, 0x7FFC, 0x8000); s = sum(r) & 0xFFFF; struct.pack_into("<HH", r, 0x7FDC, s ^ 0xFFFF, s); return bytes(r)


def cor(nome):
    from PIL import Image
    im = Image.open(tira(nome)).convert("RGB")   # em pé, o jogo fica no alto da tela
    r, g, b = im.getpixel((im.width // 2, im.height // 2 if im.width > im.height else im.height * 23 // 100)); t = tuple(v > 100 for v in (r, g, b))
    return {(1, 0, 0): 1, (0, 1, 0): 2, (0, 0, 1): 3, (1, 0, 1): 4}.get(tuple(map(int, t)), 0), (r, g, b)
def quem(nome, pad, quer, ve=cor, b=A, espera=1.2):
    pad.segura(b); time.sleep(espera); v = ve(nome); pad.larga(b); time.sleep(.5)
    achou = v[0] if isinstance(v, tuple) else v
    return certo(f"{nome}: quem aperta é o jogador {quer} (achei {v})", achou in quer if isinstance(quer, tuple) else str(achou) == str(quer))   # sem o adaptador, o programa vê o segundo controle também onde ficaria o quarto
def muda(a, b, lado):
    from PIL import Image, ImageChops
    a, b = Image.open(a).convert("L"), Image.open(b).convert("L")
    if a.width > a.height and lado: a, b = (x.crop((0, 0, x.width * 28 // 100, x.height)) for x in (a, b))   # o menu, e não o jogo que segue ao lado
    d = ImageChops.difference(a, b).point(lambda v: 255 if v > 5 else 0); return sum(d.histogram()[255:])
def navega(nome, p, lado=False):
    """Num menu, a cruz de cada controle move a escolha, e não só a do jogador 1. Uma foto antes sem tocar em nada diz o que já muda sozinho"""
    p[0].cruz(1); time.sleep(1)   # do toque para o controle: o primeiro aperto só mostra a escolha
    for i, x in enumerate(p):
        a = tira(f"{nome}-parado-{i + 1}"); time.sleep(.6); b = tira(f"{nome}-parado-{i + 1}b"); x.cruz(1 if i % 2 == 0 else -1); time.sleep(.8); c = tira(f"{nome}-moveu-{i + 1}")
        q, m = muda(a, b, lado), muda(b, c, lado); certo(f"{nome}: o controle {i + 1} move a escolha ({q} pontos parado, {m} movendo)", m > 1.5 * q + 400)
def inicio(p):
    """A tela inicial e uma página do app: qualquer controle anda, entra com A e volta com B"""
    recomeca(); navega("inicio", p); ajustes = lambda: any("Aparelho ou cartão SD" in x for x in textos()); p[3].toca(X); time.sleep(3); certo("inicio: o X do controle 4 abre Ajustes", ajustes()); navega("ajustes", p)
    antes = textos(); p[1].toca(A); time.sleep(3); certo("ajustes: o A do controle 2 entra", textos() != antes); foto("entrou"); p[2].toca(B); time.sleep(3); certo("ajustes: o B do controle 3 volta", ajustes()); foto("voltou")
def controles_no_log(): return [l.split("Forja   :", 1)[1][:200] for l in adb("logcat", "-d", ok=False).decode(errors="replace").splitlines() if "Forja   :" in l and ("controle" in l or "jogador" in l or "adaptador" in l)][-14:]


def abre_jogo(aba, jogo, proc, espera):
    recomeca(); toca(aba, False, 3); procura(8)
    if not toca(jogo, espera=4): return False
    toca("Jogar|Continuar de onde parou", False, espera)
    return jogo_na_tela(proc)


def pagina():
    recomeca(); sh(f"am start -n {PAC}/app.forja.tela.PaginaControles", ok=False); time.sleep(3); toca(r"Ajustes \(X\)", False, 4); confere("ajustes", "Aparelho ou cartão SD", "Controles", "Imagem e som de cada console", "Avançado")
    toca("Controles", False, 4); confere("sem-controle", "Nenhum controle ligado", "Abrir o Bluetooth")
    p = [Pad()]; confere("um-controle", "Jogador 1: Controle de prova", "Botões no automático")
    p.append(Pad()); p.append(Pad("Outro controle")); p.append(Pad()); confere("quatro-controles", "Jogador 1", "Jogador 2", "Jogador 3: Outro controle", "Jogador 4")
    certo("aperta: diz qual botão chegou, e que o segundo B volta", ve_apertar(p[2], B, "Apertou: B", "outra vez para voltar"))
    toca("Jogador 3: Outro controle", True, 3); confere("menu", "Passar a ser o jogador 1", "Corrigir um botão"); toca("Passar a ser o jogador 1", False, 3); confere("nova-ordem", "Jogador 1: Outro controle")
    toca("Jogador 1: Outro controle", True, 3); toca("Corrigir um botão", False, 3); confere("corrigir", "Aperte o botão que está errado"); p[2].toca(X); time.sleep(2); confere("corrigir-escolha", "Hoje ele é o X", "A, o de baixo"); toca("A, o de baixo", False, 3)
    confere("corrigido", "Com botões corrigidos por você"); certo("corrigido: o botão chega como A", ve_apertar(p[2], X, "Apertou: A"))
    if toca("Avançado", True, 3): sh("input swipe 540 1700 540 1100 300"); time.sleep(1); confere("quantos", "Quantos jogam juntos"); sh("input swipe 540 1700 540 700 300"); time.sleep(1); confere("quantos-mais", "Super Nintendo")
    diz(sh(f"run-as {PAC} cat files/controles/controles.txt 2>/dev/null || su 0 cat /data/data/{PAC}/files/controles/controles.txt", ok=False))
    return p


def snes(p):
    # a ordem de agora é a escolhida na página: o terceiro é o jogador 1, e o X dele virou A
    if not abre_jogo("SNES", "(?i).*quatro.*jogadores.*, Super Nintendo", "snes", 14): return
    quem("snes-escolhido", p[2], 1, b=X); quem("snes-segundo", p[0], 2); quem("snes-terceiro", p[1], 3); quem("snes-quarto", p[3], 4)
    p[2].tira(); foto("snes-caiu"); quem("snes-ainda-segundo", p[0], 2); p[2] = Pad("Outro controle"); quem("snes-voltou", p[2], 1, b=X)
    diz("\n".join(controles_no_log())); volta(); navega("snes-menu", p); toca("Sair do jogo", False, 5)
    # sozinho, um controle qualquer é o jogador 1, e o segundo entra no meio do jogo
    for x in p[1:]: x.tira()
    del p[1:]
    if not abre_jogo("SNES", "(?i).*quatro.*jogadores.*, Super Nintendo", "snes", 14): return
    quem("snes-sozinho", p[0], 1); p.append(Pad()); foto("snes-entrou"); quem("snes-entrou-segundo", p[1], (2, 4)); quem("snes-primeiro-segue", p[0], 1)
    p[0].tira(); p[1].tira(); p[1] = Pad(); p[0] = Pad(); quem("snes-os-dois-voltaram-2", p[1], 1); quem("snes-os-dois-voltaram-1", p[0], (2, 4))   # dois iguais e sem número de série, com cabo: valem na ordem em que voltam
    volta(); toca("Sair do jogo", False, 5)


def ve_apertar(pad, b, *alvos):
    """O aviso some em pouco tempo, e ler a tela demora: tenta algumas vezes. Entre elas passa mais do que o tempo do segundo B"""
    for _ in range(6):
        pad.segura(b); pad.larga(b); t = "\n".join(textos())
        if all(re.search(x, t) for x in alvos): return True
        time.sleep(2.5)
    diz(f"      na tela: {t.splitlines()[:20]}"); return False
def dolphin(p):
    for nome, aba, jogo in (("gc", "GameCube", "Quatro jogadores de GameCube, GameCube"), ("wii", "Wii", "Quatro jogadores de Wii, Wii"), ("wii-botoes", "Wii", "Quatro jogadores so com botoes, Wii")):
        # o ponteiro de quatro Wii Remotes de uma vez passa do que a biblioteca do programa de teste aguenta: com ponteiro são dois, e só com os botões, os quatro
        n = 2 if nome == "wii" else 4
        for x in p[n:]: x.tira()
        if abre_jogo(aba, jogo, "dolphin", 35):
            time.sleep(10)
            for i in range(n): quem(f"{nome}-jogador-{i + 1}", p[i], i + 1, lambda n: acesos(tira(n)))
            p[0].tira(); p[1].tira(); p[1] = Pad("Prova 2"); p[0] = Pad("Prova 1"); time.sleep(4)
            quem(f"{nome}-voltou-2", p[1], 2, lambda n: acesos(tira(n))); quem(f"{nome}-voltou-1", p[0], 1, lambda n: acesos(tira(n))); diz("\n".join(controles_no_log()))
            volta(); navega(f"{nome}-menu", p[:n], True); toca("Sair do jogo", False, 8)
        for k in range(n, 4): p[k] = Pad(f"Prova {k + 1}")


def wiiu(p):
    if not os.path.isdir(AQUI + "/prova-wiiu/saida/Quatro jogadores"): falhas.append("wiiu: a prova não compilou"); return
    if not abre_jogo("Wii U", "Quatro jogadores, Wii U", "wiiu", 45): return
    for i in range(4): quem(f"wiiu-jogador-{i + 1}", p[i], i + 1)
    p[0].tira(); p[1].tira(); p[1] = Pad("Prova 2"); p[0] = Pad("Prova 1"); time.sleep(4)
    quem("wiiu-voltou-2", p[1], 2); quem("wiiu-voltou-1", p[0], 1); diz("\n".join(controles_no_log())); volta(); navega("wiiu-menu", p); toca("Sair", False, 2); toca("Sim", False, 10)
    # um só, que não é o de antes: ele tem de ser o jogador 1, e não herdar o lugar de outro
    for x in p[1:]: x.tira()
    n = Pad("Controle novo"); p[0].tira(); p[:] = [n]
    if abre_jogo("Wii U", "Quatro jogadores, Wii U", "wiiu", 45): quem("wiiu-controle-novo", n, 1); diz("\n".join(controles_no_log())); volta(); toca("Sair", False, 2); toca("Sim", False, 10)


def ps2(p):
    recomeca(); toca("PS2", False, 5); foto("ps2-lista")
    if not toca("God of War.*, PlayStation 2", espera=4): return
    toca("Jogar", False, 25); foto("ps2-jogo"); log = lambda: adb("logcat", "-d", ok=False).decode(errors="replace")
    for x in p: x.toca(A)
    l = [x.split("ps2: ", 1)[1] for x in log().splitlines() if "Forja" in x and "ps2: " in x]; diz("\n".join(l[-20:]))
    certo("ps2: quatro controles pedem o adaptador", any("4 controles, adaptador true" in x for x in l)); t = [x for x in l if "tomada" in x]
    certo(f"ps2: cada um numa tomada: {t}", [x.rsplit(" ", 1)[1] for x in t[:4]] == ["0", "2", "3", "4"])
    volta(); navega("ps2-menu", p)


try:
    diz(adb("install", "-r", APK, t=600).decode()); W, H = map(int, re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1])
    sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global hide_error_dialogs 1; settings put secure immersive_mode_confirmations confirmed", ok=False); sh(f"cmd locale set-app-locales {PAC} --locales pt-BR", ok=False)
    sh(f"appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    J = RAIZ + "/Jogos"; sh(f"mkdir -p {J} {RAIZ}/Sistema"); recomeca(); poe(J + "/Quatro jogadores.sfc", rom()); poe(J + "/God of War.iso", iso("SCUS_973.99")); poe(RAIZ + "/Sistema/scph.bin", bios())
    for c in ("GameCube", "Wii"):
        f = f"{PROVAS}/Quatro jogadores de {c}.dol"
        if os.path.isfile(f): sh(f"mkdir -p '{D}/{c}/Jogos'"); adb("push", f, f"{D}/{c}/Jogos/")
        else: falhas.append(f"{c}: a prova não compilou")
    if os.path.isfile(f"{PROVAS}/Quatro jogadores so com botoes.dol"): adb("push", f"{PROVAS}/Quatro jogadores so com botoes.dol", f"{D}/Wii/Jogos/")
    if os.path.isdir(AQUI + "/prova-wiiu/saida/Quatro jogadores"): sh(f"mkdir -p '{D}/Wii U/Jogos'"); adb("push", AQUI + "/prova-wiiu/saida/Quatro jogadores", D + "/Wii U/Jogos/", t=300)
    p = pagina(); snes(p)
    for x in p: x.tira()
    p = [Pad(f"Prova {i + 1}") for i in range(4)]; inicio(p); dolphin(p); ps2(p); wiiu(p)
except Exception as e:
    import traceback; diz(traceback.format_exc()); falhas.append(f"parou: {e!r}")
    try: foto("parou")
    except Exception: pass
log = adb("logcat", "-d", ok=False); open(f"{SAIDA}/logcat.txt", "wb").write(log); t = log.decode(errors="replace")
quedas = [l for l in t.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|UnsatisfiedLinkError|Process: app\.forja|ANR in app\.forja", l)]
open(f"{SAIDA}/quedas.txt", "w").write("\n".join(l for l in t.splitlines() if re.search(r" [EF] (AndroidRuntime|libc|DEBUG)\b|Forja", l))[-200000:])
diz(f"\n{len(falhas)} falha(s): {falhas}\nquedas: {quedas[:20]}"); open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
