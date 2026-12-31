// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.accounts.Account;
import android.accounts.AccountManager;
import android.accounts.AuthenticatorException;
import android.accounts.OperationCanceledException;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import app.forja.core.Historico;
import app.forja.core.Nuvem;
import dev.peanuts.ui.Sheet;

/**
 * Os saves na conta Google da pessoa. Ela escolhe a conta na lista do próprio Android e permite uma coisa só: o Forja guardar os dados dele no Drive, numa área que só ele
 * vê (drive.appdata). O app nunca vê a senha nem os arquivos dela. Quem confere que o app é o Forja é o Google, pela assinatura do APK, então não há segredo nenhum aqui.
 */
final class ContaGoogle {
    private ContaGoogle() {}

    /** O Forja está cadastrado no Google com o nome do pacote e a assinatura do APK entregue. Um APK assinado por outra pessoa precisa do cadastro dela */
    private static final boolean LIGADA = true;
    private static final String TIPO = "com.google", ESCOPO = "oauth2:https://www.googleapis.com/auth/drive.appdata", DRIVE = "https://www.googleapis.com";
    static final int PEDIDO = 74;

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("forja_conta", Context.MODE_PRIVATE); }

    /** O APK do teste traz o endereço de um Drive de mentira; o entregue não tem este arquivo */
    private static String teste; private static boolean visto;
    private static synchronized String teste(Context c) {
        if (!visto) { visto = true; try (InputStream in = c.getAssets().open("forja-teste.txt")) { byte[] b = new byte[200]; int n = in.read(b); teste = n > 0 ? new String(b, 0, n, StandardCharsets.UTF_8).trim() : null; } catch (IOException e) { teste = null; } }
        return teste;
    }

    static boolean existe(Context c) { return LIGADA || teste(c) != null; }
    static String conta(Context c) { return existe(c) ? p(c).getString("conta", null) : null; }
    static long ultimaVez(Context c) { return p(c).getLong("quando", 0); }
    /** A pessoa precisa tocar para permitir outra vez */
    static boolean pede(Context c) { return p(c).getBoolean("pede", false); }

    // ---- Escolher ----

    static void escolhe(Activity a) {
        if (teste(a) != null) { ligada(a, "teste@exemplo.com"); return; }
        try { a.startActivityForResult(AccountManager.newChooseAccountIntent(null, null, new String[] {TIPO}, null, null, null, null), PEDIDO); }
        catch (RuntimeException e) { diz(a, "Este aparelho não tem contas Google", "Entre com a sua conta em Configurações do Android, Contas, e tente de novo."); }
    }
    static void escolhida(Activity a, int r, Intent d) {
        String n = r == Activity.RESULT_OK && d != null ? d.getStringExtra(AccountManager.KEY_ACCOUNT_NAME) : null;
        if (n != null) permite(a, n);   // sem nada: ela fechou a lista
    }
    /** O Android mostra a tela de permissão do Google quando ainda falta. Sem a permissão, nada fica ligado */
    static void permite(Activity a, String conta) {
        AccountManager.get(a).getAuthToken(new Account(conta, TIPO), ESCOPO, null, a, f -> {
            String m;
            try { Bundle b = f.getResult(); m = b.getString(AccountManager.KEY_AUTHTOKEN) != null ? null : porque(b.getString(AccountManager.KEY_ERROR_MESSAGE)); }
            catch (OperationCanceledException e) { m = "A permissão não foi dada. Para sincronizar, toque em Permitir, ou Allow, na tela do Google. Se ela disser que o acesso foi bloqueado, falta publicar o app no cadastro do Google, em Público-alvo."; }
            catch (AuthenticatorException | IOException | RuntimeException e) { Log.w(Forja.TAG, "conta Google: " + e); m = porque(e); }
            if (m == null) ligada(a, conta); else if (!a.isFinishing() && !a.isDestroyed()) diz(a, "A conta não foi ligada", m);
        }, null);
    }
    private static void ligada(Activity a, String conta) {
        p(a).edit().putString("conta", conta).remove("quando").remove("pede").commit();
        SavesForja.passa(a, true);
        Forja.mudou();
    }
    /** Os saves ficam neste aparelho e na conta; só para de sincronizar */
    static void desliga(Context c) { p(c).edit().clear().commit(); nuvem = null; Forja.mudou(); }

    private static String porque(Exception e) {
        if (e instanceof IOException) return "Sem resposta do Google. Confira a internet e tente de novo.";
        return porque(e.getMessage());
    }
    /** O motivo em palavras, e no fim o que o Google respondeu, para dar para descobrir o que falta */
    static String porque(String r) {
        String s = String.valueOf(r).toLowerCase(java.util.Locale.ROOT).replaceAll("[_ ]", ""), fim = r == null || r.isEmpty() ? "" : " Resposta do Google: " + r;
        if (s.contains("unregistered") || s.contains("developererror") || s.contains("invalidclient")) return "O Google ainda não reconhece o Forja. Um cadastro novo pode levar de alguns minutos a algumas horas para valer. Se continuar amanhã, confira nele o nome do pacote e o SHA-1." + fim;
        if (s.contains("invalidscope") || s.contains("restrictedclient")) return "O cadastro no Google não tem a permissão que o Forja pede. Confira o escopo drive.appdata, em Acesso a dados." + fim;
        if (s.contains("badauthentication") || s.contains("needsbrowser") || s.contains("needpermission")) return "O Google pede que você confirme esta conta. Abra Configurações do Android, Contas, toque nela e siga o que ele pedir." + fim;
        if (s.contains("network") || s.contains("serviceunavailable") || s.contains("timeout")) return "Sem resposta do Google. Confira a internet e tente de novo.";
        if (s.contains("disabled") || s.contains("admin") || s.contains("policy")) return "Quem administra esta conta não deixa ligar o Forja a ela. Tente com uma conta pessoal." + fim;
        return "O Google não deu a permissão." + fim;
    }
    private static void diz(Activity a, String t, String m) { new Sheet(a).setTitle(t).setMessage(m).setPositiveButton("OK", null).show(); }

    // ---- Sincronizar ----

    private static Nuvem nuvem;
    private static String passe;

    /** Fora da linha da tela. novo: o de antes venceu */
    private static synchronized String token(Context c, boolean novo) throws IOException {
        if (teste(c) != null) return "teste";
        AccountManager m = AccountManager.get(c);
        if (novo && passe != null) m.invalidateAuthToken(TIPO, passe);
        try {
            Bundle b;
            try { b = m.getAuthToken(new Account(String.valueOf(conta(c)), TIPO), ESCOPO, null, false, null, null).getResult(60, TimeUnit.SECONDS); }
            catch (IOException e) { throw new IOException("sem resposta do Google", e); }
            passe = b.getString(AccountManager.KEY_AUTHTOKEN);
            if (passe != null) { if (pede(c)) p(c).edit().remove("pede").commit(); return passe; }
            p(c).edit().putBoolean("pede", true).commit();   // veio uma tela para a pessoa, e não a permissão
            throw new IOException("toque em Conta Google, em Saves, para permitir de novo");
        } catch (OperationCanceledException e) { throw new IOException("sem resposta do Google"); }
        catch (AuthenticatorException e) { throw new IOException(porque(e), e); }
    }

    /** O que o Android diz em inglês quando a internet falha, em português */
    static String falha(Exception e) {
        String m = String.valueOf(e.getMessage());
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException || e instanceof java.net.NoRouteToHostException) return "sem internet";
        if (e instanceof java.net.SocketException || e instanceof java.io.InterruptedIOException || e instanceof javax.net.ssl.SSLException || e instanceof java.io.EOFException || m.contains("unexpected end")) return "a internet caiu no meio";
        if (m.contains("ENOSPC")) return "falta espaço neste aparelho";
        return e.getMessage() == null ? "sem resposta" : m;
    }

    /** Manda e traz o que falta de cada lado. Devolve se chegou alguma coisa */
    static boolean sincroniza(Context c, Historico h, Historico.Vai vai, Nuvem.Andamento a) throws IOException {
        if (conta(c) == null) return false;
        String t = teste(c);
        if (nuvem == null) nuvem = new Nuvem(t != null ? t : DRIVE, novo -> token(c, novo));
        File d = new File(c.getCacheDir(), "conta");
        if (!d.isDirectory() && !d.mkdirs()) throw new IOException("sem espaço para trabalhar");
        Nuvem.Feito f = nuvem.sincroniza(h, d, vai, a);
        Log.i(Forja.TAG, "conta Google: vieram " + f.novos.size() + ", foram " + f.mandados + ", apagados " + f.apagados);
        p(c).edit().putLong("quando", System.currentTimeMillis()).commit();
        if (f.erro != null) throw new IOException(f.erro);
        return !f.novos.isEmpty() || f.apagados > 0;
    }

    // ---- A tela ----

    static String linha(Context c) {
        if (conta(c) == null) return "Desligado. Escolha a conta uma vez em cada aparelho, e os saves passam sozinhos";
        return conta(c) + (pede(c) ? ". Toque para permitir de novo" : ultimaVez(c) > 0 ? ". Última vez: " + PaginaSaves.ha(ultimaVez(c)) : ". Ainda não sincronizou");
    }
    static void toca(Activity a) {
        if (conta(a) == null) {
            new Sheet(a).setTitle("Sincronizar com a conta Google").setMessage("Escolha a mesma conta em cada aparelho. Os saves ficam no seu Google Drive, numa área que só o Forja abre e que não aparece entre os seus arquivos. O app não vê a sua senha nem mais nada da conta.").setPositiveButton("Escolher a conta", (d, w) -> escolhe(a)).setNegativeButton("Agora não", null).show();
            return;
        }
        if (pede(a)) { permite(a, conta(a)); return; }
        new Sheet(a).setTitle(conta(a)).setItems(new String[] {"Sincronizar agora", "Trocar de conta", "Desligar"}, (d, w) -> {
            if (w == 0) SavesForja.passa(a, true); else if (w == 1) escolhe(a); else desliga(a);
        }).setNegativeButton("Fechar", null).show();
    }
}
