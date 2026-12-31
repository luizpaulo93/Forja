// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import app.forja.core.Pastas;
import app.forja.core.SyncPs2;
import dev.peanuts.app.R;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;
import dev.peanuts.ui.Toasts;

/** A PS2 game's page: play, its disc's version, its folder's parts and its own settings */
public final class PaginaPs2 extends Activity {
    private static final int ARQUIVO = 1, CAPA = 2;
    private JogosPs2.Jogo j;
    private String parte;
    private final Runnable ouvinte = this::monta;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) parte = b.getString("parte");
        String p = getIntent().getStringExtra("jogo");
        for (JogosPs2.Jogo x : JogosPs2.lista) if (x.arquivo.getPath().equals(p)) j = x;
        if (j == null) { finish(); return; }   // the process was made anew and the list is not read yet: Home shows it again
        monta();
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putString("parte", parte); }
    @Override protected void onStart() { super.onStart(); Forja.ouve(ouvinte); }
    @Override protected void onStop() { Forja.deixa(ouvinte); super.onStop(); }
    @Override protected void onResume() { super.onResume(); if (j != null) { Partida.voltou(this); monta(); Atualizar.arruma(Pastas.Console.PS2, j.pasta(), () -> { if (!isDestroyed()) monta(); }); } }

    private int rolagem() { View v = findViewById(android.R.id.content); android.widget.ScrollView s = rola(v); return s == null ? 0 : s.getScrollY(); }
    private static android.widget.ScrollView rola(View v) {
        if (v instanceof android.widget.ScrollView) return (android.widget.ScrollView) v;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) { android.widget.ScrollView s = rola(((android.view.ViewGroup) v).getChildAt(i)); if (s != null) return s; }
        return null;
    }

    private void monta() {
        int y = rolagem();
        LinearLayout c = Tela.pagina(this, j.nome, null);
        File pasta = j.pasta();

        LinearLayout topo = PUi.card(this), r = PUi.row(this);
        r.setGravity(Gravity.TOP);
        ImageView capa = Tela.capaVazia(this, 12);
        capa.setContentDescription("Capa de " + j.nome);
        if (j.serial != null) capa.setOnClickListener(v -> escolheCapa());
        JogosPs2.capa(this, j, capa::setImageBitmap);
        r.addView(capa, new LinearLayout.LayoutParams(PUi.dp(this, 112), PUi.dp(this, 160)));
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(PUi.dp(this, 16), 0, 0, 0);
        TextView n = PUi.heading(this, j.nome);
        PUi.add(f, n, 0);
        List<String> fatos = new ArrayList<>();
        fatos.add(j.ps1 ? "PlayStation 1" : "PlayStation 2");
        if (!j.regiao().isEmpty()) fatos.add(j.regiao());
        fatos.add(j.formato());
        fatos.add(Forja.tamanho(j.tamanho));
        PUi.add(f, PUi.small(this, String.join(" · ", fatos)), 6);
        if (j.serial != null) PUi.add(f, PUi.small(this, "Código " + j.serial), 2);
        long quando = JogosPs2.jogado(this, j);
        PUi.add(f, PUi.small(this, quando == 0 ? "Ainda não jogado aqui" : "Jogado em " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(quando))), 2);
        r.addView(f, PUi.weight());
        topo.addView(r);
        File ponto = Partida.ponto(this, j);
        PUi.add(topo, PUi.action(this, R.drawable.ic_play, ponto == null ? "Jogar" : "Continuar de onde parou", PUi.Kind.PRIMARY, v -> Partida.joga(this, j)), 16);
        if (ponto != null) {
            PUi.add(topo, PUi.button(this, "Abrir pelo save do jogo", PUi.Kind.TONAL, v -> Partida.joga(this, j, false)), 8);
            PUi.add(topo, PUi.small(this, "Ponto guardado " + Continuar.quando(ponto.lastModified())), 8);
        }
        PUi.add(c, topo, 12);
        if (j.serial != null) {
            int q = QualidadePs2.nivel(this, j);
            Tela.linha(Tela.cartao(c, null), "gauge", "Qualidade", dev.peanuts.app.Qualidade.NOMES[q] + ". " + QualidadePs2.NOTAS[q], x -> QualidadePs2.menu(this, j, this::monta));
        }

        if (pasta != null) {
            List<SyncPs2.Versao> vs = SyncPs2.versoes(pasta);
            if (!vs.isEmpty()) {
                LinearLayout v = Tela.cartao(c, "Versão");
                SyncPs2.Versao e = Partida.escolhida(this, j);
                Tela.linha(v, "language", "O que abre no Jogar", e == null ? "Original" : e.nome + (e.patch ? ". O patch é aplicado na primeira vez" : ""), x -> versoes(vs, e));
            }
            LinearLayout p = Tela.cartao(c, "Pastas deste jogo");
            Tela.linha(p, "folder", "Tudo numa pasta só", "Solte aqui tradução, dublagem, mod, patch ou textura, até em ZIP. O app separa sozinho", x -> Forja.abrePasta(this, pasta));
            Tela.linha(p, "history", "Saves guardados", "Todos os saves deste jogo. Dá para voltar a qualquer um", x -> startActivity(new Intent(this, PaginaSaves.class).putExtra("jogo", "ps2/" + j.serial.toUpperCase(Locale.ROOT) + "/").putExtra("nome", j.nome)));
            parte(p, pasta, "saves", Pastas.SAVES, "Saves", "O cartão de memória deste jogo e os estados salvos. O app leva para o jogo antes de abrir e traz de volta depois.");
            parte(p, pasta, "mods", Pastas.MODS, "Mods", "Arquivos .pnach: entram e são ligados sozinhos quando o jogo abre.");
            parte(p, pasta, "picture", Pastas.TEXTURAS, "Texturas", "Pacotes de textura, em .zip ou em pasta com PNG ou DDS. O app instala e tira daqui, para não ocupar o dobro.");
            parte(p, pasta, "language", Pastas.TRADUCOES, "Traduções", "Disco já traduzido, patch (xdelta, IPS, BPS ou PPF), .pnach ou texturas traduzidas.");
            parte(p, pasta, "sound", Pastas.DUBLAGEM, "Dublagem", "Disco já dublado, patch (xdelta, IPS, BPS ou PPF) ou .pnach.");
            PUi.Setting u = Tela.linha(p, "dlc", "Updates e DLC", "O PS2 não tem. Correções e extras dele vêm como patch, textura ou disco alterado.", null);
            u.view.setAlpha(0.6f);
        } else {
            LinearLayout p = Tela.cartao(c, "Pastas deste jogo");
            Tela.linha(p, "info", "Sem pasta própria", "Este arquivo não tem o código de um disco de PS2, então o app não consegue ligar uma pasta a ele.", null);
        }

        LinearLayout s = Tela.cartao(c, "Ajustes só deste jogo");
        rota(s, "gpu", "Imagem", "Resolução, renderizador, proporção, filtros e correções", "Graphics");
        rota(s, "gauge", "Desempenho", "Velocidade, limite de quadros e geração de quadros", "Performance");
        Tela.driver(this, s, Pastas.Console.PS2, j.chave(), j.nome);
        rota(s, "audio", "Som", "Volume, sincronia e atraso", "Audio");
        rota(s, "controller", "Controle", "Botões, toque, vibração e analógicos", "Controls");
        rota(s, "text", "Informações na tela", "Quadros por segundo e uso do aparelho", "OnScreen");
        rota(s, "memory", "Cartões de memória", "Qual cartão este jogo usa", "cartoes");
        rota(s, "flask", "Patches e trapaças", "Tela larga, 60 quadros e códigos para este jogo", "Patches");
        rota(s, "cpu", "Avançado", "Processadores do PS2 e ajustes finos", "Advanced");
        if (y > 0) { android.widget.ScrollView sv = rola(findViewById(android.R.id.content)); if (sv != null) sv.post(() -> sv.scrollTo(0, y)); }
    }

    private void rota(LinearLayout c, String icone, String t, String v, String rota) { Tela.linha(c, icone, t, v, x -> Partida.pagina(this, j, rota)); }

    private void versoes(List<SyncPs2.Versao> vs, SyncPs2.Versao agora) {
        String[] nomes = new String[vs.size() + 1];
        nomes[0] = "Original";
        int k = 0;
        for (int i = 0; i < vs.size(); i++) { nomes[i + 1] = vs.get(i).nome; if (agora != null && vs.get(i).arquivo.equals(agora.arquivo)) k = i + 1; }
        new Sheet(this).setTitle("O que abre no Jogar").setSingleChoiceItems(nomes, k, (d, w) -> {
            Partida.versao(this, j, w == 0 ? null : vs.get(w - 1).arquivo.getPath());
            d.dismiss();
            monta();
        }).setNegativeButton("Cancelar", null).show();
    }

    // ---- The folder's parts ----

    private void parte(LinearLayout c, File pasta, String icone, String nome, String titulo, String oque) {
        File d = new File(pasta, nome);
        int n = conta(d);
        String v = n == 0 ? "Vazia" : n == 1 ? "1 arquivo" : n + " arquivos";
        if (nome.equals(Pastas.TEXTURAS) && Forja.prefs(this).getBoolean("ps2_texturas_" + j.chave(), false)) v = n == 0 ? "Instaladas no jogo" : v + ", mais as já instaladas";
        Tela.linha(c, icone, titulo, v, x -> new Sheet(this).setTitle(titulo).setMessage(oque + "\n\nForja/PS2/Por jogo/" + pasta.getName() + "/" + nome)
                .setPositiveButton("Adicionar arquivo", (q, w) -> escolhe(nome)).setNeutralButton("Abrir a pasta", (q, w) -> Forja.abrePasta(this, d)).setNegativeButton("Fechar", null).show());
    }

    private static int conta(File d) {
        File[] l = d.listFiles();
        int n = 0;
        if (l != null) for (File f : l) if (!f.getName().startsWith(".") && !f.getName().endsWith(SyncPs2.ANTES)) n += f.isDirectory() ? conta(f) : 1;
        return n;
    }

    private void escolhe(String p) {
        parte = p;
        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), ARQUIVO); }
        catch (RuntimeException e) { Toasts.makeText(this, "Este aparelho não tem um seletor de arquivos", Toast.LENGTH_LONG).show(); }
    }

    private void escolheCapa() {
        new Sheet(this).setTitle("Capa").setMessage("Você pode trocar a capa por uma imagem sua. Ela fica na pasta do jogo, com o nome capa.")
                .setPositiveButton("Escolher imagem", (d, w) -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), CAPA))
                .setNegativeButton("Fechar", null).show();
    }

    @Override protected void onActivityResult(int pedido, int res, Intent d) {
        super.onActivityResult(pedido, res, d);
        if (res != RESULT_OK || d == null || j == null || j.pasta() == null) return;
        List<Uri> us = new ArrayList<>();
        if (d.getClipData() != null) for (int i = 0; i < d.getClipData().getItemCount(); i++) us.add(d.getClipData().getItemAt(i).getUri());
        else if (d.getData() != null) us.add(d.getData());
        File pasta = j.pasta();
        boolean capa = pedido == CAPA;
        File alvo = capa ? pasta : new File(pasta, parte == null ? Pastas.MODS : parte);
        Partida.Espera e = new Partida.Espera(this, capa ? "Capa" : "Copiando");
        Forja.FUNDO.execute(() -> {
            String erro = null; int feitos = 0;
            for (Uri u : us) {
                if (e.parou) break;
                String nome = nome(u);
                if (capa) { String x = nome.substring(nome.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT); nome = "capa." + (x.matches("png|webp|jpeg") ? x : "jpg"); for (String v : new String[] {"jpg", "png", "jpeg", "webp"}) new File(alvo, "capa." + v).delete(); }
                File f = new File(alvo, nome), t = new File(alvo, "." + nome + ".parte");
                e.diz(nome);
                try (InputStream in = getContentResolver().openInputStream(u)) {
                    if (in == null) throw new IOException("arquivo indisponível");
                    Files.copy(in, t.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    Files.move(t.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    feitos++;
                } catch (IOException | RuntimeException x) { erro = nome + ": " + x.getMessage(); t.delete(); }
            }
            String m = erro != null ? "Não deu para copiar " + erro : feitos == 1 ? "Copiado" : feitos + " arquivos copiados";
            Forja.TELA.post(() -> { e.fecha(); Toasts.makeText(this, m, Toast.LENGTH_LONG).show(); if (capa) JogosPs2.esqueceCapa(j); if (!isFinishing()) monta(); });
        });
    }

    private String nome(Uri u) { return nome(this, u); }
    static String nome(android.content.Context c, Uri u) {
        try (Cursor q = c.getContentResolver().query(u, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (q != null && q.moveToFirst() && q.getString(0) != null) return new File(q.getString(0).replace('/', '_')).getName();
        } catch (RuntimeException e) { /* a name of our own */ }
        return "arquivo";
    }
}
