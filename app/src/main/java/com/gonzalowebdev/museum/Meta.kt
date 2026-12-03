package com.gonzalowebdev.museum

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.Jsoup
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.coroutines.resume

data class Meta(val title: String, val site: String, val description: String, val image: String, val video: Boolean)

private val igRegex = Regex("instagram\\.com/(?:[^/?#]+/)?(p|reel|reels|tv)/([A-Za-z0-9_-]+)")
private val igDesc = Regex(
    "^\\s*([\\d.,KMkm]+)\\s+(?:likes?|me gusta)(?:,\\s*([\\d.,KMkm]+)\\s+(?:comments?|comentarios))?\\s*-\\s*(.+?)\\s+(?:on|el)\\s+(.+?):\\s*[\"“](.*)[\"”]\\.?\\s*$",
    setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
)

fun hostOf(u: String): String =
    runCatching { URI(u).host?.removePrefix("www.") }.getOrNull().orEmpty().ifBlank { u }

/** Quita parámetros de seguimiento de los enlaces de Instagram (?igsh=...) */
fun normalizeUrl(u: String): String {
    if (hostOf(u).endsWith("instagram.com")) {
        val m = igRegex.find(u)
        if (m != null) {
            val kind = if (m.groupValues[1] == "reels") "reel" else m.groupValues[1]
            return "https://www.instagram.com/$kind/${m.groupValues[2]}/"
        }
    }
    return u
}

object MetaFetcher {
    private const val FB = "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"
    private const val TW = "Twitterbot/1.0"
    private const val CHROME =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    suspend fun fetch(ctx: Context, rawUrl: String): Meta = withContext(Dispatchers.IO) {
        val url = normalizeUrl(rawUrl)
        val host = hostOf(url)
        val ig = host.endsWith("instagram.com")
        var title = ""
        var site = ""
        var desc = ""
        var image = ""
        var video = ig && Regex("/(reel|reels|tv)/").containsMatchIn(url)

        fun take(t: String, d: String, i: String, v: Boolean) {
            if (title.isBlank() && !genericIg(t)) title = t
            if (desc.isBlank() && !genericIg(d)) desc = d
            if (image.isBlank() && !genericImg(i)) image = i
            video = video || v
        }
        fun complete() = title.isNotBlank() && desc.isNotBlank() && image.isNotBlank()

        // 1) Instagram: un WebView oculto (motor de Chrome) es el único que Instagram trata como navegador real
        if (ig) {
            val code = igRegex.find(url)?.groupValues?.get(2)
            val pages = listOfNotNull(url, code?.let { "https://www.instagram.com/p/$it/embed/captioned/" })
            for (u in pages) {
                if (complete()) break
                val o = web(ctx, u) ?: continue
                val user = o.optString("user")
                val cap = o.optString("cap").removePrefix(user).trim()
                    .replace(Regex("\\s*View all \\d+[\\d.,]* comments.*$", RegexOption.DOT_MATCHES_ALL), "").trim()
                val img = o.optString("image").ifBlank { o.optString("embImg") }
                    .ifBlank { o.optString("bestImg") }.ifBlank { o.optString("poster") }
                val vid = o.optString("type").contains("video") || o.optString("video").isNotBlank() || o.optBoolean("hasVideo")
                take(
                    o.optString("title").ifBlank { if (user.isNotBlank()) "$user on Instagram" else "" },
                    o.optString("desc").ifBlank { cap },
                    img, vid
                )
            }
        }

        // 2) Lectura directa de la página (anda bien en TikTok, YouTube, Pinterest, etc.)
        if (!complete()) {
            for (ua in listOf(FB, TW, CHROME)) {
                if (complete()) break
                val m = og(url, ua) ?: continue
                if (site.isBlank()) site = m.site
                take(m.title, m.description, m.image, m.video)
            }
        }

        // 3) Instagram: vista embed por Jsoup, y para cualquier sitio sin imagen, un WebView
        if (ig && !complete()) {
            embed(url)?.let { e -> take(e.title, e.description, e.image, e.video) }
        }
        if (!ig && image.isBlank()) {
            web(ctx, url)?.let { o ->
                take(
                    o.optString("title"), o.optString("desc"),
                    o.optString("image").ifBlank { o.optString("poster") },
                    o.optString("type").contains("video")
                )
            }
        }

        if (ig) {
            title = igTitle(title)
            desc = igDescription(desc)
            site = "Instagram"
        }
        Meta(title, site.ifBlank { host }, desc, image, video)
    }

