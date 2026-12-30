// Canais, DMA, grupos e chamadas de sistema das SPUs.
#include "spu.h"
#include <algorithm>
#include <cfenv>
#include <thread>
#include <unistd.h>

enum { C_SPU = 0x02, C_GRUPO = 0x04 };
static std::mutex mg; static std::vector<std::weak_ptr<GrupoSpu>> todos;
static std::condition_variable cv_grupos; static int spus_vivas = 0;

static void espera(SpuThread& s, std::unique_lock<std::mutex>& l, const std::function<bool()>& ok) {
    while (!ok()) { if (parando || s.g->sair) { l.unlock(); throw SaiSpu{false, 0}; } s.cv.wait_for(l, std::chrono::milliseconds(20)); }
}
static u32 decrementador(SpuThread& s) { return s.dec_valor - (u32)(base_de_tempo() - s.dec_tb); }
// Ao conferir eventos, a reserva perdida é descoberta comparando a linha.
static u32 eventos(SpuThread& s) {
    if (s.res && memcmp(s.res_dados, M + s.res_ea, 128)) { s.res = false; s.ev_estado |= 0x400; }
    if (s.tem_sinal[0]) s.ev_estado |= 0x200;
    if (s.tem_sinal[1]) s.ev_estado |= 0x100;
    if (!s.entra.empty()) s.ev_estado |= 0x10;
    if ((s.ev_mascara & 0x20) && (s32)decrementador(s) < 0) s.ev_estado |= 0x20;
    return s.ev_estado & s.ev_mascara;
}
u32 spu_conta_canal(SpuThread& s, u32 ch) {
    std::lock_guard<std::mutex> l(s.m);
    switch (ch) {
        case 0: return eventos(s) != 0; case 3: return s.tem_sinal[0]; case 4: return s.tem_sinal[1];
        case 21: return 16; case 23: return 1; case 24: return s.tem_estado_et; case 25: return 0; case 27: return s.tem_atomico;
        case 28: return !s.tem_sai; case 29: return (u32)s.entra.size(); case 30: return !s.tem_int; default: return 1;
    }
}
u32 spu_le_canal(SpuThread& s, u32 ch) {
    std::unique_lock<std::mutex> l(s.m);
    switch (ch) {
        case 0: while (!eventos(s)) { if (parando || s.g->sair) { l.unlock(); throw SaiSpu{false, 0}; } s.cv.wait_for(l, std::chrono::microseconds(s.res ? 50 : 500)); } return s.ev_estado & s.ev_mascara;
        case 3: case 4: { int i = ch - 3; espera(s, l, [&] { return s.tem_sinal[i]; }); u32 v = s.sinal[i]; s.sinal[i] = 0; s.tem_sinal[i] = false; return v; }
        case 8: return decrementador(s); case 11: return s.ev_mascara; case 13: return s.interrompe; case 15: return s.srr0;
        case 12: return s.masc_etiqueta;
        case 24: s.tem_estado_et = false; return s.estado_et;
        case 25: return 0;
        case 27: s.tem_atomico = false; return s.atomico;
        case 29: { espera(s, l, [&] { return !s.entra.empty(); }); u32 v = s.entra.front(); s.entra.pop_front(); s.cv.notify_all(); return v; }
    }
    throw Falha{"a SPU leu o canal " + std::to_string(ch) + ", que o motor não conhece"};
}
static void sinaliza(SpuThread& s, int i, u32 v) { std::lock_guard<std::mutex> l(s.m); s.sinal[i] = s.sinal_ou[i] ? s.sinal[i] | v : v; s.tem_sinal[i] = true; s.cv.notify_all(); }
// Endereço da memória principal visto pela SPU: a faixa 0xF0000000 é a memória local do próprio grupo.
static u8* ponteiro(SpuThread& s, u32 ea, u32 tam, SpuThread** outra, u32* desl) {
    *outra = nullptr;
    if (ea < 0xF0000000u) return M + ea;
    u32 n = ea >> 20 & 0xFF, d = ea & 0xFFFFF;
    if (n >= s.g->t.size() || !s.g->t[n]) throw Falha{"DMA para uma SPU que não existe no grupo"};
    *outra = s.g->t[n].get(); *desl = d; return d + tam <= 0x40000 ? (*outra)->ls + d : nullptr;
}
static void copia(SpuThread& s, bool escreve, u32 lsa, u32 ea, u32 tam) {
    if (!tam) return;
    SpuThread* o; u32 d; u8* p = ponteiro(s, ea, tam, &o, &d); lsa &= 0x3FFFF;
    if (!p) {
        u32 v; memcpy(&v, s.ls + (lsa & ~3u), 4);
        if (escreve && d == 0x5400C) sinaliza(*o, 0, sw(v)); else if (escreve && d == 0x5C00C) sinaliza(*o, 1, sw(v)); else throw Falha{"DMA para um registrador de SPU desconhecido"};
        return;
    }
    if (tam <= 8 && !(ea & (tam - 1))) {   // cópias pequenas chegam inteiras, nunca pela metade
        u8* de = escreve ? s.ls + lsa : p; u8* para = escreve ? p : s.ls + lsa;
        switch (tam) {
            case 4: __atomic_store_n((u32*)para, __atomic_load_n((u32*)de, __ATOMIC_ACQUIRE), __ATOMIC_RELEASE); return;
            case 8: __atomic_store_n((u64*)para, __atomic_load_n((u64*)de, __ATOMIC_ACQUIRE), __ATOMIC_RELEASE); return;
        }
    }
    std::atomic_thread_fence(std::memory_order_acquire);
    if (lsa + tam > 0x40000) tam = 0x40000 - lsa;
    if (escreve) memcpy(p, s.ls + lsa, tam); else memcpy(s.ls + lsa, p, tam);
    std::atomic_thread_fence(std::memory_order_release);
}
static void dma(SpuThread& s, u32 cmd) {
    u32 ea = s.eal;
    switch (cmd & 0xFF) {
        case 0xD0: { std::lock_guard<std::mutex> g(tranca_linha(ea)); ea &= ~127u; memcpy(s.res_dados, M + ea, 128); memcpy(s.ls + (s.lsa & 0x3FF80), s.res_dados, 128); s.res = true; s.res_ea = ea; s.atomico = 4; s.tem_atomico = true; return; }
        case 0xB4: { std::lock_guard<std::mutex> g(tranca_linha(ea)); ea &= ~127u; bool ok = s.res && s.res_ea == ea && !memcmp(s.res_dados, M + ea, 128); if (ok) { memcpy(M + ea, s.ls + (s.lsa & 0x3FF80), 128); s.res = false; } else if (s.res) { s.res = false; s.ev_estado |= 0x400; } s.atomico = ok ? 0 : 1; s.tem_atomico = true; return; }
        case 0xB0: case 0xB8: { std::lock_guard<std::mutex> g(tranca_linha(ea)); ea &= ~127u; memcpy(M + ea, s.ls + (s.lsa & 0x3FF80), 128); if (cmd == 0xB0) { s.atomico = 2; s.tem_atomico = true; } return; }
        case 0xC0: case 0xC8: case 0xCC: std::atomic_thread_fence(std::memory_order_seq_cst); return;
        case 0xA0: case 0xA1: case 0xA2: copia(s, true, s.lsa, ea, 4); return;
    }
    u32 base = cmd & 0xF0, lista = cmd & 4;
    if (base != 0x20 && base != 0x30 && base != 0x40) throw Falha{"comando de DMA desconhecido " + std::to_string(cmd)};
    bool es = base != 0x40;
    if (!lista) { copia(s, es, s.lsa, ea, s.tam & 0x7FFF); return; }
    u32 lsa = s.lsa, p = ea & 0x3FFF8;
    for (u32 i = 0; i < s.tam / 8; i++, p += 8) {
        u32 t, e; memcpy(&t, s.ls + (p & 0x3FFFF), 4); memcpy(&e, s.ls + ((p + 4) & 0x3FFFF), 4); t = sw(t) & 0x7FFF; e = sw(e);
        copia(s, es, (lsa & ~15u) | (e & 15), e, t); lsa += (t + 15) & ~15u;
    }
}
void spu_escreve_canal(SpuThread& s, u32 ch, u32 v) {
    switch (ch) {
        case 16: s.lsa = v; return; case 17: s.eah = v; return; case 18: s.eal = v; return; case 19: s.tam = v & 0xFFFF; return; case 20: s.etiqueta = v; return; case 21: dma(s, v & 0xFFFF); return;
        case 22: s.masc_etiqueta = v; return; case 23: s.estado_et = s.masc_etiqueta; s.tem_estado_et = true; return;
        case 26: return; case 14: s.srr0 = v; return; case 9: case 12: return;
    }
    std::unique_lock<std::mutex> l(s.m);
    switch (ch) {
        case 1: s.ev_mascara = v; return; case 2: s.ev_estado &= ~v; return;
        case 7: s.dec_valor = v; s.dec_tb = base_de_tempo(); return;
        case 28: espera(s, l, [&] { return !s.tem_sai; }); s.sai = v; s.tem_sai = true; s.cv.notify_all(); return;
        case 30: {
            u32 cod = v >> 24; if (!s.tem_sai) throw Falha{"a SPU mandou um evento sem o dado"};
            u32 dado = s.sai; s.tem_sai = false; l.unlock(); u32 r = OK;
            {
                Tranca k(K);
                if (cod < 128) { auto f = s.portas.count(cod & 63) ? s.portas[cod & 63].lock() : nullptr; r = f ? manda_evento(*f, 0xFFFFFFFF53505501ull, s.id, (u64)(cod & 63) << 32 | (v & 0xFFFFFF), dado) : ENOTCONN_; }
                else if (cod == 128 || cod == 192) { auto b = acha<Bandeira>(dado); r = b ? bandeira_liga(*b, 1ull << (v & 63)) : ESRCH_; }
                else r = EINVAL_;
                // a resposta entra antes de o PPU poder escrever na mesma caixa
                if (cod < 64 || cod == 128) { l.lock(); s.entra.push_back(r); s.cv.notify_all(); }
            }
            return;
        }
    }
    throw Falha{"a SPU escreveu no canal " + std::to_string(ch) + ", que o motor não conhece"};
}
void spu_para(SpuThread& s, u32 cod) {
    auto tira = [&] { std::lock_guard<std::mutex> l(s.m); u32 v = s.sai; s.tem_sai = false; return v; };
    switch (cod) {
        case 0x101: throw SaiSpu{true, tira()};
        case 0x102: throw SaiSpu{false, tira()};
        case 0x100: std::this_thread::yield(); return;
        case 0x110: case 0x111: {
            u32 q = tira(); Evento e{}; u32 r = OK;
            {
                Tranca k(K); auto f = s.filas.count(q) ? s.filas[q].lock() : nullptr;
                if (!f) r = EINVAL_;
                else {
                    if (cod == 0x111 && f->ev.empty()) r = EBUSY_;
                    while (r == OK && f->ev.empty()) { if (parando || s.g->sair) { k.unlock(); throw SaiSpu{false, 0}; } if (!f->viva) { r = ECANCELED_; break; } f->cv_spu.wait_for(k, std::chrono::milliseconds(20)); }
                    if (r == OK) { e = f->ev.front(); f->ev.pop_front(); }
                }
            }
            std::lock_guard<std::mutex> l(s.m); s.entra.push_back(r); if (r == OK) for (int i = 1; i < 4; i++) s.entra.push_back((u32)e.v[i]); return;
        }
        case 0x3FFF: throw Falha{"a SPU parou num ponto de depuração"};
    }
    throw Falha{"a SPU parou com o código " + std::to_string(cod)};
}

