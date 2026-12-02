package com.gonzalowebdev.museum

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File

sealed interface Screen {
    data object Home : Screen
    data object Search : Screen
    data class Detail(val id: Long) : Screen
}

class MainVM(app: Application) : AndroidViewModel(app) {
    private val dao = AppDb.get(app).dao()
    private val prefs = app.getSharedPreferences("museum", Context.MODE_PRIVATE)

    val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()
    fun push(s: Screen) { stack.add(s) }
    fun pop() {
        if (stack.size <= 1) return
        if (stack.last() is Screen.Search) query.value = ""
        stack.removeAt(stack.lastIndex)
    }

    val sort = MutableStateFlow(prefs.getInt("sort", 0))
    val query = MutableStateFlow("")
    val line1 = MutableStateFlow(prefs.getString("l1", "Guarda todo.") ?: "")
    val line2 = MutableStateFlow(prefs.getString("l2", "Vuelve cuando quieras.") ?: "")
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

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

    val tags: StateFlow<List<Pair<String, Int>>> = items.map { list ->
        list.flatMap { it.tagList }.groupingBy { it }.eachCount().toList().sortedBy { it.first.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private fun say(s: String) { messages.tryEmit(s) }

    fun item(id: Long): Flow<Item?> = dao.byId(id)

    fun setSort(v: Int) { sort.value = v; prefs.edit().putInt("sort", v).apply() }

    fun setTitleLines(a: String, b: String) {
        line1.value = a; line2.value = b
        prefs.edit().putString("l1", a).putString("l2", b).apply()
    }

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
            val clean = url.trimEnd('.', ',', ')', ';')
            if (dao.idByUrl(clean) != null) { say("Ya estaba guardado"); return@launch }
            val host = hostOf(clean)
            val id = dao.insert(Item(type = "link", url = clean, title = host, site = host))
            say("Guardado")
            val m = MetaFetcher.fetch(clean)
            dao.setMeta(id, m.title.ifBlank { host }, m.site.ifBlank { host }, m.description, m.image)
        }
    }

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

    fun refresh(item: Item) {
        if (item.isImage) return
        viewModelScope.launch {
            say("Actualizando…")
            val m = MetaFetcher.fetch(item.url)
            if (m.title.isBlank() && m.image.isBlank()) { say("No se pudo actualizar"); return@launch }
            dao.setMeta(
                item.id, m.title.ifBlank { item.title }, m.site.ifBlank { item.site },
                m.description.ifBlank { item.description }, m.image.ifBlank { item.image }
            )
            say("Actualizado")
        }
    }

    fun delete(item: Item) {
        viewModelScope.launch(Dispatchers.IO) {
            if (item.isImage) runCatching { File(item.image).delete() }
            dao.delete(item.id)
        }
    }
}
