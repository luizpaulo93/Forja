#include <stdlib.h>
/* SPDX-License-Identifier: GPL-3.0-or-later
 * Um programa de teste para o GameCube e o Wii, feito para o Forja: conta os quadros e pinta a tela com a conta, um dígito hexadecimal em cada cor. A foto da tela diz
 * então em que quadro ele está, e se voltou ao mesmo ponto depois de fechado. No meio, uma fila de quadrados acende com os botões A, B, direita e cima. Embaixo dela,
 * no GameCube, um quadrado conta quantas vezes o programa já abriu, pelo cartão de memória; no Wii, três quadrados mostram a força em cada eixo do Wii Remote, e um
 * quadrado azul fica onde o ponteiro está. Com -DDOIS, só no Wii, mostra a força e o giro do MotionPlus de dois Wii Remotes, cada um na sua linha. Desenha pela placa de vídeo (GX), como os jogos. */
#include <gccore.h>
#include <malloc.h>
#include <ogcsys.h>
#include <string.h>
#ifdef HW_RVL
#include <wiiuse/wpad.h>
#else
#include <ogc/card.h>
#endif

#if !defined HW_RVL && !defined CARD_WORKAREA_SIZE
#define CARD_WORKAREA_SIZE CARD_WORKAREA   /* o nome na libogc antiga */
#endif

static void *tela[2];
static GXRModeObj *modo;

static void quadrado(float x, float y, float l, u8 r, u8 g, u8 b) {
    GX_Begin(GX_QUADS, GX_VTXFMT0, 4);
    GX_Position3f32(x - l, y - l, 0); GX_Color4u8(r, g, b, 255);
    GX_Position3f32(x + l, y - l, 0); GX_Color4u8(r, g, b, 255);
    GX_Position3f32(x + l, y + l, 0); GX_Color4u8(r, g, b, 255);
    GX_Position3f32(x - l, y + l, 0); GX_Color4u8(r, g, b, 255);
    GX_End();
}
static void liga(int n, int aceso) { quadrado(200 + n * 80, 200, 28, aceso ? 255 : 0, aceso ? 255 : 0, aceso ? 255 : 0); }

#ifndef HW_RVL
/* Quantas vezes o programa já abriu, num arquivo do cartão da entrada A. 0: o cartão falhou */
static int vezes(void) {
    static u8 area[CARD_WORKAREA_SIZE] ATTRIBUTE_ALIGN(32);
    static u8 setor[8192] ATTRIBUTE_ALIGN(32);
    card_file f;
    int n = 0;
    CARD_Init("GFRJ", "01");
    s32 e = -1;
    for (int i = 0; i < 60 && e < 0; i++) { e = CARD_Mount(CARD_SLOTA, area, NULL); VIDEO_WaitVSync(); }
    if (e < 0) return 0;
    if (CARD_Open(CARD_SLOTA, "prova", &f) < 0) { if (CARD_Create(CARD_SLOTA, "prova", sizeof setor, &f) < 0) return 0; }
    else if (CARD_Read(&f, setor, sizeof setor, 0) >= 0) n = setor[0];
    memset(setor, 0, sizeof setor); setor[0] = ++n;
    e = CARD_Write(&f, setor, sizeof setor, 0);
    CARD_Close(&f); CARD_Unmount(CARD_SLOTA);
    return e < 0 ? 0 : n;
}
#endif

#ifdef FILA
/* A libogc 3.1.0 separa 64 KB para as filas dos Wii Remotes, e elas pedem seis de 18 KB: a quarta não cabe, e um dos quatro não funciona nem num Wii de verdade
 * (devkitPro/libogc, 273). Aqui cada fila vem da memória comum; os jogos não usam esta biblioteca */
void *__real___lwp_heap_allocate(void *h, u32 n);
void *__wrap___lwp_heap_allocate(void *h, u32 n) {
    if (n < 18000 || n > 19000) return __real___lwp_heap_allocate(h, n);
    void *p = memalign(32, n); if (p) memset(p, 0, n); return p;
}
#endif

#ifdef SAIDA
/* Como os jogos saem pelo menu deles. 1: "Voltar ao menu do Wii", que pergunta antes se o menu está instalado e, sem ele, fica parado para sempre. 2: abre direto um título que
 * não existe. 3: só para, como um jogo que travou. Antes, a tela escurece */
