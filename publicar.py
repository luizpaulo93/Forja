#!/usr/bin/env python3
"""Publica em Releases cada versão de versoes.tsv que ainda não está lá: refaz o APK assinado, confere e envia, com o código do commit."""
import hashlib, os, pathlib, shutil, subprocess, sys

D = pathlib.Path('trabalho'); D.mkdir(exist_ok=True)
CERT = '246ca951740c872fd98b5fbd924d55f3b8e16f657625e0c04dbf0645fb5bb210'
def roda(*a, **k):
    r = subprocess.run(a, text=True, capture_output=True, **k)
    if r.returncode: sys.exit(f'{a[:3]}: {r.stderr[-2000:]}')
    return r.stdout
def sha(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        while b := f.read(1 << 20): h.update(b)
    return h.hexdigest()

CONTROLE = 'forja-controle-sem-assinatura.apk'
def controle(v, origem, sha_sem, sha_com):
    """O APK pequeno, do celular que vira controle. Entra por último, quando o do Forja já está lá"""
    nome = f'Forja-Controle-{v}.apk'
    if nome in roda('gh', 'release', 'view', 'v' + v, '--json', 'assets', '-q', '.assets[].name').split(): return
    t = D / 'baixa-controle'; shutil.rmtree(t, ignore_errors=True)
    roda('gh', 'run', 'download', origem.split(':')[1], '-n', 'forja', '-D', str(t))
    assert sha(t / CONTROLE) == sha_sem, 'o APK do controle sem assinatura não confere'
    roda('xdelta3', '-d', '-f', '-s', str(t / CONTROLE), f'assinado/{nome}.xdelta', str(D / nome))
    assert sha(D / nome) == sha_com, 'o APK do controle assinado não confere'
    assert CERT in roda(str(bt / 'apksigner'), 'verify', '--print-certs', str(D / nome)), 'assinatura de outra chave'
    roda('gh', 'release', 'upload', 'v' + v, str(D / nome))
    print(v, 'com o controle', sha_com)

linhas = [l.split('\t') for l in open('versoes.tsv').read().splitlines() if l and l[0] != '#']
nova = linhas[-1][0]
bt = sorted(pathlib.Path(os.environ['ANDROID_HOME'], 'build-tools').iterdir())[-1]
for v, commit, origem, sha_sem, sha_com, *doControle in linhas:   # desde o 0.1.23, mais dois: os SHA do controle, sem assinatura e assinado
    if subprocess.run(['gh', 'release', 'view', 'v' + v], capture_output=True).returncode == 0:
        print(v, 'já está publicada')
        if doControle: controle(v, origem, *doControle)
        continue
    tipo, qual = origem.split(':')
    base = D / (sha_sem + '.apk')
    if not base.exists():
        t = D / 'baixa'; shutil.rmtree(t, ignore_errors=True)
        if tipo == 'execucao': roda('gh', 'run', 'download', qual, '-n', 'forja', '-D', str(t)); qual = 'forja-sem-assinatura.apk'
        else: roda('gh', 'release', 'download', 'compilacao', '-p', qual, '-D', str(t))
        shutil.move(t / qual, base)
    assert sha(base) == sha_sem, 'o APK sem assinatura não confere'
    apk = D / f'Forja-{v}.apk'
    roda('xdelta3', '-d', '-f', '-B', '400000000', '-s', str(base), f'assinado/Forja-{v}.apk.xdelta', str(apk))
    assert sha(apk) == sha_com, 'o APK assinado não confere'
    assert CERT in roda(str(bt / 'apksigner'), 'verify', '--print-certs', str(apk)), 'assinatura de outra chave'
    cod = D / f'Forja-{v}-codigo.zip'
    roda('git', '-C', 'codigo', 'archive', '--format=zip', f'--prefix=Forja-{v}/', '-o', str(cod.resolve()), commit)
    inteiro = roda('git', '-C', 'codigo', 'rev-parse', commit).strip()
    notas = D / f'{v}.md'
    notas.write_text((open(f'notas/{v}.md').read() + open('notas/rodape.md').read()).replace('@V@', v).replace('@COMMIT@', inteiro).replace('@SHA@', sha_com).replace('@SHAC@', (doControle or ['', ''])[1]))
    cria = ['gh', 'release', 'create', 'v' + v, '--title', f'Forja {v}', '--notes-file', str(notas), f'--latest={"true" if v == nova else "false"}', str(apk), str(cod)]
    r = subprocess.run(cria + ['--target', inteiro], text=True, capture_output=True)
    if r.returncode:   # o GitHub não deixa este robô criar uma etiqueta num commit antigo: ela fica neste ramo, e o código vai no .zip, com o commit nas notas
        print(v, 'etiqueta no commit recusada:', r.stderr[-600:], flush=True)
        roda(*cria, '--target', os.environ['GITHUB_SHA'])
    print(v, 'publicada', sha_com)
    if doControle: controle(v, origem, *doControle)
