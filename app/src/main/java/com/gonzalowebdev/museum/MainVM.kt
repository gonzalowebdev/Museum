package com.gonzalowebdev.museum

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface Screen {
    data object Home : Screen
    data class Menu(val focusSearch: Boolean) : Screen
    data object Settings : Screen
    data object Focus : Screen
    data object Record : Screen
    data class Detail(val id: Long) : Screen
    data class Viewer(val id: Long) : Screen
    data class Note(val id: Long) : Screen
    data class Cassette(val id: Long) : Screen
}

class MainVM(app: Application) : AndroidViewModel(app) {
    private val dao = AppDb.get(app).dao()
    private val prefs = app.getSharedPreferences("museum", Context.MODE_PRIVATE)

    init { viewModelScope.launch { dao.renameNoteSite() } }

    // ---- navegación ----
    var hostRoot: WeakReference<ViewGroup>? = null
    val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()
    fun push(s: Screen) { stack.add(s) }
    fun pop() {
        if (stack.size <= 1) return
        stack.removeAt(stack.lastIndex)
    }

    fun open(item: Item) {
        push(
            when (item.type) {
                "note" -> Screen.Note(item.id)
                "audio" -> Screen.Cassette(item.id)
                else -> Screen.Detail(item.id)
            }
        )
    }

    fun openItem(id: Long) { items.value.firstOrNull { it.id == id }?.let { open(it) } }

    fun openById(id: Long) {
        viewModelScope.launch {
            val item = dao.get(id) ?: return@launch
            stack.clear()
            stack.add(Screen.Home)
            open(item)
        }
    }

    // ---- preferencias ----
    val sort = MutableStateFlow(prefs.getInt("sort", 0))
    val query = MutableStateFlow("")
    val haptics = MutableStateFlow(prefs.getBoolean("haptics", true))
    val theme = MutableStateFlow(prefs.getInt("theme", 0)) // 0 sistema, 1 claro, 2 oscuro
    val remindDays = MutableStateFlow(prefs.getInt("remind", 0))
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    fun say(s: String) { messages.tryEmit(s) }

    fun setSort(v: Int) { sort.value = v; prefs.edit().putInt("sort", v).apply() }
    fun setHaptics(v: Boolean) { haptics.value = v; prefs.edit().putBoolean("haptics", v).apply() }
    fun setTheme(v: Int) { theme.value = v; prefs.edit().putInt("theme", v).apply() }
    fun setRemind(days: Int) {
        remindDays.value = days
        prefs.edit().putInt("remind", days).apply()
        Reminders.apply(getApplication(), days)
    }