static void sai(int como) {
    static tikview v[4] ATTRIBUTE_ALIGN(32); u32 n = 0; static int qual; GXColor preto = {0, 0, 0, 255};
    for (int i = 0; i < 10; i++) {
        GX_SetCopyClear(preto, GX_MAX_Z24); GX_CopyDisp(tela[qual], GX_TRUE); GX_DrawDone(); GX_CopyDisp(tela[qual], GX_TRUE); GX_DrawDone();
        VIDEO_SetNextFramebuffer(tela[qual]); VIDEO_Flush(); VIDEO_WaitVSync(); qual ^= 1;
    }
    u64 t = como == 1 ? 0x100000002ULL : 0x000100005A5A5A5AULL;
    WPAD_Shutdown();
    if (como == 2) ES_LaunchTitle(t, v);
    if (como == 1 && ES_GetNumTicketViews(t, &n) >= 0 && n > 0 && n <= 4 && ES_GetTicketViews(t, v, n) >= 0) ES_LaunchTitle(t, v);
    IRQ_Disable(); while (1);
}
#endif

#ifdef GIRO
/* O MotionPlus leva um instante para acordar, no console e no Dolphin. A libogc pergunta cedo demais quem é, e quando ele acorda começa a preparar uma extensão comum, o que o
 * desliga outra vez. Aqui, sem outra extensão, a pergunta é refeita nessa hora. Os jogos não usam esta biblioteca */
void wiiuse_motion_plus_check(void *wm, u8 *dados, u16 n);
void __wrap_wiiuse_handshake_expansion_start(void *wm) { wiiuse_motion_plus_check(wm, NULL, 0); }
#endif

