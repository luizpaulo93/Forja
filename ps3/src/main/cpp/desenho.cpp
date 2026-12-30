// Desenho pelo processador: programa de vértice, montagem, preenchimento, programa de fragmento, mistura.
// Lento perto de uma placa de vídeo, mas fiel, igual em todo aparelho e a referência para o desenho em Vulkan.
#include "rsx.h"
#include "ppu.h"
#include <cmath>
#include <unordered_map>

typedef float f4 __attribute__((ext_vector_type(4)));
typedef int i4 __attribute__((ext_vector_type(4)));
static inline f4 se(i4 m, f4 a, f4 b) { return (f4)(((i4)a & m) | ((i4)b & ~m)); }
static inline f4 mn(f4 a, f4 b) { return se(a < b, a, b); }
static inline f4 mx(f4 a, f4 b) { return se(a > b, a, b); }
static inline f4 ab(f4 a) { return (f4)((i4)a & 0x7FFFFFFF); }
template <class F> static inline f4 cada(f4 a, F f) { return (f4){f(a[0]), f(a[1]), f(a[2]), f(a[3])}; }
static inline float meio(u16 h) {
    u32 s = (h & 0x8000u) << 16, e = h >> 10 & 31, m = h & 1023; if (!e) return (s ? -1.f : 1.f) * m * 0x1p-24f;
    u32 v = e == 31 ? s | 0x7F800000 | m << 13 : s | (e + 112) << 23 | m << 13; float f; memcpy(&f, &v, 4); return f;
}
static inline u16 para_meio(float f) {
    u32 v; memcpy(&v, &f, 4); u32 s = v >> 16 & 0x8000; int e = (int)(v >> 23 & 255) - 112; u32 m = v & 0x7FFFFF;
    if (e >= 31) return s | 0x7C00 | (f != f ? 1 : 0);
    if (e <= 0) return e < -10 ? s : s | (m | 0x800000) >> (14 - e);
    return s | e << 10 | m >> 13;
}

// ---------------- programa de vértice ----------------
struct Vert { float o[17][4]; };
struct VI { u32 w[4]; };
static bool cond_ok(int c, float v) { switch (c) { case 0: return false; case 1: return v < 0; case 2: return v == 0; case 3: return v <= 0; case 4: return v > 0; case 5: return v != 0; case 6: return v >= 0; default: return true; } }
static void roda_vp(const float in[16][4], Vert& s) {
    float t[64][4] = {}, cc[2][4] = {}; int a[2][4] = {}; u32 pilha[8]; int sp = 0;
    memset(&s, 0, sizeof s); s.o[1][3] = s.o[2][3] = 1; s.o[0][3] = 1;
    u32 pc = REG(0x1EA0); 
    for (int passos = 0; passos < 65536 && pc < 544; passos++) {
        const u32* w = R.vp[pc++]; u32 vop = w[1] >> 22 & 31, sop = w[1] >> 27, bs[3] = {(w[1] & 255) << 9 | w[2] >> 23, w[2] >> 6 & 0x1FFFF, (w[2] & 63) << 11 | w[3] >> 21};
        float x[3][4];
        for (int i = 0; i < 3; i++) {
            u32 b = bs[i]; const float* f; static const float z[4] = {0, 0, 0, 0};
            switch (b & 3) { case 1: f = t[b >> 2 & 63]; break; case 2: f = in[w[1] >> 8 & 15]; break;
                case 3: { int n = w[1] >> 12 & 1023; if (w[3] >> 1 & 1) n += a[w[0] >> 24 & 1][w[0] & 3]; f = n >= 0 && n < 544 ? R.vc[n] : z; break; } default: f = z; }
            u32 q = b >> 8 & 255; bool ne = b >> 16 & 1, abs_ = w[0] >> (21 + i) & 1;
            for (int k = 0; k < 4; k++) { float v = f[q >> (6 - 2 * k) & 3]; if (abs_) v = std::fabs(v); x[i][k] = ne ? -v : v; }
        }
        u32 cq = w[0] >> 2 & 255; int cr = w[0] >> 25 & 1, cnd = w[0] >> 10 & 7; bool testa = w[0] >> 13 & 1, passa[4];
        for (int k = 0; k < 4; k++) passa[k] = !testa || cond_ok(cnd, cc[cr][cq >> (6 - 2 * k) & 3]);
        bool sat = w[0] >> 26 & 1, muda = w[0] >> 29 & 1; u32 saida = w[3] >> 2 & 31; bool vsai = w[0] >> 30 & 1;
        auto grava = [&](const float* v, u32 temp, u32 masc, bool sai) {   // máscara: x é o bit 3
            for (int k = 0; k < 4; k++) if ((masc >> (3 - k) & 1) && passa[k]) {
                float y = v[k]; if (sat) y = y < 0 ? 0 : y > 1 ? 1 : y; if (temp != 63) t[temp][k] = y; if (sai && saida < 17) s.o[saida][k] = y; if (muda) cc[cr][k] = y;
            }
        };
        float r[4] = {}, e[4] = {}; const float *A = x[0], *B = x[1], *C = x[2]; bool tem_v = true, tem_s = true;
#define K4(ex) for (int k = 0; k < 4; k++) r[k] = ex; break
#define TOD(ex) { float q_ = ex; for (int k = 0; k < 4; k++) r[k] = q_; } break
        switch (vop) {
            case 0: tem_v = false; break; case 1: K4(A[k]); case 2: K4(A[k] * B[k]); case 3: K4(A[k] + C[k]); case 4: K4(A[k] * B[k] + C[k]);
            case 5: TOD(A[0] * B[0] + A[1] * B[1] + A[2] * B[2]); case 6: TOD(A[0] * B[0] + A[1] * B[1] + A[2] * B[2] + B[3]); case 7: TOD(A[0] * B[0] + A[1] * B[1] + A[2] * B[2] + A[3] * B[3]);
            case 8: r[0] = 1; r[1] = A[1] * B[1]; r[2] = A[2]; r[3] = B[3]; break; case 9: K4(std::fmin(A[k], B[k])); case 10: K4(std::fmax(A[k], B[k]));
            case 11: K4(A[k] < B[k]); case 12: K4(A[k] >= B[k]); case 14: K4(A[k] - std::floor(A[k])); case 15: K4(std::floor(A[k])); case 16: K4(A[k] == B[k]); case 17: K4(0); case 18: K4(A[k] > B[k]); case 19: K4(A[k] <= B[k]); case 20: K4(A[k] != B[k]); case 21: K4(1); case 22: K4(A[k] > 0 ? 1.f : A[k] < 0 ? -1.f : 0.f);
            case 13: case 23: { u32 d = w[0] >> 15 & 1, m = w[3] >> 13 & 15; for (int k = 0; k < 4; k++) if (m >> (3 - k) & 1) a[d][k] = (int)(vop == 13 ? std::floor(A[k]) : std::nearbyint(A[k])); tem_v = false; break; }
            default: throw Falha{"o programa de vértice usa uma conta que o motor ainda não tem (" + std::to_string(vop) + ")"};
        }
        bool salta = false; u32 alvo = (bs[2] >> 8 & 0x1FF) | (w[0] >> 23 & 1) << 9; float c0 = C[0];
        auto rec = [](float v) { return v == 0 ? INFINITY : 1.f / v; };
#define TS(ex) { float q_ = ex; for (int k = 0; k < 4; k++) e[k] = q_; } break
        switch (sop) {
            case 0: tem_s = false; break; case 1: for (int k = 0; k < 4; k++) e[k] = C[k]; break; case 2: TS(rec(c0)); case 3: { float v = rec(c0), n = std::fabs(v); n = std::fmin(std::fmax(n, 5.42101e-20f), 1.884467e19f); TS(std::copysign(n, v)); }
            case 4: TS(1.f / std::sqrt(std::fabs(c0))); case 5: e[0] = std::exp2(std::floor(c0)); e[1] = c0 - std::floor(c0); e[2] = std::exp2(c0); e[3] = 1; break;
            case 6: { float v = std::fabs(c0); int ex; std::frexp(v, &ex); e[0] = v ? ex - 1 : -INFINITY; e[1] = v ? std::ldexp(v, 1 - ex) : 1; e[2] = std::log2(v); e[3] = 1; break; }
            case 7: e[0] = 1; e[1] = std::fmax(C[0], 0.f); e[2] = C[0] > 0 ? std::pow(std::fmax(C[1], 0.f), C[3]) : 0; e[3] = 1; break;
            case 9: tem_s = false; salta = passa[0]; break; case 11: tem_s = false; if (passa[0] && sp < 8) { pilha[sp++] = pc; salta = true; } break; case 12: tem_s = false; if (passa[0]) { if (!sp) goto fim; pc = pilha[--sp]; } break;
            case 13: TS(std::log2(std::fabs(c0))); case 14: TS(std::exp2(c0)); case 15: TS(std::sin(c0)); case 16: TS(std::cos(c0));
            case 17: tem_s = false; { u32 b = bs[2] >> 2 & 31; salta = (REG(0x1F00 - 8) >> b & 1) == (bs[2] >> 7 & 1); } break;
            default: throw Falha{"o programa de vértice usa um passo que o motor ainda não tem (" + std::to_string(sop) + ")"};
        }
        if (tem_v) grava(r, w[0] >> 15 & 63, w[3] >> 13 & 15, vsai);
        if (tem_s) grava(e, w[3] >> 7 & 63, w[3] >> 17 & 15, !vsai);
        if (salta) pc = alvo;
        if (w[3] & 1) break;
    }
fim:;
}

