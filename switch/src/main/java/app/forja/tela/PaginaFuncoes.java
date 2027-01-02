// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.os.Bundle;
import android.widget.LinearLayout;

import app.forja.core.Funcao;
import app.forja.funcao.Abertos;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;

/** Adicionar funções: a pasta, o que está ligado e por que um ZIP não foi usado */
public final class PaginaFuncoes extends Activity {
    private final Runnable ouvinte = this::monta;

    @Override protected void onCreate(Bundle b) { super.onCreate(b); monta(); }
    @Override protected void onStart() { super.onStart(); Forja.ouve(ouvinte); }
    @Override protected void onResume() { super.onResume(); Funcoes.olha(this); }
    @Override protected void onStop() { Forja.deixa(ouvinte); super.onStop(); }

    private void monta() {
        if (isFinishing() || isDestroyed()) return;
        LinearLayout c = Tela.paginaQuieta(this, "Adicionar funções", null), t = PUi.card(this);
        Funcao f = Funcoes.ligada();
        PUi.add(t, PUi.body(this, "O ZIP do emulador, posto em Forja/Adicionar funções com qualquer nome, liga o emulador de reserva do Switch. Ele abre os jogos que ainda não têm receita para montar."), 0);
        if (f == null) PUi.add(t, PUi.small(this, Funcoes.temPagina(this) ? "1. Toque em Baixar o emulador. 2. Na página, toque no ZIP do emulador e em Baixar. 3. Volte ao Forja: ele acha o arquivo em Downloads, confere e põe na pasta certa."
                : "1. Baixe o ZIP do emulador neste aparelho. 2. Volte ao Forja: ele acha o arquivo em Downloads, confere e põe na pasta certa."), 10);
        if (Funcoes.temPagina(this)) PUi.add(t, PUi.button(this, f == null ? "Baixar o emulador" : "Ver se há um mais novo", f == null ? PUi.Kind.PRIMARY : PUi.Kind.TONAL, v -> Funcoes.pagina(this)), 14);
        PUi.add(t, PUi.button(this, "Abrir a pasta", PUi.Kind.QUIET, v -> Forja.abrePasta(this, Funcoes.pasta())), 8);
        PUi.add(c, t, 12);
        LinearLayout l = Tela.cartao(c, "Emulador de reserva");
        if (f != null) {
            Tela.linha(l, "controller", f.nome + " " + f.versao, "Ligado. Abra a página de um jogo de Switch sem receita e toque em Jogar", null);
            Tela.linha(l, "list", "Licença e código-fonte", "De quem é, e onde está o código", v -> new Sheet(this).setTitle(f.nome).setMessage(f.licenca()).setPositiveButton("Fechar", null).show());
            Tela.linha(l, "trash", "Desligar e tirar do app", "Os saves dele ficam guardados", v -> new Sheet(this).setTitle("Tirar o " + f.nome + "?").setMessage("Os jogos sem receita voltam a não abrir. Os saves feitos nele ficam guardados, e o ZIP continua na pasta.")
                    .setPositiveButton("Tirar", (d, w) -> Funcoes.tira(this)).setNegativeButton("Cancelar", null).show());
        } else Tela.linha(l, "controller", "Nenhum", "Montar o jogo continua sendo o jeito principal, e o mais rápido", null);
        String r = Funcoes.recusa();
        if (r != null) Tela.linha(l, "warning", "O ZIP da pasta não foi usado", r, null);
        else if (f == null && Funcoes.temZip()) Tela.linha(l, "folder", "Usar o ZIP da pasta", "Há um ZIP em Adicionar funções", v -> Funcoes.denovo(this));
        java.util.List<Abertos.Copia> copias = Abertos.todas(this);
        if (!copias.isEmpty()) {
            LinearLayout j = Tela.cartao(c, "Cópias abertas de .nsz e .xcz");
            for (Abertos.Copia x : copias) Tela.linha(j, "trash", x.arquivo.getName(), Forja.tamanho(x.arquivo.length()) + ". Toque para apagar", v -> new Sheet(this).setTitle("Apagar esta cópia?").setMessage("O seu arquivo e os saves ficam como estão. Se abrir o jogo de novo no emulador, o Forja faz outra.")
                    .setPositiveButton("Apagar", (d, w) -> { Abertos.apaga(x.pasta); monta(); }).setNegativeButton("Cancelar", null).show());
        }
        PUi.add(c, PUi.small(this, "O Forja só usa um ZIP com a assinatura dele, e confere isso antes de abrir. Chaves, firmware e jogos são os seus, das pastas de sempre."), 16);
    }
}
