// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import app.forja.core.Historico.Registro;

/**
 * Os saves na conta Google da pessoa, na área do Drive que é só deste app (appDataFolder): ela não aparece entre os arquivos do Drive, e o app não vê mais nada de lá.
 * Cada save é um arquivo, com o nome "s|item|chave", e cada save que a pessoa apagou é outro, vazio, "d|item|chave|os que ele continuava". Sincronizar é cada lado
 * ficar com o que o outro tem: nenhum aparelho escreve por cima do que outro mandou, sejam quantos forem.
 */
public final class Nuvem {
    /** Quem dá a permissão de acesso. novo: a anterior foi recusada */
    public interface Passe { String token(boolean novo) throws IOException; }
    public interface Andamento { void diz(String s); }
    /** O que não se resolve tentando de novo: a pessoa precisa fazer alguma coisa. A mensagem diz o quê */
    public static final class Parada extends IOException { Parada(String m) { super(m); } }

    /** O que mudou */
    public static final class Feito { public final List<Registro> novos = new ArrayList<>(); public int mandados, apagados; /** Um que não abriu; o resto seguiu */ public String erro; }

    private static final int PEQUENO = 4 << 20;   // até aqui vai num pedido só, junto com o nome
    private final String base;
    private final Passe passe;
    private final Set<String> ruins = new HashSet<>();
    int espera = 1500;   // entre tentativas, em milésimos; o teste não espera

    public Nuvem(String base, Passe passe) { this.base = base; this.passe = passe; }

    private static final class La { final String id; final long tamanho; La(String id, long t) { this.id = id; tamanho = t; } }

    /** vai: o que este aparelho manda, além do último de cada save. Se cair no meio, o que já passou fica, e a próxima vez continua */
    public Feito sincroniza(Historico h, File trabalho, Historico.Vai vai, Andamento a) throws IOException {
        Feito f = new Feito();
        Map<String, La> saves = new LinkedHashMap<>(), mortes = new HashMap<>();
        List<String> demais = new ArrayList<>();
        lista(saves, mortes, demais);

        // o que a pessoa apagou em qualquer aparelho sai de todos
        for (String n : mortes.keySet()) { String[] p = n.split("\\|", -1); if (h.apagado(p[1], p[2], p.length > 3 ? Arrays.asList(p[3].split(" ")) : new ArrayList<>())) f.apagados++; }
        if (f.apagados > 0) h.arruma();
        Map<String, String[]> aqui = h.apagadosPorNome();
        Set<String> la = new HashSet<>();
        for (String n : mortes.keySet()) { String[] p = n.split("\\|", -1); la.add(p[1] + "\t" + p[2]); }
        for (Map.Entry<String, String[]> x : aqui.entrySet()) {
            String k = x.getKey(), n = "s|" + k.replace('\t', '|');
            if (!la.contains(k)) cria("d|" + k.replace('\t', '|') + "|" + String.join(" ", x.getValue()));
            La v = saves.remove(n);
            if (v != null) apaga(v.id);
        }
        for (String id : demais) apaga(id);   // o mesmo save mandado por dois aparelhos ao mesmo tempo

        // o que falta aqui, do mais novo para o mais velho: se a internet cair, o que importa já veio
        List<String> faltam = new ArrayList<>();
        for (String n : saves.keySet()) { String[] p = n.split("\\|", -1); if (h.acha(p[1], p[2]) == null && !ruins.contains(saves.get(n).id)) faltam.add(n); }
        faltam.sort((x, y) -> y.split("\\|", -1)[2].compareTo(x.split("\\|", -1)[2]));
        for (int i = 0; i < faltam.size(); i++) {
            if (a != null) a.diz("Trazendo saves da conta Google, " + (i + 1) + " de " + faltam.size() + "…");
            La x = saves.get(faltam.get(i));
            if (x.tamanho > 0 && trabalho.getUsableSpace() < 3 * x.tamanho + (32L << 20)) throw new Parada("falta espaço neste aparelho para trazer os saves");
            File t = File.createTempFile("nuvem", ".zip", trabalho);
            try {
                baixa(x.id, t);
                try { f.novos.addAll(h.junta(t)); }
                catch (IOException e) { ruins.add(x.id); f.erro = "um save da conta Google não entrou: " + e.getMessage(); }   // os outros entram; este fica lá, e o app tenta de novo quando abrir
            } catch (NaoHa e) { /* outro aparelho apagou agora */ }
            finally { t.delete(); }
        }

        // o que falta lá
        List<Registro> vao = new ArrayList<>(), ficam = new ArrayList<>();
        for (String i : h.itens()) { Registro v = h.vale(i); for (Registro r : h.lista(i)) (vai.vai(r, v != null && r.chave.equals(v.chave)) ? vao : ficam).add(r); }
        vao.removeIf(r -> saves.containsKey(nome(r)));
        vao.sort((x, y) -> y.chave.compareTo(x.chave));
        for (int i = 0; i < vao.size(); i++) {
            if (a != null) a.diz("Mandando saves para a conta Google, " + (i + 1) + " de " + vao.size() + "…");
            File z = h.arquivo(vao.get(i));
            if (z == null) continue;
            manda(nome(vao.get(i)), z);
            f.mandados++;
        }
        // pontos exatos velhos são grandes: saem de lá os que já estão guardados aqui e têm um mais novo
        for (Registro r : ficam) { La v = saves.get(nome(r)); if (v != null && h.arquivo(r) != null) apaga(v.id); }
        return f;
    }
    private static String nome(Registro r) { return "s|" + r.item + "|" + r.chave; }