// ---------------- texturas ----------------
struct Textura { u64 marca = 0; u32 l = 0, a = 0; std::vector<u32> px; bool usada = false; };
static std::unordered_map<u64, Textura> texturas;
static u64 espalha(const u8* p, size_t n) { u64 h = 0x9E3779B97F4A7C15ull ^ n; size_t i = 0; for (; i + 8 <= n; i += 8) { u64 v; memcpy(&v, p + i, 8); h = (h ^ v) * 0xD6E8FEB86659FD93ull; h ^= h >> 32; } for (; i < n; i++) h = (h ^ p[i]) * 0x100000001B3ull; return h; }
static u32 ordem_z(u32 x, u32 y, u32 lx, u32 ly) { u32 r = 0, b = 0; for (u32 i = 0; i < 16; i++) { if (i < lx) r |= (x >> i & 1) << b++; if (i < ly) r |= (y >> i & 1) << b++; } return r; }
static u32 log2i(u32 v) { return v <= 1 ? 0 : 32 - __builtin_clz(v - 1); }
static u32 c565(u32 v) { return 0xFF000000 | (v >> 11 & 31) * 255 / 31 << 16 | (v >> 5 & 63) * 255 / 63 << 8 | (v & 31) * 255 / 31; }
static u32 mist(u32 a, u32 b, int x, int y, int d) { u32 r = 0; for (int s = 0; s < 32; s += 8) r |= (((a >> s & 255) * x + (b >> s & 255) * y) / d) << s; return r; }
static void bloco_dxt(const u8* p, int tipo, u32 s[16]) {
    u8 al[16]; for (auto& v : al) v = 255;
    if (tipo == 3) { for (int i = 0; i < 16; i++) al[i] = (p[i / 2] >> 4 * (i & 1) & 15) * 17; p += 8; }
    if (tipo == 5) { u8 t[8] = {p[0], p[1]}; for (int i = 2; i < 8; i++) t[i] = p[0] > p[1] ? ((8 - i) * p[0] + (i - 1) * p[1]) / 7 : i < 6 ? ((6 - i) * p[0] + (i - 1) * p[1]) / 5 : i == 6 ? 0 : 255; u64 b = 0; for (int i = 0; i < 6; i++) b |= (u64)p[2 + i] << 8 * i; for (int i = 0; i < 16; i++) al[i] = t[b >> 3 * i & 7]; p += 8; }
    u32 a = p[0] | p[1] << 8, b = p[2] | p[3] << 8, c[4] = {c565(a), c565(b)}; if (a > b || tipo != 1) { c[2] = mist(c[0], c[1], 2, 1, 3); c[3] = mist(c[0], c[1], 1, 2, 3); } else { c[2] = mist(c[0], c[1], 1, 1, 2); c[3] = 0; }
    u32 x = p[4] | p[5] << 8 | p[6] << 16 | (u32)p[7] << 24; for (int i = 0; i < 16; i++) { s[i] = c[x >> 2 * i & 3]; if (tipo != 1) s[i] = (s[i] & 0xFFFFFF) | (u32)al[i] << 24; }
}
struct Amostra { const Textura* t = nullptr; bool sem_norma = false, linear_min = true, linear_mag = true; u8 ws = 1, wt = 1; f4 borda = {0, 0, 0, 0}; float fl = 1, fa = 1; int prof = -1; };
static Amostra pega_textura(int u) {
    u32 b = 0x1A00 + 0x20 * u; Amostra s; if (!(REG(b + 0xC) >> 31)) return s;
    u32 fm = REG(b + 4), tam = REG(b + 0x18), rem = REG(b + 0x10), f0 = fm >> 8 & 255, f = f0 & ~0x60u, l = tam >> 16, a = tam & 0xFFFF, wr = REG(b + 8), fi = REG(b + 0x14); bool lin = f0 & 0x20; s.sem_norma = f0 & 0x40;
    if (!l || !a || l > 4096 || a > 4096) return s;
    u32 passo = REG(0x1840 + 4 * u) & 0xFFFFF, bpp; bool dxt = false; int dt = 0;
    switch (f) { case 0x81: bpp = 1; break; case 0x8D: case 0x8E: case 0x8F: case 0x98: case 0x82: case 0x83: case 0x84: case 0x8B: case 0x97: case 0x9D: case 0x92: case 0x93: case 0x94: bpp = 2; break; case 0x85: case 0x9E: case 0x90: case 0x91: case 0x95: case 0x9F: case 0x9C: bpp = 4; break; case 0x9A: bpp = 8; break; case 0x9B: bpp = 16; break;
        case 0x99: bpp = 2; break; case 0x86: dxt = true; dt = 1; bpp = 8; break; case 0x87: dxt = true; dt = 3; bpp = 16; break; case 0x88: dxt = true; dt = 5; bpp = 16; break;
        default: throw Falha{"formato de textura ainda não suportado (0x" + [&] { char t[8]; snprintf(t, 8, "%x", f0); return std::string(t); }() + ")"}; }
    u32 lb = dxt ? (l + 3) / 4 : l, ab_ = dxt ? (a + 3) / 4 : a; if (!lin || !passo) passo = lb * bpp;
    u32 ea = rsx_endereco((fm & 3) - 1, REG(b)); size_t bytes = (size_t)passo * ab_;
    u64 k = (u64)ea << 32 ^ (u64)f0 << 56 ^ (u64)tam * 0x9E3779B1u ^ (u64)rem << 20 ^ passo; u64 marca = espalha(M + ea, bytes);
    Textura& t = texturas[k]; t.usada = true;
    if (t.marca != marca || t.px.empty()) {
        t.marca = marca; t.l = l; t.a = a; t.px.assign((size_t)l * a, 0);
        u8 mapa[4], modo[4]; for (int i = 0; i < 4; i++) { mapa[i] = rem >> 2 * i & 3; modo[i] = rem >> (8 + 2 * i) & 3; }  // ordem A, R, G, B
        auto remapeia = [&](u32 c) { u8 v[4] = {(u8)(c >> 24), (u8)(c >> 16), (u8)(c >> 8), (u8)c}; u32 r = 0; for (int i = 0; i < 4; i++) { u32 x = modo[i] == 0 ? 0 : modo[i] == 1 ? 255 : v[mapa[i]]; r |= x << (24 - 8 * i); } return r; };
        u32 lx = log2i(l), ly = log2i(a);
        if (dxt) { for (u32 y = 0; y < ab_; y++) for (u32 x = 0; x < lb; x++) { u32 c[16]; bloco_dxt(M + ea + y * passo + x * bpp, dt, c); for (int i = 0; i < 16; i++) { u32 X = x * 4 + (i & 3), Y = y * 4 + (i >> 2); if (X < l && Y < a) t.px[Y * l + X] = remapeia(c[i]); } } }
        else for (u32 y = 0; y < a; y++) for (u32 x = 0; x < l; x++) {
            u32 p = lin ? ea + y * passo + x * bpp : ea + ordem_z(x, y, lx, ly) * bpp, c;
            auto un = [](float v) { return (u32)(std::fmin(std::fmax(v, 0.f), 1.f) * 255 + .5f); };
            switch (f) {
                case 0x81: { u32 v = r8(p); c = 0xFF000000 | v << 16 | v << 8 | v; c = v * 0x01010101u; break; }
                case 0x82: { u32 v = r16(p); c = (v >> 15) * 0xFF000000u | (v >> 10 & 31) * 255 / 31 << 16 | (v >> 5 & 31) * 255 / 31 << 8 | (v & 31) * 255 / 31; break; }
                case 0x83: { u32 v = r16(p); c = (v >> 12) * 17 << 24 | (v >> 8 & 15) * 17 << 16 | (v >> 4 & 15) * 17 << 8 | (v & 15) * 17; break; }
                case 0x84: c = c565(r16(p)); break; case 0x97: { u32 v = r16(p); c = (v & 1) * 0xFF000000u | (v >> 11 & 31) * 255 / 31 << 16 | (v >> 6 & 31) * 255 / 31 << 8 | (v >> 1 & 31) * 255 / 31; break; } case 0x9D: { u32 v = r16(p); c = 0xFF000000u | (v >> 10 & 31) * 255 / 31 << 16 | (v >> 5 & 31) * 255 / 31 << 8 | (v & 31) * 255 / 31; break; }
                case 0x85: c = r32(p); break; case 0x9E: c = r32(p) | 0xFF000000; break; case 0x8B: { u32 v = r16(p); c = (v >> 8) << 24 | (v & 255) << 16 | (v >> 8) << 8 | (v & 255); break; }
                case 0x8F: { u32 v = r16(p); c = 0xFF000000u | (v >> 10) * 255 / 63 << 16 | (v >> 5 & 31) * 255 / 31 << 8 | (v & 31) * 255 / 31; break; }
                case 0x94: { u32 v = r8(p); c = v << 24 | v << 8 | 0xFF00FF; break; } case 0x90: case 0x91: t.px[y * l + x] = r32(p) >> 8; continue; case 0x92: case 0x93: t.px[y * l + x] = (u32)r16(p) << 8 | r8(p); continue;
                case 0x95: { u32 v = r8(p), w = r8(p + 2); c = w << 24 | v << 16 | w << 8 | v; break; } case 0x9F: { u32 v = un(meio(r16(p))), w = un(meio(r16(p + 2))); c = v << 24 | w << 16 | v << 8 | w; break; }
                case 0x98: { u32 v = r8(p), w = r8(p + 1); c = w << 24 | v << 16 | w << 8 | v; break; } case 0x99: { u32 v = std::max(0, (s8)r8(p) * 255 / 127), w = std::max(0, (s8)r8(p + 1) * 255 / 127); c = w << 24 | v << 16 | w << 8 | v; break; }
                case 0x8D: case 0x8E: { u32 q = ea + y * passo + (x & ~1u) * 2, b0 = r8(q), b1 = r8(q + 1), b2 = r8(q + 2), b3 = r8(q + 3); c = f == 0x8D ? 0xFF000000 | ((x & 1) ? b3 : b1) << 16 | b2 << 8 | b0 : 0xFF000000 | ((x & 1) ? b2 : b0) << 16 | b3 << 8 | b1; break; }
                case 0x9A: c = un(meio(r16(p + 6))) << 24 | un(meio(r16(p))) << 16 | un(meio(r16(p + 2))) << 8 | un(meio(r16(p + 4))); break;
                case 0x9B: c = un(rf32(p + 12)) << 24 | un(rf32(p)) << 16 | un(rf32(p + 4)) << 8 | un(rf32(p + 8)); break; default: { u32 v = un(rf32(p)); c = v * 0x01010101u; }
            }
            t.px[y * l + x] = remapeia(c);
        }
    }
    if (f >= 0x90 && f <= 0x93) s.prof = wr >> 28 & 7;
    s.t = &t; s.ws = wr & 15; s.wt = wr >> 8 & 15; u32 mi = fi >> 16 & 7, ma = fi >> 24 & 7; s.linear_min = mi == 2 || mi == 4 || mi == 6 || mi == 7; s.linear_mag = ma == 2 || ma == 4; s.fl = l; s.fa = a;
    u32 bc = REG(b + 0x1C); s.borda = (f4){(float)(bc >> 16 & 255), (float)(bc >> 8 & 255), (float)(bc & 255), (float)(bc >> 24)} / 255.f; return s;
}
static inline int dobra(int v, int n, int modo, bool* fora) {
    switch (modo) { case 1: v %= n; return v < 0 ? v + n : v; case 2: { int p = 2 * n; v %= p; if (v < 0) v += p; return v < n ? v : p - 1 - v; } case 4: if (v < 0 || v >= n) *fora = true; return v < 0 ? 0 : v >= n ? n - 1 : v; case 6: case 7: case 8: if (v < 0) v = -v - 1; return v >= n ? n - 1 : v; default: return v < 0 ? 0 : v >= n ? n - 1 : v; }
}
static inline f4 texel(const Amostra& s, int x, int y) { bool fora = false; int l = s.t->l, a = s.t->a; if ((unsigned)x >= (unsigned)l) x = dobra(x, l, s.ws, &fora); if ((unsigned)y >= (unsigned)a) y = dobra(y, a, s.wt, &fora); if (fora) return s.borda; u32 c = s.t->px[(size_t)y * l + x]; return (f4){(float)(c >> 16 & 255), (float)(c >> 8 & 255), (float)(c & 255), (float)(c >> 24)} * (1 / 255.f); }
static f4 amostra(const Amostra& s, float u, float v, bool linear, float w = 0) {
    if (!s.t) return (f4){0, 0, 0, 1};
    if (!s.sem_norma) { u *= s.fl; v *= s.fa; } if (!(std::fabs(u) < 1e8f)) u = 0; if (!(std::fabs(v) < 1e8f)) v = 0;
    if (s.prof >= 0) {  // textura de profundidade: devolve o resultado da comparação
        bool fora = false; int x = dobra((int)std::floor(u), s.t->l, s.ws, &fora), y = dobra((int)std::floor(v), s.t->a, s.wt, &fora); u32 a = (u32)(std::fmin(std::fmax(w, 0.f), 1.f) * 16777215.f), b = s.t->px[(size_t)y * s.t->l + x];
        bool ok = s.prof == 7 || (s.prof == 1 && b < a) || (s.prof == 2 && a == b) || (s.prof == 3 && b <= a) || (s.prof == 4 && b > a) || (s.prof == 5 && a != b) || (s.prof == 6 && b >= a); return (f4)(ok ? 1.f : 0.f);
    }
    if (!linear) return texel(s, (int)std::floor(u), (int)std::floor(v));
    u -= .5f; v -= .5f;
    {   // o caso comum: os quatro pontos dentro da textura
        int X = (int)u - (u < 0), Y = (int)v - (v < 0); unsigned l = s.t->l, h = s.t->a;
        if ((unsigned)X < l - 1 && (unsigned)Y < h - 1) {
            const u32 *q = &s.t->px[(size_t)Y * l + X], *b = q + l; typedef unsigned char c4 __attribute__((ext_vector_type(4)));
            auto un = [](u32 c) { c4 k; memcpy(&k, &c, 4); return __builtin_convertvector(k, f4).zyxw; };
            if (q[0] == q[1] && b[0] == b[1] && q[0] == b[0]) return un(q[0]) * (1 / 255.f);
            float fx = u - X, fy = v - Y; f4 a0 = un(q[0]), b0 = un(b[0]); a0 += (un(q[1]) - a0) * fx; b0 += (un(b[1]) - b0) * fx; return (a0 + (b0 - a0) * fy) * (1 / 255.f);
        }
    }
    float x = std::floor(u), y = std::floor(v), fx = u - x, fy = v - y; int X = (int)x, Y = (int)y;
    return (texel(s, X, Y) * (1 - fx) + texel(s, X + 1, Y) * fx) * (1 - fy) + (texel(s, X, Y + 1) * (1 - fx) + texel(s, X + 1, Y + 1) * fx) * fy;
}

