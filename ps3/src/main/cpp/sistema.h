// O sistema do console (LV2) visto pelo motor: threads, travas, eventos, memória, arquivos.
#pragma once
#include "ppu.h"
#include <condition_variable>
#include <deque>
#include <map>
#include <memory>
#include <thread>

extern std::mutex K;                        // a trava do "kernel": tudo que muda estado passa por ela
using Tranca = std::unique_lock<std::mutex>;

struct Thread {
    Ppu c;
    u32 id = 0; int prio = 1001; u32 pilha = 0, tam_pilha = 0, tls = 0;
    std::string nome;
    bool junta = true, iniciada = false, acabou = false, aguardada = false;
    u64 valor = 0; u32 entrada = 0;         // descritor da função
    // espera
    std::condition_variable cv; bool acordada = false; u32 resultado = 0; u64 dados[4]{}; u64 pedido = 0, modo = 0;
    std::condition_variable fim;
};
using FilaT = std::deque<Thread*>;
u32 dorme(Tranca& k, Thread* t, FilaT& f, u64 us);      // devolve 0 quando acordada, ou o erro
Thread* acorda(FilaT& f, u32 protocolo, u32 resultado = OK);  // acorda uma; nulo se ninguém espera
void acorda_todas(FilaT& f, u32 resultado);

struct Objeto { virtual ~Objeto() = default; };
u32 poe_objeto(u32 classe, std::shared_ptr<Objeto> o);
std::shared_ptr<Objeto> acha_objeto(u32 id);
void tira_objeto(u32 id);
template <class T> std::shared_ptr<T> acha(u32 id) { return std::dynamic_pointer_cast<T>(acha_objeto(id)); }

struct Mutex : Objeto { u32 protocolo = 1; bool recursivo = false; Thread* dono = nullptr; u32 conta = 0; int conds = 0; FilaT fila; };
struct Cond : Objeto { std::shared_ptr<Mutex> m; FilaT fila; };
struct Semaforo : Objeto { u32 protocolo = 1; s32 valor = 0, maximo = 0; FilaT fila; };
struct Evento { u64 v[4]; };
struct SpuThread;
struct FilaEventos : Objeto {
    u32 protocolo = 1, tipo = 1, cabe = 127, id = 0; u64 chave = 0; bool viva = true; std::deque<Evento> ev; FilaT fila;
    std::condition_variable cv_spu;          // threads de SPU esperando nesta fila
};
struct Porta : Objeto { u32 tipo = 1; u64 nome = 0; u32 id = 0; std::weak_ptr<FilaEventos> f; };
struct Bandeira : Objeto { u32 protocolo = 1, tipo = 0; u64 v = 0; FilaT fila; };
struct LeEscreve : Objeto { int leitores = 0; Thread* dono = nullptr; FilaT le, es; u32 protocolo = 1; };

u32 manda_evento(FilaEventos& f, u64 a, u64 b, u64 c, u64 d);   // com K travada
u32 bandeira_liga(Bandeira& b, u64 v);                          // com K travada

// memória
u32 mem_pega(u32 tam, u32 alinha, u32 de, u32 ate); // 0 se não coube
bool mem_solta(u32 a, u32* tam = nullptr);
u32 mem_livre();
bool mem_existe(u32 a, u32 n);

// threads
Thread* cria_thread(u32 descritor, u64 arg, int prio, u32 pilha, u32 opcoes, const std::string& nome, u32 tls);
void inicia_thread(Thread* t);
Thread* acha_thread(u32 id);
u32 novo_tls();
Thread* thread_de_servico(const char* nome);     // para as chamadas de volta do vídeo e do som
void espera_threads();

// processo
struct Programa {
    std::string caminho_real, pasta_real, dados;  // dados: a pasta que vira /dev_hdd0
    u32 entrada = 0, tls_end = 0, tls_arq = 0, tls_mem = 0, sdk = 0x00360001, prio = 1001, pilha = 0x100000, pagina = 0x100000;
};
extern Programa P;
void carrega_programa(const std::string& arquivo);  // lança Falha com o motivo
int roda_programa(const std::string& arquivo, const std::string& dados);  // devolve o código de saída
void para_tudo();
extern std::function<void(const std::string&)> ao_escrever;  // o que o programa escreve no terminal
extern std::string ultimo_erro;
std::string caminho_real(const std::string& p);
void lv2_spu(Ppu& c, u32 n);
void spu_para_tudo();

// biblioteca do sistema feita pelo motor
using FuncHle = void (*)(Ppu&);
void hle_registra(const char* lib, u32 nid, const char* nome, FuncHle f);
u32 hle_descritor(const char* lib, u32 nid);     // endereço do descritor que o programa chama
void hle_monta();
#define ARG(n) (c.gpr[3 + (n)])
#define ARG32(n) ((u32)c.gpr[3 + (n)])
static inline void ret(Ppu& c, u32 v) { c.gpr[3] = (u64)(s64)(s32)v; }
std::string le_texto(u32 a, u32 max = 4096);
u32 pega_dados(u32 tam, u32 alinha = 16);         // memória do programa para uso do motor
