// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import app.forja.core.Pastas;
import dev.peanuts.app.R;
import dev.peanuts.ui.DriverActivity;
import dev.peanuts.ui.ForjaSwitch;
import dev.peanuts.ui.PUi;

/** O tutorial inteiro, dentro do app, por setores: cada setor tem os capítulos dele, e cada capítulo é uma lista curta de passos com o botão que leva à tela de que fala */
public final class Tutorial extends Activity {
    private static final String PARTE = "parte";

    /** A step: its title, its words, and an optional shortcut */
    private static final class Passo {
        final String titulo, texto, botao;
        final BiConsumer<Tutorial, View> faz;
        Passo(String titulo, String texto, String botao, BiConsumer<Tutorial, View> faz) { this.titulo = titulo; this.texto = texto; this.botao = botao; this.faz = faz; }
    }

    private static final class Capitulo {
        final String chave, grupo, icone, titulo, linha;
        final boolean numerado;
        final List<Passo> passos = new ArrayList<>();
        Capitulo(String chave, String grupo, String icone, String titulo, String linha, boolean numerado) {
            this.chave = chave; this.grupo = grupo; this.icone = icone; this.titulo = titulo; this.linha = linha; this.numerado = numerado;
        }
        Capitulo p(String titulo, String texto) { passos.add(new Passo(titulo, texto, null, null)); return this; }
        Capitulo p(String titulo, String texto, String botao, BiConsumer<Tutorial, View> faz) { passos.add(new Passo(titulo, texto, botao, faz)); return this; }
    }

    private static BiConsumer<Tutorial, View> pasta(java.io.File f) { return (t, v) -> Forja.abrePasta(t, f); }
    private static final BiConsumer<Tutorial, View> SISTEMA = (t, v) -> t.startActivity(new Intent(t, PaginaSistema.class)), SAVE = (t, v) -> t.startActivity(new Intent(t, PaginaSaves.class)), ACEITOS = (t, v) -> JogosAceitos.abre(t, null);

