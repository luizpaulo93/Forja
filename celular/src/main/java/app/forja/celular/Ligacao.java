// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.celular;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Base64;
import android.util.Log;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import app.forja.core.celular.Controle;
import app.forja.core.celular.Recado;

/**
 * O lado de dentro do celular que é controle: lê os sensores duzentas vezes por segundo e manda cada medida na hora em que ela sai, sem passar pela tela. Só fala com aparelhos
 * da rede da casa, e só movimento e botões saem daqui.
 */
final class Ligacao implements SensorEventListener {
    interface Ouve { void mudou(); }

    private final Context c;
    private final Ouve ouve;
    final Controle controle;
    private final SharedPreferences guardado;
    private final Map<String, Controle.Achado> achados = new LinkedHashMap<>();
    private final Map<String, Long> vistos = new LinkedHashMap<>();
    private volatile DatagramSocket porta;
    private volatile InetSocketAddress alvo, ultimo;
    private volatile int botoes;
    private volatile float x, y, x2, y2;
    private volatile String digitado;
    /** Entrar é sempre um toque na lista, que também registra a posição de jogar. Depois dele, até a pessoa sair, o próximo jogo e a volta da rede são por conta própria */
    private volatile boolean automatico;
    private HandlerThread linha;
    private Handler h;
    private Thread rede;
    private WifiManager.WifiLock wifi;
    private WifiManager.MulticastLock todos;
    private final float[] forca = {0, 0, 9.81f};
    private long mandei;
    final boolean temGiro;

    Ligacao(Context c, Ouve ouve) {
        this.c = c.getApplicationContext(); this.ouve = ouve;
        guardado = this.c.getSharedPreferences("controle", Context.MODE_PRIVATE);
        byte[] id = new byte[8];
        String s = guardado.getString("id", null);
        if (s != null) id = Base64.decode(s, Base64.NO_WRAP);
        else { new SecureRandom().nextBytes(id); guardado.edit().putString("id", Base64.encodeToString(id, Base64.NO_WRAP)).apply(); }
        String nome = Settings.Global.getString(this.c.getContentResolver(), Settings.Global.DEVICE_NAME);
        controle = new Controle(id, nome == null || nome.isEmpty() ? Build.MODEL : nome);
        digitado = guardado.getString("endereco", null);
        temGiro = this.c.getSystemService(SensorManager.class).getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null;
    }

