// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.ReplacementSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import java.util.WeakHashMap;

import dev.peanuts.app.R;
import dev.peanuts.ui.PUi;

/** As medidas e o fundo do app, num lugar só, para todas as telas seguirem a mesma régua: a largura do conteúdo, o tamanho das capas, as duas colunas do tablet deitado e a luz da forja atrás de tudo */
public final class Visual {
    private Visual() {}

    /** Daqui para cima (o tablet deitado) a tela usa a largura toda, e as páginas dos jogos ficam em duas colunas */
    private static final int LARGA = 1000, NORMAL = 900, TABLET = 1180;
    private static int w(Context c) { return c.getResources().getConfiguration().screenWidthDp; }
    public static boolean larga(Context c) { return w(c) >= LARGA; }
    /** O quanto o conteúdo pode ter de largura, em dp */
    public static int limite(Context c) { return larga(c) ? TABLET : NORMAL; }
    /** A largura que o conteúdo tem de verdade, sem as margens, em dp */
    public static int conteudo(Context c) { return Math.min(w(c), limite(c)) - 40; }

    // ---- As capas ----

    /** Quantas vezes a altura da capa é a largura: as caixas de PS2, GameCube, Wii e Wii U são em pé; as de Switch, SNES e N64 entram num quadrado */
    static float alta(String console) { return console.equals("PlayStation 2") || console.equals("Wii") || console.equals("GameCube") || console.equals("Wii U") ? 1.4f : 1f; }
    /** Em quantas colunas as capas de um console ficam. As em pé são mais estreitas, e cabe uma a mais */
    static int colunas(Context c, float alta) { return dev.peanuts.ui.ForjaSwitch.colunas(c) + (alta > 1 ? 1 : 0); }
    static int capa(Context c, float alta) { int n = colunas(c, alta); return (conteudo(c) - PUi.GAP * (n - 1)) / n; }

    // ---- Duas colunas ----

    /** A página de um jogo: no tablet deitado, a capa e o que se faz com o jogo à esquerda, e o resto à direita; nas outras telas, tudo numa coluna só */
    static LinearLayout[] colunas(LinearLayout pagina) {
        Context c = pagina.getContext();
        if (!larga(c)) return new LinearLayout[] {pagina, pagina};
        LinearLayout r = PUi.row(c), e = coluna(c), d = coluna(c);
        r.setGravity(android.view.Gravity.TOP);
        r.addView(e, new LinearLayout.LayoutParams(PUi.dp(c, 400), ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams p = PUi.weight();
        p.setMarginStart(PUi.dp(c, 24));
        r.addView(d, p);
        LinearLayout.LayoutParams f = PUi.fill();
        f.topMargin = PUi.dp(c, 8);   // os cartões não encostam no cabeçalho
        pagina.addView(r, f);
        return new LinearLayout[] {e, d};
    }
    private static LinearLayout coluna(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }

    // ---- Os botões ----

    /** O ícone de um botão largo junto da palavra, no meio, e não na beira do botão */
    public static void noMeio(android.widget.Button b) {
        int lado = b.getPaddingStart();
        b.addOnLayoutChangeListener((v, l, t, r, base, ol, ot, or, ob) -> {
            android.graphics.drawable.Drawable d = b.getCompoundDrawablesRelative()[0];
            float texto = b.getPaint().measureText(b.getTransformationMethod() == null ? b.getText().toString() : b.getTransformationMethod().getTransformation(b.getText(), b).toString());
            int p = d == null ? lado : Math.max(lado, (int) (r - l - texto - d.getIntrinsicWidth() - b.getCompoundDrawablePadding()) / 2);
            if (p != b.getPaddingStart()) b.setPaddingRelative(p, b.getPaddingTop(), d == null ? p : Math.max(lado, p - 6), b.getPaddingBottom());
        });
    }

    // ---- O fundo ----

    private static final class Luz { int w, h; boolean noite; final Paint[] p = {new Paint(), new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG), new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG)}; }
    private static final WeakHashMap<View, Luz> LUZES = new WeakHashMap<>();

    /** A luz do fogo azul, baixa e parada: uma claridade no alto e outra no pé da tela. Nada se mexe atrás do texto */
    public static void fundo(View v, Canvas c) {
        int w = v.getWidth(), h = v.getHeight();
        if (w == 0 || h == 0) return;
        boolean noite = (v.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        Luz l = LUZES.computeIfAbsent(v, x -> new Luz());
        if (l.w != w || l.h != h || l.noite != noite) {
            l.w = w; l.h = h; l.noite = noite;
            l.p[0].setShader(new LinearGradient(0, 0, 0, h, noite ? new int[] {0xFF0A1430, 0xFF060B18, 0xFF070E22} : new int[] {0xFFE6EFFF, 0xFFF3F7FF, 0xFFEAF2FF}, new float[] {0, .5f, 1}, Shader.TileMode.CLAMP));
            float r = Math.max(w, h);
            l.p[1].setShader(new RadialGradient(w * .12f, -r * .08f, r * .62f, noite ? 0x33408CFF : 0x335C9DFF, 0, Shader.TileMode.CLAMP));
            l.p[2].setShader(new RadialGradient(w * .95f, h * 1.05f, r * .55f, noite ? 0x2638C6FF : 0x2638B6FF, 0, Shader.TileMode.CLAMP));
        }
        for (Paint p : l.p) c.drawRect(0, 0, w, h, p);
    }

    // ---- As listas de escolha ----

    /** "Nome: o que é", numa lista de escolha: o nome em destaque e a explicação embaixo, menor e mais clara. O texto continua inteiro para quem o ouve */
    public static CharSequence[] duasLinhas(Context c, CharSequence[] itens) {
        int n = 0;
        for (CharSequence s : itens) if (corte(s) > 0) n++;
        if (n < 2 || n * 2 < itens.length) return itens;
        CharSequence[] r = java.util.Arrays.copyOf(itens, itens.length, CharSequence[].class);   // um String[] não guarda texto com formato
        for (int i = 0; i < r.length; i++) {
            int k = corte(r[i]);
            if (k < 0) continue;
            SpannableStringBuilder s = new SpannableStringBuilder(r[i]);
            s.insert(k + 2, "\n");
            s.setSpan(new StyleSpan(Typeface.BOLD), 0, k, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            s.setSpan(new Some(), k, k + 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            s.setSpan(new RelativeSizeSpan(.82f), k + 3, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            s.setSpan(new ForegroundColorSpan(PUi.col(c, R.color.pn_text_2)), k + 3, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            r[i] = s;
        }
        return r;
    }
    private static int corte(CharSequence s) { int k = s == null || s instanceof Spanned ? -1 : s.toString().indexOf(": "); return k > 0 && k <= 32 && s.length() > k + 8 ? k : -1; }

    /** Os dois-pontos que sobram no fim do nome: lidos em voz alta, mas não desenhados */
    private static final class Some extends ReplacementSpan {
        @Override public int getSize(Paint p, CharSequence t, int a, int b, Paint.FontMetricsInt m) { return 0; }
        @Override public void draw(Canvas c, CharSequence t, int a, int b, float x, int alto, int y, int baixo, Paint p) { }
    }
}
