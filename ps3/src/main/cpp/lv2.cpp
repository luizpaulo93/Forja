#include "sistema.h"
#include <algorithm>
#include <chrono>
#include <cstdarg>
#include <dirent.h>
#include <fcntl.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>
#include <utime.h>

u8* M = nullptr;
int nivel_registro = 0;
std::mutex K;
Programa P;
std::function<void(const std::string&)> ao_escrever;
std::string ultimo_erro;

u64 agora_us() { using namespace std::chrono; return duration_cast<microseconds>(steady_clock::now().time_since_epoch()).count(); }
u64 base_de_tempo() {
    using namespace std::chrono;
    static const auto z = steady_clock::now() - seconds(5);
    u64 ns = duration_cast<nanoseconds>(steady_clock::now() - z).count();
    return (u64)((u128)ns * FREQ_TB / 1000000000u);
}
std::string le_texto(u32 a, u32 max) { std::string s; for (u32 i = 0; i < max; i++) { char ch = r8(a + i); if (!ch) break; s += ch; } return s; }

// ---- espera e acorda ----
static std::chrono::steady_clock::time_point prazo(u64 us) { return std::chrono::steady_clock::now() + std::chrono::microseconds(std::min<u64>(us, 1ull << 50)); }
u32 dorme(Tranca& k, Thread* t, FilaT& f, u64 us) {
    t->acordada = false; t->resultado = OK; f.push_back(t);
    auto ok = [&] { return t->acordada || parando.load(); };
    if (us) {
        if (!t->cv.wait_until(k, prazo(us), ok)) { f.erase(std::remove(f.begin(), f.end(), t), f.end()); return ETIMEDOUT_; }
    } else t->cv.wait(k, ok);
    if (parando && !t->acordada) { f.erase(std::remove(f.begin(), f.end(), t), f.end()); k.unlock(); throw SaiThread{0}; }
    return t->resultado;
}
Thread* acorda(FilaT& f, u32 protocolo, u32 resultado) {
    if (f.empty()) return nullptr;
    auto i = f.begin();
    if (protocolo != 1) i = std::min_element(f.begin(), f.end(), [](Thread* a, Thread* b) { return a->prio < b->prio; });
    Thread* t = *i; f.erase(i);
    t->acordada = true; t->resultado = resultado; t->cv.notify_all();
    return t;
}
void acorda_todas(FilaT& f, u32 r) { while (acorda(f, 1, r)) {} }

// ---- objetos ----
static std::map<u32, std::shared_ptr<Objeto>> objetos;
static u32 prox_id[64];
u32 poe_objeto(u32 classe, std::shared_ptr<Objeto> o) { u32 id = classe << 24 | (++prox_id[(classe >> 0) & 63]) << 8; objetos[id] = o; return id; }
std::shared_ptr<Objeto> acha_objeto(u32 id) { auto i = objetos.find(id); return i == objetos.end() ? nullptr : i->second; }
void tira_objeto(u32 id) { objetos.erase(id); }
enum { C_MUTEX = 0x85, C_COND = 0x86, C_LWM = 0x95, C_FILA = 0x8D, C_PORTA = 0x0E, C_SEM = 0x96, C_BANDEIRA = 0x98, C_RW = 0x88, C_TIMER = 0x11, C_MEM = 0x08, C_CONT = 0x3F };

// ---- memória ----
static std::map<u32, u32> usadas;   // começo -> tamanho
static u32 fisica_usada = 0;
constexpr u32 FISICA = 0x0D500000;
u32 mem_pega(u32 tam, u32 al, u32 de, u32 ate) {
    u64 a = (de + (u64)al - 1) / al * al;
    for (auto& [ini, t] : usadas) {
        if (ini + (u64)t <= a) continue;
        if (a + tam <= ini) break;
        a = ((u64)ini + t + al - 1) / al * al;
    }
    if (a + tam > ate) return 0;
    usadas[(u32)a] = tam; return (u32)a;
}
bool mem_solta(u32 a, u32* tam) {
    auto i = usadas.find(a); if (i == usadas.end()) return false;
    if (tam) *tam = i->second;
    madvise(M + a, i->second, MADV_DONTNEED); usadas.erase(i); return true;
}
bool mem_existe(u32 a, u32 n) {
    auto i = usadas.upper_bound(a); if (i == usadas.begin()) return false; --i;
    return (u64)a + n <= (u64)i->first + i->second;
}
u32 mem_livre() { return FISICA - std::min(fisica_usada, FISICA); }
static u32 fundo_dados = 0, resta_dados = 0;
u32 pega_dados(u32 tam, u32 al) {  // sem K: só na montagem ou com quem já a tem
    u32 a = (fundo_dados + al - 1) & ~(al - 1);
    if (!fundo_dados || a + tam > fundo_dados + resta_dados) {
        u32 b = std::max<u32>(0x100000, (tam + 0xFFFFF) & ~0xFFFFFu); fundo_dados = mem_pega(b, 0x100000, 0x18000000, 0x1FF00000); resta_dados = b;
        if (!fundo_dados) throw Falha{"acabou a memória do motor"};
        a = fundo_dados;
    }
    resta_dados -= a + tam - fundo_dados; fundo_dados = a + tam; return a;
}
struct MemPartilhada : Objeto { u32 tam = 0; u32 em = 0; };
struct Conteiner : Objeto { u32 tam = 0, usado = 0; };

