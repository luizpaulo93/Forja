// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.movimento;

import java.util.regex.Pattern;

/** Os jogos em que a câmera pode fazer o papel do controle. A opção só aparece neles. Por enquanto, os Just Dance de Wii U, que leem só o acelerômetro do Wii Remote */
public final class JogosDeMovimento {
    private JogosDeMovimento() {}
    /** O nome vem do próprio jogo e muda com a região e a edição; o japonês com os personagens do Yo-kai Watch também é um Just Dance */
    private static final Pattern WIIU = Pattern.compile("just\\s*dance|妖怪ウォッチ\\s*ダンス", Pattern.CASE_INSENSITIVE);

    public static boolean wiiu(String nome) { return nome != null && WIIU.matcher(nome).find(); }
}
