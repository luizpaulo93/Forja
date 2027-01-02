// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import dev.peanuts.app.Qualidade;

/** Os ajustes do Nintendo 64 e o que cada um vira no núcleo do Joey64 (com o vídeo do GLideN64) */
public final class N64 {
    private N64() {}

    public static final Opcoes.Opcao
        PROPORCAO = new Opcoes.Opcao("proporcao", "Imagem", "display", "Proporção da tela", "O formato da imagem. A tela larga de verdade mostra mais do cenário nas laterais. Nem todo jogo desenha certo fora do 4:3", "tv",
            "tv", "Como na TV (4:3)", "16:10", "Esticada em 16:10", "16:9", "Esticada em 16:9", "cheia", "Preencher a tela", "livre", "Do meu jeito", "larga16:9", "Tela larga de verdade, 16:9").reabre(),
        FILTRO = new Opcoes.Opcao("filtro", "Imagem", "picture", "Filtro", "Como a imagem pronta vai para a tela", "1", "1", "Suave", "0", "Nítido", "4", "TV antiga"),
        LINHAS = new Opcoes.Opcao("linhas", "Imagem", "picture", "Linhas da TV antiga", "A força das linhas escuras no filtro TV antiga", "35", "15", "Leves", "35", "Médias", "60", "Fortes"),
        LADOS = new Opcoes.Opcao("lados", "Imagem", "picture", "Laterais", "O que aparece nas sobras da tela", "0", "0", "Pretas", "1", "O jogo desfocado"),
        CORTE = new Opcoes.Opcao("corte", "Imagem", "display", "Cortar bordas", "Muitos jogos têm uma moldura preta que a TV escondia", "0", "0", "Nada", "2", "Pouco", "4", "Médio", "6", "Muito"),
        BRILHO = new Opcoes.Opcao("brilho", "Imagem", "picture", "Brilho", "", "100", "80", "Mais escuro", "90", "Um pouco mais escuro", "100", "Normal", "110", "Um pouco mais claro", "125", "Mais claro"),
        COR = new Opcoes.Opcao("cor", "Imagem", "picture", "Cor", "", "100", "0", "Preto e branco", "80", "Mais apagada", "100", "Normal", "115", "Viva", "135", "Muito viva"),
        RESOLUCAO = new Opcoes.Opcao("resolucao", "Qualidade", "gauge", "Resolução", "O tamanho em que o jogo é desenhado. Mais alta, mais nítido e mais pesado", "1440",
            "240", "Original (240 linhas)", "480", "2 vezes (480)", "720", "3 vezes (720)", "960", "4 vezes (960)", "1080", "4,5 vezes (1080)", "1440", "6 vezes (1440)", "1920", "8 vezes (1920)", "2880", "12 vezes (2880)").reabre().nivel(),
        SERRILHADO = new Opcoes.Opcao("serrilhado", "Qualidade", "gauge", "Bordas lisas (MSAA)", "Tira o serrilhado dos contornos", "0", "0", "Desligado", "2", "2x", "4", "4x", "8", "8x").reabre().nivel(),
        FXAA = new Opcoes.Opcao("fxaa", "Qualidade", "gauge", "Bordas lisas, modo leve (FXAA)", "Mais leve que o MSAA, e deixa a imagem um pouco mais macia", "0", "0", "Não", "1", "Sim").reabre().nivel(),
        TEXTURA = new Opcoes.Opcao("textura", "Qualidade", "picture", "Melhorar as texturas", "Redesenha as texturas do jogo em tamanho maior, com contornos lisos", "None",
            "None", "Não", "As Is", "Só nitidez", "2xBRZ", "2 vezes", "4xBRZ", "4 vezes", "6xBRZ", "6 vezes").reabre().nivel(),
        PACOTE = new Opcoes.Opcao("pacote", "Qualidade", "picture", "Usar o pacote de texturas", "O pacote que está na pasta Texturas do jogo, em .hts, .htc ou imagens soltas", "1", "0", "Não", "1", "Sim").reabre(),
        TRESPONTOS = new Opcoes.Opcao("trespontos", "Qualidade", "picture", "Texturas como no console", "Usa o filtro de três pontos do Nintendo 64, em vez do suave de hoje", "0", "0", "Não", "1", "Sim").reabre(),
        LUZ = new Opcoes.Opcao("luz", "Qualidade", "picture", "Luz ponto a ponto", "Calcula a luz em cada ponto da imagem. Fica mais bonito que no console, e em alguns jogos fica diferente", "0", "0", "Não", "1", "Sim").reabre(),
        CPU = new Opcoes.Opcao("cpu", "Desempenho", "cpu", "Processador do console", "Mais rápido, tira as lentidões que o jogo tinha no console. Alguns jogos travam com ele", "0", "0", "Como no console", "1", "2 vezes", "1/2", "4 vezes").reabre(),
        EXPANSAO = new Opcoes.Opcao("expansao", "Desempenho", "memory", "Memória Expansion Pak", "Os 4 MB a mais que alguns jogos usam para a imagem em alta ou para funcionar", "1", "0", "Não", "1", "Sim").reabre(),
        VELOCIDADE = new Opcoes.Opcao("velocidade", "Desempenho", "gauge", "Avanço rápido", "A velocidade ao acelerar pelo menu ou pelo botão", "3", "2", "2 vezes", "3", "3 vezes", "4", "4 vezes", "0", "O máximo que der"),
        VOLUME = new Opcoes.Opcao("volume", "Som", "audio", "Volume", "", "100", "0", "Sem som", "25", "25%", "50", "50%", "75", "75%", "100", "100%", "140", "140%"),
        TOQUE = new Opcoes.Opcao("toque", "Controle", "touch_controls", "Botões na tela", "", "auto", "auto", "Somem com um controle ligado", "sim", "Sempre", "nao", "Nunca"),
        TAMANHO = new Opcoes.Opcao("tamanho", "Controle", "touch_controls", "Tamanho dos botões", "", "100", "80", "Pequenos", "100", "Médios", "120", "Grandes", "140", "Muito grandes"),
        FORCA = new Opcoes.Opcao("forca", "Controle", "touch_controls", "Transparência dos botões", "", "45", "15", "Quase invisíveis", "30", "Leves", "45", "Médios", "70", "Fortes"),
        VIBRA = new Opcoes.Opcao("vibra", "Controle", "touch_controls", "Vibrar ao tocar", "", "1", "0", "Não", "1", "Sim"),
        PAK = new Opcoes.Opcao("pak", "Controle", "controller", "O que vai atrás do controle", "O Controller Pak guarda saves, e o Rumble Pak vibra. No automático, o app usa o que o jogo precisa", "auto",
            "auto", "Automático", "memory", "Controller Pak", "rumble", "Rumble Pak", "none", "Nada"),
        FOLGA = new Opcoes.Opcao("folga", "Controle", "controller", "Folga do analógico", "Aumente se o personagem anda sozinho", "10", "0", "Nenhuma", "5", "5%", "10", "10%", "15", "15%", "20", "20%", "30", "30%"),
        CURSO = new Opcoes.Opcao("curso", "Controle", "controller", "Sensibilidade do analógico", "", "100", "80", "Menor", "90", "Um pouco menor", "100", "Normal", "110", "Um pouco maior", "125", "Maior"),
        RETOMA = new Opcoes.Opcao("retoma", "Geral", "saves", "Abrir de onde parou", "O jogo volta no ponto exato em que você saiu", "1", "0", "Não", "1", "Sim"),
        MEDIDOR = new Opcoes.Opcao("medidor", "Geral", "text", "Mostrar quadros por segundo", "", "0", "0", "Não", "1", "Sim");

