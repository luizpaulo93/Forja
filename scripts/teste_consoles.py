#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Super Nintendo, Nintendo 64, Wii U, GameCube e Wii num emulador de Android, com programas de teste livres (github.com/PeterLemon), nenhum jogo de verdade. Abre cada um,
joga, sai e vê se volta ao mesmo ponto. Uso: teste_consoles.py forja.apk saida/"""
import gzip, io, os, sys, urllib.request, zipfile
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_emulador.py"), encoding="utf8").read().split("\ndef le(b, o, v)")[0].replace("a[3] < 2150", "(a[1] + a[3]) // 2 < 2270"))   # um cartão no fim da página não sobe mais
from subprocess import run

BASE = {"snes": "https://raw.githubusercontent.com/PeterLemon/SNES/master/", "n64": "https://raw.githubusercontent.com/PeterLemon/N64/master/"}
def mesmo(nome, a, b):
    """No outro aparelho a tela é a de quando parou, e não a do começo do programa"""
    c = f"{SAIDA}/{sorted(f for f in os.listdir(SAIDA) if f.endswith(f'-{nome}-comeco.png'))[0]}"; k = (0, .06, 1, .4); ab, cb = igual(a, b, k), igual(c, b, k); diz(f"{nome}, outro aparelho: onde parou x lá {ab:.1f}, começo x lá {cb:.1f}")
    if not ab < cb * .5: falhas.append(f"{nome}: no outro aparelho não continuou do mesmo ponto")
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
    if p and acha("Pastas deste jogo|PASTAS DESTE JOGO", False): volta()   # a lista surgiu no meio, e o toque caiu num jogo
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


def outro_aparelho(nome, aba, jogo, proc, rom, mostra):
    """Copia Forja/Saves e o jogo para um aparelho que nunca viu nenhum dos dois, e continua lá. Aqui o mesmo Android virtual, com o app e a pasta apagados e outro nome. mostra(foto) devolve como a tela está"""
    def ve(foto):   # no Android virtual, abrir o jogo e voltar ao ponto às vezes passa dos 25 s: -1 é a tela ainda sem o jogo
        for _ in range(12):
            r = mostra(tira(foto))
            if not isinstance(r, int) or r >= 0: return r
            time.sleep(4)
        return r
    recomeca(); time.sleep(14); recomeca(); toca(aba, False, 3); toca(jogo, espera=4); toca("Continuar de onde parou", False, 25); a = ve(nome + "-aqui")
    for _ in range(4):   # com o jogo andando, o Android virtual às vezes não entrega os textos do menu
        volta(); time.sleep(2)
        if acha("Sair do jogo|Sair", False): break
    toca("Sair do jogo|Sair", False, 6)
    if proc == "wiiu": toca("Sim", False, 25)
    recomeca(); time.sleep(20); recomeca(); time.sleep(10); run(["rm", "-rf", "levada"]); os.mkdir("levada"); adb("pull", RAIZ + "/Saves", "levada/", t=600); diz(sh(f"find {RAIZ}/Saves -type f -exec ls -l {{}} +", ok=False))
    adb("pull", D + "/" + rom, "levada/jogo", t=300); adb("uninstall", PAC); sh(f"rm -rf {RAIZ}; settings put global device_name 'Outro aparelho'", ok=False); adb("install", "-r", APK, t=600)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False); recomeca(); textos(); recomeca()
    adb("push", "levada/jogo", RAIZ + "/Jogos/" + rom.rsplit("/", 1)[1], t=300); adb("push", "levada/Saves/.", RAIZ + "/Saves/", t=600); recomeca(); time.sleep(20); recomeca(); time.sleep(10)
    toca(aba, False, 3); toca(jogo, espera=4); confere(nome + "-outro-aparelho", "Continuar de onde parou"); toca("Continuar de onde parou", False, 25); jogo_na_tela(proc); b = ve(nome + "-la"); return a, b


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
    adb("push", d, D + "/Wii U/Jogos/", t=300)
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


def queda_wiiu():
    """O Wii U é experimental: ele cai no meio do jogo, e o Forja, os outros consoles e os saves ficam como estavam"""
    p = baixa("snes", "PPU/Mode7/Perspective/Perspective.sfc"); poe(D + "/Super Nintendo/Jogos/perspectiva.sfc", p)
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


def leva_wiiu():
    """O ponto exato do Wii U só passa quando a pessoa liga isso num jogo, em um dos aparelhos"""
    recomeca(); toca("Wii U", False, 3); toca("Prova do Forja, Wii U", espera=4); toca("Geral", espera=3); toca("Levar o ponto exato para o outro aparelho", espera=3); foto("wiiu-leva"); diz(f"      {textos()[:40]}")
    a, b = outro_aparelho("wiiu", "Wii U", "Prova do Forja, Wii U", "wiiu", "Wii U/Jogos/Prova do Forja", conta); time.sleep(8); c = conta(tira("wiiu-la-depois")); diz(f"wiiu, outro aparelho: conta onde parou {a}, lá {b} e depois {c}")
    if not c > a > 0: falhas.append("wiiu: no outro aparelho não continuou do mesmo ponto")


def wiiu():
    if not os.path.isdir(PROVA): falhas.append("wiiu: a prova não compilou"); return
    sh(f"mkdir -p '{D}/Wii U/Jogos'"); adb("push", PROVA, D + "/Wii U/Jogos/", t=300)
    recomeca(); toca("Wii U", False, 3); procura(12); confere("wiiu-lista", "Prova do Forja")
    if not toca("Prova do Forja, Wii U", espera=4): return
    confere("wiiu-pagina", "Jogar", "Qualidade", "Celular como controle")
    sh("input swipe 540 1700 540 700 400"); time.sleep(2); confere("wiiu-pagina-embaixo", "Updates", "DLC"); sh("input swipe 540 700 540 2000 400"); time.sleep(2)
    toca("Jogar", False, 40)
    if not jogo_na_tela("wiiu"): return
    a = conta(tira("wiiu-comeco")); time.sleep(15); b = conta(tira("wiiu-depois"))
    diz(f"wiiu: conta {a} depois {b}")
    if not b > a >= 0: falhas.append("wiiu: a prova não anda")
    volta(); time.sleep(2); foto("wiiu-menu"); diz(f"      menu: {textos()[:60]}"); volta(); time.sleep(2)
    for vez, sair in (("inicio", "tela inicial"), ("botao", "botão Sair")):
        b = conta(tira("wiiu-antes-" + vez))
        if vez == "inicio":
            sh("input keyevent 3"); time.sleep(25); diz(sh(f"ls -l '{D}/Wii U/Dados/saveStates/'*", ok=False))
            sh(f"am kill {PAC}; kill -9 $(pidof {PAC}:wiiu)", ok=False)
        else: volta(); time.sleep(1); toca("Sair", False, 2); toca("Sim", False, 25)
        recomeca(); toca("Wii U", False, 3); toca("Prova do Forja, Wii U", espera=4); confere("wiiu-pagina-ponto", "Continuar de onde parou")
        toca("Continuar de onde parou", False, 5); serie = []
        for k in range(12): serie.append(conta(tira(f"wiiu-{vez}-{k}"))); time.sleep(4)
        jogo_na_tela("wiiu"); diz(f"wiiu, saindo por {sair}: conta antes {b}, ao voltar {serie}")
        if not (serie[-1] > serie[-2] >= b > 0): falhas.append(f"wiiu, saindo por {sair}: não voltou ao mesmo ponto")
    diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: wiiu|SaveState:", l)][-60:]))
    recomeca(); toca("Wii U", False, 3); toca(r"Ajustes \(X\)", False, 3); toca("Ajustes do Wii U", espera=3); confere("wiiu-ajustes", "Ajustes do Wii U"); toca("Todos os ajustes do Wii U", espera=6); foto("wiiu-tudo"); diz(f"      tudo: {textos()[:60]}"); recomeca()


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
def aponta(x, y, nome):
    """O dedo fica na tela até o jogo andar 64 quadros: a mão do Wii Remote leva um tempo do jogo para chegar lá, e o Android virtual às vezes desenha um quadro por segundo"""
    a = conta(tira(nome + "-antes")); t = time.time(); sh(f"input motionevent DOWN {x} {y}"); sh(f"input motionevent MOVE {x + 4} {y}")
    while True:
        time.sleep(4); f = tira(nome)
        if conta(f) >= a + 16 or time.time() - t > 110: break
    sh(f"input motionevent UP {x + 4} {y}"); diz(f"      {nome}: {(conta(f) - a) * 4} quadros em {time.time() - t:.0f} s"); return f
def acesos(f): return "".join(l for i, l in enumerate("ABDC") if min(ponto(f, 200 + i * 80, 200)) > 180)
def meta(p): return f"/data/data/{PAC}/files/{p}"
def do_app(c): return sh(f"su 0 sh -c '{c}'", ok=False) or sh(f"run-as {PAC} sh -c '{c}'", ok=False)


def cabeca(id_, nome, wii):
    b = bytearray(0x10000); b[:6] = id_.encode(); struct.pack_into(">I", b, 0x18 if wii else 0x1C, 0x5D1C9EA3 if wii else 0xC2339F3D); b[0x20:0x20 + len(nome)] = nome.encode(); return bytes(b)


def dolphin(parte):
    """dolphin: a biblioteca e as telas; dolphin-gc e dolphin-wii: jogar em cada console"""
    if not os.path.isfile(PROVAS + "/Prova de Wii.dol"): falhas.append("dolphin: a prova não compilou"); return
    G, W = D + "/GameCube/Jogos", D + "/Wii/Jogos"
    recomeca(); toca("GameCube", False, 3); confere("gc-vazio", "Copie os jogos para Forja/Jogos.*")
    sh(f"mkdir -p '{G}' '{W}'"); adb("push", PROVAS + "/Prova de GameCube.dol", G + "/", t=300); adb("push", PROVAS + "/Prova de Wii.dol", W + "/", t=300)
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
                X = int(e + x * (d - e)); f = aponta(X, H // 2, f"wii-ponteiro-{int(x * 100)}"); v.append(azul(f)); diz(f"      ponteiro em {x} 0.5: a prova o vê em {v[-1]}")
            if not all(v) or not .2 < v[1][0] - v[0][0] < .5: falhas.append("wii: o ponteiro não segue o dedo")
            # em pé, um pouco torto, como no colo: o ponteiro tem de ficar no mesmo lugar
            adb("emu", "sensor", "set", "acceleration", "3:9:2"); time.sleep(6); X = int(e + .65 * (d - e)); f = aponta(X, H // 2, "wii-ponteiro-em-pe"); w = azul(f)
            diz(f"      com o aparelho em pé: a prova o vê em {w}")
            if not w or not v[1] or max(abs(w[i] - v[1][i]) for i in (0, 1)) > .05: falhas.append("wii: o ponteiro foge com o aparelho em pé")
            adb("emu", "sensor", "set", "acceleration", "0:9.81:0")   # em pé de novo
        volta(); foto(nome + "-menu"); diz(f"      menu: {textos()[:60]}")
        toca("Ajustes deste jogo", False, 5); confere(nome + "-ajustes-no-jogo", "Qualidade", "Imagem", "Controle"); volta(); time.sleep(3)
        for vez in ("inicio", "botao"):
            b = conta(tira(f"{nome}-antes-{vez}"))
            if vez == "inicio":
                sh("input keyevent 3"); time.sleep(20); sh(f"am kill {PAC}; kill -9 $(pidof {PAC}:dolphin)", ok=False)
            else: volta(); toca("Sair do jogo", False, 14); foto(nome + "-saiu")
            diz(sh(f"find '{D}/GameCube/Por jogo' '{D}/Wii/Por jogo' -type f | xargs -d '\\n' ls -l", ok=False))
            sh("input keyevent 3; wm user-rotation lock 0", ok=False); time.sleep(2)   # deitado, a página não cabe no jeito de rolar do teste
            recomeca(); toca(aba, False, 3); toca(jogo, espera=4); confere(f"{nome}-pagina-{vez}", "Continuar de onde parou")
            toca("Continuar de onde parou", False, 8); serie = []
            for k in range(8): serie.append(conta(tira(f"{nome}-{vez}-{k}"))); time.sleep(4)
            jogo_na_tela("dolphin"); diz(f"{nome}, saindo por {vez}: conta antes {b}, ao voltar {serie}")
            if not (serie[-1] > serie[-2] >= b > 0): falhas.append(f"{nome}, saindo por {vez}: não voltou ao mesmo ponto")
        recomeca(); x = "GameCube" if nome == "gc" else "Wii"; a, b = outro_aparelho(nome, aba, jogo, "dolphin", f"{x}/Jogos/Prova de {x}.dol", conta); time.sleep(8); c = conta(tira(nome + "-la-depois")); diz(f"{nome}, outro aparelho: conta onde parou {a}, lá {b} e depois {c}")
        if not (c > b >= a > 0): falhas.append(f"{nome}: no outro aparelho não continuou do mesmo ponto")
    if parte != "dolphin":
        diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: dolphin", l)][-80:])); return
    # recomeçar pelo save: a segunda abertura do zero lê o cartão de memória que a primeira gravou
    recomeca(); toca("GameCube", False, 3); toca("Prova de GameCube, GameCube", espera=4); foto("gc-pagina-save"); diz(f"      página: {textos()[:60]}")
    # um ajuste num jogo só fica nele
    toca("Imagem", espera=3); toca("Proporção da tela", espera=2); toca("Preencher a tela", espera=2); foto("gc-so-deste"); diz(do_app(f"cat {meta('mais/gamecube.json')} {meta('mais/wii.json')}"))
    recomeca(); toca("GameCube", False, 3); toca("Super Smash Bros. Melee, GameCube", espera=4); toca("Imagem", espera=3); foto("gc-outro-jogo"); l = textos(); diz(f"      outro jogo: {l[:30]}")
    if "Preencher a tela" in " ".join(l): falhas.append("dolphin: o ajuste de um jogo passou para outro")
    # as telas do motor
    recomeca(); toca("Wii", False, 3); toca(r"Ajustes \(X\)", False, 3); toca("Ajustes do Wii", espera=3); confere("wii-ajustes", "Ajustes do Wii"); toca("Todos os ajustes do motor", espera=7); foto("motor-tudo"); diz(f"      motor: {textos()[:60]}")
    for x in ("Gráficos", "Controles de GameCube", "Controles de Wii", "Geral"): 
        if toca(x, espera=3): foto("motor-" + x.replace(" ", "-")); diz(f"      {x}: {textos()[:40]}"); volta()
    recomeca(); toca("Wii", False, 3); toca("Prova de Wii, Wii", espera=4); toca("Todos os ajustes deste jogo", espera=6); foto("wii-motor-do-jogo"); diz(f"      do jogo: {textos()[:40]}"); volta(); toca("Trapaças e correções", espera=6); foto("wii-codigos"); diz(f"      códigos: {textos()[:40]}")
    diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: dolphin", l)][-80:])); recomeca()


DANCA = os.path.join(os.path.dirname(PROVA), "Prova Just Dance")
def g_da_tela(nome):
    """O acelerômetro que o programa de teste pintou, em g"""
    from PIL import Image
    im = Image.open(tira(nome)).convert("RGB"); w, h = im.size
    return [v / 255 * 4 - 2 for v in im.getpixel((w // 4, h // 5))]
class Controle:
    """Um controle de mentira, com botões e direcionais, ligado pelo próprio Android (uinput)"""
    def __init__(self, n):
        import json
        self.n = n; self.p = subprocess.Popen(["adb", "shell", "uinput", "-"], stdin=subprocess.PIPE)
        eixo = lambda c, v: {"code": c, "info": {"value": 0, "minimum": -v, "maximum": v, "fuzz": 0, "flat": 0, "resolution": 0}}
        self.manda({"id": n, "command": "register", "name": f"Controle {n}", "vid": 1118, "pid": 736 + n, "bus": "bluetooth",
            "configuration": [{"type": 100, "data": [1, 3]}, {"type": 101, "data": [304, 305, 307, 308, 310, 311, 314, 315, 316, 317, 318]}, {"type": 103, "data": [0, 1, 2, 5, 16, 17]}],
            "abs_info": [eixo(c, 32767) for c in (0, 1, 2, 5)] + [eixo(16, 1), eixo(17, 1)]})
    def manda(self, x):
        import json
        self.p.stdin.write((json.dumps(x) + "\n").encode()); self.p.stdin.flush()
    def botoes(self, baixo, *k): self.manda({"id": self.n, "command": "inject", "events": [v for c in k for v in (1, c, int(baixo))] + [0, 0, 0]})
    def sai(self): self.p.stdin.close(); self.p.wait(20)


def cor(im, x, y):
    """A cor de um lugar da prova de Wii, sem procurar as bordas de novo a cada um"""
    i, (a, b, c, d) = im; return i.getpixel((min(int(a + x * (c - a) / 640), i.width - 1), int(b + y * (d - b) / 480)))

def celular():
    """O celular como controle. Primeiro o jogo de Wii, com um celular de mentira no computador do teste; depois o Forja Controle de verdade, com um jogo de mentira"""
    import celular_de_mentira as C, math
    J = "Prova Wii Sports"
    if not os.path.isfile(f"{PROVAS}/{J}.dol"): falhas.append("celular: a prova não compilou"); return
    sh(f"mkdir -p '{D}/Wii/Jogos'")
    for n in ("Prova de Wii", J): adb("push", f"{PROVAS}/{n}.dol", D + "/Wii/Jogos/", t=300)
    recomeca(); toca("Wii", False, 3); procura(12); toca("Prova de Wii, Wii", espera=4)
    if not acha("Celular como controle"): falhas.append("celular: a opção não apareceu num jogo de Wii sem movimento")
    recomeca(); toca("Wii", False, 3); toca(J + ", Wii", espera=4); toca("Celular como controle", espera=3); confere("celular-opcoes", "Celulares", "Nunchuk", "Controle ligado")
    recomeca(); toca("Wii", False, 3); toca(J + ", Wii", espera=4); toca("Jogar", False, 45)
    if not jogo_na_tela("dolphin"): return
    adb("emu", "sensor", "set", "acceleration", "9.81:0:0"); time.sleep(20); foto("celular-espera")
    if not any("Esperando o celular" in t for t in textos()): falhas.append("celular: o jogo não diz que espera o celular")
    adb("push", "prova.dex", "/data/local/tmp/ponte.dex"); ponte = subprocess.Popen(["adb", "shell", "CLASSPATH=/data/local/tmp/ponte.dex app_process / PonteUdp 47900 47813"], stdout=subprocess.PIPE)
    diz("ponte: " + ponte.stdout.readline().decode().strip()); adb("forward", "tcp:47900", "tcp:47900")
    c = C.Celular()
    if not c.acha(): falhas.append("celular: o jogo não respondeu à procura"); diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if "Forja" in l][-30:])); return
    diz(f"achou {c.aparelho}, {c.jogo}"); n = []
    def olha():
        if n: return
        t = textos()
        if any("como controle?" in x for x in t):
            n.append(1); foto("celular-pergunta")
            if not any(c.codigo in x for x in t): falhas.append(f"celular: o código {c.codigo} não está na pergunta")
            toca("Usar|USAR", False, 1)
    c.mexe = lambda t: (0, 0, 9.81, 0, 0, 0)
    if not c.pede(90, olha): falhas.append("celular: não foi aceito"); return
    diz(f"aceito: jogador {c.jogador}, desenho {c.desenho}"); time.sleep(6); foto("celular-ligado")
    # o programa de teste precisa que o B ligue o Wii Remote
    for k in range(20):
        im = quadro(tira(f"celular-liga-{k:02d}"))
        if cor(im, 60, 455)[0] > 128: break
        c.botoes = C.BITS["B"]; time.sleep(8); c.botoes = 0; time.sleep(4)
    def ve(nome, k=3):
        time.sleep(9); r = []
        for q in range(k): f = tira(f"celular-{nome}-{q}"); im = quadro(f); r.append(([cor(im, x, 350)[0] for x in (60, 120, 180)], [cor(im, x, 350)[0] for x in (260, 320, 380)], azul(f))); time.sleep(2)
        diz(f"      {nome}: {r}"); return r
    plano = ve("deitado"); c.mexe = lambda t: (9.81, 0, 0, 0, 0, 0); lado = ve("de-lado"); c.mexe = lambda t: (0, -9.81, 0, 0, 0, 0); baixo = ve("para-baixo")
    if max(abs(a - b) for a, b in zip(plano[-1][0], lado[-1][0])) < 15 or max(abs(a - b) for a, b in zip(plano[-1][0], baixo[-1][0])) < 15: falhas.append("celular: a força não chegou ao jogo")
    c.mexe = lambda t: (0, 0, 9.81, 0, 0, 0); time.sleep(3); c.botoes = C.BITS["centro"]; time.sleep(1); c.botoes = 0; meio = ve("mira-meio")
    # quatro graus para a direita, no giro do celular: para a direita é girar no sentido do relógio visto de cima
    t0 = time.monotonic(); G = math.radians(6); c.mexe = lambda t: (0, 0, 9.81, 0, 0, -G if time.monotonic() - t0 < 1 else 0); direita = ve("mira-direita")
    if not meio[-1][2] or not direita[-1][2]: falhas.append("celular: a mira não apareceu")
    elif not (.4 < meio[-1][2][0] < .6 and direita[-1][2][0] > meio[-1][2][0] + .05): falhas.append(f"celular: a mira não seguiu o giro: {meio[-1][2]}, {direita[-1][2]}")
    # golfe: a posição registrada é para baixo. O jogo sente o controle para baixo e, mesmo assim, o ponteiro está no meio da tela
    c.mexe = lambda t: (0, -9.81, 0, 0, 0, 0); c.posicao, c.registro = 2, 1; golfe = ve("golfe")
    if not golfe[-1][2] or not .4 < golfe[-1][2][0] < .6: falhas.append(f"celular: no golfe o ponteiro não ficou no meio: {golfe[-1][2]}")
    if max(abs(a - b) for a, b in zip(golfe[-1][0], baixo[-1][0])) > 15: falhas.append(f"celular: no golfe a força não é a de um controle para baixo: {golfe[-1][0]}, {baixo[-1][0]}")
    c.mexe = lambda t: (0, 0, 9.81, 0, 0, 0); c.posicao, c.registro = 1, 2; time.sleep(4)
    im = quadro(tira("celular-a-solto")); solto = min(cor(im, 460, 350)[:2]); c.botoes = C.BITS["A"]; time.sleep(9); im = quadro(tira("celular-a")); aperta = min(cor(im, 460, 350)[:2]); c.botoes = 0
    diz(f"A: {solto}, {aperta}; VIVO {c.vivos}; eco, ida e volta e fila em ms: {c.ecos[-5:]}")
    if not c.ecos: falhas.append("celular: o jogo não respondeu ao eco")
    if solto >= 180 or aperta < 180: falhas.append("celular: o A não chegou")
    k = c.k; c.sai(); time.sleep(5); foto("celular-saiu")
    d = C.Celular(); d.id, d.k = c.id, k
    if not (d.acha(10) and d.pede(10)): falhas.append("celular: o conhecido não voltou sozinho")
    else: d.sai()
    volta(); time.sleep(3); sh("input keyevent 3"); time.sleep(5)
    diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: (celular|movimento)", l)][-40:]))
    ponte.kill()

    # ---- O APK pequeno ----
    if not os.path.isfile("controle-teste.apk"): falhas.append("celular: sem o APK do controle"); return
    diz("instala: " + adb("install", "-r", "controle-teste.apk", t=300).decode()[-60:].strip())
    adb("emu", "sensor", "set", "acceleration", "0:0:9.81"); sh("settings put system accelerometer_rotation 0; settings put system user_rotation 0", ok=False)
    j = C.Jogo(1); sh("am start -W -n app.forja.controle/app.forja.celular.TelaControle", ok=False); time.sleep(6); foto("controle-procura")
    toca("Digitar o endereço do tablet", False, 2); sh("input text 10.0.2.2"); time.sleep(1); foto("controle-numero"); toca("Usar|USAR", False, 5); foto("controle-lista"); t = textos()
    if j.codigo or not any("Fique na posição" in x for x in t): falhas.append(f"controle: entrou sem o toque na lista: {t}")
    toca("Tablet de teste.*", False, 4); t = textos(); foto("controle-codigo")
    diz(f"      na tela: {t}; código {j.codigo}, {j.nome}")
    if not j.codigo or not any(j.codigo in x for x in t): falhas.append("controle: o código não bate com o do jogo")
    j.aceita = True; time.sleep(5); foto("controle-nunchuk"); n = j.pacotes; time.sleep(5); diz(f"pacotes por segundo: {(j.pacotes - n) / 5}, estragados {j.maus}, medida {j.medida}")
    if j.pacotes - n < 200: falhas.append("controle: poucos pacotes")
    t = [x for x in textos() if "Jogador 1" in x]; diz(f"      linha do controle: {t}")
    if not any(re.search(r"Atraso: \d+ ms", x) for x in t): falhas.append("controle: o atraso não aparece na tela")
    if not j.medida or abs(j.medida[2] - 9.81) > 1: falhas.append("controle: a força não chegou")
    if j.posicao != 1: falhas.append(f"controle: a posição registrada não foi para a frente: {j.posicao}")
    j.desenho = 0; time.sleep(3); f = tira("controle-wii"); from PIL import Image; w, h = Image.open(f).size
    adb("emu", "sensor", "set", "gyroscope", "1:2:3"); time.sleep(2); diz(f"medida com giro: {j.medida}")
    if not j.medida or max(abs(a - b) for a, b in zip(j.medida[3:], (1, 2, 3))) > .3: falhas.append("controle: o giro não chegou")
    j.vistos = 0; sh(f"input swipe {w // 2} {int(h * .45)} {w // 2} {int(h * .45)} 800"); time.sleep(1); a = j.vistos; j.vistos = 0; sh("input keyevent 25"); time.sleep(1); b = j.vistos
    diz(f"botões: toque no meio {a}, volume {b}")
    if a != C.BITS["A"] or b != C.BITS["B"]: falhas.append("controle: o A ou o volume não chegaram")
    # a arrumação: o A sai do meio para a esquerda, embaixo das setas, e cresce. O lugar novo aperta, o velho não, e o de outro desenho continua como era
    def aperta(x, y): j.vistos = 0; sh(f"input swipe {int(x)} {int(y)} {int(x)} {int(y)} 700"); time.sleep(1); return j.vistos
    toca("Mudar o lugar e o tamanho dos botões", False, 2); foto("controle-ajuste"); j.vistos = 0
    X, Y = w // 2, int(h * .5); toca("Maior", False, 1); sh(f"input swipe {X} {Y} {int(w * .22)} {Y} 900"); time.sleep(1); foto("controle-arrastado")
    for _ in range(3): toca("Menor", False, 1)
    if j.vistos: falhas.append(f"controle: o jogo recebeu botões no ajuste: {j.vistos}")
    toca("Pronto", False, 2); f = tira("controle-arrumado"); novo = aperta(w * .2, h * .46); velho = aperta(w * .5, h * .46); diz(f"arrumado: lugar novo {novo}, velho {velho}")
    if novo != C.BITS["A"] or velho: falhas.append("controle: o A não ficou no lugar escolhido")
    sh("am force-stop app.forja.controle"); time.sleep(4); sh("am start -W -n app.forja.controle/app.forja.celular.TelaControle", ok=False); time.sleep(6); foto("controle-lista-de-novo"); toca("Tablet de teste.*", False, 4); foto("controle-de-novo")
    novo = aperta(w * .2, h * .46); diz(f"depois de fechar e abrir: {novo}")
    if novo != C.BITS["A"]: falhas.append("controle: a arrumação não ficou guardada")
    j.desenho = 1; time.sleep(3); foto("controle-nunchuk-intacto"); j.desenho = 0; time.sleep(2)
    toca("Mudar o lugar e o tamanho dos botões", False, 2); toca("Original", False, 2); toca("Voltar|VOLTAR", False, 2); toca("Pronto", False, 2); foto("controle-original"); velho = aperta(w * .5, h * .46); diz(f"no original: {velho}")
    if velho != C.BITS["A"]: falhas.append("controle: o Original não voltou")
    # o jogo de Wii fecha e abre um de Switch: o celular entra sozinho e mostra o outro controle, com o direcional
    j.outro(3); time.sleep(14); foto("controle-switch"); t = textos()
    if not any("Nos menus, use o direcional" in x for x in t): falhas.append(f"controle: não trocou sozinho para o do Switch: {t}")
    seg = subprocess.Popen(["adb", "shell", f"input swipe {w // 2} {int(h * .80)} {w - 20} {int(h * .80)} 4000"]); time.sleep(3.3); e1 = j.eixo; seg.wait(); time.sleep(1); diz(f"direcional para a direita: {e1}, solto {j.eixo}")
    if e1[0] < .5 or any(abs(x) > .05 for x in j.eixo): falhas.append("controle: o direcional do Switch não andou")
    j.outro(0); time.sleep(14); foto("controle-wii-de-novo")
    if not any("Topo para a tela" in x for x in textos()): falhas.append("controle: não voltou sozinho para o do Wii")
    j.tchau = False; toca("Sair", False, 3); foto("controle-saiu")
    if not j.tchau: falhas.append("controle: saiu sem avisar")
    # golfe: o celular para baixo, a uns 25 graus do prumo, e torcido. O jogo recebe o controle a prumo, o giro vira junto, e o próximo jogo mantém a posição
    adb("emu", "sensor", "set", "gyroscope", "0:0:0.1"); adb("emu", "sensor", "set", "acceleration", "1.5:-8.9:3.84"); time.sleep(2); toca("Tablet de teste.*", False, 3); foto("controle-golfe"); t = textos()
    diz(f"golfe: posição {j.posicao}, medida {j.medida}, na tela {[x for x in t if 'Posição' in x]}")
    if j.posicao != 2 or not j.medida or max(abs(a - b) for a, b in zip(j.medida[:3], (0, -9.81, 0))) > .3: falhas.append(f"controle: o golfe não chegou para baixo: {j.posicao}, {j.medida}")
    if not any("topo para baixo" in x for x in t): falhas.append("controle: a tela não diz a posição registrada")
    adb("emu", "sensor", "set", "acceleration", "0:0:9.81"); time.sleep(2); m1 = j.medida; r1 = j.registro; j.outro(3); time.sleep(8); diz(f"mexeu: {m1}; no jogo seguinte: posição {j.posicao}, registro {r1} e {j.registro}, {j.medida}")
    if j.posicao != 2 or j.registro != r1 or max(abs(a - b) for a, b in zip(j.medida, m1)) > .3: falhas.append("controle: a posição não ficou até sair")
    toca("Sair", False, 3); toca("Tablet de teste.*", False, 3); diz(f"entrou de novo: posição {j.posicao}, {j.medida}"); foto("controle-ping-pong")
    if j.posicao != 1 or abs(j.medida[2] - 9.81) > .3: falhas.append("controle: entrar de novo não registrou a posição nova")
    j.fim = True
    diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: controle", l) or "FATAL EXCEPTION" in l][-20:]))

def danca():
    """Um jogo de dança: o celular de lado na mão chega como um Wii Remote com os botões para cima, e o ponteiro só existe quando ele aponta"""
    import celular_de_mentira as C, math, shutil
    J = "Prova Just Dance"
    if not os.path.isfile(f"{PROVAS}/Prova Wii Sports.dol"): falhas.append("danca: a prova não compilou"); return
    shutil.copy(f"{PROVAS}/Prova Wii Sports.dol", f"{PROVAS}/{J}.dol"); sh(f"mkdir -p '{D}/Wii/Jogos'"); adb("push", f"{PROVAS}/{J}.dol", D + "/Wii/Jogos/", t=300)
    recomeca(); toca("Wii", False, 3); procura(12); toca(J + ", Wii", espera=4); toca("Celular como controle", espera=3); confere("danca-pagina", "Como segurar para dançar", "Celulares")
    acha("Tudo numa pasta só")
    if any("câmera" in t for t in textos()): falhas.append("danca: a câmera ainda aparece na página")
    recomeca(); toca("Wii", False, 3); toca(J + ", Wii", espera=4); toca("Jogar", False, 45)
    if not jogo_na_tela("dolphin"): return
    adb("emu", "sensor", "set", "acceleration", "9.81:0:0"); time.sleep(20)
    adb("push", "prova.dex", "/data/local/tmp/ponte.dex"); ponte = subprocess.Popen(["adb", "shell", "CLASSPATH=/data/local/tmp/ponte.dex app_process / PonteUdp 47900 47813"], stdout=subprocess.PIPE); ponte.stdout.readline(); adb("forward", "tcp:47900", "tcp:47900")
    c = C.Celular(); feito = []
    def olha():
        if not feito and any("como controle?" in x for x in textos()): feito.append(1); toca("Usar|USAR", False, 1)
    if not (c.acha(30) and c.pede(90, olha)): falhas.append("danca: o celular não entrou"); return
    for k in range(20):
        im = quadro(tira(f"danca-liga-{k:02d}"))
        if cor(im, 60, 455)[0] > 128: break
        c.botoes = C.BITS["B"]; time.sleep(8); c.botoes = 0; time.sleep(4)
    def ve(nome):
        time.sleep(10); r = []
        for q in range(4): f = tira(f"danca-{nome}-{q}"); im = quadro(f); r.append(([cor(im, x, 350)[0] for x in (60, 120, 180)], azul(f))); time.sleep(3)
        diz(f"      {nome}: {r}"); return r[-1]
    longe = lambda a, b: max(abs(x - y) for x, y in zip(a[0], b[0]))
    c.botoes = C.BITS["centro"]; time.sleep(1); c.botoes = 0
    aponta = ve("aponta"); c.mexe = lambda t: (9.81, 0, 0, 0, 0, 0); direita = ve("mao-direita"); c.mexe = lambda t: (-9.81, 0, 0, 0, 0, 0); esquerda = ve("mao-esquerda"); c.mexe = lambda t: (0, -9.81, 0, 0, 0, 0); baixo = ve("topo-para-baixo"); c.mexe = lambda t: (0, 0, 9.81, 0, 0, 0); volta_ = ve("aponta-de-novo")
    if longe(aponta, direita) > 6 or longe(aponta, esquerda) > 6: falhas.append(f"danca: de lado, a força não chega como a do Wii Remote: {aponta}, {direita}, {esquerda}")
    if longe(aponta, baixo) < 15: falhas.append("danca: virar o celular não muda a força")
    if not aponta[1] or not volta_[1]: falhas.append("danca: sem ponteiro ao apontar")
    if direita[1] or esquerda[1]: falhas.append("danca: o ponteiro ficou com o celular de lado")
    c.sai(); time.sleep(3); volta(); time.sleep(3); sh("input keyevent 3"); time.sleep(4); ponte.kill()
    diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: (celular|movimento)", l) or "FATAL EXCEPTION" in l][-30:]))

def quatro_celulares():
    """Quatro celulares de uma vez, cada um um jogador: no Wii e no Wii U com um programa de teste, e no Switch só o motor, porque nenhum jogo roda aqui"""
    import celular_de_mentira as C
    def abre(aba, jogo, proc, espera):
        recomeca(); toca(aba, False, 3); procura(12); toca(jogo, espera=4); toca("Celular como controle", espera=3); toca("Celulares", espera=2); foto(f"quatro-{proc}-escolha"); toca("Quatro, um por jogador", False, 3)
        recomeca(); toca(aba, False, 3); toca(jogo, espera=4); toca("Jogar", False, espera); return jogo_na_tela(proc)
    def liga():
        adb("push", "prova.dex", "/data/local/tmp/ponte.dex"); p = subprocess.Popen(["adb", "shell", "CLASSPATH=/data/local/tmp/ponte.dex app_process / PonteUdp 47900 47813"], stdout=subprocess.PIPE); p.stdout.readline(); adb("forward", "tcp:47900", "tcp:47900")
        l = []
        for i in range(4):
            c = C.Celular(f"Celular {i + 1}"); feito = []
            def olha():
                if not feito and any("como controle?" in x for x in textos()): feito.append(1); toca("Usar|USAR", False, 1)
            if not c.acha(30) or not c.pede(60, olha): falhas.append(f"quatro: o celular {i + 1} não entrou"); break
            l.append(c); diz(f"celular {i + 1}: jogador {c.jogador}, desenho {c.desenho}")
            if i == 1: time.sleep(2); foto("quatro-dois-de-quatro")
        if [c.jogador for c in l] != [1, 2, 3, 4]: falhas.append(f"quatro: jogadores {[c.jogador for c in l]}")
        else:
            quinto = C.Celular("Celular 5")
            if quinto.acha(10) and quinto.pede(4): falhas.append("quatro: entrou um quinto")
        return p, l
    def fim(p, l):
        for c in l: c.sai()
        time.sleep(1); p.kill(); volta(); time.sleep(2); sh("input keyevent 3"); time.sleep(5)
    J = "Quatro jogadores so com botoes"
    if not os.path.isfile(f"{PROVAS}/{J}.dol"): falhas.append("quatro: a prova de Wii não compilou")
    else:
        sh(f"mkdir -p '{D}/Wii/Jogos'"); adb("push", f"{PROVAS}/{J}.dol", D + "/Wii/Jogos/", t=300)
        if abre("Wii", J + ", Wii", "dolphin", 45):
            adb("emu", "sensor", "set", "acceleration", "9.81:0:0"); time.sleep(15); p, l = liga(); time.sleep(12); foto("quatro-wii")
            aceso = lambda f: [min(ponto(f, 200 + i * 80, 200)) > 180 for i in range(4)]
            for i, c in enumerate(l):
                for _ in range(3):   # o primeiro botão liga o Wii Remote, como no console
                    c.botoes = C.BITS["A"]; time.sleep(6); v = aceso(tira(f"quatro-wii-{i + 1}")); c.botoes = 0; time.sleep(3)
                    if v[i]: break
                diz(f"Wii, A do celular {i + 1}: {v}")
                if v != [k == i for k in range(4)]: falhas.append(f"quatro: no Wii, o A do celular {i + 1} acendeu {v}")
            fim(p, l)
    if not os.path.isdir(DANCA): falhas.append("quatro: a prova de Wii U não compilou")
    else:
        sh(f"mkdir -p '{D}/Wii U/Jogos'"); adb("push", DANCA, D + "/Wii U/Jogos/", t=300)
        adb("emu", "sensor", "set", "acceleration", "0:9.81:0"); sh("settings put system accelerometer_rotation 0; settings put system user_rotation 0", ok=False); time.sleep(3)   # o jogo de antes deixou o aparelho deitado
        if abre("Wii U", "Prova Just Dance, Wii U", "wiiu", 45):
            p, l = liga(); time.sleep(5)
            if l:
                v = []
                for nome, m in (("deitado", (0, 0, 9.81, 0, 0, 0)), ("de-lado", (9.81, 0, 0, 0, 0, 0))): l[0].mexe = lambda t, m=m: m; time.sleep(5); v.append(g_da_tela(f"quatro-wiiu-{nome}"))
                diz(f"Wii U, força do celular 1: {v}")
                if max(abs(a - b) for a, b in zip(*v)) < .5: falhas.append("quatro: no Wii U, a força não chegou")
            t = [x for x in open(f"{SAIDA}/logcat.txt", errors="replace") if "movimento: Wii U" in x]; diz("".join(t[-1:]))
            fim(p, l)
    motor_da_switch(); t = [x for x in open(f"{SAIDA}/logcat.txt", errors="replace") if "prova de quatro" in x]; diz("".join(t[-1:]))
    if not any("vagas 2 e 3, movimento true true, botão true" in x for x in t): falhas.append("quatro: o motor de Switch não deu lugar aos quatro")
    diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: (celular|movimento)", l) or "FATAL EXCEPTION" in l][-50:]))

def nunchuk():
    """O jogo que pede para tirar o Nunchuk já abre sem ele, e o botão da tela e o do menu o põem e tiram com o jogo aberto"""
    log = lambda: [l.split("dolphin: ")[1].strip() for l in open(f"{SAIDA}/logcat.txt", errors="replace") if "Forja" in l and "dolphin: controles" in l]
    sh(f"mkdir -p '{D}/Wii/Jogos'")
    for n in ("Prova de Wii", "Prova Wii Sports", "Prova Wii Sports Resort", "Prova Wii Sports Resort sem giro"): adb("push", f"{PROVAS}/{n}.dol", D + "/Wii/Jogos/", t=300)
    recomeca(); toca("Wii", False, 3); procura(12)
    def abre(j): recomeca(); toca("Wii", False, 3); toca(j + ", Wii", espera=4); toca("Jogar", False, 40); return jogo_na_tela("dolphin")
    def ve(nome, quer):
        """A cor que o programa de teste dá ao Nunchuk do jogador 1"""
        for k in range(8):
            c = ponto(tira(f"nunchuk-{nome}-{k}"), 590, 290); r = c[0] > 200 and c[2] < 60 and (c[1] > 200 if quer else c[1] < 60)
            if r: break
            time.sleep(5)
        diz(f"nunchuk, {nome}: cor {c}, esperado {'com' if quer else 'sem'}: {r}")
        if not r: falhas.append(f"nunchuk: {nome}, o jogo {'não vê o' if quer else 'ainda vê o'} Nunchuk")
    if abre("Prova Wii Sports Resort"):
        diz(f"Resort: {log()[-1:]}"); foto("nunchuk-resort")
        if not log() or ", remoto," not in log()[-1]: falhas.append("nunchuk: o Resort não abriu só com o Wii Remote")
        ve("resort-abre", False)
        if not toca("Ligar o Nunchuk", False, 3): return
        diz(f"Resort: {log()[-1:]}"); confere("nunchuk-resort-ligado", "Tirar o Nunchuk")
        if ", nunchuk," not in log()[-1]: falhas.append("nunchuk: o botão não ligou o Nunchuk no Resort")
    # a biblioteca do programa com giro só conhece o MotionPlus, então quem diz se o Nunchuk chegou é o outro
    if abre("Prova Wii Sports Resort sem giro"):
        ve("abre", False)
        toca("Ligar o Nunchuk", False, 3); ve("ligado", True); toca("Tirar o Nunchuk", False, 3); ve("tirado", False)
        volta(); time.sleep(2); foto("nunchuk-menu"); toca("Ligar o Nunchuk", False, 3); ve("ligado-no-menu", True)
    if abre("Prova Wii Sports"):
        confere("nunchuk-sports", "Tirar o Nunchuk"); diz(f"Sports: {log()[-1:]}, extensão no pacote: {ponto(tira('nunchuk-sports-pacote'), 60, 455)}")
        if ", nunchuk," not in log()[-1]: falhas.append("nunchuk: o Wii Sports não abriu com o Nunchuk")
    if abre("Prova de Wii"):
        if any("Nunchuk" in t for t in textos()): falhas.append("nunchuk: o botão apareceu num jogo que não é de esporte")
        volta(); time.sleep(2); confere("nunchuk-outro-menu", "Tirar o Nunchuk")
    diz("\n".join(log()[-30:]))
def saida_wii():
    """Sair pelo menu do próprio jogo volta à biblioteca; um jogo que para de vez não troca o ponto bom, e um ponto que não anda abre o save logo. Nenhum ponto é apagado"""
    W = D + "/Wii/Jogos"; sh(f"mkdir -p '{W}'")
    for n in ("Prova de saida", "Prova sem titulo"):
        if not os.path.isfile(f"{PROVAS}/{n}.dol"): falhas.append("saida: a prova não compilou"); diz(open(PROVAS + "/erro.txt", errors="replace").read()[-3000:] if os.path.isfile(PROVAS + "/erro.txt") else "sem registro"); return
        adb("push", f"{PROVAS}/{n}.dol", W + "/", t=300)
    from PIL import Image
    def registro_(r): return [l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r, l)]
    def vivo(): return bool(sh(f"pidof {PAC}:dolphin", ok=False).strip())
    def pagina(jogo): recomeca(); toca("Wii", False, 3); return toca(jogo + ", Wii", espera=4)
    def joga(botao, f):
        toca(botao, False, 8)
        c = -1
        for _ in range(20):   # a prova só ouve os botões depois de 60 quadros, e o Android virtual desenha poucos por segundo
            time.sleep(5); c = conta(tira(f))
            if c >= 18: break
        return c
    def aperta(letra, depois=""):
        L, H = Image.open(tira("saida-antes-" + letra)).size; x, y = {"A": (.914, .79), "B": (.90, .52)}[letra]
        sh(f"input swipe {int(L * x)} {int(H * y)} {int(L * x) + 6} {int(H * y)} 2500{depois}", ok=False)
    def ponto_(): return sh(f"cd '{D}/Wii/Por jogo'; find . -name auto.dolphin | while read x; do md5sum \"$x\"; done", ok=False).strip()
    def sai(n): volta(); toca("Sair do jogo", False, 14); foto(n)
    def espera_fechar(s):
        t = time.time()
        while vivo() and time.time() - t < s: time.sleep(1)
        return round(time.time() - t)
    if not pagina("Prova de saida"): return
    a = joga("Jogar", "saida-1"); time.sleep(8); sai("saida-1-fora"); p1 = ponto_(); diz(f"saida: conta {a}; ponto {p1}")
    if a < 0 or not p1: falhas.append("saida: a prova não abriu, ou o ponto não foi guardado"); diz("\n".join(registro_(r"Forja *:")[-40:])); return
    # o botão Início do menu do jogo: "Voltar ao menu do Wii"
    pagina("Prova de saida"); b = joga("Continuar de onde parou", "saida-2"); aperta("A"); s = espera_fechar(40); time.sleep(3); foto("saida-menu"); l = textos()
    diz(f"saida: voltou ao ponto em {b}; o motor fechou {s} s depois de pedir o menu; na tela {l[:12]}; ponto igual {ponto_() == p1}")
    if vivo() or not registro_("de volta à biblioteca a pedido do jogo"): falhas.append("saida: pedir o menu do Wii não voltou à biblioteca")
    if b < a: falhas.append("saida: não continuou do ponto")
    if ponto_() != p1: falhas.append("saida: o ponto de antes mudou ao sair pelo menu do jogo")
    if any("O jogo parou" in t for t in l): falhas.append("saida: a saída pelo menu virou um aviso de jogo parado")
    pagina("Prova de saida"); confere("saida-pagina-depois", "Jogar")
    if any("Continuar de onde parou" in t for t in textos()): falhas.append("saida: a página ainda oferece o ponto de antes da saída")
    # o jogo que trava: a pergunta vem, e o ponto de antes fica
    c = joga("Jogar", "saida-3"); aperta("B"); time.sleep(14); foto("saida-parou"); l = textos(); diz(f"saida: travado, na tela {l[:12]}")
    if not any("O jogo parou" in t for t in l): falhas.append("saida: o jogo travou e nada avisou")
    sh("input keyevent 3"); time.sleep(12)
    if ponto_() != p1: falhas.append("saida: o jogo travado trocou o ponto bom")
    sh(f"am start -n {PAC}/app.forja.dolphin.JogoDolphin", ok=False); time.sleep(3); recomeca()
    # um ponto ruim, como os que a 0.1.24 guardava: o jogo trava no mesmo instante em que a pessoa sai dele
    f = [l for l in sh(f"find '{D}/Wii/Por jogo' -type d -name Estados", ok=False).split("\n") if "saida" in l]
    sh(f"rm -f '{f[0]}/deixado'") if f else None
    pagina("Prova de saida"); joga("Continuar de onde parou", "saida-4"); aperta("B", "; sleep 1.2; input keyevent 3"); time.sleep(12); p2 = ponto_(); diz(f"saida: o ponto do jogo já travado foi guardado: {p2 != p1}")
    sh(f"kill -9 $(pidof {PAC}:dolphin)", ok=False); pagina("Prova de saida"); antes = len(registro_("o jogo parou depois do ponto")); t = time.time(); toca("Continuar de onde parou", False, 2)
    while len(registro_("o jogo parou depois do ponto")) == antes and time.time() - t < 90: time.sleep(1)
    s = round(time.time() - t); time.sleep(20); c = -1
    for k in range(8):
        c = conta(tira("saida-5"))
        if c >= 0: break
        time.sleep(5)
    diz(f"saida: o ponto que não anda foi deixado em {s} s, e o jogo abriu de novo, conta {c}; o ponto continua no disco {ponto_() == p2}")
    if p2 == p1: falhas.append("saida: o teste não conseguiu fazer um ponto ruim")
    elif len(registro_("o jogo parou depois do ponto")) == antes or c < 0: falhas.append("saida: o ponto que não anda deixou a tela parada")
    if ponto_() != p2: falhas.append("saida: o ponto ruim foi apagado")
    sai("saida-5-fora")
    # o jogo que pede outro título que não está instalado
    pagina("Prova sem titulo"); joga("Jogar", "saida-6"); time.sleep(25); foto("saida-sem-titulo"); l = textos(); diz(f"saida: sem título, na tela {l[:12]}")
    if not any("O jogo parou" in t for t in l): falhas.append("saida: o título que falta não avisou")
    toca("Voltar à biblioteca", False, 10); foto("saida-sem-titulo-fora")
    if vivo(): falhas.append("saida: Voltar à biblioteca não fechou o jogo")
    diz("\n".join(registro_(r"Forja *: dolphin|NAND|AndroidRuntime")[-60:]))


def motor_da_switch():
    """O motor de Switch com Joy-Con abre no lugar do oficial, conhece dois jogadores com celular e aceita o movimento deles. Sem jogo: nenhum roda aqui"""
    recomeca(); diz(sh(f"su 0 am start -W -n {PAC}/dev.peanuts.app.GameActivity --es forja.ver movimento --es title_id 0100000000010000", ok=False)); time.sleep(25); foto("celular-switch")
    l = [x for x in open(f"{SAIDA}/logcat.txt", errors="replace") if "movimento: " in x and ("Switch" in x or "prova do motor" in x)]; diz("".join(l[-4:]))
    if not any("vagas 0 e 1, movimento true true, botão true" in x for x in l): falhas.append("celular: o motor de Switch com Joy-Con não abriu"); diz("\n".join(x for x in open(f"{SAIDA}/logcat.txt", errors="replace").read().split("\n") if re.search(r"UnsatisfiedLink|E AndroidRuntime|F DEBUG|nxhost", x))[-6000:])

def leve():
    """O motor de Switch do Forja abre e aceita quatro celulares; um aparelho simples começa leve em todos os consoles, e um forte fica como sempre foi"""
    log = lambda k: [x for x in open(f"{SAIDA}/logcat.txt", errors="replace") if k in x]
    recomeca(); diz(sh(f"su 0 am start -W -n {PAC}/dev.peanuts.app.GameActivity --es forja.ver movimento --es motor forja --es title_id 0100000000010000", ok=False)); time.sleep(25); foto("motor-forja"); sh(f"am force-stop {PAC}"); time.sleep(3)
    diz("".join(log("motor de Switch:") + log("movimento: ")[-4:]))
    if not any("o do Forja" in x and "não abriu" not in x for x in log("motor de Switch:")) or not any("vagas 0 e 1, movimento true true, botão true" in x for x in log("movimento: ")): falhas.append("leve: o motor do Forja não abriu")
    P = f"/data/data/{PAC}/shared_prefs/launcher.xml"
    def prova(placa, *quer):
        sh(f"am force-stop {PAC}"); do_app(f"sed -i /forja_placa_teste/d {P}"); placa and sh(f"su 0 sed -i 's#</map>#<string name=\"forja_placa_teste\">{placa}</string></map>#' {P}", ok=False)
        for t in ("0100F2C0115B6000", "01006E001823C000", "0100000000010000"):
            sh(f"su 0 am start -W -n {PAC}/dev.peanuts.app.GameActivity --es forja.ver leve --es title_id {t}", ok=False); time.sleep(4); sh(f"am force-stop {PAC}")
            l = (log("leve: ") or [""])[-1]; diz(f"{t}: {l}")
            for k in quer:
                if k not in l: falhas.append(f"leve: {placa or 'forte'} {t}: faltou {k}")
            if t.startswith("0100F2") and "DM_VK_FB_SNAP=1" not in l: falhas.append("leve: o chão dos santuários ficou sem o conserto")
            if "DM_VK_NO_SHADOWS" in l or "DM_LSFG=1" in l: falhas.append("leve: o modo leve ou o gerador ligou sozinho")
    prova("", "força 3", "tela 0", "ritmo false", "núcleos false")
    prova("Adreno (TM) 710", "força 1", "tela 720", "núcleos true", "nível 1")
    recomeca()
    if toca("Ajustes( \\(X\\))?", False, 4):
        foto("leve-ajustes"); toca("Avançado", espera=3); toca("Desempenho", espera=4)
        for _ in range(8):
            if any("Tela em 720p" in t for t in textos()): break
            sh("input swipe 540 1700 540 700 400"); time.sleep(1)
        foto("leve-720"); t = textos(); diz(f"      ajustes: {t[:60]}")
        if not any("Tela em 720p" in x for x in t): falhas.append("leve: a chave da tela em 720p não apareceu")


import subprocess   # o registro vai sendo escrito aqui fora: se o Android virtual cair, o motivo fica
registro = subprocess.Popen(["adb", "logcat"], stdout=open(f"{SAIDA}/logcat.txt", "wb"), stderr=subprocess.DEVNULL)
try:
    diz("abis " + sh("getprop ro.product.cpu.abilist").strip())
    diz("instalar: " + adb("install", "-r", APK, t=600).decode().strip())
    sh("settings put system accelerometer_rotation 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put secure immersive_mode_confirmations confirmed", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    recomeca(); textos(); recomeca()
    P = os.environ.get("PARTE", "snes")
    if P == "leve": leve()
    if P == "dolphin-nunchuk": nunchuk()
    elif P == "dolphin-saida": saida_wii()
    elif P.startswith("dolphin"): dolphin(P)
    if P == "wiiu": wiiu(); efeitos_wiiu(); queda_wiiu(); leva_wiiu()
    if P == "celular": celular()
    if P == "celular-danca": danca()
    if P == "celular-quatro": quatro_celulares()
    if P == "snes": toca("SNES", False, 3); confere("snes-vazio", "Coloque seus jogos de Super Nintendo", "Vale qualquer formato")
    S, N = D + "/Super Nintendo/Jogos", D + "/Nintendo 64/Jogos"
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
        arv = sh(f"find '{D}/Super Nintendo/Por jogo' '{D}/Nintendo 64/Por jogo' | sort"); diz(arv)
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
        recomeca(); toca("Todos", False, 3); confere("todos", "Nintendo 64"); falhas.extend([] if acha("SUPER NINTENDO|Super Nintendo") else ["todos: sem o Super Nintendo"]); recomeca(); toca("SNES", False, 3)
        toca(r"Ajustes \(X\)", False, 3); toca("Ajustes do Super Nintendo", espera=3); confere("ajustes-snes", "Ajustes do Super Nintendo", "Pasta de jogos", "Imagem", "Som")
        toca("Imagem", espera=3); confere("ajustes-snes-imagem", "Filtro", "Proporção da tela")
        recomeca(); toca("SNES", False, 3); toca("[Pp]erspectiva, Super Nintendo", espera=4); toca("Imagem", espera=3); toca("Proporção da tela", espera=2); toca(r"Como na TV \(4:3\)", espera=2)   # a tela larga usa outro núcleo, e o ponto de um não abre no outro
        if acha("Trocar", False): toca("Trocar", False, 2)
        a, b = outro_aparelho("snes", "SNES", "[Pp]erspectiva, Super Nintendo", "snes", "Super Nintendo/Jogos/perspectiva.sfc", lambda f: f); mesmo("snes", a, b)
    if P == "n64":
        toca("N64", False, 3); procura(15); confere("n64-lista", "6 jogos", "Super Mario 64")
        arv = sh(f"find '{D}/Super Nintendo/Por jogo' '{D}/Nintendo 64/Por jogo' | sort"); diz(arv)
        capas = sh(f"ls -l /data/data/{PAC}/files/capas-mais", ok=False) or adb("shell", f"run-as {PAC} ls files/capas-mais", ok=False).decode(); diz("capas: " + capas)
        anda("n64", "[Cc]ontrole, Nintendo 64", "n64", ["22", "19"], (0, .06, 1, .4))
        for j, nome in (("Wizard of the Board, Nintendo 64", "tabuleiro"), ("Lunar Assault 64, Nintendo 64", "lunar")):
            recomeca(); toca("N64", False, 3); toca(j, espera=3); toca("Jogar", False, 20)
            for k in range(6):   # Start e A, para passar das aberturas
                foto(f"n64-{nome}-{k}"); sh("input tap 540 2275; sleep 1; input tap 880 2005", ok=False); time.sleep(9)
            jogo_na_tela("n64"); foto(f"n64-{nome}-fim"); volta(); toca("Sair do jogo", espera=5)
        for j in ("[Cc]oordenadas, Nintendo 64", "Super Mario 64, Nintendo 64", "[Aa]lfa, Nintendo 64"):
            recomeca(); toca("N64", False, 3); toca(j, espera=3); toca("Jogar", False, 14); jogo_na_tela("n64"); foto("n64-jogo"); volta(); foto("n64-menu"); toca("Sair do jogo", espera=5)
        a, b = outro_aparelho("n64", "N64", "[Cc]ontrole, Nintendo 64", "n64", "Nintendo 64/Jogos/controle.z64.gz", lambda f: f); mesmo("n64", a, b)
except Exception as e:
    falhas.append(f"parou: {e!r}"); diz(f"FALHA parou: {e!r}")
    try: foto("parou")
    except Exception: pass
registro.kill(); t = open(f"{SAIDA}/logcat.txt", errors="replace").read()
quedas = [l for l in t.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|UnsatisfiedLinkError|Process: app\.forja|ANR in app\.forja", l)]
open(f"{SAIDA}/quedas.txt", "w").write("\n".join(l for l in t.splitlines() if re.search(r" [EF] (AndroidRuntime|libc|DEBUG)\b|Forja", l))[-300000:])
diz(f"\n{len(falhas)} falha(s): {falhas}\nquedas: {quedas[:20]}")
open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
