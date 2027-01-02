# Créditos e licenças

O Forja é GPL-3.0-or-later, porque é feito de dois projetos com essa licença.

| Parte | De onde vem | Licença |
|---|---|---|
| `ps2/` e o núcleo `libemucore.so` | [ARMSX2](https://github.com/ARMSX2/ARMSX2) 3.0.3 (commit 3df0d59f0d7d), que parte do [PCSX2](https://github.com/PCSX2/pcsx2) | GPL-3.0-or-later |
| `switch/` e as bibliotecas `libnx*.so` | [Peanuts Native](https://github.com/igawa6/peanuts-native) 0.2.3-1, um fork do Banana Native de moceure, que parte do nxnative de seedds | GPL-3.0-or-later (`switch/NOTICE`, `switch/NOTICE-app.md`) |
| `switch/.../io/github` | Mistel | MIT |
| `assets/kits/app`: os 198 kits de montagem dos jogos de Switch | O lançamento [kits-0.2](https://github.com/igawa6/peanuts-native/releases/tag/kits-0.2) do Peanuts Native, sem mudanças, conferidos pelo SHA-256 do manifesto da versão 0.2.3 | GPL-3.0-or-later, menos as partes abaixo |
| `assets/forja/driver-xclipse.zip`: o driver de vídeo dos jogos de Switch em GPUs Xclipse | [radv-xclipse](https://github.com/JimVulkan/radv-xclipse) 1.9.5 (commit 1fb017bd6fd0), de JimVulkan, uma versão do RADV do [Mesa](https://mesa3d.org), compilado sem mudanças por `.github/workflows/driver.yml` | MIT, com as partes listadas no `NOTICE.txt` do zip |
| Dentro do kit de Animal Crossing: New Horizons, `speedfix60/` | [ACNH 60 FPS + SpeedFix](https://github.com/tmouh/acnh-60fps) 1.4.5, de tmouh, convertido pelo Peanuts Native | [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/): esta parte não pode ter uso comercial (o `NOTICE.md` dela está no kit) |
| Dentro do kit de Super Mario Bros. Wonder, a parte de 60 fps | MacNativeGames | MIT (`FPS-LICENSE.txt` no kit) |
| Dentro do kit de Luigi's Mansion 3, a parte de resolução dinâmica | theboy181, do arquivo de mods do yuzu | Domínio público (`DYNRES-LICENSE.txt` no kit) |
| Kits novos baixados pelo app, do lançamento `kits` deste repositório | [peanuts-kits](https://github.com/davdxpx/peanuts-kits), de davdxpx e contribuidores, copiados sem mudanças por `scripts/espelha_kits.py` depois de conferir a assinatura e o SHA-256 | GPL-3.0-only |
| `libbsnes.so`: o Super Nintendo | [bsnes](https://github.com/bsnes-emu/bsnes) (commit 11fa5e7), de Near e da equipe do bsnes, compilado por `.github/workflows/nucleo-snes.yml` com os patches de `nativo/bsnes` | GPL-3.0-only, com partes em ISC (`libco`, `nall`, `ruby`) e o SameBoy em MIT |
| `libbsneshd.so`: o Super Nintendo em tela larga | [bsnes-hd](https://github.com/DerKoun/bsnes-hd) (commit fc26b25), de DerKoun, sobre o bsnes, com o patch de `nativo/bsneshd` | GPL-3.0-only |
| `libjoey64.so`: o Nintendo 64 | O núcleo do [Joey64](https://github.com/JoeysRetroHandhelds/Joey64) 0.2.19, [joey64-core](https://github.com/JoeysRetroHandhelds/joey64-core) (commit e64f91e4), feito sobre o [mupen64plus-libretro-nx](https://github.com/libretro/mupen64plus-libretro-nx), com o GLideN64 e o paraLLEl-RDP, como veio no APK oficial | GPL-3.0-or-later, com partes em GPL-2.0-or-later e MIT |
| `wiiu/` (menos `src/main/kotlin`), `textos/wiiu` e `libCemuAndroid.so`: o Wii U | [Fractal](https://github.com/dfdx047/Fractal) 0.4-beta (commit 921aafb), de DFD, sobre a versão Android do Cemu de [SSimco](https://github.com/SSimco/Cemu), o [Cemu](https://github.com/cemu-project/Cemu) e o [Cemu Plus](https://github.com/danielcamilo1/cemu-plus), compilado por `.github/workflows/nucleo-wiiu.yml` com os patches de `nativo/fractal` | MPL-2.0. O painel de desempenho, baseado no [Winlator-Ludashi](https://github.com/StevenMXZ/Winlator-Ludashi) de StevenMXZ, é GPL-3.0, e a geração de quadros, do lsfg-vk e do Eden, é GPL-3.0-or-later. FSR 1 da AMD em MIT, e SGSR 1 da Qualcomm em BSD-3-Clause |
| `assets/wiiu/dados.zip`, `graphicPacks`: resoluções, quadros e correções dos jogos de Wii U | [cemu_graphic_packs](https://github.com/cemu-project/cemu_graphic_packs) (commit 496df203), da comunidade do Cemu, sem mudanças | CC0 1.0 |
| `libnxhost_forja.so` e `libnxlaunch_forja.so`: o motor de Switch do Forja | [Peanuts Native](https://github.com/igawa6/peanuts-native) 0.2.3-1 (commit cd676cc), compilado por `.github/workflows/nucleo-leve.yml` com os patches de `nativo/switch` e `nativo/switch-leve`, que trazem mudanças do [SwitchUNative](https://github.com/aidencantcode/SwitchUNative), do [peanuts-optimized](https://github.com/seph1709/peanuts-optimized) e de contribuições abertas ao Peanuts Native. A ideia de tirar as sombras é do [BOTWRecompAndroid](https://github.com/mamcjr/BOTWRecompAndroid) | GPL-3.0-or-later |
| `assets/forja/driver-turnip.zip`: o driver de vídeo dos jogos de Switch em GPUs Adreno sem Vulkan 1.3 | O Turnip do [Mesa](https://mesa3d.org) (commit aef7195d4f0e), compilado por `.github/workflows/driver-turnip.yml` | MIT |
| `libnxhost_movimento.so`: o motor de Switch com Joy-Con, usado só com o celular | [Peanuts Native](https://github.com/igawa6/peanuts-native) 0.2.3-1 (commit cd676cc), compilado por `.github/workflows/nucleo-switch.yml` com o patch de `nativo/switch` | GPL-3.0-or-later |
| As letras Space Grotesk e Inter, na tela do Wii U | [Space Grotesk](https://github.com/floriankarsten/space-grotesk) e [Inter](https://github.com/rsms/inter) | OFL-1.1 (`wiiu/src/main/res/raw`) |
| `retro/src/main/cpp/xbrz`: o filtro que redesenha os contornos no Super Nintendo | [xBRZ](https://sourceforge.net/projects/xbrz/), de Zenju | GPL-3.0 (`xbrz-license.txt`) |
| `retro/src/main/cpp/zstd/zstddeclib.c`: abre os jogos em .nsz e .xcz para o emulador de reserva | [Zstandard](https://github.com/facebook/zstd) 1.5.6, da Meta, só o decodificador | BSD-3-Clause (`zstd/LICENSE`) |
| `retro/src/main/cpp/libretro.h` | [libretro](https://github.com/libretro/RetroArch) | MIT |
| `dolphin/` (menos `src/main/kotlin`) e `libmain.so`: o GameCube e o Wii | [Dolphin](https://github.com/dolphin-emu/dolphin) 2612 (commit 66e4618), da equipe do Dolphin, compilado por `.github/workflows/nucleo-dolphin.yml` com as mudanças de `nativo/dolphin` | GPL-2.0-or-later, com as partes listadas em `LICENSES` do projeto dele |
| `assets/dolphin`: ajustes por jogo, efeitos e arquivos livres que o motor usa no lugar dos do console | A pasta `Data/Sys` do Dolphin 2612 | GPL-2.0-or-later. As letras e o programa de som livres são de quem está citado lá |
| `assets/forja/wiitdb-*.txt`: os nomes dos jogos de GameCube e Wii | [GameTDB](https://www.gametdb.com), pela pasta `Data/Sys` do Dolphin | Dados da comunidade do GameTDB |
| As capas de GameCube e Wii, baixadas pelo app no aparelho | [GameTDB](https://www.gametdb.com) | Cada capa é de quem fez o jogo |
| `assets/forja/jogos-*.tsv`: os nomes dos jogos | [No-Intro](https://no-intro.org), pela [libretro-database](https://github.com/libretro/libretro-database) | CC BY-SA 4.0 |
| As capas, baixadas pelo app no aparelho | [libretro-thumbnails](https://github.com/libretro-thumbnails/libretro-thumbnails) | Cada capa é de quem fez o jogo |
| Leitura de jogos em 7z | [Apache Commons Compress](https://commons.apache.org/proper/commons-compress/) 1.28.0 | Apache-2.0 |
| O desenho do código QR do controle por IP | [ZXing](https://github.com/zxing/zxing) 3.5.3 | Apache-2.0 |
| Leitura de patches xdelta com LZMA | [XZ for Java](https://tukaani.org/xz/java.html) 1.10 | 0BSD |

O código C e C++ das bibliotecas nativas é o das duas etiquetas acima, sem mudanças. A única diferença nos arquivos é o nome de duas bibliotecas do Peanuts (`libhook_impl.so` e `libmain_hook.so` viram `libnxhk_impl.so` e `libnxmn_hook.so`), feita por `scripts/baixar_nucleos.py`, para não se chocarem com as do ARMSX2. As do Super Nintendo e do Wii U são compiladas com os patches da pasta `nativo`, e no Wii U quatro bibliotecas também mudam de nome pelo mesmo motivo.

O que o Forja mudou no código dos dois projetos está no histórico deste repositório: o primeiro commit traz os arquivos como eram, e os seguintes trazem as mudanças. Ficaram de fora os atualizadores, o envio de relatórios aos servidores deles e o SDK do Discord, que é proprietário.

Os kits trazem tabelas, perfis e correções para montar o jogo que a pessoa já tem. Não trazem arquivos de jogo, chaves nem firmware.

"PlayStation" é marca da Sony. "Nintendo Switch", "Wii U", "Wii", "GameCube", "Nintendo 64" e "Super Nintendo" são marcas da Nintendo.
