// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.movimento

import android.content.Context
import app.forja.core.movimento.AchaCorpo
import org.tensorflow.lite.Delegate
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.GpuDelegate
import org.tensorflow.lite.gpu.GpuDelegateFactory
import org.tensorflow.lite.nnapi.NnApiDelegate
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** Onde o modelo que lê o corpo pode rodar */
enum class Lugar(val nome: String) { PROCESSADOR("processador"), PLACA("placa de vídeo"), CHIP("chip de IA") }

/**
 * Os dois modelos do BlazePose no TensorFlow Lite. O que acha a pessoa roda poucas vezes, sempre em dois núcleos do processador. O que lê os pontos do corpo roda em toda
 * imagem, no [lugar] mais rápido deste aparelho ([Medida] descobre qual). A placa de vídeo só aceita ser usada na linha de execução que a abriu.
 */
class Modelos(c: Context, val lugar: Lugar) : AchaCorpo.Modelos {
    private var ajuda: Delegate? = null
    private val procura = abre(c, "procura.tflite", Lugar.PROCESSADOR)
    // se o que ficou guardado não serve, sem ele
    private val pontos = try { try { abre(c, "pontos.tflite", lugar) } catch (e: Exception) { if (lugar == Lugar.PROCESSADOR) throw e; fechaAjuda(); abre(c, "pontos.tflite", lugar, false) } } catch (e: Throwable) { procura.close(); fechaAjuda(); throw e }
    private val caixas = saida(AchaCorpo.CAIXAS * 12)
    private val notas = saida(AchaCorpo.CAIXAS)
    private val pts = saida(195)
    private val mundo = saida(117)
    private val certeza = saida(1)
    private val saidasProcura = mapOf<Int, Any>(onde(procura, AchaCorpo.CAIXAS * 12) to caixas, onde(procura, AchaCorpo.CAIXAS) to notas)
    private val saidasPontos = mapOf<Int, Any>(onde(pontos, 195) to pts, onde(pontos, 117) to mundo, onde(pontos, 1) to certeza)
    /** Quanto tempo os modelos levaram ao todo, em ns: quem lê zera */
    var tempo = 0L

    private fun abre(c: Context, nome: String, l: Lugar, comGuarda: Boolean = true): Interpreter {
        val b = c.assets.open("movimento/$nome").use { it.readBytes() }
        val o = Interpreter.Options().setNumThreads(2)
        // o que cada um prepara fica guardado, e da segunda vez em diante a câmera abre logo
        val guarda = File(c.codeCacheDir, "movimento").apply { mkdirs() }.path
        ajuda = when (l) {
            Lugar.PROCESSADOR -> null
            Lugar.PLACA -> GpuDelegate(GpuDelegateFactory.Options().setPrecisionLossAllowed(true).setInferencePreference(GpuDelegateFactory.Options.INFERENCE_PREFERENCE_SUSTAINED_SPEED).apply { if (comGuarda) setSerializationParams(guarda, "forja-$nome-${b.size}") })
            Lugar.CHIP -> NnApiDelegate(NnApiDelegate.Options().setAllowFp16(true).setUseNnapiCpu(false).setExecutionPreference(NnApiDelegate.Options.EXECUTION_PREFERENCE_SUSTAINED_SPEED).apply { if (comGuarda) setCacheDir(guarda).setModelToken("forja-$nome-${b.size}") })
        }
        ajuda?.let { o.addDelegate(it) }
        return Interpreter(ByteBuffer.allocateDirect(b.size).order(ByteOrder.nativeOrder()).apply { put(b); rewind() }, o)
    }
    private fun saida(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    /** Cada saída tem um tamanho que nenhuma outra tem */
    private fun onde(m: Interpreter, n: Int) = (0 until m.outputTensorCount).first { m.getOutputTensor(it).numElements() == n }

    override fun procura(entrada: ByteBuffer, cs: FloatArray, ns: FloatArray) {
        val de = System.nanoTime()
        caixas.rewind(); notas.rewind(); entrada.rewind()
        procura.runForMultipleInputsOutputs(arrayOf<Any>(entrada), saidasProcura)
        caixas.rewind(); caixas.get(cs)
        notas.rewind(); notas.get(ns)
        tempo += System.nanoTime() - de
    }

    override fun pontos(entrada: ByteBuffer, ps: FloatArray, m: FloatArray): Float {
        val de = System.nanoTime()
        pts.rewind(); mundo.rewind(); certeza.rewind(); entrada.rewind()
        pontos.runForMultipleInputsOutputs(arrayOf<Any>(entrada), saidasPontos)
        pts.rewind(); pts.get(ps)
        mundo.rewind(); mundo.get(m)
        tempo += System.nanoTime() - de
        return certeza.get(0)
    }

    private fun fechaAjuda() { runCatching { (ajuda as? AutoCloseable)?.close() }; ajuda = null }
    fun fecha() { procura.close(); pontos.close(); fechaAjuda() }
}
