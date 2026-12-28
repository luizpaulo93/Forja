// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import dev.peanuts.app.Qualidade;

/** Os ajustes do Super Nintendo e o que cada um vira no núcleo (bsnes, ou bsnes-hd com a tela larga de verdade) */
public final class Snes {
    private Snes() {}

    public static final Opcoes.Opcao
        PROPORCAO = new Opcoes.Opcao("proporcao", "Imagem", "display", "Proporção da tela", "O formato da imagem. A tela larga de verdade mostra mais do cenário nas laterais, e alguns jogos têm falhas nas bordas com ela", "tv",
            "tv", "Como na TV (4:3)", "8:7", "Pixels quadrados (8:7)", "16:10", "Esticada em 16:10", "16:9", "Esticada em 16:9", "cheia", "Preencher a tela", "livre", "Do meu jeito",
            "larga16:10", "Tela larga de verdade, 16:10", "larga16:9", "Tela larga de verdade, 16:9", "larga21:9", "Tela larga de verdade, 21:9").reabre(),
        INTEIRA = new Opcoes.Opcao("inteira", "Imagem", "display", "Tamanho exato", "Aumenta a imagem só em múltiplos exatos. Fica menor e com todos os pixels iguais", "0", "0", "Não", "1", "Sim"),
        FILTRO = new Opcoes.Opcao("filtro", "Imagem", "picture", "Filtro", "Como os pixels aparecem na tela", "0",
            "0", "Nítido", "1", "Suave", "2", "Pixels puros", "3", "Desenho liso", "4", "TV antiga"),
        LINHAS = new Opcoes.Opcao("linhas", "Imagem", "picture", "Linhas da TV antiga", "A força das linhas escuras no filtro TV antiga", "35", "15", "Leves", "35", "Médias", "60", "Fortes"),
        LADOS = new Opcoes.Opcao("lados", "Imagem", "picture", "Laterais", "O que aparece nas sobras da tela", "0", "0", "Pretas", "1", "O jogo desfocado"),
        CORTE = new Opcoes.Opcao("corte", "Imagem", "display", "Cortar bordas", "Tira as bordas da imagem, que em alguns jogos são pretas ou têm sujeira", "0", "0", "Nada", "2", "Pouco", "4", "Médio", "6", "Muito"),
        BRILHO = new Opcoes.Opcao("brilho", "Imagem", "picture", "Brilho", "", "100", "80", "Mais escuro", "90", "Um pouco mais escuro", "100", "Normal", "110", "Um pouco mais claro", "125", "Mais claro"),
        COR = new Opcoes.Opcao("cor", "Imagem", "picture", "Cor", "", "100", "0", "Preto e branco", "80", "Mais apagada", "100", "Normal", "115", "Viva", "135", "Muito viva"),
        MODO7 = new Opcoes.Opcao("modo7", "Qualidade", "gauge", "Cenário 3D em alta", "Redesenha em alta resolução o chão que gira e inclina, como as pistas de corrida e os mapas vistos de cima. O resto do jogo não muda", "4",
            "1", "Original", "2", "2 vezes", "3", "3 vezes", "4", "4 vezes", "5", "5 vezes", "6", "6 vezes", "8", "8 vezes").nivel(),
        PERSPECTIVA = new Opcoes.Opcao("perspectiva", "Qualidade", "gauge", "Corrigir a perspectiva", "Deixa o chão inclinado sem degraus", "1", "0", "Não", "1", "Sim").nivel(),
        SUPER = new Opcoes.Opcao("super", "Qualidade", "gauge", "Suavizar o cenário 3D", "Calcula em alta e reduz: some o serrilhado, com o tamanho original dos pixels", "0", "0", "Não", "1", "Sim").nivel(),
        SPRITES = new Opcoes.Opcao("sprites", "Qualidade", "gauge", "Sem personagens piscando", "O console só desenha certo número de personagens por linha, e os outros piscam. Isto tira o limite. Poucos jogos contavam com ele", "0", "0", "Não", "1", "Sim"),
        PRECISO = new Opcoes.Opcao("preciso", "Qualidade", "gauge", "Vídeo mais fiel", "Desenha ponto a ponto, como o console. Só um punhado de jogos precisa, e o cenário 3D em alta não funciona com ele", "0", "0", "Não", "1", "Sim").reabre(),
        CPU = new Opcoes.Opcao("cpu", "Desempenho", "cpu", "Processador do console", "Mais rápido, tira as lentidões que o jogo tinha no console. Se algo ficar estranho, volte para 100%", "100",
            "100", "100%, como no console", "125", "125%", "150", "150%", "200", "200%", "300", "300%"),
        FX = new Opcoes.Opcao("fx", "Desempenho", "cpu", "Chip Super FX", "Mais quadros nos jogos em 3D do console, que usam este chip no cartucho", "100", "100", "100%, como no console", "200", "200%", "400", "400%", "800", "800%"),
        RAPIDO = new Opcoes.Opcao("rapido", "Desempenho", "gauge", "Resposta mais rápida", "Adianta o jogo um ou dois quadros para o botão responder antes. Gasta mais processador", "0", "0", "Desligada", "1", "1 quadro", "2", "2 quadros"),
        VELOCIDADE = new Opcoes.Opcao("velocidade", "Desempenho", "gauge", "Avanço rápido", "A velocidade ao acelerar pelo menu ou pelo botão", "3", "2", "2 vezes", "3", "3 vezes", "4", "4 vezes", "0", "O máximo que der"),
        VOLUME = new Opcoes.Opcao("volume", "Som", "audio", "Volume", "", "100", "0", "Sem som", "25", "25%", "50", "50%", "75", "75%", "100", "100%", "140", "140%"),
        LIMPO = new Opcoes.Opcao("limpo", "Som", "audio", "Som mais limpo", "Usa um cálculo melhor que o do console nos instrumentos", "0", "0", "Não", "1", "Sim"),
        TOQUE = new Opcoes.Opcao("toque", "Controle", "touch_controls", "Botões na tela", "", "auto", "auto", "Somem com um controle ligado", "sim", "Sempre", "nao", "Nunca"),
        TAMANHO = new Opcoes.Opcao("tamanho", "Controle", "touch_controls", "Tamanho dos botões", "", "100", "80", "Pequenos", "100", "Médios", "120", "Grandes", "140", "Muito grandes"),
        FORCA = new Opcoes.Opcao("forca", "Controle", "touch_controls", "Transparência dos botões", "", "45", "15", "Quase invisíveis", "30", "Leves", "45", "Médios", "70", "Fortes"),
        VIBRA = new Opcoes.Opcao("vibra", "Controle", "touch_controls", "Vibrar ao tocar", "", "1", "0", "Não", "1", "Sim"),
        TROCA = new Opcoes.Opcao("troca", "Controle", "controller", "Botões do controle", "Pelo lugar, o botão de baixo é sempre o B do Super Nintendo", "lugar", "lugar", "Pelo lugar", "letra", "Pela letra"),
        PORTA2 = new Opcoes.Opcao("porta2", "Controle", "controller", "Segunda entrada", "", "1", "1", "Controle", "257", "Adaptador para até 5 jogadores", "2", "Mouse, pelo toque na tela").reabre(),
        RETOMA = new Opcoes.Opcao("retoma", "Geral", "saves", "Abrir de onde parou", "O jogo volta no ponto exato em que você saiu", "1", "0", "Não", "1", "Sim"),
        MEDIDOR = new Opcoes.Opcao("medidor", "Geral", "text", "Mostrar quadros por segundo", "", "0", "0", "Não", "1", "Sim");

