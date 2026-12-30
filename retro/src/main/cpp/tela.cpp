// SPDX-License-Identifier: GPL-3.0-or-later
#include <android/log.h>
#include "tela.h"
#include <algorithm>
#include <cmath>

static const char* VS = R"(#version 300 es
uniform vec4 onde; uniform vec4 parte; out vec2 uv;
void main(){ vec2 p=vec2(gl_VertexID&1,gl_VertexID>>1); uv=parte.xy+p*parte.zw; gl_Position=vec4(onde.xy+p*onde.zw,0,1); })";

// O filtro final. "Nítido" amplia por um múltiplo inteiro e só mistura a borda de cada pixel: sem borrão e sem pixels de tamanhos diferentes
static const char* FINAL = R"(#version 300 es
precision highp float;
uniform sampler2D t; uniform vec2 tam, escala; uniform int modo; uniform vec3 aj; in vec2 uv; out vec4 o;
vec3 le(vec2 p){ return texture(t,p).rgb; }
vec3 nitido(vec2 u){ vec2 p=u*tam, m=floor(p-.5)+.5, f=p-m, e=max(escala,vec2(1.)); f=clamp((f-.5)*e+.5,0.,1.); return le((m+f)/tam); }
void main(){
  vec3 c;
  if(modo==2) c=texelFetch(t,ivec2(clamp(uv*tam,vec2(0.),tam-1.)),0).rgb;
  else if(modo==1) c=le(uv);
  else if(modo==5){ vec2 r=.4*escala/tam; c=le(uv)*.28+(le(uv+vec2(r.x,0.))+le(uv-vec2(r.x,0.))+le(uv+vec2(0.,r.y))+le(uv-vec2(0.,r.y)))*.12+(le(uv+r)+le(uv-r)+le(uv+vec2(r.x,-r.y))+le(uv+vec2(-r.x,r.y)))*.06; }   // bem liso: escala aqui é quantos pontos tem um pixel do console
  else if(modo==4){
    vec2 p=uv*tam; float fx=1./tam.x;
    vec3 a=nitido(vec2(uv.x,(floor(p.y)+.5)/tam.y));
    a=a*.7+(le(vec2(uv.x-fx*.6,(floor(p.y)+.5)/tam.y))+le(vec2(uv.x+fx*.6,(floor(p.y)+.5)/tam.y)))*.15;   // o feixe espalha para os lados
    float d=abs(fract(p.y)-.5)*2., l=dot(a,vec3(.299,.587,.114));
    float forca=aj.z*smoothstep(1.5,3.,escala.y);                                                          // sem pixels para a linha, sem linha
    a*=1.-forca*pow(d,mix(1.6,3.2,l));
    int k=int(mod(gl_FragCoord.x,3.)); vec3 m=k==0?vec3(1.,.86,.86):k==1?vec3(.86,1.,.86):vec3(.86,.86,1.);
    c=a*mix(vec3(1.),m,min(1.,forca*1.6))*(1.+forca*.55);
  } else c=nitido(uv);
  float l=dot(c,vec3(.2126,.7152,.0722)); c=mix(vec3(l),c,aj.y)*aj.x;
  o=vec4(clamp(c,0.,1.),1.);
})";

static const char* FUNDO = R"(#version 300 es
precision mediump float;
uniform sampler2D t; uniform vec2 tam; in vec2 uv; out vec4 o;
void main(){ vec3 s=vec3(0.); for(int y=-3;y<=3;y++) for(int x=-3;x<=3;x++) s+=texture(t,clamp(uv+vec2(x,y)*vec2(.018,.022)*tam,vec2(0.),tam*.997)).rgb; o=vec4(s/49.*.42,1.); })";

