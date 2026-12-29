// SPDX-License-Identifier: GPL-3.0-or-later
// O filtro que tira o pixelado: o xBRZ, de Zenju, redesenha os contornos em 4 ou 6 vezes, dividido em fatias entre alguns núcleos do processador.
// Com o cenário 3D em alta, o quadro já vem grande: só o que ainda é um pixel do console (um quadradinho de uma cor só) é redesenhado, e o cenário fica como veio.
#pragma once
#include <atomic>
#include <condition_variable>
#include <cstdint>
#include <cstring>
#include <functional>
#include <mutex>
#include <thread>
#include <vector>
#include "xbrz/xbrz.h"

class Liso {
public:
    ~Liso() { { std::lock_guard<std::mutex> t(trava); fim = true; } chama.notify_all(); for (auto& x : gente) x.join(); }

    std::vector<uint32_t> px; unsigned larg = 0, alt = 0; float pixel = 1;   // pixel: quantos pontos daqui fazem um do console

    /** false: este quadro não tem o que redesenhar (uma imagem que já vem maior que a do console) */
    bool faz(const uint32_t* q, unsigned w, unsigned h, int fator) {
        unsigned n = 1;
        for (unsigned k = 8; k > 1; k--) if (h % k == 0 && w % k == 0 && h / k >= 200 && h / k <= 240 && w / k >= 256) { n = k; break; }
        unsigned bw = w / n, bh = h / n;
        if (bh > 480 || bw > 640) return false;
        unsigned x = bw > 440 || bh > 300 ? 2 : fator;                     // a imagem de 512 pontos já tem o dobro
        unsigned f = n == 1 ? x : n <= 3 ? (n == 3 || x > 4 ? 6 : 4) : n;  // o tamanho final é um múltiplo do quadro que veio
        x = f > 6 ? 4 : f;
        unsigned r = f / x, m = f / n;
        base.resize(bw * bh); uni.resize(bw * bh); meio.resize((size_t) bw * x * bh * x);
        larg = bw * f; alt = bh * f; pixel = f; px.resize((size_t) larg * alt);
        fatias(bh, [&](unsigned a, unsigned b) {
            for (unsigned i = a; i < b; i++) for (unsigned j = 0; j < bw; j++) {
                const uint32_t* p = q + (size_t) i * n * w + j * n; uint32_t c = *p, d = 0;
                for (unsigned y = 0; y < n; y++) for (unsigned k = 0; k < n; k++) d |= p[y * w + k] ^ c;
                base[i * bw + j] = troca(c); uni[i * bw + j] = !(d & 0xFFFFFF);
            }
        });
        xbrz::ScalerCfg cfg;
        if (fator > 4) { cfg.equalColorTolerance = 45; cfg.dominantDirectionThreshold = 3; }   // bem liso: junta cores mais distantes no mesmo contorno
        fatias(bh, [&](unsigned a, unsigned b) { xbrz::scale(x, base.data(), meio.data(), bw, bh, xbrz::ColorFormat::ARGB_UNBUFFERED, cfg, a, b); });
        fatias(bh, [&](unsigned a, unsigned b) {
            for (unsigned i = a * f; i < b * f; i++) {
                uint32_t* o = &px[(size_t) i * larg]; const uint32_t* s = &meio[(size_t) (i / r) * bw * x];
                if (n == 1) { for (unsigned j = 0; j < larg; j++) o[j] = troca(s[j]); continue; }
                const uint32_t* v = q + (size_t) (i / m) * w; const uint8_t* u = &uni[(size_t) (i / f) * bw];
                for (unsigned j = 0; j < bw; j++) for (unsigned k = j * f; k < (j + 1) * f; k++) o[k] = u[j] ? troca(s[k / r]) : v[k / m];
            }
        });
        return true;
    }

private:
    static uint32_t troca(uint32_t c) { return 0xFF000000u | (c & 0xFF00) | (c >> 16 & 0xFF) | (c & 0xFF) << 16; }   // ABGR da placa de vídeo, ARGB do xBRZ

    void fatias(unsigned total, const std::function<void(unsigned, unsigned)>& f) {
        if (gente.empty()) {
            unsigned c = std::thread::hardware_concurrency();
            for (unsigned i = 0, n = c > 6 ? 3 : c > 3 ? 2 : 1; i < n; i++) gente.emplace_back([this] { trabalha(); });
        }
        const unsigned passo = 16;
        { std::lock_guard<std::mutex> t(trava); obra = &f; prox = 0; linhas = total; faltam = (total + passo - 1) / passo; vez++; }
        chama.notify_all();
        pega(f, passo);
        std::unique_lock<std::mutex> t(trava);
        pronto.wait(t, [&] { return faltam == 0 && dentro == 0; });
        obra = nullptr;
    }
    void pega(const std::function<void(unsigned, unsigned)>& f, unsigned passo) {
        for (;;) {
            unsigned a = prox.fetch_add(passo);
            if (a >= linhas) return;
            f(a, std::min(a + passo, linhas));
            std::lock_guard<std::mutex> t(trava);
            if (--faltam == 0) pronto.notify_all();
        }
    }
    void trabalha() {
        unsigned vi = 0;
        for (;;) {
            const std::function<void(unsigned, unsigned)>* f;
            { std::unique_lock<std::mutex> t(trava); chama.wait(t, [&] { return fim || (vez != vi && obra); }); if (fim) return; vi = vez; f = obra; dentro++; }
            pega(*f, 16);
            std::lock_guard<std::mutex> t(trava);
            if (--dentro == 0) pronto.notify_all();
        }
    }

    std::vector<uint32_t> base, meio; std::vector<uint8_t> uni;
    std::vector<std::thread> gente; std::mutex trava; std::condition_variable chama, pronto;
    const std::function<void(unsigned, unsigned)>* obra = nullptr; std::atomic<unsigned> prox{0}; unsigned linhas = 0, faltam = 0, dentro = 0, vez = 0; bool fim = false;
};