static u32 sys_memoria(Ppu& c, u32 n) {
    switch (n) {
        case 348: case 350: {
            u32 tam = ARG32(0), op = n == 350 ? ARG32(2) : ARG32(1), onde = n == 350 ? ARG32(3) : ARG32(2);
            u32 pag = (op & 0xF00) == 0x200 ? 0x10000 : 0x100000;
            if (!tam || tam % pag) return EALIGN_;
            if (tam > mem_livre()) return ENOMEM_;
            u32 a = mem_pega(tam, pag, 0x20000000, 0x30000000); if (!a) return ENOMEM_;
            fisica_usada += tam; w32(onde, a); return OK;
        }
        case 349: { u32 t; if (!mem_solta(ARG32(0), &t)) return EINVAL_; fisica_usada -= std::min(t, fisica_usada); return OK; }
        case 351: { u32 p = ARG32(1); if (!mem_existe(ARG32(0), 1)) return EINVAL_; w64(p, 0x40000); w64(p + 8, 0x8); w32(p + 16, 0x100000); w32(p + 20, 0); return OK; }
        case 352: w32(ARG32(0), FISICA); w32(ARG32(0) + 4, mem_livre()); return OK;
        case 324: case 341: { auto o = std::make_shared<Conteiner>(); o->tam = ARG32(1) & ~0xFFFFFu; if (!o->tam) return ENOMEM_; w32(ARG32(0), poe_objeto(C_CONT, o)); return OK; }
        case 325: case 342: if (!acha<Conteiner>(ARG32(0))) return ESRCH_; tira_objeto(ARG32(0)); return OK;
        case 343: { auto o = acha<Conteiner>(ARG32(1)); if (!o) return ESRCH_; w32(ARG32(0), o->tam); w32(ARG32(0) + 4, o->tam - o->usado); return OK; }
        case 330: {
            u32 tam = ARG32(0); u64 al = ARG(2) ? ARG(2) : 0x10000000;
            if (!tam || tam % 0x10000000) return EALIGN_;
            if (al < 0x10000000 || (al & (al - 1)) || al > 0x80000000u) return EALIGN_;
            u32 a = mem_pega(tam, (u32)al, 0x30000000, 0xC0000000); if (!a) return ENOMEM_;
            w32(ARG32(3), a); return OK;
        }
        case 331: return mem_solta(ARG32(0)) ? OK : EINVAL_;
        case 332: case 362: {
            u32 tam = n == 332 ? ARG32(1) : ARG32(1), onde = n == 332 ? ARG32(3) : ARG32(4), op = n == 332 ? ARG32(2) : ARG32(3);
            u32 pag = (op & 0xF00) == 0x200 ? 0x10000 : 0x100000;
            if (!tam || tam % pag) return EALIGN_;
            if (tam > mem_livre()) return ENOMEM_;
            auto o = std::make_shared<MemPartilhada>(); o->tam = tam; fisica_usada += tam; w32(onde, poe_objeto(C_MEM, o)); return OK;
        }
        case 329: { auto o = acha<MemPartilhada>(ARG32(0)); if (!o) return ESRCH_; if (o->em) return EBUSY_; fisica_usada -= o->tam; tira_objeto(ARG32(0)); return OK; }
        case 334: { auto o = acha<MemPartilhada>(ARG32(1)); if (!o) return ESRCH_; if (o->em) return EBUSY_; o->em = ARG32(0); return OK; }
        case 335: for (auto& [id, x] : objetos) if (auto o = std::dynamic_pointer_cast<MemPartilhada>(x)) if (o->em && o->em == ARG32(0)) { o->em = 0; w32(ARG32(1), id); return OK; }
                  return EINVAL_;
        case 337: {   // procura lugar dentro de uma faixa já reservada
            auto o = acha<MemPartilhada>(ARG32(1)); if (!o) return ESRCH_;
            u32 faixa = ARG32(0); auto i = usadas.find(faixa); if (i == usadas.end()) return EINVAL_;
            u64 a = faixa; bool mudou = true;
            while (mudou) { mudou = false; for (auto& [id, x] : objetos) if (auto m = std::dynamic_pointer_cast<MemPartilhada>(x)) if (m->em && a < (u64)m->em + m->tam && a + o->tam > m->em) { a = (u64)m->em + m->tam; mudou = true; } }
            if (a + o->tam > (u64)faixa + i->second) return ENOMEM_;
            o->em = (u32)a; w32(ARG32(3), (u32)a); return OK;
        }
    }
    return ENOSYS_;
}

// ---- threads ----
static std::map<u32, std::unique_ptr<Thread>> threads;
static u32 prox_thread = 0; static int vivas = 0; static std::condition_variable cv_vivas;
Thread* acha_thread(u32 id) { auto i = threads.find(id); return i == threads.end() ? nullptr : i->second.get(); }
u32 novo_tls() {
    u32 tam = 0x30 + ((P.tls_mem + 15) & ~15u) + 0x40, a = pega_dados(tam);
    memset(M + a, 0, tam); if (P.tls_arq) memcpy(M + a + 0x30, M + P.tls_end, P.tls_arq);
    return a + 0x7030;
}
Thread* cria_thread(u32 desc, u64 arg, int prio, u32 pilha, u32 op, const std::string& nome, u32 tls) {
    pilha = std::max<u32>((pilha + 0xFFF) & ~0xFFFu, 0x4000);
    auto t = std::make_unique<Thread>();
    t->pilha = mem_pega(pilha, 0x1000, 0xD0010000, 0xE0000000); if (!t->pilha) return nullptr;
    t->tam_pilha = pilha; t->id = 0x01000000 | ++prox_thread; t->prio = prio; t->nome = nome; t->junta = op & 1; t->entrada = desc; t->tls = tls;
    Ppu& c = t->c; c.t = t.get();
    c.gpr[1] = t->pilha + pilha - 0x200; c.gpr[3] = arg; c.gpr[13] = tls;
    Thread* r = t.get(); threads[r->id] = std::move(t); return r;
}
static void ao_sair(Thread* t) {
    Tranca k(K);
    t->acabou = true; t->fim.notify_all(); mem_solta(t->pilha);
    if (--vivas == 0) cv_vivas.notify_all();
}
static void falhou(Thread* t, const std::string& s) {
    Tranca k(K);
    if (ultimo_erro.empty()) ultimo_erro = s;
    registra("a thread %s parou: %s\n%s", t->nome.c_str(), s.c_str(), ppu_estado(t->c).c_str());
}
static std::atomic<int> codigo_saida{0};
static void corpo(Thread* t) {
    try {
        t->c.gpr[2] = r32(t->entrada + 4); t->c.pc = r32(t->entrada); t->c.lr = VOLTA;
        ppu_roda(t->c, VOLTA); t->valor = t->c.gpr[3];
    } catch (SaiThread& s) { t->valor = s.valor; }
    catch (FimProcesso& f) { codigo_saida = f.codigo; para_tudo(); }
    catch (Falha& f) { falhou(t, f.texto); codigo_saida = -1; para_tudo(); }
    ao_sair(t);
}
void inicia_thread(Thread* t) { t->iniciada = true; vivas++; std::thread(corpo, t).detach(); }
Thread* thread_de_servico(const char* nome) { Tranca k(K); Thread* t = cria_thread(0, 0, 100, 0x10000, 0, nome, novo_tls()); t->iniciada = true; return t; }
void para_tudo() {
    parando = true; spu_para_tudo();
    Tranca k(K); for (auto& [id, t] : threads) { t->cv.notify_all(); t->fim.notify_all(); }
    for (auto& [id, o] : objetos) if (auto f = std::dynamic_pointer_cast<FilaEventos>(o)) f->cv_spu.notify_all();
    cv_vivas.notify_all();
}
void espera_threads() { Tranca k(K); while (vivas > 0) { cv_vivas.wait_for(k, std::chrono::milliseconds(200)); if (parando) for (auto& [id, t] : threads) { t->cv.notify_all(); t->fim.notify_all(); } } }
static void cochila(u64 us) {  // dorme em pedaços, para o motor poder fechar
    u64 fim = agora_us() + us;
    while (!parando) { u64 a = agora_us(); if (a >= fim) return; usleep((useconds_t)std::min<u64>(fim - a, 50000)); }
    throw SaiThread{0};
}

static u32 sys_thread(Ppu& c, u32 n, Tranca& k) {
    Thread* eu = c.t;
    switch (n) {
        case 41: { u64 v = ARG(0); k.unlock(); throw SaiThread{v}; }
        case 43: k.unlock(); std::this_thread::yield(); return OK;
        case 44: {
            Thread* t = acha_thread(ARG32(0)); if (!t) return ESRCH_;
            if (t == eu) return EDEADLK_;
            if (!t->junta || t->aguardada) return EINVAL_;
            t->aguardada = true; t->fim.wait(k, [&] { return t->acabou || parando.load(); });
            if (!t->acabou) { k.unlock(); throw SaiThread{0}; }
            if (ARG32(1)) w64(ARG32(1), t->valor);
            threads.erase(t->id); return OK;
        }
        case 45: { Thread* t = acha_thread(ARG32(0)); if (!t) return ESRCH_; if (!t->junta) return EINVAL_; t->junta = false; return OK; }
        case 46: w32(ARG32(0), eu->junta); return OK;
        case 47: { Thread* t = acha_thread(ARG32(0)); s32 p = ARG32(1); if (p < 0 || p > 3071) return EINVAL_; if (!t) return ESRCH_; t->prio = p; return OK; }
        case 48: { Thread* t = acha_thread(ARG32(0)); if (!t) return ESRCH_; w32(ARG32(1), t->prio); return OK; }
        case 49: w32(ARG32(0), eu->pilha); w32(ARG32(0) + 4, eu->tam_pilha); return OK;
        case 52: {
            u32 par = ARG32(1), op = ARG32(6); s32 prio = ARG32(4); if (prio < 0 || prio > 3071) return EINVAL_; if ((op & 3) == 3) return EPERM_;
            Thread* t = cria_thread(r32(par), ARG(2), prio, ARG32(5), op, ARG32(7) ? le_texto(ARG32(7), 28) : "", r32(par + 4));
            if (!t) return ENOMEM_;
            w64(ARG32(0), t->id); return OK;
        }
        case 53: { Thread* t = acha_thread(ARG32(0)); if (!t) return ESRCH_; if (t->iniciada) return EBUSY_; inicia_thread(t); return OK; }
        case 56: { Thread* t = acha_thread(ARG32(0)); if (!t) return ESRCH_; t->nome = le_texto(ARG32(1), 28); return OK; }
    }
    return ENOSYS_;
}

