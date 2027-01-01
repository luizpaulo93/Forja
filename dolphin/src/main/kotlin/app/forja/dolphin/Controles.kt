// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.dolphin

import android.util.Log
import android.view.InputDevice
import app.forja.core.Pastas.Console
import app.forja.core.controle.Controles as Ordem
import app.forja.core.movimento.JogosDeMovimento
import app.forja.tela.Dolphin
import org.dolphinemu.dolphinemu.DolphinApplication
import org.dolphinemu.dolphinemu.features.input.model.ControllerInterface
import org.dolphinemu.dolphinemu.features.input.model.MappingCommon
import org.dolphinemu.dolphinemu.features.input.model.controlleremu.EmulatedController
import org.dolphinemu.dolphinemu.features.settings.model.NativeConfig
import org.dolphinemu.dolphinemu.overlay.InputOverlay
import java.io.File

/**
 * Os botões. Cada controle ligado ao aparelho entra sozinho, na mesma ordem dos outros consoles (core.controle.Controles), com os botões no lugar de costume e o giroscópio dele, se tiver.
 * O que a pessoa troca nas telas do motor fica guardado só para o jogo, ou para todos quando não há jogo aberto, e daí em diante vale no lugar do automático.
 * O arquivo de controles do motor é refeito daqui a cada abertura, então nada passa de um jogo para outro.
 */
object Controles {
    private const val APARELHO = "Android/0/Device Sensors"
    private val DIRECOES = listOf("Up", "Down", "Left", "Right")

    class Pad(val nome: String, val entradas: Set<String>, val saidas: Set<String>, val aparelho: InputDevice?) {
        val giro get() = "Gyro Pitch Up" in entradas && "Accel Up" in entradas
        /** Os que existirem neste controle, juntos: qualquer um deles vale */
        fun usa(vararg n: String) = n.filter { it in entradas }.joinToString(" | ") { "`$it`" }
        private val direitoZ get() = "Axis 11-" in entradas && "Axis 14-" in entradas
        fun esquerdo(i: Int) = usa(arrayOf("Axis 1-", "Axis 1+", "Axis 0-", "Axis 0+")[i])
        fun direito(i: Int) = usa((if (direitoZ) arrayOf("Axis 14-", "Axis 14+", "Axis 11-", "Axis 11+") else arrayOf("Axis 13-", "Axis 13+", "Axis 12-", "Axis 12+"))[i])
        fun cruz(i: Int) = usa(DIRECOES[i], arrayOf("Axis 16-", "Axis 16+", "Axis 15-", "Axis 15+")[i])
        private val gatilho = "Axis 23+" in entradas || "Axis 17+" in entradas
        fun l2() = if (gatilho) usa("Axis 23+", "Axis 17+") else usa("Button L2")
        fun r2() = if (gatilho) usa("Axis 22+", "Axis 18+") else usa("Button R2")
        /** O gatilho como botão */
        fun l2Botao() = "($l2x > 0.4)"
        fun r2Botao() = "($r2x > 0.4)"
        private val l2x get() = "(" + l2().ifEmpty { "0" } + ")"
        private val r2x get() = "(" + r2().ifEmpty { "0" } + ")"
    }

    fun pads(): List<Pad> = ControllerInterface.getAllDeviceStrings().filter { it.startsWith("Android/") && it != APARELHO }.mapNotNull { q ->
        runCatching {
            val d = ControllerInterface.getDevice(q) ?: return@runCatching null
            Pad(q, d.getInputs().mapTo(HashSet()) { it.getName() }, d.getOutputs().mapTo(HashSet()) { it.getName() }, aparelho(q))
        }.getOrNull()
    }.filter { "Button A" in it.entradas && "Axis 0-" in it.entradas }

    /** O motor chama cada controle de Android/número/nome, e o número é o que o Android dá ao controle, quando dá */
    private fun aparelho(q: String): InputDevice? {
        val (n, nome) = q.removePrefix("Android/").split("/", limit = 2).let { (it[0].toIntOrNull() ?: 0) to it.getOrElse(1) { "" } }
        val l = InputDevice.getDeviceIds().toList().mapNotNull { InputDevice.getDevice(it) }.filter { it.name == nome }.sortedBy { it.id }
        return l.firstOrNull { it.controllerNumber == n } ?: l.singleOrNull() ?: l.getOrNull(n)
    }

