// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import app.forja.core.Pastas.Console;
import dev.peanuts.app.Qualidade;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;
import dev.peanuts.ui.Toasts;

/** Os ajustes de um console novo: para todos os jogos ou, com a chave de um, só dele. Uma página por grupo, e o começo reúne os grupos e as pastas */
public final class AjustesMais extends Activity implements Ajuda.DeConsole {
    private Console k; private String jogo, nome, grupo; private Mais m;

    static Intent intencao(Context c, Console k) { return new Intent(c, AjustesMais.class).putExtra("console", k.name()); }
    /** De dentro do jogo, onde só se sabe a chave e o nome dele */
    public static Intent intencao(Context c, Console k, String chave, String nome) { return intencao(c, k).putExtra("jogo", chave).putExtra("nome", nome); }
    static Intent intencao(Context c, JogosMais.Jogo j, String grupo) { return intencao(c, j.console).putExtra("jogo", j.chave).putExtra("nome", j.nome).putExtra("grupo", grupo); }
    @Override public String console() { return JogosMais.curto(k); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = getIntent();
        k = Console.valueOf(i.getStringExtra("console"));
        jogo = i.getStringExtra("jogo"); nome = i.getStringExtra("nome"); grupo = i.getStringExtra("grupo");
        m = Mais.de(k);
        if (m == null) { finish(); return; }
        monta();
    }
    @Override protected void onResume() { super.onResume(); if (m != null) monta(); }

