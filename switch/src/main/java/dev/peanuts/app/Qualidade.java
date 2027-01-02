// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.PowerManager;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import app.forja.core.Forca;
import dev.peanuts.ui.Toasts;

/**
 * O menu Qualidade de um jogo de Switch: Automático (o padrão), quatro níveis prontos e Avançado, que é cada ajuste escolhido à mão. Um nível só escreve nos
 * ajustes que já existem (modo do console, escala da resolução e limite de quadros); mudar qualquer um deles à mão leva o jogo para Avançado, e o Automático não
 * mexe mais nele até a pessoa pedir. No Automático, o que foi aprendido fica guardado por jogo e por placa de vídeo com o driver dela.
 */
public final class Qualidade {
    private Qualidade() {}

    public static final int AUTOMATICO = 0, ECONOMIA = QualidadeRegra.ECONOMIA, FLUIDO = QualidadeRegra.FLUIDO, BONITO = QualidadeRegra.BONITO, MAXIMO = QualidadeRegra.MAXIMO, AVANCADO = 5;
    public static final String[] NOMES = {"Automático", "Economia", "Fluido", "Bonito", "Máximo", "Avançado"};
    static final String[] NOTAS = {
            "O app mede o jogo e escolhe. Recomendado",
            "Gasta menos bateria e esquenta menos. Imagem mais simples, a 30 quadros",
            "Mais quadros. Imagem do modo portátil",
            "Imagem da TV, mais nítida e mais pesada",
            "Imagem maior que a do console. Só para aparelho com folga",
            "Cada ajuste do seu jeito"};
    static final String KEY = "qualidade", DEGRAU = "qualidade_degrau", TETO = "qualidade_teto", TAXA = "qualidade_taxa", PLACA = "qualidade_placa", FORCA = "gpu_forca", ADIANTA = "gpu_adianta", PISO = "qualidade_piso", DISSE = "qualidade_disse", ANTES = "gerador_taxa_antes", CAIU = "qualidade_caiu";

    private static boolean mexendo;   // a própria Qualidade escreve nos ajustes: não é uma mudança à mão

    private static SharedPreferences p(Context c) { return Prefs.of(c); }
    private static String k(String chave, String id) { return Prefs.gameKey(chave, id); }

    /** O nível para os jogos que não têm um próprio */
    static int padrao(Context c) { int v = p(c).getInt(KEY, AUTOMATICO); return v < 0 || v > MAXIMO ? AUTOMATICO : v; }
    static void padrao(Context c, int v) { p(c).edit().putInt(KEY, v).commit(); }

    /** O nível de um jogo. Quem já tinha ajustes próprios nele antes do menu existir está em Avançado: a escolha da pessoa vale */
    public static int nivel(Context c, String id) {
        int v = p(c).getInt(k(KEY, id), -1);
        if (v >= AUTOMATICO && v <= AVANCADO) return v;
        return ScreenMode.own(c, id) || ResScale.own(c, id) || Prefs.ownFpsCap(c, id) ? AVANCADO : padrao(c);
    }

    /** Um dos ajustes foi mudado pela pessoa */
    static void aMao(Context c, String id) {
        if (mexendo || p(c).getInt(k(KEY, id), -1) == AVANCADO) return;
        p(c).edit().putInt(k(KEY, id), AVANCADO).commit();
    }

    /** A escolha da pessoa. De volta ao Automático, a medição começa de novo */
    public static void escolhe(Context c, String id, int nivel) {
        SharedPreferences.Editor e = p(c).edit().putInt(k(KEY, id), nivel);
        if (nivel == AUTOMATICO) for (String x : new String[] {DEGRAU, TETO, TAXA, PISO, PLACA, DISSE, CAIU}) e.remove(k(x, id));
        e.commit();
        zera();
        escreve(c, id);
    }

    /** Antes de o jogo abrir: os ajustes do nível dele, para o motor já começar certo */
    static void abre(Context c, String id) {
        if (nivel(c, id) == AVANCADO) return;
        escreve(c, id);
        zera();
    }

    // ---- Do nível para os ajustes ----

