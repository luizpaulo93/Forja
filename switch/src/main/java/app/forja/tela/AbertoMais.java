// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Que jogo está aberto em cada processo de núcleo, dito por ele mesmo. Só vale enquanto o processo existe */
public final class AbertoMais {
    private AbertoMais() {}
    private static File f(Context c, String processo) { return new File(c.getFilesDir(), "mais-aberto/" + processo); }
    public static void abriu(Context c, String processo, String chave) {
        try { File x = f(c, processo); x.getParentFile().mkdirs(); Files.write(x.toPath(), chave.getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { /* a biblioteca só espera um pouco mais */ }
    }
    public static void fechou(Context c, String processo) { f(c, processo).delete(); }
    static String qual(Context c, String processo) { try { return new String(Files.readAllBytes(f(c, processo).toPath()), StandardCharsets.UTF_8); } catch (IOException e) { return null; } }
}
