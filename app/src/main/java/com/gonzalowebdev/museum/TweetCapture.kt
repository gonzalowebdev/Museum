package com.gonzalowebdev.museum

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.StaticLayout
import android.text.TextPaint
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.math.min

data class TweetData(val author: String, val handle: String, val text: String, val date: String)

/** Guarda un tuit como la captura rectangular de cómo se ve de verdad. */
object TweetCapture {
    private const val CHROME =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    private val rx = Regex("(?:twitter|x)\\.com/([^/?#]+)/status(?:es)?/(\\d+)")

    fun idOf(url: String): String? = rx.find(url)?.groupValues?.get(2)

    /** Autor, usuario, texto y fecha vía oEmbed público de X. */
    suspend fun oembed(url: String): TweetData? = withContext(Dispatchers.IO) {
        try {
            val api = "https://publish.twitter.com/oembed?omit_script=1&dnt=true&url=" + URLEncoder.encode(url, "UTF-8")
            val c = URL(api).openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.setRequestProperty("User-Agent", CHROME)
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val html = j.optString("html").replace(Regex("<br\\s*/?>"), "\n")
            val doc = Jsoup.parse(html)
            val text = (doc.select("blockquote p").first()?.wholeText() ?: "")
                .replace(Regex("\\s*pic\\.(twitter|x)\\.com/\\S+"), "")
                .replace(Regex("\\s*https://t\\.co/\\S+"), "").trim()
            val date = doc.select("blockquote > a").last()?.text().orEmpty()
            val handle = j.optString("author_url").substringAfterLast('/')
            TweetData(j.optString("author_name"), if (handle.isBlank()) "" else "@$handle", text, date)
        } catch (_: Exception) {
            null
        }
    }

    private const val RECT_JS = """
(function(){var f=document.querySelector('iframe');var r=null;
if(f){var b=f.getBoundingClientRect();r=[b.left,b.top,b.width,b.height];}
return JSON.stringify({d:window.__done||0,r:r});})()
"""

