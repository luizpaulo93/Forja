// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import app.forja.core.Pastas;
import dev.peanuts.ui.Icons;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.SettingsHelp;
import dev.peanuts.ui.Sheet;

/**
 * O botão "i" dos cartões e das linhas: o que aquilo faz, quando mexer, o recomendado e, onde há arquivos, quais são, onde vão, como conferir e como tirar do próprio
 * console. Os textos ficam em assets/forja/ajuda.txt, pelo título da linha ou pela chave do cartão; uma linha dos Ajustes sem texto próprio usa o de SettingsHelp.
 * As páginas que os textos abrem são só de programas livres e do próprio Forja: nenhuma leva a BIOS, chaves, firmware ou jogos.
 */
public final class Ajuda {
    private Ajuda() {}

    /** Uma tela de Super Nintendo, Nintendo 64, Wii U, GameCube ou Wii: os textos dela são os "SNES: título", senão os "Mais: título", comuns a todos */
    public interface DeConsole { String console(); }

    private static final class Texto {
        final Map<String, String> partes = new HashMap<>();
        final List<String[]> links = new ArrayList<>();
        String parte(String k) { return partes.get(k); }
    }

    private static Map<String, Texto> textos;

    private static synchronized Map<String, Texto> textos(Context c) {
        if (textos != null) return textos;
        Map<String, Texto> m = new HashMap<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("forja/ajuda.txt"), StandardCharsets.UTF_8))) {
            Texto t = null;
            for (String l; (l = r.readLine()) != null; ) {
                if (l.startsWith("# ")) { m.put(l.substring(2).trim(), t = new Texto()); continue; }
                int d = l.indexOf(": ");
                if (t == null || d < 0) continue;
                String k = l.substring(0, d), v = l.substring(d + 2).trim();
                if (k.equals("link")) { int b = v.indexOf(" | "); t.links.add(new String[] {v.substring(0, b), v.substring(b + 3)}); }
                else t.partes.put(k, v);
            }
        } catch (IOException e) {
            android.util.Log.w("forja", "ajuda.txt", e);
            return Collections.emptyMap();
        }
        return textos = m;
    }

    private static boolean tem(Context c, String chave) { return chave != null && (textos(c).containsKey(chave) || SettingsHelp.of(chave) != null); }

    /** O botão de um cartão ou de uma linha, null quando não há o que explicar. Fica fora do caminho do controle, que segue de linha em linha */
    public static View botao(Context c, String chave, String titulo) {
        if (!tem(c, chave)) return null;
        ImageView i = new ImageView(c);
        i.setImageDrawable(Icons.get(c, "info", Icons.Ink.QUIET));
        int p = PUi.dp(c, 9);
        i.setPadding(p, p, p, p);
        i.setBackground(PUi.ripple(c, PUi.round(android.graphics.Color.TRANSPARENT, PUi.dp(c, 20), 0, 0)));
        i.setLayoutParams(new LinearLayout.LayoutParams(PUi.dp(c, 40), PUi.dp(c, 40)));
        i.setContentDescription("O que é: " + titulo);
        i.setClickable(true);
        i.setFocusable(false);
        i.setOnClickListener(v -> mostra(v.getContext(), chave, titulo));
        return i;
    }

    /** O botão de uma linha de ajustes, entre o texto e o que está no fim dela (seta ou chave) */
    public static void linha(LinearLayout linha, String titulo) {
        Activity a = tela(linha.getContext());
        String chave = a instanceof AjustesPs2 || a instanceof PaginaPs2 ? "PS2: " + titulo : titulo;   // o mesmo nome explica outra coisa no PS2
        if (a instanceof DeConsole) { chave = ((DeConsole) a).console() + ": " + titulo; if (!textos(a).containsKey(chave)) chave = "Mais: " + titulo; }
        View b = botao(linha.getContext(), chave, titulo);
        if (b != null) linha.addView(b, 2);
    }

    /** O alto de um cartão: o ícone à esquerda e o botão à direita */
    public static View alto(Context c, View icone, int dp, String chave, String titulo) {
        View b = botao(c, chave, titulo);
        LinearLayout l = PUi.row(c);
        l.setGravity(Gravity.TOP);
        l.addView(icone, new LinearLayout.LayoutParams(PUi.dp(c, dp), PUi.dp(c, dp)));
        l.addView(new android.widget.Space(c), new LinearLayout.LayoutParams(0, 1, 1));
        if (b != null) {
            LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) b.getLayoutParams();
            p.topMargin = p.rightMargin = -PUi.dp(c, 9);   // o desenho fica alinhado ao canto; o toque é maior que ele
            p.bottomMargin = -PUi.dp(c, 9);
            l.setClipChildren(false);
            l.setClipToPadding(false);
            l.addView(b, p);
        }
        return l;
    }

    private static Activity tela(Context c) {
        while (c instanceof ContextWrapper) { if (c instanceof Activity) return (Activity) c; c = ((ContextWrapper) c).getBaseContext(); }
        return null;
    }

    private static File pasta(String qual) {
        Pastas f = Forja.PASTAS;
        switch (qual) {
            case "sistema": return f.sistema();
            case "dll": return f.dll();
            case "ps2_jogos": return f.jogos(Pastas.Console.PS2);
            case "switch_jogos": return f.jogos(Pastas.Console.SWITCH);
            case "ps2_porjogo": return f.porJogo(Pastas.Console.PS2);
            case "switch_porjogo": return f.porJogo(Pastas.Console.SWITCH);
            default:
                for (Pastas.Console k : JogosMais.CONSOLES) { String n = k.name().toLowerCase(java.util.Locale.ROOT); if (qual.equals(n + "_jogos")) return f.jogos(k); if (qual.equals(n + "_porjogo")) return f.porJogo(k); }
                return null;
        }
    }

    private static void parte(Sheet.Body l, String titulo, String texto) {
        if (texto == null || texto.isEmpty()) return;
        SpannableStringBuilder s = new SpannableStringBuilder();
        if (titulo != null) { s.append(titulo).append("\n"); s.setSpan(new StyleSpan(Typeface.BOLD), 0, titulo.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); }
        s.append(texto);
        l.text(s).setLineSpacing(0, 1.2f);
    }

    public static void mostra(Context c, String chave, String titulo) {
        Activity a = tela(c);
        if (a == null || a.isFinishing()) return;
        Texto t = textos(c).get(chave);
        if (t == null) t = new Texto();
        SettingsHelp.Help h = SettingsHelp.of(chave);
        Sheet.Body l = new Sheet.Body(a);
        parte(l, null, t.parte("faz") != null ? t.parte("faz") : h != null ? h.text : null);
        parte(l, "Quando mexer", t.parte("quando"));
        parte(l, "Recomendado", t.parte("melhor") != null ? t.parte("melhor") : h != null && h.deflt != null ? "Como vem: " + h.deflt + "." : null);
        parte(l, "Que arquivos são", t.parte("arquivos"));
        File p = t.parte("pasta") == null ? null : pasta(t.parte("pasta"));
        if (p != null) {
            String onde = Pastas.RAIZ + p.getPath().substring(Forja.PASTAS.raiz.getPath().length());
            parte(l, "Onde colocar", onde + (t.parte("pasta").endsWith("porjogo") ? ", na pasta do jogo" : "") + ". Se o arquivo está no seu Drive, abra o app Drive, toque nos três pontos do arquivo, em Baixar, e mova para esta pasta.");
        }
        parte(l, "Como conferir", t.parte("conferir"));
        parte(l, "Como conseguir", t.parte("tirar"));
        botoes(l, a, t, p);
        new Sheet(a).setTitle(titulo).setView(l).setPositiveButton("Entendi", null).show();
    }

    private static void botoes(LinearLayout l, Activity a, Texto t, File p) {
        if (p != null) PUi.add(l, PUi.button(a, "Abrir a pasta", PUi.Kind.TONAL, v -> Forja.abrePasta(a, p)), 16, PUi.fill());
        String cap = t.parte("capitulo");
        if (cap != null) PUi.add(l, PUi.button(a, "Ver o passo a passo", PUi.Kind.TONAL, v -> Tutorial.abre(a, cap)), p != null ? 8 : 16, PUi.fill());
        for (String[] k : t.links) PUi.add(l, PUi.button(a, k[0], PUi.Kind.QUIET, v -> {
            try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(k[1]))); }
            catch (android.content.ActivityNotFoundException e) { new Sheet(a).setMessage("Nenhum navegador abriu a página.\n\n" + k[1]).setPositiveButton("Fechar", null).show(); }
        }), 8, PUi.fill());
    }
}