// ---------------- programa de fragmento ----------------
struct FSrc { u8 tipo, idx, q[4]; bool meio_, neg, abs_; };
struct FIns { u8 op, dst, masc, ent, tex, cond, cq[4], esc, prec; bool dmeio, sat, cc, fim, fluxo, sem_dst, bx2; FSrc s[3]; float k[4]; u32 alvo1, alvo2; int n; };
struct Fp { std::vector<FIns> ins; u32 le_ent = 0; int usa_r = 5, usa_h = 9; int facil = 0, tex = 0, ent_t = 0, ent_c = 0; bool meio_ = false; };   // facil: 1 só cor, 2 só textura, 3 textura vezes cor   // quantos registradores o programa usa
static std::unordered_map<u64, Fp> fps;
static const Fp& pega_fp() {
    u32 a = REG(0x8E4), ea = rsx_endereco((a & 3) - 1, a & ~3u), n = 0;
    auto pal = [&](u32 i) { u32 v = r32(ea + i * 4); return v << 16 | v >> 16; };
    for (;; ) { u32 w0 = pal(n), w1 = pal(n + 1), w2 = pal(n + 2), w3 = pal(n + 3); bool fl = w2 >> 31, k = !fl && ((w1 & 3) == 2 || (w2 & 3) == 2 || (w3 & 3) == 2); n += k ? 8 : 4; if ((w0 & 1) || n > 16384) break; }
    u64 h = espalha(M + ea, n * 4); auto i = fps.find(h); if (i != fps.end()) return i->second;
    if (fps.size() > 512) fps.clear();
    Fp p; std::unordered_map<u32, u32> onde;
    for (u32 j = 0; j < n;) {
        u32 w[4]; for (int k = 0; k < 4; k++) w[k] = pal(j + k); FIns f{}; onde[j] = p.ins.size();
        f.fim = w[0] & 1; f.dst = w[0] >> 1 & 63; f.dmeio = w[0] >> 7 & 1; f.cc = w[0] >> 8 & 1; f.masc = w[0] >> 9 & 15; f.ent = w[0] >> 13 & 15; f.tex = w[0] >> 17 & 15; f.bx2 = w[0] >> 21 & 1; f.prec = w[0] >> 22 & 3; f.op = w[0] >> 24 & 63; f.sem_dst = w[0] >> 30 & 1; f.sat = w[0] >> 31;
        f.cond = w[1] >> 18 & 7; for (int k = 0; k < 4; k++) f.cq[k] = w[1] >> (21 + 2 * k) & 3; f.esc = w[2] >> 28 & 7; f.fluxo = w[2] >> 31;
        bool k_ = false;
        for (int s = 0; s < 3; s++) { u32 v = w[1 + s]; FSrc& r = f.s[s]; r.tipo = v & 3; r.idx = v >> 2 & 63; r.meio_ = v >> 8 & 1; for (int k = 0; k < 4; k++) r.q[k] = v >> (9 + 2 * k) & 3; r.neg = v >> 17 & 1; r.abs_ = s == 0 ? w[1] >> 29 & 1 : v >> 18 & 1; if (r.tipo == 2) k_ = true; if (r.tipo == 1) p.le_ent |= 1u << f.ent; }
        if (f.fluxo) { f.alvo1 = w[2] & 0x7FFFFFFF; f.alvo2 = w[3]; u32 fim_ = w[2] >> 2 & 255, ini = w[2] >> 10 & 255, passo = std::max(w[2] >> 19 & 255, 1u); f.n = f.op == 3 || f.op == 4 ? (fim_ > ini ? (fim_ - ini + passo - 1) / passo : 0) : 0; }
        j += 4; if (k_ && !f.fluxo) { for (int k = 0; k < 4; k++) { u32 v = pal(j + k); memcpy(&f.k[k], &v, 4); } j += 4; }
        if (!f.fluxo) { auto ve = [&](bool h, int i) { int& u = h ? p.usa_h : p.usa_r; if (i + 1 > u) u = i + 1; }; if (f.dst != 63) ve(f.dmeio, f.dst); for (auto& r : f.s) if (r.tipo == 0) ve(r.meio_, r.idx); }
        p.ins.push_back(f);
    }
    for (auto& f : p.ins) if (f.fluxo) { u32 fim = p.ins.size(); f.alvo2 = onde.count(f.alvo2) ? onde[f.alvo2] : fim; if (f.op == 2) f.alvo1 = onde.count(f.alvo1) ? onde[f.alvo1] : fim; else if (f.op == 1) f.alvo1 = onde.count(f.alvo1 & 0xFFFFFF) ? onde[f.alvo1 & 0xFFFFFF] : fim; }
    auto reta = [](const FIns& f, int s, int tipo) { const FSrc& r = f.s[s]; return r.tipo == tipo && !r.neg && !r.abs_ && r.q[0] == 0 && r.q[1] == 1 && r.q[2] == 2 && r.q[3] == 3; };
    auto comum = [](const FIns& f) { return f.masc == 15 && f.cond == 7 && !f.esc && !f.cc && !f.sem_dst && !f.fluxo && !f.bx2 && f.prec != 2 && !f.sat && f.dst == 0; };
    if (!p.ins.empty() && comum(p.ins[0]) && reta(p.ins[0], 0, 1)) {
        const FIns &a = p.ins[0]; p.meio_ = a.dmeio;
        if (p.ins.size() == 1 && a.op == 1) { p.facil = 1; p.ent_c = a.ent; } else if (p.ins.size() == 1 && a.op == 23) { p.facil = 2; p.ent_t = a.ent; p.tex = a.tex; }
        else if (p.ins.size() == 2 && a.op == 23 && comum(p.ins[1]) && p.ins[1].op == 2 && p.ins[1].dmeio == a.dmeio) { const FIns& b = p.ins[1]; auto eh = [&](int s) { return reta(b, s, 0) && b.s[s].idx == 0 && b.s[s].meio_ == a.dmeio; }; if ((eh(0) && reta(b, 1, 1)) || (eh(1) && reta(b, 0, 1))) { p.facil = 3; p.ent_t = a.ent; p.tex = a.tex; p.ent_c = b.ent; } }
    }
    return fps[h] = std::move(p);
}
struct Quadra { f4 ent[15][4]; f4 r[64][4], h[64][4], cc[4]; i4 viva; };
static void roda_fp(const Fp& p, const Amostra* tx, Quadra& q, u32 i, u32 fim, i4 m, i4* quebra) {
    for (; i < fim && (m[0] | m[1] | m[2] | m[3]); i++) {
        const FIns& f = p.ins[i];
        auto cd = [&](int k) -> i4 { f4 v = q.cc[f.cq[k]]; switch (f.cond) { case 0: return (i4)0; case 1: return v < 0; case 2: return v == 0; case 3: return v <= 0; case 4: return v > 0; case 5: return v != 0; case 6: return v >= 0; default: return (i4)-1; } };
        if (f.fluxo) {
            if (f.op == 2) { i4 c = cd(0) & m; roda_fp(p, tx, q, i + 1, f.alvo1, c, quebra); roda_fp(p, tx, q, f.alvo1, f.alvo2, m & ~c, quebra); if (quebra) m &= ~*quebra; m &= q.viva; i = f.alvo2 - 1; }
            else if (f.op == 3 || f.op == 4) { i4 fora = 0; for (int n = 0; n < f.n; n++) { i4 g = m & ~fora & q.viva; if (!(g[0] | g[1] | g[2] | g[3])) break; roda_fp(p, tx, q, i + 1, f.alvo2, g, &fora); } i = f.alvo2 - 1; }
            else if (f.op == 0) { i4 c = cd(0) & m; if (quebra) *quebra |= c; m &= ~c; }
            else if (f.op == 5) return;
            else throw Falha{"o programa de fragmento usa sub-rotina, que o motor ainda não tem"};
            continue;
        }
        f4 a[4], b[4], c[4], r[4];
        auto le = [&](int s, f4* d) { const FSrc& x = f.s[s]; for (int k = 0; k < 4; k++) { f4 v; int j = x.q[k]; if (x.tipo == 0) v = x.meio_ ? q.h[x.idx][j] : q.r[x.idx][j]; else if (x.tipo == 1) v = q.ent[f.ent < 15 ? f.ent : 14][j]; else v = (f4)f.k[j]; if (x.abs_) v = ab(v); d[k] = x.neg ? -v : v; } };
        le(0, a); if (f.op != 1 && f.op != 0x17) { le(1, b); le(2, c); }
#define R4(e) for (int k = 0; k < 4; k++) r[k] = e; break
#define RT_(e) { f4 v_ = e; for (int k = 0; k < 4; k++) r[k] = v_; } break
#define BO(e) R4(se(e, (f4)1.f, (f4)0.f))
        auto tex = [&](f4 u, f4 v, f4 w) { const Amostra& s = tx[f.tex]; float du = std::fmax(std::fabs(u[1] - u[0]), std::fabs(u[2] - u[0])) * (s.sem_norma ? 1 : s.fl), dv = std::fmax(std::fabs(v[1] - v[0]), std::fabs(v[2] - v[0])) * (s.sem_norma ? 1 : s.fa); bool l = std::fmax(du, dv) > 1 ? s.linear_min : s.linear_mag; for (int n = 0; n < 4; n++) { f4 t = amostra(s, u[n], v[n], l, w[n]); for (int k = 0; k < 4; k++) r[k][n] = f.bx2 ? t[k] * 2 - 1 : t[k]; } };
        switch (f.op) {
            case 0: continue; case 1: R4(a[k]); case 2: R4(a[k] * b[k]); case 3: R4(a[k] + b[k]); case 4: R4(a[k] * b[k] + c[k]);
            case 5: RT_(a[0] * b[0] + a[1] * b[1] + a[2] * b[2]); case 6: RT_(a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3]); case 7: r[0] = 1; r[1] = a[1] * b[1]; r[2] = a[2]; r[3] = b[3]; break;
            case 8: R4(mn(a[k], b[k])); case 9: R4(mx(a[k], b[k])); case 10: BO(a[k] < b[k]); case 11: BO(a[k] >= b[k]); case 12: BO(a[k] <= b[k]); case 13: BO(a[k] > b[k]); case 14: BO(a[k] != b[k]); case 15: BO(a[k] == b[k]);
            case 16: R4(a[k] - __builtin_elementwise_floor(a[k])); case 17: R4(__builtin_elementwise_floor(a[k]));
            case 18: { i4 x = 0; for (int k = 0; k < 4; k++) if (f.masc >> k & 1) x |= cd(k); q.viva &= ~(x & m); m &= q.viva; continue; }
            case 21: R4(((f4){a[k][1] - a[k][0], a[k][1] - a[k][0], a[k][3] - a[k][2], a[k][3] - a[k][2]})); case 22: R4(((f4){a[k][2] - a[k][0], a[k][3] - a[k][1], a[k][2] - a[k][0], a[k][3] - a[k][1]}));
            case 23: case 25: case 47: case 49: tex(a[0], a[1], a[2]); break; case 24: tex(a[0] / a[3], a[1] / a[3], a[2] / a[3]); break;
            case 26: RT_(1.f / a[0]); case 27: RT_(1.f / __builtin_elementwise_sqrt(ab(a[0]))); case 28: RT_(cada(a[0], [](float v) { return std::exp2(v); })); case 29: RT_(cada(a[0], [](float v) { return std::log2(v); }));
            case 30: { f4 z = mx(a[0], (f4)0.f), w = mx(a[1], (f4)0.f); r[0] = 1; r[1] = z; for (int n = 0; n < 4; n++) r[2][n] = a[0][n] > 0 ? std::pow(w[n], a[3][n]) : 0; r[3] = 1; break; }
            case 31: R4(a[k] * (b[k] - c[k]) + c[k]); case 32: R4((f4)1.f); case 33: R4((f4)0.f); case 34: RT_(cada(a[0], [](float v) { return std::cos(v); })); case 35: RT_(cada(a[0], [](float v) { return std::sin(v); }));
            case 38: { f4 v; for (int n = 0; n < 4; n++) v[n] = std::pow(a[0][n], b[0][n]); RT_(v); } case 46: RT_(a[0] * b[0] + a[1] * b[1] + c[0]); case 56: RT_(a[0] * b[0] + a[1] * b[1]);
            case 57: { f4 n = 1.f / __builtin_elementwise_sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]); R4(k < 3 ? a[k] * n : a[k]); } case 58: R4(a[k] / b[0]); case 59: { f4 n = 1.f / __builtin_elementwise_sqrt(ab(b[0])); R4(a[k] * n); }
            case 60: r[0] = 1; r[1] = a[1]; for (int n = 0; n < 4; n++) r[2][n] = a[1][n] > 0 ? std::exp2(a[3][n]) : 0; r[3] = 1; break; case 61: case 62: continue;
            default: throw Falha{"o programa de fragmento usa uma conta que o motor ainda não tem (" + std::to_string(f.op) + ")"};
        }
        static const float ESC[8] = {1, 2, 4, 8, 1, .5f, .25f, .125f};
        for (int k = 0; k < 4; k++) if (f.masc >> k & 1) {
            f4 v = r[k]; if (f.esc) v *= ESC[f.esc]; if (f.sat) v = mn(mx(v, (f4)0.f), (f4)1.f); else if (f.prec == 2) v = mn(mx(v, (f4)-2.f), (f4)1.9990234f); i4 g = m & cd(k);
            if (!f.sem_dst && f.dst != 63) { f4& d = f.dmeio ? q.h[f.dst][k] : q.r[f.dst][k]; d = se(g, v, d); } if (f.cc) q.cc[k] = se(g, v, q.cc[k]);
        }
        if (f.fim) return;
    }
}