// ---- grupos ----
static void acaba(std::shared_ptr<GrupoSpu> g, SpuThread* s, bool grupo, u32 v) {
    Tranca k(K); s->rodando = false; s->acabou = true;
    if (grupo) { if (!g->causa) { g->causa = 1; g->estado = v; } g->sair = true; } else s->saida = v;
    if (--g->vivas == 0) { g->rodando = false; if (!g->causa) { g->causa = 2; g->estado = 0; } g->cv.notify_all(); }
    for (auto& t : g->t) if (t) { std::lock_guard<std::mutex> l(t->m); t->cv.notify_all(); }
    spus_vivas--; cv_grupos.notify_all();
}
static void corpo(std::shared_ptr<GrupoSpu> g, std::shared_ptr<SpuThread> s) {
    fesetround(FE_TOWARDZERO);
    try { spu_roda(*s); acaba(g, s.get(), false, 0); }
    catch (SaiSpu& x) { acaba(g, s.get(), x.grupo, x.v); }
    catch (Falha& f) {
        registra("%s", f.texto.c_str());
        { Tranca k(K); if (ultimo_erro.empty()) ultimo_erro = f.texto; if (auto q = g->ev_excecao.lock()) manda_evento(*q, 0xFFFFFFFF53505503ull, g->id, s->id, 0x100); }
        acaba(g, s.get(), true, 0x80010000);
    }
    delete[] s->ls; s->ls = nullptr;
}
void spu_para_tudo() { std::lock_guard<std::mutex> l(mg); for (auto& w : todos) if (auto g = w.lock()) { g->sair = true; for (auto& t : g->t) if (t) t->cv.notify_all(); } }

