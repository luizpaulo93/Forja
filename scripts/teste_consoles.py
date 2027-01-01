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
                X = int(e + x * (d - e)); p = subprocess.Popen(["adb", "shell", f"input swipe {X} {H // 2} {X + 4} {H // 2} 9000"]); time.sleep(7.5); f = tira(f"wii-ponteiro-{int(x * 100)}"); p.wait(); v.append(azul(f)); diz(f"      ponteiro em {x} 0.5: a prova o vê em {v[-1]}")
            if not all(v) or not .2 < v[1][0] - v[0][0] < .5: falhas.append("wii: o ponteiro não segue o dedo")
            # em pé, um pouco torto, como no colo: o ponteiro tem de ficar no mesmo lugar
            adb("emu", "sensor", "set", "acceleration", "3:9:2"); time.sleep(6); X = int(e + .65 * (d - e)); p = subprocess.Popen(["adb", "shell", f"input swipe {X} {H // 2} {X + 4} {H // 2} 9000"]); time.sleep(7.5); f = tira("wii-ponteiro-em-pe"); p.wait(); w = azul(f)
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
def cameras(): return re.findall(r"Client Package Name: ([\w.]+)", sh("dumpsys media.camera", ok=False))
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


def camera():
    """A câmera no lugar do Wii Remote: só no jogo da lista, desligada de fábrica, com a permissão pedida só ao ligar, e o movimento de uma pessoa chegando ao jogo"""
    import statistics
    for p in (PROVA, DANCA):
        if not os.path.isdir(p): falhas.append("camera: a prova não compilou"); return
        sh(f"mkdir -p '{D}/Wii U/Jogos'"); adb("push", p, D + "/Wii U/Jogos/", t=300)
    sh(f"pm revoke {PAC} android.permission.CAMERA", ok=False)
    recomeca(); toca("Wii U", False, 3); procura(12); toca("Prova do Forja, Wii U", espera=4); acha("Tudo numa pasta só")
    if any("Jogar com a câmera" in t for t in textos()): falhas.append("camera: a opção apareceu num jogo fora da lista")
    recomeca(); toca("Wii U", False, 3); toca("Prova Just Dance, Wii U", espera=4); confere("camera-pagina", "Jogar com a câmera")
    toca("Jogar com a câmera", espera=3); foto("camera-permissao"); diz(f"      permissão: {textos()[:20]}")
    if not toca("While using the app|Durante o uso do app", False, 4): return
    foto("camera-ligada"); acha("Mão que segura o controle") or falhas.append("camera-ligada: sem a escolha da mão"); diz(f"câmera em uso na página: {cameras()}")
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
    # aqui sai uma leitura a cada 2 segundos, e uma que falha aparece na tela: olha algumas vezes
    if not any(acha("Vejo você", False) or time.sleep(3) for _ in range(5)): falhas.append("camera: não viu a pessoa")
    if not any(t == "A" for t in textos()): toca("Vejo você", False, 2)
    p = acha("A|Controle da câmera, A", False)
    if p:
        seg = subprocess.Popen(["adb", "shell", f"input swipe {p[0]} {p[1]} {p[0]} {p[1]} 9000"]); time.sleep(3); a = g_da_tela("camera-botao-a"); diz(f"com o A apertado: {a}")
        if min(a) < 1.9: falhas.append("camera: o botão A não chegou ao jogo")
        seg.wait()
    # um controle de verdade continua a apertar os botões do jogo, com a câmera ligada
    c = Controle(1); time.sleep(6); c.botoes(True, 304, 305); time.sleep(3); a = g_da_tela("camera-controle"); c.botoes(False, 304, 305); diz(f"com o A do controle: {a}")
    if min(a) < 1.9: falhas.append("camera: o botão do controle de verdade não chegou ao jogo")
    c.sai()
    volta(); time.sleep(2); foto("camera-menu"); volta(); time.sleep(3)
    sh("input keyevent 3"); time.sleep(6); diz(f"câmera em uso depois de sair: {cameras()}")
    if PAC in cameras(): falhas.append("camera: continuou ligada fora do jogo")
    adb("emu", "sensor", "set", "acceleration", "0:9.81:0"); time.sleep(2)   # em pé de novo
    recomeca(); toca("Wii U", False, 3); toca("Prova Just Dance, Wii U", espera=4); toca("Jogar com a câmera", espera=3); toca("Abrir pelo save do jogo|Jogar", espera=45); z = g_da_tela("camera-desligada"); diz(f"desligada: {z}, em uso {cameras()}")
    if cameras() or max(z) > -1.9: falhas.append("camera: desligada, ainda agiu")
    diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: movimento", l)][-60:]))