int main(void) {
    VIDEO_Init();
    PAD_Init();
    modo = VIDEO_GetPreferredMode(NULL);
    tela[0] = MEM_K0_TO_K1(SYS_AllocateFramebuffer(modo));
    tela[1] = MEM_K0_TO_K1(SYS_AllocateFramebuffer(modo));
    VIDEO_Configure(modo); VIDEO_SetNextFramebuffer(tela[0]); VIDEO_SetBlack(FALSE); VIDEO_Flush(); VIDEO_WaitVSync();
    void *fila = memalign(32, 256 * 1024); memset(fila, 0, 256 * 1024);
    GX_Init(fila, 256 * 1024);
    GX_SetViewport(0, 0, modo->fbWidth, modo->efbHeight, 0, 1); GX_SetScissor(0, 0, modo->fbWidth, modo->efbHeight);
    GX_SetDispCopyYScale(GX_GetYScaleFactor(modo->efbHeight, modo->xfbHeight)); GX_SetDispCopySrc(0, 0, modo->fbWidth, modo->efbHeight); GX_SetDispCopyDst(modo->fbWidth, modo->xfbHeight);
    GX_SetCopyFilter(modo->aa, modo->sample_pattern, GX_TRUE, modo->vfilter); GX_SetPixelFmt(GX_PF_RGB8_Z24, GX_ZC_LINEAR); GX_SetCullMode(GX_CULL_NONE);
    GX_ClearVtxDesc(); GX_SetVtxDesc(GX_VA_POS, GX_DIRECT); GX_SetVtxDesc(GX_VA_CLR0, GX_DIRECT);
    GX_SetVtxAttrFmt(GX_VTXFMT0, GX_VA_POS, GX_POS_XYZ, GX_F32, 0); GX_SetVtxAttrFmt(GX_VTXFMT0, GX_VA_CLR0, GX_CLR_RGBA, GX_RGBA8, 0);
    GX_SetNumChans(1); GX_SetNumTexGens(0); GX_SetTevOrder(GX_TEVSTAGE0, GX_TEXCOORDNULL, GX_TEXMAP_NULL, GX_COLOR0A0); GX_SetTevOp(GX_TEVSTAGE0, GX_PASSCLR);
    GX_SetZMode(GX_FALSE, GX_ALWAYS, GX_FALSE);
    Mtx44 p; guOrtho(p, 0, 480, 0, 640, 0, 10); GX_LoadProjectionMtx(p, GX_ORTHOGRAPHIC);
    Mtx m; guMtxIdentity(m); GX_LoadPosMtxImm(m, GX_PNMTX0);
#ifdef HW_RVL
    WPAD_Init(); 
#if defined SO_BOTOES
#elif defined JOGADORES || defined DOIS
    WPAD_SetDataFormat(WPAD_CHAN_ALL, WPAD_FMT_BTNS_ACC_IR);
#else
    WPAD_SetDataFormat(0, WPAD_FMT_BTNS_ACC_IR);
#endif
    WPAD_SetVRes(0, 640, 480);
#ifdef DOIS
    WPAD_SetVRes(1, 640, 480);
#endif
#else
    int abriu = vezes();
#endif
    u32 quadro = 0; int qual = 0;
    while (1) {
        u32 c = quadro / 4 & 4095;
        GXColor f = {(c >> 8 & 15) * 16 + 8, (c >> 4 & 15) * 16 + 8, (c & 15) * 16 + 8, 255};
        GX_SetCopyClear(f, GX_MAX_Z24); GX_InvVtxCache();
        GX_ClearVtxDesc(); GX_SetVtxDesc(GX_VA_POS, GX_DIRECT); GX_SetVtxDesc(GX_VA_CLR0, GX_DIRECT);
        quadrado(320, 240, 400, f.r, f.g, f.b);
        PAD_ScanPads();
        u16 b = PAD_ButtonsHeld(0); s8 x = PAD_StickX(0), y = PAD_StickY(0);
        int a = b & PAD_BUTTON_A, bb = b & PAD_BUTTON_B, dir = b & PAD_BUTTON_RIGHT || x > 40, cima = b & PAD_BUTTON_UP || y > 40;
#ifdef HW_RVL
        WPAD_ScanPads();
        WPADData *w = WPAD_Data(0); u32 h = WPAD_ButtonsHeld(0);
        a = a || h & WPAD_BUTTON_A; bb = bb || h & WPAD_BUTTON_B; dir = dir || h & WPAD_BUTTON_RIGHT; cima = cima || h & WPAD_BUTTON_UP;
        if (w->exp.type == WPAD_EXP_NUNCHUK) { dir = dir || w->exp.nunchuk.js.pos.x > 170; cima = cima || w->exp.nunchuk.js.pos.y > 170; }
        float g[3] = {w->gforce.x, w->gforce.y, w->gforce.z};
        for (int i = 0; i < 3; i++) { float v = 128 + g[i] * 60; u8 t = v < 0 ? 0 : v > 255 ? 255 : v; quadrado(240 + i * 80, 290, 28, t, t, t); }
#ifdef DOIS
        for (int j = 0; j < 2; j++) {
            WPADData *q = WPAD_Data(j); u32 tipo; int ha = WPAD_Probe(j, &tipo) == WPAD_ERR_NONE;
            /* o que veio no último pacote: força em vermelho, câmera em verde, extensão em azul */
            quadrado(60 + j * 60, 455, 22, q->data_present & WPAD_DATA_ACCEL ? 255 : 0, q->data_present & WPAD_DATA_IR ? 255 : 0, q->data_present & WPAD_DATA_EXPANSION ? 255 : 0);
            /* a biblioteca deste programa se perde quando dois Wii Remotes ligam no mesmo instante, e fica só nos botões: desliga cada um na sua vez, e o próximo botão o liga de novo */
            if (quadro % 240 == 90 + 120 * j && ha && !(q->data_present & WPAD_DATA_ACCEL)) WPAD_Disconnect(j);
            /* com o Nunchuk ligado depois da mira, a biblioteca lê a câmera do Wii Remote num formato e a deixa noutro, e o segundo ponto da barra sai do lugar: desliga e liga a mira de novo */
            static int nun[2];
            if (ha && q->exp.type == WPAD_EXP_NUNCHUK) { if (++nun[j] == 60) WPAD_SetDataFormat(j, WPAD_FMT_BTNS_ACC); else if (nun[j] == 120) WPAD_SetDataFormat(j, WPAD_FMT_BTNS_ACC_IR); }
            else { if (nun[j] >= 60 && nun[j] < 120) WPAD_SetDataFormat(j, WPAD_FMT_BTNS_ACC_IR); nun[j] = 0; }
#ifdef GIRO
            if (quadro % 240 == 30 + 120 * j && ha && q->data_present & WPAD_DATA_ACCEL && q->exp.type != EXP_MOTION_PLUS) WPAD_SetMotionPlus(j, 1);
#endif
            float y = 350 + j * 60, a[3] = {q->gforce.x, q->gforce.y, q->gforce.z}; int mp = ha && q->exp.type == EXP_MOTION_PLUS;
            int r[3] = {mp ? q->exp.mp.rx : 0, mp ? q->exp.mp.ry : 0, mp ? q->exp.mp.rz : 0};
#ifdef GIRO   /* o giro é um pulso de poucos quadros entre duas leituras da câmera: o quadrado guarda o maior por 60 quadros, para a foto da tela pegar */
            static int pico[2][3], desde[2][3], tem[2];
            tem[j] = mp ? tem[j] + 1 : 0;
            for (int i = 0; i < 3; i++) {
                if (tem[j] < 30 || quadro - desde[j][i] > 60 || abs(r[i] - 8063) > abs(pico[j][i] - 8063)) { pico[j][i] = r[i]; desde[j][i] = quadro; }
                r[i] = pico[j][i];
            }
#endif
            for (int i = 0; i < 3; i++) { float v = 128 + a[i] * 40; u8 t = v < 0 ? 0 : v > 255 ? 255 : v; quadrado(60 + i * 60, y, 24, t, ha ? t : 0, ha ? t : 0); }
            for (int i = 0; i < 3; i++) { float v = 128 + (r[i] - 8063) / 24.f; u8 t = v < 0 ? 0 : v > 255 ? 255 : v; quadrado(260 + i * 60, y, 24, mp ? t : 255, mp ? t : 0, t); }
            quadrado(460, y, 24, q->btns_h & WPAD_BUTTON_A ? 255 : 0, q->btns_h & WPAD_BUTTON_A ? 255 : 0, 0); quadrado(520, y, 24, q->btns_h & WPAD_BUTTON_B ? 255 : 0, q->btns_h & WPAD_BUTTON_B ? 255 : 0, 0);
        }
#endif
#ifdef DOIS
        { u32 t; int nu = WPAD_Probe(0, &t) == WPAD_ERR_NONE && w->exp.type == WPAD_EXP_NUNCHUK; quadrado(590, 290, 28, 255, nu ? 255 : 0, 0); }   /* amarelo: o jogo vê o Nunchuk; vermelho: não vê */
#endif
        if (w->ir.valid) quadrado(w->ir.x, w->ir.y, 16, 0, 200, 255);
#else
        { u8 t = abriu * 40 > 255 ? 255 : abriu * 40; quadrado(320, 290, 28, t, t, t); }
#endif
#ifdef JOGADORES
        /* a prova dos jogadores: cada quadrado é o botão A de um deles, do 1 ao 4 */
#ifdef HW_RVL
#define APERTA(i) (WPAD_ButtonsHeld(i) & WPAD_BUTTON_A)
#else
#define APERTA(i) (PAD_ButtonsHeld(i) & PAD_BUTTON_A)
#endif
#ifdef HW_RVL
        for (int i = 0; i < 4; i++) { u32 t; int ha = WPAD_Probe(i, &t) == WPAD_ERR_NONE; quadrado(200 + i * 80, 350, 16, ha ? 0 : 220, ha ? 220 : 0, 0); }   /* verde: o jogo vê este Wii Remote */
#endif
        a = APERTA(0); bb = APERTA(1); dir = APERTA(2); cima = APERTA(3);
#endif
#ifdef SAIDA
        if (quadro > 60 && (a || (SAIDA == 2 && quadro > 140))) sai(SAIDA);   /* a segunda sai sozinha: o controle que ela recebe não tem o mesmo A */
        if (quadro > 60 && bb) sai(3);
#endif
        liga(0, a); liga(1, bb); liga(2, dir); liga(3, cima);
#ifdef DOIS   /* os pontos crus da barra, como a câmera do Wii Remote os vê, e o giro que a biblioteca acha que o controle tem: servem para entender uma mira errada pela foto */
        for (int i = 0; i < 4; i++) if (w->ir.dot[i].visible) quadrado(w->ir.dot[i].rx * 640 / 1024, w->ir.dot[i].ry * 480 / 768, 5, 255, 255, i * 60);
        { int g = 128 + (int)(w->orient.roll * 127 / 180); quadrado(600, 40, 20, g < 0 ? 0 : g > 255 ? 255 : g, 0, w->ir.state * 60); }
#endif
        GX_DrawDone(); GX_SetColorUpdate(GX_TRUE); GX_CopyDisp(tela[qual], GX_TRUE); GX_DrawDone();
        VIDEO_SetNextFramebuffer(tela[qual]); VIDEO_Flush(); VIDEO_WaitVSync();
        qual ^= 1; quadro++;
    }
}
