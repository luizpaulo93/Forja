// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.app;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import app.forja.core.DriverDeVideo;
import app.forja.core.DriverDeVideo.Placa;
import app.forja.core.Pastas;
import app.forja.core.Pastas.Console;
import app.forja.tela.Dolphin;
import app.forja.tela.Opcoes;

/**
 * O driver de vídeo de todos os consoles do Forja num lugar só. Há uma cópia de cada driver, em gpu_drivers/ (GpuDriver, DriverZip), e três níveis de escolha: a geral, a de um
 * console e a de um jogo. Vale a mais particular. Nenhuma passa para outro jogo nem para outro console.
 * As escolhas ficam em mais/driver.json; as do Switch continuam onde sempre estiveram, em Prefs. Cada motor recebe na abertura a pasta do driver que vale (paraAbrir), e só
 * ela: o que ele guardava antes veio para cá uma vez (migra).
 */
public final class Drivers {
    private Drivers() {}

    public static final String AUTOMATICO = DriverDeVideo.AUTOMATICO, SISTEMA = DriverDeVideo.SISTEMA;
    /** Os consoles que podem trocar de driver, na ordem da tela. Super Nintendo, Nintendo 64 e PSP desenham em OpenGL ES, que é sempre o do aparelho */
    public static final Console[] CONSOLES = {Console.PS2, Console.SWITCH, Console.WIIU, Console.GAMECUBE, Console.WII, Console.VITA};
    private static final String TAG = "Forja", K = "driver", SWITCH = "gpu_driver";

    public static boolean tem(Console k) { for (Console x : CONSOLES) if (x == k) return true; return false; }
    public static String nome(Console k) { return k == Console.PS2 ? "PlayStation 2" : k == Console.SWITCH ? "Nintendo Switch" : k.pasta; }

    // ---- As escolhas ----

    private static Opcoes o;
    private static synchronized Opcoes o(Context c) {
        if (o == null) { o = new Opcoes(new File(c.getFilesDir(), "mais/driver.json")); migra(c.getApplicationContext()); }
        else if (falta) migra(c.getApplicationContext());
        return o;
    }

    /** AUTOMATICO, SISTEMA ou a pasta de um driver */
    public static String geral(Context c) { String v = o(c).proprio(null, K); return v == null ? AUTOMATICO : v; }
    public static void geral(Context c, String v) { o(c).escreve(null, K, AUTOMATICO.equals(v) ? null : v); }

    /** A exceção de um console: SISTEMA ou a pasta de um driver; null segue o geral */
    public static String doConsole(Context c, Console k) {
        if (k != Console.SWITCH) return o(c).proprio(null, K + " " + k.name());
        o(c);
        SharedPreferences p = Prefs.of(c);
        if (!p.contains(SWITCH)) return null;
        String v = p.getString(SWITCH, "");
        return v.isEmpty() ? SISTEMA : v;
    }
    public static void doConsole(Context c, Console k, String v) {
        if (k != Console.SWITCH) { o(c).escreve(null, K + " " + k.name(), v); return; }
        SharedPreferences.Editor e = Prefs.of(c).edit();
        if (v == null) e.remove(SWITCH); else e.putString(SWITCH, SISTEMA.equals(v) ? "" : v);
        e.commit();   // o jogo roda em outro processo, que lê o arquivo ao abrir
    }

    /** A exceção de um jogo; null segue o console */
    public static String doJogo(Context c, Console k, String jogo) {
        if (jogo == null) return null;
        if (k != Console.SWITCH) return o(c).proprio(chave(k, jogo), K);
        String v = GpuDriver.choice(c, jogo);
        return GpuDriver.SYSTEM.equals(v) ? SISTEMA : v;
    }
    public static void doJogo(Context c, Console k, String jogo, String v) {
        if (k == Console.SWITCH) GpuDriver.choice(c, jogo, SISTEMA.equals(v) ? GpuDriver.SYSTEM : v);
        else o(c).escreve(chave(k, jogo), K, v);
    }
    private static String chave(Console k, String jogo) { return k.name() + " " + jogo.toUpperCase(Locale.ROOT); }

