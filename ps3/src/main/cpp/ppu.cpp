#include "ppu.h"
#include <cfenv>
#include <cmath>
#include <limits>

#define RT ((o >> 21) & 31)
#define RA ((o >> 16) & 31)
#define RB ((o >> 11) & 31)
#define RC ((o >> 6) & 31)
#define SI ((s64)(s16)o)
#define UI ((u64)(u16)o)
#define G c.gpr
#define A0 (RA ? G[RA] : 0)
#define EAD ((u32)(A0 + SI))
#define EAX ((u32)(A0 + G[RB]))
#define EADS ((u32)(A0 + (s64)(s16)(o & 0xFFFC)))
#define REC(v) do { if (o & 1) cr0(c, (s64)(v)); } while (0)
#define OP [](Ppu & c, u32 o)

std::atomic<bool> parando{false};
static std::mutex trancas[256];
std::mutex& tranca_linha(u32 a) { return trancas[(a >> 7) & 255]; }

static OpPpu T0[64], T19[1024], T30[16], T31[1024], T59[32], T63[1024], TV[2048], TVA[64];

template <class T> static inline u8 cmp(Ppu& c, T a, T b) { return (a < b ? 8 : a > b ? 4 : 2) | c.so; }
static inline void cr0(Ppu& c, s64 v) { c.cr[0] = cmp<s64>(c, v, 0); }
static u32 junta_cr(Ppu& c) { u32 v = 0; for (int i = 0; i < 8; i++) v = v << 4 | c.cr[i]; return v; }
static inline bool bit_cr(Ppu& c, u32 b) { return c.cr[b >> 2] >> (3 - (b & 3)) & 1; }
static inline void poe_cr(Ppu& c, u32 b, bool v) { u8 m = 8 >> (b & 3); c.cr[b >> 2] = v ? c.cr[b >> 2] | m : c.cr[b >> 2] & ~m; }
static inline void poe_ov(Ppu& c, bool v) { c.ov = v; c.so |= v; }
static inline u64 mascara(u32 mb, u32 me) {  // bits mb..me, contando do mais alto, dando a volta
    u64 a = ~0ull >> mb, b = ~0ull << (63 - me);
    return mb <= me ? a & b : a | b;
}
static inline u64 rol64(u64 v, u32 n) { n &= 63; return n ? v << n | v >> (64 - n) : v; }
static inline u32 rol32(u32 v, u32 n) { n &= 31; return n ? v << n | v >> (32 - n) : v; }
static inline u64 rol32d(u64 v, u32 n) { u32 r = rol32((u32)v, n); return (u64)r << 32 | r; }

// Soma com vai-um; serve a todas as somas e subtrações.
static inline u64 soma(Ppu& c, u64 a, u64 b, u64 vai, bool grava_ca, bool oe) {
    u64 r = a + b + vai;
    if (grava_ca) c.ca = r < a || (vai && r == a);
    if (oe) poe_ov(c, (s64)((a ^ r) & (b ^ r)) < 0);
    return r;
}
#define OE ((o >> 10) & 1)

static void salta(Ppu& c, u32 o, u64 alvo) {
    u32 bo = RT, bi = RA;
    bool ok = true;
    if (!(bo & 4)) { c.ctr--; ok = (c.ctr != 0) != ((bo >> 1) & 1); }
    if (!(bo & 16)) ok = ok && bit_cr(c, bi) == ((bo >> 3) & 1);
    if (o & 1) c.lr = c.pc;
    if (ok) c.pc = (u32)alvo & ~3u;
}

// ---- ponto flutuante ----
static inline u64 bits(double d) { u64 v; memcpy(&v, &d, 8); return v; }
static inline double dbl(u64 v) { double d; memcpy(&d, &v, 8); return d; }
static inline u32 bitsf(float f) { u32 v; memcpy(&v, &f, 4); return v; }
static inline float flt(u32 v) { float f; memcpy(&f, &v, 4); return f; }
static const double NAN_PADRAO = dbl(0x7FF8000000000000ull);
static inline double quieto(double d) { return dbl(bits(d) | 0x0008000000000000ull); }
// Um NaN de entrada passa adiante; um NaN novo é sempre o padrão do console.
static inline double nan3(double r, double a, double b, double m) {
    if (__builtin_expect(r == r, 1)) return r;
    if (a != a) return quieto(a);
    if (b != b) return quieto(b);
    if (m != m) return quieto(m);
    return NAN_PADRAO;
}
static inline double nan2(double r, double a, double b) { return nan3(r, a, b, 0.0); }
static inline double simples(double d) {
    if (d != d) return dbl(bits(d) & ~0x1FFFFFFFull);
    return (double)(float)d;
}
static u32 classe(double d) {
    switch (std::fpclassify(d)) {
        case FP_NAN: return 0x11;
        case FP_INFINITE: return std::signbit(d) ? 0x09 : 0x05;
        case FP_ZERO: return std::signbit(d) ? 0x12 : 0x02;
        case FP_SUBNORMAL: return std::signbit(d) ? 0x18 : 0x14;
        default: return std::signbit(d) ? 0x08 : 0x04;
    }
}
static inline void poe_f(Ppu& c, u32 o, double r) {
    c.fpr[RT] = r;
    if (o & 1) { c.fpscr = (c.fpscr & ~0x1F000u) | classe(r) << 12; c.cr[1] = c.fpscr >> 28; }
}
static void arredonda(u32 fpscr) {
    static const int m[4] = {FE_TONEAREST, FE_TOWARDZERO, FE_UPWARD, FE_DOWNWARD};
    fesetround(m[fpscr & 3]);
}
#define FA c.fpr[RA]
#define FB c.fpr[RB]
#define FC c.fpr[RC]
#define FBIN(expr) poe_f(c, o, nan2(expr, FA, FB))

static double arredonda_modo(double b, int modo) {
    switch (modo) { case 1: return std::trunc(b); case 2: return std::ceil(b); case 3: return std::floor(b); default: return std::nearbyint(b); }
}
static u64 para_s32(double b, int modo) {
    double r = arredonda_modo(b, modo);
    s32 v = b != b ? INT32_MIN : r >= 2147483648.0 ? INT32_MAX : r < -2147483648.0 ? INT32_MIN : (s32)r;
    return (u64)(s64)v;  // o console repete o sinal nos 32 bits altos
}
static u64 para_s64(double b, int modo) {
    double r = arredonda_modo(b, modo);
    return b != b ? (u64)INT64_MIN : r >= 9223372036854775808.0 ? (u64)INT64_MAX : r < -9223372036854775808.0 ? (u64)INT64_MIN : (u64)(s64)r;
}
static void compara_f(Ppu& c, u32 o) {
    double a = FA, b = FB;
    u8 v = a < b ? 8 : a > b ? 4 : a == b ? 2 : 1;
    c.cr[RT >> 2] = v; c.fpscr = (c.fpscr & ~0xF000u) | v << 12;
}
// lfs e stfs: a passagem entre 32 e 64 bits mexe só nos bits, sem avisar NaN.
static inline double de32(u32 v) {
    if ((v & 0x7F800000) == 0x7F800000 && (v & 0x7FFFFF)) return dbl((u64)(v & 0x80000000) << 32 | 0x7FF0000000000000ull | (u64)(v & 0x7FFFFF) << 29);
    return (double)flt(v);
}
static inline u32 para32(double d) {
    u64 v = bits(d); u32 e = v >> 52 & 0x7FF;
    if (e > 896 || !(v << 1)) return (v >> 32 & 0xC0000000) | (v >> 29 & 0x3FFFFFFF);
    if (e < 874) return v >> 32 & 0x80000000;
    return (u32)(v >> 32 & 0x80000000) | (u32)(((v & 0xFFFFFFFFFFFFFull) | 1ull << 52) >> (29 + 897 - e));
}

