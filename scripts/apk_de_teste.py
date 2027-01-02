#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""O tradutor de ARM do celular virtual não tem as instruções ARMv8.1 do núcleo de PS2 que vai no app. Só para o teste das telas, troca as bibliotecas
do ARMSX2 pelas da versão dele para ARMv8.0 (mesmo código, mesma versão). Uso: apk_de_teste.py entrada.apk saida.apk"""
import hashlib, os, sys, urllib.request, zipfile

URL = 'https://github.com/ARMSX2/ARMSX2/releases/download/3.1/ARMSX2-3.1-legacy-armv8.0-sdk26.apk'
CERTO = '61276323ec30743905f2d391c415c4a2334091f1186429738c5485c9cc1d848f'
d = open('legado.apk', 'rb').read() if os.path.exists('legado.apk') else urllib.request.urlopen(URL).read()
if hashlib.sha256(d).hexdigest() != CERTO:
    sys.exit('o SHA-256 não confere')
open('legado.apk', 'wb').write(d)
LIBS = {f'lib/arm64-v8a/{n}.so' for n in ('libemucore', 'libps2media', 'libps2video', 'libsavers', 'liblibrashader_capi', 'libflurry')}
with zipfile.ZipFile('legado.apk') as v, zipfile.ZipFile(sys.argv[1]) as e, zipfile.ZipFile(sys.argv[2], 'w') as s:
    for i in e.infolist():
        s.writestr(i, v.read(i.filename) if i.filename in LIBS else e.read(i.filename), i.compress_type)
        LIBS.discard(i.filename)
    s.writestr('assets/forja-teste.txt', 'http://127.0.0.1:8123')   # onde o teste dos saves põe um Drive de mentira; só o APK do teste tem este arquivo
if LIBS:
    sys.exit(f'não achei {LIBS}')
