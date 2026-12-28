# Forja

Um aplicativo Android que junta dois projetos livres num só: jogos de **PlayStation 2** (núcleo do ARMSX2) e de **Nintendo Switch** (Peanuts Native), com uma biblioteca, uma tela inicial e uma pasta por jogo.

**Não vem nada do console aqui.** O repositório e o APK não têm BIOS, chaves, firmware nem jogos, e não baixam nenhum deles. Cada pessoa usa os que tirou do próprio aparelho.

## O que roda

| | PS2 | Switch |
|---|---|---|
| Base | ARMSX2 3.0.3 | Peanuts Native 0.2.3 |
| Jogos | o catálogo do PS2 que o ARMSX2 aceita | só os jogos com perfil no Peanuts (198 nesta versão): ele não é um emulador geral, e reescreve cada jogo a partir de um perfil |
| Formatos | ISO, BIN, CHD, CSO, ZSO, GZ, IMG, MDF, NRG, DUMP, ELF | NSP, NSZ, XCI, XCZ, NUP e pasta de dump |
| Precisa | BIOS do seu PS2 | `prod.keys` e firmware do seu Switch |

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
- `app/`: a cola entre os dois, o ícone e o nome.

## Licença e créditos

GPL-3.0-or-later (`LICENSE`). Os créditos e as licenças de cada parte estão em `NOTICE.md`.
Este projeto não tem ligação com a Sony, a Nintendo, o ARMSX2 nem o Peanuts Native. Problemas do Forja não devem ser levados a eles.
