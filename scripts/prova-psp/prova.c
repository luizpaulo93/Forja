/* SPDX-License-Identifier: GPL-3.0-or-later
 * Um programa de teste para o PSP, feito para o Forja: conta os quadros e pinta a tela com a conta, um dígito hexadecimal em cada cor. A foto da tela diz então em que
 * quadro ele está, e se voltou ao mesmo ponto depois de fechado. No meio, uma fila de quadrados acende com X, círculo, direita e cima. Embaixo dela, um quadrado conta
 * quantas vezes o programa já abriu, pelo cartão de memória, e um quadrado azul anda com o analógico. Desenha pela placa de vídeo (GU), como os jogos. */
#include <pspctrl.h>
#include <pspdisplay.h>
#include <pspgu.h>
#include <pspiofilemgr.h>
#include <pspkernel.h>

PSP_MODULE_INFO("ProvaForja", 0, 1, 0);
PSP_MAIN_THREAD_ATTR(THREAD_ATTR_USER | THREAD_ATTR_VFPU);

static unsigned int __attribute__((aligned(16))) fila[65536];
struct ponto { unsigned int cor; float x, y, z; };

static void quadrado(float x, float y, float l, unsigned int cor) {
    struct ponto *p = sceGuGetMemory(2 * sizeof *p);
    p[0].cor = p[1].cor = cor; p[0].x = x - l; p[0].y = y - l; p[1].x = x + l; p[1].y = y + l; p[0].z = p[1].z = 0;
    sceGuDrawArray(GU_SPRITES, GU_COLOR_8888 | GU_VERTEX_32BITF | GU_TRANSFORM_2D, 2, 0, p);
}

/* Quantas vezes o programa já abriu, num arquivo da pasta dos saves. 0: não deu para gravar */
static int vezes(void) {
    unsigned char n = 0;
    sceIoMkdir("ms0:/PSP", 0777); sceIoMkdir("ms0:/PSP/SAVEDATA", 0777); sceIoMkdir("ms0:/PSP/SAVEDATA/UCUS99999PROVA", 0777);
    int f = sceIoOpen("ms0:/PSP/SAVEDATA/UCUS99999PROVA/CONTA.BIN", PSP_O_RDONLY, 0777);
    if (f >= 0) { sceIoRead(f, &n, 1); sceIoClose(f); }
    n++;
    f = sceIoOpen("ms0:/PSP/SAVEDATA/UCUS99999PROVA/CONTA.BIN", PSP_O_WRONLY | PSP_O_CREAT | PSP_O_TRUNC, 0777);
    if (f < 0) return 0;
    int e = sceIoWrite(f, &n, 1); sceIoClose(f);
    return e == 1 ? n : 0;
}

int main(void) {
    int abriu = vezes();
    sceCtrlSetSamplingCycle(0); sceCtrlSetSamplingMode(PSP_CTRL_MODE_ANALOG);
    sceGuInit(); sceGuStart(GU_DIRECT, fila);
    sceGuDrawBuffer(GU_PSM_8888, (void *) 0, 512); sceGuDispBuffer(480, 272, (void *) 0x88000, 512);
    sceGuOffset(2048 - 240, 2048 - 136); sceGuViewport(2048, 2048, 480, 272); sceGuScissor(0, 0, 480, 272); sceGuEnable(GU_SCISSOR_TEST);
    sceGuDisable(GU_DEPTH_TEST); sceGuDisable(GU_TEXTURE_2D); sceGuFinish(); sceGuSync(0, 0); sceDisplayWaitVblankStart(); sceGuDisplay(GU_TRUE);
    static const unsigned int teclas[4] = {PSP_CTRL_CROSS, PSP_CTRL_CIRCLE, PSP_CTRL_RIGHT, PSP_CTRL_UP};
    for (unsigned int quadro = 0;; quadro++) {
        SceCtrlData c; sceCtrlPeekBufferPositive(&c, 1);
        unsigned int n = quadro / 4 & 4095;
        sceGuStart(GU_DIRECT, fila);
        sceGuClearColor(0xff000000 | ((n & 15) * 16 + 8) << 16 | ((n >> 4 & 15) * 16 + 8) << 8 | ((n >> 8 & 15) * 16 + 8)); sceGuClear(GU_COLOR_BUFFER_BIT);
        for (int i = 0; i < 4; i++) quadrado(150 + i * 60, 90, 20, c.Buttons & teclas[i] ? 0xffffffff : 0xff000000);
        quadrado(150, 150, 20, abriu ? 0xff000000 | (abriu * 30 & 255) << 8 : 0xff0000ff);
        quadrado(240 + (c.Lx - 128) * 1.6f, 215 + (c.Ly - 128) * .3f, 9, 0xffffc800);
        sceGuFinish(); sceGuSync(0, 0); sceDisplayWaitVblankStart(); sceGuSwapBuffers();
    }
}
