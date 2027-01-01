package dev.peanuts.update;

import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Locale;

import javax.net.ssl.SSLException;

/**
 * Why an app update did not go on, in the player's words: what did not finish, what is left as it was, and what to do next. The raw reason is for the log
 * ({@link #detail}). Whatever it is, the installed app stays as it is. No Android classes (UpdateJvmTest).
 */
public final class Problem extends IOException {
    private static final long serialVersionUID = 1L;

    /** What the player can do about it: the page's main button */
    public enum Next {
        /** Try the same step again */ RETRY,
        /** Start the download from its beginning */ AGAIN,
        /** Get the APK from the release page in the browser */ PAGE,
        /** Android's storage settings */ STORAGE,
        /** Download although the network is metered */ ANYWAY
    }

    public enum Why {
        OFFLINE("Sem internet", "O download continua de onde parou quando a internet voltar.", Next.RETRY),
        CHECK_OFFLINE("Sem internet", "Não deu para perguntar ao GitHub se há versão nova. Conecte e procure de novo.", Next.RETRY),
        SLOW("O GitHub não respondeu", "A internet está lenta ou o GitHub está ocupado. O download continua de onde parou.", Next.RETRY),
        SECURE("Sem conexão segura", "Abra antes uma página no navegador: o Wi-Fi pode estar pedindo login. Confira também a data e a hora do aparelho.", Next.RETRY),
        HOST("Esta rede mandou o download para outro lugar", "Nada foi baixado de lá. O Wi-Fi pode estar pedindo login: abra uma página no navegador e tente de novo.", Next.RETRY),
        BUSY("O GitHub limitou os downloads desta rede", "Tente mais tarde ou use outra rede.", Next.RETRY),
        SERVER("O GitHub está com problema", "O que já foi baixado fica guardado. Tente de novo em alguns minutos.", Next.RETRY),
        GONE("Esta versão não está mais lá", "Procure atualizações de novo ou abra a página da versão.", Next.PAGE),
        LIST("Não deu para ler a resposta", "Esta rede pode ter respondido no lugar do GitHub, como um login de Wi-Fi. Abra uma página no navegador e procure de novo.", Next.RETRY),
        METERED("Esta rede pode cobrar", "Nada do download se perdeu. Conecte ao Wi-Fi e continue, ou baixe agora.", Next.ANYWAY),
        NO_SPACE("Falta espaço", "Libere espaço e continue.", Next.STORAGE),
        NOT_WRITTEN("Não deu para guardar o download", "Se acontecer de novo, reinicie o aparelho.", Next.RETRY),
        MISMATCH("O download veio com defeito", "Não é o arquivo que a versão lista, então foi apagado e não foi instalado.", Next.AGAIN),
        NO_CHECKSUM("Não dá para conferir esta versão", "Ela não traz o código de conferência, então o app não instala. Baixe pela página da versão.", Next.PAGE),
        TOO_BIG("Esta versão é grande demais", "O app baixa até 1 GB. Baixe pela página da versão.", Next.PAGE),
        CANCELLED("Download parado", "O que já foi baixado fica guardado.", Next.RETRY),