    private static void escreve(Context c, String id) {
        int n = nivel(c, id);
        if (n == AVANCADO) return;
        boolean auto = n == AUTOMATICO;
        if (auto) n = degrau(c, id);
        mexendo = true;
        try {
            if (ScreenMode.fixed(id) == null) ScreenMode.set(c, id, n <= FLUIDO ? 1 : 0);
            ResScale.set(c, id, n == ECONOMIA ? 3 : n == MAXIMO ? 6 : ResScale.ONE);
            Integer taxa = null;
            if (auto) {
                Prefs.fpsCap(c, id, null);
                livre = limite(c, id);   // o que o jogo teria sem a trava: o Automático não passa disso
                Profile q = Profile.of(id);
                if (!Prefs.limited(id) && Prefs.fpsCap(c, id) <= 0 && q != null && q.fpsTarget > 0) livre = q.fpsTarget;
                int t = p(c).getInt(k(TAXA, id), 0);
                if (t > 0 && (t == livre || aceita(c, id, t))) taxa = guardada(id, t);
                else if (t == 30 && do30(c, id)) taxa = FrameRateCaps.GAME_OWNED;
                else if (t == 0 && n == ECONOMIA && Aparelho.fraco(c) && !Leve.ritmo(c, id) && aceita(c, id, 30)) {   // um aparelho simples começa em 30 firmes, e sobe sozinho se sobrar folga
                    p(c).edit().putInt(k(TAXA, id), 30).putInt(k(PISO, id), 30).commit();
                    taxa = 30;
                }
            }
            if (n == ECONOMIA && taxa == null && !(auto && Leve.ritmo(c, id))) { if (aceita(c, id, 30)) taxa = 30; else if (do30(c, id) && !auto) taxa = FrameRateCaps.GAME_OWNED; }
            if (n == FLUIDO && !auto && aceita(c, id, 60)) taxa = guardada(id, 60);
            if (Leve.gerador(c, id)) taxa = trinta(c, id);   // 30 reais, 60 na tela
            Prefs.fpsCap(c, id, taxa);
        } finally { mexendo = false; }
    }

    private static int livre = 60;
    /** Num jogo com limite próprio, 60 é guardado como 0 */
    private static int guardada(String id, int fps) { return fps == 60 && Prefs.limited(id) ? 0 : fps; }
    private static int[] taxas(Context c, String id) { return Prefs.limited(id) ? Prefs.paceOffered(c, id) : Prefs.offeredCaps(c, id); }
    private static boolean aceita(Context c, String id, int fps) {
        if (Prefs.ownRate(c, id)) return false;   // o jogo escolhe a própria taxa: um limite não faria nada
        int[] v = taxas(c, id);
        return FrameRateCaps.contains(v, fps) || fps == 60 && Prefs.limited(id) && FrameRateCaps.contains(v, 0);
    }

    /**
     * Um jogo que o motor leva a 60 e que não aceita um limite de 30, mas que no console roda a 30: lá o passo do jogo anda junto com a taxa. Abaixo de 60 ele fica em
     * câmera lenta, e a taxa do próprio jogo são os 30 do console. Só os que foram conferidos
     */
    private static boolean do30(Context c, String id) { return SO_60.contains(id) && Prefs.limited(id) && !aceita(c, id, 30) && FrameRateCaps.contains(taxas(c, id), FrameRateCaps.GAME_OWNED); }
    private static final java.util.Set<String> SO_60 = java.util.Collections.singleton("01006E001823C000");   // Sonic Racing: CrossWorlds
    /** O valor que prende o jogo em 30; null quando ele não aceita */
    private static Integer trinta(Context c, String id) { return aceita(c, id, 30) ? (Integer) 30 : do30(c, id) ? (Integer) FrameRateCaps.GAME_OWNED : null; }
    static boolean segura30(Context c, String id) { return trinta(c, id) != null; }
    /** "30 reais, 60 na tela" ligado ou desligado. Num jogo em Avançado, a taxa de antes volta quando ele desliga */
    static void prende(Context c, String id, boolean on) {
        if (nivel(c, id) != AVANCADO) { escreve(c, id); return; }
        mexendo = true;
        try {
            SharedPreferences.Editor e = p(c).edit();
            if (on) {
                if (Prefs.ownFpsCap(c, id)) e.putInt(k(ANTES, id), p(c).getInt(k("fps_cap", id), 0)); else e.remove(k(ANTES, id));
                e.commit();
                Prefs.fpsCap(c, id, trinta(c, id));
            } else {
                Prefs.fpsCap(c, id, p(c).contains(k(ANTES, id)) ? (Integer) p(c).getInt(k(ANTES, id), 0) : null);
                p(c).edit().remove(k(ANTES, id)).commit();
            }
        } finally { mexendo = false; }
    }