// ---------------- superfície ----------------
struct Alvo { u32 ea = 0, passo = 0, bpp = 0; };
struct Sup { int n = 0; Alvo c[4]; u32 cf = 0, zf = 0, z = 0, zp = 0, x0, y0, x1, y1; bool z_ = false, troc = false; u32 lx = 0, ly = 0; };
static Sup pega_sup() {
    Sup s; u32 f = REG(0x208), al = REG(0x220) & 31; s.cf = f & 31; s.zf = f >> 5 & 7; s.troc = (f >> 8 & 15) == 2; s.lx = f >> 16 & 255; s.ly = f >> 24;
    u32 bpp = 0; switch (s.cf) { case 1: case 2: case 3: case 10: bpp = 2; break; case 9: bpp = 1; break; case 11: bpp = 8; break; case 12: bpp = 16; break; default: bpp = 4; }
    static const u16 d[4] = {0x210, 0x218, 0x288, 0x28C}, p[4] = {0x20C, 0x21C, 0x280, 0x284}, h[4] = {0x194, 0x18C, 0x1B4, 0x1B8};
    auto poe = [&](int i) { s.c[s.n++] = {rsx_endereco(REG(h[i]) == 0xFEED0001, REG(d[i])), REG(p[i]), bpp}; };
    if (al == 1) poe(0); else if (al == 2) poe(1); else if (al == 0x13) { poe(0); poe(1); } else if (al == 0x17) { poe(0); poe(1); poe(2); } else if (al == 0x1F) for (int i = 0; i < 4; i++) poe(i);
    s.zp = REG(0x22C); s.z_ = s.zp >= 16 && !(REG(0x198) == 0xFEED0000 && REG(0x214) == 0 && REG(0x210) == 0); if (s.z_) s.z = rsx_endereco(REG(0x198) == 0xFEED0001, REG(0x214));
    s.x0 = REG(0x200) & 0xFFFF; s.y0 = REG(0x204) & 0xFFFF; s.x1 = s.x0 + (REG(0x200) >> 16); s.y1 = s.y0 + (REG(0x204) >> 16);
    u32 a = REG(0x8C0), b = REG(0x8C4); if (a >> 16) { s.x0 = std::max(s.x0, a & 0xFFFF); s.x1 = std::min(s.x1, (a & 0xFFFF) + (a >> 16)); } if (b >> 16) { s.y0 = std::max(s.y0, b & 0xFFFF); s.y1 = std::min(s.y1, (b & 0xFFFF) + (b >> 16)); }
    return s;
}
static inline u32 onde_cor(const Sup& s, const Alvo& c, u32 x, u32 y) { return s.troc ? c.ea + ordem_z(x, y, s.lx, s.ly) * c.bpp : c.ea + y * c.passo + x * c.bpp; }
static f4 le_cor(const Sup& s, u32 a) {
    switch (s.cf) { case 3: { u32 v = c565(r16(a)); return (f4){(float)(v >> 16 & 255), (float)(v >> 8 & 255), (float)(v & 255), 255.f} / 255.f; } case 9: return (f4){0, 0, r8(a) / 255.f, 1}; case 10: { u32 v = r16(a); return (f4){0, (v >> 8) / 255.f, (v & 255) / 255.f, 1}; }
        case 11: return (f4){meio(r16(a)), meio(r16(a + 2)), meio(r16(a + 4)), meio(r16(a + 6))}; case 12: return (f4){rf32(a), rf32(a + 4), rf32(a + 8), rf32(a + 12)}; case 13: return (f4){rf32(a), 0, 0, 1};
        default: { u32 v = r32(a); f4 c = (f4){(float)(v >> 16 & 255), (float)(v >> 8 & 255), (float)(v & 255), (float)(v >> 24)} / 255.f; if (s.cf >= 14) c = c.zyxw; if (s.cf == 4 || s.cf == 5) c[3] = 1; return c; } }
}
static void es_cor(const Sup& s, u32 a, f4 c, u32 mask) {   // máscara: A 24, R 16, G 8, B 0
    if (s.cf == 11) { for (int k = 0; k < 4; k++) if (mask & (k == 3 ? 1u << 24 : 1u << (16 - 8 * k))) w16(a + 2 * k, para_meio(c[k])); return; }
    if (s.cf == 12) { for (int k = 0; k < 4; k++) wf32(a + 4 * k, c[k]); return; } if (s.cf == 13) { wf32(a, c[0]); return; }
    c = mn(mx(c, (f4)0.f), (f4)1.f); if (s.cf >= 14) c = c.zyxw;
    if (s.cf == 3) { w16(a, (u32)(c[0] * 31 + .5f) << 11 | (u32)(c[1] * 63 + .5f) << 5 | (u32)(c[2] * 31 + .5f)); return; } if (s.cf == 9) { w8(a, (u8)(c[2] * 255 + .5f)); return; } if (s.cf == 10) { w16(a, (u32)(c[1] * 255 + .5f) << 8 | (u32)(c[2] * 255 + .5f)); return; }
    i4 i = __builtin_convertvector(c * 255.f + .5f, i4); u32 v = (u32)i[3] << 24 | (u32)i[0] << 16 | (u32)i[1] << 8 | (u32)i[2];
    if (mask != 0x01010101) { u32 g = (mask & 0x01010101) * 255; v = (v & g) | (r32(a) & ~g); } w32(a, v);
}
static f4 fator(u32 f, f4 s, f4 d, f4 k, bool alfa) {
    switch (f) { case 0: return 0; case 1: return 1; case 0x300: return s; case 0x301: return 1 - s; case 0x302: return (f4)s[3]; case 0x303: return (f4)(1 - s[3]); case 0x304: return (f4)d[3]; case 0x305: return (f4)(1 - d[3]); case 0x306: return d; case 0x307: return 1 - d; case 0x308: return alfa ? (f4)1.f : (f4)std::fmin(s[3], 1 - d[3]);
        case 0x8001: return k; case 0x8002: return 1 - k; case 0x8003: return (f4)k[3]; case 0x8004: return (f4)(1 - k[3]); default: return 1; }
}
struct Mist { u32 fs, fd, eq; f4 k; int jeito; };   // jeito: 1 e 2, os dois casos mais comuns
static Mist le_mist() {
    Mist m; m.fs = REG(0x314); m.fd = REG(0x318); m.eq = REG(0x320); u32 kc = REG(0x31C); m.k = (f4){(float)(kc >> 16 & 255), (float)(kc >> 8 & 255), (float)(kc & 255), (float)(kc >> 24)} / 255.f;
    m.jeito = m.eq != 0x80068006 || m.fs != 0x03020302 ? 0 : m.fd == 0x00010001 ? 1 : m.fd == 0x03030303 ? 2 : 0; return m;
}
static inline f4 mistura(const Mist& m, f4 s, f4 d) {
    if (m.jeito == 1) return s * s[3] + d; if (m.jeito == 2) return s * s[3] + d * (1 - s[3]);
    u32 fs = m.fs, fd = m.fd, eq = m.eq; f4 k = m.k;
    auto junta = [&](u32 e, f4 a, f4 b, f4 A, f4 B) -> f4 { switch (e) { case 0x8007: return mn(a, b); case 0x8008: return mx(a, b); case 0x800A: return A - B; case 0x800B: return B - A; default: return A + B; } };
    f4 c = junta(eq & 0xFFFF, s, d, s * fator(fs & 0xFFFF, s, d, k, false), d * fator(fd & 0xFFFF, s, d, k, false)), a = junta(eq >> 16, s, d, s * fator(fs >> 16, s, d, k, true), d * fator(fd >> 16, s, d, k, true)); c[3] = a[3]; return c;
}
static inline bool compara(u32 f, float a, float b) { switch (f & 7) { case 0: return false; case 1: return a < b; case 2: return a == b; case 3: return a <= b; case 4: return a > b; case 5: return a != b; case 6: return a >= b; default: return true; } }

