#include "rsx.h"
#include "ppu.h"
#include <condition_variable>
#include <thread>
#include <unistd.h>

Rsx R;
static std::thread th; static std::atomic<bool> ligada{false};

u32 rsx_endereco(u32 onde, u32 d) {
    if (!onde) return R.local + (d & 0x0FFFFFFF);
    u32 mb = d >> 20; if (mb < 3072 && R.io_ea[mb] != 0xFFFF) return (u32)R.io_ea[mb] << 20 | (d & 0xFFFFF);
    throw Falha{"o vídeo leu um endereço que o programa não ligou (" + std::to_string(d) + ")"};
}
static u32 contexto(u32 h) { return h == 0xFEED0001 || h == 0xFE000000 + 0x1 || h == 0x66616661 ? 1 : 0; }

// ---- cópias ----
static void copia_memoria() {
    u32 so = REG(0x230C), dst = REG(0x2310); s32 ps = REG(0x2314), pd = REG(0x2318); u32 l = REG(0x231C), n = REG(0x2320); if (!l || !n) return;
    u32 cs = contexto(REG(0x2184)), cd = contexto(REG(0x2188));
    for (u32 y = 0; y < n; y++) memmove(M + rsx_endereco(cd, dst + y * pd), M + rsx_endereco(cs, so + y * ps), l);
}
static void dados_no_fluxo(u32 i, u32 v) {   // 0xA400 em diante
    u32 fmt = REG(0x6300), passo = REG(0x6304) >> 16, d = REG(0x630C), p = REG(0xA304), bpp = fmt == 4 ? 2 : 4;
    u32 x = (p & 0xFFFF) * bpp + i * 4, y = p >> 16;
    w32(rsx_endereco(contexto(REG(0x6188)), d + y * passo + x), v);
}
static u32 para_argb(u32 a, u32 f) {
    switch (f) {
        case 1: { u32 v = r16(a); return (v & 0x8000 ? 0xFF000000 : 0) | (v >> 10 & 31) * 255 / 31 << 16 | (v >> 5 & 31) * 255 / 31 << 8 | (v & 31) * 255 / 31; }
        case 7: { u32 v = r16(a); return 0xFF000000 | (v >> 11) * 255 / 31 << 16 | (v >> 5 & 63) * 255 / 63 << 8 | (v & 31) * 255 / 31; }
        default: return r32(a);
    }
}
static void imagem_escalada() {   // 0xC30x e 0xC40x: copia com escala
    u32 f = REG(0xC300), clip = REG(0xC308), clipt = REG(0xC30C), sai = REG(0xC310), sait = REG(0xC314); s32 dx = REG(0xC318), dy = REG(0xC31C);
    u32 ent = REG(0xC400), pc = REG(0xC404), so = REG(0xC408), ponto = REG(0xC40C), passo = pc & 0xFFFF; bool linear = pc >> 24 & 1;
    u32 df = REG(0x6300), dp = REG(0x6304) >> 16, dd = REG(0x630C), cs = contexto(REG(0xC184)), cd = contexto(REG(0x6188));
    u32 bs = f == 1 || f == 7 || f == 2 ? 2 : 4, bd = df == 4 ? 2 : 4; s32 iw = ent & 0xFFFF, ih = ent >> 16;
    s32 x0 = (s16)(sai & 0xFFFF), y0 = (s16)(sai >> 16), w = sait & 0xFFFF, h = sait >> 16, cx = (s16)(clip & 0xFFFF), cy = (s16)(clip >> 16), cw = clipt & 0xFFFF, ch = clipt >> 16;
    s64 u0 = (s64)(ponto & 0xFFFF) << 16, v0 = (s64)(ponto >> 16) << 16;   // 12.4 -> 12.20
    for (s32 y = std::max(y0, cy); y < std::min(y0 + h, cy + ch); y++) {
        s32 sy = (s32)((v0 + (s64)(y - y0) * dy) >> 20); sy = std::min(std::max(sy, 0), ih - 1); u32 lo = so + sy * passo, ld = dd + y * dp;
        if (!linear && dx == 1 << 20 && bs == 4 && bd == 4) { s32 x = std::max(x0, cx), n = std::min(x0 + w, cx + cw) - x; if (n > 0) memmove(M + rsx_endereco(cd, ld + x * 4), M + rsx_endereco(cs, lo + ((u32)(u0 >> 20) + x - x0) * 4), n * 4); continue; }
        for (s32 x = std::max(x0, cx); x < std::min(x0 + w, cx + cw); x++) {
            s32 sx = (s32)((u0 + (s64)(x - x0) * dx) >> 20); sx = std::min(std::max(sx, 0), iw - 1);
            u32 v = para_argb(rsx_endereco(cs, lo + sx * bs), f), a = rsx_endereco(cd, ld + x * bd);
            if (bd == 2) w16(a, (v >> 8 & 0xF800) | (v >> 5 & 0x7E0) | (v >> 3 & 31)); else w32(a, v);
        }
    }
}

