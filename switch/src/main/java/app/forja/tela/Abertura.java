// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;

import dev.peanuts.app.R;
import dev.peanuts.ui.Fogo;
import dev.peanuts.ui.PUi;

/**
 * A tela de um jogo que está abrindo, a mesma no PS2, no Super Nintendo, no Nintendo 64 e no Wii U: as Tochas, a capa, o nome e a forja acesa. A dos jogos de Switch
 * (dev.peanuts.ui.StartCover e PrepareCover) usa o mesmo fundo, as mesmas cores e os mesmos tamanhos.
 */
public final class Abertura extends FrameLayout {
    private final Tochas fundo;
    private final String nome;
    private String linha;
    private int fogo = 100;
    private Fogo forja;
    private final Bitmap capa;
    private View meio;
    private TextView diz;
    private boolean saiu;

    public Abertura(Context c, String capa, String nome, String linha) {
        super(c);
        this.nome = nome; this.linha = linha; this.capa = le(capa, capaPx(c));
        fundo = new Tochas(c);
        addView(fundo, new LayoutParams(-1, -1));
        monta();
    }

    private void monta() {
        if (meio != null) removeView(meio);
        Context c = escuro(getContext());
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = PUi.dp(c, 20);
        l.setPadding(p, p, p, p);
        l.setClipToPadding(false); l.setClipChildren(false);
        if (capa != null) {
            ImageView v = new ImageView(c);
            v.setImageBitmap(capa);
            v.setAdjustViewBounds(true);
            moldura(v);
            int alto = capaPx(c);
            float q = capa.getWidth() / (float) capa.getHeight();   // as caixas de cada console têm formatos diferentes: a capa aparece inteira
            l.addView(v, new LinearLayout.LayoutParams(Math.round(q > 1.35f ? alto * 1.35f : alto * q), Math.round(q > 1.35f ? alto * 1.35f / q : alto)));
        }
        if (nome != null && !nome.isEmpty()) { LinearLayout.LayoutParams n = new LinearLayout.LayoutParams(-2, -2); n.topMargin = PUi.dp(c, 16); l.addView(nome(c, nome), n); }
        Fogo f = forja = new Fogo(c);
        f.andamento(fogo, false);
        int lado = PUi.dp(c, capa != null ? 60 : 104);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(lado, lado);
        fp.topMargin = PUi.dp(c, 10);
        l.addView(f, fp);
        diz = linha(c, linha);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-2, -2);
        dp.topMargin = PUi.dp(c, 6);
        l.addView(diz, dp);
        meio = l;
        addView(l, new LayoutParams(-2, -2, Gravity.CENTER));
    }

    /** Um trabalho antes de abrir: a frase, e o fogo que cresce com ele, de 0 a 100 */
    public void anda(String frase, int quanto) { linha = frase; fogo = quanto; diz.setText(frase); forja.andamento(quanto, false); }

    @Override protected void onConfigurationChanged(Configuration n) { super.onConfigurationChanged(n); monta(); }

    /** A imagem do jogo apareceu: a tela some e sai da janela, para não custar nada ao jogo */
    public void some() {
        if (saiu) return;
        saiu = true;
        fundo.anda(false);
        animate().alpha(0f).setDuration(260).withEndAction(this::tira).start();
        postDelayed(this::tira, 600);   // com as animações desligadas ou a janela parada
    }
    private void tira() { setVisibility(GONE); if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this); }

    // ---- As peças, também da tela de Switch ----

    /** As cores do Forja no escuro, em qualquer tema e no modo claro também: o fundo é azul sempre */
    public static Context escuro(Context c) {
        ContextThemeWrapper w = new ContextThemeWrapper(c, R.style.Theme_Peanuts);
        Configuration k = new Configuration();
        k.uiMode = Configuration.UI_MODE_NIGHT_YES | c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK;
        w.applyOverrideConfiguration(k);
        return w;
    }

    /** O tamanho da capa: maior no tablet, e menor no celular deitado, para o resto caber */
    public static int capaPx(Context c) {
        Configuration k = c.getResources().getConfiguration();
        return PUi.dp(c, Math.max(140, Math.min(320, Math.round(Math.min(k.screenWidthDp, k.screenHeightDp) * 0.42f))));
    }

    public static TextView nome(Context escuro, String s) {
        TextView t = PUi.text(escuro, s, 22, R.color.pn_text, 700);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setMaxWidth(PUi.dp(escuro, 420));
        return t;
    }

    public static TextView linha(Context escuro, String s) {
        TextView t = PUi.text(escuro, s, 14, R.color.pn_text, 500);
        t.setAlpha(0.78f);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    /** Cantos redondos, sombra e um fio de luz em volta */
    public static void moldura(View v) {
        float r = PUi.dp(v.getContext(), 18);
        v.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View x, Outline o) { o.setRoundRect(0, 0, x.getWidth(), x.getHeight(), r); } });
        v.setClipToOutline(true);
        v.setElevation(PUi.dp(v.getContext(), 10));
        v.setForeground(fio(v.getContext(), r));
    }

    public static GradientDrawable fio(Context c, float raio) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(raio);
        g.setStroke(PUi.dp(c, 1.5f), 0x808FD0FF);
        return g;
    }

    private static Bitmap le(String caminho, int px) {
        if (caminho == null || !new File(caminho).isFile()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(caminho, o);
        o.inSampleSize = 1;
        while (o.outHeight / (o.inSampleSize * 2) >= px) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(caminho, o);
    }
}
