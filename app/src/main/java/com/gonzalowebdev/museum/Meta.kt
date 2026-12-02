package com.gonzalowebdev.museum

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.net.URI

data class Meta(val title: String, val site: String, val description: String, val image: String)

fun hostOf(u: String): String =
    runCatching { URI(u).host?.removePrefix("www.") }.getOrNull().orEmpty().ifBlank { u }

object MetaFetcher {
    private val agents = listOf(
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36",
        "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"
    )

    suspend fun fetch(url: String): Meta = withContext(Dispatchers.IO) {
        val host = hostOf(url)
        for (ua in agents) {
            try {
                val doc = Jsoup.connect(url).userAgent(ua).timeout(10000).followRedirects(true).get()
                fun og(p: String, abs: Boolean = false): String {
                    val attr = if (abs) "abs:content" else "content"
                    return doc.select("meta[property=$p]").attr(attr)
                        .ifBlank { doc.select("meta[name=$p]").attr(attr) }
                }
                val title = og("og:title").ifBlank { doc.title() }
                val image = og("og:image", true).ifBlank { og("twitter:image", true) }
                if (title.isNotBlank() || image.isNotBlank()) {
                    val site = og("og:site_name").ifBlank { host }
                    val desc = og("og:description").ifBlank { og("description") }
                    return@withContext Meta(title, site, desc, image)
                }
            } catch (_: Exception) {
            }
        }
        Meta("", host, "", "")
    }
}