void rsx_limpa(u32 m) {
    Sup s = pega_sup(); if (s.x1 <= s.x0 || s.y1 <= s.y0 || s.x1 > 4096 || s.y1 > 4096) return; u32 cor = REG(0x1D90), zv = REG(0x1D8C), g = (m & 0x10 ? 0xFF0000 : 0) | (m & 0x20 ? 0xFF00 : 0) | (m & 0x40 ? 0xFF : 0) | (m & 0x80 ? 0xFF000000 : 0);
    u32 zm = (m & 1 ? 0xFFFFFF00 : 0) | (m & 2 ? 0xFF : 0);
    if (nivel_registro > 2) registra("limpa %x cor %x z %x zona %u,%u-%u,%u zf %u z_ %d st %x", m, cor, zv, s.x0, s.y0, s.x1, s.y1, s.zf, s.z_, REG(0x348));
    trabalho_paralelo(4, [&](int t) {
        u32 a = s.y0 + (s.y1 - s.y0) * t / 4, b = s.y0 + (s.y1 - s.y0) * (t + 1) / 4;
        for (u32 y = a; y < b; y++) {
            if (g) for (int i = 0; i < s.n; i++) for (u32 x = s.x0; x < s.x1; x++) { u32 p = onde_cor(s, s.c[i], x, y); if (s.c[i].bpp == 4 && s.cf != 13) { es_<u32>(p, g == ~0u ? sw(cor) : sw((cor & g) | (r32(p) & ~g))); } else es_cor(s, p, (f4){(float)(cor >> 16 & 255), (float)(cor >> 8 & 255), (float)(cor & 255), (float)(cor >> 24)} / 255.f, 0x01010101); }
            if (s.z_ && zm) for (u32 x = s.x0; x < s.x1; x++) { if (s.zf == 1) { if (m & 1) w16(s.z + y * s.zp + x * 2, zv); } else { u32 p = s.z + y * s.zp + x * 4; w32(p, zm == ~0u ? zv : (zv & zm) | (r32(p) & ~zm)); } }
        }
    });
}

