// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.util.Log;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.forja.core.Contrato;
import app.forja.core.DiscoPs2;
import app.forja.core.Mistura;
import app.forja.core.Pastas;
import app.forja.core.TitulosPs2;

/** The PS2 games on the phone: each disc's serial, its name from the core's game list, its folder and its cover */
final class JogosPs2 {
    private JogosPs2() {}

    static final class Jogo {
        final File arquivo; final String serial, nome; final long tamanho; final boolean ps1;
        Jogo(File a, String s, String n, long t, boolean p) { arquivo = a; serial = s; nome = n; tamanho = t; ps1 = p; }
        String formato() { String n = arquivo.getName(); return n.substring(n.lastIndexOf('.') + 1).toUpperCase(Locale.ROOT); }
        /** What its memory, its folder and its choices are kept by: the serial, or the file's name for a homebrew without one */
        String chave() { return serial != null ? serial : arquivo.getName(); }
        File pasta() { return serial == null ? null : Forja.PASTAS.achar(Pastas.Console.PS2, serial); }
        String regiao() {
            if (serial == null || serial.length() < 3) return "";
            switch (serial.charAt(2)) {
                case 'U': return "EUA";
                case 'E': return "Europa";
                case 'P': return "Japão";
                case 'K': return "Coreia";
                case 'C': return "China";
                case 'A': return "Ásia";
                default: return "";
            }
        }
    }

    static volatile List<Jogo> lista = Collections.emptyList();
    static volatile boolean varrendo, varreu;

    private static final Set<String> DISCOS = new HashSet<>(Arrays.asList("iso", "chd", "cso", "zso", "gz", "bin", "img", "mdf", "nrg", "dump", "elf", "m3u"));

    /** Arquivos de jogos que não estão na lista com o nome deles: as faixas de um CUE e os discos de um M3U */
    static volatile Set<File> pedacos = Collections.emptySet();

    private static boolean lendo, denovo;
    static void varre(Context c) { varre(c, false); }
    /** quieto: a tela não diz que está lendo, e só muda se a lista mudou (Vigia) */
    static void varre(Context c, boolean quieto) {
        if (!Forja.acesso()) return;
        Context app = c.getApplicationContext();
        if (!quieto) { varrendo = true; Forja.mudou(); }
        synchronized (DISCOS) { if (lendo) { denovo = true; return; } lendo = true; }
        Forja.FUNDO.execute(() -> {
            for (boolean mais = true; mais; ) {
                try {
                    String m = Vigia.marca(app, Vigia.PS2);
                    List<Jogo> l = le(app);
                    if (!quieto || !mesma(l, lista)) lista = l;
                    varreu = true;
                    Vigia.leu(Vigia.PS2, m);
                    Separa.depois(app);
                } catch (RuntimeException e) { Log.w(Forja.TAG, "jogos de PS2: " + e); }
                synchronized (DISCOS) { mais = denovo; denovo = false; if (!mais) { lendo = false; varrendo = false; } }
            }
            Forja.mudou();
        });
    }

