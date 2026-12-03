package com.gonzalowebdev.museum

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** Sonidos (sintetizados en el teléfono, sin archivos) y vibración para jugar con los recuerdos. */
class PileFeedback(private val ctx: Context) {
    var soundsOn = true
    var hapticsOn = true

    private var pool: SoundPool? = null
    private val ids = IntArray(5)
    private val ready = BooleanArray(5)
    private val rnd = Random()
    private var lastSound = 0L
    private var lastVib = 0L
    private val vib: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") (ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
    } catch (e: Exception) { null }

    fun start() {
        if (pool != null) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        val p = SoundPool.Builder().setMaxStreams(8).setAudioAttributes(attrs).build()
        p.setOnLoadCompleteListener { _, id, status ->
            if (status == 0) for (i in ids.indices) if (ids[i] == id) ready[i] = true
        }
        pool = p
        Thread {
            val files = try { ensureFiles() } catch (e: Exception) { return@Thread }
            Handler(Looper.getMainLooper()).post {
                if (pool === p) files.forEachIndexed { i, f -> ids[i] = p.load(f.absolutePath, 1) }
            }
        }.start()
    }

    fun stop() {
        pool?.release()
        pool = null
        ready.fill(false)
    }

    private fun play(kind: Int, vol: Float, rate: Float) {
        val p = pool ?: return
        if (!soundsOn || !ready[kind]) return
        val v = vol.coerceIn(0f, 1f)
        p.play(ids[kind], v, v, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    /** Golpe entre piezas o contra el fondo. strength ≈ cambio de velocidad (m/s). */
    fun impact(strength: Float, size: Float, quiet: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (now - lastSound < 30) return
        lastSound = now
        var vol = (strength / 9f).coerceIn(0.1f, 1f)
        if (quiet) vol *= 0.4f
        val kind = if (strength > 4.5f) rnd.nextInt(2) else 3
        val rate = 1.55f - size * 0.45f + rnd.nextFloat() * 0.16f
        play(kind, vol, rate)
    }

    fun rustle(speedPx: Float) {
        val now = SystemClock.uptimeMillis()
        if (now - lastSound < 70) return
        lastSound = now
        play(2, (speedPx / 3500f).coerceIn(0.12f, 0.6f), 0.85f + rnd.nextFloat() * 0.4f)
    }

    fun shake(mag: Float) {
        lastSound = SystemClock.uptimeMillis()
        play(4, (mag / 30f).coerceIn(0.45f, 1f), 0.95f + rnd.nextFloat() * 0.1f)
        buzz(34, 210)
    }

    fun buzz(ms: Long, amp: Int) {
        if (!hapticsOn) return
        val v = vib ?: return
        val now = SystemClock.uptimeMillis()
        if (now - lastVib < 40) return
        lastVib = now
        try { v.vibrate(VibrationEffect.createOneShot(ms, amp.coerceIn(1, 255))) } catch (e: Exception) { }
    }

    fun impactBuzz(strength: Float) {
        if (strength < 1.8f) return
        buzz((8 + strength * 2f).toLong().coerceAtMost(28), (25 + strength * 18f).toInt())
    }

    // ---------- síntesis ----------
    private companion object {
        const val RATE = 22050
        val TWO_PI = (2.0 * Math.PI).toFloat()
        val PI_F = Math.PI.toFloat()
    }

    private fun ensureFiles(): List<File> {
        val dir = File(ctx.cacheDir, "pile_sfx_v1").apply { mkdirs() }
        return (0 until 5).map { k ->
            val f = File(dir, "s$k.wav")
            if (!f.exists() || f.length() < 100) f.writeBytes(wav(synth(k)))
            f
        }
    }

    private fun wav(s: ShortArray): ByteArray {
        val dataLen = s.size * 2
        val bb = ByteBuffer.allocate(44 + dataLen).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray()); bb.putInt(36 + dataLen); bb.put("WAVE".toByteArray())
        bb.put("fmt ".toByteArray()); bb.putInt(16); bb.putShort(1); bb.putShort(1)
        bb.putInt(RATE); bb.putInt(RATE * 2); bb.putShort(2); bb.putShort(16)
        bb.put("data".toByteArray()); bb.putInt(dataLen)
        for (v in s) bb.putShort(v)
        return bb.array()
    }

    private fun synth(kind: Int): ShortArray {
        val r = Random(100L + kind)
        val dur = when (kind) { 0 -> 0.22f; 1 -> 0.16f; 2 -> 0.26f; 3 -> 0.08f; else -> 0.6f }
        val n = (dur * RATE).toInt()
        val out = FloatArray(n)
        when (kind) {
            0, 1 -> { // golpe sordo de objeto pesado
                val f0 = if (kind == 0) 110f else 170f
                val sweep = if (kind == 0) 125f else 260f
                val dec = if (kind == 0) 20f else 32f
                var lp = 0f
                for (i in 0 until n) {
                    val t = i / RATE.toFloat()
                    lp += ((r.nextFloat() * 2f - 1f) - lp) * 0.22f
                    out[i] = sin(TWO_PI * (f0 * t - sweep * t * t)) * exp(-t * dec) * 0.9f + lp * exp(-t * 85f) * 0.9f
                }
            }
            2 -> { // roce de papel
                var l1 = 0f
                var l2 = 0f
                val ph = r.nextFloat() * TWO_PI
                for (i in 0 until n) {
                    val t = i / RATE.toFloat()
                    val x = r.nextFloat() * 2f - 1f
                    l1 += (x - l1) * 0.5f
                    l2 += (l1 - l2) * 0.07f
                    val env = max(0f, sin(PI_F * t / dur)).pow(1.3f) * (0.6f + 0.4f * sin(TWO_PI * 38f * t + ph))
                    out[i] = (l1 - l2) * env * 2.2f
                }
            }
            3 -> { // toque suave
                for (i in 0 until n) {
                    val t = i / RATE.toFloat()
                    out[i] = sin(TWO_PI * 520f * t) * exp(-t * 70f) * 0.6f + (r.nextFloat() * 2f - 1f) * exp(-t * 160f) * 0.4f
                }
            }
            else -> { // traqueteo al agitar
                repeat(8) {
                    val t0 = r.nextFloat() * 0.42f
                    val f = 90f + r.nextFloat() * 140f
                    val a = 0.4f + r.nextFloat() * 0.5f
                    var lp = 0f
                    val s0 = (t0 * RATE).toInt()
                    for (i in s0 until n) {
                        val t = (i - s0) / RATE.toFloat()
                        if (t > 0.18f) break
                        lp += ((r.nextFloat() * 2f - 1f) - lp) * 0.3f
                        out[i] += (sin(TWO_PI * f * t) * exp(-t * 35f) + lp * exp(-t * 120f) * 0.6f) * a
                    }
                }
            }
        }
        var peak = 0.0001f
        for (v in out) peak = max(peak, abs(v))
        val g = 0.9f / peak
        return ShortArray(n) { (out[it] * g * 32767f).toInt().coerceIn(-32768, 32767).toShort() }
    }
}
