#!/bin/sh
# Monta a demonstração com o clang comum (alvo PowerPC de 64 bits): sh ps3/demo/monta.sh [saida]
cd "$(dirname "$0")"; S=${1:-../src/main/assets/ps3/demonstracao.elf}; T=$(mktemp -d); mkdir -p "$(dirname "$S")"
CL="${CLANG:-clang} -target powerpc64-unknown-linux-gnu -mabi=elfv2 -mcpu=970 -mno-vsx"
$CL -O2 -ffreestanding -fno-builtin -fno-pic -fno-stack-protector -fno-asynchronous-unwind-tables -mno-altivec -ffast-math -Wall -Wno-unused-function -c demo.c -o "$T/demo.o" && $CL -c inicio.S -o "$T/inicio.o" &&
${LLD:-ld.lld} -static --no-dynamic-linker -T demo.ld -z max-page-size=0x10000 "$T/inicio.o" "$T/demo.o" -o "$S" && ${STRIP:-llvm-strip} "$S" 2>/dev/null; ls -l "$S"; rm -rf "$T"