// ---- vetores ----
#define VD c.vr[RT]
#define VA c.vr[RA]
#define VB c.vr[RB]
#define VC c.vr[RC]
#define VOP(...) [](Ppu & c, u32 o) { V128 a = VA, b = VB, r; (void)a; (void)b; __VA_ARGS__; VD = r; }
#define PB for (int i = 0; i < 16; i++)
#define PH for (int i = 0; i < 8; i++)
#define PW for (int i = 0; i < 4; i++)
template <class T, class U> static inline T sat(Ppu& c, U v) {
    U lo = (U)std::numeric_limits<T>::min(), hi = (U)std::numeric_limits<T>::max();
    if (v < lo) { c.vscr |= 1; return (T)lo; }
    if (v > hi) { c.vscr |= 1; return (T)hi; }
    return (T)v;
}
static inline float fz(float f) { u32 v = bitsf(f); return (v & 0x7F800000) ? f : flt(v & 0x80000000); }
static inline float vnan(float r, float a, float b, float m = 0) {
    if (__builtin_expect(r == r, 1)) return fz(r);
    if (a != a) return flt(bitsf(a) | 0x400000);
    if (b != b) return flt(bitsf(b) | 0x400000);
    if (m != m) return flt(bitsf(m) | 0x400000);
    return flt(0x7FC00000);
}
static void rec_v(Ppu& c, u32 o, V128& r) {
    if (o & 0x400) c.cr[6] = (r.q == ~(u128)0 ? 8 : 0) | (r.q == 0 ? 2 : 0);
}
#define VCMP(P, campo, tipo, expr) [](Ppu & c, u32 o) { V128 a = VA, b = VB, r; P r.campo[i] = (expr) ? (tipo)~0 : 0; rec_v(c, o, r); VD = r; }

static void vec_carrega_parte(Ppu& c, u32 ea, u32 d, bool esq) {
    V128 v = rv(ea), r; r.q = 0; int n = ea & 15;
    if (esq) { for (int i = n; i < 16; i++) r.B(i - n) = v.B(i); }
    else { for (int i = 0; i < n; i++) r.B(16 - n + i) = v.B(i); }
    c.vr[d] = r;
}
static void vec_guarda_parte(Ppu& c, u32 ea, u32 s, bool esq) {
    V128 v = c.vr[s]; int n = ea & 15; u32 base = ea & ~15u;
    if (esq) { for (int i = 0; i < 16 - n; i++) w8(ea + i, v.B(i)); }
    else { for (int i = 0; i < n; i++) w8(base + i, v.B(16 - n + i)); }
}
static void reserva(Ppu& c, u32 a, int tam) { c.raddr = a; c.rtam = tam; c.rval = tam == 8 ? __atomic_load_n((u64*)(M + (a & ~7u)), __ATOMIC_ACQUIRE) : __atomic_load_n((u32*)(M + (a & ~3u)), __ATOMIC_ACQUIRE); }
static void condicional(Ppu& c, u32 a, int tam, u64 v) {
    bool ok = false;
    if (c.rtam == tam && c.raddr == a) {
        std::lock_guard<std::mutex> g(tranca_linha(a));
        if (tam == 8) { u64 e = c.rval; ok = __atomic_compare_exchange_n((u64*)(M + (a & ~7u)), &e, sw(v), false, __ATOMIC_SEQ_CST, __ATOMIC_ACQUIRE); }
        else { u32 e = (u32)c.rval; ok = __atomic_compare_exchange_n((u32*)(M + (a & ~3u)), &e, sw((u32)v), false, __ATOMIC_SEQ_CST, __ATOMIC_ACQUIRE); }
    }
    c.rtam = 0; c.cr[0] = (ok ? 2 : 0) | c.so;
}
static void invalida(Ppu& c, u32 o) {
    char s[96]; snprintf(s, sizeof s, "instrução desconhecida 0x%08x em 0x%08x", o, c.pc - 4); throw Falha{s};
}
static u64 le_spr(Ppu& c, u32 n) {
    switch (n) {
        case 1: return (u64)(c.so << 31 | c.ov << 30 | c.ca << 29 | c.xcnt);
        case 8: return c.lr; case 9: return c.ctr; case 256: return c.vrsave;
        case 268: return base_de_tempo(); case 269: return base_de_tempo() >> 32;
        default: AVISO("mfspr %u sem uso conhecido", n); return 0;
    }
}
static inline u32 spr(u32 o) { return (o >> 16 & 31) | (o >> 6 & 0x3E0); }

static void dois(OpPpu* t, int xo, OpPpu f) { t[xo] = f; t[xo | 512] = f; }

