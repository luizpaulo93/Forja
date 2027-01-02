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
    """Os saves de Switch num cartão de verdade, como quem escolheu isso antes: ele sai, volta, fica só para leitura, e a pasta Forja inteira também. Nenhum save se perde, e nenhum jogo fica parado"""
    X = f"/data/data/{PAC}/shared_prefs"; APP = f"/storage/emulated/0/Android/data/{PAC}/files"; AQUI = f"{APP}/saves/{W}/save.bin"
    def pref(n, arq="peanuts"): return (re.findall(rf'name="{n}">([^<]*)', a.sh(f"cat {X}/{arq}.xml", ok=False)) or [""])[0]
    def poe(n, v, arq="peanuts"): a.sh(f"am force-stop {PAC}"); a.sh(f"sed -i '/name=\"{n}\"/d" + (f"; s#</map>#<string name=\"{n}\">{v}</string>\\n</map>#" if v else "") + f"' {X}/{arq}.xml", ok=False)
    def save(caminho, texto, dias):
        a.poe(caminho, texto.encode() * 50, int(time.time() - dias * 86400))
        if caminho.startswith(APP): a.sh(f"chown -R $(stat -c %u {APP}) {APP}/saves", ok=False)
        return sha(texto.encode() * 50)
    def espera(h, t=60):
        t0 = time.time()
        while time.time() - t0 < t:
            if a.sha(AQUI) == h: return True
            time.sleep(3)
        return False
    def limpo(): [poe(n, None) for n in ("save_dir", "save_dir_cartao", "build_dir")]; poe(f"folder_save_{W}", None, "launcher"); a.sh(f"sed -i '/interna_viu/d' {X}/forja.xml", ok=False)
    def guardados(): return int(a.sh(f"find {RAIZ}/Saves -name '*.forjasave' | wc -l").strip())
    VOL, N = a.cartao_virtual(); SD = "/storage/" + N; LA = SD + "/Saves de Switch"; f = f"{LA}/{W}/save.bin"; diz(a.sh("sm list-volumes all", ok=False))
    def sai(): a.sh(f"am force-stop {PAC}"); a.sh(f"sm unmount {VOL}", t=60, ok=False); time.sleep(6); certo("o cartão saiu", "No such file" in a.sh(f"ls {SD} 2>&1", ok=False))
    def entra(): a.sh(f"sm mount {VOL}", t=60, ok=False); time.sleep(8); certo("o cartão voltou", "No such file" not in a.sh(f"ls {SD} 2>&1", ok=False))
    diz("      as preferências do app: " + a.sh(f"ls {X}", ok=False).replace("\n", " "))

    def cartao_raiz(): a.sh(f"am force-stop {PAC}; mkdir -p {SD}/Forja/Sistema {SD}/Forja/Jogos {SD}/Forja/Saves; printf '{SD}/Forja' > /data/data/{PAC}/files/lugar.txt; chown $(stat -c %u /data/data/{PAC}/files) /data/data/{PAC}/files/lugar.txt; restorecon /data/data/{PAC}/files/lugar.txt")

    # 1. o cartão no lugar: o app pergunta uma vez, e quem quer ficar com ele fica
    limpo(); velho = save(AQUI, "velho, da memória interna. ", 9); do1 = save(f, "do cartão, primeiro. ", 5); poe("save_dir", LA); poe("build_dir", SD + "/Montagens"); a.sh(f"mkdir -p '{SD}/Montagens'"); a.abre(20)
    a.confere("oferta", r"Salvar tudo na memória interna\?", "os saves e as montagens de Switch vão para o cartão", "nada do cartão é apagado", "Deixar no cartão"); a.toca("Deixar no cartão", False, 12)
    certo("deixar no cartão: nada mudou", pref("save_dir") == LA and pref("build_dir") == SD + "/Montagens" and a.sha(AQUI) == velho and a.sha(f) == do1); a.abre(20); certo("a pergunta não volta", not any("Salvar tudo na memória interna?" in t for t in a.textos())); time.sleep(8); n = guardados()

    # 2. o cartão sai: o jogo segue com o save mais novo, que estava nele, sem a pessoa fazer nada
    sai(); a.abre(24); a.confere("cartao-saiu-sozinho", "Saves na memória interna", "O cartão SD não está no aparelho", "nele entra sozinho"); certo("o save mais novo, que era do cartão, está na memória interna", espera(do1)); a.toca("OK", False, 4)
    certo("os saves e as montagens novas vão para a memória interna", pref("save_dir") == "" and pref("build_dir") == "" and pref("save_dir_cartao") == LA); certo("o velho da memória interna ficou guardado", guardados() >= n)
    switch(); pagina_do_jogo(); a.foto("sem-cartao-pagina"); certo("o jogo não fala mais de pasta fora de alcance", not any("fora de alcance" in t or "não está no aparelho" in t for t in a.textos())); a.abre(18); certo("o aviso vem uma vez só", not any("Saves na memória interna" in t for t in a.textos()))

    # 3. o cartão volta com um save mais novo ainda: ele entra, e o lugar continua a memória interna
    entra(); a.sh(f"am force-stop {PAC}"); do2 = save(f, "do cartão, mais novo ainda. ", 1); a.abre(24); certo("o cartão voltou com um save mais novo, e ele entrou", espera(do2)); a.foto("cartao-voltou"); certo("os saves continuam na memória interna", pref("save_dir") == "" and pref("save_dir_cartao") == ""); certo("o save do cartão ficou inteiro", a.sha(f) == do2)

    # 4. a pessoa aceita trazer, com o cartão no lugar
    m = guardados(); limpo(); velho2 = save(AQUI, "outro velho, da memória interna. ", 3); do3 = save(f, "do cartão, de hoje. ", 0.01); poe("save_dir", LA); a.abre(20)
    a.toca("Usar a memória interna", False, 14); a.confere("trouxe", "Saves na memória interna", "Os do cartão continuam lá"); certo("trazer: entrou o mais novo", espera(do3)); a.toca("OK", False, 4); certo("trazer: o do cartão ficou inteiro, e nenhum save saiu da lista", a.sha(f) == do3 and guardados() >= m + 1 and pref("save_dir") == "")

    # 5. na memória interna está o mais novo: o do cartão não passa por cima
    limpo(); novo = save(AQUI, "jogado hoje, na memória interna. ", 0.001); poe("save_dir", LA); a.sh(f"sed -i 's#</map>#<boolean name=\"interna_viu\" value=\"true\" />\\n</map>#' {X}/forja.xml", ok=False); sai(); a.abre(24); a.toca("OK", False, 4); time.sleep(6); certo("o mais novo já era o da memória interna, e ficou", a.sha(AQUI) == novo); entra(); a.abre(24); time.sleep(10); a.foto("separados"); certo("e continua valendo com o cartão de volta", a.sha(AQUI) == novo and a.sha(f) == do3)

    # 6. o cartão só para leitura
    limpo(); do4 = save(f, "do cartão que estragou. ", 0.0005); time.sleep(45); poe("save_dir", LA); a.sh(f"mount -o remount,ro /mnt/media_rw/{N}", ok=False); diz(a.sh(f"mount | grep {N}", ok=False)); a.abre(26); a.confere("so-leitura", "Saves na memória interna"); certo("cartão só para leitura: o save dele veio", espera(do4)); a.toca("OK", False, 4); certo("cartão só para leitura: os saves novos vão para a memória interna", pref("save_dir") == ""); a.sh(f"mount -o remount,rw /mnt/media_rw/{N}", ok=False); time.sleep(3)

    # 7. a pasta Forja inteira no cartão, e ele sai: um toque, e o app segue na memória interna
    limpo(); cartao_raiz()
    a.sh(f"cp -r {RAIZ}/Saves/. {SD}/Forja/Saves/", ok=False); a.abre(20); a.confere("forja-no-cartao", r"Salvar tudo na memória interna\?", "Os jogos continuam no cartão"); a.toca("Deixar no cartão", False, 6); so_la = guardados(); sai(); a.abre(16)
    a.confere("forja-sem-cartao", "O cartão SD não está no aparelho", "Usar a memória interna", "Procurar de novo"); a.toca("Usar a memória interna", False, 24); a.foto("forja-na-interna"); certo("o Forja está na memória interna", "lugar.txt" not in a.sh(f"ls /data/data/{PAC}/files", ok=False)); a.toca("OK", False, 4); certo("e mostra a biblioteca", not any("O cartão SD não está no aparelho" == t for t in a.textos()))
    a.abre(20); a.toca(r"Ajustes \(X\)", False, 4); a.toca("Aparelho ou cartão SD", True, 5); a.confere("pagina-interna", "O app salva tudo na memória interna", "Só muda se você escolher")
    certo("nenhum save saiu da lista", guardados() >= so_la); entra()

    # 8. a pasta Forja inteira num cartão que estragou: o app avisa e traz Sistema e Saves, lendo do cartão
    so = f"{SD}/Forja/Saves/so-no-cartao.txt"; a.sh(f"am force-stop {PAC}; echo nota > {so}"); cartao_raiz(); a.sh(f"mount -o remount,ro /mnt/media_rw/{N}; mount -o remount,ro /mnt/pass_through/0/{N}", ok=False); diz(a.sh(f"touch {SD}/x 2>&1; touch /mnt/media_rw/{N}/x 2>&1", ok=False)); a.abre(20)
    a.confere("forja-so-leitura", "O cartão SD não aceita gravações", "sinal de defeito", "Usar a memória interna"); a.toca("Usar a memória interna", False, 20); a.confere("trazer-sistema", "Trazer Sistema e Saves para o aparelho|Trazer Sistema"); a.toca("Passar", False, 45); a.foto("trouxe-sistema")
    certo("do cartão que estragou, o Forja veio para a memória interna", "lugar.txt" not in a.sh(f"ls /data/data/{PAC}/files", ok=False)); certo("com o que só estava no cartão", "nota" in a.sh(f"cat {RAIZ}/Saves/so-no-cartao.txt 2>&1", ok=False)); certo("e nenhum save saiu da lista", guardados() >= so_la)
    a.sh(f"mount -o remount,rw /mnt/pass_through/0/{N}; mount -o remount,rw /mnt/media_rw/{N}; rm -f {so} {RAIZ}/Saves/so-no-cartao.txt", ok=False); a.sh(f"am force-stop {PAC}"); limpo()
