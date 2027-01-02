// SPDX-License-Identifier: GPL-3.0-or-later
// Só no motor de gravação (perfil-leve.yml), nunca no app que se entrega: de 20 em 20 segundos guarda o que o motor mais usou, para ele ser compilado de novo sob medida.
// Nenhum dado do jogo ou da pessoa vai no arquivo: são só contadores de quantas vezes cada trecho do motor rodou.
#include <android/log.h>
#include <pthread.h>
#include <stdio.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>

extern void __llvm_profile_set_filename(const char *);
extern int __llvm_profile_write_file(void);
#define PASTA "/storage/emulated/0/Forja/Perfil do motor"

static void *grava(void *x) {
    char nome[2][160];
    long t = (long) time(0);
    for (int i = 0; i < 2; i++) snprintf(nome[i], sizeof nome[i], PASTA "/motor-%ld-%c.profraw", t, 'a' + i);
    mkdir(PASTA, 0775);
    for (int n = 0;; n++) {   // dois arquivos, um de cada vez: se o Android fechar o jogo no meio de uma escrita, o outro está inteiro
        sleep(20);
        __llvm_profile_set_filename(nome[n & 1]);
        int r = __llvm_profile_write_file();
        if (n < 3 || r) __android_log_print(ANDROID_LOG_INFO, "Forja", "perfil do motor: %s (%d)", nome[n & 1], r);
    }
    return x;
}
__attribute__((constructor)) static void comeca(void) { pthread_t p; if (!pthread_create(&p, 0, grava, 0)) pthread_detach(p); }
