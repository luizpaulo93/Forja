// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.funcao;

import android.app.Activity;
import android.util.Log;

import app.forja.core.Pastas.Console;
import app.forja.core.celular.Celulares;
import app.forja.core.celular.Pegada;
import app.forja.core.celular.Recado;
import app.forja.movimento.CenaCelular;
import app.forja.movimento.Teclas;
import app.forja.tela.ComCelular;

/** O celular como controle num jogo aberto pela função, com as mesmas escolhas do jogo montado: vale para os dois o que a pessoa marcou na página dele (dev.peanuts.app.MovimentoSwitch é o irmão) */
final class CelularReserva implements app.forja.movimento.Console, Emulador.Menu {
    private final Activity a;
    private final Emulador f;
    private final String titulo, nome;
    private final float[] m = new float[6];
    private final Pegada[] pegadas = {new Pegada(), new Pegada(), new Pegada(), new Pegada()};
    private final boolean[] toque = new boolean[4], toque2 = new boolean[4];
    private volatile ComCelular.Escolha e;
    private CenaCelular cena;
    private boolean naFrente;

    CelularReserva(Activity a, Emulador f, String titulo, String nome) { this.a = a; this.f = f; this.titulo = titulo; this.nome = nome == null ? "" : nome; }

    /** O jogo abriu, ou a pessoa mudou a escolha no menu dele. Na linha da tela */
    void muda() {
        if (cena != null) cena.fecha();
        cena = null;
        e = ComCelular.escolha(a, Console.SWITCH, titulo, nome);
        f.celulares(e == null ? 0 : e.pessoas, e != null && !e.completo, e == null || e.ajuda);
        if (e == null) return;
        Log.i("Forja", "função: " + e.pessoas + " com celular, " + (e.completo ? "com todos os botões" : "com movimento") + ", controle " + (e.ajuda ? "ajuda" : "outro jogador"));
        cena = new CenaCelular(a, e, nome, this);
        if (naFrente) cena.volta();
    }
    void volta() { naFrente = true; if (cena != null) cena.volta(); }
    void para() { naFrente = false; if (cena != null) cena.para(); }

    @Override public String nome() { return ComCelular.TITULO; }
    @Override public String resumo() { return ComCelular.resumo(a, Console.SWITCH, titulo, nome); }
    @Override public void abre() { ComCelular.noMenu(a, Console.SWITCH, titulo, nome, this::muda); }

    @Override public void maisUm() { ComCelular.maisUm(a, Console.SWITCH, titulo, nome); muda(); }
    @Override public int desenho() { ComCelular.Escolha x = e; return x == null || x.completo ? Recado.COMPLETO : Recado.SWITCH; }
    @Override public boolean getNaHora() { return true; }
    @Override public void ligados(boolean[] l) { a.runOnUiThread(() -> f.celularLigado(l)); }
    @Override public void manda(Celulares j, long nanos) {
        ComCelular.Escolha x = e;
        if (x == null || x.completo) return;
        for (int i = 0; i < j.quantos(); i++) {
            if (!j.ligado(i)) continue;
            j.direto(i, nanos, m);
            if (x.danca) pegadas[i].arruma(nanos, m, null);
            f.celularMovimento(i, nanos, m);
        }
    }
    @Override public void celular(int jogador, int antes, int agora, float x, float y, float x2, float y2) {
        for (int[] b : Teclas.SWITCH) if (((antes ^ agora) & b[0]) != 0) f.celularBotao(jogador, b[1], (agora & b[0]) != 0);
        boolean mexe = x != 0 || y != 0;
        if (mexe || toque[jogador]) f.celularDirecional(jogador, 0, x, y);
        toque[jogador] = mexe;
        mexe = x2 != 0 || y2 != 0;
        if (mexe || toque2[jogador]) f.celularDirecional(jogador, 1, x2, y2);
        toque2[jogador] = mexe;
    }
}
