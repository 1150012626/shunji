package com.shunji.app.util

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 悬浮窗本机运行日志。
 *
 * 只记录服务生命周期、可见性原因和异常，不记录任何笔记正文、标签或图片信息。
 * 日志写在应用私有目录，最多保留最近 300 行，不联网、不上传。
 *
 * 与声物记的 NativeRuntimeLog 一样：所有读写失败都必须吞掉，不能影响无障碍服务。
 */
object OverlayTraceLog {
    private const val FILE_NAME = "floating_runtime.log"
    private const val MAX_BYTES = 96L * 1024L
    private const val KEEP_LINES = 300

    private val lock = Any()
    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    private fun logFile(context: Context): File =
        File(context.applicationContext.filesDir, FILE_NAME)

    fun session(context: Context) {
        val version = try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "?"
        } catch (_: Throwable) {
            "?"
        }
        append(
            context,
            "===== 会话开始 | ${Build.MANUFACTURER} ${Build.MODEL} | Android SDK " +
                "${Build.VERSION.SDK_INT} | ${Build.DISPLAY} | 瞬记 $version ====="
        )
    }

    fun write(context: Context, message: String) {
        append(context, message)
    }

    private fun append(context: Context, message: String) {
        synchronized(lock) {
            try {
                val file = logFile(context)
                val line = "[${timeFormat.format(Date())}] $message\n"
                file.appendText(line)
                if (file.length() > MAX_BYTES) compact(file)
            } catch (_: Throwable) {
            }
        }
    }

    /** 读取最近日志；没有日志时返回空字符串。 */
    fun read(context: Context, maxLines: Int = KEEP_LINES): String {
        synchronized(lock) {
            return try {
                val file = logFile(context)
                if (!file.exists()) "" else file.readLines().takeLast(maxLines.coerceAtLeast(1)).joinToString("\n")
            } catch (_: Throwable) {
                ""
            }
        }
    }

    fun clear(context: Context) {
        synchronized(lock) {
            try {
                val file = logFile(context)
                if (file.exists()) file.writeText("")
            } catch (_: Throwable) {
            }
        }
    }

    private fun compact(file: File) {
        try {
            val lines = file.readLines()
            val header = lines.indexOfLast {
                it.contains("===== 会话开始 |") || it.contains("===== 压缩：")
            }
            val tail = lines.takeLast(KEEP_LINES)
            val out = StringBuilder()
            out.append("===== 压缩：仅保留最近 $KEEP_LINES 行 =====\n")
            if (header >= 0 && !tail.contains(lines[header])) out.append(lines[header]).append('\n')
            out.append(tail.joinToString("\n"))
            out.append('\n')
            val tmp = File(file.parentFile, "$FILE_NAME.tmp")
            tmp.writeText(out.toString())
            if (!tmp.renameTo(file)) {
                if (file.exists()) file.delete()
                if (!tmp.renameTo(file)) {
                    tmp.delete()
                }
            }
        } catch (_: Throwable) {
        }
    }
}
