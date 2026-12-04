package com.gonzalowebdev.museum

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** type: link | image | video | note | audio */
@Entity(tableName = "items")
data class Item(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val url: String = "",          // link: enlace; audio: ruta del archivo
    val title: String = "",
    val site: String = "",
    val description: String = "",  // link: descripción; note: cuerpo de la nota
    val image: String = "",        // ruta local (empieza con /) o URL remota
    val notes: String = "",
    val tags: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val video: Boolean = false,
    val seen: Boolean = false,
    val duration: Long = 0
)

val Item.isImage: Boolean get() = type == "image"
val Item.isLink: Boolean get() = type == "link"
val Item.isNote: Boolean get() = type == "note"
val Item.isAudio: Boolean get() = type == "audio"
val Item.isVideoFile: Boolean get() = type == "video"
val Item.tagList: List<String> get() = tags.split(",").filter { it.isNotBlank() }

@Dao
interface ItemDao {
    @Query("SELECT * FROM items") fun all(): Flow<List<Item>>
    @Query("SELECT * FROM items") suspend fun list(): List<Item>
    @Query("SELECT * FROM items WHERE id = :id") fun byId(id: Long): Flow<Item?>
    @Query("SELECT * FROM items WHERE id = :id") suspend fun get(id: Long): Item?
    @Query("SELECT id FROM items WHERE url = :url LIMIT 1") suspend fun idByUrl(url: String): Long?
    @Insert suspend fun insert(i: Item): Long
    @Query("DELETE FROM items WHERE id = :id") suspend fun delete(id: Long)
    @Query("UPDATE items SET title = :v WHERE id = :id") suspend fun setTitle(id: Long, v: String)
    @Query("UPDATE items SET notes = :v WHERE id = :id") suspend fun setNotes(id: Long, v: String)
    @Query("UPDATE items SET tags = :v WHERE id = :id") suspend fun setTags(id: Long, v: String)
    @Query("UPDATE items SET seen = 1 WHERE id = :id") suspend fun setSeen(id: Long)
    @Query("UPDATE items SET image = :i WHERE id = :id") suspend fun setImage(id: Long, i: String)
    @Query("UPDATE items SET site = 'Nota' WHERE type = 'note' AND site = 'Cartita'") suspend fun renameNoteSite()
    @Query("UPDATE items SET title = :t, description = :d WHERE id = :id") suspend fun setNote(id: Long, t: String, d: String)
    @Query("UPDATE items SET title = :t, site = :s, description = :d, image = :i, video = :v WHERE id = :id")
    suspend fun setMeta(id: Long, t: String, s: String, d: String, i: String, v: Boolean)
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE items ADD COLUMN video INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE items ADD COLUMN seen INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE items ADD COLUMN duration INTEGER NOT NULL DEFAULT 0")
    }
}

@Database(entities = [Item::class], version = 2, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): ItemDao

    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(c: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(c.applicationContext, AppDb::class.java, "museum.db")
                .addMigrations(MIGRATION_1_2)
                .build().also { inst = it }
        }
    }
}