static u64 be(const u8* p, int n) { u64 v = 0; while (n--) v = v << 8 | *p++; return v; }
static u32 importa(u32 img, u32 elf) {   // sysSpuImage: tipo, entrada, segmentos, quantos
    const u8* e = M + elf; if (memcmp(e, "\x7F" "ELF", 4) || e[4] != 1) return ENOEXEC_;
    u32 ph = be(e + 28, 4), n = be(e + 44, 2), q = 0; u32 segs = pega_dados(24 * (2 * n + 1));
    auto poe = [&](u32 t, u32 ls, u32 tam, u32 v) { u32 a = segs + 24 * q++; memset(M + a, 0, 24); w32(a, t); w32(a + 4, ls); w32(a + 8, tam); w32(a + 16, v); };
    for (u32 i = 0; i < n; i++) {
        const u8* h = e + ph + i * 32; u32 t = be(h, 4), off = be(h + 4, 4), va = be(h + 8, 4), fz = be(h + 16, 4), mz = be(h + 20, 4);
        if (t == 1) { if (fz) { u32 c = pega_dados((fz + 127) & ~127u, 128); memcpy(M + c, e + off, fz); poe(1, va, fz, c); } if (mz > fz) poe(2, va + fz, mz - fz, 0); }
        else if (t == 4) poe(4, 0x20, 0x20, elf + off);
    }
    w32(img, 0); w32(img + 4, be(e + 24, 4)); w32(img + 8, segs); w32(img + 12, q); return OK;
}
static u32 acha_seg_valor(u32 seg) { return r32(seg + 16) ? r32(seg + 16) : r32(seg + 12); }