def cor(im, x, y):
    """A cor de um lugar da prova de Wii, sem procurar as bordas de novo a cada um"""
    i, (a, b, c, d) = im; return i.getpixel((min(int(a + x * (c - a) / 640), i.width - 1), int(b + y * (d - b) / 480)))
def camera_wii(parte):
    """Duas pessoas na frente da câmera, cada uma com o seu Wii Remote, num programa de teste que mostra a força, o giro e os botões dos dois. Três partes, cada uma no seu Android,
    porque ali o console anda a menos de um décimo da velocidade: camera-wii (força e botões), -nunchuk (força, com o Nunchuk na outra mão) e -giro (o MotionPlus)"""
    J = "Prova Wii Sports Resort" if "giro" in parte else "Prova Wii Sports"
    import statistics
    if not os.path.isfile(f"{PROVAS}/{J}.dol"): falhas.append("camera-wii: a prova não compilou"); return
    sh(f"mkdir -p '{D}/Wii/Jogos'")
    for n in ("Prova de Wii", J): adb("push", f"{PROVAS}/{n}.dol", D + "/Wii/Jogos/", t=300)
    sh(f"pm grant {PAC} android.permission.CAMERA", ok=False)
    recomeca(); toca("Wii", False, 3); procura(12); toca("Prova de Wii, Wii", espera=4); acha("Tudo numa pasta só")
    if any("Jogar com a câmera" in t for t in textos()): falhas.append("camera-wii: a opção apareceu num jogo fora da lista")
    recomeca(); toca("Wii", False, 3); toca(J + ", Wii", espera=4); toca("Jogar com a câmera", espera=3); confere("camera-wii-uma", "Pessoas na frente da câmera", "Mão que segura o controle", "Outra mão"); acha("Controle ligado") or falhas.append("camera-wii: sem a opção do controle")
    if "uma" not in parte: toca("Pessoas na frente da câmera", espera=2); foto("camera-wii-escolha"); toca("Duas", False, 3); confere("camera-wii-duas", "Mão do jogador 1", "Mão do jogador 2")
    if "nunchuk" in parte: toca("Outra mão", espera=2); toca("Segura o Nunchuk", False, 3)
    recomeca(); toca("Wii", False, 3); toca(J + ", Wii", espera=4); toca("Jogar", False, 45)
    if not jogo_na_tela("dolphin"): return
    diz("deitar: " + adb("emu", "sensor", "set", "acceleration", "9.81:0:0").decode().strip()); time.sleep(25)
    # os dois ligam ao mesmo tempo, e o programa de teste precisa ligar cada um de novo (prova.c); a pessoa da foto está sempre com o braço no B, que é o que liga.
    # Com o Nunchuk na outra mão não há botões com o corpo: quem aperta é o controle de cada um
    cs = [Controle(1), Controle(2)] if "nunchuk" in parte else []
    for k in range(20):
        im = quadro(tira(f"camera-wii-liga-{k:02d}")); w = [cor(im, x, 455)[0] > 128 for x in ((60,) if "uma" in parte else (60, 120))]
        if all(w): break
        for c in cs: c.botoes(True, 304)
        time.sleep(12)
        for c in cs: c.botoes(False, 304)
    diz(f"força nos pacotes: {w}, depois de {k} olhadas")
    quais = (0,) if "uma" in parte else (0, 1); v = []
    for k in range(18):
        im = quadro(tira(f"camera-wii-anda-{k:02d}")); v.append([[cor(im, x, y) for x in (60, 120, 180, 260, 320, 380)] for y in (350, 410)])
    diz(f"      na tela: {textos()[:40]}; câmera em uso: {cameras()}")
    for j in quais:
        s = [[q[j][i] for q in v] for i in range(6)]; diz(f"jogador {j + 1}: força {[[c[0] for c in x] for x in s[:3]]}")
        if all(c[1] == 0 and c[0] > 60 for c in s[0]): falhas.append(f"camera-wii: o jogo não achou o Wii Remote {j + 1}"); continue
        if max(statistics.pstdev(c[0] for c in x) for x in s[:3]) < .5:   # a pessoa da foto só balança um pouco
            falhas.append(f"camera-wii: a força do jogador {j + 1} não chegou")
    if "giro" in parte:
        g = lambda im, j: [cor(im, x, (350, 410)[j]) for x in (260, 320, 380)]; sem = lambda c: c[1] == 0 and c[0] > 200
        for k in range(16):
            im = quadro(tira(f"camera-wii-giro-{k:02d}"))
            if not any(sem(g(im, j)[0]) for j in quais): break
            time.sleep(12)
        v = [im] + [(time.sleep(3), quadro(tira(f"camera-wii-gira-{k:02d}")))[1] for k in range(10)]
        gira = []
        for j in quais:
            s = [g(im, j) for im in v]; diz(f"giro do jogador {j + 1}: {[[c[0] for c in x] for x in s]}")
            if all(sem(x[0]) for x in s): falhas.append(f"camera-wii: o jogador {j + 1} ficou sem o MotionPlus")
            else: gira.append(max(abs(x[i][0] - 132) for x in s for i in range(3)))
        # aqui a câmera lê uma imagem a cada 3 segundos, e o giro é um pulso curto entre duas: basta ver o de um dos dois
        if gira and max(gira) < 8: falhas.append("camera-wii: o giro não chegou")
    if "uma" not in parte and not any(acha("Vejo vocês dois", False) or time.sleep(4) for _ in range(5)): falhas.append("camera-wii: não viu as duas pessoas")
    # a mão não leva o ponteiro: sem dedo nem direcional, ele fica no meio
    o = [(time.sleep(4), azul(tira(f"camera-wii-sem-mira-{k}")))[1] for k in range(4)]; diz(f"ponteiro sem ninguém apontar: {o}")
    if any(p and max(abs(p[0] - .5), abs(p[1] - .5)) > .12 for p in o): falhas.append(f"camera-wii: a câmera ainda leva o ponteiro: {o}")
    # a mão da foto está torta: a mira tem de contar o mesmo giro que a gravidade, senão o jogo a larga
    f = tira("camera-wii-mira"); H = quadro(f)[0].height; e, _, d, _ = quadro(f)[1]; v = []
    for x in (.30, .65):
        # o dedo fica parado, e a mira tem de chegar: neste Android sem folga o jogo anda poucas imagens por segundo, então ela é olhada até parar de andar
        X = int(e + x * (d - e)); q = subprocess.Popen(["adb", "shell", f"input swipe {X} {H // 2} {X + 4} {H // 2} 28000"]); o = []
        for k in range(5):
            time.sleep(5 if k == 0 else 3); o.append(azul(tira(f"camera-wii-mira-{int(x * 100)}-{k}")))
            if k and o[-1] and o[-2] and abs(o[-1][0] - o[-2][0]) < .02 and (not v or v[0] and o[-1][0] - v[0][0] > .2): break
        q.wait(); v.append(o[-1]); diz(f"      dedo em {x} 0.5: a prova o vê em {o}")
    if cs: diz("com controles ligados, o dedo não é a mira: quem mira é a mão ou o direcional direito")
    elif not all(v) or not .2 < v[1][0] - v[0][0] < .5: falhas.append("camera-wii: a mira não segue o dedo com a câmera ligada")
    if cs:   # o direcional direito de um controle, seguro parado num canto, leva a mira do jogador dele; os dois juntos, para não depender da ordem
        v = []
        for lado in (-1, 1):
            # passando perto do meio, como numa mão: com um pulo de um canto a outro, a biblioteca do programa de teste vê um ponto só da barra e chuta qual dos dois é
            for v0 in (6000, 20000):
                for c in cs: c.manda({"id": c.n, "command": "inject", "events": [3, 2, lado * v0, 0, 0, 0]})
                if v0 == 6000: time.sleep(5)
            o = []
            for q in range(6): time.sleep(4); o.append(azul(tira(f"camera-wii-direcional-{lado}-{q}")))
            v.append(o[-1]); diz(f"      direcional direito em {lado}: a prova vê a mira em {o}")
        for c in cs: c.manda({"id": c.n, "command": "inject", "events": [3, 2, 0, 0, 0, 0]})
        if not all(v) or v[1][0] - v[0][0] < .2: falhas.append("camera-wii: o direcional direito não leva a mira com a câmera ligada")
    if parte != "camera-wii": diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: (movimento|dolphin)", l)][-30:])); return
    if not any(t == "A" for t in textos()): toca("Vejo vocês dois", False, 2)
    p = acha("A|Controle da câmera, A", False)
    for j in (1, 2):
        if j == 2: toca("Botões do 1|De quem são os botões do cartão", False, 2)
        if p:
            seg = subprocess.Popen(["adb", "shell", f"input swipe {p[0]} {p[1]} {p[0]} {p[1]} 16000"])
            for q in range(4):   # aqui um quadro leva uns 3 segundos
                time.sleep(3); im = quadro(tira(f"camera-wii-a-{j}-{q}")); r = [min(cor(im, 460, y)[:2]) for y in (350, 410)]
                if r[j - 1] >= 180 or seg.poll() is not None: break
            seg.wait()
            diz(f"A do jogador {j}: {r}")
            if r[j - 1] < 180: falhas.append(f"camera-wii: o A do jogador {j} não chegou")
    # dois controles de verdade, um para cada pessoa na câmera, e nenhum aperta pelo outro
    cs = [Controle(1), Controle(2)]; time.sleep(8); m = []
    for k, c in enumerate(cs):
        c.botoes(True, 304); time.sleep(2.5); im = quadro(tira(f"camera-wii-controle-{k + 1}")); c.botoes(False, 304); time.sleep(1); m.append([min(cor(im, 460, y)[:2]) >= 180 for y in (350, 410)])
    diz(f"A dos controles, por jogador: {m}")
    if sorted(m) != [[False, True], [True, False]]: falhas.append("camera-wii: os dois controles não ficaram um para cada jogador")
    for c in cs: c.sai()
    # o aparelho virado: com a câmera, o jogo fica na horizontal, para qualquer dos dois lados
    r = {}
    for nome, v in (("vertical", "0:9.81:0"), ("outro-lado", "-9.81:0:0")):
        adb("emu", "sensor", "set", "acceleration", v); time.sleep(6); im = quadro(tira("camera-wii-virado-" + nome))[0]
        r[nome] = (im.width > im.height, sh("dumpsys window displays | grep -oE 'mCurrentRotation=[A-Z_0-9]+' | head -1", ok=False).strip())
    diz(f"virado: {r}")
    if not jogo_na_tela("dolphin"): falhas.append("camera-wii: o jogo fechou ao virar o aparelho para o outro lado")
    if not all(d for d, _ in r.values()): falhas.append("camera-wii: a tela virou para a vertical com a câmera ligada")
    if r["outro-lado"][1] == r["vertical"][1]: falhas.append("camera-wii: a tela não acompanhou o outro lado da horizontal")
    volta(); time.sleep(2); foto("camera-wii-menu"); volta(); time.sleep(3); sh("input keyevent 3"); time.sleep(6)
    if PAC in cameras(): falhas.append("camera-wii: continuou ligada fora do jogo")
    diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: (movimento|dolphin)", l)][-60:]))
