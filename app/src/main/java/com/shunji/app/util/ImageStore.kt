package com.shunji.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import com.shunji.app.data.LocalImage
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

object ImageStore {
    private const val MAX_EDGE = 1600
    private const val THUMB_EDGE = 700

    fun dir(context: Context): File =
        File(context.filesDir, "attachments").apply { if (!exists()) mkdirs() }

    suspend fun importUri(context: Context, uri: Uri): LocalImage? {
        val temp = File(context.cacheDir, "import_${System.currentTimeMillis()}.tmp")
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(temp).use { output -> input.copyTo(output) }
            } ?: return null
            importFile(context, temp)
        } catch (t: Throwable) {
            null
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    fun importFile(context: Context, source: File): LocalImage? {
        if (!source.exists() || source.length() == 0L) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(source.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_EDGE * 2) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(source.absolutePath, opts) ?: return null

            val rotation = try {
                val exif = ExifInterface(source.absolutePath)
                exif.rotationDegrees.toFloat()
            } catch (t: Throwable) {
                0f
            }
            val rotated = if (rotation != 0f) {
                val matrix = Matrix().apply { postRotate(rotation) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                    .also { if (it != decoded) decoded.recycle() }
            } else decoded

            val scale = minOf(1f, MAX_EDGE.toFloat() / max(rotated.width, rotated.height))
            val finalBitmap = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    rotated,
                    (rotated.width * scale).toInt().coerceAtLeast(1),
                    (rotated.height * scale).toInt().coerceAtLeast(1),
                    true
                ).also { rotated.recycle() }
            } else rotated

            val out = File(dir(context), "img_${UUID.randomUUID()}.jpg")
            FileOutputStream(out).use { fos ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            val result = LocalImage(out.absolutePath, finalBitmap.width, finalBitmap.height)
            finalBitmap.recycle()
            result
        } catch (t: Throwable) {
            null
        }
    }

    fun loadBitmap(path: String, maxEdge: Int = THUMB_EDGE): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0) return null
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > maxEdge) sample *= 2
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (t: Throwable) {
            null
        }
    }

    fun dimensions(path: String): Pair<Int, Int>? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        return if (opts.outWidth > 0) opts.outWidth to opts.outHeight else null
    }

    fun delete(path: String) {
        try {
            File(path).delete()
        } catch (_: Throwable) {
        }
    }

    fun deleteAll(paths: Collection<String>) = paths.forEach { delete(it) }

    fun cleanupOrphans(context: Context, keep: Set<String>) {
        val cutoff = System.currentTimeMillis() - 60 * 60 * 1000L
        dir(context).listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff && file.absolutePath !in keep) {
                file.delete()
            }
        }
    }

    fun cameraTemp(context: Context): File =
        File(context.cacheDir, "camera_${System.currentTimeMillis()}.jpg").also {
            it.parentFile?.mkdirs()
        }
}
