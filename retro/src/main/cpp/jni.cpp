// SPDX-License-Identifier: GPL-3.0-or-later
// app.forja.retro.Motor: a linha do jogo. Cada quadro do núcleo sai num pulso da tela (AChoreographer) e o som acompanha (ressoa.h).
#include <aaudio/AAudio.h>
#include <android/choreographer.h>
#include <android/log.h>
#include <android/looper.h>
#include <android/native_window_jni.h>
#include <jni.h>
#include <sys/resource.h>
#include <sys/system_properties.h>
#include <unistd.h>
#include <condition_variable>
#include <cstdio>
#include <deque>
#include <thread>
#include "nucleo.h"
#include "ressoa.h"
#include "tela.h"

#define LOG(...) __android_log_print(ANDROID_LOG_INFO, "ForjaRetro", __VA_ARGS__)

namespace {
struct Motor {
    Nucleo nucleo; TelaGL tela; Ressoa som;
    std::thread linha;
    std::mutex trava; std::condition_variable feito;
    std::deque<std::function<void()>> fila;            // o que roda entre dois quadros
    std::atomic<bool> sai{false}, pausado{false};
    std::atomic<float> velocidade{1};                  // 1 normal, 0 sem limite
    std::atomic<ALooper*> laco{nullptr};
    Imagem imagem;
    ANativeWindow* janela = nullptr;
    AAudioStream* fluxo = nullptr;
    std::atomic<bool> somCaiu{false};
    bool mudoAcelerando = true;
    // medidas
    std::atomic<float> medeFps{0}, medeMs{0};
    int64_t salvo = 0, proximo = 0, periodo = 16666667, conta0 = 0; int contaN = 0; double contaMs = 0; bool pedido = false;

    void acorda() { if (ALooper* l = laco) ALooper_wake(l); }
    void poe(std::function<void()> f) { { std::lock_guard<std::mutex> t(trava); fila.push_back(std::move(f)); } acorda(); }
    void faz(std::function<void()> f) {                // e espera
        if (!linha.joinable()) { f(); return; }
        bool ok = false;
        poe([&] { f(); std::lock_guard<std::mutex> t(trava); ok = true; feito.notify_all(); });
        std::unique_lock<std::mutex> t(trava);
        feito.wait(t, [&] { return ok; });
    }

    static aaudio_data_callback_result_t toca(AAudioStream*, void* u, void* d, int32_t n) { static_cast<Motor*>(u)->som.tira(static_cast<float*>(d), n); return AAUDIO_CALLBACK_RESULT_CONTINUE; }
    static void caiu(AAudioStream*, void* u, aaudio_result_t) { static_cast<Motor*>(u)->somCaiu = true; }   // o fone saiu: a linha do jogo abre outro

