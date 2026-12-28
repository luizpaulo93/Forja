// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;

/**
 * Um cartão de memória de PS2 (.ps2) tem algum save? O núcleo cria um cartão em branco ao abrir um jogo pela primeira vez, e um cartão em branco, por mais novo
 * que seja, nunca pode tomar o lugar de um com saves.
 */
public final class CartaoPs2 {
    private CartaoPs2() {}

    private static final String MARCA = "Sony PS2 Memory Card Format ";

    /** true só com certeza: um cartão que não dá para ler conta como cheio, para não ser ignorado */
    public static boolean vazio(File f) {
        if (!f.isFile() || f.length() == 0) return true;
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            byte[] s = new byte[0x40];
            r.readFully(s);
            if (!new String(s, 0, MARCA.length(), StandardCharsets.ISO_8859_1).equals(MARCA)) return !temAlgo(r);   // sem formatar
            int pagina = u16(s, 0x28), porGrupo = u16(s, 0x2A), grupos = i32(s, 0x30), dados = i32(s, 0x34), raiz = i32(s, 0x3C);
            if (pagina != 512 || porGrupo < 1 || porGrupo > 16 || grupos <= 0 || dados < 0 || raiz < 0) return false;
            // com a correção de erros de cada página (16 bytes) ou sem ela
            long semEcc = (long) grupos * porGrupo * pagina;
            int passo = f.length() >= semEcc / pagina * (pagina + 16) ? pagina + 16 : pagina;
            r.seek((long) (dados + raiz) * porGrupo * passo);
            byte[] e = new byte[0x44];
            r.readFully(e);   // a entrada "." da raiz: o tamanho dela é quantas entradas a raiz tem
            if ((u16(e, 0) & 0x20) == 0 || e[0x40] != '.') return false;
            return i32(e, 4) <= 2;
        } catch (IOException e) { return false; }
    }

    private static boolean temAlgo(RandomAccessFile r) throws IOException {
        r.seek(0);
        byte[] b = new byte[1 << 16];
        for (int n; (n = r.read(b)) > 0; ) for (int i = 0; i < n; i++) if (b[i] != 0 && b[i] != (byte) 0xFF) return true;
        return false;
    }

    private static int u16(byte[] b, int o) { return b[o] & 0xFF | (b[o + 1] & 0xFF) << 8; }
    private static int i32(byte[] b, int o) { return u16(b, o) | u16(b, o + 2) << 16; }
}
