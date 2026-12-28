#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Copia para o release "kits" deste repositório os kits de montagem novos, depois de conferir assinatura e SHA-256.

Origem: peanuts-kits, de davdxpx e contribuidores (GPL-3.0-only), https://github.com/davdxpx/peanuts-kits
O feed é copiado sem mudar nada, porque a assinatura dele é conferida de novo dentro do app. Cada kit entra com o próprio SHA-256 como nome
(<sha256>.pnk): o app calcula o endereço a partir do feed assinado, então um arquivo trocado aqui não passa.
Um kit só é copiado quando o repositório de origem declara uma licença que permite redistribuir.

uso: espelha_kits.py [--so-conferir]      (precisa de gh autenticado e do pacote cryptography)
"""
import base64, datetime, hashlib, io, json, pathlib, re, subprocess, sys, tempfile, time, urllib.error, urllib.request, zipfile

from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey

ORIGEM = 'https://github.com/davdxpx/peanuts-kits/releases/latest/download/'
LICENCA = 'https://raw.githubusercontent.com/davdxpx/peanuts-kits/main/LICENSE'
TAG = 'kits'
AQUI = pathlib.Path(__file__).resolve().parent.parent
RAIZ = AQUI / 'switch/src/main/assets/pnk-trust/root_keys.toml'
MAX_KIT, MAX_ARQUIVOS = 64 << 20, 950   # o GitHub aceita até 1000 arquivos por release


def baixa(url, limite=8 << 20):
    assert url.startswith('https://'), url
    for vez in range(4):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'Forja-kits'}), timeout=60) as r:
                b = r.read(limite + 1)
            if len(b) > limite: raise ValueError('grande demais: ' + url)
            return b
        except urllib.error.HTTPError as e:
            if e.code == 404: return None
            if vez == 3: raise
        except OSError:
            if vez == 3: raise
        time.sleep(3 * (vez + 1))


def chave(b64): return Ed25519PublicKey.from_public_bytes(base64.b64decode(b64))


def confere_feed(feed, sig, delega):
    """A raiz (dentro do app) assina a lista de chaves; uma chave válida dessa lista assina o feed. Qualquer falha levanta exceção"""
    raizes = dict(re.findall(r'^([0-9a-f]{16})\s*=\s*"([^"]+)"', RAIZ.read_text(), re.M))
    i = delega.index(b'# mncf-signature:')
    _, _, tipo, quem, ass = delega[i:].split()[:5]
    assert tipo == b'ed25519' and quem.decode() in raizes, 'lista de chaves sem assinatura da raiz'
    chave(raizes[quem.decode()]).verify(base64.b64decode(ass), hashlib.sha256(delega[:i]).digest())
    hoje, boa = datetime.date.today().isoformat(), None
    for bloco in delega[:i].decode().split('[[delegations]]')[1:]:
        v = dict(re.findall(r'^(\w+)\s*=\s*"([^"]*)"', bloco, re.M))
        if v.get('role') != 'trusted_ci' or not v['valid_from'] <= hoje <= v['expires_at']: continue
        try: chave(v['pubkey']).verify(bytes.fromhex(sig.decode().strip()), feed); boa = v['key_id']
        except Exception: continue
    assert boa, 'o feed não está assinado por uma chave válida'
    return boa


def dentro(b):
    """Só tabelas, perfis, licenças e assinaturas, sob a GPL-3.0; None quando está tudo certo, senão o que apareceu"""
    z = zipfile.ZipFile(io.BytesIO(b))
    for i in z.infolist():
        n = i.filename
        if i.is_dir() or re.search(r'\.(tsv|toml|txt|md|sig|cert)$', n) or re.search(r'(^|/)(NOTICE|LICENSE)[\w.-]*$', n): continue
        if n == 'seeds/vk_prewarm.bin' and z.open(i).read(6) == b'NXVKPW': continue   # a lista de estados de desenho a preparar
        return n
    return None if re.search(r'^license = "GPL-3\.0', z.read('kit.toml').decode(), re.M) else 'licença diferente'


def gh(*a): return subprocess.run(['gh', *a], check=True, capture_output=True, text=True).stdout


def main():
    so_conferir = '--so-conferir' in sys.argv
    lic = baixa(LICENCA) or b''
    assert b'GNU GENERAL PUBLIC LICENSE' in lic[:400], 'a origem não declara uma licença que permita copiar'
    feed, sig, delega, revoga = (baixa(ORIGEM + n) for n in ('feed.json', 'feed.json.sig', 'delegations.toml', 'revocations.toml'))
    assert feed and sig and delega, 'feed incompleto na origem'
    print('feed assinado por', confere_feed(feed, sig, delega))
    kits = json.loads(feed)['kits']
    print(len(kits), 'kits no feed,', sum(k['size'] for k in kits) >> 20, 'MB')
    if so_conferir: return
    d = pathlib.Path(tempfile.mkdtemp())
    tem = {}
    try: tem = {a['name']: a['size'] for a in json.loads(gh('release', 'view', TAG, '--json', 'assets'))['assets']}
    except subprocess.CalledProcessError:
        gh('release', 'create', TAG, '--title', 'Kits de montagem', '--prerelease', '--notes',
           'Kits que o Forja baixa sozinho. Cópias sem mudanças dos kits de https://github.com/davdxpx/peanuts-kits (GPL-3.0-only), '
           'feitos por davdxpx e contribuidores, com o feed e a assinatura originais. O arquivo LICENSE traz a licença, e cada kit diz a dele em kit.toml. '
           'Uma parte tem outra licença: o speedfix60 do kit de Animal Crossing: New Horizons, de tmouh, é CC BY-NC 4.0 (sem uso comercial). '
           'São tabelas, perfis e correções para montar o jogo que a pessoa já tem: nenhum jogo, chave ou firmware.')
    novos = [k for k in kits if tem.get(k['sha256'] + '.pnk') != k['size']]
    print(len(novos), 'a copiar')
    lote = []
    for n, k in enumerate(novos, 1):
        assert re.fullmatch(r'[0-9a-f]{64}', k['sha256']) and k['size'] <= MAX_KIT
        b = baixa(k['download_url'], MAX_KIT)
        assert b and len(b) == k['size'] and hashlib.sha256(b).hexdigest() == k['sha256'], 'kit não confere: ' + k['title_id']
        estranho = dentro(b)
        if estranho: print('fora da cópia:', k['title_id'], estranho)
        else:
            f = d / (k['sha256'] + '.pnk')
            f.write_bytes(b)
            lote.append(str(f))
        if lote and (len(lote) == 20 or n == len(novos)):
            gh('release', 'upload', TAG, '--clobber', *lote)
            for x in lote: pathlib.Path(x).unlink()
            lote = []
            print(n, 'copiados', flush=True)
    # O feed por último: quem baixar no meio do caminho ainda vê o anterior inteiro
    for n, b in (('delegations.toml', delega), ('revocations.toml', revoga), ('feed.json', feed), ('feed.json.sig', sig), ('LICENSE', lic)):
        if b: (d / n).write_bytes(b); gh('release', 'upload', TAG, '--clobber', str(d / n))
    vale = {k['sha256'] + '.pnk' for k in kits}
    velhos = [n for n in tem if n.endswith('.pnk') and n not in vale]
    for n in velhos[:max(0, len(vale) + len(velhos) - MAX_ARQUIVOS)]: gh('release', 'delete-asset', TAG, n, '-y')


main()
