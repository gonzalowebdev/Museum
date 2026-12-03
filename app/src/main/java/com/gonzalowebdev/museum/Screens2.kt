@file:OptIn(ExperimentalLayoutApi::class)

package com.gonzalowebdev.museum

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

// ============ MODO ENFOQUE ============
@Composable
fun FocusScreen(vm: MainVM, pad: PaddingValues) {
    val all by vm.items.collectAsState()
    val byId = remember(all) { all.associateBy { it.id } }
    val ids = remember(vm.focusIds, all) { vm.focusIds.filter { byId.containsKey(it) } }
    if (ids.isEmpty()) {
        LaunchedEffect(Unit) { vm.pop() }
        return
    }
    val state = rememberPagerState(pageCount = { ids.size })
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val tap = rememberTap()
    val cur = byId[ids[state.currentPage.coerceIn(0, ids.size - 1)]]

    LaunchedEffect(state.currentPage, ids) {
        ids.getOrNull(state.currentPage)?.let { vm.markSeen(it) }
    }

    Column(Modifier.fillMaxSize().padding(pad).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            NeoIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Volver") { vm.pop() }
            Spacer(Modifier.weight(1f))
            Text(
                "%02d / %02d".format(state.currentPage + 1, ids.size),
                fontWeight = FontWeight.Black, fontSize = 16.sp, color = Ink
            )
        }
        HorizontalPager(
            state = state, modifier = Modifier.weight(1f).padding(vertical = 14.dp), pageSpacing = 12.dp,
            key = { ids[it] }
        ) { page ->
            val it = byId[ids[page]]
            if (it != null) FocusCard(it)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            NeoIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Anterior") {
                scope.launch { if (state.currentPage > 0) state.animateScrollToPage(state.currentPage - 1) }
            }
            Spacer(Modifier.width(12.dp))
            val isLink = cur?.isLink == true
            Row(
                Modifier.weight(1f).padding(end = 3.dp, bottom = 3.dp).neo(Yellow, 16.dp, 3.dp)
                    .clickable {
                        tap()
                        val c = cur ?: return@clickable
                        if (c.isLink) {
                            try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.url))) }
                            catch (_: ActivityNotFoundException) { }
                        } else vm.open(c)
                    }.padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Text(if (isLink) "Abrir enlace ↗" else "Ver detalle", fontWeight = FontWeight.Black, fontSize = 16.sp, color = Black)
            }
            Spacer(Modifier.width(12.dp))
            NeoIconButton(Icons.AutoMirrored.Filled.ArrowForward, "Siguiente") {
                scope.launch { if (state.currentPage < ids.size - 1) state.animateScrollToPage(state.currentPage + 1) }
            }
        }
    }
}

@Composable
private fun FocusCard(item: Item) {
    Column(
        Modifier.fillMaxSize().padding(end = 4.dp, bottom = 4.dp).neo(if (item.isNote) Cream else CardBg, 18.dp, 4.dp)
            .verticalScroll(rememberScrollState())
    ) {
        when {
            item.isNote -> Column(Modifier.padding(20.dp)) {
                Text(
                    item.title.ifBlank { "Cartita" }, fontFamily = FontFamily.Cursive, fontWeight = FontWeight.Bold,
                    fontSize = 30.sp, color = Ink
                )
                Spacer(Modifier.height(10.dp))
                Text(item.description, fontFamily = FontFamily.Cursive, fontSize = 22.sp, color = Ink, lineHeight = 28.sp)
                if (item.tagList.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { item.tagList.forEach { TagChip(it) } }
                }
            }
            item.isAudio -> Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CassetteArt(item.title, false, tapeColor(item.id), Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
                Text(item.title, fontWeight = FontWeight.Black, fontSize = 22.sp, color = Ink, textAlign = TextAlign.Center)
                Text("📼 " + mmss(item.duration), color = Muted, fontSize = 14.sp)
            }
            else -> {
                Box(Modifier.fillMaxWidth().aspectRatio(if (item.isImage) 0.85f else 1f).background(Yellow)) {
                    if (item.image.isNotBlank()) {
                        AsyncImage(
                            model = imageModel(item), contentDescription = null,
                            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            item.site.take(1).uppercase(), fontSize = 64.sp, fontWeight = FontWeight.Black,
                            color = Black, modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    if (item.video && item.image.isNotBlank()) PlayBadge(64.dp, Modifier.align(Alignment.Center))
                }
                HorizontalDivider(color = Ink, thickness = 2.dp)
                Column(Modifier.padding(16.dp)) {
                    if (item.isLink) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SiteBadge(hostOf(item.url), 20.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(item.site, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Muted)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(item.title, fontWeight = FontWeight.Black, fontSize = 20.sp, color = Ink)
                    val body = item.description.substringAfter("\n\n", item.description)
                    if (body.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(body, fontSize = 14.sp, color = Ink, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    }
                    if (item.tagList.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { item.tagList.forEach { TagChip(it) } }
                    }
                }
            }
        }
    }
}

// ============ AJUSTES ============
@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink)
            Text(subtitle, fontSize = 12.sp, color = Muted)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Yellow, checkedThumbColor = Black, checkedBorderColor = Ink)
        )
    }
}

