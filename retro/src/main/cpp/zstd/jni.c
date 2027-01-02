// SPDX-License-Identifier: GPL-3.0-or-later
// O zstd aos pedaços, para app.forja.funcao.Zstd: abrir um .nsz ou .xcz de vários GB sem o pôr na memória
#include <jni.h>
#include "zstddeclib.c"

JNIEXPORT jlong JNICALL Java_app_forja_funcao_Zstd_abre(JNIEnv *e, jclass c) {
    (void)e; (void)c;
    ZSTD_DCtx *d = ZSTD_createDCtx();
    if (d) ZSTD_DCtx_setParameter(d, ZSTD_d_windowLogMax, 27);   // 128 MB: o que o nsz usa no nível mais alto
    return (jlong)(intptr_t)d;
}
JNIEXPORT void JNICALL Java_app_forja_funcao_Zstd_solta(JNIEnv *e, jclass c, jlong z) { (void)e; (void)c; ZSTD_freeDCtx((ZSTD_DCtx *)(intptr_t)z); }
// Quem chama já conferiu os limites. Devolve o que leu nos 32 bits de cima e o que escreveu nos de baixo; -1: os dados não prestam
JNIEXPORT jlong JNICALL Java_app_forja_funcao_Zstd_passo(JNIEnv *e, jclass c, jlong z, jbyteArray in, jint de, jint n, jbyteArray out, jint para, jint cabe) {
    (void)c;
    char *i = (*e)->GetPrimitiveArrayCritical(e, in, 0), *o = i ? (*e)->GetPrimitiveArrayCritical(e, out, 0) : 0;
    jlong r = -1;
    if (o) {
        ZSTD_inBuffer a = {i + de, (size_t)n, 0}; ZSTD_outBuffer b = {o + para, (size_t)cabe, 0};
        if (!ZSTD_isError(ZSTD_decompressStream((ZSTD_DCtx *)(intptr_t)z, &b, &a))) r = (jlong)a.pos << 32 | (jlong)b.pos;
        (*e)->ReleasePrimitiveArrayCritical(e, out, o, 0);
    }
    if (i) (*e)->ReleasePrimitiveArrayCritical(e, in, i, JNI_ABORT);
    return r;
}