static void monta_inteiros() {
    T0[1] = OP { hle_chama(c, o & 0xFFFF); };
    T0[2] = OP { s64 a = G[RA]; (void)a; };  // tdi: as armadilhas não disparam
    T0[3] = T0[2];
    T0[7] = OP { G[RT] = G[RA] * (u64)SI; };
    T0[8] = OP { G[RT] = soma(c, ~G[RA], (u64)SI, 1, true, false); };
    T0[10] = OP { c.cr[RT >> 2] = (RT & 1) ? cmp<u64>(c, G[RA], UI) : cmp<u32>(c, (u32)G[RA], (u32)UI); };
    T0[11] = OP { c.cr[RT >> 2] = (RT & 1) ? cmp<s64>(c, G[RA], SI) : cmp<s32>(c, (s32)G[RA], (s32)SI); };
    T0[12] = OP { G[RT] = soma(c, G[RA], (u64)SI, 0, true, false); };
    T0[13] = OP { G[RT] = soma(c, G[RA], (u64)SI, 0, true, false); cr0(c, G[RT]); };
    T0[14] = OP { G[RT] = A0 + SI; };
    T0[15] = OP { G[RT] = A0 + (SI << 16); };
    T0[16] = OP { u32 base = (o & 2) ? 0 : c.pc - 4; salta(c, o, base + (s32)(s16)(o & 0xFFFC)); };
    T0[17] = OP { lv2_chama(c); };
    T0[18] = OP { u32 base = (o & 2) ? 0 : c.pc - 4; if (o & 1) c.lr = c.pc; c.pc = base + ((s32)(o << 6) >> 6 & ~3); };
    T0[20] = OP { u64 m = mascara(32 + RC, 32 + (o >> 1 & 31)); G[RA] = (rol32d(G[RT], RB) & m) | (G[RA] & ~m); REC(G[RA]); };
    T0[21] = OP { G[RA] = rol32d(G[RT], RB) & mascara(32 + RC, 32 + (o >> 1 & 31)); REC(G[RA]); };
    T0[23] = OP { G[RA] = rol32d(G[RT], G[RB] & 31) & mascara(32 + RC, 32 + (o >> 1 & 31)); REC(G[RA]); };
    T0[24] = OP { G[RA] = G[RT] | UI; };
    T0[25] = OP { G[RA] = G[RT] | UI << 16; };
    T0[26] = OP { G[RA] = G[RT] ^ UI; };
    T0[27] = OP { G[RA] = G[RT] ^ UI << 16; };
    T0[28] = OP { G[RA] = G[RT] & UI; cr0(c, G[RA]); };
    T0[29] = OP { G[RA] = G[RT] & UI << 16; cr0(c, G[RA]); };
#define SH6 (RB | (o << 4 & 32))
#define MB6 ((o >> 6 & 31) | (o & 32))
    T30[0] = T30[1] = OP { G[RA] = rol64(G[RT], SH6) & mascara(MB6, 63); REC(G[RA]); };
    T30[2] = T30[3] = OP { G[RA] = rol64(G[RT], SH6) & mascara(0, MB6); REC(G[RA]); };
    T30[4] = T30[5] = OP { G[RA] = rol64(G[RT], SH6) & mascara(MB6, 63 - SH6); REC(G[RA]); };
    T30[6] = T30[7] = OP { u64 m = mascara(MB6, 63 - SH6); G[RA] = (rol64(G[RT], SH6) & m) | (G[RA] & ~m); REC(G[RA]); };
    T30[8] = OP { G[RA] = rol64(G[RT], G[RB] & 63) & mascara(MB6, 63); REC(G[RA]); };
    T30[9] = OP { G[RA] = rol64(G[RT], G[RB] & 63) & mascara(0, MB6); REC(G[RA]); };

    T19[0] = OP { c.cr[RT >> 2] = c.cr[RA >> 2]; };
    T19[16] = OP { salta(c, o, c.lr); };
    T19[528] = OP { salta(c, o, c.ctr); };
    T19[150] = OP { std::atomic_thread_fence(std::memory_order_seq_cst); };
#define CRL(n, e) T19[n] = OP { bool a = bit_cr(c, RA), b = bit_cr(c, RB); poe_cr(c, RT, e); }
    CRL(33, !(a || b)); CRL(129, a && !b); CRL(193, a != b); CRL(225, !(a && b));
    CRL(257, a && b); CRL(289, a == b); CRL(417, a || !b); CRL(449, a || b);

    auto* t = T31;
    t[0] = OP { c.cr[RT >> 2] = (RT & 1) ? cmp<s64>(c, G[RA], G[RB]) : cmp<s32>(c, (s32)G[RA], (s32)G[RB]); };
    t[32] = OP { c.cr[RT >> 2] = (RT & 1) ? cmp<u64>(c, G[RA], G[RB]) : cmp<u32>(c, (u32)G[RA], (u32)G[RB]); };
    t[4] = t[68] = OP {};
#define ARI(n, e) dois(t, n, OP { u64 a = G[RA], b = G[RB]; (void)a; (void)b; G[RT] = e; REC(G[RT]); })
    ARI(8, soma(c, ~a, b, 1, true, OE)); ARI(10, soma(c, a, b, 0, true, OE));
    ARI(40, soma(c, ~a, b, 1, false, OE)); ARI(266, soma(c, a, b, 0, false, OE));
    ARI(136, soma(c, ~a, b, c.ca, true, OE)); ARI(138, soma(c, a, b, c.ca, true, OE));
    ARI(200, soma(c, ~a, 0, c.ca, true, OE)); ARI(202, soma(c, a, 0, c.ca, true, OE));
    ARI(232, soma(c, ~a, ~0ull, c.ca, true, OE)); ARI(234, soma(c, a, ~0ull, c.ca, true, OE));
    ARI(104, soma(c, ~a, 0, 1, false, OE));
    ARI(9, (u64)(((u128)a * b) >> 64)); ARI(73, (u64)(((__int128)(s64)a * (s64)b) >> 64));
    ARI(11, (u64)(u32)a * (u32)b >> 32); ARI(75, (u64)((s64)(s32)a * (s32)b >> 32));
    dois(t, 235, OP { s64 r = (s64)(s32)G[RA] * (s32)G[RB]; if (OE) poe_ov(c, r != (s32)r); G[RT] = r; REC(r); });
    dois(t, 233, OP { __int128 r = (__int128)(s64)G[RA] * (s64)G[RB]; if (OE) poe_ov(c, r != (s64)r); G[RT] = (u64)r; REC(G[RT]); });
    dois(t, 491, OP { s32 a = G[RA], b = G[RB]; bool x = !b || (a == INT32_MIN && b == -1); G[RT] = x ? 0 : (u32)(a / b); if (OE) poe_ov(c, x); REC(G[RT]); });
    dois(t, 459, OP { u32 a = G[RA], b = G[RB]; G[RT] = b ? a / b : 0; if (OE) poe_ov(c, !b); REC(G[RT]); });
    dois(t, 489, OP { s64 a = G[RA], b = G[RB]; bool x = !b || (a == INT64_MIN && b == -1); G[RT] = x ? 0 : a / b; if (OE) poe_ov(c, x); REC(G[RT]); });
    dois(t, 457, OP { u64 a = G[RA], b = G[RB]; G[RT] = b ? a / b : 0; if (OE) poe_ov(c, !b); REC(G[RT]); });
#define LOG(n, e) t[n] = OP { u64 s = G[RT], b = G[RB]; (void)b; G[RA] = e; REC(G[RA]); }
    LOG(28, s & b); LOG(60, s & ~b); LOG(284, ~(s ^ b)); LOG(476, ~(s & b)); LOG(124, ~(s | b));
    LOG(444, s | b); LOG(412, s | ~b); LOG(316, s ^ b);
    LOG(954, (s64)(s8)s); LOG(922, (s64)(s16)s); LOG(986, (s64)(s32)s);
    LOG(26, (u32)s ? __builtin_clz((u32)s) : 32); LOG(58, s ? __builtin_clzll(s) : 64);
    LOG(24, (b & 32) ? 0 : (u32)((u32)s << (b & 31))); LOG(536, (b & 32) ? 0 : (u32)s >> (b & 31));
    LOG(27, (b & 64) ? 0 : s << (b & 63)); LOG(539, (b & 64) ? 0 : s >> (b & 63));
    auto sraw = [](Ppu& c, u64 s, u32 n) -> u64 { s64 v = (s32)s; if (n > 31) { c.ca = v < 0; return v < 0 ? ~0ull : 0; } c.ca = v < 0 && ((u32)s & ((1u << n) - 1)); return v >> n; };
    auto srad = [](Ppu& c, u64 s, u32 n) -> u64 { s64 v = s; if (n > 63) { c.ca = v < 0; return v < 0 ? ~0ull : 0; } c.ca = v < 0 && (s & ((1ull << n) - 1)); return v >> n; };
    static auto f_sraw = sraw; static auto f_srad = srad;
    LOG(792, f_sraw(c, s, b & 63)); LOG(824, f_sraw(c, s, RB));
    LOG(794, f_srad(c, s, b & 127));
    t[826] = t[827] = OP { G[RA] = f_srad(c, G[RT], RB | (o << 4 & 32)); REC(G[RA]); };
    t[19] = OP {
        if (o & 0x100000) { u32 m = o >> 12 & 0xFF; if (m) { int i = __builtin_clz(m) - 24; G[RT] = (u64)c.cr[i] << (28 - 4 * i); } }
        else G[RT] = junta_cr(c);
    };
    t[144] = OP { u32 m = o >> 12 & 0xFF, v = G[RT]; for (int i = 0; i < 8; i++) if (m & (0x80 >> i)) c.cr[i] = v >> (28 - 4 * i) & 15; };
    t[339] = OP { G[RT] = le_spr(c, spr(o)); };
    t[371] = OP { u32 n = spr(o); G[RT] = n == 269 ? base_de_tempo() >> 32 : base_de_tempo(); };
    t[467] = OP {
        u64 v = G[RT];
        switch (spr(o)) {
            case 1: c.so = v >> 31 & 1; c.ov = v >> 30 & 1; c.ca = v >> 29 & 1; c.xcnt = v & 127; break;
            case 8: c.lr = v; break; case 9: c.ctr = v; break; case 256: c.vrsave = v; break;
            default: AVISO("mtspr %u ignorado", spr(o));
        }
    };
    // cache e ordem
    t[598] = t[854] = OP { std::atomic_thread_fence(std::memory_order_seq_cst); };
    t[54] = t[86] = t[246] = t[278] = t[470] = t[342] = t[374] = t[822] = t[758] = OP {};
    t[982] = OP { ppu_esquece(EAX & ~127u, 128); };
    t[1014] = OP { memset(M + (EAX & ~127u), 0, 128); };
}

