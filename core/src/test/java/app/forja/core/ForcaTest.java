// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ForcaTest {
    private static final long GB = 1L << 30;

    @Test public void oPocoX6ComecaLeveEOTabS9FicaComoEstava() {
        assertEquals(Forca.FRACO, Forca.de("Adreno (TM) 710", 8 * GB));
        assertEquals(Forca.FRACO, Forca.de("Adreno 710", 12 * GB));
        assertEquals(Forca.FORTE, Forca.de("Adreno (TM) 740", 8 * GB));
        assertEquals(Forca.FORTE, Forca.de("Xclipse 950", 8 * GB));
    }
    @Test public void cadaPlacaNoGrupoDela() {
        for (String s : new String[] {"Adreno (TM) 619", "Adreno (TM) 610", "Adreno (TM) 506", "Mali-G57 MC2", "Mali-T830", "Mali-G31", "PowerVR Rogue GE8320"}) assertEquals(s, Forca.MINIMO, Forca.daPlaca(s));
        for (String s : new String[] {"Adreno (TM) 642L", "Adreno (TM) 720", "Mali-G68 MC4", "Mali-G76", "Samsung Xclipse 530"}) assertEquals(s, Forca.FRACO, Forca.daPlaca(s));
        for (String s : new String[] {"Adreno (TM) 660", "Adreno (TM) 650", "Adreno (TM) 725", "Adreno (TM) 810", "Mali-G77 MC9", "Mali-G78", "Mali-G610 MC6", "Mali-G615 MC2", "Samsung Xclipse 920"}) assertEquals(s, Forca.MEDIO, Forca.daPlaca(s));
        for (String s : new String[] {"Adreno (TM) 730", "Adreno (TM) 735", "Adreno (TM) 750", "Adreno (TM) 825", "Adreno (TM) 830", "Mali-G710", "Mali-G720-Immortalis MC12", "Immortalis-G925", "Samsung Xclipse 940"}) assertEquals(s, Forca.FORTE, Forca.daPlaca(s));
    }
    @Test public void oQueNaoSeConheceFicaComoSempreFoi() {
        assertEquals(Forca.FORTE, Forca.de(null, 0));
        assertEquals(Forca.FORTE, Forca.de("", 8 * GB));
        assertEquals(Forca.FORTE, Forca.de("SwiftShader", 6 * GB));
    }
    @Test public void poucaMemoriaPesaMaisQueAPlaca() { assertEquals(Forca.MINIMO, Forca.de("Adreno (TM) 660", 3800L << 20)); }
    @Test public void turnipSoNasAdrenoQueEleConhece() {
        assertTrue(Forca.turnipServe("Adreno (TM) 710")); assertTrue(Forca.turnipServe("Adreno 619"));
        assertFalse(Forca.turnipServe("Adreno (TM) 540")); assertFalse(Forca.turnipServe("Mali-G57")); assertFalse(Forca.turnipServe(null));
    }
}
