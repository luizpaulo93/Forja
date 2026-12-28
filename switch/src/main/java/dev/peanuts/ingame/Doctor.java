package dev.peanuts.ingame;

/**
 * What holds the running game back, in one line, and what helps (the Peanuts tab's Right now). Plain Java, so the rule is tested on the JVM (DoctorJvmTest). The order is
 * the order of what helps: a hot device slows everything down, then the GPU, then the processor, then single long frames.
 */
public final class Doctor {
    private Doctor() {}

    public enum Finding {
        NOTHING_YET("Medindo", "Um momento, o jogo precisa desenhar primeiro."),
        HOT("Quente demais, por isso fica lento", "Um limite de quadros ou uma resolução menor esfria."),
        GPU("A GPU está no limite", "Uma resolução menor é o que mais ajuda."),
        CPU("O processador está no limite", "Um limite de quadros menor deixa mais uniforme."),
        SLOW("Mais lento que o limite", "Um limite de quadros ou uma resolução menor ajuda."),
        STUTTERS("Travadinhas curtas", "Quase sempre são shaders novos. Diminuem conforme você joga."),
        WARM("Roda bem, esquentando", "Nada a fazer por enquanto."),
        FINE("Roda bem", "Nada atrapalha.");

        public final String says, helps;
        Finding(String says, String helps) { this.says = says; this.helps = helps; }
        /** Whether a setting in Performance helps */
        public boolean act() { return this == HOT || this == GPU || this == CPU || this == SLOW; }
    }

    /**
     * thermal: GameStats.throttle's level (2 hot, 1 warm, 0 cool, -1 unknown); gpuBusy in percent, -1 unknown; onPace: the share of the last frames on pace, NaN without
     * frames; lately: stutters in the last minute
     */
    public static Finding find(int thermal, int gpuBusy, float onPace, int lately) {
        if (Float.isNaN(onPace)) return Finding.NOTHING_YET;
        boolean slow = onPace < 0.9f;
        if (thermal >= 2) return Finding.HOT;
        if (slow && gpuBusy >= 95) return Finding.GPU;
        if (slow) return gpuBusy >= 0 && gpuBusy < 85 ? Finding.CPU : Finding.SLOW;
        if (lately >= 2) return Finding.STUTTERS;
        return thermal == 1 ? Finding.WARM : Finding.FINE;
    }

    /** "2 fps more than last time" when both sessions are long enough to compare and differ; null otherwise */
    public static String against(float now, float last) {
        if (!(now > 0) || !(last > 0)) return null;
        int d = Math.round(now) - Math.round(last);
        return d == 0 ? "Tão rápido quanto da última vez" : Math.abs(d) + " fps " + (d > 0 ? "more" : "less") + " que da última vez";
    }
}
