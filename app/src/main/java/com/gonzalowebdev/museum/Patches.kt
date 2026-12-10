package com.gonzalowebdev.museum

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

enum class PatchKind { Instagram, YouTube, Reddit, Pinterest, TikTok, X, Facebook, Spotify, Web, Photo, Video, Note, Cassette }

private val PNavy = Color(0xFF1A2B63)
private val PPaper = Color(0xFFFBF6E8)
private val PRed = Color(0xFFE8452C)
private val POrange = Color(0xFFF28A1E)
private val PMustard = Color(0xFFF6BE45)
private val PBlue = Color(0xFF1F6FC2)
private val PGreen = Color(0xFF2E9E5B)
private val PTeal = Color(0xFF2FB3B3)

fun patchKind(item: Item): PatchKind = when {
    item.isNote -> PatchKind.Note
    item.isAudio -> PatchKind.Cassette
    item.isVideoFile -> PatchKind.Video
    item.isImage -> PatchKind.Photo
    else -> {
        val h = hostOf(item.url).lowercase()
        when {
            h.contains("instagram") -> PatchKind.Instagram
            h.contains("youtu") -> PatchKind.YouTube
            h.contains("reddit") -> PatchKind.Reddit
            h.contains("pinterest") || h.contains("pin.it") -> PatchKind.Pinterest
            h.contains("tiktok") -> PatchKind.TikTok
            h == "x.com" || h.contains("twitter") || h == "t.co" -> PatchKind.X
            h.contains("facebook") || h.contains("fb.") -> PatchKind.Facebook
            h.contains("spotify") -> PatchKind.Spotify
            else -> PatchKind.Web
        }
    }
}

fun patchLabel(item: Item): String = hostOf(item.url).removePrefix("www.").take(22)

/** Comienzo del título, para reconocer el recuerdo debajo del parche. */
fun displayTitle(item: Item): String {
    var t = item.title.trim()
    for (s in listOf(" on Instagram", " en X", " en TikTok", " - YouTube")) t = t.removeSuffix(s)
    if (item.isNote && t.isBlank()) t = item.description.trim().lineSequence().firstOrNull().orEmpty()
    if (t.isBlank() || t.equals(item.site, true)) {
        t = when {
            item.isImage -> "Imagen"
            item.isVideoFile -> "Video"
            item.isAudio -> "Cassette"
            item.isNote -> "Nota"
            else -> hostOf(item.url).removePrefix("www.")
        }
    }
    return t
}

private fun DrawScope.stamp(
    tm: TextMeasurer, text: String, cx: Float, cy: Float, size: Float, color: Color, font: FontFamily,
    maxW: Float = Float.MAX_VALUE, shadow: Color? = null, shadowDx: Float = 0f, outline: Color? = null, outlineW: Float = 0f
) {
    var sz = size
    var layout = tm.measure(text, TextStyle(fontFamily = font, fontSize = sz.toSp()), maxLines = 1, softWrap = false)
    if (layout.size.width > maxW) {
        sz *= maxW / layout.size.width
        layout = tm.measure(text, TextStyle(fontFamily = font, fontSize = sz.toSp()), maxLines = 1, softWrap = false)
    }
    val tl = Offset(cx - layout.size.width / 2f, cy - layout.size.height / 2f)
    if (outline != null) for (a in 0 until 8) {
        val ang = a * 0.785398f
        drawText(layout, color = outline, topLeft = tl + Offset(cos(ang) * outlineW, sin(ang) * outlineW))
    }
    if (shadow != null) drawText(layout, color = shadow, topLeft = tl + Offset(shadowDx, shadowDx))
    drawText(layout, color = color, topLeft = tl)
}

private fun DrawScope.frame(p: Float, so: Float) {
    val r = p * 0.13f
    drawRoundRect(PNavy, Offset(so, so), Size(p, p), CornerRadius(r))
    drawRoundRect(PPaper, Offset.Zero, Size(p, p), CornerRadius(r))
    val w = p * 0.045f
    drawRoundRect(PNavy, Offset(w / 2, w / 2), Size(p - w, p - w), CornerRadius(r), style = Stroke(w))
    val i = p * 0.085f
    drawRoundRect(PNavy, Offset(i, i), Size(p - 2 * i, p - 2 * i), CornerRadius(r * 0.55f), style = Stroke(p * 0.012f))
}

