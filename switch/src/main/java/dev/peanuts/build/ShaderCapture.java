package dev.peanuts.build;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/** Internal preparation mode of the non-exported GameActivity; never a normal play session. */
public final class ShaderCapture {
    private static final String DIR = "pn_capture_dir", SAVE = "pn_capture_save", KEYS = "pn_capture_keys";
    private ShaderCapture() {}

    static Intent intent(android.content.Context c, String title, File game, File pack, File dir, File save, String keys) {
        return new Intent().setClassName(c.getPackageName(), "dev.peanuts.app.GameActivity")
                .putExtra("title_id", title).putExtra("name", game.getName()).putExtra("game", game.getPath())
                .putExtra("pack", pack.getPath()).putExtra(DIR, dir.getPath()).putExtra(SAVE, save.getPath()).putExtra(KEYS, keys == null ? "" : keys)
                .putExtra("no_pause", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
    }

    public static boolean active(Activity a) { return a.getIntent().hasExtra(DIR); }

    public static File save(Activity a) throws IOException {
        if (!active(a)) return null;
        File save = new File(a.getIntent().getStringExtra(SAVE));
        if (!save.isDirectory() && !save.mkdirs()) throw new IOException("O fim da preparação dos gráficos não conseguiu criar a pasta.");
        return save;
    }

    public static void environment(Activity a, List<String> env) {
        if (!active(a)) return;
        // A preparation boot gets no player's save (nor a shared one, which it would push back over the player's), companion or sound, and no scripted input but the profile's own capture_keys.
        // use the host's single default account; a multi-user selector would wait for input during Build.
        env.removeIf(s -> s.startsWith("DM_KEYS=") || s.startsWith("DM_SAVE=") || s.startsWith("DM_SAVE_SYNC=") || s.startsWith("DM_GLSLC_CAPTURE=")
                || s.startsWith("DM_AUDIO=") || s.startsWith("PN_COMPANION=")
                || s.startsWith("DM_USERS=") || s.startsWith("DM_USER="));
        env.add("DM_SAVE=" + a.getIntent().getStringExtra(SAVE));
        env.add("DM_GLSLC_CAPTURE=" + a.getIntent().getStringExtra(DIR));
        env.add("DM_AUDIO=0");
        env.add("PN_COMPANION=off");
        // The empty save can leave a game on a first-run screen that waits for a button (issue #111): the profile's presses get it past
        String keys = a.getIntent().getStringExtra(KEYS);
        if (keys != null && !keys.isEmpty()) env.add("DM_KEYS=" + keys);
    }

    /** Keep the rendering surface alive underneath an opaque preparation screen. */
    public static void cover(Activity a, FrameLayout root) {
        if (!active(a)) return;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setClickable(true);
        dev.peanuts.ui.Fogo forja = new dev.peanuts.ui.Fogo(a);
        forja.andamento(100, false);
        int lado = Math.round(96 * a.getResources().getDisplayMetrics().density);
        box.addView(forja, new LinearLayout.LayoutParams(lado, lado));
        TextView text = new TextView(a);
        text.setText("Terminando de preparar os gráficos\n\nEsta etapa termina sozinha.");
        text.setGravity(Gravity.CENTER);
        text.setTextColor(Color.WHITE);
        text.setTextSize(20);
        int pad = Math.round(24 * a.getResources().getDisplayMetrics().density);
        text.setPadding(pad, pad, pad, pad);
        box.addView(text);
        Button cancel = new Button(a);
        cancel.setText("Cancelar");
        cancel.setOnClickListener(v -> cancel(a));
        box.addView(cancel, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(new app.forja.tela.Tochas(a), new FrameLayout.LayoutParams(-1, -1));
        root.addView(box, new FrameLayout.LayoutParams(-1, -1));
    }

    public static void cancel(Activity a) {
        a.startService(new Intent(a, BuildService.class).setAction(BuildService.ACTION_CANCEL));
    }

    public static void failure(Activity a, String why) {
        try { Files.write(error(new File(a.getIntent().getStringExtra(DIR))).toPath(), why.getBytes(StandardCharsets.UTF_8)); }
        catch (IOException e) { android.util.Log.w("peanuts.build", "capture error: " + e); }
    }

    private static final String NOT_READY = "Este aparelho ainda não consegue abrir o jogo, então a preparação dos gráficos não pode terminar. ";

    /** {@link #failure}'s reason on a phone that fails the readiness check, in a player's words: missing "Missing: a, b", otherDriver whether the app has other
     *  GPU drivers for this GPU; line, the check's line for the log */
    public static String notReady(String missing, boolean otherDriver, String line) {
        return NOT_READY + missing + "." + (otherDriver ? " Outro driver de vídeo pode ter o que falta: escolha um em Ajustes › Driver de vídeo e toque em Repetir." : "") + "\n" + line;
    }

    /** What the build says for the reason the game's side wrote: the card shows the first line, Details the rest */
    static String failed(String why) { return why.startsWith(NOT_READY) ? why : "A preparação dos gráficos parou. " + Prepare.RETRY_SHARE + "\n" + why; }

    static File error(File dir) { return new File(dir, "capture-error.txt"); }
}
