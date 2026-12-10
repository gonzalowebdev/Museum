@file:OptIn(ExperimentalLayoutApi::class)

package com.gonzalowebdev.museum

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

private val sortLabels = listOf("Más recientes primero", "Más antiguos primero", "Título A-Z", "Sitio A-Z")

@Composable
fun QuickAction(icon: ImageVector, label: String, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    val tap = rememberTap()
    Row(
        modifier.padding(end = 4.dp, bottom = 4.dp).neo(bg, 12.dp, 4.dp).clickable { tap(); onClick() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, fontWeight = FontWeight.Black, fontSize = 14.sp, color = fg)
    }
}

@Composable
fun HomeScreen(vm: MainVM, pad: PaddingValues) {
    val list by vm.visible.collectAsState()
    val all by vm.items.collectAsState()
    val sort by vm.sort.collectAsState()
    val query by vm.query.collectAsState()
    val type by vm.typeFilter.collectAsState()
    val tag by vm.tagFilter.collectAsState()
    var input by remember { mutableStateOf("") }
    var showSort by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val filtered = query.isNotBlank() || type != "all" || tag != null

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                NeoIconButton(AppIcons.Settings, "Menú") { vm.push(Screen.Menu(false)) }
                Spacer(Modifier.weight(1f))
                Wordmark()
                Spacer(Modifier.weight(1f))
                NeoIconButton(AppIcons.Search, "Buscar") { vm.push(Screen.Menu(true)) }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { RetroStripes(Modifier.padding(vertical = 4.dp)) }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).padding(end = 4.dp, bottom = 4.dp).neo(CardBg, 14.dp, 4.dp)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = input, onValueChange = { input = it }, singleLine = true,
                        textStyle = TextStyle(fontFamily = AppFont, fontSize = 15.sp, color = Ink),
                        cursorBrush = SolidColor(Ink),
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = KeyboardType.Uri),
                        keyboardActions = KeyboardActions(onDone = { if (vm.saveInput(input)) input = "" }),
                        decorationBox = { inner ->
                            Box {
                                if (input.isEmpty()) Text("Pega un enlace", color = Muted, fontSize = 15.sp, maxLines = 1)
                                inner()
                            }
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "PEGAR", fontWeight = FontWeight.Black, fontSize = 13.sp, color = Ink,
                        modifier = Modifier.clickable { input = clipboard.getText()?.text ?: input }
                    )
                }
                Spacer(Modifier.width(10.dp))
                NeoIconButton(AppIcons.Add, "Guardar", Yellow) { if (vm.saveInput(input)) input = "" }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickAction(AppIcons.Note, "Nota", Yellow, Black, Modifier.weight(1f)) { vm.createNote() }
                    QuickAction(AppIcons.Cassette, "Cassette", Blue, PaperC, Modifier.weight(1f)) { vm.push(Screen.Record) }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickAction(AppIcons.Dice, "Al azar", Pink, PaperC, Modifier.weight(1f)) { vm.startFocus(true) }
                    QuickAction(AppIcons.Target, "Enfoque", CardBg, Ink, Modifier.weight(1f)) { vm.startFocus(false) }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (filtered) "Resultados (${list.size})" else "Guardados (${all.size})",
                    fontWeight = FontWeight.Black, fontSize = 17.sp, color = Ink, modifier = Modifier.weight(1f)
                )
                if (filtered) {
                    Text(
                        "QUITAR FILTROS", fontWeight = FontWeight.Black, fontSize = 12.sp, color = Pink,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.padding(end = 14.dp).clickable { vm.clearFilters() }
                    )
                }
                Text(
                    "ORDENAR", fontWeight = FontWeight.Black, fontSize = 12.sp, color = Ink,
                    textDecoration = TextDecoration.Underline, modifier = Modifier.clickable { showSort = true }
                )
            }
        }
        if (list.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    if (filtered) "Nada coincide con esos filtros."
                    else "Todavía no hay nada. Comparte un enlace o una imagen desde cualquier app y elige Museum, o escribe una nota.",
                    color = Muted, fontSize = 15.sp, modifier = Modifier.padding(vertical = 24.dp)
                )
            }
        }
        items(list, key = { it.id }) { it -> PatchCell(it) { vm.open(it) } }
    }

    if (showSort) {
        AlertDialog(
            onDismissRequest = { showSort = false },
            title = { Text("Ordenar guardados", fontWeight = FontWeight.Black) },
            text = {
                Column {
                    sortLabels.forEachIndexed { i, label ->
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.setSort(i); showSort = false }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (i == sort) Icon(AppIcons.Check, null, tint = Ink, modifier = Modifier.size(20.dp))
                            else Spacer(Modifier.width(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(label, fontWeight = if (i == sort) FontWeight.Black else FontWeight.Medium, fontSize = 16.sp, color = Ink)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSort = false }) { Text("Cerrar", color = Ink) } }
        )
    }
}