static void metodo(u32 m, u32 v) {
    REG(m) = v;
    switch (m) {
        case 0x0050: aw32(R.ctrl + 8, v); return;
        case 0x0068: { u32 a = R.labels + (REG(0x64) & 0xFFFF), n = 0; while (ar32(a) != v) { if (parando || !ligada) throw SaiThread{0}; if (++n < 200) std::this_thread::yield(); else usleep(50); } return; }
        case 0x006C: aw32(R.labels + (REG(0x64) & 0xFFFF), v); return;
        case 0x1D70: aw32(R.labels + (REG(0x1D6C) & 0xFFF0), (v & 0xFF00FF00) | (v & 0xFF) << 16 | (v >> 16 & 0xFF)); return;
        case 0x1D74: aw32(R.labels + (REG(0x1D6C) & 0xFFF0), v); return;
        case 0x1800: { u32 a = R.labels + 0x1400 + (v & 0xFFFFF0); if ((v & 0xFFFFFF) < 0x8000) { w64(a, agora_us() * 1000); w32(a + 8, 0); w32(a + 12, 0); } return; }
        case 0x1D94: rsx_limpa(v); return;
        case 0x1E9C: R.vp_pos = v; R.vp_sub = 0; return;
        case 0x1EFC: return;
        case 0x1808:
            if (v) { R.primitiva = v; R.faixas.clear(); R.soltos.clear(); R.imediatos.clear(); }
            else if (R.primitiva) { rsx_desenha(); R.primitiva = 0; R.desenhos++; }
            return;
        case 0x1814: R.faixas.push_back({v & 0xFFFFFF, (v >> 24) + 1, false}); return;
        case 0x1824: R.faixas.push_back({v & 0xFFFFFF, (v >> 24) + 1, true}); return;
        case 0x1818: R.soltos.push_back(v); return;
        case 0x2328: copia_memoria(); return;
        case 0xC40C: imagem_escalada(); return;
        case 0xE920: rsx_flip(v); return;
    }
    if (m >= 0x0B80 && m < 0x0C00) { if (R.vp_pos < 544) R.vp[R.vp_pos][R.vp_sub] = v; if (++R.vp_sub == 4) { R.vp_sub = 0; R.vp_pos++; } return; }
    if (m >= 0x1F00 && m < 0x1F80) { u32 i = (m - 0x1F00) >> 2, r = REG(0x1EFC) + (i >> 2); if (r < 544) memcpy(&R.vc[r][i & 3], &v, 4); return; }
    if (m >= 0xA400 && m < 0xC000) { dados_no_fluxo((m - 0xA400) >> 2, v); return; }
    auto solta = [&](u32 at) { if (at == 0 && R.primitiva) { std::vector<float> t(64); memcpy(t.data(), R.atual, 256); R.imediatos.push_back(std::move(t)); } };
    auto f = [&] { float x; memcpy(&x, &v, 4); return x; };
    if (m >= 0x1C00 && m < 0x1D00) { u32 i = (m - 0x1C00) >> 2; R.atual[i >> 2][i & 3] = f(); if ((i & 3) == 3) solta(i >> 2); return; }
    if (m >= 0x1500 && m < 0x1600) { u32 i = (m - 0x1500) >> 2; R.atual[i >> 2][i & 3] = f(); if ((i & 3) == 2) { R.atual[i >> 2][3] = 1; solta(i >> 2); } return; }
    if (m >= 0x1880 && m < 0x1900) { u32 i = (m - 0x1880) >> 2; R.atual[i >> 1][i & 1] = f(); if (i & 1) { R.atual[i >> 1][2] = 0; R.atual[i >> 1][3] = 1; solta(i >> 1); } return; }
    if (m >= 0x1940 && m < 0x1980) { u32 i = (m - 0x1940) >> 2; for (int k = 0; k < 4; k++) R.atual[i][k] = (v >> 8 * k & 255) / 255.f; solta(i); return; }
}