GLuint TelaGL::programa(const char* fs) {
    auto comp = [](GLenum t, const char* s) { GLuint h = glCreateShader(t); glShaderSource(h, 1, &s, nullptr); glCompileShader(h); GLint ok; glGetShaderiv(h, GL_COMPILE_STATUS, &ok);
        if (!ok) { char b[512]; glGetShaderInfoLog(h, 512, nullptr, b); Nucleo::registro(RETRO_LOG_ERROR, "shader: %s", b); } return h; };
    GLuint p = glCreateProgram(), v = comp(GL_VERTEX_SHADER, VS), f = comp(GL_FRAGMENT_SHADER, fs);
    glAttachShader(p, v); glAttachShader(p, f); glLinkProgram(p); glDeleteShader(v); glDeleteShader(f);
    return p;
}

static TelaGL* aTela = nullptr;

std::string TelaGL::inicia() {
    if (dpy != EGL_NO_DISPLAY) return "";
    dpy = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (!eglInitialize(dpy, nullptr, nullptr)) return "o vídeo (EGL) não iniciou";
    const EGLint a[] = {EGL_RENDERABLE_TYPE, 0x40, EGL_SURFACE_TYPE, EGL_WINDOW_BIT | EGL_PBUFFER_BIT, EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_NONE};
    EGLint n = 0;
    if (!eglChooseConfig(dpy, a, &cfg, 1, &n) || !n) return "sem modo de vídeo OpenGL ES 3";
    const EGLint c[] = {EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE};
    ctx = eglCreateContext(dpy, cfg, EGL_NO_CONTEXT, c);
    return ctx == EGL_NO_CONTEXT ? "o OpenGL ES 3 não iniciou" : "";
}

// ---- O núcleo que desenha na placa ----

uintptr_t TelaGL::fboDoNucleo() { return aTela ? aTela->fboN : 0; }

bool TelaGL::aceita(retro_hw_render_callback* c) {
    if (c->context_type != RETRO_HW_CONTEXT_OPENGLES3 && c->context_type != RETRO_HW_CONTEXT_OPENGLES2 && c->context_type != RETRO_HW_CONTEXT_OPENGLES_VERSION) return false;
    c->get_current_framebuffer = fboDoNucleo;
    c->get_proc_address = [](const char* n) {
        auto p = reinterpret_cast<retro_proc_address_t>(eglGetProcAddress(n));
        if (!p) __android_log_print(ANDROID_LOG_INFO, "ForjaRetro", "a placa não tem %s", n);
        return p;
    };
    return true;
}

std::string TelaGL::abreNucleo(unsigned larg, unsigned alt, bool profundidade, bool estencil, bool embaixo) {
    std::string e = inicia();
    if (!e.empty()) return e;
    aTela = this; querProf = profundidade; querEst = estencil; debaixo = embaixo;
    const EGLint c[] = {EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE}, p[] = {EGL_WIDTH, 8, EGL_HEIGHT, 8, EGL_NONE};
    ctxN = eglCreateContext(dpy, cfg, ctx, c);
    supN = eglCreatePbufferSurface(dpy, cfg, p);
    if (ctxN == EGL_NO_CONTEXT || supN == EGL_NO_SURFACE || !eglMakeCurrent(dpy, supN, supN, ctxN)) return "o vídeo do núcleo não iniciou";
    Nucleo::registro(RETRO_LOG_INFO, "vídeo: %s, %s", (const char*) glGetString(GL_RENDERER), (const char*) glGetString(GL_VERSION));
    lugar(larg, alt);
    return fboN ? "" : "a placa de vídeo recusou o tamanho da imagem";
}