    private val SCRIPT = """
(function(){
function m(p){var e=document.querySelector('meta[property="'+p+'"]')||document.querySelector('meta[name="'+p+'"]');return e?(e.getAttribute('content')||''):'';}
var o={title:m('og:title'),desc:m('og:description')||m('description'),image:m('og:image')||m('twitter:image'),type:m('og:type'),video:m('og:video'),t:document.title};
if(o.image){try{o.image=new URL(o.image,location.href).href;}catch(e){}}
var ei=document.querySelector('img.EmbeddedMediaImage');if(ei){o.embImg=ei.getAttribute('src')||'';}
var c=document.querySelector('.Caption');if(c){o.cap=c.innerText||'';}
var u=document.querySelector('.UsernameText')||document.querySelector('.CaptionUsername');if(u){o.user=u.innerText||'';}
var imgs=document.querySelectorAll('img');var best='';var bw=0;
for(var i=0;i<imgs.length;i++){var im=imgs[i];var s=im.currentSrc||im.src||'';var w=im.naturalWidth||0;
if(w>=300&&(s.indexOf('cdninstagram')>-1||s.indexOf('scontent')>-1||s.indexOf('fbcdn')>-1)&&w>bw){bw=w;best=s;}}
o.bestImg=best;
var v=document.querySelector('video');o.hasVideo=!!v;if(v&&v.poster){o.poster=v.poster;}
return JSON.stringify(o);})()
"""

    private fun parse(raw: String?): JSONObject? = try {
        if (raw == null || raw == "null") null else JSONObject(JSONTokener(raw).nextValue() as String)
    } catch (_: Exception) {
        null
    }

