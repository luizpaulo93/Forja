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
| Leitura de patches xdelta com LZMA | [XZ for Java](https://tukaani.org/xz/java.html) 1.10 | 0BSD |

O código C e C++ das bibliotecas nativas é o das duas etiquetas acima, sem mudanças. A única diferença nos arquivos é o nome de duas bibliotecas do Peanuts (`libhook_impl.so` e `libmain_hook.so` viram `libnxhk_impl.so` e `libnxmn_hook.so`), feita por `scripts/baixar_nucleos.py`, para não se chocarem com as do ARMSX2.

O que o Forja mudou no código dos dois projetos está no histórico deste repositório: o primeiro commit traz os arquivos como eram, e os seguintes trazem as mudanças. Ficaram de fora os atualizadores, o envio de relatórios aos servidores deles e o SDK do Discord, que é proprietário.

Os kits trazem tabelas, perfis e correções para montar o jogo que a pessoa já tem. Não trazem arquivos de jogo, chaves nem firmware.

"PlayStation" é marca da Sony. "Nintendo Switch" é marca da Nintendo.