    /** O que está valendo: AUTOMATICO, SISTEMA ou a pasta de um driver que está no app e serve nesta placa. Sem jogo, para o console; sem console, o geral */
    public static String valor(Context c, Console k, String jogo) {
        Map<String, GpuDriver.Info> ha = new HashMap<>();
        for (GpuDriver.Info i : GpuDriver.installed(c)) if (serve(c, i)) ha.put(i.dir.getName(), i);
        return DriverDeVideo.vale(ha::containsKey, k == null ? null : doJogo(c, k, jogo), k == null ? null : doConsole(c, k), geral(c));
    }

    /** O driver que o motor abre; null: o do aparelho. Lê arquivos no PS Vita, que no automático usa o aberto nas placas Adreno */
    static GpuDriver.Info vale(Context c, Console k, String jogo) {
        String v = valor(c, k, jogo);
        if (k == Console.VITA && AUTOMATICO.equals(v) && DriverDoVita.serve(c)) try { return DriverDoVita.instala(c); } catch (IOException e) { Log.w(TAG, "driver do Vita: " + e); }
        return dePasta(c, v);
    }

    static GpuDriver.Info dePasta(Context c, String pasta) {
        if (pasta == null || pasta.equals(AUTOMATICO) || pasta.equals(SISTEMA)) return null;
        for (GpuDriver.Info i : GpuDriver.installed(c)) if (i.dir.getName().equals(pasta)) return i;
        return null;
    }

    /** O nome de uma escolha, para as linhas dos ajustes */
    public static String nomeDe(Context c, String v) {
        GpuDriver.Info i = dePasta(c, v);
        return i != null ? i.name : AUTOMATICO.equals(v) ? "Automático" : "Do aparelho";
    }

    /** A linha dos ajustes: o que vale aqui, e se é uma escolha só daqui */
    public static String resumo(Context c, Console k, String jogo) {
        String v = nomeDe(c, valor(c, k, jogo));
        if (k == null) {
            StringBuilder s = new StringBuilder(v);
            for (Console x : CONSOLES) if (doConsole(c, x) != null && !valor(c, x, null).equals(valor(c, null, null))) s.append(". ").append(nome(x)).append(": ").append(nomeDe(c, valor(c, x, null)));
            return s.toString();
        }
        if (k == Console.VITA && AUTOMATICO.equals(valor(c, k, jogo)) && DriverDoVita.serve(c)) v += " (o aberto, que vem no app)";
        return jogo != null ? v + (doJogo(c, k, jogo) != null ? ", só neste jogo" : ", como o padrão") : v + (doConsole(c, k) != null ? ", só neste console" : ", como em todos os consoles");
    }

    /** A versão nova de um driver ficou com outra pasta: quem usava a antiga passa a usar a nova */
    static void trocou(Context c, String antiga, String nova) { if (!antiga.isEmpty() && !antiga.equals(nova)) o(c).troca(K, antiga, nova); }

    // ---- A placa deste aparelho ----

    /** O nome da placa, lembrado da última vez em que o Android o disse; vazio quando não se sabe */
    public static String gpu(Context c) {
        String n = GpuGl.name(), antes = Prefs.of(c).getString("forja_gpu", "");
        if (n == null || n.isEmpty()) return antes;
        if (!n.equals(antes)) Prefs.of(c).edit().putString("forja_gpu", n).apply();
        return n;
    }
    public static Placa placa(Context c) { Placa p = DriverDeVideo.daGpu(gpu(c)); return p == null && DriverDoForja.xclipse(c) ? Placa.XCLIPSE : p; }
    static Placa placa(GpuDriver.Info i) { return DriverDeVideo.doDriver(i.library, i.name, i.dir.getName(), i.vendor, i.description); }
    static boolean serve(Context c, GpuDriver.Info i) { return DriverDeVideo.serve(placa(c), placa(i)); }
    /** Este driver, pela pasta dele, foi feito para esta placa */
    public static boolean serve(Context c, String pasta) { GpuDriver.Info i = dePasta(c, pasta); return i == null || serve(c, i); }
    /** Uma fonte de download só aparece na placa dos drivers dela */
    public static boolean fonteServe(Context c, String repo, String nome) { Placa f = DriverDeVideo.doDriver(null, repo, nome); return DriverDeVideo.serve(placa(c), f == null ? Placa.ADRENO : f); }