    /** De quem é a conta, para mostrar na tela */
    public String dono() throws IOException {
        Object u = json(pede("GET", base + "/drive/v3/about?fields=user(emailAddress)", null, null, 0, null)).get("user");
        return u instanceof Map ? String.valueOf(((Map<?, ?>) u).get("emailAddress")) : "";
    }

    // ---- Os pedidos ----

    private void lista(Map<String, La> saves, Map<String, La> mortes, List<String> demais) throws IOException {
        String pagina = null;
        do {
            Map<?, ?> m = json(pede("GET", base + "/drive/v3/files?spaces=appDataFolder&pageSize=1000&orderBy=createdTime&fields=nextPageToken,files(id,name,size)" + (pagina == null ? "" : "&pageToken=" + url(pagina)), null, null, 0, null));
            if (!(m.get("files") instanceof List)) throw new IOException("a conta Google respondeu algo que o app não entende");
            for (Object o : (List<?>) m.get("files")) {
                if (!(o instanceof Map)) continue;
                Map<?, ?> x = (Map<?, ?>) o;
                String n = String.valueOf(x.get("name")), id = String.valueOf(x.get("id"));
                String[] p = n.split("\\|", -1);
                if (!id.matches("[A-Za-z0-9_-]{1,200}") || p.length < 3 || p.length > 4 || !Historico.serve(p[1], p[2])) continue;
                Map<String, La> d = p[0].equals("s") && p.length == 3 ? saves : p[0].equals("d") ? mortes : null;
                if (d == null) continue;
                if (d.containsKey(n)) { demais.add(id); continue; }
                long t = 0;
                try { t = Long.parseLong(String.valueOf(x.get("size"))); } catch (NumberFormatException e) { /* sem tamanho */ }
                d.put(n, new La(id, t));
            }
            pagina = m.get("nextPageToken") instanceof String ? (String) m.get("nextPageToken") : null;
        } while (pagina != null);
    }

    private static byte[] dados(String nome) { return ("{\"name\":" + aspas(nome) + ",\"parents\":[\"appDataFolder\"]}").getBytes(StandardCharsets.UTF_8); }

    private void cria(String nome) throws IOException { byte[] b = dados(nome); pede("POST", base + "/drive/v3/files?fields=id", "application/json; charset=UTF-8", o -> o.write(b), b.length, null); }

    private void apaga(String id) throws IOException {
        try { pede("DELETE", base + "/drive/v3/files/" + id, null, null, 0, null); } catch (NaoHa e) { /* outro aparelho já apagou */ }
    }