    void abreSom() {
        fechaSom();
        AAudioStreamBuilder* b = nullptr;
        if (AAudio_createStreamBuilder(&b) != AAUDIO_OK) return;
        AAudioStreamBuilder_setFormat(b, AAUDIO_FORMAT_PCM_FLOAT);
        AAudioStreamBuilder_setChannelCount(b, 2);
        AAudioStreamBuilder_setPerformanceMode(b, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
        AAudioStreamBuilder_setUsage(b, AAUDIO_USAGE_GAME);
        AAudioStreamBuilder_setDataCallback(b, toca, this);
        AAudioStreamBuilder_setErrorCallback(b, caiu, this);
        aaudio_result_t r = AAudioStreamBuilder_openStream(b, &fluxo);
        AAudioStreamBuilder_delete(b);
        if (r != AAUDIO_OK) { fluxo = nullptr; LOG("som: %s", AAudio_convertResultToText(r)); return; }
        int taxa = AAudioStream_getSampleRate(fluxo), rajada = AAudioStream_getFramesPerBurst(fluxo);
        AAudioStream_setBufferSizeInFrames(fluxo, rajada * 2);
        som.sai = taxa; som.entra = nucleo.taxaDoSom();
        som.alvo = std::max(1400, (int) (nucleo.taxaDoSom() * 0.035) + rajada);
        som.limpa();
        AAudioStream_requestStart(fluxo);
        LOG("som: %d Hz, rajada %d", taxa, rajada);
    }
    void fechaSom() { if (fluxo) { AAudioStream_requestStop(fluxo); AAudioStream_close(fluxo); fluxo = nullptr; } somCaiu = false; }

    static int64_t agora() { timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec * 1000000000LL + t.tv_nsec; }

    static void pulso(int64_t t, void* u) { static_cast<Motor*>(u)->noPulso(t); }
    void pede() { if (!pedido) { pedido = true; AChoreographer_postFrameCallback64(AChoreographer_getInstance(), pulso, this); } }

    void noPulso(int64_t t) {
        pedido = false;
        if (sai || pausado || !tela.pronta()) return;
        pede();
        float v = velocidade;
        double fps = nucleo.quadrosPorSegundo();
        int64_t quadro = (int64_t) (1e9 / fps);
        // Uma tela de 60, 120 ou 180 Hz: o jogo segue a tela, e o som se ajusta (menos de 1% de diferença). Nas outras, o relógio do console manda
        double k = (double) quadro / periodo;
        int64_t inteiro = (int64_t) (k + .5) * periodo;
        if (inteiro > 0 && std::abs((double) inteiro / quadro - 1) < 0.012) quadro = inteiro;
        int roda = 0;
        if (v == 0) roda = -1;
        else {
            quadro = (int64_t) (quadro / v);
            if (t - proximo > 8 * quadro || proximo - t > 4 * quadro) proximo = t;     // voltou de uma pausa
            while (proximo <= t + periodo / 2 && roda < 8) { roda++; proximo += quadro; }
        }
        if (!roda) return;
        int64_t a = agora();
        bool rapido = v == 0 || v > 1.01f;
        nucleo.acelerando = rapido;
        if (roda < 0) { do { nucleo.roda(); roda--; contaN++; } while (agora() - a < periodo * 7 / 10); }
        else for (int i = 0; i < roda; i++) { nucleo.roda(); contaN++; }
        contaMs += (agora() - a) / 1e6;
        if (a - salvo > 20000000000LL) { if (salvo) nucleo.salva(); salvo = a; }   // de vinte em vinte segundos, o save do cartucho vai para o arquivo
        if (somCaiu) abreSom();
        tela.desenha(nucleo.quadro, nucleo.proporcao(), imagem);
        int64_t f = agora();
        if (!conta0) { conta0 = f; contaN = 0; contaMs = 0; }
        else if (f - conta0 >= 1000000000LL) { medeFps = (float) (contaN * 1e9 / (f - conta0)); medeMs = contaN ? (float) (contaMs / contaN) : 0; conta0 = f; contaN = 0; contaMs = 0; }
    }

    void corre() {
        setpriority(PRIO_PROCESS, gettid(), -8);
        pthread_setname_np(pthread_self(), "forja-jogo");
        laco = ALooper_prepare(0);
        nucleo.paraSom = [this](const int16_t* d, size_t n) { som.poe(d, n); };
        while (!sai) {
            for (;;) {
                std::function<void()> f;
                { std::lock_guard<std::mutex> t(trava); if (fila.empty()) break; f = std::move(fila.front()); fila.pop_front(); }
                f();
            }
            if (sai) break;
            if (!pausado && tela.pronta()) pede();
            ALooper_pollOnce(-1, nullptr, nullptr, nullptr);
        }
        fechaSom();
        nucleo.fecha();
        tela.fecha();
        laco = nullptr;
    }
};
Motor* m = nullptr;
std::string str(JNIEnv* e, jstring s) { if (!s) return ""; const char* c = e->GetStringUTFChars(s, nullptr); std::string r = c; e->ReleaseStringUTFChars(s, c); return r; }
}

#define F(tipo, nome) extern "C" JNIEXPORT tipo JNICALL Java_app_forja_retro_Motor_##nome

F(jstring, abre)(JNIEnv* e, jclass, jstring lib, jstring jogo, jstring sis, jstring saves, jobjectArray ops) {
    if (m) return e->NewStringUTF("já há um jogo aberto");
    m = new Motor;
    m->nucleo.diario = [](int n, const char* s) { __android_log_print(n >= RETRO_LOG_ERROR ? ANDROID_LOG_ERROR : ANDROID_LOG_INFO, "ForjaRetro", "%s", s); };
    for (int i = 0, n = ops ? e->GetArrayLength(ops) : 0; i + 1 < n; i += 2) {
        auto a = (jstring) e->GetObjectArrayElement(ops, i), b = (jstring) e->GetObjectArrayElement(ops, i + 1);
        m->nucleo.opcao(str(e, a), str(e, b)); e->DeleteLocalRef(a); e->DeleteLocalRef(b);
    }
    m->linha = std::thread([] { m->corre(); });
    std::string erro, l = str(e, lib), j = str(e, jogo), s = str(e, sis), v = str(e, saves);
    m->faz([&] { erro = m->nucleo.abre(l, j, s, v); if (erro.empty()) m->abreSom(); });
    return e->NewStringUTF(erro.c_str());
}
F(jstring, janela)(JNIEnv* e, jclass, jobject sup, jfloat hz) {
    if (!m) return nullptr;
    ANativeWindow* w = sup ? ANativeWindow_fromSurface(e, sup) : nullptr;
    std::string erro;
    m->faz([&] {
        if (hz > 1) m->periodo = (int64_t) (1e9 / hz);
        m->tela.fechaJanela();
        if (m->janela) ANativeWindow_release(m->janela);
        m->janela = w;
        if (w) { ANativeWindow_setFrameRate(w, (float) m->nucleo.quadrosPorSegundo(), ANATIVEWINDOW_FRAME_RATE_COMPATIBILITY_FIXED_SOURCE); erro = m->tela.abre(w); if (erro.empty()) m->tela.desenha(m->nucleo.quadro, m->nucleo.proporcao(), m->imagem); }
    });
    return e->NewStringUTF(erro.c_str());
}
F(void, taxaDaTela)(JNIEnv*, jclass, jfloat hz) { if (m && hz > 1) m->poe([hz] { m->periodo = (int64_t) (1e9 / hz); }); }
F(void, pausa)(JNIEnv*, jclass, jboolean p) {
    if (!m) return;
    m->faz([p] { m->pausado = p; m->proximo = 0; if (p) m->nucleo.salva(); m->conta0 = 0; if (p) { if (m->fluxo) AAudioStream_requestPause(m->fluxo); } else if (m->fluxo) { m->som.limpa(); AAudioStream_requestStart(m->fluxo); } else m->abreSom(); });
}
F(void, fecha)(JNIEnv*, jclass) {
    if (!m) return;
    m->poe([] { m->sai = true; });
    m->linha.join();
    if (m->janela) ANativeWindow_release(m->janela);
    delete m; m = nullptr;
}
F(void, botoes)(JNIEnv*, jclass, jint p, jint b) { if (m && p >= 0 && p < 5) m->nucleo.botoes[p] = (uint32_t) b; }
F(void, mouse)(JNIEnv*, jclass, jint dx, jint dy, jint b) { if (m) { m->nucleo.mouseX += dx; m->nucleo.mouseY += dy; m->nucleo.mouseB = b; } }
F(void, porta)(JNIEnv*, jclass, jint p, jint t) { if (m) m->poe([=] { m->nucleo.porta(p, t); }); }
F(void, opcao)(JNIEnv* e, jclass, jstring k, jstring v) { if (m) m->nucleo.opcao(str(e, k), str(e, v)); }
F(void, velocidade)(JNIEnv*, jclass, jfloat v) { if (m) m->poe([v] { m->velocidade = v; m->proximo = 0; }); }
F(void, volume)(JNIEnv*, jclass, jfloat v) { if (m) m->som.volume = v; }
F(void, reinicia)(JNIEnv*, jclass) { if (m) m->poe([] { m->nucleo.reinicia(); }); }
F(void, imagem)(JNIEnv*, jclass, jfloat prop, jint inteira, jint filtro, jint lados, jfloat corte, jfloat brilho, jfloat cor, jfloat linhas, jint alto) {
    if (m) m->poe([=] { m->imagem = {prop, inteira, filtro, lados, corte, brilho, cor, linhas, alto}; if (m->pausado && m->tela.pronta()) m->tela.desenha(m->nucleo.quadro, m->nucleo.proporcao(), m->imagem); });
}
F(void, trapacas)(JNIEnv* e, jclass, jobjectArray l) {
    if (!m) return;
    std::vector<std::string> v;
    for (int i = 0, n = l ? e->GetArrayLength(l) : 0; i < n; i++) { auto s = (jstring) e->GetObjectArrayElement(l, i); v.push_back(str(e, s)); e->DeleteLocalRef(s); }
    m->poe([v] { m->nucleo.trapacas(v); });
}
F(jbyteArray, estado)(JNIEnv* e, jclass) {
    if (!m) return nullptr;
    std::vector<uint8_t> v;
    m->faz([&] { v = m->nucleo.estado(); });
    if (v.empty()) return nullptr;
    jbyteArray a = e->NewByteArray((jsize) v.size());
    if (a) e->SetByteArrayRegion(a, 0, (jsize) v.size(), (const jbyte*) v.data());
    return a;
}
F(jboolean, volta)(JNIEnv* e, jclass, jbyteArray a) {
    if (!m || !a) return false;
    std::vector<uint8_t> v(e->GetArrayLength(a));
    e->GetByteArrayRegion(a, 0, (jsize) v.size(), (jbyte*) v.data());
    bool ok = false;
    m->faz([&] { ok = m->nucleo.volta(v); if (ok && m->pausado) { m->nucleo.roda(); m->tela.desenha(m->nucleo.quadro, m->nucleo.proporcao(), m->imagem); } });
    return ok;
}
// largura, altura e os pixels do último quadro
F(jintArray, foto)(JNIEnv* e, jclass) {
    if (!m) return nullptr;
    std::vector<jint> v;
    m->faz([&] { const Quadro& q = m->nucleo.quadro; v.reserve(q.px.size() + 2); v.push_back((jint) q.larg); v.push_back((jint) q.alt); for (uint32_t p : q.px) v.push_back((jint) ((p & 0xff00ff00u) | (p & 0xff) << 16 | (p >> 16 & 0xff))); });
    jintArray a = e->NewIntArray((jsize) v.size());
    if (a) e->SetIntArrayRegion(a, 0, (jsize) v.size(), v.data());
    return a;
}
// quadros por segundo, milissegundos por quadro, faltas de som, proporção, e onde o jogo está na tela
F(jfloatArray, medidas)(JNIEnv* e, jclass) {
    jfloat v[10] = {};
    if (m) { v[0] = m->medeFps; v[1] = m->medeMs; v[2] = (float) m->som.faltas.load(); v[3] = m->nucleo.proporcao(); for (int i = 0; i < 4; i++) v[4 + i] = m->tela.ret[i]; v[8] = (float) m->nucleo.quadrosPorSegundo(); v[9] = 1e9f / m->periodo; }
    jfloatArray a = e->NewFloatArray(10);
    e->SetFloatArrayRegion(a, 0, 10, v);
    return a;
}
