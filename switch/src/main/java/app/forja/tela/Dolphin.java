// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import app.forja.core.Pastas;
import app.forja.core.Pastas.Console;
import dev.peanuts.app.Qualidade;

/** Os ajustes do GameCube e do Wii, os dois no Dolphin. Quem os leva ao motor, e traz de volta o que a pessoa mudou dentro do jogo, é app.forja.dolphin.Preparo */
public final class Dolphin {
    private Dolphin() {}

    public static final Opcoes.Opcao
        PROPORCAO = new Opcoes.Opcao("proporcao", "Imagem", "display", "Proporção da tela", "O formato da imagem. A visão larga mostra mais do cenário nos jogos 4:3. Em alguns, algo some nas bordas", "0",
            "0", "A do jogo", "1", "16:9", "2", "4:3", "3", "Preencher a tela", "larga", "Visão larga (16:9 com mais cenário)"),
        FILTRO = new Opcoes.Opcao("filtro", "Imagem", "picture", "Filtro ao aumentar", "Como a imagem pronta cresce até o tamanho da tela", "0",
            "0", "Suave", "5", "Nítido", "4", "Mais definido", "2", "Bem macio"),
        LUZ = new Opcoes.Opcao("luz", "Imagem", "picture", "Luz ponto a ponto", "Calcula a luz em cada ponto da imagem. Alguns jogos ficam mais bonitos que no console", "0", "0", "Não", "1", "Sim"),
        TEXTURAS = new Opcoes.Opcao("texturas", "Imagem", "picture", "Usar o pacote de texturas", "O pacote que está na pasta Texturas do jogo. No automático, liga quando há um", "auto", "auto", "Automático", "1", "Sim", "0", "Não"),
        RESOLUCAO = new Opcoes.Opcao("resolucao", "Qualidade", "gauge", "Resolução", "O tamanho em que o jogo é desenhado. Mais alta, mais nítido e mais pesado", "3",
            "1", "Do console (480)", "2", "2 vezes (720)", "3", "3 vezes (1080)", "4", "4 vezes (1440)", "5", "5 vezes (1800)", "6", "6 vezes (4K)").nivel(),
        BORDAS = new Opcoes.Opcao("bordas", "Qualidade", "gauge", "Bordas lisas (MSAA)", "Tira o serrilhado dos contornos", "1", "1", "Desligado", "2", "2x", "4", "4x", "8", "8x").nivel(),
        CHAO = new Opcoes.Opcao("chao", "Qualidade", "gauge", "Nitidez do chão ao longe", "O filtro anisotrópico. Pesa pouco", "2", "0", "Como no console", "1", "2x", "2", "4x", "3", "8x", "4", "16x").nivel(),
        FILTROTEX = new Opcoes.Opcao("filtrotex", "Imagem", "picture", "Filtro das texturas", "", "0", "0", "O do jogo", "2", "Sempre suave", "1", "Sempre em blocos"),
        EFEITOS = new Opcoes.Opcao("efeitos", "Desempenho", "cpu", "Efeitos novos", "O que fazer na primeira vez que um efeito aparece. Depois ele fica guardado no aparelho. Pular evita a travadinha, mas o objeto demora um instante para surgir", "0",
            "0", "Esperar cada um ficar pronto", "2", "Usar um modelo pesado enquanto prepara", "3", "Pular até ficar pronto"),
        VIDEO = new Opcoes.Opcao("video", "Desempenho", "cpu", "Sistema de vídeo", "O Vulkan costuma ser o mais rápido. Se a imagem ficar errada, tente o OpenGL", "auto", "auto", "Automático", "Vulkan", "Vulkan", "OGL", "OpenGL").reabre(),
        NUCLEOS = new Opcoes.Opcao("nucleos", "Desempenho", "cpu", "Processador e vídeo separados", "Mais rápido. O automático desliga nos jogos que travam assim", "auto", "auto", "Automático", "1", "Sempre separados", "0", "Sempre juntos").reabre(),
        CPU = new Opcoes.Opcao("cpu", "Desempenho", "cpu", "Processador do console", "Mais rápido tira lentidões que o jogo já tinha, e pesa mais. Mais lento alivia o aparelho", "100",
            "60", "Mais lento (60%)", "80", "Um pouco mais lento (80%)", "100", "Como no console", "150", "Uma vez e meia", "200", "2 vezes"),
        SINCRONIA = new Opcoes.Opcao("sincronia", "Desempenho", "gauge", "Sincronia com a tela", "", "0", "0", "Sem esperar a tela", "1", "Esperar a tela"),
        VOLUME = new Opcoes.Opcao("volume", "Som", "audio", "Volume", "", "100", "0", "Sem som", "25", "25%", "50", "50%", "75", "75%", "100", "100%"),
        SOM = new Opcoes.Opcao("som", "Som", "audio", "Como o som é feito", "O exato é bem mais pesado e só serve quando o som de um jogo sai errado", "auto", "auto", "Automático", "1", "Rápido", "0", "Exato").reabre(),
        CONTROLE = new Opcoes.Opcao("controle", "Controle", "controller", "Controle do Wii", "O que o jogo acha que você tem na mão. O Nunchuk também se liga e se tira com o jogo aberto, no menu dele", "auto",
            "auto", "Automático", "nunchuk", "Wii Remote com Nunchuk", "remoto", "Só o Wii Remote", "lado", "Wii Remote deitado", "classico", "Classic Controller", "gc", "Controle de GameCube"),
        PONTEIRO = new Opcoes.Opcao("ponteiro", "Controle", "touch_controls", "Ponteiro do Wii", "Com um controle ligado, o ponteiro é o analógico direito", "1",
            "1", "Vai para onde o dedo toca", "2", "Arrasta como um mouse", "giro", "Movimento do aparelho ou do controle", "0", "Só pelo controle"),
        MOVIMENTO = new Opcoes.Opcao("movimento", "Controle", "controller", "Movimento", "De onde vêm os gestos do Wii Remote. O automático usa o controle, quando ele tem giroscópio, e senão o aparelho", "auto",
            "auto", "Automático", "aparelho", "Mexer o aparelho", "controle", "Mexer o controle", "nao", "Desligado"),
        TOQUE = new Opcoes.Opcao("toque", "Controle", "touch_controls", "Botões na tela", "", "auto", "auto", "Somem com um controle ligado", "sim", "Sempre", "nao", "Nunca"),
        TAMANHO = new Opcoes.Opcao("tamanho", "Controle", "touch_controls", "Tamanho dos botões", "", "50", "25", "Pequenos", "50", "Médios", "75", "Grandes", "100", "Muito grandes"),
        FORCA = new Opcoes.Opcao("forca", "Controle", "touch_controls", "Transparência dos botões", "", "65", "25", "Quase invisíveis", "45", "Leves", "65", "Médios", "90", "Fortes"),
        RETOMA = new Opcoes.Opcao("retoma", "Geral", "saves", "Abrir de onde parou", "O jogo volta no ponto exato em que você saiu", "1", "0", "Não", "1", "Sim"),
        TEMPO = new Opcoes.Opcao("tempo", "Geral", "saves", "Guardar o ponto enquanto joga", "Além de ao sair. O jogo pode parar um instante quando guarda", "15", "0", "Não", "5", "A cada 5 minutos", "15", "A cada 15 minutos", "30", "A cada 30 minutos"),
        LEVA = new Opcoes.Opcao("leva", "Geral", "saves", "Levar o ponto exato para o outro aparelho", "O ponto é a memória do console e aumenta o arquivo de saves. O save do próprio jogo vai sempre", "1", "0", "Não", "1", "Sim"),
        TRAPACAS = new Opcoes.Opcao("trapacas", "Geral", "settings", "Usar os códigos do jogo", "Os códigos que você ligou em Trapaças e correções, na página do jogo", "1", "0", "Não", "1", "Sim").reabre(),
        IDIOMA_GC = new Opcoes.Opcao("idioma", "Geral", "language", "Idioma do console", "O GameCube não tinha português. Os jogos da Europa seguem este", "0", "0", "Inglês", "3", "Espanhol", "4", "Italiano", "2", "Francês", "1", "Alemão", "5", "Holandês").reabre(),
        IDIOMA_WII = new Opcoes.Opcao("idioma", "Geral", "language", "Idioma do console", "O Wii não tinha português. Os jogos que têm este idioma o usam", "1", "1", "Inglês", "4", "Espanhol", "5", "Italiano", "3", "Francês", "2", "Alemão", "6", "Holandês", "0", "Japonês").reabre(),
        MEDIDOR = new Opcoes.Opcao("medidor", "Geral", "text", "Mostrar quadros por segundo", "", "0", "0", "Não", "1", "Sim");

