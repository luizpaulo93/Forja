// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import app.forja.core.Sistema;
import dev.peanuts.app.R;
import dev.peanuts.ui.ForjaSwitch;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;

/** Forja/Sistema: what the player's own BIOS, keys and firmware came to, green or red for each console, and what is missing */
public final class PaginaSistema extends Activity {
    private final Runnable ouvinte = this::monta;

    @Override protected void onCreate(Bundle b) { super.onCreate(b); monta(); }
    @Override protected void onStart() { super.onStart(); Forja.ouve(ouvinte); }
    @Override protected void onStop() { Forja.deixa(ouvinte); super.onStop(); }
    @Override protected void onRestart() { super.onRestart(); Forja.confere(this, null); }   // back from the file manager: what was just put there

    private void monta() {
        LinearLayout c = Tela.pagina(this, "BIOS, chaves e firmware", Forja.conferindo ? "Conferindo…" : null);
        LinearLayout t = PUi.card(this);
        PUi.add(t, PUi.body(this, "Coloque os seus arquivos em Forja/Sistema, soltos ou em pastas. O app acha cada um, confere e guarda o que precisa."), 0);
        PUi.add(t, PUi.pair(this, PUi.button(this, "Conferir", PUi.Kind.PRIMARY, v -> { ForjaSwitch.esquece(this); Forja.confere(this, null); }),
                PUi.button(this, "Abrir a pasta", PUi.Kind.TONAL, v -> Forja.abrePasta(this, Forja.PASTAS.sistema()))), 14);
        PUi.add(t, PUi.pair(this, PUi.button(this, "Tutorial da BIOS", PUi.Kind.QUIET, v -> Tutorial.abre(this, "bios")),
                PUi.button(this, "Tutorial das chaves", PUi.Kind.QUIET, v -> Tutorial.abre(this, "chaves"))), 6);
        PUi.add(t, PUi.button(this, "Tutorial do PS Vita", PUi.Kind.QUIET, v -> Tutorial.abre(this, "vita_jogos")), 6);
        PUi.add(c, t, 12);
        Sistema s = Forja.sistema;
        if (s == null) return;

        Sistema.Bios b = Forja.bios(this);
        console(c, "PlayStation 2", b != null, b != null ? "Pronto para jogar" : "Falta a BIOS");
        LinearLayout p = Tela.cartao(c, null);
        Tela.linha(p, "memory", "BIOS", b != null ? b.texto() + ", de " + b.data + "\n" + b.arquivo.getName() + (s.bios.size() > 1 ? "\nToque para escolher entre " + s.bios.size() : "")
                : "Nenhuma encontrada. É um arquivo .bin de 4 MB, tirado do seu PS2.", s.bios.size() > 1 ? v -> escolhe(s) : null);
        for (File f : s.biosRuins) Tela.linha(p, "warning", f.getName(), "Não é uma BIOS de PS2 que abra jogos.", null);

        boolean chaves = ForjaSwitch.temChaves(this), fw = ForjaSwitch.temFirmware(this);
        List<String> falta = new ArrayList<>();
        if (!chaves) falta.add("as chaves");
        if (!fw) falta.add("o firmware");
        String e = chaves && s.firmware != null ? Forja.erroFirmware : null;
        boolean recusado = !fw && e != null;
        int pede = Sistema.revisaoQueFalta(e);
        console(c, "Nintendo Switch", falta.isEmpty(), falta.isEmpty() ? "Pronto para jogar" : recusado ? pede >= 0 ? "Chaves antigas para o firmware" : "O firmware não abriu"
                : falta.size() == 1 && !fw ? "Falta o firmware" : "Faltam " + String.join(" e ", falta));
        p = Tela.cartao(c, null);
        String k = s.chavesProblema != null ? s.chaves.getName() + ": " + s.chavesProblema + "." : Forja.erroChaves != null ? s.chaves.getName() + " foi recusado: " + Forja.erroChaves : null;
        inteira(Tela.linha(p, "key", "Chaves (prod.keys)", chaves ? "Guardadas no app" + (s.chaves != null && k == null && s.chavesAte >= 0 ? ", até as " + Sistema.daRevisao(s.chavesAte) : "") + (k != null ? "\n" + k : "")
                : k != null ? k : "Nenhum prod.keys encontrado.", null));
        String varios = s.firmwares.size() > 1 ? "\nHá " + s.firmwares.size() + " cópias na pasta e o app tentou todas. Basta deixar uma." : "";
        inteira(Tela.linha(p, recusado ? "warning" : "firmware", "Firmware", Forja.conferindo && !fw && s.firmware != null && chaves ? "Lendo " + nome(s.firmware) + "…"
                : fw ? (ForjaSwitch.firmwareDe(this) != null ? ForjaSwitch.firmwareDe(this) + " lido e guardado no app" : "Lido e guardado no app") + (e != null ? "\nO que está na pasta agora não abriu: " + Sistema.porQueNao(e, s.chavesAte) : "")
                : e != null ? nome(s.firmware) + " foi encontrado, mas não abriu: " + Sistema.porQueNao(e, s.chavesAte) + varios
                : s.firmware != null ? nome(s.firmware) + " encontrado. " + (chaves ? "Toque em Conferir para ler." : "Ele é lido depois das chaves.")
                : "Nenhum encontrado. Vale a pasta com os arquivos .nca, o .zip dela ou os arquivos soltos.", null));
        boolean vita = Vita.firmware("vs0"), letras = Vita.firmware("sa0");
        console(c, "PS Vita (experimental)", vita || !s.pups.isEmpty(), vita ? "Pronto para jogar" : s.pups.isEmpty() ? "Falta o firmware" : "Entra no primeiro jogo");
        LinearLayout pv = Tela.cartao(c, null);
        List<String> nomes = new ArrayList<>();
        for (File f : s.pups) nomes.add(f.getName());
        inteira(Tela.linha(pv, "firmware", "Firmware (PUP)", (vita ? "Instalado" + (letras ? ", com o pacote de letras" : ". O pacote de letras ainda não: sem ele, alguns jogos não mostram os textos") : s.pups.isEmpty() ? "Nenhum encontrado. São dois arquivos .PUP, o do sistema e o das letras. Um programa caseiro abre sem eles." : "O app instala quando o primeiro jogo abrir.") + (nomes.isEmpty() ? "" : "\nNa pasta: " + String.join(", ", nomes)), null));
        if (!s.zips.isEmpty()) p = Tela.cartao(c, null);
        for (File f : s.zips) Tela.linha(p, "warning", f.getName(), "Tem BIOS ou chaves dentro. Descompacte o arquivo nesta pasta.", null);

        LinearLayout d = Tela.cartao(c, "Opcional");
        Tela.linha(d, "frame_gen", "Lossless.dll", s.dll != null ? "Encontrado em " + s.dll.getParentFile().getName() : "Só para a geração de quadros LSFG. Coloque o seu em Forja/DLL.", null);
        PUi.add(c, PUi.small(this, "Desinstalar o app não apaga a pasta Forja. Depois de reinstalar, ligue a permissão de arquivos de novo e o app relê tudo sozinho."), 16);
    }

