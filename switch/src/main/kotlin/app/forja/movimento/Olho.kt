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
import java.io.File
import java.nio.ByteBuffer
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
    private var ruido = IntArray(0)
    private var borda = IntArray(0)
    private var proximaProcura = 0L
    private var comecoDaUltima = 0L
    private var durou = 0L
    private var lidas = 0
    private var pressa: PerformanceHintManager.Session? = null
    private var contas = 0
    private var somaMs = 0f
    private var somaAtraso = 0f
    private var desde = 0L

    private var folha: Medida.Folha? = null
    /** Quanto cada lugar levou na medida, e quanto levou de verdade nesta partida */
    private var medidos: Map<Lugar, Float> = emptyMap()
    private val reais = HashMap<Lugar, Float>()
    private var trocas = 0
    private var paraMedida: (() -> Unit)? = null
    private var somaModelo = 0f
    private var somaEspera = 0f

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

    /** Onde os modelos rodam agora */
    @Volatile var lugar = Lugar.PROCESSADOR; private set

    fun abre() { h.post { runCatching { comeca() }.onFailure { erro("não abriu", it) } } }

    fun fecha() {
        fechado = true
        camera?.let { d -> Thread { runCatching { d.close() } }.start() }   // já, sem esperar a leitura que estiver no meio
        h.post {
            runCatching { camera?.close() }
            runCatching { leitor?.close() }
            runCatching { modelos?.fecha() }
            paraMedida?.invoke(); paraMedida = null
            runCatching { pressa?.close() }
            camera = null; leitor = null; modelos = null; pressa = null
            linha.quitSafely()
        }
    }

    /** O mais rápido, pelo que se viu nesta partida ou, sem isso, na medida. Sair do processador precisa valer a pena: a placa de vídeo também é do jogo */
    private fun melhor(): Lugar = medidos.minByOrNull { (l, ms) -> (reais[l] ?: ms) * if (l == Lugar.PROCESSADOR) 1f else 1.3f }?.key ?: Lugar.PROCESSADOR

    /** Na linha da câmera: a placa de vídeo só atende a linha que a abriu. Um lugar que não abre sai da lista, e o processador sempre abre */
    private fun usa(l: Lugar) {
        val m = runCatching { Modelos(c, l) }.getOrElse { e ->
            if (l == Lugar.PROCESSADOR) throw e
            Log.w("Forja", "movimento: ${l.nome} não abriu", e)
            medidos = medidos - l
            if (modelos != null) return
            return usa(Lugar.PROCESSADOR)
        }
        modelos?.fecha()
        modelos = m; lugar = l
        acha = AchaCorpo(m, pessoas)
        Log.i("Forja", "movimento: leitura em ${l.nome}, medidos ${medidos.map { "${it.key.nome} ${it.value} ms" }}")
    }

    /** De cinco em cinco segundos: a medida acabou, ou o jogo ocupa o lugar de agora e outro deve ser mais rápido */
    private fun confere() {
        if (paraMedida != null) folha?.medidos()?.let { medidos = it; paraMedida?.invoke(); paraMedida = null }
        val l = melhor()
        if (l != lugar && trocas < 4) { trocas++; usa(l) }
    }

    private fun erro(s: String, e: Throwable? = null) {
        if (fechado) return
        Log.w("Forja", "movimento: a câmera $s", e)
        falhou(s)
    }

    @SuppressLint("MissingPermission")   // CenaMovimento só chama com a permissão dada
    private fun comeca() {
        if (fechado) return
        folha = Medida.Folha(c)
        medidos = folha?.medidos().orEmpty()
        usa(melhor())
        if (medidos.isEmpty()) paraMedida = Medida.comeca(c)   // só na primeira vez neste aparelho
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
        ruido = q.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES) ?: ruido
        borda = q.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES) ?: borda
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
            // o que a câmera faz para a foto ficar bonita custa tempo, e o modelo não precisa
            if (CaptureRequest.NOISE_REDUCTION_MODE_OFF in ruido) set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_OFF) else if (CaptureRequest.NOISE_REDUCTION_MODE_FAST in ruido) set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_FAST)
            if (CaptureRequest.EDGE_MODE_OFF in borda) set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_OFF)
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
        modelos?.tempo = 0
        val quantos = a.acha(imagem, corpos, achou, procura)
        val fim = System.nanoTime()
        durou = fim - agora
        apressa()
        viu(corpos, achou, feita, imagem)
        contas++
        somaMs += (fim - agora) / 1e6f
        somaAtraso += (fim - feita) / 1e6f
        somaEspera += (agora - feita) / 1e6f
        somaModelo += (modelos?.tempo ?: 0) / 1e6f
        if (desde == 0L) { desde = agora; contas = 0; somaMs = 0f; somaAtraso = 0f; somaEspera = 0f; somaModelo = 0f }
        else if (fim - desde > 5_000_000_000 && contas > 0) {
            leituras = contas * 1e9f / (fim - desde); ms = somaMs / contas; atraso = somaAtraso / contas
            Log.i("Forja", "movimento: %.1f leituras/s, %.1f ms cada, atraso %.0f ms (câmera %.0f, modelo %.1f em %s), %d procuras, vejo %d de %d, giro %d".format(java.util.Locale.ROOT, leituras, ms, atraso, somaEspera / contas, somaModelo / contas, lugar.nome, a.procuras, quantos, pessoas, imagem.giro))
            reais[lugar] = somaModelo / contas
            desde = fim; contas = 0; somaMs = 0f; somaAtraso = 0f; somaEspera = 0f; somaModelo = 0f
            runCatching { confere() }.onFailure { erro("parou", it) }
        }
    }

    /**
     * Com o jogo ocupando os núcleos, uma leitura de 25 ms passa a levar 100, e a mão chega tarde. O Android aceita saber quais linhas têm hora para acabar e quanto levaram, e
     * dá a elas um núcleo mais rápido quando passam da hora. As dos modelos nascem na primeira leitura, com o nome desta. Aparelho que não tem isso segue como antes
     */
    private fun apressa() {
        if (++lidas == 10) pressa = runCatching {
            val nossas = File("/proc/self/task").listFiles().orEmpty().filter { runCatching { File(it, "comm").readText().trim() }.getOrNull() == linha.name }.map { it.name.toInt() }.toIntArray()
            c.getSystemService(PerformanceHintManager::class.java)?.createHintSession(nossas, HORA).also { Log.i("Forja", "movimento: ${nossas.size} linhas com hora marcada: ${it != null}") }
        }.getOrNull()
        runCatching { pressa?.reportActualWorkDuration(durou) }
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

    private companion object { const val HORA = 14_000_000L }
}