static void monta_memoria() {
    auto* t = T31;
#define CARGA(n, nx, expr) \
    T0[n] = OP { u32 ea = EAD; G[RT] = expr; }; T0[n + 1] = OP { u32 ea = (u32)(G[RA] + SI); u64 v = expr; G[RA] = ea; G[RT] = v; }; \
    t[nx] = OP { u32 ea = EAX; G[RT] = expr; }; t[nx + 32] = OP { u32 ea = (u32)(G[RA] + G[RB]); u64 v = expr; G[RA] = ea; G[RT] = v; };
    CARGA(32, 23, r32(ea)) CARGA(34, 87, r8(ea)) CARGA(40, 279, r16(ea)) CARGA(42, 343, (s64)(s16)r16(ea))
#define GUARDA(n, nx, W) \
    T0[n] = OP { W(EAD, G[RT]); }; T0[n + 1] = OP { u32 ea = (u32)(G[RA] + SI); W(ea, G[RT]); G[RA] = ea; }; \
    t[nx] = OP { W(EAX, G[RT]); }; t[nx + 32] = OP { u32 ea = (u32)(G[RA] + G[RB]); W(ea, G[RT]); G[RA] = ea; };
    GUARDA(36, 151, w32) GUARDA(38, 215, w8) GUARDA(44, 407, w16)
    T0[46] = OP { u32 ea = EAD; for (u32 r = RT; r < 32; r++, ea += 4) G[r] = r32(ea); };
    T0[47] = OP { u32 ea = EAD; for (u32 r = RT; r < 32; r++, ea += 4) w32(ea, G[r]); };
    T0[58] = OP { u32 ea = EADS; switch (o & 3) { case 0: G[RT] = r64(ea); break; case 1: { u64 v = r64(ea); G[RA] = ea; G[RT] = v; break; } default: G[RT] = (s64)(s32)r32(ea); } };
    T0[62] = OP { u32 ea = EADS; w64(ea, G[RT]); if (o & 1) G[RA] = ea; };
    t[21] = OP { G[RT] = r64(EAX); }; t[53] = OP { u32 ea = EAX; u64 v = r64(ea); G[RA] = ea; G[RT] = v; };
    t[149] = OP { w64(EAX, G[RT]); }; t[181] = OP { u32 ea = EAX; w64(ea, G[RT]); G[RA] = ea; };
    t[341] = OP { G[RT] = (s64)(s32)r32(EAX); }; t[373] = OP { u32 ea = EAX; u64 v = (s64)(s32)r32(ea); G[RA] = ea; G[RT] = v; };
    t[534] = OP { G[RT] = le_<u32>(EAX); }; t[790] = OP { G[RT] = le_<u16>(EAX); }; t[532] = OP { G[RT] = le_<u64>(EAX); };
    t[662] = OP { es_<u32>(EAX, G[RT]); }; t[918] = OP { es_<u16>(EAX, G[RT]); }; t[660] = OP { es_<u64>(EAX, G[RT]); };
    t[20] = OP { u32 ea = EAX; reserva(c, ea, 4); G[RT] = sw((u32)c.rval); };
    t[84] = OP { u32 ea = EAX; reserva(c, ea, 8); G[RT] = sw((u64)c.rval); };
    t[150] = OP { condicional(c, EAX, 4, G[RT]); }; t[214] = OP { condicional(c, EAX, 8, G[RT]); };
    // textos em registradores
    static auto le_texto = [](Ppu& c, u32 r, u32 ea, u32 n) { for (u32 i = 0; i < n; i++) { u32 g = (r + i / 4) & 31; if (!(i & 3)) G[g] = 0; G[g] |= (u64)r8(ea + i) << (24 - 8 * (i & 3)); } };
    static auto es_texto = [](Ppu& c, u32 r, u32 ea, u32 n) { for (u32 i = 0; i < n; i++) w8(ea + i, G[(r + i / 4) & 31] >> (24 - 8 * (i & 3))); };
    t[597] = OP { le_texto(c, RT, (u32)A0, RB ? RB : 32); }; t[533] = OP { le_texto(c, RT, EAX, c.xcnt); };
    t[725] = OP { es_texto(c, RT, (u32)A0, RB ? RB : 32); }; t[661] = OP { es_texto(c, RT, EAX, c.xcnt); };
    // ponto flutuante
    T0[48] = OP { c.fpr[RT] = de32(r32(EAD)); }; T0[49] = OP { u32 ea = EAD; c.fpr[RT] = de32(r32(ea)); G[RA] = ea; };
    T0[50] = OP { c.fpr[RT] = dbl(r64(EAD)); }; T0[51] = OP { u32 ea = EAD; c.fpr[RT] = dbl(r64(ea)); G[RA] = ea; };
    T0[52] = OP { w32(EAD, para32(c.fpr[RT])); }; T0[53] = OP { u32 ea = EAD; w32(ea, para32(c.fpr[RT])); G[RA] = ea; };
    T0[54] = OP { w64(EAD, bits(c.fpr[RT])); }; T0[55] = OP { u32 ea = EAD; w64(ea, bits(c.fpr[RT])); G[RA] = ea; };
    t[535] = OP { c.fpr[RT] = de32(r32(EAX)); }; t[567] = OP { u32 ea = EAX; c.fpr[RT] = de32(r32(ea)); G[RA] = ea; };
    t[599] = OP { c.fpr[RT] = dbl(r64(EAX)); }; t[631] = OP { u32 ea = EAX; c.fpr[RT] = dbl(r64(ea)); G[RA] = ea; };
    t[663] = OP { w32(EAX, para32(c.fpr[RT])); }; t[695] = OP { u32 ea = EAX; w32(ea, para32(c.fpr[RT])); G[RA] = ea; };
    t[727] = OP { w64(EAX, bits(c.fpr[RT])); }; t[759] = OP { u32 ea = EAX; w64(ea, bits(c.fpr[RT])); G[RA] = ea; };
    t[983] = OP { w32(EAX, (u32)bits(c.fpr[RT])); };
    // vetores
    t[103] = t[359] = OP { VD = rv(EAX); }; t[231] = t[487] = OP { wv(EAX, VD); };
    t[7] = t[39] = t[71] = OP { VD = rv(EAX); };  // no console, as cargas de um elemento trazem o vetor inteiro
    t[135] = OP { u32 ea = EAX; w8(ea, VD.B(ea & 15)); };
    t[167] = OP { u32 ea = EAX & ~1u; w16(ea, VD.H((ea & 15) >> 1)); };
    t[199] = OP { u32 ea = EAX & ~3u; w32(ea, VD.W((ea & 15) >> 2)); };
    t[6] = OP { u32 n = EAX & 15; V128 r; PB r.B(i) = n + i; VD = r; };
    t[38] = OP { u32 n = EAX & 15; V128 r; PB r.B(i) = 16 - n + i; VD = r; };
    t[519] = t[775] = OP { vec_carrega_parte(c, EAX, RT, true); }; t[551] = t[807] = OP { vec_carrega_parte(c, EAX, RT, false); };
    t[647] = t[903] = OP { vec_guarda_parte(c, EAX, RT, true); }; t[679] = t[935] = OP { vec_guarda_parte(c, EAX, RT, false); };
}

