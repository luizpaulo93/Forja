#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Dentro da imagem devkitpro/devkitppc: compila prova.c para GameCube e para Wii, em /p/saida
set -e
cd /p; export DEVKITPRO=/opt/devkitpro; export DEVKITPPC=$DEVKITPRO/devkitPPC PATH=$DEVKITPRO/devkitPPC/bin:$DEVKITPRO/tools/bin:$PATH
L=$DEVKITPRO/libogc; mkdir -p saida
C="-O2 -Wall -Wno-unused-parameter -DGEKKO -mcpu=750 -meabi -mhard-float -I$L/include"
powerpc-eabi-gcc $C -mogc -D__gamecube__ prova.c -o /tmp/gc.elf -L$L/lib/cube -logc -lm
powerpc-eabi-gcc $C -mrvl -DHW_RVL -D__wii__ prova.c -o /tmp/wii.elf -L$L/lib/wii -lwiiuse -lbte -logc -lm
powerpc-eabi-gcc $C -mrvl -DHW_RVL -D__wii__ -DDOIS prova.c -o /tmp/dois.elf -L$L/lib/wii -lwiiuse -lbte -logc -lm
elf2dol /tmp/dois.elf "saida/Prova Wii Sports.dol"
powerpc-eabi-gcc $C -mrvl -DHW_RVL -D__wii__ -DDOIS -DREFAZ prova.c -o /tmp/refaz.elf -L$L/lib/wii -lwiiuse -lbte -logc -lm
mkdir -p saida/refaz; elf2dol /tmp/refaz.elf "saida/refaz/Prova Wii Sports.dol"
powerpc-eabi-gcc $C -mrvl -DHW_RVL -D__wii__ -DDOIS -DREFAZ -DGIRO prova.c -o /tmp/giro.elf -L$L/lib/wii -lwiiuse -lbte -logc -lm
elf2dol /tmp/giro.elf "saida/Prova Wii Sports Resort.dol"
elf2dol /tmp/gc.elf "saida/Prova de GameCube.dol"; elf2dol /tmp/wii.elf "saida/Prova de Wii.dol"
for i in "gc -mogc -D__gamecube__ cube -logc GameCube" "wii -mrvl -DHW_RVL,-D__wii__ wii -lwiiuse,-lbte,-logc Wii"; do set -- $i
powerpc-eabi-gcc $C $2 ${3//,/ } -DJOGADORES prova.c -o /tmp/j$1.elf -L$L/lib/$4 ${5//,/ } -lm && elf2dol /tmp/j$1.elf "saida/Quatro jogadores de $6.dol"; done
chmod -R a+rwX saida; ls -l saida
