package com.gonzalowebdev.museum

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Miniaturas dibujadas para los recuerdos que no tienen imagen propia. */
object PileBitmaps {
    private val cursive: Typeface = Typeface.create("cursive", Typeface.NORMAL)
    private val cursiveBold: Typeface = Typeface.create("cursive", Typeface.BOLD)

    private fun layout(text: String, paint: TextPaint, width: Int, maxLines: Int, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).setAlignment(align).build()

    private fun hue(s: String, sat: Float, v: Float): Int {
        val h = (s.hashCode() and 0x7fffffff) % 360
        return Color.HSVToColor(floatArrayOf(h.toFloat(), sat, v))
    }

    fun placeholder(item: Item): Bitmap {
        val b = Bitmap.createBitmap(256, 192, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(hue(item.site.ifBlank { item.title }, 0.35f, 0.5f))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 255, 255); textSize = 96f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
        }
        c.drawText(item.site.ifBlank { item.title }.take(1).uppercase(), 128f, 126f, p)
        return b
    }

    fun note(item: Item): Bitmap {
        val w = 240
        val h = 300
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.parseColor("#F1E4C6"))
        val ink = Color.parseColor("#3B2F22")
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 30f; typeface = cursiveBold }
        val bp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 24f; typeface = cursive }
        var y = 22f
        if (item.title.isNotBlank()) {
            val l = layout(item.title, tp, w - 40, 2)
            c.save(); c.translate(20f, y); l.draw(c); c.restore()
            y += l.height + 8f
        }
        val body = item.description.ifBlank { if (item.title.isBlank()) "…" else "" }
        if (body.isNotBlank()) {
            val maxLines = ((h - y - 16f) / bp.fontSpacing).toInt().coerceAtLeast(2)
            val l = layout(body, bp, w - 40, maxLines)
            c.save(); c.translate(20f, y); l.draw(c); c.restore()
        }
        val tape = Paint().apply { color = Color.argb(200, 217, 184, 108) }
        c.drawRect(w / 2f - 30f, 0f, w / 2f + 30f, 12f, tape)
        return b
    }

    private val tapeColors = intArrayOf(
        Color.parseColor("#C8553D"), Color.parseColor("#E0B04C"), Color.parseColor("#7FA86B"),
        Color.parseColor("#6F8FD6"), Color.parseColor("#E08A3C")
    )

    fun cassette(item: Item): Bitmap {
        val w = 320
        val h = 200
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val dark = Color.parseColor("#1B1510")
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = dark }
        fill.color = tapeColors[(item.id % tapeColors.size).toInt()]
        c.drawRoundRect(RectF(3f, 3f, w - 3f, h - 3f), 16f, 16f, fill)
        c.drawRoundRect(RectF(3f, 3f, w - 3f, h - 3f), 16f, 16f, line)
        fill.color = Color.parseColor("#FFFBEF")
        c.drawRoundRect(RectF(24f, 20f, w - 24f, 80f), 8f, 8f, fill)
        line.strokeWidth = 2f
        c.drawRoundRect(RectF(24f, 20f, w - 24f, 80f), 8f, 8f, line)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = dark; textSize = 28f; typeface = cursiveBold }
        val l = layout(item.title.ifBlank { "Cassette" }, tp, w - 80, 2, Layout.Alignment.ALIGN_CENTER)
        c.save(); c.translate(40f, 50f - l.height / 2f); l.draw(c); c.restore()
        fill.color = dark
        c.drawRoundRect(RectF(64f, 104f, w - 64f, 168f), 32f, 32f, fill)
        for (cx in floatArrayOf(w * 0.38f, w * 0.62f)) {
            fill.color = Color.parseColor("#FFFBEF")
            c.drawCircle(cx, 136f, 20f, fill)
            line.strokeWidth = 4f
            for (i in 0 until 6) {
                val a = Math.toRadians(i * 60.0)
                c.drawLine(cx, 136f, cx + (cos(a) * 18f).toFloat(), 136f + (sin(a) * 18f).toFloat(), line)
            }
            fill.color = dark
            c.drawCircle(cx, 136f, 7f, fill)
        }
        return b
    }

    /** Marca de reproducción sobre miniaturas de video. */
    fun withPlay(src: Bitmap): Bitmap {
        val m = src.copy(Bitmap.Config.ARGB_8888, true) ?: return src
        val c = Canvas(m)
        val cx = m.width / 2f
        val cy = m.height / 2f
        val r = min(m.width, m.height) * 0.075f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(110, 0, 0, 0) }
        c.drawCircle(cx, cy, r, p)
        p.color = Color.WHITE
        val path = Path().apply {
            moveTo(cx - r * 0.3f, cy - r * 0.5f); lineTo(cx - r * 0.3f, cy + r * 0.5f); lineTo(cx + r * 0.55f, cy); close()
        }
        c.drawPath(path, p)
        return m
    }
}
