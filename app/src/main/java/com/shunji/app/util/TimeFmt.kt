package com.shunji.app.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object TimeFmt {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)
    private val md = DateTimeFormatter.ofPattern("MM-dd", Locale.CHINA)
    private val ymd = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.CHINA)
    private val full = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.CHINA)
    private val dayTitle = DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA)
    private val fileStamp = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.CHINA)

    private fun date(ts: Long): LocalDate =
        Instant.ofEpochMilli(ts).atZone(zone).toLocalDate()

    private fun time(ts: Long): LocalTime =
        Instant.ofEpochMilli(ts).atZone(zone).toLocalTime()

    fun isToday(ts: Long): Boolean = date(ts) == LocalDate.now()

    fun listTime(ts: Long): String {
        val d = date(ts)
        val now = LocalDate.now()
        return when {
            d == now -> time(ts).format(hm)
            d == now.minusDays(1) -> "昨天 " + time(ts).format(hm)
            d.year == now.year -> d.format(md)
            else -> d.format(ymd)
        }
    }

    fun detailTime(ts: Long): String = full.format(Instant.ofEpochMilli(ts).atZone(zone))

    fun exportStamp(ts: Long): String = full.format(Instant.ofEpochMilli(ts).atZone(zone))

    fun dayHeader(ts: Long): String {
        val d = date(ts)
        val now = LocalDate.now()
        return when (d) {
            now -> "今天 · " + d.format(dayTitle)
            now.minusDays(1) -> "昨天 · " + d.format(dayTitle)
            else -> if (d.year == now.year) d.format(dayTitle)
            else d.format(DateTimeFormatter.ofPattern("yyyy年M月d日 EEEE", Locale.CHINA))
        }
    }

    fun dayKey(ts: Long): String = date(ts).toString()

    fun relative(ts: Long): String {
        val diff = System.currentTimeMillis() - ts
        if (diff < 60_000) return "刚刚"
        if (diff < 3_600_000) return "${diff / 60_000} 分钟前"
        if (diff < 86_400_000 && isToday(ts)) return "${diff / 3_600_000} 小时前"
        if (date(ts) == LocalDate.now().minusDays(1)) return "昨天 " + time(ts).format(hm)
        return date(ts).format(md) + " " + time(ts).format(hm)
    }

    fun fileStampNow(): String = LocalDate.now().format(fileStamp)

    fun nowHourMinute(): Pair<Int, Int> {
        val now = LocalDateTime.now()
        return now.hour to now.minute
    }

    fun minutesOfDay(hour: Int, minute: Int): Int = hour * 60 + minute

    fun formatMinutes(minutes: Int): String {
        val m = ((minutes % 1440) + 1440) % 1440
        return String.format(Locale.CHINA, "%02d:%02d", m / 60, m % 60)
    }

    fun inQuietRange(startMin: Int, endMin: Int, minutes: Int): Boolean {
        if (startMin == endMin) return false
        return if (startMin < endMin) minutes in startMin until endMin
        else minutes >= startMin || minutes < endMin
    }
}
