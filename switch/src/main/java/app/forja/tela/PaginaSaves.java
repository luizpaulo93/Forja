// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import app.forja.core.Historico;
import app.forja.core.Historico.Registro;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;
import dev.peanuts.ui.Toasts;

/** Saves: o arquivo para levar, a sincronização e os saves de cada jogo daqui. Com um jogo no pedido, a história só dele */
public final class PaginaSaves extends Activity {
    private static final int TRAZER = 1, PASTA = 2, CRIAR = 3, ABRIR = 4;
    private final Runnable ouvinte = this::pede;
    private String jogo, nome;
    private TextView andamento;

    /** O que a página mostra, lido fora da tela */
    private static final class Linha { String jogo, nome; Registro vale; int quantos; }
    private static final class Dados { final List<Linha> jogos = new ArrayList<>(); final Map<String, List<Registro>> historia = new LinkedHashMap<>(); final Map<String, String> aqui = new LinkedHashMap<>(); int outros, total; long espaco; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        jogo = getIntent().getStringExtra("jogo");
        nome = getIntent().getStringExtra("nome");
        desenha(null);
    }
    @Override protected void onStart() { super.onStart(); Forja.ouve(ouvinte); SavesForja.passa(this, true); pede(); }
    @Override protected void onStop() { Forja.deixa(ouvinte); super.onStop(); }

    private void pede() {
        if (andamento != null) mostraAndamento();
        if (SavesForja.fazendo != null) return;   // a passada avisa quando termina
        android.content.Context c = getApplicationContext();
        SavesForja.depois(() -> {
            Dados d = new Dados();
            try { le(c, d); } catch (IOException | RuntimeException e) { android.util.Log.w(Forja.TAG, "saves: " + e); }
            Forja.TELA.post(() -> { if (!isFinishing() && !isDestroyed()) desenha(d); });
        });
    }

    private void le(android.content.Context c, Dados d) throws IOException {
        Historico h = SavesForja.historico();
        Map<String, Linha> por = new LinkedHashMap<>();
        Map<String, String> nomes = new LinkedHashMap<>();
        for (SavesForja.Local l : SavesForja.locais(c)) if (l.aqui) nomes.put(l.item.substring(0, l.item.lastIndexOf('/') + 1), l.item.startsWith("ps2/Cartao comum/") ? "Cartões que valem para vários jogos" : l.jogo);
        for (String i : h.itens()) {
            List<Registro> l = h.lista(i);
            d.total += l.size();
            if (l.isEmpty()) continue;
            String j = i.substring(0, i.lastIndexOf('/') + 1);
            if (jogo != null) { if (j.equals(jogo)) { d.historia.put(i, l); d.aqui.put(i, SavesForja.noJogo(c, i)); } continue; }
            if (!nomes.containsKey(j)) { d.outros++; continue; }
            Linha x = por.computeIfAbsent(j, k -> new Linha());
            x.jogo = j; x.nome = nomes.get(j); x.quantos += l.size();
            Registro v = h.vale(i);
            if (x.vale == null || SavesForja.estado(x.vale.item) && !SavesForja.estado(i) || SavesForja.estado(x.vale.item) == SavesForja.estado(i) && v.gravado > x.vale.gravado) x.vale = v;
        }
        d.jogos.addAll(por.values());
        d.jogos.sort((a, b) -> Long.compare(b.vale.gravado, a.vale.gravado));
        d.espaco = h.espaco();
    }

