#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""A velocidade e os ajustes de cada jogo, no Super Nintendo e no Nintendo 64: dois jogos do mesmo console com escolhas diferentes, o app encerrado e aberto de novo,
e o que cada um tem continua dele. E quanto o jogo de fato anda. Só programas de teste livres (github.com/PeterLemon). Uso: teste_velocidade.py forja.apk saida/"""
import json, os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_consoles.py"), encoding="utf8").read().split("\nPROVA = ")[0])
import subprocess

def aba(t): recomeca(); toca(t, False, 3)
def pagina(t, jogo): aba(t); return toca(jogo, espera=4)
def linha(titulo):
    """O valor debaixo do título de uma linha"""
    if not acha(titulo): return None
    t = textos(); i = t.index(titulo) if titulo in t else -1
    return t[i + 1] if 0 <= i < len(t) - 1 else None
def quer(nome, titulo, valor):
    v = linha(titulo); foto(nome); bom = v is not None and valor in v
    diz(f"{'ok   ' if bom else 'FALHA'} {nome}: {titulo} = {v!r}, quer {valor!r}")
    if not bom: falhas.append(f"{nome}: {titulo} = {v!r}, quer {valor!r}")
def barra():
    for e in telas().iter("node"):
        if e.get("class") == "android.widget.SeekBar": return list(map(int, re.findall(r"\d+", e.get("bounds"))))
def agora(): return next((t for t in textos() if re.fullmatch(r"\d+%  ·  .*x", t)), None)
def velocidade(nome, passos, quer_v):
    """Abre a janela da velocidade nesta tela e segue os passos: um atalho, "+n", "-n", ou uma fração da barra"""
    if not toca("Velocidade do jogo", espera=2): return
    foto(nome + "-aberta")
    for p in passos:
        if isinstance(p, float):
            b = barra(); x = lambda f: int(b[0] + (b[2] - b[0]) * (.06 + .88 * f)); y = (b[1] + b[3]) // 2
            sh(f"input swipe {x(.14)} {y} {x(p)} {y} 900"); time.sleep(1); v = agora(); diz(f"      arrastou até {p}: {v}")
            if not v or int(v.split('%')[0]) % 5: falhas.append(f"{nome}: a barra parou em {v}, e o dedo anda de 5 em 5")
        elif p[0] in "+-":
            q = acha("Mais 1%" if p[0] == "+" else "Menos 1%", False)
            for _ in range(int(p[1:])): sh(f"input tap {q[0]} {q[1]}"); time.sleep(.25)
        else: toca("Velocidade " + p, False, 1)
    v = agora(); foto(nome + "-escolhida"); bom = v is not None and v.startswith(quer_v + "%")
    diz(f"{'ok   ' if bom else 'FALHA'} {nome}: a janela diz {v!r}, quer {quer_v}%")
    if not bom: falhas.append(f"{nome}: a janela diz {v!r}, quer {quer_v}%")
    toca("Pronto", False, 2)
def imagem(nome, titulo, valor):
    toca("Imagem", espera=2); toca(titulo, espera=2); toca(valor, espera=2); foto(nome); volta()
def joga(nome, proc, pede, s=34):
    """Joga e lê no registro a velocidade que o jogo de fato teve"""
    adb("logcat", "-c", ok=False)
    toca("Jogar|Continuar de onde parou", True, s)
    if not sh(f"pidof {PAC}:{proc}", ok=False).strip(): toca("Jogar|Continuar de onde parou", True, s)   # o toque caiu enquanto a página ainda se mexia
    if not jogo_na_tela(proc): return None
    foto(nome)
    l = re.findall(r"velocidade (\d+)%, fez (\d+)%, faltas de som (\d+)", adb("logcat", "-d", "-s", "Forja", ok=False).decode(errors="replace"))
    diz(f"{nome}: pedida, feita, faltas de som: {l}")
    if not l: falhas.append(f"{nome}: o registro não diz a velocidade"); return None
    if int(l[-1][0]) != pede: falhas.append(f"{nome}: o jogo abriu a {l[-1][0]}%, e a dele é {pede}%")
    return int(l[-1][1])
def sai_do_jogo(): volta(); toca("Sair do jogo", espera=5)


def console(proc, titulo, um, dois, filtros):
    """um a 115% com um filtro, dois a 50% com outro; e nada passa de um para o outro"""
    c = proc
    if not pagina(titulo, um): return
    quer(c + "-um-antes", "Velocidade do jogo", "Normal"); velocidade(c + "-um", ["100%", .3, "100%", "+15"], "115"); quer(c + "-um-pagina", "Velocidade do jogo", "115%")
    imagem(c + "-um-filtro", "Filtro", filtros[0])
    pagina(titulo, dois); quer(c + "-dois-antes", "Velocidade do jogo", "Normal")
    toca("Imagem", espera=2); quer(c + "-dois-filtro-antes", "Filtro", filtros[2]); volta()
    velocidade(c + "-dois", ["50%"], "50"); imagem(c + "-dois-filtro", "Filtro", filtros[1])
    # o app encerrado e aberto de novo: cada um com o que é dele
    for vez in ("a", "b"):
        for j, v, f, n in ((um, 115, filtros[0], "um"), (dois, 50, filtros[1], "dois")):
            pagina(titulo, j); quer(f"{c}-{n}-de-novo-{vez}", "Velocidade do jogo", f"{v}%"); toca("Imagem", espera=2); quer(f"{c}-{n}-filtro-de-novo-{vez}", "Filtro", f); volta()
            if vez == "a":   # e jogando, um logo depois do outro
                feita = joga(f"{c}-{n}-jogo", proc, v)
                if v == 50 and feita is not None and feita > 55: falhas.append(f"{c}-{n}: pediu 50% e fez {feita}%")   # menos que isso é o celular virtual que não dá conta
                if n == "dois":   # muda pelo menu, com o jogo aberto
                    volta(); quer(c + "-menu", "Velocidade do jogo", "50%"); velocidade(c + "-menu", ["400%"], "400"); fecha_menu(); time.sleep(25); foto(c + "-a-400")
                    l = re.findall(r"velocidade (\d+)%, fez (\d+)%, faltas de som (\d+)", adb("logcat", "-d", "-s", "Forja", ok=False).decode(errors="replace")); diz(f"{c}: a 400%: {l[-2:]}")
                    if not l or l[-1][0] != "400": falhas.append(f"{c}: a 400% não chegou ao jogo: {l[-2:]}")   # quanto fez fica anotado: o celular virtual não chega nem à velocidade normal
                    volta(); velocidade(c + "-menu-volta", ["50%"], "50"); fecha_menu(); time.sleep(2)
                sai_do_jogo()
    # quanto o mais leve faz a 75% e a 200%, para a conta
    for v in (75, 200):
        pagina(titulo, um); velocidade(f"{c}-um-{v}", [f"{v}%"] if v == 200 else ["100%", "-25"], str(v)); joga(f"{c}-um-a-{v}", proc, v); sai_do_jogo()
    # normal de novo no primeiro: o segundo não muda
    pagina(titulo, um); velocidade(c + "-um-normal", ["100%"], "100"); quer(c + "-um-normal-pagina", "Velocidade do jogo", "Normal")
    pagina(titulo, dois); quer(c + "-dois-fim", "Velocidade do jogo", "50%")
    x = sh(f"cat /data/data/{PAC}/files/mais/{proc}.json", ok=False); diz(f"{c}: guardado: {x}")
    # os ajustes do console não têm a velocidade: ela é sempre de um jogo
    aba(titulo); toca(r"Ajustes \(X\)", False, 3); toca("Ajustes do (Super Nintendo|Nintendo 64)", espera=3); toca("Desempenho", espera=3); t = textos(); foto(c + "-geral")
    if "Velocidade do jogo" in t: falhas.append(f"{c}: a velocidade apareceu nos ajustes de todos os jogos")


registro = subprocess.Popen(["adb", "logcat"], stdout=open(f"{SAIDA}/logcat.txt", "wb"), stderr=subprocess.DEVNULL)
try:
    diz("instalar: " + adb("install", "-r", APK, t=600).decode().strip()); adb("root", ok=False); time.sleep(5); adb("wait-for-device")
    registro.kill(); registro = subprocess.Popen(["adb", "logcat"], stdout=open(f"{SAIDA}/logcat.txt", "wb"), stderr=subprocess.DEVNULL)
    sh("settings put system accelerometer_rotation 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put secure immersive_mode_confirmations confirmed; settings put global hide_error_dialogs 1", ok=False)
    sh(f"cmd locale set-app-locales {PAC} --locales pt-BR; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)
    recomeca(); textos(); recomeca(); textos()
    S, N = D + "/Super Nintendo/Jogos", D + "/Nintendo 64/Jogos"
    poe(S + "/perspectiva.sfc", baixa("snes", "PPU/Mode7/Perspective/Perspective.sfc")); poe(S + "/paisagem.sfc", baixa("snes", "PPU/BGMAP/8x8/4BPP/8x8BGMap4BPP32x328PAL/8x8BGMap4BPP32x328PAL.sfc"))
    poe(N + "/controle.z64", baixa("n64", "Input/CPU/InputCPU.N64")); poe(N + "/coordenadas.n64", baixa("n64", "RDP/TextureCoordinates/TextureCoordinates.N64"))
    time.sleep(5)
    pagina("SNES", "[Pp]erspectiva, Super Nintendo"); toca("Qualidade", espera=2); toca("Economia: .*", espera=2)   # o Android virtual não aguenta mais que isto
    foto("snes-pagina"); explica("Velocidade do jogo", "Cada jogo tem a sua velocidade")
    console("snes", "SNES", "[Pp]erspectiva, Super Nintendo", "[Pp]aisagem, Super Nintendo", ("Pixels nítidos", "TV antiga", "Desenho liso"))
    console("n64", "N64", "[Cc]ontrole, Nintendo 64", "[Cc]oordenadas, Nintendo 64", ("Nítido", "TV antiga", "Suave"))
    aba("Todos"); foto("todos")
except Exception as e:
    falhas.append(f"parou: {e!r}"); diz(f"FALHA parou: {e!r}")
    try: foto("parou")
    except Exception: pass
time.sleep(1); registro.kill(); t = open(f"{SAIDA}/logcat.txt", errors="replace").read()
quedas = [l for l in t.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|UnsatisfiedLinkError|Process: app\.forja|ANR in app\.forja", l)]
diz(f"\n{len(falhas)} falha(s): {falhas}\nquedas: {quedas[:20]}")
open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
