# Créditos e licenças

O Forja é GPL-3.0-or-later, porque é feito de dois projetos com essa licença.

| Parte | De onde vem | Licença |
|---|---|---|
| `ps2/` e o núcleo `libemucore.so` | [ARMSX2](https://github.com/ARMSX2/ARMSX2) 3.0.3 (commit 3df0d59f0d7d), que parte do [PCSX2](https://github.com/PCSX2/pcsx2) | GPL-3.0-or-later |
| `switch/` e as bibliotecas `libnx*.so` | [Peanuts Native](https://github.com/igawa6/peanuts-native) 0.2.3-1, um fork do Banana Native de moceure, que parte do nxnative de seedds | GPL-3.0-or-later (`switch/NOTICE`, `switch/NOTICE-app.md`) |
| `switch/.../io/github` | Mistel | MIT |
| Leitura de patches xdelta com LZMA | [XZ for Java](https://tukaani.org/xz/java.html) 1.10 | 0BSD |

O código C e C++ das bibliotecas nativas é o das duas etiquetas acima, sem mudanças. A única diferença nos arquivos é o nome de duas bibliotecas do Peanuts (`libhook_impl.so` e `libmain_hook.so` viram `libnxhk_impl.so` e `libnxmn_hook.so`), feita por `scripts/baixar_nucleos.py`, para não se chocarem com as do ARMSX2.

O que o Forja mudou no código dos dois projetos está no histórico deste repositório: o primeiro commit traz os arquivos como eram, e os seguintes trazem as mudanças. Ficaram de fora os atualizadores, o envio de relatórios aos servidores deles e o SDK do Discord, que é proprietário.

"PlayStation" é marca da Sony. "Nintendo Switch" é marca da Nintendo.
