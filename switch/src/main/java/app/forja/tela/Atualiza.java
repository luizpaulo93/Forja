// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import dev.peanuts.ui.Sheet;
import dev.peanuts.ui.Toasts;

/** "Procurar atualizações": compara a versão deste app com o último lançamento do Forja no GitHub. Quem baixa e instala é a pessoa, pela página do lançamento */
public final class Atualiza {
    private Atualiza() {}
    private static final String REPO = "luizpaulo93/Forja";

    public static void procura(Activity a) {
        Toasts.makeText(a, "Procurando uma versão nova…", Toast.LENGTH_SHORT).show();
        String minha = Inicio.versao(a).replaceAll("[^0-9.]", "");
        new Thread(() -> {
            String nova = null;
            try { nova = ultima(); } catch (IOException | org.json.JSONException | RuntimeException e) { Log.w(Forja.TAG, "atualização: " + e); }
            String n = nova;
            Forja.TELA.post(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                Sheet s = new Sheet(a);
                if (n == null) s.setTitle("Não deu para procurar").setMessage("O GitHub não respondeu. Confira a internet e tente de novo.").setPositiveButton("OK", null);
                else if (compara(n, minha) <= 0) s.setTitle("Você tem a versão mais nova").setMessage("Forja " + minha + ".").setPositiveButton("OK", null);
                else s.setTitle("Saiu o Forja " + n).setMessage("Você tem a " + minha + ". A nova instala por cima, sem perder jogos, saves nem ajustes. Na página dela, baixe o Forja-" + n + ".apk e abra. O Forja Controle, que também fica lá, é outro app: o do celular que vira controle.")
                        .setPositiveButton("Abrir a página", (d, w) -> {
                            try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + REPO + "/releases/tag/v" + n))); }
                            catch (RuntimeException e) { Toasts.makeText(a, "Este aparelho não tem um navegador", Toast.LENGTH_LONG).show(); }
                        }).setNegativeButton("Depois", null);
                s.show();
            });
        }, "forja-atualiza").start();
    }

    /** Pela página dos lançamentos, que leva à versão mais nova; a API do GitHub só atende 60 pedidos por hora de cada rede, e a operadora divide a dela entre muita gente */
    private static String ultima() throws IOException, org.json.JSONException {
        HttpURLConnection h = (HttpURLConnection) new URL("https://github.com/" + REPO + "/releases/latest").openConnection();
        h.setInstanceFollowRedirects(false);
        h.setRequestMethod("HEAD");
        h.setConnectTimeout(8000);
        h.setReadTimeout(8000);
        try {
            String l = h.getHeaderField("Location");
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("/releases/tag/v(\\d+(\\.\\d+){1,3})$").matcher(l == null ? "" : l);
            if (m.find()) return m.group(1);
            Log.w("Forja", "atualização: a página respondeu " + h.getResponseCode());
        } finally { h.disconnect(); }
        return pelaApi();
    }

    private static String pelaApi() throws IOException, org.json.JSONException {
        HttpURLConnection h = (HttpURLConnection) new URL("https://api.github.com/repos/" + REPO + "/releases/latest").openConnection();
        h.setConnectTimeout(8000);
        h.setReadTimeout(8000);
        h.setRequestProperty("Accept", "application/vnd.github+json");
        try {
            if (h.getResponseCode() != 200) throw new IOException("HTTP " + h.getResponseCode());
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            try (InputStream in = h.getInputStream()) { for (int n; (n = in.read(b)) > 0 && o.size() < 1 << 20; ) o.write(b, 0, n); }
            String t = new JSONObject(new String(o.toByteArray(), StandardCharsets.UTF_8)).getString("tag_name");
            if (!t.matches("v\\d+(\\.\\d+){1,3}")) throw new IOException("lançamento sem versão");
            return t.substring(1);
        } finally { h.disconnect(); }
    }

    static int compara(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length && !x[i].isEmpty() ? Integer.parseInt(x[i]) : 0, q = i < y.length && !y[i].isEmpty() ? Integer.parseInt(y[i]) : 0;
            if (p != q) return Integer.compare(p, q);
        }
        return 0;
    }
}
