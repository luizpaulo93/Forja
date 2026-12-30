// cellGcmSys e saída de vídeo, na visão do programa.
#include "rsx.h"
#include "sistema.h"
#include "saida.h"
#include <unistd.h>

std::function<void(const u32*, u32, u32)> ao_mostrar;
std::atomic<u32> quadros_mostrados{0};
std::atomic<bool> pausado{false};
void pausa_motor(bool p) { pausado = p; }
struct Buf { u32 desl = 0, passo = 0, l = 0, a = 0; };
static Buf bufs[8];
static u32 io_ini = 0, io_tam = 0, cmd_tam = 0, ctx = 0, tab_ea = 0, tab_io = 0, conf = 0, infos = 0, seg = 0x8000;
static std::atomic<u32> flip_estado{1}, atual{0}; static std::atomic<int> pendente{-1}; static std::atomic<u64> vblanks{0}, ultimo_flip{0}, ultimo_vb{0};
static std::atomic<u32> h_vb{0}, h_flip{0}; static bool modo_livre = false; static std::thread relogio;
static std::mutex mq; static std::condition_variable cq;

static u32 liga_io(u32 ea, u32 io, u32 tam) {
    if (!tam || (ea | io | tam) & 0xFFFFF || (u64)io + tam > 0x10000000) return 0x802100FF;
    for (u32 i = 0; i < tam >> 20; i++) { R.io_ea[(io >> 20) + i] = (ea >> 20) + i; R.ea_io[(ea >> 20) + i] = (io >> 20) + i; w16(tab_ea + ((ea >> 20) + i) * 2, (io >> 20) + i); w16(tab_io + ((io >> 20) + i) * 2, (ea >> 20) + i); }
    return OK;
}
static u32 desliga_io(u32 io) {
    u32 i = io >> 20; if (i >= 256 || R.io_ea[i] == 0xFFFF) return 0x802100FF; u32 ea = R.io_ea[i];
    while (i < 256 && R.io_ea[i] == ea) { R.io_ea[i] = 0xFFFF; w16(tab_io + i * 2, 0xFFFF); R.ea_io[ea] = 0xFFFF; w16(tab_ea + ea * 2, 0xFFFF); i++; ea++; } return OK;
}
static bool para_desl(u32 ea, u32& d) {
    if (ea >= R.local && ea < R.local + R.local_tam) { d = ea - R.local; return true; }
    if ((ea >> 20) < 3072 && R.ea_io[ea >> 20] != 0xFFFF) { d = (u32)R.ea_io[ea >> 20] << 20 | (ea & 0xFFFFF); return true; } return false;
}
static void mostra(u32 id) {
    Buf b = bufs[id & 7]; if (!b.l || !b.a || b.l > 4096 || b.a > 4096) return; quadros_mostrados++; if (!ao_mostrar) return;
    static std::vector<u32> px; px.resize((size_t)b.l * b.a); u32 e = R.local + b.desl;
    trabalho_paralelo(4, [&](int t) { for (u32 y = b.a * t / 4; y < b.a * (t + 1) / 4; y++) { const u8* o = M + e + y * b.passo; u32* d = &px[(size_t)y * b.l]; for (u32 x = 0; x < b.l; x++) { u32 v; memcpy(&v, o + x * 4, 4); d[x] = v >> 8 | 0xFF000000; } } });
    ao_mostrar(px.data(), b.l, b.a);
}
static void acabou_troca(int id) { atual = id; flip_estado = 0; ultimo_flip = agora_us(); aw32(R.labels + 0x10, 0); }
void rsx_flip(u32 id) {   // na thread do vídeo
    { std::unique_lock<std::mutex> l(mq); cq.wait(l, [] { return pendente < 0 || parando; }); if (parando) throw SaiThread{0}; }
    while (pausado && !parando) usleep(10000);
    aw32(R.labels + 0x10, 0x80000000); mostra(id);
    { std::lock_guard<std::mutex> l(mq); pendente = id & 7; }
}
static void bate_relogio() {
    Thread* t = thread_de_servico("vídeo"); u64 prox = agora_us(), n = 0, ini = prox;
    auto chama = [&](u32 h, u64 v) { if (h) try { ppu_chama(t->c, h, {v}); } catch (SaiThread&) {} catch (FimProcesso&) { para_tudo(); } catch (Falha& f) { if (ultimo_erro.empty()) ultimo_erro = f.texto; para_tudo(); } };
    while (!parando) {
        prox = ini + ++n * 1001000000ull / 60000 ; u64 a = agora_us(); if (a < prox) usleep(prox - a); else if (a > prox + 200000) { ini = a; n = 0; }
        if (parando) break; if (pausado) continue; vblanks++; ultimo_vb = agora_us(); int p; { std::lock_guard<std::mutex> l(mq); p = pendente; if (p >= 0) { acabou_troca(p); pendente = -1; } } cq.notify_all();
        if (p >= 0) chama(h_flip, 1); chama(h_vb, 1);
    }
    cq.notify_all();
}
void video_para() { cq.notify_all(); rsx_desliga(); if (relogio.joinable()) relogio.join(); }

