package com.gonzalowebdev.museum

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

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

    suspend fun fetch(rawUrl: String): Meta = withContext(Dispatchers.IO) {
        val url = normalizeUrl(rawUrl)
        val host = hostOf(url)
        val ig = host.endsWith("instagram.com")
        var title = ""
        var site = ""
        var desc = ""
        var image = ""
        var video = ig && Regex("/(reel|reels|tv)/").containsMatchIn(url)

        for (ua in listOf(FB, TW, CHROME)) {
            if (title.isNotBlank() && desc.isNotBlank() && image.isNotBlank()) break
            val m = og(url, ua) ?: continue
            if (title.isBlank()) title = m.title
            if (site.isBlank()) site = m.site
            if (desc.isBlank()) desc = m.description
            if (image.isBlank()) image = m.image
            video = video || m.video
        }

        if (ig) {
            title = igTitle(title)
            desc = igDescription(desc)
            if (image.isBlank() || desc.isBlank() || title.isBlank()) {
                embed(url)?.let { e ->
                    if (image.isBlank()) image = e.image
                    if (desc.isBlank()) desc = e.description
                    if (title.isBlank()) title = e.title
                    video = video || e.video
                }
            }
            site = "Instagram"
        }
        Meta(title, site.ifBlank { host }, desc, image, video)
    }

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
        val i = t.indexOf(" on Instagram")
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