static double raiz_est(double b) {
    if (b != b) return quieto(b);
    if (b == 0) return std::copysign(INFINITY, b);
    if (b < 0) return NAN_PADRAO;
    if (std::isinf(b)) return 0;
    return 1.0 / std::sqrt(b);
}
static void monta_flutuantes() {
    // T59 e a metade A do 63: a operação fica nos 5 bits baixos
    static auto mul = [](double a, double m) { return nan2(a * m, a, m); };
    static auto fma4 = [](double a, double m, double b, bool sub) {
        double r = std::fma(a, m, sub ? -b : b); return nan3(r, a, b, m); };
    static auto nega = [](double d) { return d != d ? d : -d; };
#define F2(n, e) T59[n] = OP { poe_f(c, o, simples(e)); }; for (int k = 0; k < 32; k++) T63[k << 5 | n] = OP { poe_f(c, o, e); };
    F2(18, nan2(FA / FB, FA, FB)) F2(20, nan2(FA - FB, FA, FB)) F2(21, nan2(FA + FB, FA, FB))
    F2(22, FB < 0 ? NAN_PADRAO : nan2(std::sqrt(FB), FB, FB)) F2(25, mul(FA, FC))
    F2(28, fma4(FA, FC, FB, true)) F2(29, fma4(FA, FC, FB, false))
    F2(30, nega(fma4(FA, FC, FB, true))) F2(31, nega(fma4(FA, FC, FB, false)))
    T59[24] = OP { poe_f(c, o, simples(nan2(1.0 / FB, FB, FB))); };
    for (int k = 0; k < 32; k++) {
        T63[k << 5 | 23] = OP { poe_f(c, o, FA >= 0 ? FC : FB); };
        T63[k << 5 | 26] = OP { poe_f(c, o, raiz_est(FB)); };
    }
    T63[0] = T63[32] = OP { compara_f(c, o); };
#define F1(n, e) T63[n] = OP { c.fpr[RT] = e; if (o & 1) c.cr[1] = c.fpscr >> 28; };
    F1(72, FB) F1(40, dbl(bits(FB) ^ 1ull << 63)) F1(264, dbl(bits(FB) & ~(1ull << 63))) F1(136, dbl(bits(FB) | 1ull << 63))
    F1(12, simples(FB != FB ? quieto(FB) : FB))
    F1(14, dbl(para_s32(FB, c.fpscr & 3))) F1(15, dbl(para_s32(FB, 1)))
    F1(814, dbl(para_s64(FB, c.fpscr & 3))) F1(815, dbl(para_s64(FB, 1))) F1(846, (double)(s64)bits(FB))
    F1(583, dbl(0xFFF8000000000000ull | c.fpscr))
    T63[711] = OP { u32 m = 0, f = o >> 17 & 0xFF; for (int i = 0; i < 8; i++) if (f & (0x80 >> i)) m |= 0xF0000000u >> 4 * i; c.fpscr = (c.fpscr & ~m) | ((u32)bits(FB) & m); arredonda(c.fpscr); if (o & 1) c.cr[1] = c.fpscr >> 28; };
    T63[38] = OP { c.fpscr |= 0x80000000u >> RT; arredonda(c.fpscr); if (o & 1) c.cr[1] = c.fpscr >> 28; };
    T63[70] = OP { c.fpscr &= ~(0x80000000u >> RT); arredonda(c.fpscr); if (o & 1) c.cr[1] = c.fpscr >> 28; };
    T63[134] = OP { u32 s = 28 - 4 * (RT >> 2); c.fpscr = (c.fpscr & ~(15u << s)) | (o >> 12 & 15) << s; arredonda(c.fpscr); if (o & 1) c.cr[1] = c.fpscr >> 28; };
    T63[64] = OP { u32 s = 28 - 4 * (RA >> 2); c.cr[RT >> 2] = c.fpscr >> s & 15; c.fpscr &= ~((15u << s) & 0x9FF80700u); };
}