    /** Os setores, na ordem da página: chave, ícone, título, linha */
    private static final String[][] SETORES = {
            {"comecar", "download", "Começar", "Instalar, dar a permissão e conhecer as três pastas"},
            {"precisa", "key", "O que cada console precisa", "BIOS, chaves e firmware: quem pede e quem não pede"},
            {"jogos", "game", "Pôr jogos", "De cada console, do seu disco ou cartucho até o app"},
            {"extras", "dlc", "Atualizações, DLC, traduções e mods", "Soltar numa pasta só e ver em que jogo entrou", "Atualizações e mods"},
            {"saves", "saves", "Saves e jogar em dois aparelhos", "Guardar, copiar a pasta ou sincronizar sozinho", "Saves"},
            {"qualidade", "gauge", "Qualidade e desempenho", "Imagem melhor ou jogo mais liso, em cada jogo"},
            {"controles", "controller", "Controles e celular", "Controle, botões na tela, movimento e celular"},
            {"problemas", "question", "Resolver problemas", "Tela preta, jogo que não aparece, lentidão"}};
    private static final String COMECAR = "comecar", PRECISA = "precisa", JOGOS = "jogos", EXTRAS = "extras", SAVES = "saves", QUALIDADE = "qualidade", CONTROLES = "controles", PROBLEMAS = "problemas", SETOR = "setor:";
    private static final List<Capitulo> TUDO = new ArrayList<>();
    static {
        Pastas f = Forja.PASTAS;
        Capitulo c = novo("inicio", COMECAR, "download", "Instalar e dar as permissões", "O que o Android pergunta e por que dizer sim", true);
        c.p("Instale o APK", "Abra o arquivo do Forja no seu aparelho. Se o Android avisar que a fonte é desconhecida, toque em Configurações, permita e volte. Para atualizar, instale o APK novo por cima do antigo: jogos, chaves, firmware e saves ficam como estão. Não desinstale antes.");
        c.p("Ligue o acesso aos arquivos", "O app precisa ler a pasta Forja, onde ficam os seus jogos. Na tela que abrir, ligue Permitir acesso para gerenciar todos os arquivos.", "Abrir a permissão", (t, v) -> Forja.pedeAcesso(t));
        c.p("Aceite as notificações", "Elas mostram o progresso quando um jogo de Switch está sendo montado, mesmo com o app fechado.");
        c.p("Deixe o app trabalhar em segundo plano", "Nos aparelhos Samsung, abra Configurações, Bateria, Limites de uso em segundo plano, e deixe o Forja em Aplicativos que nunca são suspensos. Assim uma montagem longa não é interrompida.");
        c.p("Confira o espaço livre", "Um disco de PS2 ocupa até 8 GB. Um jogo de Switch montado ocupa mais ou menos o tamanho dele outra vez. Deixe pelo menos 20 GB livres.");

        c = novo("pastas", COMECAR, "folder", "As três pastas", "Sistema, Jogos e Saves, dentro da pasta Forja", false);
        c.p("Forja/Sistema", "Só o que faz os consoles ligarem: a BIOS do PS2, o prod.keys e o firmware do Switch. O Lossless.dll do programa Lossless Scaling, se você o comprou, também vai aqui. Pode soltar tudo junto: o app descobre o que é cada um.", "Abrir a pasta", pasta(f.sistema()));
        c.p("Forja/Jogos", "Todo o resto, de todos os consoles, junto: os jogos e também atualizações, DLC, patches, traduções, legendas, dublagens, mods e texturas. O app olha dentro de cada arquivo e descobre o console e o jogo.", "Abrir a pasta", pasta(f.tudo()));
        c.p("Forja/Saves", "Os saves de todos os jogos, com uma pasta para cada um e a data e a hora no nome de cada save. O app cuida dela. Para levar os saves a outro aparelho, copie esta pasta para lá.", "Abrir a pasta", pasta(f.saves()));
        c.p("Pode ter pastas dentro de Jogos", "Se quiser organizar, crie as pastas que preferir dentro de Forja/Jogos. O nome não importa. Jogos em BIN precisam do CUE junto, e o jogo de Wii U em pasta fica como está, com code, content e meta.");
        c.p("Jogos em outra pasta", "Se quiser deixar só alguns jogos em outro lugar, toque em Adicionar pasta de jogos, nos Ajustes de qualquer console. Ela também aceita tudo misturado, e o app não tira nada dela. Para usar o cartão SD, veja o próximo capítulo.");
        c.p("Quem já usava o Forja", "As pastas antigas, uma para cada console, vão sozinhas para Forja/Sistema, em Dados do app, e o que há nelas continua funcionando. Os jogos podem ir para Forja/Jogos: em Ajustes, toque em Avançado e em Levar os jogos para Forja/Jogos. O app mostra antes o que vai mudar de lugar, e nada é apagado.");
        c.p("A pasta Dados do app", "Fica dentro de Sistema e é do próprio app: a memória de cada console, os jogos de Switch montados e, já separado, o que é de cada jogo. Você não precisa mexer nela, e não a apague.");
        c.p("Copiar do computador", "Ligue o aparelho pelo cabo USB, toque na notificação de USB do Android e escolha Transferir arquivos. No computador, abra a memória interna e a pasta Forja.");

        c = novo("cartao", COMECAR, "storage", "Aparelho ou cartão SD", "Tudo no cartão, ou cada console num lugar", false);
        c.p("Onde o app salva", "Tudo fica na memória interna: saves, pontos de retorno, jogos de Switch montados, BIOS, chaves e downloads. Nada vai para o cartão SD sem você escolher, e em Ajustes, Aparelho ou cartão SD, o botão Salvar tudo na memória interna traz de volta o que estiver nele.");
        c.p("Os dois ao mesmo tempo", "O app abre os jogos da pasta Forja do aparelho e da pasta Forja do cartão SD, juntos na mesma lista. Um jogo que está nos dois lugares aparece uma vez só.");
        c.p("Tudo para o cartão, com um toque", "Em Ajustes, Aparelho ou cartão SD, toque em Passar tudo para o cartão SD. O app cria as pastas no cartão, mostra antes o que vai, copia e confere. Vão os jogos, os saves, a BIOS, as chaves e os jogos de Switch montados.", "Abrir agora", (t, v) -> t.startActivity(new Intent(t, PaginaLugar.class)));
        c.p("Se parar no meio", "Pode ser o app fechado, a bateria que acabou ou o cartão que saiu: ao abrir o Forja, a passagem continua de onde parou, também no meio de um arquivo grande. Um jogo só ganha o lugar novo depois de inteiro e conferido, e o de antes continua funcionando. Com a tela apagada ela segue. Se foi você que cancelou, toque em Continuar, na tela inicial.");
        c.p("Ou um console por vez", "Na mesma página, cada console tem dois botões: Aparelho e Cartão SD. Toque no lugar que quer e pronto. Sistema e Saves têm uma linha só para eles.");
        c.p("Só as pastas", "Toque em Só criar as pastas no cartão para copiar os jogos você mesmo, pelo gerenciador de arquivos ou pelo computador. Eles vão em Forja/Jogos, no cartão.");
        c.p("Ter o espaço de volta", "Depois de passar, o app pergunta se você quer apagar as cópias que ficaram. Ele só apaga o que está igual no outro lugar. Para decidir depois, toque em Avançado e em Liberar espaço.");
        c.p("Saves diferentes nos dois lugares", "Vale o mais recente, e os dois ficam guardados.");
        c.p("O que fica no aparelho", "Só o app, os ajustes, as capas e os sombreadores prontos do Wii e do GameCube, que ele lê o tempo todo.");
        c.p("Se o cartão sair ou falhar", "Os jogos dele somem da lista e voltam com ele. Os saves de Switch que estavam nele voltam sozinhos para a memória interna, com o mais recente de cada jogo. Se a pasta Forja inteira está no cartão, toque em Usar a memória interna, na tela inicial. Quando o cartão volta, os saves mais novos dele entram sozinhos. Um cartão com defeito, ou que não aceita gravar, para a cópia: o app diz o motivo e nada muda. Não tire o cartão com um jogo aberto.");
        c.p("Voltar para o aparelho", "Na mesma página, toque em Trazer tudo para o aparelho.");

        c = novo("bios", PRECISA, "memory", "A BIOS do PS2", "Tirada do seu console, uma vez só", true);
        c.p("O que é", "A BIOS é o programa que liga o PlayStation 2. Sem ela nenhum jogo abre. O Forja não traz uma: ela pertence à Sony, e a sua sai do seu próprio console.");
        c.p("Tire a BIOS do seu PS2", "O console precisa abrir programas caseiros, por exemplo com um cartão de memória FreeMcBoot. Copie o programa biosdrain para um pendrive, ligue o pendrive no PS2, abra o biosdrain pelo menu do FreeMcBoot e espere terminar. Ele grava os arquivos da BIOS no pendrive.");
        c.p("Copie para o aparelho", "O arquivo principal termina em .bin e tem 4 MB. Coloque em Forja/Sistema. Se houver arquivos com o mesmo nome e outro final, como .nvm e .mec, copie junto.", "Abrir a pasta", pasta(f.sistema()));
        c.p("Confira", "Abra BIOS, chaves e firmware e toque em Conferir. A linha da BIOS mostra a região e a data quando deu certo. Se houver mais de uma, toque nela para escolher.", "Conferir agora", SISTEMA);

        c = novo("chaves", PRECISA, "key", "As chaves e o firmware do Switch", "Tirados do seu Switch, na versão certa", true);
        c.p("O que são", "As chaves, no arquivo prod.keys, abrem os arquivos do Switch. O firmware é o sistema do console: o app usa dele as letras, os Miis e outras peças. Os dois são da Nintendo e únicos do seu console, por isso o Forja não traz.");
        c.p("O que o console precisa", "Um Switch que abra programas caseiros, com o Hekate e o Atmosphère. Os primeiros modelos, vendidos até meados de 2018, conseguem isso sem abrir o aparelho. Mudar o console tem riscos, como perder a garantia ou o acesso aos serviços online.");
        c.p("Tire as chaves", "No menu Payloads do Hekate, abra o Lockpick_RCM e escolha extrair as chaves da SysNAND, ou da EmuMMC se for ela que você usa. O arquivo sai no cartão SD, em switch/prod.keys.");
        c.p("Tire o firmware", "No menu Payloads do Hekate, abra o TegraExplorer e rode o script FirmwareDump. Ele cria no cartão SD uma pasta com muitos arquivos .nca.");
        c.p("A regra das versões", "As chaves precisam ser da mesma versão do firmware ou mais novas. Um firmware 23 com chaves do 22 não abre. Se o console foi atualizado, tire os dois de novo, no mesmo dia.");
        c.p("Copie para o aparelho", "Coloque o prod.keys e o firmware em Forja/Sistema. O firmware pode ser a pasta, um .zip dela ou os arquivos soltos. Uma cópia basta.", "Abrir a pasta", pasta(f.sistema()));
        c.p("Confira", "Toque em Conferir. Verde é pronto. Se algo for recusado, a tela diz o motivo e o que fazer.", "Conferir agora", SISTEMA);

        c = novo("jogos", JOGOS, "folder_games", "Como pôr qualquer jogo", "O mesmo jeito para todos os consoles", true);
        c.p("Copie para Forja/Jogos", "Ponha o arquivo do jogo em Forja/Jogos, solto ou numa pasta sua. Não precisa separar por console nem mudar o nome.", "Abrir a pasta", pasta(f.tudo()));
        c.p("Abra o Forja", "O jogo aparece sozinho na aba do console dele, com o nome e a capa. Se não aparecer, toque em Atualizar, na tela inicial.");
        c.p("Toque nele e em Jogar", "No Switch, antes de jogar o app precisa montar o jogo, uma vez só. Veja o capítulo Montar o jogo.");
        c.p("Que arquivos valem", "PS2: ISO, BIN com CUE, CHD, CSO, ZSO, GZ, IMG, MDF, NRG, ELF e M3U. Switch: NSP, NSZ, XCI, XCZ, NUP ou a pasta do jogo. Wii U: WUA, WUHB, RPX, WUX, WUD ou a pasta com code, content e meta. GameCube: ISO, GCM, RVZ, WIA, GCZ, CISO e TGC. Wii: os mesmos, WBFS e WAD. Super Nintendo: SFC, SMC, FIG e SWC. Nintendo 64: Z64, N64 e V64. Os dos dois últimos também em ZIP, 7Z e GZ.");

        c = novo("ps2_jogos", JOGOS, "cartridge", "Pôr jogos de PS2", "Dos seus discos para o aparelho", true);
        c.p("Copie o disco no computador", "Coloque o disco de PS2 em um leitor de DVD e crie uma imagem ISO com um programa gravador, como o ImgBurn, na opção de criar imagem a partir do disco.");
        c.p("Diminua, se quiser", "O programa chdman, que faz parte do MAME, transforma a ISO em CHD, que ocupa bem menos espaço e roda igual.");
        c.p("Copie para a pasta", "Coloque em Forja/Jogos. Jogos em BIN precisam do CUE junto. Jogos de mais de um disco podem ter um arquivo M3U com o nome de cada disco, um por linha.", "Abrir a pasta", pasta(f.tudo()));
        c.p("Procure e jogue", "Na tela inicial, na aba PS2, o jogo aparece sozinho, com a capa. Se não aparecer, toque em Atualizar. Toque nele e em Jogar.");
        c.p("Ajuste só um jogo", "Na página do jogo ficam Imagem, Desempenho, Som e Controle, que valem só para ele. Se um jogo pesar, abaixe a Resolução. Se sobrar força, aumente.");

        c = novo("switch_jogos", JOGOS, "game", "Pôr jogos de Switch", "Dos seus cartuchos e compras", true);
        c.p("Copie do seu console", "Com o programa caseiro nxdumptool, copie o cartucho em XCI ou o jogo baixado em NSP para o cartão SD. O mesmo programa copia as atualizações e as DLC.");
        c.p("Formatos aceitos", "NSP, NSZ, XCI, XCZ e NUP. Também vale a pasta do jogo já aberta.");
        c.p("Copie para a pasta", "O jogo, a atualização e a DLC vão juntos em Forja/Jogos.", "Abrir a pasta", pasta(f.tudo()));
        c.p("Procure", "Volte para a tela inicial, aba Switch. O jogo aparece sozinho. Se não aparecer, toque em Atualizar.");
        c.p("Veja se o jogo está na lista", "No Switch, o Forja transforma cada jogo em um programa para o seu aparelho, e isso precisa de um kit feito para ele. A lista mostra os jogos e as versões.", "Ver a lista", ACEITOS);

        c = novo("versoes", JOGOS, "update", "Atualizações, DLC e versões", "Que versão cada jogo aceita", false);
        c.p("Por que a versão importa", "Cada kit é feito para versões exatas do jogo. Se o seu jogo está em outra versão, o botão Montar fica apagado e a tela diz qual versão falta. A lista de todos os jogos, com busca pelo nome, fica também na aba Switch da tela inicial.", "Jogos de Switch aceitos", ACEITOS);
        c.p("Onde pôr a atualização", "Copie a atualização do seu console com o nxdumptool e coloque em Forja/Jogos, junto do jogo. Não é preciso instalar: o app junta a base e a atualização ao montar.", "Abrir a pasta", pasta(f.tudo()));
        c.p("DLC", "Coloque em Forja/Jogos antes de montar. Se puser depois, monte de novo para ela entrar.");
        c.p("Kits novos", "Os kits já vêm no app e funcionam sem internet. Com internet, o app procura os mais novos sozinho e confere a assinatura de cada um. Você pode desligar isso em Ajustes, Avançado, App, Kits de montagem.");

        c = novo("montar", JOGOS, "build", "Montar o jogo", "Uma vez por jogo, e depois é só jogar", true);
        c.p("Toque em Montar", "Abra o jogo na tela inicial e toque em Montar. É preciso ter antes as chaves, o firmware e a versão certa do jogo. Se faltar algo, a própria tela diz o quê.");
        c.p("Espere a forja", "O app importa o jogo, converte o código e prepara os gráficos. Pode levar de alguns minutos a mais de uma hora, conforme o jogo. Você pode usar outros apps, mas deixe o carregador ligado: abaixo de 20% de bateria a montagem para e espera.");
        c.p("Se parar", "Nada se perde. Toque em Retomar e ela continua de onde estava.");
        c.p("O driver de vídeo", "Em aparelhos com GPU Xclipse, como o Galaxy S26 FE, o driver da Samsung deixa a tela preta. O app oferece um driver próprio, que ainda é experimental: aceite para ver a imagem e salve seus outros trabalhos antes. Em aparelhos com GPU Adreno, como o Galaxy Tab S9, o driver do próprio aparelho já serve para muitos jogos. Se a imagem falhar, troque pelo Turnip na tela do driver, em Baixar. Dá para voltar ao driver do sistema com um toque.", "Escolher o driver", (t, v) -> DriverActivity.open(t));
        c.p("Jogue", "O botão vira Jogar. Montar de novo só é preciso quando você muda a versão ou a DLC do jogo.");
        c.p("Depois, pode tirar o original", "O jogo montado roda sozinho, sem o XCI ou o NSP. Quando já dá para tirar, a página do jogo diz: segure o dedo na capa para abri-la. Apague por ali, ou mova o arquivo para o computador ou para a nuvem. Guarde uma cópia: uma atualização futura precisa dele. Para atualizar, ponha o original de volta em Forja/Jogos com a atualização e monte de novo; o jogo e os saves continuam os mesmos.");
        c.p("Ou ficar só com o original", "Antes de montar, a página pergunta o que fica. Em Só o original, o app não faz a cópia e gasta menos espaço, mas esse arquivo precisa continuar onde está.");
        c.p("Se desinstalar o app", "A parte preparada para o seu aparelho sai junto com ele. A cópia montada continua em Forja/Sistema, e basta tocar em Montar outra vez, sem o original.");

        c = novo("snes_jogos", JOGOS, "cartridge", "Pôr jogos de Super Nintendo", "Dos seus cartuchos para o aparelho", true);
        c.p("Copie o cartucho", "Um leitor de cartuchos ligado ao computador por USB copia o jogo e o save. Há um de projeto aberto, o Cartridge Reader do sanni, que lê Super Nintendo e Nintendo 64.");
        c.p("Copie para a pasta", "Coloque em Forja/Jogos. Vale qualquer formato, solto ou em ZIP, 7Z e GZ. Não precisa de BIOS.", "Abrir a pasta", pasta(f.tudo()));
        c.p("Procure e jogue", "Na tela inicial, na aba SNES, toque em Procurar. O app olha dentro do arquivo, descobre o jogo e põe a capa. Toque nele e em Jogar.");
        c.p("Escolha a proporção da tela", "Durante o jogo, toque em Voltar do Android e em Proporção da tela. Dá para usar o formato da TV, esticar, preencher a tela ou pôr do seu jeito. Tela larga de verdade mostra mais do cenário nas laterais, e em alguns jogos falha nas bordas.");
        c.p("Tradução, dublagem ou patch", "Coloque o arquivo IPS, BPS ou xdelta em Forja/Jogos, com o nome do jogo no nome dele. Na página do jogo aparece Versão, onde você escolhe o que o botão Jogar abre. O seu arquivo original não muda.", "Abrir a pasta", pasta(f.tudo()));

        c = novo("n64_jogos", JOGOS, "cartridge", "Pôr jogos de Nintendo 64", "Dos seus cartuchos para o aparelho", true);
        c.p("Copie o cartucho", "Um leitor de cartuchos ligado ao computador por USB copia o jogo e o save. O Cartridge Reader do sanni, de projeto aberto, lê os de Nintendo 64.");
        c.p("Copie para a pasta", "Coloque em Forja/Jogos. Z64, N64 e V64 são o mesmo jogo gravado em ordens diferentes, e o app aceita os três, soltos ou em ZIP, 7Z e GZ. Não precisa de BIOS.", "Abrir a pasta", pasta(f.tudo()));
        c.p("Procure e jogue", "Na tela inicial, na aba N64, toque em Procurar. O jogo aparece com a capa. Toque nele e em Jogar.");
        c.p("Deixe a qualidade no Automático", "O app mede o jogo e escolhe a resolução. Para escolher você mesmo, abra a página do jogo e toque em Qualidade.");
        c.p("Texturas em alta", "Um pacote feito para o jogo, em HTS, HTC ou uma pasta com imagens, vai em Forja/Jogos. Ele entra na próxima vez que o jogo abrir.", "Abrir a pasta", pasta(f.tudo()));

        c = novo("wiiu_jogos", JOGOS, "game", "Pôr jogos de Wii U", "Dos seus discos e compras para o aparelho", true);
        c.p("Ainda é experimental", "O jogo de Wii U pode fechar sozinho no meio. Isso não afeta os outros consoles nem os saves já guardados. Salve também dentro do jogo, de vez em quando.");
        c.p("O que o console precisa", "Um Wii U que abra programas caseiros, com o Aroma ou o Tiramisu. Mudar o console tem riscos.");
        c.p("Copie o jogo", "No Wii U, abra o programa caseiro Dumpling e escolha o disco ou o jogo baixado. Ele grava no cartão SD uma pasta com code, content e meta. Copiado assim, o jogo já sai aberto e não precisa de chave nenhuma. O Dumpling copia também as atualizações, os DLC e os saves.");
        c.p("Copie para a pasta", "Coloque a pasta do jogo em Forja/Jogos. Vale também o arquivo WUA, que junta o jogo, a atualização e o DLC num só.", "Abrir a pasta", pasta(f.tudo()));
        c.p("Discos em WUD ou WUX", "Esses continuam fechados, e cada um abre com a chave do próprio disco. Escreva a sua num arquivo keys.txt e coloque em Forja/Sistema. Se puder, copie o jogo de novo com o Dumpling, que dispensa a chave.", "Abrir a pasta", pasta(f.sistema()));
        c.p("Atualização e DLC", "Coloque as pastas da atualização e do DLC em Forja/Jogos, ao lado do jogo. O app reconhece pelo código e junta tudo ao abrir.", "Abrir a pasta", pasta(f.tudo()));
        c.p("Procure e jogue", "Na tela inicial, na aba Wii U, toque em Procurar, abra o jogo e toque em Jogar. Na primeira vez, ele para um pouco enquanto prepara os efeitos de vídeo. Depois fica mais liso.");
        c.p("Se estiver lento", "Na página do jogo, toque em Qualidade e escolha Fluido. O Wii U é o console mais pesado daqui depois do Switch.");

        c = novo("gamecube_jogos", JOGOS, "cartridge", "Pôr jogos de GameCube", "Dos seus discos para o aparelho", true);
        c.p("O que o console precisa", "Um Wii que leia discos de GameCube e abra programas caseiros, pelo Homebrew Channel. Os primeiros modelos de Wii, com as entradas de controle de GameCube em cima, leem os dois. Mudar o console tem riscos.");
        c.p("Copie o disco", "No Wii, abra o programa caseiro CleanRip, ponha o disco e escolha o pendrive ou o cartão SD. Ele grava o disco inteiro, em pedaços se o cartão for FAT32. Junte os pedaços no computador, como o próprio programa explica.");
        c.p("Diminua, se quiser", "O programa Dolphin, no computador, converte o ISO em RVZ, que ocupa bem menos espaço e roda igual.");
        c.p("Copie para a pasta", "Coloque em Forja/Jogos. Vale ISO, GCM, RVZ, WIA, GCZ, CISO e TGC. Não precisa de BIOS.", "Abrir a pasta", pasta(f.tudo()));
        c.p("Procure e jogue", "Na tela inicial, na aba GameCube, o jogo aparece sozinho, com a capa. Se não aparecer, toque em Atualizar. Toque nele e em Jogar.");
        c.p("Jogos de dois discos", "Copie os dois para a mesma pasta. A lista mostra um jogo só, e o app troca o disco quando o jogo pede.");
        c.p("O save de cada jogo", "Cada jogo tem o cartão de memória dele, na pasta Saves. Nenhum cartão fica cheio por causa de outro jogo.");

        c = novo("wii_jogos", JOGOS, "game", "Pôr jogos de Wii", "Dos seus discos para o aparelho", true);
        c.p("Copie o disco", "Num Wii que abra programas caseiros, pelo Homebrew Channel, o CleanRip grava o disco num pendrive ou cartão SD. Mudar o console tem riscos.");
        c.p("Diminua, se quiser", "Um disco de Wii tem 4,7 GB. O programa Dolphin, no computador, converte o ISO em RVZ, que costuma ficar bem menor e roda igual.");
        c.p("Copie para a pasta", "Coloque em Forja/Jogos. Vale ISO, WBFS, RVZ, WIA, GCZ, CISO e WAD. Não precisa de chaves nem de firmware.", "Abrir a pasta", pasta(f.tudo()));
        c.p("Procure e jogue", "Na tela inicial, na aba Wii, o jogo aparece sozinho, com a capa. Toque nele e em Jogar.");
        c.p("O ponteiro", "Toque na tela onde você quer apontar. Com um controle ligado, o analógico direito move o ponteiro. Em Controle, na página do jogo, dá para trocar pelo movimento do aparelho.");
        c.p("O movimento", "O app usa o giroscópio do controle, quando ele tem um, ou o do próprio aparelho. Assim, balançar o que está na sua mão balança o Wii Remote.");
        c.p("Se o jogo pedir outro controle", "O app escolhe entre Wii Remote com Nunchuk, só o Wii Remote, deitado ou Classic Controller. Se o jogo pedir para ligar ou tirar o Nunchuk, toque no botão Nunchuk, embaixo, ou no menu do jogo. Para mudar de vez, abra a página do jogo, Controle, Controle do Wii.");

        c = novo("extras", EXTRAS, "dlc", "Tudo numa pasta só", "Atualização, DLC, patch, tradução, dublagem, mod e textura", true);
        c.p("Solte em Forja/Jogos", "Ponha tudo na mesma pasta dos jogos, solto, em pasta ou em ZIP. Não precisa dizer de que jogo é.", "Abrir a pasta", pasta(f.tudo()));
        c.p("Volte ao Forja", "O app descobre o jogo de cada arquivo e o guarda na parte certa. Com o botão Atualizar, na tela inicial, ele mostra o que entrou, em que jogo, e o que não entrou, com o motivo.");
        c.p("Como ele descobre", "Pelo código do jogo dentro do arquivo ou no nome, pelo jogo a que o patch diz pertencer, ou pelo nome inteiro do jogo no nome do arquivo.");
        c.p("Quando ele pergunta", "Alguns arquivos não dizem de que jogo são, como muitos patches IPS. E às vezes há o mesmo jogo em dois consoles ou em duas regiões. Aí aparece um cartão na tela inicial: toque nele e escolha o jogo. Nada é posto num jogo por palpite.");
        c.p("Ajude pelo nome", "Um arquivo chamado God of War II PT-BR.xdelta entra sozinho. Um chamado patch.xdelta precisa da sua resposta. Se você tem o jogo em dois consoles, escreva o console no nome.");
        c.p("Nada seu é apagado", "O que não serve fica onde você pôs. Um ZIP aberto continua guardado.");

        c = novo("mods", EXTRAS, "mods", "Mods, trapaças e texturas", "Que formatos valem em cada console", false);
        c.p("PS2: mods e trapaças", "Arquivos .pnach. Eles entram ligados na próxima vez que o jogo abrir. Tela larga, 60 quadros e outros códigos prontos ficam em Patches e trapaças, na página do jogo.", "Abrir a pasta", pasta(f.tudo()));
        c.p("PS2: texturas", "Pacotes em .zip ou em pasta, com imagens PNG ou DDS. O app instala e não deixa duas cópias, para não ocupar o dobro.");
        c.p("Switch: mods", "Uma pasta ou um .zip. Dentro dele deve haver uma pasta romfs ou exefs, ou o caminho atmosphere/contents com o código do jogo. O app instala sozinho quando relê os jogos, e o mod vale na próxima vez que o jogo abrir.", "Abrir a pasta", pasta(f.tudo()));
        c.p("GameCube e Wii: mods", "A pasta do mod, solta ou em ZIP. Dentro dela há uma pasta riivolution. Depois, em Versão, na página do jogo, escolha o mod e o que ligar nele. O seu disco não muda.", "Abrir a pasta", pasta(f.tudo()));
        c.p("GameCube e Wii: códigos e texturas", "Trapaças e correções, na página do jogo, mostra os códigos dele. Um pacote de texturas feito para o Dolphin, em PNG ou DDS, liga sozinho.");
        c.p("Switch: ligar e desligar", "Na página do jogo, em Mods e trapaças, você vê o que foi instalado, liga, desliga e adiciona trapaças. Um mod feito para outra versão do jogo pode travar: desligue e teste de novo.");

        c = novo("traducoes", EXTRAS, "language", "Traduções e dublagem", "Jogar em português", false);
        c.p("PS2: disco já traduzido", "Coloque a ISO traduzida em Forja/Jogos, ao lado da original, com Traduzido ou Dublado no nome. As duas viram um jogo só: na página dele, em Versão, você escolhe qual abrir.", "Abrir a pasta", pasta(f.tudo()));
        c.p("PS2: patch", "Patches xdelta, IPS, BPS ou PPF também vão em Forja/Jogos. O app cria a versão traduzida na primeira vez, sem mudar o seu disco original. O patch precisa ser da mesma região e versão do seu disco.");
        c.p("Switch", "Traduções e dublagens de Switch são feitas como mods. Coloque a pasta ou o .zip em Forja/Jogos.", "Abrir a pasta", pasta(f.tudo()));
        c.p("GameCube e Wii", "O jogo já traduzido, a pasta da tradução com riivolution dentro, ou um patch IPS, BPS ou xdelta quando o seu jogo está em ISO. Tudo em Forja/Jogos, e a escolha é em Versão, na página do jogo.", "Abrir a pasta", pasta(f.tudo()));
        c.p("Idioma do próprio jogo", "Muitos jogos de Switch já têm português. Veja em Opções do jogo, Idioma do jogo.");

        c = novo("saves", SAVES, "saves", "Como o app guarda os saves", "Todos, de todos os consoles, sem perder nenhum", false);
        c.p("Salve no jogo e feche", "Salve como faria no console e feche o jogo. Ao voltar para o Forja, o save entra sozinho em Forja/Saves, na pasta com o nome do jogo, com a data, a hora e o aparelho no nome.", "Abrir a pasta", pasta(f.saves()));
        c.p("Vale para todos os consoles", "PS2, Switch, Wii U, Wii, GameCube, Nintendo 64 e Super Nintendo.");
        c.p("Voltar a um save antigo", "Nenhum save é apagado sozinho. Em Saves, toque no jogo e escolha a data para a qual quer voltar.", "Abrir Saves", SAVE);
        c.p("Volta no ponto exato", "No PS2, no Super Nintendo, no Nintendo 64, no GameCube, no Wii e no Wii U, o app guarda o ponto do jogo ao sair, ao trocar de app e de tempo em tempo, e Continuar volta nele. Salve também dentro do jogo: esse save abre em qualquer aparelho.");
        c.p("Switch: pausado no aparelho", "Ao sair com o botão Início, o jogo de Switch fica pausado e Continuar volta ao mesmo ponto. Se você fechar o jogo ou reiniciar o aparelho, ele abre pelo save do jogo.");
        c.p("Trazer um save de outro emulador", "No PS2, use Cartões de memória para importar. No Switch, abra a página do jogo, Saves, Importar save. O save precisa ser da mesma região do jogo.");

        c = novo("saves_pasta", SAVES, "folder", "Copiar a pasta Saves", "De um aparelho para o outro, por cabo ou por outro app", true);
        c.p("Feche o jogo e abra o Forja", "No aparelho em que você jogou, volte para a tela inicial do Forja e espere uns segundos: é aí que o último save entra na pasta.");
        c.p("Copie Forja/Saves para o outro", "Copie a pasta inteira para dentro da pasta Forja do outro aparelho. Se ele perguntar, escolha juntar. Pode copiar por cima: cada save tem um nome só dele, e nenhum apaga outro.", "Abrir a pasta", pasta(f.saves()));
        c.p("Abra o Forja no outro", "O app descobre de que jogo é cada save e põe o mais recente em cada jogo que está ali. Saves de um jogo que não está no aparelho ficam guardados até você pôr o jogo.");
        c.p("Quem é mais novo", "Vale a data e a hora gravadas no save, e não a do arquivo. Se um dos aparelhos está com a hora errada e não dá para ter certeza, o app guarda os dois e pergunta de qual continuar.");
        c.p("Tenha a mesma versão do Forja nos dois", "O save feito dentro do jogo passa entre versões diferentes. O ponto exato só abre na mesma versão do motor do console: quando ela muda, o jogo continua pelo save dele e o app avisa.");

        c = novo("saves_sync", SAVES, "sync", "Sincronizar com a conta Google", "Escolha a conta uma vez em cada aparelho, e jogue em qualquer um", true);
        c.p("Abra Saves e toque em Conta Google", "Escolha a sua conta na lista do aparelho. Não precisa criar pasta nem arquivo.", "Ligar agora", SAVE);
        c.p("Toque em Permitir", "O Google mostra o que o Forja pede: guardar os próprios dados no seu Drive. Eles ficam numa área que só o Forja abre e que não aparece entre os seus arquivos. O app não vê a sua senha nem os seus outros arquivos.");
        c.p("Faça o mesmo nos outros aparelhos", "Use a mesma conta. Pode ligar quantos quiser.");
        c.p("Depois é só jogar", "Cada vez que você abre o Forja, ele busca os saves dos outros aparelhos. Cada vez que fecha um jogo e volta para o Forja, ele envia o seu. Antes de trocar de aparelho, espere a página Saves dizer que enviou.");
        c.p("Continuar de onde parou", "O ponto exato do PS2, do Super Nintendo, do Nintendo 64, do GameCube e do Wii vai junto: no outro aparelho, toque em Continuar. O do Wii U é muito grande e só vai se você ligar Levar o ponto exato, nas opções do jogo. No Switch vai o save do jogo.");
        c.p("O que é enviado", "Só os saves. BIOS, chaves, firmware e jogos não saem do aparelho.");
        c.p("Se aparecer um erro", "A página Saves diz o motivo. Os saves deste aparelho continuam guardados, e o app tenta de novo na próxima vez que abrir.");
        c.p("Desligar", "Em Saves, toque em Conta Google e em Desligar. Os saves continuam no aparelho e na conta.", "Abrir Saves", SAVE);
        c.p("Sem usar a conta", "Sincronizar sozinho, em Saves, faz o mesmo por um arquivo ou uma pasta que os seus aparelhos veem. No primeiro, crie o arquivo. Nos outros, escolha esse mesmo arquivo.");
        c.p("Sem internet: um arquivo só", "Em Saves, Criar arquivo de saves junta tudo num arquivo savesforja. Mande para o outro aparelho e abra o Forja lá: ele acha o arquivo em Download, sem descompactar.", "Abrir Saves", SAVE);

        c = novo("qualidade", QUALIDADE, "gauge", "Imagem ou velocidade", "O app escolhe sozinho, e você pode mudar em cada jogo", false);
        c.p("Deixe no Automático", "O app mede o jogo e escolhe a imagem que o seu aparelho aguenta. É o recomendado para começar.");
        c.p("Escolha você mesmo", "Na página do jogo, toque em Qualidade. Economia gasta menos bateria, Fluido busca mais quadros, Bonito e Máximo deixam a imagem mais nítida, e Avançado abre cada ajuste. A escolha vale só para aquele jogo.");
        c.p("Se o jogo está lento", "Tente Fluido, feche os outros apps e tire o aparelho do sol: quente, ele fica mais lento. Em aparelhos Samsung, ligue o modo de desempenho nas Configurações.");
        c.p("Tamanho da imagem na tela", "Durante o jogo, abra o menu e toque em Proporção da tela: formato da TV, esticada, tela cheia ou do seu jeito.");
        c.p("Velocidade do jogo", "No Super Nintendo e no Nintendo 64, a página do jogo e o menu dentro dele têm Velocidade do jogo, de metade a 4 vezes. O som acompanha.");
        c.p("Ajustes de um console inteiro", "Em Ajustes, toque em Imagem e som de cada console. Eles valem para os jogos em que você não escolheu outra coisa.", "Ajustes do PS2", (t, v) -> t.startActivity(new Intent(t, AjustesPs2.class)));
        c.p("O driver de vídeo do Switch", "Quando a imagem de um jogo de Switch falha, trocar o driver costuma resolver. Dá para voltar ao do sistema com um toque.", "Escolher o driver", (t, v) -> DriverActivity.open(t));

        c = novo("controles", CONTROLES, "controller", "Controles", "Na tela, por Bluetooth, por cabo ou com o celular", false);
        c.p("Ligue e jogue", "Ligue o controle no Android, por Bluetooth ou por cabo. Ele já funciona em todos os consoles, com os botões no lugar.");
        c.p("Vários controles", "Cada um é um jogador, na ordem em que foram ligados, mesmo que sejam iguais. Se um desligar no meio do jogo, ligue de novo: ele volta para o mesmo jogador. Quantos jogam juntos depende do jogo.");
        c.p("Mudar a ordem ou um botão", "Em Ajustes, Controles, aperte um botão para ver qual controle é qual. Toque nele para mudar o jogador ou corrigir um botão errado. A correção vale para aquele controle em todos os consoles.", "Abrir Controles", (t, v) -> t.startActivity(new Intent(t, PaginaControles.class)));
        c.p("Três ou quatro no PS2", "Ligue todos os controles antes de abrir o jogo. O app põe sozinho o adaptador de quatro jogadores do PS2, e só os jogos feitos para ele aceitam mais de dois.");
        c.p("Botões na tela", "Aparecem quando não há controle. Tamanho, lugar e transparência mudam no menu dentro do jogo.");
        c.p("Menu dentro do jogo", "Deslize a partir da borda da tela ou use Voltar do Android. Dali você salva, muda ajustes e sai.");
        c.p("Movimento no Wii", "O app usa o giroscópio do controle, ou o do próprio aparelho. Para apontar, toque na tela ou use o analógico direito.");
        c.p("Celular como controle", "Em todos os consoles. Nos jogos de Wii e nos de movimento de Wii U e de Switch, o celular vira o Wii Remote ou o Joy-Con, com giroscópio e botões na tela. Nos outros ele fica deitado, com os botões do console: PS2, Super Nintendo, Nintendo 64, GameCube, o GamePad do Wii U ou um controle completo de Switch. Instale o Forja Controle no celular: ele fica na mesma página de onde se baixa o Forja, no GitHub. Ou use o próprio Forja dele, em Ajustes, Controles, Usar este aparelho como controle. Com o jogo aberto no tablet, abra o menu do jogo e toque em Celular como controle. Não precisa fechar o jogo, e a mesma opção está na página dele. Com os dois no mesmo Wi-Fi, o tablet aparece na lista do celular. Num jogo de movimento, fique na posição de jogar e toque nele: essa posição vale até você sair. Na primeira vez, um código de quatro números aparece no celular e na tela do jogo: se for o mesmo, toque em Usar, no tablet. Ninguém precisa digitar o código. Se o celular não achar o tablet, toque em Digitar o endereço do tablet e escreva o que aparece no alto da tela do jogo, como 192.168.0.12. O celular mostra sozinho o controle certo para o jogo. Ao fechar um jogo e abrir outro, ele entra de novo sem você tocar em nada, com a mesma posição. No Wii, se a mira sair do lugar, aponte para o meio da tela e toque em Centro. No Switch não há ponteiro: os menus são pelo direcional e pelos botões, como num Joy-Con destacado. Dá para jogar com até quatro celulares, um por jogador: com ele já ligado, toque de novo em Celular como controle, no menu do jogo, e escolha quantos em Celulares.", "Usar este aparelho", (t, v) -> t.startActivity(new android.content.Intent(t, app.forja.celular.TelaControle.class)));
        c.p("iPhone, ou sem instalar nada", "É o controle por IP, para os jogos de Switch, de Wii e de Wii U. Em Ajustes, Controles, ligue a chave do console. Daí em diante, todo jogo dele abre com um endereço e um código QR na tela. Aponte a câmera do celular para o código, ou escreva o endereço no navegador, como 192.168.0.12:47813. Quem lê o código entra direto; quem escreve o endereço confere um código de quatro números, só na primeira vez. Não precisa de internet: basta o mesmo Wi-Fi. Sem roteador, ligue o roteador Wi-Fi do próprio tablet e conecte os celulares nele. Nos jogos com movimento, o navegador avisa que a conexão não é particular, porque o endereço é o do seu tablet e não o de um site. No iPhone, toque em Mostrar Detalhes e em visitar este site; no Android, em Avançado e em Ir para o endereço. Depois toque em Liberar o movimento, se aparecer, fique na posição de jogar e toque em Entrar: essa posição é o meio da tela até você sair. Saia e entre de novo para mudar. Para jogar só com os botões não há aviso nenhum.", "Controles", (t, v) -> t.startActivity(new android.content.Intent(t, PaginaControles.class)));
        c.p("A posição de jogar", "O celular guarda como você o segura na hora em que toca no nome do tablet, na lista. A partir daí, essa posição é o meio da tela, e o jogo conta os movimentos a partir dela. Para o ping-pong e os menus, aponte o topo do celular para a tela. Para o golfe, aponte o topo para baixo, como um taco. Para o boliche, o boxe e o beisebol, para cima. Ela não muda durante o jogo. Para usar outra, toque em Sair, fique na posição nova e toque no tablet de novo. No Wii Sports Resort, se o jogo pedir o controle parado na mesa, deixe o celular com a tela para baixo até ele avisar.");
        c.p("Dançar com o celular", "No Just Dance e em outros jogos de dança de Wii e de Switch, segure o celular na mão direita como um Joy-Con: braço solto, celular deitado de lado, com o topo para a frente. O Forja percebe sozinho que ele está de lado, e o jogo recebe o movimento como se fosse o controle dele. Não precisa apontar para dançar. No Wii, para escolher a música, pare o braço e aponte o topo do celular para a tela, com a tela dele para cima: o ponteiro volta sozinho. Segure firme, porque o celular não tem a correia do controle.");
        c.p("Arrumar os botões do celular", "Com o celular ligado num jogo, toque no lápis, ao lado de Sair. Arraste um botão para mudar o lugar, e use dois dedos, ou Menor e Maior, para o tamanho. Pronto guarda. Cada celular guarda a sua arrumação, uma para cada tipo de controle: Wii Remote, Wii Remote com Nunchuk, Wii U e Switch. Original desfaz tudo.");

        c = novo("problemas", PROBLEMAS, "question", "Quando algo dá errado", "Os problemas mais comuns e a saída", false);
        c.p("Jogo de Switch com som e tela preta", "É o driver de vídeo. Em Ajustes, Avançado, Gráficos, Driver de vídeo, escolha o RADV, que vem no Forja para GPU Xclipse, ou o Turnip, em GPU Adreno.", "Escolher o driver", (t, v) -> DriverActivity.open(t));
        c.p("O jogo ou o aparelho reiniciou com o driver", "Volte ao driver do sistema. O app também pergunta isso na próxima vez que abrir.", "Escolher o driver", (t, v) -> DriverActivity.open(t));
        c.p("O firmware não abre", "Quase sempre as chaves são mais antigas do que ele. Tire chaves novas do seu console, ou use o firmware da mesma época das chaves.", "Conferir", SISTEMA);
        c.p("O botão Montar está apagado", "Leia a linha embaixo dele. Os motivos são: faltam chaves ou firmware, o jogo está em uma versão que o kit não aceita, ou falta espaço.", "Versões aceitas", ACEITOS);
        c.p("O jogo não aparece", "Confira se está em Forja/Jogos e toque em Atualizar: o app diz o que não reconheceu e por quê. Arquivos .rar precisam ser descompactados, e os .7z também, no PS2 e no Switch. Se ainda está copiando, espere terminar.");
        c.p("Diz que falta um arquivo", "O jogo continua na lista quando o arquivo dele some. A página diz qual é. Ponha de volta em Forja/Jogos e toque em Atualizar.");
        c.p("Está lento", "Abaixe a Resolução na página do jogo, feche outros apps e tire o aparelho do sol: quente, ele fica mais lento. Em aparelhos Samsung, ligue o modo de desempenho nas Configurações.");
        c.p("O jogo de PS2 trava em um ponto", "Tente trocar o renderizador em Imagem, na página do jogo, ou desligar patches e texturas.");
        c.p("Quero contar um problema", "Em Ajustes, Avançado, Ajuda, toque em Teste do aparelho ou em Compartilhar relatório. O texto diz qual é o aparelho, o driver e o que falhou. Nada é enviado sozinho.");
    }