// ---------------- montagem ----------------
struct Pt { float x, y, z, iw, nz; float v[14][4]; };   // v já dividido por w; entradas do fragmento 1 a 13
static void vertice_de(u32 idx, float in[16][4]) {
    for (int i = 0; i < 16; i++) {
        u32 f = REG(0x1740 + 4 * i), n = f >> 4 & 15; if (!n) { memcpy(in[i], R.atual[i], 16); continue; }
        u32 fr = f >> 16, k = fr > 1 ? idx / fr : idx, d = REG(0x1680 + 4 * i), a = rsx_endereco(d >> 31, (d & 0x7FFFFFFF) + REG(0x1738) + (k + REG(0x173C)) * (f >> 8 & 255)); in[i][0] = in[i][1] = in[i][2] = 0; in[i][3] = 1; if (n > 4) n = 4;
        switch (f & 15) {
            case 1: for (u32 c = 0; c < n; c++) in[i][c] = (2 * (s16)r16(a + 2 * c) + 1) / 65535.f; break; case 2: for (u32 c = 0; c < n; c++) in[i][c] = rf32(a + 4 * c); break; case 3: for (u32 c = 0; c < n; c++) in[i][c] = meio(r16(a + 2 * c)); break;
            case 4: for (u32 c = 0; c < n; c++) in[i][c] = r8(a + c) / 255.f; break; case 5: for (u32 c = 0; c < n; c++) in[i][c] = (s16)r16(a + 2 * c); break; case 7: for (u32 c = 0; c < n; c++) in[i][c] = r8(a + c); break;
            case 6: { u32 v = r32(a); in[i][0] = std::fmax((s32)(v << 21) / 2147483648.f, -1.f); in[i][1] = std::fmax((s32)(v << 10 & 0xFFE00000) / 2147483648.f, -1.f); in[i][2] = std::fmax((s32)(v & 0xFFC00000) / 2147483648.f, -1.f); break; }
            default: throw Falha{"formato de vértice desconhecido"};
        }
    }
}
static Pt projeta(const Vert& v) {
    Pt p; float w = v.o[0][3], iw = 1 / w; p.iw = iw; p.x = v.o[0][0] * iw * regf(0xA30) + regf(0xA20); p.y = v.o[0][1] * iw * regf(0xA34) + regf(0xA24); p.nz = v.o[0][2] * iw; p.z = p.nz * regf(0xA38) + regf(0xA28);
    static const u8 de[14] = {0, 1, 2, 5, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16}; for (int i = 1; i < 14; i++) for (int k = 0; k < 4; k++) p.v[i][k] = v.o[de[i]][k] * iw; return p;
}
struct Tri { Pt p[3]; bool frente; float area; u8 pontilha = 0; };   // pontilha: 1 padrão de área, 2 de linha
struct Desenho { std::vector<Tri> t; Sup s; const Fp* fp; Amostra tx[16]; u32 ctl; };
static u8 pontilha = 0;
static void poe_tri(Desenho& d, const Vert& a, const Vert& b, const Vert& c, bool larga = false) {
    const Vert* v[3] = {&a, &b, &c}; Vert corte[4]; int n = 0; constexpr float E = 1e-5f;
    for (int i = 0; i < 3; i++) { const Vert &p = *v[i], &q = *v[(i + 1) % 3]; float wp = p.o[0][3], wq = q.o[0][3]; if (wp >= E) corte[n++] = p; if ((wp >= E) != (wq >= E)) { float t = (E - wp) / (wq - wp); Vert r; for (int k = 0; k < 17 * 4; k++) (&r.o[0][0])[k] = (&p.o[0][0])[k] + t * ((&q.o[0][0])[k] - (&p.o[0][0])[k]); corte[n++] = r; } }
    for (int i = 2; i < n; i++) {
        Tri t; t.p[0] = projeta(corte[0]); t.p[1] = projeta(corte[i - 1]); t.p[2] = projeta(corte[i]); double ar = (double)(t.p[1].x - t.p[0].x) * (t.p[2].y - t.p[0].y) - (double)(t.p[2].x - t.p[0].x) * (t.p[1].y - t.p[0].y); if (!(std::fabs(ar) > 1e-9) || !std::isfinite(ar)) continue;
        bool horario = ar > 0;  // na tela, com y para baixo
        t.frente = larga || (REG(0x1834) == 0x900 ? horario : !horario); if (!larga && (REG(0x183C) & 1)) { u32 f = REG(0x1830); if (f == 0x408 || (f == 0x404 && t.frente) || (f == 0x405 && !t.frente)) continue; }
        if (!horario) std::swap(t.p[1], t.p[2]); t.area = (float)std::fabs(ar); t.pontilha = pontilha; d.t.push_back(t);
    }
}
static void poe_linha(Desenho& d, const Vert& a, const Vert& b, float larg) {
    float sx = regf(0xA30), sy = regf(0xA34); if (a.o[0][3] < 1e-5f || b.o[0][3] < 1e-5f || !sx || !sy) return; float x0 = a.o[0][0] / a.o[0][3] * sx, y0 = a.o[0][1] / a.o[0][3] * sy, x1 = b.o[0][0] / b.o[0][3] * sx, y1 = b.o[0][1] / b.o[0][3] * sy; bool deitada = std::fabs(x1 - x0) >= std::fabs(y1 - y0); float h = std::fmax(larg, 1.f) / 2;
    auto m = [&](const Vert& v, float s) { Vert r = v; if (deitada) r.o[0][1] += s * h / sy * v.o[0][3]; else r.o[0][0] += s * h / sx * v.o[0][3]; return r; };
    auto faz = [&](const Vert& a, const Vert& b) { Vert p = m(a, -1), q = m(a, 1), r = m(b, 1), s = m(b, -1); poe_tri(d, p, q, r, true); poe_tri(d, p, r, s, true); };
    if (!(REG(0x1DB4) & 1)) return faz(a, b);
    u32 pd = REG(0x1DB8), fat = std::max(pd & 0xFFFF, 1u), pad = pd >> 16; float n = std::fmax(std::fabs(x1 - x0), std::fabs(y1 - y0)); if (!(n > 0) || n > 16384) return;
    auto em = [&](float t) { Vert r; for (int k = 0; k < 17 * 4; k++) (&r.o[0][0])[k] = (&a.o[0][0])[k] + t * ((&b.o[0][0])[k] - (&a.o[0][0])[k]); return r; };
    for (float x = 0; x < n;) { u32 bit = (u32)(x / fat) & 15; float f = x; while (f < n && ((u32)(f / fat) & 15) == bit) f += 1; if (pad >> bit & 1) faz(em(x / n), em(std::fmin(f, n) / n)); x = f; }
}
static void poe_ponto(Desenho& d, const Vert& a, float t) {
    float sx = regf(0xA30), sy = regf(0xA34), w = a.o[0][3]; if (w < 1e-5f || !sx || !sy) return; t = std::fmax(t, 1.f) / 2; auto m = [&](float x, float y) { Vert r = a; r.o[0][0] += x * t / sx * w; r.o[0][1] += y * t / sy * w; return r; }; Vert p = m(-1, -1), q = m(1, -1), r = m(1, 1), s = m(-1, 1); poe_tri(d, p, q, r, true); poe_tri(d, p, r, s, true);
}

