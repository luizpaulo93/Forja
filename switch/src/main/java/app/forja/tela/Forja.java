// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.util.Log;

import java.io.File;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import app.forja.core.Contrato;
import app.forja.core.Pastas;
import app.forja.core.Sistema;
import dev.peanuts.ui.ForjaSwitch;

/** What every Forja screen shares: the folder tree, what was found in Forja/Sistema, and the one background thread that reads them */
public final class Forja {
    private Forja() {}
    static final String TAG = "Forja";
    /** No aparelho ou no cartão, como a pessoa escolheu (Lugar). A troca recomeça o app, então ela não muda com ele aberto */
    public static final Pastas PASTAS = Pastas.daqui();
    static final Handler TELA = new Handler(Looper.getMainLooper());
    static final ExecutorService FUNDO = Executors.newSingleThreadExecutor(r -> new Thread(r, "forja"));

    static volatile Sistema sistema;
    static volatile String erroChaves, erroFirmware;
    static volatile boolean conferindo;
    private static final List<Runnable> OUVINTES = new CopyOnWriteArrayList<>();

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("forja", Context.MODE_PRIVATE); }

    public static boolean permissao() { return Environment.isExternalStorageManager(); }
    /** A permissão foi dada e a pasta Forja está ao alcance. Com o cartão SD fora, nada é lido, criado nem guardado noutro lugar */
    public static boolean acesso() { return permissao() && app.forja.core.Lugar.pronto() && !Arruma.andando; }

    static void ouve(Runnable r) { if (!OUVINTES.contains(r)) OUVINTES.add(r); }
    static void deixa(Runnable r) { OUVINTES.remove(r); }
    public static void avisa() { mudou(); }
    static void mudou() { TELA.post(() -> { for (Runnable r : OUVINTES) r.run(); }); }

    private static boolean pronto;

    /** Home is built (MainActivity): with the access to files, the tree is made once a process and the files in it are read. Returns whether the access is there */
    public static boolean inicio(Activity a) {
        Cartao.vigia(a);
        if (!acesso()) return false;
        if (!Arruma.pronta(a)) return false;
        ForjaSwitch.prepara(a, PASTAS);
        if (!pronto) {
            pronto = true;
            LevaJogos.continua(a.getApplicationContext());
            for (File f : PASTAS.criarBase()) Log.w(TAG, "não consegui criar " + f);
            confere(a, null);
        }
        return true;
    }

    /** Reads Forja/Sistema again, takes the keys and the firmware into the app, then reads the PS2 games */
    static void confere(Context c, Runnable fim) {
        Context app = c.getApplicationContext();
        conferindo = true;
        mudou();
        FUNDO.execute(() -> {
            try {
                Sistema s = Sistema.examinar(PASTAS.sistema());
                sistema = s;
                mudou();
                String[] e = ForjaSwitch.sistema(app, s);
                erroChaves = e[0]; erroFirmware = e[1];
            } catch (RuntimeException x) { Log.w(TAG, "sistema: " + x); }
            conferindo = false;
            mudou();
            if (fim != null) TELA.post(fim);
        });
        JogosPs2.varre(app);
        JogosMais.varre(app);
    }

    /** As pastas de jogos mudaram: todos os consoles leem de novo, porque uma pasta pode ter jogos de todos */
    static void releJogos(Activity a) { releJogos(a, a.getApplicationContext()); }
    static void releJogos(Activity a, Context c) { JogosPs2.varre(c); JogosMais.varre(c); if (a != null) ForjaSwitch.releQuieto(a); }

    static void pedeAcesso(Activity a) {
        try { a.startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + a.getPackageName()))); }
        catch (RuntimeException e) { a.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
    }

    /** The PS2 BIOS the games start with: the one picked, else the newest one found */
    static Sistema.Bios bios(Context c) {
        Sistema s = sistema;
        if (s == null || s.bios.isEmpty()) return null;
        String p = prefs(c).getString("ps2_bios", null);
        for (Sistema.Bios b : s.bios) if (b.arquivo.getPath().equals(p)) return b;
        return s.bios.get(0);
    }

    static boolean ps2Aberto(Context c) {
        ActivityManager m = c.getSystemService(ActivityManager.class);
        List<ActivityManager.RunningAppProcessInfo> l = m.getRunningAppProcesses();
        if (l != null) for (ActivityManager.RunningAppProcessInfo p : l) if ((c.getPackageName() + Contrato.PROCESSO_PS2).equals(p.processName)) return true;
        return false;
    }

    /** A folder of the phone in Android's own file manager */
    public static void abrePasta(Activity a, File d) {
        File cartao = app.forja.core.Lugar.cartao(d);
        String raiz = cartao != null ? cartao.getPath() : Environment.getExternalStorageDirectory().getPath(), p = d.getPath();
        if (p.startsWith(raiz + "/")) {
            Uri u = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", (cartao != null ? cartao.getName() : "primary") + ":" + p.substring(raiz.length() + 1));
            try {
                a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(u, DocumentsContract.Document.MIME_TYPE_DIR).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                return;
            } catch (RuntimeException e) { Log.w(TAG, "abrir pasta: " + e); }
        }
        dev.peanuts.ui.Toasts.makeText(a, "Abra o gerenciador de arquivos em " + p, android.widget.Toast.LENGTH_LONG).show();
    }

    /** "Forja/Sistema/Dados do app/PS2": o caminho de algo da pasta Forja, como a pessoa o vê */
    static String onde(File f) { File r = PASTAS.raiz; return Pastas.RAIZ + (f.toPath().startsWith(r.toPath()) && !f.equals(r) ? "/" + r.toPath().relativize(f.toPath()) : ""); }

    public static String tamanho(long b) {
        return b >= 1L << 30 ? String.format(java.util.Locale.getDefault(), "%.1f GB", b / (double) (1L << 30)) : b >= 1 << 20 ? (b >> 20) + " MB" : Math.max(1, b >> 10) + " KB";
    }

    /** Uma pergunta ao leitor de um núcleo, no processo dele. Se o núcleo cair no meio, vem uma RemoteException: pelo caminho comum, o Android encerraria também este processo */
    static android.os.Bundle pergunta(Context c, String leitor, String metodo, String arg) throws android.os.RemoteException {
        try (android.content.ContentProviderClient p = c.getContentResolver().acquireUnstableContentProviderClient(c.getPackageName() + leitor)) { return p == null ? null : p.call(metodo, arg, null); }
    }
}