    private static List<Opcoes.Opcao> lista(boolean wii) {
        List<Opcoes.Opcao> l = new ArrayList<>(Arrays.asList(PROPORCAO, FILTRO, LUZ, FILTROTEX, TEXTURAS, RESOLUCAO, BORDAS, CHAO, EFEITOS, VIDEO, NUCLEOS, CPU, SINCRONIA, VOLUME, SOM));
        if (wii) l.addAll(Arrays.asList(CONTROLE, PONTEIRO, MOVIMENTO));
        l.addAll(Arrays.asList(TOQUE, TAMANHO, FORCA, RETOMA, TEMPO, LEVA, TRAPACAS, wii ? IDIOMA_WII : IDIOMA_GC, MEDIDOR));
        return Collections.unmodifiableList(l);
    }

    public static final String VERSAO = "2612", NUCLEO = "dolphin " + VERSAO;
    /** A tela com tudo o que o motor tem: controles, gráficos, som e o resto */
    public static final String TUDO = "app.forja.dolphin.AjustesDolphin", CODIGOS = "app.forja.dolphin.CodigosDolphin", MODS = "app.forja.dolphin.ModsDolphin";

    private static final String[] NOTAS = {
            "O app começa pelo que a placa costuma aguentar e baixa sozinho se pesar. Recomendado",
            "A resolução do console. Gasta menos bateria",
            "2 vezes a resolução do console",
            "4 vezes a resolução do console, com o chão nítido",
            "6 vezes a resolução do console, com bordas lisas. Só para aparelho com folga",
            "Cada ajuste do seu jeito, em Ajustes"};
    private static final String SOBRE = "Dolphin " + VERSAO + ", com as mudanças do Forja para abrir de onde parou e guardar os ajustes de cada jogo. Licença GPL-2.0-or-later";