static void monta_vetores() {
    auto* t = TV;
#define V3(n, P, campo, e) t[n] = VOP(P r.campo[i] = e)
    V3(0, PB, b, a.b[i] + b.b[i]); V3(64, PH, h, a.h[i] + b.h[i]); V3(128, PW, w, a.w[i] + b.w[i]);
    V3(1024, PB, b, a.b[i] - b.b[i]); V3(1088, PH, h, a.h[i] - b.h[i]); V3(1152, PW, w, a.w[i] - b.w[i]);
    V3(384, PW, w, (u64)a.w[i] + b.w[i] > 0xFFFFFFFFu); V3(1408, PW, w, a.w[i] >= b.w[i]);
    V3(512, PB, b, (sat<u8, int>(c, a.b[i] + b.b[i]))); V3(576, PH, h, (sat<u16, int>(c, a.h[i] + b.h[i]))); V3(640, PW, w, (sat<u32, s64>(c, (s64)a.w[i] + b.w[i])));
    V3(768, PB, sb, (sat<s8, int>(c, a.sb[i] + b.sb[i]))); V3(832, PH, sh, (sat<s16, int>(c, a.sh[i] + b.sh[i]))); V3(896, PW, sw, (sat<s32, s64>(c, (s64)a.sw[i] + b.sw[i])));
    V3(1536, PB, b, (sat<u8, int>(c, a.b[i] - b.b[i]))); V3(1600, PH, h, (sat<u16, int>(c, a.h[i] - b.h[i]))); V3(1664, PW, w, (sat<u32, s64>(c, (s64)a.w[i] - b.w[i])));
    V3(1792, PB, sb, (sat<s8, int>(c, a.sb[i] - b.sb[i]))); V3(1856, PH, sh, (sat<s16, int>(c, a.sh[i] - b.sh[i]))); V3(1920, PW, sw, (sat<s32, s64>(c, (s64)a.sw[i] - b.sw[i])));
    V3(1026, PB, b, (a.b[i] + b.b[i] + 1) >> 1); V3(1090, PH, h, (a.h[i] + b.h[i] + 1) >> 1); V3(1154, PW, w, ((u64)a.w[i] + b.w[i] + 1) >> 1);
    V3(1282, PB, sb, (a.sb[i] + b.sb[i] + 1) >> 1); V3(1346, PH, sh, (a.sh[i] + b.sh[i] + 1) >> 1); V3(1410, PW, sw, ((s64)a.sw[i] + b.sw[i] + 1) >> 1);
#define MX(n, P, f, op) V3(n, P, f, a.f[i] op b.f[i] ? a.f[i] : b.f[i])
    MX(2, PB, b, >); MX(66, PH, h, >); MX(130, PW, w, >); MX(258, PB, sb, >); MX(322, PH, sh, >); MX(386, PW, sw, >);
    MX(514, PB, b, <); MX(578, PH, h, <); MX(642, PW, w, <); MX(770, PB, sb, <); MX(834, PH, sh, <); MX(898, PW, sw, <);
    t[1028] = VOP(r.q = a.q & b.q); t[1092] = VOP(r.q = a.q & ~b.q); t[1156] = VOP(r.q = a.q | b.q);
    t[1220] = VOP(r.q = a.q ^ b.q); t[1284] = VOP(r.q = ~(a.q | b.q));
    // rotações e deslocamentos
    V3(4, PB, b, a.b[i] << (b.b[i] & 7) | a.b[i] >> (8 - (b.b[i] & 7))); V3(68, PH, h, a.h[i] << (b.h[i] & 15) | a.h[i] >> (16 - (b.h[i] & 15))); V3(132, PW, w, rol32(a.w[i], b.w[i]));
    V3(260, PB, b, a.b[i] << (b.b[i] & 7)); V3(324, PH, h, a.h[i] << (b.h[i] & 15)); V3(388, PW, w, a.w[i] << (b.w[i] & 31));
    V3(516, PB, b, a.b[i] >> (b.b[i] & 7)); V3(580, PH, h, a.h[i] >> (b.h[i] & 15)); V3(644, PW, w, a.w[i] >> (b.w[i] & 31));
    V3(772, PB, sb, a.sb[i] >> (b.b[i] & 7)); V3(836, PH, sh, a.sh[i] >> (b.h[i] & 15)); V3(900, PW, sw, a.sw[i] >> (b.w[i] & 31));
    // no console, cada byte usa a contagem da própria posição
    t[452] = VOP(PB { int n = b.B(i) & 7; r.B(i) = a.B(i) << n | (n && i < 15 ? a.B(i + 1) >> (8 - n) : 0); });
    t[708] = VOP(PB { int n = b.B(i) & 7; r.B(i) = a.B(i) >> n | (n && i > 0 ? a.B(i - 1) << (8 - n) : 0); });
    t[1036] = VOP(r.q = a.q << (b.B(15) & 0x78)); t[1100] = VOP(r.q = a.q >> (b.B(15) & 0x78));
    // multiplicações: "par" conta a partir da esquerda
#define MU(n, N, f, g, k) t[n] = VOP(for (int i = 0; i < N; i++) r.g[i] = (decltype(r.g[0] + 0))a.f[2 * i + k] * b.f[2 * i + k])
    MU(8, 8, b, h, 0); MU(72, 4, h, w, 0); MU(264, 8, sb, sh, 0); MU(328, 4, sh, sw, 0);
    MU(520, 8, b, h, 1); MU(584, 4, h, w, 1); MU(776, 8, sb, sh, 1); MU(840, 4, sh, sw, 1);
    // somas entre posições
    t[1544] = VOP(PW { s64 s = b.w[i]; for (int k = 0; k < 4; k++) s += a.b[4 * i + k]; r.w[i] = sat<u32, s64>(c, s); });
    t[1800] = VOP(PW { s64 s = b.sw[i]; for (int k = 0; k < 4; k++) s += a.sb[4 * i + k]; r.sw[i] = sat<s32, s64>(c, s); });
    t[1608] = VOP(PW r.sw[i] = (sat<s32, s64>(c, (s64)b.sw[i] + a.sh[2 * i] + a.sh[2 * i + 1])));
    t[1672] = VOP(r.q = 0; for (int i = 0; i < 2; i++) r.sw[2 * i] = sat<s32, s64>(c, (s64)a.sw[2 * i] + a.sw[2 * i + 1] + b.sw[2 * i]));
    t[1928] = VOP(r.q = 0; s64 s = b.sw[0]; PW s += a.sw[i]; r.sw[0] = sat<s32, s64>(c, s));
    // intercalar, repetir, empacotar
    t[12] = VOP(for (int i = 0; i < 8; i++) { r.B(2 * i) = a.B(i); r.B(2 * i + 1) = b.B(i); });
    t[76] = VOP(for (int i = 0; i < 4; i++) { r.H(2 * i) = a.H(i); r.H(2 * i + 1) = b.H(i); });
    t[140] = VOP(for (int i = 0; i < 2; i++) { r.W(2 * i) = a.W(i); r.W(2 * i + 1) = b.W(i); });
    t[268] = VOP(for (int i = 0; i < 8; i++) { r.B(2 * i) = a.B(8 + i); r.B(2 * i + 1) = b.B(8 + i); });
    t[332] = VOP(for (int i = 0; i < 4; i++) { r.H(2 * i) = a.H(4 + i); r.H(2 * i + 1) = b.H(4 + i); });
    t[396] = VOP(for (int i = 0; i < 2; i++) { r.W(2 * i) = a.W(2 + i); r.W(2 * i + 1) = b.W(2 + i); });
    t[524] = VOP(PB r.b[i] = b.B(RA & 15)); t[588] = VOP(PH r.h[i] = b.H(RA & 7)); t[652] = VOP(PW r.w[i] = b.W(RA & 3));
    t[780] = VOP(PB r.sb[i] = (s8)(RA << 3) >> 3); t[844] = VOP(PH r.sh[i] = (s8)(RA << 3) >> 3); t[908] = VOP(PW r.sw[i] = (s8)(RA << 3) >> 3);
#define PK(n, N, f, e) t[n] = VOP(for (int i = 0; i < N; i++) { auto& s = i < N / 2 ? b : a; int k = i % (N / 2); (void)k; r.f[i] = e; })
    PK(14, 16, b, (u8)s.h[k]); PK(78, 8, h, (u16)s.w[k]); PK(142, 16, b, (sat<u8, int>(c, s.h[k]))); PK(206, 8, h, (sat<u16, s64>(c, s.w[k])));
    PK(270, 16, b, (sat<u8, int>(c, s.sh[k]))); PK(334, 8, h, (sat<u16, s64>(c, s.sw[k]))); PK(398, 16, sb, (sat<s8, int>(c, s.sh[k]))); PK(462, 8, sh, (sat<s16, s64>(c, s.sw[k])));
    PK(782, 8, h, (u16)((s.w[k] >> 9 & 0xFC00) | (s.w[k] >> 6 & 0x3E0) | (s.w[k] >> 3 & 0x1F)));
    t[526] = VOP(PH r.SH(i) = b.SB(i)); t[590] = VOP(PW r.SW(i) = b.SH(i)); t[654] = VOP(PH r.SH(i) = b.SB(8 + i)); t[718] = VOP(PW r.SW(i) = b.SH(4 + i));
    static auto px = [](u16 v) { return (v & 0x8000 ? 0xFF000000u : 0) | (v >> 10 & 31) << 16 | (v >> 5 & 31) << 8 | (v & 31); };
    t[846] = VOP(PW r.W(i) = px(b.H(i))); t[974] = VOP(PW r.W(i) = px(b.H(4 + i)));
    // comparações (o bit 10 pede o registro em CR6)
#define VC2(n, ...) t[n] = t[n + 1024] = __VA_ARGS__
    VC2(6, VCMP(PB, b, u8, a.b[i] == b.b[i])); VC2(70, VCMP(PH, h, u16, a.h[i] == b.h[i])); VC2(134, VCMP(PW, w, u32, a.w[i] == b.w[i]));
    VC2(518, VCMP(PB, b, u8, a.b[i] > b.b[i])); VC2(582, VCMP(PH, h, u16, a.h[i] > b.h[i])); VC2(646, VCMP(PW, w, u32, a.w[i] > b.w[i]));
    VC2(774, VCMP(PB, b, u8, a.sb[i] > b.sb[i])); VC2(838, VCMP(PH, h, u16, a.sh[i] > b.sh[i])); VC2(902, VCMP(PW, w, u32, a.sw[i] > b.sw[i]));
    VC2(198, VCMP(PW, w, u32, fz(a.f[i]) == fz(b.f[i]))); VC2(454, VCMP(PW, w, u32, fz(a.f[i]) >= fz(b.f[i]))); VC2(710, VCMP(PW, w, u32, fz(a.f[i]) > fz(b.f[i])));
    VC2(966, ([](Ppu& c, u32 o) { V128 a = VA, b = VB, r; PW { float x = fz(a.f[i]), y = fz(b.f[i]); r.w[i] = (x <= y ? 0 : 0x80000000u) | (x >= -y ? 0 : 0x40000000u); } if (o & 0x400) c.cr[6] = r.q ? 0 : 2; VD = r; }));
    // ponto flutuante
#define VF(n, ...) t[n] = VOP(int m = fegetround(); if (m != FE_TONEAREST) fesetround(FE_TONEAREST); PW { float x = fz(a.f[i]), y = fz(b.f[i]); (void)x; (void)y; r.f[i] = __VA_ARGS__; } if (m != FE_TONEAREST) fesetround(m))
    VF(10, vnan(x + y, x, y)); VF(74, vnan(x - y, x, y));
    VF(1034, x != x ? flt(bitsf(x) | 0x400000) : y != y ? flt(bitsf(y) | 0x400000) : x == y ? (std::signbit(x) ? y : x) : x > y ? x : y);
    VF(1098, x != x ? flt(bitsf(x) | 0x400000) : y != y ? flt(bitsf(y) | 0x400000) : x == y ? (std::signbit(x) ? x : y) : x < y ? x : y);
    VF(266, vnan(1.0f / y, y, y)); VF(330, y == 0 ? std::copysign(INFINITY, y) : vnan((float)(1.0 / std::sqrt((double)y)), y, y));
    VF(394, vnan(std::exp2(y), y, y)); VF(458, vnan(std::log2(y), y, y));
    VF(522, vnan(std::nearbyint(y), y, y)); VF(586, vnan(std::trunc(y), y, y)); VF(650, vnan(std::ceil(y), y, y)); VF(714, vnan(std::floor(y), y, y));
#define ESC std::ldexp(1.0f, -(int)RA)
    t[778] = VOP(float e = ESC; PW r.f[i] = (float)b.w[i] * e); t[842] = VOP(float e = ESC; PW r.f[i] = (float)b.sw[i] * e);
    t[906] = VOP(double e = std::ldexp(1.0, RA); PW { double v = b.f[i] != b.f[i] ? 0 : std::trunc(b.f[i] * e); r.w[i] = b.f[i] != b.f[i] ? 0 : sat<u32, double>(c, v); });
    t[970] = VOP(double e = std::ldexp(1.0, RA); PW { double v = b.f[i] != b.f[i] ? 0 : std::trunc(b.f[i] * e); r.sw[i] = sat<s32, double>(c, v); });
    t[1540] = OP { V128 r; r.q = c.vscr; VD = r; }; t[1604] = OP { c.vscr = VB.w[0] & 0x10001; };

    // quatro operandos
#define V4(n, ...) TVA[n] = [](Ppu & c, u32 o) { V128 a = VA, b = VB, k = VC, r; (void)a; (void)b; (void)k; __VA_ARGS__; VD = r; }
    V4(32, PH r.sh[i] = (sat<s16, int>(c, ((a.sh[i] * b.sh[i]) >> 15) + k.sh[i])));
    V4(33, PH r.sh[i] = (sat<s16, int>(c, ((a.sh[i] * b.sh[i] + 0x4000) >> 15) + k.sh[i])));
    V4(34, PH r.h[i] = a.h[i] * b.h[i] + k.h[i]);
    V4(36, PW { u32 s = k.w[i]; for (int j = 0; j < 4; j++) s += a.b[4 * i + j] * b.b[4 * i + j]; r.w[i] = s; });
    V4(37, PW { s32 s = 0; for (int j = 0; j < 4; j++) s += a.sb[4 * i + j] * (int)b.b[4 * i + j]; r.w[i] = k.w[i] + (u32)s; });
    V4(38, PW r.w[i] = k.w[i] + (u32)a.h[2 * i] * b.h[2 * i] + (u32)a.h[2 * i + 1] * b.h[2 * i + 1]);
    V4(39, PW r.w[i] = (sat<u32, s64>(c, (s64)k.w[i] + (s64)((u64)a.h[2 * i] * b.h[2 * i] + (u64)a.h[2 * i + 1] * b.h[2 * i + 1]))));
    V4(40, PW r.w[i] = k.w[i] + (u32)(a.sh[2 * i] * b.sh[2 * i]) + (u32)(a.sh[2 * i + 1] * b.sh[2 * i + 1]));
    V4(41, PW r.sw[i] = (sat<s32, s64>(c, (s64)k.sw[i] + (s64)a.sh[2 * i] * b.sh[2 * i] + (s64)a.sh[2 * i + 1] * b.sh[2 * i + 1])));
    V4(42, r.q = (a.q & ~k.q) | (b.q & k.q));
    V4(43, PB { u32 n = k.b[i] & 31; r.b[i] = n < 16 ? a.B(n) : b.B(n - 16); });
    TVA[44] = OP { V128 a = VA, b = VB, r; int n = o >> 6 & 15; PB { int j = i + n; r.B(i) = j < 16 ? a.B(j) : b.B(j - 16); } VD = r; };
    V4(46, PW { float x = fz(a.f[i]), y = fz(b.f[i]), z = fz(k.f[i]); r.f[i] = vnan(std::fma(x, z, y), x, y, z); });
    V4(47, PW { float x = fz(a.f[i]), y = fz(b.f[i]), z = fz(k.f[i]); float v = std::fma(x, z, -y); r.f[i] = v != v ? vnan(v, x, y, z) : fz(-v); });
}

