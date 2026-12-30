// SPDX-License-Identifier: GPL-3.0-or-later
#include "nucleo.h"
#include "gancho.h"
#include <algorithm>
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
#ifdef __ANDROID__
    gancho::poe(lib.substr(lib.rfind('/') + 1).c_str());
#endif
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
    f.mem = reinterpret_cast<void* (*)(unsigned)>(dlsym(dl, "retro_get_memory_data")); f.memTam = reinterpret_cast<size_t (*)(unsigned)>(dlsym(dl, "retro_get_memory_size"));
    pediuPlaca = false;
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
    larguraMax = std::max(av.geometry.max_width, av.geometry.base_width); alturaMax = std::max(av.geometry.max_height, av.geometry.base_height);
    if (!f.salva && f.mem && f.memTam) {
        size_t b = jogo.find_last_of('/'), p = jogo.find_last_of('.');
        arqSave = saves + "/" + jogo.substr(b + 1, p != std::string::npos && p > b + 1 ? p - b - 1 : std::string::npos) + ".srm";
        size_t n = f.memTam(RETRO_MEMORY_SAVE_RAM);
        if (auto* m = static_cast<uint8_t*>(f.mem(RETRO_MEMORY_SAVE_RAM)); m && n) {
            std::ifstream a(arqSave, std::ios::binary);
            if (a) a.read(reinterpret_cast<char*>(m), (std::streamsize) n);
            save.assign(m, m + n);
        }
    }
    return "";
}

// Por inteiro ou nada: escreve ao lado e troca
void Nucleo::salva() {
    if (!jogoAberto) return;
    if (f.salva) { f.salva(); return; }
    auto* m = f.mem ? static_cast<uint8_t*>(f.mem(RETRO_MEMORY_SAVE_RAM)) : nullptr;
    if (!m || save.empty() || !memcmp(m, save.data(), save.size())) return;
    std::string t = arqSave + ".parte";
    FILE* a = fopen(t.c_str(), "wb");
    bool ok = a && fwrite(m, 1, save.size(), a) == save.size();
    if (a) ok = fclose(a) == 0 && ok;
    if (ok && rename(t.c_str(), arqSave.c_str()) == 0) save.assign(m, m + save.size());
    else { remove(t.c_str()); registro(RETRO_LOG_ERROR, "não consegui gravar o save"); }
}

void Nucleo::fecha() {
    if (jogoAberto) { entra(); salva(); }
    if (pediuPlaca && jogoAberto) f.tam();   // medir o estado para a linha própria do núcleo entre dois quadros: nenhum save fica pela metade
    if (pediuPlaca && iniciado) { jogoAberto = iniciado = false; dl = nullptr; return; }   // o processo acaba logo depois: desmontar o vídeo dele só daria chance a uma queda
    if (jogoAberto) { f.unload(); jogoAberto = false; }   // é aqui que o save do cartucho vai para o arquivo
    if (iniciado) { entra(); f.deinit(); iniciado = false; }
    if (dl) { dlclose(dl); dl = nullptr; }
    f = {};
}

void Nucleo::roda() { if (jogoAberto && !desistiu) { entra(); f.run(); } }   // quem desistiu já desligou o console: mais um quadro derrubaria tudo

