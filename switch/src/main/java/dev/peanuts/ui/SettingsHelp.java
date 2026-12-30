package dev.peanuts.ui;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * What each row of Settings does and its app default, for the bottom screen's explanation of the row the focus is on (SettingsPage, BottomPanel's
 * explanation page). Keyed by the row's title as Settings builds it (SettingsSections has the same titles). The default is the words the row's value
 * shows on a fresh install; null for a row that opens a page or does something (Rescan, Share log), and for a default that depends on the device.
 * Plain Java, no Android: tests/test_settings_explain.py runs SettingsHelpJvmTest on it.
 */
public final class SettingsHelp {
    private SettingsHelp() {}

    /** A row's explanation and its default (null: none to name) */
    public static final class Help {
        public final String text, deflt;
        Help(String text, String deflt) { this.text = text; this.deflt = deflt; }
    }

    private static final Map<String, Help> ALL;

    private static void put(Map<String, Help> m, String title, String text, String deflt) { m.put(title, new Help(text, deflt)); }

    static {
        Map<String, Help> m = new HashMap<>();
        // Library
        put(m, "Pasta de jogos", "Uma pasta onde o app procura os seus jogos: arquivos NSP, NSZ, XCI e XCZ, arquivos .nup e pastas de cópia. Tudo o que estiver dentro aparece na tela inicial. Abra para tirar da lista; os arquivos ficam onde estão.", null);
        put(m, "Pasta de atualizações e DLC", "Uma pasta com atualizações e DLC em NSP ou NSZ, ligadas aos jogos pelo ID do título. Abra para tirar da lista; os arquivos ficam onde estão.", null);
        put(m, "Pasta de montagem", "Onde as montagens novas são gravadas, no aparelho ou num cartão SD. A primeira pasta é a padrão, e a página de um jogo pode escolher outra.", null);
        put(m, "Imagens do launcher", "A pasta onde o seu launcher, como ES-DE ou Cocoon, guarda as capas e imagens. Cada jogo pega a capa e o fundo dali, e Opções do jogo › Imagens ainda pode escolher outras. O app só lê a pasta.", null);
        put(m, "Pasta de saves", "Uma pasta só para os saves de todos os jogos, cada um numa pasta com o ID do título, para um app de sincronização como o Syncthing ou um editor de saves alcançar; eles ficam mesmo se o app for desinstalado. Ao definir, os seus saves são copiados para lá, e um jogo com saves diferentes nos dois lugares pergunta qual manter; nada é apagado. Um jogo com pasta de save própria fica com ela. Abra para escolher outra ou desligar.", null);
        put(m, "Pasta do launcher", "Uma pasta para launchers como o Cocoon. Cada jogo pronto ganha aqui um arquivo pequeno com o nome dele, que abre o jogo. O app mantém os arquivos em dia e só mexe nos próprios. Abra para desligar.", null);
        put(m, "Adicionar pasta", "Adiciona uma pasta de jogos, de atualizações e DLC, de montagens, de saves, de imagens do launcher ou para um launcher: pergunta o que há nela e abre o seletor. Adicione várias seguidas, no aparelho e no cartão SD.", null);
        put(m, "Pastas", "As pastas de um jogo: onde ficam os arquivos, o pacote e os saves. Com mais de um jogo, pergunta qual antes.", null);
        put(m, "Procurar de novo", "Lê as pastas de novo, para jogos que você colocou ou tirou com o app aberto.", null);
        put(m, "Ler NSP / XCI direto", "Monta e roda arquivos NSP e XCI direto, sem criar uma cópia .nup. Economiza gigabytes, mas os arquivos originais precisam ficar onde estão e as chaves precisam continuar no app. NSZ e XCZ ainda são importados para .nup.", "Desligado");
        put(m, "Liberar espaço", "Apaga a cópia original de um jogo já montado. O jogo continua rodando com o que foi montado. Guarde o original se ainda puder sair uma atualização: ela precisa dele.", null);
        put(m, "Armazenamento", "Acha sobras e arquivos antigos que o app não usa mais e apaga os que você marcar. Os saves nunca aparecem na lista.", null);
        put(m, "Jogado", "O tempo que você jogou cada jogo neste app, contado só enquanto o jogo roda. O de cada um fica na página dele.", null);
        put(m, "Só carregando", "Uma montagem nova só começa com o aparelho carregando. A que está em andamento continua se você tirar o carregador; a próxima espera por ele.", "Desligado");
        put(m, "Durante a noite", "Montagens novas só começam das 23:00 às 7:00. A que estiver em andamento às 7:00 continua; a próxima espera a noite. No Android 14 e mais novos, pergunta uma vez por Alarmes e lembretes, para começar na hora.", "Desligado");
        put(m, "Ignorar computadores", "Um computador conectado por adb pode mostrar na tela inicial o que está fazendo e os jogos que pode trazer. Ligado, o app ignora o que o computador escreve até você desligar. Comandos por adb continuam funcionando.", "Desligado");
        // Console
        put(m, "Chaves", "O prod.keys do seu console. O app precisa dele para ler os arquivos NSP e XCI e montar os jogos. As chaves ficam dentro do app.", null);
        put(m, "Firmware", "O firmware do seu console, de uma pasta ou de um .zip. O app pega dele as fontes e as peças dos Miis. As chaves precisam ser da mesma versão ou mais novas.", null);
        put(m, "Idioma do console", "O idioma e a região em que todos os jogos abrem. Depois de definido, o Padrão de cada jogo segue este idioma em vez do idioma do aparelho, e o Idioma do jogo ainda pode mudar isso num jogo só.", "Idioma do aparelho");
        put(m, "Hora do dia", "O relógio que o jogo vê, a partir da próxima abertura.", "O relógio do aparelho");
        // Graphics
        put(m, "Driver de vídeo", "O driver Vulkan com que os jogos rodam: o do próprio aparelho ou um que você instalou. Cada console e cada jogo podem ter o seu.", "Sistema");
        put(m, "Modo do console", "Na base desenha como na TV, até 1080p. Portátil desenha como na tela do próprio Switch, até 720p, que é mais leve. Sem definir, cada jogo usa o modo dele.", "O de cada jogo");
        put(m, "Resolução", "O tamanho em que os jogos com escolha própria são desenhados.", "1080p do aparelho");
        put(m, "Escala da resolução", "Desenha a imagem do jogo num múltiplo do tamanho que ele pede. Acima de 1x é mais nítido e exige mais da GPU, abaixo de 1x é mais leve. Vale a partir da próxima abertura.", "1x");
        put(m, "Ampliação", "Como a imagem do jogo é ampliada para a tela. FSR e SGSR também dão nitidez; os filtros simples só ampliam.", "SGSR 1");
        put(m, "Nitidez do FSR", "O quanto o FSR dá nitidez à imagem. Mais alto fica mais definido e pode mostrar bordas duras.", "Padrão");
        put(m, "Filtro CRT", "Desenha a imagem como numa TV de tubo: linhas, máscara, bordas escuras e, se quiser, a curva da tela. Cada jogo pode ter o seu, e o menu rápido muda na hora.", "Desligado");
        put(m, "Filtro CRT na tela de baixo", "Usa o mesmo filtro CRT também no app da segunda tela. Android 13 ou mais novo; não vale para a segunda tela ao lado do jogo.", "Desligado");
        put(m, "Resolução dinâmica", "Deixa o jogo desenhar menor nas cenas pesadas, para segurar a taxa de quadros.", "40%");
        put(m, "Limite de quadros", "A maior taxa de quadros dos jogos. Um limite menor economiza bateria e esquenta menos.", "60 fps");
        put(m, "Geração de quadros", "Desenha quadros entre os do próprio jogo, para um movimento mais suave com um pouco mais de atraso nos comandos. O ZeroFG já vem no app. O LSFG usa o seu próprio Lossless.dll.", "Desligado");
        put(m, "Opções da geração de quadros", "A taxa de quadros a alcançar, os quadros colocados para cada quadro do jogo e, no LSFG, o tamanho da análise do movimento. Escolher Lossless.dll também fica aqui.", "Fixo, 2x");
        put(m, "Usar os núcleos rápidos", "Mantém as partes mais pesadas do jogo fora dos núcleos pequenos do processador. Mais rápido e um pouco mais quente.", "Desligado");
        put(m, "Aprender shaders jogando", "Guarda os efeitos que um jogo usa enquanto você joga e deixa tudo pronto antes da próxima abertura. A partir da segunda vez, os objetos não aparecem mais atrasados. Cada jogo pode ter a sua escolha: aba Forja do menu do jogo.", "Ligado");
        put(m, "Painel", "Mostra a taxa de quadros e outros números sobre o jogo. Toque na linha para escolher o que aparece.", "Ligado");
        // Controls
        put(m, "Controles", "Cada jogador e o controle dele: mapa de botões, configuração, direcionais e vibração. Guardado para cada controle.", null);
        put(m, "Controle na tela", "Os botões de toque sobre o jogo: layout, quando aparecem, tamanho, opacidade e vibração.", null);
        put(m, "Controle: painel do jogo", "Como um controle abre os menus do jogo: apertando, o menu do jogo; segurando, o menu rápido. No toque, deslize da borda esquerda para o menu do jogo ou da direita para o menu rápido.", "Home, ou segurar − e +");
        put(m, "Botão do menu rápido", "Um botão seu que abre o menu rápido na hora durante o jogo. Home continua abrindo o menu do jogo e, segurando, o menu rápido.", "Não definido");
        // Screens
        put(m, "Tela de baixo", "Num aparelho com segunda tela: o jogo em que você está, com Jogar e a página dele, enquanto você usa o app. Desligado deixa essa tela com o Android.", "Ligado");
        put(m, "Jogos sem app de segunda tela", "O que a segunda tela mostra quando o jogo não tem app próprio: a tela do Android, os números do jogo ou a capa. A engrenagem na página dos números escolhe o que aparece e as proteções da tela OLED.", "Números");
        put(m, "Trocar as telas", "Abre os jogos na outra tela e o app da segunda tela nesta, para uma tela encaixada em cima. Vale na próxima abertura de um jogo.", "Desligado");
        put(m, "Igualar o brilho da tela principal", "A segunda tela acompanha o brilho da principal. Desligado deixa o brilho de cada tela com o Android. Vale na próxima abertura de um jogo.", "Desligado");
        put(m, "Segunda tela", "São páginas feitas para um jogo que aparecem enquanto você joga, como mapa, itens ou números: numa segunda tela, ao lado do jogo ou pelo menu do jogo. Instale, atualize ou tire aqui, também com um arquivo .dsmod.zip sem internet.", null);
        put(m, "Segunda tela ao lado do jogo", "Num aparelho de uma tela só, com um controle conectado, o jogo e o app da segunda tela dividem a tela. Organizar telas, no menu do jogo, muda o lugar e o tamanho. Sem controle, os botões de toque precisam da tela toda, então o jogo fica com ela.", "Desligado; ligado num portátil com botões próprios");
        put(m, "Segunda tela numa TV", "Enquanto você joga neste aparelho, uma TV ou monitor conectado mostra o app da segunda tela. Com Jogar na TV, o jogo vai para a TV e o app da segunda tela fica neste aparelho.", "Desligado");
        put(m, "TV e monitores", "O que uma TV ou monitor conectado mostra. Sistema deixa com o Android, como em qualquer app. Jogar na TV abre o jogo em tela cheia lá, e a tela de onde saiu fica preta.", "Sistema");
        put(m, "Giro da tela", "Se o jogo mantém a tela deitada (de qualquer lado ou de um lado fixo) ou acompanha o giro do aparelho.", "Deitada");
        put(m, "Organizar telas", "Onde a imagem do jogo fica quando sobram barras pretas: arraste para onde quiser. Guardado para cada formato de tela, para todos os jogos. No jogo, Organizar telas muda também o app da segunda tela.", "Centro");
        put(m, "Manter a tela ligada durante a preparação", "Mantém a tela ligada enquanto a tela inicial mostra um jogo sendo preparado. Alguns aparelhos param o trabalho quando a tela apaga.", "Ligado");
        // Users
        put(m, "Usuários", "Os usuários do console, cada um com os seus saves, e aquele com que os jogos abrem.", "Jogador");
        put(m, "Miis", "Faça os seus próprios Miis. Os jogos que pedem um Mii mostram esses.", null);
        put(m, "amiibo", "Deixa os jogos acharem os seus amiibo guardados no app, sem figura nem chaves. Desligado, o jogo não acha nenhum. A opção do próprio jogo vale mais. Vale a partir da próxima abertura.", "Desligado");
        put(m, "Fotos dos amiibo", "Ligado, baixa a foto de cada amiibo da AmiiboAPI no GitHub (raw.githubusercontent.com) quando uma página mostra, e guarda no aparelho. Desligado, o app não baixa nada para amiibo e mostra um cartão próprio.", "Desligado");
        // App
        put(m, "Visual da tela inicial", "Como a tela inicial mostra os jogos: Grade, Linha, Compacto, Carrossel ou Capas. O botão Visual também troca; segure para escolher.", "Grade");
        put(m, "Vibração ao toque", "A vibração ao toque do app. Sistema segue o Android, Desligado tira a do próprio app.", "Sistema");
        put(m, "Tema", "A aparência do app: o fundo e as cores, nas duas telas. Os jogos nunca mudam.", "Clássico");
        put(m, "Movimento", "As animações do app e os fundos em movimento. Sistema segue o Android, Reduzido deixa só transições e progresso.", "Sistema");
        put(m, "Sons", "Sons suaves a cada passo, escolha e ao Jogar, no app e nos menus do jogo. Mudo quando os sons de toque do Android estão desligados ou o aparelho está no silencioso.", "Desligado");
        put(m, "Pop-ups", "Mensagens curtas sobre o jogo e no app, como quando a segunda tela some ou volta. Desligado não mostra nenhuma.", "Ligado");
        put(m, "Lugar nos jogos", "Onde os avisos aparecem num jogo. Em cima descem da borda; embaixo, à esquerda ou à direita, entram pelo lado. Os curtos se empilham; um maior aparece sozinho. No app aparecem sempre em cima, no centro.", "Em cima, no centro");
        put(m, "Tempo dos avisos", "Quanto tempo um aviso fica na tela. Um alerta fica metade a mais. Com o TalkBack ligado, o tempo que a acessibilidade do Android pedir.", "3 segundos");
        put(m, "Tamanho dos avisos", "O tamanho do texto de um aviso, e com ele o aviso.", "Normal");
        put(m, "Avisos ao mesmo tempo", "Quantos avisos aparecem ao mesmo tempo. Os outros esperam a vez.", "Até quatro");
        put(m, "Som dos avisos", "O som suave dos menus quando chega um aviso. Só com Sons ligado.", "Ligado");
        put(m, "Aba Mods", "As abas Trapaças e Mods do menu rápido: as do jogo que está rodando, cada aba quando o jogo tem alguma. A página Mods e trapaças do jogo pode esconder só nele.", "Ligado");
        put(m, "Atualização do app", "Uma versão mais nova do app: o que ela traz. Jogos, montagens, saves, mods e ajustes ficam.", null);
        put(m, "Procurar atualizações", "Procura uma versão mais nova do app no GitHub.", null);
        put(m, "Atualizações beta", "Uma versão nova fica cerca de um dia como teste antes de ser definitiva. Ligado, o app já oferece nesse dia, marcada como beta.", null);
        put(m, "Novidades", "O que trouxe a versão do app que você tem.", null);
        put(m, "Kits de montagem", "Um kit de montagem é o que o app precisa saber de um jogo para montar: os ajustes, a lista de shaders e as correções. Os kits já vêm no app, e os novos chegam sem atualizar o app. Cada kit é assinado e conferido antes do uso. Um kit de arquivo sem assinatura pede a sua confirmação toda vez.", null);
        put(m, "Kits de mod", "Um kit de mod converte um mod inteiro, como o CTGP Deluxe, para a sua versão do jogo. O app já traz kits de mod. Com os downloads ligados, procura os mais novos, e um mod instalado só muda quando você atualiza em Mods e trapaças do jogo.", "Desligado");
        put(m, "Experiência suave", "O jogo abre e roda sem detalhes técnicos: a forja acendendo e a capa do jogo em vez de linhas de registro, e nenhum aviso de gráficos sobre o jogo. As partes aparecem abaixo quando está ligado. Os registros guardam todos os detalhes.", "Ligado");
        put(m, "Tela de abertura", "Parte da Experiência suave: a capa do jogo e a forja em vez de linhas de registro, até o jogo aparecer.", "Ligado");
        put(m, "Aviso de gráficos em preparação", "Parte da Experiência suave: nenhum aviso enquanto o jogo faz gráficos em segundo plano. Na primeira vez, partes da imagem podem faltar por um momento.", "Ligado");
        put(m, "Aviso do driver de vídeo", "Parte da Experiência suave: nenhum aviso quando o driver de vídeo deixa de desenhar partes da imagem.", "Ligado");
        put(m, "Tocar junto com o som de outros apps", "Desligado, abrir um jogo pausa a música ou o vídeo. Ligado, eles continuam junto com o jogo, também o vídeo em janela pequena, e uma ligação ainda pausa o som do jogo. Vale na próxima abertura.", "Desligado");
        // Help
        put(m, "Teste do aparelho", "Vê se este aparelho roda os seus jogos: Android, memória, acesso aos arquivos, a GPU e o driver dela, e o que cada jogo precisa.", null);
        put(m, "Autoteste de gráficos", "Desenha uma imagem de teste por alguns segundos, sem jogo, e diz se a GPU e o driver passaram.", null);
        put(m, "Tutorial", "Passo a passo de cada console: onde vai cada arquivo, montar, mods, saves e o que tentar quando algo falha.", null);
        put(m, "Compartilhar relatório", "Mostra o registro mais novo de uma partida ou de uma montagem, para relatar um problema.", null);
        put(m, "Send log", "Envia um relatório com o registro mais novo.", null);
        put(m, "Meus relatos", "Os seus relatos e as respostas.", null);
        put(m, "Report updates", "Confere os seus relatos uma vez por dia.", "Desligado");
        put(m, "peanuts-native.dev", "Liga este usuário a uma conta.", "Não ligado");
        // Developer
        put(m, "Avançado", "Todas as opções do motor, por área, com busca. Todas começam em Automático, que não muda nada.", "Automático");
        put(m, "Ajustes de teste", "Mostra nos ajustes do jogo as linhas feitas para testes: resolução avançada, Ampliação e Resolução dinâmica.", "Desligado");
        put(m, "Controle por ADB (depuração)", "Deixa comandos adb adicionarem jogos, iniciarem a preparação e instalarem drivers de vídeo. Ligue só enquanto usar o adb.", "Desligado");
        put(m, "Visão de desenvolvedor", "Mostra as mensagens que só interessam a quem testa e os nomes técnicos no menu do jogo. Desligado, elas vão só para o registro e o menu usa palavras simples.", null);
        ALL = Collections.unmodifiableMap(m);
    }

    /** The row's help, null for a row this table does not know */
    public static Help of(String title) { return title == null ? null : ALL.get(title); }

    /** Every title with help, for the test */
    static java.util.Set<String> titles() { return ALL.keySet(); }

    /** The line under a row's title on the explanation: its section, and for the game defaults whose a game can override, that they are for every game */
    public static String place(SettingsSections.Section s) {
        if (s == null) return "";
        return s.key.equals("graphics") || s.key.equals("controls") ? s.label + ", para todos os jogos" : s.label;
    }
}
