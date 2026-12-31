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
elf2dol /tmp/gc.elf "saida/Prova de GameCube.dol"; elf2dol /tmp/wii.elf "saida/Prova de Wii.dol"
chmod -R a+rwX saida; ls -l saida
