// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.movimento;

/** De onde vem o movimento de cada jogador: do corpo na frente da câmera ({@link Jogadores}) ou de um celular na mão (app.forja.core.celular.Celulares). j vai de 0 a quantos() - 1 */
public interface Fonte {
    int quantos();
    /** O acelerômetro em g, nos eixos do KPAD do Wii U: parado e deitado na mesa, 0, -1, 0 */
    void le(int j, long nanos, float[] g);
    /** Como os sensores de um aparelho Android medem: aceleração em m/s², com a gravidade junto, e giro em rad/s; x para a direita, y para a frente, z para fora dos botões */
    void sensores(int j, long nanos, float[] m);
    /** O mesmo para a outra mão */
    void outraMao(int j, long nanos, float[] m);
}
