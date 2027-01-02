// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.util.Log;
import android.widget.LinearLayout;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;
import java.util.ArrayList;
import java.util.List;

import app.forja.core.Funcao;
import app.forja.core.Sistema;
import app.forja.funcao.Abertos;
import app.forja.funcao.JogoReserva;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;

/**
 * Forja/Adicionar funções: o ZIP do emulador posto lá, com qualquer nome, liga o emulador de reserva do Switch, para os jogos que ainda não têm receita. Montar continua o caminho de sempre. O ZIP só
 * vale com a assinatura do próprio Forja, conferida antes de abrir qualquer coisa dele (Funcao); o app não baixa nem oferece nenhum.
 */
public final class Funcoes {
    private Funcoes() {}
    private static volatile Funcao pronta;
    private static volatile String recusa;
    private static volatile boolean vendo, lida;

    static File pasta() { return Forja.PASTAS.funcoes(); }
    private static File destino(Context c) { return new File(c.getFilesDir(), "funcoes"); }
    private static SharedPreferences prefs(Context c) { return Forja.prefs(c); }

    /** A função que está ligada, já conferida; null sem nenhuma */
    public static Funcao ligada() { return pronta; }
    static String linha() { Funcao f = pronta; return f != null ? f.nome + " ligado" : recusa != null ? "O ZIP da pasta não foi usado. Toque para ver" : "Ponha um ZIP na pasta e a função aparece sozinha"; }

    static String recusa() { return recusa; }
    static boolean temZip() { return zip() != null; }