    private static Capitulo novo(String chave, String grupo, String icone, String titulo, String linha, boolean numerado) {
        Capitulo c = new Capitulo(chave, grupo, icone, titulo, linha, numerado);
        TUDO.add(c);
        return c;
    }

    /** Opens the tutorial, at a chapter when one is named */
    public static void abre(Activity a, String parte) {
        a.startActivity(new Intent(a, Tutorial.class).putExtra(PARTE, parte));
    }

    /** The first time the app opens: the tutorial by itself, once */
    public static void naPrimeiraVez(Activity a) {
        if (Forja.prefs(a).getBoolean("tutorial_visto", false)) return;
        Forja.prefs(a).edit().putBoolean("tutorial_visto", true).apply();
        abre(a, null);
    }

    private final Runnable ouvinte = () -> { { String p = getIntent().getStringExtra(PARTE); if (p == null || p.startsWith(SETOR)) monta(); } };

    @Override protected void onCreate(Bundle b) { super.onCreate(b); monta(); }
    @Override protected void onStart() { super.onStart(); Forja.ouve(ouvinte); ouvinte.run(); }
    @Override protected void onStop() { Forja.deixa(ouvinte); super.onStop(); }

    private void monta() {
        String p = getIntent().getStringExtra(PARTE);
        for (Capitulo c : TUDO) if (c.chave.equals(p)) { capitulo(c); return; }
        for (String[] x : SETORES) if ((SETOR + x[0]).equals(p)) { setor(x); return; }
        LinearLayout t = Tela.paginaQuieta(this, "Tutorial", "O que o Forja precisa, onde pôr os jogos e como fazer cada coisa");
        Pastas f = Forja.PASTAS;
        LinearLayout l = Tela.cartao(t, "Onde pôr cada coisa");
        Tela.linha(l, "key", "Forja/Sistema", "BIOS do PS2, chaves e firmware do Switch", v -> Forja.abrePasta(this, f.sistema()));
        Tela.linha(l, "folder_games", "Forja/Jogos", "Os jogos de todos os consoles, e tudo deles: atualização, DLC, tradução, dublagem, mod e textura", v -> Forja.abrePasta(this, f.tudo()));
        Tela.linha(l, "saves", "Forja/Saves", "Os saves de cada jogo. O app cuida dela", v -> Forja.abrePasta(this, f.saves()));
        precisa(t);
        LinearLayout s = Tela.cartao(t, "Aprenda por setor");
        for (String[] x : SETORES) Tela.linha(s, x[1], x[2], x[3], v -> abre(this, SETOR + x[0]));
        PUi.add(t, PUi.small(this, "O Forja não traz jogos, BIOS, chaves nem firmware. Use só o que você tirou dos seus próprios aparelhos e jogos."), 16);
    }

