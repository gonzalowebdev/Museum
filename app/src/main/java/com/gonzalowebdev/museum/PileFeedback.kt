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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Sonido y vibración al jugar con los recuerdos.
 * Los sonidos se generan en el teléfono con ruido filtrado (papel, cartón, golpes sordos), sin tonos de sintetizador.
 */
class PileFeedback(private val ctx: Context) {
    var soundsOn = true
    var hapticsOn = true

    private companion object {
        const val RATE = 22050
        const val N_THUD = 6
        const val N_RUSTLE = 5
        const val N_RATTLE = 2
        const val TOTAL = N_THUD + N_RUSTLE + N_RATTLE
        val TWO_PI = (2.0 * Math.PI).toFloat()
        val PI_F = Math.PI.toFloat()
    }

    private var pool: SoundPool? = null
    private val ids = IntArray(TOTAL)
    private val ready = BooleanArray(TOTAL)
    private val rnd = Random()
    private var lastSound = 0L
    private var lastRustle = 0L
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
        val p = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(attrs).build()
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

    private fun play(index: Int, vol: Float, rate: Float) {
        val p = pool ?: return
        if (!soundsOn || index !in 0 until TOTAL || !ready[index]) return
        val v = vol.coerceIn(0f, 1f)
        p.play(ids[index], v, v, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    /** Golpe de una pieza contra otra o contra el fondo. strength ≈ cambio de velocidad (m/s); size = lado mayor en metros. */
    fun impact(strength: Float, size: Float, quiet: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (now - lastSound < 55) return
        lastSound = now
        var vol = ((strength - 1.5f) / 9f).coerceIn(0.05f, 0.75f) * 0.8f
        if (quiet) vol *= 0.35f
        val v = (((size - 1.1f) / 0.6f) * (N_THUD - 1) + rnd.nextInt(2)).toInt().coerceIn(0, N_THUD - 1)
        play(v, vol, 0.97f + rnd.nextFloat() * 0.06f)
    }

    /** Roce de papel al pasar el dedo por la pila. */
    fun rustle(speedPx: Float) {
        val now = SystemClock.uptimeMillis()
        if (now - lastRustle < 170) return
        lastRustle = now
        play(N_THUD + rnd.nextInt(N_RUSTLE), (speedPx / 4500f).coerceIn(0.08f, 0.35f), 0.95f + rnd.nextFloat() * 0.1f)
    }

    /** Al agarrar una pieza: un roce suave y un toque leve. */
    fun pick() {
        play(N_THUD + rnd.nextInt(N_RUSTLE), 0.16f, 0.98f + rnd.nextFloat() * 0.04f)
        vibrate(VibrationEffect.EFFECT_TICK, 8, 50)
    }

    fun shake(mag: Float) {
        lastSound = SystemClock.uptimeMillis()
        play(N_THUD + N_RUSTLE + rnd.nextInt(N_RATTLE), (mag / 40f).coerceIn(0.35f, 0.8f), 0.97f + rnd.nextFloat() * 0.06f)
        vibrate(VibrationEffect.EFFECT_HEAVY_CLICK, 24, 170)
    }

    /** Solo los golpes de verdad se sienten en la mano (efectos del propio teléfono, no zumbidos). */
    fun impactBuzz(strength: Float) {
        if (strength < 3.2f) return
        when {
            strength > 7f -> vibrate(VibrationEffect.EFFECT_HEAVY_CLICK, 20, 150)
            strength > 4.8f -> vibrate(VibrationEffect.EFFECT_CLICK, 14, 100)
            else -> vibrate(VibrationEffect.EFFECT_TICK, 8, 60)
        }
    }

    private fun vibrate(effect: Int, fallbackMs: Long, fallbackAmp: Int) {
        if (!hapticsOn) return
        val v = vib ?: return
        val now = SystemClock.uptimeMillis()
        if (now - lastVib < 130) return
        lastVib = now
        try {
            if (Build.VERSION.SDK_INT >= 29) v.vibrate(VibrationEffect.createPredefined(effect))
            else v.vibrate(VibrationEffect.createOneShot(fallbackMs, fallbackAmp))
        } catch (e: Exception) { }
    }

    // ======================= síntesis =======================
    private class Biquad(type: Int, f0: Float, q: Float) { // 0 pasa-bajos, 1 pasa-banda, 2 pasa-altos
        private val b0: Float
        private val b1: Float
        private val b2: Float
        private val a1: Float
        private val a2: Float
        private var x1 = 0f
        private var x2 = 0f
        private var y1 = 0f
        private var y2 = 0f

        init {
            val w0 = TWO_PI * f0 / RATE
            val cw = cos(w0)
            val alpha = sin(w0) / (2f * q)
            val a0 = 1f + alpha
            val nb0: Float
            val nb1: Float
            val nb2: Float
            when (type) {
                0 -> { nb0 = (1f - cw) / 2f; nb1 = 1f - cw; nb2 = (1f - cw) / 2f }
                1 -> { nb0 = alpha; nb1 = 0f; nb2 = -alpha }
                else -> { nb0 = (1f + cw) / 2f; nb1 = -(1f + cw); nb2 = (1f + cw) / 2f }
            }
            b0 = nb0 / a0; b1 = nb1 / a0; b2 = nb2 / a0
            a1 = (-2f * cw) / a0; a2 = (1f - alpha) / a0
        }

        fun process(x: Float): Float {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x; y2 = y1; y1 = y
            return y
        }
    }

    private fun ensureFiles(): List<File> {
        val dir = File(ctx.cacheDir, "pile_sfx_v2").apply { mkdirs() }
        ctx.cacheDir.listFiles()?.filter { it.isDirectory && it.name.startsWith("pile_sfx") && it.name != "pile_sfx_v2" }
            ?.forEach { it.deleteRecursively() }
        return (0 until TOTAL).map { k ->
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

    /** Un objeto plano y liviano (foto, cartón) cayendo sobre una pila: golpe sordo + chasquido de papel, sin tono. */
    private fun addThud(out: FloatArray, r: Random, t0: Float, size: Float, amp: Float) {
        val low = Biquad(0, 210f + 130f * (1f - size), 0.7f)
        val mid = Biquad(1, 850f + 800f * (1f - size), 0.9f)
        val s0 = (t0 * RATE).toInt()
        val n = ((0.12f + 0.12f * size) * RATE).toInt()
        for (i in 0 until n) {
            val idx = s0 + i
            if (idx >= out.size) break
            val t = i / RATE.toFloat()
            val x = r.nextFloat() * 2f - 1f
            val body = low.process(x) * exp(-t * (40f - 14f * size)) * 2.4f
            val slap = mid.process(x) * exp(-t * (100f - 30f * size)) * 1.1f
            val click = x * exp(-t * 700f) * 0.22f
            val attack = min(1f, i / (0.0007f * RATE))
            out[idx] += (body + slap + click) * attack * amp
        }
    }

    /** Papel que roza o se arruga: muchos chasquidos diminutos e irregulares, filtrados. */
    private fun addCrackle(out: FloatArray, r: Random, t0: Float, dur: Float, density: Float, amp: Float, center: Float) {
        val hi = Biquad(1, center, 0.8f)
        val lo = Biquad(1, 650f, 1.0f)
        val soft = Biquad(0, 7000f, 0.7f)
        val s0 = (t0 * RATE).toInt()
        val n = (dur * RATE).toInt()
        for (i in 0 until n) {
            val idx = s0 + i
            if (idx >= out.size) break
            val t = i / RATE.toFloat()
            val env = max(0f, sin(PI_F * t / dur)).pow(0.9f)
            val burst = if (r.nextFloat() < density / RATE) (r.nextFloat() * 2f - 1f) * (0.3f + r.nextFloat() * 0.7f) else 0f
            val burstLow = if (r.nextFloat() < (density * 0.18f) / RATE) (r.nextFloat() * 2f - 1f) else 0f
            val bed = (r.nextFloat() * 2f - 1f) * 0.05f
            val y = hi.process(burst * 5f + bed) + lo.process(burstLow * 4f) * 0.8f
            out[idx] += soft.process(y) * env * amp
        }
    }

    private fun synth(kind: Int): ShortArray {
        val r = Random(300L + kind * 17L)
        val total = when {
            kind < N_THUD -> 0.30f
            kind < N_THUD + N_RUSTLE -> 0.34f
            else -> 0.75f
        }
        val out = FloatArray((total * RATE).toInt())
        when {
            kind < N_THUD -> addThud(out, r, 0f, kind / (N_THUD - 1).toFloat(), 1f)
            kind < N_THUD + N_RUSTLE -> {
                val k = kind - N_THUD
                addCrackle(out, r, 0f, 0.20f + 0.03f * k, 620f + 90f * k, 1f, 2400f + 450f * k)
            }
            else -> {
                repeat(6) { addThud(out, r, r.nextFloat() * 0.45f, r.nextFloat(), 0.45f + r.nextFloat() * 0.5f) }
                addCrackle(out, r, 0f, 0.6f, 900f, 0.8f, 2800f)
            }
        }
        var peak = 0.0001f
        for (v in out) peak = max(peak, abs(v))
        val g = 0.8f / peak
        // entrada y salida suaves para evitar chasquidos de corte
        val fade = (0.004f * RATE).toInt()
        return ShortArray(out.size) { i ->
            var a = out[i] * g
            if (i < fade) a *= i / fade.toFloat()
            if (i > out.size - fade) a *= (out.size - i) / fade.toFloat()
            (a * 32767f).toInt().coerceIn(-32768, 32767).toShort()
        }
    }
}