    private void monta() {
        String paraQuem = jogo == null ? "Valem para todos os jogos sem ajuste próprio" : "Só de " + nome;
        LinearLayout c = Tela.pagina(this, grupo != null ? grupo : "Ajustes do " + JogosMais.nome(k), paraQuem);
        if (grupo != null) { opcoes(c); return; }
        if (jogo != null) { doJogo(c); return; }
        if (k == Console.WIIU) PUi.add(c, WiiU.aviso(this), 12);
        if (k == Console.VITA) PUi.add(c, Vita.aviso(this), 12);
        LinearLayout s = Tela.cartao(c, "Biblioteca");
        List<File> p = JogosMais.pastas(this, k);
        for (int i = 0; i < p.size(); i++) {
            File f = p.get(i); boolean fixa = i == 0;
            Tela.linha(s, "folder_games", fixa ? "Pasta de jogos" : "Mais uma pasta de jogos", f.getPath(), v -> { if (fixa) Forja.abrePasta(this, f); else tira(f); });
        }
        Tela.linha(s, "add", "Adicionar pasta de jogos", "Outra pasta da memória ou do cartão SD", v -> {
            try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), 1); } catch (RuntimeException e) { Toasts.makeText(this, "Este aparelho não tem um seletor de pastas", Toast.LENGTH_LONG).show(); }
        });
        Tela.linha(s, "picture", "Baixar capas", "Busca a capa de cada jogo na internet, uma vez só", null).toggle(this, JogosMais.baixaCapas(this, k), (x, on) -> Forja.prefs(this).edit().putBoolean("capas_" + k.name(), on).apply());
        LinearLayout g = Tela.cartao(c, "Jogo");
        int n = m.nivel(this, null);
        Tela.linha(g, "gauge", "Qualidade", Qualidade.NOMES[n] + ". Para os jogos em que você não escolheu outra", v -> qualidade(this, m, null, null, this::monta));
        for (String x : Opcoes.grupos(m.lista())) if (!x.equals("Qualidade")) Tela.linha(g, icone(x), x, resumo(m, x), v -> startActivity(intencao(this, k).putExtra("grupo", x)));
        if (dev.peanuts.app.Drivers.tem(k)) Tela.driver(this, g, k, null, null);
        if (k == Console.WIIU) tudo(this, Tela.cartao(c, "Mais do Wii U"));
        if (Dolphin.meu(k)) Tela.linha(Tela.cartao(c, "Mais do " + JogosMais.nome(k)), "controller", "Todos os ajustes do motor", "Cada botão do controle, o vídeo, o som e o resto. O motor é o mesmo no GameCube e no Wii", v -> motor(this, null, Dolphin.TUDO, null));
        LinearLayout o = Tela.cartao(c, null);
        Tela.linha(o, "info", "Sobre o núcleo", m.nucleo(), null);
    }

    /** O começo dos ajustes de um jogo só, aberto de dentro dele */
    private void doJogo(LinearLayout c) {
        LinearLayout g = Tela.cartao(c, null);
        int n = m.nivel(this, jogo);
        Tela.linha(g, "gauge", "Qualidade", Qualidade.NOMES[n] + ". " + m.notas()[n], v -> qualidade(this, m, jogo, nome, this::monta));
        for (String x : Opcoes.grupos(m.lista())) if (!x.equals("Qualidade")) Tela.linha(g, icone(x), x, resumo(m, x), v -> startActivity(intencao(this, k).putExtra("jogo", jogo).putExtra("nome", nome).putExtra("grupo", x)));
        if (dev.peanuts.app.Drivers.tem(k)) Tela.driver(this, g, k, jogo, nome);
    }

    /** A tela do próprio motor, com o que não cabe nos ajustes do Forja */
    static void tudo(Activity a, LinearLayout s) {
        Tela.linha(s, "controller", "Todos os ajustes do Wii U", "Controles e botões na tela, pacotes gráficos, atualizações instaladas, contas e aparelhos USB", v -> {
            if (AbreMais.aberto(a, ":wiiu")) { Toasts.makeText(a, "Saia do jogo de Wii U antes. Dentro dele, os mesmos ajustes estão no menu", Toast.LENGTH_LONG).show(); return; }
            a.startActivity(new Intent().setClassName(a.getPackageName(), WiiU.TUDO));
        });
    }

    /** Uma tela do Dolphin, com o jogo fechado: os dois consoles usam o mesmo processo. j null: vale para todos os jogos */
    static void motor(Activity a, JogosMais.Jogo j, String tela, File mod) {
        if (AbreMais.aberto(a, ":dolphin")) { Toasts.makeText(a, "Saia do jogo de Wii ou de GameCube antes. Dentro dele, os mesmos ajustes estão no menu", Toast.LENGTH_LONG).show(); return; }
        Intent i = new Intent().setClassName(a.getPackageName(), tela);
        if (j == null) i.putExtra(app.forja.core.Contrato.CONSOLE, a instanceof AjustesMais ? ((AjustesMais) a).k.name() : Console.WII.name());
        else AbreMais.dolphin(i, j, mod).putExtra(app.forja.core.Contrato.SERIAL, j.chave).putExtra(app.forja.core.Contrato.NOME, mod == null ? j.nome : AbreMais.nome(mod));
        a.startActivity(i);
    }

    static String icone(String grupo) {
        switch (grupo) {
            case "Imagem": return "display";
            case "Desempenho": return "cpu";
            case "Som": return "audio";
            case "Controle": return "controller";
            case "Qualidade": return "gauge";
            default: return "settings";
        }
    }
    /** Os nomes das primeiras opções do grupo */
    public static String resumo(Mais m, String grupo) {
        List<String> l = new ArrayList<>();
        for (Opcoes.Opcao q : m.lista()) if (q.grupo.equals(grupo) && l.size() < 4) l.add(l.isEmpty() ? q.titulo : q.titulo.substring(0, 1).toLowerCase(java.util.Locale.ROOT) + q.titulo.substring(1));
        return String.join(", ", l);
    }

    private void opcoes(LinearLayout c) {
        if (grupo.equals("Qualidade")) PUi.add(c, PUi.small(this, "Mudar qualquer um destes leva " + (jogo == null ? "" : "este jogo ") + "para o nível Avançado, e o app não mexe mais."), 10);
        ListaOpcoes.Fonte f = new ListaOpcoes.Fonte() {
            @Override public String le(Opcoes.Opcao q) { return m.valor(AjustesMais.this, jogo, q); }
            @Override public void escreve(Opcoes.Opcao q, String v) {
                m.muda(AjustesMais.this, jogo, q, v);
                if (v.equals("livre")) ListaOpcoes.livre(AjustesMais.this, m.opcoes(AjustesMais.this).le(jogo, "livre", "133"), x -> m.opcoes(AjustesMais.this).escreve(jogo, "livre", x));
            }
        };
        LinearLayout l = Tela.cartao(c, null);
        for (Opcoes.Opcao q : m.lista()) if (q.grupo.equals(grupo)) ListaOpcoes.linha(this, l, q, false, f, this::monta);
        PUi.add(c, PUi.button(this, jogo == null ? "Voltar ao que vem no app" : "Usar os ajustes de todos os jogos", PUi.Kind.QUIET, v -> {
            for (Opcoes.Opcao q : m.lista()) if (q.grupo.equals(grupo)) m.opcoes(this).escreve(jogo, q.chave, null);
            if (grupo.equals("Qualidade")) m.nivel(this, jogo, Qualidade.AUTOMATICO);
            monta();
        }), 14);
    }

    static void qualidade(Activity a, Mais m, String jogo, String nome, Runnable feito) {
        String[] l = new String[Qualidade.NOMES.length];
        for (int i = 0; i < l.length; i++) l[i] = Qualidade.NOMES[i] + ": " + m.notas()[i];
        new Sheet(a).setTitle(nome == null ? "Qualidade" : "Qualidade \u00b7 " + nome).setSingleChoiceItems(l, m.nivel(a, jogo), (d, w) -> {
            d.dismiss();
            if (w == Qualidade.AVANCADO) {
                for (Opcoes.Opcao q : m.lista()) if (q.nivel) { m.muda(a, jogo, q, m.valor(a, jogo, q)); break; }   // cada valor fica como está, e daí em diante é da pessoa
                a.startActivity(new Intent(a, AjustesMais.class).putExtra("console", nomeDe(m)).putExtra("jogo", jogo).putExtra("nome", nome).putExtra("grupo", "Qualidade"));
            } else m.nivel(a, jogo, w);
            feito.run();
        }).setNegativeButton("Cancelar", null).show();
    }
    private static String nomeDe(Mais m) { for (Console k : JogosMais.CONSOLES) if (Mais.de(k) == m) return k.name(); return Console.SNES.name(); }

    private List<File> extras() { List<File> l = new ArrayList<>(JogosMais.pastas(this, k)); l.remove(0); return l; }
    private void troca(List<File> l) { JogosMais.pastas(this, k, l); JogosMais.varre(this); monta(); }

    private void tira(File f) {
        PUi.confirmDanger(this, "Tirar esta pasta da lista?", f.getPath() + "\n\nNenhum arquivo é apagado.", "Tirar", () -> { List<File> l = extras(); l.remove(f); troca(l); });
    }

    @Override protected void onActivityResult(int q, int r, Intent d) {
        super.onActivityResult(q, r, d);
        if (r != RESULT_OK || d == null || d.getData() == null) return;
        File f = AjustesPs2.caminho(d.getData());
        if (f == null || !f.isDirectory()) { Toasts.makeText(this, "Escolha uma pasta da memória do aparelho ou do cartão SD", Toast.LENGTH_LONG).show(); return; }
        if (JogosMais.pastas(this, k).contains(f)) return;
        List<File> l = extras();
        l.add(f);
        troca(l);
    }
}