    // ---- O que o Automático sabe deste jogo neste aparelho ----

    private static Map<String, String> placaDe(Context c, String id) {
        GpuDriver.Info d = GpuDriver.selected(c, id);
        Map<String, String> f = d == null ? null : Prefs.facts(c, d.dir.getName());
        return Recommend.known(f) ? f : Prefs.facts(c, Recommend.SYSTEM);
    }
    private static long numero(String s) {
        try { return s == null ? 0 : s.startsWith("0x") || s.startsWith("0X") ? Long.parseLong(s.substring(2), 16) : Long.parseLong(s); } catch (NumberFormatException e) { return 0; }
    }
    private static final String LEVE = "/leve";   // um aparelho simples que já media pela regra antiga recomeça uma vez, no nível leve
    private static String assinatura(Context c, String id) {
        Map<String, String> f = placaDe(c, id);
        return (f == null ? "" : f.get("gpu.vendor") + "/" + f.get("gpu.device") + "/" + f.get("driver.id")) + (Aparelho.fraco(c) ? LEVE : "");
    }

    /** O nível de partida deste aparelho, para o PS2 usar a mesma leitura da placa de vídeo */
    public static int partida(Context c) {
        Map<String, String> f = Prefs.facts(c, Recommend.SYSTEM);
        if (!Recommend.known(f)) return FLUIDO;
        int v = QualidadeRegra.partida(numero(f.get("gpu.vendor")), numero(f.get("gpu.device")));
        int forca = Aparelho.forca(c);
        if (forca == Forca.MINIMO) return ECONOMIA;
        if (forca <= Forca.MEDIO) return Math.min(v, FLUIDO);
        return v == FLUIDO && (numero(f.get("gpu.vendor")) == 0x144D || numero(f.get("gpu.device")) >>> 24 == 0x43) ? BONITO : v;   // o PS2 pesa bem menos: 3x nas placas fortes
    }

    static int degrau(Context c, String id) {
        String agora = assinatura(c, id), antes = p(c).getString(k(PLACA, id), null);
        int v = p(c).getInt(k(DEGRAU, id), 0);
        if (v >= ECONOMIA && v <= MAXIMO && (agora.equals(antes) || agora.startsWith("null") && agora.endsWith(LEVE) == (antes != null && antes.endsWith(LEVE)))) return v;
        Map<String, String> f = placaDe(c, id);
        v = f == null ? FLUIDO : QualidadeRegra.partida(numero(f.get("gpu.vendor")), numero(f.get("gpu.device")));
        if (Prefs.lowRam(c) && v > FLUIDO) v = FLUIDO;
        v = QualidadeRegra.comeco(v, Aparelho.forca(c));
        p(c).edit().putInt(k(DEGRAU, id), v).putString(k(PLACA, id), agora).remove(k(TETO, id)).remove(k(TAXA, id)).remove(k(PISO, id)).remove(k(DISSE, id)).commit();
        return v;
    }

    /** A linha do menu: o nível, e no Automático o que ele está usando */
    public static String agora(Context c, String id) {
        int n = nivel(c, id);
        return n == AUTOMATICO ? "Automático (" + NOMES[degrau(c, id)] + ")" : NOMES[n];
    }