/** Parche cuadrado con el logo del sitio en estilo vintage. Todos del mismo tamaño. */
@Composable
fun PatchArt(kind: PatchKind, label: String, modifier: Modifier = Modifier) {
    val tm = rememberTextMeasurer()
    Canvas(modifier.aspectRatio(1f)) {
        val so = size.minDimension * 0.045f
        val p = size.minDimension - so
        frame(p, so)
        when (kind) {
            PatchKind.Instagram -> {
                val cols = listOf(PRed, PMustard, PGreen, PBlue)
                for ((i, c) in cols.withIndex()) drawRect(c, Offset(p * 0.44f, p * (0.17f + i * 0.075f)), Size(p * 0.43f, p * 0.075f))
                val cs = p * 0.34f
                val cx = p * 0.13f
                val cy = p * 0.14f
                drawRoundRect(PPaper, Offset(cx, cy), Size(cs, cs), CornerRadius(p * 0.08f))
                drawRoundRect(PNavy, Offset(cx, cy), Size(cs, cs), CornerRadius(p * 0.08f), style = Stroke(p * 0.05f))
                drawCircle(PNavy, p * 0.075f, Offset(cx + cs / 2, cy + cs / 2 + p * 0.01f), style = Stroke(p * 0.04f))
                drawCircle(PNavy, p * 0.02f, Offset(cx + cs * 0.78f, cy + cs * 0.22f))
                stamp(tm, "Instagram", p * 0.5f, p * 0.69f, p * 0.2f, PNavy, FontStamp, maxW = p * 0.8f)
            }
            PatchKind.YouTube -> {
                val l = p * 0.12f
                val t = p * 0.22f
                val w = p * 0.76f
                val h = p * 0.50f
                drawRoundRect(PPaper, Offset(l, t), Size(w, h), CornerRadius(p * 0.14f))
                for (i in 0 until 5) drawRect(PRed, Offset(l + p * 0.07f, t + p * 0.07f + i * p * 0.085f), Size(w - p * 0.14f, p * 0.045f))
                drawRoundRect(PNavy, Offset(l, t), Size(w, h), CornerRadius(p * 0.14f), style = Stroke(p * 0.045f))
                stamp(tm, "YouTube", p * 0.5f, t + h / 2f, p * 0.19f, PNavy, FontStamp, maxW = p * 0.62f, outline = PPaper, outlineW = p * 0.018f)
            }
            PatchKind.Reddit -> {
                drawCircle(PRed, p * 0.1f, Offset(p * 0.27f, p * 0.40f))
                drawCircle(PRed, p * 0.1f, Offset(p * 0.73f, p * 0.40f))
                drawCircle(PRed, p * 0.28f, Offset(p * 0.5f, p * 0.60f))
                val ant = Path().apply { moveTo(p * 0.55f, p * 0.36f); lineTo(p * 0.62f, p * 0.17f); lineTo(p * 0.76f, p * 0.24f) }
                drawPath(ant, PRed, style = Stroke(p * 0.045f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(PRed, p * 0.065f, Offset(p * 0.8f, p * 0.25f))
                drawCircle(PPaper, p * 0.03f, Offset(p * 0.8f, p * 0.25f))
                drawRect(PPaper, Offset(p * 0.18f, p * 0.53f), Size(p * 0.64f, p * 0.18f))
                stamp(tm, "REDDIT", p * 0.5f, p * 0.62f, p * 0.15f, PNavy, FontStamp, maxW = p * 0.6f)
            }
            PatchKind.Pinterest -> {
                drawCircle(PRed, p * 0.36f, Offset(p * 0.5f, p * 0.5f))
                drawCircle(PPaper, p * 0.30f, Offset(p * 0.5f, p * 0.5f), style = Stroke(p * 0.028f))
                stamp(tm, "P", p * 0.5f, p * 0.52f, p * 0.5f, PPaper, FontScript, shadow = PNavy, shadowDx = p * 0.025f)
            }
            PatchKind.TikTok -> {
                drawCircle(PNavy, p * 0.27f, Offset(p * 0.5f, p * 0.42f))
                fun note(off: Offset, c: Color) {
                    val stem = Path().apply { moveTo(p * 0.53f + off.x, p * 0.27f + off.y); lineTo(p * 0.53f + off.x, p * 0.55f + off.y) }
                    drawPath(stem, c, style = Stroke(p * 0.045f, cap = StrokeCap.Round))
                    drawCircle(c, p * 0.07f, Offset(p * 0.46f + off.x, p * 0.56f + off.y))
                    val fl = Path().apply {
                        moveTo(p * 0.53f + off.x, p * 0.28f + off.y)
                        quadraticBezierTo(p * 0.56f + off.x, p * 0.36f + off.y, p * 0.66f + off.x, p * 0.37f + off.y)
                    }
                    drawPath(fl, c, style = Stroke(p * 0.04f, cap = StrokeCap.Round))
                }
                note(Offset(-p * 0.014f, -p * 0.01f), PTeal)
                note(Offset(p * 0.014f, p * 0.01f), PRed)
                note(Offset.Zero, PPaper)
                stamp(tm, "TikTok", p * 0.5f, p * 0.80f, p * 0.18f, PNavy, FontRetro, maxW = p * 0.7f)
            }
            PatchKind.X -> {
                stamp(tm, "X", p * 0.5f, p * 0.45f, p * 0.62f, PNavy, FontStamp, shadow = PRed, shadowDx = p * 0.035f)
                for ((i, c) in listOf(PBlue, PMustard, PRed).withIndex()) drawRect(c, Offset(p * 0.2f, p * (0.77f + i * 0.05f)), Size(p * 0.6f, p * 0.03f))
            }
            PatchKind.Facebook -> {
                drawRoundRect(PBlue, Offset(p * 0.14f, p * 0.20f), Size(p * 0.72f, p * 0.46f), CornerRadius(p * 0.09f))
                drawRoundRect(PNavy, Offset(p * 0.14f, p * 0.20f), Size(p * 0.72f, p * 0.46f), CornerRadius(p * 0.09f), style = Stroke(p * 0.04f))
                stamp(tm, "facebook", p * 0.5f, p * 0.43f, p * 0.16f, PPaper, FontRetro, maxW = p * 0.62f)
                for ((i, c) in listOf(PRed, POrange, PMustard).withIndex()) drawRect(c, Offset(p * 0.2f, p * (0.74f + i * 0.05f)), Size(p * 0.6f, p * 0.03f))
            }
            PatchKind.Spotify -> {
                drawCircle(PGreen, p * 0.29f, Offset(p * 0.5f, p * 0.42f))
                drawCircle(PNavy, p * 0.29f, Offset(p * 0.5f, p * 0.42f), style = Stroke(p * 0.035f))
                for (r in listOf(0.2f, 0.14f, 0.08f)) drawArc(
                    PPaper, 210f, 120f, false, Offset(p * 0.5f - p * r, p * 0.52f - p * r), Size(2 * p * r, 2 * p * r),
                    style = Stroke(p * 0.035f, cap = StrokeCap.Round)
                )
                stamp(tm, "Spotify", p * 0.5f, p * 0.80f, p * 0.17f, PNavy, FontRetro, maxW = p * 0.7f)
            }
            PatchKind.Web -> {
                drawCircle(PMustard, p * 0.24f, Offset(p * 0.5f, p * 0.38f))
                drawCircle(PNavy, p * 0.24f, Offset(p * 0.5f, p * 0.38f), style = Stroke(p * 0.035f))
                drawOval(PNavy, Offset(p * 0.4f, p * 0.14f), Size(p * 0.2f, p * 0.48f), style = Stroke(p * 0.02f))
                drawLine(PNavy, Offset(p * 0.26f, p * 0.38f), Offset(p * 0.74f, p * 0.38f), p * 0.02f)
                drawLine(PNavy, Offset(p * 0.30f, p * 0.28f), Offset(p * 0.70f, p * 0.28f), p * 0.02f)
                drawLine(PNavy, Offset(p * 0.30f, p * 0.48f), Offset(p * 0.70f, p * 0.48f), p * 0.02f)
                stamp(tm, label, p * 0.5f, p * 0.77f, p * 0.15f, PNavy, FontStamp, maxW = p * 0.76f)
            }
            PatchKind.Photo -> {
                drawRoundRect(PPaper, Offset(p * 0.2f, p * 0.15f), Size(p * 0.6f, p * 0.55f), CornerRadius(p * 0.04f))
                drawRoundRect(PNavy, Offset(p * 0.2f, p * 0.15f), Size(p * 0.6f, p * 0.55f), CornerRadius(p * 0.04f), style = Stroke(p * 0.035f))
                drawRect(PMustard, Offset(p * 0.26f, p * 0.21f), Size(p * 0.48f, p * 0.33f))
                drawCircle(PRed, p * 0.07f, Offset(p * 0.6f, p * 0.31f))
                val mt = Path().apply {
                    moveTo(p * 0.26f, p * 0.54f); lineTo(p * 0.40f, p * 0.38f); lineTo(p * 0.50f, p * 0.48f)
                    lineTo(p * 0.58f, p * 0.42f); lineTo(p * 0.74f, p * 0.54f); close()
                }
                drawPath(mt, PNavy)
                stamp(tm, "FOTO", p * 0.5f, p * 0.82f, p * 0.17f, PNavy, FontStamp, maxW = p * 0.7f)
            }
            PatchKind.Video -> {
                drawRoundRect(PBlue, Offset(p * 0.14f, p * 0.18f), Size(p * 0.72f, p * 0.50f), CornerRadius(p * 0.1f))
                drawRoundRect(PNavy, Offset(p * 0.14f, p * 0.18f), Size(p * 0.72f, p * 0.50f), CornerRadius(p * 0.1f), style = Stroke(p * 0.04f))
                val tri = Path().apply { moveTo(p * 0.44f, p * 0.30f); lineTo(p * 0.44f, p * 0.56f); lineTo(p * 0.64f, p * 0.43f); close() }
                drawPath(tri, PPaper)
                stamp(tm, "VIDEO", p * 0.5f, p * 0.82f, p * 0.17f, PNavy, FontStamp, maxW = p * 0.7f)
            }
            PatchKind.Note -> {
                val pg = Path().apply {
                    moveTo(p * 0.26f, p * 0.14f); lineTo(p * 0.60f, p * 0.14f); lineTo(p * 0.76f, p * 0.30f)
                    lineTo(p * 0.76f, p * 0.72f); lineTo(p * 0.26f, p * 0.72f); close()
                }
                drawPath(pg, PMustard)
                drawPath(pg, PNavy, style = Stroke(p * 0.035f, join = StrokeJoin.Round))
                for (i in 0 until 3) drawLine(PNavy, Offset(p * 0.33f, p * (0.40f + i * 0.09f)), Offset(p * 0.68f, p * (0.40f + i * 0.09f)), p * 0.022f)
                stamp(tm, "NOTA", p * 0.5f, p * 0.84f, p * 0.17f, PNavy, FontStamp, maxW = p * 0.7f)
            }
            PatchKind.Cassette -> {
                drawRoundRect(PBlue, Offset(p * 0.12f, p * 0.18f), Size(p * 0.76f, p * 0.52f), CornerRadius(p * 0.06f))
                drawRoundRect(PNavy, Offset(p * 0.12f, p * 0.18f), Size(p * 0.76f, p * 0.52f), CornerRadius(p * 0.06f), style = Stroke(p * 0.04f))
                drawRect(PPaper, Offset(p * 0.2f, p * 0.24f), Size(p * 0.6f, p * 0.2f))
                drawRect(PRed, Offset(p * 0.2f, p * 0.30f), Size(p * 0.6f, p * 0.04f))
                drawRoundRect(PNavy, Offset(p * 0.32f, p * 0.50f), Size(p * 0.36f, p * 0.13f), CornerRadius(p * 0.065f))
                drawCircle(PPaper, p * 0.04f, Offset(p * 0.4f, p * 0.565f))
                drawCircle(PPaper, p * 0.04f, Offset(p * 0.6f, p * 0.565f))
                stamp(tm, "CASSETTE", p * 0.5f, p * 0.83f, p * 0.14f, PNavy, FontStamp, maxW = p * 0.74f)
            }
        }
    }
}

@Composable
fun PatchCell(item: Item, onClick: () -> Unit) {
    val tap = rememberTap()
    Column(Modifier.clickable { tap(); onClick() }) {
        PatchArt(patchKind(item), patchLabel(item), Modifier.fillMaxWidth())
        Text(
            displayTitle(item), fontSize = 12.sp, lineHeight = 14.sp, color = Ink, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp, end = 3.dp)
        )
    }
}