    private void baixa(String id, File t) throws IOException { pede("GET", base + "/drive/v3/files/" + id + "?alt=media", null, null, 0, t); }

    private void manda(String nome, File z) throws IOException {
        long n = z.length();
        if (n <= PEQUENO) {
            String corte = "forja" + Long.toHexString(System.nanoTime());
            byte[] antes = ("--" + corte + "\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n" + new String(dados(nome), StandardCharsets.UTF_8) + "\r\n--" + corte + "\r\nContent-Type: application/octet-stream\r\n\r\n").getBytes(StandardCharsets.UTF_8);
            byte[] fim = ("\r\n--" + corte + "--\r\n").getBytes(StandardCharsets.UTF_8);
            pede("POST", base + "/upload/drive/v3/files?uploadType=multipart&fields=id", "multipart/related; boundary=" + corte, o -> { o.write(antes); copia(z, n, o); o.write(fim); }, antes.length + n + fim.length, null);
            return;
        }
        byte[] b = dados(nome);
        String onde = pede("POST", base + "/upload/drive/v3/files?uploadType=resumable&fields=id", "application/json; charset=UTF-8", o -> o.write(b), b.length, null).lugar;
        if (onde == null || !new URL(onde).getHost().equals(new URL(base).getHost()) || !new URL(onde).getProtocol().equals(new URL(base).getProtocol())) throw new IOException("a conta Google não disse onde pôr o save");
        pede("PUT", onde, "application/octet-stream", o -> copia(z, n, o), n, null);
    }
    private static void copia(File z, long n, OutputStream o) throws IOException {
        byte[] b = new byte[1 << 16];
        try (InputStream in = new FileInputStream(z)) { for (int k; n > 0 && (k = in.read(b, 0, (int) Math.min(b.length, n))) > 0; n -= k) o.write(b, 0, k); }
        if (n > 0) throw new IOException("o save mudou enquanto era mandado");
    }

    private interface Corpo { void escreve(OutputStream o) throws IOException; }
    private static final class Resposta { byte[] corpo = new byte[0]; String lugar; }
    private static final class NaoHa extends IOException { NaoHa() { super("não está mais lá"); } }

    /** Um pedido, com nova permissão se a de agora venceu e outra chance quando é a conta que está ocupada */
    private Resposta pede(String metodo, String onde, String tipo, Corpo c, long tamanho, File para) throws IOException {
        boolean novo = false;
        for (int vez = 0; ; vez++) {
            HttpURLConnection h = (HttpURLConnection) new URL(onde).openConnection();
            try {
                h.setRequestMethod(metodo);
                h.setInstanceFollowRedirects(false);
                h.setConnectTimeout(15_000); h.setReadTimeout(60_000); h.setUseCaches(false);
                h.setRequestProperty("Authorization", "Bearer " + passe.token(novo));
                novo = false;
                if (c != null) {
                    h.setDoOutput(true); h.setRequestProperty("Content-Type", tipo); h.setFixedLengthStreamingMode(tamanho);
                    try (OutputStream o = h.getOutputStream()) { c.escreve(o); }
                }
                int r = h.getResponseCode();
                if (r / 100 == 2) {
                    Resposta q = new Resposta();
                    q.lugar = h.getHeaderField("Location");
                    if (para != null) { long t = h.getContentLengthLong(), n = 0; try (InputStream in = h.getInputStream(); FileOutputStream o = new FileOutputStream(para)) { byte[] b = new byte[1 << 16]; for (int k; (k = in.read(b)) > 0; n += k) o.write(b, 0, k); } if (t >= 0 && n != t) throw new IOException("a internet caiu no meio de um save"); }
                    else if (r != 204) q.corpo = tudo(h.getInputStream());
                    return q;
                }
                String e = new String(tudo(h.getErrorStream()), StandardCharsets.UTF_8);
                if (r == 404 && !metodo.equals("POST")) throw new NaoHa();
                if (r == 401) { if (vez > 1) throw new Parada("a conta Google não deu acesso. Escolha a conta de novo em Saves"); novo = true; continue; }
                if (r == 403 && e.contains("storageQuotaExceeded")) throw new Parada("o Google Drive desta conta está sem espaço");
                if (r == 403 && (e.contains("accessNotConfigured") || e.contains("SERVICE_DISABLED"))) throw new Parada("a API do Google Drive não está ativada no cadastro do Forja");
                if (r == 403 && (e.contains("insufficientPermissions") || e.contains("insufficientScopes") || e.contains("ACCESS_TOKEN_SCOPE_INSUFFICIENT"))) throw new Parada("falta permitir que o Forja guarde os dados dele no Drive. Escolha a conta de novo em Saves");
                boolean ocupada = r == 429 || r >= 500 || r == 403 && (e.contains("ateLimitExceeded") || e.contains("RESOURCE_EXHAUSTED"));
                if (!ocupada || vez >= 3) throw new IOException("a conta Google respondeu " + r);
            } finally { h.disconnect(); }
            try { Thread.sleep((long) espera << vez); } catch (InterruptedException x) { Thread.currentThread().interrupt(); throw new IOException("interrompido"); }
        }
    }