    public static final List<Opcoes.Opcao> LISTA = Arrays.asList(PROPORCAO, FILTRO, LINHAS, LADOS, CORTE, BRILHO, COR, RESOLUCAO, SERRILHADO, FXAA, TEXTURA, PACOTE, TRESPONTOS, LUZ, CPU, EXPANSAO, VELOCIDADE,
            VOLUME, TOQUE, TAMANHO, FORCA, VIBRA, PAK, FOLGA, CURSO, RETOMA, MEDIDOR);

    public static final String NUCLEO = "joey64 e64f91e4";

    private static Opcoes o;
    public static synchronized Opcoes opcoes(Context c) { return o == null ? o = new Opcoes(new File(c.getFilesDir(), "mais/n64.json")) : o; }

    public static final String[] NOTAS = {
            "O app mede o jogo e escolhe a resolução. Recomendado",
            "2 vezes a resolução do console. Gasta menos bateria",
            "3 vezes a resolução do console",
            "6 vezes a resolução do console, com bordas lisas",
            "8 vezes a resolução do console, com bordas muito lisas. Só para aparelho com folga",
            "Cada ajuste do seu jeito, em Ajustes"};

    /** De quanto em quanto a resolução anda no Automático */
    public static final String[] DEGRAUS = {"480", "720", "960", "1080", "1440", "1920"};