    /** Cada console que o app tem e o que ele pede, com o que já está pronto */
    private void precisa(LinearLayout t) {
        LinearLayout c = Tela.cartao(t, "O que o seu aparelho já tem");
        boolean bios = Forja.bios(this) != null, k = ForjaSwitch.temChaves(this), fw = ForjaSwitch.temFirmware(this);
        Tela.linha(c, bios ? "check" : "memory", "PlayStation 2", bios ? "Pronto: a BIOS está aqui" : "Precisa da BIOS do seu console, em Forja/Sistema", v -> abre(this, "bios"));
        Tela.linha(c, k && fw ? "check" : "key", "Nintendo Switch", k && fw ? "Pronto: chaves e firmware estão aqui" : k ? "As chaves estão aqui. Falta o firmware, em Forja/Sistema" : "Precisa das chaves e do firmware do seu console, em Forja/Sistema", v -> abre(this, "chaves"));
        StringBuilder n = new StringBuilder();
        for (Pastas.Console x : new Pastas.Console[] {Pastas.Console.GAMECUBE, Pastas.Console.WII, Pastas.Console.N64, Pastas.Console.SNES}) if (Mais.de(x) != null) n.append(n.length() == 0 ? "" : ", ").append(x == Pastas.Console.GAMECUBE ? x.pasta : JogosMais.curto(x));
        if (Mais.de(Pastas.Console.WIIU) != null) Tela.linha(c, "check", "Wii U", "Não precisa de nada. Só o disco em WUD ou WUX pede a chave dele", v -> abre(this, "wiiu_jogos"));
        if (n.length() > 0) Tela.linha(c, "check", n.toString(), "Não precisam de nada: é só pôr o jogo", v -> abre(this, "jogos"));
    }