static void fila() {
    u32 volta = 0; int parada = 0;
    auto le = [&](u32 d) { return r32(rsx_endereco(1, d)); };
    try {
        while (ligada && !parando) {
            u32 get = ar32(R.ctrl + 4), put = ar32(R.ctrl);
            if (get == put) { if (++parada < 300) std::this_thread::yield(); else usleep(100); continue; }
            u32 c = le(get);
            if (c == 0) { aw32(R.ctrl + 4, get + 4); continue; }
            if ((c & 0xE0000003) == 0x20000000) { u32 p = c & 0x1FFFFFFC; if (p == get) { usleep(50); continue; } aw32(R.ctrl + 4, p); parada = 0; continue; }
            if ((c & 3) == 1) { u32 p = c & ~3u; if (p == get) { usleep(50); continue; } aw32(R.ctrl + 4, p); parada = 0; continue; }
            if ((c & 3) == 2) { volta = get + 4; aw32(R.ctrl + 4, c & ~3u); continue; }
            if (c == 0x00020000) { aw32(R.ctrl + 4, volta); continue; }
            parada = 0;
            u32 n = c >> 18 & 0x7FF, m = c & 0xFFFC; bool fixo = c & 0x40000000;
            if (c & 0xA0030003) { char s[80]; snprintf(s, sizeof s, "comando de vídeo desconhecido 0x%08x em 0x%x", c, get); throw Falha{s}; }
            for (u32 i = 0; i < n; i++) metodo(fixo ? m : (m + i * 4) & 0xFFFC, le(get + 4 + i * 4));
            aw32(R.ctrl + 4, get + 4 + n * 4);
        }
    } catch (SaiThread&) {}
    catch (Falha& f) { extern std::string ultimo_erro; extern void para_tudo(); if (ultimo_erro.empty()) ultimo_erro = f.texto; registra("vídeo: %s", f.texto.c_str()); para_tudo(); }
}
void rsx_liga() { if (ligada.exchange(true)) return; th = std::thread(fila); }
void rsx_desliga() { ligada = false; if (th.joinable()) th.join(); }

// ---- grupo de trabalho para o desenho ----
static std::mutex mt; static std::condition_variable cvt, cvf; static const std::function<void(int)>* tarefa; static int prox, total, abertos_; static u64 geracao; static bool criado = false;
static void operario() {
    u64 vista = 0; std::unique_lock<std::mutex> l(mt);
    for (;;) {
        cvt.wait(l, [&] { return geracao != vista; }); vista = geracao;
        while (prox < total) { int i = prox++; auto* f = tarefa; l.unlock(); (*f)(i); l.lock(); if (--abertos_ == 0) cvf.notify_all(); }
    }
}
void trabalho_paralelo(int n, const std::function<void(int)>& f) {
    if (n <= 1) { if (n) f(0); return; }
    std::unique_lock<std::mutex> l(mt);
    if (!criado) { criado = true; int q = std::max(1u, std::thread::hardware_concurrency()) - 1; for (int i = 0; i < std::min(q, 7); i++) std::thread(operario).detach(); }
    tarefa = &f; prox = 0; total = n; abertos_ = n; geracao++; cvt.notify_all();
    while (prox < total) { int i = prox++; l.unlock(); f(i); l.lock(); --abertos_; }
    cvf.wait(l, [&] { return abertos_ == 0; });
}
