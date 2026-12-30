// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.vita;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import org.vita3k.emulator.NativeLib;
import org.vita3k.emulator.data.EmulatorConfig;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import app.forja.core.Contrato;
import app.forja.core.PacoteVita;
import app.forja.core.Pastas;
import app.forja.tela.Opcoes;
import app.forja.tela.Vita;

/** O que se faz antes de um jogo de PS Vita abrir, fora da linha da tela: o firmware, o jogo e o que está na pasta dele entram na memória do console, e os ajustes do Forja chegam ao motor */
final class Preparo {
    private static final String TAG = "Forja";
    private static final long GUARDA = 300L << 20;
    private final Context c; private final Intent i; private final Consumer<String> diz;
    private final String chave; private final File dados = Vita.dados(), pasta, app, marcas;

    Preparo(Context c, Intent i, Consumer<String> diz) {
        this.c = c; this.i = i; this.diz = diz;
        chave = i.getStringExtra(Contrato.SERIAL); pasta = new File(i.getStringExtra(Contrato.PASTA));
        app = new File(dados, "vita/ux0/app/" + chave); marcas = new File(dados, "forja/" + chave + ".txt");
    }

    static String motor() { return Vita.dados().getPath(); }

    void tudo() throws IOException {
        if (Iniciador.erro != null) throw new IOException(Iniciador.erro);
        if (!dados.isDirectory() && !dados.mkdirs()) throw new IOException("não consegui criar " + dados);
        File quieto = new File(dados, ".nomedia");
        if (!quieto.exists()) quieto.createNewFile();                                  // as imagens de dentro dos jogos ficam fora da galeria
        if (!NativeLib.INSTANCE.isInitialized() && !NativeLib.INSTANCE.init(motor())) throw new IOException("o motor do PS Vita não abriu a pasta " + dados);
        firmware();
        jogo();
        mods();
        texturas();
        save();
        ajustes(c, chave, true);
    }

    // ---- Firmware ----