    /** Carga la página en un WebView sin pantalla y devuelve las metaetiquetas que ve un navegador real. */
    private suspend fun web(ctx: Context, url: String): JSONObject? = withContext(Dispatchers.Main) {
        withTimeoutOrNull(25_000L) {
            suspendCancellableCoroutine<JSONObject?> { cont ->
                val handler = Handler(Looper.getMainLooper())
                val wv = WebView(ctx.applicationContext)
                var done = false
                var started = false
                var attempts = 0

                fun finish(o: JSONObject?) {
                    if (done) return
                    done = true
                    handler.removeCallbacksAndMessages(null)
                    runCatching { wv.stopLoading(); wv.destroy() }
                    if (cont.isActive) cont.resume(o)
                }

                fun probe() {
                    if (done) return
                    wv.evaluateJavascript(SCRIPT) { raw ->
                        val o = parse(raw)
                        attempts++
                        val good = o != null && listOf("image", "embImg", "bestImg", "poster").any {
                            o.optString(it).isNotBlank() && !genericImg(o.optString(it))
                        }
                        if (good || attempts >= 4) finish(o) else handler.postDelayed({ probe() }, 1500)
                    }
                }

                wv.settings.javaScriptEnabled = true
                wv.settings.domStorageEnabled = true
                wv.settings.userAgentString = CHROME
                wv.layout(0, 0, 1080, 1920)
                wv.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, u: String) {
                        if (!started) {
                            started = true
                            handler.postDelayed({ probe() }, 1200)
                        }
                    }

                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        if (request.isForMainFrame) finish(null)
                    }
                }
                cont.invokeOnCancellation { handler.post { runCatching { wv.destroy() } } }
                wv.loadUrl(url, mapOf("Accept-Language" to "en-US,en;q=0.9"))
            }
        }
    }

    private fun genericIg(s: String): Boolean =
        s.isBlank() || s.startsWith("Welcome back to Instagram") || s.contains("Sign in to check out") ||
            s.contains("Create an account or log in") || s.equals("Instagram", true) || s.contains("Login • Instagram")

    private fun genericImg(s: String): Boolean = s.isNotBlank() && (s.contains("rsrc.php") || s.contains("/rsrc/"))

    private fun og(url: String, ua: String): Meta? {
        return try {
            val doc = Jsoup.connect(url).userAgent(ua)
                .header("Accept-Language", "en-US,en;q=0.9")
                .timeout(8000).followRedirects(true).get()
            fun m(p: String, abs: Boolean = false): String {
                val attr = if (abs) "abs:content" else "content"
                return doc.select("meta[property=$p]").attr(attr).ifBlank { doc.select("meta[name=$p]").attr(attr) }
            }
            val video = m("og:type").contains("video") || m("og:video").isNotBlank()
            Meta(
                m("og:title").ifBlank { doc.title() },
                m("og:site_name"),
                m("og:description").ifBlank { m("description") },
                m("og:image", true).ifBlank { m("twitter:image", true) },
                video
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun embed(url: String): Meta? {
        val m = igRegex.find(url) ?: return null
        return try {
            val doc = Jsoup.connect("https://www.instagram.com/p/${m.groupValues[2]}/embed/captioned/")
                .userAgent(CHROME).timeout(8000).get()
            var img = doc.select("img.EmbeddedMediaImage").attr("abs:src")
            if (img.isBlank()) {
                Regex("\"display_url\"\\s*:\\s*\"([^\"]+)\"").find(doc.html())?.let {
                    img = it.groupValues[1].replace("\\u0026", "&").replace("\\/", "/")
                }
            }
            val user = doc.select(".UsernameText, .CaptionUsername").first()?.text().orEmpty()
            val cap = doc.select(".Caption").first()?.let { el ->
                el.select(".CaptionUsername, .CaptionComments").remove()
                el.text()
            }.orEmpty()
            val video = m.groupValues[1] != "p" || doc.select(".EmbeddedMediaVideo, video").isNotEmpty()
            Meta(if (user.isNotBlank()) "$user on Instagram" else "", "Instagram", cap, img, video)
        } catch (_: Exception) {
            null
        }
    }

    private fun igTitle(t: String): String {
        val i = t.indexOf(" on Instagram").takeIf { it > 0 } ?: t.indexOf(" en Instagram")
        if (i > 0) return t.substring(0, i) + " on Instagram"
        return if (t.isBlank() || t.equals("Instagram", true) || t.contains("Login", true)) "" else t
    }

    private fun esDate(d: String): String = try {
        val parsed = SimpleDateFormat("MMMM d, yyyy", Locale.US).parse(d.trim())
        SimpleDateFormat("d MMM yyyy", Locale("es", "AR")).format(parsed!!)
    } catch (_: Exception) {
        d
    }

    /** "1,267 likes, 25 comments - user on November 23, 2026: "texto"" -> "user · fecha · likes · comentarios\n\ntexto" */
    private fun igDescription(raw: String): String {
        val m = igDesc.find(raw.trim()) ?: return raw
        val (likes, comments, user, date, caption) = m.destructured
        val head = listOfNotNull(
            user.trim(), esDate(date), "$likes me gusta",
            if (comments.isNotBlank()) "$comments comentarios" else null
        ).joinToString(" · ")
        return head + "\n\n" + caption.trim()
    }

    /** Baja una imagen remota a memoria (máx. ~1200 px de ancho). */
    suspend fun fetchBitmap(remote: String): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
        try {
            val c = URL(remote).openConnection() as HttpURLConnection
            c.connectTimeout = 10000
            c.readTimeout = 15000
            c.setRequestProperty("User-Agent", CHROME)
            val bytes = c.inputStream.use { it.readBytes() }
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            var sample = 1
            while (o.outWidth / (sample * 2) >= 1200) sample *= 2
            val d = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, d)
        } catch (_: Exception) {
            null
        }
    }

    /** Descarga la miniatura al almacenamiento de la app (los links de la CDN de Instagram caducan). */
    suspend fun downloadThumb(ctx: Context, remote: String, id: Long): String = withContext(Dispatchers.IO) {
        try {
            val dir = File(ctx.filesDir, "thumbs").apply { mkdirs() }
            val f = File(dir, "t_${id}_${System.currentTimeMillis()}")
            val c = URL(remote).openConnection() as HttpURLConnection
            c.connectTimeout = 10000
            c.readTimeout = 15000
            c.setRequestProperty("User-Agent", CHROME)
            c.inputStream.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            if (f.length() < 500) { f.delete(); remote } else f.absolutePath
        } catch (_: Exception) {
            remote
        }
    }
}