    public static final Mais MAIS = new PorNivel(LISTA, NOTAS, "Joey64 0.2.19, feito sobre o Mupen64Plus-Next, com o vídeo do GLideN64. Licença GPL-3.0") {
        @Override public Opcoes opcoes(Context c) { return N64.opcoes(c); }
        @Override String doNivel(Context c, String jogo, int n, Opcoes.Opcao q) {
            if (q == RESOLUCAO) return n == Qualidade.ECONOMIA ? "480" : n == Qualidade.FLUIDO ? "720" : n == Qualidade.BONITO ? "1440" : n == Qualidade.MAXIMO ? "1920" : opcoes(c).le(jogo, "medido", partida(c));
            if (q == SERRILHADO) return n == Qualidade.BONITO ? "2" : n == Qualidade.MAXIMO ? "4" : "0";
            return q.padrao;
        }
    };

    /** Onde o Automático começa: o que a placa deste aparelho costuma aguentar */
    private static String partida(Context c) { int p = Qualidade.partida(c); return dev.peanuts.app.Aparelho.forca(c) <= 0 ? "480" : dev.peanuts.app.Aparelho.fraco(c) || p <= 1 ? "720" : p == 2 ? "1080" : "1440"; }

    public static String valor(Context c, String jogo, Opcoes.Opcao q) { return MAIS.valor(c, jogo, q); }

    /** Pares nome, valor para o núcleo. pak: o que o Automático escolheu para este jogo */
    public static List<String> nucleo(Context c, String jogo, String pak, boolean temPacote) {
        List<String> l = new ArrayList<>();
        boolean larga = valor(c, jogo, PROPORCAO).startsWith("larga");
        String r = valor(c, jogo, RESOLUCAO);
        par(l, "rdp-plugin", "gliden64");
        par(l, "rsp-plugin", "hle");
        par(l, "cpucore", "dynamic_recompiler");
        par(l, "ThreadedRenderer", "False");
        par(l, "aspect", larga ? "16:9 adjusted" : "4:3");
        par(l, "43screensize", quatroTercos(r));
        par(l, "169screensize", largo(r));
        par(l, "MultiSampling", valor(c, jogo, SERRILHADO));
        par(l, "FXAA", valor(c, jogo, FXAA));
        par(l, "txEnhancementMode", valor(c, jogo, TEXTURA));
        par(l, "txHiresEnable", temPacote && valor(c, jogo, PACOTE).equals("1") ? "True" : "False");
        par(l, "txHiresFullAlphaChannel", "True");
        par(l, "BilinearMode", valor(c, jogo, TRESPONTOS).equals("1") ? "3point" : "standard");
        par(l, "EnableHWLighting", valor(c, jogo, LUZ).equals("1") ? "True" : "False");
        par(l, "EnableFBEmulation", "True");
        par(l, "EnableCopyColorToRDRAM", "Async");
        par(l, "FrameDuping", "True");
        String v = valor(c, jogo, CPU);
        par(l, "CountPerOp", v.equals("0") ? "0" : "1");
        par(l, "CountPerOpDenomPot", v.equals("1/2") ? "1" : "0");
        par(l, "ForceDisableExtraMem", valor(c, jogo, EXPANSAO).equals("1") ? "False" : "True");
        par(l, "alt-map", "True");
        par(l, "astick-deadzone", "0");              // a folga é da própria tela do jogo, que conhece cada controle
        par(l, "astick-sensitivity", "100");
        String p = valor(c, jogo, PAK);
        for (int i = 1; i <= 4; i++) par(l, "pak" + i, p.equals("auto") ? pak : p);
        return l;
    }
    private static void par(List<String> l, String k, String v) { l.add("mupen64plus-" + k); l.add(v); }
    private static String quatroTercos(String r) { switch (r) { case "240": return "320x240"; case "480": return "640x480"; case "720": return "960x720"; case "960": return "1280x960"; case "1080": return "1440x1080"; case "1920": return "2560x1920"; case "2880": return "3840x2880"; default: return "1920x1440"; } }
    private static String largo(String r) { switch (r) { case "240": return "640x360"; case "480": return "960x540"; case "720": return "1280x720"; case "960": case "1080": return "1920x1080"; case "1920": case "2880": return "3840x2160"; default: return "2560x1440"; } }
}