static void preenche(const Desenho& d, const Tri& t, int faixa, int faixas) {
    const Sup& s = d.s; const Pt* p = t.p;
    // vértices em 1/16 de ponto, para bordas vizinhas não deixarem buraco
    s64 X[3], Y[3]; for (int i = 0; i < 3; i++) { X[i] = llrintf(std::fmin(std::fmax(p[i].x, -32000.f), 32000.f) * 16); Y[i] = llrintf(std::fmin(std::fmax(p[i].y, -32000.f), 32000.f) * 16); }
    int x0 = std::max<s64>(s.x0, (std::min({X[0], X[1], X[2]}) - 8) >> 4), x1 = std::min<s64>(s.x1, ((std::max({X[0], X[1], X[2]}) + 8) >> 4) + 1), y0 = std::max<s64>(s.y0, (std::min({Y[0], Y[1], Y[2]}) - 8) >> 4), y1 = std::min<s64>(s.y1, ((std::max({Y[0], Y[1], Y[2]}) + 8) >> 4) + 1);
    if (x0 >= x1 || y0 >= y1) return; x0 &= ~1; y0 &= ~1;
    s64 A[3], B[3], C[3]; for (int i = 0; i < 3; i++) { int j = (i + 1) % 3, k = (i + 2) % 3; A[i] = Y[j] - Y[k]; B[i] = X[k] - X[j]; C[i] = X[j] * Y[k] - X[k] * Y[j]; bool topo = A[i] == 0 && B[i] > 0, esq = A[i] > 0; if (!topo && !esq) C[i] -= 1; }
    s64 area = A[0] * X[0] + B[0] * Y[0] + X[1] * Y[2] - X[2] * Y[1]; if (area <= 0) return; float ia = 1.f / area;
    bool zt = s.z_ && (REG(0xA74) & 1), ze = zt && (REG(0xA70) & 1), st = s.z_ && s.zf == 2 && (REG(0x348) & 1), mist_ = REG(0x310) & 1, alfa = REG(0x304) & 1; u32 zf = REG(0xA6C), cm = REG(0x324), zmax = s.zf == 1 ? 0xFFFF : 0xFFFFFF; float ref = s.cf == 11 || s.cf == 12 ? regf(0x30C) : (REG(0x30C) & 0xFFFF) / 255.f; bool sai_z = d.ctl & 0x0E, r32_ = d.ctl & 0x40;
    bool plano = REG(0x368) == 0x1D00, corta_z = REG(0x1D7C) & 1; u32 lado = !t.frente && (REG(0x328) & 1) ? 0x20 : 0;  // o verso tem estêncil próprio
    u32 sf = REG(0x350 - lado), sr = REG(0x354 - lado) & 255, sm = REG(0x358 - lado) & 255, o1 = REG(0x35C - lado), o2 = REG(0x360 - lado), o3 = REG(0x364 - lado), swm = REG(0x34C - lado) & 255; float desl = 0;
    if (REG(0xA68) & 1) desl = regf(0xA7C) / zmax;
    auto op = [&](u32 o, u32 v) -> u32 { switch (o) { case 0: return 0; case 0x150A: return ~v & 255; case 0x1E01: return sr; case 0x1E02: return v < 255 ? v + 1 : 255; case 0x1E03: return v ? v - 1 : 0; case 0x8507: return (v + 1) & 255; case 0x8508: return (v - 1) & 255; default: return v; } };
    const Mist mi = le_mist(); const int facil = d.fp->facil;
    Quadra q; memset(q.r, 0, sizeof q.r); memset(q.h, 0, sizeof q.h);
    for (int y = y0; y < y1; y += 2) {
        if ((y >> 4) % faixas != faixa) continue;
        // onde a linha de quadras entra e sai do triângulo
        int xa = x0, xb = x1;
        for (int i = 0; i < 3; i++) {
            s64 e0 = std::max(B[i] * (y * 16 + 8), B[i] * (y * 16 + 24)) + C[i];   // o melhor dos dois
            if (A[i] == 0) { if (e0 < 0) xb = xa; } else { double z = -(double)e0 / (double)A[i]; z = (z - 8) / 16; if (A[i] > 0) xa = std::max<s64>(xa, (s64)std::floor(z) - 1); else xb = std::min<s64>(xb, (s64)std::ceil(z) + 2); }
        }
        xa &= ~1;
        for (int x = xa; x < xb; x += 2) {
            i4 m; f4 l[3];
            for (int i = 0; i < 3; i++) { s64 e = A[i] * (x * 16 + 8) + B[i] * (y * 16 + 8) + C[i], dx = A[i] * 16, dy = B[i] * 16; s64 v[4] = {e, e + dx, e + dy, e + dx + dy}; for (int n = 0; n < 4; n++) { if (!i) m[n] = -1; if (v[n] < 0) m[n] = 0; l[i][n] = v[n] * ia; } }
            for (int n = 0; n < 4; n++) { int px = x + (n & 1), py = y + (n >> 1); if (px < (int)s.x0 || px >= (int)s.x1 || py < (int)s.y0 || py >= (int)s.y1) m[n] = 0; }
            if (t.pontilha == 1) for (int n = 0; n < 4; n++) { int px = x + (n & 1), py = y + (n >> 1); if (!(REG(0x1480 + 4 * (py & 31)) >> ((px & 31) ^ 24) & 1)) m[n] = 0; }
            if (!(m[0] | m[1] | m[2] | m[3])) continue;
            f4 z = l[0] * p[0].z + l[1] * p[1].z + l[2] * p[2].z + desl; if (corta_z) { f4 nz = l[0] * p[0].nz + l[1] * p[1].nz + l[2] * p[2].nz; m &= (nz >= -1.00001f) & (nz <= 1.00001f); if (!(m[0] | m[1] | m[2] | m[3])) continue; } z = mn(mx(z, (f4)0.f), (f4)1.f); u32 zi[4], za[4] = {}, zp_[4] = {};
            auto testa = [&] {
                for (int n = 0; n < 4; n++) { if (!m[n]) continue; zi[n] = (u32)((double)z[n] * zmax + .5); if (!s.z_) continue; int px = x + (n & 1), py = y + (n >> 1); zp_[n] = s.z + py * s.zp + px * (s.zf == 1 ? 2 : 4); u32 v = s.zf == 1 ? r16(zp_[n]) : r32(zp_[n]); za[n] = v; u32 zv = s.zf == 1 ? v : v >> 8;
                    if (st) { u32 a = v & 255; if (!compara(sf, (float)(sr & sm), (float)(a & sm))) { w32(zp_[n], (v & ~swm) | (op(o1, a) & swm)); m[n] = 0; continue; } }
                    bool ok = !zt || [&] { switch (zf & 7) { case 0: return false; case 1: return zi[n] < zv; case 2: return zi[n] == zv; case 3: return zi[n] <= zv; case 4: return zi[n] > zv; case 5: return zi[n] != zv; case 6: return zi[n] >= zv; default: return true; } }();
                    if (!ok) { if (st) w32(zp_[n], (v & ~swm) | (op(o2, v & 255) & swm)); m[n] = 0; } }
            };
            if (!sai_z) testa(); if (!(m[0] | m[1] | m[2] | m[3])) continue;
            f4 iw = l[0] * p[0].iw + l[1] * p[1].iw + l[2] * p[2].iw, w = 1.f / iw; u32 le = d.fp->le_ent;
            if (facil && !plano) {
                auto va = [&](int i, f4* o) { for (int k = 0; k < 4; k++) o[k] = (l[0] * p[0].v[i][k] + l[1] * p[1].v[i][k] + l[2] * p[2].v[i][k]) * w; }; f4* c = d.fp->meio_ ? q.h[0] : q.r[0];
                if (facil == 1) va(d.fp->ent_c, c);
                else { f4 t[4]; va(d.fp->ent_t, t); const Amostra& a = d.tx[d.fp->tex]; float du = std::fmax(std::fabs(t[0][1] - t[0][0]), std::fabs(t[0][2] - t[0][0])) * (a.sem_norma ? 1 : a.fl), dv = std::fmax(std::fabs(t[1][1] - t[1][0]), std::fabs(t[1][2] - t[1][0])) * (a.sem_norma ? 1 : a.fa); bool li = std::fmax(du, dv) > 1 ? a.linear_min : a.linear_mag;
                    for (int n = 0; n < 4; n++) if (m[n]) { f4 x_ = amostra(a, t[0][n], t[1][n], li, t[2][n]); for (int k = 0; k < 4; k++) c[k][n] = x_[k]; } if (facil == 3) { va(d.fp->ent_c, t); for (int k = 0; k < 4; k++) c[k] *= t[k]; } }
            } else {
            q.ent[0][0] = (f4){0, 1, 0, 1} + x + .5f; q.ent[0][1] = (f4){0, 0, 1, 1} + y + .5f; q.ent[0][2] = z; q.ent[0][3] = iw; for (int k = 0; k < 4; k++) q.ent[14][k] = t.frente ? 1.f : -1.f;
            for (int i = 1; i < 14; i++) if (le >> i & 1) for (int k = 0; k < 4; k++) q.ent[i][k] = plano && i < 3 ? (f4)(p[2].v[i][k] / p[2].iw) : (l[0] * p[0].v[i][k] + l[1] * p[1].v[i][k] + l[2] * p[2].v[i][k]) * w;
            memset(q.r, 0, d.fp->usa_r * sizeof q.r[0]); memset(q.h, 0, d.fp->usa_h * sizeof q.h[0]); for (auto& c : q.cc) c = 0; q.viva = -1; roda_fp(*d.fp, d.tx, q, 0, d.fp->ins.size(), (i4)-1, nullptr); m &= q.viva;
            }
            if (sai_z) { z = mn(mx(q.r[1][2], (f4)0.f), (f4)1.f); testa(); }
            for (int n = 0; n < 4; n++) {
                if (!m[n]) continue; f4* c = r32_ ? q.r[0] : q.h[0]; f4 cor = (f4){c[0][n], c[1][n], c[2][n], c[3][n]}; if (alfa && !compara(REG(0x308), cor[3], ref)) continue;
                if (s.z_ && (ze || st)) { if (s.zf == 1) { if (ze) w16(zp_[n], zi[n]); } else { u32 v = za[n]; if (ze) v = (v & 255) | zi[n] << 8; if (st) v = (v & ~swm) | (op(o3, za[n] & 255) & swm); w32(zp_[n], v); } }
                if (!cm) continue;
                for (int i = 0; i < s.n; i++) { static const u8 rr[4] = {0, 2, 3, 4}, hh[4] = {0, 4, 6, 8}; if (i) { f4* e = r32_ ? q.r[rr[i]] : q.h[hh[i]]; cor = (f4){e[0][n], e[1][n], e[2][n], e[3][n]}; } u32 a = onde_cor(s, s.c[i], x + (n & 1), y + (n >> 1)); f4 f = mist_ ? mistura(mi, s.cf < 11 || s.cf > 13 ? mn(mx(cor, (f4)0.f), (f4)1.f) : cor, le_cor(s, a)) : cor; es_cor(s, a, f, cm); }
            }
        }
    }
}

