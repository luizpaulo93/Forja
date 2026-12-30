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

/** Os saves de cada console para o arquivo único: o do próprio jogo e o ponto exato em que ele parou */
final class SavesMais {
    private SavesMais() {}
    static final String PONTO = "ponto.autosave";

    static void soma(Context c, List<SavesForja.Local> out) {
        for (JogosMais.Jogo j : JogosMais.lista) {
            File d = j.pasta();
            if (d == null || Mais.de(j.console) == null) continue;
            if (j.console == Console.WIIU) {
                if (j.chave.length() != 16) continue;
                out.add(new DeWiiU(c, j, false));
                if (WiiU.valor(c, j.chave, WiiU.LEVA).equals("1")) out.add(new DeWiiU(c, j, true));
                continue;
            }
            if (Dolphin.meu(j.console)) {
                out.add(new DeDolphin(c, j, new File(d, Pastas.SAVES), false));
                if (Mais.de(j.console).valor(c, j.chave, Dolphin.LEVA).equals("1")) out.add(new DeDolphin(c, j, new File(d, Pastas.SAVES), true));
                continue;
            }
            if (j.console == Console.PSP) {
                out.add(new DePasta(c, j, Psp.saves(new File(d, Pastas.SAVES)), "psp", "PSP"));
                if (Psp.valor(c, j.chave, Psp.LEVA).equals("1")) out.add(new DeCartucho(c, j, new File(d, Pastas.SAVES), true));
                continue;
            }
            if (j.console == Console.VITA) { out.add(new DePasta(c, j, Vita.save(j.chave), "vita", "PS Vita")); continue; }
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

    /** O save do Wii U é uma pasta na memória do console, e o ponto exato, um arquivo do motor */
    private static final class DeWiiU extends SavesForja.Local {
        final Context c; final JogosMais.Jogo j; final boolean ponto;
        DeWiiU(Context c, JogosMais.Jogo j, boolean ponto) { super("wiiu/" + j.chave + "/" + (ponto ? "estado " + PONTO : "save"), j.nome, null, true); this.c = c; this.j = j; this.ponto = ponto; }
        @Override Map<String, File> arquivos() {
            if (ponto) { File f = WiiU.ponto(j.chave); return f.length() > 0 ? Collections.singletonMap("ponto.fsst", f) : Collections.emptyMap(); }
            Map<String, File> m = new java.util.LinkedHashMap<>();
            junta(new File(WiiU.save(j.chave), "user"), "user", m);
            return m;
        }
        private static void junta(File d, String rel, Map<String, File> m) {
            File[] l = d.listFiles();
            if (l == null) return;
            java.util.Arrays.sort(l);
            for (File f : l) if (f.isDirectory()) junta(f, rel + "/" + f.getName(), m); else if (!f.getName().startsWith(".")) m.put(rel + "/" + f.getName(), f);
        }
        @Override boolean aberto() { return AbreMais.aberto(c, ":wiiu"); }
        @Override void entra(File de, File trabalho) throws IOException {
            if (aberto()) throw new IOException("o jogo está aberto");
            if (ponto) { copia(new File(de, "ponto.fsst"), WiiU.ponto(j.chave)); return; }
            File novo = new File(de, "user"), d = WiiU.save(j.chave), n = new File(d, ".user.parte"), v = new File(d, ".user.antes"), u = new File(d, "user");
            if (!novo.isDirectory()) throw new IOException("o save guardado não é de Wii U");
            AbreMais.apaga(n); n.delete(); AbreMais.apaga(v); v.delete();
            copiaPasta(novo, n);
            if (u.exists() && !u.renameTo(v)) throw new IOException("não consegui trocar o save");
            if (!n.renameTo(u)) { v.renameTo(u); throw new IOException("não consegui trocar o save"); }
            AbreMais.apaga(v); v.delete();
        }
        private static void copiaPasta(File de, File para) throws IOException {
            if (!para.isDirectory() && !para.mkdirs() && !para.isDirectory()) throw new IOException("não consegui criar " + para);
            File[] l = de.listFiles();
            if (l != null) for (File f : l) if (f.isDirectory()) copiaPasta(f, new File(para, f.getName())); else copia(f, new File(para, f.getName()));
        }
        private static void copia(File de, File para) throws IOException {
            File d = para.getParentFile();
            if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) throw new IOException("não consegui criar " + d);
            File t = new File(d, "." + para.getName() + ".parte");
            try { Files.copy(de.toPath(), t.toPath(), StandardCopyOption.REPLACE_EXISTING); t.setLastModified(System.currentTimeMillis()); Files.move(t.toPath(), para.toPath(), StandardCopyOption.REPLACE_EXISTING); } finally { t.delete(); }
        }
        @Override long jogado() { return JogosMais.tempo(c, j); }
        @Override void jogado(long ms) { JogosMais.tempo(c, j, ms); }
        @Override String versao() { return ponto ? WiiU.NUCLEO : "wiiu"; }
    }

    /** O save do GameCube são os arquivos .gci na pasta Saves do jogo; o do Wii, a pasta dele na memória do console; e o ponto exato, um arquivo do motor */
    private static final class DeDolphin extends SavesForja.Local {
        final Context c; final JogosMais.Jogo j; final File saves; final boolean ponto;
        DeDolphin(Context c, JogosMais.Jogo j, File saves, boolean ponto) { super(j.console.name().toLowerCase(Locale.ROOT) + "/" + j.chave + "/" + (ponto ? "estado " + PONTO : "save"), j.nome, null, true); this.c = c; this.j = j; this.saves = saves; this.ponto = ponto; }
        private File alvo() { return new File(saves, "Estados/auto.dolphin"); }
        private File base() { return j.console == Console.WII ? Dolphin.saveWii(j.chave) : saves; }
        private static boolean gci(File f) { return f.isFile() && !f.getName().startsWith(".") && f.getName().toLowerCase(Locale.ROOT).endsWith(".gci"); }
        @Override Map<String, File> arquivos() {
            if (ponto) return alvo().length() > 0 ? Collections.singletonMap("ponto.dolphin", alvo()) : Collections.emptyMap();
            Map<String, File> m = new java.util.LinkedHashMap<>();
            File b = base();
            if (b == null) return m;
            if (j.console == Console.WII) { DeWiiU.junta(b, "data", m); return m; }
            File[] l = b.listFiles(DeDolphin::gci);
            if (l != null) { java.util.Arrays.sort(l); for (File f : l) m.put("gci/" + f.getName(), f); }
            return m;
        }
        @Override boolean aberto() { return AbreMais.aberto(c, ":dolphin"); }
        @Override void entra(File de, File trabalho) throws IOException {
            if (aberto()) throw new IOException("um jogo de Wii ou de GameCube está aberto");
            if (ponto) { DeWiiU.copia(new File(de, "ponto.dolphin"), alvo()); new File(saves, "Estados/auto.txt").delete(); new File(saves, "Estados/tentando").delete(); return; }
            File b = base();
            if (b == null) throw new IOException("este jogo não tem um lugar para o save");
            if (j.console == Console.WII) {
                File novo = new File(de, "data"), n = new File(b.getParentFile(), ".data.parte"), v = new File(b.getParentFile(), ".data.antes");
                if (!novo.isDirectory()) throw new IOException("o save guardado não é de Wii");
                AbreMais.apaga(n); n.delete(); AbreMais.apaga(v); v.delete();
                DeWiiU.copiaPasta(novo, n);
                if (b.exists() && !b.renameTo(v)) throw new IOException("não consegui trocar o save");
                if (!n.renameTo(b)) { v.renameTo(b); throw new IOException("não consegui trocar o save"); }
                AbreMais.apaga(v); v.delete();
                return;
            }
            File[] l = new File(de, "gci").listFiles(File::isFile), velhos = b.listFiles(DeDolphin::gci);
            if (l == null || l.length == 0) throw new IOException("o save guardado não é de GameCube");
            java.util.Set<String> ficam = new java.util.HashSet<>();
            for (File f : l) { DeWiiU.copia(f, new File(b, f.getName())); ficam.add(f.getName()); }
            if (velhos != null) for (File f : velhos) if (!ficam.contains(f.getName())) f.delete();   // os de antes estão no histórico
        }
        @Override long jogado() { return JogosMais.tempo(c, j); }
        @Override void jogado(long ms) { JogosMais.tempo(c, j, ms); }
        @Override String versao() { return ponto ? Dolphin.NUCLEO : j.console.name().toLowerCase(Locale.ROOT); }
    }

    /** O save do PSP, a pasta SAVEDATA do jogo com uma pasta para cada save, e o do PS Vita, a pasta do jogo na memória do console */
    private static final class DePasta extends SavesForja.Local {
        final Context c; final JogosMais.Jogo j; final File base; final String console, nome;
        DePasta(Context c, JogosMais.Jogo j, File base, String console, String nome) { super(console + "/" + j.chave + "/save", j.nome, null, true); this.c = c; this.j = j; this.base = base; this.console = console; this.nome = nome; }
        @Override Map<String, File> arquivos() { Map<String, File> m = new java.util.LinkedHashMap<>(); DeWiiU.junta(base, "SAVEDATA", m); return m; }
        @Override boolean aberto() { return AbreMais.aberto(c, ":" + console); }
        @Override void entra(File de, File trabalho) throws IOException {
            if (aberto()) throw new IOException("um jogo de " + nome + " está aberto");
            File novo = new File(de, "SAVEDATA"), n = new File(base.getParentFile(), "." + base.getName() + ".parte"), v = new File(base.getParentFile(), "." + base.getName() + ".antes");
            if (!novo.isDirectory()) throw new IOException("o save guardado não é de " + nome);
            AbreMais.apaga(n); n.delete(); AbreMais.apaga(v); v.delete();
            DeWiiU.copiaPasta(novo, n);
            if (base.exists() && !base.renameTo(v)) throw new IOException("não consegui trocar o save");
            if (!n.renameTo(base)) { v.renameTo(base); throw new IOException("não consegui trocar o save"); }
            AbreMais.apaga(v); v.delete();
        }
        @Override long jogado() { return JogosMais.tempo(c, j); }
        @Override void jogado(long ms) { JogosMais.tempo(c, j, ms); }
        @Override String versao() { return console; }
    }

    static String nucleo(Context c, JogosMais.Jogo j) { return j.console == Console.PSP ? Psp.NUCLEO : j.console == Console.N64 ? N64.NUCLEO : Snes.NUCLEOS[Snes.larga(Snes.valor(c, j.chave, Snes.PROPORCAO)) ? 1 : 0]; }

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