    // ---- O driver aberto que vem no app, para as placas Xclipse ----

    public static boolean temODoForja(Context c) { return DriverDoForja.serve(c); }
    /** O do Forja já está entre os instalados */
    public static boolean eODoForja(Context c, String pasta) { return DriverDoForja.ehEle(c, dePasta(c, pasta)); }
    /** Instala e devolve a pasta. Lê arquivos: fora da linha principal */
    public static String poeODoForja(Context c) throws IOException { return DriverDoForja.instala(c).dir.getName(); }

    // ---- Abrir um jogo (os motores que recebem o driver no pedido: todos menos o do Switch) ----

    /** O que o motor recebe: a pasta do driver ("" = o do aparelho), as variáveis dele, e o que dizer à pessoa quando a última abertura caiu com um driver */
    public static final class Abrir { public String pasta = "", ambiente, aviso; }

    /** Na biblioteca, logo antes de o jogo abrir, com o processo do motor fechado */
    public static Abrir paraAbrir(Context c, Console k, String jogo, String processo) {
        Abrir r = new Abrir();
        File arq = c.getFilesDir();
        String[] m = DriverDeVideo.abriu(arq, processo);
        if (m != null) {
            DriverDeVideo.andou(arq, processo);
            GpuDriver.Info i = dePasta(c, m[2]);
            Console q = console(m[0]);
            if (i != null && q != null && caiu(c, processo, m[3], Long.parseLong(m[4]))) {
                doJogo(c, q, m[1], SISTEMA);
                r.aviso = "Da última vez, um jogo fechou ao abrir com o driver " + i.name + ". Ele voltou para o do aparelho. Para trocar, abra Driver de vídeo nos ajustes dele";
            }
        }
        GpuDriver.Info i = vale(c, k, jogo);
        Log.i(TAG, "driver: " + k.name() + " " + jogo + ": " + (i == null ? "do aparelho" : i.label()));
        if (i == null) return r;
        r.pasta = i.dir.getPath();
        if (DriverDoForja.ehEle(c, i)) r.ambiente = "RADV_DEBUG=nort";
        if (k != Console.WIIU) try { DriverDeVideo.abrindo(arq, processo, k.name(), jogo, i.dir.getName(), ligadas(c), System.currentTimeMillis()); } catch (IOException e) { Log.w(TAG, "driver: " + e); }   // o motor do Wii U tem a marca dele
        return r;
    }

