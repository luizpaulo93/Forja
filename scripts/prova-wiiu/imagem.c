/* SPDX-License-Identifier: GPL-3.0-or-later
 * O terceiro programa de teste para o Wii U: faz o que os jogos fazem com uma sombra ou um ícone. Duas imagens de 1280 por 720 são feitas pela placa de vídeo uma vez
 * só, e outra vez no quadro 60, e daí em diante o programa só as mostra na TV, uma de cada vez. A laranja é copiada de outra (muda de tamanho com a resolução) e a
 * verde é só pintada. Se o motor perder uma delas, quando muda a resolução sozinho ou ao voltar ao ponto em que a pessoa parou, a tela fica preta na vez dela. Outra
 * imagem é pintada muitas vezes por quadro, para a placa de vídeo ter trabalho e a resolução mudar. */
#include <malloc.h>
#include <string.h>
#include <coreinit/cache.h>
#include <gx2/clear.h>
#include <gx2/display.h>
#include <gx2/mem.h>
#include <gx2/registers.h>
#include <gx2/surface.h>
#include <gx2/swap.h>
#include <whb/gfx.h>
#include <whb/proc.h>

static void cria(GX2ColorBuffer *b) {
    memset(b, 0, sizeof *b);
    b->surface.use = GX2_SURFACE_USE_TEXTURE | GX2_SURFACE_USE_COLOR_BUFFER | GX2_SURFACE_USE_TV;
    b->surface.dim = GX2_SURFACE_DIM_TEXTURE_2D;
    b->surface.width = 1280; b->surface.height = 720; b->surface.depth = 1; b->surface.mipLevels = 1;
    b->surface.format = GX2_SURFACE_FORMAT_UNORM_R8_G8_B8_A8;
    b->surface.aa = GX2_AA_MODE1X;
    b->surface.tileMode = GX2_TILE_MODE_DEFAULT;
    b->viewNumSlices = 1;
    GX2CalcSurfaceSizeAndAlignment(&b->surface);
    GX2InitColorBufferRegs(b);
    b->surface.image = memalign(b->surface.alignment, b->surface.imageSize);
    memset(b->surface.image, 0, b->surface.imageSize);
    GX2Invalidate(GX2_INVALIDATE_MODE_CPU | GX2_INVALIDATE_MODE_COLOR_BUFFER, b->surface.image, b->surface.imageSize);
}

int main(int argc, char **argv) {
    (void)argc; (void)argv;
    WHBProcInit();
    WHBGfxInit();
    static GX2ColorBuffer origem, copiada, pintada, trabalho;
    cria(&origem); cria(&copiada); cria(&pintada); cria(&trabalho);
    uint32_t quadro = 0;
    while (WHBProcIsRunning()) {
        WHBGfxBeginRender();
        if (quadro == 0 || quadro == 60) {
            GX2ClearColor(&origem, 1, quadro ? .5f : 1, 0, 1);
            GX2CopySurface(&origem.surface, 0, 0, &copiada.surface, 0, 0);
            GX2ClearColor(&origem, 0, 0, 0, 1);
            GX2ClearColor(&pintada, 0, 1, quadro ? .5f : 1, 1);
        }
        for (int i = 0; i < 24; i++) GX2ClearColor(&trabalho, i / 24.f, (quadro & 63) / 64.f, 0, 1);
        WHBGfxBeginRenderTV(); WHBGfxClearColor(0, 0, 0, 1); WHBGfxFinishRenderTV();
        GX2CopyColorBufferToScanBuffer(quadro / 75 % 2 ? &pintada : &copiada, GX2_SCAN_TARGET_TV);
        WHBGfxBeginRenderDRC(); WHBGfxClearColor(0, 0, 0, 1); WHBGfxFinishRenderDRC();
        WHBGfxFinishRender();
        quadro++;
    }
    WHBGfxShutdown();
    WHBProcShutdown();
    return 0;
}
