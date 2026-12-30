// Roda um programa sem tela, no computador: serve às provas do motor.
#include "sistema.h"
#include "saida.h"
#include <cstdlib>
#include <unistd.h>
#include <thread>
int main(int n, char** v) {
    if (n < 2) { fprintf(stderr, "uso: prova programa.elf [pasta de dados]\n"); return 2; }
    if (getenv("REGISTRO")) nivel_registro = atoi(getenv("REGISTRO"));
    char* real = realpath(v[1], nullptr); if (!real) { perror(v[1]); return 2; }
    ao_escrever = [](const std::string& s) { fwrite(s.data(), 1, s.size(), stdout); };
    // FOTO=arquivo.ppm guarda o último quadro; QUADROS=n encerra depois de n quadros
    if (getenv("ALTURA")) escolhe_resolucao(atoi(getenv("ALTURA")));
    static std::vector<u32> ult; static u32 ul = 0, ua = 0; int lim = getenv("QUADROS") ? atoi(getenv("QUADROS")) : 0;
    ao_mostrar = [&](const u32* p, u32 l, u32 a) { ult.assign(p, p + (size_t)l * a); ul = l; ua = a; if (lim && (int)quadros_mostrados >= lim) { extern std::atomic<bool> parando; std::thread([] { para_tudo(); }).detach(); } };
    int r = roda_programa(real, n > 2 ? v[2] : "/tmp");
    if (getenv("FOTO") && ul) if (FILE* f = fopen(getenv("FOTO"), "wb")) { fprintf(f, "P6 %u %u 255\n", ul, ua); for (u32 v : ult) fwrite(&v, 1, 3, f); fclose(f); }
    fprintf(stderr, "quadros: %u\n", quadros_mostrados.load());
    fflush(stdout);
    if (!ultimo_erro.empty()) { fprintf(stderr, "erro: %s\n", ultimo_erro.c_str()); _exit(1); }
    _exit(r & 255);
}
