package com.shunji.app.export

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.shunji.app.data.ExportResult
import com.shunji.app.data.Note
import com.shunji.app.util.TimeFmt
import java.io.File

object ShareUtil {
    fun copy(context: Context, text: String) {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(ClipData.newPlainText("瞬记", text))
    }

    fun shareText(context: Context, text: String, subject: String = "瞬记") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "分享到").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun shareNote(context: Context, note: Note) {
        val body = buildString {
            append(note.content)
            if (note.attachments.isNotEmpty()) {
                append("\n（含图片 ${note.attachments.size} 张）")
            }
        }
        val images = note.attachments.mapNotNull { att ->
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.files", File(att.path))
            }.getOrNull()
        }
        if (images.isEmpty()) {
            shareText(context, body)
            return
        }
        val intent = if (images.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "image/*"
                putExtra(Intent.EXTRA_STREAM, images.first())
                putExtra(Intent.EXTRA_TEXT, body)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(images))
                putExtra(Intent.EXTRA_TEXT, body)
            }
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(Intent.createChooser(intent, "分享记录").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun shareFiles(context: Context, result: ExportResult) {
        val uris = ArrayList(result.uris)
        if (uris.isEmpty()) return
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = result.mime
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = result.mime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(Intent.createChooser(intent, "分享导出文件").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** 纯文本导出：按时间先后排列，每条带时间戳。 */
    fun buildTimestampedText(notes: List<Note>): String =
        notes.joinToString("\n\n") { note ->
            buildString {
                append(TimeFmt.exportStamp(note.createdAt))
                append('\n')
                append(note.content)
                if (note.attachments.isNotEmpty()) append("\n（含图片 ${note.attachments.size} 张）")
            }
        }

    fun buildPlainText(notes: List<Note>, includeMeta: Boolean): String {
        if (includeMeta) {
            return notes.joinToString("\n\n") { note ->
                buildString {
                    append(TimeFmt.exportStamp(note.createdAt))
                    note.category?.let { append("  标签：").append(it) }
                    append('\n')
                    append(note.content)
                    if (note.attachments.isNotEmpty()) append("\n（含图片 ${note.attachments.size} 张）")
                }
            }
        }
        return notes.joinToString("\n\n") { it.content }
    }

    fun buildShareableSelection(notes: List<Note>): String =
        notes.joinToString("\n\n") { it.content }
}
