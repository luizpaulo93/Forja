// SPDX-License-Identifier: GPL-3.0-or-later
// app.forja.retro.Motor: a linha do jogo. Cada quadro do núcleo sai num pulso da tela (AChoreographer) e o som acompanha (ressoa.h).
#include <aaudio/AAudio.h>
#include <android/choreographer.h>
#include <android/log.h>
#include <android/looper.h>
#include <android/native_window_jni.h>
#include <jni.h>
#include <dlfcn.h>
#include <signal.h>
#include <sys/resource.h>
#include <ucontext.h>
#include <sys/system_properties.h>
#include <unistd.h>
#include <condition_variable>
#include <cstdio>
#include <deque>
#include <map>
#include <zlib.h>
#include <thread>
#include "nucleo.h"
#include "estica.h"
#include "ressoa.h"
#include "tela.h"

#define LOG(...) __android_log_print(ANDROID_LOG_INFO, "ForjaRetro", __VA_ARGS__)

// Quando o núcleo cai, o registro diz em que biblioteca e em que ponto dela foi, e a queda segue como o Android a trata
static struct sigaction quedaAntes;
static void onde(const char* que, uintptr_t p) { Dl_info d = {}; if (dladdr((void*) p, &d) && d.dli_fname) LOG("queda, %s: %s +0x%zx %s", que, d.dli_fname, (size_t) (p - (uintptr_t) d.dli_fbase), d.dli_sname ? d.dli_sname : ""); else LOG("queda, %s: 0x%zx", que, (size_t) p); }
static void queda(int n, siginfo_t* i, void* c) {
    LOG("queda: sinal %d, endereço %p", n, i->si_addr);
#ifdef __aarch64__
    auto& m = static_cast<ucontext_t*>(c)->uc_mcontext;
    onde("em", m.pc); onde("vinda de", m.regs[30]);
    uintptr_t f = m.regs[29];
    for (int k = 0; k < 12 && f > m.sp && f < m.sp + 0x100000 && !(f & 15); k++) { onde("antes", reinterpret_cast<uintptr_t*>(f)[1]); uintptr_t g = *reinterpret_cast<uintptr_t*>(f); if (g <= f) break; f = g; }
#endif
    sigaction(n, &quedaAntes, nullptr);
}
static void vigia() { struct sigaction s = {}; s.sa_sigaction = queda; s.sa_flags = SA_SIGINFO | SA_ONSTACK; sigaction(SIGSEGV, &s, &quedaAntes); }

namespace {
extern JavaVM* vm;
struct Motor {
    Nucleo nucleo; TelaGL tela; Ressoa som; SomDoJogo<Ressoa> doJogo{som};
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
    int rajadaDoSom = 240;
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
        rajadaDoSom = rajada;
        ritmoDoSom();
        AAudioStream_requestStart(fluxo);
        LOG("som: %d Hz, rajada %d", taxa, rajada);
    }
    void ritmoDoSom() { doJogo.prepara(nucleo.taxaDoSom(), velocidade, std::max(1400, (int) (nucleo.taxaDoSom() * 0.035) + rajadaDoSom)); }
    void fechaSom() { if (fluxo) { AAudioStream_requestStop(fluxo); AAudioStream_close(fluxo); fluxo = nullptr; } somCaiu = false; }

    static int64_t agora() { timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec * 1000000000LL + t.tv_nsec; }

    static void pulso(int64_t t, void* u) { static_cast<Motor*>(u)->noPulso(t); }
    void pede() { if (!pedido) { pedido = true; AChoreographer_postFrameCallback64(AChoreographer_getInstance(), pulso, this); } }

    /** Na velocidade normal a tela procura a taxa do console; nas outras não há uma que sirva, e ela fica na que está */
    void ritmoDaTela() { if (janela) ANativeWindow_setFrameRate(janela, velocidade == 1 ? (float) nucleo.quadrosPorSegundo() : 0, ANATIVEWINDOW_FRAME_RATE_COMPATIBILITY_FIXED_SOURCE); }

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
        bool rapido = v == 0 || v > 1.9f;    // o núcleo pode poupar trabalho; perto do normal, não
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
        nucleo.paraSom = [this](const int16_t* d, size_t n) { doJogo.poe(d, n, agora()); };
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
        if (vm) vm->DetachCurrentThread();
    }
};
Motor* m = nullptr;
JavaVM* vm = nullptr;
jclass motor = nullptr; jmethodID vibraId = nullptr;
std::string str(JNIEnv* e, jstring s) { if (!s) return ""; const char* c = e->GetStringUTFChars(s, nullptr); std::string r = c; e->ReleaseStringUTFChars(s, c); return r; }
}

#define F(tipo, nome) extern "C" JNIEXPORT tipo JNICALL Java_app_forja_retro_Motor_##nome

