// SPDX-License-Identifier: GPL-3.0-or-later
#include "nucleo.h"
#include <cstdarg>
#include <cstdio>
#include <cstring>
#include <dlfcn.h>
#include <fstream>

static Nucleo* eu = nullptr;   // a interface libretro não leva um ponteiro nosso: um núcleo por processo

std::string Nucleo::abre(const std::string& lib, const std::string& jogo, const std::string& sistema, const std::string& saves) {
    fecha();
    eu = this;
    dirSistema = sistema; dirSaves = saves;
    dl = dlopen(lib.c_str(), RTLD_NOW | RTLD_LOCAL);
    if (!dl) return std::string("o núcleo não carregou: ") + dlerror();
    bool falta = false;
    auto pega = [&](auto& p, const char* n) { p = reinterpret_cast<std::remove_reference_t<decltype(p)>>(dlsym(dl, n)); if (!p) falta = true; };
    pega(f.init, "retro_init"); pega(f.deinit, "retro_deinit"); pega(f.run, "retro_run"); pega(f.reset, "retro_reset"); pega(f.unload, "retro_unload_game");
    pega(f.load, "retro_load_game"); pega(f.av, "retro_get_system_av_info"); pega(f.info, "retro_get_system_info");
    pega(f.tam, "retro_serialize_size"); pega(f.ser, "retro_serialize"); pega(f.unser, "retro_unserialize");
    pega(f.trapacaZera, "retro_cheat_reset"); pega(f.trapaca, "retro_cheat_set"); pega(f.porta, "retro_set_controller_port_device");
    pega(f.amb, "retro_set_environment"); pega(f.vid, "retro_set_video_refresh"); pega(f.aud, "retro_set_audio_sample"); pega(f.audB, "retro_set_audio_sample_batch");
    pega(f.poll, "retro_set_input_poll"); pega(f.ent, "retro_set_input_state");
    if (falta) { dlclose(dl); dl = nullptr; return "o núcleo está incompleto"; }
    f.salva = reinterpret_cast<void (*)()>(dlsym(dl, "retro_forja_salva"));   // nativo/*/02-salva.patch
    f.amb(ambiente); f.vid(video); f.aud(audio1); f.audB(audio); f.poll(consulta); f.ent(entrada);
    f.init();
    iniciado = true;
    retro_system_info si = {};
    f.info(&si);
    retro_game_info g = {};
    g.path = jogo.c_str();
    std::vector<char> dados;
    if (!si.need_fullpath) {
        std::ifstream a(jogo, std::ios::binary);
        dados.assign(std::istreambuf_iterator<char>(a), {});
        g.data = dados.data(); g.size = dados.size();
    }
    if (!f.load(&g)) { fecha(); return "o núcleo recusou este arquivo"; }
    jogoAberto = true;
    retro_system_av_info av = {};
    f.av(&av);
    if (av.timing.fps > 1) fps = av.timing.fps;
    if (av.timing.sample_rate > 1) som = av.timing.sample_rate;
    if (av.geometry.aspect_ratio > 0) prop = av.geometry.aspect_ratio;
    return "";
}

void Nucleo::fecha() {
    if (jogoAberto) { f.unload(); jogoAberto = false; }   // é aqui que o save do cartucho vai para o arquivo
    if (iniciado) { f.deinit(); iniciado = false; }
    if (dl) { dlclose(dl); dl = nullptr; }
    f = {};
}

void Nucleo::roda() { if (jogoAberto) f.run(); }

std::vector<uint8_t> Nucleo::estado() {
    std::vector<uint8_t> v;
    if (!jogoAberto) return v;
    v.resize(f.tam());
    if (v.empty() || !f.ser(v.data(), v.size())) v.clear();
    return v;
}
bool Nucleo::volta(const std::vector<uint8_t>& e) { return jogoAberto && !e.empty() && f.unser(e.data(), e.size()); }

void Nucleo::trapacas(const std::vector<std::string>& l) {
    if (!jogoAberto) return;
    f.trapacaZera();
    for (size_t i = 0; i < l.size(); i++) f.trapaca((unsigned) i, true, l[i].c_str());
}

void Nucleo::registro(enum retro_log_level n, const char* fmt, ...) {
    char b[1024];
    va_list a; va_start(a, fmt); vsnprintf(b, sizeof b, fmt, a); va_end(a);
    if (eu && eu->diario) eu->diario(n, b);
}

