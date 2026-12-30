// A ponte entre o motor e a tela do Forja (app.forja.ps3.Motor). Um programa por processo.
#include "saida.h"
#include "sistema.h"
#include <aaudio/AAudio.h>
#include <android/log.h>
#include <android/native_window_jni.h>
#include <jni.h>
#include <unistd.h>

void registra_android(const char* s) { __android_log_write(ANDROID_LOG_INFO, "forja-ps3", s); }

static JavaVM* vm; static jclass classe; static jmethodID mAviso, mFim, mVibra;
template <class F> static void com_java(F f) {
    JNIEnv* e = nullptr; bool meu = false; if (vm->GetEnv((void**)&e, JNI_VERSION_1_6) != JNI_OK) { if (vm->AttachCurrentThread(&e, nullptr) != JNI_OK) return; meu = true; }
    f(e); if (e->ExceptionCheck()) e->ExceptionClear(); if (meu) vm->DetachCurrentThread();
}
static std::string limpo(const std::string& s) { std::string r; for (unsigned char c : s) if (c >= 32 && c < 127) r += (char)c; else if (c >= 0xC0) r += '?'; return r; }

// ---- imagem ----
static std::mutex mj; static ANativeWindow* janela = nullptr; static u32 jl = 0, ja = 0;
static std::atomic<float> ms_quadro{0}; static std::atomic<int> larg{0}, alt{0};
static void mostra(const u32* p, u32 l, u32 a) {
    static u64 antes = 0; u64 t = agora_us(); if (antes) ms_quadro = ms_quadro * 0.9f + (t - antes) / 1000.f * 0.1f; antes = t; larg = l; alt = a;
    std::lock_guard<std::mutex> g(mj); if (!janela) return;
    if (jl != l || ja != a) { ANativeWindow_setBuffersGeometry(janela, l, a, AHARDWAREBUFFER_FORMAT_R8G8B8X8_UNORM); jl = l; ja = a; }
    ANativeWindow_Buffer b; if (ANativeWindow_lock(janela, &b, nullptr)) return;
    for (u32 y = 0; y < std::min<u32>(a, b.height); y++) memcpy((u32*)b.bits + (size_t)y * b.stride, p + (size_t)y * l, std::min<u32>(l, b.width) * 4);
    ANativeWindow_unlockAndPost(janela);
}

// ---- som: um anel de meio segundo, para a linha do som nunca esperar ----
static constexpr int ANEL = 1 << 14; static float anel[ANEL * 2]; static std::atomic<u32> escrito{0}, lido{0}; static AAudioStream* fluxo = nullptr; static std::atomic<bool> caiu{false}; static std::atomic<float> volume{1}; static std::atomic<u32> faltas{0};
static aaudio_data_callback_result_t toca(AAudioStream*, void*, void* d, int32_t n) {
    float* o = (float*)d; static bool enche = true; u32 l = lido.load(), e = escrito.load(std::memory_order_acquire), tem = e - l; float v = volume;
    if (enche && tem < 1024) { memset(o, 0, n * 8); return AAUDIO_CALLBACK_RESULT_CONTINUE; } enche = false;
    if (tem > 6000) { l = e - 1536; tem = 1536; }   // atrasou muito: pula para perto do agora
    for (int i = 0; i < n; i++) { if (tem) { o[2 * i] = anel[(l % ANEL) * 2] * v; o[2 * i + 1] = anel[(l % ANEL) * 2 + 1] * v; l++; tem--; } else o[2 * i] = o[2 * i + 1] = 0; }
    if (!tem) { enche = true; faltas++; } lido.store(l); return AAUDIO_CALLBACK_RESULT_CONTINUE;
}
static void erro_som(AAudioStream*, void*, aaudio_result_t) { caiu = true; }
static void abre_som() {
    AAudioStreamBuilder* b; if (AAudio_createStreamBuilder(&b)) return;
    AAudioStreamBuilder_setFormat(b, AAUDIO_FORMAT_PCM_FLOAT); AAudioStreamBuilder_setChannelCount(b, 2); AAudioStreamBuilder_setSampleRate(b, 48000); AAudioStreamBuilder_setPerformanceMode(b, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY); AAudioStreamBuilder_setUsage(b, AAUDIO_USAGE_GAME);
    AAudioStreamBuilder_setDataCallback(b, toca, nullptr); AAudioStreamBuilder_setErrorCallback(b, erro_som, nullptr);
    if (AAudioStreamBuilder_openStream(b, &fluxo)) fluxo = nullptr; else AAudioStream_requestStart(fluxo); AAudioStreamBuilder_delete(b);
}
static void som(const float* p, int n) {
    if (caiu.exchange(false) && fluxo) { AAudioStream_close(fluxo); fluxo = nullptr; } if (!fluxo) { static u64 vez = 0; if (agora_us() - vez > 1000000) { vez = agora_us(); abre_som(); } }
    u32 e = escrito.load(); if (e - lido.load() > ANEL - 1024u) return; for (int i = 0; i < n; i++, e++) { anel[(e % ANEL) * 2] = p[2 * i]; anel[(e % ANEL) * 2 + 1] = p[2 * i + 1]; } escrito.store(e, std::memory_order_release);
}