    /** Renderiza el widget real de X en un WebView oculto (detrás de la pantalla) y le saca una foto. */
    suspend fun webCapture(root: ViewGroup, tweetId: String): Bitmap? = withContext(Dispatchers.Main) {
        withTimeoutOrNull(30_000L) {
            suspendCancellableCoroutine<Bitmap?> { cont ->
                val handler = Handler(Looper.getMainLooper())
                val dens = root.resources.displayMetrics.density
                val wPx = min(root.width, (620 * dens).toInt()).coerceAtLeast(400)
                val hPx = (2400 * dens / 2.6f).toInt().coerceAtLeast(1600)
                val wv = WebView(root.context)
                var done = false
                var attempts = 0
                var lastH = -1f
                var stable = 0

                fun finish(b: Bitmap?) {
                    if (done) return
                    done = true
                    handler.removeCallbacksAndMessages(null)
                    runCatching { root.removeView(wv); wv.destroy() }
                    if (cont.isActive) cont.resume(b)
                }

                fun grab(r: List<Float>) {
                    try {
                        val full = Bitmap.createBitmap(wv.width, wv.height, Bitmap.Config.ARGB_8888)
                        wv.draw(Canvas(full))
                        val x = (r[0] * dens).toInt().coerceIn(0, full.width - 1)
                        val y = (r[1] * dens).toInt().coerceIn(0, full.height - 1)
                        val w = (r[2] * dens).toInt().coerceAtMost(full.width - x)
                        val h = (r[3] * dens).toInt().coerceAtMost(full.height - y)
                        if (w < 50 || h < 50) { finish(null); return }
                        val crop = Bitmap.createBitmap(full, x, y, w, h)
                        full.recycle()
                        finish(if (isBlank(crop)) null else rounded(crop, 14f * dens))
                    } catch (e: Exception) {
                        finish(null)
                    }
                }

                fun probe() {
                    if (done) return
                    wv.evaluateJavascript(RECT_JS) { raw ->
                        attempts++
                        try {
                            val o = JSONObject(org.json.JSONTokener(raw).nextValue() as String)
                            val arr = o.optJSONArray("r")
                            if (o.optInt("d") == 1 && arr != null && arr.optDouble(3) > 80) {
                                val h = arr.getDouble(3).toFloat()
                                if (h == lastH) stable++ else { stable = 0; lastH = h }
                                if (stable >= 2) {
                                    grab(listOf(arr.getDouble(0).toFloat(), arr.getDouble(1).toFloat(), arr.getDouble(2).toFloat(), h))
                                    return@evaluateJavascript
                                }
                            }
                        } catch (_: Exception) {
                        }
                        if (attempts >= 45) finish(null) else handler.postDelayed({ probe() }, 700)
                    }
                }

                wv.settings.javaScriptEnabled = true
                wv.settings.domStorageEnabled = true
                wv.settings.userAgentString = CHROME
                wv.setBackgroundColor(Color.WHITE)
                wv.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, u: String) {
                        handler.postDelayed({ probe() }, 1200)
                    }
                }
                // detrás del contenido de la app: se dibuja, pero no se ve
                root.addView(wv, 0, FrameLayout.LayoutParams(wPx, hPx))
                cont.invokeOnCancellation { handler.post { runCatching { root.removeView(wv); wv.destroy() } } }
                val page = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>html,body{margin:0;background:#fff}#c{width:550px;max-width:100%;margin:0 auto;padding-top:8px}</style></head><body>
<div id="c"></div><script>
function go(){twttr.widgets.createTweet('$tweetId',document.getElementById('c'),{dnt:true,conversation:'none',cards:'visible',align:'center',width:550})
.then(function(el){window.__done=el?1:-1;});}
</script><script async src="https://platform.twitter.com/widgets.js" onload="go()"></script></body></html>"""
                wv.loadDataWithBaseURL("https://platform.twitter.com/", page, "text/html", "utf-8", null)
            }
        }
    }

    private fun isBlank(b: Bitmap): Boolean {
        val first = b.getPixel(b.width / 2, b.height / 2)
        var same = 0
        var n = 0
        for (i in 1..14) for (j in 1..14) {
            val p = b.getPixel(b.width * i / 15, b.height * j / 15)
            n++
            if (p == first || (p == Color.WHITE && first == Color.WHITE)) same++
        }
        return same >= n - 2
    }

    private fun rounded(src: Bitmap, r: Float): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawRoundRect(RectF(0f, 0f, src.width.toFloat(), src.height.toFloat()), r, r, p)
        p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
        c.drawBitmap(src, 0f, 0f, p)
        return out
    }

    /** Respaldo si el widget no carga: la misma información dibujada como un tuit. */
    fun card(d: TweetData, media: Bitmap?): Bitmap {
        val w = 720
        val pad = 40
        val ink = Color.parseColor("#0F1419")
        val gray = Color.parseColor("#536471")
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 38f }
        val layout = StaticLayout.Builder.obtain(d.text.ifBlank { " " }, 0, d.text.ifBlank { " " }.length, textPaint, w - pad * 2)
            .setLineSpacing(0f, 1.15f).build()
        val mediaH = media?.let { ((w - pad * 2) * it.height / it.width.toFloat()).toInt().coerceAtMost(900) } ?: 0
        val h = pad + 96 + 20 + layout.height + (if (media != null) 24 + mediaH else 0) + 28 + 36 + pad
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val box = RectF(2f, 2f, w - 2f, h - 2f)
        c.drawRoundRect(box, 36f, 36f, fill)
        fill.style = Paint.Style.STROKE; fill.strokeWidth = 3f; fill.color = Color.parseColor("#CFD9DE")
        c.drawRoundRect(box, 36f, 36f, fill)
        fill.style = Paint.Style.FILL
        fill.color = Color.HSVToColor(floatArrayOf(((d.handle.hashCode() and 0x7fffffff) % 360).toFloat(), 0.45f, 0.6f))
        c.drawCircle(pad + 32f, pad + 40f, 32f, fill)
        val ini = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 34f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
        c.drawText(d.author.take(1).uppercase(), pad + 32f, pad + 52f, ini)
        val name = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 34f; typeface = Typeface.DEFAULT_BOLD }
        c.drawText(d.author.take(28), pad + 84f, pad + 34f, name)
        val hp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = gray; textSize = 30f }
        c.drawText(d.handle.take(30), pad + 84f, pad + 70f, hp)
        var y = pad + 96f + 20f
        c.save(); c.translate(pad.toFloat(), y); layout.draw(c); c.restore()
        y += layout.height
        if (media != null) {
            y += 24f
            val dstR = RectF(pad.toFloat(), y, (w - pad).toFloat(), y + mediaH)
            val clip = Path().apply { addRoundRect(dstR, 28f, 28f, Path.Direction.CW) }
            c.save(); c.clipPath(clip); c.drawBitmap(media, null, dstR, Paint(Paint.FILTER_BITMAP_FLAG)); c.restore()
            y += mediaH
        }
        val dp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = gray; textSize = 28f }
        c.drawText(d.date, pad.toFloat(), y + 28f + 20f, dp)
        val xp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 34f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.RIGHT }
        c.drawText("X", (w - pad).toFloat(), y + 28f + 20f, xp)
        return bmp
    }
}