bool Nucleo::ambiente(unsigned cmd, void* d) {
    Nucleo& e = *eu;
    switch (cmd) {
        case RETRO_ENVIRONMENT_GET_LOG_INTERFACE: static_cast<retro_log_callback*>(d)->log = registro; return true;
        case RETRO_ENVIRONMENT_GET_CAN_DUPE: *static_cast<bool*>(d) = true; return true;
        case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY: *static_cast<const char**>(d) = e.dirSistema.c_str(); return true;
        case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY: *static_cast<const char**>(d) = e.dirSaves.c_str(); return true;
        case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT: e.formato = *static_cast<int*>(d); return e.formato <= RETRO_PIXEL_FORMAT_RGB565;
        case RETRO_ENVIRONMENT_GET_FASTFORWARDING: *static_cast<bool*>(d) = e.acelerando; return true;
        case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE: { std::lock_guard<std::mutex> t(e.trava); *static_cast<bool*>(d) = e.mudou; e.mudou = false; return true; }
        case RETRO_ENVIRONMENT_GET_VARIABLE: {
            auto* v = static_cast<retro_variable*>(d);
            std::lock_guard<std::mutex> t(e.trava);
            auto i = e.opcoes.find(v->key);
            if (i == e.opcoes.end()) { i = e.padroes.find(v->key); if (i == e.padroes.end()) { v->value = nullptr; return false; } }
            v->value = i->second.c_str();   // o mapa não muda de lugar; o valor só é trocado com a trava, e o núcleo o lê na hora
            return true;
        }
        case RETRO_ENVIRONMENT_SET_VARIABLES: {
            std::lock_guard<std::mutex> t(e.trava);
            for (auto* v = static_cast<const retro_variable*>(d); v && v->key; v++) {   // "Nome; padrão|outro|outro"
                std::string s = v->value ? v->value : "";
                size_t i = s.find("; ");
                if (i == std::string::npos) continue;
                e.padroes[v->key] = s.substr(i + 2, s.find('|', i) - i - 2);
            }
            return true;
        }
        case RETRO_ENVIRONMENT_SET_GEOMETRY: { float p = static_cast<retro_game_geometry*>(d)->aspect_ratio; if (p > 0) e.prop = p; return true; }
        case RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO: {
            auto* a = static_cast<retro_system_av_info*>(d);
            if (a->geometry.aspect_ratio > 0) e.prop = a->geometry.aspect_ratio;
            if (a->timing.fps > 1) e.fps = a->timing.fps;
            if (a->timing.sample_rate > 1) e.som = a->timing.sample_rate;
            return true;
        }
        case RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS: case RETRO_ENVIRONMENT_SET_CONTROLLER_INFO: case RETRO_ENVIRONMENT_SET_SUBSYSTEM_INFO: return true;
        default: return false;
    }
}

void Nucleo::video(const void* d, unsigned w, unsigned h, size_t passo) {
    if (!d || !w || !h) return;   // quadro repetido
    Quadro& q = eu->quadro;
    q.px.resize((size_t) w * h);
    q.larg = w; q.alt = h; q.n++;
    uint32_t* o = q.px.data();
    for (unsigned y = 0; y < h; y++) {
        const uint8_t* l = static_cast<const uint8_t*>(d) + y * passo;
        if (eu->formato == RETRO_PIXEL_FORMAT_XRGB8888) {
            auto* p = reinterpret_cast<const uint32_t*>(l);
            for (unsigned x = 0; x < w; x++) { uint32_t v = p[x]; *o++ = 0xff000000u | (v & 0xff00) | (v & 0xff) << 16 | (v >> 16 & 0xff); }
        } else if (eu->formato == RETRO_PIXEL_FORMAT_RGB565) {
            auto* p = reinterpret_cast<const uint16_t*>(l);
            for (unsigned x = 0; x < w; x++) { uint32_t v = p[x], r = v >> 11, g = v >> 5 & 63, b = v & 31; *o++ = 0xff000000u | (b << 3 | b >> 2) << 16 | (g << 2 | g >> 4) << 8 | (r << 3 | r >> 2); }
        } else {
            auto* p = reinterpret_cast<const uint16_t*>(l);
            for (unsigned x = 0; x < w; x++) { uint32_t v = p[x], r = v >> 10 & 31, g = v >> 5 & 31, b = v & 31; *o++ = 0xff000000u | (b << 3 | b >> 2) << 16 | (g << 3 | g >> 2) << 8 | (r << 3 | r >> 2); }
        }
    }
}

size_t Nucleo::audio(const int16_t* d, size_t n) { if (eu->paraSom) eu->paraSom(d, n); return n; }
void Nucleo::audio1(int16_t l, int16_t r) { int16_t d[2] = {l, r}; audio(d, 1); }

int16_t Nucleo::entrada(unsigned p, unsigned disp, unsigned, unsigned id) {
    if (disp == RETRO_DEVICE_MOUSE) {
        if (id == RETRO_DEVICE_ID_MOUSE_X) return (int16_t) eu->mouseX.exchange(0);
        if (id == RETRO_DEVICE_ID_MOUSE_Y) return (int16_t) eu->mouseY.exchange(0);
        return id == RETRO_DEVICE_ID_MOUSE_LEFT ? eu->mouseB & 1 : id == RETRO_DEVICE_ID_MOUSE_RIGHT ? eu->mouseB >> 1 & 1 : 0;
    }
    if ((disp & RETRO_DEVICE_MASK) != RETRO_DEVICE_JOYPAD || p >= 5 || id > 31) return 0;
    return eu->botoes[p] >> id & 1;
}
