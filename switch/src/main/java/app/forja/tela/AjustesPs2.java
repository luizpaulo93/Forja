// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import app.forja.core.Sistema;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Toasts;

/** The PS2's settings for every game, in Peanuts' look; each opens the core's own page, where all of its options are */
public final class AjustesPs2 extends Activity {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); monta(); }
    @Override protected void onResume() { super.onResume(); monta(); }

    private void monta() {
        LinearLayout c = Tela.pagina(this, "Ajustes do PS2", "Valem para todos os jogos sem ajuste próprio");
        LinearLayout s = Tela.cartao(c, "Biblioteca");
        Sistema.Bios b = Forja.bios(this);
        Tela.linha(s, "memory", "BIOS", b != null ? b.texto() : "Falta colocar", v -> startActivity(new Intent(this, PaginaSistema.class)));
        List<File> p = JogosPs2.pastas(this);
        for (int i = 0; i < p.size(); i++) {
            File f = p.get(i); boolean fixa = i == 0;
            Tela.linha(s, "folder_games", fixa ? "Pasta de jogos" : "Mais uma pasta de jogos", f.getPath(), v -> { if (fixa) Forja.abrePasta(this, f); else tira(f); });
        }
        Tela.linha(s, "add", "Adicionar pasta de jogos", "Outra pasta da memória ou do cartão SD", v -> {
            try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), 1); } catch (RuntimeException e) { Toasts.makeText(this, "Este aparelho não tem um seletor de pastas", Toast.LENGTH_LONG).show(); }
        });
        Tela.linha(s, "picture", "Baixar capas", "Busca a capa pelo código do disco, no GitHub", null).toggle(this, JogosPs2.baixaCapas(this), (x, on) -> Forja.prefs(this).edit().putBoolean("ps2_capas", on).apply());

        LinearLayout i = Tela.cartao(c, "Imagem e desempenho");
        Tela.linha(i, "gauge", "Qualidade", dev.peanuts.app.Qualidade.NOMES[QualidadePs2.padrao(this)] + ". Para os jogos em que você não escolheu outra", v -> QualidadePs2.menuPadrao(this, this::monta));
        rota(i, "gpu", "Imagem", "Resolução, renderizador, proporção, filtros e correções", "Graphics");
        rota(i, "gauge", "Desempenho", "Velocidade, limite de quadros e geração de quadros", "Performance");
        Tela.driver(this, i, app.forja.core.Pastas.Console.PS2, null, null);
        rota(i, "text", "Informações na tela", "Quadros por segundo e uso do aparelho", "OnScreen");
        rota(i, "picture", "Texturas", "Pacotes de textura instalados", "texturas");
        LinearLayout k = Tela.cartao(c, "Som e controles");
        rota(k, "audio", "Som", "Volume, sincronia e atraso", "Audio");
        rota(k, "controller", "Controles", "Botões, toque na tela, vibração, analógicos e jogadores", "Controls");
        rota(k, "touch_controls", "Botões na tela", "A aparência deles. A posição muda no menu dentro do jogo", "Skins");
        rota(k, "shortcut", "Atalhos", "Salvar, carregar e acelerar por botão", "Hotkeys");
        LinearLayout m = Tela.cartao(c, "Saves e extras");
        Tela.linha(m, "history", "Saves", "Passar para outro aparelho, sincronizar e voltar a um save antigo", v -> startActivity(new Intent(this, PaginaSaves.class)));
        Tela.linha(m, "clock", "Continuar de onde parou", "Guarda o ponto exato ao sair, ao trocar de app e a cada 10 minutos, e volta nele. O save do jogo continua valendo", null)
                .toggle(this, Partida.retomar(this), (x, on) -> Partida.retomar(this, on));
        rota(m, "memory", "Cartões de memória", "Criar, importar e escolher. Cada jogo já tem o seu", "cartoes");
        rota(m, "saves", "Estados salvos", "De todos os jogos", "saves");
        rota(m, "star", "RetroAchievements", "Conquistas, com a sua conta de lá", "conquistas");
        rota(m, "globe", "Rede", "Adaptador de rede e jogo em rede local do PS2", "Network");
        LinearLayout g = Tela.cartao(c, "Geral");
        rota(g, "settings", "Aplicativo do PS2", "Tema das telas do núcleo, sons e menus", "General");
        rota(g, "language", "Idioma do núcleo", "Segue o do aparelho", "idioma");
        rota(g, "cpu", "Avançado", "Processadores do PS2 e ajustes finos", "Advanced");
        rota(g, "info", "Sobre o núcleo", "ARMSX2 3.0.3, com as licenças", "sobre");
    }

    private void rota(LinearLayout c, String icone, String t, String v, String rota) { Tela.linha(c, icone, t, v, x -> Partida.pagina(this, null, rota)); }

    private void tira(File f) {
        PUi.confirmDanger(this, "Tirar esta pasta da lista?", f.getPath() + "\n\nNenhum arquivo é apagado.", "Tirar", () -> {
            List<File> l = new ArrayList<>(JogosPs2.pastas(this));
            l.remove(0);
            l.remove(f);
            JogosPs2.pastas(this, l);
            JogosPs2.varre(this);
            monta();
        });
    }

    @Override protected void onActivityResult(int q, int r, Intent d) {
        super.onActivityResult(q, r, d);
        if (r != RESULT_OK || d == null || d.getData() == null) return;
        File f = caminho(d.getData());
        if (f == null || !f.isDirectory()) { Toasts.makeText(this, "Escolha uma pasta da memória do aparelho ou do cartão SD", Toast.LENGTH_LONG).show(); return; }
        List<File> l = new ArrayList<>(JogosPs2.pastas(this));
        if (l.contains(f)) return;
        l.remove(0);
        l.add(f);
        JogosPs2.pastas(this, l);
        JogosPs2.varre(this);
        monta();
    }

    /** "primary:ROMs/PS2" or "1A2B-3C4D:PS2" to its path */
    static File caminho(Uri u) {
        if (!"com.android.externalstorage.documents".equals(u.getAuthority())) return null;
        String id = DocumentsContract.getTreeDocumentId(u);
        int i = id.indexOf(':');
        if (i < 0) return null;
        String v = id.substring(0, i), p = id.substring(i + 1);
        return new File(v.equals("primary") ? android.os.Environment.getExternalStorageDirectory() : new File("/storage/" + v), p);
    }
}
