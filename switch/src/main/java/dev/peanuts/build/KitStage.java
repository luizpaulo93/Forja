package dev.peanuts.build;

/**
 * How far a build kit was tried on Android with one version of its game: the kit says it for each (kit.toml's status), and the feed passes it on. Not what a
 * kit is allowed to do: that is its signature.
 */
public enum KitStage {
    VERIFIED("Testado", "O jogo foi montado com este kit e jogado no Android."),
    SUPPORTED("Jogado", "O jogo foi jogado no Android, mas por pouco tempo ou antes de ter este kit."),
    EXPERIMENTAL("Experimental", "O jogo abre no Android. Ninguém jogou além disso ainda."),
    UNTESTED("Não testado", "Ainda não há notícia de alguém ter rodado no Android."),
    BROKEN("Não roda", "O jogo foi testado no Android e ainda não roda.");   // of one GPU and driver (KitRun), and of a game version when every report says so

    /** The word a player reads, and what it means */
    public final String word, words;

    KitStage(String word, String words) { this.word = word; this.words = words; }

    /** A word this app does not know, from a later kit, promises nothing */
    static KitStage of(String status) {
        for (KitStage s : values()) if (s.name().equalsIgnoreCase(status)) return s;
        return UNTESTED;
    }

    /** Too little was tried to put it in place without a question */
    public boolean asks() { return this == EXPERIMENTAL || this == UNTESTED || this == BROKEN; }
}
