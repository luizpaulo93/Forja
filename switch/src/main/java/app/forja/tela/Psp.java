// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import dev.peanuts.app.Qualidade;

/** Os ajustes do PSP e o que cada um vira no PPSSPP. Quase todos mudam com o jogo aberto */
public final class Psp {
    private Psp() {}

    public static final Opcoes.Opcao
        PROPORCAO = new Opcoes.Opcao("proporcao", "Imagem", "display", "Proporção da tela", "O formato da imagem. O PSP já é largo, quase 16:9", "tv",
            "tv", "Como no PSP", "16:10", "Esticada em 16:10", "cheia", "Preencher a tela", "livre", "Do meu jeito"),
        FILTRO = new Opcoes.Opcao("filtro", "Imagem", "picture", "Filtro", "Como a imagem pronta vai para a tela", "1", "1", "Suave", "0", "Nítido", "4", "TV antiga"),
        LINHAS = new Opcoes.Opcao("linhas", "Imagem", "picture", "Linhas da TV antiga", "A força das linhas escuras no filtro TV antiga", "35", "15", "Leves", "35", "Médias", "60", "Fortes"),
        LADOS = new Opcoes.Opcao("lados", "Imagem", "picture", "Laterais", "O que aparece nas sobras da tela", "0", "0", "Pretas", "1", "O jogo desfocado"),
        BRILHO = new Opcoes.Opcao("brilho", "Imagem", "picture", "Brilho", "", "100", "80", "Mais escuro", "90", "Um pouco mais escuro", "100", "Normal", "110", "Um pouco mais claro", "125", "Mais claro"),
        COR = new Opcoes.Opcao("cor", "Imagem", "picture", "Cor", "", "100", "0", "Preto e branco", "80", "Mais apagada", "100", "Normal", "115", "Viva", "135", "Muito viva"),
        RESOLUCAO = new Opcoes.Opcao("resolucao", "Qualidade", "gauge", "Resolução", "O tamanho em que o jogo é desenhado. Mais alta, mais nítido e mais pesado", "5",
            "1", "Original (272 linhas)", "2", "2 vezes (544)", "3", "3 vezes (816)", "4", "4 vezes (1088)", "5", "5 vezes (1360)", "6", "6 vezes (1632)", "7", "7 vezes (1904)", "8", "8 vezes (2176)", "10", "10 vezes (2720)").nivel(),
        CHAO = new Opcoes.Opcao("chao", "Qualidade", "gauge", "Nitidez do chão ao longe", "O filtro anisotrópico. Pesa pouco", "8", "0", "Como no console", "2", "2x", "4", "4x", "8", "8x", "16", "16x").nivel(),
        TEXTURA = new Opcoes.Opcao("textura", "Qualidade", "picture", "Melhorar as texturas", "Redesenha as texturas do jogo em tamanho maior, com contornos lisos. Pode engasgar quando uma cena nova aparece", "0", "0", "Não", "2", "2 vezes", "3", "3 vezes", "4", "4 vezes", "5", "5 vezes").nivel(),
        PACOTE = new Opcoes.Opcao("pacote", "Qualidade", "picture", "Usar o pacote de texturas", "O pacote que está na pasta Texturas do jogo", "1", "0", "Não", "1", "Sim").reabre(),
        FILTROTEX = new Opcoes.Opcao("filtrotex", "Qualidade", "picture", "Filtro das texturas", "", "Auto", "Auto", "O do jogo", "Auto max quality", "O do jogo, na melhor qualidade", "Linear", "Sempre suave", "Nearest", "Sempre em blocos"),
        FAIXAS = new Opcoes.Opcao("faixas", "Qualidade", "picture", "Tirar as faixas do céu", "Suaviza os degraus de cor de algumas texturas", "0", "0", "Não", "1", "Sim"),
        EFEITOS = new Opcoes.Opcao("efeitos", "Desempenho", "cpu", "Efeitos em resolução menor", "Brilhos e desfoques mais leves. Ajuda quando a resolução é alta", "Safe", "disabled", "Não", "Safe", "Onde não se nota", "Balanced", "Mais leve", "Aggressive", "O mais leve"),
        LEITURA = new Opcoes.Opcao("leitura", "Desempenho", "cpu", "Pular a cópia de volta da imagem", "Tira engasgos de alguns jogos. Em outros, um efeito some", "0", "0", "Não", "1", "Sim"),
        CPU = new Opcoes.Opcao("cpu", "Desempenho", "cpu", "Processador do console", "Mais rápido, tira lentidões que o jogo já tinha no PSP", "disabled",
            "disabled", "O que o jogo pede", "222MHz", "222 MHz", "333MHz", "333 MHz, o máximo do PSP", "444MHz", "444 MHz, mais que o PSP"),
        PULO = new Opcoes.Opcao("pulo", "Desempenho", "gauge", "Pular quadros", "Só para um jogo que não roda liso de jeito nenhum", "0", "0", "Não", "auto", "Quando precisar", "1", "1 de cada 2", "2", "2 de cada 3"),
        DISCO = new Opcoes.Opcao("disco", "Desempenho", "memory", "Tempo de leitura do disco", "Rápido carrega antes. Se um jogo trava ao carregar, tente Como no console", "Fast", "Fast", "Rápido", "Host", "O do aparelho", "Simulate UMD delays", "Como no console").reabre(),
        MODELO = new Opcoes.Opcao("modelo", "Desempenho", "memory", "Modelo do PSP", "O 2000 tem o dobro da memória, que alguns jogos e programas usam", "psp_2000_3000", "psp_1000", "PSP 1000", "psp_2000_3000", "PSP 2000 e 3000").reabre(),
        VELOCIDADE = new Opcoes.Opcao("velocidade", "Desempenho", "gauge", "Avanço rápido", "A velocidade ao acelerar pelo menu ou pelo botão", "3", "2", "2 vezes", "3", "3 vezes", "4", "4 vezes", "0", "O máximo que der"),
        VOLUME = new Opcoes.Opcao("volume", "Som", "audio", "Volume", "", "100", "0", "Sem som", "25", "25%", "50", "50%", "75", "75%", "100", "100%", "140", "140%"),
        TOQUE = new Opcoes.Opcao("toque", "Controle", "touch_controls", "Botões na tela", "", "auto", "auto", "Somem com um controle ligado", "sim", "Sempre", "nao", "Nunca"),
        TAMANHO = new Opcoes.Opcao("tamanho", "Controle", "touch_controls", "Tamanho dos botões", "", "100", "80", "Pequenos", "100", "Médios", "120", "Grandes", "140", "Muito grandes"),
        FORCA = new Opcoes.Opcao("forca", "Controle", "touch_controls", "Transparência dos botões", "", "45", "15", "Quase invisíveis", "30", "Leves", "45", "Médios", "70", "Fortes"),
        VIBRA = new Opcoes.Opcao("vibra", "Controle", "touch_controls", "Vibrar ao tocar", "", "1", "0", "Não", "1", "Sim"),
        DIREITO = new Opcoes.Opcao("direito", "Controle", "controller", "Analógico direito do controle", "O PSP só tem um. Aqui o outro vira botões, bons para girar a câmera em muitos jogos", "0", "0", "Nada", "1", "Os botões △ ○ ✕ □", "2", "O direcional", "3", "L e R"),
        FOLGA = new Opcoes.Opcao("folga", "Controle", "controller", "Folga do analógico", "Aumente se o personagem anda sozinho", "10", "0", "Nenhuma", "5", "5%", "10", "10%", "15", "15%", "20", "20%", "30", "30%"),
        CURSO = new Opcoes.Opcao("curso", "Controle", "controller", "Sensibilidade do analógico", "", "110", "90", "Menor", "100", "Um pouco menor", "110", "Normal", "120", "Um pouco maior", "135", "Maior"),
        CONFIRMA = new Opcoes.Opcao("confirma", "Controle", "controller", "Botão de confirmar do console", "Nos menus do próprio PSP, como o de salvar", "Cross", "Cross", "✕, como no Brasil", "Circle", "○, como no Japão").reabre(),
        RETOMA = new Opcoes.Opcao("retoma", "Geral", "saves", "Abrir de onde parou", "O jogo volta no ponto exato em que você saiu", "1", "0", "Não", "1", "Sim"),
        LEVA = new Opcoes.Opcao("leva", "Geral", "saves", "Levar o ponto exato para o outro aparelho", "O ponto é a memória do console e aumenta o arquivo de saves. O save do próprio jogo vai sempre", "1", "0", "Não", "1", "Sim"),
        IDIOMA = new Opcoes.Opcao("idioma", "Geral", "language", "Idioma do console", "Os jogos que têm esse idioma o usam", "Portuguese", "Portuguese", "Português", "English", "Inglês", "Spanish", "Espanhol", "French", "Francês", "German", "Alemão", "Italian", "Italiano", "Japanese", "Japonês").reabre(),
        MEDIDOR = new Opcoes.Opcao("medidor", "Geral", "text", "Mostrar quadros por segundo", "", "0", "0", "Não", "1", "Sim");

