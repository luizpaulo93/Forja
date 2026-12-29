// SPDX-License-Identifier: GPL-3.0-or-later
// A imagem: o quadro do núcleo vira textura, passa pelo filtro escolhido e vai para a tela na proporção pedida (OpenGL ES 3).
#pragma once
#include <EGL/egl.h>
#include <GLES3/gl3.h>
#include <android/native_window.h>
#include <string>
#include <vector>
#include "liso.h"
#include "nucleo.h"

struct Imagem {
    // proporcao: 0 a do console, >0 largura/altura, -1 a tela inteira. inteira: só múltiplos exatos do pixel. filtro: 0 nítido, 1 suave, 2 pixels exatos,
    // 3 desenho liso, 4 televisão, 5 bem liso. lados: 0 pretos, 1 com a imagem desfocada. alto: em pé, a imagem no alto da tela
    float proporcao = 0; int inteira = 0, filtro = 0, lados = 0; float corte = 0, brilho = 1, cor = 1, linhas = 0.35f; int alto = 0;
};

class TelaGL {
public:
    std::string abre(ANativeWindow* w);
    void fechaJanela();
    void fecha();
    bool pronta() const { return sup != EGL_NO_SURFACE; }
    void desenha(const Quadro& q, float propDoNucleo, const Imagem& im);
    // O lado do núcleo que desenha na placa: um contexto só dele, que divide as texturas com o da tela
    bool aceita(retro_hw_render_callback* c);
    std::string abreNucleo(unsigned larg, unsigned alt, bool profundidade, bool estencil, bool debaixo);
    void entraNoNucleo(unsigned larg, unsigned alt);       // o contexto dele, com lugar para um quadro deste tamanho
    std::vector<uint32_t> foto(const Quadro& q, unsigned& larg, unsigned& alt);
    int largura = 0, altura = 0;
    float ret[4] = {0, 0, 1, 1};     // onde o jogo ficou, em fração da tela: x, y, larg, alt (o toque do mouse usa)
private:
    void refaz(const Quadro& q);
    std::string inicia();
    void lugar(unsigned larg, unsigned alt);
    static uintptr_t fboDoNucleo();
    EGLContext ctxN = EGL_NO_CONTEXT; EGLSurface supN = EGL_NO_SURFACE; GLuint fboN = 0, texN = 0, prof = 0; unsigned nw = 0, nh = 0; bool querProf = false, querEst = false, debaixo = false; GLsync cerca = nullptr;
    GLuint programa(const char* fs);
    void passe(GLuint prog, GLuint tex, float tw, float th);
    EGLDisplay dpy = EGL_NO_DISPLAY; EGLContext ctx = EGL_NO_CONTEXT; EGLSurface sup = EGL_NO_SURFACE; EGLConfig cfg = nullptr;
    GLuint pFinal = 0, pFundo = 0, tex = 0, texLiso = 0, fbo = 0, vao = 0;
    unsigned tw = 0, th = 0; unsigned lw = 0, lh = 0; uint64_t visto = ~0ull, lisoN = ~0ull; int lisoFator = 0; Liso liso;
};
