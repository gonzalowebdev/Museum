package com.gonzalowebdev.museum

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume
import kotlin.math.min

/**
 * Guarda una publicación como imagen sin depender de ninguna API: la dibuja en un WebView que queda
 * oculto detrás de la pantalla, le saca una captura y recorta justo la foto o el cuadro del video.
 * Si la página muestra la imagen original, se usa esa en su tamaño real; si no, se usa la captura.
 */
object PageCapture {
    private const val DESKTOP =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    private const val MOBILE =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    data class Shot(val bitmap: Bitmap, val src: String, val user: String, val caption: String, val video: Boolean)

    suspend fun instagram(root: ViewGroup, code: String): Shot? {
        val tries = listOf(
            "https://www.instagram.com/p/$code/embed/captioned/" to DESKTOP,
            "https://www.instagram.com/p/$code/embed/" to MOBILE,
            "https://www.instagram.com/p/$code/" to DESKTOP
        )
        for ((u, ua) in tries) {
            val s = capture(root, u, ua) ?: continue
            val orig = if (s.src.isNotBlank()) MetaFetcher.fetchBitmap(s.src) else null
            return if (orig != null) s.copy(bitmap = orig) else s
        }
        return null
    }

    private const val PROBE = """
(function(){
try{
var dl=document.querySelectorAll('[role="dialog"],[aria-modal="true"]');
for(var i=0;i<dl.length;i++){if(dl[i].parentNode){dl[i].parentNode.removeChild(dl[i]);}}
var all=document.querySelectorAll('div,section,header,footer,nav');
for(var j=0;j<all.length;j++){var el=all[j];var cs=getComputedStyle(el);
if((cs.position==='fixed'||cs.position==='sticky')&&!el.querySelector('img.EmbeddedMediaImage')&&!el.querySelector('video')&&!el.querySelector('article')){el.style.display='none';}}
}catch(e){}
function R(e){var b=e.getBoundingClientRect();return [b.left+window.pageXOffset,b.top+window.pageYOffset,b.width,b.height];}
var sels=['.EmbeddedMedia','img.EmbeddedMediaImage','article video','article img','video','img[src*="cdninstagram"],img[src*="scontent"],img[src*="fbcdn"]'];
var best=null;
for(var s=0;s<sels.length&&!best;s++){var els=document.querySelectorAll(sels[s]);var ba=0;
for(var k=0;k<els.length;k++){var e2=els[k];var b=e2.getBoundingClientRect();
if(b.width<220||b.height<160)continue;
var sr=(e2.currentSrc||e2.src||'');
if(e2.tagName==='IMG'&&(!(e2.complete&&e2.naturalWidth>0)||sr.indexOf('/rsrc')>-1))continue;
var a=b.width*b.height;if(a>ba){ba=a;best=e2;}}}
var o={ok:best?1:0,iw:window.innerWidth};
if(best){o.r=R(best);var src2='';
if(best.tagName==='VIDEO'){src2=best.poster||'';}
else if(best.tagName==='IMG'){src2=best.currentSrc||best.src||'';}
else{var inner=best.querySelector('img');if(inner){src2=inner.currentSrc||inner.src||'';}}
o.src=src2;}
var u=document.querySelector('.UsernameText')||document.querySelector('.CaptionUsername');o.user=u?(u.innerText||''):'';
var c=document.querySelector('.Caption');o.cap=c?(c.innerText||''):'';
o.video=!!document.querySelector('video')||/\/(reel|tv)\//.test(location.href);
return JSON.stringify(o);})()
"""

