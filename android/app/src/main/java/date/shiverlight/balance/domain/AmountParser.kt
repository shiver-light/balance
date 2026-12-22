package date.shiverlight.balance.domain

import java.math.BigDecimal
import kotlin.math.abs

object AmountParser {
    sealed class ParseException(message: String) : IllegalArgumentException(message) {
        class InvalidFormat : ParseException("金额格式无效")
        class NegativeAmount : ParseException("金额不能为负数")
        class ExcessPrecision : ParseException("金额最多支持两位小数")
    }

    fun parseCents(raw: String): Long {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) throw ParseException.InvalidFormat()

        val bd = try {
            BigDecimal(trimmed)
        } catch (_: NumberFormatException) {
            throw ParseException.InvalidFormat()
        }

        if (bd < BigDecimal.ZERO) {
            throw ParseException.NegativeAmount()
        }

        val stripped = bd.stripTrailingZeros()
        if (stripped.scale() > 2) {
            throw ParseException.ExcessPrecision()
        }

        return try {
            bd.movePointRight(2).longValueExact()
        } catch (_: ArithmeticException) {
            throw ParseException.InvalidFormat()
        }
    }

    fun formatCompact(
        cents: Long,
        includeSign: Boolean = false,
        includeCurrencySymbol: Boolean = false
    ): String {
        val absCents = if (cents == Long.MIN_VALUE) Long.MAX_VALUE else abs(cents)
        val yuan = absCents / 100
        val fen = (absCents % 100).toInt()

        val integerText = formatGroupedInteger(yuan)
        val decimalPart = when {
            fen == 0 -> ""
            fen % 10 == 0 -> ".${fen / 10}"
            else -> String.format(java.util.Locale.US, ".%02d", fen)
        }

        val sign = when {
            cents < 0 -> "-"
            includeSign && cents > 0 -> "+"
            else -> ""
        }
        val symbol = if (includeCurrencySymbol) "¥" else ""
        return "$sign$symbol$integerText$decimalPart"
    }

    fun formatCalendarCell(cents: Long, includeSign: Boolean = true): String {
        val absCents = if (cents == Long.MIN_VALUE) Long.MAX_VALUE else abs(cents)
        val sign = when {
            cents < 0 -> "-"
            includeSign && cents > 0 -> "+"
            else -> ""
        }

        if (absCents >= 10_000_000_000L) {
            val tenthsOfYi = (absCents + 500_000_000L) / 1_000_000_000L
            val whole = tenthsOfYi / 10L
            val tenth = tenthsOfYi % 10L
            return if (tenth == 0L) "$sign${whole}亿" else "$sign$whole.${tenth}亿"
        }

        if (absCents >= 1_000_000L) {
            val tenthsOfWan = (absCents + 50_000L) / 100_000L
            val whole = tenthsOfWan / 10L
            val tenth = tenthsOfWan % 10L
            return if (tenth == 0L) "$sign${whole}万" else "$sign$whole.${tenth}万"
        }

        val yuan = absCents / 100L
        val fen = (absCents % 100L).toInt()
        val decimalPart = when {
            fen == 0 -> ""
            fen % 10 == 0 -> ".${fen / 10}"
            else -> String.format(java.util.Locale.US, ".%02d", fen)
        }
        return "$sign$yuan$decimalPart"
    }

    fun splitFixedTwoDecimals(cents: Long): Pair<String, String> {
        val absCents = if (cents == Long.MIN_VALUE) Long.MAX_VALUE else abs(cents)
        val yuan = absCents / 100L
        val fen = (absCents % 100L).toInt()
        return formatGroupedInteger(yuan) to String.format(java.util.Locale.US, ".%02d", fen)
    }

    fun formatFixedTwoDecimals(
        cents: Long,
        includeSign: Boolean = false,
        includeCurrencySymbol: Boolean = true
    ): String {
        val absCents = if (cents == Long.MIN_VALUE) Long.MAX_VALUE else abs(cents)
        val yuan = absCents / 100
        val fen = (absCents % 100).toInt()

        val integerText = formatGroupedInteger(yuan)
        val sign = when {
            cents < 0 -> "-"
            includeSign && cents > 0 -> "+"
            else -> ""
        }
        val symbol = if (includeCurrencySymbol) "¥" else ""
        return "$sign$symbol$integerText.${String.format("%02d", fen)}"
    }

    private fun formatGroupedInteger(value: Long): String {
        val str = value.toString()
        if (str.length <= 3) return str
        val sb = StringBuilder()
        var count = 0
        for (i in str.length - 1 downTo 0) {
            if (count > 0 && count % 3 == 0) {
                sb.append(',')
            }
            sb.append(str[i])
            count++
        }
        return sb.reverse().toString()
    }
}
