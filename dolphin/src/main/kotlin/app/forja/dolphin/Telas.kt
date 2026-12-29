// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.dolphin

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import app.forja.core.Contrato
import app.forja.core.Pastas.Console
import org.dolphinemu.dolphinemu.features.cheats.ui.CheatsActivity
import org.dolphinemu.dolphinemu.features.riivolution.ui.RiivolutionBootActivity
import org.dolphinemu.dolphinemu.features.settings.ui.MenuTag
import org.dolphinemu.dolphinemu.features.settings.ui.SettingsActivity
import kotlin.system.exitProcess

/** As telas do próprio motor, abertas da biblioteca com o jogo fechado. O processo acaba junto com elas, para o jogo sempre abrir num limpo */

private fun Activity.prepara(): Boolean {
    if (Iniciador.erro != null) {
        Toast.makeText(this, "O motor do Wii e do GameCube não abriu neste aparelho: ${Iniciador.erro}", Toast.LENGTH_LONG).show()
        return false
    }
    SoDoJogo.escolhe(if (intent.getStringExtra(Contrato.CONSOLE) == Console.GAMECUBE.name) Console.GAMECUBE else Console.WII, intent.getStringExtra(Contrato.SERIAL))
    Preparo.leva()
    Controles.aplica()
    return true
}
private fun Activity.acaba() { window.decorView.postDelayed({ exitProcess(0) }, 400) }

/** Todos os ajustes: de todos os jogos ou, com um jogo, só dele */
class AjustesDolphin : SettingsActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val ok = prepara()
        intent.putExtra(ARG_MENU_TAG, MenuTag.SETTINGS).putExtra(ARG_IS_WII, SoDoJogo.console == Console.WII)
        super.onCreate(null)
        if (!ok) finish()
    }
    override fun onDestroy() { super.onDestroy(); if (isFinishing) acaba() }
}

/** Trapaças e correções de um jogo */
class CodigosDolphin : CheatsActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val ok = prepara()
        val k = intent.getStringExtra(Contrato.SERIAL)
        intent.putExtra(ARG_GAME_ID, k).putExtra(ARG_GAMETDB_ID, k).putExtra(ARG_REVISION, intent.getIntExtra(Contrato.REVISAO, 0)).putExtra(ARG_IS_WII, SoDoJogo.console == Console.WII)
        super.onCreate(null)
        intent.getStringExtra(Contrato.NOME)?.let { title = it }
        if (!ok) finish()
    }
    override fun onDestroy() { super.onDestroy(); if (isFinishing) acaba() }
}

/** O que ligar num mod ou numa tradução com riivolution */
class ModsDolphin : RiivolutionBootActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val ok = prepara()
        Motor.pastas(null, intent.getStringExtra(Contrato.MODS) + "/")
        intent.putExtra("game_id", intent.getStringExtra(Contrato.SERIAL)).putExtra("revision", intent.getIntExtra(Contrato.REVISAO, 0)).putExtra("disc_number", intent.getIntExtra(Contrato.DISCO, 0))
            .putExtra("forja.mods", intent.getStringExtra(Contrato.NOME))
        super.onCreate(null)
        if (!ok) finish()
    }
    override fun onDestroy() { super.onDestroy(); if (isFinishing) acaba() }
}