    public static final List<Opcoes.Opcao> LISTA = Arrays.asList(PROPORCAO, INTEIRA, FILTRO, LINHAS, LADOS, CORTE, BRILHO, COR, MODO7, PERSPECTIVA, SUPER, SPRITES, PRECISO, CPU, FX, RAPIDO, VELOCIDADE,
            VOLUME, LIMPO, TOQUE, TAMANHO, FORCA, VIBRA, TROCA, PORTA2, RETOMA, MEDIDOR);

    private static Opcoes o;
    public static synchronized Opcoes opcoes(Context c) { return o == null ? o = new Opcoes(new File(c.getFilesDir(), "mais/snes.json")) : o; }

    public static final Mais MAIS = new Mais() {
        @Override public List<Opcoes.Opcao> lista() { return LISTA; }
        @Override public Opcoes opcoes(Context c) { return Snes.opcoes(c); }
        @Override public String[] notas() { return NOTAS; }
        @Override public int nivel(Context c, String jogo) { return Snes.nivel(c, jogo); }
        @Override public void nivel(Context c, String jogo, int n) { Snes.nivel(c, jogo, n); }
        @Override public String valor(Context c, String jogo, Opcoes.Opcao q) { return Snes.valor(c, jogo, q); }
        @Override public void muda(Context c, String jogo, Opcoes.Opcao q, String v) { Snes.muda(c, jogo, q, v); }
        @Override public String nucleo() { return "bsnes, e bsnes-hd na tela larga de verdade. Licença GPL-3.0"; }
    };

    // ---- Qualidade ----

    public static final String[] NOTAS = {
            "O app mede e escolhe a resolução do cenário 3D. Recomendado",
            "Tudo na resolução do console. Gasta menos bateria",
            "Cenário 3D em 2 vezes",
            "Cenário 3D em 4 vezes",
            "Cenário 3D em 8 vezes. Só para aparelho com folga",
            "Cada ajuste do seu jeito, em Ajustes"};

