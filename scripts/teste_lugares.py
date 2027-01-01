#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Jogos no aparelho e no cartão SD ao mesmo tempo: cria as pastas no cartão, passa um console só, põe jogos nos dois lugares, repete um, libera o espaço, e o cartão só para leitura ou fora.
Uso: teste_lugares.py forja.apk saida/"""
import os, sys
_s = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_saves.py"), encoding="utf-8").read()
exec(_s[:_s.index("def dois_aparelhos")])
baixa = lambda u: urllib.request.urlopen("https://raw.githubusercontent.com/PeterLemon/" + u, timeout=60).read()
def pagina(nome, *alvos):
    a.abre(22)
    if not (a.toca(r"Ajustes \(X\)", False, 4) and a.toca("Aparelho ou cartão SD", True, 5)): return False
    a.foto(nome); t = "\n".join(a.textos())
    for _ in range(3): a.sh(f"input swipe {a.w // 2} {int(a.h * .8)} {a.w // 2} {int(a.h * .35)} 400"); time.sleep(1); t += "\n" + "\n".join(a.textos())   # a página inteira, de cima até embaixo
    for x in alvos: certo(f"{nome}: {x}", re.search(x, t, re.I) is not None)
    diz(f"      na página: {list(dict.fromkeys(t.splitlines()))}")
    for _ in range(4): a.sh(f"input swipe {a.w // 2} {int(a.h * .35)} {a.w // 2} {int(a.h * .85)} 200")
    time.sleep(1); return True
def ate(*alvos, t=60):
    t0 = time.time()
    while time.time() - t0 < t:
        x = "\n".join(a.textos())
        if all(re.search(k, x) for k in alvos): return True
        time.sleep(3)
    return False
def passa(console, para, nome, apaga):
    if not a.toca(f"{console}: {para}", True, 6): return
    certo(f"{nome}: mostra antes o que vai", ate(f"{console} no .*\\?", "Vão agora|Já estão lá")); a.foto(nome + "-antes"); a.toca("Passar|Usar os de lá", False, 5)
    certo(f"{nome}: terminou", ate("Pronto: ")); a.foto(nome + "-pronto"); diz(f"      {a.textos()[:12]}"); a.toca("Apagar as cópias" if apaga else "Deixar nos dois", False, 6)
    if apaga: certo(f"{nome}: diz quanto liberou", ate("livres")); a.toca("OK", False, 4)
tem = lambda f: "s" in a.sh(f"[ -f '{f}' ] && echo s", ok=False)
def vai(n):
    """A barra dos consoles desliza quando eles não cabem"""
    for lado in (0, 1, 1, -1, -1, -1):
        r = a.telas(); e = next((e for e in r.iter("node") if e.get("text") in ("Todos", "Switch", "Wii U", "PS2", "Wii", "GameCube", "N64", "SNES") and "[" in e.get("bounds")), None)
        if lado and e is not None: y = int(re.findall(r"\d+", e.get("bounds"))[1]) + 20; a.sh(f"input swipe {a.w * 4 // 5 if lado > 0 else a.w // 5} {y} {a.w // 5 if lado > 0 else a.w * 4 // 5} {y} 300"); time.sleep(1); r = a.telas()
        for e in r.iter("node"):
            b = list(map(int, re.findall(r"\d+", e.get("bounds") or "")))
            if e.get("text") == n and len(b) == 4 and b[2] - b[0] > 30 and b[2] <= a.w: a.toque(e); time.sleep(5); return True
    return a.toca(n, False, 5)
def aba(n, *alvos, falta=()):
    a.abre(22); vai(n); a.confere("lista-" + n.lower(), *alvos); t = "\n".join(a.textos())
    for x in falta: certo(f"lista {n}: sem {x}", re.search(x, t) is None)
    return t


try:
    a = Celular("emulator-5554", "tablet"); a.adb("root", ok=False); time.sleep(5); a.adb("wait-for-device"); a.instala(); a.abre(14)
    J = RAIZ + "/Jogos"; gow, nfs = iso("SCUS_974.81"), iso("SLUS_214.94"); rom = baixa("SNES/master/PPU/Mode7/Perspective/Perspective.sfc"); n64 = baixa("N64/master/RDP/TextureCoordinates/TextureCoordinates.N64")
    a.poe(J + "/Jogo A.iso", gow); a.poe(J + "/perspectiva.sfc", rom); a.abre(24)
    v = ("",) + a.cartao_virtual(); VOL, SD = v[1], "/storage/" + v[2]; F = SD + "/Forja"; K = F + "/Jogos"

    # 1. as pastas no cartão
    pagina("vazio-no-cartao", "Tudo está no aparelho", "Passar tudo para o cartão SD", "Só criar as pastas no cartão", "Sistema e Saves", "Nintendo Switch"); a.toca("Só criar as pastas no cartão", True, 6); a.confere("criadas", "Pastas criadas no cartão"); a.toca("OK", False, 3)
    certo("no cartão, à vista só as três pastas", sorted(a.sh(f"ls {F}", ok=False).splitlines()) == ["Adicionar funções", "Jogos", "Saves", "Sistema"]); certo("nada mudou no aparelho", a.sha(J + "/Jogo A.iso") == sha(gow) and "lugar.txt" not in a.sh(f"ls /data/data/{PAC}/files", ok=False))
    # 2. jogos nos dois lugares
    a.poe(K + "/Jogo B.iso", nfs); t = aba("PS2", "2 jogos", "God of War", "Need for Speed"); pagina("nos-dois", "Parte no aparelho, parte no cartão", "1 no aparelho e 1 no cartão SD")
    # 3. só o PS2 para o cartão
    passa("PlayStation 2", "Cartão SD", "ps2-para-o-cartao", True)
    certo("o jogo de PS2 está no cartão, igual", a.sha(K + "/Jogo A.iso") == sha(gow)); certo("e saiu do aparelho, como pedido", not tem(J + "/Jogo A.iso")); certo("o de Super Nintendo não saiu do lugar", a.sha(J + "/perspectiva.sfc") == sha(rom) and not tem(K + "/perspectiva.sfc"))
    aba("PS2", "2 jogos", "God of War", "Need for Speed"); aba("SNES", "^1 jogo$|1 jogo", "[Pp]erspectiva"); pagina("ps2-la", "2 jogos no cartão SD", "1 jogo no aparelho"); certo("Sistema continua no aparelho", "lugar.txt" not in a.sh(f"ls /data/data/{PAC}/files", ok=False))
    # 4. o mesmo jogo nos dois lugares aparece uma vez, e o espaço volta
    a.poe(J + "/Jogo A.iso", gow); a.poe(K + "/perspectiva.sfc", rom); aba("PS2", "2 jogos"); aba("SNES", "1 jogo", falta=["2 jogos"])
    if pagina("repetidos", "Avançado") and a.toca("Avançado", True, 3) and a.toca("Liberar espaço", True, 8):
        certo("liberar: diz o que sai", ate("Liberar espaço\\?|Quer apagar as cópias")); a.foto("liberar"); diz(f"      {a.textos()[:10]}"); a.toca("Apagar as cópias", False, 6); ate("livres"); a.toca("OK", False, 3)
    certo("ficou um de cada, no lugar escolhido", not tem(J + "/Jogo A.iso") and tem(K + "/Jogo A.iso") and tem(J + "/perspectiva.sfc") and not tem(K + "/perspectiva.sfc"))
    # 5. o cartão só para leitura: nada muda, e ele diz o motivo
    a.poe(J + "/coordenadas.n64", n64); a.sh(f"mount -o remount,ro /mnt/media_rw/{v[2]}", ok=False)
    if pagina("so-leitura-pagina", "Nintendo 64") and a.toca("Nintendo 64: Cartão SD", True, 6):
        ate("Nintendo 64 no", "Vão agora"); a.toca("Passar", False, 6); certo("só leitura: diz o motivo", ate("Não deu para passar", "só para leitura")); a.foto("so-leitura"); diz(f"      {a.textos()[:8]}"); a.toca("OK", False, 3)
    certo("só leitura: o jogo continua no aparelho", a.sha(J + "/coordenadas.n64") == sha(n64)); a.sh(f"mount -o remount,rw /mnt/media_rw/{v[2]}", ok=False); time.sleep(2)
    # 6. o cartão sai: os jogos de lá somem da lista, os daqui ficam, e tudo volta com ele
    a.sh(f"sm unmount {VOL}", t=60); time.sleep(15); aba("SNES", "1 jogo"); vai("PS2"); a.confere("ps2-sem-cartao", "cartão"); certo("sem o cartão, os de PS2 não aparecem", "God of War" not in "\n".join(a.textos()))
    a.sh(f"sm mount {VOL}", t=60); time.sleep(20); aba("PS2", "2 jogos")
    # 7. de volta, e depois tudo de uma vez
    pagina("volta", "PlayStation 2"); passa("PlayStation 2", "Aparelho", "ps2-de-volta", False); certo("deixar nos dois não apagou nada", tem(J + "/Jogo A.iso") and tem(K + "/Jogo A.iso")); aba("PS2", "2 jogos")
    pagina("tudo", "Passar tudo para o cartão SD"); a.toca("Passar tudo para o cartão SD", True, 25); certo("tudo: pergunta antes", ate(r"Passar tudo para o cartão SD\?")); a.foto("tudo-antes"); a.toca("Trocar", False, 45); certo("tudo: está no cartão", ate("O Forja está no cartão SD")); a.toca("OK", False, 10)
    aba("PS2", "2 jogos"); aba("N64", "1 jogo"); aba("SNES", "1 jogo"); pagina("tudo-no-cartao", "Tudo está no cartão SD"); certo("os jogos do aparelho continuam lá até a pessoa liberar", tem(J + "/coordenadas.n64"))
except Exception as e:
    import traceback; diz(traceback.format_exc()); falhas.append("o teste parou: " + str(e)[:200])
    try: a.foto("parou")
    except Exception: pass
diz(f"{len(falhas)} falha(s): {falhas}"); open(f"{SAIDA}/logcat.txt", "wb").write(a.adb("logcat", "-d", ok=False)); open(f"{SAIDA}/quedas.txt", "w").write("\n".join(l for l in open(f"{SAIDA}/logcat.txt", errors="replace").read().split("\n") if re.search(r"FATAL EXCEPTION|Process: app\.forja|Fatal signal", l)))
open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
