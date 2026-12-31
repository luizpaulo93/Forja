#!/usr/bin/env python3
"""Baixa os APKs oficiais do Peanuts Native e do ARMSX2, confere o SHA-256 e tira deles as bibliotecas nativas e os arquivos de assets.

O código Java/Kotlin deste repositório é o das mesmas versões, então as duas metades combinam. O código C/C++ de cada biblioteca está em:
  https://github.com/igawa6/peanuts-native  (v0.2.3-1)      https://github.com/ARMSX2/ARMSX2  (3.0.3)

Uso: python3 scripts/baixar_nucleos.py [pasta com os APKs já baixados]
"""
import concurrent.futures, hashlib, os, re, shutil, sys, time, urllib.request, zipfile

RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FONTES = {
    'switch': ('https://github.com/igawa6/peanuts-native/releases/download/v0.2.3-1/PeanutsNative-0.2.3.apk',
               'c4155d4eff2910bfb1953eab5c0eb49ae7a78eca31fba0151b5e867199eb64bd'),
    'ps2': ('https://github.com/ARMSX2/ARMSX2/releases/download/3.0.3/ARMSX2-3.0.3-a13-armv8.2-sdk33.apk',
            'c9911d4293d55c167cd099035b9941ca8c3cc146be1e5feede69192db1fd2c89'),
}
# Os dois núcleos trazem a libadrenotools com os mesmos nomes de arquivo, compilada de versões diferentes. As do Peanuts mudam de nome (mesmo
# tamanho, para trocar dentro dos binários), e as do ARMSX2 ficam.
TROCAS = {b'libhook_impl.so': b'libnxhk_impl.so', b'libmain_hook.so': b'libnxmn_hook.so'}
ONDE_TROCAR = {'libnxadreno.so', 'libhook_impl.so', 'libmain_hook.so'}
# Do ARMSX2 ficam de fora: o SDK do Discord (proprietário) com o que o usa, a SPIRV-Tools (o Peanuts traz a dele, e nada no ARMSX2 a carrega) e as
# bibliotecas que o Gradle já traz das dependências.
FORA_PS2 = {'libdiscord_partner_sdk.so', 'libarmsx2_discord.so', 'libSPIRV-Tools-shared.so', 'libandroidx.graphics.path.so', 'libjingle_peerconnection_so.so'}


