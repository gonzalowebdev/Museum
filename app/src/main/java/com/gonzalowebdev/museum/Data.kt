package com.gonzalowebdev.museum

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "items")
data class Item(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val url: String = "",
    val title: String = "",
    val site: String = "",
    val description: String = "",
    val image: String = "",
    val notes: String = "",
    val tags: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

val Item.isImage: Boolean get() = type == "image"
val Item.tagList: List<String> get() = tags.split(",").filter { it.isNotBlank() }

@Dao
interface ItemDao {
    @Query("SELECT * FROM items") fun all(): Flow<List<Item>>
    @Query("SELECT * FROM items WHERE id = :id") fun byId(id: Long): Flow<Item?>
    @Query("SELECT id FROM items WHERE url = :url LIMIT 1") suspend fun idByUrl(url: String): Long?
    @Insert suspend fun insert(i: Item): Long
    @Query("DELETE FROM items WHERE id = :id") suspend fun delete(id: Long)
    @Query("UPDATE items SET title = :v WHERE id = :id") suspend fun setTitle(id: Long, v: String)
    @Query("UPDATE items SET notes = :v WHERE id = :id") suspend fun setNotes(id: Long, v: String)
    @Query("UPDATE items SET tags = :v WHERE id = :id") suspend fun setTags(id: Long, v: String)
    @Query("UPDATE items SET title = :t, site = :s, description = :d, image = :i WHERE id = :id")
    suspend fun setMeta(id: Long, t: String, s: String, d: String, i: String)
}

@Database(entities = [Item::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): ItemDao

    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(c: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(c.applicationContext, AppDb::class.java, "museum.db")
                .build().also { inst = it }
        }
    }
}
