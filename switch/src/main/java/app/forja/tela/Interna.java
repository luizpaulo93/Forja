// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.os.Environment;
import android.os.SystemClock;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.util.Log;
import android.widget.LinearLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import app.forja.core.Lugar;
import dev.peanuts.PeanutsPrefs;
import dev.peanuts.app.DefaultSaves;
import dev.peanuts.ui.ForjaSwitch;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;

/**
 * Tudo o que o app salva fica na memória interna, a não ser que a pessoa escolha outro lugar. Uma escolha antiga que aponta para um cartão que saiu, ou que só aceita
 * leitura, não impede nenhum jogo de abrir: os saves e as montagens novas voltam para a memória interna sozinhos, com o save mais recente de cada jogo. Quem tem algo
 * no cartão, com ele no lugar, é perguntado uma vez. Nada do cartão é apagado.
 */
public final class Interna {
    private Interna() {}

    private static boolean correndo;
    private static final long LIGANDO = 90_000;   // logo depois de ligar o aparelho, o cartão ainda pode estar chegando

    /** O que o app salva num cartão agora, sem contar a pasta Forja inteira */
    static boolean algo(Context c) { return noCartao(PeanutsPrefs.saveDir(c)) || !DefaultSaves.propriosNoCartao(c).isEmpty() || PeanutsPrefs.montaNoCartao(c); }
    private static boolean noCartao(String d) { return d != null && !d.isEmpty() && Lugar.cartao(new File(d)) != null; }
    /** Um lugar de que o app não pode mais se servir: o cartão saiu, ou o Android o deixou só para leitura por um defeito */
    private static boolean perdido(String d) { return noCartao(d) && (!new File(d).isDirectory() || PeanutsPrefs.soLeitura(new File(d))); }

    /** Ao abrir o app e ao voltar para ele */
    static void olha(Activity a) {
        if (correndo || !Lugar.pronto() || Passagem.agora != null || ForjaSwitch.montando() || Vigia.aberto(a)) return;
        String s = PeanutsPrefs.saveDir(a), era = PeanutsPrefs.savesNoCartao(a);
        Map<String, String> proprios = DefaultSaves.propriosNoCartao(a), pendentes = DefaultSaves.propriosPendentes(a);
        boolean viu = Forja.prefs(a).getBoolean("interna_viu", false);
        if (!viu && era != null && s == null) { Context c = a.getApplicationContext(); SavesForja.depois(() -> { List<String> l = SavesForja.conserta(c); if (!l.isEmpty()) Forja.TELA.post(() -> avisa(a, "O save mais novo voltou", "Jogos: " + String.join(", ", l) + ". O outro continua guardado em Ajustes › Saves.")); }); }
        boolean perdeu = perdido(s);
        for (String d : proprios.values()) perdeu |= perdido(d);
        for (String d : PeanutsPrefs.buildDirs(a)) perdeu |= perdido(d);
        if (perdeu) {
            long falta = chegando(a) ? 10_000 : LIGANDO - SystemClock.elapsedRealtime();
            if (falta > 0) { Forja.TELA.postDelayed(() -> { if (Cartao.naTela(a)) olha(a); }, falta); return; }
            viu(a);
            leva(a, true, null);
            return;
        }
        if (soLeitura()) { doente(a); return; }
        pendentes.values().removeIf(d -> !new File(d).isDirectory());
        boolean voltou = era != null && new File(era).isDirectory();
        if (voltou || !pendentes.isEmpty()) { voltou(a, voltou ? era : null, pendentes); viu(a); return; }
        if (viu) return;
        if (Cartao.noCartao(Lugar.raiz())) oferece(a, "Salvar tudo na memória interna?", "Hoje o Forja guarda os saves, a BIOS e as chaves no cartão SD. Com eles na memória interna, os jogos abrem mesmo se o cartão sair ou der defeito.\n\n"
                + "Os jogos continuam no cartão, e nada dele é apagado.", () -> Cartao.troca(a, Lugar.doAparelho(), false));
        else if (algo(a)) oferece(a, "Salvar tudo na memória interna?", oQue(a) + "\n\nNa memória interna, os jogos abrem mesmo se o cartão sair ou der defeito. Em cada jogo vale o save mais recente, e nada do cartão é apagado.", () -> leva(a, false, null));
        else viu(a);
    }
    private static void viu(Context c) { Forja.prefs(c).edit().putBoolean("interna_viu", true).apply(); }

