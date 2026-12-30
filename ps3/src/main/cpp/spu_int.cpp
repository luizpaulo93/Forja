// Interpretador da SPU, pelo manual público "SPU Instruction Set Architecture" da IBM.
#include "spu.h"
#include <cfenv>
#include <cmath>

using OpSpu = void (*)(SpuThread&, u32);
static OpSpu T[2048];
#define OP [](SpuThread & s, u32 o)
#define rt (o & 127)
#define ra (o >> 7 & 127)
#define rb (o >> 14 & 127)
#define rc4 (o >> 21 & 127)
#define I10 ((s32)(o << 8) >> 22)
#define I7 (o >> 14 & 127)
#define I16 ((s32)(s16)(o >> 7))
#define vA s.r[ra]
#define vB s.r[rb]
#define vD s.r[rt]
constexpr u32 LS = 0x3FFFF;
static inline V128 lle(SpuThread& s, u32 a) { u128 q; memcpy(&q, s.ls + (a & (LS & ~15u)), 16); V128 v; v.q = sw128(q); return v; }
static inline void les(SpuThread& s, u32 a, const V128& v) { u128 q = sw128(v.q); memcpy(s.ls + (a & (LS & ~15u)), &q, 16); }
static inline V128 pref(u32 v) { V128 r; r.q = 0; r.W(0) = v; return r; }

// Números de 32 bits da SPU: sem infinito nem NaN, e números muito pequenos valem zero.
static inline double sf(u32 v) {
    u32 e = v >> 23 & 255; if (!e) return (v >> 31) ? -0.0 : 0.0;
    u64 b = (u64)(v & 0x80000000) << 32 | (u64)(e + 896) << 52 | (u64)(v & 0x7FFFFF) << 29; double d; memcpy(&d, &b, 8); return d;
}
static inline u32 fs(double d) {   // corta, sem arredondar
    u64 b; memcpy(&b, &d, 8); u32 sinal = b >> 32 & 0x80000000; int e = (int)(b >> 52 & 2047) - 896;
    if (e <= 0) return 0;
    if (e > 255) return sinal | 0x7FFFFFFF;
    return sinal | e << 23 | (u32)(b >> 29 & 0x7FFFFF);
}
#define PW for (int i = 0; i < 4; i++)
#define PH for (int i = 0; i < 8; i++)
#define PB for (int i = 0; i < 16; i++)
#define V(n, ...) T[n] = OP { V128 a = vA, b = vB, r; (void)a; (void)b; __VA_ARGS__; vD = r; }
static void poe(int base, int bits, OpSpu f) { int n = 11 - bits; for (int i = 0; i < 1 << n; i++) T[base << n | i] = f; }
#define VI(n, ...) poe(n, 8, OP { V128 a = vA, r; s32 im = I10; (void)im; __VA_ARGS__; vD = r; })
#define SHB(n, expr, ...) T[n] = OP { V128 a = vA, b = vB, r; (void)b; u32 q = expr; __VA_ARGS__; vD = r; }

static void salto(SpuThread& s, u32 o, bool v) { if (v) s.pc = vA.W(0) & LS & ~3u; if (o & 0x40000) s.interrompe = true; if (o & 0x80000) s.interrompe = false; }
static double dbl_nan(double r, double a, double b) { if (r == r) return r; u64 v = 0x7FF8000000000000ull; (void)a; (void)b; double d; memcpy(&d, &v, 8); return d; }
struct Perto { int m; Perto() { m = fegetround(); fesetround(FE_TONEAREST); } ~Perto() { fesetround(m); } };
static void para_spu(SpuThread& s, const char* o) { throw Falha{std::string("a SPU parou: ") + o + " em " + std::to_string(s.pc - 4)}; }