    private suspend fun capture(root: ViewGroup, url: String, ua: String, maxMs: Long = 11_000L): Shot? =
        withContext(Dispatchers.Main) {
            withTimeoutOrNull(maxMs + 6_000L) {
                suspendCancellableCoroutine<Shot?> { cont ->
                    val handler = Handler(Looper.getMainLooper())
                    val dens = root.resources.displayMetrics.density
                    val wPx = min(root.width, (560 * dens).toInt()).coerceAtLeast(400)
                    runCatching {
                        CookieManager.getInstance().removeAllCookies(null)
                        WebStorage.getInstance().deleteAllData()
                    }
                    val wv = WebView(root.context)
                    var done = false
                    var started = false
                    var lastKey = ""
                    var stable = 0
                    val t0 = SystemClock.uptimeMillis()

                    fun finish(s: Shot?) {
                        if (done) return
                        done = true
                        handler.removeCallbacksAndMessages(null)
                        runCatching { root.removeView(wv); wv.destroy() }
                        if (cont.isActive) cont.resume(s)
                    }

                    fun grab(o: JSONObject) {
                        try {
                            val r = o.getJSONArray("r")
                            val iw = o.optDouble("iw", 0.0).toFloat().coerceAtLeast(1f)
                            val scale = wv.width / iw
                            val full = Bitmap.createBitmap(wv.width, wv.height, Bitmap.Config.ARGB_8888)
                            wv.draw(Canvas(full))
                            val x = (r.getDouble(0) * scale).toInt().coerceIn(0, full.width - 1)
                            val y = (r.getDouble(1) * scale).toInt().coerceIn(0, full.height - 1)
                            val w = min((r.getDouble(2) * scale).toInt(), full.width - x)
                            val h = min((r.getDouble(3) * scale).toInt(), full.height - y)
                            if (w < 150 || h < 150) { finish(null); return }
                            val crop = Bitmap.createBitmap(full, x, y, w, h)
                            full.recycle()
                            if (isBlank(crop)) { finish(null); return }
                            finish(Shot(crop, o.optString("src"), o.optString("user"), o.optString("cap"), o.optBoolean("video")))
                        } catch (e: Exception) {
                            finish(null)
                        }
                    }

                    fun probe() {
                        if (done) return
                        wv.evaluateJavascript(PROBE) { raw ->
                            val o: JSONObject? = try {
                                JSONObject(JSONTokener(raw).nextValue() as String)
                            } catch (_: Exception) {
                                null
                            }
                            if (o != null && o.optInt("ok") == 1) {
                                val r = o.getJSONArray("r")
                                val key = "${r.optInt(0)}_${r.optInt(1)}_${r.optInt(2)}_${r.optInt(3)}"
                                if (key == lastKey) stable++ else { stable = 0; lastKey = key }
                                if (stable >= 1) {
                                    grab(o)
                                    return@evaluateJavascript
                                }
                            }
                            if (SystemClock.uptimeMillis() - t0 > maxMs) finish(null)
                            else handler.postDelayed({ probe() }, 400)
                        }
                    }

                    wv.settings.javaScriptEnabled = true
                    wv.settings.domStorageEnabled = true
                    wv.settings.userAgentString = ua
                    wv.settings.useWideViewPort = true
                    wv.settings.loadWithOverviewMode = true
                    wv.setBackgroundColor(Color.BLACK)
                    wv.webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView, u: String, favicon: Bitmap?) {
                            if (!started) {
                                started = true
                                handler.postDelayed({ probe() }, 800)
                            }
                        }

                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val u = request.url.toString()
                            return u.contains("/accounts/login") || u.contains("/accounts/emailsignup")
                        }

                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                            if (request.isForMainFrame) finish(null)
                        }
                    }
                    // detrás del contenido de la app: se dibuja, pero no se ve
                    root.addView(wv, 0, FrameLayout.LayoutParams(wPx, 3200))
                    cont.invokeOnCancellation { handler.post { runCatching { root.removeView(wv); wv.destroy() } } }
                    wv.loadUrl(url, mapOf("Accept-Language" to "en-US,en;q=0.9"))
                }
            }
        }

    private fun isBlank(b: Bitmap): Boolean {
        val first = b.getPixel(b.width / 2, b.height / 2)
        var same = 0
        var n = 0
        for (i in 1..14) for (j in 1..14) {
            n++
            if (b.getPixel(b.width * i / 15, b.height * j / 15) == first) same++
        }
        return same >= n - 2
    }
}
