// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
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

import app.forja.core.BancoJogos;
import app.forja.core.Cartucho;
import app.forja.core.Contrato;
import app.forja.core.Pastas;
import app.forja.core.Pastas.Console;

/** Os jogos de Super Nintendo, Nintendo 64, Wii U, GameCube, Wii, PSP e PS Vita no aparelho: o conteúdo diz de que console é, o banco diz o nome, e a capa vem sozinha */
public final class JogosMais {
    private JogosMais() {}

    public static final Console[] CONSOLES = {Console.PSP, Console.VITA, Console.WII, Console.GAMECUBE, Console.WIIU, Console.N64, Console.SNES};

    public static final class Jogo {
        public final Console console; public final File arquivo; public final String chave, nome, regiao, codigo; public final long tamanho; final String capa;
        Jogo(Console c, File a, String k, String n, String r, String cod, long t, String capa) { console = c; arquivo = a; chave = k; nome = n; regiao = r; codigo = cod; tamanho = t; this.capa = capa; }
        String id() { return JogosMais.id(console, chave); }
        File pasta() { return Forja.PASTAS.achar(console, chave); }
        String formato() { return arquivo.isDirectory() ? "Pasta" : Cartucho.ext(arquivo.getName()).toUpperCase(Locale.ROOT); }
    }
    static String id(Console c, String chave) { return c.name().toLowerCase(Locale.ROOT) + "-" + chave; }

    static String nome(Console c) { return c == Console.SNES ? "Super Nintendo" : c == Console.N64 ? "Nintendo 64" : c.pasta; }
    static String curto(Console c) { return c == Console.SNES ? "SNES" : c == Console.N64 ? "N64" : c == Console.GAMECUBE ? "GC" : c == Console.VITA ? "Vita" : c.pasta; }

    static volatile List<Jogo> lista = Collections.emptyList();
    static volatile boolean varrendo, varreu;

    static List<Jogo> de(Console c) { List<Jogo> l = new ArrayList<>(); for (Jogo j : lista) if (j.console == c) l.add(j); return l; }

    static List<File> pastas(Context c, Console k) {
        List<File> l = new ArrayList<>();
        l.add(Forja.PASTAS.jogos(k));
        try { JSONArray a = new JSONArray(Forja.prefs(c).getString("pastas_" + k.name(), "[]")); for (int i = 0; i < a.length(); i++) l.add(new File(a.getString(i))); } catch (JSONException e) { /* nenhuma */ }
        return l;
    }
    static void pastas(Context c, Console k, List<File> extras) {
        JSONArray a = new JSONArray();
        for (File f : extras) a.put(f.getPath());
        Forja.prefs(c).edit().putString("pastas_" + k.name(), a.toString()).apply();
    }

