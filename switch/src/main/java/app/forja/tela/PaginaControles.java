// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.hardware.input.InputManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import app.forja.core.controle.Controles;
import app.forja.core.controle.Guardados;
import app.forja.core.controle.Vagas;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;
import dev.peanuts.ui.Toasts;

/** Os controles ligados e quem é cada jogador, para todos os consoles de uma vez. Ninguém precisa passar por aqui para jogar: serve para mudar a ordem ou corrigir um botão */
public final class PaginaControles extends Activity {
    private static final int[] BOTOES = {KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR};
    private static final String[] NOMES = {"A, o de baixo", "B, o da direita", "X, o da esquerda", "Y, o de cima", "L1, em cima à esquerda", "R1, em cima à direita",
            "L2, o gatilho esquerdo", "R2, o gatilho direito", "Start ou +", "Select ou −", "Apertar o analógico esquerdo", "Apertar o analógico direito"};

    private static boolean avancado;
    private final List<TextView> estados = new ArrayList<>();
    private final List<Integer> ids = new ArrayList<>();
    private List<Vagas.Pad> ligados = new ArrayList<>();
    private Vagas.Pad captura;
    private ScrollView rolo;

    /** Uma linha para os Ajustes */
    static String linha(Context c) {
        List<Vagas.Pad> l = Controles.ligados(c);
        return l.isEmpty() ? "Ligue por Bluetooth ou por cabo e jogue. Não precisa configurar" : l.size() == 1 ? l.get(0).nome + " ligado" : l.size() + " ligados, um por jogador";
    }

    private final InputManager.InputDeviceListener aparelhos = new InputManager.InputDeviceListener() {
        @Override public void onInputDeviceAdded(int id) { monta(); }
        @Override public void onInputDeviceRemoved(int id) { if (captura != null && captura.id == id) captura = null; monta(); }
        @Override public void onInputDeviceChanged(int id) { }
    };
    @Override protected void onCreate(Bundle b) { super.onCreate(b); getSystemService(InputManager.class).registerInputDeviceListener(aparelhos, null); }
    @Override protected void onResume() { super.onResume(); monta(); }
    @Override protected void onDestroy() { getSystemService(InputManager.class).unregisterInputDeviceListener(aparelhos); super.onDestroy(); }