    private void firmware() throws IOException {
        File feito = new File(dados, "forja/firmware.txt");
        List<String> ja = linhas(feito), agora = new ArrayList<>();
        List<File> l = new ArrayList<>();
        pups(new File(i.getStringExtra(Contrato.RAIZ), Pastas.SISTEMA), 0, l);
        l.sort((a, b) -> Long.compare(b.length(), a.length()));                        // o do sistema primeiro
        for (File f : l) {
            String m = marca(f);
            if (!ja.contains(m)) {
                espaco(f.length() * 3);
                diz.accept("Instalando o firmware: " + f.getName());
                String v = NativeLib.INSTANCE.installFirmware(f.getPath(), (p, s) -> diz.accept("Instalando o firmware: " + p + "%"));
                if (v.isEmpty()) { Log.w(TAG, "vita: o motor recusou " + f.getName()); continue; }
                Log.i(TAG, "vita: firmware " + v + " de " + f.getName());
            }
            agora.add(m);
        }
        for (String m : ja) if (!agora.contains(m)) agora.add(m);                      // o arquivo pode sair da pasta: o que foi instalado fica
        if (!agora.equals(ja)) grava(feito, agora);
        if (PacoteVita.doConsole(chave) && (NativeLib.INSTANCE.getFirmwareInstallStateMask() & 2) == 0)
            throw new IOException(l.isEmpty() ? "falta o firmware do PS Vita em Forja/Sistema" : "o firmware que está em Forja/Sistema não serviu. Copie de novo o arquivo .PUP do PS Vita");
    }
    private static void pups(File d, int fundo, List<File> out) {
        File[] l = d.listFiles();
        if (l == null) return;
        for (File f : l) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (f.isDirectory()) { if (fundo < 5 && !n.startsWith(".")) pups(f, fundo + 1, out); }
            else if (n.endsWith(".pup") && !n.startsWith("ps3")) out.add(f);
        }
    }

    // ---- O jogo, as atualizações e o conteúdo extra ----

    private void jogo() throws IOException {
        File fonte = new File(i.getStringExtra(Contrato.JOGO));
        List<String> ja = linhas(marcas);
        boolean instalado = fonte.equals(app);
        String m = "jogo " + marca(fonte);
        if (!instalado && (!ja.contains(m) || !new File(app, "eboot.bin").isFile())) {
            devolve();                                                                  // os originais que um mod trocou são da cópia antiga
            instala(fonte, "Instalando o jogo");
            if (!new File(app, "eboot.bin").isFile()) throw new IOException("a cópia não tem o eboot.bin, o programa do jogo");
            ja = new ArrayList<>(Collections.singletonList(m));                         // o motor troca a pasta inteira: a atualização entra de novo
            grava(marcas, ja);
        }
        Map<String, File> extras = new TreeMap<>();                                    // da versão mais antiga para a mais nova
        List<String> nomes = i.getStringArrayListExtra(Contrato.EXTRAS);
        if (nomes != null) for (String n : nomes) extra(new File(n), extras);
        for (String p : new String[] {Pastas.UPDATES, Pastas.DLC}) {
            File[] l = new File(pasta, p).listFiles();
            if (l != null) for (File f : l) {
                if (f.getName().startsWith(".")) continue;
                if (f.isDirectory()) for (File x : PacoteVita.pastas(f)) extra(x, extras); else if (PacoteVita.parece(f.getName())) extra(f, extras);
            }
        }
        for (File f : extras.values()) {
            String x = "extra " + marca(f);
            if (ja.contains(x)) continue;
            devolve();
            try { instala(f, "Juntando " + f.getName()); } catch (IOException e) { Log.w(TAG, "vita: " + f.getName() + ": " + e.getMessage()); continue; }   // o jogo abre sem ele
            ja = new ArrayList<>(ja);
            ja.add(x);
            grava(marcas, ja);
        }
    }
    private void extra(File f, Map<String, File> out) {
        try {
            PacoteVita p = PacoteVita.ler(f);
            if (p == null || p.protegido || !p.chave.equals(chave) || p.tipo.equals(PacoteVita.JOGO)) return;
            out.put((p.tipo.equals(PacoteVita.EXTRA) ? "1" : "0") + p.versao + "|" + f.getPath(), f);
        } catch (IOException e) { Log.w(TAG, "vita: " + f.getName() + ": " + e); }
    }

    private void instala(File f, String titulo) throws IOException {
        diz.accept(titulo);
        boolean ok;
        if (f.isDirectory()) { espaco(tamanho(f, 0)); ok = NativeLib.INSTANCE.installFolder(f.getPath()) > 0; }
        else {
            PacoteVita p = PacoteVita.ler(f);
            if (p == null) throw new IOException("o arquivo está incompleto ou não é um pacote de PS Vita");
            if (p.protegido) throw new IOException("a cópia ainda tem a proteção da loja, e o app não a tira");
            espaco(p.tamanho);
            int[] antes = {-1};
            ok = NativeLib.INSTANCE.installArchive(f.getPath(), (n, s) -> { if (n != antes[0]) diz.accept(titulo + ": " + Math.min(100, antes[0] = n) + "%"); }, true);
        }
        if (!ok) throw new IOException("o motor não aceitou " + f.getName() + ". Ele pode estar incompleto, ou ainda ter a proteção da loja");
    }
    private void espaco(long n) throws IOException { if (dados.getUsableSpace() < n + GUARDA) throw new IOException("falta espaço: são precisos " + ((n + GUARDA) >> 20) + " MB livres"); }
    private static long tamanho(File d, int fundo) {
        long n = 0;
        File[] l = d.listFiles();
        if (l != null) for (File f : l) n += f.isDirectory() ? fundo < 12 ? tamanho(f, fundo + 1) : 0 : f.length();
        return n;
    }

    // ---- Mods, traduções e dublagem: os arquivos entram por cima dos do jogo, e os originais ficam guardados ----

    private File originais() { return new File(dados, "forja/originais/" + chave); }

    private void mods() throws IOException {
        Map<String, File> quer = new LinkedHashMap<>();
        for (String p : new String[] {Pastas.MODS, Pastas.TRADUCOES, Pastas.DUBLAGEM}) {
            File d = new File(pasta, p);
            File[] l = d.listFiles(f -> !f.getName().startsWith("."));
            if (l == null) continue;
            Arrays.sort(l);
            boolean soltos = false;
            for (File f : l) if (f.isDirectory() && !new File(app, f.getName()).isDirectory()) junta(raiz(f, 0), "", quer); else soltos = true;
            if (soltos) for (File f : l) if (f.isDirectory() ? new File(app, f.getName()).isDirectory() : !ignora(f.getName())) junta(f, f.getName(), quer);   // os arquivos do jogo, sem uma pasta em volta
        }
        List<String> marca = new ArrayList<>(), ja = linhas(new File(originais(), "lista.txt"));
        for (Map.Entry<String, File> x : quer.entrySet()) marca.add(x.getKey() + "\t" + marca(x.getValue()));
        Collections.sort(marca);
        if (marca.equals(ja)) return;
        diz.accept(quer.isEmpty() ? "Devolvendo os arquivos do jogo" : "Aplicando os mods");
        devolve();
        if (quer.isEmpty()) return;
        long n = 0;
        for (File f : quer.values()) n += f.length();
        espaco(n);
        // a lista primeiro: se faltar luz no meio, a próxima abertura sabe o que desfazer
        grava(new File(originais(), "desfazer.txt"), new ArrayList<>(quer.keySet()));
        for (Map.Entry<String, File> x : quer.entrySet()) {
            File alvo = new File(app, x.getKey()), o = new File(originais(), "arquivos/" + x.getKey());
            if (alvo.isFile() && !o.exists()) { pastaDe(o); Files.move(alvo.toPath(), o.toPath()); }
            pastaDe(alvo);
            Files.copy(x.getValue().toPath(), alvo.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        grava(new File(originais(), "lista.txt"), marca);
        Log.i(TAG, "vita: " + quer.size() + " arquivos de mod no " + chave);
    }
    /** A pasta que corresponde à do jogo: a que tem o código dele no nome (rePatch/PCSA00011), senão a que tem uma pasta ou um arquivo com o nome de um do jogo */
    private File raiz(File d, int fundo) {
        File[] l = d.listFiles(f -> !f.getName().startsWith("."));
        if (l == null || fundo > 5) return d;
        for (File f : l) if (f.isDirectory() && f.getName().equalsIgnoreCase(chave)) return f;
        if (d.getName().equalsIgnoreCase(chave)) return d;
        for (File f : l) if (new File(app, f.getName()).exists()) return d;
        File so = null;
        for (File f : l) if (f.isDirectory()) { if (so != null) return d; so = f; }
        return so == null ? d : raiz(so, fundo + 1);
    }
    private static boolean ignora(String n) { return n.toLowerCase(Locale.ROOT).matches(".*\\.(zip|txt|md|nfo|url|pdf|html?|ini)"); }
    private void junta(File f, String rel, Map<String, File> out) {
        if (f.isFile()) { if (!rel.isEmpty() && !rel.toLowerCase(Locale.ROOT).startsWith("sce_sys/param.sfo")) out.put(rel, f); return; }
        File[] l = f.listFiles(x -> !x.getName().startsWith("."));
        if (l == null) return;
        Arrays.sort(l);
        for (File x : l) junta(x, rel.isEmpty() ? nome(app, x.getName()) : rel + "/" + nome(new File(app, rel), x.getName()), out);
    }
    /** O console não distingue maiúsculas, e o aparelho pode distinguir: vale o nome que o jogo já usa */
    private static String nome(File d, String n) {
        if (new File(d, n).exists()) return n;
        String[] l = d.list();
        if (l != null) for (String x : l) if (x.equalsIgnoreCase(n)) return x;
        return n;
    }
    private void devolve() throws IOException {
        File o = originais();
        for (String r : linhas(new File(o, "desfazer.txt"))) {
            File g = new File(o, "arquivos/" + r), alvo = new File(app, r);
            if (g.isFile()) { pastaDe(alvo); Files.move(g.toPath(), alvo.toPath(), StandardCopyOption.REPLACE_EXISTING); } else alvo.delete();
        }
        apaga(o);
    }
    private static void pastaDe(File f) throws IOException { File d = f.getParentFile(); if (!d.isDirectory() && !d.mkdirs() && !d.isDirectory()) throw new IOException("não consegui criar " + d); }
    private static void apaga(File d) { File[] l = d.listFiles(); if (l != null) for (File f : l) apaga(f); d.delete(); }

    // ---- Texturas: o motor só as lê na pasta dele ----

    private void texturas() throws IOException {
        File de = new File(pasta, Pastas.TEXTURAS), para = new File(dados, "textures/import/" + chave), feito = new File(dados, "forja/" + chave + "-texturas.txt");
        Map<String, File> l = new TreeMap<>();
        imagens(de, 0, l);
        List<String> marca = new ArrayList<>();
        for (File f : l.values()) marca.add(marca(f));
        if (marca.equals(linhas(feito))) return;
        diz.accept("Copiando as texturas");
        apaga(para);
        if (!l.isEmpty()) {
            long n = 0;
            for (File f : l.values()) n += f.length();
            espaco(n);
            if (!para.mkdirs() && !para.isDirectory()) throw new IOException("não consegui criar " + para);
            for (Map.Entry<String, File> x : l.entrySet()) Files.copy(x.getValue().toPath(), new File(para, x.getKey()).toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        grava(feito, marca);
    }
    private static void imagens(File d, int fundo, Map<String, File> out) {
        File[] l = d.listFiles(f -> !f.getName().startsWith("."));
        if (l == null) return;
        Arrays.sort(l);
        for (File f : l) if (f.isDirectory()) { if (fundo < 6) imagens(f, fundo + 1, out); } else if (f.getName().toLowerCase(Locale.ROOT).matches(".*\\.(png|dds)")) out.put(f.getName(), f);
    }

    // ---- Um save trazido do console ----

    /** Só entra quando o jogo ainda não tem um aqui: nenhum save é trocado por este caminho. O arquivo de sincronização e a lista de saves cuidam do resto */
    private void save() {
        File alvo = new File(dados, "vita/ux0/user/00/savedata/" + chave);
        String[] tem = alvo.list();
        if (tem != null && tem.length > 0) return;
        File de = savedata(new File(pasta, Pastas.SAVES), 0);
        if (de == null) return;
        try { copia(de, alvo); Log.i(TAG, "vita: save trazido de " + de); } catch (IOException e) { Log.w(TAG, "vita: save: " + e); }
    }
    private static File savedata(File d, int fundo) {
        if (new File(d, "sce_sys").isDirectory()) return d;
        File[] l = d.listFiles(File::isDirectory);
        if (l != null && fundo < 4) for (File f : l) { File x = savedata(f, fundo + 1); if (x != null) return x; }
        return null;
    }
    private static void copia(File de, File para) throws IOException {
        if (de.isDirectory()) { if (!para.isDirectory() && !para.mkdirs()) throw new IOException("não consegui criar " + para); File[] l = de.listFiles(); if (l != null) for (File f : l) copia(f, new File(para, f.getName())); }
        else Files.copy(de.toPath(), para.toPath(), StandardCopyOption.COPY_ATTRIBUTES);
    }

    // ---- Os ajustes ----

    /** abrindo: também o que só vale antes de o jogo ligar, como o driver */
    static void ajustes(Context c, String chave, boolean abrindo) {
        EmulatorConfig g = abrindo ? NativeLib.INSTANCE.getDefaultConfig() : NativeLib.INSTANCE.getCustomConfig(chave);
        if (g == null) g = NativeLib.INSTANCE.getGlobalConfig();
        if (g == null) return;
        g.resolutionMultiplier = Float.parseFloat(v(c, chave, Vita.RESOLUCAO));
        g.anisotropicFiltering = Integer.parseInt(v(c, chave, Vita.CHAO));
        g.screenFilter = v(c, chave, Vita.FILTRO);
        g.stretchDisplayArea = liga(c, chave, Vita.PROPORCAO);
        g.highAccuracy = liga(c, chave, Vita.PRECISAO);
        g.importTextures = liga(c, chave, Vita.TEXTURAS) && new File(Vita.dados(), "textures/import/" + chave).isDirectory();
        g.asyncPipelineCompilation = liga(c, chave, Vita.EFEITOS);
        g.disableSurfaceSync = liga(c, chave, Vita.LEITURA);
        g.cpuOpt = liga(c, chave, Vita.CPU);
        g.turboMode = liga(c, chave, Vita.TURBO);
        g.fpsHack = liga(c, chave, Vita.SESSENTA);
        g.audioVolume = Integer.parseInt(v(c, chave, Vita.VOLUME));
        g.ngsEnable = liga(c, chave, Vita.NGS);
        g.disableMotion = !liga(c, chave, Vita.MOVIMENTO);
        g.pstvMode = liga(c, chave, Vita.EXTRAS);
        g.sysButton = Integer.parseInt(v(c, chave, Vita.CONFIRMA));
        g.sysLang = Integer.parseInt(v(c, chave, Vita.IDIOMA));
        g.imeLangs = g.sysLang == 17 ? 0x20004L : g.sysLang == 7 ? 0x204L : 4L;       // o teclado: inglês, e o português escolhido
        g.sysDateFormat = 1;                                                           // dia, mês e ano, em 24 horas
        g.sysTimeFormat = 1;
        g.shaderCache = true;
        g.showCompileShaders = true;
        g.checkForUpdates = false;
        g.performanceOverlay = false;
        if (abrindo) {
            String m = v(c, chave, Vita.MEMORIA);
            g.customDriverName = Driver.escolhe(c, chave);
            if (!m.equals("auto")) g.memoryMapping = m;
            NativeLib.INSTANCE.setFastCores(Integer.parseInt(v(c, chave, Vita.NUCLEOS)));
            Log.i(TAG, "vita: " + chave + " em " + g.resolutionMultiplier + "x, driver " + (g.customDriverName.isEmpty() ? "do aparelho" : g.customDriverName) + ", memória " + g.memoryMapping);
        }
        NativeLib.INSTANCE.saveSettings(null, g);                                      // o idioma, o botão e a tela inteira são do console, e não de um jogo
        NativeLib.INSTANCE.saveSettings(chave, g);
    }
    static String v(Context c, String chave, Opcoes.Opcao q) { return Vita.valor(c, chave, q); }
    static boolean liga(Context c, String chave, Opcoes.Opcao q) { return v(c, chave, q).equals("1"); }

    // ---- Pequenas coisas ----

    private static String marca(File f) {
        File x = f.isDirectory() ? new File(f, "sce_sys/param.sfo") : f, e = new File(f, "eboot.bin");
        return f.getName() + "|" + x.length() + "|" + x.lastModified() + (f.isDirectory() ? "|" + e.length() + "|" + e.lastModified() : "");
    }
    private static List<String> linhas(File f) { try { return Files.readAllLines(f.toPath(), StandardCharsets.UTF_8); } catch (IOException e) { return new ArrayList<>(); } }
    private static void grava(File f, List<String> l) throws IOException { pastaDe(f); Files.write(f.toPath(), l, StandardCharsets.UTF_8); }

    /** O driver de vídeo que vem no app: o da Mesa para as placas Adreno, e o da Xclipse. Um que não chega à primeira imagem não é tentado de novo sozinho */
    static final class Driver {
        private static SharedPreferences p(Context c) { return c.getSharedPreferences("vita", Context.MODE_PRIVATE); }

        static String escolhe(Context c, String chave) {
            String q = v(c, chave, Vita.DRIVER);
            boolean adreno = NativeLib.INSTANCE.shouldShowTurboModeOption();
            String arq = adreno ? "driver-adreno.zip" : "driver-xclipse.zip";
            if (p(c).getBoolean("tentando", false)) { falhou(c, chave, arq); if (!q.equals("aberto")) return ""; }
            if (q.equals("sistema") || q.equals("auto") && (!adreno || p(c).getString("ruim", "").equals(versao(c, arq)))) return "";
            if (!adreno && !android.os.Build.HARDWARE.toLowerCase(Locale.ROOT).matches(".*(exynos|s5e).*")) return "";   // não há um aberto para as outras placas
            try {
                String nome = instala(c, arq);
                int[] r = NativeLib.INSTANCE.getCustomDriverSupportInfo(nome);
                Log.i(TAG, "vita: driver " + nome + ", estado " + r[1] + ", memória " + Integer.toBinaryString(r[0]));
                if (r[1] != 1) return "";
                p(c).edit().putBoolean("tentando", true).commit();
                return nome;
            } catch (IOException e) { Log.w(TAG, "vita: driver: " + e); return ""; }
        }
        private static void falhou(Context c, String chave, String arq) {
            Log.w(TAG, "vita: o driver aberto não chegou à primeira imagem da última vez");
            p(c).edit().putBoolean("tentando", false).putString("ruim", versao(c, arq)).commit();
        }
        /** A primeira imagem veio, ou a pessoa saiu antes dela */
        static void deuCerto(Context c) { if (p(c).getBoolean("tentando", false)) p(c).edit().putBoolean("tentando", false).commit(); }

        private static String versao(Context c, String arq) { try { return arq + " " + c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime; } catch (android.content.pm.PackageManager.NameNotFoundException e) { return arq; } }

        /** O motor guarda cada driver com o nome do arquivo, e não troca um que já existe: a versão do app vai no nome */
        private static String instala(Context c, String arq) throws IOException {
            String nome = "forja-" + Long.toHexString(versao(c, arq).hashCode() & 0xffffffffL), base = arq.replace(".zip", "");
            nome = base + "-" + nome;
            File raiz = new File(c.getFilesDir(), "driver");
            if (new File(raiz, nome + "/driver_name.txt").isFile()) return nome;
            File[] velhos = raiz.listFiles((d, n) -> n.startsWith("driver-"));
            if (velhos != null) for (File f : velhos) apaga(f);
            File z = new File(c.getCacheDir(), nome + ".zip");
            try (InputStream in = c.getAssets().open("forja/" + arq)) { Files.copy(in, z.toPath(), StandardCopyOption.REPLACE_EXISTING); }
            try { if (NativeLib.INSTANCE.installCustomDriver(z.getPath()).isEmpty()) throw new IOException("o motor não aceitou o driver"); } finally { z.delete(); }
            return nome;
        }
    }
}
