// O que o motor troca com quem o abriga (a tela do Forja, ou a prova no computador).
#pragma once
#include "base.h"
struct Controle { u16 b = 0; u8 lx = 128, ly = 128, rx = 128, ry = 128; };   // b: byte baixo SELECT.., byte alto L2..
extern std::atomic<u64> controle_agora[7];                                    // Controle empacotado
extern std::atomic<int> controles_ligados;
void poe_controle(int porta, Controle c);
extern std::function<void(int porta, int fraco, int forte)> ao_vibrar;
extern std::function<void(const u32* rgba, u32 l, u32 a)> ao_mostrar;         // bytes R, G, B, A
extern std::function<void(const float* esq_dir, int quadros)> ao_som;         // 48 kHz, estéreo
extern std::function<void(const std::string&)> ao_avisar;                     // recado do programa para a pessoa
void pede_saida();                                                            // como o "Sair do jogo" do console
extern std::atomic<u32> quadros_mostrados;
void escolhe_resolucao(int altura);                                          // 480, 720 ou 1080: o que o console diz ao programa
void pausa_motor(bool p);                                                 // para o vídeo, o relógio da tela e o som; o programa para junto
extern std::atomic<bool> pausado;
