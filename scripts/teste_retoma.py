#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""A passagem para o cartão SD cortada no meio e continuada: o app fechado à força, o aparelho desligado de repente (sem avisar o Android nem esperar o disco), o cartão tirado, a pessoa que
cancela, e a tela apagada. Uso: teste_retoma.py forja.apk saida/"""
import os, sys
_s = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "teste_saves.py"), encoding="utf-8").read()
exec(_s[:_s.index("def dois_aparelhos")])
def pagina():
    a.abre(22); return a.toca(r"Ajustes \(X\)", False, 4) and a.toca("Aparelho ou cartão SD", True, 5)
def ate(*alvos, t=60):
    t0 = time.time()
    while time.time() - t0 < t:
        x = "\n".join(a.textos())
        if all(re.search(k, x) for k in alvos): return True
        time.sleep(2)
    return False
tem = lambda f: "s" in a.sh(f"[ -f '{f}' ] && echo s", ok=False)
def grande(nome, codigo, mb):
    """Um disco de PS2 de mentira, grande o bastante para dar tempo de cortar a cópia"""
    a.poe(f"{J}/{nome}", iso(codigo)); a.sh(f"head -c {mb}m /dev/urandom >> '{J}/{nome}'; sync"); return a.sha(f"{J}/{nome}")
def corta(parte, mb, depois):
    """Espera o pedaço chegar a tantos MB, no próprio aparelho, e corta na hora"""
    try: r = a.sh(f"i=0; while [ $(stat -c %s '{parte}' 2>/dev/null || echo 0) -lt {mb << 20} ] && [ $i -lt 20000 ]; do i=$((i+1)); done; stat -c %s '{parte}'; {depois}", ok=False, t=120).strip()
    except subprocess.TimeoutExpired: r = "?"
    diz(f"      cortado com {r} bytes"); return r
def liga():
    a.adb("wait-for-device", t=300)
    for _ in range(90):
        if a.sh("getprop sys.boot_completed", ok=False).strip() == "1": break
        time.sleep(2)
    a.adb("root", ok=False); time.sleep(6); a.adb("wait-for-device"); time.sleep(15); a.sh(f"input keyevent 82; settings put global hide_error_dialogs 1; appops set --uid {PAC} MANAGE_EXTERNAL_STORAGE allow; pm grant {PAC} android.permission.POST_NOTIFICATIONS", ok=False)   # o Android ainda não tinha gravado a permissão dada pelo teste
def volume():
    v = re.search(r"(public:\S+) (\w+) ?(\S*)", a.sh("sm list-volumes all")); return v.groups()
def começa(console, outro="Cartão SD"):
    if not (pagina() and a.toca(f"{console}: {outro}", True, 6)): return False
    return ate(f"{console} no .*\\?", "Vão agora")
def terminou(nome, *arqs):
    certo(f"{nome}: terminou", ate("Pronto: ", t=120)); a.foto(nome + "-pronto"); a.toca("Deixar nos dois", False, 4)
    for f, h in arqs: certo(f"{nome}: {f} igual no cartão", a.sha(K + "/" + f) == h)
    certo(f"{nome}: nenhum pedaço ficou", a.sh(f"find {F} -name '.*.parte'", ok=False).strip() == "")


try:
    a = Celular("emulator-5554", "tablet"); a.adb("root", ok=False); time.sleep(5); a.adb("wait-for-device"); a.instala(); a.abre(14)
    a.sh("sm set-virtual-disk true"); time.sleep(8); disco = re.search(r"disk:\S+", a.sh("sm list-disks")); a.sh(f"sm partition {disco[0]} public", t=120); time.sleep(12)
    v = re.search(r"(public:\S+) mounted (\S+)", a.sh("sm list-volumes all")); SD = "/storage/" + v[2]; F, J = SD + "/Forja", RAIZ + "/Jogos"; K = F + "/Jogos"; nome = "Jogo Grande.iso"; parte = f"{K}/.{nome}.parte"
    a.poe(J + "/A pequeno.iso", iso("SLUS_214.94")); p1 = a.sha(J + "/A pequeno.iso"); h = grande(nome, "SCUS_974.81", 230)

    # 1. o app é fechado à força no meio do arquivo grande, duas vezes
    if começa("PlayStation 2"):
        a.foto("antes"); a.sh("logcat -c", ok=False); a.toca("Passar", False, 0); n = corta(parte, 60, f"am force-stop {PAC}"); certo("app fechado: havia um pedaço, e não um jogo pela metade", tem(parte) and not tem(f"{K}/{nome}")); certo("app fechado: o pequeno já estava inteiro", a.sha(K + "/A pequeno.iso") == p1)
        s1 = int(a.sh(f"stat -c %s '{parte}'").strip() or 0); a.sh(f"am start -n {PAC}/dev.peanuts.app.MainActivity"); certo("app fechado: continua sozinho ao abrir", ate("Passando para o cartão SD|Pronto: ", t=60)); a.foto("continuando")
        s2 = a.sh(f"stat -c %s '{parte}' 2>/dev/null", ok=False).strip(); certo(f"app fechado: o pedaço não recomeçou do zero ({s1} para {s2 or 'pronto'})", not s2 or int(s2) >= s1 - (1 << 20)); terminou("app-fechado", (nome, h), ("A pequeno.iso", p1))
        certo("app fechado: o original continua no aparelho", a.sha(f"{J}/{nome}") == h); a.abre(22); certo("e não há mais o que continuar", not any("parou no meio" in x for x in a.textos()))

    # 2. o aparelho desliga de repente: o núcleo reinicia na hora, sem gravar o que estava na memória
    a.sh(f"rm '{K}/{nome}' '{K}/A pequeno.iso'; sync"); a.sh("input keyevent 4", ok=False)
    pagina(); a.toca("PlayStation 2: Aparelho", True, 6); ate("PlayStation 2 no aparelho|Pronto"); a.toca("Usar os de lá|OK", False, 5); a.toca("Deixar nos dois|OK", False, 3) if any(re.search("Deixar nos dois|^OK$", x) for x in a.textos()) else None
    if começa("PlayStation 2"):
        a.toca("Passar", False, 0); corta(parte, 120, "echo 1 > /proc/sys/kernel/sysrq; echo b > /proc/sysrq-trigger"); time.sleep(10); liga(); diz(f"      volumes: {a.sh('sm list-volumes all')}")
        for _ in range(20):
            x = volume()
            if x[1] == "mounted": break
            a.sh(f"sm mount {x[0]}", ok=False); time.sleep(5)
        certo("desligado: o cartão voltou", volume()[1] == "mounted"); certo("desligado: nenhum jogo pela metade com o nome certo", all(not tem(f"{K}/{f}") or a.sha(f"{K}/{f}") == q for f, q in ((nome, h), ("A pequeno.iso", p1))))
        s1 = a.sh(f"stat -c %s '{parte}' 2>/dev/null", ok=False).strip(); diz(f"      o pedaço depois de ligar: {s1 or 'nenhum'}"); certo("desligado: o pedaço ficou no cartão", bool(s1) and int(s1) >= 32 << 20)
        a.sh(f"am start -n {PAC}/dev.peanuts.app.MainActivity"); certo("desligado: continua sozinho ao abrir", ate("Passando para o cartão SD|Pronto: ", t=90)); a.foto("depois-de-ligar"); terminou("desligado", (nome, h), ("A pequeno.iso", p1)); a.sh("logcat -c", ok=False)

    # 3. a pessoa cancela, e depois toca em Continuar
    a.sh(f"rm '{K}/{nome}'; sync"); pagina(); a.toca("PlayStation 2: Aparelho", True, 6); ate("PlayStation 2 no aparelho|Pronto"); a.toca("Usar os de lá|OK", False, 5); a.toca("Deixar nos dois|OK", False, 3) if any(re.search("Deixar nos dois|^OK$", x) for x in a.textos()) else None
    if começa("PlayStation 2"):
        a.toca("Passar", False, 1); parou = a.toca("Cancelar", False, 4); certo("cancelar: diz onde continuar", parou and ate("Parei no meio", "Continuar", t=30)); a.foto("cancelou"); a.toca("OK", False, 3); a.abre(22)
        a.confere("cartao-no-alto", "A passagem para o cartão SD parou no meio", "Continuar", "Deixar como está", "Nada se perdeu"); certo("cancelar: não continua sem a pessoa pedir", not any("Passando para" in x for x in a.textos())); a.toca("Continuar", False, 3); terminou("cancelado", (nome, h))

    # 4. tudo de uma vez, com Sistema e Saves: cortado, com o cartão fora na hora de abrir, e com a tela apagada
    a.sh(f"rm '{K}/{nome}'; sync"); a.poe(RAIZ + "/Sistema/prod.keys", b"chave de mentira\n" * 50); x = volume()[0]
    if pagina() and a.toca("Passar tudo para o cartão SD", True, 25) and certo("tudo: pergunta", ate(r"Passar tudo para o cartão SD\?")):
        a.toca("Trocar", False, 0); corta(parte, 60, f"am force-stop {PAC}"); a.sh(f"sm unmount {x}", t=60, ok=False); time.sleep(5); a.sh(f"am start -n {PAC}/dev.peanuts.app.MainActivity"); time.sleep(20); a.confere("sem-o-cartao", "parou no meio", "Coloque o cartão SD")
        a.sh(f"sm mount {x}", t=60); certo("tudo: o cartão volta e ela continua sozinha", ate("Passando para o cartão SD|Vendo os dois lugares|O Forja está no cartão SD", t=90)); a.foto("cartao-voltou"); a.sh("input keyevent 26"); time.sleep(40); a.sh("input keyevent 26; input keyevent 82"); time.sleep(3)
        if not ate("O Forja está no cartão SD", t=30): a.sh(f"am start -n {PAC}/dev.peanuts.app.MainActivity"); time.sleep(15)
        certo("tudo: terminou com a tela apagada", ate("O Forja está no cartão SD", t=60)); a.foto("tudo-pronto"); a.toca("OK", False, 8); certo("tudo: o jogo e as chaves estão no cartão", a.sha(f"{K}/{nome}") == h and tem(F + "/Sistema/prod.keys")); certo("tudo: nenhum pedaço ficou", a.sh(f"find {F} -name '.*.parte'", ok=False).strip() == "")
        a.abre(22); a.toca("PS2", False, 5); a.confere("no-fim", "2 jogos")
except Exception as e:
    import traceback; diz(traceback.format_exc()); falhas.append("o teste parou: " + str(e)[:200])
    try: a.foto("parou")
    except Exception: pass
diz(f"{len(falhas)} falha(s): {falhas}"); open(f"{SAIDA}/logcat.txt", "wb").write(a.adb("logcat", "-d", ok=False)); open(f"{SAIDA}/quedas.txt", "w").write("\n".join(l for l in open(f"{SAIDA}/logcat.txt", errors="replace").read().split("\n") if re.search(r"FATAL EXCEPTION|Process: app\.forja|Fatal signal", l)))
open(f"{SAIDA}/resultado.txt", "w").write("\n".join(linhas))
