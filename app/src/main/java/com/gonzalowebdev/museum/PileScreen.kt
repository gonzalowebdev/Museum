@file:OptIn(ExperimentalLayoutApi::class)

package com.gonzalowebdev.museum

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private val Amber = Color(0xFFE9B96E)
private val Paper = Color(0xFFEDE3D2)
private val Dim = Color(0xFF9A8E7C)
private val PanelBg = Color(0xF2141210)

@Composable
fun PileScreen(vm: MainVM) {
    val ctx = LocalContext.current
    val all by vm.items.collectAsState()
    val tags by vm.tags.collectAsState()
    val haptics by vm.haptics.collectAsState()
    val sounds by vm.sounds.collectAsState()
    var menu by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("all") }
    var tag by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    val pile = remember { vm.pile ?: PileView(ctx.applicationContext).also { vm.pile = it } }

    val filterIds: Set<Long>? = remember(all, query, type, tag) {
        val q = query.trim().lowercase()
        if (q.isEmpty() && type == "all" && tag == null) null
        else all.filter { i ->
            (type == "all" || i.type == type) &&
                (tag == null || i.tagList.any { it == tag }) &&
                (q.isEmpty() || listOf(i.title, i.site, i.description, i.notes, i.url, i.tags).any { it.lowercase().contains(q) })
        }.map { it.id }.toSet()
    }

    BackHandler(enabled = menu) { menu = false }

    CompositionLocalProvider(LocalPalette provides DarkPalette) {
        Box(Modifier.fillMaxSize().background(Color(0xFF080706))) {
            AndroidView(
                factory = { pile },
                modifier = Modifier.fillMaxSize(),
                update = { v ->
                    v.onOpen = { id -> vm.openItem(id) }
                    v.hapticsOn = haptics
                    v.soundsOn = sounds
                    v.setItems(all)
                    v.setFilter(filterIds)
                }
            )

            if (all.isEmpty()) {
                Text(
                    "Todavía no hay recuerdos.\nComparte un enlace o una imagen desde cualquier app y va a caer acá.",
                    color = Dim, fontSize = 15.sp, fontFamily = FontFamily.Serif,
                    modifier = Modifier.align(Alignment.Center).padding(40.dp)
                )
            }

            Box(
                Modifier.statusBarsPadding().padding(14.dp).size(46.dp).align(Alignment.TopStart)
                    .background(Color(0x55000000), CircleShape).border(1.dp, Color(0x33FFFFFF), CircleShape)
                    .clickable { menu = true },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.Menu, "Menú", tint = Amber) }

            AnimatedVisibility(menu, enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable { menu = false })
            }
            AnimatedVisibility(
                menu, enter = slideInHorizontally { -it }, exit = slideOutHorizontally { -it },
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                Column(
                    Modifier.fillMaxHeight().fillMaxWidth(0.84f).background(PanelBg)
                        .clickable(enabled = false) {}
                        .verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().imePadding().padding(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Recuerdos", fontFamily = FontFamily.Serif, fontSize = 28.sp, color = Amber, modifier = Modifier.weight(1f))
                        Icon(Icons.Filled.Close, "Cerrar", tint = Dim, modifier = Modifier.size(28.dp).clickable { menu = false })
                    }
                    Spacer(Modifier.height(16.dp))
                    FieldBox {
                        BasicTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            textStyle = TextStyle(fontSize = 16.sp, color = Paper), cursorBrush = SolidColor(Amber),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                Box {
                                    if (query.isEmpty()) Text("Buscar recuerdos", color = Dim, fontSize = 16.sp)
                                    inner()
                                }
                            }
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Label("TIPO")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("all" to "Todo", "link" to "Links", "image" to "Imágenes", "video" to "Videos", "note" to "Cartitas", "audio" to "Cassettes").forEach { (k, n) ->
                            Chip(n, type == k) { type = k }
                        }
                    }
                    if (tags.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Label("ETIQUETAS")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            tags.forEach { (t, n) -> Chip("#$t · $n", tag == t) { tag = if (tag == t) null else t } }
                        }
                    }
                    if (filterIds != null) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "${filterIds.size} recuerdos coinciden · cierra el menú para verlos iluminados",
                            color = Dim, fontSize = 13.sp
                        )
                        Text(
                            "Quitar filtros", color = Amber, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 8.dp).clickable { query = ""; type = "all"; tag = null }
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Divider()
                    Spacer(Modifier.height(16.dp))
                    Label("AGREGAR UN ENLACE")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FieldBox(Modifier.weight(1f)) {
                            BasicTextField(
                                value = input, onValueChange = { input = it }, singleLine = true,
                                textStyle = TextStyle(fontSize = 16.sp, color = Paper), cursorBrush = SolidColor(Amber),
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = KeyboardType.Uri),
                                keyboardActions = KeyboardActions(onDone = { if (vm.saveInput(input)) { input = ""; menu = false } }),
                                decorationBox = { inner ->
                                    Box {
                                        if (input.isEmpty()) Text("Pega un enlace", color = Dim, fontSize = 16.sp)
                                        inner()
                                    }
                                }
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Guardar", color = Color(0xFF1B1510), fontWeight = FontWeight.Medium, fontSize = 15.sp,
                            modifier = Modifier.background(Amber, RoundedCornerShape(12.dp))
                                .clickable { if (vm.saveInput(input)) { input = ""; menu = false } }
                                .padding(horizontal = 16.dp, vertical = 13.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Divider()
                    MenuRow("Nueva cartita") { menu = false; vm.createNote() }
                    MenuRow("Nuevo cassette") { menu = false; vm.push(Screen.Record) }
                    MenuRow("Mezclar recuerdos") { menu = false; pile.shuffle() }
                    MenuRow("Sorpréndeme") { menu = false; all.randomOrNull()?.let { vm.open(it) } }
                    MenuRow("Modo enfoque") { menu = false; vm.startFocus(false) }
                    MenuRow("Ver como lista") { menu = false; vm.push(Screen.Grid) }
                    MenuRow("Ajustes") { menu = false; vm.push(Screen.Settings) }
                }
            }
        }
    }
}

@Composable
private fun FieldBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.fillMaxWidth().border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
            .background(Color(0x14FFFFFF), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 13.dp)
    ) { content() }
}

@Composable
private fun Label(t: String) {
    Text(t, color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text, fontSize = 14.sp, color = if (selected) Color(0xFF1B1510) else Paper,
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        modifier = Modifier.background(if (selected) Amber else Color(0x1AFFFFFF), RoundedCornerShape(999.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)
    )
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x22FFFFFF)))
}

@Composable
private fun MenuRow(text: String, onClick: () -> Unit) {
    Text(
        text, color = Paper, fontSize = 17.sp,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 15.dp)
    )
}
