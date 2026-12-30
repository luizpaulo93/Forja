#!/usr/bin/env python3
"""Faz o banco de jogos de Super Nintendo, Nintendo 64, PSP e PS Vita que vai no app (assets/forja/jogos-*.tsv): CRC32, nome No-Intro, código do cartucho e o arquivo da
capa em github.com/libretro-thumbnails. E a lista de capas do Wii U, que o app casa pelo nome do jogo.

Uso: faz_banco.py <pasta com os .dat de libretro-database/metadat/no-intro> <pasta com os clones de libretro-thumbnails> <saída>
No PSP e no PS Vita quem diz o jogo é o código dele, e entram também os .dat de ../redump. O console sem o clone das capas fica como estava.
Os .dat são os do No-Intro que o libretro-database publica; daqui saem só nomes e somas de verificação."""
import re, subprocess, sys, unicodedata, os

dats, clones, saida = sys.argv[1:4]
CONSOLES = {'snes': ('Super_Nintendo_Entertainment_System.dat', 'Nintendo_-_Super_Nintendo_Entertainment_System'),
            'n64': ('Nintendo_64.dat', 'Nintendo_-_Nintendo_64')}
ORDEM = ['(Brazil', '(USA, Brazil', '(USA', '(World', '(Europe', '(Japan']


def base(n):
    """O nome sem o que está entre parênteses, sem artigo e sem pontuação: "Legend of Zelda, The - A Link" e "The Legend of Zelda: A Link" dão o mesmo"""
    n = re.sub(r'\([^)]*\)|\[[^\]]*\]', ' ', n)
    n = unicodedata.normalize('NFKD', n.replace('&', ' and ').replace('_', ' ')).encode('ascii', 'ignore').decode().lower()
    n = re.sub(r"['’.]", '', n)
    n = ' ' + re.sub(r'[^a-z0-9]+', ' ', n) + ' '
    return re.sub(r' (the|a|an|and) (?=)', ' ', n).strip().replace(' ', '')


def capas(repo):
    r = subprocess.run(['git', '-C', os.path.join(clones, repo), 'ls-tree', '-r', '-z', '--name-only', 'HEAD', 'Named_Boxarts'], capture_output=True, check=True)
    return sorted(x[len('Named_Boxarts/'):-4] for x in r.stdout.decode().split('\0') if x.endswith('.png'))


def peso(n):
    for i, o in enumerate(ORDEM):
        if o in n: return i
    return len(ORDEM)


def ruim(n): return bool(re.search(r'\((Beta|Proto|Sample|Demo|Pirate|Aftermarket|Unl|Rev|Virtual Console)', n))


os.makedirs(saida, exist_ok=True)
for c, (dat, repo) in CONSOLES.items():
    if not os.path.isdir(os.path.join(clones, repo)): continue
    tem = capas(repo)
    por_base = {}
    for n in sorted(tem, key=lambda n: (ruim(n), peso(n), len(n))): por_base.setdefault(base(n), n)
    tem = set(tem)
    linhas, com = {}, 0
    for g in re.findall(r'\ngame \((.*?)\n\)', open(os.path.join(dats, dat), encoding='utf8').read(), re.S):
        nome = re.search(r'\n\s*name "([^"]+)"', g).group(1)
        for rom, crc in re.findall(r'rom \( name "([^"]+)".*? crc ([0-9A-Fa-f]{8})', g):
            if rom.lower().endswith('.v64'): continue   # o app põe os bytes em ordem antes de somar
            s = re.search(r'serial "([^"]+)"', g)
            arq = re.sub(r'[&*/:`<>?\\|"]', '_', nome)
            capa = arq if arq in tem else por_base.get(base(nome), '')
            linhas[crc.upper()] = (nome, s.group(1) if s else '', '=' if capa == nome else capa)
    com = sum(1 for v in linhas.values() if v[2])
    with open(os.path.join(saida, f'jogos-{c}.tsv'), 'w', encoding='utf8') as f:
        for k in sorted(linhas): f.write('\t'.join((k,) + linhas[k]) + '\n')
    # para uma versão modificada, traduzida ou sem registro: a capa pelo nome do arquivo
    with open(os.path.join(saida, f'capas-{c}.txt'), 'w', encoding='utf8') as f: f.write('\n'.join(sorted(por_base.values())) + '\n')
    print(c, len(linhas), 'jogos,', com, 'com capa,', len(por_base), 'capas')
if os.path.isdir(os.path.join(clones, 'Nintendo_-_Wii_U')):
    w = capas('Nintendo_-_Wii_U')
    pb = {}
    for n in sorted(w, key=lambda n: (ruim(n), peso(n), len(n))): pb.setdefault(base(n), n)
    open(os.path.join(saida, 'capas-wiiu.txt'), 'w', encoding='utf8').write('\n'.join(sorted(pb.values())) + '\n')
    print('wiiu', len(pb))

for c, ds, repo, letras in [('psp', ['../redump/Sony - PlayStation Portable.dat', 'Sony - PlayStation Portable (PSN).dat'], 'Sony_-_PlayStation_Portable', '(?:U[LC]|NP)[A-Z]{2}'),
                            ('vita', ['Sony - PlayStation Vita.dat'], 'Sony_-_PlayStation_Vita', 'PCS[A-Z]')]:
    if not os.path.isdir(os.path.join(clones, repo)): continue
    tem = capas(repo)
    por_base = {}
    for n in sorted(tem, key=lambda n: (ruim(n), peso(n), len(n))): por_base.setdefault(base(n), n)
    tem = set(tem)
    achado = {}
    for d in ds:
        for g in re.findall(r'\ngame \((.*?)\n\)', open(os.path.join(dats, d), encoding='utf8').read(), re.S):
            nome = re.search(r'\n\s*name "([^"]+)"', g).group(1)
            for s in re.findall(r'serial "([^"]+)"', g):
                m = re.search('(' + letras + r')[- ]?(\d{5})', s)
                if not m: continue
                arq = re.sub(r'[&*/:`<>?\\|"]', '_', nome)
                capa = arq if arq in tem else por_base.get(base(nome), '')
                # o mesmo código tem a atualização, o tema e o conteúdo extra: vale o que tem capa, e depois o de nome mais curto
                k, v = m[1] + m[2], ((not capa, bool(re.search(r'\((Update|Addon|DLC|Theme|Avatar|Demo|Beta)', nome)), len(nome)), nome, '=' if capa == nome else capa)
                if k not in achado or v < achado[k]: achado[k] = v
    with open(os.path.join(saida, f'jogos-{c}.tsv'), 'w', encoding='utf8') as f:
        for k in sorted(achado): f.write('\t'.join((k,) + achado[k][1:]) + '\n')
    with open(os.path.join(saida, f'capas-{c}.txt'), 'w', encoding='utf8') as f: f.write('\n'.join(sorted(por_base.values())) + '\n')
    print(c, len(achado), 'códigos,', sum(1 for v in achado.values() if v[2]), 'com capa,', len(por_base), 'capas')
