// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.movimento

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.util.Range
import android.util.Size
import app.forja.core.movimento.AchaCorpo
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs

/**
 * A câmera da frente, em 640 x 480 e 30 imagens por segundo, e os dois modelos que acham uma ou duas pessoas em cada uma. Tudo numa linha de execução só: enquanto uma imagem é
 * lida, as que chegam são jogadas fora, então um aparelho sem folga lê menos vezes em vez de atrasar. Nenhuma imagem sai da memória.
 */
class Olho(private val c: Context, private val pessoas: Int, private val giroDaTela: () -> Int, private val viu: (Array<AchaCorpo.Corpo>, BooleanArray, Long, AchaCorpo.Imagem) -> Unit, private val falhou: (String) -> Unit) {
    private val linha = HandlerThread("forja-camera").apply { start() }
    private val h = Handler(linha.looper)
    @Volatile private var camera: CameraDevice? = null
    private var leitor: ImageReader? = null
    private var modelos: Modelos? = null
    private var acha: AchaCorpo? = null
    private val imagem = AchaCorpo.Imagem()
    private val corpos = Array(pessoas) { AchaCorpo.Corpo() }
    private val achou = BooleanArray(pessoas)
    private var sensor = 0
    private var frente = true
    private var relogioReal = false
    private var proximaProcura = 0L
    private var contas = 0
    private var somaMs = 0f
    private var somaAtraso = 0f
    private var desde = 0L

    @Volatile private var fechado = false
    @Volatile private var trocar = false
    /** O jogador 1 vira o 2, e o 2 vira o 1 */
    fun troca() { trocar = true }
    /** O menu do jogo está aberto: as imagens passam sem ser lidas */
    @Volatile var descansa = false
    @Volatile var leituras = 0f; private set
    @Volatile var ms = 0f; private set
    /** Da imagem feita até o movimento calculado, em ms. Só quando a câmera diz a hora no relógio do aparelho */
    @Volatile var atraso = 0f; private set

    fun abre() { h.post { runCatching { comeca() }.onFailure { erro("não abriu", it) } } }

    fun fecha() {
        fechado = true
        camera?.let { d -> Thread { runCatching { d.close() } }.start() }   // já, sem esperar a leitura que estiver no meio
        h.post {
            runCatching { camera?.close() }
            runCatching { leitor?.close() }
            runCatching { modelos?.fecha() }
            camera = null; leitor = null; modelos = null
            linha.quitSafely()
        }
    }

    private fun erro(s: String, e: Throwable? = null) {
        if (fechado) return
        Log.w("Forja", "movimento: a câmera $s", e)
        falhou(s)
    }

