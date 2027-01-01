// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import app.forja.core.Pastas;
import app.forja.tela.Atualizar;
import app.forja.core.Sistema;
import dev.peanuts.PeanutsPrefs;
import dev.peanuts.app.ForjaSaves;
import dev.peanuts.mods.ModImporter;
import dev.peanuts.mods.ModRuntime;

/** Forja's folders on the Switch side: the library reads them, the keys and the firmware come from Forja/Sistema, and each game gets its own folder */
public final class ForjaSwitch {
    private ForjaSwitch() {}
    private static final String TAG = "Forja";

    /** The library's folders are Forja's from the start, so Peanuts' own first-run setup has nothing left to ask */
    public static void prepara(Context c, Pastas p) {
        List<String> g = new ArrayList<>(new java.util.LinkedHashSet<>(PeanutsPrefs.gameDirs(c))), e = new ArrayList<>(new java.util.LinkedHashSet<>(PeanutsPrefs.addonDirs(c)));
        if (g.size() != PeanutsPrefs.gameDirs(c).size()) PeanutsPrefs.gameDirs(c, g);
        if (e.size() != PeanutsPrefs.addonDirs(c).size()) PeanutsPrefs.addonDirs(c, e);
        String jogos = p.jogos(Pastas.Console.SWITCH).getPath(), extras = p.porJogo(Pastas.Console.SWITCH).getPath();
        if (!g.contains(jogos)) { g.add(0, jogos); PeanutsPrefs.gameDirs(c, g); }
        if (!e.contains(extras)) { e.add(0, extras); PeanutsPrefs.addonDirs(c, e); }
        if (!PeanutsPrefs.setupDone(c)) PeanutsPrefs.setupDone(c, true);
    }

    /** "jogo" to "jogos", "atualização" to "atualizações", "pasta de jogos" to "pastas de jogos": the first word alone changes */
    public static String plural(String o) {
        int i = o.indexOf(' ');
        String p = i < 0 ? o : o.substring(0, i), resto = i < 0 ? "" : o.substring(i);
        return (p.endsWith("ão") ? p.substring(0, p.length() - 2) + "ões" : p + "s") + resto;
    }

    /** O lado de uma capa na grade da tela inicial, em dp: as capas de PS2 saem do mesmo tamanho */
    public static int capaDp(Context c) { int n = colunas(c); return (app.forja.tela.Visual.conteudo(c) - PUi.GAP * (n - 1)) / n; }
    /** As colunas da grade das capas quadradas */
    public static int colunas(Context c) { return HomeViews.colunas(c); }

    public static boolean temChaves(Context c) { return PeanutsPrefs.hasKeys(c); }
    public static boolean temFirmware(Context c) { return PeanutsPrefs.hasFonts(c); }