    private static String nome(File f) { return f.equals(Forja.PASTAS.sistema()) ? "O firmware solto na pasta Sistema" : f.getName(); }

    /** A reason is never cut short */
    private static void inteira(PUi.Setting s) { s.value.setMaxLines(Integer.MAX_VALUE); s.value.setEllipsize(null); }

    private void console(LinearLayout c, String nome, boolean bom, String texto) {
        LinearLayout r = PUi.row(this);
        r.addView(PUi.section(this, nome), PUi.weight());
        TextView e = Tela.estado(this, bom, texto);
        r.addView(e);
        PUi.add(c, r, 24);
    }

    private void escolhe(Sistema s) {
        String[] n = new String[s.bios.size()];
        Sistema.Bios agora = Forja.bios(this);
        int k = 0;
        for (int i = 0; i < n.length; i++) { Sistema.Bios b = s.bios.get(i); n[i] = b.texto() + " · " + b.arquivo.getName(); if (b == agora) k = i; }
        new Sheet(this).setTitle("BIOS do PS2").setSingleChoiceItems(n, k, (d, w) -> { Forja.prefs(this).edit().putString("ps2_bios", s.bios.get(w).arquivo.getPath()).apply(); d.dismiss(); monta(); })
                .setNegativeButton("Cancelar", null).show();
    }
}
