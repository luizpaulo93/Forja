#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""O core compila com o JDK, que tem métodos que o Android não tem: eles passam na compilação e derrubam o app. Aqui cada método de java.* que o core chama
é procurado no android.jar. Uso: confere_api.py pasta-das-classes android.jar"""
import glob, os, re, subprocess, sys, tempfile, zipfile

def javap(*a): return subprocess.run(["javap", *a], capture_output=True, text=True).stdout

dentro = tempfile.mkdtemp()
with zipfile.ZipFile(sys.argv[2]) as z: z.extractall(dentro, [n for n in z.namelist() if n.startswith("java/")])
classes = glob.glob(sys.argv[1] + "/**/*.class", recursive=True)
usa = {}
for m in re.finditer(r"// (?:Interface)?Method (java/[\w/$]+)\.\"?([\w<>$]+)\"?:(\S+)", javap("-c", "-p", *classes)): usa.setdefault(m[1], set()).add((m[2], m[3]))
tem = {}
def le(c):
    if c in tem: return tem[c]
    tem[c] = set(); t = javap("-s", "-p", f"{dentro}/{c}.class")
    s = tem[c]; nome = None
    for l in t.splitlines():
        d = re.match(r"\s+descriptor: (\S+)", l)
        if d and nome: s.add((nome, d[1])); nome = None; continue
        n = re.match(r"\s+.*?([\w$.]+)\(", l); nome = (n[1] if "." not in n[1] else "<init>") if n else None
    cab = re.search(r"(?:class|interface) \S+(.*)\{", t)
    for p in re.findall(r"java[\w.$]+", re.sub(r"<[^<>]*(<[^<>]*>)*[^<>]*>", "", cab[1])) if cab else []: s |= le(p.replace(".", "/"))
    if c != "java/lang/Object": s |= le("java/lang/Object")
    return s
falta = [f"{c}.{n}{d}" for c, l in sorted(usa.items()) for n, d in sorted(l) if (n, d) not in le(c) and not (c.startswith("java/lang/invoke/"))]
print(f"{sum(map(len, usa.values()))} métodos conferidos em {os.path.basename(os.path.dirname(sys.argv[2]))}; faltam {len(falta)}"); print("\n".join(falta))
sys.exit(1 if falta else 0)
