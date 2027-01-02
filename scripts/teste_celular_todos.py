#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""O celular como controle em cada console, ligado no menu do jogo já aberto: um celular de mentira entra, aperta, e o programa de teste mostra; depois sai pelo mesmo menu, e o jogo
segue. No fim, o Forja Controle de verdade com os desenhos deitados. Uso: teste_celular_todos.py forja.apk saida/"""
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_controles.py"), encoding="utf8").read().split("\ntry:\n")[0])
import celular_de_mentira as C
LINHA = "Celular como controle|Ligar o celular como controle|Celular como controle: ligado"
K = {}   # o celular conhecido de cada lugar, para só perguntar na primeira vez

def entra(i, nome):
    c = C.Celular(f"Celular {i}")
    if i in K: c.id, c.k = K[i]
    feito = []
    def olha():
        if not feito and any("como controle?" in x for x in textos()): feito.append(1); toca("Usar|USAR", False, 1)
    if not certo(f"{nome}: o celular {i} entrou", c.acha(25) and c.pede(40, olha)): return None
    K[i] = (c.id, c.k); time.sleep(3); return c
def aperta(c, nome, ve, **q):
    """Segura botões ou direcionais, olha a tela e solta"""
    b = q.pop("b", ""); c.botoes = sum(C.BITS[x] for x in b.split())
    for k, v in q.items(): setattr(c, k, v)
    time.sleep(3); r = ve(nome); c.botoes = 0; c.x = c.y = c.x2 = c.y2 = 0; time.sleep(2); return r
def no_menu(nome):
    volta(); time.sleep(1); foto(nome + "-menu"); return toca(LINHA, espera=3)
def liga(nome, desenho):
    if not certo(f"{nome}: a linha está no menu do jogo", no_menu(nome)): return None
    foto(nome + "-espera"); viu = False
    for _ in range(8):   # no Android virtual o N64 é lento, baixa a qualidade sozinho e reabre o jogo no mesmo ponto
        if any("Esperando o celular" in x for x in textos()): viu = True; break
        time.sleep(1)
    certo(f"{nome}: o jogo diz que espera o celular", viu)
    c = entra(1, nome)
    if c: certo(f"{nome}: o celular mostra o desenho {desenho}: {c.desenho}", c.desenho == desenho); foto(nome + "-ligado")
    return c
def desliga(nome, proc, c):
    """A linha de novo abre as escolhas; desligado, o celular é avisado e o jogo continua"""
    no_menu(nome + "-sai"); foto(nome + "-escolhas"); certo(f"{nome}: as escolhas abrem", any("Celulares" == x for x in textos()))
    toca("Ele fica deitado.*|Ele vira o controle.*", False, 2); toca("Pronto|PRONTO", False, 4); foto(nome + "-desligado")
    c.fim = True; time.sleep(.5); d = C.Celular("outro"); certo(f"{nome}: desligado, o jogo não responde mais", not d.acha(4)); jogo_na_tela(proc)
def sai_do_jogo(proc): sh("input keyevent 3"); time.sleep(6); sh(f"am kill {PAC}; kill -9 $(pidof {PAC}:{proc})", ok=False); time.sleep(2)

class Pagina:
    """Um navegador de mentira no controle por IP, pelos pedidos curtos da página segura ou da comum"""
    def __init__(s, segura):
        import http.client, ssl
        c = ssl.create_default_context(); c.check_hostname = False; c.verify_mode = ssl.CERT_NONE   # o certificado é do próprio aparelho: a pessoa aceita o aviso
        s.h = http.client.HTTPSConnection("127.0.0.1", 47914, context=c, timeout=10) if segura else http.client.HTTPConnection("127.0.0.1", 47913, timeout=10); s.s = os.urandom(16).hex(); s.l = []; s.entrada = (); s.fora = False
    def abre(s): s.h.request("GET", "/"); return s.h.getresponse().read().decode()
    def manda(s, *l):
        b = b"".join(struct.pack(">BH", t, len(x)) + x for t, x in l); s.h.request("POST", "/x?" + s.s, b); r = json.loads(s.h.getresponse().read()); s.l += r; return r
    def parada(s): s.manda((2, struct.pack(">Ibbbbb", 0, 0, 0, 0, 0, 0)))
    def insiste(s, *l):
        """Como a página: se o jogo caiu, entra de novo sozinha"""
        try:
            if s.fora: s.diz(*s.entrada); s.fora = False   # o jogo novo ainda não a conhece
            s.diz(*l) if l else s.parada()
        except Exception: s.h.close(); s.fora = True; time.sleep(.5)
    def diz(s, *l): return s.manda(*[(1, x.encode()) for x in l])
    def segura(s, bits, f): # f: o que olhar com o botão apertado
        fim = time.time() + 3
        while time.time() < fim: s.manda((2, struct.pack(">Ibbbbb", bits, 0, 0, 0, 0, 0))); time.sleep(.05)
        v = []; t = __import__("threading").Thread(target=lambda: v.append(f())); t.start()
        while t.is_alive(): s.manda((2, struct.pack(">Ibbbbb", bits, 0, 0, 0, 0, 0))); time.sleep(.05)
        s.manda((2, struct.pack(">Ibbbbb", 0, 0, 0, 0, 0, 0))); return v[0]

import threading

class Trava:
    def __init__(s, q): import threading; s.q = q; s.t = threading.RLock(); q.setblocking(False)
    def faz(s, f, *a):
        import select, ssl
        while True:
            with s.t:
                try: return f(*a)
                except ssl.SSLWantReadError: l = ([s.q], [])
                except ssl.SSLWantWriteError: l = ([], [s.q])
            select.select(l[0], l[1], [], .05)
    def recv(s, n): return s.faz(s.q.recv, n)
    def sendall(s, d):
        while d: d = d[s.faz(s.q.send, d):]
    def close(s): s.q.close()

class PaginaWs:
    TRAVA = False
    """A mesma página pelo WebSocket, que é como um navegador de verdade fala com o jogo: as mensagens dele chegam a qualquer hora, e as medidas vão sessenta vezes por segundo"""
    def __init__(s, segura, eu, senha):
        import socket, ssl, threading, base64
        q = socket.create_connection(("127.0.0.1", 47914 if segura else 47913), 10)
        if segura: c = ssl.create_default_context(); c.check_hostname = False; c.verify_mode = ssl.CERT_NONE; q = c.wrap_socket(q, server_hostname="127.0.0.1")
        if segura and PaginaWs.TRAVA: q = Trava(q)
        s.erro = ''; s.q = q; s.l = []; s.fim = False; s.bits = 0; s.t = threading.Lock(); s.b = b""
        q.sendall(f"GET /ws HTTP/1.1\r\nHost: 127.0.0.1\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Key: {base64.b64encode(os.urandom(16)).decode()}\r\n\r\n".encode())
        while b"\r\n\r\n" not in s.b: s.b += s.le()
        if b" 101 " not in s.b[:20]: raise OSError(s.b[:80])
        s.b = s.b.split(b"\r\n\r\n", 1)[1]; threading.Thread(target=s.ouve, daemon=True).start(); s.diz("ola\t" + eu + "\t" + senha + "\tiPhone"); threading.Thread(target=s.anda, daemon=True).start()
    def le(s):
        d = s.q.recv(4096)
        if not d: raise OSError("fechou")
        return d
    def manda(s, tipo, p):
        m = os.urandom(4); c = bytes([0x80 | tipo, 0x80 | len(p)] if len(p) < 126 else [0x80 | tipo, 0x80 | 126, len(p) >> 8, len(p) & 255])
        with s.t: s.q.sendall(c + m + bytes(x ^ m[i & 3] for i, x in enumerate(p)))
    def diz(s, x): s.manda(1, x.encode())
    def ouve(s):
        try:
            while True:
                while len(s.b) < 2: s.b += s.le()
                n = s.b[1] & 127; k = 2
                if n == 126:
                    while len(s.b) < 4: s.b += s.le()
                    n = s.b[2] << 8 | s.b[3]; k = 4
                while len(s.b) < k + n: s.b += s.le()
                if s.b[0] & 15 == 1: s.l.append(json.loads(s.b[k:k + n]))
                s.b = s.b[k + n:]
        except Exception as e:
            if not s.fim: s.erro = getattr(s, 'erro', '') + f' {threading.current_thread().name} {e!r}'
            s.fim = True
    def anda(s):
        try:
            while not s.fim: t = time.time(); s.manda(2, struct.pack(">Ibbbbbd6f", s.bits, 0, 0, 0, 0, 1, (t % 1e6) * 1e3, .3, .2, 9.8, .1, .2, .1)); time.sleep(.016)
        except Exception as e:
            if not s.fim: s.erro = getattr(s, 'erro', '') + f' {threading.current_thread().name} {e!r}'
            s.fim = True
    def entrou(s, espera=8):
        fim = time.time() + espera
        while time.time() < fim and not s.fim:
            if any(m.get("e") == "LIGADO" for m in s.l): return [m["j"] for m in s.l if m.get("e") == "LIGADO"][-1]
            if any(m.get("e") == "CHEIO" for m in s.l): s.l.clear(); time.sleep(2.5); s.fim or s.diz("entra\t0,0,9.8")
            time.sleep(.05)
        return 0
    def fecha(s):
        s.fim = True
        try: s.q.close()
        except OSError: pass

def muitas_entradas(nome, proc, ve, bom, vezes=12):
    """Os navegadores entram e saem muitas vezes com o jogo aberto, um e depois quatro ao mesmo tempo. O processo do jogo tem de ser o mesmo do começo ao fim. Por último, a página de verdade num navegador de verdade"""
    no_menu(nome + "-ws"); time.sleep(3); no_menu(nome + "-ws-2"); toca("Controle por IP", False, 2); toca("Pronto|PRONTO", False, 8)
    for a, b in ((47913, 47813), (47914, 47814), (47813, 47813), (47814, 47814)): adb("forward", f"tcp:{a}", f"tcp:{b}")
    pid = lambda: sh(f"pidof {PAC}:{proc}", ok=False).strip()
    inicio = pid(); senha = re.search(r"senha-ip=(\w+)", sh(f"su 0 cat /data/data/{PAC}/files/celulares.properties"))[1]; vivo = lambda o: pid() == inicio or certo(f"{nome}: {o}: o jogo fechou", False)
    def abre(segura, i):
        for _ in range(12):   # a porta fecha por um instante quando o jogo abre outro lugar
            try: return PaginaWs(segura, f"{i:032x}", senha)
            except OSError: time.sleep(1)
            if pid() != inicio: return None
    from collections import Counter
    for volta in range(2):   # o servidor responde sem parar enquanto o cliente escreve: leitura e escrita na mesma conexão ao mesmo tempo
        for rotulo, segura, trava in (("A segura, como no teste", True, False), ("B segura, uma linha por vez", True, True), ("C comum", False, False)):
            PaginaWs.TRAVA = trava; ate = time.time() + 40; erros = []; con = ecos = 0
            while time.time() < ate:
                p = abre(segura, 1)
                if not p: erros.append("não abriu"); break
                con += 1; f = min(ate, time.time() + 2)
                try:
                    p.diz("entra\t0,0,9.8")
                    while time.time() < f and not p.fim: p.diz("eco\t1.5")
                except Exception as e: p.erro += " escreve " + repr(e); p.fim = True
                ecos += len(p.l)
                if p.fim: erros.append(p.erro or "?")
                p.fecha(); time.sleep(.3)
            certo(f"PROVA CHEIA {rotulo}: {con} conexões, {ecos} respostas, caíram {len(erros)} {Counter(erros).most_common(4)}", not erros)
    carga = [subprocess.Popen(["sh", "-c", "while :; do :; done"]) for _ in range(6)]; __import__("atexit").register(lambda: [c.kill() for c in carga])
    for volta in range(1):
        for rotulo, segura, trava in (("A segura, como no teste", True, False), ("B segura, uma linha por vez", True, True), ("A de novo", True, False)):
            PaginaWs.TRAVA = trava; ok = feitas = 0; ruins = []
            for k in range(60):
                p = abre(segura, 1); feitas += 1
                if not p: ruins.append("não abriu"); break
                time.sleep(.3)
                try: p.diz("entra\t0,0,9.8")
                except Exception as e: p.erro += " entra " + repr(e)
                t = time.time(); j = p.entrou(); ok += bool(j)
                if not j: ruins.append(f"k {k}, {time.time() - t:.2f} s, às {time.strftime('%H:%M:%S', time.gmtime())}, {p.erro or 'sem erro'}, {p.l}")
                time.sleep(.3 if k % 3 else 1.5)
                try:
                    if k % 2: p.diz("sai"); time.sleep(.3)
                except Exception: pass
                p.fecha(); time.sleep(.2 if k % 3 else 1)
            certo(f"PROVA {rotulo}: {ok} de {feitas} {ruins}", ok == feitas)
    [c.kill() for c in carga]; return
    for segura in (False, True):
        ok = 0
        for k in range(vezes):
            p = abre(segura, 1)
            if not p: break
            time.sleep(.3); p.diz("entra\t0,0,9.8"); ok += bool(p.entrou()); time.sleep(.3 if k % 3 else 1.5)
            if k % 2: p.diz("sai"); time.sleep(.3)
            p.fecha(); time.sleep(.2 if k % 3 else 1)
            if pid() != inicio: break
        certo(f"{nome}: {'segura' if segura else 'comum'}, entrou {ok} de {vezes} vezes", ok == vezes)
        if not vivo(f"na entrada {k + 1}, página {'segura' if segura else 'comum'}"): return
    # quatro de uma vez: cada um abre o lugar do próximo, e quem caiu volta sozinho
    l = {i: None for i in range(1, 5)}; fim = time.time() + 75; j = {}
    while time.time() < fim and pid() == inicio:
        for i in l:
            if not l[i] or l[i].fim: l[i] = abre(i % 2 == 0, i); l[i] and l[i].diz("entra\t0,0,9.8"); j.pop(i, 0)
            elif (q := [m for m in l[i].l if "e" in m]) and q[-1]["e"] == "LIGADO": j[i] = q[-1]["j"]
            elif q and q[-1]["e"] == "CHEIO": l[i].l.clear(); time.sleep(1); l[i].fim or l[i].diz("entra\t0,0,9.8")
        if len(j) == 4 and time.time() > fim - 55: break
        time.sleep(.3)
    certo(f"{nome}: quatro navegadores, quatro lugares: {j}", sorted(j.values()) == [1, 2, 3, 4]); foto(nome + "-ws-quatro")
    if not vivo("com quatro"): return
    for p in l.values(): p and p.fecha()
    time.sleep(5)
    for motor in ("chromium", "webkit"):
        p = subprocess.Popen(["node", "/tmp/pw/no-app.mjs", motor, senha, f"{SAIDA}/{nome}-{motor}"], stdout=subprocess.PIPE, text=True, cwd="/tmp/pw"); saiu = []
        t = __import__("threading").Thread(target=lambda: saiu.extend(p.stdout), daemon=True); t.start(); fim = time.time() + 70; v = None
        while time.time() < fim and p.poll() is None and not any("apertado" in x for x in saiu): time.sleep(.3)
        if any("apertado" in x for x in saiu):
            time.sleep(13)   # o aviso com o código QR sai da frente do jogo
            for k in range(3):
                v = ve(f"{nome}-{motor}-{k}")
                if bom(v): break
        certo(f"{nome}: o A da página de verdade, no {motor}, chega ao jogo: {v!r}", v is not None and bom(v))
        try: p.wait(40)
        except subprocess.TimeoutExpired: p.kill()
        diz("".join(saiu)); vivo(f"com a página de verdade no {motor}"); time.sleep(3)
    certo(f"{nome}: no fim o processo é o mesmo", pid() == inicio); jogo_na_tela(proc)
def ws():
    if False:
        time.sleep(10); muitas_entradas("wii", "dolphin", lambda n: acesos(tira(n)), lambda v: "1" in str(v)); sai_do_jogo("dolphin")
    if abre_jogo("Wii U", "Quatro jogadores, Wii U", "wiiu", 45): muitas_entradas("wiiu", "wiiu", cor, lambda v: min(v[1]) > 180, 6); sai_do_jogo("wiiu")

def por_ip(nome, proc, ve, bom):
    """A chave do console, no menu do jogo: o endereço e o código QR aparecem, a página vem do aparelho, e quem não leu o código passa pela pergunta"""
    no_menu(nome + "-ip"); time.sleep(3); no_menu(nome + "-ip-2"); toca("Controle por IP", False, 2); foto(nome + "-ip-chave"); toca("Pronto|PRONTO", False, 8); foto(nome + "-ip")
    t = " ".join(textos()); certo(f"{nome}: o endereço aparece na tela do jogo", "abra no navegador http://10.0.2.1" in t and ":47813" in t)
    adb("forward", "tcp:47913", "tcp:47813"); adb("forward", "tcp:47914", "tcp:47814")
    fica = []   # a primeira página continua no jogo quando a segunda entra
    for segura in (False, True):
        try:
            p = Pagina(segura); h = p.abre(); certo(f"{nome}: a página {'segura' if segura else 'comum'} vem do aparelho: {len(h)} letras", "Controle do Forja" in h)
            p.entrada = ("ola\t" + ("ab" * 16 if segura else "cd" * 16) + "\t\tiPhone", "entra\t0,0,9.8"); p.diz(*p.entrada); ligado = lambda: any(m.get("e") == "LIGADO" for m in p.l)
            def responde():   # a página continua falando com o jogo enquanto a pessoa responde
                for _ in range(8):
                    if ligado(): return
                    if any("como controle?" in x for x in textos()): foto(nome + "-ip-pergunta"); toca("Usar|USAR", False, 0); return
            r = __import__("threading").Thread(target=responde); r.start(); fim = time.time() + 60
            while time.time() < fim and (r.is_alive() or not ligado()):
                if any(m.get("e") == "CHEIO" for m in p.l): p.l.clear(); print(f"  {nome}: sem lugar, a página tenta de novo"); time.sleep(2.5); p.insiste("entra\t0,0,9.8")
                p.insiste(*(() if ligado() else ("vivo",))); time.sleep(.2)
            r.join()
            if not certo(f"{nome}: a página {'segura' if segura else 'comum'} entrou: {p.l[-1:]}", any(m.get("e") == "LIGADO" for m in p.l)): continue
            if segura: j = [m.get("j") for m in p.l if m.get("e") == "LIGADO"][-1]; certo(f"{nome}: o segundo navegador abre outro lugar: jogador {j}", j == 2); foto(nome + "-ip-dois"); continue
            for k in range(4):
                v = p.segura(1, lambda: ve(f"{nome}-ip-a-{k}"))
                if bom(v): break
            certo(f"{nome}: o A do navegador chega ao jogo: {v!r}", bom(v))
            def segue(p=p):
                while not fica: p.insiste(); time.sleep(.1)
            __import__("threading").Thread(target=segue, daemon=True).start()
        except Exception as e: certo(f"{nome}: o controle por IP falhou: {e!r}", False)
    fica.append(1); time.sleep(1); no_menu(nome + "-ip-sai"); toca("Controle por IP", False, 2); toca("Ele fica deitado.*|Ele vira o controle.*", False, 2); toca("Pronto|PRONTO", False, 4)
    try: Pagina(False).abre(); certo(f"{nome}: com a chave desligada, a página some", False)
    except Exception: certo(f"{nome}: com a chave desligada, a página some", True)
    jogo_na_tela(proc)

def chaves():
    """Em Ajustes, Controles: uma chave para cada console com movimento"""
    recomeca(); sh(f"su 0 am start -W -n {PAC}/app.forja.tela.PaginaControles", ok=False); time.sleep(4); foto("chaves"); certo("chaves: a página Controles tem a seção", "CONTROLE POR IP" in textos()); foto("chaves-2")
    for _ in range(2): sh("input swipe 540 1700 540 1100 300"); time.sleep(1)
    foto("chaves-3"); t = textos(); certo(f"chaves: Switch, Wii e Wii U, e só eles: {t}", all(x in t for x in ("Nintendo Switch", "Wii", "Wii U")))

def snes():
    if not abre_jogo("SNES", "(?i).*quatro.*jogadores.*, Super Nintendo", "snes", 14): return
    c = liga("snes", 4)
    if c:
        v = aperta(c, "snes-b", cor, b="B"); certo(f"snes: o B do celular é do jogador 1: {v}", v[0] == 1)
        # mais um celular, pelo menu
        no_menu("snes-dois"); toca("Celulares", False, 2); toca("Dois, um por jogador", False, 2); toca("Pronto|PRONTO", False, 3); c.fim = True
        c = entra(1, "snes com dois"); d = entra(2, "snes com dois")
        if c and d:
            certo(f"snes: lugares {c.jogador} e {d.jogador}", (c.jogador, d.jogador) == (1, 2)); v = aperta(d, "snes-b-2", cor, b="B"); certo(f"snes: o segundo celular é o jogador 2: {v}", v[0] in (2, 4)); d.fim = True
        if c: desliga("snes", "snes", c)
    sai_do_jogo("snes")
def n64():
    if not abre_jogo("N64", "[Cc]ontrole, Nintendo 64", "n64", 20): return
    c = liga("n64", 5)
    if c:
        antes = tira("n64-parado"); parado = igual(antes, tira("n64-parado-2"), (0, .06, 1, .4))
        aperta(c, "n64-direita", tira, b="direita"); depois = tira("n64-depois"); m = igual(antes, depois, (0, .06, 1, .4)); certo(f"n64: a seta do celular mexe no jogo: {parado:.2f} parado, {m:.2f} depois", m > parado * 2 + .02)
        desliga("n64", "n64", c)
    sai_do_jogo("n64")
def gc_e_wii():
    for nome, aba, jogo, des in (("gc", "GameCube", "Quatro jogadores de GameCube, GameCube", (6,)), ("wii", "Wii", "Quatro jogadores so com botoes, Wii", (0, 1))):
        if not abre_jogo(aba, jogo, "dolphin", 35): continue
        time.sleep(10); c = liga(nome, des[0] if nome == "gc" else des[-1])
        if c:
            for k in range(4):   # no Wii, o primeiro botão liga o controle
                v = aperta(c, f"{nome}-a-{k}", lambda n: acesos(tira(n)), b="A")
                if v == "1": break
            certo(f"{nome}: o A do celular é do jogador 1: {v!r}", v == "1"); desliga(nome, "dolphin", c)
            if nome == "wii": por_ip(nome, "dolphin", lambda n: acesos(tira(n)), lambda v: v == "1")
        sai_do_jogo("dolphin")
def wiiu():
    if not os.path.isdir(AQUI + "/prova-wiiu/saida/Quatro jogadores"): falhas.append("wiiu: a prova não compilou"); return
    if not abre_jogo("Wii U", "Quatro jogadores, Wii U", "wiiu", 45): return
    c = liga("wiiu", 9)
    if c:
        v = aperta(c, "wiiu-a", cor, b="A"); certo(f"wiiu: o A do celular é o do GamePad: {v}", min(v[1]) > 180)
        v = aperta(c, "wiiu-direcional", cor, y2=1); certo(f"wiiu: o direcional da direita chega: {v}", min(v[1][:2]) > 180 and v[1][2] < 90)
        desliga("wiiu", "wiiu", c); por_ip("wiiu", "wiiu", cor, lambda v: min(v[1]) > 180)
    sai_do_jogo("wiiu"); giro()
def giro():
    """A força e o giro do celular chegam ao jogo como os do GamePad: um programa os lê e pinta a tela com eles"""
    if not os.path.isdir(AQUI + "/prova-wiiu/saida/Giro do GamePad"): falhas.append("giro: a prova não compilou"); return
    if not abre_jogo("Wii U", "Giro do GamePad, Wii U", "wiiu", 45): return
    G = 9.80665; c = liga("giro", 9)
    if c:
        v = {}
        for nome, m in (("reto", (0, .866 * G, -.5 * G, 0, 0, 0)), ("lado", (.866 * G, 0, -.5 * G, 0, 0, 0)), ("mesa", (0, 0, G, 0, 0, 0))): c.mexe = lambda t, m=m: m; time.sleep(3); v[nome] = cor("giro-" + nome)[1]
        for i, nome in enumerate("xyz"): c.mexe = lambda t, i=i: (0, .866 * G, -.5 * G, *[2. if k == i else 0. for k in range(3)]); v["giro " + nome] = aperta(c, "giro-" + nome, cor, b="A")[1]
        longe = lambda a, b: max(abs(x - y) for x, y in zip(a, b))
        certo(f"giro: cada posição do celular é outra força no GamePad: {v}", min(longe(v["reto"], v["lado"]), longe(v["reto"], v["mesa"]), longe(v["lado"], v["mesa"])) > 30)
        certo("giro: cada eixo do celular gira o GamePad num eixo só dele", len({max(range(3), key=lambda k: abs(v["giro " + n][k] - 128)) for n in "xyz"}) == 3 and all(max(abs(a - 128) for a in v["giro " + n]) > 20 for n in "xyz"))
    sai_do_jogo("wiiu")
def ps2():
    """Sem BIOS de verdade nenhum jogo de PS2 anda aqui: vê só o menu, a conversa com o celular e se o núcleo aguenta os botões"""
    def abre():
        recomeca(); toca("PS2", False, 5); return toca("God of War.*, PlayStation 2", espera=4) and toca("Jogar", False, 25)
    if not abre(): return
    # os recompiladores do motor usam instruções que o tradutor do Android virtual não tem, e o processo cai: aqui ele interpreta, e fica vivo para o menu
    if not sh(f"pidof {PAC}:ps2", ok=False).strip():
        import html, shlex; P = f"/data/data/{PAC}/shared_prefs/ARMSX2.xml"; x = sh(f"su 0 cat {P}"); m = re.search(r'(<string name="config.global">)(.*?)(</string>)', x, re.S)
        k = json.loads(html.unescape(m[2])) if m else {}; k.update(vu1ThreadChoice=2, recEE=False, recIOP=False, recVU0=False, recVU1=False, enableFastmem=False); v = '<string name="config.global">' + html.escape(json.dumps(k)) + "</string>"
        x = x[:m.start()] + v + x[m.end():] if m else x.replace("</map>", v + "</map>"); open("/tmp/a.xml", "w").write(x); adb("push", "/tmp/a.xml", "/data/local/tmp/a.xml"); sh(f"am force-stop {PAC}; su 0 cp /data/local/tmp/a.xml {P}; su 0 chmod 666 {P}"); abre()
        diz(f"ps2 interpretado: {'vivo' if sh(f"pidof {PAC}:ps2", ok=False).strip() else 'caiu'}")
    if not sh(f"pidof {PAC}:ps2", ok=False).strip(): diz("NÃO TESTADO ps2: o motor não abre neste Android virtual"); return
    c = liga("ps2", 7)
    if c:
        aperta(c, "ps2-botoes", tira, b="A ZR clique2 cima", x=1, x2=-1); jogo_na_tela("ps2"); desliga("ps2", "ps2", c)
    sai_do_jogo("ps2")
def controle():
    """O Forja Controle com cada desenho deitado: cabe na tela, e os dedos chegam ao jogo"""
    from PIL import Image
    diz("instala: " + adb("install", "-r", "controle-teste.apk", t=300).decode()[-60:].strip()); sh("settings put system accelerometer_rotation 0; settings put system user_rotation 0", ok=False)
    j = C.Jogo(7); j.aceita = True; sh("am start -W -n app.forja.controle/app.forja.celular.TelaControle", ok=False); time.sleep(6)
    toca("Digitar o endereço do tablet", False, 2); sh("input text 10.0.2.2"); time.sleep(1); toca("Usar|USAR", False, 5); foto("controle-lista"); certo("controle: a lista não pede posição num jogo sem movimento", any("Toque no aparelho" == x for x in textos()))
    toca("Tablet de teste.*", False, 6); im = Image.open(tira("controle-7")); w, h = im.size
    if not certo(f"controle: a tela deitou: {im.size}", w > h): return
    topo = round(48 * 420 / 160); H = h - topo; r = min(.095 * H, .05 * w); k = 1.75 * r
    def dedo(x, y): j.vistos = 0; sh(f"input swipe {int(x)} {int(y)} {int(x)} {int(y)} 700"); time.sleep(1); return j.vistos
    certo(f"controle: sem movimento, não vão medidas: {j.medidas}", j.medidas == 0)
    for nome, x, y in (("A", .87 * w, topo + .44 * H + k), ("B", .87 * w + k, topo + .44 * H), ("clique2", .88 * w, topo + .87 * H)): v = dedo(x, y); certo(f"controle: o {nome} do PS2 chega: {v}", v == C.BITS[nome])
    for lado, x in (("eixo", .31 * w), ("eixo2", .69 * w)):
        p = subprocess.Popen(["adb", "shell", f"input swipe {int(x)} {int(topo + .73 * H)} {int(x)} {int(topo + .55 * H)} 4000"]); time.sleep(3.3); v, o = getattr(j, lado), getattr(j, "eixo" if lado == "eixo2" else "eixo2"); p.wait(); time.sleep(1)
        certo(f"controle: o {lado} anda para cima sozinho: {v}, o outro {o}", v and v[1] > .5 and abs(o[1]) < .05)
    for d in (4, 5, 6, 8): j.desenho = d; time.sleep(3); foto(f"controle-{d}")
    toca("Mudar o lugar e o tamanho dos botões", False, 2); foto("controle-ajuste"); toca("Pronto", False, 2)
    j.desenho = 0; time.sleep(4); im = Image.open(tira("controle-em-pe")); certo(f"controle: no Wii a tela volta a ficar em pé: {im.size}", im.height > im.width); j.fim = True

registro = subprocess.Popen(["adb", "logcat"], stdout=open(f"{SAIDA}/logcat.txt", "wb"), stderr=subprocess.DEVNULL)
try:
    diz(adb("install", "-r", APK, t=600).decode()); sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global hide_error_dialogs 1; settings put secure immersive_mode_confirmations confirmed; settings put system accelerometer_rotation 0", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    J = RAIZ + "/Jogos"; sh(f"mkdir -p {J} {RAIZ}/Sistema '{D}/GameCube/Jogos' '{D}/Wii/Jogos' '{D}/Wii U/Jogos' '{D}/Nintendo 64/Jogos'"); recomeca()
    poe(J + "/Quatro jogadores.sfc", rom()); poe(J + "/God of War.iso", iso("SCUS_973.99")); poe(RAIZ + "/Sistema/scph.bin", bios()); poe(D + "/Nintendo 64/Jogos/controle.z64", baixa("n64", "Input/CPU/InputCPU.N64"))
    for a, b in (("GameCube", "Quatro jogadores de GameCube"), ("Wii", "Quatro jogadores so com botoes")): adb("push", f"{PROVAS}/{b}.dol", f"{D}/{a}/Jogos/")
    for pasta in ("Quatro jogadores", "Giro do GamePad"): adb("push", AQUI + "/prova-wiiu/saida/" + pasta, D + "/Wii U/Jogos/", t=300)
    adb("push", "prova.dex", "/data/local/tmp/ponte.dex"); ponte = subprocess.Popen(["adb", "shell", "CLASSPATH=/data/local/tmp/ponte.dex app_process / PonteUdp 47900 47813"], stdout=subprocess.PIPE); ponte.stdout.readline(); adb("forward", "tcp:47900", "tcp:47900")
    for f in (ws,) if os.environ.get("PARTE") == "celular-ws" else (gc_e_wii, wiiu, chaves, ps2, snes, n64, controle):
        try: f()
        except Exception as e: import traceback; diz(traceback.format_exc()); falhas.append(f"{f.__name__} parou: {e!r}"); foto("parou")
    ponte.kill()
except Exception as e:
    import traceback; diz(traceback.format_exc()); falhas.append(f"parou: {e!r}")
registro.kill(); t = open(f"{SAIDA}/logcat.txt", errors="replace").read()
quedas = [l for l in t.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|UnsatisfiedLinkError|Process: app\.forja|ANR in app\.forja", l)]
open(f"{SAIDA}/quedas.txt", "w").write("\n".join(l for l in t.splitlines() if re.search(r" [EF] (AndroidRuntime|libc|DEBUG)\b|Forja", l))[-300000:])
diz("\n".join([l for l in t.splitlines() if re.search(r"Forja *: (celular|movimento|controle)", l)][-60:])); diz(f"\n{len(falhas)} falha(s): {falhas}\nquedas: {quedas[:20]}"); open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
