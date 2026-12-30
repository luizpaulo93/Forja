// Demonstração do motor de PS3 do Forja: uma bigorna com fogo azul. Programa livre (GPL-3.0-or-later), escrito para o Forja.
// Analógico esquerdo gira, direito aproxima, X bate o martelo. Roda sem nada de terceiros: só as funções do sistema do console.
typedef unsigned char u8; typedef unsigned short u16; typedef unsigned int u32; typedef unsigned long u64; typedef int s32;
extern u64 chama(u32 d, u64 a, u64 b, u64 c, u64 d_, u64 e, u64 f, u64 g); extern void dorme(u64 us); extern void sai(int);
extern volatile u32 gcm_pos[], io_pos[], au_pos[], su_pos[], pr_pos[]; extern u32 descritor_som[];
#define P(x) ((u64)(x))
#define CH(t, i, a, b, c, d, e, f) chama(t[i], P(a), P(b), P(c), P(d), P(e), P(f), 0)
void* memset(void* d, int v, u64 n) { u8* p = d; while (n--) *p++ = v; return d; }
void* memcpy(void* d, const void* s, u64 n) { u8* p = d; const u8* q = s; while (n--) *p++ = *q++; return d; }

// ---- contas ----
static float mod(float a, float b) { return a - b * (float)(s32)(a / b); }
static float sen(float x) { x = mod(x, 6.2831853f); if (x < 0) x += 6.2831853f; float s = 1; if (x > 3.1415927f) { x -= 3.1415927f; s = -1; } if (x > 1.5707963f) x = 3.1415927f - x; float q = x * x; return s * x * (1 - q * (0.16666667f - q * (0.0083333f - q * 0.000198f))); }
static float cosn(float x) { return sen(x + 1.5707963f); }
static float raiz(float x) { if (x <= 0) return 0; union { float f; u32 i; } u = {x}; u.i = (u.i >> 1) + 0x1FBC0000; float y = u.f; for (int k = 0; k < 3; k++) y = 0.5f * (y + x / y); return y; }
static u32 sorte = 12345; static float acaso(void) { sorte = sorte * 1664525 + 1013904223; return (sorte >> 8) * (1.0f / 16777216.0f); }

// ---- fluxo de comandos ----
static u32 ctx_end; static volatile u32* cx; static u32 local; static volatile u32* controle;
static void abre(u32 n) { if (cx[2] + (n + 1) * 4 > cx[1]) chama(cx[3], P(cx), n + 1, 0, 0, 0, 0, 0); }
static void poe(u32 v) { *(volatile u32*)P(cx[2]) = v; cx[2] += 4; }
static void c1(u32 m, u32 v) { abre(2); poe(1 << 18 | m); poe(v); }
static u32 bits(float f) { union { float f; u32 i; } u = {f}; return u.i; }
static void c4f(u32 m, float a, float b, float c, float d) { abre(5); poe(4 << 18 | m); poe(bits(a)); poe(bits(b)); poe(bits(c)); poe(bits(d)); }
static void cmd_solta(void) { u32 o; chama(gcm_pos[4], cx[2], P(&o), 0, 0, 0, 0, 0); __sync_synchronize(); controle[0] = o; }

// ---- programas da placa de vídeo, montados à mão ----
enum { ENT = 2, CON = 3, NADA = 1 };
static void vp(u32 op, u32 ent, u32 con, u32 t0, u32 t1, u32 saida, u32 masc, u32 fim) {   // só a unidade de vetor, uma conta por linha
    u32 a = t0 | 0x1B << 8, b = t1 | 0x1B << 8, w[4];
    w[0] = 1u << 30 | 0x3F << 15 | 7 << 10 | 0x1B << 2; w[1] = op << 22 | con << 12 | ent << 8 | a >> 9; w[2] = a << 23 | b << 6; w[3] = masc << 13 | 0x3F << 7 | saida << 2 | fim;
    abre(5); poe(4 << 18 | 0x0B80); for (int i = 0; i < 4; i++) poe(w[i]);
}
static u32 fp_instr(volatile u32* p, u32 op, u32 ent, u32 s0, u32 s1, u32 fim) {
    u32 w[4] = {fim | 15 << 9 | ent << 13 | op << 24, s0 | 0xE4 << 9 | 7 << 18 | 0xE4u << 21, s1 | 0xE4 << 9, 0xE4 << 9};
    for (int i = 0; i < 4; i++) p[i] = w[i] << 16 | w[i] >> 16; return 4;
}