// ---- travas ----
static u32 trava(Tranca& k, Mutex& m, Thread* t, u64 us) {
    if (!m.dono) { m.dono = t; m.conta = 1; return OK; }
    if (m.dono == t) { if (!m.recursivo) return EDEADLK_; m.conta++; return OK; }
    u32 r = dorme(k, t, m.fila, us);   // quem solta já passa a posse
    return r;
}
static void passa(Mutex& m) { Thread* t = acorda(m.fila, m.protocolo); m.dono = t; m.conta = t ? 1 : 0; }
static u32 destrava(Mutex& m, Thread* t) {
    if (m.dono != t) return EPERM_;
    if (--m.conta == 0) passa(m);
    return OK;
}
static u32 espera_cond(Tranca& k, FilaT& fila, Mutex& m, Thread* t, u64 us) {
    if (m.dono != t) return EPERM_;
    u32 conta = m.conta; passa(m);
    u32 r = dorme(k, t, fila, us);
    if (m.dono != t) { bool rec = m.recursivo; if (!m.dono) { m.dono = t; } else dorme(k, t, m.fila, 0); (void)rec; }
    m.conta = conta; return r;
}
static bool prot_ok(u32 p) { return p == 1 || p == 2 || p == 3; }

static u32 sys_travas(Ppu& c, u32 n, Tranca& k) {
    Thread* t = c.t;
    switch (n) {
        case 100: {
            u32 a = ARG32(1); if (!ARG32(0) || !a) return EFAULT_;
            u32 p = r32(a), rec = r32(a + 4); if (!prot_ok(p) || (rec != 0x10 && rec != 0x20)) return EINVAL_;
            auto m = std::make_shared<Mutex>(); m->protocolo = p; m->recursivo = rec == 0x10; w32(ARG32(0), poe_objeto(C_MUTEX, m)); return OK;
        }
        case 101: { auto m = acha<Mutex>(ARG32(0)); if (!m) return ESRCH_; if (m->dono || !m->fila.empty()) return EBUSY_; if (m->conds) return EPERM_; tira_objeto(ARG32(0)); return OK; }
        case 102: { auto m = acha<Mutex>(ARG32(0)); return m ? trava(k, *m, t, ARG(1)) : ESRCH_; }
        case 103: { auto m = acha<Mutex>(ARG32(0)); if (!m) return ESRCH_; if (m->dono && m->dono != t) return EBUSY_; return trava(k, *m, t, 0); }
        case 104: { auto m = acha<Mutex>(ARG32(0)); return m ? destrava(*m, t) : ESRCH_; }
        case 105: { auto m = acha<Mutex>(ARG32(1)); if (!m) return ESRCH_; auto o = std::make_shared<Cond>(); o->m = m; m->conds++; w32(ARG32(0), poe_objeto(C_COND, o)); return OK; }
        case 106: { auto o = acha<Cond>(ARG32(0)); if (!o) return ESRCH_; if (!o->fila.empty()) return EBUSY_; o->m->conds--; tira_objeto(ARG32(0)); return OK; }
        case 107: { auto o = acha<Cond>(ARG32(0)); return o ? espera_cond(k, o->fila, *o->m, t, ARG(1)) : ESRCH_; }
        case 108: { auto o = acha<Cond>(ARG32(0)); if (!o) return ESRCH_; acorda(o->fila, o->m->protocolo); return OK; }
        case 109: { auto o = acha<Cond>(ARG32(0)); if (!o) return ESRCH_; acorda_todas(o->fila, OK); return OK; }
        case 110: {
            auto o = acha<Cond>(ARG32(0)); if (!o) return ESRCH_; Thread* q = acha_thread(ARG32(1)); if (!q) return ESRCH_;
            auto i = std::find(o->fila.begin(), o->fila.end(), q); if (i == o->fila.end()) return EPERM_;
            o->fila.erase(i); q->acordada = true; q->resultado = OK; q->cv.notify_all(); return OK;
        }
        case 90: {
            u32 a = ARG32(1); if (!ARG32(0) || !a) return EFAULT_;
            s32 v = ARG32(2), mx = ARG32(3); u32 p = r32(a); if (!prot_ok(p) || mx <= 0 || v < 0 || v > mx) return EINVAL_;
            auto s = std::make_shared<Semaforo>(); s->protocolo = p; s->valor = v; s->maximo = mx; w32(ARG32(0), poe_objeto(C_SEM, s)); return OK;
        }
        case 91: { auto s = acha<Semaforo>(ARG32(0)); if (!s) return ESRCH_; if (!s->fila.empty()) return EBUSY_; tira_objeto(ARG32(0)); return OK; }
        case 92: { auto s = acha<Semaforo>(ARG32(0)); if (!s) return ESRCH_; if (s->valor > 0) { s->valor--; return OK; } return dorme(k, t, s->fila, ARG(1)); }
        case 93: { auto s = acha<Semaforo>(ARG32(0)); if (!s) return ESRCH_; if (s->valor <= 0) return EBUSY_; s->valor--; return OK; }
        case 94: {
            auto s = acha<Semaforo>(ARG32(0)); if (!s) return ESRCH_; s32 q = ARG32(1); if (q <= 0) return EINVAL_;
            if ((s64)s->valor + q - (s64)s->fila.size() > s->maximo) return EBUSY_;
            while (q > 0 && acorda(s->fila, s->protocolo)) q--;
            s->valor += q; return OK;
        }
        case 114: { auto s = acha<Semaforo>(ARG32(0)); if (!s) return ESRCH_; if (!ARG32(1)) return EFAULT_; w32(ARG32(1), s->valor); return OK; }
        case 120: { auto r = std::make_shared<LeEscreve>(); r->protocolo = r32(ARG32(1)); w32(ARG32(0), poe_objeto(C_RW, r)); return OK; }
        default: break;
    }
    if (n >= 121 && n <= 127) {
        auto r = acha<LeEscreve>(ARG32(0)); if (!r) return ESRCH_;
        switch (n) {
            case 121: if (r->dono || r->leitores) return EBUSY_; tira_objeto(ARG32(0)); return OK;
            case 122: case 123: if (!r->dono && r->es.empty()) { r->leitores++; return OK; } return n == 123 ? EBUSY_ : dorme(k, t, r->le, ARG(1));
            case 124: if (!r->leitores) return EPERM_; if (--r->leitores == 0) r->dono = acorda(r->es, r->protocolo); return OK;
            case 125: case 126: if (r->dono == t) return EDEADLK_; if (!r->dono && !r->leitores) { r->dono = t; return OK; } return n == 126 ? EBUSY_ : dorme(k, t, r->es, ARG(1));
            case 127: if (r->dono != t) return EPERM_; r->dono = acorda(r->es, r->protocolo); if (!r->dono) while (acorda(r->le, r->protocolo)) r->leitores++; return OK;
        }
    }
    return ENOSYS_;
}

