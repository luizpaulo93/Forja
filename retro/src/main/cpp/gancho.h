// SPDX-License-Identifier: GPL-3.0-or-later
// O núcleo do Nintendo 64 procura as funções do AHardwareBuffer no programa principal, e não na biblioteca delas. Onde o programa principal não as mostra, ele
// recebia nada e caía ao ler a imagem de volta da placa de vídeo. Aqui a busca dele passa a olhar também na libnativewindow.
#pragma once
#ifdef __ANDROID__
#include <dlfcn.h>
#include <elf.h>
#include <link.h>
#include <sys/mman.h>
#include <unistd.h>
#include <cstring>

namespace gancho {
inline void* procura(void* h, const char* n) {
    void* p = dlsym(h, n);
    if (!p && !strncmp(n, "AHardwareBuffer_", 16)) { static void* w = dlopen("libnativewindow.so", RTLD_NOW); if (w) p = dlsym(w, n); }
    return p;
}

/** Troca, na tabela de funções importadas de uma biblioteca já aberta, a dlsym pela de cima */
inline int poe(const char* lib) {
    struct Pedido { const char* lib; int trocas; } q{lib, 0};
    dl_iterate_phdr([](dl_phdr_info* i, size_t, void* d) -> int {
        auto q = static_cast<Pedido*>(d);
        const char* n = i->dlpi_name ? strrchr(i->dlpi_name, '/') : nullptr;
        if (strcmp(n ? n + 1 : i->dlpi_name ? i->dlpi_name : "", q->lib)) return 0;
        const ElfW(Dyn)* dyn = nullptr;
        for (int k = 0; k < i->dlpi_phnum; k++) if (i->dlpi_phdr[k].p_type == PT_DYNAMIC) dyn = reinterpret_cast<const ElfW(Dyn)*>(i->dlpi_addr + i->dlpi_phdr[k].p_vaddr);
        if (!dyn) return 1;
        const ElfW(Sym)* sim = nullptr; const char* nomes = nullptr; const ElfW(Rela)* rel = nullptr; size_t tam = 0;
        for (; dyn->d_tag != DT_NULL; dyn++) switch (dyn->d_tag) {
            case DT_SYMTAB: sim = reinterpret_cast<const ElfW(Sym)*>(i->dlpi_addr + dyn->d_un.d_ptr); break;
            case DT_STRTAB: nomes = reinterpret_cast<const char*>(i->dlpi_addr + dyn->d_un.d_ptr); break;
            case DT_JMPREL: rel = reinterpret_cast<const ElfW(Rela)*>(i->dlpi_addr + dyn->d_un.d_ptr); break;
            case DT_PLTRELSZ: tam = dyn->d_un.d_val / sizeof(ElfW(Rela)); break;
        }
        if (!sim || !nomes || !rel) return 1;
        const uintptr_t pagina = sysconf(_SC_PAGESIZE);
        for (size_t k = 0; k < tam; k++) if (!strcmp(nomes + sim[rel[k].r_info >> 32].st_name, "dlsym")) {
            auto onde = reinterpret_cast<void**>(i->dlpi_addr + rel[k].r_offset);
            void* folha = reinterpret_cast<void*>(reinterpret_cast<uintptr_t>(onde) & ~(pagina - 1));
            if (mprotect(folha, pagina, PROT_READ | PROT_WRITE)) continue;
            *onde = reinterpret_cast<void*>(&procura);
            mprotect(folha, pagina, PROT_READ);
            q->trocas++;
        }
        return 1;
    }, &q);
    return q.trocas;
}
}
#endif
