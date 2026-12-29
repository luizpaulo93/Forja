// SPDX-License-Identifier: GPL-3.0-or-later
// O som fora da velocidade normal: encurta ou alonga o que o jogo tocou sem mudar o tom. Corta o som em pedaços curtos, avança na entrada mais do que na saída (ou
// menos), e junta cada pedaço ao anterior no ponto em que as ondas mais se parecem. Roda na linha do jogo, entre o núcleo e a fila (Ressoa).
#pragma once
#include <algorithm>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <vector>

class Estica {
    int taxa = 48000, pedaco = 0, junta = 0, busca = 0;        // em quadros: o pedaço inteiro, a emenda, e até onde a emenda procura
    float v = 1;
    double resto = 0;
    std::vector<float> ent, cauda;                              // o que ainda não saiu, e o fim do último pedaço
    std::vector<int16_t> sai;
    bool comeco = true;

    int melhor() const {
        // de 4 em 4 pontos para achar a região, e um a um em volta dela
        auto nota = [&](int k, int passo) {
            double c = 0, e = 1e-9;
            for (int i = 0; i < junta; i += passo) {
                float a = cauda[i * 2] + cauda[i * 2 + 1], b = ent[(k + i) * 2] + ent[(k + i) * 2 + 1];
                c += a * b; e += b * b;
            }
            return c / std::sqrt(e);
        };
        int m = 0; double n = -1e30;
        for (int k = 0; k <= busca; k += 4) { double x = nota(k, 4); if (x > n) { n = x; m = k; } }
        int c = m; n = -1e30;
        for (int k = std::max(0, c - 4); k <= std::min(busca, c + 4); k++) { double x = nota(k, 1); if (x > n) { n = x; m = k; } }
        return m;
    }
    void poe(float l, float r) {
        auto q = [](float x) { return (int16_t) std::lrint(std::max(-1.f, std::min(1.f, x)) * 32767); };
        sai.push_back(q(l)); sai.push_back(q(r));
    }
public:
    /** Quantos quadros saem de uma vez: a fila precisa guardar isto a mais para não esvaziar entre um pedaço e outro */
    int degrau() const { return pedaco - junta; }
    void prepara(double taxaDoNucleo, float vel) {
        taxa = (int) taxaDoNucleo;
        // devagar pede pedaços mais longos, para não gaguejar; rápido, mais curtos, para não pular palavras
        float ms = vel <= .5f ? 70 : vel >= 2 ? 40 : 70 - (vel - .5f) / 1.5f * 30;
        pedaco = (int) (taxa * ms / 1000); junta = taxa * 8 / 1000; busca = taxa * 14 / 1000;
        v = vel;
        limpa();
    }
    void limpa() { ent.clear(); cauda.assign((size_t) junta * 2, 0); comeco = true; resto = 0; }

    /** d: n quadros de dois canais. vel: a velocidade neste instante, que pode ser menor que a pedida quando o aparelho não a alcança */
    const std::vector<int16_t>& passa(const int16_t* d, size_t n, float vel) {
        v = vel; sai.clear();
        size_t t = ent.size();
        ent.resize(t + n * 2);
        for (size_t i = 0; i < n * 2; i++) ent[t + i] = d[i] / 32768.f;
        for (;;) {
            size_t tem = ent.size() / 2;
            double anda = v * (pedaco - junta) + resto;
            size_t pula = (size_t) anda, precisa = std::max((size_t) (pedaco + busca), pula + 1);
            if (tem < precisa) break;
            int k = comeco ? 0 : melhor();
            for (int i = 0; i < junta; i++) {
                float a = comeco ? 1 : (float) i / junta;
                poe(cauda[i * 2] * (1 - a) + ent[(k + i) * 2] * a, cauda[i * 2 + 1] * (1 - a) + ent[(k + i) * 2 + 1] * a);
            }
            for (int i = junta; i < pedaco - junta; i++) poe(ent[(k + i) * 2], ent[(k + i) * 2 + 1]);
            std::copy_n(ent.begin() + (k + pedaco - junta) * 2, junta * 2, cauda.begin());
            comeco = false;
            resto = anda - (double) pula;
            ent.erase(ent.begin(), ent.begin() + (ptrdiff_t) (pula * 2));
        }
        return sai;
    }
};

/** O som do jogo na velocidade pedida: na normal ele passa direto; nas outras, é esticado, e segue a velocidade que o aparelho de fato alcança */
template <class Fila> class SomDoJogo {
    Fila& fila; Estica estica;
    float pedida = 1, real = 1; int base = 2400; double taxa = 48000;
    int64_t t0 = 0; size_t vieram = 0;
    bool liga = false;
public:
    explicit SomDoJogo(Fila& f) : fila(f) {}
    /** v: 1 normal, 0 sem limite (aí o som que sobra se perde, como no avanço no máximo). alvo: quanto a fila guarda na velocidade normal */
    void prepara(double taxaDoNucleo, float v, int alvo) {
        taxa = taxaDoNucleo; pedida = v; base = alvo;
        liga = v > 0 && std::abs(v - 1) > .004f;
        if (liga) estica.prepara(taxa, v);
        fila.alvo = base + (liga ? estica.degrau() : 0);
        recomeca();
    }
    void recomeca() { fila.limpa(); real = pedida; t0 = 0; vieram = 0; if (liga) { estica.limpa(); fila.cala(fila.alvo); } }
    /** agora: em nanossegundos */
    void poe(const int16_t* d, size_t n, int64_t agora) {
        if (!liga) { fila.poe(d, n); return; }
        if (!t0) t0 = agora;
        vieram += n;
        int64_t dt = agora - t0;
        if (dt > 1500000000) { t0 = agora; vieram = 0; }
        else if (dt > 300000000) { float r = (float) (vieram * 1e9 / (dt * taxa)); real += (std::min(r, pedida * 1.1f) - real) * .5f; t0 = agora; vieram = 0; }
        float v = real > pedida * .96f ? pedida : real, erro = ((float) fila.tem() - fila.alvo) / fila.alvo;
        const std::vector<int16_t>& o = estica.passa(d, n, std::max(.2f, v * (1 + .08f * std::max(-1.f, std::min(1.f, erro)))));
        fila.poe(o.data(), o.size() / 2);
    }
};
