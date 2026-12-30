// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import app.forja.core.Pastas;
import dev.peanuts.app.Qualidade;
import dev.peanuts.ui.PUi;

/** Os ajustes do PS Vita. Quem os leva ao motor é app.forja.vita.Preparo */
public final class Vita {
    private Vita() {}

    /** O que a lista, a página do jogo e os Ajustes dizem deste console */
    static final String EXPERIMENTAL = "PS Vita é experimental", AVISO = "Muitos jogos abrem, e alguns ainda falham ou fecham sozinhos. Só entram jogos já sem a proteção da loja: um .pkg, ou uma cópia que ainda tem a pasta sce_pfs, não abre aqui.";
    static android.view.View aviso(Context c) {
        android.widget.LinearLayout l = PUi.card(c);
        PUi.add(l, PUi.heading(c, EXPERIMENTAL), 0);
        PUi.add(l, PUi.small(c, AVISO), 4);
        return l;
    }

    public static final Opcoes.Opcao
        PROPORCAO = new Opcoes.Opcao("proporcao", "Imagem", "display", "Proporção da tela", "O formato da imagem. O PS Vita já é largo, quase 16:9", "0", "0", "Como no console", "1", "Preencher a tela"),
        FILTRO = new Opcoes.Opcao("filtro", "Imagem", "picture", "Filtro ao aumentar", "Como a imagem cresce até o tamanho da tela. O FSR redesenha os contornos e disfarça uma resolução baixa", "FSR",
            "FSR", "AMD FSR", "Bilinear", "Suave", "Bicubic", "Bicúbico", "FXAA", "Suave, com bordas lisas", "Nearest", "Nítido, em blocos"),
        RESOLUCAO = new Opcoes.Opcao("resolucao", "Qualidade", "gauge", "Resolução", "O tamanho em que o jogo é desenhado. Mais alta, mais nítido e mais pesado", "1",
            "0.5", "Metade (272 linhas)", "0.75", "Três quartos (408)", "1", "Do console (544)", "1.5", "1,5 vez (816)", "2", "2 vezes (1088)", "3", "3 vezes (1632)", "4", "4 vezes (2176)").reabre().nivel(),
        CHAO = new Opcoes.Opcao("chao", "Qualidade", "gauge", "Nitidez do chão ao longe", "O filtro anisotrópico. Pesa pouco", "4", "1", "Como no console", "2", "2x", "4", "4x", "8", "8x", "16", "16x").nivel(),
        PRECISAO = new Opcoes.Opcao("precisao", "Qualidade", "picture", "Desenho mais fiel", "Segue o console de perto. Desligado é mais leve, e pode falhar em sombras e reflexos", "1", "0", "Não", "1", "Sim").reabre(),
        TEXTURAS = new Opcoes.Opcao("texturas", "Qualidade", "picture", "Usar o pacote de texturas", "O pacote que está na pasta Texturas do jogo", "1", "0", "Não", "1", "Sim").reabre(),
        DRIVER = new Opcoes.Opcao("driver", "Desempenho", "cpu", "Driver de vídeo", "O programa que conversa com a placa de vídeo. O automático usa o aberto em placas Adreno, como a do Tab S9, e o do aparelho nas outras. Se um driver falhar ao abrir, o jogo volta ao do aparelho", "auto",
            "auto", "Automático", "sistema", "O do aparelho", "aberto", "O aberto que vem no app").reabre(),
        MEMORIA = new Opcoes.Opcao("memoria", "Desempenho", "cpu", "Memória do jogo na placa de vídeo", "Como a placa enxerga a memória do console. Troque se faltarem partes da imagem ou se o jogo fechar", "auto",
            "auto", "Automático", "native-buffer", "Direta, pelo Android", "page-table", "Tabela de páginas", "double-buffer", "Com cópia (mais compatível)", "disabled", "Desligada").reabre(),
        EFEITOS = new Opcoes.Opcao("efeitos", "Desempenho", "cpu", "Preparar os efeitos em segundo plano", "Evita travadas na primeira vez que cada coisa aparece. Um objeto pode demorar um instante para surgir", "1", "0", "Não", "1", "Sim"),
        LEITURA = new Opcoes.Opcao("leitura", "Desempenho", "cpu", "Pular a leitura da imagem", "Deixa alguns jogos mais leves. Em outros some com partes da imagem. No Gravity Rush, deixe desligado", "0", "0", "Não", "1", "Sim"),
        CPU = new Opcoes.Opcao("cpu", "Desempenho", "cpu", "Processador rápido", "Desligue só se um jogo fechar sozinho sempre no mesmo lugar", "1", "0", "Não", "1", "Sim").reabre(),
        NUCLEOS = new Opcoes.Opcao("nucleos", "Desempenho", "cpu", "Núcleos do aparelho", "Prende o jogo aos núcleos fortes, para um núcleo pequeno não segurar os quadros", "-1", "-1", "Automático", "1", "Só os fortes", "0", "Todos, o Android escolhe").reabre(),
        TURBO = new Opcoes.Opcao("turbo", "Desempenho", "cpu", "Placa de vídeo sempre no máximo", "Só em Adreno. Mantém o ritmo em jogo pesado, esquenta mais e gasta mais bateria", "0", "0", "Não", "1", "Sim").reabre(),
        SESSENTA = new Opcoes.Opcao("sessenta", "Desempenho", "gauge", "Tentar 60 quadros", "Tira a trava de 30 quadros de alguns jogos. Em outros, o jogo anda rápido demais", "0", "0", "Não", "1", "Sim"),
        VOLUME = new Opcoes.Opcao("volume", "Som", "audio", "Volume", "", "100", "0", "Sem som", "25", "25%", "50", "50%", "75", "75%", "100", "100%"),
        NGS = new Opcoes.Opcao("ngs", "Som", "audio", "Som completo do jogo", "Desligue só se o som falhar ou o jogo travar por causa dele", "1", "0", "Não", "1", "Sim").reabre(),
        TOQUE = new Opcoes.Opcao("toque", "Controle", "touch_controls", "Botões na tela", "", "auto", "auto", "Somem com um controle ligado", "sim", "Sempre", "nao", "Nunca"),
        TAMANHO = new Opcoes.Opcao("tamanho", "Controle", "touch_controls", "Tamanho dos botões", "", "100", "80", "Pequenos", "100", "Médios", "120", "Grandes", "140", "Muito grandes"),
        FORCA = new Opcoes.Opcao("forca", "Controle", "touch_controls", "Transparência dos botões", "", "70", "30", "Quase invisíveis", "50", "Leves", "70", "Médios", "100", "Fortes"),
        TRASEIRO = new Opcoes.Opcao("traseiro", "Controle", "touch_controls", "Botão do painel de trás", "O PS Vita tem toque na frente e atrás. Este botão na tela escolhe em qual dos dois o seu dedo vale", "1", "0", "Não", "1", "Sim"),
        MOVIMENTO = new Opcoes.Opcao("movimento", "Controle", "controller", "Sensor de movimento", "Inclinar o aparelho mexe no jogo, como a gravidade do Gravity Rush", "1", "0", "Não", "1", "Sim"),
        EXTRAS = new Opcoes.Opcao("extras", "Controle", "controller", "L2, R2, L3 e R3", "Finge ser um PS TV, que aceita esses botões. Alguns jogos não abrem assim", "0", "0", "Não", "1", "Sim").reabre(),
        CONFIRMA = new Opcoes.Opcao("confirma", "Controle", "controller", "Botão de confirmar do console", "", "1", "1", "✕, como no Brasil", "0", "○, como no Japão").reabre(),
        IDIOMA = new Opcoes.Opcao("idioma", "Geral", "language", "Idioma do console", "Os jogos que têm esse idioma o usam", "17", "17", "Português do Brasil", "7", "Português de Portugal", "1", "Inglês", "3", "Espanhol", "2", "Francês", "4", "Alemão", "5", "Italiano", "0", "Japonês").reabre(),
        MEDIDOR = new Opcoes.Opcao("medidor", "Geral", "text", "Mostrar quadros por segundo", "", "0", "0", "Não", "1", "Sim");

