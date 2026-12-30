// Abre o programa: ELF, ou o invólucro SELF em claro dos programas livres.
#include "sistema.h"
#include <algorithm>
#include <unordered_map>

struct Entrada { const char* lib; u32 nid; const char* nome; FuncHle f; };
static std::vector<Entrada> tabela;
static std::unordered_map<u64, u32> por_nid;
static std::vector<u32> descritores;
static u64 chave(const char* lib, u32 nid) { u32 h = 2166136261u; for (; *lib; lib++) h = (h ^ (u8)*lib) * 16777619u; return (u64)h << 32 | nid; }
void hle_registra(const char* lib, u32 nid, const char* nome, FuncHle f) { por_nid[chave(lib, nid)] = tabela.size(); tabela.push_back({lib, nid, nome, f}); }
u32 hle_descritor(const char* lib, u32 nid) {
    auto i = por_nid.find(chave(lib, nid)); u32 n;
    if (i != por_nid.end()) n = i->second;
    else { char* l = strdup(lib); AVISO("falta no motor: %s 0x%08x", l, nid); n = tabela.size(); por_nid[chave(l, nid)] = n; tabela.push_back({l, nid, "?", nullptr}); }
    if (descritores.size() <= n) descritores.resize(n + 1);
    if (!descritores[n]) { u32 a = pega_dados(16); w32(a, a + 8); w32(a + 4, 0); w32(a + 8, 1u << 26 | n); w32(a + 12, 0x4E800020); descritores[n] = a; }
    return descritores[n];
}
void hle_chama(Ppu& c, u32 n) {
    Entrada& e = tabela.at(n);
    DETALHE("%s: %s (%llx, %llx, %llx, %llx) lr=%llx", c.t->nome.c_str(), e.nome, (unsigned long long)ARG(0), (unsigned long long)ARG(1), (unsigned long long)ARG(2), (unsigned long long)ARG(3), (unsigned long long)c.lr);
    if (e.f) e.f(c);
    else { AVISO("o programa chamou %s 0x%08x, que ainda não existe", e.lib, e.nid); ret(c, ENOSYS_); }
}
void hle_sistema(); void hle_video(); void hle_util(); void hle_spu();
void hle_monta() { static bool ja = false; if (ja) return; ja = true; hle_sistema(); hle_video(); hle_util(); hle_spu(); }

static u64 be(const u8* p, int n) { u64 v = 0; for (int i = 0; i < n; i++) v = v << 8 | p[i]; return v; }
void carrega_programa(const std::string& arquivo) {
    FILE* f = fopen(arquivo.c_str(), "rb"); if (!f) throw Falha{"não consegui abrir o arquivo"};
    std::vector<u8> b; fseek(f, 0, SEEK_END); long tam = ftell(f); rewind(f);
    if (tam < 64 || tam > 256 << 20) { fclose(f); throw Falha{"o arquivo não parece um programa de PS3"}; }
    b.resize(tam); if (fread(b.data(), 1, tam, f) != (size_t)tam) { fclose(f); throw Falha{"o arquivo não pôde ser lido até o fim"}; } fclose(f);
    size_t base = 0;
    std::vector<std::pair<u64, u64>> trechos;   // onde está cada segmento, no invólucro
    if (!memcmp(b.data(), "SCE\0", 4)) {
        // Só o invólucro marcado como de desenvolvimento (0x8000) vem em claro. O resto é protegido, e o motor não abre.
        if (be(&b[8], 2) != 0x8000) throw Falha{"este programa é protegido. O motor abre só programas livres (homebrew)"};
        u64 elf = be(&b[0x30], 8), info = be(&b[0x48], 8), dados = be(&b[0x10], 8); (void)dados;
        if (elf + 64 > b.size()) throw Falha{"o arquivo está incompleto"};
        base = elf; u32 n = be(&b[elf + 56], 2);
        for (u32 i = 0; i < n; i++) { size_t p = info + i * 32; if (p + 32 > b.size()) throw Falha{"o arquivo está incompleto"}; if (be(&b[p + 16], 4) == 2) throw Falha{"este programa está comprimido, e o motor ainda não abre esse tipo"}; trechos.push_back({be(&b[p], 8), be(&b[p + 8], 8)}); }
    }
    const u8* e = b.data() + base;
    if (memcmp(e, "\x7F" "ELF", 4) || e[4] != 2 || e[5] != 2 || be(e + 18, 2) != 21) throw Falha{"o arquivo não é um programa de PS3"};
    if (be(e + 16, 2) != 2) throw Falha{"este arquivo é uma biblioteca, não um programa"};
    P.entrada = (u32)be(e + 24, 8); u64 phoff = be(e + 32, 8); u32 n = be(e + 56, 2); u32 imp = 0, imp_fim = 0;
    Tranca k(K);
    for (u32 i = 0; i < n; i++) {
        if (base + phoff + (i + 1) * 56 > b.size()) throw Falha{"o arquivo está incompleto"};
        const u8* h = e + phoff + i * 56; u32 tipo = be(h, 4); u64 off = be(h + 8, 8), va = be(h + 16, 8), fz = be(h + 32, 8), mz = be(h + 40, 8);
        if (!trechos.empty()) off = trechos[i].first;
        if (tipo == 1 && mz) {
            if (off + fz > b.size() || va + mz > 0x18000000 || va < 0x10000 || fz > mz) throw Falha{"o programa usa endereços que o motor não aceita"};
            u32 ini = va & ~0xFFFFu, fim = (va + mz + 0xFFFF) & ~0xFFFFu; if (!mem_pega(fim - ini, 0x10000, ini, fim)) { /* divide página com outro segmento */ }
            memcpy(M + va, &b[off], fz); ppu_esquece((u32)va, (u32)mz);
        } else if (tipo == 7) { P.tls_end = va; P.tls_arq = fz; P.tls_mem = mz; }
        else if (tipo == 0x60000001 && fz >= 32) {
            if (r32(va + 4) == 0x13BCC5F6) {
                P.sdk = r32(va + 12); s32 pr = r32(va + 16); if (pr > 0 && pr < 3072) P.prio = pr;
                u32 s = r32(va + 20); static const u32 kb[] = {32, 64, 96, 128, 256, 512, 1024}; if (s >= 0x10 && s <= 0x70 && !(s & 15)) P.pilha = kb[s / 16 - 1] << 10; else if (s >= 0x10000) P.pilha = std::min<u32>(s, 0x100000);
                P.pagina = r32(va + 24) == 0x10000 ? 0x10000 : 0x100000;
            }
        } else if (tipo == 0x60000002 && fz >= 32 && r32(va + 4) == 0x1B434CEC) { imp = r32(va + 24); imp_fim = r32(va + 28); }
    }
    for (u32 a = imp; a < imp_fim;) {
        u32 t = r8(a); if (!t) t = 0x2C; u32 q = r16(a + 6); std::string lib = le_texto(r32(a + 16), 64); u32 nids = r32(a + 20), pos = r32(a + 24);
        for (u32 i = 0; i < q; i++) w32(pos + i * 4, hle_descritor(lib.c_str(), r32(nids + i * 4)));
        a += t;
    }
}
