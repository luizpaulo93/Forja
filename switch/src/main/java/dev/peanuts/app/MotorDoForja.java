// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.app;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Qual motor de Switch abre o jogo: o do Forja, que é o oficial compilado aqui com os consertos do Zelda e a leveza de nativo/switch-leve, ou o oficial, que continua no
 * app. O do Forja é o de sempre. Se um jogo fechar sozinho com ele duas vezes seguidas logo depois de abrir, aquele jogo volta ao oficial. Cada jogo também tem a escolha
 * da pessoa, em Avançado.
 */
final class MotorDoForja {
    private MotorDoForja() {}

    private static final String KEY = "motor_forja", QUEDAS = "motor_forja_quedas";
    private static final long COMECO = 90_000;   // uma queda depois disso não é do motor novo mais que de qualquer outra coisa
    private static boolean usa;
    private static File marca;

    static boolean ligado(Context c, String id) { return Prefs.of(c).getBoolean(Prefs.gameKey(KEY, id), true); }
    static void liga(Context c, String id, boolean on) { Prefs.of(c).edit().putBoolean(Prefs.gameKey(KEY, id), on).remove(Prefs.gameKey(QUEDAS, id)).commit(); }

    /** Antes de Native.load, no processo do jogo */
    static void prepara(Context c, String id) {
        marca = new File(c.getFilesDir(), "forja-motor-abrindo");
        if (caiu(c, id)) {
            int n = Prefs.of(c).getInt(Prefs.gameKey(QUEDAS, id), 0) + 1;
            Prefs.of(c).edit().putInt(Prefs.gameKey(QUEDAS, id), n).commit();
            if (n >= 2) {
                liga(c, id, false);
                dev.peanuts.ui.Toasts.makeText(c, "Este jogo fechou sozinho duas vezes. Agora ele abre com o motor original", android.widget.Toast.LENGTH_LONG).show();
            }
        } else if (Prefs.of(c).contains(Prefs.gameKey(QUEDAS, id))) Prefs.of(c).edit().remove(Prefs.gameKey(QUEDAS, id)).commit();
        usa = ligado(c, id);
        if (usa) try { Files.write(marca.toPath(), (id + " " + System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { /* sem a marca, só não volta sozinho */ }
    }
    /** Só para o teste (MovimentoSwitch.prova) */
    static void prova() { usa = true; }
    /** O jogo saiu do jeito normal */
    static void terminou() { if (marca != null) marca.delete(); }

    /** A última partida deste jogo com o motor do Forja acabou numa queda, no começo dela */
    private static boolean caiu(Context c, String id) {
        String[] v;
        try { v = new String(Files.readAllBytes(marca.toPath()), StandardCharsets.UTF_8).trim().split(" "); } catch (IOException e) { return false; }
        marca.delete();
        if (v.length < 2 || !v[0].equals(id)) return false;
        long desde;
        try { desde = Long.parseLong(v[1]); } catch (NumberFormatException e) { return false; }
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        for (ApplicationExitInfo e : am.getHistoricalProcessExitReasons(c.getPackageName(), 0, 16)) {
            if (e.getTimestamp() < desde || e.getTimestamp() > desde + COMECO || e.getProcessName() == null || !e.getProcessName().endsWith(":game")) continue;
            if (e.getReason() == ApplicationExitInfo.REASON_CRASH_NATIVE) return true;
        }
        return false;
    }

    /** O nome de dentro das duas bibliotecas é o das oficiais, então a ponte e o jogo se ligam à que já está aberta */
    static void abre() {
        if (usa) try {
            System.loadLibrary("nxhost_forja");
            try { System.loadLibrary("nxlaunch_forja"); } catch (UnsatisfiedLinkError e) { System.loadLibrary("nxlaunch"); }
            Log.i("Forja", "motor de Switch: o do Forja");
            return;
        } catch (UnsatisfiedLinkError e) { Log.w("Forja", "motor de Switch: o do Forja não abriu, fica o oficial: " + e); }
        System.loadLibrary(MovimentoSwitch.motor() ? "nxhost_movimento" : "nxhost");
        System.loadLibrary("nxlaunch");
        Log.i("Forja", "motor de Switch: o oficial");
    }

    static Ui.Setting linha(MainActivity a, String id) {
        return new Ui.Setting(a, "🔥", "Motor do Forja", null).toggle(a, ligado(a, id), (b, on) -> liga(a, id, on))
                .says("O motor de Switch com os consertos do Zelda e mais leve para aparelhos médios", "O motor original, sem as mudanças do Forja");
    }
}
