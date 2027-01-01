/* SPDX-License-Identifier: GPL-3.0-or-later
 * O terceiro programa de teste para o Wii U: a tela fica da cor do jogador que aperta o A no Pro Controller. O 1 é vermelho, o 2 verde, o 3 azul e o 4 rosa. O A do GamePad
 * a deixa branca, e o direcional direito dele para cima, amarela. Sem ninguém apertando, cinza escuro. */
#include <whb/gfx.h>
#include <whb/proc.h>
#include <padscore/kpad.h>
#include <padscore/wpad.h>
#include <vpad/input.h>

int main(int argc, char **argv) {
    (void)argc; (void)argv;
    static const float COR[4][3] = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {1, 0, 1}};
    WHBProcInit();
    WHBGfxInit();
    KPADInit();
    WPADEnableURCC(TRUE);
    VPADInit();
    KPADStatus s;
    VPADStatus v;
    int branco = 0, amarelo = 0;
    int aperta[4] = {0};
    while (WHBProcIsRunning()) {
        float r = .1f, g = .1f, b = .1f;
        for (int i = 0; i < 4; i++) {
            KPADError e = KPAD_ERROR_OK;
            if (KPADReadEx((WPADChan)i, &s, 1, &e) > 0 && e == KPAD_ERROR_OK) aperta[i] = s.extensionType == WPAD_EXT_PRO_CONTROLLER && (s.pro.hold & WPAD_PRO_BUTTON_A);
            else if (e == KPAD_ERROR_INVALID_CONTROLLER) aperta[i] = 0;
            if (aperta[i]) { r = COR[i][0]; g = COR[i][1]; b = COR[i][2]; }
        }
        VPADReadError ve;
        if (VPADRead(VPAD_CHAN_0, &v, 1, &ve) > 0 && ve == VPAD_READ_SUCCESS) { branco = v.hold & VPAD_BUTTON_A; amarelo = v.rightStick.y > .5f; }
        if (branco) r = g = b = 1; else if (amarelo) { r = g = 1; b = 0; }
        WHBGfxBeginRender();
        WHBGfxBeginRenderTV(); WHBGfxClearColor(r, g, b, 1); WHBGfxFinishRenderTV();
        WHBGfxBeginRenderDRC(); WHBGfxClearColor(r, g, b, 1); WHBGfxFinishRenderDRC();
        WHBGfxFinishRender();
    }
    WHBGfxShutdown();
    WHBProcShutdown();
    return 0;
}