// ---------- utilidades compartidas ----------
fun shareItem(ctx: Context, item: Item) {
    val i = Intent(Intent.ACTION_SEND)
    when {
        item.isImage -> {
            i.type = "image/*"
            i.putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(ctx, ctx.packageName + ".files", File(item.image)))
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        item.isVideoFile -> {
            i.type = "video/*"
            i.putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(ctx, ctx.packageName + ".files", File(item.url)))
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        item.isAudio -> {
            i.type = "audio/mp4"
            i.putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(ctx, ctx.packageName + ".files", File(item.url)))
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        item.isNote -> {
            i.type = "text/plain"
            i.putExtra(Intent.EXTRA_TEXT, (item.title + "\n\n" + item.description).trim())
        }
        else -> {
            i.type = "text/plain"
            i.putExtra(Intent.EXTRA_TEXT, item.url)
        }
    }
    ctx.startActivity(Intent.createChooser(i, null))
}

class Act(val icon: ImageVector, val label: String, val danger: Boolean = false, val onClick: () -> Unit)

@Composable
fun ActionBar(acts: List<Act>) {
    val tap = rememberTap()
    Row(Modifier.fillMaxWidth().padding(end = 3.dp, bottom = 3.dp).neo(CardBg, 14.dp, 3.dp).height(IntrinsicSize.Min)) {
        acts.forEachIndexed { i, a ->
            if (i > 0) VerticalDivider(color = Ink, thickness = 2.dp)
            Column(
                Modifier.weight(1f).clickable { tap(); a.onClick() }.padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(a.icon, a.label, tint = if (a.danger) Pink else Ink)
                Text(a.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (a.danger) Pink else Ink)
            }
        }
    }
}

@Composable
fun TagsSection(vm: MainVM, item: Item) {
    var addTag by remember { mutableStateOf(false) }
    Text("ETIQUETAS", fontWeight = FontWeight.Black, fontSize = 12.sp, color = Muted)
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item.tagList.forEach { t -> TagChip(t, onRemove = { vm.removeTag(item, t) }) }
        Text(
            "+ Añadir", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Ink,
            modifier = Modifier.padding(end = 2.dp, bottom = 2.dp).neo(CardBg, 8.dp, 2.dp)
                .clickable { addTag = true }.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
    if (addTag) {
        var t by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addTag = false },
            title = { Text("Nueva etiqueta", fontWeight = FontWeight.Black) },
            text = { OutlinedTextField(t, { t = it }, singleLine = true, label = { Text("Nombre") }) },
            confirmButton = { TextButton(onClick = { vm.addTag(item, t); addTag = false }) { Text("Crear", color = Ink, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { addTag = false }) { Text("Cancelar", color = Ink) } }
        )
    }
}

@Composable
private fun NotesSection(vm: MainVM, item: Item) {
    var notes by remember { mutableStateOf(item.notes) }
    LaunchedEffect(notes) {
        if (notes != item.notes) {
            delay(600)
            vm.setNotes(item.id, notes)
        }
    }
    Text("NOTAS", fontWeight = FontWeight.Black, fontSize = 12.sp, color = Muted)
    Spacer(Modifier.height(8.dp))
    Box(Modifier.fillMaxWidth().neo(Cream, 12.dp, 0.dp).heightIn(min = 100.dp).padding(12.dp)) {
        BasicTextField(
            value = notes, onValueChange = { notes = it },
            textStyle = TextStyle(fontFamily = AppFont, fontSize = 15.sp, color = Ink), cursorBrush = SolidColor(Ink),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box {
                    if (notes.isEmpty()) Text("Toca para añadir notas…", color = Muted, fontSize = 15.sp)
                    inner()
                }
            }
        )
    }
}

// ---------- detalle de link / imagen / video ----------
@Composable
fun DetailScreen(vm: MainVM, id: Long, pad: PaddingValues) {
    val flow = remember(id) { vm.item(id) }
    val item by flow.collectAsState(initial = null)
    LaunchedEffect(id) { vm.markSeen(id) }
    item?.let { DetailContent(vm, it, pad) }
}

