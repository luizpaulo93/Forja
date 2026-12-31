// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.File;
import java.util.List;

import app.forja.core.Lugar;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Toasts;

/** Onde fica o Forja: memória do aparelho, cartão SD ou a pasta que a pessoa apontar */
public final class PaginaLugar extends Activity {
    private static final int PASTA = 1;

    @Override protected void onCreate(Bundle b) { super.onCreate(b); }
    @Override protected void onStart() { super.onStart(); monta(); }

    private void monta() {
        LinearLayout c = Tela.pagina(this, "Onde fica o Forja", "Jogos, saves, BIOS e dados dos consoles");
        File r = Lugar.raiz(), aqui = Lugar.doAparelho();
        List<StorageVolume> l = Cartao.todos(this);
        LinearLayout u = Tela.cartao(c, "Usando agora");
        Tela.linha(u, Cartao.noCartao(r) ? "storage" : "tablet", Cartao.noCartao(r) ? "Cartão SD" : "Memória do aparelho",
                !Lugar.pronto() ? "Não está ao alcance agora" : Cartao.caminho(r) + ". Livres: " + Forja.tamanho(r.getUsableSpace()), Lugar.pronto() ? v -> Forja.abrePasta(this, r) : null);

        LinearLayout t = Tela.cartao(c, "Trocar para");
        boolean algum = false;
        for (StorageVolume v : l) {
            File d = v.getDirectory(), f = Lugar.acha(d);
            if (Lugar.pronto() && r.toPath().startsWith(d.toPath())) continue;
            algum = true;
            boolean tem = f.isDirectory();
            Tela.linha(t, "storage", "Cartão SD", (tem ? (f.getParentFile().equals(d) && f.getName().equals("Forja") ? "Já tem uma pasta Forja" : "Já tem a pasta " + d.toPath().relativize(f.toPath())) + ". O app passa a usá-la" : "O app cria a pasta Forja nele e leva tudo") + ". Livres: " + Forja.tamanho(d.getUsableSpace()), x -> Cartao.troca(this, d));
        }
        if (!r.equals(aqui)) Tela.linha(t, "tablet", "Memória do aparelho", "Voltar para a pasta Forja do aparelho, com os saves mais recentes. Livres: " + Forja.tamanho(getFilesDir().getUsableSpace()), v -> Cartao.troca(this, aqui));
        Tela.linha(t, "folder", "Escolher a pasta", "Aponte a pasta Forja, se ela estiver em outro lugar do cartão ou do aparelho", v -> escolhe(l));
        if (!algum && !Cartao.noCartao(r)) PUi.add(c, PUi.small(this, "O Android não está mostrando nenhum cartão SD neste aparelho. Se ele tem um, confira se está bem encaixado e formatado pelo próprio aparelho."), 10);

        PUi.add(c, PUi.section(this, "Bom saber"), 24);
        PUi.add(c, PUi.body(this, "O app mostra o que vai mudar e só troca depois do seu toque. A pasta de antes não é apagada. Se um save for diferente nos dois lugares, vale o mais recente, e os dois ficam guardados."), 10);
        PUi.add(c, PUi.body(this, Cartao.FICA), 10);
        PUi.add(c, PUi.body(this, "Com o Forja no cartão, não tire o cartão com um jogo aberto. Sem o cartão, o app espera por ele e não cria nada em outro lugar. Um cartão lento demora mais para abrir os jogos; os do tipo A2 são os melhores para isso."), 10);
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
        Cartao.troca(this, f);
    }
}
