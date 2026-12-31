package com.shunji.app.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.shunji.app.R
import com.shunji.app.data.Checklist
import com.shunji.app.data.ExportResult
import com.shunji.app.data.Note
import com.shunji.app.util.ImageStore
import com.shunji.app.util.TimeFmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 把选中记录拼成 1080（或 750）px 宽的长图，单张高度控制在 4000px 内，
 * 超出自动分页。文字按行排版，图片等比缩放后附在条目下方。
 */
object LongImageExporter {

    private const val PAGE_MAX_HEIGHT = 4000
    private const val PAPER = 0xFFFBF6EC.toInt()
    private const val INK = 0xFF232019.toInt()
    private const val INK_SOFT = 0xFF6F675B.toInt()
    private const val VERMILION = 0xFFBF432B.toInt()
    private const val SAGE = 0xFF6F7D64.toInt()
    private const val LINE = 0xFFE3D8C4.toInt()

    suspend fun export(context: Context, notes: List<Note>, width: Int = 1080): ExportResult? {
        if (notes.isEmpty()) return null
        return withContext(Dispatchers.Default) {
            val pager = Pager(context, width, TimeFmt.fileStampNow())
            try {
                pager.begin()
                pager.drawCover(notes)
                val failures = ArrayList<String>()
                notes.sortedBy { it.createdAt }.forEachIndexed { index, note ->
                    pager.drawNote(note, index, failures)
                }
                if (failures.isNotEmpty()) {
                    pager.drawFailureList(failures)
                }
                pager.finish()
                if (pager.uris.isEmpty()) null
                else ExportResult(pager.uris.toList(), pager.names.toList(), "image/png")
            } finally {
                pager.release()
            }
        }
    }

