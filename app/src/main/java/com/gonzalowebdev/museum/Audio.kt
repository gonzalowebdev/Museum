package com.gonzalowebdev.museum

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

class AudioRecorder(private val ctx: Context) {
    private var rec: MediaRecorder? = null
    private var file: File? = null
    private var startAt = 0L
    var onMax: (() -> Unit)? = null

    fun start(): Boolean {
        return try {
            val dir = File(ctx.filesDir, "audio").apply { mkdirs() }
            val f = File(dir, "cassette_${System.currentTimeMillis()}.m4a")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64000)
            r.setAudioSamplingRate(44100)
            r.setMaxDuration(MAX_MS)
            r.setOutputFile(f.absolutePath)
            r.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onMax?.invoke()
            }
            r.prepare()
            r.start()
            rec = r
            file = f
            startAt = SystemClock.elapsedRealtime()
            true
        } catch (e: Exception) {
            cancel()
            false
        }
    }

    fun elapsed(): Long = if (rec != null) SystemClock.elapsedRealtime() - startAt else 0L

    /** Detiene la grabación y devuelve archivo + duración. */
    fun stop(): Pair<File, Long>? {
        val r = rec ?: return null
        val f = file ?: return null
        val d = elapsed()
        rec = null
        file = null
        return try {
            r.stop()
            r.release()
            f to d
        } catch (e: Exception) {
            runCatching { r.release() }
            f.delete()
            null
        }
    }

    fun cancel() {
        rec?.let { runCatching { it.stop() }; runCatching { it.release() } }
        rec = null
        file?.delete()
        file = null
    }

    companion object { const val MAX_MS = 180_000 }
}

class CassettePlayer {
    private var mp: MediaPlayer? = null
    var playing by mutableStateOf(false)

    fun load(path: String): Boolean = try {
        release()
        mp = MediaPlayer().apply {
            setDataSource(path)
            prepare()
            setOnCompletionListener { playing = false }
        }
        true
    } catch (e: Exception) {
        release()
        false
    }

    fun toggle() {
        val m = mp ?: return
        if (m.isPlaying) {
            m.pause()
            playing = false
        } else {
            if (m.currentPosition >= m.duration - 200) m.seekTo(0)
            m.start()
            playing = true
        }
    }

    fun position(): Int = mp?.currentPosition ?: 0
    fun duration(): Int = mp?.duration ?: 0
    fun seek(ms: Int) { mp?.seekTo(ms) }

    fun release() {
        runCatching { mp?.release() }
        mp = null
        playing = false
    }
}
