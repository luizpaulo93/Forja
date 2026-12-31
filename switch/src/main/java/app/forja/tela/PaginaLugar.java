// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import java.io.File;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;

import app.forja.core.Lugar;
import app.forja.core.Pastas.Console;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Toasts;

/**
 * Aparelho ou cartão SD: tudo de uma vez, com um toque, ou um item por vez. O resto (outra pasta, espaço, abrir as pastas) fica em Avançado.
 */
public final class PaginaLugar extends Activity {
    private static final int PASTA = 1;
    private static boolean avancado;
    private final Runnable muda = () -> { if (!isFinishing() && !isDestroyed()) monta(); };
    private String montada;
    private ScrollView rolo;

    @Override protected void onCreate(Bundle b) { super.onCreate(b); }
    @Override protected void onStart() { super.onStart(); Cartao.olhaOutra(this); montada = null; monta(); Forja.ouve(muda); if (Forja.acesso()) Passagem.liga(this); }
    @Override protected void onStop() { Forja.deixa(muda); super.onStop(); }

    private void denovo() { montada = null; monta(); }

    private void monta() {
        File r = Lugar.raiz(), o = Lugar.outra();
        List<StorageVolume> l = Cartao.todos(this);
        boolean la = Cartao.noCartao(r), tem = la && Lugar.pronto() || !l.isEmpty();
        StringBuilder m = new StringBuilder().append(r).append(o).append(tem).append(avancado).append(Lugar.pronto()).append(Passagem.marca(this));
        if (Lugar.pronto()) for (Console k : Onde.ORDEM) m.append(Onde.linha(k)).append(Onde.de(this, k));
        if (m.toString().equals(montada)) return;   // a lista foi lida de novo e nada mudou: a página não pula
        montada = m.toString();
        int y = rolo == null ? 0 : rolo.getScrollY();
        LinearLayout c = Tela.pagina(this, "Aparelho ou cartão SD", "Escolha onde ficam os jogos e o resto. O app abre os jogos dos dois lugares");
        rolo = c.getParent() instanceof ScrollView ? (ScrollView) c.getParent() : null;
        if (rolo != null && y > 0) { ScrollView s = rolo; s.post(() -> s.scrollTo(0, y)); }
        if (!Lugar.pronto()) { Cartao.fora(this, c); outra(PUi.add(c, PUi.listCard(this), 14), l); return; }
        android.view.View parada = Passagem.cartao(this);
        if (parada != null) PUi.add(c, parada, 14);
        if (!tem) {
            LinearLayout x = PUi.card(this);
            PUi.add(x, PUi.heading(this, "Nenhum cartão SD"), 0);
            PUi.add(x, PUi.body(this, "Está tudo na memória do aparelho. Se há um cartão nele, veja se está bem encaixado e formatado pelo próprio aparelho."), 8);
            PUi.add(c, x, 14);
        } else {
            boolean tudoLa = la, tudoAqui = !la;
            for (Console k : Onde.ORDEM) { boolean x = Cartao.noCartao(Onde.de(this, k)); int[] n = Onde.conta(k); tudoLa &= x && n[0] == 0; tudoAqui &= !x && n[1] == 0; }
            LinearLayout x = PUi.card(this);
            PUi.add(x, PUi.heading(this, tudoLa ? "Tudo está no cartão SD" : tudoAqui ? "Tudo está no aparelho" : "Parte no aparelho, parte no cartão"), 0);
            PUi.add(x, PUi.small(this, "Livres: " + Forja.tamanho(getFilesDir().getUsableSpace()) + " no aparelho, " + Forja.tamanho(livreNoCartao(l)) + " no cartão SD"), 6);
            File k = Onde.lugar(this, true);
            if (!tudoLa) PUi.add(x, PUi.button(this, "Passar tudo para o cartão SD", PUi.Kind.PRIMARY, v -> tudo(true)), 14);
            if (!tudoAqui) PUi.add(x, PUi.button(this, "Trazer tudo para o aparelho", tudoLa ? PUi.Kind.TONAL : PUi.Kind.QUIET, v -> tudo(false)), tudoLa ? 14 : 8);
            if (!la && o == null && k != null) PUi.add(x, PUi.button(this, "Só criar as pastas no cartão", PUi.Kind.QUIET, v -> criaPastas(k)), 8);
            PUi.add(c, x, 14);

            PUi.add(c, PUi.section(this, "Ou escolha um por um"), 24);
            LinearLayout q = PUi.listCard(this);
            item(q, "Sistema e Saves", "BIOS, chaves, firmware e os saves", la, x2 -> { File p = Onde.lugar(this, x2); if (p != null) Cartao.troca(this, p, false); });
            for (Console n : Onde.ORDEM) if (n == Console.SWITCH || n == Console.PS2 || Mais.de(n) != null)
                item(q, Onde.nome(n), Onde.linha(n), Cartao.noCartao(Onde.de(this, n)), x2 -> Onde.leva(this, EnumSet.of(n), x2, this::denovo));
            PUi.add(c, q, 10);
        }

        LinearLayout t = PUi.add(c, PUi.listCard(this), 24);
        PUi.Setting av = Tela.linha(t, "settings", "Avançado", "Outra pasta, abrir as pastas e ter espaço de volta", null);
        av.view.setOnClickListener(v -> { avancado = !avancado; denovo(); });
        av.toggle(this, avancado, (b, on) -> { if (on != avancado) { avancado = on; denovo(); } });
        if (!avancado) return;
        if (o != null) Tela.linha(t, "trash", "Liberar espaço", "Apagar as cópias de jogos que estão iguais nos dois lugares. O app confere antes", v -> {
            Partida.Espera e = new Partida.Espera(this, "Vendo os dois lugares");
            Forja.FUNDO.execute(() -> { List<app.forja.core.Reparte.Item> i = Onde.repetidos(this); Forja.TELA.post(() -> {
                e.fecha();
                if (e.parou || isFinishing() || isDestroyed()) return;
                if (i.isEmpty()) new dev.peanuts.ui.Sheet(this).setTitle("Nada para apagar").setMessage("Nenhum jogo está repetido nos dois lugares.").setPositiveButton("OK", null).show(); else Onde.libera(this, i, this::denovo);
            }); });
        });
        Tela.linha(t, la ? "storage" : "tablet", "Abrir a pasta Forja", Cartao.caminho(r), v -> Forja.abrePasta(this, r));
        if (o != null) Tela.linha(t, la ? "tablet" : "storage", "Abrir a outra pasta Forja", Cartao.caminho(o), v -> Forja.abrePasta(this, o));
        outra(t, l);
        PUi.add(c, PUi.small(this, "Nada é apagado sem você tocar em Apagar. Se um save for diferente nos dois lugares, vale o mais recente, e os dois ficam guardados. " + Cartao.FICA), 12);
        PUi.add(c, PUi.small(this, "Não tire o cartão com um jogo aberto. Um cartão lento demora mais para abrir os jogos; os do tipo A2 são os melhores para isso."), 8);
    }

