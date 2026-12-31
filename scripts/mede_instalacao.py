#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Quanto cada APK ocupa depois de instalado, num Android ligado por adb: o APK, as bibliotecas extraídas e o que o Android prepara do código. Instala sem o modo
incremental do adb (nele o Android não prepara o código, e a loja e o gerenciador de arquivos não o usam), mede e desinstala.
Uso: mede_instalacao.py app.apk outro.apk"""
import re, subprocess, sys, time
PAC = "app.forja.emu"
sh = lambda c: subprocess.run(["adb", "shell", c], capture_output=True, text=True).stdout
def abre():
    """Quanto o app demora para mostrar a primeira tela, começando do zero, em milissegundos"""
    r = []
    for _ in range(5):
        sh(f"am force-stop {PAC}; sync; echo 3 > /proc/sys/vm/drop_caches"); time.sleep(3)
        m = re.search(r"TotalTime: (\d+)", sh(f"am start -W -n {PAC}/dev.peanuts.app.MainActivity")); r.append(int(m.group(1)) if m else -1); time.sleep(2)
    return sorted(r)
subprocess.run(["adb", "root"], capture_output=True); time.sleep(4); subprocess.run(["adb", "wait-for-device"])
for apk in sys.argv[1:]:
    subprocess.run(["adb", "uninstall", PAC], capture_output=True)
    t = time.time(); r = subprocess.run(["adb", "install", "--no-incremental", apk], capture_output=True, text=True); t = time.time() - t
    base = re.search(r"package:(\S+)/base\.apk", sh(f"pm path {PAC}"))
    if not base: print(apk, "não instalou:", r.stdout[-300:], r.stderr[-300:]); continue
    d = base.group(1); n = {}
    for l in sh(f"stat -c '%s %n' {d}/base.apk {d}/lib/arm64/*.so {d}/oat/arm64/base.* {d}/oat/x86_64/base.* {d}/oat/arm64/base.vdex {d}/oat/arm64/base.odex {d}/oat/x86_64/base.vdex {d}/oat/x86_64/base.odex 2>/dev/null").splitlines():
        s, p = l.split(" ", 1); n[p] = int(s)
    parte = lambda *q: sum(v for k, v in n.items() if any(x in k for x in q)) / 1e6
    print(f"{apk}: instala em {t:.0f} s; APK {parte('/base.apk'):.1f} MB, bibliotecas {parte('/lib/'):.1f} MB, código preparado {parte('/oat/'):.1f} MB, total {sum(n.values()) / 1e6:.1f} MB")
    sh(f"am start -W -n {PAC}/dev.peanuts.app.MainActivity"); time.sleep(8); print("    abre em, em ms:", abre())
    print("   ", sh(f"dumpsys package {PAC} | grep -A6 -m1 'Dexopt state' ; dumpsys package dexopt | grep -A4 'app.forja.emu'").strip()[:600].replace("\n", "\n    "))
    subprocess.run(["adb", "uninstall", PAC], capture_output=True)