    @SuppressLint("MissingPermission")   // CenaMovimento só chama com a permissão dada
    private fun comeca() {
        if (fechado) return
        val m = Modelos(c)
        modelos = m
        acha = AchaCorpo(m, pessoas)
        val gerente = c.getSystemService(CameraManager::class.java)
        val id = gerente.cameraIdList.minByOrNull {
            when (gerente.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING)) {
                CameraCharacteristics.LENS_FACING_FRONT -> 0
                CameraCharacteristics.LENS_FACING_EXTERNAL -> 1
                else -> 2
            }
        } ?: return erro("não existe neste aparelho")
        val q = gerente.getCameraCharacteristics(id)
        sensor = q.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
        frente = q.get(CameraCharacteristics.LENS_FACING) != CameraCharacteristics.LENS_FACING_BACK
        relogioReal = q.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE) == CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME
        val t = tamanho(q.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)?.getOutputSizes(ImageFormat.YUV_420_888))
        val fps = quadros(q.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES))
        Log.i("Forja", "movimento: câmera $id, ${t.width}x${t.height}, $fps, sensor a $sensor graus, da frente $frente, relógio do aparelho $relogioReal")
        val l = ImageReader.newInstance(t.width, t.height, ImageFormat.YUV_420_888, 2)
        leitor = l
        l.setOnImageAvailableListener({ r -> if (!fechado) runCatching { r.acquireLatestImage()?.use(::le) }.onFailure { erro("parou", it) } }, h)
        gerente.openCamera(id, object : CameraDevice.StateCallback() {
            override fun onOpened(d: CameraDevice) {
                if (fechado) { d.close(); return }
                camera = d
                runCatching { liga(d, l, fps) }.onFailure { erro("não abriu", it) }
            }
            override fun onDisconnected(d: CameraDevice) { d.close(); camera = null; erro("está em uso por outro app") }
            override fun onError(d: CameraDevice, e: Int) { d.close(); camera = null; erro("parou, erro $e") }
        }, h)
    }

    private fun liga(d: CameraDevice, l: ImageReader, fps: Range<Int>?) {
        val pedido = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
            addTarget(l.surface)
            fps?.let { set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
            set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF)
        }.build()
        d.createCaptureSession(SessionConfiguration(SessionConfiguration.SESSION_REGULAR, listOf(OutputConfiguration(l.surface)), { h.post(it) }, object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(s: CameraCaptureSession) {
                if (!fechado) runCatching { s.setRepeatingRequest(pedido, null, h) }.onFailure { erro("não abriu", it) }
            }
            override fun onConfigureFailed(s: CameraCaptureSession) = erro("não abriu")
        }))
    }

    private fun tamanho(l: Array<Size>?): Size = l?.minByOrNull { abs(it.width - 640) + abs(it.height - 480) } ?: Size(640, 480)
    /** 30 fixos, para as leituras virem em intervalos iguais. Sem isso, a faixa que chega a 30 com o mínimo mais alto */
    private fun quadros(l: Array<Range<Int>>?): Range<Int>? = l?.filter { it.upper == 30 }?.maxByOrNull { it.lower } ?: l?.filter { it.upper < 30 }?.maxByOrNull { it.upper }

    private fun le(i: Image) {
        val agora = SystemClock.elapsedRealtimeNanos()
        val a = acha ?: return
        if (descansa) { a.esquece(); desde = 0; return }
        if (trocar) { trocar = false; a.troca() }
        // sem ninguém na frente, procurar cinco vezes por segundo basta; com um jogando e o outro fora, uma vez e meia
        val n = a.seguindo()
        val procura = n < pessoas && agora >= proximaProcura
        if (procura) proximaProcura = agora + if (n == 0) 200_000_000 else 650_000_000
        else if (n == 0) return
        copia(i)
        val quantos = a.acha(imagem, corpos, achou, procura)
        val fim = SystemClock.elapsedRealtimeNanos()
        viu(corpos, achou, i.timestamp, imagem)
        contas++
        somaMs += (fim - agora) / 1e6f
        somaAtraso += (fim - i.timestamp) / 1e6f
        if (desde == 0L) { desde = agora; contas = 0; somaMs = 0f; somaAtraso = 0f }
        else if (fim - desde > 5_000_000_000 && contas > 0) {
            leituras = contas * 1e9f / (fim - desde); ms = somaMs / contas; atraso = if (relogioReal) somaAtraso / contas else 0f
            Log.i("Forja", "movimento: %.1f leituras/s, %.1f ms cada, atraso %.0f ms, %d procuras, vejo %d de %d, giro %d".format(java.util.Locale.ROOT, leituras, ms, atraso, a.procuras, quantos, pessoas, imagem.giro))
            desde = fim; contas = 0; somaMs = 0f; somaAtraso = 0f
        }
    }

    private fun copia(i: Image) {
        val (y, u, v) = i.planes
        imagem.largura = i.width; imagem.altura = i.height
        imagem.linhaY = y.rowStride; imagem.linhaUV = u.rowStride; imagem.passoUV = u.pixelStride
        imagem.y = bytes(y.buffer, imagem.y); imagem.u = bytes(u.buffer, imagem.u); imagem.v = bytes(v.buffer, imagem.v)
        val tela = giroDaTela() * 90
        imagem.giro = if (frente) (sensor + tela) % 360 else (sensor - tela + 360) % 360
    }
    private fun bytes(b: ByteBuffer, antes: ByteArray?): ByteArray {
        val r = if (antes != null && antes.size >= b.remaining()) antes else ByteArray(b.remaining())
        b.get(r, 0, b.remaining())
        return r
    }

    /** Os dois modelos do BlazePose no TensorFlow Lite, em dois núcleos do processador. A placa de vídeo fica toda para o jogo */
    private class Modelos(c: Context) : AchaCorpo.Modelos {
        private val procura = abre(c, "procura.tflite")
        private val pontos = abre(c, "pontos.tflite")
        private val caixas = saida(AchaCorpo.CAIXAS * 12)
        private val notas = saida(AchaCorpo.CAIXAS)
        private val pts = saida(195)
        private val mundo = saida(117)
        private val certeza = saida(1)
        private val saidasProcura = mapOf<Int, Any>(onde(procura, AchaCorpo.CAIXAS * 12) to caixas, onde(procura, AchaCorpo.CAIXAS) to notas)
        private val saidasPontos = mapOf<Int, Any>(onde(pontos, 195) to pts, onde(pontos, 117) to mundo, onde(pontos, 1) to certeza)

        private fun abre(c: Context, nome: String): Interpreter {
            val b = c.assets.open("movimento/$nome").use { it.readBytes() }
            return Interpreter(ByteBuffer.allocateDirect(b.size).order(ByteOrder.nativeOrder()).apply { put(b); rewind() }, Interpreter.Options().setNumThreads(2))
        }
        private fun saida(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        /** Cada saída tem um tamanho que nenhuma outra tem */
        private fun onde(m: Interpreter, n: Int) = (0 until m.outputTensorCount).first { m.getOutputTensor(it).numElements() == n }

        override fun procura(entrada: ByteBuffer, cs: FloatArray, ns: FloatArray) {
            caixas.rewind(); notas.rewind(); entrada.rewind()
            procura.runForMultipleInputsOutputs(arrayOf<Any>(entrada), saidasProcura)
            caixas.rewind(); caixas.get(cs)
            notas.rewind(); notas.get(ns)
        }

        override fun pontos(entrada: ByteBuffer, ps: FloatArray, m: FloatArray): Float {
            pts.rewind(); mundo.rewind(); certeza.rewind(); entrada.rewind()
            pontos.runForMultipleInputsOutputs(arrayOf<Any>(entrada), saidasPontos)
            pts.rewind(); pts.get(ps)
            mundo.rewind(); mundo.get(m)
            return certeza.get(0)
        }

        fun fecha() { procura.close(); pontos.close() }
    }
}
