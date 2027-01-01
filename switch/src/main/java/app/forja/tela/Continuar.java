// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.Calendar;
import java.util.Date;

import dev.peanuts.app.R;
import dev.peanuts.launch.PlayLedger;
import dev.peanuts.ui.PUi;

/** O cartão Continuar, no alto da tela inicial: o último jogo aberto, de qualquer console, com a arte dele ao fundo */
public final class Continuar {
    private Continuar() {}

    /** O último jogo de um console */
    public static final class Jogo {
        final String console, chave, nome; final long quando, tempo; final Bitmap capa; final Runnable joga, abre;
        public Jogo(boolean ps2, String chave, String nome, long quando, long tempo, Bitmap capa, Runnable joga, Runnable abre) { this(ps2 ? "PS2" : "Switch", chave, nome, quando, tempo, capa, joga, abre); }
        Jogo(String console, String chave, String nome, long quando, long tempo, Bitmap capa, Runnable joga, Runnable abre) {
            this.console = console; this.chave = chave; this.nome = nome; this.quando = quando; this.tempo = tempo; this.capa = capa; this.joga = joga; this.abre = abre;
        }
        /** Continuar volta ao ponto exato */
        boolean ponto;
        Jogo ponto(boolean v) { ponto = v; return this; }
        String marca() { return ponto + "|" + chave + "|" + nome + "|" + quando / 60_000 + "|" + tempo / 60_000 + "|" + (capa != null); }
    }

    /** As cores não seguem o tema: o cartão é sempre escuro, por cima de qualquer arte, e o texto se lê igual de dia e de noite */
    private static final int FUNDO = 0xFF0A1224, TEXTO = 0xFFF3F8FF, TEXTO2 = 0xFFC3D3EE, CHAMA = 0xFF7CC4FF;

