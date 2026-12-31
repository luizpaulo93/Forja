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

    /** Só aparece depois de o Forja estar cadastrado no Google e de a sincronização ter sido vista com uma conta de verdade */
    private static final boolean LIGADA = false;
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
        if (n != null) permite(a, n);
    }
    /** O Android mostra a tela de permissão do Google quando ainda falta. Sem a permissão, nada fica ligado */
    static void permite(Activity a, String conta) {
        AccountManager.get(a).getAuthToken(new Account(conta, TIPO), ESCOPO, null, a, f -> {
            String m;
            try { m = f.getResult().getString(AccountManager.KEY_AUTHTOKEN) == null ? "O Google não deu a permissão." : null; }
            catch (OperationCanceledException e) { return; }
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
        String s = String.valueOf(e.getMessage());
        if (s.toLowerCase(java.util.Locale.ROOT).replace("_", "").contains("unregistered")) return "O Google ainda não conhece esta versão do Forja. O cadastro pode levar algumas horas para valer.";
        return e instanceof IOException ? "Sem resposta do Google. Confira a internet e tente de novo." : "O Google não deu a permissão.";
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
            Bundle b = m.getAuthToken(new Account(String.valueOf(conta(c)), TIPO), ESCOPO, null, false, null, null).getResult(60, TimeUnit.SECONDS);
            passe = b.getString(AccountManager.KEY_AUTHTOKEN);
            if (passe != null) { if (pede(c)) p(c).edit().remove("pede").commit(); return passe; }
            p(c).edit().putBoolean("pede", true).commit();   // veio uma tela para a pessoa, e não a permissão
            throw new IOException("toque em Conta Google, em Saves, para permitir de novo");
        } catch (OperationCanceledException e) { throw new IOException("sem resposta do Google"); }
        catch (AuthenticatorException e) { throw new IOException(porque(e), e); }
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