    private static byte[] tudo(InputStream in) throws IOException {
        if (in == null) return new byte[0];
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[1 << 14];
        try (InputStream i = in) { for (int n; (n = i.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > 16 << 20) throw new IOException("resposta grande demais"); } }
        return o.toByteArray();
    }
    private static String url(String s) throws IOException { return URLEncoder.encode(s, "UTF-8"); }

    // ---- JSON, o bastante para o que o Drive responde ----

    private static String aspas(String s) {
        StringBuilder o = new StringBuilder("\"");
        for (char c : s.toCharArray()) { if (c == '"' || c == '\\') o.append('\\').append(c); else if (c < 32 || c > 126) o.append(String.format("\\u%04x", (int) c)); else o.append(c); }
        return o.append('"').toString();
    }
    private static Map<?, ?> json(Resposta r) throws IOException {
        try { Leitor l = new Leitor(new String(r.corpo, StandardCharsets.UTF_8)); Object o = l.valor(0); if (o instanceof Map) return (Map<?, ?>) o; } catch (RuntimeException e) { /* abaixo */ }
        throw new IOException("a conta Google respondeu algo que o app não entende");
    }
    private static final class Leitor {
        final String s; int i;
        Leitor(String s) { this.s = s; }
        char pula() { while (Character.isWhitespace(s.charAt(i))) i++; return s.charAt(i); }
        void espera(char c) { if (pula() != c) throw new IllegalArgumentException("em " + i); i++; }
        Object valor(int fundo) {
            if (fundo > 20) throw new IllegalArgumentException("fundo demais");
            char c = pula();
            if (c == '{') {
                Map<String, Object> m = new HashMap<>();
                i++;
                if (pula() == '}') { i++; return m; }
                while (true) { pula(); String k = texto(); espera(':'); m.put(k, valor(fundo + 1)); if (pula() == ',') { i++; continue; } espera('}'); return m; }
            }
            if (c == '[') {
                List<Object> l = new ArrayList<>();
                i++;
                if (pula() == ']') { i++; return l; }
                while (true) { l.add(valor(fundo + 1)); if (pula() == ',') { i++; continue; } espera(']'); return l; }
            }
            if (c == '"') return texto();
            int a = i;
            while (i < s.length() && "+-.0123456789abcdefghijklmnopqrstuvwxyzE".indexOf(s.charAt(i)) >= 0) i++;
            if (a == i) throw new IllegalArgumentException("em " + i);
            return s.substring(a, i);
        }
        String texto() {
            if (s.charAt(i++) != '"') throw new IllegalArgumentException("em " + i);
            StringBuilder o = new StringBuilder();
            while (true) {
                char c = s.charAt(i++);
                if (c == '"') return o.toString();
                if (c != '\\') { o.append(c); continue; }
                c = s.charAt(i++);
                if (c == 'u') { o.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; }
                else o.append(c == 'n' ? '\n' : c == 't' ? '\t' : c == 'r' ? '\r' : c == 'b' ? '\b' : c == 'f' ? '\f' : c);
            }
        }
    }
}
