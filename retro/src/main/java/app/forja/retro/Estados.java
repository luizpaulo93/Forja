// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.retro;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * Os pontos salvos de um jogo, em Saves/Estados: "auto", o de onde parou, e os que a pessoa guarda. O arquivo leva o nome e a versão do núcleo, porque um estado
 * só vale no núcleo que o fez; o do cartucho (.srm) vale em qualquer um. A foto vai ao lado, em .png.
 */
final class Estados {
    static final String AUTO = "auto";
    private static final int MARCA = 0x464A4531;   // FJE1
    private final File d; private final String nucleo;
    Estados(File saves, String nucleo) { d = new File(saves, "Estados"); this.nucleo = nucleo; }

    File arquivo(String nome) { return new File(d, nome + ".estado"); }
    long quando(String nome) { return arquivo(nome).lastModified(); }
    Bitmap foto(String nome) { File f = new File(d, nome + ".png"); return f.isFile() ? BitmapFactory.decodeFile(f.getPath()) : null; }

    /** O começo do arquivo, antes do tamanho e do estado comprimido */
    private static byte[] cabeca(String nucleo) throws IOException { ByteArrayOutputStream b = new ByteArrayOutputStream(); DataOutputStream o = new DataOutputStream(b); o.writeInt(MARCA); o.writeUTF(nucleo); return b.toByteArray(); }

    /** e: os bytes do estado, ou o número que Motor.tira() deu */
    synchronized boolean guarda(String nome, Object e, int[] foto, float proporcao) {
        if (e == null) return false;
        try {
            if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) throw new IOException("sem a pasta " + d);
            if (e instanceof Long) {
                File f = arquivo(nome), t = new File(f.getPath() + ".parte");
                if (!Motor.guarda((Long) e, t.getPath(), cabeca(nucleo)) || !t.renameTo(f)) { t.delete(); throw new IOException("não gravei " + f.getName()); }
            } else {
                byte[] q = (byte[]) e;
                ByteArrayOutputStream b = new ByteArrayOutputStream(q.length / 3);
                DataOutputStream o = new DataOutputStream(b);
                o.write(cabeca(nucleo)); o.writeInt(q.length);
                try (OutputStream z = new DeflaterOutputStream(o, new java.util.zip.Deflater(4))) { z.write(q); }
                poe(arquivo(nome), b.toByteArray());
            }
            if (foto != null && foto.length > 2) {
                Bitmap x = Bitmap.createBitmap(foto, 2, foto[0], foto[0], foto[1], Bitmap.Config.ARGB_8888);
                int alto = 270, larg = Math.max(1, Math.round(alto * proporcao));
                Bitmap y = Bitmap.createScaledBitmap(x, larg, alto, true);
                ByteArrayOutputStream p = new ByteArrayOutputStream();
                y.compress(Bitmap.CompressFormat.PNG, 90, p);
                poe(new File(d, nome + ".png"), p.toByteArray());
            }
            return true;
        } catch (IOException | RuntimeException x) { Log.w("Forja", "estado " + nome + ": " + x); return false; }
    }

    /** Por inteiro ou nada: um aparelho que desliga no meio não estraga o ponto de antes */
    private static void poe(File f, byte[] b) throws IOException {
        File t = new File(f.getPath() + ".parte");
        Files.write(t.toPath(), b);
        if (!t.renameTo(f)) { t.delete(); throw new IOException("troca de " + f.getName()); }
    }

    /** null quando não há ou não serve; motivo[0] diz por quê */
    byte[] le(String nome, String[] motivo) {
        File f = arquivo(nome);
        if (!f.isFile()) return null;
        try (DataInputStream i = new DataInputStream(new ByteArrayInputStream(Files.readAllBytes(f.toPath())))) {
            if (i.readInt() != MARCA) throw new IOException("não é um ponto salvo do Forja");
            String n = i.readUTF();
            if (!n.equals(nucleo)) { motivo[0] = "ele foi salvo com outro modo de tela ou outra versão do app"; return null; }
            byte[] b = new byte[i.readInt()];
            new DataInputStream(new InflaterInputStream(i)).readFully(b);
            return b;
        } catch (IOException | RuntimeException e) { motivo[0] = "o arquivo está estragado"; Log.w("Forja", "estado " + nome + ": " + e); return null; }
    }

    /** Volta a um ponto de um console de memória grande, direto do arquivo */
    boolean volta(String nome, String[] motivo) {
        File f = arquivo(nome);
        if (!f.isFile()) return false;
        try (DataInputStream i = new DataInputStream(new java.io.BufferedInputStream(new java.io.FileInputStream(f)))) {
            if (i.readInt() != MARCA) throw new IOException("não é um ponto salvo do Forja");
            if (!i.readUTF().equals(nucleo)) { motivo[0] = "ele foi salvo com outra versão do app"; return false; }
            return Motor.voltaDe(f.getPath(), cabeca(nucleo).length);
        } catch (IOException e) { motivo[0] = "o arquivo está estragado"; Log.w("Forja", "estado " + nome + ": " + e); return false; }
    }

    /** Ao abrir o jogo, os dois pontos anteriores ficam guardados ao lado */
    synchronized void gira() {
        File a = arquivo(AUTO), b = arquivo("auto.1"), c = arquivo("auto.2");
        if (!a.isFile() || b.isFile() && b.lastModified() == a.lastModified()) return;
        if (b.isFile()) b.renameTo(c);
        try { Files.copy(a.toPath(), b.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.COPY_ATTRIBUTES); } catch (IOException e) { Log.w("Forja", "ponto anterior: " + e); }
    }

    void apaga(String nome) { arquivo(nome).delete(); new File(d, nome + ".png").delete(); }
}
