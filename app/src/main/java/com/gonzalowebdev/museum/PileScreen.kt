@file:OptIn(ExperimentalLayoutApi::class)

package com.gonzalowebdev.museum

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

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

    // este espacio siempre es oscuro: usa la paleta oscura del resto de la app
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
                    color = Muted, fontSize = 15.sp,
                    modifier = Modifier.align(Alignment.Center).padding(40.dp)
                )
            }

            Box(Modifier.statusBarsPadding().padding(14.dp).align(Alignment.TopStart)) {
                NeoIconButton(AppIcons.Menu, "Menú") { menu = true }
            }

            AnimatedVisibility(menu, enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { menu = false })
            }
            AnimatedVisibility(
                menu, enter = slideInHorizontally { -it }, exit = slideOutHorizontally { -it },
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                Row(Modifier.fillMaxHeight().fillMaxWidth(0.88f)) {
                    Column(
                        Modifier.weight(1f).fillMaxHeight().background(Bg)
                            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}
                            .verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().imePadding()
                            .padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Recuerdos", fontWeight = FontWeight.Black, fontSize = 28.sp, color = Ink, modifier = Modifier.weight(1f))
                            NeoIconButton(AppIcons.Close, "Cerrar") { menu = false }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(
                            Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).neo(CardBg, 14.dp, 4.dp).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(AppIcons.Search, null, tint = Ink)
                            Spacer(Modifier.width(8.dp))
                            BasicTextField(
                                value = query, onValueChange = { query = it }, singleLine = true,
                                textStyle = TextStyle(fontSize = 15.sp, color = Ink), cursorBrush = SolidColor(Ink),
                                modifier = Modifier.weight(1f),
                                decorationBox = { inner ->
                                    Box {
                                        if (query.isEmpty()) Text("Buscar recuerdos", color = Muted, fontSize = 15.sp, maxLines = 1)
                                        inner()
                                    }
                                }
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        SideLabel("TIPO")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("all" to "Todo", "link" to "Links", "image" to "Imágenes", "video" to "Videos", "note" to "Notas", "audio" to "Cassettes")
                                .forEach { (k, n) -> NeoChip(n, type == k) { type = k } }
                        }
                        if (tags.isNotEmpty()) {
                            Spacer(Modifier.height(18.dp))
                            SideLabel("ETIQUETAS")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                tags.forEach { (t, n) -> NeoChip("#$t · $n", tag == t) { tag = if (tag == t) null else t } }
                            }
                        }
                        if (filterIds != null) {
                            Spacer(Modifier.height(16.dp))
                            Text("${filterIds.size} recuerdos coinciden. Cierra el menú para verlos iluminados.", color = Muted, fontSize = 13.sp)
                            Spacer(Modifier.height(10.dp))
                            NeoPill("Quitar filtros") { query = ""; type = "all"; tag = null }
                        }
                        HorizontalDivider(color = Ink.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 18.dp))
                        SideLabel("AGREGAR UN ENLACE")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                Modifier.weight(1f).padding(end = 4.dp, bottom = 4.dp).neo(CardBg, 14.dp, 4.dp).padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BasicTextField(
                                    value = input, onValueChange = { input = it }, singleLine = true,
                                    textStyle = TextStyle(fontSize = 15.sp, color = Ink), cursorBrush = SolidColor(Ink),
                                    modifier = Modifier.fillMaxWidth(),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = KeyboardType.Uri),
                                    keyboardActions = KeyboardActions(onDone = { if (vm.saveInput(input)) { input = ""; menu = false } }),
                                    decorationBox = { inner ->
                                        Box {
                                            if (input.isEmpty()) Text("Pega un enlace", color = Muted, fontSize = 15.sp, maxLines = 1)
                                            inner()
                                        }
                                    }
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            NeoIconButton(AppIcons.Add, "Guardar", Yellow) { if (vm.saveInput(input)) { input = ""; menu = false } }
                        }
                        Spacer(Modifier.height(18.dp))
                        SideLabel("CREAR Y EXPLORAR")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            QuickAction(AppIcons.Note, "Nota", Modifier.weight(1f)) { menu = false; vm.createNote() }
                            QuickAction(AppIcons.Cassette, "Cassette", Modifier.weight(1f)) { menu = false; vm.push(Screen.Record) }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            QuickAction(AppIcons.Shuffle, "Mezclar", Modifier.weight(1f)) { menu = false; pile.shuffle() }
                            QuickAction(AppIcons.Dice, "Sorpréndeme", Modifier.weight(1f)) { menu = false; all.randomOrNull()?.let { vm.open(it) } }
                        }
                        Spacer(Modifier.height(14.dp))
                        SideRow(AppIcons.Target, "Modo enfoque") { menu = false; vm.startFocus(false) }
                        Spacer(Modifier.height(10.dp))
                        SideRow(AppIcons.List, "Ver como lista") { menu = false; vm.push(Screen.Grid) }
                        Spacer(Modifier.height(10.dp))
                        SideRow(AppIcons.Settings, "Ajustes") { menu = false; vm.push(Screen.Settings) }
                        Spacer(Modifier.height(16.dp))
                    }
                    Box(Modifier.width(2.dp).fillMaxHeight().background(Ink))
                }
            }
        }
    }
}

@Composable
private fun SideLabel(t: String) {
    Text(t, fontWeight = FontWeight.Black, fontSize = 12.sp, color = Muted, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun SideRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    val tap = rememberTap()
    Row(
        Modifier.fillMaxWidth().padding(end = 3.dp, bottom = 3.dp).neo(CardBg, 14.dp, 3.dp)
            .clickable { tap(); onClick() }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Ink, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Ink)
    }
}
