// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import app.forja.core.Cartucho;
import app.forja.core.Pastas;
import app.forja.core.Pastas.Console;

/** Os saves do Super Nintendo e do Nintendo 64 para o arquivo único: o cartucho (.srm) e o ponto exato em que o jogo parou, os dois na pasta Saves do jogo */
final class SavesMais {
    private SavesMais() {}
    static final String PONTO = "ponto.autosave";

    static void soma(Context c, List<SavesForja.Local> out) {
        for (JogosMais.Jogo j : JogosMais.lista) {
            File d = j.pasta();
            if (d == null || j.console == Console.WIIU || Mais.de(j.console) == null) continue;
            out.add(new DeCartucho(c, j, new File(d, Pastas.SAVES), false));
            out.add(new DeCartucho(c, j, new File(d, Pastas.SAVES), true));
        }
    }

    private static final class DeCartucho extends SavesForja.Local {
        final Context c; final JogosMais.Jogo j; final File saves; final boolean ponto;
        DeCartucho(Context c, JogosMais.Jogo j, File saves, boolean ponto) {
            super(j.console.name().toLowerCase(Locale.ROOT) + "/" + j.chave + "/" + (ponto ? "estado " + PONTO : "cartucho"), j.nome, null, true);
            this.c = c; this.j = j; this.saves = saves; this.ponto = ponto;
        }
        /** Onde o núcleo lê e escreve. O nome do .srm é o do arquivo do jogo neste aparelho */
        private File alvo() {
            if (ponto) return new File(saves, "Estados/auto.estado");
            String n = j.arquivo.getName(); int i = n.lastIndexOf('.');
            return new File(saves, (i > 0 ? n.substring(0, i) : n) + ".srm");
        }
        @Override Map<String, File> arquivos() { File f = alvo(); return !f.isFile() || f.length() == 0 || !ponto && vazio(f) ? Collections.emptyMap() : Collections.singletonMap(ponto ? "ponto.estado" : "cartucho.srm", f); }
        @Override boolean aberto() { return AbreMais.aberto(c, AbreMais.processo(j.console)) && (AbertoMais.qual(c, AbreMais.processo(j.console).substring(1)) == null || j.chave.equals(AbertoMais.qual(c, AbreMais.processo(j.console).substring(1)))); }
        /** A data fica a de agora: entre o cartucho e o ponto vale o mais novo, então um cartucho que chega sozinho passa na frente do ponto daqui */
        @Override void entra(File de, File trabalho) throws IOException {
            File[] l = de.listFiles(File::isFile);
            if (l == null || l.length != 1) throw new IOException("o save guardado não é de um cartucho");
            if (aberto()) throw new IOException("o jogo está aberto");
            File f = alvo(), d = f.getParentFile();
            if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) throw new IOException("não consegui criar " + d);
            File t = new File(d, "." + f.getName() + ".parte");
            try { Files.copy(l[0].toPath(), t.toPath(), StandardCopyOption.REPLACE_EXISTING); t.setLastModified(System.currentTimeMillis()); Files.move(t.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING); } finally { t.delete(); }
            if (ponto) new File(d, "auto.png").delete();
        }
        @Override long jogado() { return JogosMais.tempo(c, j); }
        @Override void jogado(long ms) { JogosMais.tempo(c, j, ms); }
        /** O núcleo que fez o ponto que está no arquivo; sem um, o que este aparelho usaria */
        @Override String versao() { String v = ponto ? marca(alvo()) : ""; return v != null ? v : nucleo(c, j); }
    }

    static String nucleo(Context c, JogosMais.Jogo j) { return j.console == Console.N64 ? N64.NUCLEO : Snes.NUCLEOS[Snes.larga(Snes.valor(c, j.chave, Snes.PROPORCAO)) ? 1 : 0]; }

    /** O começo de um ponto salvo (app.forja.retro.Estados): a marca e o núcleo */
    private static String marca(File f) {
        try (DataInputStream i = new DataInputStream(new FileInputStream(f))) { return i.readInt() == 0x464A4531 ? i.readUTF() : null; } catch (IOException e) { return null; }
    }

    /** Um cartucho em que nada foi gravado: todo em 00 ou todo em FF */
    private static boolean vazio(File f) {
        try {
            byte[] b = Files.readAllBytes(f.toPath());
            for (byte x : b) if (x != 0 && x != -1) return false;
            return true;
        } catch (IOException e) { return true; }
    }
}
