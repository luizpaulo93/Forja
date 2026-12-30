// A placa de vídeo (RSX): fila de comandos, registradores e desenho pelo processador.
// Os números dos métodos vêm de nv40.h do PSL1GHT (projeto nouveau, MIT).
#pragma once
#include "base.h"

struct Rsx {
    u32 reg[0x10000 / 4]{};          // um registrador por método, com o subcanal nos 3 bits altos
    u32 vp[544][4]{};                // programa de vértice
    float vc[544][4]{};              // constantes do programa de vértice
    u32 vp_pos = 0, vp_sub = 0;
    float atual[16][4]{};            // valor fixo de cada atributo
    // endereços
    u32 ctrl = 0, labels = 0, local = 0xC0000000u, local_tam = 0x0F900000u;
    u16 io_ea[3072], ea_io[3072];    // E/S -> endereço e o contrário, em MB
    // desenho em andamento
    u32 primitiva = 0;
    struct Faixa { u32 ini, n; bool indice; };
    std::vector<Faixa> faixas; std::vector<u32> soltos;
    std::vector<std::vector<float>> imediatos;     // vértices mandados pelo registrador
    u32 ref = 0, desenhos = 0;
};
extern Rsx R;
#define REG(m) (R.reg[(m) >> 2])
static inline float regf(u32 m) { float f; memcpy(&f, &REG(m), 4); return f; }
u32 rsx_endereco(u32 local_ou_principal, u32 desl);   // 0 local, 1 principal; devolve o endereço do programa
void rsx_liga(); void rsx_desliga();
void rsx_desenha();           // fecha um BEGIN/END
void rsx_limpa(u32 mascara);
void rsx_flip(u32 id);        // chegou o comando de troca de tela
void trabalho_paralelo(int n, const std::function<void(int)>& f);