    public static int nivel(Context c, String jogo) {
        Opcoes p = opcoes(c);
        if (jogo != null && p.proprio(jogo, "nivel") == null) for (Opcoes.Opcao q : LISTA) if (q.nivel && p.proprio(jogo, q.chave) != null) return Qualidade.AVANCADO;
        try { int n = Integer.parseInt(p.le(jogo, "nivel", "0")); return n < 0 || n > Qualidade.AVANCADO ? 0 : n; } catch (NumberFormatException e) { return 0; }
    }

    public static void nivel(Context c, String jogo, int n) {
        Opcoes p = opcoes(c);
        p.escreve(jogo, "nivel", String.valueOf(n));
        if (n == Qualidade.AUTOMATICO) { p.escreve(jogo, "medido", null); p.escreve(jogo, "teto", null); }
    }

    /** O valor de um ajuste, com o nível de Qualidade por cima dos que ele escolhe */
    public static String valor(Context c, String jogo, Opcoes.Opcao q) {
        Opcoes p = opcoes(c);
        int n = q.nivel ? nivel(c, jogo) : Qualidade.AVANCADO;
        if (n == Qualidade.AVANCADO) return p.le(jogo, q);
        if (q != MODO7) return q.padrao;
        switch (n) {
            case Qualidade.ECONOMIA: return "1";
            case Qualidade.FLUIDO: return "2";
            case Qualidade.BONITO: return "4";
            case Qualidade.MAXIMO: return "8";
            default: return p.le(jogo, "medido", "5");   // 1280 x 1120: já preenche a altura do Tab S9 deitado sem ampliar muito
        }
    }

    /** Mudou à mão: os que o nível escolhia ficam como estavam, e daí em diante cada um é da pessoa */
    public static void muda(Context c, String jogo, Opcoes.Opcao q, String v) {
        Opcoes p = opcoes(c);
        if (q.nivel && nivel(c, jogo) != Qualidade.AVANCADO) {
            for (Opcoes.Opcao x : LISTA) if (x.nivel) p.escreve(jogo, x.chave, valor(c, jogo, x));
            p.escreve(jogo, "nivel", String.valueOf(Qualidade.AVANCADO));
        }
        p.escreve(jogo, q.chave, v);
    }

    public static boolean larga(String proporcao) { return proporcao.startsWith("larga"); }

    /** Pares nome, valor para o núcleo */
    public static List<String> nucleo(Context c, String jogo) {
        List<String> l = new ArrayList<>();
        String prop = valor(c, jogo, PROPORCAO);
        boolean larga = larga(prop);
        par(l, "bsnes_mode7_scale", valor(c, jogo, MODO7) + "x");
        par(l, "bsnes_mode7_perspective", lig(c, jogo, PERSPECTIVA));
        par(l, "bsnes_mode7_supersample", lig(c, jogo, SUPER));
        par(l, "bsnes_ppu_fast", lig(c, jogo, PRECISO).equals("ON") && !larga ? "OFF" : "ON");
        par(l, "bsnes_ppu_no_sprite_limit", lig(c, jogo, SPRITES));
        par(l, "bsnes_cpu_overclock", valor(c, jogo, CPU));
        par(l, "bsnes_cpu_sfx_overclock", valor(c, jogo, FX));
        par(l, "bsnes_run_ahead_frames", valor(c, jogo, RAPIDO).equals("0") ? "OFF" : valor(c, jogo, RAPIDO));
        par(l, "bsnes_dsp_cubic", lig(c, jogo, LIMPO));
        par(l, "bsnes_hotfixes", "ON");
        par(l, "bsnes_entropy", "Low");
        par(l, "bsnes_aspect_ratio", "Auto");
        par(l, "bsnes_video_aspectcorrection", "ON");
        par(l, "bsnes_mode7_wsMode", larga ? "all" : "none");
        par(l, "bsnes_mode7_widescreen", larga ? prop.substring(5) : "none");
        return l;
    }
    private static void par(List<String> l, String k, String v) { l.add(k); l.add(v); }
    private static String lig(Context c, String jogo, Opcoes.Opcao q) { return valor(c, jogo, q).equals("1") ? "ON" : "OFF"; }

    /** Largura dividida por altura para a tela: 0 a do console, -1 a tela inteira */
    public static float proporcao(Context c, String jogo) {
        switch (valor(c, jogo, PROPORCAO)) {
            case "8:7": return 8f / 7;
            case "16:10": return 1.6f;
            case "16:9": return 16f / 9;
            case "cheia": return -1;
            case "livre": try { return Math.max(0.8f, Math.min(2.6f, Integer.parseInt(opcoes(c).le(jogo, "livre", "133")) / 100f)); } catch (NumberFormatException e) { return 0; }
            default: return 0;
        }
    }
}