    public static final List<Opcoes.Opcao> LISTA = Arrays.asList(PROPORCAO, FILTRO, RESOLUCAO, CHAO, PRECISAO, TEXTURAS, DRIVER, MEMORIA, EFEITOS, LEITURA, CPU, NUCLEOS, TURBO, SESSENTA, VOLUME, NGS,
            TOQUE, TAMANHO, FORCA, TRASEIRO, MOVIMENTO, EXTRAS, CONFIRMA, IDIOMA, MEDIDOR);

    public static final String NUCLEO = "vita3k+ 1.4+forja1";

    private static Opcoes o;
    public static synchronized Opcoes opcoes(Context c) { return o == null ? o = new Opcoes(new File(c.getFilesDir(), "mais/vita.json")) : o; }

    public static final String[] NOTAS = {
            "A resolução que o aparelho costuma aguentar, e a do console nos jogos mais pesados. Se faltar fluidez, baixa na próxima abertura. Recomendado",
            "Resolução baixa. Gasta menos bateria",
            "A resolução do console, com os contornos refeitos. A fluidez vem primeiro",
            "2 vezes a resolução do console",
            "3 vezes a resolução do console. Só para aparelho com folga",
            "Cada ajuste do seu jeito, em Ajustes"};

    /** De quanto em quanto a resolução anda no Automático */
    public static final String[] DEGRAUS = {"0.75", "1", "1.5", "2"};