// ---- eventos ----
u32 manda_evento(FilaEventos& f, u64 a, u64 b, u64 cc, u64 d) {
    if (!f.viva) return ENOTCONN_;
    if (!f.fila.empty()) { Thread* t = f.fila.front(); if (f.protocolo != 1) t = *std::min_element(f.fila.begin(), f.fila.end(), [](Thread* x, Thread* y) { return x->prio < y->prio; });
        t->dados[0] = a; t->dados[1] = b; t->dados[2] = cc; t->dados[3] = d; f.fila.erase(std::find(f.fila.begin(), f.fila.end(), t)); t->acordada = true; t->resultado = OK; t->cv.notify_all(); return OK; }
    if (f.ev.size() >= f.cabe) return EBUSY_;
    f.ev.push_back({{a, b, cc, d}}); f.cv_spu.notify_all(); return OK;
}
static bool casa(u64 v, u64 pede, u64 modo) { return (modo & 15) == 1 ? (v & pede) == pede : (v & pede) != 0; }
u32 bandeira_liga(Bandeira& b, u64 v) {
    b.v |= v;
    for (;;) {
        Thread* escolhida = nullptr;
        for (Thread* t : b.fila) if (casa(b.v, t->pedido, t->modo) && (!escolhida || (b.protocolo != 1 && t->prio < escolhida->prio))) escolhida = t;
        if (!escolhida) return OK;
        Thread* t = escolhida; b.fila.erase(std::find(b.fila.begin(), b.fila.end(), t)); t->dados[0] = b.v;
        if ((t->modo & 0xF0) == 0x10) b.v &= ~t->pedido; else if ((t->modo & 0xF0) == 0x20) b.v = 0;
        t->acordada = true; t->resultado = OK; t->cv.notify_all();
    }
}
static std::shared_ptr<FilaEventos> fila_por_chave(u64 ch) { if (ch) for (auto& [id, o] : objetos) if (auto f = std::dynamic_pointer_cast<FilaEventos>(o)) if (f->chave == ch) return f; return nullptr; }

struct Timer : Objeto { std::weak_ptr<FilaEventos> f; u64 nome = 0, d1 = 0, d2 = 0, id = 0; std::atomic<u32> vez{0}; bool rodando = false; u64 inicio = 0, periodo = 0; };
static u32 sys_eventos(Ppu& c, u32 n, Tranca& k) {
    Thread* t = c.t;
    switch (n) {
        case 82: {
            u32 a = ARG32(1); if (!ARG32(0) || !a) return EFAULT_;
            u32 p = r32(a), tp = r32(a + 20); if (p != 1 && p != 2 && p != 3) return EINVAL_; if (p == 3) return EINVAL_;
            if (r32(a + 4) != 0x200 && r32(a + 4) != 0x100) return EINVAL_;
            if (tp != 0x10000 && tp != 0x20000) return EINVAL_;
            auto b = std::make_shared<Bandeira>(); b->protocolo = p; b->tipo = tp; b->v = ARG(2); w32(ARG32(0), poe_objeto(C_BANDEIRA, b)); return OK;
        }
        case 83: { auto b = acha<Bandeira>(ARG32(0)); if (!b) return ESRCH_; if (!b->fila.empty()) return EBUSY_; tira_objeto(ARG32(0)); return OK; }
        case 85: case 86: {
            u64 pede = ARG(1); u32 modo = ARG32(2), onde = ARG32(3); if (onde) w64(onde, 0);
            auto b = acha<Bandeira>(ARG32(0)); if (!b) return ESRCH_;
            if (((modo & 15) != 1 && (modo & 15) != 2) || (modo & ~0x33u)) return EINVAL_;
            if (casa(b->v, pede, modo)) { if (onde) w64(onde, b->v); if ((modo & 0xF0) == 0x10) b->v &= ~pede; else if ((modo & 0xF0) == 0x20) b->v = 0; return OK; }
            if (n == 86) { if (onde) w64(onde, b->v); return EBUSY_; }
            if (b->tipo == 0x10000 && !b->fila.empty()) return EPERM_;
            t->pedido = pede; t->modo = modo; u32 r = dorme(k, t, b->fila, ARG(4)); if (onde) w64(onde, r == OK ? t->dados[0] : b->v); return r;
        }
        case 87: { auto b = acha<Bandeira>(ARG32(0)); return b ? bandeira_liga(*b, ARG(1)) : ESRCH_; }
        case 118: { auto b = acha<Bandeira>(ARG32(0)); if (!b) return ESRCH_; b->v &= ARG(1); return OK; }
        case 132: { auto b = acha<Bandeira>(ARG32(0)); if (!b) return ESRCH_; u32 q = b->fila.size(); for (Thread* x : b->fila) x->dados[0] = b->v; acorda_todas(b->fila, ECANCELED_); if (ARG32(1)) w32(ARG32(1), q); return OK; }
        case 139: { if (!ARG32(1)) return EFAULT_; auto b = acha<Bandeira>(ARG32(0)); if (!b) { w64(ARG32(1), 0); return ESRCH_; } w64(ARG32(1), b->v); return OK; }
        case 128: {
            u32 a = ARG32(1), cabe = ARG32(3); if (cabe < 1 || cabe > 127) return EINVAL_;
            u32 p = r32(a), tp = r32(a + 4); if ((p != 1 && p != 2) || (tp != 1 && tp != 2)) return EINVAL_;
            if (ARG(2) && fila_por_chave(ARG(2))) return EEXIST_;
            auto f = std::make_shared<FilaEventos>(); f->protocolo = p; f->tipo = tp; f->cabe = cabe; f->chave = ARG(2); f->id = poe_objeto(C_FILA, f); w32(ARG32(0), f->id); return OK;
        }
        case 129: { auto f = acha<FilaEventos>(ARG32(0)); if (!f) return ESRCH_; if (!f->fila.empty() && ARG32(1) != 1) return EBUSY_; f->viva = false; acorda_todas(f->fila, ECANCELED_); f->cv_spu.notify_all(); tira_objeto(ARG32(0)); return OK; }
        case 130: {
            auto f = acha<FilaEventos>(ARG32(0)); if (!f) return ESRCH_; if (f->tipo != 1) return EINVAL_;
            u64 v[4];
            if (!f->ev.empty()) { memcpy(v, f->ev.front().v, 32); f->ev.pop_front(); }
            else { u32 r = dorme(k, t, f->fila, ARG(2)); if (r) return r; memcpy(v, t->dados, 32); }
            for (int i = 0; i < 4; i++) c.gpr[4 + i] = v[i];
            return OK;
        }
        case 131: { auto f = acha<FilaEventos>(ARG32(0)); if (!f) return ESRCH_; u32 p = ARG32(1), q = 0; while (q < ARG32(2) && !f->ev.empty()) { for (int i = 0; i < 4; i++) w64(p + q * 32 + i * 8, f->ev.front().v[i]); f->ev.pop_front(); q++; } w32(ARG32(3), q); return OK; }
        case 133: { auto f = acha<FilaEventos>(ARG32(0)); if (!f) return ESRCH_; f->ev.clear(); return OK; }
        case 134: { auto p = std::make_shared<Porta>(); p->tipo = ARG32(1); p->nome = ARG(2); if (p->tipo != 1 && p->tipo != 3) return EINVAL_; p->id = poe_objeto(C_PORTA, p); w32(ARG32(0), p->id); return OK; }
        case 135: { auto p = acha<Porta>(ARG32(0)); if (!p) return ESRCH_; if (p->f.lock()) return EISCONN_; tira_objeto(ARG32(0)); return OK; }
        case 136: case 140: { auto p = acha<Porta>(ARG32(0)); auto f = n == 136 ? acha<FilaEventos>(ARG32(1)) : fila_por_chave(ARG(1)); if (!p || !f) return ESRCH_; if (p->f.lock()) return EISCONN_; p->f = f; return OK; }
        case 137: { auto p = acha<Porta>(ARG32(0)); if (!p) return ESRCH_; if (!p->f.lock()) return ENOTCONN_; p->f.reset(); return OK; }
        case 138: { auto p = acha<Porta>(ARG32(0)); if (!p) return ESRCH_; auto f = p->f.lock(); if (!f) return ENOTCONN_; return manda_evento(*f, p->nome ? p->nome : 0x0100050000000000ull | p->id, ARG(1), ARG(2), ARG(3)); }
        case 70: { auto x = std::make_shared<Timer>(); x->id = poe_objeto(C_TIMER, x); w32(ARG32(0), (u32)x->id); return OK; }
        case 71: { auto x = acha<Timer>(ARG32(0)); if (!x) return ESRCH_; if (x->f.lock()) return EISCONN_; x->vez++; tira_objeto(ARG32(0)); return OK; }
        case 72: { auto x = acha<Timer>(ARG32(0)); if (!x) return ESRCH_; u32 p = ARG32(1); w64(p, x->inicio); w64(p + 8, x->periodo); w32(p + 16, x->rodando ? 1 : 0); return OK; }
        case 73: {
            auto x = acha<Timer>(ARG32(0)); if (!x) return ESRCH_; if (x->rodando) return EBUSY_; if (!x->f.lock()) return ENOTCONN_;
            u64 base = ARG(1), per = ARG(2); if (per && per < 100) return EINVAL_; if (!base && !per) return EINVAL_;
            u32 v = ++x->vez; x->rodando = true; u64 a = agora_us(); u64 prox = base > a ? base : a + per; x->inicio = base; x->periodo = per;
            std::thread([x, v, prox, per]() mutable {
                for (;;) {
                    while (!parando && x->vez == v) { u64 a = agora_us(); if (a >= prox) break; usleep((useconds_t)std::min<u64>(prox - a, 20000)); }
                    if (parando) return;
                    Tranca k2(K); if (x->vez != v) return; auto f = x->f.lock(); if (!f) return;
                    manda_evento(*f, x->nome ? x->nome : x->id, x->d1, x->d2, prox); if (!per) { x->rodando = false; return; } prox += per;
                }
            }).detach();
            return OK;
        }
        case 74: { auto x = acha<Timer>(ARG32(0)); if (!x) return ESRCH_; x->vez++; x->rodando = false; return OK; }
        case 75: { auto x = acha<Timer>(ARG32(0)); auto f = acha<FilaEventos>(ARG32(1)); if (!x || !f) return ESRCH_; if (x->f.lock()) return EISCONN_; x->f = f; x->nome = ARG(2); x->d1 = ARG(3); x->d2 = ARG(4); return OK; }
        case 76: { auto x = acha<Timer>(ARG32(0)); if (!x) return ESRCH_; if (!x->f.lock()) return ENOTCONN_; x->vez++; x->rodando = false; x->f.reset(); return OK; }
    }
    return ENOSYS_;
}

