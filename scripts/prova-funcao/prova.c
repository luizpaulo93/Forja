// SPDX-License-Identifier: GPL-3.0-or-later
// A parte nativa da função de mentira: roxo, verde com o dedo na tela, e uma faixa que anda
#include <android/native_window_jni.h>
#include <stdlib.h>
#include <stdint.h>

JNIEXPORT void JNICALL Java_app_forja_prova_Prova_pinta(JNIEnv *e, jclass c, jobject s, jint q, jboolean toque) {
    ANativeWindow *w = ANativeWindow_fromSurface(e, s); ANativeWindow_Buffer b;
    if (!w) return;
    ANativeWindow_setBuffersGeometry(w, 320, 180, WINDOW_FORMAT_RGBX_8888);
    if (!ANativeWindow_lock(w, &b, 0)) {
        for (int y = 0; y < b.height; y++) for (int x = 0; x < b.width; x++)
            ((uint32_t *)b.bits)[y * b.stride + x] = y > 150 && (x / 20) == (q / 4) % 16 ? 0xFFFFFFFF : toque ? 0xFF20B040 : 0xFFA02080;
        ANativeWindow_unlockAndPost(w);
    }
    ANativeWindow_release(w);
}
JNIEXPORT void JNICALL Java_app_forja_prova_Prova_trava(JNIEnv *e, jclass c) { abort(); }
