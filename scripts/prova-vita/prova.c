/* SPDX-License-Identifier: GPL-3.0-or-later
 * Um programa de teste para o PS Vita, feito para o Forja: conta os quadros e pinta a tela com a conta, um dígito hexadecimal em cada cor. No meio, uma fila de quadrados
 * acende com X, círculo, direita e cima, e o quinto com um dedo na tela da frente. Embaixo dela, um quadrado conta quantas vezes o programa já abriu, pelo save, um azul anda
 * com o analógico, e um amarelo diz se o arquivo data/mod.txt tem a letra M: é por ele que o teste vê um mod entrar e sair. Desenha pela placa de vídeo, como os jogos. */
#include <psp2/apputil.h>
#include <psp2/ctrl.h>
#include <psp2/io/fcntl.h>
#include <psp2/kernel/processmgr.h>
#include <psp2/touch.h>
#include <string.h>
#include <vita2d.h>

static void quadrado(float x, float y, float l, unsigned int cor) { vita2d_draw_rectangle(x - l, y - l, 2 * l, 2 * l, cor); }

/* Quantas vezes o programa já abriu, num arquivo do save. 0: não deu para gravar */
static int vezes(void) {
    unsigned char n = 0;
    SceUID f = sceIoOpen("savedata0:/CONTA.BIN", SCE_O_RDONLY, 0);
    if (f >= 0) { sceIoRead(f, &n, 1); sceIoClose(f); }
    n++;
    f = sceIoOpen("savedata0:/CONTA.BIN", SCE_O_WRONLY | SCE_O_CREAT | SCE_O_TRUNC, 0777);
    if (f < 0) return 0;
    int e = sceIoWrite(f, &n, 1); sceIoClose(f);
    return e == 1 ? n : 0;
}
static int mod(void) {
    char c = 0;
    SceUID f = sceIoOpen("app0:data/mod.txt", SCE_O_RDONLY, 0);
    if (f >= 0) { sceIoRead(f, &c, 1); sceIoClose(f); }
    return c == 'M';
}

int main(void) {
    SceAppUtilInitParam i; SceAppUtilBootParam b; memset(&i, 0, sizeof i); memset(&b, 0, sizeof b);
    sceAppUtilInit(&i, &b);
    int abriu = vezes(), m = mod();
    sceCtrlSetSamplingMode(SCE_CTRL_MODE_ANALOG); sceTouchSetSamplingState(SCE_TOUCH_PORT_FRONT, SCE_TOUCH_SAMPLING_STATE_START);
    vita2d_init();
    static const unsigned int teclas[4] = {SCE_CTRL_CROSS, SCE_CTRL_CIRCLE, SCE_CTRL_RIGHT, SCE_CTRL_UP};
    for (unsigned int quadro = 0;; quadro++) {
        SceCtrlData c; sceCtrlPeekBufferPositive(0, &c, 1);
        SceTouchData t; memset(&t, 0, sizeof t); sceTouchPeek(SCE_TOUCH_PORT_FRONT, &t, 1);
        unsigned int n = quadro / 4 & 4095;
        vita2d_set_clear_color(RGBA8((n >> 8 & 15) * 16 + 8, (n >> 4 & 15) * 16 + 8, (n & 15) * 16 + 8, 255));
        vita2d_start_drawing(); vita2d_clear_screen();
        for (int k = 0; k < 4; k++) quadrado(260 + k * 110, 170, 38, c.buttons & teclas[k] ? 0xffffffff : 0xff000000);
        quadrado(700, 170, 38, t.reportNum ? 0xffffffff : 0xff000000);
        quadrado(260, 290, 38, abriu ? 0xff000000 | (abriu * 30 & 255) << 8 : 0xff0000ff);
        quadrado(700, 290, 38, m ? 0xff00ffff : 0xff808080);
        quadrado(480 + (c.lx - 128) * 1.6f, 420 + (c.ly - 128) * .5f, 18, 0xffffc800);
        vita2d_end_drawing(); vita2d_swap_buffers();
    }
}
