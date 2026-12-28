// SPDX-License-Identifier: GPL-3.0-or-later
// Um "firmware" de mentira para o teste das telas: 238 NCAs minúsculos escritos com chaves inventadas pelo gerador de testes do Peanuts
// (engine/peanuts/import/tests/nsp_fixture.h). As duas fontes pedem a revisão 0x16 das chaves, como o firmware 23. Nada vem de um console.
// Uso: firmware_de_mentira pasta   (escreve pasta/velhas.keys, até a revisão 0x15, pasta/novas.keys, até a 0x16, pasta/fw/*.nca e pasta/fw22/*.nca)
#define _POSIX_C_SOURCE 200809L
#include "nsp_fixture.h"
#include <sys/stat.h>

static void nca(const FxKeys *k, uint64_t titulo, int geracao, const char *caminho) {
    uint8_t fonte[16] = {0}; fx_w32(fonte, 0x18029a7f); fx_w32(fonte + 4, 8); memcpy(fonte + 8, "testfont", 8);
    for (size_t i = 0; i < sizeof fonte; i += 4) { uint32_t w; memcpy(&w, fonte + i, 4); fx_w32(fonte + i, w ^ 0x06186249u); }
    FxFile f = { .size = sizeof fonte, .data = fonte };
    snprintf(f.path, sizeof f.path, "%s", titulo == 0x0100000000000811ull ? "nintendo_udsg-r_std_003.bfttf" : "nintendo_ext_003.bfttf");
    FxNca n = { .content_type = 3, .title_id = titulo };
    fx_fill(n.key, sizeof n.key);
    n.sec[0].present = 1; n.sec[0].fs_type = NX_FS_ROMFS; n.sec[0].crypt = 3;
    fx_romfs(&f, 1, &n.sec[0].body);
    FxBuf o = {0}; fx_nca(k, &n, &o);
    NxAes a, b; nx_aes_init(&a, k->header); nx_aes_init(&b, k->header + 16);
    nx_aes_xts_decrypt(&a, &b, 0, 0x200, o.p, o.p, 0xC00);
    o.p[0x220] = (uint8_t)(geracao + 1);
    fx_xts_encrypt(k->header, 0, o.p, 0xC00);
    fx_write(caminho, o.p, o.n); free(o.p); free(n.sec[0].body.p);
}

static void chaves(const FxKeys *k, const char *caminho, int ate) {
    char h[65], a[33]; fx_hex(h, k->header, 32); fx_hex(a, k->kaek, 16);
    FILE *f = fopen(caminho, "w"); if (!f) abort();
    fprintf(f, "header_key = %s\n", h);
    for (int g = 0; g <= ate; g++) fprintf(f, "key_area_key_application_%02x = %s\n", g, a);
    fclose(f);
}

static void firmware(const FxKeys *k, const char *pasta, int geracao) {
    mkdir(pasta, 0755);
    for (int i = 0; i < 238; i++) {
        char p[600]; uint8_t id[16]; char h[33]; fx_fill(id, 16); fx_hex(h, id, 16);
        snprintf(p, sizeof p, "%s/%s%s.nca", pasta, h, i & 1 ? ".cnmt" : "");
        nca(k, i == 100 ? 0x0100000000000811ull : i == 200 ? 0x0100000000000810ull : 0x0100000000000900ull + (unsigned)i, geracao, p);
    }
}

int main(int c, char **v) {
    if (c != 2) return 2;
    char p[512]; mkdir(v[1], 0755);
    snprintf(p, sizeof p, "%s/base.keys", v[1]); FxKeys k; fx_keys_make(&k, p); remove(p);
    snprintf(p, sizeof p, "%s/velhas.keys", v[1]); chaves(&k, p, 0x15);
    snprintf(p, sizeof p, "%s/novas.keys", v[1]); chaves(&k, p, 0x16);
    // um "jogo" de mentira com o número do Super Mario Bros. Wonder: base em XCI e o update 1.2.1 em NSP, com arquivos sorteados por dentro
    snprintf(p, sizeof p, "%s/jogo", v[1]); mkdir(p, 0755); static FxGame g; fx_game(&k, p, "wonder", 0x010015100B514000ull, 0, 1, &g);
    snprintf(p, sizeof p, "%s/fw", v[1]); firmware(&k, p, 0x16);
    snprintf(p, sizeof p, "%s/fw22", v[1]); firmware(&k, p, 0x15);
    return 0;
}