F(jstring, abre)(JNIEnv* e, jclass classe, jstring lib, jstring jogo, jstring sis, jstring saves, jobjectArray ops) {
    vigia();
    if (m) return e->NewStringUTF("já há um jogo aberto");
    m = new Motor;
    if (!motor) { e->GetJavaVM(&vm); motor = (jclass) e->NewGlobalRef(classe); vibraId = e->GetStaticMethodID(motor, "vibra", "(II)V"); }
    m->nucleo.vibra = [](int p, int f) { JNIEnv* j = nullptr; if (vm->GetEnv((void**) &j, JNI_VERSION_1_6) != JNI_OK && vm->AttachCurrentThread(&j, nullptr) != JNI_OK) return; j->CallStaticVoidMethod(motor, vibraId, p, f); };
    m->nucleo.aceita = [](retro_hw_render_callback* c) { return m->tela.aceita(c); };
    m->nucleo.diario = [](int n, const char* s) { __android_log_print(n >= RETRO_LOG_ERROR ? ANDROID_LOG_ERROR : ANDROID_LOG_INFO, "ForjaRetro", "%s", s); };
    for (int i = 0, n = ops ? e->GetArrayLength(ops) : 0; i + 1 < n; i += 2) {
        auto a = (jstring) e->GetObjectArrayElement(ops, i), b = (jstring) e->GetObjectArrayElement(ops, i + 1);
        m->nucleo.opcao(str(e, a), str(e, b)); e->DeleteLocalRef(a); e->DeleteLocalRef(b);
    }
    m->linha = std::thread([] { m->corre(); });
    std::string erro, l = str(e, lib), j = str(e, jogo), s = str(e, sis), v = str(e, saves);
    m->faz([&] {
        erro = m->nucleo.abre(l, j, s, v);
        if (erro.empty() && m->nucleo.pediuPlaca) {
            Nucleo& n = m->nucleo;
            erro = m->tela.abreNucleo(n.larguraMax, n.alturaMax, n.hw.depth, n.hw.stencil, n.hw.bottom_left_origin);
            if (erro.empty()) { n.contexto = [] { m->tela.entraNoNucleo(m->nucleo.larguraMax, m->nucleo.alturaMax); }; n.prepara(); }
        }
        if (erro.empty()) m->abreSom();
    });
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
        if (w) { m->ritmoDaTela(); erro = m->tela.abre(w); if (erro.empty()) m->tela.desenha(m->nucleo.quadro, m->nucleo.proporcao(), m->imagem); }
    });
    return e->NewStringUTF(erro.c_str());
}
F(void, taxaDaTela)(JNIEnv*, jclass, jfloat hz) { if (m && hz > 1) m->poe([hz] { m->periodo = (int64_t) (1e9 / hz); }); }
F(void, pausa)(JNIEnv*, jclass, jboolean p) {
    if (!m) return;
    m->faz([p] { m->pausado = p; m->proximo = 0; if (p) m->nucleo.salva(); m->conta0 = 0; if (p) { if (m->fluxo) AAudioStream_requestPause(m->fluxo); } else if (m->fluxo) { m->doJogo.recomeca(); AAudioStream_requestStart(m->fluxo); } else m->abreSom(); });
}
F(void, fecha)(JNIEnv*, jclass) {
    if (!m) return;
    m->poe([] { m->sai = true; });
    m->linha.join();
    if (m->janela) ANativeWindow_release(m->janela);
    delete m; m = nullptr;
}
F(void, botoes)(JNIEnv*, jclass, jint p, jint b) { if (m && p >= 0 && p < 5) m->nucleo.botoes[p] = (uint32_t) b; }
F(void, eixos)(JNIEnv*, jclass, jint p, jint x, jint y, jint cx, jint cy) { if (m && p >= 0 && p < 5) { auto& a = m->nucleo.eixos[p]; a[0] = (int16_t) x; a[1] = (int16_t) y; a[2] = (int16_t) cx; a[3] = (int16_t) cy; } }
F(void, mouse)(JNIEnv*, jclass, jint dx, jint dy, jint b) { if (m) { m->nucleo.mouseX += dx; m->nucleo.mouseY += dy; m->nucleo.mouseB = b; } }
F(void, porta)(JNIEnv*, jclass, jint p, jint t) { if (m) m->poe([=] { m->nucleo.porta(p, t); }); }
F(void, opcao)(JNIEnv* e, jclass, jstring k, jstring v) { if (m) m->nucleo.opcao(str(e, k), str(e, v)); }
F(void, velocidade)(JNIEnv*, jclass, jfloat v) { if (m) m->poe([v] { if (m->velocidade == v) return; m->velocidade = v; m->proximo = 0; if (m->fluxo) m->ritmoDoSom(); m->ritmoDaTela(); }); }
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
// O estado de um console com muita memória não passa pelo Java: tira() o guarda aqui, e guarda() o comprime no arquivo, no mesmo formato de app.forja.retro.Estados
static std::mutex travaTirados; static std::map<jlong, std::vector<uint8_t>> tirados; static jlong ultimoTirado = 0;
F(jlong, tira)(JNIEnv*, jclass) {
    if (!m) return 0;
    std::vector<uint8_t> v;
    m->faz([&] { v = m->nucleo.estado(); });
    if (v.empty()) return 0;
    std::lock_guard<std::mutex> t(travaTirados);
    tirados[++ultimoTirado] = std::move(v);
    return ultimoTirado;
}
F(jboolean, guarda)(JNIEnv* e, jclass, jlong qual, jstring arquivo, jbyteArray cabeca) {
    std::vector<uint8_t> v;
    { std::lock_guard<std::mutex> t(travaTirados); auto i = tirados.find(qual); if (i == tirados.end()) return false; v = std::move(i->second); tirados.erase(i); }
    std::vector<uint8_t> c(e->GetArrayLength(cabeca));
    e->GetByteArrayRegion(cabeca, 0, (jsize) c.size(), (jbyte*) c.data());
    size_t n = v.size(); while (n > 0 && !v[n - 1]) n--;      // o núcleo pede mais lugar do que usa; o fim em zeros é refeito ao ler
    for (int k = 3; k >= 0; k--) c.push_back((uint8_t) (v.size() >> 8 * k));
    FILE* a = fopen(str(e, arquivo).c_str(), "wb");
    if (!a) return false;
    bool ok = fwrite(c.data(), 1, c.size(), a) == c.size();
    z_stream z = {}; ok = deflateInit(&z, 1) == Z_OK && ok;
    std::vector<uint8_t> o(1 << 20);
    z.next_in = v.data(); z.avail_in = (uInt) n;
    for (int r = Z_OK; ok && r != Z_STREAM_END; ) { z.next_out = o.data(); z.avail_out = (uInt) o.size(); r = deflate(&z, Z_FINISH); size_t k = o.size() - z.avail_out; ok = r != Z_STREAM_ERROR && fwrite(o.data(), 1, k, a) == k; }
    deflateEnd(&z);
    return fclose(a) == 0 && ok;
}
/** Volta a um estado do arquivo; pula: o tamanho da cabeça, que o Java já conferiu */
F(jboolean, voltaDe)(JNIEnv* e, jclass, jstring arquivo, jint pula) {
    FILE* a = m ? fopen(str(e, arquivo).c_str(), "rb") : nullptr;
    if (!a) return false;
    uint8_t t[4]; bool ok = fseek(a, pula, SEEK_SET) == 0 && fread(t, 1, 4, a) == 4;
    size_t n = ok ? (size_t) t[0] << 24 | t[1] << 16 | t[2] << 8 | t[3] : 0;
    std::vector<uint8_t> v, i(1 << 20);
    if (ok && n > 0 && n <= 512u << 20) {
        v.resize(n);
        z_stream z = {}; inflateInit(&z);
        z.next_out = v.data(); z.avail_out = (uInt) n;
        int r = Z_OK;
        while (r == Z_OK) { z.next_in = i.data(); z.avail_in = (uInt) fread(i.data(), 1, i.size(), a); if (!z.avail_in) break; while (z.avail_in && r == Z_OK && z.avail_out) r = inflate(&z, Z_NO_FLUSH); if (!z.avail_out) break; }
        ok = r == Z_STREAM_END || !z.avail_out;
        inflateEnd(&z);
    } else ok = false;
    fclose(a);
    if (ok) m->faz([&] { ok = m->nucleo.volta(v); if (ok && m->pausado) { m->nucleo.roda(); m->tela.desenha(m->nucleo.quadro, m->nucleo.proporcao(), m->imagem); } });
    return ok;
}
// largura, altura e os pixels do último quadro
F(jintArray, foto)(JNIEnv* e, jclass) {
    if (!m) return nullptr;
    std::vector<jint> v;
    m->faz([&] {
        unsigned w = 0, h = 0;
        std::vector<uint32_t> px = m->tela.foto(m->nucleo.quadro, w, h);
        if (px.empty()) { v = {0, 0}; return; }
        unsigned k = std::max(1u, h / 480);          // a foto é pequena: de k em k pixels
        v.reserve((size_t) (w / k) * (h / k) + 2); v.push_back((jint) (w / k)); v.push_back((jint) (h / k));
        for (unsigned y = 0; y + k <= h / k * k; y += k) for (unsigned x = 0; x + k <= w / k * k; x += k) { uint32_t p = px[(size_t) y * w + x]; v.push_back((jint) (0xff000000u | (p & 0xff00u) | (p & 0xff) << 16 | (p >> 16 & 0xff))); }
    });
    jintArray a = e->NewIntArray((jsize) v.size());
    if (a) e->SetIntArrayRegion(a, 0, (jsize) v.size(), v.data());
    return a;
}
// quadros por segundo, milissegundos por quadro, faltas de som, proporção, onde o jogo está na tela, e se ele desistiu de ligar
F(jfloatArray, medidas)(JNIEnv* e, jclass) {
    jfloat v[11] = {};
    if (m) { v[0] = m->medeFps; v[1] = m->medeMs; v[2] = (float) m->som.faltas.load(); v[3] = m->nucleo.proporcao(); for (int i = 0; i < 4; i++) v[4 + i] = m->tela.ret[i]; v[8] = (float) m->nucleo.quadrosPorSegundo(); v[9] = 1e9f / m->periodo; v[10] = m->nucleo.desistiu ? 1 : 0; }
    jfloatArray a = e->NewFloatArray(11);
    e->SetFloatArrayRegion(a, 0, 11, v);
    return a;
}