#define J(tipo, nome) extern "C" JNIEXPORT tipo JNICALL Java_app_forja_ps3_Motor_##nome
static std::string texto(JNIEnv* e, jstring s) { const char* c = e->GetStringUTFChars(s, nullptr); std::string r = c; e->ReleaseStringUTFChars(s, c); return r; }
J(void, abre)(JNIEnv* e, jclass k, jstring jogo, jstring dados, jint altura, jint registro) {
    e->GetJavaVM(&vm); classe = (jclass)e->NewGlobalRef(k); mAviso = e->GetStaticMethodID(k, "aviso", "(Ljava/lang/String;)V"); mFim = e->GetStaticMethodID(k, "fim", "(ILjava/lang/String;)V"); mVibra = e->GetStaticMethodID(k, "vibra", "(III)V");
    std::string j = texto(e, jogo), d = texto(e, dados); nivel_registro = registro; escolhe_resolucao(altura);
    ao_mostrar = mostra; ao_som = som; ao_escrever = [](const std::string& s) { static std::string l; l += s; size_t i; while ((i = l.find('\n')) != std::string::npos) { registra("programa: %s", l.substr(0, i).c_str()); l.erase(0, i + 1); } if (l.size() > 2000) l.clear(); };
    ao_avisar = [](const std::string& s) { com_java([&](JNIEnv* e) { jstring t = e->NewStringUTF(limpo(s).c_str()); e->CallStaticVoidMethod(classe, mAviso, t); e->DeleteLocalRef(t); }); };
    ao_vibrar = [](int p, int fr, int fo) { com_java([&](JNIEnv* e) { e->CallStaticVoidMethod(classe, mVibra, p, fr, fo); }); };
    std::thread([j, d] {
        int r = roda_programa(j, d); std::string m = ultimo_erro; registra("terminou com %d %s", r, m.c_str());
        com_java([&](JNIEnv* e) { jstring t = e->NewStringUTF(m.c_str()); e->CallStaticVoidMethod(classe, mFim, r, t); });
    }).detach();
}
J(void, janela)(JNIEnv* e, jclass, jobject s) { std::lock_guard<std::mutex> g(mj); if (janela) ANativeWindow_release(janela); janela = s ? ANativeWindow_fromSurface(e, s) : nullptr; jl = ja = 0; }
J(void, controle)(JNIEnv*, jclass, jint p, jint b, jint lx, jint ly, jint rx, jint ry) { Controle c; c.b = b; c.lx = lx; c.ly = ly; c.rx = rx; c.ry = ry; poe_controle(p, c); }
J(void, controles)(JNIEnv*, jclass, jint n) { controles_ligados = n < 1 ? 1 : n > 7 ? 7 : n; }
J(void, pausa)(JNIEnv*, jclass, jboolean p) { pausa_motor(p); if (fluxo) { if (p) AAudioStream_requestPause(fluxo); else AAudioStream_requestStart(fluxo); } }
J(void, volume)(JNIEnv*, jclass, jfloat v) { volume = v; }
J(void, pedeSaida)(JNIEnv*, jclass) { pede_saida(); }
J(jfloatArray, medidas)(JNIEnv* e, jclass) { jfloat v[5] = {(float)quadros_mostrados.load(), ms_quadro, (float)larg, (float)alt, (float)faltas.load()}; jfloatArray a = e->NewFloatArray(5); e->SetFloatArrayRegion(a, 0, 5, v); return a; }
