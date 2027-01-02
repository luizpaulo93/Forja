// SPDX-License-Identifier: GPL-3.0-or-later
// Escreve de novo um .nsp ou .xci de mentira (firmware_de_mentira.c) como o nsz faz, em .nsz ou .xcz, para o teste: com o gerador de testes do Peanuts (engine/peanuts/import/tests/ncz_fixture.h)
// Uso: compacta_de_mentira chaves entrada saida expoente   (o tamanho dos blocos, de 9 a 24; 0: um fluxo só)
#define _GNU_SOURCE
#include "nximport.h"
#include "ncz_fixture.h"

int main(int c, char **v) {
    if (c != 5 || nximport_keys(v[1])) { fprintf(stderr, "chaves: %s\n", nximport_last_error()); return 2; }
    NzOpt o = { .bexp = atoi(v[4]), .real = 1 };
    if (!zl_ok()) fprintf(stderr, "sem a libzstd: blocos sem compressao\n");
    if (nz_convert(v[2], v[3], &o)) { fprintf(stderr, "nada a compactar em %s\n", v[2]); return 1; }
    return 0;
}
