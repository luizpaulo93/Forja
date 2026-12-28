# Lançamentos do Forja

Este ramo só publica os APKs em [Releases](../../releases). O código do app está no ramo `main`.

O APK sem assinatura é compilado pelo GitHub Actions a partir do commit de cada versão. A assinatura é feita fora daqui, e a chave nunca entra no repositório: cada arquivo em `assinado/` é só a diferença (xdelta) entre um APK sem assinatura e o assinado. O `publicar.yml` junta os dois, confere os SHA-256 de `versoes.tsv` e publica.