    private void outra(LinearLayout t, List<StorageVolume> l) { Tela.linha(t, "folder", "Usar outra pasta", "Se a pasta Forja estiver com outro nome ou em outro lugar, mostre onde ela está", v -> escolhe(l)); }
    private long livreNoCartao(List<StorageVolume> l) { File f = Cartao.noCartao(Lugar.raiz()) ? Lugar.raiz() : l.get(0).getDirectory(); return f == null ? 0 : f.getUsableSpace(); }

    private void tudo(boolean cartao) {
        File p = Onde.lugar(this, cartao);
        if (p == null) { Toasts.makeText(this, "O cartão SD não apareceu", Toast.LENGTH_LONG).show(); return; }
        if (Cartao.noCartao(Lugar.raiz()) != cartao) Cartao.troca(this, p); else Onde.leva(this, EnumSet.allOf(Console.class), cartao, this::denovo);   // Sistema já está lá: faltam só os jogos
    }
    private void criaPastas(File k) {
        Forja.FUNDO.execute(() -> {
            String e = Onde.cria(getApplicationContext(), k);
            Forja.TELA.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                new dev.peanuts.ui.Sheet(this).setTitle(e == null ? "Pastas criadas no cartão" : "Não deu para usar o cartão").setMessage(e == null ? "O cartão tem agora a pasta Forja, com Sistema, Jogos e Saves. Ponha jogos em " + Cartao.caminho(new File(k, "Jogos")) + ", e eles aparecem junto com os do aparelho." : RecebeSaves.primeira(e) + ".").setPositiveButton("OK", null).show();
                denovo();
            });
        });
    }

    /** O nome, o que há e a escolha entre os dois lugares, sem outra tela no caminho */
    private void item(LinearLayout q, String nome, String linha, boolean noCartao, Consumer<Boolean> escolhe) {
        LinearLayout x = new LinearLayout(this);
        x.setOrientation(LinearLayout.VERTICAL);
        x.setPadding(PUi.dp(this, 12), PUi.dp(this, 10), PUi.dp(this, 12), PUi.dp(this, 10));
        x.addView(PUi.text(this, nome, 16, dev.peanuts.app.R.color.pn_text, 600));
        PUi.add(x, PUi.small(this, linha), 2);
        PUi.Segmented s = new PUi.Segmented(this, new String[] {"Aparelho", "Cartão SD"}, noCartao ? 1 : 0, i -> { if ((i == 1) != noCartao) { denovo(); escolhe.accept(i == 1); } });
        for (int i = 0; i < s.getChildCount(); i++) s.getChildAt(i).setContentDescription(nome + ": " + (i == 0 ? "Aparelho" : "Cartão SD") + ((i == 1) == noCartao ? ", escolhido" : ""));
        PUi.add(x, s, 8);
        q.addView(x);
    }

    private void escolhe(List<StorageVolume> l) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        if (!l.isEmpty()) {
            Uri u = l.get(0).createOpenDocumentTreeIntent().getParcelableExtra(DocumentsContract.EXTRA_INITIAL_URI);
            if (u != null) i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, u);
        }
        try { startActivityForResult(i, PASTA); } catch (RuntimeException e) { Toasts.makeText(this, "Este aparelho não tem um seletor de pastas", Toast.LENGTH_LONG).show(); }
    }

    @Override protected void onActivityResult(int q, int r, Intent d) {
        super.onActivityResult(q, r, d);
        if (q != PASTA || r != RESULT_OK || d == null || d.getData() == null) return;
        File f = AjustesPs2.caminho(d.getData());
        if (f == null || !f.isDirectory()) { Toasts.makeText(this, "Escolha uma pasta da memória do aparelho ou do cartão SD", Toast.LENGTH_LONG).show(); return; }
        // uma pasta do cartão com o Forja no aparelho: a pessoa mostrou onde estão os jogos de lá
        File x = Lugar.acha(f);
        if (Lugar.pronto() && !Cartao.noCartao(Lugar.raiz()) && Cartao.noCartao(x) && Lugar.parece(x)) {
            Forja.prefs(this).edit().putString("outra", x.getPath()).apply(); Cartao.olhaOutra(this); Forja.releJogos(null, getApplicationContext()); denovo();
            new dev.peanuts.ui.Sheet(this).setTitle("Achei a pasta do cartão").setMessage("Os jogos de " + Cartao.caminho(x) + " aparecem junto com os do aparelho. Para usar também Sistema e Saves de lá, toque em Cartão SD nessa linha.").setPositiveButton("OK", null).show();
            return;
        }
        Cartao.troca(this, f);
    }
}
