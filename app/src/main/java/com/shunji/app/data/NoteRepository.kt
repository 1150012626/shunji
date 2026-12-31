package com.shunji.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 本机 SQLite 笔记库。应用主界面与悬浮速记服务运行在同一进程，共享同一个实例。
 */
class NoteRepository private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_NOTES (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                content TEXT NOT NULL,
                category TEXT NOT NULL DEFAULT '灵感',
                pinned INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_notes_sort ON $TABLE_NOTES (pinned DESC, updated_at DESC, id DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun listNotes(): List<Note> {
        val sql = "SELECT id, content, category, pinned, created_at, updated_at " +
            "FROM $TABLE_NOTES ORDER BY pinned DESC, updated_at DESC, id DESC"
        return readableDatabase.rawQuery(sql, null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toNote())
            }
        }
    }

    fun recentNotes(limit: Int): List<Note> {
        val sql = "SELECT id, content, category, pinned, created_at, updated_at " +
            "FROM $TABLE_NOTES ORDER BY pinned DESC, updated_at DESC, id DESC LIMIT ?"
        return readableDatabase.rawQuery(sql, arrayOf(limit.toString())).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toNote())
            }
        }
    }

    fun getNote(id: Long): Note? {
        val sql = "SELECT id, content, category, pinned, created_at, updated_at " +
            "FROM $TABLE_NOTES WHERE id = ?"
        return readableDatabase.rawQuery(sql, arrayOf(id.toString())).use { cursor ->
            if (cursor.moveToFirst()) cursor.toNote() else null
        }
    }

    fun addNote(content: String, category: String, pinned: Boolean = false): Long {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("content", content)
            put("category", category)
            put("pinned", if (pinned) 1 else 0)
            put("created_at", now)
            put("updated_at", now)
        }
        val id = writableDatabase.insertOrThrow(TABLE_NOTES, null, values)
        bumpRevision()
        return id
    }

    fun updateNote(id: Long, content: String, category: String, pinned: Boolean) {
        val values = ContentValues().apply {
            put("content", content)
            put("category", category)
            put("pinned", if (pinned) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.update(TABLE_NOTES, values, "id = ?", arrayOf(id.toString()))
        bumpRevision()
    }

    /** 仅更新正文（例如在卡片上勾选清单项），保留原分类、置顶状态和创建时间。 */
    fun updateContent(id: Long, content: String) {
        val values = ContentValues().apply {
            put("content", content)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.update(TABLE_NOTES, values, "id = ?", arrayOf(id.toString()))
        bumpRevision()
    }

    fun togglePinned(id: Long) {
        writableDatabase.execSQL(
            "UPDATE $TABLE_NOTES SET pinned = CASE pinned WHEN 0 THEN 1 ELSE 0 END WHERE id = ?",
            arrayOf(id)
        )
        bumpRevision()
    }

    fun deleteNote(id: Long) {
        writableDatabase.delete(TABLE_NOTES, "id = ?", arrayOf(id.toString()))
        bumpRevision()
    }

    private fun bumpRevision() {
        _revision.update { it + 1 }
    }

    private fun Cursor.toNote(): Note = Note(
        id = getLong(0),
        content = getString(1),
        category = getString(2),
        pinned = getInt(3) != 0,
        createdAt = getLong(4),
        updatedAt = getLong(5)
    )

    companion object {
        private const val DB_NAME = "shunji_notes.db"
        private const val DB_VERSION = 1
        private const val TABLE_NOTES = "notes"

        @Volatile
        private var instance: NoteRepository? = null

        fun get(context: Context): NoteRepository =
            instance ?: synchronized(this) {
                instance ?: NoteRepository(context).also { instance = it }
            }
    }
}
