/* SPDX-License-Identifier: GPL-3.0-or-later
 * O programa de teste do GamePad do Wii U: lê a força e o giro dele, como os jogos que miram com o GamePad, e pinta a tela: vermelho, verde e azul são x, y e z.
 * A força vai de -2 g (0) a 2 g (255); com o botão A apertado, a tela mostra o giro, de -1 (0) a 1 volta por segundo (255). */
#include <whb/gfx.h>
#include <whb/proc.h>
#include <vpad/input.h>

static float cor(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

int main(int argc, char **argv) {
    (void)argc; (void)argv;
    WHBProcInit();
    WHBGfxInit();
    VPADInit();
    VPADStatus v;
    float c[3] = {0, 0, 0};
    while (WHBProcIsRunning()) {
        VPADReadError e;
        if (VPADRead(VPAD_CHAN_0, &v, 1, &e) > 0 && e == VPAD_READ_SUCCESS) {
            /* os lugares da força e do giro no VPADStatus: os nomes deles mudaram entre as versões do wut */
            const float *forca = (const float *)((const char *)&v + 0x1C), *giro = (const float *)((const char *)&v + 0x38);
            for (int i = 0; i < 3; i++) c[i] = v.hold & VPAD_BUTTON_A ? cor((giro[i] + 1) / 2) : cor((forca[i] + 2) / 4);
        }
        WHBGfxBeginRender();
        WHBGfxBeginRenderTV(); WHBGfxClearColor(c[0], c[1], c[2], 1); WHBGfxFinishRenderTV();
        WHBGfxBeginRenderDRC(); WHBGfxClearColor(c[0], c[1], c[2], 1); WHBGfxFinishRenderDRC();
        WHBGfxFinishRender();
    }
    WHBGfxShutdown();
    WHBProcShutdown();
    return 0;
}