    /** O que está no cartão, em palavras */
    static String oQue(Context c) {
        boolean s = noCartao(PeanutsPrefs.saveDir(c)) || !DefaultSaves.propriosNoCartao(c).isEmpty(), m = PeanutsPrefs.montaNoCartao(c);
        return s && m ? "Hoje os saves e as montagens de Switch vão para o cartão SD." : s ? "Hoje os saves de Switch vão para o cartão SD." : "Hoje as montagens de Switch vão para o cartão SD.";
    }

    private static boolean perguntando;
    private static void oferece(Activity a, String titulo, String texto, Runnable sim) {
        if (perguntando || Cartao.falando) return;
        perguntando = true;
        Log.i(Forja.TAG, "memória interna: pergunta: " + titulo);
        Sheet s = new Sheet(a).setTitle(titulo).setMessage(texto).setPositiveButton("Usar a memória interna", (d, w) -> { viu(a); sim.run(); }).setNegativeButton("Deixar no cartão", (d, w) -> viu(a));
        s.setOnDismissListener(d -> perguntando = false);
        s.show();
    }

    /** O cartão em que o Forja está aceita só leitura */
    private static boolean soLeitura() { return PeanutsPrefs.soLeitura(Lugar.raiz()); }
    private static boolean avisado;
    private static void doente(Activity a) {
        if (avisado) return;   // uma vez a cada abertura do app
        avisado = true;
        oferece(a, "O cartão SD não aceita gravações", "O Android deixou o cartão só para leitura, o que costuma ser sinal de defeito. Com o Forja nele, nenhum save novo fica guardado.\n\n"
                + "Passe os saves, a BIOS e as chaves para a memória interna. O app continua lendo os jogos do cartão, e nada dele é apagado.", () -> Cartao.troca(a, Lugar.doAparelho(), false));
    }

    private static boolean chegando(Context c) {
        for (StorageVolume v : c.getSystemService(StorageManager.class).getStorageVolumes()) if (!v.isPrimary() && Environment.MEDIA_CHECKING.equals(v.getState())) return true;
        return false;
    }

    /** A pessoa quer jogar agora, ou tocou em Salvar tudo na memória interna */
    public static void agora(Activity a, Runnable depois) { viu(a); leva(a, false, depois); }

    /** sozinho: o cartão saiu, e o app faz a troca por conta dele */
    private static void leva(Activity a, boolean sozinho, Runnable depois) {
        if (correndo) return;
        if (ForjaSwitch.montando() || Vigia.aberto(a)) { avisa(a, "Ainda não", ForjaSwitch.montando() ? "Espere a montagem do jogo de Switch terminar e tente de novo." : "Feche o jogo que está aberto e tente de novo."); return; }
        correndo = true;
        Context c = a.getApplicationContext();
        String s = PeanutsPrefs.saveDir(c);
        String saves = s != null && (!sozinho && !new File(s).isDirectory() || noCartao(s)) ? s : null;
        Map<String, String> proprios = DefaultSaves.propriosNoCartao(c);
        boolean montagens = PeanutsPrefs.montaNoCartao(c), fora = perdido(s) && !new File(s).isDirectory();
        for (String d : proprios.values()) fora |= !new File(d).isDirectory();
        PeanutsPrefs.montaNaInterna(c);
        Log.i(Forja.TAG, "memória interna: saves " + saves + ", próprios " + proprios.keySet() + ", montagens " + montagens + ", sozinho " + sozinho);
        if (saves == null && proprios.isEmpty()) {
            correndo = false;
            if (montagens) dev.peanuts.ui.Toasts.makeText(a, "As montagens novas vão para a memória interna", android.widget.Toast.LENGTH_LONG).show();
            Forja.mudou();
            if (depois != null) depois.run();
            return;
        }
        Partida.Espera e = new Partida.Espera(a, "Passando os saves para a memória interna", false);
        boolean semCartao = fora, sumiu = fora && s != null && noCartao(s) && Lugar.cartao(new File(s)).isDirectory();   // o cartão está no lugar, e a pasta dele não
        SavesForja.depois(() -> {
            e.diz("Pegando o save mais recente de cada jogo…");
            SavesForja.Volta v;
            try { v = SavesForja.paraInterna(c, saves, proprios); } catch (RuntimeException x) { Log.w(Forja.TAG, "memória interna: ", x); v = new SavesForja.Volta(); v.erro = String.valueOf(x.getMessage()); }
            SavesForja.Volta r = v;
            Forja.TELA.post(() -> {
                correndo = false;
                e.fecha();
                Forja.mudou();
                if (a.isFinishing() || a.isDestroyed()) return;
                if (r.erro != null) { avisa(a, "Não deu para passar os saves", RecebeSaves.primeira(r.erro) + ". Nada foi apagado."); return; }
                Forja.releJogos(a);
                String m = semCartao ? (sumiu ? "A pasta de saves do cartão SD não foi encontrada" : "O cartão SD não está no aparelho") + ", então os saves de Switch voltaram para a memória interna, com o mais recente que o app tinha de cada jogo.\n\nQuando " + (sumiu ? "ela" : "o cartão") + " voltar, o que houver de mais novo nele entra sozinho."
                        : "Os saves de Switch ficam agora na memória interna, com o mais recente de cada jogo. Os do cartão continuam lá.";
                if (!r.faltam.isEmpty()) m += "\n\nSó no cartão: " + String.join(", ", r.faltam) + ". Sem ele, " + (r.faltam.size() == 1 ? "esse jogo começa" : "esses jogos começam") + " do zero. Para não perder a vez, coloque o cartão antes de jogar.";
                if (depois != null && r.faltam.isEmpty()) { depois.run(); return; }
                Sheet t = new Sheet(a).setTitle("Saves na memória interna").setMessage(m);
                if (depois != null) t.setPositiveButton("Jogar assim mesmo", (d, w) -> depois.run()).setNegativeButton("Agora não", null); else t.setPositiveButton("OK", null);
                t.show();
            });
        });
    }