    /** Um lugar por jogador: vazio no de um controle que caiu, que volta para ele quando ligar de novo */
    fun jogadores(): List<Pad?> {
        if (!Ordem.comecou()) Ordem.comeca(DolphinApplication.getAppContext(), 4)
        val l = arrayOfNulls<Pad>(4)
        for (id in InputDevice.getDeviceIds().sorted()) Ordem.entrou(id)
        val ps = pads().sortedBy { it.aparelho?.id ?: Int.MAX_VALUE }
        for (p in ps) { val v = p.aparelho?.let { Ordem.vaga(it.id) } ?: -1; if (v in 0..3 && l[v] == null) l[v] = p }
        for (p in ps) if (p !in l) { val v = l.indexOfFirst { it == null }; if (v >= 0 && p.aparelho == null) l[v] = p }
        return l.asList()
    }

    // ---- O tipo do controle do Wii ----

    /** Jogos que se jogam com o Wii Remote deitado: New Super Mario Bros., Donkey Kong Country Returns, Kirby, Wario Land, Excite Truck e parecidos */
    private val DEITADO = setOf("SMN", "SF8", "SUK", "RK5", "RWL", "REX", "RXB", "R8P")

    /** O Nunchuk ligado ou tirado com o jogo aberto, para o jogo que pede uma coisa numa parte e outra em outra. null: como o jogo começou */
    @Volatile private var trocado: Boolean? = null
    var nome = ""

    fun tipo(): String {
        val t = escolhido()
        return if (t != "nunchuk" && t != "remoto") t else when (trocado) { null -> t; true -> "nunchuk"; false -> "remoto" }
    }

    /** O Wii Remote do primeiro jogador está com o Nunchuk. null: o controle deste jogo é outro */
    fun nunchuk(): Boolean? {
        if (SoDoJogo.console != Console.WII) return null
        Movimento.escolha?.let { return trocado ?: it.nunchuk }
        return when (tipo()) { "nunchuk" -> true; "remoto" -> false; else -> null }
    }
    fun esqueceTroca() { trocado = null }
    fun trocaNunchuk() { trocado = !(nunchuk() ?: return); aplica() }

    private fun escolhido(): String {
        val v = Preparo.valor(Dolphin.CONTROLE)
        if (v != "auto") return v
        if (JogosDeMovimento.semNunchuk(SoDoJogo.chave, nome)) return "remoto"
        val k = SoDoJogo.chave?.take(3)?.uppercase() ?: return "nunchuk"
        // os jogos de consoles antigos baixados no Wii usam o controle deitado ou o Classic; os de WiiWare, quase sempre deitado
        return when { k in DEITADO || k[0] in "WX" -> "lado"; k[0] in "CEFJLMNPQ" -> "classico"; else -> "nunchuk" }
    }

    // ---- Os textos que o motor lê ----

    private fun MutableList<String>.poe(k: String, v: String) { if (v.isNotEmpty() && v != "()") add("$k = $v") }

    private fun gc(p: Pad?): String = buildList {
        add("[Profile]")
        add("Device = ${p?.nome ?: APARELHO}")
        if (p == null) { poe("Rumble/Motor", "`Motor 0`"); return@buildList }
        poe("Buttons/A", p.usa("Button A"))
        poe("Buttons/B", p.usa("Button X"))
        poe("Buttons/X", p.usa("Button B"))
        poe("Buttons/Y", p.usa("Button Y"))
        poe("Buttons/Z", p.usa("Button R1", "Button L1"))
        poe("Buttons/Start", p.usa("Start"))
        for (i in 0..3) {
            poe("Main Stick/${DIRECOES[i]}", p.esquerdo(i))
            poe("C-Stick/${DIRECOES[i]}", p.direito(i))
            poe("D-Pad/${DIRECOES[i]}", p.cruz(i))
        }
        poe("Triggers/L", p.l2()); poe("Triggers/R", p.r2())
        poe("Triggers/L-Analog", p.l2()); poe("Triggers/R-Analog", p.r2())
        if ("Motor 0" in p.saidas) poe("Rumble/Motor", "`Motor 0`")
    }.joinToString("\n", postfix = "\n")