// ---- arquivos ----
struct Aberto { int fd = -1; DIR* d = nullptr; std::string real; };
static std::map<u32, Aberto> abertos;
static u32 erro_host() {
    switch (errno) { case ENOENT: return ENOENT_; case EEXIST: return EEXIST_; case EISDIR: return EISDIR_; case ENOTDIR: return ENOTDIR_; case ENOTEMPTY: return ENOTEMPTY_; case EACCES: case EPERM: return EPERM_; case EINVAL: return EINVAL_; default: return 0x8001002B; }
}
std::string caminho_real(const std::string& p0) {
    std::string p = p0; std::vector<std::string> partes; std::string at;
    if (p.empty() || p[0] != '/') p = "/app_home/" + p;
    for (char ch : p + "/") { if (ch == '/') { if (at == "..") { if (partes.size() > 1) partes.pop_back(); } else if (!at.empty() && at != ".") partes.push_back(at); at.clear(); } else at += ch; }
    if (partes.empty()) return "";
    std::string base; const std::string& r = partes[0];
    if (r == "app_home" || r == "host_root" || r == "dev_bdvd") base = P.pasta_real;
    else if (r == "dev_hdd0" || r == "dev_hdd1" || r == "dev_usb000" || r == "dev_usb" || r == "dev_usb001") { base = P.dados + "/" + (r == "dev_usb" ? "dev_usb000" : r); mkdir(base.c_str(), 0775); }
    else return "";
    for (size_t i = 1; i < partes.size(); i++) base += "/" + partes[i];
    return base;
}
static void escreve_stat(u32 p, const struct stat& s) {
    w32(p, s.st_mode & 0170777); w32(p + 4, 0); w32(p + 8, 0); w64(p + 12, s.st_atime); w64(p + 20, s.st_mtime); w64(p + 28, s.st_ctime); w64(p + 36, s.st_size); w64(p + 44, 512);
}
static u32 livre_fd() { u32 i = 3; while (abertos.count(i)) i++; return i; }
u32 sys_arquivos(Ppu& c, u32 n) {
    auto fd = [&](u32 id) -> Aberto* { auto i = abertos.find(id); return i == abertos.end() ? nullptr : &i->second; };
    auto cam = [&](int i) { return caminho_real(le_texto(ARG32(i), 1056)); };
    struct stat s;
    switch (n) {
        case 801: {
            std::string r = cam(0); u32 f = ARG32(1); DETALHE("abrir %s -> %s (%o)", le_texto(ARG32(0)).c_str(), r.c_str(), f);
            if (r.empty()) return ENOENT_;
            int h = f & 3; if (f & 0100) h |= O_CREAT; if (f & 0200) h |= O_EXCL; if (f & 01000) h |= O_TRUNC; if (f & 02000) h |= O_APPEND;
            int d = open(r.c_str(), h | O_CLOEXEC, 0664); if (d < 0) return erro_host();
            if (!fstat(d, &s) && S_ISDIR(s.st_mode)) { close(d); return EISDIR_; }
            u32 id = livre_fd(); abertos[id] = {d, nullptr, r}; w32(ARG32(2), id); return OK;
        }
        case 802: case 803: {
            Aberto* a = fd(ARG32(0)); if (!a || a->fd < 0) { if (n == 803 && ARG32(0) < 3) { std::string t((char*)M + ARG32(1), ARG32(2)); if (ao_escrever) ao_escrever(t); w64(ARG32(3), t.size()); return OK; } return EBADF_; }
            ssize_t q = n == 802 ? read(a->fd, M + ARG32(1), ARG(2)) : write(a->fd, M + ARG32(1), ARG(2)); if (q < 0) return erro_host();
            if (ARG32(3)) w64(ARG32(3), q); return OK;
        }
        case 804: { Aberto* a = fd(ARG32(0)); if (!a || a->fd < 0) return EBADF_; close(a->fd); abertos.erase(ARG32(0)); return OK; }
        case 805: { std::string r = cam(0); if (r.empty()) return ENOENT_; DIR* d = opendir(r.c_str()); if (!d) return erro_host(); u32 id = livre_fd(); abertos[id] = {-1, d, r}; w32(ARG32(1), id); return OK; }
        case 806: {
            Aberto* a = fd(ARG32(0)); if (!a || !a->d) return EBADF_; dirent* e = readdir(a->d); u32 p = ARG32(1); if (!e) { w64(ARG32(2), 0); return OK; }
            u32 l = std::min<u32>(strlen(e->d_name), 255); bool dir = e->d_type == DT_DIR; if (e->d_type == DT_UNKNOWN) dir = !stat((a->real + "/" + e->d_name).c_str(), &s) && S_ISDIR(s.st_mode);
            memset(M + p, 0, 258); w8(p, dir ? 1 : 2); w8(p + 1, l); memcpy(M + p + 2, e->d_name, l); w64(ARG32(2), 258); return OK;
        }
        case 807: { Aberto* a = fd(ARG32(0)); if (!a || !a->d) return EBADF_; closedir(a->d); abertos.erase(ARG32(0)); return OK; }
        case 808: { std::string r = cam(0); if (r.empty()) return ENOENT_; if (stat(r.c_str(), &s)) return erro_host(); escreve_stat(ARG32(1), s); return OK; }
        case 809: { Aberto* a = fd(ARG32(0)); if (!a || a->fd < 0) return EBADF_; fstat(a->fd, &s); escreve_stat(ARG32(1), s); return OK; }
        case 811: { std::string r = cam(0); return r.empty() ? ENOENT_ : mkdir(r.c_str(), 0775) ? erro_host() : (u32)OK; }
        case 812: { std::string a = cam(0), b = cam(1); return a.empty() || b.empty() ? ENOENT_ : rename(a.c_str(), b.c_str()) ? erro_host() : (u32)OK; }
        case 813: { std::string r = cam(0); return r.empty() ? ENOENT_ : rmdir(r.c_str()) ? erro_host() : (u32)OK; }
        case 814: { std::string r = cam(0); return r.empty() ? ENOENT_ : unlink(r.c_str()) ? erro_host() : (u32)OK; }
        case 815: { std::string r = cam(0); utimbuf u{(time_t)r64(ARG32(1)), (time_t)r64(ARG32(1) + 8)}; return r.empty() ? ENOENT_ : utime(r.c_str(), &u) ? erro_host() : (u32)OK; }
        case 818: { Aberto* a = fd(ARG32(0)); if (!a || a->fd < 0) return EBADF_; if (ARG32(2) > 2) return EINVAL_; off_t p = lseek(a->fd, (s64)ARG(1), (int)ARG32(2)); if (p < 0) return EINVAL_; w64(ARG32(3), p); return OK; }
        case 820: { Aberto* a = fd(ARG32(0)); if (!a || a->fd < 0) return EBADF_; fsync(a->fd); return OK; }
        case 831: { std::string r = cam(0); return r.empty() ? ENOENT_ : truncate(r.c_str(), ARG(1)) ? erro_host() : (u32)OK; }
        case 832: { Aberto* a = fd(ARG32(0)); if (!a || a->fd < 0) return EBADF_; return ftruncate(a->fd, ARG(1)) ? erro_host() : (u32)OK; }
        case 834: case 835: return OK;
        case 840: { w64(ARG32(1), 16ull << 30); w64(ARG32(2), 8ull << 30); return OK; }
    }
    return ENOSYS_;
}