    /** O que o Automático viu por último, para a página do jogo e o menu; null sem nada a dizer */
    static String contou(Context c, String id) {
        int n = nivel(c, id);
        if (n == AVANCADO) return "Você escolheu cada ajuste. Para o app voltar a escolher, use Automático.";
        if (n != AUTOMATICO) return NOTAS[n] + ".";
        String d = p(c).getString(k(DISSE, id), "");
        return d.isEmpty() ? "O app mede o primeiro minuto do jogo e ajusta sozinho. O que você mudar à mão vale por cima." : d;
    }
    private static void disse(Context c, String id, String s) { if (!s.equals(p(c).getString(k(DISSE, id), ""))) p(c).edit().putString(k(DISSE, id), s).commit(); }

    // ---- Com o jogo aberto ----

    private static final float[] lido = new float[6], fps = new float[QualidadeRegra.AMOSTRAS], gpu = new float[QualidadeRegra.AMOSTRAS];
    private static int batidas, puladas, n, quente, frio;
    private static boolean avisou, calor;
    private static long mudou;

    private static void zera() { puladas = 0; n = 0; }

    private static final QualidadeRegra.Subida subida = new QualidadeRegra.Subida();
    private static String subindo;   // o jogo de que a subida fala
    private static boolean contouSubida;

    /** Solta a trava de quadros aos poucos quando o jogo a segura com sobra, e volta quando a taxa maior não firma. Verdadeiro quando mudou agora */
    private static boolean sobe(GameActivity a, String id, float fps, float gpuMs) {
        int guardou = p(a).getInt(k(TAXA, id), 0);
        if (Leve.gerador(a, id) || do30(a, id) || guardou <= 0 || Prefs.ownRate(a, id)) { subindo = null; subida.comeca(0, 0); return false; }
        if (!id.equals(subindo) || subida.taxa != guardou && !subida.provando) {
            subindo = id;
            subida.comeca(p(a).getInt(k(PISO, id), guardou), guardou);
        }
        int[] v = taxas(a, id);
        float hz = Prefs.displayMaxHz(a);
        int antes = subida.taxa, acima = QualidadeRegra.vizinha(antes, true, v, livre, hz), abaixo = QualidadeRegra.vizinha(antes, false, v, livre, hz);
        if (acima > 0 && !muda(a, id, acima)) acima = 0;
        boolean provava = subida.provando;
        int t = subida.le(fps, gpuMs > 0 ? gpuMs * fps / 1000f : Float.NaN, frio(a), acima, abaixo, android.os.SystemClock.elapsedRealtime());
        if (t != antes) {
            Native.note("Qualidade: " + (t > antes ? "tenta " : "volta a ") + t + " quadros (estava em " + antes + ")");
            if (t < antes) firma(a, id, t, "Tentei " + antes + " quadros e não firmou. Fica em " + t + " e tento de novo mais tarde.");
            limita(a, id, guardada(id, t));
            zera();
            return true;
        }
        if (provava && !subida.provando) {
            firma(a, id, t, "Sobrou folga: subiu para " + t + " quadros.");
            if (!contouSubida) { contouSubida = true; Toasts.makeText(a, "Qualidade automática: o jogo subiu para " + t + " quadros.", Toast.LENGTH_LONG).show(); }
            zera();
        }
        return false;
    }
    /** Guarda a taxa que segurou, para a próxima abertura já começar nela */
    private static void firma(Context c, String id, int t, String porque) {
        p(c).edit().putInt(k(TAXA, id), t).commit();
        mexendo = true;
        try { Prefs.fpsCap(c, id, guardada(id, t)); } finally { mexendo = false; }
        disse(c, id, porque);
    }
    /** Alguns jogos só trocam o limite ao abrir */
    private static boolean muda(GameActivity a, String id, int t) { return !Prefs.limited(id) || a.heldNow(guardada(id, t)) != null; }
    private static boolean frio(Context c) {
        PowerManager pm = c.getSystemService(PowerManager.class);
        return pm == null || pm.getCurrentThermalStatus() <= PowerManager.THERMAL_STATUS_LIGHT && !pm.isPowerSaveMode();
    }