    /** O aparelho separa os gestos da gravidade */
    private fun temGestos() = runCatching { ControllerInterface.getDevice(APARELHO)?.getInputs()?.any { it.getName() == "Linear Acceleration Up" } }.getOrNull() == true

    /** celular: de 1 a 4, o jogador cujo celular é este Wii Remote; 0, nenhum */
    private fun wii(p: Pad?, tipo: String, primeiro: Boolean, celular: Int = 0): String = buildList {
        add("[Profile]")
        add("Device = ${p?.nome ?: APARELHO}")
        // o movimento: do controle quando ele tem giroscópio, senão do aparelho, que só pode ser de um jogador
        val onde = if (celular > 0) null else when (Preparo.valor(Dolphin.MOVIMENTO)) {
            "nao" -> null
            "aparelho" -> if (primeiro) APARELHO else null
            "controle" -> p?.nome
            else -> if (p?.giro == true) p.nome else if (primeiro) APARELHO else null
        }
        if (onde != null) {
            // com o dedo no ponteiro, o aparelho fica em pé ou no colo, e a inclinação dele faria o jogo achar o Wii Remote torto e girar ou perder a mira: valem só os
            // gestos, sobre um Wii Remote nivelado. Quem escolhe Mexer o aparelho fica com a inclinação
            val nivelado = onde == APARELHO && tipo != "lado" && Preparo.valor(Dolphin.MOVIMENTO) == "auto" && Preparo.valor(Dolphin.PONTEIRO) in listOf("1", "2") && temGestos()
            for (d in listOf("Up", "Down", "Left", "Right", "Forward", "Backward"))
                poe("IMUAccelerometer/$d", if (!nivelado) "`$onde:Accel $d`" else "`$onde:Linear Acceleration $d`" + if (d == "Up") " + 9.81" else "")
            for (d in listOf("Pitch Up", "Pitch Down", "Roll Left", "Roll Right", "Yaw Left", "Yaw Right")) poe("IMUGyroscope/$d", "`$onde:Gyro $d`")
        }
        if (celular > 0) {
            for (d in listOf("Up", "Down", "Left", "Right", "Forward", "Backward")) {
                poe("IMUAccelerometer/$d", "`$APARELHO:Cam$celular Accel $d`")
                if (tipo == "nunchuk") poe("Nunchuk/IMUAccelerometer/$d", "`$APARELHO:Cam$celular Nunchuk $d`")
            }
            for (d in listOf("Pitch Up", "Pitch Down", "Roll Left", "Roll Right", "Yaw Left", "Yaw Right")) poe("IMUGyroscope/$d", "`$APARELHO:Cam$celular Gyro $d`")
            if (Movimento.celular(celular - 1)) {
                add("IRPassthrough/Enabled = True")
                for ((d, q) in listOf("Object 1 X", "Object 1 Y", "Object 1 Size", "Object 2 X", "Object 2 Y", "Object 2 Size") zip Movimento.PONTOS) poe("IRPassthrough/$d", "`$APARELHO:Cam$celular $q`")
            }
            add("IMUGyroscope/Calibration Period = 0")   // o Android já acerta o giro do celular
        }
        val giro = Preparo.valor(Dolphin.PONTEIRO) == "giro" && onde != null
        add("IMUIR/Enabled = " + if (giro) "True" else "False")
        if (tipo == "lado") add("Options/Sideways Wiimote = True")
        when (tipo) { "nunchuk" -> add("Extension = Nunchuk"); "classico" -> add("Extension = Classic") }
        if (p == null) { poe("Rumble/Motor", "`Motor 0`"); return@buildList }
        if ("Motor 0" in p.saidas) poe("Rumble/Motor", "`Motor 0`")
        if (giro) poe("IMUIR/Recenter", p.usa("Button R3"))
        val menos = p.usa("Back"); val mais = p.usa("Start"); val casa = p.usa("Mode", "Button L3")
        if (tipo == "classico") {
            for (b in listOf("A" to "Button B", "B" to "Button A", "X" to "Button Y", "Y" to "Button X", "ZL" to "Button L1", "ZR" to "Button R1")) poe("Classic/Buttons/${b.first}", p.usa(b.second))
            poe("Classic/Buttons/-", menos); poe("Classic/Buttons/+", mais); poe("Classic/Buttons/Home", casa)
            for (i in 0..3) { poe("Classic/Left Stick/${DIRECOES[i]}", p.esquerdo(i)); poe("Classic/Right Stick/${DIRECOES[i]}", p.direito(i)); poe("Classic/D-Pad/${DIRECOES[i]}", p.cruz(i)) }
            poe("Classic/Triggers/L", p.l2()); poe("Classic/Triggers/R", p.r2()); poe("Classic/Triggers/L-Analog", p.l2()); poe("Classic/Triggers/R-Analog", p.r2())
            return@buildList
        }
        poe("Buttons/-", menos); poe("Buttons/+", mais); poe("Buttons/Home", casa)
        for (e in listOf("X", "Y", "Z")) poe("Shake/$e", p.usa("Button R1"))
        if (tipo == "lado") {
            poe("Buttons/2", p.usa("Button A")); poe("Buttons/1", p.usa("Button X")); poe("Buttons/A", p.usa("Button B")); poe("Buttons/B", p.usa("Button Y", "Button L1"))
            for (i in 0..3) poe("D-Pad/${DIRECOES[i]}", listOf(p.cruz(i), "(" + p.esquerdo(i) + " > 0.5)").filter { it.isNotEmpty() }.joinToString(" | "))
            return@buildList
        }
        poe("Buttons/A", p.usa("Button A")); poe("Buttons/B", p.r2Botao()); poe("Buttons/1", p.usa("Button X")); poe("Buttons/2", p.usa("Button Y"))
        for (i in 0..3) { poe("D-Pad/${DIRECOES[i]}", p.cruz(i)); if (!giro) poe("IR/${DIRECOES[i]}", p.direito(i)) }
        if (tipo == "nunchuk") {
            poe("Nunchuk/Buttons/C", p.usa("Button L1", "Button B")); poe("Nunchuk/Buttons/Z", p.l2Botao())
            for (i in 0..3) poe("Nunchuk/Stick/${DIRECOES[i]}", p.esquerdo(i))
            for (e in listOf("X", "Y", "Z")) poe("Nunchuk/Shake/$e", p.usa("Button R3"))
        } else for (i in 0..3) {
            // no celular, com o Wii Remote sozinho, o direcional esquerdo também anda nos menus
            if (celular > 0) { removeAll { it.startsWith("D-Pad/${DIRECOES[i]} ") }; poe("D-Pad/${DIRECOES[i]}", listOf(p.cruz(i), "(" + p.esquerdo(i) + " > 0.5)").filter { it.isNotEmpty() }.joinToString(" | ")) }
            else if (p.cruz(i).isEmpty()) poe("D-Pad/${DIRECOES[i]}", p.esquerdo(i))
        }
    }.joinToString("\n", postfix = "\n")