// escreve no fluxo do programa; pede mais espaço do jeito que o console pede
static void comando(Ppu& c, u32 x, std::initializer_list<u32> w) {
    u32 at = r32(x + 8), fim = r32(x + 4); if (at + w.size() * 4 > fim) { u64 g3 = c.gpr[3], g4 = c.gpr[4]; if (ppu_chama(c, r32(x + 12), {x, w.size()})) return; c.gpr[3] = g3; c.gpr[4] = g4; at = r32(x + 8); }
    for (u32 v : w) { w32(at, v); at += 4; } w32(x + 8, at);
}
static void solta_comandos(u32 x) { u32 d; if (para_desl(r32(x + 8), d)) { std::atomic_thread_fence(std::memory_order_release); aw32(R.ctrl, d); } }
static void espera(const std::function<bool()>& f) { for (int i = 0; !f(); i++) { if (parando) throw SaiThread{0}; if (i < 200) std::this_thread::yield(); else usleep(100); } }
static void recarrega(Ppu& c) {
    u32 x = ARG32(0), at = r32(x + 8), base = r32(ctx) == r32(x) || true ? io_ini : 0, s = (r32(x) - base) / seg + 1; if ((s + 1) * seg > cmd_tam) s = 0;
    u32 d; if (!para_desl(base + s * seg + (s ? 0 : 0x1000), d)) return ret(c, EINVAL_);
    w32(at, 0x20000000 | d); u32 fim = (s ? s * seg : 0) + seg, ini = d; std::atomic_thread_fence(std::memory_order_release); aw32(R.ctrl, ini);
    u32 di; para_desl(base + s * seg, di); (void)fim; espera([&] { u32 g = ar32(R.ctrl + 4); return g == ini || g < di || g >= di + seg; });
    // se o vídeo já entrou neste pedaço, só pode estar parado no começo dele
    w32(x, base + s * seg + (s ? 0 : 0x1000)); w32(x + 4, base + (s + 1) * seg - 4); w32(x + 8, r32(x)); ret(c, OK);
}

static const u16 RES[][3] = {{1, 1920, 1080}, {2, 1280, 720}, {4, 720, 480}, {5, 720, 576}, {10, 1600, 1080}, {11, 1440, 1080}, {12, 1280, 1080}, {13, 960, 1080}};
static u8 v_res = 2, v_fmt = 0, v_asp = 2; static u32 v_passo = 1280 * 4;
void escolhe_resolucao(int altura) { v_res = altura <= 480 ? 4 : altura <= 720 ? 2 : 1; v_passo = v_res == 4 ? 2880 : v_res == 2 ? 5120 : 7680; }