    /** Duas vezes por segundo, só com o jogo rodando na tela. O próprio jogo manda: nada é lido fora do Automático */
    static void bate(GameActivity a, String id) {
        if (++batidas % 4 != 0) return;
        adianta(a, id);
        if (nivel(a, id) != AUTOMATICO) { zera(); subindo = null; return; }
        if (calor(a, id)) { subindo = null; return; }
        if (!Native.fps(lido) || !(lido[0] > 5)) return;   // parado numa tela de espera
        if (sobe(a, id, lido[0], lido[5]) || subida.provando) return;   // enquanto uma taxa nova é provada, a imagem não muda
        if (puladas < QualidadeRegra.PULA) { puladas++; return; }
        fps[n] = lido[0];
        gpu[n] = lido[5];
        if (++n < QualidadeRegra.AMOSTRAS) return;
        QualidadeRegra.Leitura l = QualidadeRegra.leitura(fps, gpu, n);
        n = 0;
        try { decide(a, id, l); } catch (RuntimeException | UnsatisfiedLinkError e) { Native.note("Qualidade: " + e); }
    }

    private static int limite(Context c, String id) {
        int v = Prefs.limited(id) ? Prefs.paceCap(c, id) : Prefs.fpsCap(c, id);
        return v > 0 ? v : v == FrameRateCaps.GAME_OWNED && do30(c, id) ? 30 : 60;
    }

    private static void decide(GameActivity a, String id, QualidadeRegra.Leitura l) {
        int passo = QualidadeRegra.passo(l, limite(a, id)), d = degrau(a, id), teto = p(a).getInt(k(TETO, id), MAXIMO);
        Native.note(String.format(java.util.Locale.ROOT, "Qualidade: %s, %.1f fps (pior %.1f), GPU %.0f %%, passo %d", NOMES[d], l.fps, l.pior, l.carga * 100, passo));
        String media = Math.round(l.fps) + " quadros por segundo";
        // um jogo que fica em câmera lenta abaixo de 60: se os 60 não se sustentam, a próxima abertura usa os 30 do console. Com folga de sobra neles, tenta 60 de novo, uma vez só
        if (do30(a, id) && !Leve.gerador(a, id)) {
            boolean nos30 = limite(a, id) == 30;
            if (!nos30 && p(a).getInt(k(TAXA, id), 0) == 30) return;   // já avisado: espera a próxima abertura
            if (!nos30 && l.fps < 57) {
                p(a).edit().putInt(k(TAXA, id), 30).putInt(k(PISO, id), 30).putInt(k(CAIU, id), p(a).getInt(k(CAIU, id), 0) + 1).commit();
                disse(a, id, "Medido: " + media + ". Abaixo de 60 este jogo fica lento, então na próxima abertura ele usa os 30 quadros do console, na velocidade certa.");
                Toasts.makeText(a, "Este jogo não segura 60 aqui e fica lento. Feche e abra de novo: ele volta a 30, na velocidade certa.", Toast.LENGTH_LONG).show();
                return;
            }
            if (nos30 && passo == QualidadeRegra.SOBE && l.carga <= 0.4f && p(a).getInt(k(CAIU, id), 0) < 2) {
                p(a).edit().remove(k(TAXA, id)).remove(k(PISO, id)).commit();
                disse(a, id, "Medido: " + media + ", com folga. Na próxima abertura tenta 60.");
                return;
            }
        }
        if (passo == QualidadeRegra.NADA) {
            boolean dobra = l.fps < 46 && l.firme(limite(a, id)) && l.carga < 0.65f && BuildConfig.NX_LSFG && BuildConfig.NX_ZEROFG && !Lsfg.on(a, id);   // só com a base firme: num jogo que engasga ela piora
            if (subida.taxa > 0 && subida.taxa < livre && l.firme(limite(a, id))) { disse(a, id, "Firme em " + media + ". " + (subida.falhas > 0 ? "Mais que isso ainda não firmou; o app tenta de novo de tempos em tempos." : "Se sobrar folga, sobe sozinho.")); return; }
            disse(a, id, "Medido: " + media + ". Está bom assim." + (dobra ? " Para um movimento mais suave, experimente a Geração de quadros." : ""));
            return;
        }
        if (passo == QualidadeRegra.SOBE) {
            if (subida.taxa > 0 && subida.taxa < livre && subida.falhas < 2) { disse(a, id, "Medido: " + media + ", com folga. Vou tentar mais quadros."); return; }   // a folga vira quadros antes de virar imagem
            if (d >= teto || d == BONITO && l.carga > 0.3f) { disse(a, id, "Medido: " + media + ", com folga. Está bom assim."); return; }
            // para cima só na próxima abertura: trocar a imagem no meio de um jogo que está bem não ajuda ninguém
            p(a).edit().putInt(k(DEGRAU, id), d + 1).commit();
            disse(a, id, "Medido: " + media + ", com folga. Na próxima abertura o jogo usa " + NOMES[d + 1] + ".");
            return;
        }
        String preso = preso(a);
        if (preso != null && !avisou) {   // o aparelho está se segurando: a pessoa pode resolver isso sem perder imagem
            avisou = true;
            disse(a, id, preso);
            Toasts.makeText(a, preso, Toast.LENGTH_LONG).show();
            return;
        }
        if (p(a).getInt(k(TAXA, id), 0) == 0 && !Prefs.ownRate(a, id) && !Leve.ritmo(a, id) && !Leve.gerador(a, id)) {   // uma taxa mais baixa e firme parece mais lisa que uma que oscila
            int t = QualidadeRegra.taxaFirme(l, taxas(a, id), Prefs.displayMaxHz(a));
            if (t > 0 && (passo == QualidadeRegra.PROCESSADOR || d <= FLUIDO)) {
                p(a).edit().putInt(k(TAXA, id), t).putInt(k(PISO, id), t).commit();
                troca(a, id, "A taxa oscilava. Agora fica firme em " + t + " quadros. Se sobrar folga, sobe sozinho.");
                return;
            }
        }
        if (passo == QualidadeRegra.PROCESSADOR) { disse(a, id, "Medido: " + media + ". Quem segura o jogo é o processador, então baixar a imagem não ajudaria."); return; }
        if (d <= ECONOMIA) { disse(a, id, "Medido: " + media + ". Este jogo é pesado para o aparelho, e a imagem já está no mais leve."); return; }
        p(a).edit().putInt(k(DEGRAU, id), d - 1).putInt(k(TETO, id), d - 1).commit();   // não volta a um nível que já ficou pesado
        troca(a, id, "A imagem estava pesada. " + (d - 1 == ECONOMIA ? "Na próxima abertura ela fica mais leve." : "Agora em " + NOMES[d - 1] + "."));
    }