// ---- memória de vídeo ----
#define LARG_T 256
static u32 fp_em, tex_em, vtx_em[2], prof, tela[2], larg, alt; static u8* tx;
typedef struct { float x, y, z, u, v; u8 c[4]; } Vert;   // 24 bytes
static Vert* vt; static u32 nv, qual;
#define VMAX 12000

// letras de 5x7, uma linha por número, desenhadas para esta demonstração
static const char LETRAS[] = "ABCDEFGHIJKLMNOPQRSTUVXZ0123456789.:";
static const u8 FONTE[36][7] = {
{14,17,17,31,17,17,17},{30,17,17,30,17,17,30},{14,17,16,16,16,17,14},{30,17,17,17,17,17,30},{31,16,16,30,16,16,31},{31,16,16,30,16,16,16},{14,17,16,23,17,17,15},{17,17,17,31,17,17,17},{14,4,4,4,4,4,14},{7,2,2,2,2,18,12},{17,18,20,24,20,18,17},{16,16,16,16,16,16,31},
{17,27,21,21,17,17,17},{17,25,21,19,17,17,17},{14,17,17,17,17,17,14},{30,17,17,30,16,16,16},{14,17,17,17,21,18,13},{30,17,17,30,20,18,17},{15,16,16,14,1,1,30},{31,4,4,4,4,4,4},{17,17,17,17,17,17,14},{17,17,17,17,17,10,4},{17,17,10,4,10,17,17},{31,1,2,4,8,16,31},
{14,17,19,21,25,17,14},{4,12,4,4,4,4,14},{14,17,1,2,4,8,31},{31,2,4,2,1,17,14},{2,6,10,18,31,2,2},{31,16,30,1,1,17,14},{6,8,16,30,17,17,14},{31,1,2,4,8,8,8},{14,17,17,14,17,17,14},{14,17,17,15,1,2,12},{0,0,0,0,0,12,12},{0,12,12,0,12,12,0}};

static void vert(float x, float y, float z, float u, float v, u32 cor) { if (nv >= VMAX) return; Vert* p = &vt[nv++]; p->x = x; p->y = y; p->z = z; p->u = u; p->v = v; *(u32*)p->c = cor; }
static u32 cor(float r, float g, float b, float a) { float k[4] = {r, g, b, a}; u32 v = 0; for (int i = 0; i < 4; i++) { float f = k[i] < 0 ? 0 : k[i] > 1 ? 1 : k[i]; v = v << 8 | (u32)(f * 255); } return v; }

static void matriz(const float* m) { abre(18); poe(17 << 18 | 0x1EFC); poe(0); for (int i = 0; i < 16; i++) poe(bits(m[i])); }
static u32 feito;
static void desenha(void) {   // tudo o que entrou desde a última vez, em quadrados
    for (u32 n = nv - feito; n;) { u32 k = n > 256 ? 256 : n; c1(0x1808, 8); c1(0x1814, (k - 1) << 24 | feito); c1(0x1808, 0); feito += k; n -= k; }
}

