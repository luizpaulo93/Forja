// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.movimento

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Properties
import kotlin.math.abs
import kotlin.system.exitProcess

/**
 * Descobre, uma vez por aparelho e por versão do sistema, em que lugar o modelo da câmera é mais rápido: no processador, na placa de vídeo ou no chip de IA. Roda num processo
 * só dele, com o jogo aberto ao lado: um driver que cai derruba a medida, e nunca o jogo, e aquele lugar fica de fora. Um que erra a conta também fica. A imagem do teste é um
 * boneco desenhado aqui, e nenhuma imagem da câmera passa por este processo.
 */
class Medida : Service() {
    override fun onBind(i: Intent?): IBinder {
        Thread({ runCatching { mede() }.onFailure { Log.w("Forja", "movimento: medida", it) } }, "forja-medida").start()
        return Binder()
    }
    override fun onDestroy() { super.onDestroy(); exitProcess(0) }   // o que os drivers seguram sai junto

    private fun mede() {
        val f = Folha(this)
        // caiu no meio deste lugar da outra vez
        f.le("tentando")?.let { f.poe(it, "caiu"); f.poe("tentando", null) }
        val e = boneco()
        val ps = FloatArray(195); val m = FloatArray(117)
        var certos: FloatArray? = null
        for (l in Lugar.entries) {
            if (l != Lugar.PROCESSADOR) { if (f.le(l.name) != null) continue; f.poe("tentando", l.name) }
            val r = runCatching {
                val x = Modelos(this, l)
                try {
                    repeat(4) { x.pontos(e, ps, m) }
                    val t = LongArray(30) { Thread.sleep(8); val de = System.nanoTime(); x.pontos(e, ps, m); System.nanoTime() - de }.sorted()
                    val bate = certos.let { c -> c == null || (11..24).all { k -> abs(ps[k * 5] - c[k * 5]) < 4 && abs(ps[k * 5 + 1] - c[k * 5 + 1]) < 4 } }
                    if (certos == null) certos = ps.clone()
                    if (bate) "%.2f".format(java.util.Locale.ROOT, t[t.size / 2] / 1e6) else "errou"
                } finally { x.fecha() }
            }.getOrElse { Log.i("Forja", "movimento: ${l.nome} não serve aqui: $it"); "nao" }
            f.poe(l.name, r)
            f.poe("tentando", null)
            Log.i("Forja", "movimento: medida, ${l.nome}: $r")
        }
        f.poe("pronto", "1")
    }

    /** Uma pessoa de pé, de braços meio abertos, do tamanho que o modelo espera */
    private fun boneco(): ByteBuffer {
        val n = 256
        val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        c.drawColor(Color.rgb(196, 188, 176))
        fun risco(cor: Int, g: Float, vararg q: Float) { p.color = cor; p.strokeWidth = g; for (i in 0 until q.size / 2 - 1) c.drawLine(q[i * 2], q[i * 2 + 1], q[i * 2 + 2], q[i * 2 + 3], p) }
        val pele = Color.rgb(206, 156, 124); val calca = Color.rgb(44, 58, 92); val blusa = Color.rgb(178, 52, 56)
        risco(calca, 20f, 116f, 140f, 112f, 190f, 110f, 236f); risco(calca, 20f, 140f, 140f, 144f, 190f, 146f, 236f)
        risco(blusa, 44f, 128f, 88f, 128f, 132f)
        risco(blusa, 15f, 106f, 76f, 88f, 104f); risco(pele, 12f, 88f, 104f, 74f, 128f)
        risco(blusa, 15f, 150f, 76f, 170f, 100f); risco(pele, 12f, 170f, 100f, 190f, 78f)
        risco(pele, 14f, 128f, 66f, 128f, 56f)
        p.color = pele; c.drawOval(112f, 22f, 144f, 62f, p); p.color = Color.rgb(52, 36, 28); c.drawArc(111f, 18f, 145f, 54f, 180f, 180f, true, p)
        c.drawCircle(121f, 40f, 2f, p); c.drawCircle(135f, 40f, 2f, p); c.drawRect(123f, 52f, 133f, 54f, p)
        val px = IntArray(n * n); b.getPixels(px, 0, n, 0, 0, n, n)
        val r = ByteBuffer.allocateDirect(n * n * 12).order(ByteOrder.nativeOrder())
        for (v in px) { r.putFloat(Color.red(v) / 255f); r.putFloat(Color.green(v) / 255f); r.putFloat(Color.blue(v) / 255f) }
        return r
    }

    /** O que se sabe deste aparelho, num arquivo pequeno. Uma atualização do Android ou dos modelos começa de novo */
    class Folha(c: Context) {
        private val f = File(c.filesDir, "movimento-medida.properties")
        private val chave = "2/" + Build.FINGERPRINT
        private fun tudo() = Properties().apply { runCatching { f.inputStream().use(::load) }; if (getProperty("chave") != chave) { clear(); setProperty("chave", chave) } }
        fun le(k: String): String? = tudo().getProperty(k)
        fun poe(k: String, v: String?) {
            val p = tudo()
            if (v == null) p.remove(k) else p.setProperty(k, v)
            val t = File(f.path + ".novo")
            t.outputStream().use { p.store(it, null) }
            t.renameTo(f)
        }
        /** Os lugares que servem e quantos ms cada um levou na medida, ou null se ainda não acabou */
        fun medidos(): Map<Lugar, Float>? { val p = tudo(); return if (p.getProperty("pronto") == null) null else Lugar.entries.mapNotNull { l -> p.getProperty(l.name)?.toFloatOrNull()?.let { l to it } }.toMap() }
    }

    companion object {
        /** Mede ao lado do jogo. Devolve como parar de esperar */
        fun comeca(c: Context): () -> Unit {
            val l = object : ServiceConnection {
                override fun onServiceConnected(n: ComponentName?, b: IBinder?) {}
                override fun onServiceDisconnected(n: ComponentName?) {}   // um driver caiu: o Android abre o processo de novo, e a medida segue do lugar seguinte
            }
            val a = c.applicationContext
            val foi = runCatching { a.bindService(Intent(a, Medida::class.java), l, Context.BIND_AUTO_CREATE or Context.BIND_IMPORTANT) }.getOrDefault(false)
            var fechou = !foi
            return { if (!fechou) { fechou = true; runCatching { a.unbindService(l) } } }
        }
    }
}
