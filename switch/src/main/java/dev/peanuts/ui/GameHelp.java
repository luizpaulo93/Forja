package dev.peanuts.ui;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * What each row of a game's page does, for the bottom screen's explanation of the row the focus is on (GamePage; the game's page in areas). Keyed by the
 * row's title as upstream builds it (GameAreas has the same titles). For this game only: a value set on the page wins over Settings for this game.
 * Plain Java, no Android: tests/test_game_page.py runs GameHelpJvmTest on it.
 */
public final class GameHelp {
    private GameHelp() {}

    private static final Map<String, String> ALL;

    static {
        Map<String, String> m = new HashMap<>();
        // Graphics
        m.put("Driver de vídeo", "O driver Vulkan com que este jogo roda. O escolhido aqui vale só para este jogo; Padrão segue os Ajustes.");
        m.put("Resolução", "O tamanho em que o jogo é desenhado. Maior é mais nítido e exige mais da GPU. Vale a partir da próxima abertura.");
        m.put("Janela", "O tamanho da janela do jogo, separado da cena 3D. Para testes.");
        m.put("Cena 3D", "O tamanho da cena 3D do jogo dentro da janela. Menus e textos continuam nítidos. Vale a partir da próxima abertura.");
        m.put("Modo do console", "Na base desenha como na TV, até 1080p. Portátil desenha como na tela do próprio Switch, que é mais leve, e liga a tela de toque dele.");
        m.put("Escala da resolução", "Desenha a imagem do jogo num múltiplo do tamanho que ele pede. Acima de 1x é mais nítido e pesado, abaixo de 1x é mais leve. Vale a partir da próxima abertura.");
        m.put("Ampliação", "Como a imagem do jogo é ampliada para a tela. FSR e SGSR também dão nitidez. Muda na hora com o jogo aberto.");
        m.put("Clareza no movimento", "Quanto dos quadros anteriores a ampliação aproveita. Estável esconde o tremido, Clara mostra menos rastro.");
        m.put("Nitidez", "O quanto a ampliação dá nitidez à imagem. Mais alto fica mais definido e pode mostrar bordas duras.");
        m.put("Nitidez temporal", "O quanto a ampliação dá nitidez à imagem. Mais alto fica mais definido e pode mostrar bordas duras.");
        m.put("Nitidez do FSR", "O quanto o FSR dá nitidez à imagem. Mais alto fica mais definido e pode mostrar bordas duras.");
        m.put("Tela", "Ajustar mantém o formato do jogo com barras dos lados, Esticar enche a tela, e Preencher deixa o jogo ocupar a tela toda quando ele consegue desenhar nesse formato.");
        m.put("Formato da tela", "Uma imagem mais larga quando o jogo consegue desenhar assim. Vale a partir da próxima abertura.");
        m.put("Limite de quadros", "A maior taxa de quadros deste jogo. Um limite menor economiza bateria e esquenta menos. Muda na hora com o jogo aberto.");
        m.put("Segurar 60 fps", "Mantém o jogo em 60 quando um quadro atrasa, em vez de cair para 30.");
        m.put("Velocidade normal do jogo", "Mantém a velocidade normal do jogo quando os quadros caem. Desligado, ele fica lento junto, como no console.");
        m.put("Resolução dinâmica", "Deixa o jogo desenhar menor nas cenas pesadas, para segurar a taxa de quadros.");
        m.put("Geração de quadros", "Desenha quadros entre os do próprio jogo, para um movimento mais suave com um pouco mais de atraso nos comandos. O ZeroFG já vem no app. O LSFG usa o seu próprio Lossless.dll. Padrão segue os Ajustes.");
        // Game options
        m.put("Edição Switch 2", "Qual jogo o botão Jogar abre: o de Switch ou a Edição Switch 2 dele. Os dois usam o mesmo save.");
        m.put("Vegetação completa", "Toda a grama e folhagem, ou menos, para aliviar a GPU.");
        m.put("Sem camadas escondidas", "Pula camadas que a imagem cobre de qualquer jeito. Mais rápido; desligue se faltar algo na imagem.");
        m.put("Link Play", "Joga junto com um PC que hospeda o jogo.");
        m.put("Idioma do jogo", "O idioma em que o jogo abre. Padrão segue o idioma do aparelho quando o jogo tem.");
        // Controls
        m.put("Vibração", "Deixa este jogo vibrar o controle, ou o aparelho quando não há controle.");
        m.put("Mapa de botões", "Qual botão do seu controle aperta cada botão do Switch, neste jogo. Padrão segue os Ajustes.");
        m.put("Controle na tela", "Os botões de toque deste jogo: mostrar, tamanho, direcionais e layout próprios. O que não for definido aqui segue os Ajustes.");
        m.put("Layout do controle", "Qual layout de toque este jogo usa: o de todos os jogos, um seu só para ele ou um que veio no kit. O do kit nunca é mudado; ao editar, ele vira seu.");
        m.put("Sensibilidade do movimento", "Quanto o giroscópio do aparelho vira a mira. Vale a partir da próxima abertura.");
        m.put("amiibo", "Deixa este jogo achar os seus amiibo guardados no app. Desligado, não acha nenhum. Padrão segue Ajustes › Usuários › amiibo. Vale a partir da próxima abertura.");
        // Companion
        m.put("Segunda tela", "A página feita para este jogo, que aparece enquanto ele roda: instale, atualize ou volte para uma anterior.");
        m.put("Mostrar o app da segunda tela", "Se o app da segunda tela aparece na segunda tela, numa TV ou ao lado do jogo.");
        // Saves
        m.put("Fazer cópia dos saves", "Copia o save para uma cópia que dá para trazer de volta. O jogo e o save ficam como estão.");
        m.put("Restaurar saves", "Traz de volta uma cópia. O save de agora é copiado antes.");
        m.put("Importar save", "Pega um save de um .zip ou de uma pasta. O save de agora é copiado antes.");
        m.put("Copiar para outro usuário", "Dá este save a outro usuário deste aparelho. O save dele é copiado antes.");
        m.put("Apagar o save", "Copia o save e depois apaga, para o jogo começar do início.");
        // Build: the area's rows of upstream's Prepare
        m.put("Preparar de novo", "Refaz o pacote do jogo com a cópia dele, para o que não serve mais.");
        m.put("Preparando", "A preparação deste jogo em andamento: esqueça ou apague os arquivos dela.");
        m.put("Exportar pacote…", "Salva o pacote do jogo num único .zip, na pasta que você escolher.");
        m.put("Importar pacote…", "Pega um pacote de um .zip ou de uma pasta. É conferido antes de trocar qualquer coisa.");
        m.put("Pastas", "Onde ficam os arquivos do jogo, o pacote e os saves.");
        m.put("Pôr na tela inicial", "Um atalho na tela inicial do aparelho que abre este jogo.");
        // Help
        m.put("Jogado", "O tempo que você jogou este jogo neste app, contado só enquanto ele roda.");
        m.put("Tentar de novo", "O seu relato deste jogo aparece como resolvido na versão que você tem: jogue e diga se está Resolvido ou Ainda com problema.");
        m.put("Compartilhar relatório…", "Mostra o relatório mais recente de uma partida ou montagem deste jogo.");
        m.put("Compartilhar relatório", "Mostra o relatório mais recente de uma partida deste jogo.");
        m.put("Compartilhar relatório da montagem", "Junta os relatórios da montagem deste jogo num .zip.");
        m.put("Contar como ele roda…", "Escreve um relatório de teste com o seu aparelho, a GPU, o driver e as versões. Só você envia.");
        // Advanced
        m.put("Medição da GPU", "O que as marcas de tempo da GPU medem. Por trecho deixa a resolução dinâmica ver o tempo real da GPU.");
        m.put("Desenhos agrupados", "Desenha peças repetidas de uma vez: menos trabalho para a GPU. Para testes.");
        m.put("Passes de desenho clássicos", "Passes de desenho no estilo antigo: menos trabalho para o processador com o driver da Qualcomm. Para testes.");
        m.put("Pipelines em segundo plano", "Faz os pipelines do jogo em segundo plano: algo surge um instante depois, em vez de travadinha.");
        m.put("Economia de RAM", "Guarda as texturas num arquivo em vez de memória comprimida. Precisa de gigabytes livres.");
        m.put("Usar os núcleos rápidos", "Mantém as partes mais pesadas do jogo fora dos núcleos pequenos. Mais rápido e um pouco mais quente.");
        m.put("Pausar ao voltar", "Quando você volta de outro app, o jogo espera em pausa até um toque.");
        m.put("Opções avançadas", "Todas as opções que o motor tem para este jogo, por área, com busca. Todas começam em Automático.");
        m.put("Ambiente extra", "Linhas para o ambiente do jogo, para testes.");
        ALL = Collections.unmodifiableMap(m);
    }

    /** Rows that do something (a backup, a build, a share), whose value line says what they do rather than how they are set: the second screen shows no "Now" for them */
    private static final java.util.Set<String> ACTIONS = new java.util.HashSet<>(java.util.Arrays.asList(
            "Fazer cópia dos saves", "Restaurar saves", "Importar save", "Copiar para outro usuário", "Apagar o save", "Preparar de novo", "Preparando",
            "Exportar pacote…", "Importar pacote…", "Instalar de um arquivo", "Pastas", "Pôr na tela inicial", "Tentar de novo", "Compartilhar relatório…", "Compartilhar relatório", "Compartilhar relatório da montagem", "Contar como ele roda…"));

    /** Whether the row does something rather than hold a setting */
    public static boolean action(String title) { return title != null && ACTIONS.contains(title.trim()); }

    /** What the row does, null for a row this table does not know */
    public static String of(String title) { return title == null ? null : ALL.get(title.trim()); }

    /** Every title with help, for the test */
    static java.util.Set<String> titles() { return ALL.keySet(); }
}