    public static final Mais MAIS = new PorNivel(LISTA, NOTAS, "Vita3K+ 1.4, com as mudanças do Forja: núcleos fortes, ritmo avisado ao Android e a pasta de cada jogo. Licença GPL-2.0-or-later") {
        @Override public Opcoes opcoes(Context c) { return Vita.opcoes(c); }
        @Override String doNivel(Context c, String jogo, int n, Opcoes.Opcao q) {
            if (q == RESOLUCAO) return n == Qualidade.ECONOMIA ? "0.75" : n == Qualidade.FLUIDO ? "1" : n == Qualidade.BONITO ? "2" : n == Qualidade.MAXIMO ? "3" : opcoes(c).le(jogo, "medido", opcoes(c).le(jogo, "pesado", "0").equals("1") ? "1" : partida(c));
            if (q == CHAO) return n == Qualidade.ECONOMIA ? "1" : n == Qualidade.BONITO ? "8" : n == Qualidade.MAXIMO ? "16" : "4";
            return q.padrao;
        }
    };
    private static String partida(Context c) { int p = Qualidade.partida(c); return p <= 1 ? "1" : p == 2 ? "1.5" : "2"; }
    public static String valor(Context c, String jogo, Opcoes.Opcao q) { return MAIS.valor(c, jogo, q); }

    /** Os que mais pedem do aparelho começam na resolução do console: aqui os quadros valem mais que a nitidez */
    private static final Pattern PESADOS = Pattern.compile("(?i)gravity (rush|daze)|uncharted|golden abyss|killzone|most wanted|liberation|borderlands|soul sacrifice|resistance|declassified|freedom wars|unit 13|wipeout|sly cooper|sly trilogy|god of war|jak and daxter|ratchet|ninja gaiden|dead or alive|metal gear|final fantasy x|god eater|batman");
    static void anota(Context c, String chave, String nome) {
        String v = PESADOS.matcher(nome).find() ? "1" : "0";
        if (!v.equals(opcoes(c).le(chave, "pesado", "0"))) opcoes(c).escreve(chave, "pesado", v);
    }

    // ---- O que está no disco ----

    public static File dados() { return new File(Forja.PASTAS.console(Pastas.Console.VITA), Pastas.DADOS); }
    /** Onde os jogos ficam depois de instalados na memória do console */
    static File instalados() { return new File(dados(), "vita/ux0/app"); }
    /** Uma parte do firmware já instalada: "vs0", o sistema; "sa0", as letras */
    static boolean firmware(String parte) { File[] l = new File(dados(), "vita/" + parte).listFiles(File::isDirectory); return l != null && l.length > 0; }
    static File save(String chave) { return new File(dados(), "vita/ux0/user/00/savedata/" + chave); }
}