// ---- cena ----
static float olho_x[3], olho_y[3], olho_z[3], recuo = 6.2f;
static float brilho_fogo = 1, impacto = 0;
static void quad(const float p[4][3], const float n[3], const float base[3], float brasa) {
    // luz fria de cima e o fogo azul de baixo, à frente
    for (int i = 0; i < 4; i++) {
        float lx = -p[i][0] * 0.4f, ly = -1.6f - p[i][1], lz = 1.4f - p[i][2], d = raiz(lx * lx + ly * ly + lz * lz) + 0.01f, f = (n[0] * lx + n[1] * ly + n[2] * lz) / d; f = (f > 0 ? f : 0) * 2.6f * brilho_fogo / (1 + d * d * 0.35f);
        float a = n[0] * -0.35f + n[1] * 0.85f + n[2] * 0.4f; a = 0.10f + (a > 0 ? a : 0) * 0.55f;
        vert(p[i][0], p[i][1], p[i][2], 0.98f, 0.98f, cor(base[0] * (a + f * 0.12f) + brasa, base[1] * (a + f * 0.45f) + brasa * 0.45f, base[2] * (a + f) + brasa * 0.12f, 1));
    }
}
static void bloco(float x0, float x1, float y0, float y1, float z0, float z1, float ab, const float* base, float brasa) {   // ab: quanto a base é mais larga que o topo
    float b0 = x0 - ab, b1 = x1 + ab, d0 = z0 - ab, d1 = z1 + ab;
    float f[6][4][3] = {{{b0, y0, d1}, {b1, y0, d1}, {x1, y1, z1}, {x0, y1, z1}}, {{b1, y0, d0}, {b0, y0, d0}, {x0, y1, z0}, {x1, y1, z0}}, {{b1, y0, d1}, {b1, y0, d0}, {x1, y1, z0}, {x1, y1, z1}}, {{b0, y0, d0}, {b0, y0, d1}, {x0, y1, z1}, {x0, y1, z0}}, {{x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}, {x0, y1, z0}}, {{b0, y0, d0}, {b1, y0, d0}, {b1, y0, d1}, {b0, y0, d1}}};
    static const float n[6][3] = {{0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}}; for (int i = 0; i < 6; i++) quad(f[i], n[i], base, brasa);
}
static void chifre(const float* base) {   // a ponta da bigorna
    for (int k = 0; k < 10; k++) { float a0 = k * 0.628318f, a1 = a0 + 0.628318f, c0 = cosn(a0), s0 = sen(a0), c1_ = cosn(a1), s1 = sen(a1); float p[4][3] = {{-1.15f, 0.62f + s0 * 0.28f, c0 * 0.42f}, {-2.3f, 0.84f, 0}, {-2.3f, 0.84f, 0}, {-1.15f, 0.62f + s1 * 0.28f, c1_ * 0.42f}}; float n[3] = {-0.3f, (s0 + s1) * 0.5f, (c0 + c1_) * 0.5f}; quad(p, n, base, 0); }
}
static void sprite(float x, float y, float z, float t, u32 c) {
    static const float q[4][2] = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}; for (int i = 0; i < 4; i++) { float a = q[i][0] * t, b = q[i][1] * t; vert(x + olho_x[0] * a + olho_y[0] * b, y + olho_x[1] * a + olho_y[1] * b, z + olho_x[2] * a + olho_y[2] * b, (q[i][0] + 1) * 0.125f + 0.0f, 0.5f + (q[i][1] + 1) * 0.125f, c); }
}
static void escreve(float x, float y, float t, const char* s, u32 c) {   // tela em pontos, y para baixo
    for (; *s; s++, x += t * 6) { int k = -1; for (int i = 0; LETRAS[i]; i++) if (LETRAS[i] == *s) k = i; if (k < 0) continue; float u = (k % 32) * 8 / 256.0f, v = (k / 32) * 8 / 64.0f, du = 5 / 256.0f, dv = 7 / 64.0f, l = t * 5, a = t * 7; vert(x, y + a, 0, u, v + dv, c); vert(x + l, y + a, 0, u + du, v + dv, c); vert(x + l, y, 0, u + du, v, c); vert(x, y, 0, u, v, c); }
}
#define FOGO 110
#define FAISCAS 60
typedef struct { float x, y, z, vx, vy, vz, vida, tam; } Part;
static Part fogo[FOGO], fai[FAISCAS];

