// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.celular;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

import app.forja.core.celular.Controle;
import app.forja.core.celular.Posicao;
import app.forja.core.celular.Recado;

/** Este celular como o controle de um jogo aberto no Forja de outro aparelho, na mesma rede Wi-Fi */
public final class TelaControle extends Activity {
    private static final int FUNDO = 0xFF0A1220, TEXTO = 0xFFEAF4FF, FRACO = 0xFFA9C4DE, AZUL = 0xFF2E9BFF;
    private Ligacao ligacao;
    private LinearLayout espera, jogo, lista, alto, ajuste;
    private TextView titulo, conta, codigo, quem;
    private View outroNumero;
    private Botoes botoes;
    private long voltou, entrou;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(FUNDO); getWindow().setNavigationBarColor(FUNDO);
        ligacao = new Ligacao(this, () -> runOnUiThread(this::mostra));
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(FUNDO);
        f.setOnApplyWindowInsetsListener((v, i) -> { v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom()); return i.consumeSystemWindowInsets(); });

        espera = coluna(); espera.setGravity(Gravity.CENTER); espera.setPadding(dp(28), dp(20), dp(28), dp(20));
        titulo = texto(24, TEXTO); codigo = texto(56, TEXTO); conta = texto(16, FRACO);
        espera.addView(titulo, cabe(0)); espera.addView(codigo, cabe(14)); espera.addView(conta, cabe(12));
        lista = coluna(); espera.addView(lista, cabe(20));
        espera.addView(outroNumero = botao("Digitar o endereço do tablet", false, v -> digita()), cabe(20));
        f.addView(espera, tudo());

        jogo = coluna();
        alto = new LinearLayout(this); alto.setGravity(Gravity.CENTER_VERTICAL); alto.setPadding(dp(16), dp(6), dp(10), dp(6));
        quem = texto(15, FRACO); quem.setGravity(Gravity.START); quem.setLines(3); alto.addView(quem, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageView lapis = new ImageView(this);
        lapis.setImageResource(R.drawable.ic_lapis); lapis.setScaleType(ImageView.ScaleType.CENTER); lapis.setContentDescription("Mudar o lugar e o tamanho dos botões");
        lapis.setOnClickListener(v -> ajusta(true));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(dp(48), dp(48)); pl.setMarginEnd(dp(6));
        alto.addView(lapis, pl);
        alto.addView(botao("Sair", false, v -> ligacao.larga()));
        jogo.addView(alto, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ajuste = coluna(); ajuste.setPadding(dp(10), dp(8), dp(10), dp(6)); ajuste.setVisibility(View.GONE);
        TextView dica = texto(15, FRACO); dica.setText("Arraste um botão para mudar o lugar. Use dois dedos para o tamanho."); ajuste.addView(dica, cabe(0));
        LinearLayout fila = new LinearLayout(this);
        // o botão escolhido muda um pouco a cada toque; sem nenhum escolhido, diz o que falta
        fila.addView(pequeno("Menor", false, v -> cresce(1 / 1.1f)), divide()); fila.addView(pequeno("Maior", false, v -> cresce(1.1f)), divide());
        fila.addView(pequeno("Original", false, v -> original()), divide()); fila.addView(pequeno("Pronto", true, v -> ajusta(false)), divide());
        ajuste.addView(fila, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        f.addView(ajuste, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        botoes = new Botoes(this, (q, x, y, x2, y2) -> ligacao.botoes(q, x, y, x2, y2));
        jogo.addView(botoes, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        f.addView(jogo, tudo()); ajuste.bringToFront();
        setContentView(f);
        mostra();
    }
    @Override protected void onStart() { super.onStart(); ligacao.liga(); mostra(); quem.postDelayed(relogio, 1000); }
    /** Fora da tela, o celular não é mais controle: nada de sensores nem de rede */
    @Override protected void onStop() { super.onStop(); quem.removeCallbacks(relogio); ajusta(false); botoes.solta(); ligacao.desliga(); }

    /** A barra do ajuste cobre a linha do alto, que some mas guarda o lugar */
    private void ajusta(boolean sim) {
        botoes.ajusta(sim);
        alto.setVisibility(sim ? View.INVISIBLE : View.VISIBLE); ajuste.setVisibility(sim ? View.VISIBLE : View.GONE);
        // a barra é mais alta do que a linha: a tela dos botões encolhe o que falta, inteira, e volta ao tamanho dela no fim
        if (sim) ajuste.post(() -> { float h = botoes.getHeight(), falta = ajuste.getHeight() - alto.getHeight(); if (h > 0 && falta > 0) { botoes.setPivotX(botoes.getWidth() / 2f); botoes.setPivotY(h); botoes.setScaleX(1 - falta / h); botoes.setScaleY(1 - falta / h); } });
        else { botoes.setScaleX(1); botoes.setScaleY(1); }
    }
    /** Os controles de duas mãos ficam deitados e usam a tela toda; os de movimento, em pé */
    @SuppressWarnings("deprecation") private void vira(boolean deitado) {
        int o = deitado ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        if (getRequestedOrientation() == o) return;
        if (botoes.ajustando()) ajusta(false);
        setRequestedOrientation(o);
        quem.setLines(deitado ? 1 : 3);
        int v = dp(deitado ? 0 : 6);
        alto.setPadding(dp(16), v, dp(10), v);
        getWindow().getDecorView().setSystemUiVisibility(deitado ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY : 0);
    }
    private void cresce(float v) { if (!botoes.cresce(v)) Toast.makeText(this, "Toque antes no botão que quer mudar", Toast.LENGTH_SHORT).show(); }
    private void original() {
        new AlertDialog.Builder(this).setTitle("Voltar ao original?").setMessage("Os botões deste controle voltam para o lugar e o tamanho de antes.").setPositiveButton("Voltar", (d, w) -> botoes.original()).setNegativeButton("Cancelar", null).show();
    }

    private void mostra() {
        if (isDestroyed()) return;
        Controle k = ligacao.controle;
        Controle.Estado e = k.estado();
        Controle.Achado a = k.alvo();
        boolean ligado = e == Controle.Estado.LIGADO;
        if (!ligado) entrou = 0; else if (entrou == 0) entrou = SystemClock.elapsedRealtime();
        jogo.setVisibility(ligado ? View.VISIBLE : View.GONE); espera.setVisibility(ligado ? View.GONE : View.VISIBLE);
        boolean deitado = ligado && Recado.deitado(k.desenho());
        vira(deitado);
        if (ligado) {
            diz();
            botoes.desenho(k.desenho());
            return;
        }
        if (botoes.ajustando()) ajusta(false);
        botoes.solta();
        lista.removeAllViews();
        codigo.setVisibility(View.GONE);
        outroNumero.setVisibility(e == Controle.Estado.PROCURANDO ? View.VISIBLE : View.GONE);
        if (e == Controle.Estado.PROCURANDO) {
            List<Controle.Achado> l = ligacao.achados();
            boolean mexe = false;
            for (Controle.Achado x : l) mexe |= !x.deitado;
            titulo.setText(l.isEmpty() ? "Procurando o jogo" : mexe ? "Fique na posição de jogar" : "Toque no aparelho");
            conta.setText(l.isEmpty() ? "No tablet, com o jogo aberto, ligue Celular como controle no menu do jogo. Os dois precisam estar no mesmo Wi-Fi.\n\nSe não aparecer nada aqui, toque em Digitar o endereço: ele fica no alto da tela do jogo." : !mexe ? "Ele abre com os botões do console deste jogo. Segure o celular deitado, com as duas mãos." : "Segure o celular como vai usar no jogo e toque no aparelho. Essa posição vale como o meio da tela até você sair.\n\nPing-pong: topo para a tela. Golfe: topo para baixo.");
            for (Controle.Achado x : l) {
                TextView b = botao(x.aparelho + (x.jogo.isEmpty() ? "" : "\n" + x.jogo), true, v -> { v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); ligacao.escolhe(x); });
                b.setMinHeight(dp(84)); b.setMinWidth(dp(260));
                // a posição é a de antes do toque, que sempre empurra o celular um pouco
                b.setOnTouchListener((v, e1) -> { if (e1.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) ligacao.controle.tocou(); return false; });
                lista.addView(b, cabe(10));
            }
            return;
        }
        String onde = a == null ? "o tablet" : a.aparelho;
        switch (e) {
            case PEDINDO:
                titulo.setText("Seu código");
                codigo.setVisibility(View.VISIBLE); codigo.setText(k.codigo());
                conta.setText("Ele aparece também em " + onde + ", por cima do jogo. Se for igual, toque em Usar lá. Você não precisa digitar o código, e é só na primeira vez.");
                break;
            case RECUSADO: titulo.setText("Não foi aceito"); conta.setText("Em " + onde + ", alguém tocou em Não. Para tentar de novo, feche e abra o jogo."); break;
            case CHEIO: titulo.setText("Sem lugar livre"); conta.setText("Os lugares deste jogo já estão ocupados. Para mais pessoas, abra o menu do jogo, toque em Celular como controle e escolha até quatro."); break;
            case OUTRA_VERSAO: titulo.setText("Versões diferentes"); conta.setText("Atualize o Forja nos dois aparelhos para a mesma versão."); break;
            default: titulo.setText("O jogo fechou"); conta.setText("Abra outro jogo, ligue Celular como controle no menu dele e toque em Procurar.");
        }
        lista.addView(botao(e == Controle.Estado.PEDINDO ? "Cancelar" : "Procurar", e != Controle.Estado.PEDINDO, v -> { ligacao.larga(); if (e != Controle.Estado.PEDINDO) ligacao.digita(ligacao.digitado()); mostra(); }), cabe(10));
    }

    /** A linha do alto: quem é, quanto o movimento demora a chegar ao jogo, e o que mais ajuda agora */
    private void diz() {
        Controle k = ligacao.controle; Controle.Achado a = k.alvo();
        int ms = k.atraso(), pior = k.pior();
        boolean lento = ms > 30 || pior > 80;
        String onde = a == null ? "" : " em " + (a.aparelho.length() > 18 ? a.aparelho.substring(0, 17).trim() + "…" : a.aparelho);
        if (Recado.deitado(k.desenho())) { quem.setText("Jogador " + k.jogador() + onde + (ms < 0 ? "" : " · " + ms + " ms") + (lento ? " · Wi-Fi lento" : "")); return; }
        // sempre três linhas curtas: se a altura mudasse, os botões sairiam do lugar debaixo do dedo
        quem.setText("Jogador " + k.jogador() + onde + "\n" + (ms < 0 ? "Medindo o atraso" : "Atraso: " + ms + " ms" + (pior > ms + 10 ? ", às vezes " + pior + " ms" : "")) + "\n"
                + (!ligacao.temGiro ? "Este celular não tem giroscópio" : SystemClock.elapsedRealtime() - entrou < 8000 && k.posicao() != 0 ? "Posição: topo para " + (k.posicao() == Posicao.BAIXO ? "baixo" : k.posicao() == Posicao.CIMA ? "cima" : "a frente") : lento ? "Wi-Fi lento. Use a rede de 5 GHz" : k.desenho() == Recado.SWITCH ? "Nos menus, use o direcional" : "Topo para a tela. O volume é o B"));
    }
    private final Runnable relogio = new Runnable() {
        @SuppressWarnings("deprecation") @Override public void run() { ligacao.lado = getWindowManager().getDefaultDisplay().getRotation() == android.view.Surface.ROTATION_270 ? -1 : 1; if (ligacao.controle.estado() == Controle.Estado.LIGADO) diz(); quem.postDelayed(this, 1000); }
    };

    private void digita() {
        EditText t = new EditText(this);
        t.setInputType(InputType.TYPE_CLASS_PHONE); t.setText(ligacao.digitado()); t.setHint("192.168.0.10");
        new AlertDialog.Builder(this).setTitle("Endereço do tablet").setMessage("São quatro números com pontos. Eles aparecem no alto da tela do jogo, enquanto ele espera o celular. Não é o código de quatro números.").setView(t)
                .setPositiveButton("Usar", (d, w) -> {
                    String s = t.getText().toString().trim().replace(',', '.');
                    if (s.isEmpty() || s.matches("\\d{1,3}(\\.\\d{1,3}){3}")) { ligacao.digita(s); mostra(); } else Toast.makeText(this, "O endereço tem quatro partes, como 192.168.0.10", Toast.LENGTH_LONG).show();
                }).setNegativeButton("Cancelar", null).show();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean ligado = ligacao.controle.estado() == Controle.Estado.LIGADO;
        if (ligado && !Recado.deitado(ligacao.controle.desenho()) && (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN)) { botoes.tecla(Recado.B, e.getAction() == KeyEvent.ACTION_DOWN); return true; }
        return super.dispatchKeyEvent(e);
    }
    /** Com a mão firme na borda, o gesto de voltar escapa: no jogo, só vale duas vezes seguidas */
    @SuppressWarnings("deprecation") @Override public void onBackPressed() {
        if (botoes.ajustando()) { ajusta(false); return; }
        long t = SystemClock.elapsedRealtime();
        if (ligacao.controle.estado() != Controle.Estado.LIGADO || t - voltou < 2000) { super.onBackPressed(); return; }
        voltou = t;
        Toast.makeText(this, "Volte mais uma vez para sair do controle", Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private LinearLayout coluna() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER_HORIZONTAL); return l; }
    private static FrameLayout.LayoutParams tudo() { return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT); }
    private LinearLayout.LayoutParams cabe(int alto) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); p.topMargin = dp(alto); return p; }
    private TextView texto(int t, int cor) { TextView v = new TextView(this); v.setTextSize(TypedValue.COMPLEX_UNIT_SP, t); v.setTextColor(cor); v.setGravity(Gravity.CENTER); return v; }
    private LinearLayout.LayoutParams divide() { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1); p.setMargins(dp(3), dp(8), dp(3), 0); return p; }
    private TextView pequeno(String s, boolean forte, View.OnClickListener l) { TextView v = botao(s, forte, l); v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15); v.setPadding(dp(4), dp(8), dp(4), dp(8)); v.setSingleLine(); return v; }
    private TextView botao(String s, boolean forte, View.OnClickListener l) {
        TextView v = texto(16, forte ? 0xFF07121F : TEXTO);
        v.setText(s); v.setMinHeight(dp(48)); v.setPadding(dp(20), dp(10), dp(20), dp(10));
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(14)); g.setColor(forte ? AZUL : 0xFF16293F);
        v.setBackground(g); v.setOnClickListener(l);
        return v;
    }
}
