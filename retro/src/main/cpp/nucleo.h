// SPDX-License-Identifier: GPL-3.0-or-later
// O lado que não depende do Android: carrega um núcleo libretro, responde ao que ele pergunta e guarda o último quadro e o som.
#pragma once
#include <atomic>
#include <cstdint>
#include <functional>
#include <map>
#include <mutex>
#include <string>
#include <vector>
#include "libretro.h"
#ifndef RETRO_ENVIRONMENT_GET_PREFERRED_HW_RENDER
#define RETRO_ENVIRONMENT_GET_PREFERRED_HW_RENDER 56
#endif

struct Quadro { std::vector<uint32_t> px; unsigned larg = 0, alt = 0; uint64_t n = 0; bool placa = false; };   // 0xAABBGGRR, pronto para GL_RGBA; placa: o quadro está na textura do núcleo

class Nucleo {
public:
    ~Nucleo() { fecha(); }
    // "" quando abriu, ou o motivo
    std::string abre(const std::string& lib, const std::string& jogo, const std::string& sistema, const std::string& saves);
    // Um núcleo que desenha na placa de vídeo pede isto ao abrir; aceita diz se dá, e prepara() roda depois com o contexto já feito
    retro_hw_render_callback hw = {}; bool pediuPlaca = false; unsigned larguraMax = 0, alturaMax = 0;
    std::function<bool(retro_hw_render_callback*)> aceita;
    std::function<void()> contexto;                 // antes de cada entrada no núcleo
    void prepara() { if (pediuPlaca && hw.context_reset) { entra(); hw.context_reset(); } }
    void fecha();
    bool aberto() const { return jogoAberto; }
    void roda();                                    // um quadro
    void reinicia() { if (jogoAberto) { entra(); f.reset(); } }
    std::vector<uint8_t> estado();
    bool volta(const std::vector<uint8_t>& e);
    void opcao(const std::string& k, const std::string& v) { std::lock_guard<std::mutex> t(trava); if (opcoes[k] != v) { opcoes[k] = v; mudou = true; } }
    void trapacas(const std::vector<std::string>& l);
    void salva();                                   // o save do cartucho, se mudou
    void porta(unsigned p, unsigned tipo) { if (f.porta) f.porta(p, tipo); }
    double quadrosPorSegundo() const { return fps; }
    double taxaDoSom() const { return som; }
    float proporcao() const { return prop; }

    std::atomic<uint32_t> botoes[5] = {};           // um bit por RETRO_DEVICE_ID_JOYPAD_*
    std::atomic<int16_t> eixos[5][4] = {};          // esquerdo x, y, direito x, y
    std::function<void(int, int)> vibra;            // controle, força (0 a 65535)
    std::atomic<int> mouseX{0}, mouseY{0}, mouseB{0};
    std::atomic<bool> acelerando{false};
    std::function<void(const int16_t*, size_t)> paraSom;
    std::function<void(int, const char*)> diario;
    std::atomic<bool> desistiu{false};              // o núcleo abriu o arquivo, mas o jogo não ligou
    Quadro quadro;

    static bool ambiente(unsigned cmd, void* d);
    static void video(const void* d, unsigned w, unsigned h, size_t passo);
    static size_t audio(const int16_t* d, size_t n);
    static void audio1(int16_t l, int16_t r);
    static void consulta() {}
    static int16_t entrada(unsigned porta, unsigned disp, unsigned indice, unsigned id);
    static bool tremor(unsigned porta, retro_rumble_effect e, uint16_t forca);
    static void registro(enum retro_log_level n, const char* fmt, ...);
private:
    struct {
        void (*init)(); void (*deinit)(); void (*run)(); void (*reset)(); void (*unload)();
        bool (*load)(const retro_game_info*);
        void (*av)(retro_system_av_info*); void (*info)(retro_system_info*);
        size_t (*tam)(); bool (*ser)(void*, size_t); bool (*unser)(const void*, size_t);
        void (*trapacaZera)(); void (*trapaca)(unsigned, bool, const char*);
        void (*porta)(unsigned, unsigned); void (*salva)(); void* (*mem)(unsigned); size_t (*memTam)(unsigned);
        void (*amb)(retro_environment_t); void (*vid)(retro_video_refresh_t); void (*aud)(retro_audio_sample_t); void (*audB)(retro_audio_sample_batch_t);
        void (*poll)(retro_input_poll_t); void (*ent)(retro_input_state_t);
    } f = {};
    void entra() { if (contexto) contexto(); }
    void* dl = nullptr;
    std::string arqSave; std::vector<uint8_t> save;     // o núcleo sem retro_forja_salva: a memória do cartucho é lida e escrita aqui
    uint16_t tremores[5][2] = {};
    bool jogoAberto = false, iniciado = false;
    std::string dirSistema, dirSaves, valor;
    std::map<std::string, std::string> opcoes, padroes;
    bool mudou = false;
    std::mutex trava;
    int formato = RETRO_PIXEL_FORMAT_0RGB1555;
    double fps = 60, som = 48000;
    float prop = 4.f / 3;
};
