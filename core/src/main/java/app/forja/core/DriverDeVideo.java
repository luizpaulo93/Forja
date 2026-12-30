// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * As contas do seletor de driver de vídeo, sem nada do Android, para os testes: para qual placa um driver foi feito, qual escolha vale para um jogo, o que cada motor
 * guardava antes de haver um seletor só, e a marca de que um jogo está abrindo com um driver.
 */
public final class DriverDeVideo {
    private DriverDeVideo() {}

    /** As placas de vídeo de celular que aceitam driver trocado, e a que não tem nenhum */
    public enum Placa { ADRENO, XCLIPSE, MALI, POWERVR }

    /** A placa deste aparelho, pelo nome que o Android dá ("Adreno (TM) 740", "Samsung Xclipse 950", "Mali-G715-Immortalis MC11"); null quando não dá para saber */
    public static Placa daGpu(String nome) {
        String n = nome == null ? "" : nome.toLowerCase(Locale.ROOT);
        return n.contains("adreno") ? Placa.ADRENO : n.contains("xclipse") ? Placa.XCLIPSE : n.contains("mali") || n.contains("immortalis") ? Placa.MALI : n.contains("powervr") ? Placa.POWERVR : null;
    }

    private static final Pattern DE_ADRENO = Pattern.compile("freedreno|turnip|adreno|qualcomm|snapdragon|vulkan\\.ad|kgsl"),
            DE_XCLIPSE = Pattern.compile("xclipse|exynos|mdiex|vulkan\\.samsung|libvulkan_radeon|radv"),
            DE_MALI = Pattern.compile("panvk|panfrost|malisx2|libmali|\\bmali\\b|immortalis");

    /** A placa para a qual um driver foi feito: primeiro pelo nome da biblioteca, que não engana, depois pelo nome, pelo fabricante e pela descrição. null: o pacote não diz */
    public static Placa doDriver(String biblioteca, String... textos) {
        for (int i = -1; i < textos.length; i++) {
            String s = i < 0 ? biblioteca : textos[i];
            if (s == null) continue;
            s = s.toLowerCase(Locale.ROOT);
            boolean a = DE_ADRENO.matcher(s).find(), x = DE_XCLIPSE.matcher(s).find(), m = DE_MALI.matcher(s).find();
            if ((a ? 1 : 0) + (x ? 1 : 0) + (m ? 1 : 0) == 1) return a ? Placa.ADRENO : x ? Placa.XCLIPSE : Placa.MALI;
        }
        return null;
    }

    /** Um driver feito para outra placa não abre nesta. Quando um dos dois lados não se sabe, a pessoa decide */
    public static boolean serve(Placa gpu, Placa driver) { return gpu == null || driver == null || gpu == driver; }

    // ---- Qual escolha vale ----

    public static final String AUTOMATICO = "auto", SISTEMA = "sistema";

    /** A primeira escolha que vale, da mais particular (o jogo) à mais geral. null num nível: segue o de baixo. Um driver que não está mais no app também segue adiante */
    public static String vale(java.util.function.Predicate<String> existe, String... niveis) {
        for (String v : niveis) if (v != null && (v.equals(AUTOMATICO) || v.equals(SISTEMA) || existe.test(v))) return v;
        return AUTOMATICO;
    }

    // ---- O que cada motor guardava antes ----

    /** O driver escolhido em settings.xml do motor do Wii U, ou null */
    public static String doSettingsWiiU(String xml) {
        Matcher m = Pattern.compile("<custom_driver_path>([^<]+)</custom_driver_path>").matcher(xml == null ? "" : xml);
        if (!m.find()) return null;
        String v = m.group(1).trim().replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&");
        return v.isEmpty() ? null : v;
    }

    /** O driver escolhido no perfil de um jogo de Wii U: SISTEMA, a pasta do driver, ou null (segue o geral) */
    public static String doPerfilWiiU(String ini) {
        String modo = doIni(ini, "AndroidDriver", "mode"), pasta = doIni(ini, "AndroidDriver", "customPath");
        if (modo == null) return null;
        if (modo.equals("1") || modo.equalsIgnoreCase("system")) return SISTEMA;
        return (modo.equals("2") || modo.equalsIgnoreCase("custom")) && pasta != null ? pasta : null;
    }

    /** O valor de uma chave de um arquivo INI, sem aspas; null quando não há, ou está vazio */
    public static String doIni(String ini, String secao, String chave) {
        boolean dentro = false;
        for (String l : (ini == null ? "" : ini).split("\\R")) {
            l = l.trim();
            if (l.startsWith("[")) { dentro = l.equalsIgnoreCase("[" + secao + "]"); continue; }
            int i = l.indexOf('=');
            if (!dentro || i < 0 || !l.substring(0, i).trim().equalsIgnoreCase(chave)) continue;
            String v = l.substring(i + 1).trim();
            if (v.length() > 1 && v.startsWith("\"") && v.endsWith("\"")) v = v.substring(1, v.length() - 1);
            return v.isEmpty() ? null : v;
        }
        return null;
    }

    // ---- A marca de um jogo abrindo com um driver: escrita pela biblioteca, apagada pelo motor quando o jogo já anda ----

    public static File marca(File arquivos, String processo) { return new File(arquivos, "driver-abrindo-" + processo.replace(":", "")); }

    public static void abrindo(File arquivos, String processo, String console, String jogo, String driver, String ligadas, long agora) throws IOException {
        Files.write(marca(arquivos, processo).toPath(), (console + "\n" + jogo + "\n" + driver + "\n" + ligadas + "\n" + agora).getBytes(StandardCharsets.UTF_8));
    }

    /** { console, jogo, driver, contagem de vezes que o aparelho ligou, quando }, ou null quando não há marca */
    public static String[] abriu(File arquivos, String processo) {
        File m = marca(arquivos, processo);
        if (!m.isFile()) return null;
        try {
            String[] l = new String(Files.readAllBytes(m.toPath()), StandardCharsets.UTF_8).split("\n");
            return l.length == 5 && l[4].matches("\\d+") ? l : null;
        } catch (IOException e) { return null; }
    }

    /** O jogo já anda com o driver: ele serve */
    public static void andou(File arquivos, String processo) { marca(arquivos, processo).delete(); }
}