// ---- entrada das chamadas ----
void lv2_chama(Ppu& c) {
    u32 n = (u32)c.gpr[11], r = ENOSYS_;
    DETALHE("%s: sc %u (%llx, %llx, %llx, %llx) lr=%llx", c.t->nome.c_str(), n, (unsigned long long)ARG(0), (unsigned long long)ARG(1), (unsigned long long)ARG(2), (unsigned long long)ARG(3), (unsigned long long)c.lr);
    switch (n) {
        case 1: r = 0x1000500; break;
        case 18: r = 0x1000300; break;
        case 22: throw FimProcesso{(int)ARG32(0)};
        case 12: { Tranca k(K); u32 q = 0; for (auto& [id, o] : objetos) q += id >> 24 == ARG32(0); w32(ARG32(1), q); r = OK; break; }
        case 25: w32(ARG32(1), P.sdk); r = OK; break;
        case 141: cochila(ARG(0)); r = OK; break;
        case 142: cochila(ARG(0) * 1000000); r = OK; break;
        case 145: { timespec t; clock_gettime(CLOCK_REALTIME, &t); w64(ARG32(0), t.tv_sec); w64(ARG32(1), t.tv_nsec); r = OK; break; }
        case 144: w32(ARG32(0), 0); w32(ARG32(1), 0); r = OK; break;
        case 147: c.gpr[3] = FREQ_TB; return;
        case 402: w32(ARG32(3), 0); r = OK; break;
        case 403: { std::string t((char*)M + ARG32(1), ARG32(2)); if (ao_escrever) ao_escrever(t); if (ARG32(3)) w32(ARG32(3), (u32)t.size()); r = OK; break; }
        default: {
            if (n >= 150 && n <= 260) { lv2_spu(c, n); return; }
            Tranca k(K);
            if (n >= 41 && n <= 57) r = sys_thread(c, n, k);
            else if ((n >= 90 && n <= 94) || (n >= 100 && n <= 114) || (n >= 120 && n <= 127)) r = sys_travas(c, n, k);
            else if ((n >= 70 && n <= 87) || n == 118 || (n >= 128 && n <= 140)) r = sys_eventos(c, n, k);
            else if (n >= 324 && n <= 370) r = sys_memoria(c, n);
            else if (n >= 801 && n <= 840) r = sys_arquivos(c, n);
        }
    }
    if (r == ENOSYS_) AVISO("chamada de sistema %u ainda não existe no motor", n);
    ret(c, r);
}

