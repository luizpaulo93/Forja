#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-or-later
# Dentro da imagem pspdev/pspdev: compila prova.c para o PSP, em /p/saida: o EBOOT.PBP e a pasta de um disco
set -e
cd /p; mkdir -p saida/disco/PSP_GAME/SYSDIR /tmp/o; cp prova.c /tmp/o/; cd /tmp/o
cat > Makefile <<'M'
TARGET = prova
OBJS = prova.o
CFLAGS = -O2 -G0 -Wall
LIBS = -lpspgu
BUILD_PRX = 1
EXTRA_TARGETS = EBOOT.PBP
PSP_EBOOT_TITLE = Prova em PBP
PSPSDK := $(shell psp-config --pspsdk-path)
include $(PSPSDK)/lib/build.mak
M
make; S=/p/saida; cp EBOOT.PBP $S/prova.pbp; cp prova.prx $S/disco/PSP_GAME/SYSDIR/EBOOT.BIN
mksfoex -s DISC_ID=UCUS99999 -s DISC_VERSION=1.00 -s CATEGORY=UG 'Prova de PSP' $S/disco/PSP_GAME/PARAM.SFO
printf 'UCUS-99999|0000000000000000|0001|G' > $S/disco/UMD_DATA.BIN
chmod -R a+rwX $S; find $S -type f | xargs ls -l
