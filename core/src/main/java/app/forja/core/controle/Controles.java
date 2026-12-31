// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.controle;

import android.content.Context;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Os controles de verdade, iguais em todos os consoles: quem é cada jogador e os botões que a pessoa corrigiu. Cada tela de jogo chama comeca ao abrir, passa os seus toques por
 * troca e pergunta a vaga de cada controle. O que a pessoa ajustou dentro de um console continua valendo por cima disto.
 *
 * Como um jogador é dado: Vagas guarda uma lista de lugares, do 0 (jogador 1) em diante. Ao abrir, os controles entram na ordem de Vagas.emOrdem: a que a pessoa escolheu, a da
 * última partida se foi há menos de três horas, e a de ligar. Depois, quem volta fica com o lugar que era seu, e quem é novo com o primeiro vazio. Um lugar só tem dono enquanto
 * houver nele um Vagas.Pad. Quem não é um InputDevice, como uma pessoa vista pela câmera, pode ocupar um lugar do mesmo jeito, com um Vagas.Pad de número e chave próprios.
 */
public final class Controles {
    private Controles() {}

    private static File dir;
    private static Guardados g;
    private static Vagas vagas;

    // ---- Quem é controle ----

    /** Um controle de jogo de verdade: nem teclado, nem mouse, nem o painel de toque de um DualSense */
    public static boolean ehControle(InputDevice d) {
        if (d == null || d.isVirtual() || d.getId() < 0) return false;
        boolean jogo = d.supportsSource(InputDevice.SOURCE_GAMEPAD), alavanca = d.supportsSource(InputDevice.SOURCE_JOYSTICK);
        if (!jogo && !alavanca) return false;
        // um celular pode ter um aparelho interno que se diz controle e não é; os botões de um portátil têm fabricante e alavanca
        if (!d.isExternal() && (d.getVendorId() == 0 || !tem(d, MotionEvent.AXIS_X) || !d.hasKeys(KeyEvent.KEYCODE_BUTTON_A)[0])) return false;
        boolean[] b = d.hasKeys(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_1);
        return b[0] || b[1] || b[2] || tem(d, MotionEvent.AXIS_X) || tem(d, MotionEvent.AXIS_RX) || d.getVendorId() == 0x057E;   // os Joy-Con chegam sem nome de botão
    }
    private static boolean tem(InputDevice d, int eixo) { return d.getMotionRange(eixo, InputDevice.SOURCE_JOYSTICK) != null; }
    public static Vagas.Pad pad(InputDevice d) { return new Vagas.Pad(d.getId(), d.getDescriptor(), d.getName(), d.getVendorId(), d.getProductId()); }

    /** Os ligados agora, na ordem dos jogadores se nenhum jogo estiver aberto. Um aparelho que se diz controle mas é parte do próprio celular fica no fim */
    public static List<Vagas.Pad> ligados(Context c) {
        List<Vagas.Pad> fora = new ArrayList<>(), dentro = new ArrayList<>();
        Set<String> ja = new HashSet<>();
        for (int id : InputDevice.getDeviceIds()) { InputDevice d = InputDevice.getDevice(id); if (ehControle(d) && ja.add(d.getDescriptor())) (d.isExternal() ? fora : dentro).add(pad(d)); }
        Guardados x = Guardados.le(c.getFilesDir());
        List<Vagas.Pad> l = new ArrayList<>(Vagas.emOrdem(fora, x.ordem, Guardados.leUltima(c.getFilesDir(), System.currentTimeMillis())));
        l.addAll(dentro);
        return l;
    }

    // ---- As vagas, com um jogo aberto ----

    /** Um jogo abriu: lê o que a pessoa escolheu e dá uma vaga a cada controle ligado */
    public static synchronized void comeca(Context c, int quantas) {
        dir = c.getFilesDir();
        g = Guardados.le(dir);
        vagas = new Vagas(quantas);
        estados.clear();
        for (Vagas.Pad p : ligados(c)) { InputDevice d = InputDevice.getDevice(p.id); if (d != null && d.isExternal()) vagas.entra(p); }
        lembra();
    }
    public static synchronized boolean comecou() { return vagas != null; }

