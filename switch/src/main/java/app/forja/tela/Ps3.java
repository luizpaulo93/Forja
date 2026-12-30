// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;

import dev.peanuts.app.Qualidade;
import dev.peanuts.ui.PUi;

/** O PS3: os ajustes do motor do Forja, a demonstração que vem com ele e o que se lê de um programa de PS3 */
public final class Ps3 {
    private Ps3() {}

    static final String EXPERIMENTAL = "PS3 é experimental", DEMONSTRACAO = "DEMO-FORJA",
            AVISO = "O motor de PS3 é nosso e está no começo. Ele abre programas livres (homebrew) em ELF ou SELF. Jogos comerciais ainda não abrem.";
    static android.view.View aviso(Context c) {
        android.widget.LinearLayout l = PUi.card(c);
        PUi.add(l, PUi.heading(c, EXPERIMENTAL), 0);
        PUi.add(l, PUi.small(c, AVISO), 4);
        return l;
    }

    public static final Opcoes.Opcao
        RESOLUCAO = new Opcoes.Opcao("resolucao", "Qualidade", "gauge", "Resolução", "O tamanho de imagem que o programa vai usar. Cada programa escolhe entre os que aceita. Maior fica mais nítido e mais pesado", "720",
            "480", "480p", "720", "720p", "1080", "1080p").nivel().reabre(),
        PROPORCAO = new Opcoes.Opcao("proporcao", "Imagem", "display", "Proporção da tela", "", "tv", "tv", "Como na TV (16:9)", "cheia", "Preencher a tela"),
        VOLUME = new Opcoes.Opcao("volume", "Som", "audio", "Volume", "", "100", "0", "Sem som", "25", "25%", "50", "50%", "75", "75%", "100", "100%", "140", "140%"),
        TOQUE = new Opcoes.Opcao("toque", "Controle", "touch_controls", "Botões na tela", "", "auto", "auto", "Somem com um controle ligado", "sim", "Sempre", "nao", "Nunca"),
        TAMANHO = new Opcoes.Opcao("tamanho", "Controle", "touch_controls", "Tamanho dos botões", "", "100", "80", "Pequenos", "100", "Médios", "120", "Grandes", "140", "Muito grandes"),
        FORCA = new Opcoes.Opcao("forca", "Controle", "touch_controls", "Transparência dos botões", "", "45", "15", "Quase invisíveis", "30", "Leves", "45", "Médios", "70", "Fortes"),
        VIBRA = new Opcoes.Opcao("vibra", "Controle", "touch_controls", "Vibrar ao tocar", "", "1", "0", "Não", "1", "Sim"),
        MEDIDOR = new Opcoes.Opcao("medidor", "Geral", "text", "Mostrar quadros por segundo", "", "0", "0", "Não", "1", "Sim");

    public static final List<Opcoes.Opcao> LISTA = Arrays.asList(RESOLUCAO, PROPORCAO, VOLUME, TOQUE, TAMANHO, FORCA, VIBRA, MEDIDOR);

    private static Opcoes o;
    public static synchronized Opcoes opcoes(Context c) { return o == null ? o = new Opcoes(new File(c.getFilesDir(), "mais/ps3.json")) : o; }

    private static final String[] NOTAS = {
            "O app mede e escolhe a resolução. Recomendado",
            "480p. Gasta menos bateria",
            "480p, para o máximo de quadros",
            "720p, a resolução da maioria dos programas",
            "1080p. Só para programas leves",
            "Cada ajuste do seu jeito, em Ajustes"};

    public static final Mais MAIS = new PorNivel(LISTA, NOTAS, "Motor de PS3 do Forja, escrito para este app. Licença GPL-3.0") {
        @Override public Opcoes opcoes(Context c) { return Ps3.opcoes(c); }
        @Override String doNivel(Context c, String jogo, int n, Opcoes.Opcao q) {
            if (q != RESOLUCAO) return q.padrao;
            switch (n) {
                case Qualidade.ECONOMIA: case Qualidade.FLUIDO: return "480";
                case Qualidade.BONITO: return "720";
                case Qualidade.MAXIMO: return "1080";
                default: return opcoes(c).le(jogo, "medido", "720");
            }
        }
    };

