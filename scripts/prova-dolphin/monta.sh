#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Dentro da imagem devkitpro/devkitppc: compila prova.c para GameCube e para Wii, em /p/saida
set -e
cd /p; export DEVKITPRO=/opt/devkitpro; export DEVKITPPC=$DEVKITPRO/devkitPPC PATH=$DEVKITPRO/devkitPPC/bin:$DEVKITPRO/tools/bin:$PATH
L=$DEVKITPRO/libogc; mkdir -p saida
C="-O2 -Wall -Wno-unused-parameter -DGEKKO -mcpu=750 -meabi -mhard-float -I$L/include"
powerpc-eabi-gcc $C -mogc -D__gamecube__ prova.c -o /tmp/gc.elf -L$L/lib/cube -logc -lm
powerpc-eabi-gcc $C -mrvl -DHW_RVL -D__wii__ prova.c -o /tmp/wii.elf -L$L/lib/wii -lwiiuse -lbte -logc -lm
powerpc-eabi-gcc $C -mrvl -DHW_RVL -D__wii__ -DFILA -Wl,--wrap=__lwp_heap_allocate -DDOIS prova.c -o /tmp/dois.elf -L$L/lib/wii -lwiiuse -lbte -logc -lm
elf2dol /tmp/dois.elf "saida/Prova Wii Sports.dol"
cp "saida/Prova Wii Sports.dol" "saida/Prova Wii Sports Resort sem giro.dol"   # o nome é de um jogo que começa sem o Nunchuk
powerpc-eabi-gcc $C -mrvl -DHW_RVL -D__wii__ -DFILA -Wl,--wrap=__lwp_heap_allocate -DDOIS -DGIRO -Wl,--wrap=wiiuse_handshake_expansion_start prova.c -o /tmp/giro.elf -L$L/lib/wii -lwiiuse -lbte -logc -lm
elf2dol /tmp/giro.elf "saida/Prova Wii Sports Resort.dol"
elf2dol /tmp/gc.elf "saida/Prova de GameCube.dol"; elf2dol /tmp/wii.elf "saida/Prova de Wii.dol"
for i in "1 Prova de saida" "2 Prova sem titulo"; do powerpc-eabi-gcc $C -mrvl -DHW_RVL -D__wii__ -DSAIDA=${i%% *} prova.c -o /tmp/s.elf -L$L/lib/wii -lwiiuse -lbte -logc -lm 2>>saida/erro.txt && elf2dol /tmp/s.elf "saida/${i#* }.dol"; done
for i in "gc -mogc -D__gamecube__ cube -logc GameCube" "wii -mrvl -DHW_RVL,-D__wii__ wii -lwiiuse,-lbte,-logc Wii"; do set -- $i
J="$C $2 ${3//,/ } -DJOGADORES prova.c -o /tmp/j$1.elf -L$L/lib/$4 ${5//,/ } -lm"
{ [ $1 = wii ] && powerpc-eabi-gcc -DFILA -Wl,--wrap=__lwp_heap_allocate $J && echo "$1: com a fila maior"; } || powerpc-eabi-gcc $J
elf2dol /tmp/j$1.elf "saida/Quatro jogadores de $6.dol"
[ $1 = gc ] || { powerpc-eabi-gcc -DSO_BOTOES $J && elf2dol /tmp/j$1.elf "saida/Quatro jogadores so com botoes.dol"; }
done
chmod -R a+rwX saida; ls -l saida
