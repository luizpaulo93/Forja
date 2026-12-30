// SPDX-License-Identifier: GPL-2.0-or-later

package org.dolphinemu.dolphinemu.ui.platform

/**
 * Enum to represent platform (eg GameCube, Wii).
 */
enum class Platform(private val value: Int) {
    GAMECUBE(0),
    TRIFORCE(1),
    WII(2),
    WIIWARE(3),
    ELF_DOL(4);

    fun toInt(): Int {
        return value
    }

    companion object {
        @JvmStatic
        fun fromInt(i: Int): Platform {
            return values()[i]
        }
    }
}
