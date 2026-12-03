package com.gonzalowebdev.museum

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

// ---------- paleta ----------
val Yellow = Color(0xFFF9D56E)
val Pink = Color(0xFFE63E7A)
val Green = Color(0xFF6DD47E)
val Black = Color(0xFF111111) // texto sobre amarillo / verde / rosa

data class Palette(
    val ink: Color, val bg: Color, val card: Color, val shadow: Color,
    val muted: Color, val cream: Color, val dark: Boolean
)

val LightPalette = Palette(
    ink = Color(0xFF111111), bg = Color(0xFFFAFAFA), card = Color.White, shadow = Color(0xFF111111),
    muted = Color(0xFF555555), cream = Color(0xFFFFF3CF), dark = false
)
val DarkPalette = Palette(
    ink = Color(0xFFF2F2F2), bg = Color(0xFF161616), card = Color(0xFF242424), shadow = Color(0xFF000000),
    muted = Color(0xFFA8A8A8), cream = Color(0xFF3A3524), dark = true
)

val LocalPalette = staticCompositionLocalOf { LightPalette }
val LocalHapticsOn = staticCompositionLocalOf { true }

val Ink: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.ink
val Bg: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.bg
val CardBg: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.card
val ShadowC: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.shadow
val Muted: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.muted
val Cream: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.cream

@Composable
fun MuseumTheme(dark: Boolean, haptics: Boolean, content: @Composable () -> Unit) {
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) darkColorScheme(
        primary = Yellow, onPrimary = Black, secondary = Yellow,
        background = p.bg, onBackground = p.ink, surface = p.card, onSurface = p.ink,
        surfaceVariant = p.card, onSurfaceVariant = p.muted, surfaceContainerHigh = p.card
    ) else lightColorScheme(
        primary = Yellow, onPrimary = Black, secondary = Yellow,
        background = p.bg, onBackground = p.ink, surface = p.card, onSurface = p.ink,
        surfaceVariant = p.card, onSurfaceVariant = p.muted, surfaceContainerHigh = p.card
    )
    CompositionLocalProvider(LocalPalette provides p, LocalHapticsOn provides haptics) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

@Composable
fun rememberTap(): () -> Unit {
    val on = LocalHapticsOn.current
    val h = LocalHapticFeedback.current
    return { if (on) h.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
}

@Composable
fun Modifier.neo(bg: Color = CardBg, radius: Dp = 14.dp, shadow: Dp = 4.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    val ink = Ink
    val sh = ShadowC
    return this
        .drawBehind {
            val s = shadow.toPx()
            drawRoundRect(sh, topLeft = Offset(s, s), size = size, cornerRadius = CornerRadius(radius.toPx()))
        }
        .background(bg, shape)
        .border(2.dp, ink, shape)
        .clip(shape)
}

fun imageModel(item: Item): Any = if (item.image.startsWith("/")) File(item.image) else item.image

fun mmss(ms: Long): String {
    val s = ms / 1000
    return "%02d:%02d".format(s / 60, s % 60)
}

fun tapeColor(id: Long): Color =
    listOf(Pink, Yellow, Green, Color(0xFF7C9CFF), Color(0xFFFF9A3C))[(id % 5).toInt()]

// ---------- botones y chips ----------
@Composable
fun NeoIconButton(icon: ImageVector, desc: String, bg: Color = CardBg, onClick: () -> Unit) {
    val tap = rememberTap()
    Box(
        Modifier.padding(end = 3.dp, bottom = 3.dp).size(44.dp).neo(bg, 12.dp, 3.dp).clickable { tap(); onClick() },
        contentAlignment = Alignment.Center
    ) { Icon(icon, desc, tint = if (bg == CardBg) Ink else Black) }
}

@Composable
fun NeoPill(text: String, onClick: () -> Unit) {
    val tap = rememberTap()
    Text(
        text, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Ink,
        modifier = Modifier.padding(end = 3.dp, bottom = 3.dp).neo(CardBg, 12.dp, 3.dp)
            .clickable { tap(); onClick() }.padding(horizontal = 14.dp, vertical = 12.dp)
    )
}

@Composable
fun TagChip(text: String, onClick: (() -> Unit)? = null, onRemove: (() -> Unit)? = null) {
    Row(
        Modifier.padding(end = 2.dp, bottom = 2.dp).neo(Green, 8.dp, 2.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("#$text", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Black)
        if (onRemove != null) {
            Spacer(Modifier.width(8.dp))
            Icon(AppIcons.Close, "Quitar", tint = Black, modifier = Modifier.size(14.dp).clickable(onClick = onRemove))
        }
    }
}

@Composable
fun ChoiceChips(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val tap = rememberTap()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, o ->
            val sel = i == selected
            Box(
                Modifier.weight(1f).padding(end = 2.dp, bottom = 2.dp).neo(if (sel) Yellow else CardBg, 10.dp, 2.dp)
                    .clickable { tap(); onSelect(i) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text(o, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = if (sel) Black else Ink, maxLines = 1) }
        }
    }
}

// ---------- insignias ----------
@Composable
fun SiteBadge(host: String, dp: Dp = 18.dp) {
    val h = host.lowercase()
    if (h.contains("instagram")) {
        Canvas(Modifier.size(dp)) {
            val w = size.minDimension
            drawRoundRect(
                Brush.linearGradient(
                    listOf(Color(0xFFFEDA75), Color(0xFFFA7E1E), Color(0xFFD62976), Color(0xFF962FBF), Color(0xFF4F5BD5)),
                    start = Offset(0f, w), end = Offset(w, 0f)
                ),
                cornerRadius = CornerRadius(w * 0.28f)
            )
            drawRoundRect(Color.White, Offset(w * 0.2f, w * 0.2f), Size(w * 0.6f, w * 0.6f), CornerRadius(w * 0.18f), Stroke(w * 0.075f))
            drawCircle(Color.White, w * 0.14f, center, style = Stroke(w * 0.075f))
            drawCircle(Color.White, w * 0.04f, Offset(w * 0.69f, w * 0.31f))
        }
    } else {
        val (c, mark) = when {
            h.contains("tiktok") -> Color(0xFF111111) to AppIcons.MarkTikTok
            h.contains("pinterest") || h.contains("pin.it") -> Color(0xFFE60023) to AppIcons.MarkPinterest
            h.contains("youtu") -> Color(0xFFFF0000) to AppIcons.MarkYoutube
            h.contains("twitter") || h == "x.com" -> Color(0xFF111111) to AppIcons.MarkX
            h.contains("facebook") || h.contains("fb.") -> Color(0xFF1877F2) to AppIcons.MarkFacebook
            h.contains("reddit") -> Color(0xFFFF4500) to AppIcons.MarkReddit
            h.contains("spotify") -> Color(0xFF1DB954) to AppIcons.MarkSpotify
            else -> Yellow to null
        }
        Box(Modifier.size(dp).background(c, RoundedCornerShape(dp * 0.28f)), contentAlignment = Alignment.Center) {
            if (mark != null) Icon(mark, null, tint = Color.White, modifier = Modifier.size(dp * 0.72f))
            else Text(host.take(1).uppercase(), color = Black, fontWeight = FontWeight.Black, fontSize = (dp.value * 0.55f).sp)
        }
    }
}

@Composable
fun PlayBadge(dp: Dp = 44.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(dp)) {
        drawCircle(Color(0x88000000))
        val s = size.minDimension
        val path = Path().apply {
            moveTo(s * 0.38f, s * 0.28f); lineTo(s * 0.38f, s * 0.72f); lineTo(s * 0.74f, s * 0.5f); close()
        }
        drawPath(path, Color.White)
    }
}

