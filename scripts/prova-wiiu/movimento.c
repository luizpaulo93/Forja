/* SPDX-License-Identifier: GPL-3.0-or-later
 * O segundo programa de teste para o Wii U: lê o acelerômetro do primeiro Wii Remote, como fazem os jogos de dança, e pinta a tela com ele: vermelho, verde e azul são
 * x, y e z, de -2 g (0) a 2 g (255). Sem Wii Remote a tela fica preta, e com o botão A apertado, branca. */
#include <whb/gfx.h>
#include <whb/proc.h>
#include <padscore/kpad.h>
#include <padscore/wpad.h>

static float cor(float g) { float v = (g + 2) / 4; return v < 0 ? 0 : v > 1 ? 1 : v; }

int main(int argc, char **argv) {
    (void)argc; (void)argv;
    WHBProcInit();
    WHBGfxInit();
    KPADInit();
    WPADEnableURCC(TRUE);
    KPADStatus s;
    float r = 0, g = 0, b = 0;
    while (WHBProcIsRunning()) {
        KPADError e = KPAD_ERROR_OK;
        if (KPADReadEx(WPAD_CHAN_0, &s, 1, &e) > 0 && e == KPAD_ERROR_OK) {
            if (s.hold & WPAD_BUTTON_A) r = g = b = 1;
            else { r = cor(s.acc.x); g = cor(s.acc.y); b = cor(s.acc.z); }
        } else if (e == KPAD_ERROR_INVALID_CONTROLLER) r = g = b = 0;
        WHBGfxBeginRender();
        WHBGfxBeginRenderTV(); WHBGfxClearColor(r, g, b, 1); WHBGfxFinishRenderTV();
        WHBGfxBeginRenderDRC(); WHBGfxClearColor(r, g, b, 1); WHBGfxFinishRenderDRC();
        WHBGfxFinishRender();
    }
    WHBGfxShutdown();
    WHBProcShutdown();
    return 0;
}