    /** Lê de novo os botões corrigidos, ao voltar de outra tela */
    public static synchronized void rele(Context c) { g = Guardados.le(c.getFilesDir()); estados.clear(); }

    /** Um aparelho ligou. Devolve a vaga dele, ou -1 se não é um controle, se não há vaga ou se ele só entra quando for usado */
    public static synchronized int entrou(int id) {
        if (vagas == null) return -1;
        InputDevice d = InputDevice.getDevice(id);
        if (!ehControle(d) || !d.isExternal()) return vagas.de(id);
        return poe(d);
    }
    /** O jogador deste controle; um que ainda não tinha vaga entra agora. -1 com todas tomadas, ou se não é um controle */
    public static synchronized int vaga(int id) {
        if (vagas == null) return -1;
        int v = vagas.de(id);
        if (v >= 0) return v;
        InputDevice d = InputDevice.getDevice(id);
        return ehControle(d) ? poe(d) : -1;
    }
    private static int poe(InputDevice d) {
        vagas.soEstes(InputDevice.getDeviceIds());
        int v = vagas.entra(pad(d));
        lembra();
        return v;
    }
    public static synchronized void saiu(int id) { estados.remove(id); if (vagas != null) { vagas.sai(id); vagas.soEstes(InputDevice.getDeviceIds()); } }
    /** O aparelho ligado na vaga, ou nulo */
    public static synchronized InputDevice em(int vaga) { Vagas.Pad p = vagas == null ? null : vagas.em(vaga); return p == null ? null : InputDevice.getDevice(p.id); }
    public static synchronized int quantos() { return vagas == null ? 0 : vagas.ligados(); }
    private static void lembra() { List<String> l = vagas.chaves(); if (l.size() > 1) Guardados.guardaUltima(dir, l, System.currentTimeMillis()); }

    // ---- Os botões corrigidos ----

    private static final int L2 = KeyEvent.KEYCODE_BUTTON_L2, R2 = KeyEvent.KEYCODE_BUTTON_R2;
    /** De um controle com botões trocados: a troca, e como estão os gatilhos, que na maioria dos controles são eixos e não botões */
    private static final class Estado { Map<Integer, Integer> troca; boolean eixo, gatilhos; final boolean[] deTecla = new boolean[2], apertado = new boolean[2]; MotionEvent ultimo; }
    private static final Map<Integer, Estado> estados = new HashMap<>();
    private static boolean dentro;

    private static synchronized Estado estado(int id) {
        if (g == null || g.botoes.isEmpty() || id < 0) return null;
        Estado e = estados.get(id);
        if (e == null) {
            e = new Estado();
            InputDevice d = InputDevice.getDevice(id);
            e.troca = d == null ? new HashMap<>() : g.de(d.getDescriptor());
            if (!e.troca.isEmpty()) {
                e.eixo = tem(d, MotionEvent.AXIS_LTRIGGER) || tem(d, MotionEvent.AXIS_BRAKE);
                e.gatilhos = e.eixo && (e.troca.containsKey(L2) || e.troca.containsKey(R2) || e.troca.containsValue(L2) || e.troca.containsValue(R2));
            }
            estados.put(id, e);
        }
        return e.troca.isEmpty() ? null : e;
    }
    private static int para(Estado s, int k) { return s.troca.getOrDefault(k, k); }