    private static void troca(GameActivity a, String id, String porque) {
        disse(a, id, porque);
        escreve(a, id);
        naHora(a, id);
        Toasts.makeText(a, "Qualidade automática: " + porque, Toast.LENGTH_LONG).show();
        zera();
    }

    /** O que muda sem reabrir: o modo do console e o limite de quadros. A escala da resolução espera a próxima abertura */
    static void naHora(GameActivity a, String id) {
        if (ScreenMode.fixed(id) == null) ScreenMode.muda(-1, 1 - ScreenMode.mode(a, id));
        limita(a, id, Prefs.limited(id) ? Prefs.paceCap(a, id) : Prefs.fpsCap(a, id));
    }
    private static void limita(GameActivity a, String id, int v) {
        if (Prefs.limited(id)) { a.holdNow(v); return; }
        Profile q = Profile.of(id);
        Native.fpsCapSet(v >= 0 ? v : q != null && q.fpsTarget > 0 ? q.fpsTarget : 0);
    }

    /**
     * O aparelho quente: 30 quadros até esfriar, sem guardar nada. Precisa de vinte segundos quente para entrar e de cinco minutos frio para sair, com três minutos
     * no mínimo entre uma troca e outra, para não ficar indo e voltando
     */
    private static boolean calor(GameActivity a, String id) {
        PowerManager pm = a.getSystemService(PowerManager.class);
        int t = pm == null ? 0 : pm.getCurrentThermalStatus();
        if (t >= PowerManager.THERMAL_STATUS_SEVERE) { quente++; frio = 0; } else if (t <= PowerManager.THERMAL_STATUS_LIGHT) { frio++; quente = 0; } else { quente = 0; frio = 0; }
        long agora = android.os.SystemClock.elapsedRealtime();
        if (mudou != 0 && agora - mudou < 180_000) return calor;
        if (!calor && quente >= 10 && limite(a, id) > 30 && aceita(a, id, 30)) {
            calor = true; mudou = agora;
            limita(a, id, 30);
            Toasts.makeText(a, "O aparelho esquentou. O jogo fica em 30 quadros até esfriar.", Toast.LENGTH_LONG).show();
        } else if (calor && frio >= 150) {
            calor = false; mudou = agora;
            naHora(a, id);
            zera();
        }
        return calor;
    }