    public static final List<Opcoes.Opcao> LISTA = Arrays.asList(PROPORCAO, FILTRO, LINHAS, LADOS, BRILHO, COR, RESOLUCAO, CHAO, TEXTURA, PACOTE, FILTROTEX, FAIXAS, EFEITOS, LEITURA, CPU, PULO, DISCO, MODELO, VELOCIDADE,
            VOLUME, TOQUE, TAMANHO, FORCA, VIBRA, DIREITO, FOLGA, CURSO, CONFIRMA, RETOMA, LEVA, IDIOMA, MEDIDOR);

    public static final String VERSAO = "2.0.2", NUCLEO = "ppsspp " + VERSAO;

    private static Opcoes o;
    public static synchronized Opcoes opcoes(Context c) { return o == null ? o = new Opcoes(new File(c.getFilesDir(), "mais/psp.json")) : o; }

    public static final String[] NOTAS = {
            "O app começa pelo que a placa costuma aguentar e baixa sozinho se pesar. Recomendado",
            "2 vezes a resolução do console. Gasta menos bateria",
            "3 vezes a resolução do console",
            "6 vezes a resolução do console, com o chão nítido",
            "10 vezes a resolução do console. Só para aparelho com folga",
            "Cada ajuste do seu jeito, em Ajustes"};