    void liga() {
        if (rede != null) return;
        automatico = false;
        WifiManager w = c.getSystemService(WifiManager.class);
        try {
            wifi = w.createWifiLock(Build.VERSION.SDK_INT >= 29 ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY : WifiManager.WIFI_MODE_FULL_HIGH_PERF, "forja:controle");
            wifi.acquire();
            todos = w.createMulticastLock("forja:controle"); todos.acquire();
        } catch (RuntimeException e) { Log.w("Forja", "controle: Wi-Fi", e); }
        linha = new HandlerThread("forja-sensores", Process.THREAD_PRIORITY_URGENT_DISPLAY);
        linha.start();
        h = new Handler(linha.getLooper());
        SensorManager s = c.getSystemService(SensorManager.class);
        Sensor a = s.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), g = s.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        if (a != null) s.registerListener(this, a, 5000, 0, h);
        if (g != null) s.registerListener(this, g, 5000, 0, h);
        h.postDelayed(eco, 250);
        rede = new Thread(this::escuta, "forja-controle");
        rede.start();
    }

    /** Mede o caminho até o jogo, quatro vezes por segundo */
    private final Runnable eco = new Runnable() {
        @Override public void run() {
            byte[] p = controle.eco(System.nanoTime()); InetSocketAddress a = alvo; Handler q = h;
            if (p != null && a != null) manda(p, a);
            p = controle.mexe(botoes, x, y, x2, y2);   // também sem sensor nenhum o jogo sabe que o controle continua aqui
            if (p != null && a != null) manda(p, a);
            if (q != null) q.postDelayed(this, 250);
        }
    };

    void desliga() {
        if (rede == null) return;
        c.getSystemService(SensorManager.class).unregisterListener(this);
        byte[] t = controle.tchau();
        InetSocketAddress a = alvo;
        Handler q = h;
        q.post(() -> { if (t != null && a != null) manda(t, a); DatagramSocket p = porta; porta = null; if (p != null) p.close(); });
        linha.quitSafely();
        rede.interrupt();
        rede = null;
        controle.larga(); controle.esquecePosicao(); alvo = null; botoes = 0;
        if (wifi != null && wifi.isHeld()) wifi.release();
        if (todos != null && todos.isHeld()) todos.release();
    }

    /** Os botões mudaram: o pacote sai já, sem esperar a próxima medida */
    void botoes(int b, float px, float py, float px2, float py2) {
        // no desenho deitado não há medida a esperar: o direcional também sai na hora
        boolean novo = b != botoes || Recado.deitado(controle.desenho()) && (px != x || py != y || px2 != x2 || py2 != y2);
        botoes = b; x = px; y = py; x2 = px2; y2 = py2;
        Handler q = h;
        if (novo && q != null) q.post(() -> { byte[] p = controle.mexe(botoes, x, y, x2, y2); InetSocketAddress a = alvo; if (p != null && a != null) manda(p, a); });
    }

    List<Controle.Achado> achados() { synchronized (achados) { return new ArrayList<>(achados.values()); } }
    String digitado() { return digitado == null ? "" : digitado; }
    /** O número do aparelho na rede, para quando a procura não o acha */
    void digita(String s) { digitado = s.isEmpty() ? null : s; guardado.edit().putString("endereco", digitado).apply(); controle.larga(); }

    /** A pessoa tocou no aparelho, na posição em que vai jogar */
    void escolhe(Controle.Achado a) { if (a.deitado) controle.esquecePosicao(); else controle.registra(); automatico = true; entra(a); }
    private void entra(Controle.Achado a) {
        String k = guardado.getString("chave " + a.aparelho, null);
        alvo = endereco(a.endereco);
        controle.pede(a, k == null ? null : Base64.decode(k, Base64.NO_WRAP));
        ouve.mudou();
    }
    void larga() {
        byte[] t = controle.tchau(); InetSocketAddress a = alvo; Handler q = h;
        if (t != null && a != null && q != null) q.post(() -> manda(t, a));
        automatico = false;
        controle.larga(); controle.esquecePosicao(); alvo = null;
        ouve.mudou();
    }
    private static InetSocketAddress endereco(String s) { int i = s.lastIndexOf(':'); return new InetSocketAddress(s.substring(0, i), Integer.parseInt(s.substring(i + 1))); }

    // ---- Os sensores ----

    /** 1 com o topo do celular para a esquerda de quem o segura deitado, e -1 para a direita */
    volatile int lado = 1;
    /** Nos eixos do GamePad: x para a direita e y para o alto da tela deitada */
    private float[] deitados(float[] v) { int l = lado; return new float[] {-l * v[1], l * v[0], v[2]}; }
    private void mede(long t, float[] a, float[] g) { if (controle.desenho() == Recado.GAMEPAD) controle.mede(t, deitados(a), deitados(g)); else controle.mede(t, a, g); }

    @Override public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(e.values, 0, forca, 0, 3);
            if (temGiro) return;
            mede(e.timestamp, forca, new float[3]);
        } else mede(e.timestamp, forca, e.values);
        controle.esperou(SystemClock.elapsedRealtimeNanos() - e.timestamp);
        // alguns aparelhos medem mais vezes do que se pede: as medidas vão todas, em no máximo 250 pacotes por segundo
        if (e.timestamp - mandei < 3_500_000L && e.timestamp >= mandei) return;
        mandei = e.timestamp;
        byte[] p = controle.mexe(botoes, x, y, x2, y2);
        InetSocketAddress a = alvo;
        if (p != null && a != null) manda(p, a);
    }
    @Override public void onAccuracyChanged(Sensor s, int a) {}

    private void manda(byte[] p, InetSocketAddress a) {
        DatagramSocket s = porta;
        if (s == null || a.getAddress() == null) return;
        try { s.send(new DatagramPacket(p, p.length, a)); } catch (IOException | RuntimeException e) { /* o Wi-Fi caiu ou voltou: o próximo tenta de novo */ }
    }

    // ---- A rede ----

    private void escuta() {
        byte[] b = new byte[Recado.MAXIMO];
        long procurei = 0, pedi = 0;
        try (DatagramSocket s = new DatagramSocket()) {
            s.setBroadcast(true); s.setSoTimeout(200);
            try { s.setTrafficClass(0xB8); } catch (IOException e) { /* só pede passagem na frente do resto do Wi-Fi */ }
            porta = s;
            while (!Thread.currentThread().isInterrupted() && !s.isClosed()) {
                long agora = System.nanoTime();
                Controle.Estado e = controle.estado();
                if (e == Controle.Estado.PROCURANDO && agora - procurei > 1_000_000_000L) { procurei = agora; procura(); esquece(agora); }
                if (e == Controle.Estado.PEDINDO && agora - pedi > 500_000_000L) { pedi = agora; InetSocketAddress a = alvo; if (a != null) manda(controle.pedido(), a); }
                if (controle.perdido(agora)) denovo();
                DatagramPacket p = new DatagramPacket(b, b.length);
                try { s.receive(p); } catch (SocketTimeoutException t) { continue; }
                String de = p.getAddress().getHostAddress() + ":" + p.getPort();
                Controle.Achado a = Controle.achado(b, p.getLength(), de);
                if (a != null) { achou(a); continue; }
                if (!controle.chegou(b, p.getLength(), de, System.nanoTime())) continue;
                byte[] nova = controle.chaveNova();
                Controle.Achado q = controle.alvo();
                if (nova != null && q != null) guardado.edit().putString("chave " + q.aparelho, Base64.encodeToString(nova, Base64.NO_WRAP)).apply();
                if (controle.estado() == Controle.Estado.ACABOU) { denovo(); continue; }
                if (controle.estado() == Controle.Estado.LIGADO) Log.i("Forja", "controle: ligado, jogador " + controle.jogador());
                ouve.mudou();
            }
        } catch (IOException e) { if (rede == Thread.currentThread()) Log.w("Forja", "controle: rede", e); }
    }

    /** O jogo fechou ou sumiu: procura o próximo sem a pessoa tocar em nada. O conhecido entra sozinho, e diz se o controle agora é o do Wii ou o do Switch */
    private void denovo() {
        Controle.Achado a = controle.alvo();
        if (a != null) ultimo = endereco(a.endereco);
        synchronized (achados) { achados.clear(); vistos.clear(); }
        controle.larga(); alvo = null;
        ouve.mudou();
    }

    private void achou(Controle.Achado a) {
        boolean novo;
        synchronized (achados) { novo = achados.put(a.endereco, a) == null; vistos.put(a.endereco, System.nanoTime()); }
        // com a pessoa já no controle, o conhecido volta sozinho, com a mesma posição
        if (automatico && controle.estado() == Controle.Estado.PROCURANDO && (guardado.contains("chave " + a.aparelho) || digitado != null && a.endereco.startsWith(digitado + ":"))) entra(a);
        else if (novo) ouve.mudou();
    }
    private void esquece(long agora) {
        boolean mudou = false;
        synchronized (achados) { for (String s : new ArrayList<>(vistos.keySet())) if (agora - vistos.get(s) > 4_000_000_000L) { vistos.remove(s); achados.remove(s); mudou = true; } }
        if (mudou) ouve.mudou();
    }

    private void procura() {
        byte[] p = Controle.procura();
        try {
            manda(p, new InetSocketAddress(InetAddress.getByAddress(new byte[] {-1, -1, -1, -1}), Recado.PORTA));
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) continue;
                for (InterfaceAddress i : n.getInterfaceAddresses()) if (i.getBroadcast() != null) manda(p, new InetSocketAddress(i.getBroadcast(), Recado.PORTA));
            }
        } catch (IOException | RuntimeException e) { /* sem rede agora */ }
        InetSocketAddress u = ultimo;
        if (u != null) manda(p, u);   // onde a rede não leva a pergunta a todos
        String d = digitado;
        // só números: um nome sairia da casa para ser achado
        if (d != null && d.matches("\\d{1,3}(\\.\\d{1,3}){3}")) manda(p, new InetSocketAddress(d, Recado.PORTA));
    }
}