    /** Verdadeiro quando o toque foi trocado por outro, já entregue a uma das duas saídas. Falso: segue o que chegou */
    public static boolean troca(KeyEvent e, Consumer<KeyEvent> teclas, Consumer<MotionEvent> eixos) {
        if (dentro) return false;
        Estado s = estado(e.getDeviceId());
        if (s == null) return false;
        int k = e.getKeyCode(), t = para(s, k);
        boolean gatilho = t == L2 || t == R2;
        if (s.eixo && (k == L2 || k == R2)) {   // o eixo deste gatilho já faz o serviço
            if (t == k) return false;
            if (gatilho) entrega(teclas, com(e, t));
            return true;
        }
        if (t == k) return false;
        if (gatilho && s.eixo) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() > 0) return true;
            s.deTecla[t == L2 ? 0 : 1] = e.getAction() == KeyEvent.ACTION_DOWN;
            entrega(eixos, monta(s, e.getDeviceId(), e.getEventTime(), s.ultimo));
        } else entrega(teclas, com(e, t));
        return true;
    }
    private static KeyEvent com(KeyEvent e, int k) { return new KeyEvent(e.getDownTime(), e.getEventTime(), e.getAction(), k, e.getRepeatCount(), e.getMetaState(), e.getDeviceId(), e.getScanCode(), e.getFlags(), e.getSource()); }

    public static boolean troca(MotionEvent e, Consumer<KeyEvent> teclas, Consumer<MotionEvent> eixos) {
        if (dentro || (e.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) return false;
        Estado s = estado(e.getDeviceId());
        if (s == null || !s.gatilhos) return false;
        if (s.ultimo != null) s.ultimo.recycle();
        s.ultimo = MotionEvent.obtain(e);
        for (int i = 0; i < 2; i++) {
            int t = para(s, i == 0 ? L2 : R2);
            if (t == L2 || t == R2) continue;
            float v = forca(e, i);
            boolean a = s.apertado[i] ? v > .35f : v > .5f;
            if (a == s.apertado[i]) continue;
            s.apertado[i] = a;
            entrega(teclas, new KeyEvent(e.getEventTime(), e.getEventTime(), a ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP, t, 0, e.getMetaState(), e.getDeviceId(), 0, 0, InputDevice.SOURCE_GAMEPAD));
        }
        entrega(eixos, monta(s, e.getDeviceId(), e.getEventTime(), e));
        return true;
    }
    private static float forca(MotionEvent e, int lado) {
        return e == null ? 0 : lado == 0 ? Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE)) : Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS));
    }

    /** Os eixos como chegaram, só com os gatilhos nos lugares novos */
    private static MotionEvent monta(Estado s, int id, long quando, MotionEvent de) {
        float[] f = {s.deTecla[0] ? 1 : 0, s.deTecla[1] ? 1 : 0};
        for (int i = 0; i < 2; i++) { int t = para(s, i == 0 ? L2 : R2); if (t == L2) f[0] = Math.max(f[0], forca(de, i)); else if (t == R2) f[1] = Math.max(f[1], forca(de, i)); }
        MotionEvent.PointerCoords c = new MotionEvent.PointerCoords();
        if (de != null) de.getPointerCoords(0, c);
        InputDevice d = InputDevice.getDevice(id);
        for (int[] q : new int[][] {{MotionEvent.AXIS_LTRIGGER, 0}, {MotionEvent.AXIS_BRAKE, 0}, {MotionEvent.AXIS_RTRIGGER, 1}, {MotionEvent.AXIS_GAS, 1}}) if (d != null && tem(d, q[0])) c.setAxisValue(q[0], f[q[1]]);
        MotionEvent.PointerProperties p = new MotionEvent.PointerProperties();
        p.id = 0;
        return MotionEvent.obtain(quando, quando, MotionEvent.ACTION_MOVE, 1, new MotionEvent.PointerProperties[] {p}, new MotionEvent.PointerCoords[] {c}, 0, 0, 1, 1, id, 0, InputDevice.SOURCE_JOYSTICK, 0);
    }
    private static <E> void entrega(Consumer<E> a, E e) { dentro = true; try { a.accept(e); } finally { dentro = false; } }
}