    private static final class Nivel extends PorNivel {
        final String nome; Opcoes o;
        Nivel(boolean wii) { super(Dolphin.lista(wii), NOTAS, SOBRE); nome = wii ? "wii" : "gamecube"; }
        @Override public synchronized Opcoes opcoes(Context c) { return o == null ? o = new Opcoes(new File(c.getFilesDir(), "mais/" + nome + ".json")) : o; }
        @Override String doNivel(Context c, String jogo, int n, Opcoes.Opcao q) {
            if (q == RESOLUCAO) return n == Qualidade.ECONOMIA ? "1" : n == Qualidade.FLUIDO ? "2" : n == Qualidade.BONITO ? "4" : n == Qualidade.MAXIMO ? "6" : opcoes(c).le(jogo, "medido", partida(c));
            if (q == BORDAS) return n == Qualidade.MAXIMO ? "4" : "1";
            if (q == CHAO) return n == Qualidade.ECONOMIA ? "0" : n == Qualidade.BONITO || n == Qualidade.MAXIMO ? "4" : "2";
            return q.padrao;
        }
    }
    /** Onde o Automático começa */
    private static String partida(Context c) { int p = Qualidade.partida(c); return dev.peanuts.app.Aparelho.forca(c) <= 0 ? "1" : dev.peanuts.app.Aparelho.fraco(c) || p <= 1 ? "2" : p == 2 ? "3" : "4"; }

    public static final Mais GAMECUBE = new Nivel(false), WII = new Nivel(true);

    public static boolean meu(Console c) { return c == Console.GAMECUBE || c == Console.WII; }

    // ---- O que está no disco ----

    /** A memória dos dois consoles, em Forja/Sistema/Dados do app/Wii/Dados */
    public static File dados() { return new File(Forja.PASTAS.console(Console.WII), Pastas.DADOS); }

    /** Os cinco ou seis ajustes que a pessoa mudou só para um jogo nas telas do motor, e os botões que ela trocou nele */
    public static File doJogo(Context c, String chave) { return new File(c.getFilesDir(), "dolphin-jogos/" + chave); }

    /** O save de um jogo de Wii, na memória do console: a pasta tem o código de quatro letras em hexadecimal. null quando o código não é de Wii */
    public static File saveWii(String codigo) {
        if (codigo == null || codigo.length() < 4) return null;
        StringBuilder h = new StringBuilder();
        for (int i = 0; i < 4; i++) h.append(String.format(Locale.ROOT, "%02x", (int) codigo.charAt(i) & 0xff));
        File t = new File(dados(), "Wii/title");
        for (String alto : new String[] {"00010000", "00010001", "00010004"}) { File d = new File(t, alto + "/" + h + "/data"); if (d.isDirectory()) return d; }
        return new File(t, "00010000/" + h + "/data");
    }
}