    /** O que está segurando o aparelho sem ser o calor; null quando nada */
    static String preso(Context c) {
        PowerManager pm = c.getSystemService(PowerManager.class);
        if (pm != null && pm.isPowerSaveMode()) return "A economia de energia do Android está ligada e segura o jogo. Desligue para ganhar quadros.";
        if (pm != null && pm.getCurrentThermalStatus() > PowerManager.THERMAL_STATUS_LIGHT) return null;   // é o calor
        int teto = processador();
        return teto > 0 && teto < 70 ? "O aparelho está limitando o processador a " + teto + "%. Veja o modo de desempenho nas configurações do Android e no Game Booster." : null;
    }

    /** O teto do processador agora, em % do máximo dele, no grupo com mais núcleos; -1 sem leitura */
    private static int processador() {
        File[] ps = new File("/sys/devices/system/cpu/cpufreq").listFiles((d, x) -> x.startsWith("policy"));
        if (ps == null) return -1;
        int mais = 0, pct = -1;
        for (File f : ps) {
            try {
                int nucleos = le(f, "related_cpus").split("\\s+").length;
                long max = Long.parseLong(le(f, "cpuinfo_max_freq")), cap = Long.parseLong(le(f, "scaling_max_freq"));
                if (nucleos > mais && max > 0) { mais = nucleos; pct = (int) (cap * 100 / max); }
            } catch (IOException | RuntimeException e) { /* sem leitura deste grupo */ }
        }
        return pct;
    }
    private static String le(File d, String x) throws IOException { return new String(Files.readAllBytes(new File(d, x).toPath()), StandardCharsets.US_ASCII).trim(); }

    // ---- A placa de vídeo sempre no máximo (Avançado) ----

    /** Só onde faz diferença: Adreno 7xx com o driver Turnip. Nos outros o motor já pede o relógio mais alto pelo sistema */
    static boolean temForca(Context c, String id) {
        Map<String, String> f = placaDe(c, id);
        return f != null && Recommend.known(f) && Recommend.matches(KnownDrivers.ADRENO_7XX + ",driver.id=18", f);
    }
    static boolean forca(Context c, String id) { return p(c).getBoolean(k(FORCA, id), false); }
    static void forca(Context c, String id, boolean on) { p(c).edit().putBoolean(k(FORCA, id), on).commit(); }
    static void env(Context c, String id, List<String> env) {
        if (forca(c, id) && temForca(c, id)) env.add("DM_VK_GPU_FLOOR_AUTO=0");
        contouSubida = false; subindo = null;
        adiantado = quer(c, id) && frio(c);
        if (temForca(c, id)) env.add(SPAN + (adiantado ? 100 : 0));
    }

    // ---- A placa de vídeo acelera antes da queda ----

    /** O motor conta ao Android quanto cada quadro demorou de verdade, contra o tempo que ele tem: o relógio sobe antes de o quadro atrasar. Vale mudar com o jogo aberto */
    private static final String SPAN = "DM_VK_ADPF_SPAN=";
    private static boolean adiantado;
    private static int morno, fresco;

    /** Ligado de fábrica onde ajuda; nunca no nível Economia, que é para gastar menos */
    static boolean adianta(Context c, String id) { return p(c).getBoolean(k(ADIANTA, id), true); }
    private static boolean quer(Context c, String id) { return adianta(c, id) && temForca(c, id) && nivel(c, id) != ECONOMIA; }

