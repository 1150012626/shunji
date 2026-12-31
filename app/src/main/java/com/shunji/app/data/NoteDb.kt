package com.shunji.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

class NoteDb(context: Context) : SQLiteOpenHelper(context.applicationContext, DB_NAME, null, 2) {

    private val lock = Any()

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE notes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                content TEXT NOT NULL DEFAULT '',
                kind INTEGER NOT NULL DEFAULT 0,
                tags TEXT NOT NULL DEFAULT ' ',
                pinned INTEGER NOT NULL DEFAULT 0,
                starred INTEGER NOT NULL DEFAULT 0,
                source TEXT,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_notes_created ON notes(created_at DESC)")
        db.execSQL("CREATE INDEX idx_notes_order ON notes(pinned DESC, created_at DESC)")
        db.execSQL("CREATE INDEX idx_notes_category ON notes(tags)")
        db.execSQL(
            """
            CREATE TABLE attachments (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                note_id INTEGER NOT NULL,
                path TEXT NOT NULL,
                width INTEGER NOT NULL DEFAULT 0,
                height INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(note_id) REFERENCES notes(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_attachments_note ON attachments(note_id)")
        db.execSQL(
            """
            CREATE TABLE drafts (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                content TEXT NOT NULL,
                kind INTEGER NOT NULL DEFAULT 0,
                category TEXT NOT NULL DEFAULT '',
                source TEXT,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE drafts ADD COLUMN category TEXT NOT NULL DEFAULT ''")
            // 旧版为自由 #标签；把四个固定标签之外的内容统一归到「其他」。
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_notes_category ON notes(tags)")
            db.execSQL(
                """
                UPDATE notes SET tags = CASE
                    WHEN tags LIKE '% 工作 %' OR content LIKE '%#工作%' THEN ' 工作 '
                    WHEN tags LIKE '% 生活 %' OR content LIKE '%#生活%' THEN ' 生活 '
                    WHEN tags LIKE '% 感想 %' OR content LIKE '%#感想%' THEN ' 感想 '
                    ELSE ' 其他 '
                END
                """.trimIndent()
            )
        }
    }

    // ------------------------------------------------------------------ 写入

