#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""O jogo de Switch montado sem o arquivo original, com o original solto em Forja/Jogos, numa pasta de lá e na pasta antiga do Switch. O jogo e as chaves são de mentira: a cópia montada é
feita de verdade; o pacote que viria depois é só marcado, porque um jogo de mentira não tem o que converter. Uso: teste_original.py forja.apk saida/"""
import json, os, sys
_s = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_saves.py"), encoding="utf-8").read()
exec(_s[:_s.index("def dois_aparelhos")])
JOGO, W = r"Super Mario Bros\. Wonder.*", "010015100B514000"
def acha_nup(): return [x for x in a.sh(f"find {RAIZ} -name '*.nup' -size +0 2>/dev/null", ok=False).splitlines() if x]
def ate(*alvos, t=60):
    t0 = time.time()
    while time.time() - t0 < t:
        x = "\n".join(a.textos())
        if all(re.search(k, x) for k in alvos): return True
        time.sleep(3)
    return False
def switch(espera=24): a.abre(espera); return a.toca("Switch", False, 6)
def monta():
    if not (switch() and a.toca(JOGO, False, 6)): return False
    a.confere("escolha", "Depois de montar, o que fica\\?", "Só o montado", "Só o original", "pode apagar o original")
    b = [e for e in a.telas().iter("node") if "Montar" in (e.get("text"), e.get("content-desc"))]
    if not b: falhas.append("sem o botão Montar"); return False
    a.toque(max(b, key=lambda e: int(re.findall(r"\d+", e.get("bounds"))[1])))
    for _ in range(40):
        time.sleep(3)
        if acha_nup(): break
    time.sleep(12); return bool(acha_nup())
def marca_pronto(nup):
    """Como fica quando a montagem acaba bem: o pacote no lugar, e nada parado na fila"""
    a.sh(f"am force-stop {PAC}"); d = os.path.dirname(nup); X = f"/data/data/{PAC}"; fila = [x for x in a.sh(f"grep -rl {W} {X}/files {X}/shared_prefs /storage/emulated/0/Android/data/{PAC}/files 2>/dev/null", ok=False).split() if re.search("queue|fila|ondevice|histor", x)]
    diz(f"      fila e histórico: {fila}"); [a.sh(f"rm '{x}'") for x in fila]; a.sh(f"rm -f {X}/shared_prefs/ondevice.xml; mkdir -p '{d}/{W}-work'; rm -r '{d}/{W}-work'; mkdir -p '{d}/{W}-work/pacote' && printf 'format\\t1\\ntitle_id\\t{W}\\n' > '{d}/{W}-work/pacote/pack.tsv'")
    k = json.loads(a.sh(f"cat {X}/files/peanuts/pnk/{W}/.installed.json 2>/dev/null", ok=False) or "{}")   # com que kit foi montado, como o app anota no fim
    if k: a.sh(f"printf 'kit\\t{k.get('id')} {k.get('version')} {k.get('content_sha256') or 'unknown'}\\n' > '{d}/{W}-work/pacote/pnk.tsv'")
def pagina_do_jogo():
    """Segurar a capa abre a página do jogo; um toque só abre o jogo"""
    for e in a.telas().iter("node"):
        if any(re.fullmatch(JOGO, t or "", re.S) for t in (e.get("text"), e.get("content-desc"))):
            b = list(map(int, re.findall(r"\d+", e.get("bounds")))); x, y = (b[0] + b[2]) // 2, (b[1] + b[3]) // 2
            a.sh(f"input swipe {x} {y} {x} {y} 1200"); time.sleep(6); return True
    return certo("achei a capa do jogo", False)
SO_SAVES = os.environ.get("PARTE") == "original-saves"
def saves_no_cartao():
    """A pasta de saves apontada para um cartão que não está no aparelho: joga com os do aparelho num toque, e quando ela volta o app pergunta"""
    P = f"/data/data/{PAC}/shared_prefs/peanuts.xml"; X = a.sh(f"find /storage/emulated/0/Android/data/{PAC}/files /data/data/{PAC}/files -type d -path '*saves/{W}' 2>/dev/null | head -1", ok=False).strip()
    pref = lambda n: (re.findall(rf'name="{n}">([^<]*)', a.sh(f"cat {P}", ok=False)) or [""])[0]
    def poe(n, v): a.sh(f"am force-stop {PAC}"); a.sh(f"sed -i '/name=\"{n}\"/d; s#</map>#<string name=\"{n}\">{v}</string></map>#' {P}")
    a.sh(f"am force-stop {PAC}"); a.sh(f"sed -i '/name=\"folder_save_{W}\"/d' /data/data/{PAC}/shared_prefs/launcher.xml", ok=False)   # sem pasta própria de saves, como um jogo que já usava a do cartão
    poe("save_dir", "/storage/26E2-CC6D/Forja/Saves"); switch(); pagina_do_jogo(); a.toca("Jogar|Corrigir a pasta dos saves", False, 5)
    a.confere("saves-sem-cartao", "O cartão com os saves não está no aparelho", "Jogar com os do aparelho", "Tentar de novo"); a.toca("Jogar com os do aparelho", False, 8); a.foto("saves-do-aparelho")
    certo("saves: valem os do aparelho", pref("save_dir") == ""); certo("saves: a pasta do cartão fica lembrada", pref("save_dir_cartao").endswith("26E2-CC6D/Forja/Saves")); certo("saves: o aviso não volta", not any("não está no aparelho" in x and "saves" in x for x in a.textos()))
    V = "/storage/emulated/0/CartaoQueVoltou"; a.sh(f"mkdir -p {V}/{W}; echo do-cartao > {V}/{W}/save.bin"); h = a.sha(f"{V}/{W}/save.bin"); poe("save_dir_cartao", V); a.abre(20)
    a.confere("saves-cartao-voltou", "O cartão com os saves voltou", "Usar os do cartão", "Ficar com os do aparelho"); a.toca("Usar os do cartão", False, 8); a.foto("saves-juntou"); a.toca("OK", False, 5)
    if any("Dois saves diferentes" in x for x in a.textos()): a.foto("saves-dois"); a.toca("Manter o mais novo", False, 6); a.toca("OK", False, 4)
    certo("saves: o jogo não ganhou pasta própria no meio", f'save_{W}' not in a.sh(f"cat /data/data/{PAC}/shared_prefs/launcher.xml", ok=False)); certo("saves: voltam os do cartão", pref("save_dir") == V and pref("save_dir_cartao") == ""); certo("saves: o do cartão ficou inteiro", a.sha(f"{V}/{W}/save.bin") == h)
    a.sh(f"am force-stop {PAC}"); a.sh(f"sed -i '/name=\"save_dir\"/d' {P}; rm -r {V}"); diz(f"      no aparelho: {X or 'sem save ainda'}")
def solta(d): a.sh(f"mkdir -p '{d}'"); [a.adb("push", "mentira/jogo/" + f, d + "/") for f in sorted(os.listdir("mentira/jogo"))]


try:
    a = Celular("emulator-5554", "tablet"); a.adb("root", ok=False); time.sleep(5); a.adb("wait-for-device"); a.instala(); a.abre(14)
    a.adb("push", "mentira/novas.keys", RAIZ + "/Sistema/prod.keys"); a.adb("push", "mentira/fw", RAIZ + "/Sistema/Firmware.23.6.0")
    J, S = RAIZ + "/Jogos", D + "/Switch/Jogos"; nomes = sorted(os.listdir("mentira/jogo")); diz(f"o jogo de mentira: {nomes}")
    for vez, (nome, pasta) in enumerate((("solto", J), ("numa-pasta", J + "/Super Mario Wonder"), ("pasta-antiga", S + "/Super Mario Bros. Wonder"))):
        if SO_SAVES and vez != 1: continue   # só o cartão dos saves, sem as outras montagens
        solta(pasta); a.abre(24)
        if vez == 0:   # uma pasta de montagem apontada antes para um cartão que agora não está no aparelho: a montagem vai para a memória do aparelho, e a página diz
            a.sh(f"am force-stop {PAC}"); P = f"/data/data/{PAC}/shared_prefs/peanuts.xml"; a.sh(f"sed -i 's#</map>#<string name=\"build_dir\">/storage/26E2-CC6D/Forja</string></map>#' {P}"); diz("      " + a.sh(f"grep build_dir {P}", ok=False))
            switch(); a.toca(JOGO, False, 6); a.confere("destino-sem-cartao", "O cartão SD não está no aparelho.*")
        if not certo(f"{nome}: montou a cópia", monta()): continue
        nup = acha_nup()[0]; diz(f"      a cópia: {nup}"); a.foto(nome + "-montando")
        if pasta != J: certo(f"{nome}: a cópia não fica na pasta do original", not nup.startswith(pasta + "/"))
        marca_pronto(nup); h = a.sha(nup)
        if vez == 0:   # a pergunta de quando a montagem acaba, uma vez só
            a.sh(f"am force-stop {PAC}"); P = f"/data/data/{PAC}/shared_prefs/forja-montado.xml"; u = a.sh(f"stat -c %u /data/data/{PAC}").strip()
            a.sh(f"printf '<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?>\\n<map><set name=\"montados_novos\"><string>{W}</string></set></map>\\n' > {P}; chown {u}:{u} {P}; restorecon {P}")
            a.abre(20); certo("ao acabar: pergunta o que fica", ate("está montado", "Só o montado", "Deixar os dois", t=30)); a.foto("ao-acabar"); diz("      " + a.sh(f"cat {P}; logcat -d | grep 'montado: ' | tail -3", ok=False)); a.toca("Deixar os dois", False, 3); switch(); certo("a pergunta não volta", not any("está montado" in x for x in a.textos()))
        switch(); pagina_do_jogo(); a.confere(nome + "-pronto", "Já pode tirar o original", "Abrir a pasta", "Apagar")
        if vez == 0: a.toca("Apagar", False, 3); a.confere("confirma", "Apagar o original", "guarde uma antes"); a.toca("Apagar", False, 8); certo("solto: o original saiu pelo app", not any(n in a.sh(f"ls {J}") for n in nomes if n.endswith(".xci") or "base" in n.lower() or len(nomes) == 1)); a.sh(f"cd {J}; rm -f " + " ".join(f"'{n}'" for n in nomes))
        else: a.sh(f"rm -r '{pasta}'")   # a pessoa apaga a pasta inteira
        switch(); a.confere(nome + "-sem-original", "Super Mario Bros"); certo(f"{nome}: a cópia montada está inteira", a.sha(nup) == h); pagina_do_jogo(); a.confere(nome + "-sozinho", "Jogar"); certo(f"{nome}: a página não sente falta de nada", not any("Falta um arquivo" in x or "original" in x for x in a.textos()))
        if vez == 1: saves_no_cartao()
        if SO_SAVES: raise SystemExit
        if vez < 2: a.sh(f"rm -r '{os.path.dirname(nup)}'"); a.abre(20); a.adb("shell", f"am force-stop {PAC}"); a.sh(f"pm clear {PAC}"); time.sleep(4); a.instala()
    # some também a cópia: o jogo continua na lista e diz o que falta
    d = os.path.dirname(nup); switch(); a.sh(f"rm '{nup}'"); time.sleep(110); a.foto("sem-a-copia"); t = a.textos(); diz(f"      {t[:30]}"); certo("sem a cópia: o jogo continua na lista", any(re.match(JOGO, x) for x in t)); certo("e diz que o arquivo sumiu", any("Arquivo sumiu" in x for x in t))
    if pagina_do_jogo(): a.confere("falta", "Falta um arquivo deste jogo", re.escape(os.path.basename(nup)), "Forja/Jogos", "Tirar da lista")
    solta(J); switch(40); pagina_do_jogo(); a.confere("original-de-volta", "Montar", "Depois de montar, o que fica")
except SystemExit: pass
except Exception as e:
    import traceback; diz(traceback.format_exc()); falhas.append("o teste parou: " + str(e)[:200])
    try: a.foto("parou")
    except Exception: pass
diz(f"{len(falhas)} falha(s): {falhas}"); open(f"{SAIDA}/logcat.txt", "wb").write(a.adb("logcat", "-d", ok=False)); open(f"{SAIDA}/quedas.txt", "w").write("\n".join(l for l in open(f"{SAIDA}/logcat.txt", errors="replace").read().split("\n") if re.search(r"FATAL EXCEPTION|Process: app\.forja|Fatal signal", l)))
open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