void ppu_inicia() {
    static std::once_flag uma;
    std::call_once(uma, [] {
        for (auto* t : {T0}) for (int i = 0; i < 64; i++) t[i] = invalida;
        for (auto& f : T19) f = invalida;
        for (auto& f : T30) f = invalida;
        for (auto& f : T31) f = invalida;
        for (auto& f : T59) f = invalida;
        for (auto& f : T63) f = invalida;
        for (auto& f : TV) f = invalida;
        for (auto& f : TVA) f = invalida;
        monta_inteiros(); monta_memoria(); monta_flutuantes(); monta_vetores();
    });
}

OpPpu decodifica(u32 o) {
    u32 x = o >> 1 & 1023;
    switch (o >> 26) {
        case 4: return (o & 32) ? TVA[o & 63] : TV[o & 2047];
        case 19: return T19[x];
        case 30: return T30[o >> 1 & 15];
        case 31: return T31[x];
        case 59: return T59[x & 31];
        case 63: return T63[x];
        default: return T0[o >> 26];
    }
}

// Cada instrução é decodificada uma vez e guardada ao lado da palavra dela.
struct Dec { OpPpu f; u32 o; };
static std::atomic<Dec*> paginas[65536];
static void primeira(Ppu& c, u32 o);
static Dec* pagina(u32 a) {
    Dec* p = paginas[a >> 16].load(std::memory_order_acquire);
    if (p) return p;
    static std::mutex m; std::lock_guard<std::mutex> g(m);
    p = paginas[a >> 16].load(); if (p) return p;
    p = new Dec[16384]; for (int i = 0; i < 16384; i++) p[i] = {primeira, 0};
    paginas[a >> 16].store(p, std::memory_order_release); return p;
}
static void primeira(Ppu& c, u32) {
    u32 a = c.pc - 4, op = r32(a); OpPpu f = decodifica(op);
    Dec& d = pagina(a)[(a & 0xFFFF) >> 2];
    __atomic_store_n(&d.o, op, __ATOMIC_RELAXED); __atomic_store_n(&d.f, f, __ATOMIC_RELEASE);
    f(c, op);
}
void ppu_esquece(u32 a, u32 tam) {
    for (u32 i = 0; i < tam; i += 4) if (Dec* p = paginas[(a + i) >> 16].load()) __atomic_store_n(&p[((a + i) & 0xFFFF) >> 2].f, primeira, __ATOMIC_RELEASE);
}
void ppu_roda(Ppu& c, u32 ate) {
    while (!parando.load(std::memory_order_relaxed)) {
        for (int n = 0; n < 4096; n++) {
            u32 a = c.pc;
            if (__builtin_expect(a == ate, 0)) return;
            Dec* p = paginas[a >> 16].load(std::memory_order_relaxed);
            if (__builtin_expect(!p, 0)) {
                if (a < 0x10000) { char s[80]; snprintf(s, sizeof s, "salto para o endereço vazio 0x%08x, vindo de 0x%08llx", a, (unsigned long long)c.lr); throw Falha{s}; }
                p = pagina(a);
            }
            Dec& d = p[(a & 0xFFFF) >> 2];
            OpPpu f = __atomic_load_n(&d.f, __ATOMIC_ACQUIRE);
            c.pc = a + 4;
            f(c, d.o);
        }
    }
    throw SaiThread{0};
}
u64 ppu_chama(Ppu& c, u32 desc, std::initializer_list<u64> args) {
    if (!desc) return 0;
    // Só o que a função chamada pode estragar precisa ser guardado.
    u64 g[14]; memcpy(g, c.gpr, sizeof g); u64 lr = c.lr, ctr = c.ctr; u32 pc = c.pc; u8 cr[8]; memcpy(cr, c.cr, 8);
    int i = 3; for (u64 a : args) c.gpr[i++] = a;
    c.gpr[1] -= 0x80; w64((u32)c.gpr[1], c.gpr[1] + 0x80);
    c.gpr[2] = r32(desc + 4); c.lr = VOLTA; c.pc = r32(desc);
    ppu_roda(c, VOLTA);
    u64 r = c.gpr[3];
    memcpy(c.gpr, g, sizeof g); c.lr = lr; c.ctr = ctr; c.pc = pc; memcpy(c.cr, cr, 8);
    return r;
}
std::string ppu_estado(Ppu& c) {
    char s[160]; std::string r; snprintf(s, sizeof s, "pc %08x lr %08llx ctr %08llx cr %08x\n", c.pc, (unsigned long long)c.lr, (unsigned long long)c.ctr, junta_cr(c)); r = s;
    for (int i = 0; i < 32; i++) { snprintf(s, sizeof s, "r%-2d %016llx%s", i, (unsigned long long)c.gpr[i], i % 4 == 3 ? "\n" : "  "); r += s; }
    return r;
}
