// O resto que um programa livre costuma pedir: avisos do sistema, módulos, controle, teclado, som.
#include "sistema.h"
#include "saida.h"
#include <cmath>
#include <set>
#include <unistd.h>

std::atomic<u64> controle_agora[7]; std::atomic<int> controles_ligados{1};
std::function<void(int, int, int)> ao_vibrar; std::function<void(const float*, int)> ao_som; std::function<void(const std::string&)> ao_avisar;
void poe_controle(int p, Controle c) { if (p < 0 || p > 6) return; u64 v = 0; memcpy(&v, &c, sizeof c); controle_agora[p] = v; }

// ---- avisos do sistema ----
struct Volta { u32 f = 0; u64 dado = 0; };
static Volta voltas[4]; static std::mutex ma; struct Aviso_ { u64 ev, par; u32 f; u64 a, b; }; static std::deque<Aviso_> avisos;
void pede_saida() { std::lock_guard<std::mutex> l(ma); avisos.push_back({0x101, 0, 0, 0, 0}); }
static void botao_do_dialogo(u32 f, u64 b, u64 dado) { std::lock_guard<std::mutex> l(ma); avisos.push_back({0, 0, f, b, dado}); }

// ---- som ----
struct PortaSom { bool aberta = false, toca = false; u32 canais = 2, blocos = 8, dados = 0, lendo = 0, end_lendo = 0; float nivel = 1; u64 contagem = 0, quando = 0; };
static PortaSom ps[8]; static std::set<u64> filas_som; static u64 prox_chave = 0x80004d494f323221ull; static std::atomic<bool> som_ligado{false}; static std::thread som;
static void toca() {
    u64 ini = agora_us(), n = 0; float mix[512];
    while (som_ligado && !parando) {
        u64 quando = ini + ++n * 256 * 1000000ull / 48000, a = agora_us(); if (a < quando) usleep(quando - a); else if (a > quando + 100000) { ini = a; n = 0; }
        if (pausado) continue; memset(mix, 0, sizeof mix); bool algo = false;
        {
            Tranca k(K);
            for (auto& p : ps) if (p.aberta && p.toca) {
                u32 b = p.dados + p.lendo * p.canais * 1024; algo = true;
                for (int i = 0; i < 256; i++) { float e = rf32(b + i * p.canais * 4), d = rf32(b + i * p.canais * 4 + 4); if (p.canais >= 6) { float ct = rf32(b + i * p.canais * 4 + 8) * .707f, te = rf32(b + i * p.canais * 4 + 16) * .5f, td = rf32(b + i * p.canais * 4 + 20) * .5f; e += ct + te; d += ct + td; } mix[2 * i] += e * p.nivel; mix[2 * i + 1] += d * p.nivel; }
                memset(M + b, 0, p.canais * 1024); p.lendo = (p.lendo + 1) % p.blocos; p.contagem++; p.quando = agora_us(); w64(p.end_lendo, p.lendo);
            }
            extern std::shared_ptr<FilaEventos> acha_fila(u64 chave);
            if (algo) for (u64 ch : filas_som) if (auto f = acha_fila(ch)) manda_evento(*f, 0, 0, 0, 0);
        }
        if (algo && ao_som) { for (float& v : mix) v = v != v ? 0 : v < -1 ? -1 : v > 1 ? 1 : v; ao_som(mix, 256); }
    }
}
static void soma(Ppu& c, u32 can) {
    u32 i = ARG32(0), s = ARG32(1), n = can == 6 ? 256 : ARG32(2); float v = (float)c.fpr[1]; Tranca k(K); if (i > 7 || !ps[i].aberta) return ret(c, 0x80310706); auto& p = ps[i]; if (n > 256) n = 256;
    u32 b = p.dados + ((p.lendo + 1) % p.blocos) * p.canais * 1024, q = std::min(can ? can : p.canais, p.canais); for (u32 a = 0; a < n; a++) for (u32 h = 0; h < q; h++) { u32 e = b + (a * p.canais + h) * 4; wf32(e, rf32(e) + rf32(s + (a * (can ? can : p.canais) + h) * 4) * v); } ret(c, OK);
}
void util_para() { som_ligado = false; if (som.joinable()) som.join(); }