#define G(nid, nome, ...) hle_registra(L, nid, nome, [](Ppu& c) { __VA_ARGS__ })
#define NADA(nid, nome) hle_registra(L, nid, nome, [](Ppu& c) { ret(c, OK); })
void hle_video() {
    memset(R.io_ea, 0xFF, sizeof R.io_ea); memset(R.ea_io, 0xFF, sizeof R.ea_io);
    u32 bloco = pega_dados(0x20000, 0x10000); R.labels = bloco; R.ctrl = bloco + 0x10040; ctx = bloco + 0x10100; conf = bloco + 0x10200; infos = bloco + 0x10300; tab_ea = bloco + 0x11000; tab_io = bloco + 0x13000;
    memset(M + tab_ea, 0xFF, 0x2000); memset(M + tab_io, 0xFF, 0x1000);
    // valores que o driver deixa prontos
    REG(0xA30) = REG(0xA34) = 0x44000000; REG(0x324) = 0x01010101; REG(0xA6C) = 0x201; REG(0x3B8) = 8; REG(0x1EE0) = 0x3F800000; REG(0x1828) = REG(0x182C) = 0x1B02; REG(0x1830) = 0x405; REG(0x1834) = 0x901; REG(0x368) = 0x1D01; REG(0x1D7C) = 1; REG(0xA70) = 1; REG(0x1D8C) = 0xFFFFFF00; REG(0x320) = 0x80068006; REG(0x314) = 0x10001; REG(0x360) = REG(0x35C) = REG(0x364) = 0x1E00; REG(0x358) = REG(0x34C) = 0xFF; REG(0x350) = 0x207; REG(0x330) = 0x207; REG(0x338) = REG(0x32C) = 0xFF; REG(0x33C) = REG(0x340) = REG(0x344) = 0x1E00;
    REG(0x2184) = REG(0x2188) = 0xFEED0000; REG(0x6188) = 0xFEED0000; REG(0xC184) = 0xFEED0000; REG(0x194) = REG(0x18C) = REG(0x198) = REG(0x1B4) = REG(0x1B8) = 0xFEED0000;
    const char* L = "cellGcmSys";
    G(0x15bae46b, "cellGcmInitBody", u32 cmd = ARG32(1), tam = ARG32(2), ea = ARG32(3); if (tam < 0x100000 || tam & 0xFFFFF || ea & 0xFFFFF || cmd > tam) return ret(c, 0x802100FF);
      io_ini = ea; io_tam = tam; cmd_tam = std::max(cmd & ~0x7FFFu, 0x10000u); if (u32 r = liga_io(ea, 0, tam)) return ret(c, r);
      w32(ctx, ea + 0x1000); w32(ctx + 4, ea + seg - 4); w32(ctx + 8, ea + 0x1000); w32(ctx + 12, hle_descritor("cellGcmSys", 0xF0F0F0F0));
      w32(R.ctrl, 0x1000); w32(R.ctrl + 4, 0x1000); w32(R.ctrl + 8, ~0u); w32(conf, R.local); w32(conf + 4, ea); w32(conf + 8, R.local_tam); w32(conf + 12, tam); w32(conf + 16, 650000000); w32(conf + 20, 500000000);
      w32(ARG32(0), ctx); rsx_liga(); if (!relogio.joinable()) relogio = std::thread(bate_relogio); ret(c, OK););
    G(0xF0F0F0F0, "reabastece", recarrega(c););
    G(0xa53d12ae, "cellGcmSetDisplayBuffer", u32 i = ARG32(0) & 255; if (i > 7) return ret(c, 0x802100FF); bufs[i] = {ARG32(1), ARG32(2), ARG32(3), ARG32(4)}; for (int k = 0; k < 4; k++) w32(infos + i * 16 + k * 4, ARG32(1 + k)); ret(c, OK););
    G(0xa547adde, "cellGcmGetControlRegister", c.gpr[3] = R.ctrl;);
    G(0x21ac3697, "cellGcmAddressToOffset", u32 d; if (!para_desl(ARG32(0), d)) return ret(c, 0x802100FF); w32(ARG32(1), d); ret(c, OK););
    G(0x2a6fba9c, "cellGcmIoOffsetToAddress", u32 d = ARG32(0), e = d >> 20 < 256 ? R.io_ea[d >> 20] : 0xFFFF; if (e == 0xFFFF) return ret(c, 0x802100FF); w32(ARG32(1), e << 20 | (d & 0xFFFFF)); ret(c, OK););
    G(0xe315a0b2, "cellGcmGetConfiguration", memcpy(M + ARG32(0), M + conf, 24); ret(c, OK););
    G(0x4ae8d215, "cellGcmSetFlipMode", modo_livre = ARG32(0) == 1; ret(c, OK););
    G(0x72a577ce, "cellGcmGetFlipStatus", c.gpr[3] = flip_estado.load(););
    G(0xb2e761d4, "cellGcmResetFlipStatus", flip_estado = 1;); G(0xa47c09ff, "cellGcmSetFlipStatus", flip_estado = 0;);
    G(0x63387071, "cellGcmGetLastFlipTime", c.gpr[3] = ultimo_flip.load();); G(0x723bbc7e, "cellGcmGetVBlankCount", c.gpr[3] = vblanks.load();); G(0xe44874f3, "cellGcmSysGetLastVBlankTime", c.gpr[3] = ultimo_vb.load();); G(0x23ae55a3, "cellGcmGetLastSecondVTime", c.gpr[3] = ultimo_vb.load(););
    G(0xc8f3bd09, "cellGcmGetCurrentField", c.gpr[3] = vblanks & 1;);
    G(0x983fb9aa, "cellGcmSetWaitFlip", comando(c, ARG32(0), {0x00040064, 0x10, 0x00040068, 0}););
    static auto flip = [](Ppu& c, u32 x, u32 id) { comando(c, x, {0x0004E920, id}); };
    G(0xdc09357e, "cellGcmSetFlip", u32 x = ARG32(0), id = ARG32(1) & 255; if (id > 7) return ret(c, 0x802100FF); flip(c, x, id); solta_comandos(x); ret(c, OK););
    G(0x21397818, "_cellGcmSetFlipCommand", u32 x = ARG32(0), id = ARG32(1) & 255; if (id > 7) return ret(c, 0x802100FF); flip(c, x, id); ret(c, OK););
    G(0xd8f88e1a, "_cellGcmSetFlipCommandWithWaitLabel", u32 x = ARG32(0), id = ARG32(1) & 255, l = ARG32(2) & 255, v = ARG32(3); comando(c, x, {0x00040064, l << 4, 0x00040068, v}); flip(c, x, id); ret(c, OK););
    G(0x0b4b62d5, "cellGcmSetPrepareFlip", u32 x = ARG32(0), id = ARG32(1) & 255; if (id > 7) return ret(c, 0x802100FF); flip(c, x, id); c.gpr[3] = id;);
    G(0xacee8542, "cellGcmSetFlipImmediate", u32 id = ARG32(0) & 255; if (id > 7) return ret(c, 0x802100FF); { std::lock_guard<std::mutex> l(mq); mostra(id); acabou_troca(id); } ret(c, OK););
    G(0x371674cf, "cellGcmGetDisplayBufferByFlipIndex", c.gpr[3] = ARG32(0) & 7;); G(0x93806525, "cellGcmGetCurrentDisplayBufferId", w8(ARG32(0), atual); ret(c, OK););
    G(0xf80196c1, "cellGcmGetLabelAddress", c.gpr[3] = R.labels + (ARG32(0) & 255) * 16;);
    G(0xa91b0402, "cellGcmSetVBlankHandler", h_vb = ARG32(0);); G(0xa41ef7e8, "cellGcmSetFlipHandler", h_flip = ARG32(0););
    for (u32 n : {0xdc494430u, 0xd01b570du, 0x06edea9eu, 0x0a862772u, 0x8bde5ebfu, 0xffe0160eu, 0x4d7ce993u, 0x51c9d62bu, 0xbc982946u, 0x4524cccdu, 0xd9b7653eu, 0xd34a420du, 0x9dc04436u, 0xa75640e8u, 0xd0b1d189u, 0xbd100dbcu, 0xbd6d60d9u, 0xfce9e764u, 0xcaabd992u, 0x9ba451e4u, 0x25b40ab4u, 0xa7ede268u, 0x3b9bd5bdu, 0x107bf3a1u, 0x69c6cc82u, 0xc47d0812u, 0xf9bfdc72u, 0x1a0de550u, 0xbd2fa0a7u, 0x1f61b3ffu, 0x3a33c1fdu, 0x1bd633f8u, 0x5f909b17u, 0x8effb7fdu, 0x7fc034bcu, 0x661fe266u, 0xbb42a9ddu, 0x688b8ac9u, 0x527c6439u}) NADA(n, "ajuste de vídeo sem efeito no motor");
    G(0x172c3197, "cellGcmSetDefaultCommandBufferAndSegmentWordSize", ret(c, OK);); G(0x5e2ee0f0, "cellGcmGetDefaultCommandWordSize", c.gpr[3] = 0x400;); G(0x8cdf8c70, "cellGcmGetDefaultSegmentWordSize", c.gpr[3] = 0x100;);
    static auto mapeia = [](u32 ea, u32 tam, u32 onde) -> u32 { u32 n = tam >> 20, i = 0, q = 0; if (!n || (ea | tam) & 0xFFFFF) return 0x802100FF; for (; i < 256 && q < n; i++) q = R.io_ea[i] == 0xFFFF ? q + 1 : 0; if (q < n) return 0x802100FA; u32 io = (i - n) << 20; if (u32 r = liga_io(ea, io, tam)) return r; w32(onde, io); return OK; };
    G(0xa114ec67, "cellGcmMapMainMemory", Tranca k(K); ret(c, mapeia(ARG32(0), ARG32(1), ARG32(2))););
    G(0x63441cb4, "cellGcmMapEaIoAddress", Tranca k(K); ret(c, liga_io(ARG32(0), ARG32(1), ARG32(2)));); G(0x626e8518, "cellGcmMapEaIoAddressWithFlags", Tranca k(K); ret(c, liga_io(ARG32(0), ARG32(1), ARG32(2))););
    G(0xdb23e867, "cellGcmUnmapIoAddress", Tranca k(K); ret(c, desliga_io(ARG32(0)));); G(0xefd00f54, "cellGcmUnmapEaIoAddress", Tranca k(K); u32 m = ARG32(0) >> 20; if (m >= 3072 || R.ea_io[m] == 0xFFFF) return ret(c, 0x802100FF); ret(c, desliga_io((u32)R.ea_io[m] << 20)););
    G(0xdb769b32, "cellGcmMapLocalMemory", w32(ARG32(0), R.local); w32(ARG32(1), R.local_tam); ret(c, OK);); G(0xfb81c03e, "cellGcmGetMaxIoMapSize", c.gpr[3] = 0x10000000 - io_tam;);
    G(0x2922aed0, "cellGcmGetOffsetTable", w32(ARG32(0), tab_ea); w32(ARG32(0) + 4, tab_io); ret(c, OK););
    G(0x055bd74d, "cellGcmGetTiledPitchSize", static const u32 p[] = {0x200, 0x300, 0x400, 0x500, 0x600, 0x700, 0x800, 0xA00, 0xC00, 0xD00, 0xE00, 0x1000, 0x1400, 0x1800, 0x1A00, 0x1C00, 0x2000, 0x2800, 0x3000, 0x3400, 0x3800, 0x4000, 0x5000, 0x6000, 0x6800, 0x7000, 0x8000, 0xA000, 0xC000, 0xD000, 0xE000, 0x10000}; for (u32 v : p) if (ARG32(0) <= v) { c.gpr[3] = v; return; } c.gpr[3] = 0;);
    G(0x0e6b0dae, "cellGcmGetDisplayInfo", c.gpr[3] = infos;); G(0x21cee035, "cellGcmGetNotifyDataAddress", c.gpr[3] = R.labels + 0x1000 + ARG32(0) * 64;);
    G(0x9a0159af, "cellGcmGetReportDataAddress", c.gpr[3] = R.labels + 0x1400 + ARG32(0) * 16;); G(0x8572bce2, "cellGcmGetReportDataAddressLocation", c.gpr[3] = R.labels + 0x1400 + (ARG32(0) & 2047) * 16;);
    G(0x99d397ac, "cellGcmGetReport", c.gpr[3] = r32(R.labels + 0x1400 + (ARG32(1) & 2047) * 16 + 8);); G(0xa6b180ac, "cellGcmGetReportDataLocation", c.gpr[3] = r32(R.labels + 0x1400 + (ARG32(0) & 2047) * 16 + 8););
    G(0x5a41c10f, "cellGcmGetTimeStamp", c.gpr[3] = r64(R.labels + 0x1400 + (ARG32(0) & 2047) * 16);); G(0x2ad4951b, "cellGcmGetTimeStampLocation", c.gpr[3] = r64(R.labels + 0x1400 + (ARG32(0) & 2047) * 16););

    L = "cellSysutil";
    G(0xe558748d, "cellVideoOutGetResolution", for (auto& r : RES) if (r[0] == ARG32(0)) { w16(ARG32(1), r[1]); w16(ARG32(1) + 2, r[2]); return ret(c, OK); } ret(c, 0x8002B220););
    static auto modo = [](u32 a) { w8(a, v_res); w8(a + 1, 1); w8(a + 2, 0); w8(a + 3, v_asp); w16(a + 4, 0); w16(a + 6, 1); };
    G(0x887572d5, "cellVideoOutGetState", if (ARG32(0)) { memset(M + ARG32(2), 0, 16); return ret(c, OK); } u32 a = ARG32(2); memset(M + a, 0, 16); w8(a + 1, 1); modo(a + 8); ret(c, OK););
    G(0x0bae8772, "cellVideoOutConfigure", if (ARG32(0)) return ret(c, OK); u32 a = ARG32(1); bool ok = false; for (auto& r : RES) ok |= r[0] == r8(a); if (!ok) return ret(c, 0x8002B222); v_res = r8(a); v_fmt = r8(a + 1); v_asp = r8(a + 2) ? r8(a + 2) : 2; v_passo = r32(a + 12); ret(c, OK););
    G(0x15b0b0cd, "cellVideoOutGetConfiguration", u32 a = ARG32(1); memset(M + a, 0, 16); w8(a, v_res); w8(a + 1, v_fmt); w8(a + 2, v_asp); w32(a + 12, v_passo); ret(c, OK););
    G(0xa322db75, "cellVideoOutGetResolutionAvailability", bool ok = false; if (!ARG32(0)) for (auto& r : RES) ok |= r[0] == ARG32(1) && r[0] != 5; if (ARG32(2) && ARG32(2) != 2 && ARG32(1) <= 2) ok = false; c.gpr[3] = ok;);
    G(0x75bbb672, "cellVideoOutGetNumberOfDevice", c.gpr[3] = ARG32(0) ? 0 : 1;);
    G(0x1e930eef, "cellVideoOutGetDeviceInfo", if (ARG32(0) || ARG32(1)) return ret(c, 0x8002B224); u32 a = ARG32(2); memset(M + a, 0, 12 + 20 + 32 * 8 + 168); w8(a, 1); w8(a + 1, 1); w16(a + 2, 1000); w8(a + 4, 1); w8(a + 5, 0); w8(a + 6, 2); modo(a + 32); ret(c, OK););
    NADA(0xcfdf24bb, "cellVideoOutDebugSetMonitorType"); NADA(0x8e8bc444, "cellVideoOutRegisterCallback"); NADA(0x7871bed4, "cellVideoOutUnregisterCallback"); G(0x55e425c3, "cellVideoOutGetConvertCursorColorInfo", w8(ARG32(0), 2); ret(c, OK););
}
