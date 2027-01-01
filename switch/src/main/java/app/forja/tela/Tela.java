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
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import dev.peanuts.app.PeanutBackgroundView;
import dev.peanuts.app.R;
import dev.peanuts.ui.Icons;
import dev.peanuts.ui.PUi;

/** The pieces Forja's pages are made of, on top of Peanuts' own kit (PUi), so both consoles look like one app and follow the same theme */
public final class Tela {
    private Tela() {}

    /** The app's own mark, in place of Peanuts' */
    public static View selo(Context c, int dp) {
        ImageView v = new ImageView(c);
        v.setImageResource(dev.peanuts.app.R.drawable.selo_forja);
        v.setLayoutParams(new LinearLayout.LayoutParams(PUi.dp(c, dp), PUi.dp(c, dp)));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    /** A moldura de uma página: fica a mesma enquanto a tela vive. O que muda é a folha por cima do fundo */
    private static final class Moldura extends FrameLayout {
        ScrollView folha; View faixa; FrameLayout nova; boolean quieta, tocando;
        Moldura(Context c) { super(c); }
        @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
            int q = e.getActionMasked();
            tocando = q != android.view.MotionEvent.ACTION_UP && q != android.view.MotionEvent.ACTION_CANCEL;
            return super.dispatchTouchEvent(e);
        }
    }

    /**
     * A page of its own: the background, a scrolling column and the header with Back. Feita de novo na mesma tela, a folha nova só entra inteira, no lugar e na altura da
     * velha, entre um quadro e outro: nada pisca
     */
    public static LinearLayout pagina(Activity a, String titulo, String linha) { return pagina(a, titulo, linha, false, 900); }
    /** O mesmo, para uma página que se refaz a cada aviso do app: se nada do que se vê mudou, a folha de antes continua. Só para quem não guarda nenhuma vista dela */
    static LinearLayout paginaQuieta(Activity a, String titulo, String linha) { return pagina(a, titulo, linha, true, 900); }
    /** A de um jogo, que usa a largura toda do tablet deitado (Visual.colunas) */
    static LinearLayout paginaDoJogo(Activity a, String titulo) { return pagina(a, titulo, null, true, Visual.limite(a)); }

