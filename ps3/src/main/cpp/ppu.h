// O processador principal (PPU): estado e interpretador.
#pragma once
#include "base.h"

struct Thread;
struct Ppu {
    u64 gpr[32]{};
    double fpr[32]{};
    V128 vr[32]{};
    u64 lr = 0, ctr = 0;
    u32 pc = 0;
    u8 cr[8]{};              // cada campo: LT 8, GT 4, EQ 2, SO 1
    u8 ca = 0, ov = 0, so = 0, xcnt = 0;
    u32 fpscr = 0, vscr = 0x10000, vrsave = 0;
    u32 raddr = 0; u64 rval = 0; u8 rtam = 0;  // reserva de lwarx e ldarx
    Thread* t = nullptr;
};
struct SaiThread { u64 valor; };   // lançada para encerrar a thread do console
struct FimProcesso { int codigo; };
struct Falha { std::string texto; };

using OpPpu = void (*)(Ppu&, u32);
OpPpu decodifica(u32 op);
void ppu_inicia();
void ppu_roda(Ppu& c, u32 ate);                   // roda até o endereço "ate"
void ppu_esquece(u32 a, u32 tam);                 // o código nessa faixa mudou
u64 ppu_chama(Ppu& c, u32 descritor, std::initializer_list<u64> args);  // chama uma função do programa
std::string ppu_estado(Ppu& c);
constexpr u32 VOLTA = 0xFFFFFFF0u;                // endereço de retorno das chamadas feitas pelo motor

extern std::atomic<bool> parando;                 // o motor está fechando
std::mutex& tranca_linha(u32 a);                  // uma trava por linha de 128 bytes, para as reservas
void lv2_chama(Ppu& c);
void hle_chama(Ppu& c, u32 indice);
