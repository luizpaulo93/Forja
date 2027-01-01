// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.movimento;

import static org.junit.Assert.*;

import org.junit.Test;

public class JogosDeMovimentoTest {
    @Test public void soOsJogosDaLista() {
        for (String s : new String[] {"Just Dance 2015", "JUST DANCE® 2014", "Just Dance:\nDisney Party 2", "Just Dance Kids 2014", "JUSTDANCE Wii U"}) { assertNotNull(s, JogosDeMovimento.wiiu(s)); assertTrue(JogosDeMovimento.wiiu(s).danca); }
        assertFalse(JogosDeMovimento.wiiu("Wii Party U").danca);
        for (String s : new String[] {"Mario Kart 8", "Dance Central", "Just Drive", "", null}) assertNull(String.valueOf(s), JogosDeMovimento.wiiu(s));
        assertFalse(JogosDeMovimento.wii("RSPE01", "Wii Sports").danca);
        assertFalse(JogosDeMovimento.wii("RDXP18", null).danca);
        assertTrue(JogosDeMovimento.wii("SOUP01", "The Legend of Zelda: Skyward Sword").nunchuk);
        assertTrue(JogosDeMovimento.wii("SJDE41", "Just Dance 3").danca);
        for (String[] s : new String[][] {{"RZTE01", null}, {"RZTP01", "Wii Sports Resort"}, {null, "Prova Wii Sports Resort"}, {"SUPE01", null}, {"SC8E01", "x"}, {"SJDE41", "Just Dance 3"}}) assertTrue(s[0] + s[1], JogosDeMovimento.semNunchuk(s[0], s[1]));
        for (String[] s : new String[][] {{"RSPE01", "Wii Sports"}, {"SOUP01", "The Legend of Zelda: Skyward Sword"}, {"RMGE01", "Super Mario Galaxy"}, {null, null}, {"", ""}}) assertFalse(s[0] + s[1], JogosDeMovimento.semNunchuk(s[0], s[1]));
        for (String[] s : new String[][] {{"RMCP01", "Mario Kart Wii"}, {"RSBE01", "Super Smash Bros. Brawl"}, {"SMNE01", "New Super Mario Bros. Wii"}, {null, null}, {"", ""}}) assertNull(String.valueOf(s[1]), JogosDeMovimento.wii(s[0], s[1]));
        assertNotNull(JogosDeMovimento.daSwitch("0100965017338000", null)); assertNotNull(JogosDeMovimento.daSwitch("0000000000000000", "Nintendo Switch Sports"));
        assertNull(JogosDeMovimento.daSwitch("0100C49025D3E000", "EA SPORTS FC 27")); assertNull(JogosDeMovimento.daSwitch("010000000000F000", "Super Mario Bros. Wonder"));
    }
}
