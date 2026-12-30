// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import dev.peanuts.app.PeanutBackgroundView;
import dev.peanuts.app.R;
import dev.peanuts.ui.Icons;
import dev.peanuts.ui.PUi;

/** The pieces Forja's pages are made of, on top of Peanuts' own kit (PUi), so both consoles look like one app and follow the same theme */
public final class Tela {
    private Tela() {}

    /** A page of its own: the background, a scrolling column and the header with Back */
    /** The app's own mark, in place of Peanuts' */
    public static View selo(Context c, int dp) {
        ImageView v = new ImageView(c);
        v.setImageResource(dev.peanuts.app.R.drawable.selo_forja);
        v.setLayoutParams(new LinearLayout.LayoutParams(PUi.dp(c, dp), PUi.dp(c, dp)));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    public static LinearLayout pagina(Activity a, String titulo, String linha) {
        a.getWindow().setDecorFitsSystemWindows(false);
        FrameLayout frame = new FrameLayout(a);
        frame.setBackgroundColor(PUi.col(a, R.color.pn_bg));
        frame.addView(new PeanutBackgroundView(a), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout c = PUi.page(a, frame, 900);
        c.addView(PUi.header(a, PUi.back(a, v -> a.finish()), titulo, linha, null));
        a.setContentView(frame);
        dev.peanuts.app.PadFocus.watch(a.getWindow());
        return c;
    }

    public static LinearLayout cartao(LinearLayout pai, String secao) {
        if (secao != null) PUi.add(pai, PUi.section(pai.getContext(), secao), 24);
        LinearLayout c = PUi.listCard(pai.getContext());
        return PUi.add(pai, c, 10);
    }

    /** A list row with one of Peanuts' icons in its tile */
    public static PUi.Setting linha(LinearLayout cartao, String icone, String titulo, CharSequence valor, View.OnClickListener l) {
        Context c = cartao.getContext();
        PUi.Setting s = new PUi.Setting(c, "", titulo, l);
        Icons.tile((TextView) s.view.getChildAt(0), icone);
        s.value(valor);
        s.value.setMaxLines(4);
        if (l != null) s.chevron(c);
        cartao.addView(s.view);
        return s;
    }

    /** O driver de vídeo deste console ou, com a chave de um jogo, só dele. A mesma tela para todos (dev.peanuts.ui.DriverActivity) */
    static void driver(Activity a, LinearLayout cartao, app.forja.core.Pastas.Console k, String jogo, String nome) {
        linha(cartao, "cpu", "Driver de vídeo", dev.peanuts.app.Drivers.resumo(a, k, jogo), v -> a.startActivity(dev.peanuts.ui.DriverActivity.intencao(a, k, jogo, nome)));
    }

    /** Green or red, said in words too: the colour alone would not reach everyone */
    static TextView estado(Context c, boolean bom, String texto) {
        TextView t = PUi.status(c, texto, bom ? R.color.pn_leaf : R.color.pn_danger);
        return t;
    }

    static ImageView capaVazia(Context c, float raioDp) {
        ImageView v = new ImageView(c);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v.setBackgroundColor(PUi.col(c, R.color.pn_tint));
        v.setClipToOutline(true);
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View x, Outline o) { o.setRoundRect(0, 0, x.getWidth(), x.getHeight(), PUi.dp(c, raioDp)); }
        });
        return v;
    }

    /** A PS2 game as a tile: its cover (its name while there is none) with the name under it */
    static View jogo(Context c, JogosPs2.Jogo j, int larguraPx, View.OnClickListener l) {
        return jogo(c, j.nome, j.ps1 ? " (PS1)" : "", j.ps1 ? "PlayStation 1" : "PlayStation 2", quando -> JogosPs2.capa(c, j, quando), larguraPx, l);
    }
    static View jogo(Context c, JogosMais.Jogo j, int larguraPx, View.OnClickListener l) { return jogo(c, j.nome, "", JogosMais.nome(j.console), quando -> JogosMais.capa(c, j, quando), larguraPx, l); }

    private static View jogo(Context c, String nome, String depois, String console, java.util.function.Consumer<JogosPs2.Capa> busca, int larguraPx, View.OnClickListener l) {
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        FrameLayout f = new FrameLayout(c);   // quadrada, como as de Switch: a capa inteira sobre ela mesma desfocada
        ImageView fundo = capaVazia(c, 16);
        fundo.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(PUi.dp(c, 12), PUi.dp(c, 12), android.graphics.Shader.TileMode.CLAMP));
        FrameLayout moldura = new FrameLayout(c);
        moldura.setClipToOutline(true);
        moldura.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View x, Outline o) { o.setRoundRect(0, 0, x.getWidth(), x.getHeight(), PUi.dp(c, 16)); }
        });
        moldura.addView(fundo, new FrameLayout.LayoutParams(larguraPx, larguraPx));
        View sombra = new View(c);
        sombra.setBackgroundColor(0x40050A18);
        moldura.addView(sombra, new FrameLayout.LayoutParams(larguraPx, larguraPx));
        ImageView capa = new ImageView(c);
        capa.setScaleType(ImageView.ScaleType.FIT_CENTER);
        moldura.addView(capa, new FrameLayout.LayoutParams(larguraPx, larguraPx));
        f.addView(moldura, new FrameLayout.LayoutParams(larguraPx, larguraPx));
        TextView semCapa = PUi.text(c, nome, 14, R.color.pn_text, 700);
        semCapa.setGravity(Gravity.CENTER);
        semCapa.setPadding(PUi.dp(c, 8), 0, PUi.dp(c, 8), 0);
        f.addView(semCapa, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        busca.accept(b -> { capa.setImageBitmap(b); fundo.setImageBitmap(b); semCapa.setVisibility(View.GONE); });
        col.addView(f, new LinearLayout.LayoutParams(larguraPx, larguraPx));
        TextView n = PUi.text(c, nome + depois, 14, R.color.pn_text, 600);
        n.setMaxLines(2);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        PUi.add(col, n, 6);
        col.setPadding(PUi.dp(c, 4), PUi.dp(c, 4), PUi.dp(c, 4), PUi.dp(c, 6));
        col.setBackground(PUi.ripple(c, PUi.round(Color.TRANSPARENT, PUi.dp(c, 16), 0, 0)));
        col.setClickable(true);
        col.setFocusable(true);
        col.setContentDescription(nome + ", " + console);
        col.setOnClickListener(l);
        return col;
    }

    public static Drawable icone(Context c, String nome) { return Icons.get(c, nome, Icons.Ink.NORMAL); }
}