def sha(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def apk(lado, pasta):
    url, certo = FONTES[lado]
    p = os.path.join(pasta, os.path.basename(url))
    if not (os.path.isfile(p) and sha(p) == certo):
        print('baixando', url, flush=True)
        with urllib.request.urlopen(url) as r, open(p + '.parte', 'wb') as f:
            shutil.copyfileobj(r, f, 1 << 20)
        if sha(p + '.parte') != certo:
            sys.exit(f'{url}: o SHA-256 não confere')
        os.replace(p + '.parte', p)
    return p


def gravar(caminho, dados):
    os.makedirs(os.path.dirname(caminho), exist_ok=True)
    with open(caminho, 'wb') as f:
        f.write(dados)


KITS = 'https://github.com/igawa6/peanuts-native/releases/download/kits-0.2/'


def kits(pasta):
    """Os kits de montagem dos jogos de Switch vão dentro do app (assets/kits/app), para montar um jogo sem baixar nada. São os do manifesto
    da mesma versão, e cada um só entra com o tamanho e o SHA-256 que o manifesto diz. O app confere de novo antes de usar (Kits.here)."""
    base = os.path.join(RAIZ, 'switch', 'src', 'main', 'assets', 'kits')
    lista = []
    for l in open(os.path.join(base, 'manifest.tsv'), encoding='utf8'):
        c = l.rstrip('\n').split('\t')
        if re.fullmatch('[0-9A-F]{16}', c[0]):
            lista.append((c[2], int(c[3]), c[4]))
    cache = os.path.join(pasta, 'kits')
    os.makedirs(cache, exist_ok=True)

    def um(k):
        nome, tam, sha = k
        if not re.fullmatch(r'[0-9A-Za-z][0-9A-Za-z._-]*\.zip', nome):
            raise SystemExit('nome estranho no manifesto: ' + nome)
        f = os.path.join(cache, nome)
        for vez in range(4):
            if not os.path.exists(f):
                try:
                    with urllib.request.urlopen(KITS + nome, timeout=120) as r:
                        gravar(f, r.read(tam + 1))
                except OSError as e:
                    if vez == 3:
                        raise
                    print(nome, e, flush=True)
                    time.sleep(2 ** vez)
                    continue
            b = open(f, 'rb').read()
            if len(b) == tam and hashlib.sha256(b).hexdigest() == sha:
                gravar(os.path.join(base, 'app', nome), b)
                return tam
            os.remove(f)
        raise SystemExit(nome + ': o SHA-256 não é o do manifesto')

    with concurrent.futures.ThreadPoolExecutor(6) as ex:
        tams = list(ex.map(um, lista))
    print(f'kits: {len(tams)} arquivos, {sum(tams)} bytes, todos conferidos', flush=True)


DRIVER_SHA = 'dd0d3fe9dd7bc1c593ef494f0d42112b6b44713e0249e1918902aef00323a763'   # o SHA-256 do driver-xclipse.zip que o driver.yml compilou (radv-xclipse 1fb017b)


def driver(pasta):
    """O driver de vídeo para as GPUs Xclipse (driver.yml), que o apk.yml baixa do rascunho para nucleos/driver-xclipse.zip."""
    z = os.path.join(pasta, 'driver-xclipse.zip')
    if not DRIVER_SHA:
        print('driver Xclipse: ainda não há um escolhido, o app sai sem ele', flush=True)
        return
    if not os.path.isfile(z) or sha(z) != DRIVER_SHA:
        sys.exit('driver-xclipse.zip: falta, ou o SHA-256 não confere')
    gravar(os.path.join(RAIZ, 'switch', 'src', 'main', 'assets', 'forja', 'driver-xclipse.zip'), open(z, 'rb').read())
    print('driver Xclipse: conferido e posto no app', flush=True)


# Os núcleos do Super Nintendo saem de nucleo-snes.yml, que os compila do código dos autores com os patches de nativo/; o apk.yml os baixa do rascunho
SNES = {'libbsnes.so': 'fee0b3c5eb011ef83d82e0a2eb8e0f0d30f8da88021de588a24a1efc7368111c',      # bsnes 11fa5e7
        'libbsneshd.so': 'c870233ef920863242653f36a1153a24562d41b93f201d28d4e733b176027f3e'}    # bsnes-hd fc26b25
# O do PSP sai de nucleo-psp.yml: o PPSSPP 2.0.2 com o nativo/ppsspp, e os arquivos que ele lê. Os SHA-256 são os de psp.sha256
PSP = {'libppsspp.so': 'edea9dac29bd81fc1ca1094f2b62d666e24d994efb0303843bfc795ede7eadc8', 'psp-dados.zip': 'dd466d9eca68d7cb878dd4b26f34c0ecfe881b62e0648fae164480568a4f42b7'}
# O do Nintendo 64 é o do Joey64 (joey64-core e64f91e4), como veio no APK dele
N64 = ('https://github.com/JoeysRetroHandhelds/Joey64/releases/download/v0.2.19/Joey64-0.2.19.apk',
       'e3da38882a3dc1d790b865879f7d181ef55133e922c9f240ffe916e9d766c5d5', 'lib/arm64-v8a/libjoey64_libretro_android.so', 'libjoey64.so')


def retro(pasta):
    libs = os.path.join(RAIZ, 'retro', 'src', 'main', 'jniLibs', 'arm64-v8a')
    shutil.rmtree(os.path.dirname(libs), ignore_errors=True)
    for nome, certo in {**SNES, **PSP}.items():
        p = os.path.join(pasta, nome)
        if not os.path.isfile(p) or sha(p) != certo:
            sys.exit(nome + ': falta, ou o SHA-256 não confere')
        gravar(os.path.join(libs, nome) if nome.endswith('.so') else os.path.join(RAIZ, 'retro', 'src', 'main', 'assets', nome), open(p, 'rb').read())
    FONTES['n64'] = N64[:2]
    with zipfile.ZipFile(apk('n64', pasta)) as z:
        gravar(os.path.join(libs, N64[3]), z.read(N64[2]))
    print('Super Nintendo, Nintendo 64 e PSP: conferidos e postos no app', flush=True)


# O do Wii U sai de nucleo-wiiu.yml: o Fractal 921aafb com os patches de nativo/fractal, e os arquivos que ele lê (perfis, fontes e pacotes gráficos).
# Os dois SHA-256 são os de wiiu.sha256, que aquele fluxo escreve no fim
WIIU = {'wiiu-libs-2.zip': '00eae25f942ffc22c254144b8fd3694e2680a2006324c5b86682db28079f4bf9',
        'wiiu-dados.zip': 'c35f26a44cb1f15e9652df21963cee3d9f9ff445ae69a0cb9e2fafdc3b900b76'}
# A libadrenotools dele também tem os nomes da do ARMSX2
TROCAS_WIIU = {b'libhook_impl.so': b'libwuhk_impl.so', b'libmain_hook.so': b'libwumn_hook.so', b'libfile_redirect_hook.so': b'libwufr_redirect_hook.so',
               b'libgsl_alloc_hook.so': b'libwug_alloc_hook.so'}


# Os dois modelos leves do BlazePose (Google, Apache-2.0), que acham a mão na imagem da câmera: vêm juntos no pacote do MediaPipe
POSE = ('https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task',
        {'pose_detector.tflite': ('procura.tflite', '46837eb883e6ec75b52c5f5ff6a9b78bd35e66c13f95e8c3566c582d146cb1d9'),
         'pose_landmarks_detector.tflite': ('pontos.tflite', 'ad6cfd3c903eb31a4ee788b809e45ecf9fa69923b69b9f3f2d9ae616ff433e58')})


def movimento(pasta):
    p = os.path.join(pasta, 'pose_landmarker_lite.task')
    if not os.path.isfile(p):
        print('baixando', POSE[0], flush=True)
        with urllib.request.urlopen(POSE[0]) as r, open(p + '.parte', 'wb') as f:
            shutil.copyfileobj(r, f, 1 << 20)
        os.replace(p + '.parte', p)
    with zipfile.ZipFile(p) as z:
        for de, (nome, certo) in POSE[1].items():
            dados = z.read(de)
            if hashlib.sha256(dados).hexdigest() != certo:
                os.remove(p)
                sys.exit(de + ': o SHA-256 não confere')
            gravar(os.path.join(RAIZ, 'wiiu', 'src', 'main', 'assets', 'movimento', nome), dados)
    print('Câmera: modelos conferidos e postos no app', flush=True)


def wiiu(pasta):
    base = os.path.join(RAIZ, 'wiiu', 'src', 'main')
    libs = os.path.join(base, 'jniLibs', 'arm64-v8a')
    for d in ('jniLibs', 'assets'):
        shutil.rmtree(os.path.join(base, d), ignore_errors=True)
    shutil.copytree(os.path.join(RAIZ, 'textos', 'wiiu'), os.path.join(base, 'assets'))
    if not all(WIIU.values()):
        print('Wii U: ainda não há um motor escolhido, o app sai sem ele', flush=True)
        return
    for nome, certo in WIIU.items():
        p = os.path.join(pasta, nome)
        if not os.path.isfile(p) or sha(p) != certo:
            sys.exit(nome + ': falta, ou o SHA-256 não confere')
    with zipfile.ZipFile(os.path.join(pasta, 'wiiu-libs-2.zip')) as z:
        for nome in z.namelist():
            if nome in ('libandroidx.graphics.path.so', 'libdatastore_shared_counter.so'):   # o Gradle já traz
                continue
            dados = z.read(nome)
            for a, b in TROCAS_WIIU.items():
                assert len(a) == len(b)
                dados = dados.replace(a, b)
            gravar(os.path.join(libs, TROCAS_WIIU.get(nome.encode(), nome.encode()).decode()), dados)
    for lado in ('switch', 'ps2'):   # a biblioteca do C++ é uma só no app, e a dele é a mais nova
        velha = os.path.join(RAIZ, lado, 'src', 'main', 'jniLibs', 'arm64-v8a', 'libc++_shared.so')
        if os.path.exists(velha):
            os.remove(velha)
    gravar(os.path.join(base, 'assets', 'wiiu', 'dados.zip'), open(os.path.join(pasta, 'wiiu-dados.zip'), 'rb').read())
    gravar(os.path.join(base, 'assets', 'wiiu', 'versao.txt'), WIIU['wiiu-dados.zip'][:16].encode())
    print('Wii U: conferido e posto no app', flush=True)


# O do Wii e do GameCube sai de nucleo-dolphin.yml: o Dolphin 2612 com o nativo/dolphin do Forja. Os dois SHA-256 são os de dolphin.sha256
DOLPHIN = {'dolphin-libs.zip': 'f629af1d4c0cb9bcad085ff93bec4fdf1d2838a6c4fb8a86c3d0886373040414', 'dolphin-dados.zip': 'bd11433c3baec1e9e6adc7b2a3f042675018ab9177a2485a7fc8787995a0f2e0'}
TROCAS_DOLPHIN = {b'libhook_impl.so': b'libdphk_impl.so', b'libmain_hook.so': b'libdpmn_hook.so', b'libfile_redirect_hook.so': b'libdpfr_redirect_hook.so',
                  b'libgsl_alloc_hook.so': b'libdpg_alloc_hook.so'}


def dolphin(pasta):
    base = os.path.join(RAIZ, 'dolphin', 'src', 'main')
    libs = os.path.join(base, 'jniLibs', 'arm64-v8a')
    for d in ('jniLibs', 'assets'):
        shutil.rmtree(os.path.join(base, d), ignore_errors=True)
    if not all(DOLPHIN.values()):
        print('Wii e GameCube: ainda não há um motor escolhido, o app sai sem ele', flush=True)
        return
    for nome, certo in DOLPHIN.items():
        p = os.path.join(pasta, nome)
        if not os.path.isfile(p) or sha(p) != certo:
            sys.exit(nome + ': falta, ou o SHA-256 não confere')
    with zipfile.ZipFile(os.path.join(pasta, 'dolphin-libs.zip')) as z:
        for nome in z.namelist():
            if nome in ('libc++_shared.so', 'libandroidx.graphics.path.so', 'libdatastore_shared_counter.so'):   # já vêm de outro lado
                continue
            dados = z.read(nome)
            for a, b in TROCAS_DOLPHIN.items():
                assert len(a) == len(b)
                dados = dados.replace(a, b)
            nome = {'libmain.so': 'libdolphin.so'}.get(nome, TROCAS_DOLPHIN.get(nome.encode(), nome.encode()).decode())
            gravar(os.path.join(libs, nome), dados)
    dados = os.path.join(pasta, 'dolphin-dados.zip')
    gravar(os.path.join(base, 'assets', 'dolphin', 'dados.zip'), open(dados, 'rb').read())
    gravar(os.path.join(base, 'assets', 'dolphin', 'versao.txt'), DOLPHIN['dolphin-dados.zip'][:16].encode())
    with zipfile.ZipFile(dados) as z:   # os nomes dos jogos, para a biblioteca
        for l in ('en', 'pt'):
            gravar(os.path.join(base, 'assets', 'forja', f'wiitdb-{l}.txt'), z.read(f'Sys/wiitdb-{l}.txt'))
    print('Wii e GameCube: conferidos e postos no app', flush=True)


# O do PS Vita sai de nucleo-vita.yml: o Vita3K+ 1.4 com o nativo/vita3k do Forja. O driver aberto das placas Adreno, de driver-adreno.yml (Mesa 26.3.3)
VITA = {'vita-libs.zip': '830be42dea68872c07672e48b59640bd612e224e6550d254f8e50fe0720c6b43', 'vita-dados.zip': 'd0b12a62f64542066cc8b66c92a85282c1ee9467f7881e7495c86eca4a81e418'}
ADRENO = 'f8f06dd1fbe6b549c03299b024448e06bd0035e8d86da365ffd21302dddc2b62'
TROCAS_VITA = {b'libhook_impl.so': b'libvthk_impl.so', b'libmain_hook.so': b'libvtmn_hook.so', b'libfile_redirect_hook.so': b'libvtfr_redirect_hook.so',
               b'libgsl_alloc_hook.so': b'libvtg_alloc_hook.so'}


def vita(pasta):
    base = os.path.join(RAIZ, 'vita', 'src', 'main')
    for d in ('jniLibs', 'assets'):
        shutil.rmtree(os.path.join(base, d), ignore_errors=True)
    if not all(VITA.values()):
        print('PS Vita: ainda não há um motor escolhido, o app sai sem ele', flush=True)
        return
    for nome, certo in {**VITA, 'driver-adreno.zip': ADRENO}.items():
        p = os.path.join(pasta, nome)
        if not os.path.isfile(p) or sha(p) != certo:
            sys.exit(nome + ': falta, ou o SHA-256 não confere')
    with zipfile.ZipFile(os.path.join(pasta, 'vita-libs.zip')) as z:
        for nome in z.namelist():
            if nome in ('libc++_shared.so', 'libandroidx.graphics.path.so', 'libdatastore_shared_counter.so'):   # já vêm de outro lado
                continue
            dados = z.read(nome)
            for a, b in TROCAS_VITA.items():
                assert len(a) == len(b)
                dados = dados.replace(a, b)
            gravar(os.path.join(base, 'jniLibs', 'arm64-v8a', TROCAS_VITA.get(nome.encode(), nome.encode()).decode()), dados)
    with zipfile.ZipFile(os.path.join(pasta, 'vita-dados.zip')) as z:   # o motor lê estas duas pastas direto de dentro do app
        for i in z.infolist():
            if not i.is_dir() and '..' not in i.filename and i.filename.startswith(('data/image/', 'shaders-builtin/')):
                gravar(os.path.join(base, 'assets', *i.filename.split('/')), z.read(i))
    gravar(os.path.join(base, 'assets', 'forja', 'driver-adreno.zip'), open(os.path.join(pasta, 'driver-adreno.zip'), 'rb').read())
    print('PS Vita e driver Adreno: conferidos e postos no app', flush=True)


def tirar(lado, pasta):
    base = os.path.join(RAIZ, lado, 'src', 'main')
    for d in ('jniLibs', 'assets'):
        shutil.rmtree(os.path.join(base, d), ignore_errors=True)
    n = 0
    with zipfile.ZipFile(apk(lado, pasta)) as z:
        for i in z.infolist():
            nome = os.path.basename(i.filename)
            if i.is_dir() or '..' in i.filename:
                continue
            if i.filename.startswith('lib/arm64-v8a/'):
                if lado == 'ps2' and nome in FORA_PS2:
                    continue
                dados = z.read(i)
                if lado == 'switch' and nome in ONDE_TROCAR:
                    for a, b in TROCAS.items():
                        assert len(a) == len(b)
                        dados = dados.replace(a, b)
                    nome = TROCAS.get(nome.encode(), nome.encode()).decode()
                gravar(os.path.join(base, 'jniLibs', 'arm64-v8a', nome), dados)
                n += 1
            elif i.filename.startswith('assets/') and not i.filename.startswith('assets/dexopt/'):
                gravar(os.path.join(base, *i.filename.split('/')), z.read(i))
                n += 1
    print(f'{lado}: {n} arquivos', flush=True)


if __name__ == '__main__':
    pasta = sys.argv[1] if len(sys.argv) > 1 else os.path.join(RAIZ, 'nucleos')
    os.makedirs(pasta, exist_ok=True)
    lados = list(FONTES)
    for lado in lados:
        tirar(lado, pasta)
    retro(pasta)
    wiiu(pasta)
    dolphin(pasta)
    vita(pasta)
    movimento(pasta)
    kits(pasta)
    driver(pasta)
    # Os textos do Forja, por cima dos que vieram nos núcleos: a ajuda dos cartões e o português da parte de PS2
    for lado in lados:
        shutil.copytree(os.path.join(RAIZ, 'textos', lado), os.path.join(RAIZ, lado, 'src', 'main', 'assets'), dirs_exist_ok=True)
