// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.movimento;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Os jogos que se jogam com o movimento do controle. Fora do Wii, a opção do celular só aparece neles */
public final class JogosDeMovimento {
    private JogosDeMovimento() {}

    /** O que cada jogo pede do controle */
    public static final class Perfil {
        /** De dança: o controle vai solto na mão, e quase nunca aponta */
        public final boolean danca;
        /** O jogo só anda com o Nunchuk ligado */
        public final boolean nunchuk;
        Perfil(boolean danca, boolean nunchuk) { this.danca = danca; this.nunchuk = nunchuk; }
    }
    private static final Perfil DANCA = new Perfil(true, false), ESPORTE = new Perfil(false, false), COM_NUNCHUK = new Perfil(false, true);

    private static Pattern p(String s) { return Pattern.compile(s, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE); }
    private static boolean tem(Pattern p, String s) { return s != null && p.matcher(s).find(); }

    // ---- Wii U: o motor entrega aos jogos o acelerômetro do Wii Remote, e ainda não o giro. Os que exigem o Wii Remote Plus ficam de fora ----

    /** O nome vem do próprio jogo e muda com a região e a edição; o japonês com os personagens do Yo-kai Watch também é um Just Dance */
    private static final Pattern WIIU_DANCA = p("just\\s*dance|妖怪ウォッチ\\s*ダンス"), WIIU_ESPORTE = p("wii\\s*party\\s*u|(^|\\W)sports\\s*connection");

    public static Perfil wiiu(String nome) { return tem(WIIU_DANCA, nome) ? DANCA : tem(WIIU_ESPORTE, nome) ? ESPORTE : null; }

    // ---- Wii: pelas três primeiras letras do código do jogo, que são as mesmas em todas as regiões, e, nas séries longas, pelo nome ----

    private static final Set<String> WII_ESPORTE = ids("RSP RZT SP2 RHA SC8 SUP "   // Wii Sports, Wii Sports Resort, os dois juntos, Wii Play, Wii Play: Motion, Wii Party
            + "RDX R2S S3D DXS D2S D3D "                                              // Deca Sports 1, 2 e 3: vôlei de praia, badminton, boliche e outros
            + "RVV SV2 SRQ R8S SGV REA RTI SOI SCK SJL "                              // Big Beach Sports 1 e 2, Racquet Sports, Vacation Sports, Go Vacation, Celebrity Sports Showdown, Wacky World of Sports, 101-in-1 Sports, Chuck E. Cheese's, Junior League
            + "R5T RVU SV4 RT5 RMA RT3 "                                              // Grand Slam Tennis, Virtua Tennis 2009 e 4, Sega Superstars Tennis, Mario Power Tennis, Table Tennis
            + "R6W RMF RBP SBK SAB "                                                  // boliche: AMF, Brunswick e Alien Monster
            + "RCG S2C RG9 RLQ RY5 RU3 RE6 RR8 "                                      // Carnival Games, Big League Sports, atletismo
            + "RPY R2P RWG R3G RGK "                                                  // Super Swing Golf 1 e 2, We Love Golf, minigolfe
            + "ROD RRB RY2 RY3 SR4 SR5 R64 SSZ RXS");                                 // WarioWare: Smooth Moves, Raving Rabbids, Wii Music, Swords
    private static final Set<String> WII_NUNCHUK = ids("SOU DAX RD2 R7P R2K RSY RFQ RWS ROL SII R3B");   // Skyward Sword, Red Steel 2, Punch-Out!!, boxe, Mario & Sonic nas Olimpíadas, Samba de Amigo
    private static final Pattern WII_DANCA = p("just\\s*dance|you can dance|hip hop dance|dance on broadway|country dance|nickelodeon dance|dance party|get up and dance|let.?s dance|dance sensation|michael jackson|we dance|sing & dance|k-pop dance");
    private static final Pattern WII_ESPORTE_NOME = p("deca sports|wii sports");

    /** id: o código do jogo, como RSPE01 */
    public static Perfil wii(String id, String nome) {
        String k = id == null || id.length() < 3 ? "" : id.substring(0, 3).toUpperCase(Locale.ROOT);
        return WII_NUNCHUK.contains(k) ? COM_NUNCHUK : WII_ESPORTE.contains(k) ? ESPORTE : tem(WII_DANCA, nome) ? DANCA : tem(WII_ESPORTE_NOME, nome) ? ESPORTE : null;
    }

    // ---- Wii: o Nunchuk. Alguns jogos param e pedem para tirar o que estiver ligado no Wii Remote ----

    private static final Set<String> WII_SEM_NUNCHUK = ids("RZT SP2 SC8 SUP");   // Wii Sports Resort, os dois Wii Sports juntos, Wii Play: Motion, Wii Party
    private static final Pattern WII_SEM_NUNCHUK_NOME = p("wii sports resort|wii play:? motion|wii party");

    /** O jogo começa só com o Wii Remote. No Wii Sports Resort, o arco, a bicicleta e o jet ski pedem o Nunchuk na hora */
    public static boolean semNunchuk(String id, String nome) {
        String k = id == null || id.length() < 3 ? "" : id.substring(0, 3).toUpperCase(Locale.ROOT);
        return WII_SEM_NUNCHUK.contains(k) || tem(WII_SEM_NUNCHUK_NOME, nome) || tem(WII_DANCA, nome);
    }

    // ---- Switch: pelo código do jogo. Os que ainda não têm kit entram pelo nome, para quando tiverem ----

    private static final Set<String> SWITCH = ids("0100000000010000 0100965017338000 0100BDE00862A000 01002DA013484000 "   // Super Mario Odyssey, Super Mario Party Jamboree, Mario Tennis Aces, Skyward Sword HD
            + "01002C000B552000 0100346017304000 01007C600EB42000 01009D901BC56000 010049900F546000 "                       // Taiko no Tatsujin, Taiko Risshiden V, No More Heroes 3, Donkey Kong Country Returns HD, Super Mario 3D All-Stars
            + "010088401495E000 01007A3024D10000 010003F003A34000 0100187003A36000");                                      // The House of the Dead 1 e 2, Pokémon Let's Go Pikachu e Eevee
    private static final Pattern SWITCH_DANCA = p("just\\s*dance"), SWITCH_ESPORTE = p("switch sports|1-2-switch|^arms$|fitness boxing|mario golf");

    public static Perfil daSwitch(String id, String nome) {
        return id != null && SWITCH.contains(id.toUpperCase(Locale.ROOT)) || tem(SWITCH_ESPORTE, nome) ? ESPORTE : tem(SWITCH_DANCA, nome) ? DANCA : null;
    }

    private static Set<String> ids(String s) { return new HashSet<>(Arrays.asList(s.trim().split("\\s+"))); }
}
