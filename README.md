# Forja

Um aplicativo Android que junta projetos livres num só: jogos de **PlayStation 2** (ARMSX2), **Nintendo Switch** (Peanuts Native), **Wii U** (Fractal, do Cemu), **Wii** e **GameCube** (Dolphin), **Nintendo 64** (Joey64) e **Super Nintendo** (bsnes), com uma biblioteca, uma tela inicial e uma pasta por jogo.

**Não vem nada do console aqui.** O repositório e o APK não têm BIOS, chaves, firmware nem jogos, e não baixam nenhum deles. Cada pessoa usa os que tirou do próprio aparelho.

## Baixar

- [Forja 0.1.27.1](https://github.com/luizpaulo93/Forja/releases/download/v0.1.27.1/Forja-0.1.27.1.apk): o app, para o tablet ou o celular em que você joga. Android 13 ou mais novo.
- [Forja Controle 0.1.27.1](https://github.com/luizpaulo93/Forja/releases/download/v0.1.27.1/Forja-Controle-0.1.27.1.apk): o celular vira o controle, **para jogos que usam giroscópio**, como os de movimento de Wii e de Switch. É opcional, pequeno, e vai só no celular que será o controle. Até quatro jogam ao mesmo tempo, no mesmo Wi-Fi. Android 8 ou mais novo.
- **iPhone, ou Android sem instalar nada**: o controle também abre no navegador. Em Ajustes, Controles, ligue a chave do Switch, do Wii ou do Wii U, abra o jogo e aponte a câmera do celular para o código QR da tela.

Todas as versões, com o código de cada uma, estão em [Releases](https://github.com/luizpaulo93/Forja/releases).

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

Android 13 ou mais novo, arm64, e para o Switch um driver com Vulkan 1.3.

## Pastas

O app cria tudo em `Forja/`, na memória interna, e nunca apaga nada de lá. Desinstalar o app não apaga essa pasta.

- `Sistema/`: a BIOS do PS2, as chaves e o firmware do Switch.
- `Jogos/`: todo o resto, de todos os consoles junto: jogos, atualizações, DLC, patches, traduções, dublagens, mods e texturas. O app olha dentro de cada arquivo e descobre o jogo, ou pergunta.
- `Saves/`: uma pasta para cada jogo, com a data e a hora em cada save. Copiá-la para outro aparelho leva os saves.

O que é do próprio app fica em `Sistema/Dados do app`, com uma pasta para cada console. Até a 0.1.9 elas ficavam direto em `Forja`: o app as leva sozinho, sem copiar nem apagar nada, e os jogos que estavam nelas continuam funcionando.

Em Ajustes, Aparelho ou cartão SD, tudo passa para o cartão com um toque, ou só os jogos de um console. O app lê as duas pastas ao mesmo tempo, mostra uma vez só o que está nas duas, e só apaga uma cópia depois de conferir e de um toque.

## Controles

Quem é cada jogador é decidido num lugar só, `core/controle`, e vale para todos os consoles: a ordem que a pessoa escolheu, a da última partida ou a de ligar. Um controle que cai volta para o seu lugar.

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
- `retro/`: a tela do Super Nintendo e do Nintendo 64, em Java e C++, nos processos `:snes` e `:n64`.
- `wiiu/`: as telas do Fractal, com as mudanças do Forja, no processo `:wiiu`.
- `dolphin/`: as telas do Dolphin, com as mudanças do Forja, no processo `:dolphin`.
- `nativo/`: os patches dos núcleos que o próprio repositório compila (`.github/workflows/nucleo-*.yml`).
- `app/`: a cola entre eles, o ícone e o nome.

## Licença e créditos

GPL-3.0-or-later (`LICENSE`). Os créditos e as licenças de cada parte estão em `NOTICE.md`.
Este projeto não tem ligação com a Sony, a Nintendo, o ARMSX2 nem o Peanuts Native. Problemas do Forja não devem ser levados a eles.