    private static LinearLayout pagina(Activity a, String titulo, String linha, boolean quieta, int largura) {
        ViewGroup raiz = a.findViewById(android.R.id.content);
        Moldura m = raiz != null && raiz.getChildCount() > 0 && raiz.getChildAt(0) instanceof Moldura ? (Moldura) raiz.getChildAt(0) : null;
        FrameLayout frame = m == null ? new Moldura(a) : new FrameLayout(a);
        if (m == null) {
            a.getWindow().setDecorFitsSystemWindows(false);
            frame.setBackgroundColor(PUi.col(a, R.color.pn_bg));
            frame.addView(new PeanutBackgroundView(a), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        int em = frame.getChildCount();
        LinearLayout c = PUi.page(a, frame, largura);
        c.addView(PUi.header(a, PUi.back(a, v -> a.finish()), titulo, linha, null));
        if (m == null) {
            ((Moldura) frame).folha = (ScrollView) frame.getChildAt(em); ((Moldura) frame).faixa = frame.getChildAt(em + 1);
            a.setContentView(frame);
            dev.peanuts.app.PadFocus.watch(a.getWindow());
            return c;
        }
        boolean esperava = m.nova != null;
        m.nova = frame; m.quieta = quieta;   // pedida duas vezes antes de entrar, só a última vale
        if (!esperava) m.post(() -> troca(m));
        return c;
    }

    private static void troca(Moldura m) {
        if (m.tocando && m.isAttachedToWindow()) { m.postDelayed(() -> troca(m), 80); return; }   // com o dedo na tela, a troca engoliria o toque
        FrameLayout n = m.nova;
        m.nova = null;
        ScrollView folha = (ScrollView) n.getChildAt(0), velha = m.folha; View faixa = n.getChildAt(1);
        if (m.quieta) {
            String a = marca(velha), b = marca(folha);
            if (a.equals(b)) return;
            int i = 0; while (i < a.length() && i < b.length() && a.charAt(i) == b.charAt(i)) i++;
            android.util.Log.i(Forja.TAG, "página: mudou em " + b.substring(Math.max(0, i - 60), Math.min(b.length(), i + 40)).replace('\n', ' '));
        }
        View foco = velha.isInTouchMode() ? null : velha.findFocus();
        int lugar = foco == null ? -1 : velha.getFocusables(View.FOCUS_FORWARD).indexOf(foco), y = velha.getScrollY();
        n.removeAllViews();
        folha.setPadding(velha.getPaddingLeft(), velha.getPaddingTop(), velha.getPaddingRight(), velha.getPaddingBottom());
        faixa.getLayoutParams().height = m.faixa.getLayoutParams().height;
        int em = m.indexOfChild(velha);
        m.addView(folha, em, velha.getLayoutParams());
        m.addView(faixa, em + 1);
        m.removeView(velha); m.removeView(m.faixa);
        m.folha = folha; m.faixa = faixa;
        m.requestApplyInsets();
        if (y > 0) antesDoQuadro(folha, () -> folha.scrollTo(0, y));
        if (lugar >= 0) { java.util.ArrayList<View> l = folha.getFocusables(View.FOCUS_FORWARD); if (lugar < l.size()) l.get(lugar).requestFocus(); }
    }

    /** Uma vez, com a vista já medida e antes de o primeiro quadro dela aparecer */
    static void antesDoQuadro(View v, Runnable r) {
        View.OnAttachStateChangeListener quando = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View x) {
                x.removeOnAttachStateChangeListener(this);
                x.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                    @Override public boolean onPreDraw() { x.getViewTreeObserver().removeOnPreDrawListener(this); r.run(); return true; }
                });
            }
            @Override public void onViewDetachedFromWindow(View x) { }
        };
        if (v.isAttachedToWindow()) quando.onViewAttachedToWindow(v); else v.addOnAttachStateChangeListener(quando);
    }

    /** O que se vê numa folha, em texto. Uma vista desenhada pelo app, que não se sabe ler, conta como mudada */
    private static String marca(View v) { StringBuilder s = new StringBuilder(); marca(v, s); return s.toString(); }
    private static void marca(View v, StringBuilder s) {
        s.append('|').append(v.getClass().getName()).append(v.getVisibility()).append(v.isEnabled()).append(v.isSelected()).append(v.getContentDescription());
        if (v instanceof TextView) s.append(((TextView) v).getText()).append(((TextView) v).getCurrentTextColor());
        if (v instanceof android.widget.Checkable) s.append(((android.widget.Checkable) v).isChecked());
        if (v instanceof android.widget.ProgressBar) s.append(((android.widget.ProgressBar) v).getProgress());
        if (v instanceof ImageView) {
            Drawable d = ((ImageView) v).getDrawable();
            s.append(d instanceof android.graphics.drawable.BitmapDrawable && ((android.graphics.drawable.BitmapDrawable) d).getBitmap() != null ? "b" + ((android.graphics.drawable.BitmapDrawable) d).getBitmap().getGenerationId() : d == null ? "0" : d.getClass().getName());
        }
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) marca(((ViewGroup) v).getChildAt(i), s);
        else if (!(v instanceof TextView) && !(v instanceof ImageView) && !v.getClass().getName().startsWith("android.")) s.append(System.identityHashCode(v));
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
        int alturaPx = Math.round(larguraPx * Visual.alta(console));
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        FrameLayout f = new FrameLayout(c);   // a capa inteira; onde ela não enche a moldura, ela mesma desfocada atrás
        ImageView fundo = capaVazia(c, 14);
        fundo.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(PUi.dp(c, 12), PUi.dp(c, 12), android.graphics.Shader.TileMode.CLAMP));
        FrameLayout moldura = new FrameLayout(c);
        moldura.setClipToOutline(true);
        moldura.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View x, Outline o) { o.setRoundRect(0, 0, x.getWidth(), x.getHeight(), PUi.dp(c, 14)); }
        });
        moldura.addView(fundo, new FrameLayout.LayoutParams(larguraPx, alturaPx));
        View sombra = new View(c);
        sombra.setBackgroundColor(0x40050A18);
        moldura.addView(sombra, new FrameLayout.LayoutParams(larguraPx, alturaPx));
        ImageView capa = new ImageView(c);
        capa.setScaleType(ImageView.ScaleType.FIT_CENTER);
        moldura.addView(capa, new FrameLayout.LayoutParams(larguraPx, alturaPx));
        f.addView(moldura, new FrameLayout.LayoutParams(larguraPx, alturaPx));
        TextView semCapa = PUi.text(c, nome, 14, R.color.pn_text, 700);
        semCapa.setGravity(Gravity.CENTER);
        semCapa.setPadding(PUi.dp(c, 8), 0, PUi.dp(c, 8), 0);
        f.addView(semCapa, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        busca.accept(b -> { capa.setImageBitmap(b); fundo.setImageBitmap(b); semCapa.setVisibility(View.GONE); });
        col.addView(f, new LinearLayout.LayoutParams(larguraPx, alturaPx));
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
