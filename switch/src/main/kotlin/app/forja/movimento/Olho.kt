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
import android.os.PerformanceHintManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.util.Range
import android.util.Size
import app.forja.core.movimento.AchaCorpo
import org.tensorflow.lite.Interpreter
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs

/**
 * A câmera da frente, em 640 x 480, a 60 imagens por segundo quando ela consegue e a 30 quando não, e os dois modelos que acham uma ou duas pessoas em cada uma. Tudo numa linha de execução só: enquanto uma imagem é
 * lida, as que chegam são jogadas fora, então um aparelho sem folga lê menos vezes em vez de atrasar. Nenhuma imagem sai da memória.
 */
class Olho(private val c: Context, private val pessoas: Int, private val giroDaTela: () -> Int, private val viu: (Array<AchaCorpo.Corpo>, BooleanArray, Long, AchaCorpo.Imagem) -> Unit, private val falhou: (String) -> Unit) {
    // na frente das tarefas comuns do aparelho: com o jogo ocupando os núcleos, a leitura esperaria a vez dela. As linhas dos modelos nascem desta e herdam isso
    private val linha = HandlerThread("forja-camera", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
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
    private var comecoDaUltima = 0L
    private var durou = 0L
    private var lidas = 0
    private var nascidas = emptySet<Int>()
    private var pressa: PerformanceHintManager.Session? = null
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
    /** Da imagem feita até o movimento calculado, em ms */
    @Volatile var atraso = 0f; private set

    fun abre() { h.post { runCatching { comeca() }.onFailure { erro("não abriu", it) } } }

    fun fecha() {
        fechado = true
        camera?.let { d -> Thread { runCatching { d.close() } }.start() }   // já, sem esperar a leitura que estiver no meio
        h.post {
            runCatching { camera?.close() }
            runCatching { leitor?.close() }
            runCatching { modelos?.fecha() }
            runCatching { pressa?.close() }
            camera = null; leitor = null; modelos = null; pressa = null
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
        val antes = linhas().keys
        val m = Modelos(c)
        nascidas = linhas().keys - antes   // as dos modelos, e talvez uma do jogo que nasceu junto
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
        val mapa = q.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val t = tamanho(mapa?.getOutputSizes(ImageFormat.YUV_420_888))
        val faixas = q.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
        // a câmera diz o menor tempo entre duas imagens deste tamanho, ou 0 quando não sabe
        val fps = quadros(faixas, (mapa?.getOutputMinFrameDuration(ImageFormat.YUV_420_888, t) ?: 0L) in 1L..17_000_000L)
        Log.i("Forja", "movimento: câmera $id, ${t.width}x${t.height}, $fps de ${faixas?.joinToString()}, sensor a $sensor graus, da frente $frente, relógio do aparelho $relogioReal")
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
    /**
     * 60 quando a câmera dá, de preferência numa faixa que desce a 30: no escuro ela precisa de mais tempo por imagem. Senão 30 fixos, e sem isso a faixa que chega a 30 com o
     * mínimo mais alto
     */
    private fun quadros(l: Array<Range<Int>>?, a60: Boolean): Range<Int>? = l?.filter { a60 && it.upper == 60 && it.lower >= 24 }?.minByOrNull { it.lower } ?: l?.filter { it.upper == 30 }?.maxByOrNull { it.lower } ?: l?.filter { it.upper < 30 }?.maxByOrNull { it.upper }

    private fun le(i: Image) {
        val agora = System.nanoTime()
        val a = acha ?: return
        // a 60 por segundo, no máximo dois terços do tempo desta linha vão para a leitura: o resto é do jogo. Isso nunca leva a menos de umas 30
        if (agora - comecoDaUltima < minOf(durou * 3 / 2, 25_000_000L)) return
        if (descansa) { a.esquece(); desde = 0; return }
        if (trocar) { trocar = false; a.troca() }
        // sem ninguém na frente, procurar cinco vezes por segundo basta; com um jogando e o outro fora, uma vez e meia
        val n = a.seguindo()
        val procura = n < pessoas && agora >= proximaProcura
        if (procura) proximaProcura = agora + if (n == 0) 200_000_000 else 650_000_000
        else if (n == 0) return
        comecoDaUltima = agora
        // quando a imagem foi feita, no relógio de quem entrega o movimento ao jogo: é daí que ele adianta o atraso
        val idade = (if (relogioReal) SystemClock.elapsedRealtimeNanos() else agora) - i.timestamp
        val feita = agora - if (idade in 0L..500_000_000L) idade else 50_000_000L
        copia(i)
        val quantos = a.acha(imagem, corpos, achou, procura)
        val fim = System.nanoTime()
        durou = fim - agora
        apressa()
        viu(corpos, achou, feita, imagem)
        contas++
        somaMs += (fim - agora) / 1e6f
        somaAtraso += (fim - feita) / 1e6f
        if (desde == 0L) { desde = agora; contas = 0; somaMs = 0f; somaAtraso = 0f }
        else if (fim - desde > 5_000_000_000 && contas > 0) {
            leituras = contas * 1e9f / (fim - desde); ms = somaMs / contas; atraso = somaAtraso / contas
            Log.i("Forja", "movimento: %.1f leituras/s, %.1f ms cada, atraso %.0f ms, %d procuras, vejo %d de %d, giro %d".format(java.util.Locale.ROOT, leituras, ms, atraso, a.procuras, quantos, pessoas, imagem.giro))
            desde = fim; contas = 0; somaMs = 0f; somaAtraso = 0f
        }
    }

    /**
     * Com o jogo ocupando os núcleos, uma leitura de 25 ms passa a levar 100, e a mão chega tarde. O Android aceita saber quais linhas têm hora para acabar e quanto levaram, e
     * dá a elas um núcleo mais rápido quando passam da hora. Aparelho que não tem isso segue como antes
     */
    private fun apressa() {
        if (++lidas == 10) pressa = runCatching {
            val nossas = linhas().filter { it.value == linha.name || it.key in nascidas }
            c.getSystemService(PerformanceHintManager::class.java)?.createHintSession(nossas.keys.toIntArray(), HORA).also { Log.i("Forja", "movimento: linhas com hora marcada ${nossas.values}: ${it != null}") }
        }.getOrNull()
        runCatching { pressa?.reportActualWorkDuration(durou) }
    }

    /** As linhas de execução deste processo, pelo número, com o nome */
    private fun linhas(): Map<Int, String> = File("/proc/self/task").listFiles().orEmpty().mapNotNull { f -> runCatching { f.name.toInt() to File(f, "comm").readText().trim() }.getOrNull() }.toMap()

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

    private companion object { const val HORA = 14_000_000L }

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
