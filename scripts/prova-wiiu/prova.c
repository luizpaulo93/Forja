/* SPDX-License-Identifier: GPL-3.0-or-later
 * Um programa de teste para o Wii U, feito para o Forja: uma barra que cresce sozinha, um arquivo que fica aberto e um contador de toques. Serve para ver se o
 * emulador liga, desenha e volta ao mesmo ponto depois de fechado: a barra tem que continuar de onde estava, e o arquivo aberto tem que seguir na mesma linha. */
#include <coreinit/memdefaultheap.h>
#include <coreinit/screen.h>
#include <stdio.h>
#include <string.h>
#include <vpad/input.h>
#include <whb/proc.h>

static void pinta(OSScreenID s, uint32_t quadro, uint32_t toques, const char *linha) {
    char t[96];
    uint32_t fundo = toques & 1 ? 0x18402000 : 0x10203800;
    OSScreenClearBufferEx(s, fundo);
    uint32_t larga = quadro / 4 > 800 ? 800 : quadro / 4;
    for (uint32_t y = 200; y < 300; y++) for (uint32_t x = 0; x < larga; x++) OSScreenPutPixelEx(s, 27 + x, y, 0xFFD000FF);
    snprintf(t, sizeof t, "Forja, prova do Wii U"); OSScreenPutFontEx(s, 0, 0, t);
    snprintf(t, sizeof t, "quadro %u", (unsigned)quadro); OSScreenPutFontEx(s, 0, 2, t);
    snprintf(t, sizeof t, "toques %u", (unsigned)toques); OSScreenPutFontEx(s, 0, 3, t);
    snprintf(t, sizeof t, "arquivo %s", linha); OSScreenPutFontEx(s, 0, 4, t);
    OSScreenFlipBuffersEx(s);
}

int main(int argc, char **argv) {
    (void)argc; (void)argv;
    WHBProcInit();
    VPADInit();
    OSScreenInit();
    uint32_t a = OSScreenGetBufferSizeEx(SCREEN_TV), b = OSScreenGetBufferSizeEx(SCREEN_DRC);
    void *tv = MEMAllocFromDefaultHeapEx(a, 0x100), *pad = MEMAllocFromDefaultHeapEx(b, 0x100);
    OSScreenSetBufferEx(SCREEN_TV, tv);
    OSScreenSetBufferEx(SCREEN_DRC, pad);
    OSScreenEnableEx(SCREEN_TV, 1);
    OSScreenEnableEx(SCREEN_DRC, 1);
    FILE *f = fopen("/vol/content/linhas.txt", "r");
    if (f) setvbuf(f, NULL, _IONBF, 0);   /* sem reserva: cada linha vem do arquivo aberto, na hora */
    char linha[32] = "fechado";
    uint32_t quadro = 0, toques = 0;
    while (WHBProcIsRunning()) {
        VPADStatus v; VPADReadError e;
        if (VPADRead(VPAD_CHAN_0, &v, 1, &e) > 0 && e == VPAD_READ_SUCCESS && (v.trigger & VPAD_BUTTON_A)) toques++;
        if (f && quadro % 60 == 0) { if (!fgets(linha, sizeof linha, f)) strcpy(linha, "PERDIDO"); linha[strcspn(linha, "\n")] = 0; }
        pinta(SCREEN_TV, quadro, toques, linha);
        pinta(SCREEN_DRC, quadro, toques, linha);
        quadro++;
    }
    WHBProcShutdown();
    return 0;
}