    // ---- Pôr e guardar ----

    private class Um(val nome: String, val c: EmulatedController, val auto: String)
    private var postos: List<Pair<Um, String>> = emptyList()

    private val base get() = File(DolphinApplication.getAppContext().filesDir, "dolphin-controles")
    private fun daPessoa(nome: String): File? {
        val j = SoDoJogo.chave
        return listOfNotNull(j?.let { File(base, "$it/$nome.ini") }, File(base, "todos/$nome.ini")).firstOrNull { it.isFile }
    }
    private fun retrato(c: EmulatedController): String {
        val f = File(base, "agora.ini")
        base.mkdirs(); f.delete()
        c.saveProfile(f.path)
        return runCatching { f.readText() }.getOrDefault("")
    }

    /** Quantos controles de verdade há agora */
    var quantos = 0
        private set
    /** Quem é cada jogador agora */
    var quem: List<String?> = emptyList()
        private set

    @Synchronized
    fun aplica() {
        val ps = jogadores()
        quantos = ps.count { it != null }
        quem = ps.map { it?.nome }
        val noWii = SoDoJogo.console == Console.WII
        val tipo = if (noWii) tipo() else "gc"
        val l = ArrayList<Um>()
        // quem joga com o celular vem primeiro, e cada controle de verdade é o jogador seguinte, ou empresta os botões a ele
        val cel = Movimento.escolha
        val comCelular = cel?.pessoas ?: 0
        fun pad(i: Int) = ps.getOrNull(if (comCelular > 0 && !cel!!.ajuda) i - comCelular else i)
        for (i in 0..3) l += Um("gc$i", EmulatedController.getGcPad(i), gc(if (noWii) ps.getOrNull(i) else pad(i)))
        if (noWii) for (i in 0..3) l += if (i < comCelular) {
            // "camera" fica nos nomes: são os dos ajustes que a pessoa já guardou
            val t = if (trocado ?: cel!!.nunchuk) "nunchuk" else "camera"
            Um("wii$i-$t-camera", EmulatedController.getWiimote(i), wii(pad(i), t, false, i + 1))
        } else if (comCelular > 0) Um("wii$i-$tipo", EmulatedController.getWiimote(i), wii(pad(i), tipo, false)) else Um("wii$i-$tipo", EmulatedController.getWiimote(i), wii(ps.getOrNull(i), tipo, i == 0))
        val f = File(base, "auto.ini")
        base.mkdirs()
        postos = l.map { u ->
            val meu = daPessoa(u.nome)
            // o que a pessoa mudou vale para os botões; o aparelho é sempre o do jogador de agora
            val dono = u.auto.lineSequence().firstOrNull { it.startsWith("Device = ") }
            f.writeText(if (meu == null) u.auto else meu.readText().let { t -> if (dono == null || dono.endsWith(APARELHO)) t else t.replaceFirst(Regex("(?m)^Device = Android/(?!0/Device Sensors).*$"), Regex.escapeReplacement(dono)) })
            u.c.loadProfile(f.path)
            u to retrato(u.c)
        }
        f.delete()
        MappingCommon.save()      // o motor lê estes arquivos de novo quando o jogo liga
        val agora = NativeConfig.LAYER_CURRENT
        for (i in 1..3) {
            if (((noWii && tipo == "gc") || i >= comCelular) && pad(i) == null) continue
            if (!noWii || tipo == "gc") { if (NativeConfig.getInt(NativeConfig.LAYER_ACTIVE, "Dolphin", "Core", "SIDevice$i", 0) == 0) NativeConfig.setInt(agora, "Dolphin", "Core", "SIDevice$i", 6) }
            else if (NativeConfig.getInt(NativeConfig.LAYER_ACTIVE, "WiimoteNew", "Wiimote${i + 1}", "Source", 0) == 0) NativeConfig.setInt(agora, "WiimoteNew", "Wiimote${i + 1}", "Source", 1)
        }
        NativeConfig.setInt(agora, "Dolphin", "Android", "OverlayGCController", 0)
        NativeConfig.setInt(agora, "Dolphin", "Android", "OverlayWiiController", if (tipo == "gc") 0 else 4)
        val toque = when (Preparo.valor(Dolphin.TOQUE)) { "sim" -> true; "nao" -> false; else -> quantos == 0 || cel != null }
        InputOverlay.aoToque = cel != null && Preparo.valor(Dolphin.TOQUE) == "auto"
        NativeConfig.setBoolean(agora, "Dolphin", "Android", "ShowInputOverlay", toque)
        Log.i("Forja", "dolphin: controles ${ps.map { it?.nome }}, $tipo, botões na tela $toque")
    }

    /** O que a pessoa mudou nas telas de botões desde que o automático foi posto */
    @Synchronized
    fun guarda() {
        val d = File(base, SoDoJogo.chave ?: "todos")
        postos = postos.map { (u, antes) ->
            val agora = retrato(u.c)
            if (agora != antes) runCatching { d.mkdirs(); File(d, "${u.nome}.ini").writeText(agora) }.onFailure { Log.w("Forja", "dolphin: controles", it) }
            u to agora
        }
        MappingCommon.save()
    }
}