void lv2_spu(Ppu& c, u32 n) {
    u32 r = ENOSYS_;
    auto grupo = [&](int i) { return acha<GrupoSpu>(ARG32(i)); }; auto spu = [&](int i) { return acha<SpuThread>(ARG32(i)); };
    Tranca k(K);
    switch (n) {
        case 169: r = OK; break;
        case 156: { std::string p = caminho_real(le_texto(ARG32(1))); FILE* f = p.empty() ? nullptr : fopen(p.c_str(), "rb"); if (!f) { r = ENOENT_; break; } fseek(f, 0, SEEK_END); long t = ftell(f); rewind(f); u32 a = pega_dados((t + 15) & ~15u); if (fread(M + a, 1, t, f) != (size_t)t) t = 0; fclose(f); r = importa(ARG32(0), a); break; }
        case 157: r = importa(ARG32(0), ARG32(1)); break;
        case 158: r = OK; break;
        case 170: {
            u32 q = ARG32(1), at = ARG32(3); if (q < 1 || q > 255) { r = EINVAL_; break; }
            auto g = std::make_shared<GrupoSpu>(); g->n = q; g->prio = ARG32(2); g->t.resize(std::max<u32>(q, 8)); if (at && r32(at + 4)) g->nome = le_texto(r32(at + 4), 64);
            g->id = poe_objeto(C_GRUPO, g); w32(ARG32(0), g->id); { std::lock_guard<std::mutex> l(mg); todos.push_back(g); } r = OK; break;
        }
        case 171: { auto g = grupo(0); if (!g) { r = ESRCH_; break; } if (g->rodando) { r = EBUSY_; break; } for (auto& t : g->t) if (t) tira_objeto(t->id); tira_objeto(g->id); r = OK; break; }
        case 172: {
            auto g = grupo(1); u32 i = ARG32(2), img = ARG32(3), at = ARG32(4), ag = ARG32(5); if (!g) { r = ESRCH_; break; } if (i >= g->t.size()) { r = EINVAL_; break; } if (g->t[i]) { r = EBUSY_; break; }
            auto s = std::make_shared<SpuThread>(); s->g = g.get(); s->indice = i; s->imagem.resize(0x40000);
            u32 segs = r32(img + 8), q = r32(img + 12); s->imagem_entrada = r32(img + 4);
            for (u32 j = 0; j < q; j++) { u32 a = segs + 24 * j, t = r32(a), ls = r32(a + 4), tam = r32(a + 8), v = acha_seg_valor(a); if (ls + (u64)tam > 0x40000) { r = EINVAL_; break; } if (t == 1) memcpy(&s->imagem[ls], M + v, tam); else if (t == 2) for (u32 x = 0; x + 4 <= tam; x += 4) { u32 y = sw(v); memcpy(&s->imagem[ls + x], &y, 4); } }
            for (int j = 0; j < 4; j++) s->args[j] = ag ? r64(ag + 8 * j) : 0;
            if (at && r32(at)) s->nome = le_texto(r32(at), 64);
            s->pronto = true; g->t[i] = s; s->id = poe_objeto(C_SPU, s); w32(ARG32(0), s->id); r = OK; break;
        }
        case 166: { auto s = spu(0); if (!s) { r = ESRCH_; break; } for (int j = 0; j < 4; j++) s->args[j] = r64(ARG32(1) + 8 * j); r = OK; break; }
        case 173: {
            auto g = grupo(0); if (!g) { r = ESRCH_; break; } if (g->rodando) { r = ESTAT_; break; }
            u32 q = 0; for (auto& t : g->t) q += t != nullptr; if (q != g->n) { r = ESTAT_; break; }
            g->sair = false; g->causa = 0; g->estado = 0; g->vivas = q; g->rodando = true; g->foi = true; spus_vivas += q;
            for (auto& t : g->t) if (t) {
                t->ls = new u8[0x40000 + 16]; memcpy(t->ls, t->imagem.data(), 0x40000); memset(t->r, 0, sizeof t->r);
                for (int j = 0; j < 4; j++) t->r[3 + j].D(0) = t->args[j];
                t->r[1].W(0) = 0x3FFF0; t->pc = t->imagem_entrada; t->entra.clear(); t->tem_sai = t->tem_int = false; t->tem_sinal[0] = t->tem_sinal[1] = false; t->sinal[0] = t->sinal[1] = 0; t->ev_estado = t->ev_mascara = 0; t->res = false; t->interrompe = false; t->acabou = false; t->rodando = true; t->dec_tb = base_de_tempo();
            }
            for (auto& t : g->t) if (t) std::thread(corpo, g, t).detach();
            if (auto f = g->ev_roda.lock()) manda_evento(*f, 0xFFFFFFFF53505500ull, g->id, 0, 0);
            r = OK; break;
        }
        case 174: case 175: r = grupo(0) ? OK : ESRCH_; break;
        case 176: r = OK; break;
        case 177: { auto g = grupo(0); if (!g) { r = ESRCH_; break; } if (!g->rodando) { r = ESTAT_; break; } g->causa = 4; g->estado = ARG32(1); g->sair = true; for (auto& t : g->t) if (t) t->cv.notify_all(); r = OK; break; }
        case 178: {
            auto g = grupo(0); if (!g) { r = ESRCH_; break; } if (!g->foi) { r = ESTAT_; break; }
            g->cv.wait(k, [&] { return !g->rodando || parando.load(); }); if (g->rodando) { k.unlock(); throw SaiThread{0}; }
            if (ARG32(1)) w32(ARG32(1), g->causa); if (ARG32(2)) w32(ARG32(2), g->estado); g->foi = false; r = OK; break;
        }
        case 179: { auto g = grupo(0); if (!g) { r = ESRCH_; break; } g->prio = ARG32(1); r = OK; break; }
        case 180: { auto g = grupo(0); if (!g) { r = ESRCH_; break; } w32(ARG32(1), g->prio); r = OK; break; }
        case 165: { auto s = spu(0); if (!s) { r = ESRCH_; break; } if (!s->acabou) { r = ESTAT_; break; } w32(ARG32(1), s->saida); r = OK; break; }
        case 181: case 182: {
            auto s = spu(0); u32 a = ARG32(1), t = ARG32(3); if (!s) { r = ESRCH_; break; } if (!s->ls) { r = ESTAT_; break; } if (a >= 0x40000 || (t != 1 && t != 2 && t != 4 && t != 8) || a % t) { r = EINVAL_; break; }
            if (n == 181) { u64 v = ARG(2); for (u32 i = 0; i < t; i++) s->ls[a + i] = v >> 8 * (t - 1 - i); } else w64(ARG32(2), be(s->ls + a, t));
            std::atomic_thread_fence(std::memory_order_seq_cst); r = OK; break;
        }
        case 184: { auto s = spu(0); if (!s) { r = ESRCH_; break; } if (ARG32(1) > 1) { r = EINVAL_; break; } sinaliza(*s, ARG32(1), ARG32(2)); r = OK; break; }
        case 187: { auto s = spu(0); if (!s) { r = ESRCH_; break; } s->sinal_ou[0] = ARG32(1) & 1; s->sinal_ou[1] = ARG32(1) & 2; r = OK; break; }
        case 188: { auto s = spu(0); if (!s) { r = ESRCH_; break; } w64(ARG32(1), s->sinal_ou[0] | s->sinal_ou[1] << 1); r = OK; break; }
        case 190: { auto s = spu(0); if (!s) { r = ESRCH_; break; } std::lock_guard<std::mutex> l(s->m); if (s->entra.size() >= 4) s->entra.back() = ARG32(1); else s->entra.push_back(ARG32(1)); s->cv.notify_all(); r = OK; break; }
        case 191: { auto s = spu(0); auto f = acha<FilaEventos>(ARG32(1)); if (!s || !f) { r = ESRCH_; break; } if (s->portas.count(ARG32(3)) && s->portas[ARG32(3)].lock()) { r = EISCONN_; break; } s->portas[ARG32(3)] = f; r = OK; break; }
        case 192: { auto s = spu(0); if (!s) { r = ESRCH_; break; } r = s->portas.erase(ARG32(2)) ? OK : ENOTCONN_; break; }
        case 193: { auto s = spu(0); auto f = acha<FilaEventos>(ARG32(1)); if (!s || !f) { r = ESRCH_; break; } s->filas[ARG32(2)] = f; r = OK; break; }
        case 194: { auto s = spu(0); if (!s) { r = ESRCH_; break; } r = s->filas.erase(ARG32(1)) ? OK : ESRCH_; break; }
        case 185: { auto g = grupo(0); auto f = acha<FilaEventos>(ARG32(1)); if (!g || !f) { r = ESRCH_; break; } if (ARG32(2) == 1) g->ev_roda = f; else g->ev_excecao = f; r = OK; break; }
        case 186: { auto g = grupo(0); if (!g) { r = ESRCH_; break; } if (ARG32(1) == 1) g->ev_roda.reset(); else g->ev_excecao.reset(); r = OK; break; }
        case 251: {
            auto g = grupo(0); auto f = acha<FilaEventos>(ARG32(1)); u64 pede = ARG(2); if (!g || !f) { r = ESRCH_; break; } r = EISCONN_;
            for (u32 p = 0; p < 64; p++) { if (!(pede >> p & 1)) continue; bool livre = true; for (auto& t : g->t) if (t && t->portas.count(p) && t->portas[p].lock()) livre = false; if (!livre) continue; for (auto& t : g->t) if (t) t->portas[p] = f; w8(ARG32(3), p); r = OK; break; }
            break;
        }
        case 252: { auto g = grupo(0); if (!g) { r = ESRCH_; break; } for (auto& t : g->t) if (t) t->portas.erase(ARG32(1)); r = OK; break; }
        default: AVISO("chamada de SPU %u ainda não existe no motor", n);
    }
    ret(c, r);
}
void hle_spu() {
    spu_decodifica_monta();
    const char* L = "sysPrxForUser";
    hle_registra(L, 0xebe5f72f, "sys_spu_image_import", [](Ppu& c) { Tranca k(K); ret(c, importa(ARG32(0), ARG32(1))); });
    hle_registra(L, 0xe0da8efd, "sys_spu_image_close", [](Ppu& c) { ret(c, OK); });
    for (u32 nid : {0xdd0c1e09u, 0x1ae10b92u, 0x5fdfb2feu, 0xb3bbcf2au, 0xdd3b27acu, 0x45fe2fceu}) hle_registra(L, nid, "spu_printf", [](Ppu& c) { ret(c, OK); });
}