    private void setor(String[] x) {
        LinearLayout t = Tela.paginaQuieta(this, x[x.length > 4 ? 4 : 2], x[3]);   // o nome inteiro não cabe no alto de um celular
        if (x[0].equals(PRECISA)) precisa(t);
        LinearLayout l = Tela.cartao(t, x[0].equals(PRECISA) ? "Como conseguir" : null);
        for (Capitulo c : TUDO) if (c.grupo.equals(x[0])) {
            String[] e = estado(c.chave);
            Tela.linha(l, e != null && e[0] == null ? "check" : c.icone, c.titulo, e == null ? c.linha : e[1], v -> abre(this, c.chave));
        }
        PUi.add(t, PUi.button(this, "Todos os setores", PUi.Kind.QUIET, v -> { abre(this, null); finish(); }), 16);
    }

    /** What is already done, for the chapters the app can check: {null when done, the line}; null for the others */
    private String[] estado(String chave) {
        switch (chave) {
            case "inicio": return Forja.acesso() ? new String[] {null, "Pronto: o app já lê a pasta Forja"} : null;
            case "bios": return Forja.bios(this) != null ? new String[] {null, "Pronta: " + Forja.bios(this).texto()} : null;
            case "chaves": {
                boolean k = ForjaSwitch.temChaves(this), f = ForjaSwitch.temFirmware(this);
                return k && f ? new String[] {null, "Prontos: chaves e firmware lidos"} : k ? new String[] {"", "Chaves prontas. Falta o firmware"} : null;
            }
            default: return null;
        }
    }

