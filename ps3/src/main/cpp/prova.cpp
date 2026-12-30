// Roda um programa sem tela, no computador: serve às provas do motor.
#include "sistema.h"
#include <cstdlib>
int main(int n, char** v) {
    if (n < 2) { fprintf(stderr, "uso: prova programa.elf [pasta de dados]\n"); return 2; }
    if (getenv("REGISTRO")) nivel_registro = atoi(getenv("REGISTRO"));
    char* real = realpath(v[1], nullptr); if (!real) { perror(v[1]); return 2; }
    ao_escrever = [](const std::string& s) { fwrite(s.data(), 1, s.size(), stdout); };
    int r = roda_programa(real, n > 2 ? v[2] : "/tmp");
    fflush(stdout);
    if (!ultimo_erro.empty()) { fprintf(stderr, "erro: %s\n", ultimo_erro.c_str()); _exit(1); }
    _exit(r & 255);
}