// ---- som, numa thread só dele ----
static volatile u32 batida = 0;
void som(void) {
    static struct { u64 canais, blocos, atrib; float nivel; } pp = {2, 8, 0, 1}; static u32 porta, conf[8]; if ((s32)CH(au_pos, 0, 0, 0, 0, 0, 0, 0) < 0) return; if ((s32)CH(au_pos, 1, &pp, &porta, 0, 0, 0, 0) < 0) return;
    CH(au_pos, 3, porta, conf, 0, 0, 0, 0); CH(au_pos, 2, porta, 0, 0, 0, 0, 0);
    volatile u64* lendo = (volatile u64*)P(conf[0]); float* d = (float*)P(conf[7]); u32 b = 2, vista = 0; float env = 0, f1 = 0, f2 = 0, f3 = 0, grave = 0, ch = 0, vento = 0;
    for (;;) {
        u32 agora = (u32)*lendo; if (((b - agora) & 7) > 3 || b == agora) { if (b == agora) b = (agora + 2) & 7; else { dorme(1500); continue; } }
        if (batida != vista) { vista = batida; env = 1; f1 = f2 = f3 = 0; }
        float* o = d + b * 512; vento += (acaso() - 0.5f) * 0.1f; vento *= 0.96f;
        for (int i = 0; i < 256; i++) {
            float v = 0; if (env > 0.002f) { f1 += 0.1545f; f2 += 0.4163f; f3 += 0.7311f; v = env * (sen(f1) * 0.22f + env * sen(f2) * 0.16f + env * env * sen(f3) * 0.12f); env *= 0.99986f; }
            grave += 0.0072f; if (grave > 6.2831853f) grave -= 6.2831853f; ch += ((acaso() - 0.5f) - ch) * 0.06f; float r = ch * (0.10f + vento * 0.1f) + sen(grave) * 0.02f; o[2 * i] = v + r; o[2 * i + 1] = v * 0.85f + r;
        }
        b = (b + 1) & 7;
    }
}

static volatile int acaba = 0;
static u32 num(char* s, u32 v) { char t[12]; int n = 0; do t[n++] = '0' + v % 10; while (v /= 10); u32 r = n; while (n) *s++ = t[--n]; *s = 0; return r; }
static inline u64 tempo(void) { u64 v; __asm__ volatile("mfspr %0, 268" : "=r"(v)); return v; }

