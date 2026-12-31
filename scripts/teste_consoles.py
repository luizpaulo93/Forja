#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Super Nintendo, Nintendo 64, Wii U, GameCube, Wii, PSP e PS Vita num emulador de Android, com programas de teste livres (github.com/PeterLemon), nenhum jogo de verdade. Abre cada um,
joga, sai e vê se volta ao mesmo ponto. Uso: teste_consoles.py forja.apk saida/"""
import gzip, io, os, sys, urllib.request, zipfile
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_emulador.py"), encoding="utf8").read().split("\ndef le(b, o, v)")[0].replace("a[3] < 2150", "(a[1] + a[3]) // 2 < 2270"))   # um cartão no fim da página não sobe mais
from subprocess import run

BASE = {"snes": "https://raw.githubusercontent.com/PeterLemon/SNES/master/", "n64": "https://raw.githubusercontent.com/PeterLemon/N64/master/"}
def baixa(c, p):
    for vez in range(8):   # o GitHub às vezes responde 503 a muitos pedidos juntos
        try: return urllib.request.urlopen(BASE[c] + p, timeout=60).read()
        except OSError as e: diz(f"baixar {p}: {e!r}"); time.sleep(5 * (vez + 1))
    raise RuntimeError("não deu para baixar " + p)
def poe(caminho, dados):
    open("/tmp/x", "wb").write(dados); adb("push", "/tmp/x", caminho)
def volta(): sh("input keyevent 4"); time.sleep(2)
def procura(espera):
    """A lista se atualiza sozinha; com ela vazia há o botão Procurar"""
    time.sleep(8)   # a lista pode surgir sozinha entre achar o botão e tocar nele
    p = acha("Procurar", False)
    if p: sh(f"input tap {p[0]} {p[1]}")
    time.sleep(espera)
def fecha_menu():
    """Volta até o painel claro do menu sair de cima do jogo: com o jogo andando, o Android às vezes não entrega os textos dele"""
    from PIL import Image, ImageStat
    for _ in range(4):
        im = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p"))).convert("L"); w, h = im.size
        if ImageStat.Stat(im.crop((int(w * .55), int(h * .6), w, int(h * .95)))).mean[0] < 120: return
        volta()
def recomeca(): sh(f"am force-stop {PAC}"); sh(f"am start -W -n {PAC}/dev.peanuts.app.MainActivity", ok=False); time.sleep(9)
def jogo_na_tela(proc):
    v = sh(f"pidof {PAC}:{proc}", ok=False).strip(); diz(f"processo :{proc} {v or 'morto'}")
    if not v: falhas.append(f"{proc}: o processo morreu")
    return bool(v)


def igual(a, b, corte=(0, 0, 1, 1)):
    """Quanto duas fotos diferem, em média por canal (0 a 255), no miolo da tela, onde não há botões. Borrada, porque a definição do cenário muda sozinha com a folga do aparelho"""
    from PIL import Image, ImageChops, ImageFilter, ImageStat
    x, y = Image.open(a).convert("RGB"), Image.open(b).convert("RGB")
    w, h = x.size; r = (int(w * corte[0]), int(h * corte[1]), int(w * corte[2]), int(h * corte[3]))
    return sum(ImageStat.Stat(ImageChops.difference(*(i.crop(r).filter(ImageFilter.GaussianBlur(6)) for i in (x, y)))).mean) / 3


def ultima(nome): return sorted(f for f in os.listdir(SAIDA) if f.endswith(f"-{nome}.png"))[-1]
def tira(nome): foto(nome); return f"{SAIDA}/{ultima(nome)}"


def anda(nome, arquivo, proc, teclas, corte):
    """Abre, mexe, sai, volta: a tela de depois é a de antes de sair, e não a do começo"""
    if not toca(arquivo, espera=4): return
    confere(nome + "-pagina", "Jogar|Continuar de onde parou", "Qualidade", "Pastas deste jogo", "Tudo numa pasta só")
    toca("Jogar", False, 14)
    if not jogo_na_tela(proc): return
    if proc == "snes":   # definição parada, para as fotos só mudarem se o jogo mudar
        volta(); toca("Qualidade", espera=2); toca("Economia: .*", espera=2)
        fecha_menu(); time.sleep(2)
    a = tira(nome + "-comeco")
    if proc == "snes": time.sleep(25); sh("input swipe 424 1776 424 1776 4000", ok=False); time.sleep(4)   # segura a direita no controle da tela, já com um ponto automático guardado: vale o da saída
    else:
        sh("input swipe 336 1522 336 1522 3000", ok=False); sh("input swipe 235 1425 235 1425 2000", ok=False); time.sleep(1)   # segura a direita e a cima no controle da tela: um toque de tecla do adb dura menos que um quadro
        for _ in range(3): sh("input keyevent --longpress " + " ".join(teclas * 4)); time.sleep(.5)
    b = tira(nome + "-mexido")
    time.sleep(2); volta(); confere(nome + "-menu", "Voltar ao jogo", "Velocidade do jogo", "Sair do jogo")
    if not acha("Qualidade"): falhas.append(nome + "-menu: sem Qualidade, nem rolando")
    fecha_menu(); time.sleep(1); volta(); time.sleep(1)   # abre de novo, no alto: puxar o menu para baixo o fecha
    toca("Sair do jogo", espera=5)
    confere(nome + "-saiu", "Continuar de onde parou")
    toca("Continuar de onde parou", False, 12); jogo_na_tela(proc)
    c = tira(nome + "-voltou")
    ac, bc, ab = igual(a, c, corte), igual(b, c, corte), igual(a, b, corte)
    diz(f"{nome}: começo x mexido {ab:.1f}, mexido x voltou {bc:.1f}, começo x voltou {ac:.1f}")
    if ab < .05: falhas.append(f"{nome}: o jogo não andou, a prova não vale")
    if not (bc < ac * .5): falhas.append(f"{nome}: não voltou ao mesmo ponto")
    # o app encerrado de repente, sem aviso: volta ao último ponto guardado
    sh("input keyevent 3"); time.sleep(3)
    sh(f"am kill {PAC}; kill -9 $(pidof {PAC}:{proc})", ok=False); recomeca()
    return b


PROVA = os.path.join(os.path.dirname(os.path.abspath(__file__)), "prova-wiiu/saida/Prova do Forja")
def conta(f):
    """Em que quadro a prova do Wii U está: ela pinta a tela com a conta, um dígito hexadecimal por cor. -1 se não der para ler, ou se o arquivo aberto se perdeu"""
    from PIL import Image
    im = Image.open(f).convert("RGB").resize((200, 200), Image.NEAREST)
    for n, c in sorted(im.getcolors(40000), reverse=True)[:6]:
        if n > 1500 and all(5 <= x % 16 <= 11 for x in c): return (c[0] >> 4 << 8) + (c[1] >> 4 << 4) + (c[2] >> 4)
    return -1


def efeitos_wiiu():
    """O Mario Kart 8 espera cada efeito ficar pronto, para nada sumir da tela; os outros jogos ficam como estavam. A mesma prova, com o número dele, e o que o motor recebeu, lido do registro"""
    import shutil
    d = "corrida/Prova de corrida"; shutil.rmtree("corrida", ignore_errors=True); shutil.copytree(PROVA, d); n = 0
    for f in ("code/app.xml", "meta/meta.xml"):
        t = open(f"{d}/{f}", encoding="utf-8").read(); u = re.sub(r"(<title_id[^>]*>)[^<]*", r"\g<1>000500001010EC00", t); n += t != u
        open(f"{d}/{f}", "w", encoding="utf-8").write(re.sub(r"(<longname_\w+[^>]*>)[^<]+", r"\g<1>Prova de corrida", u))
    if n != 2: falhas.append(f"wiiu-efeitos: o número do jogo entrou em {n} arquivos, o teste não vale")
    adb("push", d, RAIZ + "/Wii U/Jogos/", t=300)
    def motor(nome, quer):
        le = lambda: re.findall(r"wiiu: abrindo .*efeitos em segundo plano (\w+)", open(f"{SAIDA}/logcat.txt", errors="replace").read())
        antes = len(le()); toca("Jogar|Continuar de onde parou", True, 30); jogo_na_tela("wiiu"); foto("wiiu-efeitos-" + nome); recomeca(); l = le()[antes:]
        diz(f"wiiu-efeitos, {nome}: o motor recebeu {l[-1:]}, esperado {quer}")
        if l[-1:] != [quer]: falhas.append(f"wiiu-efeitos, {nome}: o motor recebeu {l[-1:]}")
    def pagina(jogo): recomeca(); toca("Wii U", False, 3); procura(12); return toca(jogo + ", Wii U", espera=4)
    if pagina("Prova de corrida"): motor("corrida", "false")
    if pagina("Prova do Forja"): motor("outro-jogo", "true")
    # a escolha da pessoa vale mais, só naquele jogo
    if pagina("Prova de corrida"):
        toca("Desempenho", espera=3); foto("wiiu-efeitos-ajuste"); diz(f"      ajustes: {textos()[:40]}"); toca("Preparar os efeitos em segundo plano", espera=2); foto("wiiu-efeitos-ligado"); volta(); time.sleep(2)
        motor("corrida-ligada", "true")
    if pagina("Prova do Forja"): motor("outro-jogo-depois", "true")


def imagem_wiiu():
    """Uma imagem que o jogo pinta uma vez só (prova-wiiu/imagem.c): fica na tela quando a resolução muda sozinha e quando o jogo volta de onde parou"""
    from PIL import Image
    d = os.path.join(os.path.dirname(PROVA), "Prova de imagem")
    if not os.path.isdir(d): falhas.append("wiiu-imagem: a prova não compilou"); return
    adb("push", d, RAIZ + "/Wii U/Jogos/", t=300)
    def cores(nome):
        im = Image.open(tira(nome)).convert("RGB").resize((200, 200), Image.NEAREST); t = im.getcolors(40000)
        perto = lambda *q: round(sum(n for n, c in t if all(abs(a - b) < 26 for a, b in zip(c, q))) / 40000, 2)
        return perto(255, 128, 0), perto(255, 255, 0)
    le = lambda r: [l.split("): ")[-1].strip() for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r, l)]
    recomeca(); toca("Wii U", False, 3); procura(12)
    if not toca("Prova de imagem, Wii U", espera=4): return
    n = len(le("DRS: switched")); toca("Jogar|Continuar de onde parou", False, 30); serie = []
    if not jogo_na_tela("wiiu"): return
    for k in range(9): serie.append(cores(f"wiiu-imagem-{k}")); time.sleep(4)
    trocas = le("DRS: switched")[n:]; diz(f"wiiu-imagem: parte laranja e parte amarela da tela {serie}; trocas de resolução {trocas}")
    if not trocas: falhas.append("wiiu-imagem: a resolução não mudou, essa parte do teste não vale")
    if serie[-1][0] < .1: falhas.append("wiiu-imagem: a imagem sumiu com a resolução que muda sozinha")
    n = len(le("GPU images kept")); volta(); time.sleep(1); toca("Sair", False, 2); toca("Sim", False, 25)
    recomeca(); toca("Wii U", False, 3); toca("Prova de imagem, Wii U", espera=4); toca("Continuar de onde parou", False, 5); serie = []
    for k in range(12): serie.append(cores(f"wiiu-imagem-volta-{k}")); time.sleep(4)
    jogo_na_tela("wiiu"); diz(f"wiiu-imagem, ao voltar: {serie}; {le('GPU images kept')[n:]} {le('GPU images back')} {le('SaveState: loaded slot')[-1:]}")
    if serie[-1][0] < .1: falhas.append("wiiu-imagem: a imagem sumiu ao voltar de onde parou")
    recomeca()


def queda_wiiu():
    """O Wii U é experimental: ele cai no meio do jogo, e o Forja, os outros consoles e os saves ficam como estavam"""
    p = baixa("snes", "PPU/Mode7/Perspective/Perspective.sfc"); poe(RAIZ + "/Super Nintendo/Jogos/perspectiva.sfc", p)
    sh("settings put global hide_error_dialogs 1", ok=False)
    recomeca(); toca("SNES", False, 3); procura(8)
    if toca("[Pp]erspectiva, Super Nintendo", espera=4): toca("Jogar", False, 10); jogo_na_tela("snes"); volta(); toca("Sair do jogo", espera=6)
    recomeca(); toca("Wii U", False, 3); confere("wiiu-aviso-lista", "Wii U é experimental", "O jogo pode fechar sozinho no meio")
    toca("Prova do Forja, Wii U", espera=4); confere("wiiu-aviso-pagina", "Wii U é experimental"); time.sleep(6)
    soma = lambda: sh(f"cd '{RAIZ}' && find . -type f -path '*Saves*' -exec md5sum {{}} +; find . -type f -name '*.fsst' -exec md5sum {{}} +", ok=False)
    app = sh(f"pidof {PAC}", ok=False).strip(); toca("Jogar|Continuar de onde parou", False, 30)
    if not jogo_na_tela("wiiu"): return
    antes = soma(); sh(f"am crash $(pidof {PAC}:wiiu)", ok=False); time.sleep(2.5); foto("wiiu-queda-aviso"); time.sleep(3)
    if sh(f"pidof {PAC}:wiiu", ok=False).strip(): falhas.append("wiiu-queda: o processo não caiu, o teste não vale")
    depois, app2 = soma(), sh(f"pidof {PAC}", ok=False).strip(); diz(f"wiiu-queda: Forja {app} e depois {app2}; {len(antes.splitlines())} arquivos de save antes, {len(depois.splitlines())} depois, iguais: {antes == depois}")
    if not antes.strip(): falhas.append("wiiu-queda: nenhum save para comparar, o teste não vale")
    if not app or app != app2: falhas.append("wiiu-queda: o Forja caiu junto")
    faltam = [l for l in antes.splitlines() if l not in depois]
    if faltam: falhas.append(f"wiiu-queda: saves mudaram: {faltam[:4]}")
    sh(f"am start -n {PAC}/dev.peanuts.app.MainActivity", ok=False); time.sleep(3); foto("wiiu-queda-volta"); diz(f"      depois da queda: {textos()[:30]}")
    recomeca(); toca("SNES", False, 3); toca("[Pp]erspectiva, Super Nintendo", espera=4); toca("Jogar|Continuar de onde parou", False, 12); jogo_na_tela("snes"); foto("wiiu-queda-snes"); volta(); toca("Sair do jogo", espera=5)
    recomeca(); toca("Wii U", False, 3); toca("Prova do Forja, Wii U", espera=4); toca("Jogar|Continuar de onde parou", False, 30); jogo_na_tela("wiiu"); foto("wiiu-queda-de-novo"); recomeca()


def wiiu():
    if not os.path.isdir(PROVA): falhas.append("wiiu: a prova não compilou"); return
    sh(f"mkdir -p '{RAIZ}/Wii U/Jogos'"); adb("push", PROVA, RAIZ + "/Wii U/Jogos/", t=300)
    recomeca(); toca("Wii U", False, 3); procura(12); confere("wiiu-lista", "Prova do Forja")
    if not toca("Prova do Forja, Wii U", espera=4): return
    confere("wiiu-pagina", "Jogar", "Qualidade", "Updates")
    toca("Jogar", False, 40)
    if not jogo_na_tela("wiiu"): return
    a = conta(tira("wiiu-comeco")); time.sleep(15); b = conta(tira("wiiu-depois"))
    diz(f"wiiu: conta {a} depois {b}")
    if not b > a >= 0: falhas.append("wiiu: a prova não anda")
    volta(); time.sleep(2); foto("wiiu-menu"); diz(f"      menu: {textos()[:60]}"); volta(); time.sleep(2)
    for vez, sair in (("inicio", "tela inicial"), ("botao", "botão Sair")):
        b = conta(tira("wiiu-antes-" + vez))
        if vez == "inicio":
            sh("input keyevent 3"); time.sleep(25); diz(sh(f"ls -l '{RAIZ}/Wii U/Dados/saveStates/'*", ok=False))
            sh(f"am kill {PAC}; kill -9 $(pidof {PAC}:wiiu)", ok=False)
        else: volta(); time.sleep(1); toca("Sair", False, 2); toca("Sim", False, 25)
        recomeca(); toca("Wii U", False, 3); toca("Prova do Forja, Wii U", espera=4); confere("wiiu-pagina-ponto", "Continuar de onde parou")
        toca("Continuar de onde parou", False, 5); serie = []
        for k in range(12): serie.append(conta(tira(f"wiiu-{vez}-{k}"))); time.sleep(4)
        jogo_na_tela("wiiu"); diz(f"wiiu, saindo por {sair}: conta antes {b}, ao voltar {serie}")
        if not (serie[-1] > serie[-2] >= b > 0): falhas.append(f"wiiu, saindo por {sair}: não voltou ao mesmo ponto")
    diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: wiiu|SaveState:", l)][-60:]))
    recomeca(); toca("Wii U", False, 3); toca(r"Ajustes \(X\)", False, 3); confere("wiiu-ajustes", "Ajustes do Wii U"); toca("Todos os ajustes do Wii U", espera=6); foto("wiiu-tudo"); diz(f"      tudo: {textos()[:60]}"); recomeca()


PROVAS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "prova-dolphin/saida")
def quadro(f):
    """Onde a imagem do jogo está na tela: o motor muda a proporção sozinho, então vale o que não é preto na linha do alto"""
    from PIL import Image
    im = Image.open(f).convert("RGB"); w, h = im.size; c = [x for x in range(0, w, 2) if max(im.getpixel((x, h // 60))) > 6]
    return im, (c[0], 0, c[-1], h) if c else (0, 0, w, h)
def ponto(f, x, y):
    """A cor de um lugar da prova de GameCube e de Wii, na medida dela (640 por 480)"""
    im, (a, b, c, d) = quadro(f); return im.getpixel((min(int(a + x * (c - a) / 640), im.width - 1), int(b + y * (d - b) / 480)))
def azul(f):
    """O meio do quadrado que a prova de Wii põe onde o ponteiro está, de 0 a 1 na imagem"""
    im, (a, b, c, d) = quadro(f); p = [(x, y) for x in range(a, c, 6) for y in range(b, d, 6) if (lambda q: q[0] < 40 and q[1] > 170 and q[2] > 225)(im.getpixel((x, y)))]
    return p and (round((sum(x for x, _ in p) / len(p) - a) / (c - a), 2), round(sum(y for _, y in p) / len(p) / d, 2))
def acesos(f): return "".join(l for i, l in enumerate("ABDC") if min(ponto(f, 200 + i * 80, 200)) > 180)
def meta(p): return f"/data/data/{PAC}/files/{p}"
def do_app(c): return sh(f"su 0 sh -c '{c}'", ok=False) or sh(f"run-as {PAC} sh -c '{c}'", ok=False)


def cabeca(id_, nome, wii):
    b = bytearray(0x10000); b[:6] = id_.encode(); struct.pack_into(">I", b, 0x18 if wii else 0x1C, 0x5D1C9EA3 if wii else 0xC2339F3D); b[0x20:0x20 + len(nome)] = nome.encode(); return bytes(b)


def dolphin(parte):
    """dolphin: a biblioteca e as telas; dolphin-gc e dolphin-wii: jogar em cada console"""
    if not os.path.isfile(PROVAS + "/Prova de Wii.dol"): falhas.append("dolphin: a prova não compilou"); return
    G, W = RAIZ + "/GameCube/Jogos", RAIZ + "/Wii/Jogos"
    recomeca(); toca("GameCube", False, 3); confere("gc-vazio", "Copie os jogos para Forja/GameCube/Jogos.*")
    adb("push", PROVAS + "/Prova de GameCube.dol", G + "/", t=300); adb("push", PROVAS + "/Prova de Wii.dol", W + "/", t=300)
    # só o começo do disco, sem jogo nenhum dentro: prova o nome e a capa
    r = bytearray(0x58); struct.pack_into(">I", r, 0, 0x52565A01); poe(G + "/a.rvz", bytes(r) + cabeca("GALE01", "SMASH", False)); w = bytearray(512); struct.pack_into(">I", w, 0, 0x57424653); w[8] = 9; poe(W + "/b.wbfs", bytes(w) + cabeca("RMCP01", "KART", True))
    recomeca(); toca("GameCube", False, 3); procura(15); confere("gc-lista", "Prova de GameCube", "Super Smash Bros. Melee", "2 jogos")
    toca("Wii", False, 3); time.sleep(5); confere("wii-lista", "Prova de Wii", "Mario Kart Wii", "2 jogos"); foto("wii-capas")
    diz("capas: " + do_app(f"ls -l {meta('capas-mais')}"))
    for nome, aba, jogo in (("gc", "GameCube", "Prova de GameCube, GameCube"), ("wii", "Wii", "Prova de Wii, Wii")):
        if parte != "dolphin-" + nome: continue
        recomeca(); toca(aba, False, 3)
        if not toca(jogo, espera=4): continue
        confere(nome + "-pagina", "Jogar", "Qualidade", "Tudo numa pasta só")
        toca("Jogar", False, 6); foto(nome + "-abrindo"); time.sleep(25)
        if not jogo_na_tela("dolphin"): diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *:|Dolphin *:| F DEBUG|E AndroidRuntime| F libc", l)][-120:])); continue
        fa = tira(nome + "-comeco"); a = conta(fa)
        for _ in range(6):   # o aparelho virtual às vezes demora para mostrar a primeira imagem
            if a >= 0: break
            time.sleep(10); fa = tira(nome + "-comeco"); a = conta(fa)
        time.sleep(12); fb = tira(nome + "-depois"); b = conta(fb)
        diz(f"{nome}: conta {a} depois {b}; acesos {acesos(fb)!r}; embaixo {[ponto(fb, x, 290) for x in (240, 320, 400)]}")
        if not b > a >= 0: falhas.append(nome + ": a prova não anda"); 
        # os botões da tela: aperta cada canto e vê o que a prova recebeu
        from PIL import Image
        L, H = Image.open(fb).size; letras = set()
        for x, y in ((.914, .77 if nome == "gc" else .79), (.822, .55) if nome == "gc" else (.90, .52)):
            p = subprocess.Popen(["adb", "shell", f"input swipe {int(L * x)} {int(H * y)} {int(L * x) + 6} {int(H * y)} 4000"]); time.sleep(2.8); f = tira(f"{nome}-toque-{int(x * 100)}-{int(y * 100)}"); p.wait()
            r = acesos(f); letras |= set(r); diz(f"      toque em {x:.2f} {y:.2f}: acesos {r!r}")
        if not {"A", "B"} <= letras: falhas.append(f"{nome}: os botões da tela não chegaram ao jogo, só {letras}")
        if nome == "wii":
            adb("emu", "sensor", "set", "acceleration", "0:0:9.81"); time.sleep(4); im, (e, _, d, _) = quadro(fb); v = []   # o aparelho deitado, como um Wii Remote parado
            for x in (.30, .65):
                X = int(e + x * (d - e)); p = subprocess.Popen(["adb", "shell", f"input swipe {X} {H // 2} {X + 4} {H // 2} 9000"]); time.sleep(7.5); f = tira(f"wii-ponteiro-{int(x * 100)}"); p.wait(); v.append(azul(f)); diz(f"      ponteiro em {x} 0.5: a prova o vê em {v[-1]}")
            if not all(v) or not .2 < v[1][0] - v[0][0] < .5: falhas.append("wii: o ponteiro não segue o dedo")
            adb("emu", "sensor", "set", "acceleration", "0:9.81:0")   # em pé de novo
        volta(); foto(nome + "-menu"); diz(f"      menu: {textos()[:60]}")
        toca("Ajustes deste jogo", False, 5); confere(nome + "-ajustes-no-jogo", "Qualidade", "Imagem", "Controle"); volta(); time.sleep(3)
        for vez in ("inicio", "botao"):
            b = conta(tira(f"{nome}-antes-{vez}"))
            if vez == "inicio":
                sh("input keyevent 3"); time.sleep(20); sh(f"am kill {PAC}; kill -9 $(pidof {PAC}:dolphin)", ok=False)
            else: volta(); toca("Sair do jogo", False, 14); foto(nome + "-saiu")
            diz(sh(f"find '{RAIZ}/GameCube/Por jogo' '{RAIZ}/Wii/Por jogo' -type f | xargs -d '\\n' ls -l", ok=False))
            sh("input keyevent 3; wm user-rotation lock 0", ok=False); time.sleep(2)   # deitado, a página não cabe no jeito de rolar do teste
            recomeca(); toca(aba, False, 3); toca(jogo, espera=4); confere(f"{nome}-pagina-{vez}", "Continuar de onde parou")
            toca("Continuar de onde parou", False, 8); serie = []
            for k in range(8): serie.append(conta(tira(f"{nome}-{vez}-{k}"))); time.sleep(4)
            jogo_na_tela("dolphin"); diz(f"{nome}, saindo por {vez}: conta antes {b}, ao voltar {serie}")
            if not (serie[-1] > serie[-2] >= b > 0): falhas.append(f"{nome}, saindo por {vez}: não voltou ao mesmo ponto")
        recomeca()
    if parte != "dolphin":
        diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: dolphin", l)][-80:])); return
    # recomeçar pelo save: a segunda abertura do zero lê o cartão de memória que a primeira gravou
    recomeca(); toca("GameCube", False, 3); toca("Prova de GameCube, GameCube", espera=4); foto("gc-pagina-save"); diz(f"      página: {textos()[:60]}")
    # um ajuste num jogo só fica nele
    toca("Imagem", espera=3); toca("Proporção da tela", espera=2); toca("Preencher a tela", espera=2); foto("gc-so-deste"); diz(do_app(f"cat {meta('mais/gamecube.json')} {meta('mais/wii.json')}"))
    recomeca(); toca("GameCube", False, 3); toca("Super Smash Bros. Melee, GameCube", espera=4); toca("Imagem", espera=3); foto("gc-outro-jogo"); l = textos(); diz(f"      outro jogo: {l[:30]}")
    if "Preencher a tela" in " ".join(l): falhas.append("dolphin: o ajuste de um jogo passou para outro")
    # as telas do motor
    recomeca(); toca("Wii", False, 3); toca(r"Ajustes \(X\)", False, 3); confere("wii-ajustes", "Ajustes do Wii"); toca("Todos os ajustes do motor", espera=7); foto("motor-tudo"); diz(f"      motor: {textos()[:60]}")
    for x in ("Gráficos", "Controles de GameCube", "Controles de Wii", "Geral"): 
        if toca(x, espera=3): foto("motor-" + x.replace(" ", "-")); diz(f"      {x}: {textos()[:40]}"); volta()
    recomeca(); toca("Wii", False, 3); toca("Prova de Wii, Wii", espera=4); toca("Todos os ajustes deste jogo", espera=6); foto("wii-motor-do-jogo"); diz(f"      do jogo: {textos()[:40]}"); volta(); toca("Trapaças e correções", espera=6); foto("wii-codigos"); diz(f"      códigos: {textos()[:40]}")
    saves_guardados("wii")
    diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: dolphin", l)][-80:])); recomeca()


def saves_guardados(console):
    """O histórico, que é o que vai para o arquivo único, tem um registro do save deste console"""
    recomeca(); time.sleep(15); l = sh(f"find '{RAIZ}/Saves/registros' | head -40", ok=False); diz("histórico de saves: " + l)
    if f"/{console}~" not in l: falhas.append(f"{console}: o save não entrou no histórico")


PSP = os.path.join(os.path.dirname(os.path.abspath(__file__)), "prova-psp/saida")
def disco_psp(codigo, titulo):
    """O começo de um disco de PSP, sem jogo nenhum dentro: só o índice e o PARAM.SFO, para provar o nome e a capa"""
    v = [("CATEGORY", "UG"), ("DISC_ID", codigo), ("TITLE", titulo)]; nomes = dados = indice = b""
    for k, x in v:
        x = x.encode() + b"\0"; m = (len(x) + 3) // 4 * 4; indice += struct.pack("<HHIII", len(nomes), 0x204, len(x), m, len(dados)); nomes += k.encode() + b"\0"; dados += x.ljust(m, b"\0")
    nomes = nomes.ljust((len(nomes) + 3) // 4 * 4, b"\0"); o = 20 + len(indice); sfo = b"\0PSF" + struct.pack("<IIII", 0x101, o, o + len(nomes), len(v)) + indice + nomes + dados
    d = bytearray(30 * 2048)
    def e(o, nm, onde, tam, pasta):
        l = 33 + len(nm) + (1 - len(nm) % 2); d[o] = l; struct.pack_into("<I", d, o + 2, onde); struct.pack_into("<I", d, o + 10, tam); d[o + 25] = 2 * pasta; d[o + 32] = len(nm); d[o + 33:o + 33 + len(nm)] = nm; return o + l
    p = 16 * 2048; d[p] = 1; d[p + 1:p + 6] = b"CD001"; struct.pack_into("<I", d, p + 80, 30); struct.pack_into("<I", d, p + 158, 20); struct.pack_into("<I", d, p + 166, 2048)
    e(e(e(20 * 2048, b"\0", 20, 2048, 1), b"\1", 20, 2048, 1), b"PSP_GAME", 21, 2048, 1); e(e(e(21 * 2048, b"\0", 21, 2048, 1), b"\1", 20, 2048, 1), b"PARAM.SFO", 23, len(sfo), 0)
    d[23 * 2048:23 * 2048 + len(sfo)] = sfo; return bytes(d)


def caixa(f):
    """Onde a imagem da prova de PSP está na foto: a cor da conta é a que mais aparece com os dígitos dela"""
    from PIL import Image
    im = Image.open(f).convert("RGB"); w, h = im.size; q = im.resize((w // 4, h // 4), Image.NEAREST)
    for n, c in sorted(q.getcolors(1 << 20), reverse=True)[:8]:
        if all(5 <= x % 16 <= 11 for x in c):
            p = [(i % q.width, i // q.width) for i, x in enumerate(q.getdata()) if x == c]; return im, (min(x for x, _ in p) * 4, min(y for _, y in p) * 4, max(x for x, _ in p) * 4 + 4, max(y for _, y in p) * 4 + 4)
    return im, None
def ponto_psp(f, x, y):
    im, c = caixa(f)
    if not c: return (0, 0, 0)
    return im.getpixel((min(int(c[0] + x * (c[2] - c[0]) / 480), im.width - 1), min(int(c[1] + y * (c[3] - c[1]) / 272), im.height - 1)))


def psp():
    """A biblioteca, jogar, os botões, voltar ao ponto exato, o save do jogo e o ajuste que fica num jogo só"""
    J = RAIZ + "/PSP/Jogos"
    recomeca(); toca("PSP", False, 3); confere("psp-vazio", "Copie os jogos para Forja/PSP/Jogos.*")
    poe(J + "/jogo.iso", disco_psp("ULUS10041", "GTA LCS")); poe(J + "/leia.zip", b"nada")
    if not os.path.isfile(PSP + "/prova.iso"): falhas.append("psp: a prova não compilou"); return
    adb("push", PSP + "/prova.iso", J + "/", t=300); adb("push", PSP + "/prova.pbp", J + "/", t=300)
    recomeca(); toca("PSP", False, 3); procura(15); confere("psp-lista", "Prova de PSP", "Prova em PBP", "Grand Theft Auto.*", "3 jogos"); diz("capas: " + do_app(f"ls -l {meta('capas-mais')}"))
    diz(sh(f"find '{RAIZ}/PSP' | sort"))
    def entra(jogo, botao, espera):
        recomeca(); toca("PSP", False, 3); return toca(jogo + ", PSP", espera=4) and toca(botao, False, espera)
    if not toca("Prova de PSP, PSP", espera=4): return
    confere("psp-pagina", "Jogar", "Qualidade", "Tudo numa pasta só"); toca("Jogar", False, 4); foto("psp-abrindo"); time.sleep(16)
    registro_do_motor = lambda: diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *:| F DEBUG|E AndroidRuntime| F libc", l)][-120:]))
    if not jogo_na_tela("psp"): registro_do_motor(); return
    fa = tira("psp-comeco"); a = conta(fa)
    for _ in range(6):
        if a >= 0: break
        time.sleep(8); fa = tira("psp-comeco"); a = conta(fa)
    time.sleep(10); fb = tira("psp-depois"); b = conta(fb); vez = ponto_psp(fb, 150, 150); diz(f"psp: conta {a} depois {b}; imagem em {caixa(fb)[1]}; abriu {vez}")
    if not b > a >= 0: falhas.append("psp: a prova não anda"); registro_do_motor()
    if not 15 < vez[1] < 45: falhas.append(f"psp: o save do jogo não foi gravado, {vez}")
    from PIL import Image
    L, H = Image.open(fb).size; vistos = set()
    for nome, x, y in (("X", .75, .852), ("círculo", .893, .787), ("direita", .335, .713), ("cima", .212, .66)):
        p = subprocess.Popen(["adb", "shell", f"input swipe {int(L * x)} {int(H * y)} {int(L * x) + 4} {int(H * y)} 4000"]); time.sleep(2.6); f = tira("psp-toque-" + nome.replace("í", "i")); p.wait()
        r = [n for i, n in enumerate(("X", "círculo", "direita", "cima")) if min(ponto_psp(f, 150 + i * 60, 90)) > 180]; vistos |= set(r); diz(f"      toque em {nome}: acesos {r}")
    if len(vistos) < 4: falhas.append(f"psp: só estes botões da tela chegaram ao jogo: {vistos}")
    volta(); confere("psp-menu", "Voltar ao jogo", "Sair do jogo")
    if not acha("Trapaças"): falhas.append("psp-menu: sem Trapaças, nem rolando")
    fecha_menu(); time.sleep(2)
    for vez in ("inicio", "botao"):
        b = conta(tira("psp-antes-" + vez))
        if vez == "inicio": sh("input keyevent 3"); time.sleep(10); sh(f"am kill {PAC}; kill -9 $(pidof {PAC}:psp)", ok=False)
        else: volta(); toca("Sair do jogo", espera=8); confere("psp-saiu", "Continuar de onde parou")
        diz(sh(f"find '{RAIZ}/PSP/Por jogo' -type f | xargs -d '\\n' ls -l", ok=False))
        entra("Prova de PSP", "Continuar de onde parou", 8); serie = []
        for k in range(6): serie.append(conta(tira(f"psp-{vez}-{k}"))); time.sleep(3)
        jogo_na_tela("psp"); diz(f"psp, saindo por {vez}: conta antes {b}, ao voltar {serie}")
        if not (serie[-1] > serie[-2] >= b > 0): falhas.append(f"psp, saindo por {vez}: não voltou ao mesmo ponto")
    # com o jogo andando, a qualidade muda sem fechar
    volta(); toca("Qualidade", espera=2); toca("Bonito: .*|Máximo: .*", espera=3); foto("psp-qualidade"); fecha_menu(); time.sleep(3); x = conta(tira("psp-bonito-1")); time.sleep(4); y = conta(tira("psp-bonito-2")); diz(f"psp: depois de mudar a qualidade, {x} e {y}")
    if not y > x > 0: falhas.append("psp: parou ao mudar a qualidade")
    # de lado
    sh("wm user-rotation lock 1; wm set-fix-to-user-rotation enabled", ok=False); time.sleep(5); foto("psp-deitado"); volta(); foto("psp-menu-deitado"); toca("Voltar ao jogo", espera=2); sh("wm user-rotation lock 0; wm set-fix-to-user-rotation default", ok=False); time.sleep(4)
    # do começo: o save do próprio jogo continua lá
    volta(); toca("Sair do jogo", espera=8); foto("psp-pagina-ponto"); diz(f"      página: {textos()[:60]}")
    if toca("Abrir pelo save do jogo", espera=20):
        f = tira("psp-do-comeco"); v = ponto_psp(f, 150, 150); diz(f"psp, pelo save: conta {conta(f)}, abriu {v}")
        if not 45 < v[1] < 75: falhas.append(f"psp: o save do jogo não voltou, {v}")
        volta(); toca("Sair do jogo", espera=6)
    # o mesmo jogo em CHD e em ZIP, e o programa em PBP
    for nome in ("prova.chd", "prova.zip"):
        sh(f"rm '{J}/prova.iso' '{J}/prova.chd'", ok=False); adb("push", f"{PSP}/{nome}", J + "/", t=300); recomeca(); toca("PSP", False, 3); procura(12); recomeca(); toca("PSP", False, 3); confere("psp-" + nome[-3:], "Prova de PSP")
        if toca("Prova de PSP, PSP", espera=4): toca("Jogar|Continuar de onde parou", False, 20); jogo_na_tela("psp"); f = tira("psp-jogo-" + nome[-3:]); diz(f"psp em {nome}: {conta(f)}"); falhas.extend([] if conta(f) > 0 else [f"psp: {nome} não abriu"])
    entra("Prova em PBP", "Jogar", 18); f = tira("psp-pbp"); diz(f"psp em PBP: {conta(f)}")
    if not conta(f) > 0: falhas.append("psp: o PBP não abriu")
    # um disco que o motor recusa: o aviso, e não uma tela preta
    entra("Grand Theft Auto.*", "Jogar", 12); foto("psp-recusado"); diz(f"      recusado: {textos()[:20]}")
    # os saves entraram no histórico, que é o que vai para o arquivo único
    g = do_app("ls -R files/saves 2>/dev/null | grep -i psp; ls files"); diz("saves guardados: " + g)
    if "O save de" in open(f"{SAIDA}/logcat.txt", errors="replace").read(): falhas.append("psp: um save não foi guardado no histórico")
    saves_guardados("psp")
    # um ajuste num jogo só fica nele
    recomeca(); toca("PSP", False, 3); toca("Prova em PBP, PSP", espera=4); toca("Imagem", espera=3); toca("Proporção da tela", espera=2); toca("Preencher a tela", espera=2); diz(do_app(f"cat {meta('mais/psp.json')}"))
    recomeca(); toca("PSP", False, 3); toca("Grand Theft Auto.*, PSP", espera=4); toca("Imagem", espera=3); foto("psp-outro-jogo")
    if "Preencher a tela" in " ".join(textos()): falhas.append("psp: o ajuste de um jogo passou para outro")
    recomeca(); toca("PSP", False, 3); toca(r"Ajustes \(X\)", False, 3); confere("psp-ajustes", "Ajustes do PSP", "Pasta de jogos", "Qualidade")
    registro_do_motor()


VITA = os.path.join(os.path.dirname(os.path.abspath(__file__)), "prova-vita/saida")
def aba_vita():
    """A aba fica no fim da fila, que rola de lado"""
    for _ in range(4):
        if acha("PS Vita", False): return toca("PS Vita", False, 3)
        sh("input swipe 900 390 200 390 300"); time.sleep(1)
    return toca("PS Vita", False, 3)
def vita():
    """A biblioteca, a instalação, jogar, os botões, o save, o mod que entra e sai, a atualização, o que ainda tem proteção e o menu. Sem firmware: a prova é um programa caseiro"""
    J, D = RAIZ + "/PS Vita/Jogos", RAIZ + "/PS Vita/Dados"
    recomeca(); aba_vita(); confere("vita-vazio", "PS Vita é experimental", "Coloque seus jogos de PS Vita")
    if not os.path.isfile(VITA + "/prova.vpk"): falhas.append("vita: a prova não compilou"); return
    def sfo(**v):
        nomes = dados = indice = b""
        for k in sorted(v):
            x = v[k].encode() + b"\0"; m = (len(x) + 3) // 4 * 4; indice += struct.pack("<HHIII", len(nomes), 0x204, len(x), m, len(dados)); nomes += k.encode() + b"\0"; dados += x.ljust(m, b"\0")
        nomes = nomes.ljust((len(nomes) + 3) // 4 * 4, b"\0"); o = 20 + len(indice); return b"\0PSF" + struct.pack("<IIII", 0x101, o, o + len(nomes), len(v)) + indice + nomes + dados
    z = io.BytesIO()
    with zipfile.ZipFile(z, "w") as f: f.writestr("PCSA00011/sce_sys/param.sfo", sfo(TITLE_ID="PCSA00011", TITLE="Gravity Rush", CATEGORY="gd", APP_VER="01.00")); f.writestr("PCSA00011/sce_pfs/files.db", b"x")   # só a ficha: prova o nome, a capa e o aviso
    poe(J + "/protegido.zip", z.getvalue()); adb("push", VITA + "/prova.vpk", J + "/", t=300)
    recomeca(); aba_vita(); procura(12); confere("vita-lista", "Prova de PS Vita", "Gravity Rush", "2 jogos"); diz("capas: " + do_app(f"ls -l {meta('capas-mais')}"))
    motor = lambda: diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *:| F DEBUG|E AndroidRuntime| F libc|Vita3K", l)][-160:]) + "\n" + sh(f"tail -60 '{D}/vita3k.log'", ok=False))
    toca("Gravity Rush, PS Vita", espera=4); toca("Jogar", False, 5); foto("vita-protegido"); diz(f"      protegido: {textos()[:20]}")
    def entra(espera=25): recomeca(); aba_vita(); return toca("Prova de PS Vita, PS Vita", espera=4) and toca("Jogar", False, espera)
    recomeca(); aba_vita()
    if not toca("Prova de PS Vita, PS Vita", espera=4): return
    confere("vita-pagina", "Jogar", "Qualidade", "Tudo numa pasta só"); toca("Jogar", False, 3); foto("vita-abrindo"); time.sleep(3); foto("vita-abrindo-2"); time.sleep(20)
    if not jogo_na_tela("vita"): motor(); return
    fa = tira("vita-comeco"); a = conta(fa)
    for _ in range(12):
        if a >= 0: break
        time.sleep(10); fa = tira("vita-comeco"); a = conta(fa)
    time.sleep(10); fb = tira("vita-depois"); b = conta(fb); diz(f"vita: conta {a} depois {b}")
    if not b > a >= 0: falhas.append("vita: a prova não anda"); motor(); return
    from PIL import Image
    im = Image.open(fb).convert("RGB"); W, H = im.size
    def ponto(f, x, y): i = Image.open(f).convert("RGB"); w, h = i.size; l = min(w, h * 960 / 544); t = l * 544 / 960; return i.getpixel((min(w - 1, int((w - l) / 2 + x * l / 960)), min(h - 1, int((h - t) / 2 + y * t / 544))))
    v, m = ponto(fb, 260, 290), ponto(fb, 700, 290); diz(f"vita: abriu {v}, mod {m}")
    if not 15 < v[1] < 45: falhas.append(f"vita: o save do jogo não foi gravado, {v}")
    if m[0] < 100 or m[2] < 100: falhas.append(f"vita: o arquivo do jogo não foi lido, {m}")
    vistos = set()   # os lugares dos botões na tela, em milésimos, são os do próprio motor (vita_integers.xml)
    q = {k: int(n) / 1000 for k, n in re.findall(r'name="vita_(\w+)">(\d+)<', open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "../vita/src/main/res/values/vita_integers.xml")).read())}
    diz(f"      na tela: {W}x{H}, {q.get('BUTTON_CROSS_X')}, {q.get('BUTTON_CROSS_Y')}")
    lado = min(W, H)
    for nome, k in (("X", "BUTTON_CROSS"), ("círculo", "BUTTON_CIRCLE")):
        x, y = int(q[k + "_X"] * W + lado * .05), int(q[k + "_Y"] * H + lado * .05); p = subprocess.Popen(["adb", "shell", f"input swipe {x} {y} {x + 4} {y} 4000"]); time.sleep(2.6); f = tira("vita-toque-" + nome.replace("í", "i")); p.wait()
        r = [n for i, n in enumerate(("X", "círculo", "direita", "cima")) if min(ponto(f, 260 + i * 110, 170)) > 180]; vistos |= set(r); diz(f"      toque em {nome}: acesos {r}, dedo na tela {ponto(f, 700, 170)}")
    if len(vistos) < 2: falhas.append(f"vita: só estes botões da tela chegaram ao jogo: {vistos}")
    volta(); confere("vita-menu", "Voltar ao jogo", "Sair do jogo", "Ajustes deste jogo"); toca("Voltar ao jogo", espera=3); a = conta(tira("vita-voltou-1")); time.sleep(4); b = conta(tira("vita-voltou-2")); diz(f"vita: depois do menu, {a} e {b}")
    if not b > a > 0: falhas.append("vita: não voltou do menu")
    volta(); toca("Sair do jogo", espera=3); toca("Sair", espera=10); foto("vita-saiu"); diz(f"      saiu: {textos()[:40]}")
    diz(sh(f"find '{D}' -type f | grep -v cache | head -60; cat '{D}/forja/PROVA0001.txt'", ok=False))
    # um mod em pasta, a atualização e o save que continua
    P = sh(f"ls -d '{RAIZ}/PS Vita/Por jogo/'*PROVA0001*", ok=False).strip(); sh(f"mkdir -p '{P}/Mods/Meu mod/PROVA0001/data'"); open("/tmp/m", "w").write("M"); adb("push", "/tmp/m", f"{P}/Mods/Meu mod/PROVA0001/data/mod.txt"); adb("push", VITA + "/novo.vpk", P + "/")
    entra(); 
    for _ in range(8):
        if conta(tira("vita-mod")) >= 0: break
        time.sleep(8)
    f = tira("vita-mod"); v, m = ponto(f, 260, 290), ponto(f, 700, 290); diz(f"vita com mod: conta {conta(f)}, abriu {v}, mod {m}\n" + sh(f"ls -l '{D}/vita/ux0/app/PROVA0001/data'; find '{P}' -type f; find '{D}/forja' -type f", ok=False))
    if not (m[0] > 150 and m[1] > 150 and m[2] < 90): falhas.append(f"vita: o mod não entrou, {m}")
    if not 45 < v[1] < 75: falhas.append(f"vita: o save não continuou, {v}")
    if "novo.txt" not in sh(f"ls '{D}/vita/ux0/app/PROVA0001/data'", ok=False): falhas.append("vita: a atualização não entrou")
    volta(); toca("Sair do jogo", espera=3); toca("Sair", espera=10)
    # o mod sai, e o pacote também: o jogo instalado continua na lista
    sh(f"rm -r '{P}/Mods/Meu mod' '{J}/prova.vpk'"); entra()
    for _ in range(8):
        if conta(tira("vita-sem-mod")) >= 0: break
        time.sleep(8)
    f = tira("vita-sem-mod"); m = ponto(f, 700, 290); diz(f"vita sem o mod e sem o pacote: conta {conta(f)}, mod {m}")
    if conta(f) < 0 or m[2] < 90: falhas.append(f"vita: o arquivo original não voltou, {m}")
    volta(); toca("Qualidade", espera=2); toca("Economia: .*", espera=3); foto("vita-qualidade"); diz(f"      menu: {textos()[:30]}"); toca("Reabrir o jogo", False, 30); f = tira("vita-reabriu"); diz(f"vita reaberto: conta {conta(f)}")
    if conta(f) < 0: falhas.append("vita: não reabriu com a resolução nova")
    recomeca(); aba_vita(); toca(r"Ajustes \(X\)", False, 3); confere("vita-ajustes", "Ajustes do PS Vita", "Pasta de jogos", "Qualidade")
    recomeca(); aba_vita(); toca("Gravity Rush, PS Vita", espera=4); toca("Desempenho", espera=3); foto("vita-desempenho"); diz(f"      desempenho: {textos()[:40]}")
    motor()


DANCA = os.path.join(os.path.dirname(PROVA), "Prova Just Dance")
def g_da_tela(nome):
    """O acelerômetro que o programa de teste pintou, em g"""
    from PIL import Image
    im = Image.open(tira(nome)).convert("RGB"); w, h = im.size
    return [v / 255 * 4 - 2 for v in im.getpixel((w // 4, h // 5))]
def cameras(): return re.findall(r"Client Package Name: ([\w.]+)", sh("dumpsys media.camera", ok=False))
def camera():
    """A câmera no lugar do Wii Remote: só no jogo da lista, desligada de fábrica, com a permissão pedida só ao ligar, e o movimento de uma pessoa chegando ao jogo"""
    import statistics
    for p in (PROVA, DANCA):
        if not os.path.isdir(p): falhas.append("camera: a prova não compilou"); return
        sh(f"mkdir -p '{RAIZ}/Wii U/Jogos'"); adb("push", p, RAIZ + "/Wii U/Jogos/", t=300)
    sh(f"pm revoke {PAC} android.permission.CAMERA", ok=False)
    recomeca(); toca("Wii U", False, 3); procura(12); toca("Prova do Forja, Wii U", espera=4); acha("Tudo numa pasta só")
    if any("Jogar com a câmera" in t for t in textos()): falhas.append("camera: a opção apareceu num jogo fora da lista")
    recomeca(); toca("Wii U", False, 3); toca("Prova Just Dance, Wii U", espera=4); confere("camera-pagina", "Jogar com a câmera")
    toca("Jogar com a câmera", espera=3); foto("camera-permissao"); diz(f"      permissão: {textos()[:20]}")
    if not toca("While using the app|Durante o uso do app", False, 4): return
    confere("camera-ligada", "Mão que segura o controle"); diz(f"câmera em uso na página: {cameras()}")
    if cameras(): falhas.append("camera: em uso fora do jogo")
    recomeca(); toca("Wii U", False, 3); toca("Prova Just Dance, Wii U", espera=4); toca("Jogar", False, 45)
    if not jogo_na_tela("wiiu"): return
    # deitado de verdade, como fica quem joga: a câmera de mentira gira a imagem com a posição do aparelho, e não com a da tela
    diz("deitar: " + adb("emu", "sensor", "set", "acceleration", "9.81:0:0").decode().strip()); time.sleep(12)
    v = []
    for k in range(16): v.append(g_da_tela(f"camera-anda-{k:02d}"))
    diz("em g: " + " ".join("(%.2f %.2f %.2f)" % tuple(x) for x in v)); mexe = [statistics.pstdev(x[a] for x in v) for a in range(3)]
    diz(f"      na tela: {textos()[:30]}\nmovimento em cada eixo: {mexe}; câmera em uso: {cameras()}")
    if all(max(x) < -1.9 for x in v): falhas.append("camera: o jogo não achou o Wii Remote")
    if max(mexe) < .1: falhas.append("camera: o movimento não chegou ao jogo")
    if PAC not in cameras(): falhas.append("camera: não está em uso no jogo")
    if acha("Vejo você", False) is None: falhas.append("camera: não viu a pessoa")
    if not any(t == "A" for t in textos()): toca("Vejo você", False, 2)
    p = acha("A|Controle da câmera, A", False)
    if p:
        seg = subprocess.Popen(["adb", "shell", f"input swipe {p[0]} {p[1]} {p[0]} {p[1]} 9000"]); time.sleep(3); a = g_da_tela("camera-botao-a"); diz(f"com o A apertado: {a}")
        if min(a) < 1.9: falhas.append("camera: o botão A não chegou ao jogo")
        seg.wait()
    volta(); time.sleep(2); foto("camera-menu"); volta(); time.sleep(3)
    sh("input keyevent 3"); time.sleep(6); diz(f"câmera em uso depois de sair: {cameras()}")
    if PAC in cameras(): falhas.append("camera: continuou ligada fora do jogo")
    adb("emu", "sensor", "set", "acceleration", "0:9.81:0"); time.sleep(2)   # em pé de novo
    recomeca(); toca("Wii U", False, 3); toca("Prova Just Dance, Wii U", espera=4); toca("Jogar com a câmera", espera=3); toca("Abrir pelo save do jogo|Jogar", espera=45); z = g_da_tela("camera-desligada"); diz(f"desligada: {z}, em uso {cameras()}")
    if cameras() or max(z) > -1.9: falhas.append("camera: desligada, ainda agiu")
    diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: movimento", l)][-60:]))


import subprocess   # o registro vai sendo escrito aqui fora: se o Android virtual cair, o motivo fica
registro = subprocess.Popen(["adb", "logcat"], stdout=open(f"{SAIDA}/logcat.txt", "wb"), stderr=subprocess.DEVNULL)
try:
    diz("abis " + sh("getprop ro.product.cpu.abilist").strip())
    diz("instalar: " + adb("install", "-r", APK, t=600).decode().strip())
    sh("settings put system accelerometer_rotation 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put secure immersive_mode_confirmations confirmed", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    recomeca(); textos(); recomeca()
    P = os.environ.get("PARTE", "snes")
    if P.startswith("dolphin"): dolphin(P)
    if P == "wiiu": wiiu(); imagem_wiiu(); efeitos_wiiu(); queda_wiiu()
    if P == "camera": camera()
    if P == "psp": psp()
    if P == "vita": vita()
    if P == "snes": toca("SNES", False, 3); confere("snes-vazio", "Coloque seus jogos de Super Nintendo", "Vale qualquer formato")
    S, N = RAIZ + "/Super Nintendo/Jogos", RAIZ + "/Nintendo 64/Jogos"
    if P in ("snes", "n64"):
        p = baixa("snes", "PPU/Mode7/Perspective/Perspective.sfc")
        poe(S + "/perspectiva.sfc", p)
        z = io.BytesIO(); zipfile.ZipFile(z, "w", zipfile.ZIP_DEFLATED).writestr("dentro/Super Mario World (USA).smc", b"\0" * 512 + baixa("snes", "PPU/Rings/Rings.sfc")); poe(S + "/Super Mario World.zip", z.getvalue())   # só o nome é de jogo: prova a capa pelo nome
        poe(S + "/paisagem.fig", baixa("snes", "PPU/BGMAP/8x8/4BPP/8x8BGMap4BPP32x328PAL/8x8BGMap4BPP32x328PAL.sfc"))
        poe(S + "/leia.zip", b"nada")
        coord = baixa("n64", "RDP/TextureCoordinates/TextureCoordinates.N64"); poe(N + "/coordenadas.n64", coord)
        if P == "n64":   # dois jogos livres e abertos (MPL 2.0), que desenham pelo mesmo caminho dos jogos do console
            for nome, u in (("tabuleiro.z64", "WizardOfTheBoard/c10c097919ecf5f234cf30e514aade46513d1782/release/Wizard_of_the_Board_1_0_NTSC.z64"), ("lunar.n64", "LunarAssault64/989889e3ffe586713193739d32b0a2b50060190d/release/lunar_assault_64_1_1_NTSC.n64")):
                poe(N + "/" + nome, urllib.request.urlopen("https://raw.githubusercontent.com/danbolt/" + u, timeout=60).read())
        poe(N + "/controle.z64.gz", gzip.compress(baixa("n64", "Input/CPU/InputCPU.N64")))
        poe(N + "/alfa.z64", baixa("n64", "RDP/AlphaCompare/AlphaCompare.N64")); b = bytearray(baixa("n64", "N64NICCC/N64NICCC.N64")); b[0::2], b[1::2] = b[1::2], b[0::2]; poe(N + "/Super Mario 64 (USA).v64", bytes(b))
    if P == "snes":
        procura(15); confere("snes-lista", "3 jogos", "Super Mario World")
        arv = sh(f"find '{RAIZ}/Super Nintendo/Por jogo' '{RAIZ}/Nintendo 64/Por jogo' | sort"); diz(arv)
        capas = sh(f"ls -l /data/data/{PAC}/files/capas-mais", ok=False) or adb("shell", f"run-as {PAC} ls files/capas-mais", ok=False).decode(); diz("capas: " + capas)
        anda("snes", "[Pp]erspectiva, Super Nintendo", "snes", ["22", "19"], (0, .06, 1, .4))
        confere("continuar", "Continuar", "SNES")
        toca("SNES", False, 3); toca("[Pp]erspectiva, Super Nintendo", espera=3); toca("Continuar de onde parou", False, 12); foto("snes-depois-de-morrer")
        # cada proporção e cada filtro
        def ajusta(linha, valor):
            volta()
            if linha == "Filtro": toca("Imagem", espera=2)
            if toca(linha, espera=2) and toca(valor, espera=2):
                fecha_menu(); time.sleep(1)
        for v, nome in ((r"Pixels quadrados \(8:7\)", "8x7"), ("Esticada em 16:9", "16x9"), ("Preencher a tela", "cheia"), (r"Como na TV \(4:3\)", "4x3")): ajusta("Proporção da tela", v); foto("snes-proporcao-" + nome)
        sh("wm user-rotation lock 1; wm set-fix-to-user-rotation enabled", ok=False); time.sleep(5); larga = __import__("PIL.Image").Image.open(tira("snes-deitado")).size; diz(f"snes deitado: {larga}"); falhas.extend([] if larga[0] > larga[1] else ["snes: a tela não deitou"]); volta(); foto("snes-menu-deitado"); toca("Voltar ao jogo", espera=2)
        sh("wm user-rotation lock 0; wm set-fix-to-user-rotation default", ok=False); time.sleep(4)
        volta(); toca("Proporção da tela", espera=2); toca("Tela larga de verdade, 16:9", espera=2); confere("snes-larga-pergunta", "O jogo reabre com outro núcleo"); toca("Trocar", False, 2); fecha_menu(); time.sleep(14); jogo_na_tela("snes"); foto("snes-larga")
        sh("wm user-rotation lock 1; wm set-fix-to-user-rotation enabled", ok=False); time.sleep(5); foto("snes-larga-deitado"); sh("wm user-rotation lock 0; wm set-fix-to-user-rotation default", ok=False); time.sleep(3)
        volta(); toca("Sair do jogo", espera=5)
        recomeca(); toca("SNES", False, 3); toca("Super Mario World, Super Nintendo", espera=3); toca("Jogar", False, 12); jogo_na_tela("snes"); foto("snes-zip"); volta(); toca("Sair do jogo", espera=5)
        # o filtro que tira o pixelado, antes e depois
        recomeca(); toca("SNES", False, 3); toca("[Pp]aisagem, Super Nintendo", espera=3); toca("Jogar", False, 10); foto("snes-filtro-liso")
        for v, nome in (("Pixels nítidos", "pixels"), ("Bem liso", "bem-liso"), ("TV antiga", "tv"), ("Desenho liso", "liso-de-novo")): ajusta("Filtro", v); foto("snes-filtro-" + nome)
        volta(); toca("Sair do jogo", espera=5)
        recomeca(); toca("Todos", False, 3); confere("todos", "Super Nintendo", "Nintendo 64"); toca("SNES", False, 3)
        toca(r"Ajustes \(X\)", False, 3); confere("ajustes-snes", "Ajustes do Super Nintendo", "Pasta de jogos", "Imagem", "Som")
        toca("Imagem", espera=3); confere("ajustes-snes-imagem", "Filtro", "Proporção da tela")
    if P == "n64":
        toca("N64", False, 3); procura(15); confere("n64-lista", "6 jogos", "Super Mario 64")
        arv = sh(f"find '{RAIZ}/Super Nintendo/Por jogo' '{RAIZ}/Nintendo 64/Por jogo' | sort"); diz(arv)
        capas = sh(f"ls -l /data/data/{PAC}/files/capas-mais", ok=False) or adb("shell", f"run-as {PAC} ls files/capas-mais", ok=False).decode(); diz("capas: " + capas)
        anda("n64", "[Cc]ontrole, Nintendo 64", "n64", ["22", "19"], (0, .06, 1, .4))
        for j, nome in (("Wizard of the Board, Nintendo 64", "tabuleiro"), ("Lunar Assault 64, Nintendo 64", "lunar")):
            recomeca(); toca("N64", False, 3); toca(j, espera=3); toca("Jogar", False, 20)
            for k in range(6):   # Start e A, para passar das aberturas
                foto(f"n64-{nome}-{k}"); sh("input tap 540 2275; sleep 1; input tap 880 2005", ok=False); time.sleep(9)
            jogo_na_tela("n64"); foto(f"n64-{nome}-fim"); volta(); toca("Sair do jogo", espera=5)
        for j in ("[Cc]oordenadas, Nintendo 64", "Super Mario 64, Nintendo 64", "[Aa]lfa, Nintendo 64"):
            recomeca(); toca("N64", False, 3); toca(j, espera=3); toca("Jogar", False, 14); jogo_na_tela("n64"); foto("n64-jogo"); volta(); foto("n64-menu"); toca("Sair do jogo", espera=5)
except Exception as e:
    falhas.append(f"parou: {e!r}"); diz(f"FALHA parou: {e!r}")
    try: foto("parou")
    except Exception: pass
registro.kill(); t = open(f"{SAIDA}/logcat.txt", errors="replace").read()
quedas = [l for l in t.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|UnsatisfiedLinkError|Process: app\.forja|ANR in app\.forja", l)]
open(f"{SAIDA}/quedas.txt", "w").write("\n".join(l for l in t.splitlines() if re.search(r" [EF] (AndroidRuntime|libc|DEBUG)\b|Forja", l))[-300000:])
diz(f"\n{len(falhas)} falha(s): {falhas}\nquedas: {quedas[:20]}")
open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
