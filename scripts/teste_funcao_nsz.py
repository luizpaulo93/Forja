#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Jogos em .nsz e .xcz no emulador de reserva (o de mentira, de prova-funcao): a pergunta, o espaço, o andamento, sair no meio, a cópia igual ao original, e a limpeza. E o Montar com eles.
Uso: teste_funcao_nsz.py forja.apk saida/ , com os ZIPs em ./funcoes e os jogos de mentira em ./mentira/jogo"""
import os, struct
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_funcao.py"), encoding="utf-8").read().split("\ntry:\n")[0])
import subprocess
JG, AB = RAIZ + "/Jogos", X + "/funcoes-dados/abertos"
W, GRANDE = r"Super Mario Bros\. Wonder", "Jogo Grande [0100ABCDABC90000][v0].nsz"
def log(): return a.adb("logcat", "-d", "-s", "Forja", "ForjaProva", ok=False).decode(errors="replace")
def copias(): return [x for x in a.sh(f"find {AB} -type f 2>/dev/null", ok=False).split("\n") if x and not x.endswith("de.txt")]
def sha_de(f): return hashlib.sha256(open(f, "rb").read()).hexdigest()
def grande(f, mb):
    """Um .nsz de um arquivo só, com uma faixa cifrada, grande o bastante para se ver o andamento. Devolve o tamanho do .nsp"""
    t = mb << 20; chave, conta = os.urandom(16), os.urandom(16); nome = b"grande.ncz\0".ljust(24, b"\0")
    open("corpo", "wb").write(b""); um = bytes(range(256)) * 2048 + os.urandom(1 << 19)
    with open("corpo", "wb") as o:
        for i in range(mb): o.write(um[i * 977 % 65536:] + um[:i * 977 % 65536])
    subprocess.run(["zstd", "-q", "-3", "-T0", "-f", "corpo", "-o", "corpo.zst"], check=True); os.unlink("corpo"); z = open("corpo.zst", "rb").read(); os.unlink("corpo.zst")
    ncz = os.urandom(0x4000) + b"NCZSECTN" + struct.pack("<Q", 1) + struct.pack("<QQQQ", 0x4000, t, 3, 0) + chave + conta + z
    with open(f, "wb") as o: o.write(b"PFS0" + struct.pack("<III", 1, 24, 0) + struct.pack("<QQII", 0, len(ncz), 0, 0) + nome + ncz)
    return 0x10 + 24 + 24 + 0x4000 + t
def abre_grande(): jogo("Jogo Grande"); a.toca("Emular", False, 5); a.confere("grande-pergunta", "Este jogo está compactado", "1,[0-9] GB", "O seu arquivo continua como está")

try:
    a = Celular("emulator-5554", "tablet"); a.adb("root", ok=False); time.sleep(5); a.adb("wait-for-device"); a.instala(); a.abre(16)
    a.adb("push", "mentira/novas.keys", RAIZ + "/Sistema/prod.keys"); a.adb("push", "mentira/fw", RAIZ + "/Sistema/Firmware.23.6.0"); poe("boa.zip"); a.abre(18); certo("o emulador de prova ligou", ate("Emulador de prova ligado")); a.toca("OK", False, 3)
    for f in ("wonder-base.xcz", "wonder-update.nsz"): a.adb("push", "mentira/jogo/" + f, f"{JG}/{f}")
    jogo(W); certo(f"em .xcz e .nsz, a página mostra os dois botões {botoes()}", botoes() == ["Montar", "Emular"]); a.foto("compactado-pagina")
    a.toca("Emular", False, 5); a.confere("pergunta", "Este jogo está compactado", "ocupa 2 MB|ocupa 3 MB", "só acontece na primeira vez"); a.toca("Cancelar", False, 3); certo("cancelar não abre nada", not vivo() and not copias())
    a.toca("Emular", False, 5); a.toca("Abrir", False, 12); a.foto("aberto"); l = "\n".join(prova())
    for n, f in (("base", "wonder-base.xci"), ("atualização", "wonder-update.nsp")): certo(f"{n}: o emulador recebeu o arquivo igual ao original, byte a byte", f"{n} {sha_de('mentira/jogo/' + f)}" in l)
    diz("      " + "\n      ".join(x[-170:] for x in log().splitlines() if " aberto: " in x)); certo("o jogo anda", quadro() > 0); sai()
    a.adb("logcat", "-c", ok=False); a.toca("Emular", False, 10); certo("da segunda vez abre direto, sem perguntar", quadro() > 0 and " aberto: " not in log()); sai()
    for f in ("wonder-base.xcz", "wonder-update.nsz"): certo(f"{f}: o arquivo da pessoa não mudou", a.sha(f"{JG}/{f}") == sha_de("mentira/jogo/" + f))

    # a pessoa vê as cópias, e apaga uma
    a.abre(14); a.toca(r"Ajustes \(X\)", False, 4); a.toca("Adicionar funções", True, 5); a.toca("wonder-base.xci", True, 3); a.confere("apagar-copia", "Apagar esta cópia", "Se abrir o jogo de novo"); a.toca("Apagar", False, 3)
    certo(f"só a da atualização ficou: {copias()}", [x.split("/")[-1] for x in copias()] == ["wonder-update.nsp"]); a.foto("copias")
    # o arquivo da pessoa saiu: a cópia dele sai sozinha
    a.sh(f"rm '{JG}/wonder-update.nsz'"); a.abre(20); certo("sem o arquivo, a cópia sai sozinha", not copias())

    # um jogo grande: o andamento, sair no meio, e o aparelho que desliga no meio
    n = grande("grande.nsz", 1400); a.adb("push", "grande.nsz", f"{JG}/{GRANDE}", t=900); abre_grande(); a.toca("Abrir", False, 0); time.sleep(2.5)
    for i in range(3): a.foto(f"andamento-{i}"); time.sleep(.5)
    meio = copias(); certo(f"no meio, só há uma cópia pela metade: {meio}", [x.split('/')[-1] for x in meio] == ["parte"]) if meio and "parte" in meio[0] else diz(f"      a cópia acabou antes da foto: {meio}")
    if meio and "parte" in meio[0]: a.sh("input keyevent 4"); time.sleep(6); certo("sair no meio não deixa resto", not copias()); certo("e volta ao app, sem aviso de queda", not vivo() and not any("fechou sozinho" in t for t in a.textos()))
    a.sh(f"rm -rf {AB}"); abre_grande(); a.toca("Abrir", False, 0)
    for _ in range(40):   # espera a cópia começar
        if copias(): break
        time.sleep(.2)
    time.sleep(1); m = copias(); certo(f"no meio, há uma parte: {m}", [x.split("/")[-1] for x in m] == ["parte"]); a.sh(f"kill -9 $(pidof {PAC}:funcao)", ok=False)   # o app volta para a frente na hora, e já arruma
    a.abre(20); certo("o que ficou pela metade sai ao abrir o app", not [x for x in copias() if x.endswith("parte")])
    certo("e isso não é uma queda do emulador", not any("fechou sozinho" in t for t in a.textos()))
    if not copias(): abre_grande(); a.toca("Abrir", False, 5); t0 = time.time()
    while not [x for x in prova() if "Jogo Grande" in x and "base " in x] and time.time() - t0 < 200: time.sleep(3)
    a.foto("grande-aberto"); l = [x for x in log().splitlines() if " aberto: " in x]; diz("      " + (l[-1][-170:] if l else "sem registro")); certo("o jogo grande abriu", any("Jogo Grande" in x for x in prova())); c = copias(); certo("do tamanho certo", bool(c) and a.sh(f"stat -c %s '{c[0]}'").strip() == str(n))
    certo("o jogo anda depois disso", quadro() > 0); sai() if vivo() else None
    # sem espaço: diz quanto falta, e não começa
    a.sh(f"rm -rf {AB}"); livre = int(a.sh("df -k /data | tail -1").split()[3]) << 10; a.sh(f"fallocate -l {livre - (1200 << 20)} /data/local/tmp/cheio"); jogo("Jogo Grande"); a.toca("Emular", False, 5); a.confere("sem-espaco", "Falta espaço para este jogo", "Libere mais"); a.toca("OK", False, 3); a.sh("rm /data/local/tmp/cheio"); certo("nada começou", not copias())
    # um arquivo cortado: a frase diz qual
    a.sh(f"rm '{JG}'/*"); open("cortado.nsz", "wb").write(open("grande.nsz", "rb").read()[:3_000_000]); a.adb("push", "cortado.nsz", f"{JG}/Jogo Cortado [0100ABCDABC80000][v0].nsz"); jogo("Jogo Cortado"); a.toca("Emular", False, 6); a.confere("cortado", "está danificado ou incompleto", "Jogo Cortado"); a.toca("OK|Voltar", False, 4)

    # Montar: o mesmo resultado com o jogo compactado e sem compactar. Ele é de mentira, e a montagem recusa os dois no mesmo ponto
    r = []
    for l in (("wonder-base.xcz", "wonder-update.nsz"), ("wonder-base.xci", "wonder-update.nsp")):
        a.sh(f"rm -f '{JG}'/*"); [a.adb("push", "mentira/jogo/" + f, f"{JG}/{f}") for f in l]; jogo(W); certo(f"{l[0]}: há o botão Montar {botoes()}", "Montar" in botoes()); monta(); a.foto("montar-" + l[0][-3:]); r.append(a.sh(f"tail -1 {X}/build-history.tsv | cut -f5,6,7", ok=False).strip()); diz("      " + r[-1])
    limpo = [re.sub(r"\.(xcz|xci|nsz|nsp)", "", re.sub(r"\d+ ?(ms|s)\b", "", x)) for x in r]; certo("Montar para no mesmo ponto, com o mesmo motivo", limpo[0] == limpo[1] != "")
except Exception as e:
    import traceback; falhas.append(repr(e)); diz("FALHA " + traceback.format_exc())
finally:
    open(f"{SAIDA}/logcat.txt", "w").write(a.adb("logcat", "-d", ok=False).decode(errors="replace")); diz("quedas: " + str(re.findall(r"FATAL EXCEPTION.*", open(f"{SAIDA}/logcat.txt").read())[:5]))
    certo("o app em si não fechou sozinho nenhuma vez", not re.search(r"Process: app\.forja\.emu, PID", open(f"{SAIDA}/logcat.txt").read()))
    diz(f"{len(falhas)} falha(s): {falhas}"); open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
