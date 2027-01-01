#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Dentro da imagem devkitpro/devkitppc: compila cada programa de teste e monta a pasta de um "jogo" de Wii U (code, content e meta) em /p/saida
set -e
cd /p; export DEVKITPRO=/opt/devkitpro; export DEVKITPPC=$DEVKITPRO/devkitPPC PATH=$DEVKITPRO/devkitPPC/bin:$DEVKITPRO/tools/bin:$PATH
W=$DEVKITPRO/wut
monta() {   # programa, nome, fim do número
D="saida/$2"; mkdir -p "$D/code" "$D/content" "$D/meta"
powerpc-eabi-gcc -O2 -mcpu=750 -meabi -mhard-float -D__WIIU__ -D__WUT__ -I$W/include $1.c -o /tmp/prova.elf -specs=$W/share/wut.specs -L$W/lib -lwut -lm
cp /tmp/prova.elf /tmp/p.elf; powerpc-eabi-strip -g /tmp/p.elf; elf2rpl /tmp/p.elf "$D/code/prova.rpx"
for i in $(seq 1 400); do echo "linha $i"; done > "$D/content/linhas.txt"
cat > "$D/code/app.xml" <<X
<?xml version="1.0" encoding="utf-8"?>
<app type="complex" access="777"><version type="unsignedInt" length="4">15</version><os_version type="hexBinary" length="8">000500101000400A</os_version><title_id type="hexBinary" length="8">000500001F04$3</title_id><title_version type="hexBinary" length="2">0000</title_version><sdk_version type="unsignedInt" length="4">21204</sdk_version><app_type type="hexBinary" length="4">80000000</app_type><group_id type="hexBinary" length="4">00001F04</group_id></app>
X
cat > "$D/code/cos.xml" <<X
<?xml version="1.0" encoding="utf-8"?>
<app type="complex" access="777"><version type="unsignedInt" length="4">18</version><cmdFlags type="unsignedInt" length="4">0</cmdFlags><argstr type="string" length="4096">prova.rpx</argstr><avail_size type="hexBinary" length="4">00000000</avail_size><codegen_size type="hexBinary" length="4">00000000</codegen_size><codegen_core type="hexBinary" length="4">00000001</codegen_core><max_size type="hexBinary" length="4">40000000</max_size><max_codesize type="hexBinary" length="4">00800000</max_codesize></app>
X
cat > "$D/meta/meta.xml" <<X
<?xml version="1.0" encoding="utf-8"?>
<menu type="complex" access="777"><version type="unsignedInt" length="4">33</version><product_code type="string" length="32">WUP-P-$4</product_code><title_id type="hexBinary" length="8">000500001F04$3</title_id><title_version type="hexBinary" length="4">00000000</title_version><region type="hexBinary" length="4">00000007</region><longname_en type="string" length="512">$2</longname_en><shortname_en type="string" length="256">$2</shortname_en><publisher_en type="string" length="256">Forja</publisher_en></menu>
X
}
monta prova "Prova do Forja" A001 FRJA
monta movimento "Prova Just Dance" A002 FRJB
monta jogadores "Quatro jogadores" A003 FRJC
monta giro "Giro do GamePad" A004 FRJD
chmod -R a+rX saida; find saida -type f | xargs -d '\n' ls -l