def sem_o_jogo():
    """Só a atualização de um jogo na pasta, e um jogo que ainda não tem receita: os dois aparecem, com o motivo"""
    J = RAIZ + "/Jogos"; l = ("Nintendo Switch Sports [0100D2F00D5C0800][v589824].nsp", "Jogo de Prova [0100ABCDABCD0000][v0].nsp")
    for x in l: a.poe(f"{J}/{x}", os.urandom(90000))
    switch(30); a.confere("falta-o-jogo", "Nintendo Switch Sports: falta o jogo", "Na pasta só há a atualização", "ainda não tem a receita", "Jogo de Prova")
    if a.toca("Nintendo Switch Sports: falta o jogo.*", False, 4): a.confere("falta-explica", "termina em 000", "0100D2F00D5C0800", "Jogos aceitos"); a.toca("OK", False, 3)
    a.toca("Jogo de Prova.*", True, 6); a.confere("sem-receita", "ainda não tem a receita"); a.abre(16)
    if a.toca("Atualizar", False, 14): a.confere("falta-no-atualizar", "falta o jogo")
    for x in l: a.sh(f"rm '{J}/{x}'")
    a.abre(20); certo("sem os arquivos, o aviso sai", not any("falta o jogo" in t for t in a.textos()))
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
            switch(); a.toca(JOGO, False, 6); a.confere("destino-sem-cartao", "Memória do aparelho"); certo("a pasta de montagem do cartão ausente saiu da frente", "build_dir\"" not in a.sh(f"cat {P}", ok=False))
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
        if vez == 0:   # montado: abre montado, sem Montar nem Emular nos botões; uma DLC nova traz o Montar para o lado do Jogar, e tirar a DLC o leva
            def botoes(): t = {e.get("text") for e in a.telas().iter("node") if e.get("class") == "android.widget.Button"}; return [x for x in ("Jogar", "Montar", "Emular") if x in t]
            switch(); pagina_do_jogo(); a.foto("montado-botoes"); certo(f"montado: só Jogar {botoes()}", botoes() == ["Jogar"])
            L = f"{J}/Super Mario Bros. Wonder DLC [010015100B515001][v0].nsp"; a.poe(L, os.urandom(70000)); switch(40); pagina_do_jogo(); a.confere("montado-mais-arquivos", "Jogar abre a montagem atual"); certo(f"montado, com mais arquivos: Jogar e Montar {botoes()}", botoes() == ["Jogar", "Montar"]); a.sh(f"rm '{L}'"); a.abre(20)
        switch(); a.confere(nome + "-sem-original", "Super Mario Bros"); certo(f"{nome}: a cópia montada está inteira", a.sha(nup) == h); pagina_do_jogo(); a.confere(nome + "-sozinho", "Jogar"); certo(f"{nome}: a página não sente falta de nada", not any("Falta um arquivo" in x or "original" in x for x in a.textos()))
        if vez == 0 and a.toca("Gráficos", True, 5):   # as chaves do 0.1.28 na página do jogo: aparecem, ligam e desligam, e nenhuma vem ligada num aparelho forte
            a.foto("graficos"); pr = lambda k: re.findall(rf'name="{k}[^"]*" value="(\w+)"', a.sh(f"cat /data/data/{PAC}/shared_prefs/launcher.xml", ok=False))
            for linha, k in (("Modo leve", "modo_leve"), ("Ritmo igual", "ritmo_igual"), ("30 reais, 60 na tela", "gerador_leve")):
                certo(f"{linha}: não vem ligado", "true" not in pr(k))
                if a.toca(linha, True, 3): a.foto("graficos-" + k); diz(f"      {linha}: {pr(k)}"); certo(f"{linha}: liga", "true" in pr(k)); a.toca(linha, True, 3); certo(f"{linha}: desliga", "true" not in pr(k))
        if vez == 1: (saves_no_cartao if SO_SAVES else sem_o_jogo)()   # o cartão dos saves tem a sua própria parte, original-saves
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
