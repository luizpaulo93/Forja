#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Forja/Adicionar funções com uma função de mentira: os ZIPs que o app recusa, o bom, um jogo sem receita que abre por ela, o save, a queda e o erro dela, e tirar.
Uso: teste_funcao.py forja.apk saida/ , com os ZIPs de prova-funcao/monta.sh em ./funcoes"""
import os, sys
_s = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_saves.py"), encoding="utf-8").read()
exec(_s[:_s.index("def dois_aparelhos")])
PASTA, X = RAIZ + "/Adicionar funções", f"/data/data/{PAC}/files"
def poe(nome, como="emulador.zip"):
    a.sh(f"rm -f '{PASTA}'/*.zip", ok=False); a.adb("push", "funcoes/" + nome, f"{PASTA}/{como}"); a.sh(f"touch '{PASTA}/{como}'")
def guardadas(): return [x for x in a.sh(f"ls {X}/funcoes 2>/dev/null", ok=False).split() if x]
def ate(alvo, t=40):
    t0 = time.time()
    while time.time() - t0 < t:
        if any(re.search(alvo, x) for x in a.textos()): return True
        time.sleep(2)
    return False
def jogo(nome): a.abre(20); a.toca("Switch", False, 6); return a.toca(nome + ".*", True, 6)
def botoes():
    """Os botões de abrir e montar que a página mostra. O título da área também se chama Montar, e não conta"""
    t = {e.get("text") for e in a.telas().iter("node") if e.get("class") == "android.widget.Button"}; return [x for x in ("Jogar", "Montar", "Emular") if x in t]
def paradas(): return a.sh(f"grep -c stopped {X}/build-history.tsv", ok=False).strip() + a.sh(f"tail -1 {X}/build-history.tsv", ok=False)
def monta():
    e = [e for e in a.telas().iter("node") if e.get("class") == "android.widget.Button" and e.get("text") == "Montar"]
    if certo("o botão Montar está na tela", bool(e)):
        n = paradas(); a.toque(e[0]); t0 = time.time()
        while time.time() - t0 < 300 and paradas() == n: time.sleep(4)   # o arquivo é de mentira: a montagem para sozinha
        diz(f"      parou em {time.time() - t0:.0f} s"); time.sleep(3)
def cor():
    from PIL import Image
    a.foto("cor"); im = Image.open(f"{SAIDA}/{fotos[0]:02d}-{a.nome}-cor.png").convert("RGB"); return im.getpixel((im.width // 2, im.height // 2))
def prova(): return [x for x in a.adb("logcat", "-d", "-s", "ForjaProva", ok=False).decode(errors="replace").splitlines() if "ForjaProva" in x]
def quadro(): q = re.findall(r"quadro (\d+)", "\n".join(prova())); return int(q[-1]) if q else 0
def vivo(): return bool(a.sh(f"pidof {PAC}:funcao", ok=False).strip())
def sai(): a.sh("input keyevent 4"); time.sleep(3); a.confere("sair", r"Sair do jogo\?"); a.toca("Sair", False, 8)
def escolhas():
    # Montar ou Emular. Com receita, os dois (a deste jogo vem no app, e é para a atualização 1.2.1); outra versão sem receita, só Emular; a versão de volta, os dois
    R, JG = "010015100B514000", RAIZ + "/Jogos"; C, V = f"{JG}/wonder-base.xci", f"{JG}/wonder-update.nsp"; a.adb("push", "mentira/jogo/wonder-base.xci", C); a.adb("push", "mentira/jogo/wonder-update.nsp", V); jogo(r"Super Mario Bros\. Wonder")
    certo("com receita: Montar e Emular", botoes() == ["Montar", "Emular"]); a.confere("com-receita", "cada um o seu save"); a.sh("wm size 1600x2560; wm density 340; settings put system accelerometer_rotation 0; settings put system user_rotation 1"); jogo(r"Super Mario Bros\. Wonder"); a.confere("deitado", "cada um o seu save"); certo(f"na tela larga, os dois {botoes()}", botoes() == ["Montar", "Emular"]); a.sh("wm size reset; wm density reset; settings put system user_rotation 0"); jogo(r"Super Mario Bros\. Wonder"); a.toca("Emular", False, 10); a.foto("com-receita-aberto"); certo("Emular abre sem montar", any(R in x for x in prova())); sai()
    U = "/data/local/tmp/wonder-update.nsp"; a.sh(f"mv '{V}' {U}"); jogo(r"Super Mario Bros\. Wonder"); a.confere("outra-versao", "Emular", "Sem receita para a versão", "O app monta a"); certo("versão sem receita: só Emular", botoes() == ["Emular"] and "Montar assim mesmo" not in a.textos())
    a.sh(f"cp {U} '{V}'; rm {U}"); jogo(r"Super Mario Bros\. Wonder"); certo("trocou a versão: Montar volta", botoes() == ["Montar", "Emular"]); a.foto("versao-de-volta")
    # a montagem recusa o arquivo, que é de mentira: só Emular, com o motivo; mais um arquivo do jogo, e Montar volta
    monta(); a.foto("recusada"); diz("      " + a.sh(f"cut -f5,6,7 {X}/build-history.tsv", ok=False).strip().replace("\n", " / "))
    jogo(r"Super Mario Bros\. Wonder"); a.confere("recusada-so-emular", "Emular", "A montagem não aceitou estes arquivos"); certo("recusada: só Emular, sem falar de um botão que não está na página", botoes() == ["Emular"] and not any("Montar assim mesmo" in t for t in a.textos()))
    M = a.sh(f"ls -d {RAIZ}/*/*/*{R}* {RAIZ}/*/*/*/*{R}* {RAIZ}/*/*/*/*/*{R}* 2>/dev/null | grep -v nsp | head -1", ok=False).strip(); diz("      a pasta do jogo: " + M); a.sh(f"mkdir -p '{M}/Mods/Um mod/romfs'; echo x > '{M}/Mods/Um mod/romfs/a.txt'"); jogo(r"Super Mario Bros\. Wonder"); certo("mais um arquivo do jogo: Montar volta", botoes() == ["Montar", "Emular"]); a.foto("montar-voltou")
    monta(); jogo(r"Super Mario Bros\. Wonder"); certo("recusada com o mod também: só Emular", botoes() == ["Emular"]); a.sh(f"rm '{C}' '{V}'; rm -r '{M}/Mods/Um mod'")
    # a receita que não vem no app, mas está na internet: os dois botões também, e Montar a baixa primeiro
    K = f"{JG}/Bastion [010038600B27E000][v0].nsp"; a.poe(K, os.urandom(90300)); jogo("Bastion"); a.confere("receita-na-internet", "Primeiro baixa a receita"); certo(f"receita na internet: Montar e Emular {botoes()}", botoes() == ["Montar", "Emular"]); a.sh(f"rm '{K}'")

try:
    a = Celular("emulator-5554", "tablet"); a.adb("root", ok=False); time.sleep(5); a.adb("wait-for-device"); a.instala(); a.abre(16)
    a.adb("push", "mentira/novas.keys", RAIZ + "/Sistema/prod.keys"); a.adb("push", "mentira/fw", RAIZ + "/Sistema/Firmware.23.6.0")
    for i, n in enumerate(("Jogo de Prova", "Jogo que Trava", "Jogo com Erro")): a.poe(f"{RAIZ}/Jogos/{n} [0100ABCDABC{i}0000][v0].nsp", os.urandom(90000 + i))
    if os.environ.get("PARTE") == "funcao-montar": poe("boa.zip"); a.abre(18); certo("o emulador de prova ligou", ate("Emulador de prova ligado")); a.toca("OK", False, 3); escolhas(); raise SystemExit   # a página do jogo, numa parte só dela
    certo("o app criou a pasta Adicionar funções", "funções" in a.sh(f"ls {RAIZ}"))
    jogo("Jogo de Prova"); a.confere("sem-funcao", "ainda não tem a receita"); certo("sem receita: só Emular", botoes() == ["Emular"])
    a.confere("sem-receita-motivo", "Ainda não há receita", "como adicionar"); a.toca("Emular", False, 5); a.confere("emular-sem-o-emulador", "Adicionar funções", "Abrir a pasta")   # sem o emulador, o botão leva a quem o põe

    for zip_, frase in (("outra-chave.zip", "assinado por outra pessoa"), ("mexido.zip", "não é o que foi assinado"), ("com-chaves.zip", "traz chaves, firmware ou jogos"), ("nova-demais.zip", "versão mais nova do Forja"), ("cortado.zip", "incompleto")):
        poe(zip_); a.abre(16); certo(f"{zip_}: recusado, com o motivo", ate(frase)); a.foto(zip_[:-4]); certo(f"{zip_}: nada dele ficou no app", not guardadas()); a.toca("OK", False, 3)
    a.toca(r"Ajustes \(X\)", False, 4); a.toca("Adicionar funções", True, 5); a.confere("pagina-recusa", "O ZIP da pasta não foi usado", "incompleto", "Abrir a pasta")

    # o que a pessoa baixa: um ZIP alheio com o mesmo nome fica onde está, e sem aviso se ela não veio da página; o do Forja vai sozinho para a pasta
    a.sh(f"rm -f '{PASTA}'/*.zip", ok=False); B = "/storage/emulated/0/Download/emulador.zip"; a.adb("push", "funcoes/outra-chave.zip", B); a.sh(f"touch {B}"); h = a.sha(B); a.abre(18); a.foto("alheio"); certo("ZIP alheio em Downloads: nem tocado, nem avisado", a.sha(B) == h and not any("Não usei" in t for t in a.textos()))
    a.toca(r"Ajustes \(X\)", False, 4); a.toca("Adicionar funções", True, 5); a.confere("pagina-baixar", "ele acha o arquivo em Downloads")
    if "Baixar o emulador" in a.textos():   # só quando o app tem o endereço da página
        a.toca("Baixar o emulador", False, 8); a.foto("foi-a-pagina"); diz("      na frente: " + a.sh("dumpsys activity activities | grep -m1 ResumedActivity", ok=False).strip())
        a.sh(f"touch {B}"); a.abre(18); certo("veio da página com um ZIP ruim: diz por quê", ate("não tem a assinatura do Forja")); a.foto("baixou-ruim"); certo("e ele continua em Downloads", a.sha(B) == h); a.toca("OK", False, 3)
    # outros ZIPs de Downloads não são tocados, e o do emulador é reconhecido por dentro, com o nome que a pessoa quiser
    a.sh(f"rm -f {B}"); O = "/storage/emulated/0/Download/fotos.zip"; a.adb("push", "funcoes/outro.zip", O); B = "/storage/emulated/0/Download/meu-switch.zip"
    a.adb("push", "funcoes/boa.zip", B); a.sh(f"touch {B}; sleep 1; touch {O}"); a.abre(18); certo("o que baixou foi aceito, sem nenhum toque", ate("Emulador de prova ligado")); a.foto("baixou-bom"); certo("e saiu de Downloads para a pasta certa", "No such" in a.sh(f"ls {B} 2>&1", ok=False) and "emulador.zip" in a.sh(f"ls '{PASTA}'")); certo("o ZIP de outra coisa continua lá", "No such" not in a.sh(f"ls {O} 2>&1", ok=False)); a.toca("OK", False, 3)
    a.toca(r"Ajustes \(X\)", False, 4); a.toca("Adicionar funções", True, 5); a.toca("Desligar e tirar do app", True, 4); a.toca("Tirar", False, 6)

    poe("outro.zip", "qualquer.zip"); a.abre(16); certo("um ZIP que não é função, na pasta: diz por quê", ate("Não usei o qualquer.zip")); a.foto("qualquer"); a.toca("OK", False, 3)
    poe("boa.zip", "Meu Switch.zip"); a.adb("push", "funcoes/outro.zip", f"{PASTA}/emulador-codigo.zip"); a.abre(16); certo("o bom foi aceito", ate("Emulador de prova ligado")); a.foto("aceito"); a.toca("OK", False, 3); certo("uma função guardada", len(guardadas()) == 1)
    a.sh(f"rm '{PASTA}'/*.zip")   # a pessoa pode apagar o ZIP
    for vez in (1, 2):
        jogo("Jogo de Prova"); a.confere(f"com-funcao-{vez}", "Emular", "Ainda não há receita"); a.toca("Emular", False, 10)
        a.foto(f"aberto-{vez}"); l = prova(); [certo(f"aberto {vez}: {x}", any(x in y for y in l)) for x in ("Prova de Jogo de Prova", "0100ABCDABC00000", "87 KB", "chaves: sim", "prioridade -8 em ForjaProvaLinha", f"vez {vez}")]; certo("num processo só dela", vivo()); c = cor(); certo(f"a tela vem do código nativo {c}", c[0] < 200 and abs(c[0] - 0x80) < 12 and c[1] < 60 and abs(c[2] - 0xA0) < 12)
        q = quadro(); time.sleep(4); r = quadro(); certo(f"o jogo anda: {q} e depois {r}", r > q > 0)
        sai(); certo("o processo acabou com o jogo", not vivo()); certo("voltou à biblioteca", any("Jogo de Prova" in t for t in a.textos())); certo("saída por bem: sem aviso de queda", not any("fechou sozinho" in t for t in a.textos()))
    certo("o save ficou", a.sh(f"cat {X}/funcoes-dados/saves/0100ABCDABC00000/user/vezes.txt", ok=False).strip() == "2"); a.abre(25); s = a.sh(f"find {RAIZ}/Saves | grep 'Jogo de Prova'", ok=False); certo("e entrou no histórico de saves", bool(s.strip())); diz("      " + s.replace("\n", " "))

    jogo("Jogo que Trava"); a.toca("Emular", False, 14); certo("a função caiu, e o app não", not vivo()); a.abre(14) if not any("fechou sozinho" in t for t in a.textos()) else None; a.confere("caiu", "O jogo fechou sozinho", "Nem todo jogo abre nele", "registro.txt"); certo("o registro está na pasta", "prova de Jogo que Trava" in a.sh(f"cat '{PASTA}/registro.txt'", ok=False)); a.toca("OK", False, 3)
    jogo("Jogo com Erro"); a.toca("Emular", False, 10); a.confere("erro", "Este jogo não abriu", "pede uma atualização"); a.toca("Voltar", False, 6); certo("depois do erro, sem aviso de queda", not any("fechou sozinho" in t for t in a.textos()))

    d = guardadas()[0]; a.sh(f"am force-stop {PAC}; chmod 600 {X}/funcoes/{d}/classes.dex; echo x >> {X}/funcoes/{d}/classes.dex"); jogo("Jogo de Prova"); certo("mexida dentro do app: não é usada", any("como adicionar" in t for t in a.textos())); a.foto("mexida")
    poe("boa.zip"); a.abre(18); ate("Emulador de prova ligado"); a.toca("OK", False, 3); jogo("Jogo de Prova"); certo("com o ZIP de novo, volta", not any("como adicionar" in t for t in a.textos()))
    a.abre(14); a.toca(r"Ajustes \(X\)", False, 4); a.toca("Adicionar funções", True, 5); a.confere("pagina-ligada", "Emulador de prova 1", "Licença e código-fonte"); a.toca("Desligar e tirar do app", True, 4); a.toca("Tirar", False, 6); a.confere("tirada", "Nenhum", "Usar o ZIP da pasta"); certo("tirar apaga o código, e não o save", not guardadas() and a.sh(f"ls {X}/funcoes-dados/saves", ok=False).strip() != "")
    jogo("Jogo de Prova"); certo("tirada, não volta sozinha", any("como adicionar" in t for t in a.textos()))
except Exception as e:
    import traceback; falhas.append(repr(e)); diz("FALHA " + traceback.format_exc())
finally:
    open(f"{SAIDA}/logcat.txt", "w").write(a.adb("logcat", "-d", ok=False).decode(errors="replace")); diz("quedas: " + str(re.findall(r"FATAL EXCEPTION.*", open(f"{SAIDA}/logcat.txt").read())[:5]))
    certo("o app em si não fechou sozinho nenhuma vez", not re.search(r"Process: app\.forja\.emu, PID", open(f"{SAIDA}/logcat.txt").read()))
    diz(f"{len(falhas)} falha(s): {falhas}"); open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
