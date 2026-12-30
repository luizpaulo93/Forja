// Forja, motor de PS3. GPL-3.0-or-later. Escrito para o Forja, a partir de documentação pública
// e dos cabeçalhos do PSL1GHT (MIT). Nada aqui vem de outro emulador de PS3.
#pragma once
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <functional>
#include <mutex>
#include <string>
#include <vector>

using u8 = uint8_t; using u16 = uint16_t; using u32 = uint32_t; using u64 = uint64_t;
using s8 = int8_t; using s16 = int16_t; using s32 = int32_t; using s64 = int64_t;
using u128 = unsigned __int128;

static inline u16 sw(u16 v) { return __builtin_bswap16(v); }
static inline u32 sw(u32 v) { return __builtin_bswap32(v); }
static inline u64 sw(u64 v) { return __builtin_bswap64(v); }

// Os 4 GB de endereços do console ficam reservados de uma vez; M é o começo deles.
extern u8* M;

template <class T> static inline T le_(u32 a) { T v; memcpy(&v, M + a, sizeof v); return v; }
template <class T> static inline void es_(u32 a, T v) { memcpy(M + a, &v, sizeof v); }
static inline u8 r8(u32 a) { return M[a]; }
static inline u16 r16(u32 a) { return sw(le_<u16>(a)); }
static inline u32 r32(u32 a) { return sw(le_<u32>(a)); }
static inline u64 r64(u32 a) { return sw(le_<u64>(a)); }
static inline void w8(u32 a, u8 v) { M[a] = v; }
static inline void w16(u32 a, u16 v) { es_<u16>(a, sw(v)); }
static inline void w32(u32 a, u32 v) { es_<u32>(a, sw(v)); }
static inline void w64(u32 a, u64 v) { es_<u64>(a, sw(v)); }
static inline float rf32(u32 a) { u32 v = r32(a); float f; memcpy(&f, &v, 4); return f; }
static inline void wf32(u32 a, float f) { u32 v; memcpy(&v, &f, 4); w32(a, v); }
// Palavras que duas threads trocam (put, get, labels): sempre com ordem garantida.
static inline u32 ar32(u32 a) { return sw(__atomic_load_n((u32*)(M + a), __ATOMIC_ACQUIRE)); }
static inline void aw32(u32 a, u32 v) { __atomic_store_n((u32*)(M + a), sw(v), __ATOMIC_RELEASE); }

// Vetor de 128 bits guardado ao contrário (como um inteiro de 128 bits da máquina),
// para as contas por posição serem diretas. As funções abaixo usam a numeração do console.
union alignas(16) V128 {
    u8 b[16]; s8 sb[16]; u16 h[8]; s16 sh[8]; u32 w[4]; s32 sw[4]; u64 d[2]; s64 sd[2]; float f[4]; double fd[2]; u128 q;
    u8& B(int i) { return b[15 - i]; }      s8& SB(int i) { return sb[15 - i]; }
    u16& H(int i) { return h[7 - i]; }      s16& SH(int i) { return sh[7 - i]; }
    u32& W(int i) { return w[3 - i]; }      s32& SW(int i) { return sw[3 - i]; }
    u64& D(int i) { return d[1 - i]; }      float& F(int i) { return f[3 - i]; }
    double& FD(int i) { return fd[1 - i]; }
};
static inline u128 sw128(u128 v) { return ((u128)sw((u64)v) << 64) | sw((u64)(v >> 64)); }
static inline V128 rv(u32 a) { u128 q; memcpy(&q, M + (a & ~15u), 16); V128 v; v.q = sw128(q); return v; }
static inline void wv(u32 a, V128 v) { u128 q = sw128(v.q); memcpy(M + (a & ~15u), &q, 16); }

// Erros do sistema do console.
enum : u32 {
    OK = 0, EAGAIN_ = 0x80010001, EINVAL_ = 0x80010002, ENOSYS_ = 0x80010003, ENOMEM_ = 0x80010004, ESRCH_ = 0x80010005,
    ENOENT_ = 0x80010006, ENOEXEC_ = 0x80010007, EDEADLK_ = 0x80010008, EPERM_ = 0x80010009, EBUSY_ = 0x8001000A,
    ETIMEDOUT_ = 0x8001000B, EABORT_ = 0x8001000C, EFAULT_ = 0x8001000D, ESTAT_ = 0x8001000F, EALIGN_ = 0x80010010,
    EKRESOURCE_ = 0x80010011, EISDIR_ = 0x80010012, ECANCELED_ = 0x80010013, EEXIST_ = 0x80010014, EISCONN_ = 0x80010015,
    ENOTCONN_ = 0x80010016, ENOTDIR_ = 0x8001002E, EMFILE_ = 0x8001002B, EBADF_ = 0x8001002A, ENOTEMPTY_ = 0x80010036,
};

void registra(const char* fmt, ...) __attribute__((format(printf, 1, 2)));  // diário do motor
extern int nivel_registro;                                                   // 0 só erros, 1 avisos, 2 tudo
#define AVISO(...) do { if (nivel_registro >= 1) registra(__VA_ARGS__); } while (0)
#define DETALHE(...) do { if (nivel_registro >= 2) registra(__VA_ARGS__); } while (0)

u64 agora_us();       // relógio que só anda para a frente, em microssegundos
u64 base_de_tempo();  // o contador do console, a 79,8 MHz
constexpr u64 FREQ_TB = 79800000;