    /** Com o aparelho morno por um minuto, ou na economia de energia, para; volta depois de três minutos frio */
    private static void adianta(GameActivity a, String id) {
        if (batidas % 20 != 0) return;   // a cada 10 segundos
        if (frio(a)) { fresco++; morno = 0; } else { morno++; fresco = 0; }
        boolean liga = quer(a, id) && (adiantado ? morno < 6 : fresco >= 18);
        if (liga == adiantado || !a.sendLive("env " + SPAN + (liga ? 100 : 0))) return;
        adiantado = liga;
        Native.note("Qualidade: a placa de vídeo " + (liga ? "volta a acelerar antes" : "para de acelerar antes, por calor ou economia de energia"));
    }
    static Ui.Setting linhaAdianta(MainActivity a, String id) {
        return new Ui.Setting(a, "⏩", "Acelerar antes da queda", null).toggle(a, adianta(a, id), (b, on) -> p(a).edit().putBoolean(k(ADIANTA, id), on).commit())
                .says("A placa de vídeo sobe a velocidade quando um quadro ameaça atrasar. Gasta um pouco mais de bateria e para se o aparelho esquentar", "O Android decide sozinho a velocidade da placa de vídeo");
    }

    // ---- As linhas ----

    /** Na página do jogo, em Gráficos: a primeira linha */
    static Ui.Setting linha(MainActivity a, Game g, Runnable feito) {
        String id = g.titleId;
        return new Ui.Setting(a, "🎚️", "Qualidade", v -> menu(a, id, g.name, feito)).value(agora(a, id)).note(contou(a, id)).chevron(a);
    }

    public static void menu(Activity a, String id, String nome, Runnable feito) {
        String[] l = new String[NOMES.length];
        for (int i = 0; i < l.length; i++) l[i] = NOMES[i] + ": " + NOTAS[i];
        new dev.peanuts.ui.Sheet(a).setTitle("Qualidade \u00b7 " + nome).setSingleChoiceItems(l, nivel(a, id), (x, w) -> {
            escolhe(a, id, w);
            x.dismiss();
            feito.run();
            if (w == AVANCADO) Toasts.makeText(a, "Abra Gráficos para mudar cada ajuste.", Toast.LENGTH_LONG).show();
        }).setNegativeButton("Cancelar", null).show();
    }

    /** Em Ajustes: para os jogos que ainda não têm uma escolha */
    static Ui.Setting linhaPadrao(MainActivity a) {
        Ui.Setting[] s = new Ui.Setting[1];
        s[0] = new Ui.Setting(a, "🎚️", "Qualidade", v -> {
            String[] l = new String[AVANCADO];
            for (int i = 0; i < l.length; i++) l[i] = NOMES[i] + ": " + NOTAS[i];
            new dev.peanuts.ui.Sheet(a).setTitle("Qualidade").setSingleChoiceItems(l, padrao(a), (d, w) -> { padrao(a, w); s[0].value(NOMES[w]); d.dismiss(); }).setNegativeButton("Cancelar", null).show();
        }).chevron(a);
        return s[0].value(NOMES[padrao(a)]).note("Para os jogos em que você não escolheu outra. Na página de cada jogo dá para mudar só nele.");
    }

    static Ui.Setting linhaForca(MainActivity a, String id) {
        return new Ui.Setting(a, "⚡", "Placa de vídeo no máximo", null).toggle(a, forca(a, id), (b, on) -> forca(a, id, on))
                .says("Sempre na velocidade mais alta. Gasta mais bateria e esquenta mais", "Sobe e desce conforme o jogo pede");
    }

    /** No menu do jogo aberto: escolhe, aplica o que dá e diz o que falta */
    static void noJogo(Activity a, String id, int nivel, Runnable feito) {
        int antes = ResScale.quarters(a, id);
        escolhe(a, id, nivel);
        if (nivel != AVANCADO && a instanceof GameActivity) naHora((GameActivity) a, id);
        if (nivel != AVANCADO && ResScale.quarters(a, id) != antes) Toasts.makeText(a, "O tamanho da imagem muda na próxima abertura. O resto já mudou.", Toast.LENGTH_LONG).show();
        feito.run();
    }
}