    private static void voltou(Activity a, String root, Map<String, String> proprios) {
        correndo = true;
        Context c = a.getApplicationContext();
        SavesForja.depois(() -> {
            SavesForja.Volta v;
            try { v = SavesForja.doCartaoQueVoltou(c, root, proprios); } catch (RuntimeException x) { Log.w(Forja.TAG, "o cartão voltou: ", x); v = new SavesForja.Volta(); v.erro = String.valueOf(x.getMessage()); }
            if (v.erro == null) { if (root != null) PeanutsPrefs.savesNoCartao(c, null); for (String id : proprios.keySet()) DefaultSaves.esquecePendente(c, id); }   // com erro, fica para a próxima vez
            SavesForja.Volta r = v;
            Forja.TELA.post(() -> {
                correndo = false;
                Forja.mudou();
                if (r.erro != null || a.isFinishing() || a.isDestroyed()) return;
                if (!r.separados.isEmpty()) new Sheet(a).setTitle("O cartão com saves voltou").setMessage("Estes jogos têm no cartão um save separado do que você está usando: " + String.join(", ", r.separados)
                        + ".\n\nVale o mais recente, e os dois ficam guardados. Para continuar do outro, escolha em Saves.").setPositiveButton("OK", null)
                        .setNeutralButton("Ver saves", (d, w) -> a.startActivity(new android.content.Intent(a, PaginaSaves.class))).show();
            });
        });
    }

    private static void avisa(Activity a, String t, String m) { if (!a.isFinishing() && !a.isDestroyed()) new Sheet(a).setTitle(t).setMessage(m).setPositiveButton("OK", null).show(); }

    /** Na página Aparelho ou cartão SD: onde o que o app salva está, e a volta para a memória interna num toque */
    static void cartao(Activity a, LinearLayout content, Runnable denovo) {
        boolean raiz = Cartao.noCartao(Lugar.raiz()), x = algo(a);
        LinearLayout c = PUi.card(a);
        List<String> l = new ArrayList<>();
        if (raiz) l.add("Os saves de todos os consoles, a BIOS, as chaves e os dados do app ficam no cartão SD, como você escolheu.");
        if (x) l.add(oQue(a));
        PUi.add(c, PUi.heading(a, raiz || x ? "Parte do que o app salva vai para o cartão" : "O app salva tudo na memória interna"), 0);
        PUi.add(c, PUi.body(a, raiz || x ? String.join(" ", l) : "Saves, pontos de retorno, jogos de Switch montados, BIOS, chaves e downloads. Só muda se você escolher."), 8);
        if (raiz || x) PUi.add(c, PUi.button(a, "Salvar tudo na memória interna", PUi.Kind.TONAL, v -> { if (raiz) Cartao.troca(a, Lugar.doAparelho(), false); else agora(a, denovo); }), 14);
        PUi.add(content, c, 14);
    }
}
