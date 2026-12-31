package com.shunji.app.data

import android.app.Application
import com.shunji.app.export.FileSaver
import com.shunji.app.export.LongImageExporter
import com.shunji.app.util.ImageStore
import com.shunji.app.util.TimeFmt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NoteStore(private val app: Application) {

    val db = NoteDb(app)
    val prefs = Prefs(app)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val recent = MutableStateFlow<List<Note>>(emptyList())
    val total = MutableStateFlow(0)
    val hasMore = MutableStateFlow(false)
    val homeLoaded = MutableStateFlow(false)
    val draft = MutableStateFlow<Draft?>(null)
    val selection = MutableStateFlow<Set<Long>>(emptySet())
    val selecting = MutableStateFlow(false)
    val categoryFilter = MutableStateFlow<String?>(null)

    private var loaded = prefs.current.recentCount
    private var recentCount = prefs.current.recentCount
    private var deleteJob: Job? = null
    private var pendingDelete: DeletedBatch? = null
    private var refreshVersion = 0

    init {
        refresh()
        loadDraftFromDb()
        scope.launch {
            runCatching {
                ImageStore.cleanupOrphans(app, db.allAttachmentPaths().toSet())
            }
        }
        scope.launch {
            prefs.state.collect { settings ->
                if (settings.recentCount != recentCount) {
                    recentCount = settings.recentCount
                    loaded = settings.recentCount
                    refresh()
                }
            }
        }
    }

    // ------------------------------------------------------------ 最近记录

    fun refresh() {
        val version = ++refreshVersion
        val category = categoryFilter.value
        scope.launch {
            val limit = loaded.coerceAtLeast(prefs.current.recentCount)
            runCatching {
                val list = db.recent(limit, category)
                val count = db.count(category)
                if (version == refreshVersion) {
                    recent.value = list
                    total.value = count
                    hasMore.value = count > list.size
                    homeLoaded.value = true
                }
            }
        }
    }

    fun toggleCategory(category: String) {
        setCategoryFilter(if (categoryFilter.value == category) null else Categories.normalize(category))
    }

    fun setCategoryFilter(category: String?) {
        val normalized = category?.let { Categories.normalize(it) }
        if (normalized == categoryFilter.value) return
        categoryFilter.value = normalized
        loaded = prefs.current.recentCount
        recent.value = emptyList()
        homeLoaded.value = false
        refresh()
    }

    fun clearCategoryFilter() = setCategoryFilter(null)

    fun loadMore() {
        if (!hasMore.value) return
        loaded += 10
        refresh()
    }

    fun resetPaging() {
        loaded = prefs.current.recentCount
        refresh()
    }

    // ------------------------------------------------------------ 草稿

    fun loadDraftFromDb() {
        scope.launch {
            runCatching { draft.value = db.draft() }
        }
    }

    fun saveDraft(content: String, kind: Int, category: String?, source: String?) {
        if (content.isBlank()) return
        scope.launch {
            runCatching {
                db.saveDraft(content, kind, category, source)
                draft.value = db.draft()
            }
        }
    }

    fun clearDraft() {
        scope.launch {
            runCatching {
                db.clearDraft()
                draft.value = null
            }
        }
    }

    fun saveDraftBlocking(content: String, kind: Int, category: String?, source: String?) {
        if (content.isBlank()) return
        runCatching {
            db.saveDraft(content, kind, category, source)
            draft.value = db.draft()
        }
    }

    fun clearDraftBlocking() {
        runCatching {
            db.clearDraft()
            draft.value = null
        }
    }

    // ------------------------------------------------------------ 写记录

    suspend fun saveNote(
        content: String,
        kind: Int,
        category: String?,
        source: String?,
        images: List<LocalImage>,
    ): Long = withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val note = Note(
                content = if (kind == NoteKind.CHECKLIST.code) Checklist.fromPlainLines(content) else content,
                kind = kind,
                category = Categories.normalize(category),
                source = source,
                createdAt = now,
                updatedAt = now,
            )
            val id = db.insert(note, images)
            db.clearDraft()
            draft.value = null
            loaded = maxOf(loaded, prefs.current.recentCount)
            refresh()
            id
        }

    suspend fun updateNote(note: Note) = withContext(Dispatchers.IO) {
        db.update(note)
        refresh()
    }

    suspend fun updateNoteCategory(id: Long, category: String?) = withContext(Dispatchers.IO) {
        db.setCategory(id, Categories.normalize(category))
        refresh()
    }

    fun updateNoteCategoryBlocking(id: Long, category: String?) {
        runCatching {
            db.setCategory(id, Categories.normalize(category))
            refresh()
        }
    }

    fun updateNoteContentBlocking(id: Long, content: String, kind: Int) {
        runCatching {
            val existing = db.get(id) ?: return
            if (existing.content == content && existing.kind == kind) return
            db.update(existing.copy(content = content, kind = kind, updatedAt = System.currentTimeMillis()))
            refresh()
        }
    }

    suspend fun updateNoteContent(id: Long, content: String, kind: Int) = withContext(Dispatchers.IO) {
        val existing = db.get(id) ?: return@withContext
        db.update(existing.copy(content = content, kind = kind, updatedAt = System.currentTimeMillis()))
        refresh()
    }

    suspend fun setStarred(ids: List<Long>, value: Boolean) = withContext(Dispatchers.IO) {
        db.setStarredAll(ids, value)
        refresh()
    }

    suspend fun toggleStar(id: Long, value: Boolean) = withContext(Dispatchers.IO) {
        db.setFlags(id, starred = value)
        refresh()
    }

    suspend fun togglePin(id: Long, value: Boolean) = withContext(Dispatchers.IO) {
        db.setFlags(id, pinned = value)
        refresh()
    }

    suspend fun addImages(noteId: Long, images: List<LocalImage>) = withContext(Dispatchers.IO) {
        db.addAttachments(noteId, images)
        refresh()
    }

    suspend fun removeAttachment(attachmentId: Long, path: String) =
        withContext(Dispatchers.IO) {
            db.removeAttachment(attachmentId)
            ImageStore.delete(path)
            refresh()
        }

    suspend fun note(id: Long): Note? = withContext(Dispatchers.IO) { db.get(id) }

    suspend fun page(
        limit: Int,
        offset: Int,
        category: String? = categoryFilter.value,
        from: Long = 0L,
        to: Long = Long.MAX_VALUE,
    ): List<Note> = withContext(Dispatchers.IO) { db.page(limit, offset, category, from, to) }

    suspend fun search(
        keyword: String,
        from: Long,
        to: Long,
        limit: Int = 300,
        category: String? = categoryFilter.value,
    ): List<Note> = withContext(Dispatchers.IO) { db.search(keyword, from, to, limit, 0, category) }

    suspend fun searchCount(
        keyword: String,
        from: Long,
        to: Long,
        category: String? = categoryFilter.value,
    ): Int = withContext(Dispatchers.IO) { db.countSearch(keyword, from, to, category) }

    suspend fun allNotes(): List<Note> = withContext(Dispatchers.IO) { db.all(10000) }

    suspend fun notesByIds(ids: List<Long>): List<Note> =
        withContext(Dispatchers.IO) { db.byIds(ids) }

    suspend fun count(
        category: String? = null,
        from: Long = 0L,
        to: Long = Long.MAX_VALUE,
    ): Int = withContext(Dispatchers.IO) { db.count(category, from, to) }

    // ------------------------------------------------------------ 删除与撤销

    fun delete(ids: Collection<Long>): DeletedBatch? {
        if (ids.isEmpty()) return null
        if (pendingDelete != null) finalizeDelete()
        val batch = db.delete(ids) ?: return null
        pendingDelete = batch
        deleteJob = scope.launch {
            delay(5000)
            if (pendingDelete === batch) finalizeDelete()
        }
        refresh()
        selection.value = selection.value - ids.toSet()
        if (selection.value.isEmpty()) selecting.value = false
        return batch
    }

    fun deleteBlocking(ids: Collection<Long>): DeletedBatch? {
        if (ids.isEmpty()) return null
        if (pendingDelete != null) finalizeDelete()
        val batch = db.delete(ids) ?: return null
        pendingDelete = batch
        deleteJob = scope.launch {
            delay(5000)
            if (pendingDelete === batch) finalizeDelete()
        }
        refresh()
        selection.value = emptySet()
        selecting.value = false
        return batch
    }

    fun undoDelete(batch: DeletedBatch): Boolean {
        if (pendingDelete !== batch) return false
        deleteJob?.cancel()
        db.restore(batch)
        pendingDelete = null
        refresh()
        return true
    }

    fun finalizeDelete() {
        val batch = pendingDelete ?: return
        pendingDelete = null
        deleteJob?.cancel()
        scope.launch { ImageStore.deleteAll(batch.attachmentPaths) }
    }

    fun clearAll() {
        val pendingPaths = pendingDelete?.attachmentPaths.orEmpty()
        deleteJob?.cancel()
        pendingDelete = null
        val paths = db.allAttachmentPaths() + pendingPaths
        db.clearAll()
        scope.launch { ImageStore.deleteAll(paths) }
        draft.value = null
        selection.value = emptySet()
        selecting.value = false
        categoryFilter.value = null
        loaded = prefs.current.recentCount
        refresh()
    }

    // ------------------------------------------------------------ 选择

    fun enterSelection(id: Long) {
        selecting.value = true
        selection.value = setOf(id)
    }

    fun setSelecting(value: Boolean) {
        selecting.value = value
        if (!value) selection.value = emptySet()
    }

    fun toggleSelection(id: Long) {
        val current = selection.value
        selection.value = if (id in current) current - id else current + id
        if (selection.value.isEmpty()) selecting.value = false
    }

    fun selectAll(ids: Collection<Long>) {
        selection.value = ids.toSet()
        if (ids.isNotEmpty()) selecting.value = true
    }

    // ------------------------------------------------------------ 导出

    suspend fun exportText(notes: List<Note>, customName: String? = null): ExportResult? = withContext(Dispatchers.IO) {
        if (notes.isEmpty()) return@withContext null
        // 导出统一按时间先后排列。
        val list = notes.sortedWith(compareBy<Note> { it.createdAt }.thenBy { it.id })
        val text = buildString {
            list.forEachIndexed { index, note ->
                if (index > 0) append("\n\n")
                append(TimeFmt.exportStamp(note.createdAt))
                note.category?.let { append("  标签：").append(it) }
                append('\n')
                append(note.content)
                if (note.attachments.isNotEmpty()) {
                    append("\n（含图片 ${note.attachments.size} 张）")
                }
            }
        }
        val baseName = (customName?.trim()?.takeIf { it.isNotBlank() }
            ?: "瞬记_${TimeFmt.fileStampNow()}_${notes.size}")
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
        val name = if (baseName.endsWith(".txt", ignoreCase = true)) baseName else "$baseName.txt"
        val uri = FileSaver.saveText(app, name, text)
        if (uri == null) null else ExportResult(listOf(uri), listOf(name), "text/plain")
    }

    suspend fun exportLongImage(notes: List<Note>): ExportResult? =
        LongImageExporter.export(app, notes, prefs.current.longImageWidth)
}
