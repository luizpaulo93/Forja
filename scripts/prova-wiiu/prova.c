/* SPDX-License-Identifier: GPL-3.0-or-later
 * Um programa de teste para o Wii U, feito para o Forja: conta os quadros e pinta a tela inteira com a conta, um dígito hexadecimal em cada cor. A foto da tela
 * diz então em que quadro ele está, e se voltou ao mesmo ponto depois de fechado. Desenha pela placa de vídeo (GX2), como os jogos, e lê um arquivo que fica aberto
 * o tempo todo: se ele se perder, ou vier fora de ordem, a tela fica rosa. */
#include <stdio.h>
#include <stdlib.h>
#include <whb/gfx.h>
#include <whb/proc.h>

int main(int argc, char **argv) {
    (void)argc; (void)argv;
    WHBProcInit();
    WHBGfxInit();
    FILE *f = fopen("/vol/content/linhas.txt", "r");
    if (f) setvbuf(f, NULL, _IONBF, 0);   /* sem reserva: cada linha vem do arquivo aberto, na hora */
    char linha[32];
    long antes = -1;
    int perdido = !f;
    uint32_t quadro = 0;
    while (WHBProcIsRunning()) {
        if (!perdido && quadro % 60 == 0) {
            if (!fgets(linha, sizeof linha, f)) perdido = 1;
            else { long n = strtol(linha + 6, NULL, 10); if (antes >= 0 && n != antes + 1) perdido = 1; antes = n; }
        }
        uint32_t c = quadro / 4 > 4095 ? 4095 : quadro / 4;
        float r = ((c >> 8 & 15) * 16 + 8) / 255.f, g = ((c >> 4 & 15) * 16 + 8) / 255.f, b = ((c & 15) * 16 + 8) / 255.f;
        if (perdido) { r = b = 1; g = 0; }
        WHBGfxBeginRender();
        WHBGfxBeginRenderTV(); WHBGfxClearColor(r, g, b, 1); WHBGfxFinishRenderTV();
        WHBGfxBeginRenderDRC(); WHBGfxClearColor(r, g, b, 1); WHBGfxFinishRenderDRC();
        WHBGfxFinishRender();
        quadro++;
    }
    WHBGfxShutdown();
    WHBProcShutdown();
    return 0;
}