    private void monta() {
        if (isFinishing() || isDestroyed()) return;
        ligados = Controles.ligados(this);
        Guardados g = Guardados.le(getFilesDir());
        LinearLayout c = Tela.pagina(this, "Controles", "Ligue e jogue: vale para todos os consoles");
        rolo = c.getParent() instanceof ScrollView ? (ScrollView) c.getParent() : null;
        estados.clear(); ids.clear();
        if (captura != null) { captura(c); return; }
        if (ligados.isEmpty()) {
            LinearLayout x = PUi.card(this);
            PUi.add(x, PUi.heading(this, "Nenhum controle ligado"), 0);
            PUi.add(x, PUi.body(this, "Ligue um por Bluetooth ou por cabo. O app o reconhece sozinho, com os botões já no lugar. Com mais de um, cada controle é um jogador."), 8);
            PUi.add(x, PUi.button(this, "Abrir o Bluetooth", PUi.Kind.PRIMARY, v -> bluetooth()), 14);
            PUi.add(c, x, 14);
        } else {
            LinearLayout q = PUi.listCard(this);
            for (int i = 0; i < ligados.size(); i++) {
                Vagas.Pad p = ligados.get(i);
                int n = g.de(p.chave).size(), j = i;
                PUi.Setting s = Tela.linha(q, "controller", "Jogador " + (i + 1) + ": " + p.nome, parado(n), v -> toca(p, j));
                estados.add(s.value); ids.add(p.id);
            }
            PUi.add(c, q, 14);
            PUi.add(c, PUi.small(this, ligados.size() == 1 ? "Aperte um botão para ver se ele chega certo. Toque no controle para corrigir um botão."
                    : "Aperte um botão para ver qual controle é qual. Toque num deles para mudar o jogador ou corrigir um botão."), 10);
            PUi.add(c, PUi.button(this, "Ligar outro por Bluetooth", PUi.Kind.TONAL, v -> bluetooth()), 14);
        }
        PUi.add(c, PUi.small(this, "Se um controle desligar no meio do jogo, é só ligar de novo: ele volta para o mesmo jogador."), 14);

        LinearLayout este = PUi.add(c, PUi.listCard(this), 24);
        Tela.linha(este, "motion", "Usar este aparelho como controle", "De um jogo aberto no Forja de outro aparelho, no mesmo Wi-Fi", v -> startActivity(new Intent(this, app.forja.celular.TelaControle.class)));
        PUi.add(c, PUi.section(this, "Controle por IP"), 24);
        LinearLayout ip = PUi.add(c, PUi.listCard(this), 10);
        for (app.forja.core.Pastas.Console x : ComCelular.COM_IP) Tela.linha(ip, "link", x == app.forja.core.Pastas.Console.SWITCH ? "Nintendo Switch" : JogosMais.nome(x), ComCelular.porIp(this, x) ? "Ligado. Abra um jogo para ver o endereço" : "Desligado", null)
                .toggle(this, ComCelular.porIp(this, x), (b, on) -> { if (on != ComCelular.porIp(this, x)) { ComCelular.porIp(this, x, on); monta(); } });
        PUi.add(c, PUi.small(this, "O celular vira controle pelo navegador, sem instalar nada, no iPhone e no Android. Com a chave ligada, os jogos do console mostram um endereço e um código QR. Não precisa de internet, só do mesmo Wi-Fi, ou do roteador do próprio tablet."), 10);
        LinearLayout t = PUi.add(c, PUi.listCard(this), 24);
        PUi.Setting av = Tela.linha(t, "settings", "Avançado", "Quantos jogam em cada console e os botões de um console só", null);
        av.view.setOnClickListener(v -> { avancado = !avancado; monta(); });
        av.toggle(this, avancado, (b, on) -> { if (on != avancado) { avancado = on; monta(); } });
        if (!avancado) return;
        PUi.add(c, PUi.section(this, "Quantos jogam juntos"), 24);
        LinearLayout m = PUi.listCard(this);
        PUi.add(c, m, 10);
        for (String[] s : new String[][] {
                {"PlayStation 2", "2. Com três ou quatro controles ligados antes de abrir, 4 nos jogos que aceitavam o adaptador do PS2 (multitap)"},
                {"Nintendo Switch", "Até 8, conforme o jogo"},
                {"Super Nintendo", "2, ou até 5 nos jogos que aceitavam o adaptador da época"},
                {"Nintendo 64, GameCube e Wii", "Até 4, conforme o jogo"},
                {"Wii U", "Até 4 sem fio, conforme o jogo, além da tela de toque, que é o GamePad"}}) Tela.linha(m, "players", s[0], s[1], null);
        PUi.add(c, PUi.section(this, "Os botões de um console só"), 24);
        LinearLayout k = PUi.listCard(this);
        PUi.add(c, k, 10);
        Tela.linha(k, "controller", "Nintendo Switch", "Botões, giroscópio, vibração e teste do controle", v -> dev.peanuts.controllers.ControllersActivity.open(this));
        Tela.linha(k, "controller", "PlayStation 2", "Em Ajustes do PlayStation 2, Controles", v -> startActivity(new Intent(this, AjustesPs2.class)));
        for (app.forja.core.Pastas.Console x : JogosMais.CONSOLES) if (Mais.de(x) != null) Tela.linha(k, "controller", JogosMais.nome(x), "Na parte Controle dos ajustes dele", v -> startActivity(AjustesMais.intencao(this, x)));
        PUi.add(c, PUi.small(this, "O que você mudar num console, ou num jogo, vale só ali e continua valendo."), 12);
    }
    private static String parado(int trocas) { return trocas == 0 ? "Botões no automático" : "Com botões corrigidos por você"; }
    private void bluetooth() { try { startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); } catch (RuntimeException e) { Toasts.makeText(this, "Abra o Bluetooth nos ajustes do aparelho", Toast.LENGTH_LONG).show(); } }

    // ---- Um controle ----

    private void toca(Vagas.Pad p, int j) {
        Guardados g = Guardados.le(getFilesDir());
        List<String> n = new ArrayList<>(); List<Runnable> l = new ArrayList<>();
        for (int i = 0; i < ligados.size() && ligados.size() > 1; i++) if (i != j) { int q = i; n.add("Passar a ser o jogador " + (i + 1)); l.add(() -> { guarda(x -> { x.jogador(chaves(), p.chave, q); x.nomes.put(p.chave, p.nome); }); }); }
        n.add("Corrigir um botão"); l.add(() -> { captura = p; if (rolo != null) rolo.scrollTo(0, 0); monta(); });
        if (!g.de(p.chave).isEmpty()) { n.add("Voltar os botões ao automático"); l.add(() -> guarda(x -> x.botoes.remove(p.chave))); }
        if (!g.ordem.isEmpty() && ligados.size() > 1) { n.add("Voltar à ordem de ligar"); l.add(() -> { guarda(x -> x.ordem.clear()); Guardados.guardaUltima(getFilesDir(), new ArrayList<>(), 0); monta(); }); }
        new Sheet(this).setTitle(p.nome).setItems(n.toArray(new String[0]), (d, w) -> l.get(w).run()).setNegativeButton("Fechar", null).show();
    }
    private List<String> chaves() { List<String> l = new ArrayList<>(); for (Vagas.Pad p : ligados) l.add(p.chave); return l; }
    private void guarda(java.util.function.Consumer<Guardados> f) {
        Guardados g = Guardados.le(getFilesDir());
        f.accept(g);
        try { g.grava(); } catch (IOException e) { Toasts.makeText(this, "Não deu para guardar: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
        monta();
    }

    // ---- Corrigir um botão ----

    private void captura(LinearLayout c) {
        LinearLayout x = PUi.card(this);
        PUi.add(x, PUi.heading(this, "Aperte o botão que está errado"), 0);
        PUi.add(x, PUi.body(this, "No controle " + captura.nome + ". Depois você escolhe o que ele deve fazer, e isso vale em todos os consoles."), 8);
        PUi.add(x, PUi.button(this, "Cancelar", PUi.Kind.TONAL, v -> { captura = null; monta(); }), 14);
        PUi.add(c, x, 14);
    }
    private void capturou(int k) {
        Vagas.Pad p = captura;
        captura = null;
        monta();
        Map<Integer, Integer> m = Guardados.le(getFilesDir()).de(p.chave);
        int agora = indice(m.getOrDefault(k, k));
        new Sheet(this).setTitle(agora < 0 ? "O que este botão deve ser?" : "Hoje ele é " + curto(agora) + ". O que deve ser?")
                .setSingleChoiceItems(NOMES, agora, (d, w) -> { d.dismiss(); if (w != agora) { guarda(x -> { x.corrige(p.chave, k, BOTOES[w]); x.nomes.put(p.chave, p.nome); }); Toasts.makeText(this, "Pronto. Agora ele é " + curto(w), Toast.LENGTH_SHORT).show(); } })
                .setNegativeButton("Cancelar", null).show();
    }
    private static int indice(int k) { for (int i = 0; i < BOTOES.length; i++) if (BOTOES[i] == k) return i; return -1; }
    private static String curto(int i) { String s = NOMES[i]; int v = s.indexOf(','); return v > 0 ? "o " + s.substring(0, v) : s; }

    /** Mostra na linha do controle o botão que chegou, já com a correção */
    private void acende(int id, int k) {
        int i = ids.indexOf(id);
        InputDevice d = InputDevice.getDevice(id);
        if (i < 0 && d != null) for (int j = 0; j < ligados.size(); j++) if (ligados.get(j).chave.equals(d.getDescriptor())) i = j;
        if (i < 0 || i >= estados.size()) return;
        Map<Integer, Integer> m = Guardados.le(getFilesDir()).de(ligados.get(i).chave);
        int n = indice(m.getOrDefault(k, k));
        TextView t = estados.get(i);
        int trocas = m.size();
        String volta = k == KeyEvent.KEYCODE_BUTTON_B ? ". Aperte outra vez para voltar" : "";
        t.setText(n >= 0 ? "Apertou: " + NOMES[n] + volta : k == KeyEvent.KEYCODE_BUTTON_MODE ? "Apertou: o botão central" : "Apertou um botão");
        t.postDelayed(() -> { if (t.isAttachedToWindow()) t.setText(parado(trocas)); }, 2500);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        InputDevice d = e.getDevice();
        boolean controle = Controles.ehControle(d) && KeyEvent.isGamepadButton(e.getKeyCode());
        if (controle && e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            if (captura != null) { if (captura.chave.equals(d.getDescriptor()) && e.getKeyCode() != KeyEvent.KEYCODE_BUTTON_MODE) capturou(e.getKeyCode()); return true; }
            acende(e.getDeviceId(), e.getKeyCode());
            if (e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_B) { voltando = android.os.SystemClock.uptimeMillis() - ultimoB < 2000; ultimoB = android.os.SystemClock.uptimeMillis(); }   // o primeiro B só mostra que chegou; o segundo volta
        }
        if (controle && captura == null && e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_B && !voltando) return true;
        return captura != null && controle || super.dispatchKeyEvent(e);
    }
    private long ultimoB; private boolean voltando;
    private int gatilho;
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if ((e.getSource() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) {
            float l = Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE)), r = Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS));
            int k = l > .6f ? KeyEvent.KEYCODE_BUTTON_L2 : r > .6f ? KeyEvent.KEYCODE_BUTTON_R2 : 0;
            if (k != gatilho) {
                gatilho = k;
                InputDevice d = e.getDevice();
                if (k != 0 && captura != null && d != null && captura.chave.equals(d.getDescriptor())) { capturou(k); return true; }
                if (k != 0 && captura == null) acende(e.getDeviceId(), k);
            }
        }
        return super.dispatchGenericMotionEvent(e);
    }
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { if (captura != null) { captura = null; monta(); } else super.onBackPressed(); }
}