    private static Console console(String n) { try { return Console.valueOf(n); } catch (IllegalArgumentException e) { return null; } }
    private static String ligadas(Context c) { return String.valueOf(Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, 0)); }

    /** O motor caiu, ou o aparelho reiniciou, antes de o jogo andar. Fechar pela lista de apps não conta */
    private static boolean caiu(Context c, String processo, String ligadas, long desde) {
        if (!ligadas.equals(ligadas(c))) return true;
        try {
            for (ApplicationExitInfo x : c.getSystemService(ActivityManager.class).getHistoricalProcessExitReasons(c.getPackageName(), 0, 24)) {
                if (x.getTimestamp() < desde || !(c.getPackageName() + processo).equals(x.getProcessName())) continue;
                int r = x.getReason();
                if (r == ApplicationExitInfo.REASON_CRASH || r == ApplicationExitInfo.REASON_CRASH_NATIVE || r == ApplicationExitInfo.REASON_ANR) return true;
            }
        } catch (RuntimeException e) { Log.w(TAG, "driver: " + e); }
        return false;
    }

    // ---- O que cada motor guardava antes de haver um seletor só: vem uma vez, na primeira abertura depois da atualização ----

    private static boolean falta = true;

    private static void migra(Context c) {
        if (android.app.Application.getProcessName().indexOf(':') >= 0) { falta = false; return; }   // só a biblioteca, com os motores fechados
        falta = false;
        parte(c, "ps2", () -> doPs2(c));
        // os do Wii U e os do GameCube e Wii estão na pasta Forja: sem a permissão, fica para quando ela vier
        if (!android.os.Environment.isExternalStorageManager()) { falta = o.proprio(null, "veio wiiu") == null; return; }
        parte(c, "wiiu", () -> doWiiU(c));
        parte(c, "dolphin", () -> doDolphin(c));
    }

    private interface Parte { void anda() throws IOException, JSONException; }
    private static void parte(Context c, String nome, Parte p) {
        if (o.proprio(null, "veio " + nome) != null) return;
        try { p.anda(); } catch (IOException | JSONException | RuntimeException e) { Log.w(TAG, "driver: o que o " + nome + " guardava: " + e); }
        o.escreve(null, "veio " + nome, "1");
    }

    private static void poe(Console k, String jogo, String v) {
        String j = jogo == null ? null : chave(k, jogo), x = jogo == null ? K + " " + k.name() : K;
        if (v == null || o.proprio(j, x) != null) return;
        o.escreve(j, x, v);
        Log.i(TAG, "driver: veio a escolha de " + k.name() + (jogo == null ? "" : " " + jogo) + ": " + v);
    }

    /** PS2: os drivers em files/drivers, a escolha geral e as dos jogos nas preferências do motor */
    private static void doPs2(Context c) throws IOException, JSONException {
        Map<String, String> novo = new HashMap<>();
        File raiz = new File(c.getFilesDir(), "drivers");
        File[] l = raiz.listFiles(File::isDirectory);
        if (l != null) for (File d : l) { DriverZip.deleteTree(new File(d, "cache")); String n = traz(c, d, d.getName()); if (n != null) novo.put(d.getName(), n); }
        raiz.delete();
        SharedPreferences p = c.getSharedPreferences("ARMSX2", Context.MODE_PRIVATE);
        String g = p.getString("config.global", null), geral = g == null ? p.getString("customDriverId", "") : new JSONObject(g).optString("customDriverId", "");
        poe(Console.PS2, null, novo.get(geral));
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
            if (!e.getKey().startsWith("config.game.") || !(e.getValue() instanceof String)) continue;
            JSONObject x;
            try { x = new JSONObject((String) e.getValue()); } catch (JSONException q) { continue; }
            if (!x.has("customDriverId")) continue;
            String v = x.optString("customDriverId", ""), jogo = e.getKey().substring(12);
            if (!v.isEmpty()) poe(Console.PS2, jogo, novo.get(v)); else if (novo.containsKey(geral)) poe(Console.PS2, jogo, SISTEMA);
        }
    }

    /** Wii U: a opção do Forja, o driver de todos os jogos em settings.xml e o de cada um em gameProfiles */
    private static void doWiiU(Context c) throws IOException {
        File dados = app.forja.tela.WiiU.dados();
        Opcoes q = app.forja.tela.WiiU.opcoes(c);
        String g = q.proprio(null, K);
        if (SISTEMA.equals(g)) poe(Console.WIIU, null, SISTEMA);
        else {
            String s = pastaWiiU(c, DriverDeVideo.doSettingsWiiU(texto(new File(dados, "settings.xml"))));
            poe(Console.WIIU, null, s != null ? s : "aberto".equals(g) && temODoForja(c) ? poeODoForja(c) : null);
        }
        File[] l = new File(dados, "gameProfiles").listFiles((d, n) -> n.matches("(?i)[0-9a-f]{16}\\.ini"));
        if (l != null) for (File f : l) {
            String v = DriverDeVideo.doPerfilWiiU(texto(f));
            poe(Console.WIIU, f.getName().substring(0, 16), SISTEMA.equals(v) ? v : pastaWiiU(c, v));
        }
        for (String j : q.jogos()) {
            String v = q.proprio(j, K);
            if (SISTEMA.equals(v)) poe(Console.WIIU, j, v); else if ("aberto".equals(v) && temODoForja(c)) poe(Console.WIIU, j, poeODoForja(c));
        }
        File[] r = new File(dados, "customDrivers").listFiles(File::isDirectory);   // os que estavam lá sem ninguém usar
        if (r != null) for (File d : r) traz(c, d, null);
        new File(dados, "customDrivers").delete();
    }
    private static final Map<String, String> VIERAM = new HashMap<>();
    private static String pastaWiiU(Context c, String caminho) throws IOException {
        if (caminho == null) return null;
        if (!VIERAM.containsKey(caminho)) VIERAM.put(caminho, traz(c, new File(caminho), null));
        return VIERAM.get(caminho);
    }

    /** GameCube e Wii: um driver só, aberto em dolphin-drivers/Extracted e ligado em GFX.ini */
    private static void doDolphin(Context c) throws IOException {
        File d = new File(c.getFilesDir(), "dolphin-drivers/Extracted");
        if (!new File(d, "meta.json").isFile() || Files.isSymbolicLink(d.toPath())) return;
        String lib = DriverDeVideo.doIni(texto(new File(Dolphin.dados(), "Config/GFX.ini")), "Settings", "DriverLibName"), n = traz(c, d, null);
        if (lib == null) return;
        poe(Console.GAMECUBE, null, n);
        poe(Console.WII, null, n);
    }

    private static String texto(File f) throws IOException { return f.isFile() && f.length() < 4 << 20 ? new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8) : null; }

    /** Traz a pasta de um driver de um dos motores para gpu_drivers/ e devolve o nome dela lá; se o mesmo driver já está no app, fica só a cópia que está. null: não é um driver */
    private static String traz(Context c, File d, String nome) throws IOException {
        byte[] b = DriverZip.readMeta(new File(d, "meta.json"));
        if (b == null) return null;
        String lib, chama;
        try {
            JSONObject m = new JSONObject(new String(b, StandardCharsets.UTF_8));
            lib = m.optString("libraryName", "");
            chama = m.optString("name", "");
            if (lib.isEmpty()) { lib = "libvulkan_freedreno.so"; Files.write(new File(d, "meta.json").toPath(), m.put("libraryName", lib).toString().getBytes(StandardCharsets.UTF_8)); }
        } catch (JSONException e) { return null; }
        File so = new File(d, lib);
        if (lib.contains("/") || !so.isFile()) return null;
        for (GpuDriver.Info i : GpuDriver.installed(c)) if (iguais(so, new File(i.dir, i.library))) { DriverZip.deleteTree(d); return i.dir.getName(); }
        File raiz = GpuDriver.root(c);
        String n = DriverZip.safe(nome != null ? nome : chama);
        if (n.isEmpty()) n = "driver";
        File alvo = new File(raiz, n);
        for (int k = 2; alvo.exists(); k++) alvo = new File(raiz, n + "-" + k);
        if (!raiz.isDirectory() && !raiz.mkdirs()) throw new IOException("não consegui criar " + raiz);
        if (!d.renameTo(alvo)) {   // da memória compartilhada para a do app: copia, e só então apaga a de lá
            File t = new File(raiz, ".trazendo");
            DriverZip.deleteTree(t);
            if (!t.mkdirs()) throw new IOException("não consegui criar " + t);
            File[] l = d.listFiles(File::isFile);
            if (l != null) for (File f : l) Files.copy(f.toPath(), new File(t, f.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
            if (!t.renameTo(alvo)) { DriverZip.deleteTree(t); throw new IOException("não consegui guardar " + alvo); }
            DriverZip.deleteTree(d);
        }
        Log.i(TAG, "driver: " + d + " agora é " + alvo.getName());
        return alvo.getName();
    }

    private static boolean iguais(File a, File b) throws IOException {
        if (a.length() != b.length()) return false;
        try (InputStream x = new BufferedInputStream(new FileInputStream(a), 1 << 16); InputStream y = new BufferedInputStream(new FileInputStream(b), 1 << 16)) {
            for (int v; (v = x.read()) >= 0; ) if (v != y.read()) return false;
            return true;
        }
    }

    /** Apaga também o que o driver guardou para ir mais rápido. Nada disso é save */
    static void tirou(Context c, String pasta) {
        File[] l = new File(c.getFilesDir(), "driver-cache").listFiles(File::isDirectory);
        if (l != null) for (File p : l) DriverZip.deleteTree(new File(p, pasta));
    }
}
