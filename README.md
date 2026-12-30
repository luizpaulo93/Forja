# Forja

Um aplicativo Android que junta projetos livres num só: jogos de **PlayStation 2** (ARMSX2), **PSP** (PPSSPP), **PS Vita** (Vita3K+, experimental), **Nintendo Switch** (Peanuts Native), **Wii U** (Fractal, do Cemu), **Wii** e **GameCube** (Dolphin), **Nintendo 64** (Joey64) e **Super Nintendo** (bsnes), com uma biblioteca, uma tela inicial e uma pasta por jogo.

**Não vem nada do console aqui.** O repositório e o APK não têm BIOS, chaves, firmware nem jogos, e não baixam nenhum deles. Cada pessoa usa os que tirou do próprio aparelho.

## O que roda

| | PS2 | Switch |
|---|---|---|
| Base | ARMSX2 3.0.3 | Peanuts Native 0.2.3 |
| Jogos | o catálogo do PS2 que o ARMSX2 aceita | só os jogos com perfil no Peanuts (198 nesta versão): ele não é um emulador geral, e reescreve cada jogo a partir de um perfil |
| Formatos | ISO, BIN, CHD, CSO, ZSO, GZ, IMG, MDF, NRG, DUMP, ELF | NSP, NSZ, XCI, XCZ, NUP e pasta de dump |
| Precisa | BIOS do seu PS2 | `prod.keys` e firmware do seu Switch |

| | Wii U | Nintendo 64 | Super Nintendo |
|---|---|---|---|
| Base | Fractal 0.4-beta | Joey64 0.2.19 | bsnes e bsnes-hd |
| Formatos | pasta com code, content e meta, WUA, WUHB, RPX, WUX, WUD | Z64, N64, V64, soltos ou em ZIP, 7Z e GZ | SFC, SMC, FIG, SWC, soltos ou em ZIP, 7Z e GZ |
| Precisa | nada, menos nos discos WUX e WUD: a chave do seu disco, no `keys.txt` | nada | nada |

| | GameCube | Wii |
|---|---|---|
| Base | Dolphin 2612 | Dolphin 2612 |
| Formatos | ISO, GCM, RVZ, WIA, GCZ, CISO, TGC, DOL, ELF | ISO, WBFS, RVZ, WIA, GCZ, CISO, WAD, DOL, ELF |
| Precisa | nada | nada |

| | PSP | PS Vita (experimental) |
|---|---|---|
| Base | PPSSPP 2.0.2 | Vita3K+ 1.4 |
| Formatos | ISO, CSO, CHD, ZSO e PBP, soltos ou em ZIP e 7Z | VPK, ZIP ou pasta, já sem a proteção da loja. `.pkg` e cópias protegidas não abrem |
| Precisa | nada | o firmware do seu PS Vita (`.PUP`), menos nos programas caseiros |

Android 13 ou mais novo, arm64, e para o Switch um driver com Vulkan 1.3.

## Pastas

O app cria tudo em `Forja/`, na memória interna, e nunca apaga nada de lá. Desinstalar o app não apaga essa pasta.

## Compilar

```
python3 scripts/baixar_nucleos.py    # baixa os APKs oficiais, confere o SHA-256 e tira as bibliotecas nativas
./gradlew :app:assembleRelease
```

Precisa do JDK 17 ou mais novo e do Android SDK 37. O APK sai sem assinatura.

## Como o código está dividido

- `core/`: Java puro, com testes: pastas, leitura de discos de PS2, patches (IPS, BPS, PPF, xdelta), saves.
- `switch/`: código do Peanuts Native, com as mudanças do Forja.
- `ps2/`: código do ARMSX2 (parte Android), com as mudanças do Forja, sempre no processo `:ps2`.
- `retro/`: a tela do Super Nintendo, do Nintendo 64 e do PSP, em Java e C++, nos processos `:snes`, `:n64` e `:psp`.
- `vita/`: a tela de jogo do Vita3K+, com as mudanças do Forja, no processo `:vita`.
- `wiiu/`: as telas do Fractal, com as mudanças do Forja, no processo `:wiiu`.
- `dolphin/`: as telas do Dolphin, com as mudanças do Forja, no processo `:dolphin`.
- `nativo/`: os patches dos núcleos que o próprio repositório compila (`.github/workflows/nucleo-*.yml`).
- `app/`: a cola entre eles, o ícone e o nome.

## Licença e créditos

GPL-3.0-or-later (`LICENSE`). Os créditos e as licenças de cada parte estão em `NOTICE.md`.
Este projeto não tem ligação com a Sony, a Nintendo, o ARMSX2 nem o Peanuts Native. Problemas do Forja não devem ser levados a eles.
