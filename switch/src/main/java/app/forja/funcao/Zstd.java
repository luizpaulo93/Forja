// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.funcao;

import java.io.IOException;
import java.io.InputStream;

/** O conteúdo de um fluxo zstd, pelo decodificador da própria Meta (retro/src/main/cpp/zstd, libforjazstd.so): um jogo tem vários GB, e em Java levaria muito mais tempo */
final class Zstd extends InputStream {
    static { System.loadLibrary("forjazstd"); }
    private static native long abre();
    private static native long passo(long z, byte[] in, int de, int n, byte[] out, int para, int cabe);
    private static native void solta(long z);

    private final InputStream in;
    private final byte[] b = new byte[1 << 18];
    private int de, ate;
    private boolean acabou;
    private long z = abre();
    Zstd(InputStream in) throws IOException { this.in = in; if (z == 0) throw new IOException("sem memória"); }

    @Override public int read() throws IOException { byte[] x = new byte[1]; return read(x, 0, 1) < 1 ? -1 : x[0] & 0xff; }
    @Override public int read(byte[] para, int o, int n) throws IOException {
        java.util.Objects.checkFromIndexSize(o, n, para.length);
        if (z == 0) throw new IOException("fechado");
        if (n == 0) return 0;
        while (true) {
            if (de == ate && !acabou) { de = 0; ate = Math.max(0, in.read(b, 0, b.length)); acabou = ate == 0; }
            long r = passo(z, b, de, ate - de, para, o, n);
            if (r < 0) throw new IOException("zstd");
            de += (int) (r >> 32);
            int k = (int) r;
            if (k > 0) return k;
            if (acabou) return -1;
        }
    }
    @Override public void close() { if (z != 0) { solta(z); z = 0; } }
}
