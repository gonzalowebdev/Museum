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
import androidx.compose.foundation.lazy.staggeredgrid.*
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
fun QuickAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val tap = rememberTap()
    Column(
        modifier.padding(end = 3.dp, bottom = 3.dp).neo(CardBg, 12.dp, 3.dp).clickable { tap(); onClick() }.padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, label, tint = Ink, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Ink, maxLines = 1)
    }
}

@Composable
fun HomeScreen(vm: MainVM, pad: PaddingValues) {
    val list by vm.items.collectAsState()
    val l1 by vm.line1.collectAsState()
    val l2 by vm.line2.collectAsState()
    val sort by vm.sort.collectAsState()
    var input by remember { mutableStateOf("") }
    var showSort by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalItemSpacing = 12.dp
    ) {
        item(span = StaggeredGridItemSpan.FullLine) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                NeoIconButton(AppIcons.Settings, "Ajustes") { vm.push(Screen.Settings) }
                Spacer(Modifier.weight(1f))
                NeoIconButton(AppIcons.Search, "Buscar") { vm.push(Screen.Search) }
            }
        }
        item(span = StaggeredGridItemSpan.FullLine) {
            Column(Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                if (l1.isNotBlank()) Text(l1, fontSize = 34.sp, fontWeight = FontWeight.Black, color = Ink, lineHeight = 40.sp)
                if (l2.isNotBlank()) Text(l2, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Ink, lineHeight = 32.sp)
            }
        }
        item(span = StaggeredGridItemSpan.FullLine) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).padding(end = 4.dp, bottom = 4.dp).neo(CardBg, 14.dp, 4.dp)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = input, onValueChange = { input = it }, singleLine = true,
                        textStyle = TextStyle(fontSize = 15.sp, color = Ink),
                        cursorBrush = SolidColor(Ink),
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = KeyboardType.Uri),
                        keyboardActions = KeyboardActions(onDone = { if (vm.saveInput(input)) input = "" }),
                        decorationBox = { inner ->
                            Box {
                                if (input.isEmpty()) Text("Pega un enlace para guardarlo", color = Muted, fontSize = 15.sp, maxLines = 1)
                                inner()
                            }
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Pegar", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink,
                        modifier = Modifier.clickable { input = clipboard.getText()?.text ?: input }
                    )
                }
                Spacer(Modifier.width(10.dp))
                NeoIconButton(AppIcons.Add, "Guardar", Yellow) { if (vm.saveInput(input)) input = "" }
            }
        }
        item(span = StaggeredGridItemSpan.FullLine) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickAction(AppIcons.Note, "Nota", Modifier.weight(1f)) { vm.createNote() }
                QuickAction(AppIcons.Cassette, "Cassette", Modifier.weight(1f)) { vm.push(Screen.Record) }
                QuickAction(AppIcons.Dice, "Sorpréndeme", Modifier.weight(1f)) { vm.startFocus(true) }
                QuickAction(AppIcons.Target, "Enfoque", Modifier.weight(1f)) { vm.startFocus(false) }
            }
        }
        item(span = StaggeredGridItemSpan.FullLine) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Guardados (${list.size})", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Ink, modifier = Modifier.weight(1f))
                Text(
                    "Ordenar", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink,
                    textDecoration = TextDecoration.Underline, modifier = Modifier.clickable { showSort = true }
                )
            }
        }
        if (list.isEmpty()) {
            item(span = StaggeredGridItemSpan.FullLine) {
                Text(
                    "Todavía no hay nada. Comparte un enlace o una imagen desde cualquier app y elige Museum, o escribe una nota.",
                    color = Muted, fontSize = 15.sp, modifier = Modifier.padding(vertical = 24.dp)
                )
            }
        }
        items(list, key = { it.id }) { it -> ItemCard(it) { vm.open(it) } }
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

@Composable
fun SearchScreen(vm: MainVM, pad: PaddingValues) {
    val q by vm.query.collectAsState()
    val res by vm.results.collectAsState()
    val list by vm.items.collectAsState()
    val tags by vm.tags.collectAsState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Column(Modifier.fillMaxSize().padding(pad)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).padding(end = 4.dp, bottom = 4.dp).neo(CardBg, 14.dp, 4.dp).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(AppIcons.Search, null, tint = Ink)
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = q, onValueChange = { vm.query.value = it }, singleLine = true,
                    textStyle = TextStyle(fontSize = 15.sp, color = Ink),
                    cursorBrush = SolidColor(Ink),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    decorationBox = { inner ->
                        Box {
                            if (q.isEmpty()) Text("Busca guardados o #etiquetas", color = Muted, fontSize = 15.sp, maxLines = 1)
                            inner()
                        }
                    }
                )
            }
            Spacer(Modifier.width(10.dp))
            Text("Cancelar", fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.clickable { vm.pop() })
        }
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp
        ) {
            if (q.isBlank()) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Row(
                        Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).neo(Yellow, 14.dp, 4.dp).padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Stat(list.size, "Guardados")
                        Stat(list.count { it.isLink }, "Links")
                        Stat(list.count { it.isImage }, "Imágenes")
                        Stat(tags.size, "Etiquetas")
                    }
                }
                if (tags.isNotEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Column(Modifier.padding(top = 8.dp)) {
                            Text("ETIQUETAS", fontWeight = FontWeight.Black, fontSize = 13.sp, color = Ink)
                            Spacer(Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                tags.forEach { (t, n) -> TagChip("$t · $n", onClick = { vm.query.value = "#$t" }) }
                            }
                        }
                    }
                }
                if (list.isNotEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Text("GUARDADOS RECIENTES", fontWeight = FontWeight.Black, fontSize = 13.sp, color = Ink, modifier = Modifier.padding(top = 8.dp))
                    }
                    items(list.sortedByDescending { it.createdAt }.take(6), key = { it.id }) { it -> ItemCard(it) { vm.open(it) } }
                }
            } else {
                if (res.isEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Text("Sin resultados.", color = Muted, modifier = Modifier.padding(vertical = 24.dp))
                    }
                }
                items(res, key = { it.id }) { it -> ItemCard(it) { vm.open(it) } }
            }
        }
    }
}

@Composable
private fun Stat(n: Int, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(n.toString(), fontSize = 26.sp, fontWeight = FontWeight.Black, color = Black)
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Black)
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
            textStyle = TextStyle(fontSize = 15.sp, color = Ink), cursorBrush = SolidColor(Ink),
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
