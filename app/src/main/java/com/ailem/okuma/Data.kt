package com.ailem.okuma

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

const val OKUNUYOR = "Okunuyor"
const val TAMAMLANDI = "Tamamlandı"
const val BIRAKILDI = "Bırakıldı"

@Entity
data class Child(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, val birthYear: Int, val grade: String, val color: Long,
    val goal: Int, val goalInMinutes: Boolean
)

@Entity(foreignKeys = [ForeignKey(entity = Child::class, parentColumns = ["id"], childColumns = ["childId"], onDelete = ForeignKey.CASCADE)], indices = [Index("childId")])
data class Book(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val childId: Long, val title: String, val author: String, val totalPages: Int,
    val genre: String, val startDate: Long, val status: String = OKUNUYOR,
    val currentPage: Int = 0, val endDate: Long? = null
)

@Entity(foreignKeys = [ForeignKey(entity = Book::class, parentColumns = ["id"], childColumns = ["bookId"], onDelete = ForeignKey.CASCADE)], indices = [Index("bookId")])
data class Record(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long, val date: Long, val startPage: Int, val endPage: Int,
    val minutes: Int, val note: String, val stars: Int
) { val pages get() = endPage - startPage + 1 }

@Dao
interface ReadingDao {
    @Query("SELECT * FROM Child ORDER BY name") fun children(): Flow<List<Child>>
    @Query("SELECT * FROM Book") fun allBooks(): Flow<List<Book>>
    @Query("SELECT * FROM Record") fun allRecords(): Flow<List<Record>>
    @Upsert suspend fun save(c: Child)
    @Delete suspend fun delete(c: Child)

    @Query("SELECT * FROM Book WHERE childId = :childId ORDER BY id DESC") fun books(childId: Long): Flow<List<Book>>
    @Query("SELECT * FROM Book WHERE id = :id") suspend fun book(id: Long): Book
    @Upsert suspend fun save(b: Book): Long
    @Delete suspend fun delete(b: Book)

    @Query("SELECT Record.* FROM Record JOIN Book ON Book.id = Record.bookId WHERE Book.childId = :childId ORDER BY date DESC, Record.id DESC")
    fun records(childId: Long): Flow<List<Record>>
    @Insert suspend fun insert(r: Record)
    @Delete suspend fun remove(r: Record)
    @Query("SELECT * FROM Record WHERE bookId = :bookId ORDER BY endPage DESC, date LIMIT 1") suspend fun furthest(bookId: Long): Record?

    // Kaldığı sayfa ve durum, kayıtlardan yeniden hesaplanır
    @Transaction
    suspend fun refresh(bookId: Long) {
        val b = book(bookId)
        val last = furthest(bookId)
        val page = last?.endPage ?: 0
        val done = page >= b.totalPages
        val status = when { done -> TAMAMLANDI; b.status == BIRAKILDI -> BIRAKILDI; else -> OKUNUYOR }
        save(b.copy(currentPage = minOf(page, b.totalPages), status = status, endDate = if (done) last?.date else null))
    }
    @Transaction
    suspend fun addRecord(r: Record) {
        save(book(r.bookId).copy(status = OKUNUYOR))
        insert(r); refresh(r.bookId)
    }
    @Transaction
    suspend fun deleteRecord(r: Record) { remove(r); refresh(r.bookId) }
}

@Database(entities = [Child::class, Book::class, Record::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): ReadingDao
    companion object {
        @Volatile private var db: AppDb? = null
        fun get(c: Context) = db ?: synchronized(this) {
            db ?: Room.databaseBuilder(c.applicationContext, AppDb::class.java, "okuma.db").build().also { db = it }
        }
    }
}