    /** De quanto em quanto a resolução anda no Automático */
    public static final String[] DEGRAUS = {"1", "2", "3", "4", "5", "6"};

    public static final Mais MAIS = new PorNivel(LISTA, NOTAS, "PPSSPP " + VERSAO + ", com as mudanças do Forja para usar a pasta de cada jogo. Licença GPL-2.0-or-later") {
        @Override public Opcoes opcoes(Context c) { return Psp.opcoes(c); }
        @Override String doNivel(Context c, String jogo, int n, Opcoes.Opcao q) {
            if (q == RESOLUCAO) return n == Qualidade.ECONOMIA ? "2" : n == Qualidade.FLUIDO ? "3" : n == Qualidade.BONITO ? "6" : n == Qualidade.MAXIMO ? "10" : opcoes(c).le(jogo, "medido", partida(c));
            if (q == CHAO) return n == Qualidade.ECONOMIA ? "0" : n == Qualidade.BONITO || n == Qualidade.MAXIMO ? "16" : "8";
            return q.padrao;
        }
    };

    /** Onde o Automático começa: o que a placa deste aparelho costuma aguentar */
    private static String partida(Context c) { int p = Qualidade.partida(c); return p <= 1 ? "3" : p == 2 ? "5" : "6"; }

    public static String valor(Context c, String jogo, Opcoes.Opcao q) { return MAIS.valor(c, jogo, q); }

    /** Pares nome, valor para o núcleo */
    public static List<String> nucleo(Context c, String jogo, boolean temPacote) {
        List<String> l = new ArrayList<>();
        int r = Integer.parseInt(valor(c, jogo, RESOLUCAO));
        String p = valor(c, jogo, PULO), t = valor(c, jogo, TEXTURA), a = valor(c, jogo, CHAO);
        par(l, "backend", "opengl");
        par(l, "cpu_core", "JIT");
        par(l, "fast_memory", "enabled");
        par(l, "internal_resolution", 480 * r + "x" + 272 * r);
        par(l, "texture_anisotropic_filtering", a.equals("0") ? "disabled" : a + "x");
        par(l, "texture_scaling_type", "xbrz");
        par(l, "texture_scaling_level", t.equals("0") ? "disabled" : t + "x");
        par(l, "texture_deposterize", liga(c, jogo, FAIXAS));
        par(l, "texture_filtering", valor(c, jogo, FILTROTEX));
        par(l, "texture_replacement", temPacote ? liga(c, jogo, PACOTE) : "disabled");
        par(l, "lower_resolution_for_effects", valor(c, jogo, EFEITOS));
        par(l, "skip_gpu_readbacks", liga(c, jogo, LEITURA));
        par(l, "skip_buffer_effects", "disabled");
        par(l, "locked_cpu_speed", valor(c, jogo, CPU));
        par(l, "auto_frameskip", p.equals("auto") ? "enabled" : "disabled");
        par(l, "frameskip", p.equals("0") ? "disabled" : p.equals("auto") ? "2" : p);
        par(l, "io_timing_method", valor(c, jogo, DISCO));
        par(l, "psp_model", valor(c, jogo, MODELO));
        par(l, "button_preference", valor(c, jogo, CONFIRMA));
        par(l, "language", valor(c, jogo, IDIOMA));
        par(l, "analog_deadzone", "0.0");            // a folga e a sensibilidade são da própria tela do jogo, que conhece cada controle
        par(l, "analog_sensitivity", "1.00");
        par(l, "analog_is_circular", "disabled");
        par(l, "cheats", "enabled");
        par(l, "memstick_inserted", "enabled");
        par(l, "enable_wlan", "disabled");
        par(l, "detect_vsync_swap_interval", "disabled");
        par(l, "inflight_frames", "Up to 1");
        return l;
    }
    private static String liga(Context c, String jogo, Opcoes.Opcao q) { return valor(c, jogo, q).equals("1") ? "enabled" : "disabled"; }
    private static void par(List<String> l, String k, String v) { l.add("ppsspp_" + k); l.add(v); }

    /** Os saves do próprio jogo: cada um é uma pasta */
    public static File saves(File saves) { return new File(saves, "PSP/SAVEDATA"); }
}
