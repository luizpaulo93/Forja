// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;

import java.io.File;
import java.util.Arrays;
import java.util.List;

import app.forja.core.Pastas;
import dev.peanuts.app.Qualidade;
import dev.peanuts.ui.PUi;

/** Os ajustes do Wii U. Quem os leva ao motor, e traz de volta o que a pessoa mudou no menu do jogo, é app.forja.wiiu.Preparo */
public final class WiiU {
    private WiiU() {}

    /** O que a lista, a página do jogo e os Ajustes dizem deste console */
    static final String EXPERIMENTAL = "Wii U é experimental", AVISO = "O jogo pode fechar sozinho no meio. Salve também dentro do jogo, de vez em quando.";
    static android.view.View aviso(Context c) {
        android.widget.LinearLayout l = PUi.card(c);
        PUi.add(l, PUi.heading(c, EXPERIMENTAL), 0);
        PUi.add(l, PUi.small(c, AVISO), 4);
        return l;
    }

    public static final Opcoes.Opcao
        PROPORCAO = new Opcoes.Opcao("proporcao", "Imagem", "display", "Proporção da tela", "O formato da imagem. O Wii U já é 16:9. Em alguns jogos, um pacote gráfico mostra mais do cenário numa tela mais larga", "0",
            "0", "Como na TV (16:9)", "1", "Preencher a tela"),
        FILTRO = new Opcoes.Opcao("filtro", "Imagem", "picture", "Filtro ao aumentar", "Como a imagem cresce até o tamanho da tela. O SGSR e o FSR redesenham os contornos", "5",
            "0", "Suave", "1", "Bicúbico", "2", "Bicúbico suave", "3", "Nítido", "4", "AMD FSR", "5", "Snapdragon GSR", "6", "Snapdragon GSR, contornos").nivel(),
        NITIDEZ = new Opcoes.Opcao("nitidez", "Imagem", "picture", "Nitidez do FSR e do GSR", "", "50", "0", "Nenhuma", "25", "Leve", "50", "Média", "75", "Forte", "100", "Máxima"),
        GAMEPAD = new Opcoes.Opcao("gamepad", "Imagem", "touch_controls", "Tela do GamePad", "O que aparece no aparelho. No automático, só a TV, e você troca pelo menu do jogo", "-1",
            "-1", "Automático", "0", "Só a TV", "1", "Só o GamePad", "2", "TV e GamePad pequeno por cima", "3", "GamePad numa segunda tela"),
        RESOLUCAO = new Opcoes.Opcao("resolucao", "Qualidade", "gauge", "Resolução", "O tamanho em que o jogo é desenhado. Vale nos jogos que têm um pacote de resolução, que já vem no app. Nos outros fica a do console", "720",
            "0", "A do jogo", "360", "Bem baixa (360)", "540", "Baixa (540)", "720", "Do console (720)", "900", "900", "1080", "1080", "1440", "1440", "1800", "1800", "2160", "4K (2160)").reabre().nivel(),
        DINAMICA = new Opcoes.Opcao("dinamica", "Qualidade", "gauge", "Resolução que se ajusta sozinha", "Diminui a imagem 3D só nos momentos pesados, para manter os quadros. Menus e textos ficam nítidos", "1",
            "0", "Não", "1", "Sim, até 65%", "2", "Sim, até 50%").nivel(),
        QUADROS = new Opcoes.Opcao("quadros", "Qualidade", "gauge", "Quadros por segundo do jogo", "Alguns jogos de 30 quadros têm um pacote que os leva a 60. Só vale nos que têm, e pede um aparelho com folga", "0",
            "0", "Os do jogo", "30", "30", "40", "40", "60", "60", "120", "120").reabre(),
        GERADOR = new Opcoes.Opcao("gerador", "Qualidade", "gauge", "Quadros criados entre os do jogo", "Deixa o movimento mais suave e aumenta um pouco a demora do controle", "0", "0", "Não", "2", "2 vezes", "3", "3 vezes", "4", "4 vezes"),
        RITMO = new Opcoes.Opcao("ritmo", "Qualidade", "gauge", "Ritmo dos quadros", "Distribui os quadros por igual quando o jogo não chega aos 60, sem mudar a velocidade dele", "0",
            "0", "O do jogo", "1", "30 fixos", "3", "40 fixos, em tela de 120 Hz", "2", "30 ou 60, o que der").nivel(),
        SINCRONIA = new Opcoes.Opcao("sincronia", "Qualidade", "gauge", "Sincronia com a tela", "", "1", "1", "Normal", "2", "Sem esperar a tela"),
        SOMBREADORES = new Opcoes.Opcao("sombreadores", "Desempenho", "cpu", "Preparar os efeitos em segundo plano", "Evita travadas na primeira vez que cada coisa aparece. Um objeto pode demorar um instante para surgir. No Mario Kart 8 já vem desligado, para nada sumir na corrida", "1", "0", "Não", "1", "Sim"),
        BATERIA = new Opcoes.Opcao("bateria", "Desempenho", "cpu", "Poupar bateria", "Deixa o processador descansar quando o jogo tem folga", "0", "0", "Não", "1", "Sim").nivel(),
        CPU = new Opcoes.Opcao("cpu", "Desempenho", "cpu", "Processador do console", "O automático serve para quase todos. Um núcleo é mais lento e resolve travamentos de alguns jogos", "4",
            "4", "Automático", "3", "Três núcleos", "1", "Um núcleo", "0", "Um núcleo, modo de teste (muito lento)").reabre(),
        DRIVER = new Opcoes.Opcao("driver", "Desempenho", "cpu", "Driver de vídeo", "O programa que conversa com a placa de vídeo. Se um driver falhar, o jogo volta ao do aparelho. Os drivers da Adreno estão em Todos os ajustes", "auto",
            "auto", "O do aparelho, ou o que você escolheu", "sistema", "Sempre o do aparelho", "aberto", "O aberto que vem no app (só Exynos)").reabre(),
        VOLUME = new Opcoes.Opcao("volume", "Som", "audio", "Volume", "", "100", "0", "Sem som", "25", "25%", "50", "50%", "75", "75%", "100", "100%"),
        SOMPAD = new Opcoes.Opcao("sompad", "Som", "audio", "Som do GamePad", "Alguns jogos falam só pelo GamePad", "1", "0", "Separado", "1", "Automático", "2", "Sempre junto com a TV"),
        TOQUE = new Opcoes.Opcao("toque", "Controle", "touch_controls", "Botões na tela", "", "auto", "auto", "Somem com um controle ligado", "sim", "Sempre", "nao", "Nunca"),
        TAMANHO = new Opcoes.Opcao("tamanho", "Controle", "touch_controls", "Tamanho dos botões", "", "100", "80", "Pequenos", "100", "Médios", "120", "Grandes", "140", "Muito grandes"),
        FORCA = new Opcoes.Opcao("forca", "Controle", "touch_controls", "Transparência dos botões", "", "150", "50", "Quase invisíveis", "100", "Leves", "150", "Médios", "220", "Fortes"),
        VIBRA = new Opcoes.Opcao("vibra", "Controle", "touch_controls", "Vibrar ao tocar", "", "1", "0", "Não", "1", "Sim"),
        RETOMA = new Opcoes.Opcao("retoma", "Geral", "saves", "Abrir de onde parou", "O jogo volta no ponto exato em que você saiu", "1", "0", "Não", "1", "Sim"),
        TEMPO = new Opcoes.Opcao("tempo", "Geral", "saves", "Guardar o ponto enquanto joga", "Além de ao sair. O jogo para um instante quando guarda", "15", "0", "Não", "5", "A cada 5 minutos", "15", "A cada 15 minutos", "30", "A cada 30 minutos").reabre(),
        LEVA = new Opcoes.Opcao("leva", "Geral", "saves", "Levar o ponto exato para o outro aparelho", "O ponto do Wii U é a memória inteira do console e deixa o arquivo de saves bem maior. O save do próprio jogo vai sempre", "0", "0", "Não", "1", "Sim"),
        IDIOMA = new Opcoes.Opcao("idioma", "Geral", "language", "Idioma do console", "Os jogos que têm esse idioma o usam", "9", "9", "Português", "1", "Inglês", "5", "Espanhol", "2", "Francês", "3", "Alemão", "4", "Italiano", "0", "Japonês").reabre(),
        MEDIDOR = new Opcoes.Opcao("medidor", "Geral", "text", "Mostrar quadros por segundo", "", "0", "0", "Não", "1", "Sim");