@Composable
fun SettingsScreen(vm: MainVM, pad: PaddingValues) {
    val haptics by vm.haptics.collectAsState()
    val sounds by vm.sounds.collectAsState()
    val theme by vm.theme.collectAsState()
    val remind by vm.remindDays.collectAsState()
    val l1 by vm.line1.collectAsState()
    val l2 by vm.line2.collectAsState()
    var showTitle by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) vm.say("Activa las notificaciones de Museum en los ajustes del sistema para recibir avisos")
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            NeoIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Volver") { vm.pop() }
            Text("Ajustes", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Ink, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(47.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text("PREFERENCIAS", fontWeight = FontWeight.Black, fontSize = 12.sp, color = Muted)
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).neo(CardBg, 16.dp, 4.dp).padding(16.dp)) {
            SettingSwitch("Respuesta háptica", "Vibrar al realizar acciones y al jugar con los recuerdos", haptics) { vm.setHaptics(it) }
            HorizontalDivider(color = Ink.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 8.dp))
            SettingSwitch("Sonidos", "Golpes y roces al mover los recuerdos", sounds) { vm.setSounds(it) }
            HorizontalDivider(color = Ink.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 8.dp))
            Text("Modo oscuro", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink)
            Spacer(Modifier.height(8.dp))
            ChoiceChips(listOf("Sistema", "Claro", "Oscuro"), theme) { vm.setTheme(it) }
            HorizontalDivider(color = Ink.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 12.dp))
            Column(Modifier.fillMaxWidth().clickable { showTitle = true }) {
                Text("Título de inicio", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink)
                Text(listOf(l1, l2).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Oculto" }, fontSize = 12.sp, color = Muted)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("RECORDATORIOS", fontWeight = FontWeight.Black, fontSize = 12.sp, color = Muted)
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).neo(CardBg, 16.dp, 4.dp).padding(16.dp)) {
            SettingSwitch(
                "Recordatorios de guardados nuevos",
                "Avisos suaves a las 20:00 para revisar lo que aún no viste", remind > 0
            ) { on ->
                if (on) {
                    if (Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                    vm.setRemind(1)
                } else vm.setRemind(0)
            }
            if (remind > 0) {
                Spacer(Modifier.height(8.dp))
                val opts = listOf(1, 3, 7)
                ChoiceChips(listOf("Cada día", "Cada 3 días", "Cada semana"), opts.indexOf(remind).coerceAtLeast(0)) { vm.setRemind(opts[it]) }
            }
        }
    }

    if (showTitle) {
        var a by remember { mutableStateOf(l1) }
        var b by remember { mutableStateOf(l2) }
        AlertDialog(
            onDismissRequest = { showTitle = false },
            title = { Text("Título de inicio", fontWeight = FontWeight.Black) },
            text = {
                Column {
                    OutlinedTextField(a, { a = it.take(24) }, label = { Text("Línea 1") }, singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(b, { b = it.take(24) }, label = { Text("Línea 2") }, singleLine = true)
                    Spacer(Modifier.height(6.dp))
                    Text("Deja ambas vacías para ocultar el título.", fontSize = 12.sp, color = Muted)
                }
            },
            confirmButton = { TextButton(onClick = { vm.setTitleLines(a.trim(), b.trim()); showTitle = false }) { Text("Guardar", color = Ink, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { showTitle = false }) { Text("Cancelar", color = Ink) } }
        )
    }
}

// ============ CARTITAS ============
@Composable
fun NoteScreen(vm: MainVM, id: Long, pad: PaddingValues) {
    val flow = remember(id) { vm.item(id) }
    val item by flow.collectAsState(initial = null)
    item?.let { NoteContent(vm, it, pad) }
}

@Composable
private fun NoteContent(vm: MainVM, item: Item, pad: PaddingValues) {
    val ctx = LocalContext.current
    var t by remember { mutableStateOf(item.title) }
    var b by remember { mutableStateOf(item.description) }
    var confirm by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(item)
    val tt by rememberUpdatedState(t)
    val bb by rememberUpdatedState(b)

    LaunchedEffect(t, b) {
        if (t != item.title || b != item.description) {
            delay(500)
            vm.setNote(item.id, t, b)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (tt.isBlank() && bb.isBlank()) vm.delete(latest) else vm.setNote(latest.id, tt, bb)
        }
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            NeoIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Volver") { vm.pop() }
            Spacer(Modifier.weight(1f))
            NeoIconButton(Icons.Filled.Share, "Compartir") { shareItem(ctx, item.copy(title = t, description = b)) }
            Spacer(Modifier.width(10.dp))
            NeoIconButton(Icons.Filled.Delete, "Eliminar") { confirm = true }
        }
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).neo(Cream, 8.dp, 4.dp).padding(20.dp)) {
            BasicTextField(
                value = t, onValueChange = { t = it },
                textStyle = TextStyle(fontFamily = FontFamily.Cursive, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Ink),
                cursorBrush = SolidColor(Ink), modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    Box {
                        if (t.isEmpty()) Text("Título (opcional)", fontFamily = FontFamily.Cursive, fontSize = 28.sp, color = Muted)
                        inner()
                    }
                }
            )
            Spacer(Modifier.height(10.dp))
            BasicTextField(
                value = b, onValueChange = { b = it },
                textStyle = TextStyle(fontFamily = FontFamily.Cursive, fontSize = 22.sp, color = Ink, lineHeight = 30.sp),
                cursorBrush = SolidColor(Ink), modifier = Modifier.fillMaxWidth().heightIn(min = 280.dp),
                decorationBox = { inner ->
                    Box {
                        if (b.isEmpty()) Text("Escribe tu cartita…", fontFamily = FontFamily.Cursive, fontSize = 22.sp, color = Muted)
                        inner()
                    }
                }
            )
            Text(
                SimpleDateFormat("d MMM yyyy", Locale("es", "AR")).format(item.createdAt) + "  💌",
                fontFamily = FontFamily.Cursive, fontSize = 16.sp, color = Muted, modifier = Modifier.align(Alignment.End)
            )
        }
        Spacer(Modifier.height(20.dp))
        TagsSection(vm, item)
        Spacer(Modifier.height(24.dp))
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("¿Eliminar cartita?", fontWeight = FontWeight.Black) },
            text = { Text("Esta acción no se puede deshacer.") },
            confirmButton = { TextButton(onClick = { confirm = false; vm.pop(); vm.delete(item) }) { Text("Eliminar", color = Pink, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancelar", color = Ink) } }
        )
    }
}