    private class Pager(
        private val context: Context,
        private val width: Int,
        private val stamp: String,
    ) {
        val uris = ArrayList<android.net.Uri>()
        val names = ArrayList<String>()

        private val scale = width / 1080f
        private val pad = (64 * scale).roundToInt()
        private val bottomLimit = PAGE_MAX_HEIGHT - (120 * scale).roundToInt()
        private val wenKai: Typeface = runCatching {
            ResourcesCompat.getFont(context, R.font.lxgw_wenkai)
        }.getOrNull() ?: Typeface.create("serif", Typeface.NORMAL)

        private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK
            textSize = 40f * scale
            typeface = wenKai
        }
        private val bodyBold = Paint(body).apply { typeface = Typeface.create(wenKai, Typeface.BOLD) }
        private val meta = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK_SOFT
            textSize = 30f * scale
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = VERMILION
            textSize = 30f * scale
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        private val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SAGE
            textSize = 30f * scale
        }
        private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK
            textSize = 56f * scale
            typeface = Typeface.create("serif", Typeface.BOLD)
        }
        private val continuePaint = Paint(titlePaint).apply { textSize = 40f * scale }
        private val sealPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = VERMILION }
        private val sealText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PAPER
            textSize = 42f * scale
            typeface = Typeface.create("serif", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = LINE
            strokeWidth = max(1f, 1.2f * scale)
        }
        private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        private var bitmap: Bitmap? = null
        private var canvas: Canvas? = null
        private var y = 0f
        private var pageNo = 0
        private var firstPage = true
        private var pageHasContent = false

        fun begin() {
            newPage()
        }

        private fun newPage() {
            pageNo += 1
            val bmp = Bitmap.createBitmap(width, PAGE_MAX_HEIGHT, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(PAPER)
            bitmap = bmp
            canvas = c
            y = pad.toFloat()
            if (!firstPage) {
                c.drawText("瞬记 · 续", pad.toFloat(), y + continuePaint.textSize * 0.7f, continuePaint)
                y += 72 * scale
                c.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, linePaint)
                y += 34 * scale
            }
            pageHasContent = false
        }

        fun drawCover(notes: List<Note>) {
            val c = canvas ?: return
            val sealSize = 76 * scale
            c.drawRoundRect(RectF(pad.toFloat(), y, pad + sealSize, y + sealSize), 8 * scale, 8 * scale, sealPaint)
            c.drawText("记", pad + sealSize / 2, y + sealSize * 0.68f, sealText)
            c.drawText("瞬记", pad + sealSize + 24 * scale, y + sealSize * 0.6f, titlePaint)
            c.drawText(
                "${notes.size} 条记录 · ${TimeFmt.detailTime(System.currentTimeMillis())} 导出",
                pad + sealSize + 24 * scale,
                y + sealSize * 0.6f + 34 * scale,
                meta
            )
            y += sealSize + 34 * scale
            c.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, linePaint)
            y += 40 * scale
            firstPage = false
        }

        fun drawNote(note: Note, index: Int, failures: MutableList<String>) {
            if (index > 0) {
                y += 18 * scale
                ensure(132 * scale)
            } else {
                ensure(120 * scale)
            }
            val c = canvas ?: return
            val time = TimeFmt.exportStamp(note.createdAt)
            c.drawText(time, pad.toFloat(), y + timePaint.textSize, timePaint)
            note.category?.let { category ->
                val label = "标签：$category"
                val tagX = pad + timePaint.measureText(time) + 18 * scale
                val tagWidth = tagPaint.measureText(label)
                if (tagX + tagWidth < width - pad) {
                    c.drawText(label, tagX, y + tagPaint.textSize, tagPaint)
                }
            }
            y += 44 * scale
            pageHasContent = true

            val lines = if (note.isChecklist) {
                Checklist.parse(note.content).map { item ->
                    val mark = if (item.done) "✓" else "○"
                    val indent = "    ".repeat(item.indent)
                    "$indent$mark ${item.text}"
                }
            } else {
                wrap(note.content.ifBlank { "（无文字）" }, body, (width - pad * 2).toFloat())
            }

            lines.forEach { line ->
                ensure(body.textSize * 1.6f)
                canvas?.drawText(line, pad.toFloat(), y + body.textSize, body)
                y += body.textSize * 1.62f
            }

            note.attachments.forEach { att ->
                val bmp = ImageStore.loadBitmap(att.path, maxEdge = 1800)
                if (bmp == null) {
                    failures.add("${TimeFmt.exportStamp(note.createdAt)} 的图片缺失")
                    ensure(body.textSize * 1.6f)
                    canvas?.drawText("（图片缺失）", pad.toFloat(), y + body.textSize, meta)
                    y += body.textSize * 1.6f
                    return@forEach
                }
                val maxW = (width - pad * 2).toFloat()
                val maxH = 1500f * scale
                val ratio = min(maxW / bmp.width, maxH / bmp.height)
                val drawW = (bmp.width * ratio).roundToInt().coerceAtMost(maxW.toInt())
                val drawH = (bmp.height * ratio).roundToInt()
                if (y + drawH > bottomLimit) {
                    finishPage()
                    newPage()
                }
                val c2 = canvas
                val rect = RectF(pad.toFloat(), y, (pad + drawW).toFloat(), y + drawH)
                val clip = RectF(rect)
                c2?.save()
                c2?.clipRect(clip)
                c2?.drawRoundRect(rect, 10 * scale, 10 * scale, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEFE6D5.toInt() })
                c2?.save()
                c2?.clipRect(clip)
                c2?.drawBitmap(bmp, null, rect, imagePaint)
                c2?.restore()
                c2?.restore()
                bmp.recycle()
                y += drawH + 22 * scale
            }

            y += 20 * scale
            canvas?.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, linePaint)
            y += 28 * scale
        }

        fun drawFailureList(failures: List<String>) {
            ensure(140 * scale)
            val c = canvas ?: return
            c.drawText("以下图片未能写入长图", pad.toFloat(), y + meta.textSize, meta)
            y += meta.textSize * 1.8f
            failures.forEach { line ->
                ensure(meta.textSize * 1.6f)
                canvas?.drawText("· $line", pad.toFloat(), y + meta.textSize, meta)
                y += meta.textSize * 1.5f
            }
        }

        fun finish() {
            finishPage()
        }

        private fun finishPage() {
            if (!pageHasContent && pageNo > 1) {
                bitmap?.recycle()
                bitmap = null
                canvas = null
                return
            }
            val c = canvas ?: return
            val bmp = bitmap ?: return
            val footerY = min(y + 36 * scale, (PAGE_MAX_HEIGHT - 44 * scale))
            c.drawLine(pad.toFloat(), footerY - 20 * scale, (width - pad).toFloat(), footerY - 20 * scale, linePaint)
            c.drawText("瞬记 · 第 $pageNo 页", pad.toFloat(), footerY + 12 * scale, meta)
            val height = (footerY + 46 * scale).roundToInt().coerceIn(200, PAGE_MAX_HEIGHT)
            val cropped = try {
                if (height == PAGE_MAX_HEIGHT) bmp else Bitmap.createBitmap(bmp, 0, 0, width, height)
            } catch (t: Throwable) {
                bmp
            }
            val name = if (pageNo == 1) "瞬记_长图_${stamp}.png" else "瞬记_长图_${stamp}_$pageNo.png"
            val uri = FileSaver.savePng(context, name, cropped)
            if (uri != null) {
                uris.add(uri)
                names.add(name)
            }
            if (cropped !== bmp) bmp.recycle()
            cropped.recycle()
            bitmap = null
            canvas = null
            pageHasContent = false
            if (bmp !== cropped) Unit
        }

        private fun ensure(height: Float) {
            if (y + height > bottomLimit) {
                finishPage()
                newPage()
            }
        }

        fun release() {
            bitmap?.recycle()
            bitmap = null
            canvas = null
        }

        private fun wrap(text: String, paint: Paint, maxWidth: Float): List<String> {
            val result = ArrayList<String>()
            text.split('\n').forEach { raw ->
                var line = raw
                if (line.isEmpty()) {
                    result.add(" ")
                    return@forEach
                }
                while (line.isNotEmpty()) {
                    val count = paint.breakText(line, true, maxWidth, null)
                    if (count <= 0) {
                        result.add(line)
                        break
                    }
                    if (count >= line.length) {
                        result.add(line)
                        break
                    }
                    var cut = count
                    // 尽量在空格处断行，中文则按字符断行。
                    val space = line.lastIndexOf(' ', cut)
                    if (space > count / 2) cut = space
                    result.add(line.substring(0, cut).trimEnd())
                    line = line.substring(cut).trimStart()
                }
            }
            return result
        }
    }
}