def celular():
    """O celular como controle. Primeiro o jogo de Wii, com um celular de mentira no computador do teste; depois o Forja Controle de verdade, com um jogo de mentira"""
    import celular_de_mentira as C, math
    J = "Prova Wii Sports"
    if not os.path.isfile(f"{PROVAS}/{J}.dol"): falhas.append("celular: a prova não compilou"); return
    sh(f"mkdir -p '{D}/Wii/Jogos'")
    for n in ("Prova de Wii", J): adb("push", f"{PROVAS}/{n}.dol", D + "/Wii/Jogos/", t=300)
    recomeca(); toca("Wii", False, 3); procura(12); toca("Prova de Wii, Wii", espera=4)
    if not acha("Jogar com o celular"): falhas.append("celular: a opção não apareceu num jogo de Wii fora da lista da câmera")
    recomeca(); toca("Wii", False, 3); toca(J + ", Wii", espera=4); toca("Jogar com o celular", espera=3); confere("celular-opcoes", "Celulares", "Nunchuk", "Controle ligado")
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
    # como na câmera, o programa de teste precisa que o B ligue o Wii Remote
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
    im = quadro(tira("celular-a-solto")); solto = min(cor(im, 460, 350)[:2]); c.botoes = C.BITS["A"]; time.sleep(9); im = quadro(tira("celular-a")); aperta = min(cor(im, 460, 350)[:2]); c.botoes = 0
    diz(f"A: {solto}, {aperta}; VIVO {c.vivos}")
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
    toca("Digitar o endereço do tablet", False, 2); sh("input text 10.0.2.2"); time.sleep(1); foto("controle-numero"); toca("Usar|USAR", False, 5); t = textos(); foto("controle-codigo")
    diz(f"      na tela: {t}; código {j.codigo}, {j.nome}")
    if not j.codigo or not any(j.codigo in x for x in t): falhas.append("controle: o código não bate com o do jogo")
    j.aceita = True; time.sleep(5); foto("controle-nunchuk"); n = j.pacotes; time.sleep(5); diz(f"pacotes por segundo: {(j.pacotes - n) / 5}, estragados {j.maus}, medida {j.medida}")
    if j.pacotes - n < 200: falhas.append("controle: poucos pacotes")
    if not j.medida or abs(j.medida[2] - 9.81) > 1: falhas.append("controle: a força não chegou")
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
    sh("am force-stop app.forja.controle"); time.sleep(4); sh("am start -W -n app.forja.controle/app.forja.celular.TelaControle", ok=False); time.sleep(9); foto("controle-de-novo")
    novo = aperta(w * .2, h * .46); diz(f"depois de fechar e abrir: {novo}")
    if novo != C.BITS["A"]: falhas.append("controle: a arrumação não ficou guardada")
    j.desenho = 1; time.sleep(3); foto("controle-nunchuk-intacto"); j.desenho = 0; time.sleep(2)
    toca("Mudar o lugar e o tamanho dos botões", False, 2); toca("Original", False, 2); toca("Voltar|VOLTAR", False, 2); toca("Pronto", False, 2); foto("controle-original"); velho = aperta(w * .5, h * .46); diz(f"no original: {velho}")
    if velho != C.BITS["A"]: falhas.append("controle: o Original não voltou")
    j.tchau = False; j.desenho = 3; time.sleep(3); foto("controle-switch"); toca("Sair", False, 3); foto("controle-saiu")
    if not j.tchau: falhas.append("controle: saiu sem avisar")
    j.fim = True
    diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: controle", l) or "FATAL EXCEPTION" in l][-20:]))