void principal(void) {
    static u8 st[16]; static u16 res[2]; static u8 vc[16];
    CH(su_pos, 2, 0, 0, st, 0, 0, 0); CH(su_pos, 3, st[8], res, 0, 0, 0, 0); larg = res[0]; alt = res[1]; vc[0] = st[8]; *(u32*)(vc + 12) = larg * 4; CH(su_pos, 4, 0, vc, 0, 0, 0, 0);
    static u8 mem[2 << 20] __attribute__((aligned(1 << 20))); chama(gcm_pos[0], P(&ctx_end), 0x80000, 0x100000, P(mem), 0, 0, 0); cx = (volatile u32*)P(ctx_end);
    static u32 cfg[6]; CH(gcm_pos, 1, cfg, 0, 0, 0, 0, 0); local = cfg[0]; controle = (volatile u32*)chama(gcm_pos[3], 0, 0, 0, 0, 0, 0, 0);
    u32 em = 0, passo = larg * 4, tam = (passo * alt + 0xFFFF) & ~0xFFFFu; tela[0] = em; em += tam; tela[1] = em; em += tam; prof = em; em += tam; tex_em = em; em += 0x10000; fp_em = em; em += 0x1000; vtx_em[0] = em; em += VMAX * sizeof(Vert); vtx_em[1] = em;
    CH(gcm_pos, 2, 0, tela[0], passo, larg, alt, 0); CH(gcm_pos, 2, 1, tela[1], passo, larg, alt, 0); CH(gcm_pos, 5, 2, 0, 0, 0, 0, 0);
    CH(io_pos, 0, 7, 0, 0, 0, 0, 0);
    // textura: letras em cima, uma bola suave embaixo à esquerda, branco no canto
    tx = (u8*)P(local + tex_em); memset(tx, 0, 256 * 64); for (int k = 0; k < 36; k++) for (int y = 0; y < 7; y++) for (int x = 0; x < 5; x++) if (FONTE[k][y] >> (4 - x) & 1) tx[((k / 32) * 8 + y) * 256 + (k % 32) * 8 + x] = 255;
    for (int y = 0; y < 16; y++) for (int x = 0; x < 64; x++) { float a = (x - 31.5f) / 32, b = (y - 7.5f) / 8, d = 1 - (a * a + b * b); tx[(32 + y) * 256 + x] = d > 0 ? (u8)(d * d * 255) : 0; }
    for (int y = 56; y < 64; y++) for (int x = 240; x < 256; x++) tx[y * 256 + x] = 255;
    volatile u32* f = (volatile u32*)P(local + fp_em); f += fp_instr(f, 0x17, 4, 1, 0, 0); fp_instr(f, 2, 1, 0 << 2, 1, 1);
    static u64 th; chama(pr_pos[0], P(&th), P(descritor_som), 0, 900, 0x4000, 0, P("som"));

    for (int i = 0; i < FOGO; i++) fogo[i].vida = -acaso();
    float ang = 0.6f, inc = 0.32f, martelo = 0; u32 antes = 0, quadro = 0, fps = 0, contados = 0; u64 marca = tempo(); static u32 pad[34];
    while (!acaba) {
        CH(io_pos, 1, 0, pad, 0, 0, 0, 0); u16* bt = (u16*)&pad[1]; u32 b = (u32)(bt[2] & 255) << 8 | (bt[3] & 255); float ax = ((s32)(bt[6] & 255) - 128) / 128.0f, ay = ((s32)(bt[7] & 255) - 128) / 128.0f, ry = ((s32)(bt[5] & 255) - 128) / 128.0f; if (pad[0] == 0) ax = ay = ry = 0;
        if (b & 0x8000) ax = -1; if (b & 0x2000) ax = 1; if (b & 0x1000) ay = -1; if (b & 0x4000) ay = 1;
        if (ax * ax < 0.03f) ax = 0; if (ay * ay < 0.03f) ay = 0; if (ry * ry < 0.03f) ry = 0;
        ang += ax * 0.045f + 0.004f; inc += ay * 0.03f; if (inc < 0.05f) inc = 0.05f; if (inc > 1.2f) inc = 1.2f; recuo += ry * 0.08f; if (recuo < 4) recuo = 4; if (recuo > 11) recuo = 11;
        if ((b & ~antes & 0x40) || (quadro % 150 == 90 && !(b & 0x40) && quadro < 1300)) martelo = 1; antes = b;
        float ma = martelo;
        if (martelo > 0) { float v = martelo; martelo -= 0.085f; if (v > 0.5f && martelo <= 0.5f) { impacto = 1; batida++; for (int i = 0; i < FAISCAS; i++) { Part* p = &fai[i]; p->x = 0.35f; p->y = 1.12f; p->z = 0; float a = acaso() * 6.283f, h = 0.03f + acaso() * 0.07f; p->vx = cosn(a) * h; p->vz = sen(a) * h; p->vy = 0.03f + acaso() * 0.10f; p->vida = 0.5f + acaso() * 0.6f; p->tam = 0.025f + acaso() * 0.03f; } } }
        impacto *= 0.9f; brilho_fogo = 0.9f + 0.18f * sen(quadro * 0.21f) + 0.12f * sen(quadro * 0.47f) + impacto;

        // câmera
        float ca = cosn(ang), sa = sen(ang), ci = cosn(inc), si = sen(inc), alvo = 0.55f;
        olho_x[0] = ca; olho_x[1] = 0; olho_x[2] = -sa; olho_z[0] = sa * ci; olho_z[1] = si; olho_z[2] = ca * ci; olho_y[0] = -sa * si; olho_y[1] = ci; olho_y[2] = -ca * si;
        float ex = olho_z[0] * recuo, ey = olho_z[1] * recuo + alvo, ez = olho_z[2] * recuo, ff = 1.9f, asp = (float)alt / larg * (larg == 720 ? 0.84375f : 1), zn = 0.5f, zf = 40;
        #define PROD(e) (-(e[0] * ex + e[1] * ey + e[2] * ez))
        float z0 = (zf + zn) / (zn - zf), z1 = 2 * zf * zn / (zn - zf), tz = PROD(olho_z);
        float m[16] = {olho_x[0] * ff * asp, olho_x[1], olho_x[2] * ff * asp, PROD(olho_x) * ff * asp, olho_y[0] * ff, olho_y[1] * ff, olho_y[2] * ff, PROD(olho_y) * ff, olho_z[0] * z0, olho_z[1] * z0, olho_z[2] * z0, tz * z0 + z1, -olho_z[0], -olho_z[1], -olho_z[2], -tz};

        qual = quadro & 1; vt = (Vert*)P(local + vtx_em[qual]); nv = feito = 0;
        c1(0x184, 0xFEED0000); c1(0x194, 0xFEED0000); c1(0x198, 0xFEED0000); c1(0x208, 8 | 2 << 5 | 1 << 8); c1(0x20C, passo); c1(0x210, tela[qual]); c1(0x214, prof); c1(0x22C, passo); c1(0x220, 1); c1(0x200, larg << 16); c1(0x204, alt << 16);
        c1(0xA00, larg << 16); c1(0xA04, alt << 16); c1(0x8C0, larg << 16); c1(0x8C4, alt << 16); c1(0x394, 0); c1(0x398, bits(1)); c4f(0xA20, larg * 0.5f, alt * 0.5f, 0.5f, 0); c4f(0xA30, larg * 0.5f, alt * -0.5f, 0.5f, 0);
        c1(0x1D8C, 0xFFFFFF00); c1(0x1D90, 0xFF05080F); c1(0x1D94, 0xF3);
        c1(0x1E9C, 0); c1(0x1EA0, 0); for (int i = 0; i < 4; i++) vp(7, 0, i, ENT, CON, 0, 8 >> i, 0); vp(1, 3, 0, ENT, NADA, 1, 15, 0); vp(1, 8, 0, ENT, NADA, 7, 15, 1); c1(0x1FF0, 1 | 8 | 0x100); c1(0x1FF4, 1 | 1 << 14);
        c1(0x8E4, fp_em | 1); c1(0x1D60, 0x40 | 2 << 24);
        c1(0x1A00, tex_em); c1(0x1A04, 1 << 16 | 0xA1 << 8 | 2 << 4 | 8 | 1); c1(0x1A08, 3 | 3 << 8 | 3 << 16); c1(0x1A0C, 1u << 31 | 0x7800); c1(0x1A10, 0xAAE4); c1(0x1A14, 2 << 24 | 2 << 16); c1(0x1A18, 256 << 16 | 64); c1(0x1840, 1 << 20 | 256);
        c1(0x1740, 24 << 8 | 3 << 4 | 2); c1(0x1680, vtx_em[qual]); c1(0x1740 + 8 * 4, 24 << 8 | 2 << 4 | 2); c1(0x1680 + 8 * 4, vtx_em[qual] + 12); c1(0x1740 + 3 * 4, 24 << 8 | 4 << 4 | 4); c1(0x1680 + 3 * 4, vtx_em[qual] + 20);
        for (int i = 0; i < 16; i++) if (i != 0 && i != 3 && i != 8) c1(0x1740 + 4 * i, 2);
        c1(0x1710, 0); c1(0x324, 0x01010101); c1(0xA6C, 0x203); c1(0xA74, 1); c1(0xA70, 1); c1(0x310, 0); c1(0x304, 0); c1(0x183C, 0); c1(0x368, 0x1D01); c1(0x1828, 0x1B02); c1(0x182C, 0x1B02);
        matriz(m);
        static const float ferro[3] = {0.42f, 0.47f, 0.56f}, pedra[3] = {0.30f, 0.31f, 0.36f}, cabo[3] = {0.45f, 0.30f, 0.20f}, aco[3] = {0.62f, 0.66f, 0.74f};
        for (int i = -4; i < 4; i++) for (int j = -4; j < 4; j++) { float k = ((i ^ j) & 1) ? 0.9f : 0.75f, bs[3] = {pedra[0] * k, pedra[1] * k, pedra[2] * k}, p[4][3] = {{i * 1.3f, -2, j * 1.3f + 1.3f}, {i * 1.3f + 1.3f, -2, j * 1.3f + 1.3f}, {i * 1.3f + 1.3f, -2, j * 1.3f}, {i * 1.3f, -2, j * 1.3f}}; static const float n[3] = {0, 1, 0}; quad(p, n, bs, 0); }
        bloco(-0.9f, 0.9f, -1.35f, -1.0f, -0.6f, 0.6f, 0.15f, ferro, 0); bloco(-0.45f, 0.45f, -1.0f, 0.15f, -0.35f, 0.35f, 0.22f, ferro, 0); bloco(-1.15f, 1.35f, 0.15f, 0.9f, -0.45f, 0.45f, -0.22f, ferro, 0); chifre(ferro); bloco(-0.8f, 0.8f, -2.0f, -1.35f, -0.7f, 0.7f, 0.1f, pedra, 0);
        bloco(-0.55f, 1.0f, 0.9f, 1.0f, -0.09f, 0.09f, 0, aco, 0.55f + impacto * 0.6f + 0.08f * sen(quadro * 0.1f));   // a barra em brasa
        { float s = ma > 0.5f ? (ma - 0.5f) * 2 : (0.5f - ma) * 2, h = 1.0f + (ma > 0 ? s * 1.1f : 1.25f); bloco(0.12f, 0.58f, h + 0.02f, h + 0.42f, -0.35f, 0.35f, 0, aco, 0); bloco(0.28f, 0.42f, h + 0.15f, h + 0.29f, 0.35f, 1.9f, 0, cabo, 0); }
        desenha();
        c1(0xA70, 0); c1(0x310, 1); c1(0x314, 0x03020302); c1(0x318, 0x00010001); c1(0x320, 0x80068006);
        for (int i = 0; i < FOGO; i++) {
            Part* p = &fogo[i]; if (p->vida <= 0) { p->vida += 0.02f; if (p->vida <= 0) continue; float a = acaso() * 6.283f, r = 0.9f + acaso() * 0.5f; p->x = cosn(a) * r; p->z = sen(a) * r; p->y = -2; p->vx = -p->x * 0.004f; p->vz = -p->z * 0.004f; p->vy = 0.018f + acaso() * 0.022f; p->vida = 1; p->tam = 0.18f + acaso() * 0.2f; }
            p->x += p->vx + sen(quadro * 0.09f + i) * 0.004f; p->y += p->vy * (1 + impacto); p->z += p->vz; p->vida -= 0.013f; if (p->vida <= 0) { p->vida = -acaso() * 0.4f; continue; } float v = p->vida; sprite(p->x, p->y, p->z, p->tam * (0.35f + v * 0.8f), cor(0.10f + v * v * 0.35f, 0.32f + v * v * 0.5f, 1, v * 0.42f));
        }
        for (int i = 0; i < FAISCAS; i++) { Part* p = &fai[i]; if (p->vida <= 0) continue; p->vida -= 0.02f; p->x += p->vx; p->y += p->vy; p->z += p->vz; p->vy -= 0.006f; if (p->y < -1.98f) { p->y = -1.98f; p->vy *= -0.4f; } sprite(p->x, p->y, p->z, p->tam * 1.6f, cor(1, 0.75f, 0.35f, p->vida)); }
        desenha();
        // letreiro
        float e = alt / 720.0f, ml = larg == 720 ? 720 / 1280.0f / e : 1; float t2[16] = {2.0f / larg, 0, 0, -1, 0, -2.0f / alt, 0, 1, 0, 0, 0, -1, 0, 0, 0, 1}; (void)ml; matriz(t2); c1(0xA74, 0); c1(0x318, 0x03030303);
        // no meio, entre os botões da tela do Forja
        #define CENTRO(y, t, txt, c) { u32 k_ = 0; while (txt[k_]) k_++; escreve(larg * 0.5f - (k_ * 6 - 1) * (t) * e * 0.5f, (y) * e, (t) * e, txt, c); }
        CENTRO(92, 6, "FORJA", cor(0.55f, 0.78f, 1, 1)) CENTRO(146, 2.2f, "MOTOR DE PS3 EM DEMONSTRACAO", cor(0.75f, 0.82f, 0.92f, 0.9f)) CENTRO(170, 2.2f, "X BATE O MARTELO   ANALOGICO GIRA", cor(0.75f, 0.82f, 0.92f, 0.75f))
        contados++; u64 ag = tempo(); if (ag - marca > 79800000) { fps = (u32)((contados * 79800000ul + (ag - marca) / 2) / (ag - marca)); contados = 0; marca = ag; } if (fps) { char s[16]; u32 k = num(s, fps); s[k] = ' '; s[k + 1] = 'F'; s[k + 2] = 'P'; s[k + 3] = 'S'; s[k + 4] = 0; CENTRO(194, 2.2f, s, cor(0.55f, 0.78f, 1, 0.9f)); }
        desenha();
        __sync_synchronize(); CH(gcm_pos, 6, cx, qual, 0, 0, 0, 0); cmd_solta(); CH(gcm_pos, 7, cx, 0, 0, 0, 0, 0);
        quadro++; CH(su_pos, 1, 0, 0, 0, 0, 0, 0);
        // espera a troca de tela, para nunca escrever nos vértices que a placa ainda lê
        static int primeiro = 1; if (primeiro) primeiro = 0; { u32 o; chama(gcm_pos[4], cx[2], P(&o), 0, 0, 0, 0, 0); cmd_solta(); for (int g = 0; controle[1] != o && g < 4000; g++) dorme(200); }
    }
}
