// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import app.forja.core.Pastas;
import app.forja.core.Pastas.Console;
import dev.peanuts.app.Qualidade;
import dev.peanuts.app.R;
import dev.peanuts.launch.PlayLedger;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;
import dev.peanuts.ui.Toasts;

/** A página de um jogo de Super Nintendo, Nintendo 64, Wii U, GameCube, Wii, PSP ou PS Vita: jogar de onde parou, a qualidade, a versão que abre, a pasta dele e os ajustes só dele */
public final class PaginaMais extends Activity implements Ajuda.DeConsole {
    private static final int ARQUIVO = 1, CAPA = 2;
    private JogosMais.Jogo j; private Mais m; private String parte;
    private final Runnable ouvinte = this::monta;

    static Intent intencao(Context c, JogosMais.Jogo j) { return new Intent(c, PaginaMais.class).putExtra("jogo", j.id()); }
    @Override public String console() { return JogosMais.curto(j.console); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) parte = b.getString("parte");
        String p = getIntent().getStringExtra("jogo");
        for (JogosMais.Jogo x : JogosMais.lista) if (x.id().equals(p)) j = x;
        m = j == null ? null : Mais.de(j.console);
        if (m == null) { j = null; finish(); return; }
        monta();
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putString("parte", parte); }
    @Override protected void onStart() { super.onStart(); Forja.ouve(ouvinte); }
    @Override protected void onStop() { Forja.deixa(ouvinte); super.onStop(); }
    @Override protected void onResume() { super.onResume(); if (j != null) { AbreMais.voltou(this); monta(); Atualizar.arruma(j.console, j.pasta(), () -> { if (!isDestroyed()) monta(); }); } }

    private static ScrollView rola(View v) {
        if (v instanceof ScrollView) return (ScrollView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { ScrollView s = rola(((ViewGroup) v).getChildAt(i)); if (s != null) return s; }
        return null;
    }

    private void monta() {
        if (j == null) return;
        ScrollView antes = rola(findViewById(android.R.id.content));
        int y = antes == null ? 0 : antes.getScrollY();
        LinearLayout c = Tela.pagina(this, j.nome, null);
        File pasta = j.pasta();
        boolean dolphin = Dolphin.meu(j.console), psp = j.console == Console.PSP, vita = j.console == Console.VITA, deitada = j.console == Console.SNES || j.console == Console.N64;   // as caixas do SNES e do N64 são deitadas

        LinearLayout topo = PUi.card(this), r = PUi.row(this);
        r.setGravity(Gravity.TOP);
        ImageView capa = Tela.capaVazia(this, 12);
        capa.setContentDescription("Capa de " + j.nome);
        capa.setOnClickListener(v -> escolheCapa());
        JogosMais.capa(this, j, capa::setImageBitmap);
        r.addView(capa, new LinearLayout.LayoutParams(PUi.dp(this, deitada ? 152 : 112), PUi.dp(this, deitada ? 110 : 158)));
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(PUi.dp(this, 16), 0, 0, 0);
        PUi.add(f, PUi.heading(this, j.nome), 0);
        List<String> fatos = new ArrayList<>();
        fatos.add(JogosMais.nome(j.console));
        if (!j.regiao.isEmpty()) fatos.add(j.regiao);
        fatos.add(j.formato());
        if (j.tamanho > 0) fatos.add(Forja.tamanho(j.tamanho));
        PUi.add(f, PUi.small(this, String.join(" · ", fatos)), 6);
        long quando = JogosMais.jogado(this, j), tempo = JogosMais.tempo(this, j);
        String q = Continuar.quando(quando);
        PUi.add(f, PUi.small(this, quando == 0 ? "Ainda não jogado aqui" : (tempo >= 60_000 ? PlayLedger.text(tempo) + " de jogo · " : "Jogado ") + q), 2);
        r.addView(f, PUi.weight());
        topo.addView(r);
        boolean ponto = pasta != null && AbreMais.temPonto(j);
        PUi.add(topo, PUi.action(this, R.drawable.ic_play, ponto ? "Continuar de onde parou" : "Jogar", PUi.Kind.PRIMARY, v -> AbreMais.joga(this, j, false)), 16);
        if (ponto) {
            PUi.add(topo, PUi.button(this, "Abrir pelo save do jogo", PUi.Kind.QUIET, v -> AbreMais.joga(this, j, true)), 6);
            PUi.add(topo, PUi.small(this, "Ponto guardado " + Continuar.quando(AbreMais.quandoPonto(j))), 8);
        }
        if (j.console == Console.WIIU) PUi.add(c, WiiU.aviso(this), 12);
        if (vita) PUi.add(c, Vita.aviso(this), 12);
        PUi.add(c, topo, 12);

        int n = m.nivel(this, j.chave);
        LinearLayout q1 = Tela.cartao(c, null);
        Tela.linha(q1, "gauge", "Qualidade", Qualidade.NOMES[n] + ". " + m.notas()[n], x -> AjustesMais.qualidade(this, m, j.chave, j.nome, this::monta));
        if (Velocidade.tem(j.console)) Tela.linha(q1, "fast_forward", Velocidade.TITULO, Velocidade.nome(Velocidade.de(this, m, j.chave)), x -> Velocidade.abre(this, Velocidade.de(this, m, j.chave), v -> Velocidade.poe(this, m, j.chave, v), this::monta));

        Camera.cartao(this, c, j, this::monta);

        List<File> vs = AbreMais.versoes(j);
        if (!vs.isEmpty()) {
            File e = AbreMais.versao(this, j);
            LinearLayout vl = Tela.cartao(c, "Versão");
            Tela.linha(vl, "language", "O que abre no Jogar", e == null ? "Original" : AbreMais.nome(e) + (e.isDirectory() ? ". Entra por cima do disco, sem mudar o seu arquivo" : app.forja.core.Patch.suporta(e.getName()) ? ". O patch é aplicado na hora, sem mudar o seu arquivo" : ""), x -> versoes(vs, e));
            if (e != null && e.isDirectory()) Tela.linha(vl, "settings", "O que ligar no mod", "As partes do mod, uma a uma", x -> AjustesMais.motor(this, j, Dolphin.MODS, e));
        }

        if (pasta != null) {
            LinearLayout p = Tela.cartao(c, "Pastas deste jogo");
            boolean wiiu = j.console == Console.WIIU;
            Tela.linha(p, "folder", "Tudo numa pasta só", vita ? "Solte aqui atualização, DLC, tradução, dublagem, mod ou texturas, até em ZIP. O app separa sozinho e junta com o jogo ao abrir" : wiiu ? "Solte aqui atualização, DLC, tradução, dublagem ou mod. O app separa sozinho" : dolphin ? "Solte aqui tradução, dublagem, mod ou texturas, até em ZIP. O app separa sozinho" : psp ? "Solte aqui atualização, DLC, tradução, dublagem ou texturas, até em ZIP. O app separa sozinho" : "Solte aqui tradução, dublagem, mod ou patch, até em ZIP. O app separa sozinho", x -> Forja.abrePasta(this, pasta));
            if (wiiu) {
                parte(p, pasta, "update", Pastas.UPDATES, "Updates", "A atualização do jogo, em pasta com code, content e meta, ou em WUA. O app junta com o jogo ao abrir.");
                parte(p, pasta, "dlc", Pastas.DLC, "DLC", "O conteúdo extra do jogo, em pasta com code, content e meta.");
            }
            if (vita) {
                parte(p, pasta, "update", Pastas.UPDATES, "Updates", "A atualização do jogo, em VPK, ZIP ou pasta com sce_sys, já sem a proteção da loja. O app junta com o jogo ao abrir.");
                parte(p, pasta, "dlc", Pastas.DLC, "DLC", "O conteúdo extra do jogo, em VPK, ZIP ou pasta com sce_sys, já sem a proteção da loja.");
            }
            if (psp) parte(p, pasta, "dlc", Pastas.DLC, "Atualização e DLC", "A atualização (PBOOT.PBP) e o conteúdo extra do jogo, como vão em PSP/GAME no cartão de memória. O jogo os encontra ao abrir.");
            Tela.linha(p, "history", "Saves guardados", "Todos os saves deste jogo. Dá para voltar a qualquer um", x -> startActivity(new Intent(this, PaginaSaves.class).putExtra("jogo", j.console.name().toLowerCase(Locale.ROOT) + "/" + j.chave + "/").putExtra("nome", j.nome)));
            parte(p, pasta, "saves", Pastas.SAVES, "Saves", vita ? "Ponha aqui uma pasta de save trazida do seu PS Vita, já aberta por um programa de saves, se este jogo ainda não tem um save no app. Depois ele mora na memória do console, em Forja/PS Vita/Dados." : j.console == Console.WII ? "O ponto de onde você parou. O save do próprio jogo fica na memória do Wii, em Forja/Wii/Dados." : "O save do próprio jogo e os pontos guardados, com o de onde você parou. O jogo lê e escreve direto aqui.");
            parte(p, pasta, "mods", Pastas.MODS, "Mods", dolphin ? "Mods em pasta com riivolution, um patch em IPS, BPS ou xdelta para o jogo em ISO, ou o jogo já modificado." : vita ? "Mods em pasta ou em ZIP, com os arquivos nas mesmas pastas em que estão no jogo. Vale também a pasta rePatch. O app guarda os arquivos originais e os devolve quando o mod sai." : wiiu ? "Pacotes gráficos e mods, em pasta com rules.txt ou em .zip." : psp ? "Uma versão modificada do jogo, ou um patch em IPS, BPS, PPF ou xdelta." : "Uma versão modificada do jogo, ou um patch em IPS, BPS ou xdelta.");
            if (j.console == Console.N64 || dolphin || psp || vita) parte(p, pasta, "picture", Pastas.TEXTURAS, "Texturas", dolphin ? "Pacotes de textura em alta resolução, em PNG ou DDS, com os nomes que o Dolphin usa." : vita ? "Pacotes de textura em alta resolução feitos para o Vita3K, em PNG ou DDS." : psp ? "Pacotes de textura em alta resolução feitos para o PPSSPP, com o textures.ini. Pode ser a pasta inteira ou o ZIP." : "Pacotes de textura em alta resolução.");
            parte(p, pasta, "language", Pastas.TRADUCOES, "Traduções", dolphin ? "A tradução em pasta com riivolution, um patch em IPS, BPS ou xdelta para o jogo em ISO, ou o jogo já traduzido." : vita ? "A tradução, em pasta ou em ZIP, com os arquivos nas mesmas pastas em que estão no jogo." : wiiu ? "Tradução do jogo, em pacote com rules.txt." : "O jogo já traduzido, ou o patch da tradução em IPS, BPS ou xdelta.");
            parte(p, pasta, "sound", Pastas.DUBLAGEM, "Dublagem", dolphin ? "A dublagem em pasta com riivolution, ou o jogo já dublado." : vita ? "A dublagem, em pasta ou em ZIP, com os arquivos nas mesmas pastas em que estão no jogo." : wiiu ? "Dublagem do jogo, em pacote com rules.txt." : "O jogo já dublado, ou o patch dele.");
        }
        LinearLayout s = Tela.cartao(c, "Ajustes só deste jogo");
        for (String g : Opcoes.grupos(m.lista())) if (!g.equals("Qualidade")) Tela.linha(s, AjustesMais.icone(g), g, AjustesMais.resumo(m, g), x -> startActivity(AjustesMais.intencao(this, j, g)));
        if (dev.peanuts.app.Drivers.tem(j.console)) Tela.driver(this, s, j.console, j.chave, j.nome);
        if (j.console == Console.WIIU) AjustesMais.tudo(this, Tela.cartao(c, null));
        if (dolphin) {
            LinearLayout t = Tela.cartao(c, null);
            Tela.linha(t, "settings", "Trapaças e correções", "Os códigos deste jogo, e os que o app já traz para consertar defeitos dele", x -> AjustesMais.motor(this, j, Dolphin.CODIGOS, null));
            Tela.linha(t, "controller", "Todos os ajustes deste jogo", "Cada botão do controle, o vídeo, o som e o resto. O que você mudar vale só para este jogo", x -> AjustesMais.motor(this, j, Dolphin.TUDO, null));
        }
        if (y > 0) { ScrollView sv = rola(findViewById(android.R.id.content)); if (sv != null) sv.post(() -> sv.scrollTo(0, y)); }
    }

    private void versoes(List<File> vs, File agora) {
        String[] nomes = new String[vs.size() + 1];
        nomes[0] = "Original";
        int k = 0;
        for (int i = 0; i < vs.size(); i++) { nomes[i + 1] = AbreMais.nome(vs.get(i)); if (vs.get(i).equals(agora)) k = i + 1; }
        new Sheet(this).setTitle("O que abre no Jogar").setSingleChoiceItems(nomes, k, (d, w) -> { AbreMais.versao(this, j, w == 0 ? null : vs.get(w - 1)); d.dismiss(); monta(); }).setNegativeButton("Cancelar", null).show();
    }

    @Override public void onRequestPermissionsResult(int pedido, String[] quais, int[] res) {
        super.onRequestPermissionsResult(pedido, quais, res);
        if (pedido == Camera.PEDIDO && j != null) Camera.resposta(this, j, this::monta);
    }

    // ---- As partes da pasta ----

    private void parte(LinearLayout c, File pasta, String icone, String nome, String titulo, String oque) {
        File d = new File(pasta, nome);
        int n = conta(d);
        Tela.linha(c, icone, titulo, n == 0 ? "Vazia" : n == 1 ? "1 arquivo" : n + " arquivos", x -> new Sheet(this).setTitle(titulo).setMessage(oque + "\n\nForja/" + j.console.pasta + "/Por jogo/" + pasta.getName() + "/" + nome)
                .setPositiveButton("Adicionar arquivo", (q, w) -> escolhe(nome)).setNeutralButton("Abrir a pasta", (q, w) -> Forja.abrePasta(this, d)).setNegativeButton("Fechar", null).show());
    }
    private static int conta(File d) {
        File[] l = d.listFiles();
        int n = 0;
        if (l != null) for (File f : l) if (!f.getName().startsWith(".")) n += f.isDirectory() ? conta(f) : 1;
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
        File pasta = j == null ? null : j.pasta();
        if (res != RESULT_OK || d == null || pasta == null) return;
        List<Uri> us = new ArrayList<>();
        if (d.getClipData() != null) for (int i = 0; i < d.getClipData().getItemCount(); i++) us.add(d.getClipData().getItemAt(i).getUri());
        else if (d.getData() != null) us.add(d.getData());
        boolean capa = pedido == CAPA;
        File alvo = capa ? pasta : new File(pasta, parte == null ? Pastas.MODS : parte);
        Partida.Espera e = new Partida.Espera(this, capa ? "Capa" : "Copiando");
        Forja.FUNDO.execute(() -> {
            String erro = null; int feitos = 0;
            for (Uri u : us) {
                if (e.parou) break;
                String nome = PaginaPs2.nome(this, u);
                String x = nome.substring(nome.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT), destino = capa ? "capa." + (x.matches("png|webp|jpeg") ? x : "jpg") : nome;
                File f = new File(alvo, destino), t = new File(alvo, "." + destino + ".parte");
                e.diz(nome);
                try (InputStream in = getContentResolver().openInputStream(u)) {
                    if (in == null) throw new IOException("arquivo indisponível");
                    Files.copy(in, t.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    if (capa) for (String v : new String[] {"jpg", "png", "jpeg", "webp"}) new File(alvo, "capa." + v).delete();
                    Files.move(t.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    feitos++;
                } catch (IOException | RuntimeException q) { erro = nome + ": " + q.getMessage(); t.delete(); }
            }
            String msg = erro != null ? "Não deu para copiar " + erro : feitos == 1 ? "Copiado" : feitos + " arquivos copiados";
            Forja.TELA.post(() -> { e.fecha(); Toasts.makeText(this, msg, Toast.LENGTH_LONG).show(); if (capa) JogosMais.esqueceCapa(j); if (!isFinishing()) monta(); });
        });
    }
}