void TelaGL::lugar(unsigned larg, unsigned alt) {
    if (fboN && larg <= nw && alt <= nh) return;
    nw = std::max(nw, larg); nh = std::max(nh, alt);
    if (!fboN) { glGenFramebuffers(1, &fboN); glGenTextures(1, &texN); glGenRenderbuffers(1, &prof); }
    GLint t = 0; glGetIntegerv(GL_TEXTURE_BINDING_2D, &t);
    glBindTexture(GL_TEXTURE_2D, texN);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, (GLsizei) nw, (GLsizei) nh, 0, GL_RGBA, GL_UNSIGNED_BYTE, nullptr);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    glBindTexture(GL_TEXTURE_2D, (GLuint) t);
    GLint f = 0; glGetIntegerv(GL_FRAMEBUFFER_BINDING, &f);
    glBindFramebuffer(GL_FRAMEBUFFER, fboN);
    glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texN, 0);
    if (querProf || querEst) {
        glBindRenderbuffer(GL_RENDERBUFFER, prof);
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH24_STENCIL8, (GLsizei) nw, (GLsizei) nh);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_STENCIL_ATTACHMENT, GL_RENDERBUFFER, prof);
    }
    if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) Nucleo::registro(RETRO_LOG_ERROR, "vídeo do núcleo incompleto em %ux%u", nw, nh);
    glClearColor(0, 0, 0, 1); glClear(GL_COLOR_BUFFER_BIT);
    glBindFramebuffer(GL_FRAMEBUFFER, (GLuint) f);
}

void TelaGL::entraNoNucleo(unsigned larg, unsigned alt) {
    if (ctxN == EGL_NO_CONTEXT) return;
    if (eglGetCurrentContext() != ctxN) eglMakeCurrent(dpy, supN, supN, ctxN);
    lugar(larg, alt);
}

std::vector<uint32_t> TelaGL::foto(const Quadro& q, unsigned& larg, unsigned& alt) {
    std::vector<uint32_t> v;
    larg = q.larg; alt = q.alt;
    if (!q.placa) return q.px;
    if (!larg || ctxN == EGL_NO_CONTEXT) return v;
    entraNoNucleo(larg, alt);
    GLint f = 0; glGetIntegerv(GL_FRAMEBUFFER_BINDING, &f);
    glBindFramebuffer(GL_FRAMEBUFFER, fboN);
    // uma imagem muito maior que a da foto é diminuída na própria placa: ler 13 milhões de pontos de volta pararia o jogo um instante
    GLuint fp = 0, tp = 0;
    if (alt > 1000) {
        unsigned w = larg * 540 / alt, h = 540;
        GLint t = 0; glGetIntegerv(GL_TEXTURE_BINDING_2D, &t);
        GLboolean corta = glIsEnabled(GL_SCISSOR_TEST); glDisable(GL_SCISSOR_TEST);
        glGenTextures(1, &tp); glBindTexture(GL_TEXTURE_2D, tp); glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA8, (GLsizei) w, (GLsizei) h); glBindTexture(GL_TEXTURE_2D, (GLuint) t);
        glGenFramebuffers(1, &fp); glBindFramebuffer(GL_FRAMEBUFFER, fp); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tp, 0);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, fboN);
        glBlitFramebuffer(0, 0, (GLint) larg, (GLint) alt, 0, 0, (GLint) w, (GLint) h, GL_COLOR_BUFFER_BIT, GL_LINEAR);
        glBindFramebuffer(GL_FRAMEBUFFER, fp);
        if (corta) glEnable(GL_SCISSOR_TEST);
        larg = w; alt = h;
    }
    std::vector<uint32_t> b((size_t) larg * alt);
    glPixelStorei(GL_PACK_ALIGNMENT, 4);
    glReadPixels(0, 0, (GLsizei) larg, (GLsizei) alt, GL_RGBA, GL_UNSIGNED_BYTE, b.data());
    glBindFramebuffer(GL_FRAMEBUFFER, (GLuint) f);
    if (fp) { glDeleteFramebuffers(1, &fp); glDeleteTextures(1, &tp); }
    if (!debaixo) return b;
    v.resize(b.size());
    for (unsigned y = 0; y < alt; y++) std::copy(b.begin() + (size_t) (alt - 1 - y) * larg, b.begin() + (size_t) (alt - y) * larg, v.begin() + (size_t) y * larg);
    return v;
}

