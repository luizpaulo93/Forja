package dev.peanuts.mods;

import java.util.Locale;

/**
 * Why a cheat does not run on a build its file has no code for (MncfBuild's reasons: Mistel's spec, Appendix B, and Peanuts' own runtime: and own-only), in
 * the player's words for the page and the in-game tab: what stops it here, in a sentence, without the format's terms (UI-RULES.md 5). The reason itself goes to
 * the log. No Android classes: CheatLoaderJvmTest reads them.
 */
public final class MncfWords {
    private MncfWords() {}

    /** The reason a player keeps a cheat to the version its file is for (CheatSources.ownOnly); "own-only:&lt;that version&gt;" names it */
    public static final String OWN_ONLY = "own-only";

    /** Why a cheat does not run here */
    public static String reason(String reason) {
        String r = reason == null ? "" : reason, token = r.contains(":") ? r.substring(0, r.indexOf(':')) : r, detail = r.contains(":") ? r.substring(r.indexOf(':') + 1) : "";
        switch (token) {
            case OWN_ONLY: return "Você deixou só na versão para que foi feita" + (detail.isEmpty() ? "" : ", " + detail) + ".";
            case "pattern-not-found": return "O lugar dela não foi achado nesta versão do jogo.";
            case "pattern-ambiguous": return "O lugar dela foi achado mais de uma vez nesta versão do jogo, então não dá para saber qual é.";
            case "expect-mismatch": return "Há outro código no lugar dela nesta versão do jogo.";
            case "build-unknown": return "Foi feita só para a versão do arquivo: o lugar dela não pode ser achado em outra.";
            case "outside": return "O lugar dela fica fora do jogo.";
            case "module-unknown": return "Muda uma parte do jogo que esta versão não tem.";
            case "region-unknown": return "Escreve numa parte da memória do jogo que o app não conhece.";
            case "invalid": return "Não faz nada: não tem mudança nenhuma.";
            case "runtime": return runtime(detail);
            default: return "Não consegue rodar nesta versão do jogo.";
        }
    }

    /** The runtime's reasons: runtime:rewritten (section 11.3), and Peanuts' own (MncfBuild.runtimeReason) */
    static String runtime(String why) {
        switch (why.toLowerCase(Locale.ROOT)) {
            case "rewritten": return "O app reescreveu esta parte do código do jogo na montagem, então a trapaça não consegue mudar.";
            case "module": return "Muda uma parte do jogo fora do código principal, o que o app ainda não faz.";
            case "region": return "Escreve numa parte da memória do jogo que o app ainda não alcança.";
            case "address": return "Escreve num endereço fixo, que o Switch não tem.";
            case "too-long": return "O código dela é maior do que o app consegue rodar.";
            default: return "Não consegue rodar nesta versão do jogo.";
        }
    }
}