// ============ CASSETTES: GRABAR ============
@Composable
fun RecordScreen(vm: MainVM, pad: PaddingValues) {
    val ctx = LocalContext.current
    val tap = rememberTap()
    val recorder = remember { AudioRecorder(ctx) }
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var title by remember { mutableStateOf("") }

    fun finish() {
        val r = recorder.stop()
        recording = false
        if (r == null) { vm.say("No se pudo guardar la grabación"); return }
        vm.saveAudio(r.first, r.second, title) { id -> vm.pop(); vm.push(Screen.Cassette(id)) }
    }
    fun begin() {
        if (recorder.start()) { recording = true; elapsed = 0L } else vm.say("No pude iniciar la grabación")
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) begin() else vm.say("Necesito el permiso de micrófono para grabar")
    }
    DisposableEffect(Unit) {
        recorder.onMax = { finish() }
        onDispose { recorder.cancel() }
    }
    LaunchedEffect(recording) {
        while (recording) { elapsed = recorder.elapsed(); delay(200) }
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            NeoIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Volver") { vm.pop() }
            Text("Nuevo cassette", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Ink, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(47.dp))
        }
        Spacer(Modifier.height(24.dp))
        CassetteArt(title.ifBlank { "Mi cassette" }, recording, Pink, Modifier.fillMaxWidth().padding(horizontal = 8.dp))
        Spacer(Modifier.height(20.dp))
        Text(
            mmss(elapsed) + " / " + mmss(AudioRecorder.MAX_MS.toLong()),
            fontWeight = FontWeight.Black, fontSize = 34.sp, color = Ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).neo(CardBg, 14.dp, 4.dp).padding(14.dp)) {
            BasicTextField(
                value = title, onValueChange = { title = it.take(30) }, singleLine = true, enabled = true,
                textStyle = TextStyle(fontSize = 16.sp, color = Ink), cursorBrush = SolidColor(Ink),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    Box {
                        if (title.isEmpty()) Text("Ponle nombre a tu cassette", color = Muted, fontSize = 16.sp)
                        inner()
                    }
                }
            )
        }
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).neo(if (recording) Yellow else Pink, 18.dp, 4.dp)
                .clickable {
                    tap()
                    if (recording) finish()
                    else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin()
                    else permission.launch(Manifest.permission.RECORD_AUDIO)
                }.padding(vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (recording) "■  Detener y guardar" else "●  Grabar",
                fontWeight = FontWeight.Black, fontSize = 20.sp, color = if (recording) Black else Color.White
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Cada cassette dura hasta 3 minutos.", fontSize = 12.sp, color = Muted,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )
    }
}