#define G(nid, nome, ...) hle_registra(L, nid, nome, [](Ppu& c) { __VA_ARGS__ })
#define NADA(nid, nome) hle_registra(L, nid, nome, [](Ppu& c) { ret(c, OK); })
static u32 max_pad = 7;
static void le_controle(u32 porta, u32 a) {   // a: comprimento e 64 meias palavras
    memset(M + a, 0, 132); if ((int)porta >= controles_ligados) return; Controle t; u64 v = controle_agora[porta]; memcpy(&t, &v, sizeof t);
    u32 b = a + 4; w32(a, 24); w16(b + 2, 0x7C); w16(b + 4, t.b & 255); w16(b + 6, t.b >> 8); w16(b + 8, t.rx); w16(b + 10, t.ry); w16(b + 12, t.lx); w16(b + 14, t.ly);
    static const u8 bit[12] = {5, 7, 4, 6, 12, 13, 14, 15, 10, 11, 8, 9}; for (int i = 0; i < 12; i++) w16(b + 16 + 2 * i, t.b >> bit[i] & 1 ? 255 : 0); w16(b + 40, 512); w16(b + 42, 399); w16(b + 44, 512); w16(b + 46, 512);
}
void hle_util() {
    for (auto& a : controle_agora) { Controle z; u64 v = 0; memcpy(&v, &z, sizeof z); a = v; }
    const char* L = "cellSysutil";
    G(0x9d98afa0, "cellSysutilRegisterCallback", u32 i = ARG32(0); if (i > 3) return ret(c, 0x8002B102); voltas[i] = {ARG32(1), ARG(2)}; ret(c, OK););
    G(0x02ff3c1b, "cellSysutilUnregisterCallback", u32 i = ARG32(0); if (i > 3) return ret(c, 0x8002B102); voltas[i] = {}; ret(c, OK););
    G(0x189a74da, "cellSysutilCheckCallback", for (;;) { Aviso_ a; { std::lock_guard<std::mutex> l(ma); if (avisos.empty()) break; a = avisos.front(); avisos.pop_front(); } if (a.f) ppu_chama(c, a.f, {(u64)(s64)(s32)a.a, a.b}); else for (auto& v : voltas) if (v.f) ppu_chama(c, v.f, {a.ev, a.par, v.dado}); } ret(c, OK););
    G(0x40e895d3, "cellSysutilGetSystemParamInt", u32 v = 0; switch (ARG32(0)) { case 0x111: v = 17; break; case 0x112: v = 1; break; case 0x114: v = 1; break; case 0x115: v = 1; break; case 0x116: v = (u32)-180; break; default: break; } w32(ARG32(1), v); ret(c, OK););
    G(0x938013a0, "cellSysutilGetSystemParamString", if (ARG32(2)) { memset(M + ARG32(1), 0, ARG32(2)); strncpy((char*)M + ARG32(1), "Forja", ARG32(2) - 1); } ret(c, OK););
    static auto dialogo = [](Ppu& c, u32 tipo) { std::string s = le_texto(ARG32(1)); if (ao_avisar) ao_avisar(s); AVISO("recado do programa: %s", s.c_str()); u32 b = tipo >> 4 & 7; if (b && ARG32(2)) botao_do_dialogo(ARG32(2), 1, ARG(3)); ret(c, OK); };
    G(0xf81eca25, "cellMsgDialogOpen", dialogo(c, ARG32(0));); G(0x7603d3db, "cellMsgDialogOpen2", dialogo(c, ARG32(0));); G(0x3e22cb4b, "cellMsgDialogOpenErrorCode", if (ARG32(1)) botao_do_dialogo(ARG32(1), 1, ARG(2)); ret(c, OK););
    for (u32 n : {0x20543730u, 0x62b0f803u, 0x94862702u, 0x7bc2c8a8u, 0x9d6af72au, 0x744c1544u, 0xc96e89e9u, 0x68bc4ff3u, 0x9dfdad46u, 0xe7fa820bu, 0xf8115d69u, 0x21fc0c71u, 0xdfdd302eu, 0xedc34e1au, 0x4692ab35u}) NADA(n, "ajuste do sistema sem efeito no motor");
    G(0xc01b4e7c, "cellAudioOutGetSoundAvailability", c.gpr[3] = ARG32(0) == 0 && ARG32(1) == 0 ? 2 : 0;); G(0x2beac488, "cellAudioOutGetSoundAvailability2", c.gpr[3] = ARG32(0) == 0 && ARG32(1) == 0 ? 2 : 0;); G(0xe5e2b09d, "cellAudioOutGetNumberOfDevice", c.gpr[3] = ARG32(0) ? 0 : 1;);
    G(0xf4e3caa0, "cellAudioOutGetState", u32 a = ARG32(2); memset(M + a, 0, 16); w8(a + 8, 0); w8(a + 9, 2); w8(a + 10, 4); ret(c, OK);); G(0xed5d96af, "cellAudioOutGetConfiguration", u32 a = ARG32(1); memset(M + a, 0, 16); w8(a, 2); ret(c, OK););

    L = "cellSysmodule"; static std::set<u32> mods;
    NADA(0x63ff6ff9, "cellSysmoduleInitialize"); NADA(0x96c07adf, "cellSysmoduleFinalize"); NADA(0xa193143c, "cellSysmoduleSetMemcontainer");
    static auto carrega = [](Ppu& c) { mods.insert(ARG32(0) & 0xFFFF); ret(c, OK); }; static auto solta = [](Ppu& c) { ret(c, mods.erase(ARG32(0) & 0xFFFF) ? (u32)OK : 0x80012003); }; static auto tem = [](Ppu& c) { ret(c, mods.count(ARG32(0) & 0xFFFF) ? (u32)OK : 0x80012003); };
    G(0x32267A31, "cellSysmoduleLoadModule", carrega(c);); G(0x1a267f98, "cellSysmoduleLoadModuleEx", carrega(c);); G(0xd9b8c0ee, "cellSysmoduleLoadModuleInternal", carrega(c););
    G(0x112A5EE9, "cellSysmoduleUnloadModule", solta(c);); G(0xfd0e1cac, "cellSysmoduleUnloadModuleEx", solta(c);); G(0xb498bf77, "cellSysmoduleUnloadModuleInternal", solta(c);); G(0x5a59e258, "cellSysmoduleIsLoaded", tem(c);); G(0x70e319b5, "cellSysmoduleIsLoadedEx", tem(c););

    L = "sys_io";
    G(0x1cf98800, "cellPadInit", max_pad = std::min(ARG32(0), 7u); ret(c, OK);); for (u32 n : {0x4d9b75d5u, 0x0d5f2c14u, 0xbe5be3bau, 0xf83f8182u, 0x578e3c98u, 0x068fcbc6u, 0x6d367953u, 0x6ae10596u, 0xf5d9d571u, 0x78f058a2u, 0x5f81900cu}) NADA(n, "ajuste do controle sem efeito no motor");
    G(0x3aaad464, "cellPadGetInfo", u32 a = ARG32(0), n = std::min<u32>(controles_ligados, max_pad); memset(M + a, 0, 12 + 127 * 5); w32(a, max_pad); w32(a + 4, n); for (u32 i = 0; i < n; i++) { w16(a + 12 + 2 * i, 0x054C); w16(a + 266 + 2 * i, 0x0268); w8(a + 520 + i, 1); } ret(c, OK););
    static auto info2 = [](Ppu& c, u32 t) { u32 a = ARG32(0), n = std::min<u32>(controles_ligados, max_pad); memset(M + a, 0, t); w32(a, max_pad); w32(a + 4, n); for (u32 i = 0; i < n; i++) { w32(a + 12 + 4 * i, 1); w32(a + 40 + 4 * i, 6); w32(a + 68 + 4 * i, 0x1F); } ret(c, OK); };
    G(0xa703a51d, "cellPadGetInfo2", info2(c, 124);); G(0x4cc9b68d, "cellPadPeriphGetInfo", info2(c, 180););
    static auto porta_ok = [](Ppu& c) { if (ARG32(0) > 6) { ret(c, 0x80121102); return false; } if ((int)ARG32(0) >= controles_ligados) { ret(c, 0x80121107); return false; } return true; };
    G(0x8b72cda1, "cellPadGetData", if (!porta_ok(c)) return; le_controle(ARG32(0), ARG32(1)); ret(c, OK);); G(0x6bc09c61, "cellPadGetDataExtra", if (!porta_ok(c)) return; w32(ARG32(1), 0); le_controle(ARG32(0), ARG32(2)); ret(c, OK););
    G(0x3f797dff, "cellPadGetRawData", if (!porta_ok(c)) return; le_controle(ARG32(0), ARG32(1)); ret(c, OK);); G(0x8a00f264, "cellPadPeriphGetData", if (!porta_ok(c)) return; u32 a = ARG32(1); w32(a, 0); w32(a + 4, 0); le_controle(ARG32(0), a + 8); ret(c, OK););
    G(0xdbf4c59c, "cellPadGetCapabilityInfo", if (!porta_ok(c)) return; memset(M + ARG32(1), 0, 128); w32(ARG32(1), 0xF8000000); ret(c, OK);); G(0x0e2dfaad, "cellPadInfoPressMode", c.gpr[3] = 1;); G(0x78200559, "cellPadInfoSensorMode", c.gpr[3] = 1;);
    G(0xf65544ee, "cellPadSetActDirect", if (!porta_ok(c)) return; if (ao_vibrar) ao_vibrar(ARG32(0), r8(ARG32(1)), r8(ARG32(1) + 1)); ret(c, OK););
    for (u32 n : {0xc9030138u, 0xe10183ceu, 0x3ef66b95u, 0x433f6ec0u, 0xbfce3285u, 0x2073b7f6u, 0xdeefdfa7u, 0xa5f85e4du, 0x3f72c56eu, 0x2d16da4fu}) NADA(n, "teclado e mouse");
    G(0x5baf30fb, "cellMouseGetInfo", memset(M + ARG32(0), 0, 12 + 127 * 5); w32(ARG32(0), 7); ret(c, OK);); G(0x2f1774d5, "cellKbGetInfo", memset(M + ARG32(0), 0, 12 + 127); w32(ARG32(0), 7); ret(c, OK););
    G(0x3138e632, "cellMouseGetData", ret(c, 0x80121207);); G(0x6bd131f0, "cellMouseGetDataList", ret(c, 0x80121207);); G(0xff0a21b7, "cellKbRead", ret(c, 0x80121007););

    L = "cellAudio";
    G(0x0b168f92, "cellAudioInit", if (som_ligado.exchange(true)) return ret(c, 0x80310701); som = std::thread(toca); ret(c, OK););
    G(0xca5ac370, "cellAudioQuit", util_para(); Tranca k(K); for (auto& p : ps) p = {}; filas_som.clear(); ret(c, OK););
    G(0xcd7bc431, "cellAudioPortOpen", Tranca k(K); u32 a = ARG32(0); u32 can = r64(a), bl = r64(a + 8); if ((can != 2 && can != 8) || (bl != 8 && bl != 16 && bl != 32)) return ret(c, 0x80310706); for (u32 i = 0; i < 8; i++) if (!ps[i].aberta) { auto& p = ps[i]; u32 d = p.dados, e = p.end_lendo; p = {}; p.aberta = true; p.canais = can; p.blocos = bl; p.dados = d ? d : pega_dados(8 * 32 * 1024, 0x1000); p.end_lendo = e ? e : pega_dados(16); memset(M + p.dados, 0, 8 * 32 * 1024); w64(p.end_lendo, 0); if (r64(a + 16) & 0x1000) p.nivel = rf32(a + 24); w32(ARG32(1), i); return ret(c, OK); } ret(c, 0x80310707););
    static auto porta = [](Ppu& c) -> PortaSom* { if (ARG32(0) > 7) { ret(c, 0x80310706); return nullptr; } auto p = &ps[ARG32(0)]; if (!p->aberta) { ret(c, 0x80310708); return nullptr; } return p; };
    G(0x89be28f2, "cellAudioPortStart", Tranca k(K); if (auto p = porta(c)) { p->toca = true; ret(c, OK); }); G(0x5b1e2c73, "cellAudioPortStop", Tranca k(K); if (auto p = porta(c)) { p->toca = false; ret(c, OK); });
    G(0x4129fe2d, "cellAudioPortClose", Tranca k(K); if (auto p = porta(c)) { p->aberta = p->toca = false; ret(c, OK); });
    G(0x74a66af0, "cellAudioGetPortConfig", Tranca k(K); if (ARG32(0) > 7) return ret(c, 0x80310706); auto& p = ps[ARG32(0)]; u32 a = ARG32(1); memset(M + a, 0, 32); w32(a + 4, !p.aberta ? 0x10 : p.toca ? 1 : 2); if (p.aberta) { w32(a, p.end_lendo); w64(a + 8, p.canais); w64(a + 16, p.blocos); w32(a + 24, p.canais * p.blocos * 1024); w32(a + 28, p.dados); } ret(c, OK););
    G(0x56dfe179, "cellAudioSetPortLevel", Tranca k(K); if (auto p = porta(c)) { p->nivel = (float)c.fpr[1]; ret(c, OK); });
    static auto cria = [](Ppu& c) { extern u32 cria_fila(u64 chave, u32 cabe); Tranca k(K); u64 ch = prox_chave++; w32(ARG32(0), cria_fila(ch, 32)); w64(ARG32(1), ch); ret(c, OK); };
    G(0x04af134e, "cellAudioCreateNotifyEventQueue", cria(c);); G(0xa4c9ba65, "cellAudioCreateNotifyEventQueueEx", cria(c););
    for (u32 n : {0x377e0cd9u, 0xb56ef5a1u}) hle_registra(L, n, "cellAudioSetNotifyEventQueue", [](Ppu& c) { Tranca k(K); filas_som.insert(ARG(0)); ret(c, OK); }); for (u32 n : {0xff3626fdu, 0x2b9bd9adu}) hle_registra(L, n, "cellAudioRemoveNotifyEventQueue", [](Ppu& c) { Tranca k(K); filas_som.erase(ARG(0)); ret(c, OK); });
    G(0xe4046afe, "cellAudioGetPortBlockTag", Tranca k(K); if (auto p = porta(c)) { u64 b = ARG(1); if (b >= p->blocos) return ret(c, 0x80310706); w64(ARG32(2), p->contagem + (b + p->blocos - p->lendo) % p->blocos); ret(c, OK); });
    G(0x4109d08c, "cellAudioGetPortTimestamp", Tranca k(K); if (auto p = porta(c)) { w64(ARG32(2), p->quando + (s64)(ARG(1) - p->contagem) * 5333); ret(c, OK); });
    G(0xdab029aa, "cellAudioAddData", soma(c, 0);); G(0x9e4b1db8, "cellAudioAdd2chData", soma(c, 2);); G(0x832df17e, "cellAudioAdd6chData", soma(c, 6);); NADA(0x17d1213b, "cellAudioSendAck"); NADA(0x31211f6b, "cellAudioMiscSetAccessoryVolume"); NADA(0x5676f81c, "cellAudioSetPersonalDevice"); NADA(0x28bc1409, "cellAudioUnsetPersonalDevice");
}