def celular_camera():
    """A câmera e um celular no mesmo Wii Remote: a força vem do corpo, com o celular largado, e o ponteiro e os botões, do celular"""
    import celular_de_mentira as C, math, statistics
    J = "Prova Wii Sports"
    if not os.path.isfile(f"{PROVAS}/{J}.dol"): falhas.append("juntos: a prova não compilou"); return
    sh(f"mkdir -p '{D}/Wii/Jogos'"); adb("push", f"{PROVAS}/{J}.dol", D + "/Wii/Jogos/", t=300); sh(f"pm grant {PAC} android.permission.CAMERA", ok=False)
    recomeca(); toca("Wii", False, 3); procura(12); toca(J + ", Wii", espera=4); toca("Jogar com o celular", espera=3); toca("Jogar com a câmera", espera=3)
    confere("juntos-pagina", "Celulares", "Pessoas na frente da câmera", "Resposta da câmera", "Controle ligado")
    recomeca(); toca("Wii", False, 3); toca(J + ", Wii", espera=4); toca("Jogar", False, 45)
    if not jogo_na_tela("dolphin"): return
    adb("emu", "sensor", "set", "acceleration", "9.81:0:0"); time.sleep(20); foto("juntos-espera")
    if not any("Esperando o celular" in t for t in textos()): falhas.append("juntos: o jogo não espera o celular")
    if PAC not in cameras(): falhas.append("juntos: a câmera não está em uso")
    adb("push", "prova.dex", "/data/local/tmp/ponte.dex"); ponte = subprocess.Popen(["adb", "shell", "CLASSPATH=/data/local/tmp/ponte.dex app_process / PonteUdp 47900 47813"], stdout=subprocess.PIPE); ponte.stdout.readline(); adb("forward", "tcp:47900", "tcp:47900")
    c = C.Celular(); feito = []
    def olha():
        if not feito and any("como controle?" in x for x in textos()): feito.append(1); toca("Usar|USAR", False, 1)
    if not (c.acha(30) and c.pede(90, olha)): falhas.append("juntos: o celular não entrou"); return
    time.sleep(5); foto("juntos-ligado")
    for k in range(20):
        im = quadro(tira(f"juntos-liga-{k:02d}"))
        if cor(im, 60, 455)[0] > 128: break
        c.botoes = C.BITS["A"]; time.sleep(8); c.botoes = 0; time.sleep(4)
    # largado, ele não marca mudança nenhuma: a que aparece é a do corpo
    v = []
    for k in range(18): im = quadro(tira(f"juntos-corpo-{k:02d}")); v.append([cor(im, x, 350)[0] for x in (60, 120, 180)])
    s = [statistics.pstdev(q[i] for q in v) for i in range(3)]; diz(f"força com o celular largado: {v}, muda {s}")
    if max(s) < .5: falhas.append("juntos: a força do corpo não chegou com o celular ligado")
    im = quadro(tira("juntos-a-solto")); solto = min(cor(im, 460, 350)[:2]); c.botoes = C.BITS["A"]; time.sleep(9); im = quadro(tira("juntos-a")); aperta = min(cor(im, 460, 350)[:2]); c.botoes = C.BITS["centro"]; time.sleep(1); c.botoes = 0
    diz(f"A: {solto}, {aperta}")
    if solto >= 180 or aperta < 180: falhas.append("juntos: o A do celular não chegou")
    # na mão ele nunca para de todo
    treme = lambda t: .2 * math.cos(10 * t); r = []
    for nome, g in (("meio", 0), ("direita", -6), ("esquerda", 12)):
        t0 = time.monotonic(); c.mexe = lambda t: (0, 0, 9.81, 0, 0, treme(t) + (math.radians(g) if time.monotonic() - t0 < 1 else 0)); time.sleep(10); o = []
        for k in range(5): o.append(azul(tira(f"juntos-mira-{nome}-{k}"))); time.sleep(3)
        r.append([p[0] for p in o if p]); diz(f"      mira {nome}: {o}")
    if not all(r) or not statistics.median(r[2]) + .05 < statistics.median(r[0]) < statistics.median(r[1]) - .05: falhas.append(f"juntos: o ponteiro não seguiu o celular: {r}")
    c.sai(); time.sleep(6); foto("juntos-saiu"); volta(); time.sleep(3); sh("input keyevent 3"); time.sleep(5); ponte.kill()
    if PAC in cameras(): falhas.append("juntos: a câmera continuou ligada fora do jogo")
    diz("\n".join([l for l in open(f"{SAIDA}/logcat.txt", errors="replace") if re.search(r"Forja *: (celular|movimento)", l) or "FATAL EXCEPTION" in l][-40:]))

