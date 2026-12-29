// SPDX-License-Identifier: GPL-2.0-or-later

package org.dolphinemu.dolphinemu.utils

import androidx.annotation.Keep

/** Forja: nada é enviado a ninguém. O motor pergunta por estes valores ao ligar, e recebe todos vazios */
object Analytics {
    @Keep
    @JvmStatic
    fun getValue(key: String?): String = ""
}