// ============ CASSETTES: ESCUCHAR ============
@Composable
fun CassetteScreen(vm: MainVM, id: Long, pad: PaddingValues) {
    val flow = remember(id) { vm.item(id) }
    val item by flow.collectAsState(initial = null)
    LaunchedEffect(id) { vm.markSeen(id) }
    item?.let { CassetteContent(vm, it, pad) }
}

@Composable
private fun CassetteContent(vm: MainVM, item: Item, pad: PaddingValues) {
    val ctx = LocalContext.current
    val tap = rememberTap()
    val player = remember { CassettePlayer() }
    var pos by remember { mutableFloatStateOf(0f) }
    var dur by remember { mutableFloatStateOf(item.duration.toFloat().coerceAtLeast(1f)) }
    var ok by remember { mutableStateOf(true) }
    var rename by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }

    DisposableEffect(item.url) {
        ok = player.load(item.url)
        if (ok) dur = player.duration().toFloat().coerceAtLeast(1f)
        onDispose { player.release() }
    }
    LaunchedEffect(player.playing) {
        while (player.playing) { pos = player.position().toFloat(); delay(150) }
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            NeoIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Volver") { vm.pop() }
        }
        Spacer(Modifier.height(20.dp))
        CassetteArt(item.title, player.playing, tapeColor(item.id), Modifier.fillMaxWidth().padding(horizontal = 8.dp))
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.Top) {
            Text(item.title, fontWeight = FontWeight.Black, fontSize = 22.sp, color = Ink, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            NeoIconButton(Icons.Filled.Edit, "Renombrar") { rename = true }
        }
        Text(
            SimpleDateFormat("d MMM yyyy, HH:mm", Locale("es", "AR")).format(item.createdAt),
            fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(Modifier.height(16.dp))
        if (!ok) {
            Text("No se pudo abrir el audio.", color = Pink, fontWeight = FontWeight.Bold)
        } else {
            Slider(
                value = pos.coerceIn(0f, dur), onValueChange = { pos = it; player.seek(it.toInt()) },
                valueRange = 0f..dur,
                colors = SliderDefaults.colors(thumbColor = Yellow, activeTrackColor = Ink, inactiveTrackColor = Muted.copy(alpha = 0.3f))
            )
            Row(Modifier.fillMaxWidth()) {
                Text(mmss(pos.toLong()), fontSize = 12.sp, color = Muted, modifier = Modifier.weight(1f))
                Text(mmss(dur.toLong()), fontSize = 12.sp, color = Muted)
            }
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).neo(Yellow, 18.dp, 4.dp)
                    .clickable { tap(); player.toggle() }.padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (player.playing) "❚❚  Pausar" else "▶  Reproducir", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Black)
            }
        }
        Spacer(Modifier.height(16.dp))
        ActionBar(
            listOf(
                Act(Icons.Filled.Share, "Compartir") { shareItem(ctx, item) },
                Act(Icons.Filled.Delete, "Eliminar", true) { confirm = true }
            )
        )
        Spacer(Modifier.height(20.dp))
        TagsSection(vm, item)
        Spacer(Modifier.height(24.dp))
    }

    if (rename) {
        var t by remember { mutableStateOf(item.title) }
        AlertDialog(
            onDismissRequest = { rename = false },
            title = { Text("Renombrar cassette", fontWeight = FontWeight.Black) },
            text = { OutlinedTextField(t, { t = it.take(30) }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.rename(item.id, t); rename = false }) { Text("Guardar", color = Ink, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { rename = false }) { Text("Cancelar", color = Ink) } }
        )
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("¿Eliminar cassette?", fontWeight = FontWeight.Black) },
            text = { Text("Esta acción no se puede deshacer.") },
            confirmButton = { TextButton(onClick = { confirm = false; vm.pop(); vm.delete(item) }) { Text("Eliminar", color = Pink, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancelar", color = Ink) } }
        )
    }
}
