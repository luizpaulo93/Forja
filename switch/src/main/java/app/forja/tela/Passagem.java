// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import app.forja.core.Lugar;
import app.forja.core.Pastas;
import app.forja.core.Pastas.Console;
import app.forja.core.Reparte;
import dev.peanuts.ui.PUi;

/**
 * A passagem entre o aparelho e o cartão SD, de tudo (Cartao) ou de alguns consoles (Onde), é anotada antes do primeiro arquivo. Se o app fechar, o cartão sair ou o
 * aparelho desligar no meio, o Forja continua sozinho ao abrir, do ponto em que parou: os arquivos prontos não vão de novo, e um grande segue do pedaço que já foi (Copia).
 * Quando foi a pessoa que parou, ou o cartão que falhou, ele espera o toque em Continuar. Com a tela apagada ou outro app na frente, a cópia segue.
 */
public final class Passagem extends Service {
    static final String TUDO = "tudo", CONSOLES = "consoles";
    private static final String ANDANDO = "andando", PAROU = "parou", ERRO = "erro", PRONTA = "pronta";

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("forja_passagem", Context.MODE_PRIVATE); }

    // ---- A que está andando ----

    static final class Corre {
        final Context c; final String titulo; volatile boolean parou; private volatile Partida.Espera e; private Activity dona; private long gravou, avisou;
        Corre(Context c, String titulo) { this.c = c; this.titulo = titulo; }
        void diz(String s) { Partida.Espera x = e; if (x != null) x.diz(s); }
        /** false: a pessoa parou */
        boolean anda(String nome, long feito, long total) {
            Partida.Espera x = e;
            if (x != null) { x.anda(nome, feito, total); if (x.parou) parou = true; }
            long t = System.currentTimeMillis();
            if (t - avisou > 2000) { avisou = t; nota(c, titulo, total > 0 ? (int) (feito * 100 / total) : -1); }
            if (t - gravou > 10_000) { boolean primeira = gravou == 0; gravou = t; SharedPreferences.Editor g = p(c).edit().putLong("faltam", Math.max(0, total - feito) / 2); if (!primeira) g.putInt("vezes", 0); g.commit(); }
            return !parou;
        }
    }
    static volatile Corre agora;

    static Corre comeca(Activity a, String tipo, File de, File para, boolean jogos, Set<Console> quais, boolean cartao) {
        Context c = a.getApplicationContext();
        List<String> n = new ArrayList<>(); for (Console k : quais) n.add(k.name());
        p(c).edit().putString("tipo", tipo).putString("de", de.getPath()).putString("para", para.getPath()).putBoolean("jogos", jogos).putString("quais", String.join(",", n)).putBoolean("cartao", cartao).putString("estado", ANDANDO).remove("erro").commit();
        Corre k = new Corre(c, cartao ? "Passando para o cartão SD" : "Trazendo para o aparelho");
        agora = k; tentou = true;
        segura(c);
        liga(a);
        return k;
    }
    /** A tela que está na frente mostra o andamento; a de antes pode ter sido fechada */
    static void liga(Activity a) {
        Corre k = agora;
        if (k == null || k.dona == a) return;
        if (k.e != null) k.e.fecha();
        k.dona = a; k.e = new Partida.Espera(a, k.titulo);
        a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    /** ok: terminou, e não há o que continuar. erro null: foi a pessoa que parou */
    static void acaba(Corre k, boolean ok, String erro) {
        if (ok) limpa(k.c); else p(k.c).edit().putString("estado", erro == null ? PAROU : ERRO).putString("erro", erro).commit();
        agora = null;
        Forja.TELA.post(() -> {
            if (k.e != null) k.e.fecha();
            if (k.dona != null) k.dona.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            solta(k.c);
            Forja.mudou();
        });
    }
    static void limpa(Context c) { p(c).edit().clear().commit(); }
    /** Terminou sem ninguém na tela: o recado fica para a próxima vez */
    static void pronta(Context c, String titulo) { p(c).edit().clear().putString("estado", PRONTA).putString("erro", titulo).commit(); }

    // ---- Continuar ----

    private static boolean tentou;
    static boolean ha(Context c) { return agora == null && p(c).getString("estado", null) != null; }
    private static boolean alcanca(Context c) {
        for (String s : new String[] {p(c).getString("de", ""), p(c).getString("para", "")}) { File k = Lugar.cartao(new File(s)); if (k != null && Cartao.fora(c, k)) return false; }
        return true;
    }
    /** O app abriu, ou o cartão voltou: se a passagem foi cortada, ela continua */
    static void retoma(Activity a) {
        if (agora != null) { liga(a); return; }
        if (tentou || !ANDANDO.equals(p(a).getString("estado", null)) || !Forja.acesso() || !alcanca(a)) return;
        tentou = true;
        int v = p(a).getInt("vezes", 0) + 1;
        p(a).edit().putInt("vezes", v).commit();
        if (v > 3) { p(a).edit().putString("estado", PAROU).commit(); Forja.mudou(); return; }   // cai sempre no mesmo ponto: espera a pessoa
        Log.i(Forja.TAG, "a passagem continua de onde parou, vez " + v);
        Forja.TELA.post(() -> { if (!a.isFinishing() && !a.isDestroyed()) continua(a); });
    }
    private static void continua(Activity a) {
        SharedPreferences p = p(a);
        if (!alcanca(a)) { dev.peanuts.ui.Toasts.makeText(a, "O cartão SD não apareceu", android.widget.Toast.LENGTH_LONG).show(); return; }
        if (TUDO.equals(p.getString("tipo", null))) { Cartao.troca(a, new File(p.getString("para", "")), p.getBoolean("jogos", true), true); return; }
        Set<Console> l = quais(p);
        if (l.isEmpty()) limpa(a); else Onde.leva(a, l, p.getBoolean("cartao", true), Forja::mudou, true);
    }
    private static Set<Console> quais(SharedPreferences p) {
        Set<Console> l = EnumSet.noneOf(Console.class);
        for (Console k : Console.values()) if (("," + p.getString("quais", "") + ",").contains("," + k.name() + ",")) l.add(k);
        return l;
    }
    /** Outro console para o mesmo lugar enquanto há um pela metade: vão os dois */
    static Set<Console> junto(Context c, Set<Console> l, boolean cartao) {
        Set<Console> x = EnumSet.copyOf(l);
        if (ha(c) && CONSOLES.equals(p(c).getString("tipo", null)) && p(c).getBoolean("cartao", true) == cartao) x.addAll(quais(p(c)));
        return x;
    }
    /** Não deu nem para começar de novo: fica o cartão com o motivo */
    static void falhou(Context c, String erro) { if (ha(c)) { p(c).edit().putString("estado", erro == null ? PAROU : ERRO).putString("erro", erro).commit(); Forja.mudou(); } }

    static String marca(Context c) { return agora != null ? "" : p(c).getString("estado", "") + p(c).getString("erro", "") + (ha(c) ? alcanca(c) : ""); }
    /** No alto da tela inicial e em Aparelho ou cartão SD */
    static View cartao(Activity a) {
        if (!ha(a)) return null;
        SharedPreferences p = p(a);
        String e = p.getString("estado", ""), erro = p.getString("erro", null);
        LinearLayout c = PUi.card(a);
        if (e.equals(PRONTA)) {
            PUi.add(c, PUi.heading(a, erro), 0);
            PUi.add(c, PUi.body(a, "O app já abre os jogos de lá. Para apagar as cópias que ficaram, abra Aparelho ou cartão SD, Avançado, Liberar espaço."), 8);
            PUi.add(c, PUi.button(a, "Entendi", PUi.Kind.TONAL, v -> { limpa(a); Forja.mudou(); }), 14);
            return c;
        }
        boolean cartao = p.getBoolean("cartao", true), ca = alcanca(a); long f = p.getLong("faltam", 0);
        PUi.add(c, PUi.heading(a, (cartao ? "A passagem para o cartão SD" : "A volta para o aparelho") + " parou no meio"), 0);
        PUi.add(c, PUi.body(a, (erro == null ? "" : RecebeSaves.primeira(erro) + ". ") + (f > 0 ? "Faltam cerca de " + Forja.tamanho(f) + ". " : "") + (ca ? "Ela continua de onde parou. " : "Coloque o cartão SD para continuar de onde parou. ") + "Nada se perdeu: os jogos seguem abrindo de onde estavam."), 8);
        if (ca) PUi.add(c, PUi.button(a, "Continuar", PUi.Kind.PRIMARY, v -> { if (agora == null) continua(a); }), 14);
        PUi.add(c, PUi.button(a, "Deixar como está", PUi.Kind.QUIET, v -> {
            File para = new File(p.getString("para", ""));
            limpa(a); Forja.mudou();
            if (para.isDirectory() && para.getName().length() > 0) Forja.FUNDO.execute(() -> Log.i(Forja.TAG, "pedaços tirados: " + Reparte.limpa(Pastas.em(para).raiz)));
        }), ca ? 6 : 14);
        return c;
    }

    // ---- Com a tela apagada ----

    private static final String CANAL = "forja_passagem";
    private static final int NOTA = 7131, FEITA = 7132;
    private static boolean pedida, viva;   // só na linha da tela
    private PowerManager.WakeLock acordado;

    private static void segura(Context c) {
        if (pedida || viva) return;
        try { pedida = c.startForegroundService(new Intent(c, Passagem.class)) != null; } catch (RuntimeException e) { Log.w(Forja.TAG, "passagem sem serviço: " + e); }
    }
    private static void solta(Context c) {
        if (agora != null || pedida || !viva) return;
        viva = false;
        try { c.stopService(new Intent(c, Passagem.class)); } catch (RuntimeException e) { Log.w(Forja.TAG, "passagem: " + e); }
    }
    private static Notification.Builder faz(Context c, String titulo) {
        c.getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CANAL, "Passando jogos e saves", NotificationManager.IMPORTANCE_LOW));
        Notification.Builder b = new Notification.Builder(c, CANAL).setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(titulo).setOnlyAlertOnce(true);
        Intent i = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if (i != null) b.setContentIntent(PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        return b;
    }
    private static void nota(Context c, String titulo, int por) {
        if (!viva) return;
        Notification n = faz(c, titulo).setOngoing(true).setContentText(por < 0 ? null : por + "%. Se parar, continua de onde estava.").setProgress(100, Math.max(0, por), por < 0).build();
        Forja.TELA.post(() -> { if (viva && agora != null) try { c.getSystemService(NotificationManager.class).notify(NOTA, n); } catch (RuntimeException e) { /* sem permissão */ } });
    }
    /** Terminou com o app fora da tela */
    static void avisa(Context c, String texto) { try { c.getSystemService(NotificationManager.class).notify(FEITA, faz(c, texto).setSmallIcon(android.R.drawable.stat_sys_download_done).setAutoCancel(true).build()); } catch (RuntimeException e) { /* sem permissão */ } }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        pedida = false;
        Corre k = agora;
        try { startForeground(NOTA, faz(this, k == null ? "Terminando" : k.titulo).setOngoing(true).setProgress(0, 0, true).build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); }
        catch (RuntimeException e) { Log.w(Forja.TAG, "passagem: " + e); stopSelf(); return START_NOT_STICKY; }
        if (k == null) { stopSelf(); return START_NOT_STICKY; }
        viva = true;
        if (acordado == null) { acordado = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "forja:passagem"); acordado.setReferenceCounted(false); }
        acordado.acquire(12 * 3600_000L);
        return START_NOT_STICKY;
    }
    /** O Android dá 6 horas por dia a este serviço. A cópia segue com o app na tela, e se ele for fechado continua na próxima vez */
    @Override public void onTimeout(int id, int tipo) { viva = false; stopSelf(); }
    @Override public void onDestroy() { viva = false; if (acordado != null && acordado.isHeld()) acordado.release(); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