@Composable
private fun DetailContent(vm: MainVM, item: Item, pad: PaddingValues) {
    val ctx = LocalContext.current
    val tap = rememberTap()
    var editing by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf(item.title) }
    var more by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val hasImage = item.image.isNotBlank()
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.replaceImage(item.id, item.image, uri)
    }

    val parts = item.description.split("\n\n", limit = 2)
    val head = if (item.site == "Instagram" && parts.size == 2) parts[0] else null
    val body = if (head != null) parts[1] else item.description

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = pad.calculateBottomPadding())) {
        // la imagen se muestra completa, con su proporción original (nada recortado)
        Box(Modifier.fillMaxWidth().then(if (hasImage) Modifier.background(Color.Black) else Modifier)) {
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.statusBarsPadding().height(72.dp))
                if (hasImage) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        AsyncImage(
                            model = imageModel(item), contentDescription = null, contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 560.dp)
                                .clickable { vm.push(Screen.Viewer(item.id)) }
                        )
                        if (item.isVideoFile) PlayBadge(44.dp)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp).align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NeoIconButton(AppIcons.Back, "Volver") { vm.pop() }
                Spacer(Modifier.weight(1f))
                if (hasImage) NeoPill(if (item.isVideoFile) "Reproducir" else "Ver completa") { vm.push(Screen.Viewer(item.id)) }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(16.dp).padding(end = 4.dp, bottom = 4.dp)
                .neo(CardBg, 20.dp, 4.dp).padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.isLink) {
                    SiteBadge(hostOf(item.url), 22.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(item.site, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
            }
            Spacer(Modifier.height(8.dp))
            if (editing) {
                OutlinedTextField(title, { title = it }, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { title = item.title; editing = false }) { Text("Cancelar", color = Ink) }
                    TextButton(onClick = { vm.rename(item.id, title); editing = false }) { Text("Guardar", color = Ink, fontWeight = FontWeight.Black) }
                }
            } else {
                Row(verticalAlignment = Alignment.Top) {
                    Text(item.title, fontWeight = FontWeight.Black, fontSize = 22.sp, color = Ink, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    NeoIconButton(AppIcons.Edit, "Editar título") { title = item.title; editing = true }
                }
            }
            Text(
                SimpleDateFormat("d MMM yyyy, HH:mm", Locale("es", "AR")).format(item.createdAt),
                fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )
            if (item.isLink) {
                Row(
                    Modifier.fillMaxWidth().padding(end = 3.dp, bottom = 3.dp).neo(Yellow, 16.dp, 3.dp)
                        .clickable {
                            tap()
                            try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url))) }
                            catch (_: ActivityNotFoundException) { }
                        }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Abrir enlace", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Black)
                        Text(item.url, fontSize = 12.sp, color = Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(AppIcons.External, null, tint = Black, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.height(12.dp))
            } else if (item.isVideoFile) {
                Box(
                    Modifier.fillMaxWidth().padding(end = 3.dp, bottom = 3.dp).neo(Yellow, 16.dp, 3.dp)
                        .clickable { tap(); vm.push(Screen.Viewer(item.id)) }.padding(14.dp),
                    contentAlignment = Alignment.Center
                ) { IconLabel(AppIcons.Play, "Reproducir en pantalla completa", Black) }
                Spacer(Modifier.height(12.dp))
            }
            ActionBar(buildList {
                add(Act(AppIcons.Share, "Compartir") { shareItem(ctx, item) })
                if (item.isLink) add(Act(AppIcons.Refresh, "Actualizar") { vm.refresh(item) })
                if (item.isLink) add(Act(AppIcons.ImageIcon, "Imagen") { pickImage.launch("image/*") })
                add(Act(AppIcons.Trash, "Eliminar", true) { confirm = true })
            })
            if (item.description.isNotBlank()) {
                Spacer(Modifier.height(18.dp))
                Text("DESCRIPCIÓN", fontWeight = FontWeight.Black, fontSize = 12.sp, color = Muted)
                Spacer(Modifier.height(6.dp))
                if (head != null) {
                    Text(head, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Muted)
                    Spacer(Modifier.height(8.dp))
                }
                if (body.isNotBlank()) {
                    Text(
                        body, fontSize = 15.sp, color = Ink,
                        maxLines = if (more) Int.MAX_VALUE else 6, overflow = TextOverflow.Ellipsis
                    )
                    if (body.length > 220) {
                        Text(
                            if (more) "Ver menos" else "Ver más", fontWeight = FontWeight.Bold, color = Ink,
                            textDecoration = TextDecoration.Underline,
                            modifier = Modifier.padding(top = 6.dp).clickable { more = !more }
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            TagsSection(vm, item)
            Spacer(Modifier.height(18.dp))
            NotesSection(vm, item)
        }
        Spacer(Modifier.height(8.dp))
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("¿Eliminar guardado?", fontWeight = FontWeight.Black) },
            text = { Text("Esta acción no se puede deshacer.") },
            confirmButton = { TextButton(onClick = { confirm = false; vm.pop(); vm.delete(item) }) { Text("Eliminar", color = Pink, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancelar", color = Ink) } }
        )
    }
}