    private void capitulo(Capitulo c) {
        LinearLayout t = Tela.paginaQuieta(this, c.titulo, c.linha);
        int n = 0;
        for (Passo p : c.passos) {
            n++;
            LinearLayout card = PUi.card(this), linha = PUi.row(this);
            linha.setGravity(Gravity.TOP);
            if (c.numerado) {
                TextView num = PUi.text(this, String.valueOf(n), 15, R.color.pn_on_primary, 800);
                num.setGravity(Gravity.CENTER);
                num.setBackground(PUi.round(PUi.col(this, R.color.pn_primary), PUi.dp(this, 14), 0, 0));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(PUi.dp(this, 28), PUi.dp(this, 28));
                lp.setMarginEnd(PUi.dp(this, 12));
                linha.addView(num, lp);
            }
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView h = PUi.text(this, p.titulo, 17, R.color.pn_text, 700);
            h.setAccessibilityHeading(true);
            col.addView(h);
            TextView x = PUi.body(this, fortes(p.texto));
            x.setLineSpacing(0, 1.25f);
            PUi.add(col, x, 6);
            if (p.botao != null) PUi.add(col, PUi.button(this, p.botao, PUi.Kind.TONAL, v -> p.faz.accept(this, v)), 12, PUi.wrap());
            linha.addView(col, PUi.weight());
            card.addView(linha);
            PUi.add(t, card, 12);
        }
        int k = TUDO.indexOf(c);
        if (k + 1 < TUDO.size() && TUDO.get(k + 1).grupo.equals(c.grupo)) {
            Capitulo d = TUDO.get(k + 1);
            PUi.add(t, PUi.button(this, "Próximo: " + d.titulo, PUi.Kind.PRIMARY, v -> { abre(this, d.chave); finish(); }), 20);
        }
        PUi.add(t, PUi.button(this, "Todos os setores", PUi.Kind.QUIET, v -> { abre(this, null); finish(); }), 8);
    }

    /** The app's own names of files and folders stand out in the text */
    private static CharSequence fortes(String texto) {
        SpannableString s = new SpannableString(texto);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("Forja/(?:Sistema|Jogos|Saves|DLL)|keys\\.txt|Dumpling|CleanRip|Homebrew Channel|prod\\.keys|biosdrain|Lockpick_RCM|TegraExplorer|nxdumptool|ImgBurn|chdman").matcher(texto);
        while (m.find()) s.setSpan(new StyleSpan(Typeface.BOLD), m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }
}
