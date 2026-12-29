// SPDX-License-Identifier: GPL-3.0-or-later
// A fila do som: recebe na taxa do núcleo e entrega na do aparelho, com a taxa corrigida de leve (até 0,6%) para a fila ficar no meio. É o que deixa o jogo
// seguir a tela sem o som estalar. Uma linha escreve (a do jogo), outra lê (a do som).
#pragma once
#include <atomic>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <vector>

class Ressoa {
    static constexpr uint32_t TAM = 1 << 14, MASC = TAM - 1;   // quadros
    std::vector<float> fila = std::vector<float>(TAM * 2);
    std::atomic<uint32_t> esc{0}, lei{0};
    double pos = 0, razao = 1;
    float ganho = 0;
public:
    std::atomic<double> entra{48000}, sai{48000};
    std::atomic<float> volume{1};
    std::atomic<int> alvo{2400};                              // quadros que a fila tenta manter
    std::atomic<uint32_t> faltas{0};
    uint32_t tem() const { return esc.load(std::memory_order_acquire) - lei.load(std::memory_order_acquire); }
    void limpa() { lei.store(esc.load()); }
    /** n quadros calados: a fila começa cheia o bastante quando o som chega em pedaços (Estica) */
    void cala(int n) {
        uint32_t e = esc.load(std::memory_order_relaxed);
        for (int i = 0; i < n && i < (int) TAM / 2; i++, e++) fila[(e & MASC) * 2] = fila[(e & MASC) * 2 + 1] = 0;
        esc.store(e, std::memory_order_release);
    }

    void poe(const int16_t* d, size_t n) {
        uint32_t e = esc.load(std::memory_order_relaxed);
        size_t cabe = TAM - 8 - tem();
        if (n > cabe) n = cabe;                                // acelerando: o que sobra se perde
        for (size_t i = 0; i < n; i++, e++) { fila[(e & MASC) * 2] = d[i * 2] / 32768.f; fila[(e & MASC) * 2 + 1] = d[i * 2 + 1] / 32768.f; }
        esc.store(e, std::memory_order_release);
    }

    void tira(float* o, int n) {
        uint32_t l = lei.load(std::memory_order_relaxed), e = esc.load(std::memory_order_acquire);
        double erro = ((double) (e - l) - alvo) / alvo;
        erro = erro > 1 ? 1 : erro < -1 ? -1 : erro;
        double passo = entra / sai * (1 + 0.006 * erro);
        razao += (passo - razao) * 0.1;
        float v = volume;
        for (int i = 0; i < n; i++) {
            if (e - l < 4) {                                   // acabou: desce em vez de cortar
                ganho *= 0.96f;
                o[i * 2] = ultimo[0] * ganho; o[i * 2 + 1] = ultimo[1] * ganho;
                if (i == 0) faltas++;
                continue;
            }
            float t = (float) pos;
            for (int c = 0; c < 2; c++) {                      // Hermite de 4 pontos
                float a = fila[(l & MASC) * 2 + c], b = fila[((l + 1) & MASC) * 2 + c], d = fila[((l + 2) & MASC) * 2 + c], f = fila[((l + 3) & MASC) * 2 + c];
                float k1 = (d - a) * .5f, k2 = a - 2.5f * b + 2 * d - .5f * f, k3 = (f - a) * .5f + 1.5f * (b - d);
                ultimo[c] = (((k3 * t + k2) * t + k1) * t + b) * v;
            }
            if (ganho < 1) ganho = ganho + 0.004f > 1 ? 1 : ganho + 0.004f;
            o[i * 2] = ultimo[0] * ganho; o[i * 2 + 1] = ultimo[1] * ganho;
            pos += razao;
            uint32_t k = (uint32_t) pos;
            l += k; pos -= k;
        }
        lei.store(l, std::memory_order_release);
    }
private:
    float ultimo[2] = {0, 0};
};