std::string TelaGL::abre(ANativeWindow* w) {
    std::string e = inicia();
    if (!e.empty()) return e;
    fechaJanela();
    sup = eglCreateWindowSurface(dpy, cfg, w, nullptr);
    if (sup == EGL_NO_SURFACE || !eglMakeCurrent(dpy, sup, sup, ctx)) { sup = EGL_NO_SURFACE; return "a janela do jogo não abriu"; }
    eglSwapInterval(dpy, 1);
    if (!pFinal) {
        pFinal = programa(FINAL); pFundo = programa(FUNDO);
        glGenTextures(1, &tex); glGenTextures(1, &texLiso); glGenFramebuffers(1, &fbo); glGenVertexArrays(1, &vao);
        glBindVertexArray(vao);
        tw = th = lw = lh = 0; lisoN = ~0ull;
    }
    visto = ~0ull;
    return "";
}

void TelaGL::fechaJanela() {
    if (sup == EGL_NO_SURFACE) return;
    eglMakeCurrent(dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    eglDestroySurface(dpy, sup);
    sup = EGL_NO_SURFACE;
}

void TelaGL::fecha() {
    fechaJanela();
    if (dpy == EGL_NO_DISPLAY) return;
    eglMakeCurrent(dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    if (supN != EGL_NO_SURFACE) { eglDestroySurface(dpy, supN); supN = EGL_NO_SURFACE; }
    if (ctxN != EGL_NO_CONTEXT) { eglDestroyContext(dpy, ctxN); ctxN = EGL_NO_CONTEXT; }
    fboN = texN = prof = 0; nw = nh = 0; aTela = nullptr;
    if (ctx != EGL_NO_CONTEXT) eglDestroyContext(dpy, ctx);
    eglTerminate(dpy);
    dpy = EGL_NO_DISPLAY; ctx = EGL_NO_CONTEXT; pFinal = 0;
}

static void textura(GLuint t, GLint f) {
    glBindTexture(GL_TEXTURE_2D, t);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, f); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, f);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
}

void TelaGL::refaz(const Quadro& q) {
    if (visto == q.n) return;
    visto = q.n;
    if (q.placa) { tw = q.larg; th = q.alt; return; }
    textura(tex, GL_LINEAR);
    glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
    if (q.larg != tw || q.alt != th) { glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, q.larg, q.alt, 0, GL_RGBA, GL_UNSIGNED_BYTE, q.px.data()); tw = q.larg; th = q.alt; }
    else glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, q.larg, q.alt, GL_RGBA, GL_UNSIGNED_BYTE, q.px.data());
}

static void onde(GLuint p, float x, float y, float w, float h, float u, float v, float uw, float vh) {
    glUseProgram(p);
    glUniform4f(glGetUniformLocation(p, "onde"), x, y, w, h);
    glUniform4f(glGetUniformLocation(p, "parte"), u, v, uw, vh);
}