    // ---- datos ----
    val items: StateFlow<List<Item>> = combine(dao.all(), sort) { list, s ->
        when (s) {
            1 -> list.sortedBy { it.createdAt }
            2 -> list.sortedBy { it.title.lowercase() }
            3 -> list.sortedBy { it.site.lowercase() }
            else -> list.sortedByDescending { it.createdAt }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val results: StateFlow<List<Item>> = combine(items, query) { list, q ->
        val t = q.trim().lowercase()
        when {
            t.isEmpty() -> emptyList()
            t.startsWith("#") -> list.filter { i -> i.tagList.any { it.lowercase() == t.drop(1) } }
            else -> list.filter { i ->
                listOf(i.title, i.site, i.description, i.notes, i.url, i.tags).any { it.lowercase().contains(t) }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val typeFilter = MutableStateFlow("all")
    val tagFilter = MutableStateFlow<String?>(null)
    fun clearFilters() { query.value = ""; typeFilter.value = "all"; tagFilter.value = null }

    val visible: StateFlow<List<Item>> = combine(items, query, typeFilter, tagFilter) { list, q, ty, tg ->
        val t = q.trim().lowercase()
        list.filter { i ->
            (ty == "all" || i.type == ty) && (tg == null || i.tagList.any { it == tg }) &&
                (t.isEmpty() || listOf(i.title, i.site, i.description, i.notes, i.url, i.tags).any { it.lowercase().contains(t) })
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val tags: StateFlow<List<Pair<String, Int>>> = items.map { list ->
        list.flatMap { it.tagList }.groupingBy { it }.eachCount().toList().sortedBy { it.first.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun item(id: Long): Flow<Item?> = dao.byId(id)
    fun markSeen(id: Long) { viewModelScope.launch { dao.setSeen(id) } }

    // ---- modo Enfoque / Sorpréndeme ----
    var focusIds by mutableStateOf<List<Long>>(emptyList())

    fun startFocus(random: Boolean) {
        val all = items.value
        if (all.isEmpty()) { say("Aún no hay nada guardado"); return }
        focusIds = if (random) all.shuffled().map { it.id }
        else (all.filter { !it.seen } + all.filter { it.seen }).map { it.id }
        push(Screen.Focus)
    }

    // ---- guardar links ----
    fun saveShared(text: String) {
        val u = Regex("https?://\\S+").find(text)?.value
        if (u == null) say("No encontré un enlace") else saveLink(u)
    }

    fun saveInput(raw: String): Boolean {
        val t = raw.trim()
        val u = when {
            t.isEmpty() -> null
            Regex("^https?://\\S+$").matches(t) -> t
            Regex("^[\\w.-]+\\.[a-zA-Z]{2,}(/\\S*)?$").matches(t) -> "https://$t"
            else -> Regex("https?://\\S+").find(t)?.value
        }
        if (u == null) { say("Pega un enlace válido"); return false }
        saveLink(u)
        return true
    }

    fun saveLink(url: String) {
        viewModelScope.launch {
            val clean = normalizeUrl(url.trimEnd('.', ',', ')', ';'))
            if (dao.idByUrl(clean) != null) { say("Ya estaba guardado"); return@launch }
            val host = hostOf(clean)
            val site = if (host.endsWith("instagram.com")) "Instagram" else host
            val id = dao.insert(Item(type = "link", url = clean, title = site, site = site))
            say("Guardado")
            applyMeta(id, clean, site, "", "", "", false)
        }
    }

    /** Tuits: se guardan como la captura rectangular del tuit. */
    private suspend fun tweetMeta(id: Long, url: String, oldTitle: String, oldDesc: String, oldImage: String): Boolean {
        val tid = TweetCapture.idOf(url) ?: return false
        val data = TweetCapture.oembed(url)
        var bmp: Bitmap? = hostRoot?.get()?.let { TweetCapture.webCapture(it, tid) }
        if (bmp == null && data != null) {
            val m = MetaFetcher.fetch(getApplication(), url)
            val media = if (m.image.isNotBlank()) MetaFetcher.fetchBitmap(m.image) else null
            bmp = TweetCapture.card(data, media)
        }
        if (bmp == null) return false
        val dir = File(getApplication<Application>().filesDir, "thumbs").apply { mkdirs() }
        val f = File(dir, "tw_${id}_${System.currentTimeMillis()}.png")
        withContext(Dispatchers.IO) { FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        if (oldImage.startsWith("/") && oldImage != f.absolutePath) runCatching { File(oldImage).delete() }
        dao.setMeta(
            id,
            data?.let { "${it.author} en X" } ?: oldTitle,
            "X",
            data?.text?.ifBlank { oldDesc } ?: oldDesc,
            f.absolutePath,
            false
        )
        return true
    }

    /** Instagram: se captura la publicación en un WebView oculto, sin depender de ninguna API. */
    private suspend fun instagramShot(id: Long, url: String, oldTitle: String, oldDesc: String, oldImage: String, oldVideo: Boolean): Boolean {
        val code = igCode(url) ?: return false
        val root = hostRoot?.get() ?: return false
        val shot = PageCapture.instagram(root, code) ?: return false
        val dir = File(getApplication<Application>().filesDir, "thumbs").apply { mkdirs() }
        val f = File(dir, "ig_${id}_${System.currentTimeMillis()}.jpg")
        withContext(Dispatchers.IO) { FileOutputStream(f).use { shot.bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) } }
        if (oldImage.startsWith("/") && oldImage != f.absolutePath) runCatching { File(oldImage).delete() }
        dao.setMeta(
            id,
            if (shot.user.isNotBlank()) "${shot.user} on Instagram" else oldTitle,
            "Instagram",
            shot.caption.ifBlank { oldDesc },
            f.absolutePath,
            shot.video || oldVideo
        )
        return true
    }

    private suspend fun applyMeta(id: Long, url: String, oldTitle: String, oldDesc: String, oldImage: String, oldSite: String, oldVideo: Boolean): Boolean {
        if (TweetCapture.idOf(url) != null && tweetMeta(id, url, oldTitle, oldDesc, oldImage)) return true
        if (instagramShot(id, url, oldTitle, oldDesc, oldImage, oldVideo)) return true
        val m = MetaFetcher.fetch(getApplication(), url)
        if (m.title.isBlank() && m.image.isBlank() && m.description.isBlank()) return false
        val img = if (m.image.isNotBlank()) MetaFetcher.downloadThumb(getApplication(), m.image, id) else oldImage
        if (oldImage.startsWith("/") && img != oldImage) runCatching { File(oldImage).delete() }
        dao.setMeta(
            id,
            m.title.ifBlank { oldTitle },
            m.site.ifBlank { oldSite },
            m.description.ifBlank { oldDesc },
            img,
            m.video || oldVideo
        )
        return true
    }

    fun refresh(item: Item) {
        if (!item.isLink) return
        viewModelScope.launch {
            say("Actualizando…")
            val ok = applyMeta(item.id, item.url, item.title, item.description, item.image, item.site, item.video)
            say(if (ok) "Actualizado" else "No se pudo actualizar")
        }
    }

    // ---- imágenes ----
    fun saveImage(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val ctx = getApplication<Application>()
                val dir = File(ctx.filesDir, "images").apply { mkdirs() }
                val f = File(dir, "img_${System.currentTimeMillis()}")
                ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                dao.insert(Item(type = "image", title = "Imagen", site = "Imagen", image = f.absolutePath))
                say("Imagen guardada")
            } catch (e: Exception) {
                say("No pude guardar la imagen")
            }
        }
    }

    // ---- videos (se guarda una copia para poder verlos completos) ----
    fun saveVideo(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val ctx = getApplication<Application>()
                val dir = File(ctx.filesDir, "videos").apply { mkdirs() }
                val ext = ctx.contentResolver.getType(uri)?.substringAfter('/')?.takeIf { it.isNotBlank() && it.length < 6 } ?: "mp4"
                val f = File(dir, "vid_${System.currentTimeMillis()}.$ext")
                ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                val mmr = MediaMetadataRetriever()
                var dur = 0L
                var thumb = ""
                try {
                    mmr.setDataSource(f.absolutePath)
                    dur = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    val frame = mmr.getFrameAtTime(minOf(dur * 250L, 2_000_000L), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (frame != null) {
                        val td = File(ctx.filesDir, "thumbs").apply { mkdirs() }
                        val tf = File(td, "v_${System.currentTimeMillis()}.jpg")
                        FileOutputStream(tf).use { frame.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                        thumb = tf.absolutePath
                    }
                } finally {
                    runCatching { mmr.release() }
                }
                dao.insert(Item(type = "video", url = f.absolutePath, title = "Video", site = "Video", image = thumb, video = true, duration = dur))
                say("Video guardado")
            } catch (e: Exception) {
                say("No pude guardar el video")
            }
        }
    }

    // ---- notas ----
    fun createNote() {
        viewModelScope.launch {
            val id = dao.insert(Item(type = "note", site = "Nota", seen = true))
            push(Screen.Note(id))
        }
    }

    fun setNote(id: Long, title: String, body: String) { viewModelScope.launch { dao.setNote(id, title, body) } }

    // ---- cassettes ----
    fun saveAudio(file: File, durationMs: Long, title: String, onSaved: (Long) -> Unit) {
        viewModelScope.launch {
            val t = title.trim().ifBlank { "Cassette " + SimpleDateFormat("d MMM", Locale("es", "AR")).format(Date()) }
            val id = dao.insert(
                Item(type = "audio", url = file.absolutePath, title = t, site = "Cassette", duration = durationMs, seen = true)
            )
            onSaved(id)
        }
    }

    // ---- edición ----
    /** Elegir a mano una imagen para un enlace (por ejemplo, una captura de pantalla de la publicación). */
    fun replaceImage(id: Long, old: String, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val ctx = getApplication<Application>()
                val dir = File(ctx.filesDir, "thumbs").apply { mkdirs() }
                val f = File(dir, "m_${id}_${System.currentTimeMillis()}")
                ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                if (old.startsWith("/")) runCatching { File(old).delete() }
                dao.setImage(id, f.absolutePath)
                say("Imagen actualizada")
            } catch (e: Exception) {
                say("No pude cargar esa imagen")
            }
        }
    }

    fun rename(id: Long, title: String) {
        val t = title.trim()
        if (t.isNotEmpty()) viewModelScope.launch { dao.setTitle(id, t) }
    }

    fun setNotes(id: Long, notes: String) { viewModelScope.launch { dao.setNotes(id, notes) } }

    fun addTag(item: Item, raw: String) {
        val clean = raw.trim().removePrefix("#").replace(",", "")
        if (clean.isBlank()) return
        val list = item.tagList
        if (list.any { it.equals(clean, true) }) return
        viewModelScope.launch { dao.setTags(item.id, (list + clean).joinToString(",")) }
    }

    fun removeTag(item: Item, tag: String) {
        viewModelScope.launch { dao.setTags(item.id, item.tagList.filter { it != tag }.joinToString(",")) }
    }

    fun delete(item: Item) {
        viewModelScope.launch(Dispatchers.IO) {
            if (item.image.startsWith("/")) runCatching { File(item.image).delete() }
            if (item.isAudio || item.isVideoFile) runCatching { File(item.url).delete() }
            dao.delete(item.id)
        }
    }
}