    private void desenha(Dados d) {
        android.widget.ScrollView antes = rola(findViewById(android.R.id.content));
        int y = antes == null ? 0 : antes.getScrollY();
        LinearLayout c = Tela.pagina(this, jogo == null ? "Saves" : nome == null ? "Saves guardados" : nome, jogo == null ? "Jogue em outro aparelho de onde parou" : "Todos os saves guardados deste jogo");
        andamento = PUi.small(this, "");
        PUi.add(c, andamento, 10);
        mostraAndamento();
        if (jogo == null) geral(c, d); else historia(c, d);
        if (y > 0) { android.widget.ScrollView s = rola(findViewById(android.R.id.content)); if (s != null) s.post(() -> s.scrollTo(0, y)); }
    }
    private static android.widget.ScrollView rola(View v) {
        if (v instanceof android.widget.ScrollView) return (android.widget.ScrollView) v;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) { android.widget.ScrollView s = rola(((android.view.ViewGroup) v).getChildAt(i)); if (s != null) return s; }
        return null;
    }
    private void mostraAndamento() {
        String s = SavesForja.fazendo != null ? SavesForja.fazendo : SavesForja.erro != null ? SavesForja.erro : "";
        andamento.setText(s);
        andamento.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE);
    }

    // ---- A página geral ----

    private void geral(LinearLayout c, Dados d) {
        for (SavesForja.Duvida x : SavesForja.duvidas.values()) { LinearLayout q = Tela.cartao(c, null); linha(this, q, x, this::pede); }
        LinearLayout l = Tela.cartao(c, "Passar para outro aparelho");
        if (ContaGoogle.existe(this)) Tela.linha(l, "sync", "Conta Google", ContaGoogle.linha(this), v -> ContaGoogle.toca(this));
        Tela.linha(l, "folder", "Copiar a pasta Saves", "Copie a pasta Forja/Saves deste aparelho por cima da do outro. O app descobre de que jogo é cada save", v -> Tutorial.abre(this, "saves_pasta"));
        Tela.linha(l, "save_up", "Criar arquivo de saves", "Um arquivo só, com os saves de todos os jogos, de todos os consoles", v -> cria());
        Tela.linha(l, "save_down", "Trazer um arquivo de saves", "O app já acha sozinho um savesforja em Forja/Saves ou em Download. Aqui você escolhe um de outro lugar", v -> escolhe(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE), TRAZER));
        long quando = SavesForja.ultimaVez(this);
        Tela.linha(l, "sync", "Sincronizar sozinho", SavesForja.lugar(this) == null ? "Desligado. Outro jeito, sem ligar a conta: um arquivo ou uma pasta que os aparelhos veem"
                : "Em " + SavesForja.nomeDoLugar(this) + (quando > 0 ? ". Última vez: " + ha(quando) : ". Ainda não enviou"), v -> sincronizar());

        PUi.add(c, PUi.section(this, "Saves dos jogos daqui"), 24);
        if (d == null) { PUi.add(c, PUi.small(this, "Lendo os saves…"), 10); return; }
        if (d.jogos.isEmpty()) PUi.add(c, PUi.body(this, "Nenhum save ainda. Eles aparecem aqui depois que você salvar dentro de um jogo e fechar o jogo."), 10);
        else {
            LinearLayout j = Tela.cartao(c, null);
            for (Linha x : d.jogos) Tela.linha(j, x.jogo.startsWith("ps2/") ? "memory" : "saves", x.nome,
                    ha(x.vale.gravado) + ", em " + x.vale.aparelho + ". " + (x.quantos == 1 ? "1 save guardado" : x.quantos + " saves guardados"),
                    v -> startActivity(new Intent(this, PaginaSaves.class).putExtra("jogo", x.jogo).putExtra("nome", x.nome)));
        }
        String fim = d.total == 0 ? "" : "Ocupam " + Forja.tamanho(d.espaco) + " na pasta Forja/Saves, com uma pasta para cada jogo e a data e a hora no nome de cada save. Ela fica mesmo se você desinstalar o app. Nenhum save é apagado sozinho.";
        if (d.outros > 0) fim += " Também estão guardados saves de jogos que não estão neste aparelho. Eles entram quando você colocar o jogo aqui.";
        if (!fim.isEmpty()) PUi.add(c, PUi.small(this, fim), 14);
    }

    /** Dois aparelhos seguiram separados e a hora não diz qual é o último: a pessoa escolhe de qual continuar */
    static void linha(Activity a, LinearLayout l, SavesForja.Duvida x, Runnable depois) {
        Tela.linha(l, "question", "De qual aparelho continuar " + x.nome + "?", "Há saves separados e a hora de um dos aparelhos não é certa. Toque para escolher; os dois ficam guardados", v -> pergunta(a, x, depois));
    }
    private static void pergunta(Activity a, SavesForja.Duvida x, Runnable depois) {
        List<Registro> l = new ArrayList<>(x.de.values());
        l.sort((p, q) -> Long.compare(q.gravado, p.gravado));
        String[] n = new String[l.size()];
        for (int i = 0; i < n.length; i++) { Registro r = l.get(i); n[i] = r.aparelho + ": " + data(r.gravado) + (r.jogado >= 60_000 ? ", com " + tempo(r.jogado) + " de jogo" : "") + (Boolean.FALSE.equals(r.certo) ? " (relógio sem hora automática)" : ""); }
        new Sheet(a).setTitle("De qual aparelho continuar " + x.nome + "?").setItems(n, (d, w) -> {
            Partida.Espera e = new Partida.Espera(a, "Colocando o save");
            android.content.Context c = a.getApplicationContext();
            SavesForja.depois(() -> {
                String m;
                try { m = SavesForja.escolhe(c, x, l.get(w)); } catch (IOException | RuntimeException f) { m = RecebeSaves.primeira(f.getMessage()) + ". Nada mudou no jogo."; }
                String t = m;
                Forja.TELA.post(() -> { e.fecha(); if (a.isFinishing() || a.isDestroyed()) return; if (t != null) new Sheet(a).setTitle("Não deu certo").setMessage(t).setPositiveButton("OK", null).show(); Forja.mudou(); depois.run(); });
            });
        }).setNegativeButton("Agora não", null).show();
    }

    private void cria() {
        Partida.Espera e = new Partida.Espera(this, "Criando o arquivo de saves");
        android.content.Context c = getApplicationContext();
        SavesForja.depois(() -> {
            File z = null; String erro = null;
            try { z = SavesForja.cria(c); } catch (IOException | RuntimeException x) { erro = RecebeSaves.primeira(x.getMessage()); }
            File f = z; String m = erro;
            Forja.TELA.post(() -> {
                e.fecha();
                if (isFinishing() || isDestroyed()) return;
                if (f == null) { new Sheet(this).setTitle("O arquivo não foi criado").setMessage(m + ".").setPositiveButton("OK", null).show(); return; }
                new Sheet(this).setTitle("Arquivo de saves pronto").setMessage(f.getName() + "\n" + Forja.tamanho(f.length()) + ", em Forja/Saves.\n\nMande para o outro aparelho e abra o Forja lá: ele acha o arquivo em Download e coloca os saves nos jogos. Não precisa descompactar.")
                        .setPositiveButton("Compartilhar", (q, w) -> compartilha(f)).setNeutralButton("Abrir a pasta", (q, w) -> Forja.abrePasta(this, f.getParentFile())).setNegativeButton("Fechar", null).show();
                pede();
            });
        });
    }

    private void compartilha(File f) {
        Uri u = SavesProvider.uri(this, f);
        Intent i = new Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(android.content.ClipData.newRawUri(f.getName(), u));
        startActivity(Intent.createChooser(i, "Mandar os saves"));
    }

    private void sincronizar() {
        boolean tem = SavesForja.lugar(this) != null;
        List<String> n = new ArrayList<>(List.of("No Google Drive: criar o arquivo (no primeiro aparelho)", "No Google Drive: usar o arquivo que já está lá (no segundo aparelho)", "Numa pasta deste aparelho ou de outro app"));
        if (tem) { n.add("Sincronizar agora"); n.add("Desligar"); }
        new Sheet(this).setTitle("Sincronizar sozinho").setItems(n.toArray(new String[0]), (d, w) -> {
            if (w == 0) escolhe(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, Historico.nomeDoArquivo(new Date())), CRIAR);
            else if (w == 1) escolhe(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE), ABRIR);
            else if (w == 2) escolhe(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), PASTA);
            else if (w == 3) SavesForja.passa(this, true);
            else { SavesForja.lugar(this, null, false, null); pede(); }
        }).setNegativeButton("Cancelar", null).show();
    }

    private void escolhe(Intent i, int q) {
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(i, q); } catch (RuntimeException e) { Toasts.makeText(this, "Este aparelho não tem um seletor de arquivos", Toast.LENGTH_LONG).show(); }
    }

    @Override protected void onActivityResult(int q, int r, Intent d) {
        super.onActivityResult(q, r, d);
        if (q == ContaGoogle.PEDIDO) { ContaGoogle.escolhida(this, r, d); return; }
        if (r != RESULT_OK || d == null || d.getData() == null) return;
        Uri u = d.getData();
        if (q == TRAZER) { startActivity(new Intent(this, RecebeSaves.class).setAction(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); return; }
        String onde = "com.google.android.apps.docs.storage".equals(u.getAuthority()) ? "Google Drive" : q == PASTA ? pasta(u) : "outro app";
        try { SavesForja.lugar(this, u, q == PASTA, onde); SavesForja.passa(this, true); }
        catch (RuntimeException e) { new Sheet(this).setTitle("Este lugar não serve").setMessage("O app escolhido não deixa o Forja gravar no arquivo depois. Escolha outro lugar.").setPositiveButton("OK", null).show(); }
        pede();
    }
    private static String pasta(Uri u) {
        try { String i = android.provider.DocumentsContract.getTreeDocumentId(u), n = i.substring(i.lastIndexOf('/') + 1); return "pasta " + n.substring(n.indexOf(':') + 1); } catch (RuntimeException e) { return "uma pasta"; }
    }

    // ---- A história de um jogo ----

    private void historia(LinearLayout c, Dados d) {
        if (d == null) { PUi.add(c, PUi.small(this, "Lendo os saves…"), 16); return; }
        if (d.historia.isEmpty()) { PUi.add(c, PUi.body(this, "Nenhum save guardado ainda. Salve dentro do jogo e feche o jogo: o save aparece aqui."), 16); return; }
        List<String> itens = new ArrayList<>(d.historia.keySet());
        itens.sort((a, b) -> Boolean.compare(SavesForja.estado(a), SavesForja.estado(b)));
        for (String i : itens) {
            List<Registro> l = d.historia.get(i);
            LinearLayout k = Tela.cartao(c, titulo(i, l.get(0)));
            boolean sai = SavesForja.estado(i);
            for (Registro r : l) {
                boolean aqui = r.chave.equals(d.aqui.get(i)) && !Partida.pontoDeFora(this, i);   // um ponto deixado de lado por um save mais novo pode ser escolhido de volta
                PUi.Setting s = Tela.linha(k, aqui ? "check" : "history", data(r.gravado),
                        (aqui ? "No jogo agora. " : "") + "Em " + r.aparelho + (r.jogado >= 60_000 ? ", com " + tempo(r.jogado) + " de jogo" : "") + ". " + Forja.tamanho(r.tamanho()) + ("restaurado".equals(r.origem) ? ". Você voltou para este save" : ""), v -> escolheu(r, aqui));
                s.view.setContentDescription(data(r.gravado) + ", em " + r.aparelho + (aqui ? ", no jogo agora" : ""));
            }
            if (sai) PUi.add(c, PUi.small(this, "Um estado salvo só abre com a mesma versão do núcleo do console, e pode falhar entre aparelhos diferentes. O save feito dentro do jogo não tem esse limite."), 8);
        }
    }

    private static String titulo(String item, Registro r) {
        String p = item.substring(item.lastIndexOf('/') + 1);
        if (p.equals("cartao")) return "Cartão de memória";
        if (p.equals("cartucho") || p.equals("save")) return "Save do jogo";
        if (p.startsWith("estado ")) { String n = p.substring(p.lastIndexOf('.') + 1); return n.matches("\\d+") ? "Estado salvo, posição " + Integer.parseInt(n) : n.equals("autosave") ? "Ponto exato em que o jogo parou" : "Estado salvo automático"; }
        if (item.startsWith("ps2/")) return p;
        return p.equals("principal") ? "Save do jogo" : r.quem.isEmpty() ? "Outro usuário" : "Save de " + r.quem;
    }

    private void escolheu(Registro r, boolean aqui) {
        Sheet s = new Sheet(this).setTitle(data(r.gravado));
        if (aqui) { s.setMessage("Este é o save que está no jogo agora. Para apagá-lo da lista, volte antes para outro.").setPositiveButton("OK", null).show(); return; }
        s.setMessage("Gravado em " + r.aparelho + (r.versao.isEmpty() ? "" : ", com " + r.versao) + ".\n\nAo voltar para este save, ele passa a valer nos seus aparelhos. O que está no jogo agora continua guardado nesta lista.")
                .setPositiveButton("Voltar para este save", (d, w) -> faz("Colocando o save", () -> SavesForja.volta(getApplicationContext(), r)))
                .setNeutralButton("Apagar", (d, w) -> PUi.confirmDanger(this, "Apagar este save?", "O save de " + data(r.gravado) + " sai da lista neste aparelho e, na próxima sincronização, nos outros. Não dá para desfazer.", "Apagar",
                        () -> faz("Apagando", () -> { SavesForja.historico().apaga(r); SavesForja.mudou(getApplicationContext()); return null; })))
                .setNegativeButton("Cancelar", null).show();
    }

    private interface Acao { String faz() throws IOException; }
    private void faz(String titulo, Acao a) {
        Partida.Espera e = new Partida.Espera(this, titulo);
        SavesForja.depois(() -> {
            String m;
            try { m = a.faz(); } catch (IOException | RuntimeException x) { m = RecebeSaves.primeira(x.getMessage()) + ". Nada mudou no jogo."; }
            String t = m;
            Forja.TELA.post(() -> { e.fecha(); if (isFinishing() || isDestroyed()) return; if (t != null) new Sheet(this).setTitle("Não deu certo").setMessage(t).setPositiveButton("OK", null).show(); pede(); });
        });
    }

    // ---- Palavras ----

    static String ha(long t) {
        long d = System.currentTimeMillis() - t;
        return d < 60_000 ? "Agora há pouco" : String.valueOf(DateUtils.getRelativeTimeSpanString(t, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS));
    }
    private static String data(long t) { return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(t)); }
    private static String tempo(long ms) { long m = ms / 60_000; return m < 60 ? m + " min" : m / 60 + " h" + (m % 60 == 0 ? "" : " " + m % 60 + " min"); }
}