    public static final List<Opcoes.Opcao> LISTA = Arrays.asList(PROPORCAO, FILTRO, NITIDEZ, GAMEPAD, RESOLUCAO, DINAMICA, QUADROS, GERADOR, RITMO, SINCRONIA, SOMBREADORES, BATERIA, CPU, DRIVER,
            VOLUME, SOMPAD, TOQUE, TAMANHO, FORCA, VIBRA, RETOMA, TEMPO, LEVA, IDIOMA, MEDIDOR);

    public static final String NUCLEO = "fractal 921aafb+forja1";
    /** A tela com tudo o que o motor tem: controles, pacotes gráficos, drivers, atualizações instaladas, contas */
    public static final String TUDO = "app.forja.wiiu.AjustesWiiU";

    private static Opcoes o;
    public static synchronized Opcoes opcoes(Context c) { return o == null ? o = new Opcoes(new File(c.getFilesDir(), "mais/wiiu.json")) : o; }

    public static final String[] NOTAS = {
            "A resolução do console, que diminui sozinha só quando pesa. Recomendado",
            "Resolução baixa e processador descansando. Gasta menos bateria",
            "A resolução do console, com os quadros por igual",
            "1080, mais nítido que no console",
            "1440. Só para aparelho com folga",
            "Cada ajuste do seu jeito, em Ajustes"};