std::vector<uint8_t> Nucleo::estado() {
    std::vector<uint8_t> v;
    if (!jogoAberto) return v;
    entra();
    v.resize(f.tam());
    if (v.empty() || !f.ser(v.data(), v.size())) v.clear();
    return v;
}
// Alguns núcleos só aceitam um estado depois de o jogo dar os primeiros quadros
bool Nucleo::volta(const std::vector<uint8_t>& e) {
    if (!jogoAberto || e.empty()) return false;
    entra();
    if (f.unser(e.data(), e.size())) return true;
    if (!pediuPlaca) return false;
    auto som = paraSom; paraSom = nullptr;
    bool ok = false;
    for (int i = 0; i < 90 && !ok; i++) { f.run(); ok = f.unser(e.data(), e.size()); }
    paraSom = som;
    return ok;
}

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
        case RETRO_ENVIRONMENT_SET_GEOMETRY: {
            auto* g = static_cast<retro_game_geometry*>(d);
            if (g->aspect_ratio > 0) e.prop = g->aspect_ratio;
            e.larguraMax = std::max(e.larguraMax, g->base_width); e.alturaMax = std::max(e.alturaMax, g->base_height);
            return true;
        }
        case RETRO_ENVIRONMENT_GET_PREFERRED_HW_RENDER: if (!e.aceita) return false; *static_cast<unsigned*>(d) = RETRO_HW_CONTEXT_OPENGLES3; return true;
        case RETRO_ENVIRONMENT_SET_HW_RENDER: {
            auto* c = static_cast<retro_hw_render_callback*>(d);
            if (!e.aceita || !e.aceita(c)) return false;
            e.hw = *c; e.pediuPlaca = true;
            return true;
        }
        case RETRO_ENVIRONMENT_GET_RUMBLE_INTERFACE: static_cast<retro_rumble_interface*>(d)->set_rumble_state = tremor; return true;
        case RETRO_ENVIRONMENT_GET_INPUT_BITMASKS: return true;
        case RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO: {
            auto* a = static_cast<retro_system_av_info*>(d);
            if (a->geometry.aspect_ratio > 0) e.prop = a->geometry.aspect_ratio;
            if (a->timing.fps > 1) e.fps = a->timing.fps;
            if (a->timing.sample_rate > 1) e.som = a->timing.sample_rate;
            e.larguraMax = std::max(e.larguraMax, a->geometry.max_width); e.alturaMax = std::max(e.alturaMax, a->geometry.max_height);
            return true;
        }
        case RETRO_ENVIRONMENT_SHUTDOWN: e.desistiu = true; return true;
        case RETRO_ENVIRONMENT_GET_USERNAME: *static_cast<const char**>(d) = "Forja"; return true;
        case RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS: case RETRO_ENVIRONMENT_SET_CONTROLLER_INFO: case RETRO_ENVIRONMENT_SET_SUBSYSTEM_INFO: return true;
        default: return false;
    }
}

void Nucleo::video(const void* d, unsigned w, unsigned h, size_t passo) {
    if (!d || !w || !h) return;   // quadro repetido
    Quadro& q = eu->quadro;
    if (d == RETRO_HW_FRAME_BUFFER_VALID) { q.larg = w; q.alt = h; q.placa = true; q.n++; return; }
    q.placa = false;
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

bool Nucleo::tremor(unsigned p, retro_rumble_effect e, uint16_t forca) {
    if (!eu || p >= 5) return false;
    uint16_t* t = eu->tremores[p]; int antes = std::max(t[0], t[1]);
    t[e == RETRO_RUMBLE_STRONG ? 0 : 1] = forca;
    int agora = std::max(t[0], t[1]);
    if (agora != antes && eu->vibra) eu->vibra((int) p, agora);
    return true;
}

size_t Nucleo::audio(const int16_t* d, size_t n) { if (eu->paraSom) eu->paraSom(d, n); return n; }
void Nucleo::audio1(int16_t l, int16_t r) { int16_t d[2] = {l, r}; audio(d, 1); }

int16_t Nucleo::entrada(unsigned p, unsigned disp, unsigned indice, unsigned id) {
    if (disp == RETRO_DEVICE_MOUSE) {
        if (id == RETRO_DEVICE_ID_MOUSE_X) return (int16_t) eu->mouseX.exchange(0);
        if (id == RETRO_DEVICE_ID_MOUSE_Y) return (int16_t) eu->mouseY.exchange(0);
        return id == RETRO_DEVICE_ID_MOUSE_LEFT ? eu->mouseB & 1 : id == RETRO_DEVICE_ID_MOUSE_RIGHT ? eu->mouseB >> 1 & 1 : 0;
    }
    if ((disp & RETRO_DEVICE_MASK) == RETRO_DEVICE_ANALOG && p < 5) return indice < 2 && id < 2 ? eu->eixos[p][indice * 2 + id].load() : 0;
    if ((disp & RETRO_DEVICE_MASK) != RETRO_DEVICE_JOYPAD || p >= 5) return 0;
    if (id == RETRO_DEVICE_ID_JOYPAD_MASK) return (int16_t) (eu->botoes[p] & 0xffff);
    if (id > 31) return 0;
    return eu->botoes[p] >> id & 1;
}
