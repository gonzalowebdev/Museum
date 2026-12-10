@file:OptIn(ExperimentalLayoutApi::class)

package com.gonzalowebdev.museum

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MenuScreen(vm: MainVM, focusSearch: Boolean, pad: PaddingValues) {
    val all by vm.items.collectAsState()
    val tags by vm.tags.collectAsState()
    val query by vm.query.collectAsState()
    val type by vm.typeFilter.collectAsState()
    val tag by vm.tagFilter.collectAsState()
    val visible by vm.visible.collectAsState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (focusSearch) runCatching { focus.requestFocus() } }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            NeoIconButton(AppIcons.Close, "Cerrar") { vm.pop() }
            Spacer(Modifier.weight(1f))
            Wordmark(30.sp)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(47.dp))
        }
        Spacer(Modifier.height(10.dp))
        RetroStripes()
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).neo(CardBg, 14.dp, 4.dp).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(AppIcons.Search, null, tint = Ink)
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query, onValueChange = { vm.query.value = it }, singleLine = true,
                textStyle = TextStyle(fontFamily = AppFont, fontSize = 15.sp, color = Ink), cursorBrush = SolidColor(Ink),
                modifier = Modifier.weight(1f).focusRequester(focus),
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) Text("Buscar recuerdos", color = Muted, fontSize = 15.sp, maxLines = 1)
                        inner()
                    }
                }
            )
        }
        Spacer(Modifier.height(18.dp))
        Text("TIPO", fontWeight = FontWeight.Black, fontSize = 12.sp, color = Muted, modifier = Modifier.padding(bottom = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("all" to "Todo", "link" to "Links", "image" to "Imágenes", "video" to "Videos", "note" to "Notas", "audio" to "Cassettes")
                .forEach { (k, n) -> NeoChip(n, type == k) { vm.typeFilter.value = k } }
        }
        if (tags.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text("ETIQUETAS", fontWeight = FontWeight.Black, fontSize = 12.sp, color = Muted, modifier = Modifier.padding(bottom = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tags.forEach { (t, n) -> NeoChip("#$t · $n", tag == t) { vm.tagFilter.value = if (tag == t) null else t } }
            }
        }
        Spacer(Modifier.height(20.dp))
        Column(Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).neo(Yellow, 14.dp, 4.dp).padding(14.dp)) {
            Text("TU BIBLIOTECA", fontWeight = FontWeight.Black, fontSize = 13.sp, color = Black)
            HorizontalDivider(color = Black, thickness = 3.dp, modifier = Modifier.padding(vertical = 8.dp))
            Row(Modifier.fillMaxWidth()) {
                Stat(all.size, "Guardados", Modifier.weight(1f))
                Stat(all.count { it.isLink }, "Links", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                Stat(all.count { it.isImage || it.isVideoFile }, "Fotos y videos", Modifier.weight(1f))
                Stat(tags.size, "Etiquetas", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(16.dp))
        val tap = rememberTap()
        Row(
            Modifier.fillMaxWidth().padding(end = 3.dp, bottom = 3.dp).neo(CardBg, 14.dp, 3.dp)
                .clickable { tap(); vm.push(Screen.Settings) }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(AppIcons.Settings, null, tint = Ink, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Text("Ajustes", fontWeight = FontWeight.Black, fontSize = 15.sp, color = Ink, modifier = Modifier.weight(1f))
            Icon(AppIcons.Forward, null, tint = Ink, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).neo(Pink, 14.dp, 4.dp)
                .clickable { tap(); vm.pop() }.padding(14.dp),
            contentAlignment = Alignment.Center
        ) { Text("Ver ${visible.size} recuerdos", fontWeight = FontWeight.Black, fontSize = 16.sp, color = PaperC) }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun Stat(n: Int, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(n.toString(), fontWeight = FontWeight.Black, fontSize = 28.sp, color = Black)
        Text(label, fontSize = 12.sp, color = Black)
    }
}
