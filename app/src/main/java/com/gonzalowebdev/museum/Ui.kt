package com.gonzalowebdev.museum

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.io.File

val Ink = Color(0xFF111111)
val Yellow = Color(0xFFF9D56E)
val Bg = Color(0xFFFAFAFA)
val Cream = Color(0xFFFFF3CF)
val Pink = Color(0xFFE63E7A)
val Green = Color(0xFF6DD47E)

@Composable
fun MuseumTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Yellow, onPrimary = Ink, secondary = Yellow,
            background = Bg, onBackground = Ink, surface = Color.White, onSurface = Ink,
            surfaceVariant = Color.White
        ),
        content = content
    )
}

fun Modifier.neo(bg: Color = Color.White, radius: Dp = 14.dp, shadow: Dp = 4.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .drawBehind {
            val s = shadow.toPx()
            drawRoundRect(Ink, topLeft = Offset(s, s), size = size, cornerRadius = CornerRadius(radius.toPx()))
        }
        .background(bg, shape)
        .border(2.dp, Ink, shape)
        .clip(shape)
}

fun imageModel(item: Item): Any = if (item.isImage) File(item.image) else item.image

@Composable
fun NeoIconButton(icon: ImageVector, desc: String, bg: Color = Color.White, onClick: () -> Unit) {
    Box(
        Modifier.padding(end = 3.dp, bottom = 3.dp).size(44.dp).neo(bg, 12.dp, 3.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, desc, tint = Ink) }
}

@Composable
fun TagChip(text: String, onClick: (() -> Unit)? = null, onRemove: (() -> Unit)? = null) {
    Row(
        Modifier.padding(end = 2.dp, bottom = 2.dp).neo(Green, 8.dp, 2.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("#$text", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Ink)
        if (onRemove != null) {
            Spacer(Modifier.width(8.dp))
            Text("✕", fontWeight = FontWeight.Black, fontSize = 13.sp, color = Ink, modifier = Modifier.clickable(onClick = onRemove))
        }
    }
}

@Composable
fun ItemCard(item: Item, onClick: () -> Unit) {
    Column(Modifier.padding(end = 4.dp, bottom = 4.dp).neo(Color.White, 14.dp, 4.dp).clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(if (item.isImage) 0.8f else 1.25f).background(Yellow)
        ) {
            if (item.image.isNotBlank()) {
                AsyncImage(
                    model = imageModel(item), contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    item.site.take(1).uppercase(), fontSize = 40.sp, fontWeight = FontWeight.Black,
                    color = Ink, modifier = Modifier.align(Alignment.Center)
                )
            }
            if (item.isImage) {
                Text(
                    "Imagen", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                        .background(Ink, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        if (!item.isImage) {
            HorizontalDivider(color = Ink, thickness = 2.dp)
            Column(Modifier.padding(10.dp)) {
                Text(
                    item.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(item.site, fontSize = 12.sp, color = Color(0xFF555555), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
