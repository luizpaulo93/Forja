#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Monta a função de mentira e os ZIPs do teste: o bom, e os que o app precisa recusar. Uso: monta.sh saida chaves.jks arquivo-da-senha
set -e
A=$(cd "$(dirname "$0")" && pwd); R=$A/../..; S=$1; K=$2; P=$3; mkdir -p $S/t
B=$(ls -d $ANDROID_HOME/build-tools/* | sort -V | tail -1); J=$(ls $ANDROID_HOME/platforms/android-3*/android.jar | sort -V | tail -1); N=${ANDROID_NDK_LATEST_HOME:-$ANDROID_NDK_HOME}
javac -nowarn --release 17 -encoding utf8 -cp $J -d $S/t/tudo $A/Prova.java $A/Antiga.java $R/switch/src/main/java/app/forja/funcao/Emulador.java
mkdir -p $S/t/f/lib/arm64-v8a
# só as classes da função: a conversa (Emulador) é a do app
(cd $S/t/tudo && $B/d8 --min-api 33 --lib $J --classpath . --output ../f app/forja/prova/*.class)
$N/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android33-clang -O2 -shared -fPIC -Wl,-z,max-page-size=16384 -o $S/t/f/lib/arm64-v8a/libprova.so $A/prova.c -landroid
cp $R/LICENSE $S/t/f/LICENCA.txt; echo "O código desta prova está no repositório do Forja, em scripts/prova-funcao." > $S/t/f/CODIGO-FONTE.txt
faz() { java $R/scripts/FazFuncao.java "$1" "$2" $3 $P "nome=Emulador de prova" versao=1 classe=app.forja.prova.${5:-Prova} abi=arm64-v8a contrato=${4:-2}; }
faz $S/t/f $S/boa.zip $K; faz $S/t/f $S/antiga.zip $K 1 Antiga
[ -z "$SO_BOA" ] || { rm -r $S/t; exit 0; }
keytool -genkeypair -keystore $S/t/outra.jks -storepass "$(cat $P)" -alias o -keyalg RSA -keysize 2048 -validity 30 -dname CN=outra
faz $S/t/f $S/outra-chave.zip $S/t/outra.jks; faz $S/t/f $S/nova-demais.zip $K 9
cp -r $S/t/f $S/t/c; echo "prod_key_00 = 0" > $S/t/c/prod.keys; faz $S/t/c $S/com-chaves.zip $K
head -c $(($(stat -c %s $S/boa.zip) / 2)) $S/boa.zip > $S/cortado.zip
python3 - $S <<'P'
import sys, zipfile
s = sys.argv[1]; a = zipfile.ZipFile(s + "/boa.zip")
with zipfile.ZipFile(s + "/mexido.zip", "w", zipfile.ZIP_DEFLATED) as z:
    for i in a.infolist(): d = a.read(i); z.writestr(i.filename, d[:-1] + bytes([d[-1] ^ 1]) if i.filename.endswith(".so") else d)
P
python3 -c 'import sys, zipfile; zipfile.ZipFile(sys.argv[1] + "/outro.zip", "w").writestr("leia.txt", "fotos")' $S
rm -r $S/t; ls -l $S
