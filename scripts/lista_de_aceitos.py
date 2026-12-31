#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""A lista de jogos de Switch que o app monta e as versões de cada um, tirada dos kits publicados: um jogo por linha, com o ID, o nome e as versões, da mais nova para a mais velha.
Cada versão é número:nome:estado. O número é o do arquivo do jogo (0 é o jogo base), vazio se o kit não diz; o nome é o que o console mostra, vazio se ninguém leu.
Uso: lista_de_aceitos.py feed.json pasta-dos-kits saida.tsv"""
import json, re, sys, zipfile
feed, kits, saida = sys.argv[1:4]
linhas = []
for k in json.load(open(feed, encoding="utf8"))["kits"]:
    z = zipfile.ZipFile(f"{kits}/{k['sha256']}.pnk")
    jogo = z.read("profile/game.tsv").decode("utf8", "replace")
    main = dict(re.findall(r'^\[builds\."([^"]*)"\]\nmain = "([0-9a-f]+)"', z.read("kit.toml").decode("utf8"), re.M))   # o nome da versão no kit → o programa
    numero = {m: int(n) for n, m in re.findall(r"^build\tv(\d+)\t.*?\bmain=([0-9a-f]+)", jogo, re.M)}
    sem_nome = re.findall(r"^shader_versions\tv(\d+)\s*$", jogo, re.M)
    vs = []
    for b in k["builds"]:
        v = b["version"].strip("()"); n = numero.get(main.get(b["version"], ""))
        if n is None and len(k["builds"]) == 1 and len(sem_nome) == 1: n = int(sem_nome[0])
        if re.fullmatch(r"v\d+", v): n, v = int(v[1:]), ""
        vs.append((n, "" if v == "?" else v.replace("\t", " ").replace(":", " "), b["status"]))
    vs.sort(key=lambda x: (x[0] if x[0] is not None else -1, [int(p) for p in re.findall(r"\d+", x[1])]), reverse=True)
    linhas.append((k["name"], "\t".join([k["title_id"], k["name"].replace("\t", " ")] + [f"{'' if n is None else n}:{v}:{e}" for n, v, e in vs])))
linhas.sort(key=lambda x: x[0].casefold())
open(saida, "w", encoding="utf8", newline="\n").write("\n".join(l for _, l in linhas) + "\n")
print(len(linhas), "jogos")