    /** A chave pública de quem assinou este APK */
    private static PublicKey chave(Context c) {
        try {
            PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
            Signature[] s = p.signingInfo.getApkContentsSigners();
            return CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(s[0].toByteArray())).getPublicKey();
        } catch (Exception e) { Log.w(Forja.TAG, "função: " + e); return null; }
    }
    /** A que está guardada no app, conferida de novo */
    public static Funcao confere(Context c, String marca) {
        PublicKey k = marca.matches("[0-9a-f]{24}") ? chave(c) : null;
        return k == null ? null : Funcao.guardada(new File(destino(c), marca), k, Build.SUPPORTED_ABIS);
    }

    /** Há um endereço para o botão. Sem ele, a pessoa traz o ZIP de onde o tiver */
    static boolean temPagina(Context c) { return c.getString(dev.peanuts.app.R.string.forja_pagina_do_emulador).startsWith("https://"); }
    /** A página de quem guarda o ZIP. O app só a abre no navegador: quem baixa é a pessoa */
    static void pagina(Activity a) {
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(a.getString(dev.peanuts.app.R.string.forja_pagina_do_emulador))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); prefs(a).edit().putLong("funcao_foi", System.currentTimeMillis()).apply(); }
        catch (RuntimeException e) { dev.peanuts.ui.Toasts.makeText(a, "Este aparelho não tem um navegador para abrir a página", android.widget.Toast.LENGTH_LONG).show(); }
    }

    /** O ZIP que a pessoa acabou de baixar vai sozinho para Adicionar funções. Só o que tem a assinatura do Forja sai do lugar. Devolve o que um download recente tem de errado */
    private static Aviso dosBaixados(Context c) {
        File z = Funcao.escolhe(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS).listFiles());
        PublicKey k = z == null ? null : chave(c);
        if (k == null) return null;
        if (System.currentTimeMillis() - z.lastModified() < 3000 || !parado(z)) return ESPERA;   // ainda está chegando
        String m = marca(z);
        if (!Funcao.nossa(z, k)) {
            if (prefs(c).getLong("funcao_foi", 0) > z.lastModified() + 60_000 || prefs(c).getLong("funcao_foi", 0) == 0 || m.equals(prefs(c).getString("funcao_alheio", null))) return null;   // não é do Forja, e a pessoa não veio da página: fica quieto
            prefs(c).edit().putString("funcao_alheio", m).apply();
            return new Aviso("Não usei o " + z.getName(), "O arquivo que você baixou está incompleto ou não tem a assinatura do Forja. Ele continua em Downloads. Baixe de novo pela página.");
        }
        File d = pasta(), vai = new File(d, "emulador.zip");
        try {
            if (!d.isDirectory()) Files.createDirectories(d.toPath());
            Files.move(z.toPath(), vai.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);   // entre a memória e o cartão, copia e depois apaga
            Log.i(Forja.TAG, "função: veio de Downloads");
        } catch (IOException e) { Log.w(Forja.TAG, "função: " + e); return new Aviso("Não consegui mover o " + z.getName(), "Ele está em Downloads. Passe o arquivo para Forja/Adicionar funções pelo gerenciador de arquivos."); }
        return null;
    }

    /** Ao abrir o app e ao voltar para ele */
    static void olha(Activity a) {
        if (!Forja.acesso() || vendo) return;
        vendo = true;
        Context c = a.getApplicationContext();
        Forja.FUNDO.execute(() -> {
            Aviso v = null; long denovo = 0;
            try {
                caiu(a);
                v = dosBaixados(c);
                if (v == ESPERA) { v = null; denovo = 3000; }
                File z = zip();
                String visto = prefs(c).getString("funcao_visto", null), agora = z == null ? null : marca(z), marca = prefs(c).getString("funcao", null);
                if (!lida) { lida = true; pronta = marca == null ? null : confere(c, marca); if (marca != null && pronta == null) visto = null; recusa = prefs(c).getString("funcao_recusa", null); }
                if (z == null) { if (recusa != null) recusa(c, null, null); }
                else if (!agora.equals(visto)) {
                    if (System.currentTimeMillis() - z.lastModified() < 3000 || !parado(z)) denovo = 3000;   // ainda está sendo copiado
                    else { Aviso u = usa(c, z, agora); if (u != null) v = u; }
                }
            } catch (RuntimeException e) { Log.w(Forja.TAG, "função: " + e); }
            Aviso aviso = v; long espera = denovo;
            vendo = false;
            Forja.mudou();
            Forja.TELA.post(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                if (espera > 0) Forja.TELA.postDelayed(() -> { if (!a.isFinishing() && !a.isDestroyed()) olha(a); }, espera);
                if (aviso != null) new Sheet(a).setTitle(aviso.titulo).setMessage(aviso.texto).setPositiveButton("OK", null).show();
            });
        });
    }
    private static final Aviso ESPERA = new Aviso(null, null);
    private static final class Aviso { final String titulo, texto; Aviso(String t, String x) { titulo = t; texto = x; } }

    private static File zip() {
        File[] l = pasta().listFiles(f -> f.isFile() && f.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".zip"));
        File z = Funcao.escolhe(l);
        return z != null || l == null || l.length == 0 ? z : l[0];   // aqui a pessoa pôs de propósito: um ZIP que não serve ganha o motivo
    }
    private static String marca(File z) { return z.getName() + "|" + z.length() + "|" + z.lastModified(); }
    private static boolean parado(File z) { String m = marca(z); try { Thread.sleep(700); } catch (InterruptedException e) { return false; } return m.equals(marca(z)); }

    private static Aviso usa(Context c, File z, String visto) {
        PublicKey k = chave(c);
        if (k == null) return null;
        try {
            Funcao f = Funcao.instala(z, destino(c), k, Build.SUPPORTED_ABIS), antes = pronta;
            pronta = f; recusa = null;
            prefs(c).edit().putString("funcao", f.marca).putString("funcao_visto", visto).remove("funcao_recusa").apply();
            limpa(c, f.marca);
            Log.i(Forja.TAG, "função ligada: " + f.nome + " " + f.versao + " " + f.marca);
            return antes != null && antes.marca.equals(f.marca) ? null : new Aviso(f.nome + " ligado", "Os jogos de Switch que ainda não têm receita ganham o botão Jogar na página deles. Os que têm receita continuam sendo montados, que é o jeito mais rápido.\n\nPode apagar o ZIP da pasta: o Forja guardou a função.");
        } catch (Funcao.Recusa e) {
            Log.w(Forja.TAG, "função recusada: " + e.getMessage());
            recusa(c, e.porque.texto, visto);
            return new Aviso("Não usei o " + z.getName(), e.porque.texto + (pronta != null ? "\n\nO " + pronta.nome + " que já estava ligado continua." : ""));
        } catch (IOException e) { Log.w(Forja.TAG, "função: " + e); recusa = "Não consegui ler o ZIP. Copie o arquivo de novo."; return null; }
    }
    private static void recusa(Context c, String texto, String visto) { recusa = texto; prefs(c).edit().putString("funcao_recusa", texto).putString("funcao_visto", visto).apply(); }
    private static void limpa(Context c, String fica) { File[] l = destino(c).listFiles(); if (l != null) for (File f : l) if (!f.getName().equals(fica)) try { Funcao.apaga(f); } catch (IOException e) { Log.w(Forja.TAG, "função: " + e); } }

    /** Desliga: o código sai do app. Os saves que ela fez ficam, e o ZIP da pasta também */
    static void tira(Context c) {
        File z = zip();
        pronta = null; recusa = null;
        prefs(c).edit().remove("funcao").remove("funcao_recusa").putString("funcao_visto", z == null ? null : marca(z)).apply();
        limpa(c, null);
        for (Abertos.Copia x : Abertos.todas(c)) Abertos.apaga(x.pasta);   // só serviam a ela
        Forja.mudou();
    }
    /** O ZIP da pasta, outra vez */
    static void denovo(Activity a) { prefs(a).edit().remove("funcao_visto").apply(); olha(a); }

    // ---- Um jogo ----

    public static void joga(Activity a, String titulo, String nome, File base, List<File> atualizacoes, List<File> dlcs) {
        Funcao f = pronta;
        if (f == null || base == null) return;
        List<File> nova = dele(atualizacoes), mais = dele(dlcs), l = new ArrayList<>();
        if (nova.size() > 1) nova = nova.subList(0, 1);   // só a mais nova
        l.add(base); l.addAll(nova); l.addAll(mais);
        Sistema s = Forja.sistema;
        Intent i = new Intent(a, JogoReserva.class).putExtra("funcao", f.marca).putExtra("titulo", titulo).putExtra("nome", nome).putExtra("base", base.getPath()).putStringArrayListExtra("atualizacoes", nomes(nova)).putStringArrayListExtra("dlcs", nomes(mais))
                .putExtra("chaves", s == null || s.chaves == null ? null : s.chaves.getPath()).putExtra("firmware", s == null || s.firmware == null ? null : s.firmware.getPath());
        new Thread(() -> {
            long quanto = 0; String erro = null;
            for (File x : l) if (Abertos.pronto(a, x) == null) try { quanto += Abertos.tamanho(x); } catch (IOException e) { erro = e.getMessage(); break; }
            long ocupa = quanto, falta = quanto == 0 ? 0 : quanto - Abertos.livre(a); String porque = erro;
            Forja.TELA.post(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                Runnable abre = () -> { prefs(a).edit().putString("funcao_nome " + titulo.toUpperCase(java.util.Locale.ROOT), nome).commit(); a.startActivity(i); };
                String copia = "O emulador lê o jogo sem compactar. O Forja abre uma cópia para ele, que ocupa " + Forja.tamanho(ocupa) + " no aparelho. ";
                if (porque != null) new Sheet(a).setTitle("Este jogo não abriu").setMessage(porque).setPositiveButton("OK", null).show();
                else if (ocupa == 0) abre.run();
                else if (falta > 0) new Sheet(a).setTitle("Falta espaço para este jogo").setMessage(copia + "Libere mais " + Forja.tamanho(falta) + " e tente de novo." + (Abertos.todas(a).isEmpty() ? "" : " Em Ajustes, Adicionar funções, dá para apagar as cópias de outros jogos.")).setPositiveButton("OK", null).show();
                else new Sheet(a).setTitle("Este jogo está compactado").setMessage(copia + "O seu arquivo continua como está, e isso só acontece na primeira vez.").setPositiveButton("Abrir", (d, w) -> abre.run()).setNegativeButton("Cancelar", null).show();
            });
        }, "funcao-olha").start();
    }
    /** Só os arquivos do próprio console: o que o Forja já transformou fica de fora */
    private static List<File> dele(List<File> l) { List<File> r = new ArrayList<>(); for (File f : l) if (f.getName().toLowerCase(java.util.Locale.ROOT).matches(".*\\.(nsp|xci|nsz|xcz)")) r.add(f); return r; }
    private static ArrayList<String> nomes(List<File> l) { ArrayList<String> r = new ArrayList<>(); for (File f : l) r.add(f.getPath()); return r; }

    /** Os saves que a função faz, uma pasta por jogo. Entram no histórico como os outros (SavesMais) */
    public static File saves(Context c) { return new File(c.getFilesDir(), "funcoes-dados/saves"); }
    static String nome(Context c, String titulo, String senao) { return prefs(c).getString("funcao_nome " + titulo, senao == null ? titulo : senao); }

    private static File nota(Context c) { return new File(c.getFilesDir(), "funcoes-aberto"); }
    public static void aberto(Context c, String titulo) { try { Files.write(nota(c).toPath(), titulo.getBytes(java.nio.charset.StandardCharsets.UTF_8)); } catch (IOException e) { Log.w(Forja.TAG, "função: " + e); } }
    public static void fechado(Context c) { nota(c).delete(); }
    static final String REGISTRO = "registro.txt";
    /** O que a função anotou (dados/registro.txt), ao lado do ZIP, para a pessoa poder mandar. Devolve a frase que diz onde está */
    public static String registro(Context c) {
        File f = new File(c.getFilesDir(), "funcoes-dados/app/" + REGISTRO);
        try { if (f.length() > 0) { Files.copy(f.toPath(), new File(pasta(), REGISTRO).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); return "\n\nO que ele anotou está em Forja/Adicionar funções/" + REGISTRO + "."; } } catch (IOException e) { Log.w(Forja.TAG, "função: " + e); }
        return "";
    }
    /** A nota de um jogo aberto, sem o processo dele: a função caiu */
    private static void caiu(Activity a) {
        List<android.app.ActivityManager.RunningAppProcessInfo> l = a.getSystemService(android.app.ActivityManager.class).getRunningAppProcesses();
        if (l != null) for (android.app.ActivityManager.RunningAppProcessInfo p : l) if ((a.getPackageName() + ":funcao").equals(p.processName)) return;
        Abertos.arruma(a);
        if (!nota(a).isFile()) return;
        fechado(a);
        String registro = registro(a);
        Forja.TELA.post(() -> { if (!a.isFinishing() && !a.isDestroyed()) new Sheet(a).setTitle("O jogo fechou sozinho").setMessage("O emulador de reserva parou neste jogo. Nem todo jogo abre nele. Os outros jogos e os saves continuam como estavam." + registro).setPositiveButton("OK", null).show(); });
    }
}