    fun insert(note: Note, images: List<LocalImage> = emptyList()): Long = synchronized(lock) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("content", note.content)
                put("kind", note.kind)
                put("tags", Categories.stored(note.category))
                put("pinned", if (note.pinned) 1 else 0)
                put("starred", if (note.starred) 1 else 0)
                put("source", note.source)
                put("created_at", note.createdAt)
                put("updated_at", note.updatedAt)
            }
            val id = db.insertOrThrow("notes", null, values)
            images.forEach { img ->
                db.insert("attachments", null, ContentValues().apply {
                    put("note_id", id)
                    put("path", img.path)
                    put("width", img.width)
                    put("height", img.height)
                })
            }
            db.setTransactionSuccessful()
            id
        } finally {
            db.endTransaction()
        }
    }

    fun restore(batch: DeletedBatch): Unit = synchronized(lock) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            batch.notes.forEach { note ->
                db.insertWithOnConflict("notes", null, ContentValues().apply {
                    put("id", note.id)
                    put("content", note.content)
                    put("kind", note.kind)
                    put("tags", Categories.stored(note.category))
                    put("pinned", if (note.pinned) 1 else 0)
                    put("starred", if (note.starred) 1 else 0)
                    put("source", note.source)
                    put("created_at", note.createdAt)
                    put("updated_at", note.updatedAt)
                }, SQLiteDatabase.CONFLICT_REPLACE)
                note.attachments.forEach { att ->
                    db.insertWithOnConflict("attachments", null, ContentValues().apply {
                        put("id", att.id)
                        put("note_id", note.id)
                        put("path", att.path)
                        put("width", att.width)
                        put("height", att.height)
                    }, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun update(note: Note): Unit = synchronized(lock) {
        val values = ContentValues().apply {
            put("content", note.content)
            put("kind", note.kind)
            put("pinned", if (note.pinned) 1 else 0)
            put("starred", if (note.starred) 1 else 0)
            put("source", note.source)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.update("notes", values, "id = ?", arrayOf(note.id.toString()))
        Unit
    }

    fun setCategory(id: Long, category: String?) = synchronized(lock) {
        val values = ContentValues().apply {
            put("tags", Categories.stored(category))
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.update("notes", values, "id = ?", arrayOf(id.toString()))
        Unit
    }

    fun setFlags(id: Long, pinned: Boolean? = null, starred: Boolean? = null) = synchronized(lock) {
        val values = ContentValues()
        pinned?.let { values.put("pinned", if (it) 1 else 0) }
        starred?.let { values.put("starred", if (it) 1 else 0) }
        if (values.size() > 0) {
            values.put("updated_at", System.currentTimeMillis())
            writableDatabase.update("notes", values, "id = ?", arrayOf(id.toString()))
        }
    }

    fun setStarredAll(ids: Collection<Long>, value: Boolean) = synchronized(lock) {
        if (ids.isEmpty()) return@synchronized
        ids.chunked(500).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            val bind = ArrayList<Any>()
            bind.add(if (value) 1 else 0)
            bind.add(System.currentTimeMillis())
            bind.addAll(chunk)
            writableDatabase.execSQL(
                "UPDATE notes SET starred = ?, updated_at = ? WHERE id IN ($placeholders)",
                bind.toTypedArray()
            )
        }
    }

    fun addAttachments(noteId: Long, images: List<LocalImage>) = synchronized(lock) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            images.forEach { img ->
                db.insert("attachments", null, ContentValues().apply {
                    put("note_id", noteId)
                    put("path", img.path)
                    put("width", img.width)
                    put("height", img.height)
                })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun removeAttachment(id: Long) = synchronized(lock) {
        writableDatabase.delete("attachments", "id = ?", arrayOf(id.toString()))
        Unit
    }

    /** 删除记录并返回可恢复快照；附件文件暂不删除，留给撤销窗口。 */
    fun delete(ids: Collection<Long>): DeletedBatch? {
        if (ids.isEmpty()) return null
        val notes = byIds(ids.toList())
        if (notes.isEmpty()) return null
        val paths = notes.flatMap { it.attachments }.map { it.path }
        synchronized(lock) {
            val db = writableDatabase
            db.beginTransaction()
            try {
                val idList = notes.joinToString(",") { it.id.toString() }
                db.execSQL("DELETE FROM attachments WHERE note_id IN ($idList)")
                db.execSQL("DELETE FROM notes WHERE id IN ($idList)")
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        return DeletedBatch(notes, paths)
    }

    fun clearAll() = synchronized(lock) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM attachments")
            db.execSQL("DELETE FROM notes")
            db.execSQL("DELETE FROM drafts")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ------------------------------------------------------------------ 草稿

    fun saveDraft(content: String, kind: Int, category: String?, source: String?) = synchronized(lock) {
        writableDatabase.insertWithOnConflict("drafts", null, ContentValues().apply {
            put("id", 1)
            put("content", content)
            put("kind", kind)
            put("category", Categories.normalize(category) ?: "")
            put("source", source)
            put("updated_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    fun draft(): Draft? {
        readableDatabase.query("drafts", null, "id = 1", null, null, null, null).use { c ->
            if (!c.moveToFirst()) return null
            val content = c.getString(c.getColumnIndexOrThrow("content"))
            if (content.isBlank()) return null
            return Draft(
                content = content,
                kind = c.getInt(c.getColumnIndexOrThrow("kind")),
                category = Categories.fromStored(c.getStringOrNull("category")),
                source = c.getStringOrNull("source"),
                updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at")),
            )
        }
    }

    fun clearDraft() = synchronized(lock) {
        writableDatabase.delete("drafts", "id = 1", null)
        Unit
    }

    // ------------------------------------------------------------------ 读取

    fun get(id: Long): Note? = queryNotes("id = ?", arrayOf(id.toString()), 1, 0).firstOrNull()

    fun byIds(ids: List<Long>): List<Note> {
        if (ids.isEmpty()) return emptyList()
        val map = HashMap<Long, Note>()
        ids.chunked(800).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            queryNotes("id IN ($placeholders)", chunk.map { it.toString() }.toTypedArray(), chunk.size, 0)
                .forEach { map[it.id] = it }
        }
        return ids.mapNotNull { map[it] }
    }

    fun recent(limit: Int, category: String? = null): List<Note> {
        val filter = category?.let { categoryFilter(it) }
        return queryNotes(filter?.first, filter?.second, limit, 0)
    }

    fun page(
        limit: Int,
        offset: Int,
        category: String? = null,
        from: Long = 0L,
        to: Long = Long.MAX_VALUE,
    ): List<Note> {
        val filter = categoryRangeFilter(category, from, to)
        return queryNotes(filter.first, filter.second, limit, offset)
    }

    fun all(limit: Int = 5000): List<Note> = queryNotes(null, null, limit, 0)

    fun search(
        keyword: String,
        from: Long,
        to: Long,
        limit: Int = 300,
        offset: Int = 0,
        category: String? = null,
    ): List<Note> {
        val q = "%" + escapeLike(keyword.trim().removePrefix("#")) + "%"
        val categoryClause = if (category != null) " AND tags = ?" else ""
        val where = "(content LIKE ? ESCAPE '\\' OR tags LIKE ? ESCAPE '\\' OR source LIKE ? ESCAPE '\\') " +
            "AND created_at BETWEEN ? AND ?" + categoryClause
        val args = arrayOf(q, q, q, from.toString(), to.toString()) +
            (category?.let { arrayOf(Categories.stored(it)) } ?: emptyArray())
        return queryNotes(where, args, limit, offset)
    }

    fun count(
        category: String? = null,
        from: Long = 0L,
        to: Long = Long.MAX_VALUE,
    ): Int {
        val filter = categoryRangeFilter(category, from, to)
        return readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM notes WHERE ${filter.first}",
            filter.second
        ).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun countSearch(
        keyword: String,
        from: Long,
        to: Long,
        category: String? = null,
    ): Int {
        val q = "%" + escapeLike(keyword.trim().removePrefix("#")) + "%"
        val categoryClause = if (category != null) " AND tags = ?" else ""
        val where = "(content LIKE ? ESCAPE '\\' OR tags LIKE ? ESCAPE '\\' OR source LIKE ? ESCAPE '\\') " +
            "AND created_at BETWEEN ? AND ?" + categoryClause
        val args = arrayOf(q, q, q, from.toString(), to.toString()) +
            (category?.let { arrayOf(Categories.stored(it)) } ?: emptyArray())
        return readableDatabase.rawQuery("SELECT COUNT(*) FROM notes WHERE $where", args).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    private fun categoryFilter(category: String): Pair<String, Array<String>> =
        "tags = ?" to arrayOf(Categories.stored(category))

    private fun categoryRangeFilter(
        category: String?,
        from: Long,
        to: Long,
    ): Pair<String, Array<String>> {
        val clauses = mutableListOf("created_at BETWEEN ? AND ?")
        val args = mutableListOf(from.toString(), to.toString())
        if (category != null) {
            clauses.add("tags = ?")
            args.add(Categories.stored(category))
        }
        return clauses.joinToString(" AND ") to args.toTypedArray()
    }

    fun allAttachmentPaths(): List<String> {
        val result = ArrayList<String>()
        readableDatabase.rawQuery("SELECT path FROM attachments", null).use { c ->
            while (c.moveToNext()) result.add(c.getString(0))
        }
        return result
    }

    private fun queryNotes(where: String?, args: Array<String>?, limit: Int, offset: Int): List<Note> {
        val sql = buildString {
            append("SELECT * FROM notes")
            if (!where.isNullOrBlank()) append(" WHERE ").append(where)
            append(" ORDER BY pinned DESC, created_at DESC, id DESC LIMIT ? OFFSET ?")
        }
        val fullArgs = (args?.toList().orEmpty() + listOf(limit.toString(), offset.toString())).toTypedArray()
        val notes = ArrayList<Note>()
        readableDatabase.rawQuery(sql, fullArgs).use { c ->
            while (c.moveToNext()) notes.add(readNote(c, emptyList()))
        }
        if (notes.isEmpty()) return notes
        val attMap = HashMap<Long, MutableList<Attachment>>()
        notes.map { it.id }.chunked(800).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            readableDatabase.rawQuery(
                "SELECT * FROM attachments WHERE note_id IN ($placeholders) ORDER BY id ASC",
                chunk.map { it.toString() }.toTypedArray()
            ).use { c ->
                while (c.moveToNext()) {
                    val att = Attachment(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        noteId = c.getLong(c.getColumnIndexOrThrow("note_id")),
                        path = c.getString(c.getColumnIndexOrThrow("path")),
                        width = c.getInt(c.getColumnIndexOrThrow("width")),
                        height = c.getInt(c.getColumnIndexOrThrow("height")),
                    )
                    attMap.getOrPut(att.noteId) { mutableListOf() }.add(att)
                }
            }
        }
        return notes.map { it.copy(attachments = attMap[it.id].orEmpty()) }
    }

    private fun readNote(c: Cursor, attachments: List<Attachment>): Note = Note(
        id = c.getLong(c.getColumnIndexOrThrow("id")),
        content = c.getString(c.getColumnIndexOrThrow("content")).orEmpty(),
        kind = c.getInt(c.getColumnIndexOrThrow("kind")),
        category = Categories.fromStored(c.getStringOrNull("tags")),
        pinned = c.getInt(c.getColumnIndexOrThrow("pinned")) == 1,
        starred = c.getInt(c.getColumnIndexOrThrow("starred")) == 1,
        source = c.getStringOrNull("source"),
        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
        updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at")),
        attachments = attachments,
    )

    private fun escapeLike(input: String): String = input
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")

    private fun Cursor.getStringOrNull(column: String): String? {
        val idx = getColumnIndexOrThrow(column)
        return if (isNull(idx)) null else getString(idx)
    }

    companion object {
        const val DB_NAME = "shunji.db"
    }
}