// ---- mutex leve e condição leve (vivem na memória do programa; o motor cuida da espera) ----
struct Leve { FilaT fila; u32 protocolo = 2; };
static std::map<u32, Leve> leves, leves_cond;
constexpr u32 LIVRE = 0xFFFFFFFF, MORTO = 0xFFFFFFFE;
static u32 leve_trava(Tranca& k, u32 a, Thread* t, u64 us, bool tenta) {
    u32 dono = r32(a), rec = r32(a + 8) & 0x10;
    if (dono == t->id) { if (!rec) return EDEADLK_; w32(a + 12, r32(a + 12) + 1); return OK; }
    if (dono == MORTO) return EINVAL_;
    if (dono == LIVRE || dono == 0) { w32(a, t->id); w32(a + 12, 1); return OK; }
    if (tenta) return EBUSY_;
    w32(a + 4, r32(a + 4) + 1); u32 r = dorme(k, t, leves[a].fila, us); w32(a + 4, r32(a + 4) - 1); return r;
}
static void leve_passa(u32 a) { Thread* p = acorda(leves[a].fila, r32(a + 8) & 15); w32(a, p ? p->id : LIVRE); w32(a + 12, p ? 1 : 0); }
static u32 leve_solta(u32 a, Thread* t) {
    if (r32(a) != t->id) return EPERM_;
    u32 q = r32(a + 12); if (q > 1) { w32(a + 12, q - 1); return OK; }
    leve_passa(a); return OK;
}
std::shared_ptr<FilaEventos> acha_fila(u64 chave) { for (auto& [id, o] : objetos) if (auto f = std::dynamic_pointer_cast<FilaEventos>(o); f && f->viva && f->chave == chave) return f; return nullptr; }
u32 cria_fila(u64 chave, u32 cabe) { auto f = std::make_shared<FilaEventos>(); f->cabe = cabe; f->chave = chave; f->id = poe_objeto(C_FILA, f); return f->id; }
#define H(lib, nid, nome, ...) hle_registra(lib, nid, nome, [](Ppu& c) { __VA_ARGS__ })
static u32 saida1 = 0, saida2 = 0;
void hle_sistema() {
    const char* L = "sysPrxForUser";
    H(L, 0x2f85c0ef, "sys_lwmutex_create", Tranca k(K); u32 a = ARG32(0), at = ARG32(1); u32 p = r32(at), rec = r32(at + 4); if (!prot_ok(p) && p != 4) return ret(c, EINVAL_); if (rec != 0x10 && rec != 0x20) return ret(c, EINVAL_);
      w32(a, LIVRE); w32(a + 4, 0); w32(a + 8, p | rec); w32(a + 12, 0); w32(a + 16, 0x95000000 | (a >> 4 & 0xFFFFFF)); w32(a + 20, 0); leves[a] = {}; ret(c, OK););
    H(L, 0xc3476d0c, "sys_lwmutex_destroy", Tranca k(K); u32 a = ARG32(0); if (r32(a) == MORTO) return ret(c, EINVAL_); if (r32(a) != LIVRE) return ret(c, EBUSY_); w32(a, MORTO); leves.erase(a); ret(c, OK););
    H(L, 0x1573dc3f, "sys_lwmutex_lock", Tranca k(K); ret(c, leve_trava(k, ARG32(0), c.t, ARG(1), false)););
    H(L, 0xaeb78725, "sys_lwmutex_trylock", Tranca k(K); ret(c, leve_trava(k, ARG32(0), c.t, 0, true)););
    H(L, 0x1bc200f4, "sys_lwmutex_unlock", Tranca k(K); ret(c, leve_solta(ARG32(0), c.t)););
    H(L, 0xda0eb71a, "sys_lwcond_create", Tranca k(K); w32(ARG32(0), ARG32(1)); w32(ARG32(0) + 4, 0x97000000 | (ARG32(0) >> 3 & 0xFFFFFF)); leves_cond[ARG32(0)] = {}; ret(c, OK););
    H(L, 0x1c9a942c, "sys_lwcond_destroy", Tranca k(K); if (!leves_cond[ARG32(0)].fila.empty()) return ret(c, EBUSY_); leves_cond.erase(ARG32(0)); ret(c, OK););
    H(L, 0x2a6d9d51, "sys_lwcond_wait", Tranca k(K); u32 a = ARG32(0), m = r32(a); Thread* t = c.t; if (r32(m) != t->id) return ret(c, EPERM_);
      u32 q = r32(m + 12); u64 us = ARG(1); leve_passa(m); u32 r = dorme(k, t, leves_cond[a].fila, us); u32 d = r32(m);
      if (d != LIVRE && d != t->id) { w32(m + 4, r32(m + 4) + 1); dorme(k, t, leves[m].fila, 0); w32(m + 4, r32(m + 4) - 1); }
      w32(m, t->id); w32(m + 12, q); ret(c, r););
    H(L, 0xef87a695, "sys_lwcond_signal", Tranca k(K); acorda(leves_cond[ARG32(0)].fila, r32(r32(ARG32(0)) + 8) & 15); ret(c, OK););
    H(L, 0xe9a1bd84, "sys_lwcond_signal_all", Tranca k(K); acorda_todas(leves_cond[ARG32(0)].fila, OK); ret(c, OK););
    H(L, 0x52aadadf, "sys_lwcond_signal_to", Tranca k(K); auto& f = leves_cond[ARG32(0)].fila; Thread* q = acha_thread(ARG32(1)); auto i = std::find(f.begin(), f.end(), q); if (i == f.end()) return ret(c, EPERM_); f.erase(i); q->acordada = true; q->resultado = OK; q->cv.notify_all(); ret(c, OK););
    H(L, 0x8c2bb498, "sys_spinlock_initialize", aw32(ARG32(0), 0););
    H(L, 0xa285139d, "sys_spinlock_lock", u32 a = ARG32(0); for (;;) { u32 e = 0; if (__atomic_compare_exchange_n((u32*)(M + a), &e, sw(0xABADCAFEu), false, __ATOMIC_ACQ_REL, __ATOMIC_ACQUIRE)) break; if (parando) throw SaiThread{0}; std::this_thread::yield(); });
    H(L, 0x722a0254, "sys_spinlock_trylock", u32 e = 0; ret(c, __atomic_compare_exchange_n((u32*)(M + ARG32(0)), &e, sw(0xABADCAFEu), false, __ATOMIC_ACQ_REL, __ATOMIC_ACQUIRE) ? (u32)OK : EBUSY_););
    H(L, 0x5267cb35, "sys_spinlock_unlock", aw32(ARG32(0), 0););
    // threads
    H(L, 0x744680a2, "sys_initialize_tls", if (!c.gpr[13]) { Tranca k(K); P.tls_end = ARG32(1); P.tls_arq = ARG32(2); P.tls_mem = ARG32(3); c.gpr[13] = novo_tls(); c.t->tls = (u32)c.gpr[13]; });
    H(L, 0x24a1ea07, "sys_ppu_thread_create", Tranca k(K); s32 pr = ARG32(3); u32 op = ARG32(5); if (pr < 0 || pr > 3071) return ret(c, EINVAL_); if ((op & 3) == 3) return ret(c, EPERM_);
      Thread* t = cria_thread(ARG32(1), ARG(2), pr, ARG32(4), op, ARG32(6) ? le_texto(ARG32(6), 28) : "", novo_tls()); if (!t) return ret(c, ENOMEM_); w64(ARG32(0), t->id); if (!(op & 2)) inicia_thread(t); ret(c, OK););
    H(L, 0xaff080a4, "sys_ppu_thread_exit", throw SaiThread{ARG(0)};);
    H(L, 0x350d454e, "sys_ppu_thread_get_id", w64(ARG32(0), c.t->id); ret(c, OK););
    H(L, 0xa3e3be68, "sys_ppu_thread_once", { Tranca k(K); if (r32(ARG32(0)) == 1) return; w32(ARG32(0), 1); } ppu_chama(c, ARG32(1), {}););
    H(L, 0x3dd4a957, "sys_ppu_thread_register_atexit", ret(c, OK);); H(L, 0xac6fc404, "sys_ppu_thread_unregister_atexit", ret(c, OK););
    H(L, 0x8461e528, "sys_time_get_system_time", c.gpr[3] = base_de_tempo() * 10 / (FREQ_TB / 100000););
    H(L, 0x71a8472a, "sys_get_random_number", for (u32 i = 0; i < ARG32(1); i++) w8(ARG32(0) + i, rand() >> 7); ret(c, OK););
    H(L, 0xe6f2c1e7, "sys_process_exit", throw FimProcesso{(int)ARG32(0)};);
    H(L, 0x4f7172c9, "sys_process_is_stack", c.gpr[3] = ARG32(0) >> 28 == 0xD;);
    // o programa deixa registradas as rotinas que fecham os arquivos dele antes de sair
    H(L, 0x2c847572, "sys_process_atexitspawn", saida1 = ARG32(0); ret(c, OK););
    H(L, 0x96328741, "sys_process_at_Exitspawn", saida2 = ARG32(0); ret(c, OK););
    static auto sai = [](Ppu& c) {
        if (ARG32(0)) AVISO("o programa pediu para abrir %s", le_texto(ARG32(0)).c_str());
        u32 a = saida1, b = saida2; saida1 = saida2 = 0; if (a) ppu_chama(c, a, {}); if (b) ppu_chama(c, b, {});
        throw FimProcesso{0};
    };
    H(L, 0xfc52a7a9, "sys_game_process_exitspawn", sai(c);); H(L, 0x67f9fedb, "sys_game_process_exitspawn2", sai(c);); H(L, 0xa2c7ba64, "sys_prx_exitspawn_with_level", saida1 = saida2 = 0; ret(c, OK););
    H(L, 0x9f18429d, "sys_prx_start_module", ret(c, OK);); H(L, 0x26090058, "sys_prx_load_module", ret(c, ENOENT_););
    H(L, 0x42b23552, "sys_prx_register_library", ret(c, OK););
    // memória partilhada
    H(L, 0xb257540b, "sys_mmapper_allocate_memory", Tranca k(K); u32 id = ARG32(2); c.gpr[6] = id; c.gpr[5] = ARG(1); c.gpr[4] = ARG(0); c.gpr[3] = 0; ret(c, sys_memoria(c, 332)););
    H(L, 0x409ad939, "sys_mmapper_free_memory", Tranca k(K); ret(c, sys_memoria(c, 329)););
    H(L, 0xdc578057, "sys_mmapper_map_memory", Tranca k(K); ret(c, sys_memoria(c, 334)););
    H(L, 0x4643ba6e, "sys_mmapper_unmap_memory", Tranca k(K); ret(c, sys_memoria(c, 335)););
    // texto e memória
    H(L, 0x68b9b011, "memset", memset(M + ARG32(0), (int)ARG(1), ARG32(2));); H(L, 0x6bf66ea7, "memcpy", memcpy(M + ARG32(0), M + ARG32(1), ARG32(2)););
    H(L, 0x27427742, "memmove", memmove(M + ARG32(0), M + ARG32(1), ARG32(2));); H(L, 0xfb5db080, "memcmp", c.gpr[3] = (s64)memcmp(M + ARG32(0), M + ARG32(1), ARG32(2)););
    H(L, 0x2d36462b, "strlen", c.gpr[3] = strlen((char*)M + ARG32(0));); H(L, 0x99c88692, "strcpy", strcpy((char*)M + ARG32(0), (char*)M + ARG32(1)););
    H(L, 0xd3039d4d, "strncpy", strncpy((char*)M + ARG32(0), (char*)M + ARG32(1), ARG32(2));); H(L, 0x459b4393, "strcmp", c.gpr[3] = (s64)strcmp((char*)M + ARG32(0), (char*)M + ARG32(1)););
    H(L, 0x04e83d2c, "strncmp", c.gpr[3] = (s64)strncmp((char*)M + ARG32(0), (char*)M + ARG32(1), ARG32(2)););
    H(L, 0xf57e1d6f, "console_write", if (ao_escrever) ao_escrever(std::string((char*)M + ARG32(0), ARG32(1))); ret(c, OK);); H(L, 0xe66bac36, "console_putc", if (ao_escrever) ao_escrever(std::string(1, (char)ARG32(0))););
    // arquivos: a mesma coisa que as chamadas de sistema, na mesma ordem de argumentos
    const char* F = "sys_fs";
#define FS(nid, nome, num) H(F, nid, nome, Tranca k(K); extern u32 sys_arquivos(Ppu&, u32); ret(c, sys_arquivos(c, num)););
    FS(0x718BF5F8, "cellFsOpen", 801) FS(0x2CB51F0D, "cellFsClose", 804) FS(0x4D5FF8E2, "cellFsRead", 802) FS(0xECDCF2AB, "cellFsWrite", 803)
    FS(0xA397D042, "cellFsLseek", 818) FS(0x7DE6DCED, "cellFsStat", 808) FS(0xEF3EFA34, "cellFsFstat", 809) FS(0x99406D0B, "cellFsChmod", 834) FS(0xBA901FE6, "cellFsMkdir", 811)
    FS(0x2796FDF3, "cellFsRmdir", 813) FS(0x7F4677A8, "cellFsUnlink", 814) FS(0x3F61245C, "cellFsOpendir", 805) FS(0xFF42DCC3, "cellFsClosedir", 807) FS(0x5C74903D, "cellFsReaddir", 806)
    H(F, 0xAA3B4BCD, "cellFsGetFreeSize", w32(ARG32(1), 4096); w64(ARG32(2), 2u << 20); ret(c, OK););
}

