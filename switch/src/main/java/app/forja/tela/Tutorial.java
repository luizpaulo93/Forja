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

/** The whole tutorial, in Portuguese and inside the app: a list of chapters, and each chapter as short numbered steps with shortcuts to the screens it speaks of */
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
    private static final BiConsumer<Tutorial, View> SISTEMA = (t, v) -> t.startActivity(new Intent(t, PaginaSistema.class));

    private static final String COMECO = "Começo", PS2 = "PlayStation 2", SWITCH = "Nintendo Switch", OS_DOIS = "Para os dois";
    private static final List<Capitulo> TUDO = new ArrayList<>();
    static {
        Pastas f = Forja.PASTAS;
        Capitulo c = novo("inicio", COMECO, "download", "Instalar e dar as permissões", "O que o Android pergunta e por que dizer sim", true);
        c.p("Instale o APK", "Abra o arquivo do Forja no seu aparelho. Se o Android avisar que a fonte é desconhecida, toque em Configurações, permita e volte. Para atualizar, instale o APK novo por cima do antigo: jogos, chaves, firmware e saves ficam como estão. Não desinstale antes.");
        c.p("Ligue o acesso aos arquivos", "O app precisa ler a pasta Forja, onde ficam os seus jogos. Na tela que abrir, ligue Permitir acesso para gerenciar todos os arquivos.", "Abrir a permissão", (t, v) -> Forja.pedeAcesso(t));
        c.p("Aceite as notificações", "Elas mostram o progresso quando um jogo de Switch está sendo montado, mesmo com o app fechado.");
        c.p("Deixe o app trabalhar em segundo plano", "Nos aparelhos Samsung, abra Configurações, Bateria, Limites de uso em segundo plano, e deixe o Forja em Aplicativos que nunca são suspensos. Assim uma montagem longa não é interrompida.");
        c.p("Confira o espaço livre", "Um disco de PS2 ocupa até 8 GB. Um jogo de Switch montado ocupa mais ou menos o tamanho dele outra vez. Deixe pelo menos 20 GB livres.");

        c = novo("pastas", COMECO, "folder", "Onde vai cada arquivo", "A pasta Forja, parte por parte", false);
        c.p("Forja/Sistema", "A BIOS do PS2, o prod.keys e o firmware do Switch. Pode soltar tudo junto: o app descobre o que é cada um.", "Abrir a pasta", pasta(f.sistema()));
        c.p("Forja/PS2/Jogos", "Os seus discos de PS2: ISO, BIN com CUE, CHD, CSO, ZSO, GZ, IMG, MDF, NRG, ELF e M3U.", "Abrir a pasta", pasta(f.jogos(Pastas.Console.PS2)));
        c.p("Forja/Switch/Jogos", "Os seus jogos de Switch: NSP, NSZ, XCI, XCZ, NUP ou a pasta do jogo.", "Abrir a pasta", pasta(f.jogos(Pastas.Console.SWITCH)));
        c.p("Por jogo", "Dentro de PS2 e de Switch há uma pasta Por jogo. Quando um jogo aparece na lista, ele ganha ali a pasta dele. No PS2: Saves, Mods, Texturas, Traducoes e Dublagem. No Switch: Updates, DLC, Saves, Mods, Traducoes e Dublagem.");
        c.p("O código entre colchetes", "O nome da pasta termina com um código, como [SLUS-21376]. É ele que liga a pasta ao jogo. Você pode mudar o resto do nome, mas deixe o código.");
        c.p("Forja/DLL", "Opcional. O Lossless.dll do programa Lossless Scaling, se você tiver comprado, para a geração de quadros LSFG.", "Abrir a pasta", pasta(f.dll()));
        c.p("Copiar do computador", "Ligue o aparelho pelo cabo USB, toque na notificação de USB do Android e escolha Transferir arquivos. No computador, abra a memória interna e a pasta Forja.");

        c = novo("bios", PS2, "memory", "Pôr a BIOS do PS2", "Tirada do seu console, uma vez só", true);
        c.p("O que é", "A BIOS é o programa que liga o PlayStation 2. Sem ela nenhum jogo abre. O Forja não traz uma: ela pertence à Sony, e a sua sai do seu próprio console.");
        c.p("Tire a BIOS do seu PS2", "O console precisa abrir programas caseiros, por exemplo com um cartão de memória FreeMcBoot. Copie o programa biosdrain para um pendrive, ligue o pendrive no PS2, abra o biosdrain pelo menu do FreeMcBoot e espere terminar. Ele grava os arquivos da BIOS no pendrive.");
        c.p("Copie para o aparelho", "O arquivo principal termina em .bin e tem 4 MB. Coloque em Forja/Sistema. Se houver arquivos com o mesmo nome e outro final, como .nvm e .mec, copie junto.", "Abrir a pasta", pasta(f.sistema()));
        c.p("Confira", "Abra BIOS, chaves e firmware e toque em Conferir. A linha da BIOS mostra a região e a data quando deu certo. Se houver mais de uma, toque nela para escolher.", "Conferir agora", SISTEMA);

        c = novo("ps2_jogos", PS2, "cartridge", "Pôr jogos de PS2", "Dos seus discos para o aparelho", true);
        c.p("Copie o disco no computador", "Coloque o disco de PS2 em um leitor de DVD e crie uma imagem ISO com um programa gravador, como o ImgBurn, na opção de criar imagem a partir do disco.");
        c.p("Diminua, se quiser", "O programa chdman, que faz parte do MAME, transforma a ISO em CHD, que ocupa bem menos espaço e roda igual.");
        c.p("Copie para a pasta", "Coloque em Forja/PS2/Jogos. Jogos em BIN precisam do CUE junto. Jogos de mais de um disco podem ter um arquivo M3U com o nome de cada disco, um por linha.", "Abrir a pasta", pasta(f.jogos(Pastas.Console.PS2)));
        c.p("Procure e jogue", "Na tela inicial, na aba PS2, toque na lupa. O jogo aparece com a capa. Toque nele e em Jogar.");
        c.p("Ajuste só um jogo", "Na página do jogo ficam Imagem, Desempenho, Som e Controle, que valem só para ele. Se um jogo pesar, abaixe a Resolução. Se sobrar força, aumente.");

        c = novo("chaves", SWITCH, "key", "Pôr as chaves e o firmware", "Tirados do seu Switch, na versão certa", true);
        c.p("O que são", "As chaves, no arquivo prod.keys, abrem os arquivos do Switch. O firmware é o sistema do console: o app usa dele as letras, os Miis e outras peças. Os dois são da Nintendo e únicos do seu console, por isso o Forja não traz.");
        c.p("O que o console precisa", "Um Switch que abra programas caseiros, com o Hekate e o Atmosphère. Os primeiros modelos, vendidos até meados de 2018, conseguem isso sem abrir o aparelho. Mudar o console tem riscos, como perder a garantia ou o acesso aos serviços online.");
        c.p("Tire as chaves", "No menu Payloads do Hekate, abra o Lockpick_RCM e escolha extrair as chaves da SysNAND, ou da EmuMMC se for ela que você usa. O arquivo sai no cartão SD, em switch/prod.keys.");
        c.p("Tire o firmware", "No menu Payloads do Hekate, abra o TegraExplorer e rode o script FirmwareDump. Ele cria no cartão SD uma pasta com muitos arquivos .nca.");
        c.p("A regra das versões", "As chaves precisam ser da mesma versão do firmware ou mais novas. Um firmware 23 com chaves do 22 não abre. Se o console foi atualizado, tire os dois de novo, no mesmo dia.");
        c.p("Copie para o aparelho", "Coloque o prod.keys e o firmware em Forja/Sistema. O firmware pode ser a pasta, um .zip dela ou os arquivos soltos. Uma cópia basta.", "Abrir a pasta", pasta(f.sistema()));
        c.p("Confira", "Toque em Conferir. Verde é pronto. Se algo for recusado, a tela diz o motivo e o que fazer.", "Conferir agora", SISTEMA);

        c = novo("switch_jogos", SWITCH, "game", "Pôr jogos de Switch", "Dos seus cartuchos e compras", true);
        c.p("Copie do seu console", "Com o programa caseiro nxdumptool, copie o cartucho em XCI ou o jogo baixado em NSP para o cartão SD. O mesmo programa copia as atualizações e as DLC.");
        c.p("Formatos aceitos", "NSP, NSZ, XCI, XCZ e NUP. Também vale a pasta do jogo já aberta.");
        c.p("Copie para a pasta", "O jogo vai em Forja/Switch/Jogos.", "Abrir a pasta", pasta(f.jogos(Pastas.Console.SWITCH)));
        c.p("Procure", "Volte para a tela inicial, aba Switch. O jogo aparece sozinho. Se não aparecer, toque em Procurar de novo nos Ajustes, em Biblioteca.");
        c.p("Veja se o jogo está na lista", "No Switch, o Forja transforma cada jogo em um programa para o seu aparelho, e isso precisa de um kit feito para ele. O próximo capítulo mostra os jogos e as versões.", "Ver a lista", (t, v) -> abre(t, "versoes"));

        c = novo("versoes", SWITCH, "update", "Atualizações, DLC e versões", "Que versão cada jogo aceita", false);
        c.p("Por que a versão importa", "Cada kit é feito para versões exatas do jogo. Se o seu jogo está em outra versão, o botão Montar fica apagado e a tela diz qual versão falta.");
        c.p("Onde pôr a atualização", "Copie a atualização do seu console com o nxdumptool e coloque na pasta Updates do jogo, em Forja/Switch/Por jogo. Não é preciso instalar: o app junta a base e a atualização ao montar.", "Abrir a pasta", pasta(f.porJogo(Pastas.Console.SWITCH)));
        c.p("DLC", "Coloque na pasta DLC do jogo antes de montar. Se puser depois, monte de novo para ela entrar.");
        c.p("Kits novos", "Os kits já vêm no app e funcionam sem internet. Com internet, o app procura os mais novos sozinho e confere a assinatura de cada um. Você pode desligar isso em Ajustes, App, Kits de montagem.");

        c = novo("montar", SWITCH, "build", "Montar o jogo", "Uma vez por jogo, e depois é só jogar", true);
        c.p("Toque em Montar", "Abra o jogo na tela inicial e toque em Montar. É preciso ter antes as chaves, o firmware e a versão certa do jogo. Se faltar algo, a própria tela diz o quê.");
        c.p("Espere a forja", "O app importa o jogo, converte o código e prepara os gráficos. Pode levar de alguns minutos a mais de uma hora, conforme o jogo. Você pode usar outros apps, mas deixe o carregador ligado: abaixo de 20% de bateria a montagem para e espera.");
        c.p("Se parar", "Nada se perde. Toque em Retomar e ela continua de onde estava.");
        c.p("O driver de vídeo", "Em aparelhos com GPU Xclipse, como o Galaxy S26 FE, o driver da Samsung deixa a tela preta. O app oferece um driver próprio, que ainda é experimental: aceite para ver a imagem e salve seus outros trabalhos antes. Em aparelhos com GPU Adreno, como o Galaxy Tab S9, o driver do próprio aparelho já serve para muitos jogos. Se a imagem falhar, troque pelo Turnip na tela do driver, em Baixar. Dá para voltar ao driver do sistema com um toque.", "Escolher o driver", (t, v) -> DriverActivity.open(t));
        c.p("Jogue", "O botão vira Jogar. Montar de novo só é preciso quando você muda a versão ou a DLC do jogo.");

        c = novo("mods", OS_DOIS, "mods", "Mods, trapaças e texturas", "Em que formato e em que pasta", false);
        c.p("PS2: mods e trapaças", "Arquivos .pnach na pasta Mods do jogo. Eles entram ligados na próxima vez que o jogo abrir. Tela larga, 60 quadros e outros códigos prontos ficam em Patches e trapaças, na página do jogo.", "Abrir a pasta", pasta(f.porJogo(Pastas.Console.PS2)));
        c.p("PS2: texturas", "Pacotes em .zip ou em pasta, com imagens PNG ou DDS, na pasta Texturas do jogo. O app instala e tira dali, para não ocupar o dobro.");
        c.p("Switch: mods", "Uma pasta ou um .zip na pasta Mods do jogo. Dentro dele deve haver uma pasta romfs ou exefs, ou o caminho atmosphere/contents com o código do jogo. O app instala sozinho quando relê os jogos, e o mod vale na próxima vez que o jogo abrir.", "Abrir a pasta", pasta(f.porJogo(Pastas.Console.SWITCH)));
        c.p("Switch: ligar e desligar", "Na página do jogo, em Mods e trapaças, você vê o que foi instalado, liga, desliga e adiciona trapaças. Um mod feito para outra versão do jogo pode travar: desligue e teste de novo.");

        c = novo("traducoes", OS_DOIS, "language", "Traduções e dublagem", "Jogar em português", false);
        c.p("PS2: disco já traduzido", "Coloque a ISO traduzida na pasta Traducoes ou Dublagem do jogo. Na página dele aparece Versão, onde você escolhe o que o botão Jogar abre.", "Abrir a pasta", pasta(f.porJogo(Pastas.Console.PS2)));
        c.p("PS2: patch", "Patches xdelta, IPS, BPS ou PPF vão na mesma pasta. O app cria a versão traduzida na primeira vez, sem mudar o seu disco original. O patch precisa ser da mesma região e versão do seu disco.");
        c.p("Switch", "Traduções e dublagens de Switch são feitas como mods. Coloque a pasta ou o .zip em Traducoes ou Dublagem do jogo.", "Abrir a pasta", pasta(f.porJogo(Pastas.Console.SWITCH)));
        c.p("Idioma do próprio jogo", "Muitos jogos de Switch já têm português. Veja em Opções do jogo, Idioma do jogo.");

        c = novo("saves", OS_DOIS, "saves", "Saves", "Onde ficam e como passar para outro aparelho", false);
        c.p("Onde ficam", "Na pasta Saves de cada jogo, em Forja/PS2/Por jogo ou Forja/Switch/Por jogo. No PS2 é o cartão de memória daquele jogo e os estados salvos.");
        c.p("O app guarda todos", "Cada vez que você salva num jogo e fecha o jogo, o save entra numa lista, na página Saves dos Ajustes. Nenhum é apagado sozinho, e dá para voltar a qualquer um.");
        c.p("Passar para outro aparelho", "Em Ajustes, Saves, toque em Criar arquivo de saves e mande o arquivo savesforja para o outro aparelho. Lá, é só abrir o Forja: ele acha o arquivo em Download, sem descompactar, e coloca em cada jogo o save mais recente.");
        c.p("Sincronizar sozinho", "Em Saves, Sincronizar sozinho. No primeiro aparelho, crie o arquivo no Google Drive. No segundo, escolha esse mesmo arquivo. Depois disso, o app envia ao fechar o jogo e busca ao abrir o app. Feche o jogo e espere a página dizer que enviou antes de trocar de aparelho.");
        c.p("PS2: volta no ponto exato", "O app guarda o ponto do jogo ao sair, ao trocar de app e a cada 10 minutos, e Continuar volta nele. Salve também dentro do jogo: esse save abre em qualquer aparelho.");
        c.p("Switch: pausado no aparelho", "Ao sair com o botão Início, o jogo de Switch fica pausado e Continuar volta ao mesmo ponto. Se você fechar o jogo ou reiniciar o aparelho, ele abre pelo save do jogo.");
        c.p("O que vai no arquivo", "Só os saves. BIOS, chaves, firmware e jogos não vão. Saves de um jogo que não está no aparelho ficam guardados e entram quando você colocar o jogo.");
        c.p("Trazer um save de outro emulador", "No PS2, use Cartões de memória para importar. No Switch, abra a página do jogo, Saves, Importar save. O save precisa ser da mesma região do jogo.");
        c.p("Levar tudo, com os jogos", "Copie a pasta Forja inteira. Instale o app no outro aparelho e ligue a permissão de arquivos: ele relê tudo. Os jogos de Switch precisam ser montados de novo lá.");

        c = novo("controles", OS_DOIS, "controller", "Controles", "Na tela, por Bluetooth ou por cabo", false);
        c.p("Controle físico", "Ligue o controle no Android, por Bluetooth ou USB, antes de abrir o jogo. Ele funciona sozinho nos dois consoles.");
        c.p("Botões na tela", "Aparecem quando não há controle. Tamanho, lugar e transparência mudam no menu dentro do jogo.");
        c.p("Menu dentro do jogo", "Deslize a partir da borda da tela ou use Voltar do Android. Dali você salva, muda ajustes e sai.");

        c = novo("problemas", OS_DOIS, "question", "Quando algo dá errado", "Os problemas mais comuns e a saída", false);
        c.p("Jogo de Switch com som e tela preta", "É o driver de vídeo. Em Ajustes, Gráficos, Driver de vídeo, escolha o RADV, que vem no Forja para GPU Xclipse, ou o Turnip, em GPU Adreno.", "Escolher o driver", (t, v) -> DriverActivity.open(t));
        c.p("O jogo ou o aparelho reiniciou com o driver", "Volte ao driver do sistema. O app também pergunta isso na próxima vez que abrir.", "Escolher o driver", (t, v) -> DriverActivity.open(t));
        c.p("O firmware não abre", "Quase sempre as chaves são mais antigas do que ele. Tire chaves novas do seu console, ou use o firmware da mesma época das chaves.", "Conferir", SISTEMA);
        c.p("O botão Montar está apagado", "Leia a linha embaixo dele. Os motivos são: faltam chaves ou firmware, o jogo está em uma versão que o kit não aceita, ou falta espaço.", "Versões aceitas", (t, v) -> abre(t, "versoes"));
        c.p("O jogo não aparece", "Confira se está na pasta certa e com o final certo no nome. Arquivos .rar e .7z precisam ser descompactados. Se ainda está copiando, espere terminar.");
        c.p("Está lento", "Abaixe a Resolução na página do jogo, feche outros apps e tire o aparelho do sol: quente, ele fica mais lento. Em aparelhos Samsung, ligue o modo de desempenho nas Configurações.");
        c.p("O jogo de PS2 trava em um ponto", "Tente trocar o renderizador em Imagem, na página do jogo, ou desligar patches e texturas.");
        c.p("Quero contar um problema", "Em Ajustes, Ajuda, toque em Teste do aparelho ou em Compartilhar relatório. O texto diz qual é o aparelho, o driver e o que falhou. Nada é enviado sozinho.");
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

    private final Runnable ouvinte = () -> { if (getIntent().getStringExtra(PARTE) == null) monta(); };

    @Override protected void onCreate(Bundle b) { super.onCreate(b); monta(); }
    @Override protected void onStart() { super.onStart(); Forja.ouve(ouvinte); ouvinte.run(); }
    @Override protected void onStop() { Forja.deixa(ouvinte); super.onStop(); }

    private void monta() {
        String p = getIntent().getStringExtra(PARTE);
        for (Capitulo c : TUDO) if (c.chave.equals(p)) { capitulo(c); return; }
        LinearLayout t = Tela.pagina(this, "Tutorial", "Do APK até o jogo aberto");
        LinearLayout i = PUi.card(this);
        PUi.add(i, PUi.body(this, "Nunca usou? Siga na ordem. Já usou? Abra só o que precisa. Este tutorial fica sempre no livro, no alto da tela inicial, e em Ajustes, Ajuda."), 0);
        PUi.add(t, i, 12);
        String grupo = null;
        LinearLayout cartao = null;
        for (Capitulo c : TUDO) {
            if (!c.grupo.equals(grupo)) cartao = Tela.cartao(t, grupo = c.grupo);
            String[] e = estado(c.chave);
            Tela.linha(cartao, e != null && e[0] == null ? "check" : c.icone, c.titulo, e == null ? c.linha : e[1], v -> abre(this, c.chave));
        }
        PUi.add(t, PUi.small(this, "O Forja não traz jogos, BIOS, chaves nem firmware. Use só o que você tirou dos seus próprios aparelhos e jogos."), 16);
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
        LinearLayout t = Tela.pagina(this, c.titulo, c.linha);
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
        if (c.chave.equals("versoes")) versoes(t);
        int k = TUDO.indexOf(c);
        if (k + 1 < TUDO.size()) {
            Capitulo d = TUDO.get(k + 1);
            PUi.add(t, PUi.button(this, "Próximo: " + d.titulo, PUi.Kind.PRIMARY, v -> { abre(this, d.chave); finish(); }), 20);
        }
        PUi.add(t, PUi.button(this, "Todos os capítulos", PUi.Kind.QUIET, v -> { abre(this, null); finish(); }), 8);
    }

    /** Every game the app builds and the versions its kit takes, newest first */
    private void versoes(LinearLayout t) {
        List<String[]> l = ForjaSwitch.jogosQueMonta(this);
        if (l.isEmpty()) return;
        LinearLayout c = Tela.cartao(t, l.size() + " jogos e as versões que eles aceitam");
        c.setPadding(PUi.dp(this, 16), PUi.dp(this, 12), PUi.dp(this, 16), PUi.dp(this, 12));
        StringBuilder s = new StringBuilder();
        for (String[] j : l) s.append(s.length() == 0 ? "" : "\n").append(j[0]).append(": ").append(j[1]);
        SpannableString x = new SpannableString(s);
        int de = 0;
        for (String[] j : l) { x.setSpan(new StyleSpan(Typeface.BOLD), de, de + j[0].length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); de += j[0].length() + j[1].length() + 3; }
        TextView v = PUi.body(this, x);
        v.setLineSpacing(PUi.dp(this, 4), 1.1f);
        v.setTextIsSelectable(true);
        c.addView(v);
    }

    /** The app's own names of files and folders stand out in the text */
    private static CharSequence fortes(String texto) {
        SpannableString s = new SpannableString(texto);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("Forja/[\\p{L}\\d/]+(?: jogo)?|prod\\.keys|biosdrain|Lockpick_RCM|TegraExplorer|nxdumptool|ImgBurn|chdman").matcher(texto);
        while (m.find()) s.setSpan(new StyleSpan(Typeface.BOLD), m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }
}
