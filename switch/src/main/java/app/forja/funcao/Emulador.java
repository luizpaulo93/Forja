// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.funcao;

import android.app.Activity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.FrameLayout;

import java.io.File;
import java.util.List;
import java.util.function.Consumer;

/**
 * O que uma função "emulador" precisa saber fazer (app.forja.core.Funcao). O Forja não conhece nenhum emulador: quem traz a função escreve uma classe com isto e um construtor sem
 * nada, e o app a carrega num processo só dela. Mudou algo aqui, muda Funcao.CONTRATO.
 */
public interface Emulador {
    /** Na linha da tela. O que não der certo sai como exceção, com a frase que a pessoa vai ler */
    void abre(Activity a, FrameLayout tela, Jogo jogo) throws Exception;
    void pausa();
    void volta();
    /** O jogo vai fechar: guardar o que falta e soltar tudo. Depois disto o processo acaba */
    void fecha();
    default boolean botao(KeyEvent e) { return false; }
    default boolean eixo(MotionEvent e) { return false; }

    // ---- Os celulares como controles (app.forja.movimento), desde o contrato 2. Quem fala com eles é o Forja ----

    /** Esta função os aceita. As do contrato 1 não os conhecem */
    default boolean comCelular() { return false; }
    /** Quantos jogam com um celular, os primeiros jogadores, e como: com movimento (os dois Joy-Con na mão) ou só com botões. ajuda: o controle ligado de mesmo número aperta os botões
     * de quem está com o celular, em vez de ser outro jogador. Nenhum: 0. Depois de abre(), e de novo quando a pessoa muda a escolha. Na linha da tela */
    default void celulares(int pessoas, boolean movimento, boolean ajuda) { }
    /** Quais deles estão ligados agora. Na linha da tela */
    default void celularLigado(boolean[] l) { }
    /** Estes três, numa linha só deles. tecla: KeyEvent.KEYCODE_BUTTON_* ou DPAD_* */
    default void celularBotao(int jogador, int tecla, boolean aperta) { }
    /** qual: 0 o da esquerda, 1 o da direita. De -1 a 1, para a direita e para cima */
    default void celularDirecional(int jogador, int qual, float x, float y) { }
    /** m: a aceleração com a gravidade (m/s²) e o giro (rad/s), nos eixos do Android: para a direita, para o topo e para fora da tela do celular. nanos: o relógio de System.nanoTime */
    default void celularMovimento(int jogador, long nanos, float[] m) { }

    /** A linha do celular no menu da função */
    interface Menu { String nome(); String resumo(); void abre(); }

    final class Jogo {
        /** O número do jogo, em 16 letras e números, e o nome */
        public final String titulo, nome;
        public final File base;
        public final List<File> atualizacoes, dlcs;
        /** Os arquivos da pessoa, em Forja/Sistema. null quando faltam */
        public final File chaves, firmware;
        /** Onde a função guarda o save deste jogo, e onde guarda o que é dela */
        public final File saves, dados;
        /** Para o que der errado depois de abre(): a frase que a pessoa vai ler. O app mostra e fecha o jogo. De qualquer linha */
        public final Consumer<String> erro;
        /** Desde o contrato 2. null: não há celular neste jogo */
        public final Menu celular;
        public Jogo(String titulo, String nome, File base, List<File> atualizacoes, List<File> dlcs, File chaves, File firmware, File saves, File dados, Consumer<String> erro, Menu celular) {
            this.celular = celular;
            this.titulo = titulo; this.nome = nome; this.base = base; this.atualizacoes = atualizacoes; this.dlcs = dlcs; this.chaves = chaves; this.firmware = firmware; this.saves = saves; this.dados = dados; this.erro = erro;
        }
    }
}
