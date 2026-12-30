#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-or-later
# Dentro da imagem vitasdk/vitasdk: compila prova.c para o PS Vita, em /p/saida: o VPK do programa, o da atualização dele e o mod em ZIP
set -e
cd /p; rm -rf saida; mkdir -p saida; S=/p/saida; mkdir -p /tmp/o; cd /tmp/o
arm-vita-eabi-gcc -O2 -Wall -Wl,-q -o prova.elf /p/prova.c -lvita2d -lSceDisplay_stub -lSceGxm_stub -lSceSysmodule_stub -lSceCtrl_stub -lSceTouch_stub -lSceAppUtil_stub -lSceAppMgr_stub -lSceCommonDialog_stub \
    -lScePgf_stub -lScePvf_stub -lfreetype -lpng -ljpeg -lz -lbz2 -lm -lc
arm-vita-eabi-strip -g prova.elf; vita-elf-create prova.elf prova.velf; vita-make-fself -s prova.velf eboot.bin
vita-mksfoex -s TITLE_ID=PROVA0001 -s APP_VER=01.00 -s CATEGORY=gd 'Prova de PS Vita' param.sfo
vita-mksfoex -s TITLE_ID=PROVA0001 -s APP_VER=01.01 -s CATEGORY=gp 'Prova de PS Vita' novo.sfo
printf O > original.txt; printf M > mod.txt; printf 'atualizado' > novo.txt
vita-pack-vpk -s param.sfo -b eboot.bin -a original.txt=data/mod.txt $S/prova.vpk
vita-pack-vpk -s novo.sfo -b eboot.bin -a novo.txt=data/novo.txt $S/novo.vpk
mkdir -p Mod/PROVA0001/data; cp mod.txt Mod/PROVA0001/data/mod.txt; tar cf $S/mod.tar Mod
chmod -R a+rwX $S; ls -l $S
