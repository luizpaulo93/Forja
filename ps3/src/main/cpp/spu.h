// Os processadores auxiliares (SPU): estado, interpretador, canais e DMA.
#pragma once
#include "sistema.h"

struct GrupoSpu;
struct SpuThread : Objeto {
    V128 r[128]{};
    u8* ls = nullptr;                    // 256 KB
    u32 pc = 0, id = 0, indice = 0;
    GrupoSpu* g = nullptr;
    // canais
    std::mutex m; std::condition_variable cv;
    std::deque<u32> entra; u32 sai = 0; bool tem_sai = false; u32 sai_int = 0; bool tem_int = false;
    u32 sinal[2]{}; bool tem_sinal[2]{}; bool sinal_ou[2]{};
    u32 ev_mascara = 0, ev_estado = 0; bool interrompe = false; u32 srr0 = 0;
    u32 lsa = 0, eah = 0, eal = 0, tam = 0, etiqueta = 0, masc_etiqueta = 0; bool tem_estado_et = false; u32 estado_et = 0;
    u32 atomico = 0; bool tem_atomico = false;
    u32 res_ea = 0; bool res = false; u8 res_dados[128];
    u32 dec_valor = 0; u64 dec_tb = 0;
    // sistema
    u64 args[4]{}; u32 imagem_entrada = 0; std::vector<u8> imagem; std::string nome;
    std::map<u32, std::weak_ptr<FilaEventos>> portas, filas;
    u32 saida = 0; bool pronto = false, rodando = false, acabou = true;
};
struct GrupoSpu : Objeto {
    u32 id = 0, n = 0, prio = 100; std::string nome; std::vector<std::shared_ptr<SpuThread>> t;
    bool rodando = false, parar = false; std::atomic<bool> sair{false}; u32 causa = 0, estado = 0, vivas = 0; bool foi = false, suspenso = false;
    std::condition_variable cv; std::weak_ptr<FilaEventos> ev_roda, ev_excecao;
};
struct SaiSpu { bool grupo; u32 v; };
void spu_decodifica_monta();
void spu_roda(SpuThread& s);
u32 spu_le_canal(SpuThread& s, u32 ch);
u32 spu_conta_canal(SpuThread& s, u32 ch);
void spu_escreve_canal(SpuThread& s, u32 ch, u32 v);
void spu_para(SpuThread& s, u32 codigo);
