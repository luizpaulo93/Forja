package dev.peanuts.ui;

import app.forja.tela.Abertura;
import app.forja.tela.Tochas;
import dev.peanuts.app.R;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.File;
import java.util.Locale;

/**
 * The screen over the game while its shaders are prepared before it starts (GameActivity.prewarmTick: the startup prewarm's pipelines, then the shader
 * parts of the game's programs, vka_pso.c pp_prepare; minutes for a large game, once per GPU driver). The torches, the game's
 * cover beside the forge, whose fire grows as the count goes up, the game's name, the app's progress strip with the count, and a line saying it happens once.
 */
public final class PrepareCover extends FrameLayout {
    private final Fogo peanut;
    private final ProgressBar bar;
    private final TextView count;
    private final Tochas back;

    private boolean skipped, closed;

    /** driver: the GPU driver's name as the settings show it, null for the system's; playAnyway: the step stops and the game starts; close: the game is left */
    public PrepareCover(Activity a, String titleId, String name, String driver, Runnable playAnyway, Runnable close) {
        super(a);
        setClickable(true);   // nothing under it takes a touch
        Context cor = Abertura.escuro(a);
        back = new Tochas(a);
        addView(back, new LayoutParams(-1, -1));

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = PUi.dp(a, 24);
        col.setPadding(pad, pad, pad, pad);

        // a capa e, ao lado, a forja, com o fogo que cresce com a contagem
        Bitmap icon = cover(a, titleId);
        boolean baixa = a.getResources().getConfiguration().screenHeightDp < 480;
        int side = baixa ? PUi.dp(a, 116) : Abertura.capaPx(a), nut = PUi.dp(a, baixa ? 92 : 124);
        LinearLayout art = new LinearLayout(a);
        art.setGravity(Gravity.CENTER_VERTICAL);
        art.setClipChildren(false);
        if (icon != null) {
            ImageView img = new ImageView(a);
            img.setImageBitmap(icon);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            final float r = PUi.dp(a, 18);
            img.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); } });
            img.setClipToOutline(true);
            img.setElevation(PUi.dp(a, 6));
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(side, side);
            ip.rightMargin = PUi.dp(a, 22);
            art.addView(img, ip);
        }
        peanut = new Fogo(a);
        art.addView(peanut, new LinearLayout.LayoutParams(nut, nut));
        col.addView(art, new LinearLayout.LayoutParams(-2, -2));

        if (name != null && !name.isEmpty() && !"null".equals(name)) {
            TextView title = Abertura.nome(cor, name);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(PUi.dp(a, 420), -2);
            tp.topMargin = PUi.dp(a, 18);
            col.addView(title, tp);
        }
        bar = Strip.of(cor, 0x40FFFFFF, false);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(PUi.dp(a, 340), -2);
        bp.topMargin = PUi.dp(a, 16);
        col.addView(bar, bp);
        count = PUi.text(cor, "Preparando os shaders", 15, R.color.pn_text, 500);
        count.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
        cp.topMargin = PUi.dp(a, 10);
        col.addView(count, cp);
        TextView drv = Abertura.linha(cor, driver == null ? "Para o driver de vídeo do sistema" : "Para o driver de vídeo " + driver);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-2, -2);
        dp.topMargin = PUi.dp(a, 6);
        col.addView(drv, dp);
        TextView once = Abertura.linha(cor, "Isto acontece uma vez para cada driver de vídeo. Depois o jogo abre na hora.");
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(-2, -2);
        op.topMargin = PUi.dp(a, 14);
        col.addView(once, op);

        addView(col, new LayoutParams(-2, -2, Gravity.CENTER));

        // Top right, as Home's header: Play anyway (what is prepared so far is kept, the rest at the next start) and Close
        LinearLayout actions = new LinearLayout(a);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        final View[] play = new View[1];
        play[0] = Library.headerAction(a, R.drawable.ic_play, "Jogar assim mesmo", "Jogar assim mesmo: abre o jogo agora e prepara o resto na próxima vez", null, v -> {
            if (skipped) return;
            skipped = true;
            play[0].setAlpha(0.4f);
            count.setText("Terminando o shader em andamento, depois o jogo abre");   // (a large one can take most of a minute)
            playAnyway.run();
        });
        legenda(play[0]);
        actions.addView(play[0], PUi.wrap());
        View shut = Library.headerAction(a, R.drawable.ic_close, "Fechar", "Fechar: sai do jogo. Os shaders preparados até o último meio minuto ficam guardados", null, v -> { if (closed) return; closed = true; close.run(); });
        legenda(shut);
        LinearLayout.LayoutParams sp = PUi.wrap();
        sp.leftMargin = PUi.dp(a, 14);
        actions.addView(shut, sp);
        LayoutParams ap = new LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        ap.topMargin = PUi.dp(a, 16); ap.rightMargin = PUi.dp(a, 20);
        addView(actions, ap);
    }

    /** O texto sob o botão, claro: o azul do tema some neste fundo */
    private static void legenda(View botao) { View t = ((LinearLayout) botao).getChildAt(1); if (t instanceof TextView) ((TextView) t).setTextColor(0xFFEAF4FF); }

    /** done of total, from the host (Native.prewarmProgress) */
    public void set(int done, int total) {
        if (total <= 0 || skipped) return;
        if (done > total) done = total;
        bar.setMax(total);
        bar.setProgress(done);
        count.setText(PUi.joined("Preparando os shaders", String.format(new Locale("pt", "BR"), "%,d de %,d", done, total), (int) (100L * done / total) + "%"));
        peanut.andamento((int) (100L * done / total), false);
    }

    private static Bitmap cover(Context c, String titleId) {
        if (titleId == null || titleId.isEmpty() || "null".equals(titleId)) return null;
        File f = new File(c.getFilesDir(), "icons/" + titleId + ".png");
        if (!f.isFile()) return null;
        // about twice the 176 dp it is shown at: a full-size icon is not decoded whole
        int target = Math.round(352 * c.getResources().getDisplayMetrics().density);
        BitmapFactory.Options b = new BitmapFactory.Options(); b.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), b);
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 1;
        while (o.inSampleSize < 16 && b.outWidth / (o.inSampleSize * 2) >= target && b.outHeight / (o.inSampleSize * 2) >= target) o.inSampleSize *= 2;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }
}
