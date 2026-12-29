// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.dolphin

/** O que o Forja acrescenta ao motor (nativo/dolphin/Forja.cpp) */
object Motor {
    /** Os dois com / no fim. null deixa como está */
    @JvmStatic external fun pastas(texturas: String?, mods: String?)
    /** Quadros por segundo, telas por segundo, velocidade (1 é a do console) e a que daria sem esperar */
    @JvmStatic external fun mede(saida: DoubleArray)
    @JvmStatic external fun estado(): Int

    const val DESLIGADO = 0
    const val LIGANDO = 1
    const val RODANDO = 2
    const val PAUSADO = 3
}
