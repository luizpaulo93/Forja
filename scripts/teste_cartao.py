#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Passa o Forja para um cartão SD virtual e de volta, com saves diferentes nos dois lugares, o app fechado no meio e o cartão fora. Uso: teste_cartao.py forja.apk saida/ anterior.apk"""
import os, sys
_s = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_saves.py"), encoding="utf-8").read()
exec(_s[:_s.index("def dois_aparelhos")])   # o celular virtual, os jogos e os saves de mentira
APP = f"/storage/emulated/0/Android/data/{PAC}/files"
TODOS = list(ITENS)


def base(r):
    """Onde estão as pastas dos consoles: dentro de Sistema ou, até o 0.1.9, direto em Forja"""
    return r + "/Sistema/Dados do app" if "Dados do app" in a.sh(f"ls '{r}/Sistema' 2>/dev/null", ok=False) else r
def tres(r, nome): v = sorted(a.sh(f"ls '{r}'", ok=False).split()); certo(f"{nome}: à vista só as três pastas: {v}", v == ["Jogos", "Saves", "Sistema"])
def onde(r, k):
    c = ITENS[k]; r = base(r)
    if "*" not in c: return f"{r}/{c}"
    d = a.sh(f"cd '{r}'; ls -d {c[:c.index('/Saves')].replace(' ', chr(92) + ' ')} 2>/dev/null | head -1", ok=False).strip()
    return f"{r}/{d}{c[c.index('/Saves'):]}" if d else None
def dado(k, n): return cartao(2 + n, f"partida {n}") if k == "PS2" else (f"{k} partida {n} " * 60).encode()
def joga(r, ks, n, hora=None):
    for k in ks:
        f = onde(r, k)
        if certo(f"{k} tem lugar para o save", bool(f)): a.poe(f, dado(k, n), hora)
def confere_(r, n, nome, menos=()):
    for k in TODOS:
        if k not in menos: f = onde(r, k); certo(f"{nome}, {k}: está com a partida {n}", bool(f) and a.sha(f) == sha(dado(k, n)))
def conteudos(r):
    """Cada arquivo de jogo, com o que tem dentro"""
    return {l.split("  ", 1)[1].replace("./Sistema/Dados do app/", "./"): l.split("  ", 1)[0] for l in a.sh(f"cd {r} 2>/dev/null && find . -type f -path '*/Jogos/*' ! -name '.*' ! -name nsp-direct.tsv -exec sha256sum {{}} +", ok=False).split("\n") if "  " in l}
def pagina():
    a.abre(22); return a.toca(r"Ajustes \(X\)", False, 4) and a.toca("Aparelho ou cartão SD", True, 4)
def troca(alvo, nome):
    if not pagina(): return False
    a.confere(nome + "-pagina", "Ou escolha um por um", "Sistema e Saves", alvo)
    if not a.toca(alvo, True, 25): return False
    for _ in range(20):
        if any(re.match(r"Passar tudo para o cartão SD\?|Trazer tudo para o aparelho\?|Não deu|Ainda não", t) for t in a.textos()): break
        time.sleep(3)
    return True