        OTHER_APP("Este não é o Forja", "O arquivo é de outro app, então não foi instalado.", Next.PAGE),
        OTHER_SIGNER("Assinado por outra pessoa", "O arquivo não tem a assinatura deste app, então não foi instalado. O app, os jogos e os saves continuam como estavam.", Next.PAGE),
        OLDER("Não é uma versão mais nova", "O Android não instala uma versão antiga por cima de uma nova. O app continua como está.", Next.PAGE),
        ANDROID("Esta versão não roda aqui", "Ela precisa de um Android mais novo ou de outro aparelho. O app continua como está.", Next.PAGE),
        GAME_RUNS("Há um jogo aberto", "Instalar fecha o app. Salve no jogo, feche o jogo e instale.", Next.RETRY),
        BUILD_RUNS("Há uma montagem em andamento", "Instalar fecha o app. Espere a montagem acabar, ou pause em Montagens, e instale.", Next.RETRY),
        NOT_ALLOWED("Falta permitir a instalação", "O Android pergunta uma vez: permita que o Forja instale apps. O download fica guardado.", Next.RETRY),
        ABORTED("Não instalado", "A pergunta do Android foi fechada. O download fica guardado, e dá para instalar quando quiser.", Next.RETRY),
        BLOCKED("O Android bloqueou a instalação", "O Play Protect ou outro app de segurança impediu. O download fica guardado.", Next.PAGE),
        CONFLICT("Não combina com o app instalado", "O app, os jogos e os saves continuam como estavam. Não desinstale o app para resolver: isso pode apagar saves.", Next.PAGE),
        INVALID("O Android não conseguiu ler o arquivo", "Não foi instalado. Baixe de novo.", Next.AGAIN),
        TIMEOUT("O Android não terminou a tempo", "O download fica guardado. Tente de novo.", Next.RETRY),
        INSTALLER("Não instalado", "O Android não disse o motivo. O download fica guardado. Tente de novo ou reinicie o aparelho antes.", Next.RETRY);

        public final String title, text;
        public final Next next;
        Why(String title, String text, Next next) { this.title = title; this.text = text; this.next = next; }
    }

    public final Why why;
    /** The sentence for the player: the Why's own, with a number or a time where one is known */
    public final String text;
    /** For the log only */
    public final String detail;

    public Problem(Why why, String detail) { this(why, why.text, detail); }

    Problem(Why why, String text, String detail) {
        super(why + (detail == null || detail.isEmpty() ? "" : ": " + detail));
        this.why = why; this.text = text; this.detail = detail;
    }

    /** NO_SPACE, with how much is missing */
    static Problem space(long need, long free) {
        return new Problem(Why.NO_SPACE, "A atualização precisa de " + mb(need) + " livres, e há " + mb(free) + ". Libere " + mb(Math.max(1 << 20, need - free)) + " e continue.", need + " needed, " + free + " free");
    }

    /** BUSY, with the time GitHub allows the next request ("X-RateLimit-Reset" or "Retry-After", as Unix seconds; 0 when it did not say) */
    static Problem busy(long until, long now, String detail) {
        long min = until <= 0 ? 0 : Math.max(1, (until - now + 59) / 60);
        return min == 0 || min > 24 * 60 ? new Problem(Why.BUSY, detail)
                : new Problem(Why.BUSY, "Tente de novo em " + (min == 1 ? "um minuto" : min < 60 ? min + " minutos" : min < 90 ? "uma hora" : (min + 30) / 60 + " horas") + " ou use outra rede.", detail);
    }

    /** A network failure as a Problem; check: while asking for the list (nothing is being downloaded) */
    public static Problem of(Throwable e, boolean check) {
        if (e instanceof Problem) return (Problem) e;
        String d = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
        if (e instanceof SSLException) return new Problem(Why.SECURE, d);
        if (e instanceof SocketTimeoutException) return check ? new Problem(Why.CHECK_OFFLINE, d) : new Problem(Why.SLOW, d);
        if (e instanceof UnknownHostException || e instanceof ConnectException || e instanceof NoRouteToHostException || e instanceof SocketException || e instanceof IOException && !check)
            return new Problem(check ? Why.CHECK_OFFLINE : Why.OFFLINE, d);
        if (check) return new Problem(e instanceof IOException ? Why.CHECK_OFFLINE : Why.LIST, d);
        return new Problem(Why.NOT_WRITTEN, d);
    }

    public static String mb(long bytes) { return bytes >= 1L << 30 ? String.format(Locale.US, "%.1f GB", bytes / 1073741824.0) : Math.max(1, Math.round(bytes / 1048576.0)) + " MB"; }
}