void TelaGL::desenha(const Quadro& q, float propNucleo, const Imagem& im) {
    if (!pronta()) return;
    if (ctxN != EGL_NO_CONTEXT) {
        if (q.placa && eglGetCurrentContext() == ctxN) { if (cerca) glDeleteSync(cerca); cerca = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0); glFlush(); }
        eglMakeCurrent(dpy, sup, sup, ctx);
        if (cerca) glWaitSync(cerca, 0, GL_TIMEOUT_IGNORED);
    }
    EGLint W = 0, H = 0;
    eglQuerySurface(dpy, sup, EGL_WIDTH, &W); eglQuerySurface(dpy, sup, EGL_HEIGHT, &H);
    largura = W; altura = H;
    if (!q.larg || W < 1 || H < 1) { glClearColor(0, 0, 0, 1); glClear(GL_COLOR_BUFFER_BIT); eglSwapBuffers(dpy, sup); return; }
    refaz(q);
    GLuint fonte = q.placa ? texN : tex; float fw = tw, fh = th;
    float uw = q.placa ? (float) tw / nw : 1, uh = q.placa ? (float) th / nh : 1;      // o quadro ocupa só um canto da textura do núcleo
    bool vira = q.placa && debaixo;
    bool feito = false;
    if ((im.filtro == 3 || im.filtro == 5) && !q.placa) {
        int fator = im.filtro == 5 ? 6 : 4;
        if (lisoN != q.n || std::abs(lisoFator) != fator) {
            lisoN = q.n; lisoFator = liso.faz(q.px.data(), q.larg, q.alt, fator) ? fator : -fator;
            if (lisoFator > 0) {
                textura(texLiso, GL_LINEAR);
                if (lw != liso.larg || lh != liso.alt) { glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, liso.larg, liso.alt, 0, GL_RGBA, GL_UNSIGNED_BYTE, liso.px.data()); lw = liso.larg; lh = liso.alt; }
                else glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, lw, lh, GL_RGBA, GL_UNSIGNED_BYTE, liso.px.data());
            }
        }
        if (lisoFator > 0) { fonte = texLiso; fw = lw; fh = lh; feito = true; }
    }
    // o retângulo do jogo
    float c = im.corte, prop = im.proporcao > 0 ? im.proporcao : im.proporcao < 0 ? (float) W / H : propNucleo;
    float w = W, h = W / prop;
    if (h > H) { h = H; w = H * prop; }
    if (im.inteira && im.proporcao >= 0) {
        float base = q.placa ? 240 : th > 300 ? th / std::round(th / 224.f) : th;    // com o Mode 7 em alta, a conta é pelas linhas do console
        base *= 1 - 2 * c;
        float k = std::floor(h / base);
        if (k >= 1) { h = base * k; w = std::round(h * prop); }
    }
    w = std::min(std::round(w), (float) W); h = std::min(std::round(h), (float) H);
    float x = std::floor((W - w) / 2), y = im.alto && H > W ? std::floor(H * 0.06f) : std::floor((H - h) / 2);
    if (y + h > H) y = H - h;
    ret[0] = x / W; ret[1] = y / H; ret[2] = w / W; ret[3] = h / H;
    glViewport(0, 0, W, H);
    glClearColor(0, 0, 0, 1); glClear(GL_COLOR_BUFFER_BIT);
    if (im.lados == 1 && (w < W - 2 || h < H - 2)) {
        onde(pFundo, -1, 1, 2, -2, .06f * uw, (vira ? .94f : .06f) * uh, .88f * uw, (vira ? -.88f : .88f) * uh);
        glUniform2f(glGetUniformLocation(pFundo, "tam"), uw, uh);
        glBindTexture(GL_TEXTURE_2D, q.placa ? texN : tex);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    }
    onde(pFinal, x / W * 2 - 1, 1 - y / H * 2, w / W * 2, -h / H * 2, c * uw, (vira ? 1 - c : c) * uh, (1 - 2 * c) * uw, (vira ? 2 * c - 1 : 1 - 2 * c) * uh);
    glUniform2f(glGetUniformLocation(pFinal, "tam"), q.placa ? nw : fw, q.placa ? nh : fh);
    glUniform2f(glGetUniformLocation(pFinal, "escala"), feito && im.filtro == 5 ? liso.pixel : w / (fw * (1 - 2 * c)), feito && im.filtro == 5 ? liso.pixel : h / (fh * (1 - 2 * c)));
    glUniform1i(glGetUniformLocation(pFinal, "modo"), feito ? (im.filtro == 5 ? 5 : 1) : im.filtro == 3 || im.filtro == 5 ? 0 : im.filtro);
    glUniform3f(glGetUniformLocation(pFinal, "aj"), im.brilho, im.cor, im.linhas);
    glBindTexture(GL_TEXTURE_2D, fonte);
    glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    eglSwapBuffers(dpy, sup);
}