void rsx_desenha() {
    std::vector<u32> idx; std::vector<Vert> vs; bool ind = false;
    for (auto& f : R.faixas) { ind |= f.indice; for (u32 i = 0; i < f.n; i++) idx.push_back(f.ini + i); }
    Desenho d; d.s = pega_sup(); if (d.s.x1 <= d.s.x0 || d.s.y1 <= d.s.y0) return; if (!d.s.n && !d.s.z_) return;
    if (ind) { u32 t = REG(0x1820), b = rsx_endereco(t & 1, REG(0x181C)); for (auto& i : idx) i = (t & 0x10) ? r16(b + i * 2) : r32(b + i * 4); if (REG(0x1FD8) & 1) {} }
    float in[16][4];
    if (!R.soltos.empty()) {   // vértices inteiros no fluxo de comandos
        u32 pv = 0; for (int i = 0; i < 16; i++) { u32 f = REG(0x1740 + 4 * i), n = f >> 4 & 15; static const u8 t[8] = {0, 2, 4, 2, 1, 2, 4, 1}; if (n) pv += (((f & 15) == 6 ? 4 : n * t[f & 7]) + 3) / 4; }
        for (size_t o = 0; pv && o + pv <= R.soltos.size(); o += pv) { size_t p = o; for (int i = 0; i < 16; i++) { u32 f = REG(0x1740 + 4 * i), n = f >> 4 & 15; memcpy(in[i], R.atual[i], 16); if (!n) continue; in[i][0] = in[i][1] = in[i][2] = 0; in[i][3] = 1; if ((f & 15) == 2) for (u32 c = 0; c < n && c < 4; c++) memcpy(&in[i][c], &R.soltos[p++], 4); else if ((f & 15) == 4) { u32 v = R.soltos[p++]; for (u32 c = 0; c < n && c < 4; c++) in[i][c] = (v >> (24 - 8 * c) & 255) / 255.f; } else throw Falha{"formato de vértice no fluxo ainda não suportado"}; } vs.emplace_back(); roda_vp(in, vs.back()); }
    } else if (!R.imediatos.empty()) { vs.resize(R.imediatos.size()); for (size_t i = 0; i < vs.size(); i++) roda_vp((const float(*)[4])R.imediatos[i].data(), vs[i]); }
    else {
        std::unordered_map<u32, u32> ja; vs.reserve(idx.size()); std::vector<u32> pos(idx.size());
        for (size_t i = 0; i < idx.size(); i++) { if (idx[i] == 0xFFFFFFFF || (ind && (REG(0x1820) & 0x10) && idx[i] == 0xFFFF && (REG(0x1DAC) & 1))) { pos[i] = ~0u; continue; } auto [k, novo] = ja.try_emplace(idx[i], (u32)vs.size()); if (novo) { vertice_de(idx[i], in); vs.emplace_back(); roda_vp(in, vs.back()); } pos[i] = k->second; }
        idx.swap(pos);
    }
    if (idx.empty()) { idx.resize(vs.size()); for (size_t i = 0; i < vs.size(); i++) idx[i] = i; }
    d.ctl = REG(0x1D60); d.fp = &pega_fp(); u32 usa = 0; for (auto& f : d.fp->ins) if (!f.fluxo && (f.op == 23 || f.op == 24 || f.op == 25 || f.op == 47 || f.op == 49)) usa |= 1u << f.tex; for (auto& [k, t] : texturas) t.usada = false; if (texturas.size() > 256) texturas.clear(); for (int i = 0; i < 16; i++) if (usa >> i & 1) d.tx[i] = pega_textura(i);
    float larg = (REG(0x3B8) & 0x1FF) / 8.f, pt = regf(0x1EE0); bool psiz = REG(0x1EE4) & 1; u32 mf = REG(0x1828), mv = REG(0x182C), modo = mf;
    auto lado = [&](const Vert& a, const Vert& b, const Vert& c) {   // cada lado do triângulo tem seu modo: cheio, linha ou ponto
        if (mf == mv) return; float ax = a.o[0][0] / a.o[0][3], ay = a.o[0][1] / a.o[0][3], ar = ((b.o[0][0] / b.o[0][3] - ax) * (c.o[0][1] / c.o[0][3] - ay) - (c.o[0][0] / c.o[0][3] - ax) * (b.o[0][1] / b.o[0][3] - ay)) * regf(0xA30) * regf(0xA34);
        modo = (REG(0x1834) == 0x900 ? ar > 0 : ar < 0) ? mf : mv;
    };
    auto parte = [&](size_t a, size_t b) {
        size_t n = b - a; auto v = [&](size_t i) -> const Vert& { return vs[idx[a + i]]; };
        auto tri = [&](size_t i, size_t j, size_t k) { lado(v(i), v(j), v(k)); if (modo == 0x1B01) { poe_linha(d, v(i), v(j), larg); poe_linha(d, v(j), v(k), larg); poe_linha(d, v(k), v(i), larg); } else if (modo == 0x1B00) { poe_ponto(d, v(i), pt); poe_ponto(d, v(j), pt); poe_ponto(d, v(k), pt); } else poe_tri(d, v(i), v(j), v(k)); };
        const u8 pa = (REG(0x147C) & 1) && modo == 0x1B02 ? 1 : 0; pontilha = R.primitiva > 5 ? pa : 0;
        switch (R.primitiva) {
            case 1: pontilha = 0; for (size_t i = 0; i < n; i++) poe_ponto(d, v(i), psiz && v(i).o[6][0] > 0 ? v(i).o[6][0] : pt); break; case 2: for (size_t i = 0; i + 1 < n; i += 2) poe_linha(d, v(i), v(i + 1), larg); break; case 3: case 4: for (size_t i = 0; i + 1 < n; i++) poe_linha(d, v(i), v(i + 1), larg); if (R.primitiva == 3 && n > 2) poe_linha(d, v(n - 1), v(0), larg); break;
            case 5: pontilha = pa; for (size_t i = 0; i + 2 < n; i += 3) tri(i, i + 1, i + 2); break; case 6: for (size_t i = 0; i + 2 < n; i++) (i & 1) ? tri(i + 1, i, i + 2) : tri(i, i + 1, i + 2); break; case 7: for (size_t i = 1; i + 1 < n; i++) tri(0, i, i + 1); break;
            case 8: for (size_t i = 0; i + 3 < n; i += 4) { lado(v(i), v(i + 1), v(i + 2)); if (modo == 0x1B01) { for (int k = 0; k < 4; k++) poe_linha(d, v(i + k), v(i + (k + 1) % 4), larg); continue; } tri(i, i + 1, i + 2); tri(i, i + 2, i + 3); } break; case 9: for (size_t i = 0; i + 3 < n; i += 2) { tri(i, i + 1, i + 2); tri(i + 2, i + 1, i + 3); } break;
            case 10: if (n > 2) lado(v(0), v(1), v(2)); if (modo == 0x1B01) { for (size_t i = 0; i < n; i++) poe_linha(d, v(i), v((i + 1) % n), larg); } else if (modo == 0x1B00) { for (size_t i = 0; i < n; i++) poe_ponto(d, v(i), pt); } else for (size_t i = 1; i + 1 < n; i++) tri(0, i, i + 1); break;
        }
    };
    size_t a = 0; for (size_t i = 0; i <= idx.size(); i++) if (i == idx.size() || idx[i] == ~0u) { if (i > a) parte(a, i); a = i + 1; }
    DETALHE("desenho: tipo %u, %zu vértices, %zu índices, %zu triângulos, %zu soltos, %zu imediatos, sup %ux%u cor %x", R.primitiva, vs.size(), idx.size(), d.t.size(), R.soltos.size(), R.imediatos.size(), d.s.x1, d.s.y1, d.s.cf); if (nivel_registro > 2 && !vs.empty()) registra("  escala %g %g %g desl %g %g %g corte %x z %x/%x cull %x poli %x cond %x mrt %x", regf(0xA30), regf(0xA34), regf(0xA38), regf(0xA20), regf(0xA24), regf(0xA28), REG(0x1D7C), REG(0xA74), REG(0xA6C), REG(0x183C), REG(0x1828), REG(0x324), REG(0x220)), registra("  v0 %g %g %g %g cor %g %g %g %g", vs[0].o[0][0], vs[0].o[0][1], vs[0].o[0][2], vs[0].o[0][3], vs[0].o[1][0], vs[0].o[1][1], vs[0].o[1][2], vs[0].o[1][3]);
    if (nivel_registro > 2) { registra("  ctl %x fp %x z %d zf %x zp %u sup %u,%u-%u,%u", d.ctl, REG(0x8E4), d.s.z_, d.s.zf, d.s.zp, d.s.x0, d.s.y0, d.s.x1, d.s.y1); for (auto& f : d.fp->ins) registra("   fp op %d dst %d meio %d masc %x ent %d s0 %d:%d s1 %d:%d s2 %d:%d prec %d sat %d esc %d cc %d cond %d fluxo %d n %d", f.op, f.dst, f.dmeio, f.masc, f.ent, f.s[0].tipo, f.s[0].idx, f.s[1].tipo, f.s[1].idx, f.s[2].tipo, f.s[2].idx, f.prec, f.sat, f.esc, f.cc, f.cond, f.fluxo, f.n); }
    if (d.t.empty()) return;
    double soma = 0; for (auto& t : d.t) soma += std::fmin(t.area, 4e6f); int n = soma < 2000 ? 1 : 8; std::string erro; std::mutex me;
    trabalho_paralelo(n, [&](int f) { try { for (auto& t : d.t) preenche(d, t, f, n); } catch (Falha& e) { std::lock_guard<std::mutex> g(me); erro = e.texto; } });
    if (!erro.empty()) throw Falha{erro};
}
