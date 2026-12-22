package date.shiverlight.balance.designsystem

import android.icu.util.ChineseCalendar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import date.shiverlight.balance.domain.DateHelper
import java.util.Calendar

enum class AppThemeId(val displayName: String, val englishName: String) {
    PAPER("纸白", "Paper"),
    MOSS("苔绿", "Moss"),
    SEPIA("旧书", "Sepia"),
    INK("墨夜", "Ink");

    companion object {
        fun fromRaw(raw: String?): AppThemeId =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PAPER
    }
}

enum class ThemeMode {
    FOLLOW_SYSTEM,
    MANUAL;

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MANUAL
    }
}

enum class DefaultLedgerView(val displayName: String) {
    REMEMBER_LAST("记住上次"),
    CALENDAR("日历"),
    LIST("流水");

    companion object {
        fun fromRaw(raw: String?): DefaultLedgerView =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: REMEMBER_LAST
    }
}

data class AppThemePalette(
    val id: AppThemeId,
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val elevatedSurface: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val tertiaryText: Color,
    val divider: Color,
    val accent: Color,
    val onAccent: Color,
    val income: Color,
    val expense: Color,
    val selection: Color,
    val selectedText: Color,
    val destructive: Color,
    val disabled: Color,
    val keyboardBackground: Color,
    val keyboardKey: Color,
    val chartPrimary: Color,
    val chartSecondary: Color
) {
    companion object {
        val Paper = AppThemePalette(
            id = AppThemeId.PAPER,
            isDark = false,
            background = Color(0xFFF8F7F3),
            surface = Color(0xFFFFFDF8),
            elevatedSurface = Color(0xFFFFFFFF),
            primaryText = Color(0xFF252521),
            secondaryText = Color(0xFF686860),
            tertiaryText = Color(0xFF94948B),
            divider = Color(0xFFDEDCD4),
            accent = Color(0xFF28513D),
            onAccent = Color(0xFFFFFFFF),
            income = Color(0xFF347456),
            expense = Color(0xFFB45449),
            selection = Color(0xFFDFE9DF),
            selectedText = Color(0xFF252521),
            destructive = Color(0xFFB45449),
            disabled = Color(0xFFB6B5AE),
            keyboardBackground = Color(0xFFEFEDE6),
            keyboardKey = Color(0xFFFFFDF8),
            chartPrimary = Color(0xFF28513D),
            chartSecondary = Color(0xFFC4D3C8)
        )

        val Moss = AppThemePalette(
            id = AppThemeId.MOSS,
            isDark = false,
            background = Color(0xFFEEF1E9),
            surface = Color(0xFFF7F9F3),
            elevatedSurface = Color(0xFFFCFDF9),
            primaryText = Color(0xFF28372D),
            secondaryText = Color(0xFF586957),
            tertiaryText = Color(0xFF829181),
            divider = Color(0xFFD4DCCF),
            accent = Color(0xFF486449),
            onAccent = Color(0xFFFFFFFF),
            income = Color(0xFF326944),
            expense = Color(0xFFA65146),
            selection = Color(0xFFD6E2D1),
            selectedText = Color(0xFF28372D),
            destructive = Color(0xFFA65146),
            disabled = Color(0xFFA9B4A7),
            keyboardBackground = Color(0xFFE3E8DC),
            keyboardKey = Color(0xFFF7F9F3),
            chartPrimary = Color(0xFF486449),
            chartSecondary = Color(0xFFB8C9B5)
        )

        val Sepia = AppThemePalette(
            id = AppThemeId.SEPIA,
            isDark = false,
            background = Color(0xFFF5EDDF),
            surface = Color(0xFFFFF8EC),
            elevatedSurface = Color(0xFFFFFDF8),
            primaryText = Color(0xFF46382D),
            secondaryText = Color(0xFF75634F),
            tertiaryText = Color(0xFF9F8E7A),
            divider = Color(0xFFDFD1BC),
            accent = Color(0xFF805537),
            onAccent = Color(0xFFFFFFFF),
            income = Color(0xFF48683D),
            expense = Color(0xFFA34735),
            selection = Color(0xFFE9D8BF),
            selectedText = Color(0xFF46382D),
            destructive = Color(0xFFA34735),
            disabled = Color(0xFFBFB09D),
            keyboardBackground = Color(0xFFECE1CF),
            keyboardKey = Color(0xFFFFF8EC),
            chartPrimary = Color(0xFF805537),
            chartSecondary = Color(0xFFD8C3A8)
        )

        val Ink = AppThemePalette(
            id = AppThemeId.INK,
            isDark = true,
            background = Color(0xFF171816),
            surface = Color(0xFF222420),
            elevatedSurface = Color(0xFF2B2E29),
            primaryText = Color(0xFFE8E7DF),
            secondaryText = Color(0xFFA1A59B),
            tertiaryText = Color(0xFF73786E),
            divider = Color(0xFF363A33),
            accent = Color(0xFFA7BCA2),
            onAccent = Color(0xFF172218),
            income = Color(0xFF93C2A3),
            expense = Color(0xFFE19183),
            selection = Color(0xFF344638),
            selectedText = Color(0xFFE8E7DF),
            destructive = Color(0xFFE19183),
            disabled = Color(0xFF565B52),
            keyboardBackground = Color(0xFF1C1E1B),
            keyboardKey = Color(0xFF292C27),
            chartPrimary = Color(0xFFA7BCA2),
            chartSecondary = Color(0xFF415242)
        )

        fun forId(id: AppThemeId): AppThemePalette = when (id) {
            AppThemeId.PAPER -> Paper
            AppThemeId.MOSS -> Moss
            AppThemeId.SEPIA -> Sepia
            AppThemeId.INK -> Ink
        }

        fun resolve(themeMode: ThemeMode, selectedTheme: AppThemeId, systemIsDark: Boolean): AppThemePalette =
            when (themeMode) {
                ThemeMode.FOLLOW_SYSTEM -> if (systemIsDark) Ink else Paper
                ThemeMode.MANUAL -> forId(selectedTheme)
            }
    }
}

val LocalBalanceColors = staticCompositionLocalOf { AppThemePalette.Paper }

@Composable
fun ProvideBalanceTheme(palette: AppThemePalette, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalBalanceColors provides palette, content = content)
}

object LunarCalendarHelper {
    private val monthNames = listOf(
        "正月", "二月", "三月", "四月", "五月", "六月",
        "七月", "八月", "九月", "十月", "冬月", "腊月"
    )
    private val dayNames = listOf(
        "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
        "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
        "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"
    )

    fun shortLabel(dateKey: String): String {
        val parts = dateKey.split("-")
        if (parts.size != 3) return ""
        val y = parts[0].toIntOrNull() ?: return ""
        val m = parts[1].toIntOrNull() ?: return ""
        val d = parts[2].toIntOrNull() ?: return ""
        val cal = Calendar.getInstance()
        cal.set(y, m - 1, d, 12, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val chinese = ChineseCalendar(cal.time)
        val lunarMonth = chinese.get(ChineseCalendar.MONTH) // 0..11
        val isLeap = chinese.get(ChineseCalendar.IS_LEAP_MONTH) == 1
        val lunarDay = chinese.get(ChineseCalendar.DAY_OF_MONTH) // 1..30
        if (lunarMonth !in 0..11 || lunarDay !in 1..30) return ""
        return if (lunarDay == 1) {
            (if (isLeap) "闰" else "") + monthNames[lunarMonth]
        } else {
            dayNames[lunarDay - 1]
        }
    }
}