    private static final ExecutorService LEITURA = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "forja-mais"); t.setPriority(Thread.MIN_PRIORITY + 1); return t; });

    private static boolean lendo, denovo;
    static void varre(Context c) { varre(c, false); }
    /** quieto: a tela não diz que está lendo, e só muda se a lista mudou (Vigia) */
    static void varre(Context c, boolean quieto) {
        if (!Forja.acesso()) return;
        Context app = c.getApplicationContext();
        if (!quieto) varrendo = true;
        synchronized (LEITURA) { if (lendo) { denovo = true; return; } lendo = true; }
        LEITURA.execute(() -> {
            for (boolean mais = true; mais; ) {
                try {
                    String m = Vigia.marca(app, Vigia.MAIS);
                    List<Jogo> l = le(app);
                    if (!quieto || !mesma(l, lista)) lista = l;
                    varreu = true;
                    Vigia.leu(Vigia.MAIS, m);
                } catch (RuntimeException e) { Log.w(Forja.TAG, "jogos: ", e); }
                synchronized (LEITURA) { mais = denovo; denovo = false; if (!mais) { lendo = false; varrendo = false; } }
            }
            Forja.mudou();
        });
    }

    private static boolean mesma(List<Jogo> a, List<Jogo> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) { Jogo x = a.get(i), y = b.get(i); if (!x.arquivo.equals(y.arquivo) || x.tamanho != y.tamanho || !x.id().equals(y.id()) || !x.nome.equals(y.nome)) return false; }
        return true;
    }

    // ---- A leitura ----

    /** O que se sabe de um arquivo: tipo ("" quando não é jogo destes), chave, título de dentro, código, região */
    private static final int TIPO = 0, CHAVE = 1, TITULO = 2, CODIGO = 3, REGIAO = 4, CAMPOS = 5;

    private static List<Jogo> le(Context c) {
        Map<String, File> fs = new java.util.LinkedHashMap<>();
        for (Console k : new Console[] {Console.SNES, Console.N64}) for (File p : pastas(c, k)) anda(p, 0, fs);
        File guarda = new File(c.getFilesDir(), "mais-jogos.json");
        JSONObject antes = new JSONObject(), agora = new JSONObject();
        try { antes = new JSONObject(new String(Files.readAllBytes(guarda.toPath()), StandardCharsets.UTF_8)); } catch (IOException | JSONException e) { /* a primeira vez */ }
        Map<File, String[]> achado = new java.util.LinkedHashMap<>();
        for (File f : fs.values()) {
            String k = marca(f);
            String[] v = lido(antes, k);
            if (v == null) v = cartucho(f);
            if (v != null) { achado.put(f, v); if (!v[TIPO].isEmpty() || System.currentTimeMillis() - f.lastModified() > 60_000) poe(agora, k, v); }   // um arquivo que não é jogo e acabou de mudar é aberto de novo depois
        }
        List<Jogo> out = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        for (Console k : new Console[] {Console.SNES, Console.N64}) {
            String b = k == Console.SNES ? "snes" : "n64";
            Set<String> crcs = new HashSet<>();
            for (String[] v : achado.values()) if (v[TIPO].equals(k.name())) crcs.add(v[CHAVE]);
            if (crcs.isEmpty()) continue;
            Map<String, BancoJogos.Ficha> fichas = Collections.emptyMap(); Map<String, String> capas = Collections.emptyMap();
            try (BufferedReader r = abre(c, "forja/jogos-" + b + ".tsv")) { fichas = BancoJogos.ler(r, crcs); } catch (IOException e) { Log.w(Forja.TAG, "banco: " + e); }
            try (BufferedReader r = abre(c, "forja/capas-" + b + ".txt")) { capas = BancoJogos.capas(r); } catch (IOException e) { Log.w(Forja.TAG, "capas: " + e); }
            for (Map.Entry<File, String[]> x : achado.entrySet()) {
                String[] v = x.getValue();
                if (!v[TIPO].equals(k.name()) || !vistos.add(id(k, v[CHAVE]))) continue;   // a mesma cópia em dois lugares aparece uma vez
                BancoJogos.Ficha f = fichas.get(v[CHAVE]);
                String arq = JogosPs2.limpo(x.getKey().getName().replaceAll("(?i)\\.gz$", "")), nome = f != null ? BancoJogos.bonito(f.nome) : BancoJogos.bonito(arq);
                String capa = f != null && !f.capa.isEmpty() ? f.capa : BancoJogos.capaDe(capas, arq);
                if (capa == null && !v[TITULO].isEmpty()) capa = BancoJogos.capaDe(capas, v[TITULO]);
                junta(out, new Jogo(k, x.getKey(), v[CHAVE], nome, f != null ? BancoJogos.regiao(f.nome) : v[REGIAO], v[CODIGO].isEmpty() && f != null ? f.codigo : v[CODIGO], x.getKey().length(), capa));
            }
        }
        wiiu(c, antes, agora, out, vistos);
        dolphin(c, antes, agora, out, vistos);
        psp(c, antes, agora, out, vistos);
        vita(c, antes, agora, out, vistos);
        try { Files.write(guarda.toPath(), agora.toString().getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { /* lê de novo na próxima */ }
        out.sort((a, b) -> a.nome.compareToIgnoreCase(b.nome));
        return out;
    }

    private static void junta(List<Jogo> out, Jogo j) {
        out.add(j);
        try { Forja.PASTAS.criarJogo(j.console, j.nome, j.chave); } catch (IOException e) { Log.w(Forja.TAG, j.chave + ": " + e); }
    }

    private static BufferedReader abre(Context c, String n) throws IOException { return new BufferedReader(new InputStreamReader(c.getAssets().open(n), StandardCharsets.UTF_8), 1 << 15); }
    private static String marca(File f) { return f.getPath() + "|" + f.length() + "|" + f.lastModified(); }
    private static String[] lido(JSONObject o, String k) {
        JSONArray a = o.optJSONArray(k);
        if (a == null || a.length() != CAMPOS) return null;
        String[] v = new String[CAMPOS];
        for (int i = 0; i < CAMPOS; i++) v[i] = a.optString(i);
        return v;
    }
    private static void poe(JSONObject o, String k, String[] v) { try { o.put(k, new JSONArray(Arrays.asList(v))); } catch (JSONException e) { /* fica sem guardar */ } }

    private static String[] cartucho(File f) {
        try {
            Cartucho x = Cartucho.ler(f);
            return x == null ? new String[] {"", "", "", "", ""} : new String[] {x.tipo.name(), x.crc, x.titulo, x.codigo, x.pal ? "Europa" : ""};
        } catch (IOException | RuntimeException | OutOfMemoryError e) { Log.i(Forja.TAG, f.getName() + ": " + e); return null; }   // null: talvez ainda esteja sendo copiado, olha de novo depois
    }

    private static void anda(File d, int fundo, Map<String, File> out) {
        File[] l = d.listFiles();
        if (l == null) return;
        Arrays.sort(l);
        for (File f : l) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) { if (fundo < 5) anda(f, fundo + 1, out); }
            else if (f.length() > 0 && Cartucho.parece(f.getName())) out.put(f.getPath(), f);
        }
    }

    // ---- Wii U ----

    private static final Set<String> DISCOS_WIIU = new HashSet<>(Arrays.asList("wua", "wud", "wux", "wuhb", "iso", "rpx"));

    private static void wiiu(Context c, JSONObject antes, JSONObject agora, List<Jogo> out, Set<String> vistos) {
        List<File> l = new ArrayList<>();
        for (File p : pastas(c, Console.WIIU)) andaWiiu(p, 0, l);
        if (l.isEmpty()) return;
        Map<String, String> capas = Collections.emptyMap();
        try (BufferedReader r = abre(c, "forja/capas-wiiu.txt")) { capas = BancoJogos.capas(r); } catch (IOException e) { Log.w(Forja.TAG, "capas: " + e); }
        for (File f : l) {
            String k = marca(f);
            String[] v = lido(antes, k);
            boolean guarda = true;
            if (v == null) { v = f.isDirectory() ? meta(new File(f, "meta/meta.xml")) : pergunta(c, f); if (v == null) { guarda = false; v = new String[] {"WIIU", soma(f), "", "", ""}; } }
            if (guarda) poe(agora, k, v);
            if (!v[TIPO].equals("WIIU") || !vistos.add(id(Console.WIIU, v[CHAVE]))) continue;
            String nome = v[TITULO].isEmpty() ? BancoJogos.bonito(JogosPs2.limpo(f.getName())) : v[TITULO], capa = BancoJogos.capaDe(capas, nome);
            junta(out, new Jogo(Console.WIIU, f, v[CHAVE], nome, v[REGIAO], v[CODIGO], f.isDirectory() ? 0 : f.length(), capa));
        }
    }

    private static void andaWiiu(File d, int fundo, List<File> out) {
        if (new File(d, "code").isDirectory() && new File(d, "meta/meta.xml").isFile()) { out.add(d); return; }
        File[] l = d.listFiles();
        if (l == null) return;
        Arrays.sort(l);
        for (File f : l) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) { if (fundo < 4) andaWiiu(f, fundo + 1, out); }
            else if (DISCOS_WIIU.contains(Cartucho.ext(f.getName())) && f.length() > 0) out.add(f);
        }
    }

    /** O jogo extraído em pasta: o meta.xml diz tudo. Uma pasta de update ou de DLC não é um jogo da lista */
    static String[] meta(File f) {
        try {
            String x = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8), id = marca(x, "title_id").toUpperCase(Locale.ROOT);
            if (!id.matches("[0-9A-F]{16}")) return null;
            if (id.startsWith("0005000E") || id.startsWith("0005000C")) return new String[] {"", "", "", "", ""};
            String n = marca(x, "longname_pt");
            if (n.isEmpty()) n = marca(x, "longname_en");
            if (n.isEmpty()) n = marca(x, "longname_ja");
            String p = marca(x, "product_code");
            int r = 0; try { r = (int) Long.parseLong(marca(x, "region"), 16); } catch (NumberFormatException e) { /* sem região */ }
            return new String[] {"WIIU", id, n.replace("&amp;", "&").replace("&apos;", "'").replaceAll("\\s+", " ").trim(), p.length() > 4 ? p.substring(p.length() - 4) : "", (r & 7) == 7 ? "" : (r & 2) != 0 ? "EUA" : (r & 4) != 0 ? "Europa" : (r & 1) != 0 ? "Japão" : ""};
        } catch (IOException e) { return null; }
    }
    private static String marca(String x, String nome) { Matcher m = Pattern.compile("<" + nome + "[^>]*>([^<]*)</" + nome + ">").matcher(x); return m.find() ? m.group(1).trim() : ""; }

    /** Os arquivos que fecharam o leitor: não são perguntados de novo até o app abrir outra vez */
    private static final Set<String> DERRUBOU = new HashSet<>();
    /** Os outros formatos só o núcleo abre: ele responde num processo à parte (app.forja.wiiu.LeitorWiiU) */
    private static String[] pergunta(Context c, File f) {
        if (DERRUBOU.contains(f.getPath())) return null;
        try {
            Bundle b = Forja.pergunta(c, Contrato.LEITOR_WIIU, "titulo", f.getPath());
            String id = b == null ? null : b.getString("id");
            if (id == null || !id.matches("[0-9A-F]{16}")) return null;
            byte[] icone = b.getByteArray("icone");
            if (icone != null) guardaIcone(c, id, icone);
            return new String[] {"WIIU", id, b.getString("nome", ""), b.getString("codigo", ""), b.getString("regiao", "")};
        } catch (android.os.RemoteException e) { DERRUBOU.add(f.getPath()); Log.w(Forja.TAG, "leitor do Wii U fechou em " + f.getName() + ": " + e); return null; }
        catch (RuntimeException e) { Log.w(Forja.TAG, "leitor do Wii U: " + e); return null; }
    }
    private static void guardaIcone(Context c, String id, byte[] b) { try { File d = icone(c, id); d.getParentFile().mkdirs(); Files.write(d.toPath(), b); } catch (IOException e) { /* fica sem */ } }
    /** O ícone de dentro do jogo, para quando não há capa */
    static File icone(Context c, String id) { return new File(c.getFilesDir(), "wiiu-icones/" + id + ".png"); }

    private static String soma(File f) { java.util.zip.CRC32 x = new java.util.zip.CRC32(); x.update(f.getName().getBytes(StandardCharsets.UTF_8)); return String.format(Locale.ROOT, "%08X", x.getValue()); }

    // ---- GameCube e Wii ----

    /** O segundo disco de cada jogo que tem dois, pelo código */
    static final Map<String, File> DISCO2 = new java.util.concurrent.ConcurrentHashMap<>();

    /** O disco diz de que console é, em qualquer das duas pastas. Um programa caseiro não diz, e vale a pasta em que está */
    private static void dolphin(Context c, JSONObject antes, JSONObject agora, List<Jogo> out, Set<String> vistos) {
        Map<File, String[]> achado = new java.util.LinkedHashMap<>();
        Set<String> ids = new HashSet<>();
        for (Console k : new Console[] {Console.GAMECUBE, Console.WII}) for (File p : pastas(c, k)) {
            List<File> l = new ArrayList<>();
            andaDolphin(p, 0, l);
            for (File f : l) {
                String m = marca(f);
                String[] v = lido(antes, m);
                if (v == null) try {
                    app.forja.core.DiscoNintendo d = app.forja.core.DiscoNintendo.ler(f, k);
                    v = d == null ? new String[] {"", "", "", "", ""} : new String[] {d.console.name(), d.chave, d.titulo, d.disco + "|" + d.revisao, d.caseiro ? "" : app.forja.core.DiscoNintendo.regiao(d.chave)};
                } catch (IOException | RuntimeException e) { Log.i(Forja.TAG, f.getName() + ": " + e); continue; }
                achado.put(f, v);
                if (!v[TIPO].isEmpty() || System.currentTimeMillis() - f.lastModified() > 60_000) poe(agora, m, v);
                if (!v[TIPO].isEmpty()) ids.add(v[CHAVE]);
            }
        }
        DISCO2.values().removeIf(f -> !achado.containsKey(f));   // o disco que saiu da pasta
        if (ids.isEmpty()) return;
        Map<String, String> nomes = new HashMap<>();
        for (String x : new String[] {"en", "pt"}) try (BufferedReader r = abre(c, "forja/wiitdb-" + x + ".txt")) {   // o português por cima, onde existe
            for (String s; (s = r.readLine()) != null; ) { int i = s.indexOf(" = "); if (i > 0 && ids.contains(s.substring(0, i))) nomes.put(s.substring(0, i), s.substring(i + 3).trim()); }
        } catch (IOException e) { Log.w(Forja.TAG, "nomes: " + e); }
        for (int volta = 0; volta < 2; volta++) for (Map.Entry<File, String[]> x : achado.entrySet()) {
            File f = x.getKey(); String[] v = x.getValue();
            if (v[TIPO].isEmpty() || v[CODIGO].startsWith("0") == (volta == 1)) continue;   // primeiro os discos 1
            Console k = Console.valueOf(v[TIPO]);
            if (volta == 1 && vistos.contains(id(k, v[CHAVE]))) { DISCO2.put(v[CHAVE], f); continue; }
            if (!vistos.add(id(k, v[CHAVE]))) continue;
            String n = nomes.get(v[CHAVE]);
            if (n == null) n = BancoJogos.bonito(JogosPs2.limpo(f.getName()));
            junta(out, new Jogo(k, f, v[CHAVE], n, v[REGIAO], v[CODIGO], f.length(), v[REGIAO].isEmpty() ? null : v[CHAVE]));
        }
    }

    private static void andaDolphin(File d, int fundo, List<File> out) {
        File[] l = d.listFiles();
        if (l == null) return;
        Arrays.sort(l);
        for (File f : l) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) { if (fundo < 5) andaDolphin(f, fundo + 1, out); }
            else if (f.length() > 0 && app.forja.core.DiscoNintendo.parece(f.getName())) out.add(f);
        }
    }

    // ---- PSP ----

    /** O disco ou o PBP diz o código e o nome. Um CHD que não dá para ler aqui ainda abre no motor: vale o código que está no nome do arquivo */
    private static void psp(Context c, JSONObject antes, JSONObject agora, List<Jogo> out, Set<String> vistos) {
        Map<File, String[]> achado = new java.util.LinkedHashMap<>();
        Set<String> ids = new HashSet<>();
        List<File> l = new ArrayList<>();
        for (File p : pastas(c, Console.PSP)) andaPsp(p, 0, l);
        for (File f : l) {
            String m = marca(f);
            String[] v = lido(antes, m);
            if (v == null) try {
                app.forja.core.DiscoPsp d = app.forja.core.DiscoPsp.ler(f);
                v = d == null ? new String[] {"", "", "", "", ""} : new String[] {"PSP", d.chave, d.titulo, d.caseiro ? "" : d.chave, app.forja.core.DiscoPsp.regiao(d.chave)};
                if (d != null && d.icone != null) guardaIcone(c, d.chave, d.icone);
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                Log.i(Forja.TAG, f.getName() + ": " + e);
                if (!Cartucho.ext(f.getName()).equals("chd")) continue;                     // talvez ainda esteja sendo copiado
                Matcher x = Pattern.compile("(?i)(U[LC][A-Z]{2}|NP[A-Z]{2})[ _-]?(\\d{5})").matcher(f.getName());
                boolean tem = x.find();
                String id = tem ? (x.group(1) + x.group(2)).toUpperCase(Locale.ROOT) : soma(f);
                v = new String[] {"PSP", id, "", tem ? id : "", app.forja.core.DiscoPsp.regiao(id)};
            }
            achado.put(f, v);
            if (!v[TIPO].isEmpty() || System.currentTimeMillis() - f.lastModified() > 60_000) poe(agora, m, v);
            if (!v[TIPO].isEmpty()) ids.add(v[CHAVE]);
        }
        if (!ids.isEmpty()) lista(c, Console.PSP, "psp", ids, achado, out, vistos);
    }

    // ---- PS Vita ----

    /** No lugar da região: a cópia ainda tem a proteção da loja, e o motor não a abre */
    static final String PROTEGIDO = "Com proteção";
    /** As atualizações e os conteúdos extras soltos na pasta de jogos, pelo código do jogo */
    static final Map<String, List<File>> EXTRAS_VITA = new java.util.concurrent.ConcurrentHashMap<>();

    /** Um jogo é um pacote da pasta Jogos, ou um que já foi instalado na memória do console e cujo pacote a pessoa apagou */
    private static void vita(Context c, JSONObject antes, JSONObject agora, List<Jogo> out, Set<String> vistos) {
        List<File> l = new ArrayList<>();
        for (File p : pastas(c, Console.VITA)) andaVita(p, 0, l);
        File[] ja = Vita.instalados().listFiles(d -> new File(d, "eboot.bin").isFile());
        if (ja != null) l.addAll(Arrays.asList(ja));
        Map<File, String[]> achado = new java.util.LinkedHashMap<>(), presos = new java.util.LinkedHashMap<>();
        Map<String, List<File>> extras = new HashMap<>();
        Set<String> ids = new HashSet<>();
        for (File f : l) {
            String m = f.isDirectory() ? marca(new File(f, "sce_sys/param.sfo")) : marca(f);
            String[] v = lido(antes, m);
            if (v == null) try {
                app.forja.core.PacoteVita d = app.forja.core.PacoteVita.ler(f);
                v = d == null ? new String[] {"", "", "", "", ""} : new String[] {d.tipo.equals(app.forja.core.PacoteVita.JOGO) ? "VITA" : "EXTRA", d.chave, d.titulo, d.caseiro ? "" : d.chave, d.protegido ? PROTEGIDO : app.forja.core.PacoteVita.regiao(d.chave)};
                if (d != null && d.icone != null) guardaIcone(c, d.chave, d.icone);
            } catch (IOException | RuntimeException | OutOfMemoryError e) { Log.i(Forja.TAG, f.getName() + ": " + e); continue; }   // talvez ainda esteja sendo copiado
            if (!v[TIPO].isEmpty() || System.currentTimeMillis() - f.lastModified() > 60_000) poe(agora, m, v);
            if (v[TIPO].equals("EXTRA") && ja != null && Arrays.asList(ja).contains(f)) v = new String[] {"VITA", v[1], v[2], v[3], v[4]};   // o jogo instalado fica com a ficha da última atualização
            if (v[TIPO].equals("EXTRA")) { if (!v[REGIAO].equals(PROTEGIDO)) extras.computeIfAbsent(v[CHAVE], k -> new ArrayList<>()).add(f); continue; }
            if (v[TIPO].isEmpty()) continue;
            (v[REGIAO].equals(PROTEGIDO) ? presos : achado).put(f, v);   // havendo uma cópia que abre, é ela que aparece
            ids.add(v[CHAVE]);
        }
        achado.putAll(presos);
        EXTRAS_VITA.keySet().retainAll(extras.keySet());
        EXTRAS_VITA.putAll(extras);
        if (!ids.isEmpty()) lista(c, Console.VITA, "vita", ids, achado, out, vistos);
    }

    private static void andaVita(File d, int fundo, List<File> out) {
        if (app.forja.core.PacoteVita.pasta(d)) { out.add(d); return; }
        File[] l = d.listFiles();
        if (l == null) return;
        Arrays.sort(l);
        for (File f : l) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) { if (fundo < 5) andaVita(f, fundo + 1, out); }
            else if (f.length() > 0 && app.forja.core.PacoteVita.parece(f.getName())) out.add(f);
        }
    }

    /** Os consoles em que o código do jogo diz o nome e a capa (jogos-*.tsv), com o título de dentro do jogo para os que não estão no banco */
    private static void lista(Context c, Console k, String banco, Set<String> ids, Map<File, String[]> achado, List<Jogo> out, Set<String> vistos) {
        Map<String, BancoJogos.Ficha> fichas = Collections.emptyMap(); Map<String, String> capas = Collections.emptyMap();
        try (BufferedReader r = abre(c, "forja/jogos-" + banco + ".tsv")) { fichas = BancoJogos.porCodigo(r, ids); } catch (IOException e) { Log.w(Forja.TAG, "banco: " + e); }
        try (BufferedReader r = abre(c, "forja/capas-" + banco + ".txt")) { capas = BancoJogos.capas(r); } catch (IOException e) { Log.w(Forja.TAG, "capas: " + e); }
        for (Map.Entry<File, String[]> x : achado.entrySet()) {
            File f = x.getKey(); String[] v = x.getValue();
            if (v[TIPO].isEmpty() || !vistos.add(id(k, v[CHAVE]))) continue;
            BancoJogos.Ficha q = fichas.get(v[CHAVE]);
            String arq = f.getName().equalsIgnoreCase("EBOOT.PBP") && f.getParentFile() != null ? f.getParentFile().getName() : JogosPs2.limpo(f.getName());
            String nome = q != null ? BancoJogos.bonito(q.nome) : !v[TITULO].isEmpty() ? v[TITULO] : BancoJogos.bonito(arq);
            String capa = q != null && !q.capa.isEmpty() ? q.capa : v[CODIGO].isEmpty() ? null : BancoJogos.capaDe(capas, nome);   // um programa caseiro não tem capa na coleção
            junta(out, new Jogo(k, f, v[CHAVE], nome, v[REGIAO], v[CODIGO], f.isDirectory() ? 0 : f.length(), capa));
        }
    }

    private static void andaPsp(File d, int fundo, List<File> out) {
        File[] l = d.listFiles();
        if (l == null) return;
        Arrays.sort(l);
        for (File f : l) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) { if (fundo < 5 && !f.getName().equalsIgnoreCase("SAVEDATA")) andaPsp(f, fundo + 1, out); }
            else if (f.length() > 0 && app.forja.core.DiscoPsp.parece(f.getName())) out.add(f);
        }
    }

    // ---- Quando foi jogado ----

    static long jogado(Context c, Jogo j) { return Forja.prefs(c).getLong("jogado_" + j.id(), 0); }
    static void jogou(Context c, Jogo j) { Forja.prefs(c).edit().putLong("jogado_" + j.id(), System.currentTimeMillis()).apply(); }
    static long tempo(Context c, Jogo j) {
        try { return Long.parseLong(new String(Files.readAllBytes(new File(c.getFilesDir(), "mais-tempo/" + j.id()).toPath()), StandardCharsets.UTF_8).trim()); } catch (IOException | NumberFormatException e) { return 0; }
    }

    static void tempo(Context c, Jogo j, long ms) {
        try { File f = new File(c.getFilesDir(), "mais-tempo/" + j.id()); f.getParentFile().mkdirs(); Files.write(f.toPath(), Long.toString(ms).getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { /* fica o de antes */ }
    }

    // ---- Capas ----

    private static final LruCache<String, Bitmap> CAPAS = new LruCache<String, Bitmap>(24 << 20) { @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); } };
    private static final ExecutorService REDE = Executors.newFixedThreadPool(3, r -> { Thread t = new Thread(r, "forja-capas-mais"); t.setPriority(Thread.MIN_PRIORITY); return t; });
    private static final String[] IMAGENS = {"jpg", "png", "jpeg", "webp"};

    static boolean baixaCapas(Context c, Console k) { return Forja.prefs(c).getBoolean("capas_" + k.name(), true); }
    static void esqueceCapa(Jogo j) { CAPAS.remove(j.id()); }

    /** A imagem capa.* da pasta do jogo, senão a da coleção libretro-thumbnails, senão o ícone do próprio jogo */
    /** O arquivo da capa que já está no aparelho, null sem uma */
    static File arquivoDaCapa(Context c, Jogo j) {
        File d = j.pasta();
        if (d != null) for (String e : IMAGENS) if (new File(d, "capa." + e).isFile()) return new File(d, "capa." + e);
        File f = new File(c.getFilesDir(), "capas-mais/" + j.id() + ".png");
        if (f.isFile()) return f;
        f = icone(c, j.chave);
        return f.isFile() ? f : null;
    }

    static void capa(Context ctx, Jogo j, JogosPs2.Capa quando) {
        Bitmap b = CAPAS.get(j.id());
        if (b != null) { quando.veio(b); return; }
        Context c = ctx.getApplicationContext();
        REDE.execute(() -> {
            Bitmap x = CAPAS.get(j.id());
            if (x == null) {
                File d = j.pasta(), f = null;
                if (d != null) for (String e : IMAGENS) if (f == null && new File(d, "capa." + e).isFile()) f = new File(d, "capa." + e);
                if (f == null) { f = new File(c.getFilesDir(), "capas-mais/" + j.id() + ".png"); if (!f.isFile() && j.capa != null && baixaCapas(c, j.console)) baixa(c, j, f); }
                if (!f.isFile()) f = icone(c, j.chave);
                if (f.isFile()) x = pequena(f);
            }
            if (x == null) return;
            CAPAS.put(j.id(), x);
            Bitmap y = x;
            Forja.TELA.post(() -> quando.veio(y));
        });
    }

    static Bitmap pequena(File f) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        o.inSampleSize = 1;
        while (o.outWidth / (o.inSampleSize * 2) >= 360) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    private static String colecao(Console c) { return c == Console.SNES ? "Nintendo_-_Super_Nintendo_Entertainment_System" : c == Console.N64 ? "Nintendo_-_Nintendo_64" : c == Console.PSP ? "Sony_-_PlayStation_Portable" : c == Console.VITA ? "Sony_-_PlayStation_Vita" : "Nintendo_-_Wii_U"; }

    private static void baixa(Context c, Jogo j, File f) {
        SharedPreferences p = c.getSharedPreferences("forja_capas", Context.MODE_PRIVATE);
        if (System.currentTimeMillis() - p.getLong(j.id(), 0) < 7 * 86_400_000L) return;   // não estava lá há menos de uma semana
        String nome = j.capa;
        for (int volta = 0; volta < 3; volta++) {
            byte[] b;
            if (Dolphin.meu(j.console)) { b = gametdb(j.chave); if (b == null) return; if (b.length > 0) grava(f, b); if (b.length > 0) return; break; }
            try { b = pega("https://raw.githubusercontent.com/libretro-thumbnails/" + colecao(j.console) + "/master/Named_Boxarts/" + Uri.encode(nome) + ".png"); }
            catch (IOException e) { return; }   // sem rede: na próxima
            if (b.length > 8 && (b[0] & 0xff) == 0x89 && b[1] == 'P') {
                grava(f, b);
                return;
            }
            String s = b.length > 4 && b.length < 300 ? new String(b, StandardCharsets.UTF_8).trim() : "";   // um atalho da coleção: o texto é o nome de outra capa
            if (!s.endsWith(".png") || s.contains("..") || s.contains("/")) break;
            nome = s.substring(0, s.length() - 4);
        }
        p.edit().putLong(j.id(), System.currentTimeMillis()).apply();
    }

    private static void grava(File f, byte[] b) {
        try { f.getParentFile().mkdirs(); File t = new File(f.getPath() + ".parte"); Files.write(t.toPath(), b); if (!t.renameTo(f)) t.delete(); } catch (IOException e) { Log.w(Forja.TAG, "capa: " + e); }
    }

    /** As capas de GameCube e de Wii são achadas pelo código do jogo, no GameTDB: a da região dele, senão outra. Vazio quando não há uma; null, sem rede */
    private static byte[] gametdb(String id) {
        if (id.length() < 4) return new byte[0];
        java.util.LinkedHashSet<String> l = new java.util.LinkedHashSet<>();
        switch (id.charAt(3)) { case 'J': l.add("JA"); break; case 'K': case 'Q': case 'T': l.add("KO"); break; case 'E': case 'N': l.add("US"); break; case 'D': l.add("DE"); break; case 'F': l.add("FR"); break; case 'I': l.add("IT"); break; case 'S': l.add("ES"); break; default: break; }
        l.addAll(Arrays.asList("EN", "US", "PT", "ES", "FR", "DE", "JA"));
        for (String r : l) try {
            byte[] b = pega("https://art.gametdb.com/wii/cover/" + r + "/" + id + ".png");
            if (b.length > 8 && (b[0] & 0xff) == 0x89 && b[1] == 'P') return b;
        } catch (IOException e) { return null; }
        return new byte[0];
    }

    /** Vazio quando a página não existe */
    private static byte[] pega(String u) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection();
        h.setConnectTimeout(8000);
        h.setReadTimeout(12000);
        try {
            int r = h.getResponseCode();
            if (r == 404) return new byte[0];
            if (r != 200) throw new IOException("HTTP " + r);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[1 << 14];
            try (InputStream in = h.getInputStream()) { for (int n; (n = in.read(b)) > 0 && o.size() < 8 << 20; ) o.write(b, 0, n); }
            return o.toByteArray();
        } finally { h.disconnect(); }
    }
}
