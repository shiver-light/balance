package date.shiverlight.balance.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

object DateHelper {
    private val importFormatter: DateTimeFormatter = DateTimeFormatter
        .ofPattern("uuuu-MM-dd HH:mm:ss")
        .withResolverStyle(ResolverStyle.STRICT)

    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    data class ParsedDate(val epochMillis: Long, val dateKey: String)

    fun parseImportDate(raw: String, zoneId: ZoneId = ZoneId.systemDefault()): ParsedDate? {
        val trimmed = raw.trim()
        return try {
            val ldt = LocalDateTime.parse(trimmed, importFormatter)
            val epoch = ldt.atZone(zoneId).toInstant().toEpochMilli()
            val key = String.format("%04d-%02d-%02d", ldt.year, ldt.monthValue, ldt.dayOfMonth)
            ParsedDate(epoch, key)
        } catch (_: Exception) {
            null
        }
    }

    fun dateKey(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val ld = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
        return makeDateKey(ld.year, ld.monthValue, ld.dayOfMonth)
    }

    fun todayDateKey(zoneId: ZoneId = ZoneId.systemDefault()): String {
        val ld = LocalDate.now(zoneId)
        return makeDateKey(ld.year, ld.monthValue, ld.dayOfMonth)
    }

    fun makeDateKey(year: Int, month: Int, day: Int): String =
        String.format("%04d-%02d-%02d", year, month, day)

    fun monthKey(year: Int, month: Int): String =
        String.format("%04d-%02d", year, month)

    fun yearMonth(dateKey: String): Pair<Int, Int>? {
        val parts = dateKey.split("-")
        if (parts.size < 2) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return y to m
    }

    fun dayOfMonth(dateKey: String): Int? {
        val parts = dateKey.split("-")
        if (parts.size != 3) return null
        return parts[2].toIntOrNull()
    }

    fun epochMillisFromDateKey(
        dateKey: String,
        hour: Int = 12,
        minute: Int = 0,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val parts = dateKey.split("-")
        if (parts.size != 3) return System.currentTimeMillis()
        val y = parts[0].toIntOrNull() ?: 2026
        val m = parts[1].toIntOrNull() ?: 1
        val d = parts[2].toIntOrNull() ?: 1
        return LocalDateTime.of(y, m, d, hour, minute, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
    }

    fun isLeapYear(year: Int): Boolean = java.time.Year.isLeap(year.toLong())

    fun daysInMonth(year: Int, month: Int): Int = YearMonth.of(year, month).lengthOfMonth()

    /** Returns Monday = 0 .. Sunday = 6 */
    fun mondayBasedWeekday(year: Int, month: Int, day: Int): Int =
        LocalDate.of(year, month, day).dayOfWeek.value - 1

    fun calendarGridDays(year: Int, month: Int): List<Int?> {
        val totalDays = daysInMonth(year, month)
        val leadingBlanks = mondayBasedWeekday(year, month, 1)
        val cells = MutableList<Int?>(leadingBlanks) { null }
        for (day in 1..totalDays) {
            cells.add(day)
        }
        val remainder = cells.size % 7
        if (remainder != 0) {
            repeat(7 - remainder) { cells.add(null) }
        }
        return cells
    }

    fun weekdayChinese(dateKey: String): String {
        val parts = dateKey.split("-")
        if (parts.size != 3) return ""
        val ld = LocalDate.of(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
        return when (ld.dayOfWeek.value) {
            1 -> "周一"
            2 -> "周二"
            3 -> "周三"
            4 -> "周四"
            5 -> "周五"
            6 -> "周六"
            else -> "周日"
        }
    }

    fun weekdayFullChinese(dateKey: String): String {
        val parts = dateKey.split("-")
        if (parts.size != 3) return ""
        val ld = LocalDate.of(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
        return when (ld.dayOfWeek.value) {
            1 -> "星期一"
            2 -> "星期二"
            3 -> "星期三"
            4 -> "星期四"
            5 -> "星期五"
            6 -> "星期六"
            else -> "星期日"
        }
    }

    fun formatDotDate(dateKey: String): String {
        val parts = dateKey.split("-")
        if (parts.size != 3) return dateKey
        return "${parts[1].toInt()}.${parts[2].toInt()}"
    }

    fun formatDisplayDate(dateKey: String): String {
        val parts = dateKey.split("-")
        if (parts.size != 3) return dateKey
        return "${parts[1].toInt()}月${parts[2].toInt()}日"
    }

    fun formatEditorDateLabel(dateKey: String, todayKey: String): String {
        if (dateKey == todayKey) return "今天"
        val todayParts = todayKey.split("-")
        if (todayParts.size == 3) {
            val todayLd = LocalDate.of(todayParts[0].toInt(), todayParts[1].toInt(), todayParts[2].toInt())
            val yesterday = todayLd.minusDays(1)
            val yesterdayKey = makeDateKey(yesterday.year, yesterday.monthValue, yesterday.dayOfMonth)
            if (dateKey == yesterdayKey) return "昨天"
        }
        val parts = dateKey.split("-")
        if (parts.size != 3) return dateKey
        val y = parts[0].toInt()
        val m = parts[1].toInt()
        val d = parts[2].toInt()
        val todayYear = todayParts.getOrNull(0)?.toIntOrNull()
        return if (todayYear != null && todayYear != y) {
            "${y}年${m}月${d}日"
        } else {
            "${m}月${d}日"
        }
    }

    fun formatTime(epochMillis: Long, zoneId: ZoneId): String =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalTime().format(timeFormatter)

    fun formatTime(epochMillis: Long, timeZoneId: String? = null): String {
        val zone = timeZoneId?.takeIf { it.isNotBlank() }?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
        return Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalTime().format(timeFormatter)
    }

    fun formatFullDateTime(epochMillis: Long, timeZoneId: String? = null): String {
        val zone = timeZoneId?.takeIf { it.isNotBlank() }?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
        val ldt = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDateTime()
        return "%04d-%02d-%02d %02d:%02d".format(ldt.year, ldt.monthValue, ldt.dayOfMonth, ldt.hour, ldt.minute)
    }

    fun formatEditorTimeBadge(epochMillis: Long, dateKey: String, todayKey: String, timeZoneId: String? = null): String {
        val label = formatEditorDateLabel(dateKey, todayKey)
        return "$label ${formatTime(epochMillis, timeZoneId)}"
    }

    fun isFutureMinute(epochMillis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val zone = ZoneId.systemDefault()
        val targetMin = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDateTime().withSecond(0).withNano(0)
        val nowMin = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDateTime().withSecond(0).withNano(0)
        return targetMin.isAfter(nowMin)
    }

    fun shiftMonth(year: Int, month: Int, delta: Int): Pair<Int, Int> {
        val ym = YearMonth.of(year, month).plusMonths(delta.toLong())
        return ym.year to ym.monthValue
    }
}