// ---- processo ----
void video_para(); void util_para();
int roda_programa(const std::string& arquivo, const std::string& dados) {
    if (!M) {
        // Outros 4 GB fechados logo depois: um endereço mais um tamanho nunca alcança a memória do app
        M = (u8*)mmap(nullptr, 0x200010000ull, PROT_NONE, MAP_PRIVATE | MAP_ANONYMOUS | MAP_NORESERVE, -1, 0);
        if (M == MAP_FAILED || mprotect(M, 0x100010000ull, PROT_READ | PROT_WRITE)) { M = nullptr; ultimo_erro = "sem espaço de endereços para a memória do console"; return -1; }
        mprotect(M, 0x10000, PROT_NONE);
    }
    P = {}; P.dados = dados; P.caminho_real = arquivo; P.pasta_real = arquivo.substr(0, arquivo.find_last_of('/'));
    ppu_inicia(); usadas[0] = 0x10000; hle_monta();
    try { carrega_programa(arquivo); } catch (Falha& f) { ultimo_erro = f.texto; return -1; }
    Thread* t;
    {
        Tranca k(K);
        t = cria_thread(P.entrada, 0, P.prio, P.pilha, 0, "principal", 0); if (!t) { ultimo_erro = "sem memória para a pilha"; return -1; }
        Ppu& c = t->c; std::string nome = "/app_home/" + arquivo.substr(arquivo.find_last_of('/') + 1);
        u32 topo = t->pilha + t->tam_pilha, s = topo - 0x100 - ((nome.size() + 16) & ~15u); memcpy(M + s, nome.c_str(), nome.size() + 1);
        u32 v = s - 0x20; w64(v, s); w64(v + 8, 0); w64(v + 16, 0);
        c.gpr[1] = v - 0x70 - 0x10; c.gpr[3] = 1; c.gpr[4] = v; c.gpr[5] = v + 16; c.gpr[6] = 0; c.gpr[7] = t->id;
        c.gpr[8] = P.tls_end; c.gpr[9] = P.tls_arq; c.gpr[10] = P.tls_mem; c.gpr[11] = P.entrada; c.gpr[12] = P.pagina; c.gpr[13] = 0;
        inicia_thread(t);
    }
    {   // o processo acaba quando a thread principal volta ou alguém pede a saída
        Tranca k(K); t->fim.wait(k, [&] { return t->acabou || parando.load(); });
    }
    if (!parando) para_tudo();
    espera_threads(); video_para(); util_para();
    for (auto& [id, a] : abertos) { if (a.fd >= 0) close(a.fd); if (a.d) closedir(a.d); }
    return codigo_saida;
}
void registra(const char* fmt, ...) {
    char s[4096]; va_list l; va_start(l, fmt); vsnprintf(s, sizeof s, fmt, l); va_end(l);
#ifdef __ANDROID__
    extern void registra_android(const char*); registra_android(s);
#else
    fprintf(stderr, "[forja] %s\n", s);
#endif
}
