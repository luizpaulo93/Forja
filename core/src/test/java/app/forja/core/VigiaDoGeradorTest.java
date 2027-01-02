// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VigiaDoGeradorTest {
    private long t;
    private boolean passa(VigiaDoGerador v, float fps, boolean frio, int segundos) { boolean r = v.ligado; for (int i = 0; i < segundos * 2; i++) r = v.le(fps, frio, t += 500); return r; }

    @Test public void comOs30FirmesEleFica() { VigiaDoGerador v = new VigiaDoGerador(); assertTrue(passa(v, 30, true, 600)); }
    @Test public void umEngasgoNaoDesliga() { VigiaDoGerador v = new VigiaDoGerador(); passa(v, 30, true, 20); passa(v, 12, true, 5); assertTrue(passa(v, 30, true, 20)); }
    @Test public void abaixoDe27PorDezSegundosPara() { VigiaDoGerador v = new VigiaDoGerador(); assertFalse(passa(v, 22, true, 12)); }
    @Test public void noCalorParaNaHoraEVoltaFrioEFirme() {
        VigiaDoGerador v = new VigiaDoGerador();
        assertFalse(passa(v, 30, false, 1)); assertFalse(passa(v, 30, false, 120));
        assertTrue(passa(v, 30, true, 40));
    }
    @Test public void tentaDeNovoCadaVezMaisTardeEDepoisDesiste() {
        VigiaDoGerador v = new VigiaDoGerador();
        int voltas = 0;
        for (int i = 0; i < 10; i++) { passa(v, 20, true, 12); if (passa(v, 30, true, 900)) voltas++; }
        assertTrue("voltou " + voltas, voltas == 3);
    }
}