// ---------- cassette ----------
private fun DrawScope.reel(c: Offset, r: Float, ang: Float) {
    drawCircle(Color.White, r, c)
    rotate(ang, c) {
        for (i in 0 until 6) {
            val rad = Math.toRadians(i * 60.0)
            drawLine(
                Color(0xFF111111), c,
                Offset(c.x + cos(rad).toFloat() * r * 0.92f, c.y + sin(rad).toFloat() * r * 0.92f),
                strokeWidth = r * 0.2f
            )
        }
    }
    drawCircle(Color(0xFF111111), r * 0.38f, c)
    drawCircle(Color.White, r * 0.16f, c)
}

@Composable
fun CassetteArt(label: String, spinning: Boolean, tint: Color, modifier: Modifier = Modifier) {
    val angle = if (spinning) {
        val t = rememberInfiniteTransition(label = "reel")
        t.animateFloat(0f, 360f, infiniteRepeatable(tween(2000, easing = LinearEasing), RepeatMode.Restart), label = "a").value
    } else 0f
    BoxWithConstraints(modifier.aspectRatio(1.6f)) {
        val w = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val pw = size.width
            val ph = size.height
            val sw = ph * 0.014f
            drawRoundRect(tint, cornerRadius = CornerRadius(ph * 0.08f))
            drawRoundRect(Color(0xFF111111), cornerRadius = CornerRadius(ph * 0.08f), style = Stroke(sw * 1.6f))
            drawRoundRect(Color(0xFFFFFBEF), Offset(pw * 0.08f, ph * 0.1f), Size(pw * 0.84f, ph * 0.38f), CornerRadius(ph * 0.04f))
            drawRoundRect(Color(0xFF111111), Offset(pw * 0.08f, ph * 0.1f), Size(pw * 0.84f, ph * 0.38f), CornerRadius(ph * 0.04f), Stroke(sw))
            drawRoundRect(Color(0xFF111111), Offset(pw * 0.22f, ph * 0.56f), Size(pw * 0.56f, ph * 0.28f), CornerRadius(ph * 0.14f))
            reel(Offset(pw * 0.37f, ph * 0.70f), ph * 0.1f, angle)
            reel(Offset(pw * 0.63f, ph * 0.70f), ph * 0.1f, -angle)
            for (p in listOf(Offset(pw * 0.04f, ph * 0.06f), Offset(pw * 0.96f, ph * 0.06f), Offset(pw * 0.04f, ph * 0.94f), Offset(pw * 0.96f, ph * 0.94f))) {
                drawCircle(Color(0xFF111111), ph * 0.022f, p)
            }
        }
        Box(
            Modifier.padding(start = w * 0.12f, top = w * 0.0625f, end = w * 0.12f).height(w * 0.2375f).fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                label.ifBlank { "Cassette" }, fontFamily = FontFamily.Cursive, fontWeight = FontWeight.Bold,
                fontSize = (w.value * 0.075f).sp, color = Black, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

// ---------- tarjetas ----------
@Composable
fun ItemCard(item: Item, onClick: () -> Unit) {
    when (item.type) {
        "note" -> NoteCard(item, onClick)
        "audio" -> CassetteCard(item, onClick)
        else -> MediaCard(item, onClick)
    }
}

@Composable
private fun MediaCard(item: Item, onClick: () -> Unit) {
    val tap = rememberTap()
    Column(Modifier.padding(end = 4.dp, bottom = 4.dp).neo(CardBg, 14.dp, 4.dp).clickable { tap(); onClick() }) {
        Box(Modifier.fillMaxWidth().aspectRatio(if (item.isImage) 0.8f else 1.25f).background(Yellow)) {
            if (item.image.isNotBlank()) {
                AsyncImage(
                    model = imageModel(item), contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    item.site.take(1).uppercase(), fontSize = 40.sp, fontWeight = FontWeight.Black,
                    color = Black, modifier = Modifier.align(Alignment.Center)
                )
            }
            if (item.video && item.image.isNotBlank()) PlayBadge(40.dp, Modifier.align(Alignment.Center))
            if (item.isImage) {
                Row(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(AppIcons.ImageIcon, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Imagen", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
        if (!item.isImage) {
            HorizontalDivider(color = Ink, thickness = 2.dp)
            Column(Modifier.padding(10.dp)) {
                Text(
                    item.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SiteBadge(hostOf(item.url), 16.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(item.site, fontSize = 12.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun NoteCard(item: Item, onClick: () -> Unit) {
    val tap = rememberTap()
    val tilt = if (item.id % 2L == 0L) -1.5f else 1.5f
    Box(Modifier.padding(end = 4.dp, bottom = 4.dp, top = 8.dp).rotate(tilt)) {
        Column(Modifier.fillMaxWidth().neo(Cream, 6.dp, 4.dp).clickable { tap(); onClick() }.padding(14.dp)) {
            Text(
                item.title.ifBlank { "Nota" }, fontFamily = FontFamily.Cursive, fontWeight = FontWeight.Bold,
                fontSize = 22.sp, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (item.description.isNotBlank()) {
                Text(
                    item.description, fontFamily = FontFamily.Cursive, fontSize = 17.sp, color = Ink,
                    maxLines = 7, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp)
                )
            }
            Icon(AppIcons.Note, null, tint = Muted, modifier = Modifier.padding(top = 8.dp).size(18.dp).align(Alignment.End))
        }
        Box(
            Modifier.align(Alignment.TopCenter).offset(y = (-8).dp).size(44.dp, 16.dp).rotate(-3f)
                .background(Yellow.copy(alpha = 0.85f))
        )
    }
}

@Composable
private fun CassetteCard(item: Item, onClick: () -> Unit) {
    val tap = rememberTap()
    Column(Modifier.padding(end = 4.dp, bottom = 4.dp).neo(CardBg, 14.dp, 4.dp).clickable { tap(); onClick() }) {
        CassetteArt(item.title, false, tapeColor(item.id), Modifier.fillMaxWidth().padding(8.dp))
        HorizontalDivider(color = Ink, thickness = 2.dp)
        Column(Modifier.padding(10.dp)) {
            Text(
                item.title.ifBlank { "Cassette" }, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Cassette, null, tint = Muted, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text(mmss(item.duration), fontSize = 12.sp, color = Muted)
            }
        }
    }
}

// ---------- componentes compartidos ----------
@Composable
fun NeoChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val tap = rememberTap()
    Text(
        text, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (selected) Black else Ink,
        modifier = Modifier.padding(end = 2.dp, bottom = 2.dp).neo(if (selected) Yellow else CardBg, 10.dp, 2.dp)
            .clickable { tap(); onClick() }.padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
fun IconLabel(icon: ImageVector, text: String, color: Color, size: androidx.compose.ui.unit.TextUnit = 16.sp, weight: FontWeight = FontWeight.Black) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = color, modifier = Modifier.size((size.value * 1.35f).dp))
        Spacer(Modifier.width(8.dp))
        Text(text, fontWeight = weight, fontSize = size, color = color)
    }
}