def quatro_celulares():
    """Quatro celulares de uma vez, cada um um jogador: no Wii e no Wii U com um programa de teste, e no Switch só o motor, porque nenhum jogo roda aqui"""
    import celular_de_mentira as C
    def abre(aba, jogo, proc, espera):
        recomeca(); toca(aba, False, 3); procura(12); toca(jogo, espera=4); toca("Jogar com o celular", espera=3); toca("Celulares", espera=2); foto(f"quatro-{proc}-escolha"); toca("Quatro, um por jogador", False, 3)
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
def motor_da_switch():
    """O motor de Switch com Joy-Con abre no lugar do oficial, conhece dois jogadores da câmera e aceita o movimento deles. Sem jogo: nenhum roda aqui"""
    recomeca(); diz(sh(f"su 0 am start -W -n {PAC}/dev.peanuts.app.GameActivity --es forja.ver movimento --es title_id 0100000000010000", ok=False)); time.sleep(25); foto("camera-switch")
    l = [x for x in open(f"{SAIDA}/logcat.txt", errors="replace") if "movimento: " in x and ("Switch" in x or "prova do motor" in x)]; diz("".join(l[-4:]))
    if not any("vagas 0 e 1, movimento true true, botão true" in x for x in l): falhas.append("camera: o motor de Switch com Joy-Con não abriu"); diz("\n".join(x for x in open(f"{SAIDA}/logcat.txt", errors="replace").read().split("\n") if re.search(r"UnsatisfiedLink|E AndroidRuntime|F DEBUG|nxhost", x))[-6000:])


import subprocess   # o registro vai sendo escrito aqui fora: se o Android virtual cair, o motivo fica
registro = subprocess.Popen(["adb", "logcat"], stdout=open(f"{SAIDA}/logcat.txt", "wb"), stderr=subprocess.DEVNULL)
try:
    diz("abis " + sh("getprop ro.product.cpu.abilist").strip())
    diz("instalar: " + adb("install", "-r", APK, t=600).decode().strip())
    sh("settings put system accelerometer_rotation 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put secure immersive_mode_confirmations confirmed", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    recomeca(); textos(); recomeca()
    P = os.environ.get("PARTE", "snes")
    if P == "dolphin-nunchuk": nunchuk()
    elif P.startswith("dolphin"): dolphin(P)
    if P == "wiiu": wiiu(); efeitos_wiiu(); queda_wiiu(); leva_wiiu()
    if P == "camera": camera(); motor_da_switch()
    if P.startswith("camera-wii"): camera_wii(P)
    if P == "celular": celular()
    if P == "celular-camera": celular_camera()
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
