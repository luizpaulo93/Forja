# SPDX-License-Identifier: GPL-3.0-or-later
"""Os dois lados da conversa de app.forja.core.celular.Recado, em Python, para o teste em Android virtual: um celular que não existe, para o jogo; e um jogo que não existe, para o
Forja Controle. Os pacotes são montados aqui de novo, e não copiados do app: se um dos dois mudar sozinho, o teste vê"""
import hashlib, hmac, math, os, socket, struct, threading, time
PROCURA, ACHEI, PEDE, ESPERA, ACEITO, NAO, MEXE, VIVO, TCHAU, ECO = range(1, 11)
BITS = {n: 1 << i for i, n in enumerate("A B 1 2 - + casa cima baixo esquerda direita C Z centro ZL ZR clique".split())}; BITS["clique2"] = 1 << 21
def pac(t, d=b""): return b"FJC" + bytes([1, t]) + d
def txt(s): s = s.encode(); return bytes([len(s)]) + s
def selo(k, p): return hmac.new(k, p, hashlib.sha256).digest()[:8]
def da_vez(k, a, b): return hmac.new(k, a + b, hashlib.sha256).digest()
def codigo(q, a, b): r = hashlib.sha256(q + a + b).digest(); return f"{(r[0] << 16 | r[1] << 8 | r[2]) % 10000:04d}"

class Ponte:
    """Um soquete UDP por dentro de um TCP: o adb não leva UDP (PonteUdp.java)"""
    def __init__(self, porta): self.s = socket.create_connection(("127.0.0.1", porta)); self.s.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1); self.b = b""; self.espera = .02
    def settimeout(self, t): self.espera = t
    def send(self, p): self.s.settimeout(5); self.s.sendall(struct.pack(">H", len(p)) + p)
    def recv(self, n):
        fim = time.monotonic() + self.espera
        while True:
            if len(self.b) >= 2 and len(self.b) >= 2 + (t := struct.unpack(">H", self.b[:2])[0]): p = self.b[2:2 + t]; self.b = self.b[2 + t:]; return p
            self.s.settimeout(max(.0002, fim - time.monotonic())); q = self.s.recv(4096)
            if not q: raise OSError("a ponte fechou")
            self.b += q

class Celular:
    """Manda duzentas medidas por segundo. mexe(t) devolve as seis: força em m/s² e giro em rad/s"""
    def __init__(self, nome="Celular de teste", porta=47900):
        self.s = Ponte(porta); self.s.settimeout(.02)
        self.id = os.urandom(8); self.nome = nome; self.k = None; self.v = None; self.jogador = 0; self.desenho = None; self.botoes = 0; self.x = self.y = self.x2 = self.y2 = 0; self.aparelho = self.jogo = self.codigo = ""
        self.mexe = lambda t: (0, 0, 9.81, 0, 0, 0); self.vivos = 0; self.ecos = []; self.posicao = self.registro = 0; self.fim = False
    def le(self):
        try: return self.s.recv(600)
        except (socket.timeout, ConnectionRefusedError): return b""
    def acha(self, espera=60):
        for _ in range(espera):
            try: self.s.send(pac(PROCURA))
            except OSError: pass
            time.sleep(1); p = self.le()
            if p[:5] == pac(ACHEI):
                self.sorteado = p[5:13]; q = p[13:]; n = q[0]; self.aparelho = q[1:1 + n].decode(); q = q[1 + n:]; self.jogo = q[1:1 + q[0]].decode(); return True
        return False
    def pede(self, espera=60, enquanto=lambda: None):
        vez = os.urandom(8); self.codigo = codigo(self.id, self.sorteado, vez)
        for _ in range(espera * 2):
            m = pac(PEDE, self.id + vez + txt(self.nome))
            if self.k: m += selo(da_vez(self.k, self.sorteado, vez), m)
            self.s.send(m); time.sleep(.5); p = self.le()
            while p and p[4] not in (ACEITO, NAO): p = self.le()
            if p and p[4] == NAO: return False
            if p:
                nova = p[7] == 1; k = p[8:24] if nova else self.k; v = da_vez(k, self.sorteado, vez)
                if selo(v, p[:-8]) != p[-8:]: raise ValueError("o ACEITO veio sem a assinatura certa")
                self.k, self.v, self.jogador, self.desenho = k, v, p[5], p[6]
                threading.Thread(target=self.anda, daemon=True).start(); return True
            enquanto()
        return False
    def anda(self):
        n = 0; l = []; t0 = time.monotonic()
        while not self.fim:
            t = time.monotonic(); l = (l + [(t, self.mexe(t - t0))])[-6:]; n += 1; deitado = self.desenho >= 4; mudo = deitado and self.desenho != 9   # o GamePad do Wii U é deitado e tem movimento
            m = pac(MEXE, struct.pack(">iibbbq", n, self.botoes | self.posicao << 17 | self.registro << 19, round(self.x * 127), round(self.y * 127), 0 if mudo else len(l), 0 if mudo else int(l[0][0] * 1e9)))
            for q, v in [] if mudo else l: m += struct.pack(">i6h", int((q - l[0][0]) * 1e6), *[max(-32767, min(32767, round(a * (400 if i < 3 else 900)))) for i, a in enumerate(v)])
            if deitado: m += struct.pack(">bb", round(self.x2 * 127), round(self.y2 * 127))
            try:
                self.s.send(m + selo(self.v, m)); self.s.settimeout(.0005)
                if n % 50 == 0: e = pac(ECO, struct.pack(">qhh", int(t * 1e9), 7, 9)); self.s.send(e + selo(self.v, e))
                p = self.s.recv(600)
                if p[4] == ECO and selo(self.v, p[:-8]) == p[-8:]: o, f = struct.unpack(">qh", p[5:15]); self.ecos.append((time.monotonic() * 1e3 - o / 1e6, f / 10))
                if p[4] == VIVO and selo(self.v, p[:-8]) == p[-8:]: self.vivos += 1; self.desenho = p[6]
            except OSError: pass
            time.sleep(max(0, t + .005 - time.monotonic()))
    def sai(self): self.fim = True; m = pac(TCHAU, bytes(8)); self.s.send(m + selo(self.v, m))