    // ---- Os programas ----

    /** Um programa de PS3 começa com o cabeçalho do ELF em 64 bits do console, ou com o invólucro dele */
    static boolean parece(File f) {
        String n = f.getName().toLowerCase(java.util.Locale.ROOT);
        if (!n.endsWith(".elf") && !n.endsWith(".self") && !n.equals("eboot.bin") || f.length() < 64) return false;
        byte[] b = new byte[20];
        try (InputStream in = Files.newInputStream(f.toPath())) { if (in.read(b) < 20) return false; } catch (IOException e) { return false; }
        return b[0] == 'S' && b[1] == 'C' && b[2] == 'E' && b[3] == 0 || b[0] == 0x7F && b[1] == 'E' && b[2] == 'L' && b[3] == 'F' && b[4] == 2 && b[5] == 2 && b[19] == 21;
    }

    /** O programa que abre numa pasta de jogo: PS3_GAME/USRDIR/EBOOT.BIN, ou USRDIR/EBOOT.BIN. null quando não é uma pasta dessas */
    static File programa(File d) {
        for (String p : new String[] {"PS3_GAME/USRDIR/EBOOT.BIN", "USRDIR/EBOOT.BIN"}) { File f = new File(d, p); if (f.isFile()) return f; }
        return null;
    }

    /** Um texto do PARAM.SFO, vazio quando não há */
    static String sfo(File f, String nome) {
        try {
            if (f.length() < 20 || f.length() > 1 << 20) return "";
            byte[] b = Files.readAllBytes(f.toPath());
            if (b[0] != 0 || b[1] != 'P' || b[2] != 'S' || b[3] != 'F') return "";
            int nomes = le32(b, 8), dados = le32(b, 12), n = Math.min(le32(b, 16), 256);
            for (int i = 0; i < n; i++) {
                int e = 20 + i * 16, k = nomes + (b[e] & 255 | (b[e + 1] & 255) << 8), z = k;
                while (b[z] != 0) z++;
                if (!new String(b, k, z - k, StandardCharsets.UTF_8).equals(nome)) continue;
                return new String(b, dados + le32(b, e + 12), le32(b, e + 4), StandardCharsets.UTF_8).replace("\0", "").replaceAll("\\s+", " ").trim();
            }
        } catch (IOException | RuntimeException e) { Log.i(Forja.TAG, f + ": " + e); }
        return "";
    }
    private static int le32(byte[] b, int i) { return b[i] & 255 | (b[i + 1] & 255) << 8 | (b[i + 2] & 255) << 16 | b[i + 3] << 24; }

    /** A demonstração que vem no app, posta onde o motor a lê. null se não deu */
    static File demonstracao(Context c) {
        File f = new File(c.getFilesDir(), "ps3/Demonstração do Forja.elf");
        try (InputStream in = c.getAssets().open("ps3/demonstracao.elf")) {
            if (f.length() == in.available() && f.length() > 0) return f;
            f.getParentFile().mkdirs();
            Files.copy(in, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
            File i = JogosMais.icone(c, DEMONSTRACAO);
            i.getParentFile().mkdirs();
            try (InputStream k = c.getAssets().open("ps3/demonstracao.png")) { Files.copy(k, i.toPath(), StandardCopyOption.REPLACE_EXISTING); }
            JogosMais.esqueceCapa(app.forja.core.Pastas.Console.PS3, DEMONSTRACAO);
        } catch (IOException e) { Log.w(Forja.TAG, "demonstração do PS3: " + e); return f.isFile() ? f : null; }
        return f;
    }
}
