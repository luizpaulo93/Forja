// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import static app.forja.core.DriverDeVideo.*;
import static org.junit.Assert.*;

import java.io.File;
import java.util.Set;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class DriverDeVideoTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    @Test public void cadaDriverSoNaPlacaDele() {
        assertEquals(Placa.ADRENO, daGpu("Adreno (TM) 740"));
        assertEquals(Placa.XCLIPSE, daGpu("Samsung Xclipse 950"));
        assertEquals(Placa.MALI, daGpu("Mali-G715-Immortalis MC11"));
        assertNull(daGpu(null)); assertNull(daGpu("SwiftShader"));
        assertEquals(Placa.ADRENO, doDriver("libvulkan_freedreno.so", "Mesa Turnip v26", "Mesa"));
        assertEquals(Placa.ADRENO, doDriver("vulkan.ad0840.so", "Driver v840", "Qualcomm"));
        assertEquals(Placa.XCLIPSE, doDriver("libvulkan_radeon.so", "RADV Xclipse", "Mesa"));
        assertEquals(Placa.MALI, doDriver("libvulkan_panfrost.so", "PanVK", "Mesa"));
        assertEquals("o nome decide quando a biblioteca não diz", Placa.ADRENO, doDriver("driver.so", "Turnip T30", "não roda em Mali"));
        assertNull(doDriver("driver.so", "Meu driver", ""));
        assertTrue(serve(Placa.ADRENO, Placa.ADRENO)); assertFalse(serve(Placa.XCLIPSE, Placa.ADRENO)); assertFalse(serve(Placa.ADRENO, Placa.XCLIPSE));
        assertTrue("sem saber, a pessoa decide", serve(null, Placa.ADRENO) && serve(Placa.MALI, null));
    }

    @Test public void oJogoValeMaisQueOConsoleEOConsoleMaisQueOGeral() {
        Set<String> ha = Set.of("Turnip_A", "Turnip_B");
        assertEquals(AUTOMATICO, vale(ha::contains, null, null, null));
        assertEquals("Turnip_A", vale(ha::contains, null, null, "Turnip_A"));
        assertEquals("Turnip_B", vale(ha::contains, null, "Turnip_B", "Turnip_A"));
        assertEquals(SISTEMA, vale(ha::contains, SISTEMA, "Turnip_B", "Turnip_A"));
        assertEquals("um driver que saiu do app deixa o jogo no padrão", "Turnip_A", vale(ha::contains, "Tirado", null, "Turnip_A"));
    }

    @Test public void oQueCadaMotorGuardava() {
        assertEquals("/sdcard/Forja/Wii U/Dados/customDrivers/driver-1&2", doSettingsWiiU("<content>\n<custom_driver_path>/sdcard/Forja/Wii U/Dados/customDrivers/driver-1&amp;2</custom_driver_path></content>"));
        assertNull(doSettingsWiiU("<custom_driver_path></custom_driver_path>")); assertNull(doSettingsWiiU("<custom_driver_path/>")); assertNull(doSettingsWiiU(null));
        assertEquals("/x/driver-7", doPerfilWiiU("# jogo\n[Graphics]\nmode = 1\n[AndroidDriver]\nmode = 2\ncustomPath = /x/driver-7\n"));
        assertEquals(SISTEMA, doPerfilWiiU("[AndroidDriver]\nmode = 1\n"));
        assertNull(doPerfilWiiU("[AndroidDriver]\nmode = 0\n")); assertNull(doPerfilWiiU("[CPU]\ncpuMode = 1\n"));
        assertEquals("libvulkan_freedreno.so", doIni("[Hardware]\nVSync = True\n[Settings]\nDriverLibName = libvulkan_freedreno.so\n", "Settings", "DriverLibName"));
        assertNull(doIni("[Settings]\nDriverLibName = \n", "Settings", "DriverLibName"));
    }

    @Test public void aMarcaDeQueEstaAbrindo() throws Exception {
        File d = tmp.getRoot();
        assertNull(abriu(d, ":ps2"));
        abrindo(d, ":ps2", "PS2", "SLUS-20312", "Turnip_A", "12", 1700000000000L);
        assertArrayEquals(new String[] {"PS2", "SLUS-20312", "Turnip_A", "12", "1700000000000"}, abriu(d, ":ps2"));
        assertNull("um processo não vê a marca do outro", abriu(d, ":dolphin"));
        andou(d, ":ps2");
        assertNull(abriu(d, ":ps2"));
    }
}