try:
    a = Celular("emulator-5554", "tablet"); NOVO, APK = APK, sys.argv[3]
    a.adb("root", ok=False); time.sleep(5); a.adb("wait-for-device")
    a.instala(); a.abre(12)
    # quem usa o 0.1.8, com um jogo de cada console nas pastas antigas
    baixa = lambda u: urllib.request.urlopen("https://raw.githubusercontent.com/PeterLemon/" + u, timeout=60).read()
    r = bytearray(0x58); struct.pack_into(">I", r, 0, 0x52565A01); w = bytearray(512); struct.pack_into(">I", w, 0, 0x57424653); w[8] = 9
    def cabeca(i, n, wii): b = bytearray(0x10000); b[:6] = i; struct.pack_into(">I", b, 0x18 if wii else 0x1C, 0x5D1C9EA3 if wii else 0xC2339F3D); b[0x20:0x20 + len(n)] = n; return bytes(b)
    a.poe(RAIZ + "/Super Nintendo/Jogos/perspectiva.sfc", baixa("SNES/master/PPU/Mode7/Perspective/Perspective.sfc")); a.poe(RAIZ + "/Nintendo 64/Jogos/coordenadas.n64", baixa("N64/master/RDP/TextureCoordinates/TextureCoordinates.N64"))
    a.poe(RAIZ + "/GameCube/Jogos/a.rvz", bytes(r) + cabeca(b"GALE01", b"SMASH", False)); a.poe(RAIZ + "/Wii/Jogos/b.wbfs", bytes(w) + cabeca(b"RMCP01", b"KART", True)); a.poe(RAIZ + "/PS2/Jogos/Jogo de teste.iso", iso("SCUS_974.81"))
    P = RAIZ + "/Wii U/Jogos/Prova"; a.poe(P + "/code/app.rpx", b"nada" * 200); a.poe(P + "/content/x", b"x")
    a.poe(P + "/meta/meta.xml", b'<?xml version="1.0"?><menu><title_id type="hexBinary" length="8">00050000F0F0F0F0</title_id><longname_en type="string" length="512">Prova de pasta</longname_en><region type="hexBinary" length="4">00000002</region></menu>')
    a.sh(f"mkdir -p {RAIZ}/Sistema {RAIZ}/Switch/Jogos"); a.adb("push", "mentira/novas.keys", RAIZ + "/Sistema/prod.keys"); a.adb("push", "mentira/fw", RAIZ + "/Sistema/Firmware.23.6.0")
    for f in sorted(os.listdir("mentira/jogo")): a.adb("push", "mentira/jogo/" + f, RAIZ + "/Switch/Jogos/")
    a.poe(RAIZ + "/Switch/Jogos/Montado/nsp-direct.tsv", f"format\t1\ntitle_id\t0100ABCDABCD0001\nversion\t0\nbase\t{RAIZ}/Switch/Jogos/montado-base.nsp\n".encode()); a.poe(RAIZ + "/Switch/Jogos/montado-base.nsp", b"PFS0" + os.urandom(3000))
    a.abre(30); a.abre(20); joga(RAIZ, TODOS, 11); a.abre(24); a.abre(16)
    # um jogo de Switch montado, que a pessoa não consegue ver nem copiar
    M = "/packs/0100ABCDABCD0000"; a.poe(APP + M + "/pack.tsv", b"format\t1\n"); a.poe(APP + M + "/shaders/v-1/a.bin", os.urandom(70000)); a.sh(f"chown -R $(stat -c %u {APP}) {APP}/packs", ok=False)

    # o cartão, em FAT32
    a.sh("sm set-virtual-disk true"); time.sleep(8); disco = re.search(r"disk:\S+", a.sh("sm list-disks")); diz("disco: " + str(disco and disco[0]))
    a.sh(f"sm partition {disco[0]} public", t=120); time.sleep(12); v = re.search(r"(public:\S+) mounted (\S+)", a.sh("sm list-volumes all")); diz(a.sh("sm list-volumes all"))
    VOL, SD = v[1], "/storage/" + v[2]; F = SD + "/Forja"; diz(a.sh(f"mount | grep {v[2]}", ok=False))
    # a pessoa copia a pasta inteira pelo gerenciador de arquivos
    diz(a.sh(f"cp -r {RAIZ} {SD}/ 2>&1; ls -la {F}", ok=False))
    # depois ainda joga no aparelho, e no cartão há um save mais novo de um console
    time.sleep(3); joga(RAIZ, TODOS, 12); time.sleep(3); joga(F, ["Wii"], 13)
    a.poe(RAIZ + "/Jogos-de-antes.txt", b"x"); a.sh(f"rm {RAIZ}/Jogos-de-antes.txt")
    a.sh(f"dd if=/dev/urandom of='{RAIZ}/PS2/Jogos/grande.bin' bs=1048576 count=200 2>/dev/null", t=120)   # só no aparelho: falta no cartão
    ini = RAIZ + "/PS2/Dados/inis/prova.ini"; a.poe(ini, b"ajuste novo"); a.poe(F + "/PS2/Dados/inis/prova.ini", b"ajuste velho", int(time.time()) - 9000)

    # instala a versão nova por cima e troca
    APK = NOVO; a.instala(); antes = conteudos(RAIZ); a.abre(24); tres(RAIZ, "o aparelho, depois de atualizar"); certo("atualizar não mudou nenhum jogo", conteudos(RAIZ) == antes)
    # o cartão que o Android deixou só para leitura
    a.sh(f"mount -o remount,ro /mnt/media_rw/{v[2]}", ok=False); diz(a.sh(f"mount | grep {v[2]}", ok=False)); certo("o cartão está só para leitura", "Read-only" in a.sh(f"touch /mnt/media_rw/{v[2]}/x 2>&1", ok=False))
    if troca("Passar tudo para o cartão SD", "cartao-ro"): a.toca("Trocar", False, 12); a.confere("so-leitura", "Não deu para trocar", "só para leitura", "continua onde estava"); a.toca("OK", False, 3)
    a.abre(20); certo("cartão só para leitura: o app continua no aparelho", "lugar.txt" not in a.sh(f"ls /data/data/{PAC}/files", ok=False)); confere_(RAIZ, 12, "cartão só para leitura"); a.sh(f"mount -o remount,rw /mnt/media_rw/{v[2]}", ok=False); time.sleep(3)
    diz(f"{len(antes)} arquivos de jogos")
    if troca("Passar tudo para o cartão SD", "cartao"):
        a.confere("resumo", r"Passar tudo para o cartão SD\?", "Já está lá", "Vai junto", "falta no cartão|faltam no cartão", "não é apagada")
        a.toca("Trocar", False, 0); a.sh(f"am force-stop {PAC}"); time.sleep(1)
        diz(a.sh(f"ls -la {F}/PS2/Jogos", ok=False)); certo("fechado no meio: nenhum arquivo pela metade com o nome certo", a.sh(f"stat -c %s {F}/PS2/Jogos/grande.bin 2>/dev/null", ok=False).strip() in ("", str(200 << 20)))
        a.abre(20); a.foto("continua-sozinho")
        for _ in range(40):   # ao abrir, a passagem continua sozinha até o fim
            if "lugar.txt" in a.sh(f"ls /data/data/{PAC}/files", ok=False): break
            time.sleep(3)
        certo("fechado no meio: ao abrir, continua sozinho até o fim", "lugar.txt" in a.sh(f"ls /data/data/{PAC}/files", ok=False)); time.sleep(20); certo("fechado no meio: o aparelho ficou inteiro", conteudos(RAIZ) == antes)
    if "lugar.txt" in a.sh(f"ls /data/data/{PAC}/files", ok=False): a.confere("trocou", "O Forja está no cartão SD", "No aparelho ficam só", "Liberar espaço"); a.toca("OK", False, 25)
    elif troca("Passar tudo para o cartão SD", "cartao-2"):
        a.toca("Trocar", False, 45); a.confere("trocou", "O Forja está no cartão SD", "No aparelho ficam só", "Liberar espaço"); a.toca("OK", False, 25)
    diz("lugar: " + a.sh(f"run-as {PAC} cat files/lugar.txt 2>/dev/null || cat /data/data/{PAC}/files/lugar.txt", ok=False))
    certo("o cartão tem todos os jogos", all(conteudos(F).get(k) == s for k, s in antes.items())); certo("a pasta do aparelho ficou inteira", conteudos(RAIZ) == antes)
    a.abre(24); a.abre(16); confere_(F, 12, "no cartão", ["Wii"]); certo("no cartão, Wii: ficou o save mais novo, que já estava lá", a.sha(onde(F, "Wii")) == sha(dado("Wii", 13)))
    certo("o ajuste mais novo foi, e o velho ficou guardado", a.sha(base(F) + "/PS2/Dados/inis/prova.ini") == sha(b"ajuste novo") and "prova.ini" in a.sh(f"find '{base(F)}/Antes da troca'", ok=False)); tres(F, "o cartão"); tres(RAIZ, "o aparelho, depois da troca"); certo("o jogo montado de antes fala do cartão", SD in a.sh(f"cat '{base(F)}/Switch/Jogos/Montado/nsp-direct.tsv'", ok=False))
    q = SD + APP[len("/storage/emulated/0"):]; diz(a.sh(f"find {q} {APP}/packs | head -40", ok=False)); certo("o jogo de Switch montado foi para o cartão", "a.bin" in a.sh(f"ls {q}{M}/shaders/v-1", ok=False)); certo("e saiu do aparelho", "a.bin" not in a.sh(f"ls {APP}{M}/shaders/v-1 2>&1", ok=False))
    a.abre(20); a.confere("jogos-no-cartao", r"\d+ jogos", "God of War"); diz(a.sh(f"find {F}/Saves -name '*.forjasave' | sort", ok=False))
    # a pessoa apaga a pasta do aparelho; tudo segue no cartão
    a.sh(f"mv {RAIZ} {RAIZ}.velha"); a.abre(24)
    if a.toca("[Pp]erspectiva, Super Nintendo", True, 4): a.toca("Jogar|Continuar de onde parou", False, 16); a.foto("snes-do-cartao"); certo("um jogo abre do cartão", bool(a.sh(f"pidof {PAC}:snes", ok=False).strip())); a.sh("input keyevent 4"); time.sleep(2); a.toca("Sair do jogo", True, 6)
    certo("nada foi criado no aparelho", "No such file" in a.sh(f"ls {RAIZ} 2>&1", ok=False))

    # o cartão sai com o app aberto, e volta
    a.abre(20); a.sh(f"sm unmount {VOL}", t=60); time.sleep(20); a.foto("cartao-saiu"); t = a.textos(); diz(f"o cartão saiu: {t[:20]}"); certo("o cartão saiu com o app aberto: ele avisa, ou o Android o fechou", "O cartão SD não está no aparelho" in t or "Forja" not in t[:2])
    a.abre(14); a.confere("sem-cartao-ao-abrir", "O cartão SD não está no aparelho", "Procurar de novo"); certo("sem o cartão, nada é criado no aparelho", "No such file" in a.sh(f"ls {RAIZ} 2>&1; ls {SD} 2>&1", ok=False).replace(f"ls: {SD}", "", 1) and "No such file" in a.sh(f"ls {RAIZ} 2>&1", ok=False))
    a.sh(f"sm mount {VOL}", t=60); time.sleep(30); a.confere("cartao-de-volta", r"\d+ jogos", "God of War"); a.abre(20); confere_(F, 12, "o cartão voltou", ["Wii"])

    # joga no cartão e traz de volta para o aparelho, que tem os saves velhos
    a.sh(f"mv {RAIZ}.velha {RAIZ}"); joga(F, TODOS, 14); a.abre(24); a.abre(16)
    if troca("Trazer tudo para o aparelho", "aparelho"): a.confere("resumo-volta", r"Trazer tudo para o aparelho\?"); a.toca("Trocar", False, 45); a.confere("voltou", "O Forja está na memória do aparelho"); a.toca("OK", False, 20)
    a.abre(24); a.abre(16); confere_(RAIZ, 14, "de volta ao aparelho"); certo("o jogo de Switch montado voltou", "a.bin" in a.sh(f"ls {APP}{M}/shaders/v-1", ok=False)); certo("os jogos do aparelho continuam lá", all(conteudos(RAIZ).get(k) == s for k, s in antes.items()))
    n = int(a.sh(f"find {RAIZ}/Saves -name '*.forjasave' | wc -l")); certo(f"nenhum save se perdeu: {n}", n >= 4 * len(TODOS) - len(TODOS) + 1)
except Exception as e:
    import traceback; diz(traceback.format_exc()); falhas.append("o teste parou: " + str(e)[:200])
    try: a.foto("parou")
    except Exception: pass
diz(f"{len(falhas)} falha(s): {falhas}")
try: open(f"{SAIDA}/logcat.txt", "wb").write(a.adb("logcat", "-d", ok=False)); open(f"{SAIDA}/quedas.txt", "w").write("\n".join(l for l in open(f"{SAIDA}/logcat.txt", errors="replace").read().split("\n") if re.search(r"FATAL EXCEPTION|Process: app\.forja|Fatal signal", l)))
except Exception as e: diz(str(e))
open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