    /**
     * The keys and the firmware found in Forja/Sistema, taken into the app (slow: off the main thread). Peanuts' importer has the last word on both: what it
     * refuses changes nothing. Returns {keys' problem, firmware's problem}, null where there is none. A file that was tried is tried again only when it changed
     */
    public static String[] sistema(Context c, Sistema s) {
        SharedPreferences prefs = c.getSharedPreferences("forja", Context.MODE_PRIVATE);
        ImporterPort imp = ImporterPort.get();
        String[] erro = new String[2];
        boolean novas = false;
        if (s.chaves != null && s.chavesProblema == null) {
            String marca = marca(s.chaves);
            if (!marca.equals(prefs.getString("chaves", null)) || !temChaves(c) && prefs.getString("chaves_erro", null) == null) {
                File fim = PeanutsPrefs.keysFile(c), tmp = new File(fim.getPath() + ".forja.tmp");
                fim.getParentFile().mkdirs();
                String e = null;
                try {
                    Files.copy(s.chaves.toPath(), tmp.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    if (imp.available() && imp.keys(tmp.getPath()) != 0) {
                        e = imp.lastError();
                        ImporterPort.Holder.KEYS_OK = false;
                        ImporterPort.ensureKeys(c);   // the app's own again
                    } else {
                        Files.move(tmp.toPath(), fim.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        ImporterPort.Holder.KEYS_OK = imp.available();
                        novas = true;
                    }
                } catch (IOException | SecurityException x) { e = String.valueOf(x.getMessage()); }
                tmp.delete();
                guarda(prefs, "chaves", marca, e);
            }
            erro[0] = prefs.getString("chaves_erro", null);
        }
        if (s.firmware != null && temChaves(c)) {
            StringBuilder m = new StringBuilder("2");   // the way of reading it: an app that reads them better tries again
            for (Sistema.Firmware f : s.firmwares) m.append('\n').append(marca(f.arquivo)).append('|').append(f.ncas);
            String marca = m.toString();
            boolean outro = !marca.equals(prefs.getString("firmware", null));
            if (outro || novas && prefs.getString("firmware_erro", null) != null || !temFirmware(c) && prefs.getString("firmware_erro", null) == null) {
                String e = null;
                if (!imp.available()) e = "o leitor de firmware não está neste app";
                else if (!ImporterPort.ensureKeys(c)) e = "as chaves não abriram";
                else {
                    File fontes = PeanutsPrefs.fontsDir(c);
                    fontes.mkdirs();
                    // Every one found, the fullest first, until one opens. When none does, what is said is why the closest did not: one whose keys are
                    // missing over a broken copy
                    for (Sistema.Firmware f : s.firmwares) {
                        String x = imp.firmwareFonts(f.arquivo.getPath(), fontes.getPath()) == 0 ? null : imp.lastError();
                        if (x == null) {
                            PeanutsPrefs.firmwareDir(c, f.arquivo.getPath());
                            PeanutsPrefs.firmwareRead(c, LibrarySettings.FIRMWARE_READ);
                            prefs.edit().putString("firmware_de", f.arquivo.equals(app.forja.tela.Forja.PASTAS.sistema()) ? "Firmware" : f.arquivo.getName()).apply();
                            e = null;
                            break;
                        }
                        Log.w(TAG, f.arquivo.getName() + ": " + x);
                        if (e == null || Sistema.revisaoQueFalta(e) < 0 && Sistema.revisaoQueFalta(x) >= 0) e = x;
                    }
                }
                guarda(prefs, "firmware", marca, e);
            }
            erro[1] = prefs.getString("firmware_erro", null);
        }
        return erro;
    }

    private static void guarda(SharedPreferences p, String nome, String marca, String erro) {
        if (erro != null) Log.w(TAG, nome + ": " + erro);
        SharedPreferences.Editor e = p.edit().putString(nome, marca);
        if (erro == null) e.remove(nome + "_erro"); else e.putString(nome + "_erro", erro);
        e.commit();
    }

    /** The name of the firmware that was read, null when not known */
    public static String firmwareDe(Context c) { return c.getSharedPreferences("forja", Context.MODE_PRIVATE).getString("firmware_de", null); }

    private static String marca(File f) { return f.getPath() + "|" + f.length() + "|" + f.lastModified(); }

    /** Try again even what was refused before (the page's Check again) */
    public static void esquece(Context c) {
        SharedPreferences p = c.getSharedPreferences("forja", Context.MODE_PRIVATE);
        SharedPreferences.Editor e = p.edit();
        if (p.contains("chaves_erro")) e.remove("chaves").remove("chaves_erro");
        if (p.contains("firmware_erro")) e.remove("firmware").remove("firmware_erro");
        e.commit();
    }

    /** Os códigos dos jogos na última leitura da biblioteca; null antes da primeira */
    public static volatile java.util.Set<String> naBiblioteca;

    /** Os jogos de Switch, para dizer de qual é uma coisa solta em Forja/Jogos; null antes da primeira leitura */
    public static volatile List<app.forja.core.Separador.Jogo> paraSeparar;
    /** Os arquivos que podem mudar de pasta: os de jogos que o app ainda não montou e os originais dos que já rodam sozinhos. O montado guarda o caminho inteiro de onde está */
    private static volatile java.util.Set<File> livres = java.util.Collections.emptySet();

    /** O que o app faz ao lado dos jogos: a pasta do jogo montado, os mods instalados e o trabalho da montagem. Nada disso é uma coisa solta da pessoa */
    public static volatile java.util.Set<File> doApp = java.util.Collections.emptySet();

    /** Os arquivos e as pastas dos jogos de Switch, os originais e os montados; e, de cada jogo, o que o app abre */
    public static volatile java.util.Set<File> arquivos = java.util.Collections.emptySet();
    public static volatile java.util.Map<String, File> abre = java.util.Collections.emptyMap();

    /** Um jogo de que só há a atualização ou DLC nas pastas: o nome, o que há, em que arquivos, e se o app já tem a receita dele */
    public static final class SemJogo {
        public final String nome, temos; public final List<String> arquivos = new ArrayList<>(); public final boolean receita;
        SemJogo(LibraryScanner.SemJogo x) {
            nome = x.nome; receita = x.receita;
            for (LibraryScanner.Source s : x.partes) if (!arquivos.contains(s.file.getName())) arquivos.add(s.file.getName());
            int n = x.dlcs(); String d = n == 0 ? null : n == 1 ? "1 DLC" : n + " DLC";
            temos = x.atualizacao() ? "a atualização" + (d == null ? "" : " e " + d) : d;
        }
    }
    public static volatile List<SemJogo> semJogo = java.util.Collections.emptyList();
    private static List<LibraryScanner.Title> guarda(LibraryScanner s, List<LibraryScanner.Title> t) { List<SemJogo> l = new ArrayList<>(); for (LibraryScanner.SemJogo x : s.semJogo) l.add(new SemJogo(x)); semJogo = l; return t; }
    static List<LibraryScanner.Title> varre(LibraryScanner s) { return guarda(s, s.scan()); }

    private static void anota(Context c, List<LibraryScanner.Title> lista) {
        java.util.Set<File> tudo = new java.util.HashSet<>(); java.util.Map<String, File> ab = new java.util.HashMap<>();
        for (LibraryScanner.Title t : lista) {
            List<LibraryScanner.Source> f = new ArrayList<>(t.updates);
            f.addAll(t.dlcs); f.addAll(t.originals);
            if (t.base != null) { f.add(t.base); if (t.titleId != null) ab.put(t.titleId.toUpperCase(Locale.ROOT), t.base.file); }
            for (LibraryScanner.Source x : f) tudo.add(x.file);
        }
        arquivos = tudo; abre = ab;
        java.util.Set<File> meu = new java.util.HashSet<>();
        for (LibraryScanner.Title t : lista) {
            if (t.home == null || t.titleId == null) continue;
            meu.add(new File(t.home, "mods")); meu.add(t.workDir());
            boolean dela = raizes(c).contains(t.home);
            List<LibraryScanner.Source> f = new ArrayList<>(t.updates);
            f.addAll(t.dlcs); f.addAll(t.originals);
            if (t.base != null) f.add(t.base);
            for (LibraryScanner.Source x : f) dela |= x.needsImport() && x.file.toPath().startsWith(t.home.toPath());   // a pasta é da pessoa, e o app só acrescentou coisas nela
            if (!dela) meu.add(t.home);
        }
        doApp = meu;
        List<app.forja.core.Separador.Jogo> l = new ArrayList<>();
        java.util.Set<File> s = new java.util.HashSet<>();
        for (LibraryScanner.Title t : lista) {
            if (t.titleId == null || !t.titleId.matches("[0-9A-Fa-f]{16}")) continue;
            if (t.base != null || t.launch != null) l.add(new app.forja.core.Separador.Jogo(Pastas.Console.SWITCH, t.titleId.toUpperCase(Locale.ROOT), nome(t), "", t.base == null ? null : t.base.file));
            File w = t.workDir();
            boolean solto = t.status != LibraryScanner.Status.READY && t.launch == null && t.packDir == null && (w == null || !w.exists());
            List<LibraryScanner.Source> f = new ArrayList<>(t.updates);
            f.addAll(t.dlcs); f.addAll(t.originals);
            if (t.base != null) f.add(t.base);
            for (LibraryScanner.Source x : f) if (!x.needsImport()) solto = false;
            if (solto) for (LibraryScanner.Source x : f) s.add(x.file);
            else if (ForjaMontado.sozinho(t)) for (LibraryScanner.Source x : t.originals) s.add(x.file);   // o montado não precisa mais dele, e o original pode ir para onde a pessoa quiser
        }
        livres = s;
        paraSeparar = l;
    }

    /** Por que uma coisa de Forja/Switch/Jogos não vai para Forja/Jogos; null: pode ir */
    public static String porQueFica(File f) {
        String n = f.getName().toLowerCase(Locale.ROOT), montado = "já está montado, e o app precisa dele aqui";
        if (!f.isDirectory()) return !n.matches(".*\\.(nsp|nsz|xci|xcz|nup)") ? null : livres.contains(f) ? null : n.endsWith(".nup") ? montado : "é de um jogo já montado, ou o app ainda não conseguiu ler";
        if (n.endsWith("-work") || LibraryWalk.isDump(f) || dev.peanuts.build.NspDirect.isDirect(f)) return montado;
        File[] l = f.listFiles();
        if (l != null) for (File x : l) { if (x.getName().startsWith(".")) continue; String r = porQueFica(x); if (r != null) return r; }
        return null;
    }
    public static boolean montando() { return Library.montando(); }

    /** The library read its folders (Library.scan, on its thread): a folder for each game, its saves kept there, and what the player put in Mods, Traducoes and Dublagem installed */
    static void titulos(Context c, List<LibraryScanner.Title> lista) { titulos(c, lista, new ArrayList<>()); }

    /** soltos: o que o Arrumador fez na pasta de cada jogo, com o nome do jogo */
    private static synchronized void titulos(Context c, List<LibraryScanner.Title> lista, List<Object[]> soltos) {
        java.util.Set<String> n = new java.util.HashSet<>();
        for (LibraryScanner.Title t : lista) if (t.titleId != null) n.add(t.titleId.toUpperCase(Locale.ROOT));
        naBiblioteca = n;
        anota(c, lista);
        app.forja.tela.Atualizar.depoisDeLer(c);
        if (!app.forja.tela.Forja.acesso()) return;
        Pastas p = app.forja.tela.Forja.PASTAS;
        for (LibraryScanner.Title t : lista) {
            if (t.titleId == null || !t.titleId.matches("[0-9A-Fa-f]{16}")) continue;
            try {
                File d = p.criarJogo(Pastas.Console.SWITCH, t.name, t.titleId.toUpperCase(Locale.ROOT));
                ForjaSaves.liga(c, t.titleId, new File(d, Pastas.SAVES));
                for (app.forja.core.Arrumador.Item i : Atualizar.arruma(Pastas.Console.SWITCH, d)) soltos.add(new Object[] {t, i});
                if (t.base != null) mods(c, t, d);
            } catch (IOException | RuntimeException e) { Log.w(TAG, t.titleId + ": " + e); }
        }
        app.forja.tela.Forja.avisa();   // a contagem de jogos da tela inicial
    }

    /** What an entry of the game's folder came to, for its page: null not tried yet, "" installed, else why not */
    public static String resultado(Context c, File f) { return c.getSharedPreferences("forja_mods", Context.MODE_PRIVATE).getString(marcaMod(f), null); }
    public static String marcaMod(File f) { return f.getPath() + "|" + f.length() + "|" + f.lastModified(); }

    private static void mods(Context c, LibraryScanner.Title t, File pasta) {
        SharedPreferences feitos = c.getSharedPreferences("forja_mods", Context.MODE_PRIVATE);
        File raiz = null;
        for (String parte : new String[] {Pastas.MODS, Pastas.TRADUCOES, Pastas.DUBLAGEM}) {
            File[] l = new File(pasta, parte).listFiles();
            if (l != null) for (File f : l) {
                String n = f.getName();
                if (n.startsWith(".") || feitos.contains(marcaMod(f)) || !app.forja.core.Arrumador.assentado(f)) continue;   // still being copied
                boolean zip = n.toLowerCase(Locale.ROOT).endsWith(".zip");
                if (!f.isDirectory() && !zip) { feitos.edit().putString(marcaMod(f), "só entra pasta de mod ou .zip").apply(); continue; }
                if (raiz == null) raiz = ModRuntime.modsRoot(ModRuntime.home(c, t.titleId, t.launch, t.home));
                File area = null;
                String erro;
                try {
                    File de = f;
                    if (zip) {
                        area = new File(c.getExternalFilesDir(null), "forja-mod");
                        apaga(area);
                        area.mkdirs();
                        try (java.io.InputStream in = new java.io.BufferedInputStream(new java.io.FileInputStream(f), 1 << 16)) { ModImporter.extractZip(in, area, f.length(), null); }
                        de = area;
                    }
                    erro = ModImporter.freeSpaceProblem(de, raiz);
                    if (erro == null) {
                        String nome = (parte.equals(Pastas.MODS) ? "" : parte.equals(Pastas.DUBLAGEM) ? "Dublagem - " : "Tradução - ") + (zip ? n.substring(0, n.length() - 4) : n);
                        ModImporter.Result r = ModImporter.importFrom(de, raiz, t.titleId, nome, null);
                        erro = r.ok ? "" : r.error;
                    }
                } catch (IOException | RuntimeException e) { erro = String.valueOf(e.getMessage()); }
                if (area != null) apaga(area);
                Log.i(TAG, t.titleId + " " + parte + "/" + n + ": " + (erro.isEmpty() ? "instalado" : erro));
                feitos.edit().putString(marcaMod(f), erro).apply();
            }
        }
    }

    // ---- O botão Atualizar (app.forja.tela.Atualizar) ----

    /** Lê de novo as pastas do Switch, tenta outra vez os mods recusados e diz tudo o que achou. Fora da linha da tela */
    public static void atualiza(android.app.Activity a, List<Atualizar.Linha> out, java.util.function.Consumer<String> diz) {
        SharedPreferences feitos = a.getSharedPreferences("forja_mods", Context.MODE_PRIVATE);
        SharedPreferences.Editor e = feitos.edit();
        for (java.util.Map.Entry<String, ?> x : feitos.getAll().entrySet()) if (!"".equals(x.getValue())) e.remove(x.getKey());
        e.commit();
        LibraryScanner s = new LibraryScanner(a);
        List<LibraryScanner.Title> l = varre(s);
        diz.accept("Instalando mods, traduções e dublagens…");
        List<Object[]> soltos = new ArrayList<>();
        titulos(a, l, soltos);
        boolean mais = false;
        java.util.Set<File> ditos = new java.util.HashSet<>();
        for (Object[] x : soltos) {
            LibraryScanner.Title t = (LibraryScanner.Title) x[0]; app.forja.core.Arrumador.Item i = (app.forja.core.Arrumador.Item) x[1];
            if (i.erro == null) { mais |= i.parte.equals(Pastas.UPDATES); continue; }
            ditos.add(i.arquivo);
            out.add(new Atualizar.Linha(Atualizar.MOD, Atualizar.marca(i.arquivo), i.arquivo.getName(), nome(t) + " · Switch").erro(i.erro));
        }
        if (mais) { s = new LibraryScanner(a); l = varre(s); }   // um ZIP trouxe uma atualização ou DLC
        Pastas p = app.forja.tela.Forja.PASTAS;
        java.util.Set<File> lidos = new java.util.HashSet<>();
        for (LibraryScanner.Title t : l) {
            String nome = nome(t), jogo = nome + " · Switch";
            if (t.base != null) {
                Atualizar.Linha x = new Atualizar.Linha(Atualizar.JOGO, "jogo|switch|" + t.titleId, nome, "Jogo de Switch");
                lidos.add(t.base.file);
                if (!s.lido(t.base.file) && !t.base.isNup() && !t.base.isDump() && !t.base.isDirect()) x.erro(naoLeu(a));
                else if (t.status == LibraryScanner.Status.NO_PROFILE) x.erro("o app ainda não tem a receita para montar este jogo");
                else if (t.status == LibraryScanner.Status.BUILD) x.dica(t.versionState == LibraryScanner.VersionState.UNSUPPORTED ? "O app não monta a versão que está na pasta. " + monta(t) : "Falta montar: toque no jogo, na lista");
                out.add(x);
            }
            for (LibraryScanner.Source u : t.updates) {
                lidos.add(u.file);
                if (u.isNup() || u.isDump()) continue;   // já está dentro do jogo montado
                Atualizar.Linha x = new Atualizar.Linha(Atualizar.UPDATE, Atualizar.marca(u.file) + "|" + u.version, "Atualização " + versao(t, u.version), jogo);
                if (!s.lido(u.file)) x.erro(naoLeu(a));
                else if (t.base == null) x.erro("falta o jogo. Ponha em Forja/Jogos");
                else if (!t.profileBuilds.isEmpty() && !t.profileBuilds.containsKey(u.version)) x.erro("o app não monta esta versão. " + monta(t));
                out.add(x);
            }
            for (LibraryScanner.Source d : t.dlcs) {
                lidos.add(d.file);
                if (d.isNup() || d.isDump()) continue;
                Atualizar.Linha x = new Atualizar.Linha(Atualizar.DLC, Atualizar.marca(d.file) + "|" + d.titleId, "DLC " + (d.name.isEmpty() || d.name.equals(t.name) ? d.titleId.substring(Math.max(0, d.titleId.length() - 3)) : d.name), jogo);
                if (!s.lido(d.file)) x.erro(naoLeu(a));
                else if (t.base == null) x.erro("falta o jogo. Ponha em Forja/Jogos");
                out.add(x);
            }
            dev.peanuts.build.UpdateFound.Found f = t.status == LibraryScanner.Status.READY ? GameSheet.found(a, t) : null;
            if (f != null) {
                Atualizar.Linha x = new Atualizar.Linha(Atualizar.JOGO, "montar|" + t.titleId, nome, f.update > 0 ? "A atualização " + versao(t, f.update) + (f.dlcs.isEmpty() ? " ainda não está nele" : " e DLC ainda não estão nele") : "Há DLC que ainda não está nele").dica("Toque no jogo e monte de novo. Os saves ficam");
                x.montar = true;
                out.add(x);
            }
            File d = t.titleId == null ? null : p.achar(Pastas.Console.SWITCH, t.titleId);
            if (d != null) for (String parte : new String[] {Pastas.MODS, Pastas.TRADUCOES, Pastas.DUBLAGEM}) {
                File[] m = new File(d, parte).listFiles();
                if (m != null) for (File x : m) {
                    if (app.forja.core.Arrumador.calado(x.getName()) || ditos.contains(x)) continue;
                    String r = resultado(a, x);
                    Atualizar.Linha y = new Atualizar.Linha(Atualizar.tipo(parte), Atualizar.marca(x), x.getName(), jogo);
                    if (r == null) y.erro(t.base == null ? "falta o jogo. Ponha em Forja/Jogos" : "ainda está sendo copiado. Espere terminar e toque em Atualizar");
                    else if (!r.isEmpty()) y.erro(r);
                    out.add(y);
                }
            }
            for (LibraryScanner.Source o : t.originals) lidos.add(o.file);
        }
        for (SemJogo x : semJogo) out.add(new Atualizar.Linha(Atualizar.JOGO, "semjogo|" + x.nome, x.nome, "Jogo de Switch").erro("falta o jogo. Na pasta só há " + x.temos + (x.receita ? "" : ", e o app ainda não tem a receita para montar este jogo")));
        // os arquivos de jogo de que não saiu título nenhum
        LibraryScanner lente = s;
        for (File r : raizes(a)) LibraryWalk.walk(r, 0, new LibraryWalk.Sink() {
            @Override public void dump(File d) { }
            @Override public void file(File f) {
                if (f.getName().toLowerCase(Locale.ROOT).matches(".*\\.(nsp|xci|nsz|xcz)") && lidos.add(f) && lente.probe(f).isEmpty()) out.add(new Atualizar.Linha(Atualizar.JOGO, Atualizar.marca(f), f.getName(), "Switch").erro(naoLeu(a)));
            }
        });
    }

    private static String nome(LibraryScanner.Title t) { return t.name == null || t.name.isEmpty() ? t.titleId : t.name; }
    private static String versao(LibraryScanner.Title t, long v) { String n = t.profileBuilds.get(v); return n != null && !n.isEmpty() ? n : (v & 0xFFFF) == 0 ? "v" + (v >> 16) : "v" + v; }
    private static String monta(LibraryScanner.Title t) {
        List<String> v = new ArrayList<>();
        for (Long x : new java.util.TreeSet<>(t.profileBuilds.keySet())) v.add(versao(t, x));
        return v.isEmpty() ? "" : "Ele monta: " + String.join(", ", v);
    }
    private static String naoLeu(Context c) { return temChaves(c) ? "não consegui ler por dentro. O arquivo pode estar incompleto, ou pedir chaves mais novas que as suas" : "faltam as chaves do Switch em Forja/Sistema"; }

    private static void apaga(File d) {
        File[] l = d.listFiles();
        if (l != null) for (File f : l) apaga(f);
        d.delete();
    }

    /** Os ajustes de imagem do Switch, com Ajustes já na tela */
    public static void ajustes(android.app.Activity a) { SettingsPage.abre("graphics"); }

    /** The folders changed: read the library again */
    public static void rele(android.app.Activity a) { Library.rescan(a); }
    /** As pastas mudaram (Vigia): lidas de novo, menos enquanto um jogo é montado, que já termina numa leitura */
    public static void releQuieto(android.app.Activity a) {
        if (Library.naTela(a)) { Library.relida(a); return; }
        Library.relida(a);
        Context c = a.getApplicationContext();
        new Thread(() -> le(c), "forja-switch").start();
    }
    /** O app abriu na aba de outro console, e a biblioteca do Switch não foi desenhada nem lida; ou ela está sendo lida agora, e se espera por ela. Fora da linha da tela */
    public static void leSemTela(Context c) {
        for (int i = 0; i < 300 && paraSeparar == null && Library.lendo(); i++) try { Thread.sleep(100); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
        if (paraSeparar == null) le(c);
    }
    private static synchronized void le(Context c) {
        try {
            String pastas = app.forja.tela.Vigia.marca(c, app.forja.tela.Vigia.SWITCH);
            List<LibraryScanner.Title> t = varre(new LibraryScanner(c));
            app.forja.tela.Vigia.leu(app.forja.tela.Vigia.SWITCH, pastas);
            titulos(c, t);
        } catch (RuntimeException e) { android.util.Log.w("Forja", "biblioteca do Switch: " + e); }
    }
    public static List<File> raizes(Context c) { return PeanutsPrefs.roots(c); }
}