    private static boolean mesma(List<Jogo> a, List<Jogo> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) { Jogo x = a.get(i), y = b.get(i); if (!x.arquivo.equals(y.arquivo) || x.tamanho != y.tamanho || !x.chave().equals(y.chave()) || !x.nome.equals(y.nome)) return false; }
        return true;
    }

    private static List<Jogo> le(Context c) {
        List<File> fs = new ArrayList<>(), ms = new ArrayList<>();
        Set<File> fora = new HashSet<>();
        for (File p : PastasDeJogos.proprias(c, Pastas.Console.PS2)) anda(p, 0, fs, fora, false);
        for (File p : PastasDeJogos.mistas(c, Pastas.Console.PS2)) anda(p, 0, ms, fora, true);
        Set<File> unicos = new java.util.LinkedHashSet<>(fs), mistos = new HashSet<>();   // numa pasta de todos os consoles, só vale o disco que diz que é de PS2
        for (File f : ms) if (unicos.add(f)) mistos.add(f);
        fs = new ArrayList<>(unicos);
        fs.removeIf(f -> fora.contains(f) || PastasDeJogos.repetido(c, Pastas.Console.PS2, f));
        pedacos = fora;
        // what is known of a disc is kept by its path, size and time: only new ones are opened
        File guarda = new File(c.getFilesDir(), "ps2-jogos.json");
        JSONObject antes = new JSONObject(), agora = new JSONObject();
        try { antes = new JSONObject(new String(Files.readAllBytes(guarda.toPath()), StandardCharsets.UTF_8)); } catch (IOException | JSONException e) { /* first time */ }
        Map<File, String[]> achado = new HashMap<>();   // serial or "", "1" for PS1, name or ""
        Set<String> semNome = new HashSet<>();
        for (File f : fs) {
            boolean misto = mistos.contains(f);
            String k = (misto ? "misto|" : "") + f.getPath() + "|" + f.length() + "|" + f.lastModified();
            JSONArray a = antes.optJSONArray(k);
            String[] v = a != null && a.length() == 3 ? new String[] {a.optString(0), a.optString(1), a.optString(2)} : misto ? misto(c, f) : serial(c, f);
            achado.put(f, v);
            if (!v[0].isEmpty() && v[2].isEmpty()) semNome.add(v[0]);
        }
        Map<String, String> nomes = Collections.emptyMap();
        if (!semNome.isEmpty()) try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("GameIndex.yaml"), StandardCharsets.UTF_8), 1 << 16)) {
            nomes = TitulosPs2.ler(r, semNome);
        } catch (IOException e) { Log.w(Forja.TAG, "GameIndex: " + e); }
        List<Jogo> out = new ArrayList<>();
        for (File f : fs) {
            String[] v = achado.get(f);
            String n = v[2].isEmpty() ? nomes.getOrDefault(v[0], "") : v[2];
            // sem código e mexido há pouco: talvez ainda esteja sendo copiado, então é aberto de novo na próxima leitura
            if (!v[0].isEmpty() || System.currentTimeMillis() - f.lastModified() > 60_000) try { agora.put((mistos.contains(f) ? "misto|" : "") + f.getPath() + "|" + f.length() + "|" + f.lastModified(), new JSONArray(Arrays.asList(v[0], v[1], n))); } catch (JSONException e) { /* not kept */ }
            if (v[1].equals(NAO)) continue;
            String s = v[0].isEmpty() ? null : v[0];
            Jogo j = new Jogo(f, s, n.isEmpty() ? limpo(f.getName()) : n, f.length(), v[1].equals("1"));
            out.add(j);
            if (s != null) try { Forja.PASTAS.criarJogo(Pastas.Console.PS2, j.nome, s); } catch (IOException e) { Log.w(Forja.TAG, s + ": " + e); }
        }
        try { Files.write(guarda.toPath(), agora.toString().getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { /* read again next time */ }
        out.sort((a, b) -> a.nome.compareToIgnoreCase(b.nome));
        return out;
    }

    /** "God of War II (USA) [v1.0]" without what stands in brackets */
    static String limpo(String arquivo) {
        int i = arquivo.lastIndexOf('.');
        String n = (i > 0 ? arquivo.substring(0, i) : arquivo).replaceAll("[\\[(][^\\])]*[\\])]", " ").replace('_', ' ').replaceAll("\\s+", " ").trim();
        return n.isEmpty() ? arquivo : n;
    }

    private static void anda(File d, int fundo, List<File> out, Set<File> fora, boolean mista) {
        File[] l = d.listFiles();
        if (l == null) return;
        Arrays.sort(l);
        for (File f : l) {
            String n = f.getName();
            if (n.startsWith(".")) continue;
            if (f.isDirectory()) { if (fundo < 4 && (!mista || Mistura.entra(Pastas.Console.PS2, f))) anda(f, fundo + 1, out, fora, mista); continue; }
            int p = n.lastIndexOf('.');
            String e = p < 0 ? "" : n.substring(p + 1).toLowerCase(Locale.ROOT);
            if (e.equals("cue")) faixas(f, fora);
            if (e.equals("m3u")) for (File x : discos(f)) fora.add(x);
            if (!DISCOS.contains(e) || e.equals("bin") && f.length() < 8 << 20 || f.length() == 0) continue;
            if (e.equals("gz") && !n.toLowerCase(Locale.ROOT).matches(".*\\.(iso|bin|img)\\.gz") && f.length() < 32 << 20) continue;
            out.add(f);
        }
    }

    private static final Pattern FAIXA = Pattern.compile("(?im)^\\s*FILE\\s+(?:\"([^\"]+)\"|(\\S+))");

    /** Only a sheet's first track is the game: the others are its music */
    private static void faixas(File cue, Set<File> fora) {
        if (cue.length() > 1 << 20) return;
        try {
            Matcher m = FAIXA.matcher(new String(Files.readAllBytes(cue.toPath()), StandardCharsets.UTF_8));
            for (int i = 0; m.find(); i++) if (i > 0) fora.add(new File(cue.getParentFile(), new File(m.group(1) != null ? m.group(1) : m.group(2)).getName()));
        } catch (IOException e) { /* the tracks show */ }
    }

    static List<File> discos(File m3u) {
        List<File> out = new ArrayList<>();
        if (m3u.length() > 1 << 20) return out;
        try {
            for (String l : new String(Files.readAllBytes(m3u.toPath()), StandardCharsets.UTF_8).split("\\R")) {
                l = l.trim();
                if (l.isEmpty() || l.startsWith("#")) continue;
                File f = l.startsWith("/") ? new File(l) : new File(m3u.getParentFile(), l.replace('\\', '/'));
                if (f.isFile()) out.add(f);
            }
        } catch (IOException e) { /* none */ }
        return out;
    }

    /** No lugar do sinal de PS1: o arquivo não é um jogo de PS2 */
    private static final String NAO = "x";

    /** O mesmo, numa pasta de todos os consoles: na dúvida, não é daqui */
    private static String[] misto(Context c, File f) {
        String n = f.getName().toLowerCase(Locale.ROOT);
        String[] nao = {"", NAO, ""};
        if (n.endsWith(".elf")) return Mistura.programaPs2(f) ? new String[] {"", "", ""} : nao;
        if (n.endsWith(".m3u")) { List<File> l = discos(f); return l.isEmpty() ? nao : misto(c, l.get(0)); }
        if (!n.endsWith(".chd") && !n.endsWith(".nrg")) try {
            DiscoPs2 d = DiscoPs2.ler(f, false);
            return new String[] {d.serial == null ? "" : d.serial, d.ps1 ? "1" : "", ""};
        } catch (IOException | RuntimeException e) { /* o leitor do núcleo abre mais formatos */ }
        // um arquivo pequeno ou de outro console não é perguntado a ele
        if (f.length() < 8 << 20 || !n.matches(".*\\.(chd|nrg|mdf|iso|bin|img|cso|zso)") || Mistura.discoDeOutro(f)) return nao;
        String[] v = serial(c, f);
        return v[0].isEmpty() || !v[0].matches("S[CL].*|PBPX.*|PAPX.*|PCPX.*|TCPS.*|ALCH.*|GUST.*|CPCS.*|HSN.*|ROSE.*|TCES.*|TLES.*|TCUS.*|TLUS.*") ? nao : v;
    }

    /** Se este jogo seria o mesmo numa pasta de todos os consoles */
    static boolean igual(Context c, Jogo j) { String[] v = misto(c, j.arquivo); return !v[1].equals(NAO) && v[0].equals(j.serial == null ? "" : j.serial); }

    private static String[] serial(Context c, File f) {
        String n = f.getName().toLowerCase(Locale.ROOT);
        if (n.endsWith(".elf")) return new String[] {"", "", ""};
        if (n.endsWith(".m3u")) { List<File> l = discos(f); if (l.isEmpty()) return new String[] {"", "", ""}; f = l.get(0); n = f.getName().toLowerCase(Locale.ROOT); }
        if (!n.endsWith(".chd") && !n.endsWith(".nrg")) try {
            DiscoPs2 d = DiscoPs2.ler(f, false);
            if (d.serial != null) return new String[] {d.serial, d.ps1 ? "1" : "", ""};
        } catch (IOException | RuntimeException e) { Log.i(Forja.TAG, f.getName() + ": " + e.getMessage()); }
        try {
            Bundle b = Forja.pergunta(c, Contrato.LEITOR, "serial", f.getPath());
            String s = b == null ? null : b.getString("serial");
            if (s != null && DiscoPs2.serial(s) != null) return new String[] {DiscoPs2.serial(s), b.getBoolean("ps1") ? "1" : "", ""};
        } catch (android.os.RemoteException | RuntimeException e) { Log.w(Forja.TAG, "leitor: " + e); }
        String s = DiscoPs2.serial(f.getName());
        return new String[] {s == null ? "" : s, "", ""};
    }

    // ---- When each was played ----

    static long jogado(Context c, Jogo j) { return Forja.prefs(c).getLong("ps2_jogado_" + j.chave(), 0); }
    static void jogou(Context c, Jogo j) { Forja.prefs(c).edit().putLong("ps2_jogado_" + j.chave(), System.currentTimeMillis()).apply(); }

    /** Quanto tempo o jogo já rodou, que o processo do PS2 anota (Ponte.kt) */
    static long tempo(Context c, Jogo j) { return j.serial == null ? 0 : tempo(c, j.serial); }
    static long tempo(Context c, String serial) {
        try { return Long.parseLong(new String(Files.readAllBytes(new File(c.getFilesDir(), "ps2-tempo/" + serial).toPath()), StandardCharsets.UTF_8).trim()); }
        catch (IOException | NumberFormatException e) { return 0; }
    }
    /** O tempo que veio com um save de outro aparelho */
    static void tempo(Context c, String serial, long ms) throws IOException {
        File f = new File(c.getFilesDir(), "ps2-tempo/" + serial);
        File d = f.getParentFile();
        if (d.isDirectory() || d.mkdirs()) Files.write(f.toPath(), String.valueOf(ms).getBytes(StandardCharsets.UTF_8));
    }

    // ---- Covers ----

    private static final LruCache<String, Bitmap> CAPAS = new LruCache<String, Bitmap>((int) Math.min(64 << 20, Runtime.getRuntime().maxMemory() / 8)) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static final ExecutorService REDE = Executors.newFixedThreadPool(3, r -> { Thread t = new Thread(r, "forja-capas"); t.setPriority(Thread.MIN_PRIORITY); return t; });

    static boolean baixaCapas(Context c) { return Forja.prefs(c).getBoolean("ps2_capas", true); }

    interface Capa { void veio(Bitmap b); }

    /** The game's cover: an image named capa in its folder, else the one ARMSX2 shows too (github.com/xlenore/ps2-covers), kept in the app. Called back on the screen's thread */
    /** O arquivo da capa que já está no aparelho, null sem uma */
    static File arquivoDaCapa(Context c, Jogo j) {
        File d = j.pasta();
        if (d != null) for (String e : new String[] {"jpg", "png", "jpeg", "webp"}) if (new File(d, "capa." + e).isFile()) return new File(d, "capa." + e);
        File f = new File(c.getFilesDir(), "capas-ps2/" + j.serial + ".jpg");
        return j.serial != null && f.isFile() ? f : null;
    }

    static void capa(Context ctx, Jogo j, Capa quando) {
        if (j.serial == null) return;
        Bitmap b = CAPAS.get(j.serial);
        if (b != null) { quando.veio(b); return; }
        Context c = ctx.getApplicationContext();
        REDE.execute(() -> {
            Bitmap x = CAPAS.get(j.serial);
            File minha = null, d = j.pasta();
            if (d != null) for (String e : new String[] {"jpg", "png", "jpeg", "webp"}) if (minha == null && new File(d, "capa." + e).isFile()) minha = new File(d, "capa." + e);
            File f = minha != null ? minha : new File(c.getFilesDir(), "capas-ps2/" + j.serial + ".jpg");
            if (x == null && !f.isFile() && baixaCapas(c)) baixa(c, j, f);
            if (x == null && f.isFile()) x = pequena(f);
            if (x == null) return;
            CAPAS.put(j.serial, x);
            Bitmap y = x;
            Forja.TELA.post(() -> quando.veio(y));
        });
    }

    static void esqueceCapa(Jogo j) { if (j.serial != null) CAPAS.remove(j.serial); }

    private static Bitmap pequena(File f) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        o.inSampleSize = 1;
        while (o.outWidth / (o.inSampleSize * 2) >= 360) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    private static void baixa(Context c, Jogo j, File f) {
        SharedPreferences p = c.getSharedPreferences("forja_capas", Context.MODE_PRIVATE);
        if (System.currentTimeMillis() - p.getLong(j.serial, 0) < 7 * 86_400_000L) return;   // not there a week ago
        try {
            HttpURLConnection h = (HttpURLConnection) new URL("https://raw.githubusercontent.com/xlenore/" + (j.ps1 ? "psx" : "ps2") + "-covers/main/covers/default/" + j.serial + ".jpg").openConnection();
            h.setConnectTimeout(8000);
            h.setReadTimeout(12000);
            int r = h.getResponseCode();
            if (r == 200) {
                f.getParentFile().mkdirs();
                File t = new File(f.getPath() + ".parte");
                try (InputStream in = h.getInputStream()) { Files.copy(in, t.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
                if (!t.renameTo(f)) t.delete();
            } else if (r == 404) p.edit().putLong(j.serial, System.currentTimeMillis()).apply();
            h.disconnect();
        } catch (IOException e) { /* no network: next time */ }
    }
}
