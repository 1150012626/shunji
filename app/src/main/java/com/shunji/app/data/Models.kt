package com.shunji.app.data

/** 记录类型：纯文本 / 待办清单。 */
enum class NoteKind(val code: Int) {
    TEXT(0),
    CHECKLIST(1);

    companion object {
        fun of(code: Int): NoteKind = if (code == 1) CHECKLIST else TEXT
    }
}

data class Attachment(
    val id: Long = 0L,
    val noteId: Long = 0L,
    val path: String,
    val width: Int = 0,
    val height: Int = 0,
)

data class Note(
    val id: Long = 0L,
    val content: String = "",
    val kind: Int = NoteKind.TEXT.code,
    val category: String? = null,
    val pinned: Boolean = false,
    val starred: Boolean = false,
    val source: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val attachments: List<Attachment> = emptyList(),
) {
    val isChecklist: Boolean get() = kind == NoteKind.CHECKLIST.code

    /** 列表首行摘要：清单模式把条目拼成一行，去掉勾选标记。 */
    val summary: String
        get() {
            if (isChecklist) {
                val items = Checklist.parse(content)
                if (items.isNotEmpty()) return items.joinToString("、") { it.text }.trim()
            }
            return content.trim()
        }

    val titleLine: String
        get() = summary.lineSequence().firstOrNull().orEmpty()

    val imageCount: Int get() = attachments.size

}

data class Draft(
    val content: String,
    val kind: Int,
    val category: String? = null,
    val source: String?,
    val updatedAt: Long,
)

data class CheckItem(
    val indent: Int,
    val done: Boolean,
    val text: String,
)

data class DeletedBatch(
    val notes: List<Note>,
    val attachmentPaths: List<String>,
) {
    val count: Int get() = notes.size
}

data class LocalImage(
    val path: String,
    val width: Int,
    val height: Int,
)

data class ExportResult(
    val uris: List<android.net.Uri>,
    val names: List<String>,
    val mime: String,
)