    public static final Mais MAIS = new PorNivel(LISTA, NOTAS, "Fractal 0.4, feito sobre o Cemu, com as mudanças do Forja para abrir de onde parou. Licença MPL-2.0") {
        @Override public Opcoes opcoes(Context c) { return WiiU.opcoes(c); }
        @Override String doNivel(Context c, String jogo, int n, Opcoes.Opcao q) {
            if (q == RESOLUCAO) return n == Qualidade.ECONOMIA ? "540" : n == Qualidade.FLUIDO ? "720" : n == Qualidade.BONITO ? "1080" : n == Qualidade.MAXIMO ? "1440" : dev.peanuts.app.Aparelho.fraco(c) ? "540" : "720";
            if (q == DINAMICA) return n == Qualidade.BONITO || n == Qualidade.MAXIMO ? "0" : n == Qualidade.ECONOMIA ? "2" : "1";
            if (q == RITMO) return n == Qualidade.FLUIDO || n == Qualidade.ECONOMIA ? "2" : "0";
            if (q == BATERIA) return n == Qualidade.ECONOMIA ? "1" : "0";
            return q.padrao;
        }
        @Override public String valor(Context c, String jogo, Opcoes.Opcao q) {
            return q == SOMBREADORES && semEspera(jogo) && opcoes(c).le(jogo, q.chave, null) == null ? "0" : super.valor(c, jogo, q);
        }
    };

    /** Mario Kart 8 (Japão, EUA, Europa). Com os efeitos em segundo plano, o motor pula cada desenho até o efeito dele ficar pronto, e numa corrida isso some com itens, corredores e
     *  pedaços da pista. Aqui cada efeito novo é esperado, e fica guardado para as próximas vezes. A escolha da pessoa, no jogo ou no geral, vale mais */
    private static boolean semEspera(String jogo) { return "000500001010EB00".equalsIgnoreCase(jogo) || "000500001010EC00".equalsIgnoreCase(jogo) || "000500001010ED00".equalsIgnoreCase(jogo); }

    public static String valor(Context c, String jogo, Opcoes.Opcao q) { return MAIS.valor(c, jogo, q); }

    // ---- O que está no disco ----

    public static File dados() { return new File(Forja.PASTAS.console(Pastas.Console.WIIU), Pastas.DADOS); }
    /** O ponto em que a pessoa parou, feito pelo motor */
    static File ponto(String chave) { return new File(dados(), "saveStates/" + chave.toLowerCase(java.util.Locale.ROOT) + "/slot_4.fsst"); }
    /** O motor caiu enquanto guardava um ponto: o que ficou pela metade sai, e volta o de antes (Ponto.guarda). Só com o jogo fechado */
    static void recupera() {
        File[] l = new File(dados(), "saveStates").listFiles(File::isDirectory);
        if (l != null) for (File d : l) {
            File antes = new File(d, "forja-anterior.fsst"), f = new File(d, "slot_4.fsst");
            if (antes.length() > 0 && (!f.exists() || f.delete())) antes.renameTo(f);
        }
    }
    /** O save do próprio jogo, dentro da memória do console */
    static File save(String chave) { return chave.length() != 16 ? null : new File(dados(), "mlc01/usr/save/" + chave.substring(0, 8).toLowerCase(java.util.Locale.ROOT) + "/" + chave.substring(8).toLowerCase(java.util.Locale.ROOT)); }
}