void spu_decodifica_monta() {
    static bool ja = false; if (ja) return; ja = true;
    for (auto& f : T) f = OP { char t[64]; snprintf(t, sizeof t, "instrução desconhecida 0x%08x", o); para_spu(s, t); };
    // memória
    poe(0x34, 8, OP { vD = lle(s, vA.W(0) + I10 * 16); }); poe(0x24, 8, OP { les(s, vA.W(0) + I10 * 16, vD); });
    T[0x1C4] = OP { vD = lle(s, vA.W(0) + vB.W(0)); }; T[0x144] = OP { les(s, vA.W(0) + vB.W(0), vD); };
    poe(0x61, 9, OP { vD = lle(s, I16 * 4); }); poe(0x41, 9, OP { les(s, I16 * 4, vD); });
    poe(0x67, 9, OP { vD = lle(s, s.pc - 4 + I16 * 4); }); poe(0x47, 9, OP { les(s, s.pc - 4 + I16 * 4, vD); });
#define GERA(ni, nx, passo, faz) \
    T[ni] = OP { u32 p = (vA.W(0) + I7) & 15 & ~(passo - 1); V128 r; PB r.B(i) = 16 + i; faz; vD = r; }; T[nx] = OP { u32 p = (vA.W(0) + vB.W(0)) & 15 & ~(passo - 1); V128 r; PB r.B(i) = 16 + i; faz; vD = r; };
    GERA(0x1F4, 0x1D4, 1, r.B(p) = 3) GERA(0x1F5, 0x1D5, 2, r.B(p) = 2; r.B(p + 1) = 3) GERA(0x1F6, 0x1D6, 4, for (int k = 0; k < 4; k++) r.B(p + k) = k) GERA(0x1F7, 0x1D7, 8, for (int k = 0; k < 8; k++) r.B(p + k) = k)
    // constantes
    poe(0x83, 9, OP { V128 r; PH r.h[i] = o >> 7; vD = r; }); poe(0x82, 9, OP { V128 r; PW r.w[i] = (o >> 7 & 0xFFFF) << 16; vD = r; });
    poe(0x81, 9, OP { V128 r; PW r.sw[i] = I16; vD = r; }); poe(0x21, 7, OP { V128 r; PW r.w[i] = o >> 7 & 0x3FFFF; vD = r; });
    poe(0xC1, 9, OP { PW vD.w[i] |= o >> 7 & 0xFFFF; }); poe(0x65, 9, OP { V128 r; PB r.B(i) = (o >> (22 - i) & 1) ? 255 : 0; vD = r; });
    // inteiros
    V(0xC8, PH r.h[i] = a.h[i] + b.h[i]); VI(0x1D, PH r.h[i] = a.h[i] + im); V(0xC0, PW r.w[i] = a.w[i] + b.w[i]); VI(0x1C, PW r.w[i] = a.w[i] + im);
    V(0x48, PH r.h[i] = b.h[i] - a.h[i]); VI(0x0D, PH r.h[i] = im - a.h[i]); V(0x40, PW r.w[i] = b.w[i] - a.w[i]); VI(0x0C, PW r.w[i] = im - a.w[i]);
    V(0x340, PW r.w[i] = a.w[i] + b.w[i] + (vD.w[i] & 1)); V(0x341, PW r.w[i] = b.w[i] + ~a.w[i] + (vD.w[i] & 1));
    V(0xC2, PW r.w[i] = ((u64)a.w[i] + b.w[i]) >> 32); V(0x342, PW r.w[i] = ((u64)a.w[i] + b.w[i] + (vD.w[i] & 1)) >> 32);
    V(0x42, PW r.w[i] = b.w[i] >= a.w[i]); V(0x343, PW r.w[i] = ((u64)b.w[i] + (u32)~a.w[i] + (vD.w[i] & 1)) >> 32);
#define BX(x) ((s32)(s16)x.w[i])
    V(0x3C4, PW r.sw[i] = BX(a) * BX(b)); V(0x3CC, PW r.w[i] = (u32)(u16)a.w[i] * (u16)b.w[i]); VI(0x74, PW r.sw[i] = BX(a) * im); VI(0x75, PW r.w[i] = (u32)(u16)a.w[i] * (u16)im);
    V(0x3C5, PW r.w[i] = ((a.w[i] >> 16) * (b.w[i] & 0xFFFF)) << 16); V(0x3C7, PW r.sw[i] = (BX(a) * BX(b)) >> 16);
    V(0x3C6, PW r.sw[i] = (a.sw[i] >> 16) * (b.sw[i] >> 16)); V(0x3CE, PW r.w[i] = (a.w[i] >> 16) * (b.w[i] >> 16));
    V(0x346, PW r.w[i] = (u32)((a.sw[i] >> 16) * (b.sw[i] >> 16)) + vD.w[i]); V(0x34E, PW r.w[i] = (a.w[i] >> 16) * (b.w[i] >> 16) + vD.w[i]);
    poe(0xC, 4, OP { V128 a = vA, b = vB, k = s.r[rt], r; PW r.w[i] = (u32)(BX(a) * BX(b)) + k.w[i]; s.r[rc4] = r; });
    V(0x2A5, PW r.w[i] = a.w[i] ? __builtin_clz(a.w[i]) : 32); V(0x2B4, PB r.b[i] = __builtin_popcount(a.b[i]));
    V(0x1B6, u32 m = a.W(0); PB r.b[i] = (m >> i & 1) ? 255 : 0); V(0x1B5, u32 m = a.W(0); PH r.h[i] = (m >> i & 1) ? 0xFFFF : 0); V(0x1B4, u32 m = a.W(0); PW r.w[i] = (m >> i & 1) ? ~0u : 0);
    V(0x1B2, u32 m = 0; PB m |= (a.b[i] & 1u) << i; r = pref(m)); V(0x1B1, u32 m = 0; PH m |= (a.h[i] & 1u) << i; r = pref(m)); V(0x1B0, u32 m = 0; PW m |= (a.w[i] & 1u) << i; r = pref(m));
    V(0xD3, PB r.b[i] = (a.b[i] + b.b[i] + 1) >> 1); V(0x53, PB r.b[i] = a.b[i] > b.b[i] ? a.b[i] - b.b[i] : b.b[i] - a.b[i]);
    V(0x253, PW { u32 x = 0; u32 y = 0; for (int k = 0; k < 4; k++) { x += a.b[4 * i + k]; y += b.b[4 * i + k]; } r.w[i] = y << 16 | x; });
    V(0x2B6, PH r.sh[i] = (s8)a.h[i]); V(0x2AE, PW r.sw[i] = (s16)a.w[i]); V(0x2A6, for (int i = 0; i < 2; i++) r.sd[i] = (s32)a.d[i]);
    // lógicas
    V(0xC1, r.q = a.q & b.q); V(0x2C1, r.q = a.q & ~b.q); V(0x41, r.q = a.q | b.q); V(0x2C9, r.q = a.q | ~b.q); V(0x241, r.q = a.q ^ b.q); V(0xC9, r.q = ~(a.q & b.q)); V(0x49, r.q = ~(a.q | b.q)); V(0x249, r.q = ~(a.q ^ b.q));
    VI(0x16, PB r.b[i] = a.b[i] & im); VI(0x15, PH r.h[i] = a.h[i] & im); VI(0x14, PW r.w[i] = a.w[i] & im); VI(0x06, PB r.b[i] = a.b[i] | im); VI(0x05, PH r.h[i] = a.h[i] | im); VI(0x04, PW r.w[i] = a.w[i] | im);
    VI(0x46, PB r.b[i] = a.b[i] ^ im); VI(0x45, PH r.h[i] = a.h[i] ^ im); VI(0x44, PW r.w[i] = a.w[i] ^ im); V(0x1F0, r = pref(a.w[0] | a.w[1] | a.w[2] | a.w[3]));
    poe(0x8, 4, OP { u128 a = vA.q, b = vB.q, c = s.r[rt].q; s.r[rc4].q = (a & ~c) | (b & c); });
    poe(0xB, 4, OP { V128 a = vA, b = vB, c = s.r[rt], r; PB { u8 k = c.b[i]; r.b[i] = k < 0x80 ? ((k & 16) ? b : a).b[15 - (k & 15)] : k < 0xC0 ? 0 : k < 0xE0 ? 0xFF : 0x80; } s.r[rc4] = r; });
    // deslocamentos: pelo registrador ou pelo número
#define DES(nr, ni, P, campo, pega, ...) \
    T[nr] = OP { V128 a = vA, b = vB, r; P { s32 q = (s32)b.campo[i]; r.campo[i] = [&]() -> u32 { u32 x = a.campo[i]; (void)x; __VA_ARGS__ }(); } vD = r; }; \
    T[ni] = OP { V128 a = vA, r; s32 q = (s32)(o << 11) >> 25; P { r.campo[i] = [&]() -> u32 { u32 x = a.campo[i]; (void)x; __VA_ARGS__ }(); } vD = r; };
    DES(0x5F, 0x7F, PH, h, 0, u32 n = q & 31; return n > 15 ? 0 : x << n;) DES(0x5B, 0x7B, PW, w, 0, u32 n = q & 63; return n > 31 ? 0 : x << n;)
    DES(0x5C, 0x7C, PH, h, 0, u32 n = q & 15; return x << n | x >> (16 - n);) DES(0x58, 0x78, PW, w, 0, u32 n = q & 31; return n ? x << n | x >> (32 - n) : x;)
    DES(0x5D, 0x7D, PH, h, 0, u32 n = -q & 31; return n > 15 ? 0 : x >> n;) DES(0x59, 0x79, PW, w, 0, u32 n = -q & 63; return n > 31 ? 0 : x >> n;)
    DES(0x5E, 0x7E, PH, h, 0, u32 n = -q & 31; return (s16)x >> (n > 15 ? 15 : n);) DES(0x5A, 0x7A, PW, w, 0, u32 n = -q & 63; return (s32)x >> (n > 31 ? 31 : n);)
    SHB(0x1DB, b.W(0) & 7, r.q = a.q << q); SHB(0x1FB, I7 & 7, r.q = a.q << q);
    SHB(0x1DF, b.W(0) & 31, r.q = q > 15 ? 0 : a.q << 8 * q); SHB(0x1FF, I7 & 31, r.q = q > 15 ? 0 : a.q << 8 * q); SHB(0x1CF, b.W(0) >> 3 & 31, r.q = q > 15 ? 0 : a.q << 8 * q);
#define ROQ(q) (q) ? a.q << (q) | a.q >> (128 - (q)) : a.q
    SHB(0x1DC, (b.W(0) & 15) * 8, r.q = ROQ(q)); SHB(0x1FC, (I7 & 15) * 8, r.q = ROQ(q)); SHB(0x1CC, (b.W(0) >> 3 & 15) * 8, r.q = ROQ(q)); SHB(0x1D8, b.W(0) & 7, r.q = ROQ(q)); SHB(0x1F8, I7 & 7, r.q = ROQ(q));
    SHB(0x1DD, -b.W(0) & 31, r.q = q > 15 ? 0 : a.q >> 8 * q); SHB(0x1FD, -I7 & 31, r.q = q > 15 ? 0 : a.q >> 8 * q); SHB(0x1CD, -(b.W(0) >> 3) & 31, r.q = q > 15 ? 0 : a.q >> 8 * q);
    SHB(0x1D9, -b.W(0) & 7, r.q = a.q >> q); SHB(0x1F9, -I7 & 7, r.q = a.q >> q);
    // comparações
    V(0x3D0, PB r.b[i] = a.b[i] == b.b[i] ? 255 : 0); V(0x3C8, PH r.h[i] = a.h[i] == b.h[i] ? 0xFFFF : 0); V(0x3C0, PW r.w[i] = a.w[i] == b.w[i] ? ~0u : 0);
    V(0x250, PB r.b[i] = a.sb[i] > b.sb[i] ? 255 : 0); V(0x248, PH r.h[i] = a.sh[i] > b.sh[i] ? 0xFFFF : 0); V(0x240, PW r.w[i] = a.sw[i] > b.sw[i] ? ~0u : 0);
    V(0x2D0, PB r.b[i] = a.b[i] > b.b[i] ? 255 : 0); V(0x2C8, PH r.h[i] = a.h[i] > b.h[i] ? 0xFFFF : 0); V(0x2C0, PW r.w[i] = a.w[i] > b.w[i] ? ~0u : 0);
    VI(0x7E, PB r.b[i] = a.b[i] == (u8)im ? 255 : 0); VI(0x7D, PH r.h[i] = a.h[i] == (u16)im ? 0xFFFF : 0); VI(0x7C, PW r.w[i] = a.w[i] == (u32)im ? ~0u : 0);
    VI(0x4E, PB r.b[i] = a.sb[i] > (s8)im ? 255 : 0); VI(0x4D, PH r.h[i] = a.sh[i] > (s16)im ? 0xFFFF : 0); VI(0x4C, PW r.w[i] = a.sw[i] > im ? ~0u : 0);
    VI(0x5E, PB r.b[i] = a.b[i] > (u8)im ? 255 : 0); VI(0x5D, PH r.h[i] = a.h[i] > (u16)im ? 0xFFFF : 0); VI(0x5C, PW r.w[i] = a.w[i] > (u32)im ? ~0u : 0);
#define PARA(n, ni, e, ei) T[n] = OP { s32 a = vA.SW(0), b = vB.SW(0); if (e) para_spu(s, "conferência do próprio programa"); }; poe(ni, 8, OP { s32 a = vA.SW(0), b = I10; if (e) para_spu(s, "conferência do próprio programa"); });
    PARA(0x3D8, 0x7F, a == b, 0) PARA(0x258, 0x4F, a > b, 0) PARA(0x2D8, 0x5F, (u32)a > (u32)b, 0)
    // desvios
    poe(0x64, 9, OP { s.pc = (s.pc - 4 + I16 * 4) & LS; }); poe(0x60, 9, OP { s.pc = I16 * 4 & LS; });
    poe(0x66, 9, OP { u32 p = s.pc; s.pc = (p - 4 + I16 * 4) & LS; vD = pref(p); }); poe(0x62, 9, OP { u32 p = s.pc; s.pc = I16 * 4 & LS; vD = pref(p); });
#define SE(n, e) poe(n, 9, OP { if (e) s.pc = (s.pc - 4 + I16 * 4) & LS; });
    SE(0x42, vD.W(0) != 0) SE(0x40, vD.W(0) == 0) SE(0x46, vD.H(1) != 0) SE(0x44, vD.H(1) == 0)
    T[0x1A8] = OP { salto(s, o, true); }; T[0x1A9] = OP { u32 p = s.pc; salto(s, o, true); vD = pref(p); }; T[0x1AA] = OP { s.pc = s.srr0; if (o & 0x40000) s.interrompe = true; if (o & 0x80000) s.interrompe = false; };
    T[0x1AB] = OP { u32 p = s.pc; bool v = spu_conta_canal(s, 0); salto(s, o, v); vD = pref(p); };
    T[0x128] = OP { salto(s, o, vD.W(0) == 0); }; T[0x129] = OP { salto(s, o, vD.W(0) != 0); }; T[0x12A] = OP { salto(s, o, vD.H(1) == 0); }; T[0x12B] = OP { salto(s, o, vD.H(1) != 0); };
    T[0x1AC] = OP {}; poe(0x08, 7, OP {}); poe(0x09, 7, OP {});
    // ponto flutuante de 32 bits (a thread da SPU roda cortando, não arredondando)
    V(0x2C4, PW r.w[i] = fs(sf(a.w[i]) + sf(b.w[i]))); V(0x2C5, PW r.w[i] = fs(sf(a.w[i]) - sf(b.w[i]))); V(0x2C6, PW r.w[i] = fs(sf(a.w[i]) * sf(b.w[i])));
#define FMA(n, e) poe(n, 4, OP { V128 a = vA, b = vB, k = s.r[rt], r; PW { double x = sf(a.w[i]), y = sf(b.w[i]), z = sf(k.w[i]); r.w[i] = fs(e); } s.r[rc4] = r; });
    FMA(0xE, std::fma(x, y, z)) FMA(0xD, std::fma(-x, y, z)) FMA(0xF, std::fma(x, y, -z))
    V(0x1B8, PW { double x = sf(a.w[i]); r.w[i] = x == 0 ? (a.w[i] & 0x80000000) | 0x7FFFFFFF : fs(1.0 / x); }); V(0x1B9, PW { double x = std::fabs(sf(a.w[i])); r.w[i] = x == 0 ? 0x7FFFFFFF : fs(1.0 / std::sqrt(x)); }); V(0x3D4, r = b);
#define F8(n, ...) poe(n, 10, OP { V128 a = vA, r; int e = o >> 14 & 255; (void)e; PW { __VA_ARGS__ } vD = r; })
    F8(0x1DA, r.w[i] = fs(std::ldexp((double)a.sw[i], e - 155));); F8(0x1DB, r.w[i] = fs(std::ldexp((double)a.w[i], e - 155)););
    F8(0x1D8, double d = std::trunc(std::ldexp(sf(a.w[i]), 173 - e)); r.sw[i] = d >= 2147483647.0 ? INT32_MAX : d <= -2147483648.0 ? INT32_MIN : (s32)d;); F8(0x1D9, double d = std::trunc(std::ldexp(sf(a.w[i]), 173 - e)); r.w[i] = d >= 4294967295.0 ? ~0u : d <= 0 ? 0 : (u32)d;);
    V(0x3C2, PW r.w[i] = sf(a.w[i]) == sf(b.w[i]) ? ~0u : 0); V(0x3CA, PW r.w[i] = std::fabs(sf(a.w[i])) == std::fabs(sf(b.w[i])) ? ~0u : 0);
    V(0x2C2, PW r.w[i] = sf(a.w[i]) > sf(b.w[i]) ? ~0u : 0); V(0x2CA, PW r.w[i] = std::fabs(sf(a.w[i])) > std::fabs(sf(b.w[i])) ? ~0u : 0);
    // 64 bits
#define V2(n, e) T[n] = OP { Perto p; V128 a = vA, b = vB, r; for (int i = 0; i < 2; i++) { double x = a.fd[i], y = b.fd[i], z = vD.fd[i]; (void)x; (void)y; (void)z; r.fd[i] = dbl_nan(e, x, y); } vD = r; }
    V2(0x2CC, x + y); V2(0x2CD, x - y); V2(0x2CE, x * y); V2(0x35C, std::fma(x, y, z)); V2(0x35E, -(std::fma(x, y, -z))); V2(0x35D, std::fma(x, y, -z)); V2(0x35F, -(std::fma(x, y, z)));
    T[0x3B8] = OP { V128 a = vA, r; for (int i = 0; i < 2; i++) { u32 v = a.W(2 * i); float f; memcpy(&f, &v, 4); r.FD(i) = (v & 0x7F800000) ? dbl_nan((double)f, 0, 0) : std::copysign(0.0, (double)f); } vD = r; };
    T[0x3B9] = OP { Perto p; V128 a = vA, r; r.q = 0; for (int i = 0; i < 2; i++) { float f = (float)dbl_nan(a.FD(i), 0, 0); memcpy(&r.W(2 * i), &f, 4); } vD = r; };
#define C2(n, e) V(n, for (int i = 0; i < 2; i++) { double x = a.fd[i], y = b.fd[i]; r.d[i] = (e) ? ~0ull : 0; })
    C2(0x3C3, x == y); C2(0x3CB, std::fabs(x) == std::fabs(y)); C2(0x2C3, x > y); C2(0x2CB, std::fabs(x) > std::fabs(y));
    T[0x3BF] = OP { V128 a = vA, r; u32 m = I7; for (int i = 0; i < 2; i++) { double x = a.fd[i]; int k = std::fpclassify(x), n = std::signbit(x); bool v = (k == FP_NAN && (m & 0x40)) || (k == FP_INFINITE && (m & (n ? 0x10 : 0x20))) || (k == FP_ZERO && (m & (n ? 4 : 8))) || (k == FP_SUBNORMAL && (m & (n ? 1 : 2))); r.d[i] = v ? ~0ull : 0; } vD = r; };
    T[0x3BA] = OP {}; T[0x398] = OP { vD.q = 0; };
    // controle e canais
    T[0x000] = OP { spu_para(s, o & 0x3FFF); }; T[0x140] = OP { para_spu(s, "parada de depuração"); };
    T[0x001] = T[0x201] = OP {}; T[0x002] = T[0x003] = OP { std::atomic_thread_fence(std::memory_order_seq_cst); }; T[0x00C] = OP { vD.q = 0; }; T[0x10C] = OP {};
    T[0x00D] = OP { vD = pref(spu_le_canal(s, ra)); }; T[0x00F] = OP { vD = pref(spu_conta_canal(s, ra)); }; T[0x10D] = OP { spu_escreve_canal(s, ra, vD.W(0)); };
}
void spu_roda(SpuThread& s) {
    while (!parando.load(std::memory_order_relaxed) && !s.g->sair.load(std::memory_order_relaxed)) {
        for (int n = 0; n < 4096; n++) {
            u32 o; memcpy(&o, s.ls + (s.pc & LS & ~3u), 4); o = sw(o); s.pc = (s.pc + 4) & LS;
            T[o >> 21](s, o);
        }
        if (s.interrompe && (s.ev_estado & s.ev_mascara)) { s.interrompe = false; s.srr0 = s.pc; s.pc = 0; }
    }
}