    /** A altura é a do texto, que é o último filho; a arte e o véu atrás dele a seguem já na primeira medida, e nunca aparecem depois */
    private static final class Moldura extends FrameLayout {
        Moldura(Context c) { super(c); }
        @Override protected void onMeasure(int w, int h) {
            View l = getChildAt(getChildCount() - 1);
            int larg = MeasureSpec.getSize(w);
            l.measure(MeasureSpec.makeMeasureSpec(larg, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            for (int i = 0; i < getChildCount() - 1; i++) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(larg, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(l.getMeasuredHeight(), MeasureSpec.EXACTLY));
            setMeasuredDimension(larg, l.getMeasuredHeight());
        }
    }

    static View cartao(Context c, Jogo j, java.util.function.Consumer<JogosPs2.Capa> busca) {
        int larg = c.getResources().getConfiguration().screenWidthDp;
        boolean largo = larg >= 600;
        FrameLayout f = new Moldura(c);
        GradientDrawable chao = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {0xFF123072, FUNDO});
        f.setBackground(chao);
        float raio = PUi.dp(c, 24);
        f.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), raio); } });
        f.setClipToOutline(true);

        ImageView arte = new ImageView(c);
        arte.setScaleType(ImageView.ScaleType.CENTER_CROP);
        arte.setRenderEffect(RenderEffect.createBlurEffect(PUi.dp(c, 14), PUi.dp(c, 14), Shader.TileMode.CLAMP));
        arte.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        f.addView(arte, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));   // a altura vem do que está por cima (Moldura)
        View veu = new View(c);
        veu.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0xF20A1224, 0xD90A1224, 0x8C0A1838}));
        f.addView(veu, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));

        LinearLayout l = PUi.row(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        int p = PUi.dp(c, largo ? 20 : 14);
        l.setPadding(p, p, p, p);
        int alto = PUi.dp(c, largo ? 148 : 112);
        ImageView capa = Tela.capaVazia(c, 14);
        capa.setBackgroundColor(0x33FFFFFF);
        l.addView(capa, new LinearLayout.LayoutParams(j.console.equals("Switch") ? alto : j.console.equals("SNES") || j.console.equals("N64") ? alto * 13 / 10 : alto * 10 / 14, alto));

        LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        LinearLayout topo = PUi.row(c);
        TextView sobre = PUi.text(c, "Continuar", largo ? 15 : 13, R.color.pn_text, 800);
        sobre.setTextColor(CHAMA);
        topo.addView(sobre);
        TextView console = PUi.text(c, j.console, 11, R.color.pn_text, 700);
        console.setTextColor(TEXTO);
        console.setBackground(PUi.round(0x33FFFFFF, PUi.dp(c, 8), 0, 0));
        console.setPadding(PUi.dp(c, 8), PUi.dp(c, 2), PUi.dp(c, 8), PUi.dp(c, 2));
        LinearLayout.LayoutParams cp = PUi.wrap();
        cp.setMarginStart(PUi.dp(c, 8));
        topo.addView(console, cp);
        t.addView(topo);
        TextView n = PUi.text(c, j.nome, largo ? 24 : 18, R.color.pn_text, 800);
        n.setTextColor(TEXTO);
        n.setMaxLines(2);
        n.setEllipsize(TextUtils.TruncateAt.END);
        PUi.add(t, n, 4);
        TextView d = PUi.text(c, linha(j), largo ? 14 : 13, R.color.pn_text, 500);
        d.setTextColor(TEXTO2);
        d.setMaxLines(2);
        PUi.add(t, d, 4);
        LinearLayout.LayoutParams tp = PUi.weight();
        tp.setMarginStart(PUi.dp(c, largo ? 20 : 14));
        View botao = botao(c, largo, j);
        if (largo) {
            l.addView(t, tp);
            LinearLayout.LayoutParams bp = PUi.wrap();
            bp.setMarginStart(PUi.dp(c, 16));
            l.addView(botao, bp);
        } else {
            PUi.add(t, botao, 10, PUi.wrap());
            l.addView(t, tp);
        }
        f.addView(l, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        JogosPs2.Capa poe = b -> { capa.setImageBitmap(b); arte.setImageBitmap(b); };
        if (j.capa != null) poe.veio(j.capa);
        else if (busca != null) busca.accept(poe);

        f.setClickable(true);
        f.setFocusable(false);   // o controle vai direto no botão
        f.setForeground(PUi.ripple(c, PUi.round(Color.TRANSPARENT, raio, 0, 0)));
        f.setContentDescription("Página de " + j.nome);
        f.setOnClickListener(v -> j.abre.run());
        return f;
    }

    private static View botao(Context c, boolean largo, Jogo j) {
        TextView b = PUi.text(c, "Continuar", largo ? 17 : 15, R.color.pn_text, 800);
        b.setTextColor(0xFF04102B);
        b.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.drawable.Drawable i = c.getDrawable(R.drawable.ic_play).mutate();
        i.setTint(0xFF04102B);
        int s = PUi.dp(c, largo ? 20 : 18);
        i.setBounds(0, 0, s, s);
        b.setCompoundDrawablesRelative(i, null, null, null);
        b.setCompoundDrawablePadding(PUi.dp(c, 8));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0xFF4C9DFF, 0xFF5CE1FF});
        g.setCornerRadius(PUi.dp(c, 999));
        b.setBackground(PUi.ripple(c, g));
        b.setPadding(PUi.dp(c, largo ? 24 : 16), PUi.dp(c, largo ? 14 : 10), PUi.dp(c, largo ? 28 : 20), PUi.dp(c, largo ? 14 : 10));
        b.setClickable(true);
        b.setFocusable(true);
        b.setContentDescription("Continuar " + j.nome);
        b.setOnClickListener(v -> j.joga.run());
        return b;
    }

    /** "3 h 20 min de jogo · hoje, 14:05" */
    private static String linha(Jogo j) {
        String q = quando(j.quando);
        if (j.ponto) return (j.tempo >= 60_000 ? PlayLedger.text(j.tempo) + " de jogo · " : "") + (j.console.equals("Switch") ? "pausado, volta ao mesmo ponto" : "volta ao ponto exato");
        return j.tempo >= 60_000 ? PlayLedger.text(j.tempo) + " de jogo" + (q.isEmpty() ? "" : " · " + q) : q.isEmpty() ? "" : Character.toUpperCase(q.charAt(0)) + q.substring(1);
    }

    static String quando(long ms) {
        if (ms <= 0) return "";
        Calendar agora = Calendar.getInstance(), d = Calendar.getInstance();
        d.setTimeInMillis(ms);
        String hora = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(ms));
        long dia = (zero(agora) - zero(d) + 43_200_000L) / 86_400_000L;
        return dia <= 0 ? "hoje, " + hora : dia == 1 ? "ontem, " + hora : dia < 7 ? "há " + dia + " dias" : "em " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(ms));
    }

    private static long zero(Calendar c) {
        Calendar z = (Calendar) c.clone();
        z.set(Calendar.HOUR_OF_DAY, 0); z.set(Calendar.MINUTE, 0); z.set(Calendar.SECOND, 0); z.set(Calendar.MILLISECOND, 0);
        return z.getTimeInMillis();
    }
}