class Jogo:
    """O outro lado: espera um celular, aceita e conta o que ele manda"""
    def __init__(self, desenho=0, porta=47813):
        self.s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM); self.s.bind(("0.0.0.0", porta)); self.s.settimeout(.2)
        self.sorteado = os.urandom(8); self.desenho = desenho; self.v = None; self.de = None; self.fechado = 0; self.aceita = False; self.codigo = ""; self.nome = ""; self.pacotes = 0; self.maus = 0; self.botoes = 0; self.vistos = 0; self.medida = None; self.eixo = self.eixo2 = (0, 0); self.medidas = 0; self.posicao = self.registro = 0; self.fim = False; self.tchau = False
        threading.Thread(target=self.anda, daemon=True).start()
    def anda(self):
        vivo = 0; de = None
        while not self.fim:
            if self.v and de and time.time() - vivo > .5: vivo = time.time(); m = pac(VIVO, bytes([1, self.desenho]) + bytes(8)); self.s.sendto(m + selo(self.v, m), de)
            try: p, q = self.s.recvfrom(600)
            except socket.timeout: continue
            t = p[4]; self.de = q
            if time.time() < self.fechado: continue   # entre um jogo e outro, ninguém responde
            if t == PROCURA: self.s.sendto(pac(ACHEI, self.sorteado + txt("Tablet de teste") + txt("Jogo de teste") + bytes([self.desenho])), q)
            elif t == PEDE:
                quem, vez = p[5:13], p[13:21]; self.nome = p[22:22 + p[21]].decode(); self.codigo = codigo(quem, self.sorteado, vez)
                if not self.aceita: self.s.sendto(pac(ESPERA), q); continue
                k = b"0123456789abcdef"; self.v = da_vez(k, self.sorteado, vez); de = q; conhecido = selo(self.v, p[:-8]) == p[-8:]; m = pac(ACEITO, bytes([1, self.desenho, 0]) if conhecido else bytes([1, self.desenho, 1]) + k); self.s.sendto(m + selo(self.v, m), q)
            elif t == MEXE and self.v:
                if selo(self.v, p[:-8]) != p[-8:]: self.maus += 1; continue
                self.pacotes += 1; n, b, x, y, c, t0 = struct.unpack(">iibbbq", p[5:24]); self.posicao, self.registro = b >> 17 & 3, b >> 19 & 3; b &= 0x21ffff; self.botoes = b; self.vistos |= b; self.eixo = (x / 127, y / 127); self.medidas = c; self.eixo2 = tuple(v / 127 for v in struct.unpack(">bb", p[24:26])) if self.desenho >= 4 and len(p) == 34 else None
                if c: v = struct.unpack(">i6h", p[24 + 16 * (c - 1):24 + 16 * c]); self.medida = [a / (400 if i < 3 else 900) for i, a in enumerate(v[1:])]
            elif t == ECO and self.v and selo(self.v, p[:-8]) == p[-8:]: m = pac(ECO, p[5:13] + struct.pack(">h", 40)); self.s.sendto(m + selo(self.v, m), q)
            elif t == TCHAU: self.tchau = True
    def outro(self, desenho):
        """Este jogo fecha, e três segundos depois abre outro, com um número sorteado novo. Daí só entra quem já era conhecido"""
        m = pac(TCHAU, bytes(8)); v = self.v; self.v = None; self.s.sendto(m + selo(v, m), self.de); self.fechado = time.time() + 3
        self.sorteado = os.urandom(8); self.desenho = desenho
