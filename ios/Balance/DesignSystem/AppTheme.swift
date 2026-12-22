import SwiftUI

enum AppThemeId: String, CaseIterable, Identifiable, Sendable {
    case paper
    case moss
    case sepia
    case ink

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .paper: return "纸白"
        case .moss: return "苔绿"
        case .sepia: return "旧书"
        case .ink: return "墨夜"
        }
    }

    var englishName: String {
        switch self {
        case .paper: return "Paper"
        case .moss: return "Moss"
        case .sepia: return "Sepia"
        case .ink: return "Ink"
        }
    }
}

enum ThemeMode: String, CaseIterable, Identifiable, Sendable {
    case followSystem
    case manual

    var id: String { rawValue }
}

enum DefaultLedgerView: String, CaseIterable, Identifiable, Sendable {
    case rememberLast
    case calendar
    case list

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .rememberLast: return "记住上次"
        case .calendar: return "日历"
        case .list: return "流水"
        }
    }
}

struct AppThemePalette: Equatable, Sendable {
    let id: AppThemeId
    let isDark: Bool
    let background: Color
    let surface: Color
    let elevatedSurface: Color
    let primaryText: Color
    let secondaryText: Color
    let tertiaryText: Color
    let divider: Color
    let accent: Color
    let onAccent: Color
    let income: Color
    let expense: Color
    let selection: Color
    let selectedText: Color
    let destructive: Color
    let disabled: Color
    let keyboardBackground: Color
    let keyboardKey: Color
    let chartPrimary: Color
    let chartSecondary: Color

    static let paper = AppThemePalette(
        id: .paper,
        isDark: false,
        background: Color(hex: 0xF8F7F3),
        surface: Color(hex: 0xFFFDF8),
        elevatedSurface: Color(hex: 0xFFFFFF),
        primaryText: Color(hex: 0x252521),
        secondaryText: Color(hex: 0x686860),
        tertiaryText: Color(hex: 0x94948B),
        divider: Color(hex: 0xDEDCD4),
        accent: Color(hex: 0x28513D),
        onAccent: Color(hex: 0xFFFFFF),
        income: Color(hex: 0x347456),
        expense: Color(hex: 0xB45449),
        selection: Color(hex: 0xDFE9DF),
        selectedText: Color(hex: 0x252521),
        destructive: Color(hex: 0xB45449),
        disabled: Color(hex: 0xB6B5AE),
        keyboardBackground: Color(hex: 0xEFEDE6),
        keyboardKey: Color(hex: 0xFFFDF8),
        chartPrimary: Color(hex: 0x28513D),
        chartSecondary: Color(hex: 0xC4D3C8)
    )

    static let moss = AppThemePalette(
        id: .moss,
        isDark: false,
        background: Color(hex: 0xEEF1E9),
        surface: Color(hex: 0xF7F9F3),
        elevatedSurface: Color(hex: 0xFCFDF9),
        primaryText: Color(hex: 0x28372D),
        secondaryText: Color(hex: 0x586957),
        tertiaryText: Color(hex: 0x829181),
        divider: Color(hex: 0xD4DCCF),
        accent: Color(hex: 0x486449),
        onAccent: Color(hex: 0xFFFFFF),
        income: Color(hex: 0x326944),
        expense: Color(hex: 0xA65146),
        selection: Color(hex: 0xD6E2D1),
        selectedText: Color(hex: 0x28372D),
        destructive: Color(hex: 0xA65146),
        disabled: Color(hex: 0xA9B4A7),
        keyboardBackground: Color(hex: 0xE3E8DC),
        keyboardKey: Color(hex: 0xF7F9F3),
        chartPrimary: Color(hex: 0x486449),
        chartSecondary: Color(hex: 0xB8C9B5)
    )

    static let sepia = AppThemePalette(
        id: .sepia,
        isDark: false,
        background: Color(hex: 0xF5EDDF),
        surface: Color(hex: 0xFFF8EC),
        elevatedSurface: Color(hex: 0xFFFDF8),
        primaryText: Color(hex: 0x46382D),
        secondaryText: Color(hex: 0x75634F),
        tertiaryText: Color(hex: 0x9F8E7A),
        divider: Color(hex: 0xDFD1BC),
        accent: Color(hex: 0x805537),
        onAccent: Color(hex: 0xFFFFFF),
        income: Color(hex: 0x48683D),
        expense: Color(hex: 0xA34735),
        selection: Color(hex: 0xE9D8BF),
        selectedText: Color(hex: 0x46382D),
        destructive: Color(hex: 0xA34735),
        disabled: Color(hex: 0xBFB09D),
        keyboardBackground: Color(hex: 0xECE1CF),
        keyboardKey: Color(hex: 0xFFF8EC),
        chartPrimary: Color(hex: 0x805537),
        chartSecondary: Color(hex: 0xD8C3A8)
    )

    static let ink = AppThemePalette(
        id: .ink,
        isDark: true,
        background: Color(hex: 0x171816),
        surface: Color(hex: 0x222420),
        elevatedSurface: Color(hex: 0x2B2E29),
        primaryText: Color(hex: 0xE8E7DF),
        secondaryText: Color(hex: 0xA1A59B),
        tertiaryText: Color(hex: 0x73786E),
        divider: Color(hex: 0x363A33),
        accent: Color(hex: 0xA7BCA2),
        onAccent: Color(hex: 0x172218),
        income: Color(hex: 0x93C2A3),
        expense: Color(hex: 0xE19183),
        selection: Color(hex: 0x344638),
        selectedText: Color(hex: 0xE8E7DF),
        destructive: Color(hex: 0xE19183),
        disabled: Color(hex: 0x565B52),
        keyboardBackground: Color(hex: 0x1C1E1B),
        keyboardKey: Color(hex: 0x292C27),
        chartPrimary: Color(hex: 0xA7BCA2),
        chartSecondary: Color(hex: 0x415242)
    )

    static func palette(for id: AppThemeId) -> AppThemePalette {
        switch id {
        case .paper: return .paper
        case .moss: return .moss
        case .sepia: return .sepia
        case .ink: return .ink
        }
    }

    static func resolve(themeMode: ThemeMode, selectedTheme: AppThemeId, systemIsDark: Bool) -> AppThemePalette {
        switch themeMode {
        case .followSystem:
            return systemIsDark ? .ink : .paper
        case .manual:
            return palette(for: selectedTheme)
        }
    }
}

private struct AppThemeEnvironmentKey: EnvironmentKey {
    static let defaultValue: AppThemePalette = .paper
}

extension EnvironmentValues {
    var appTheme: AppThemePalette {
        get { self[AppThemeEnvironmentKey.self] }
        set { self[AppThemeEnvironmentKey.self] = newValue }
    }
}

enum LunarCalendarHelper {
    private static let chineseCalendar: Calendar = {
        var cal = Calendar(identifier: .chinese)
        cal.locale = Locale(identifier: "zh_CN")
        return cal
    }()

    private static let monthNames = [
        "正月", "二月", "三月", "四月", "五月", "六月",
        "七月", "八月", "九月", "十月", "冬月", "腊月"
    ]

    private static let dayNames = [
        "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
        "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
        "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"
    ]

    static func shortLabel(for dateKey: String) -> String {
        let date = DateHelper.date(fromDateKey: dateKey)
        let comps = chineseCalendar.dateComponents([.month, .day, .isLeapMonth], from: date)
        guard let month = comps.month, let day = comps.day,
              month >= 1, month <= 12, day >= 1, day <= 30 else {
            return ""
        }
        if day == 1 {
            let prefix = (comps.isLeapMonth == true) ? "闰" : ""
            return prefix + monthNames[month - 1]
        }
        return dayNames[day - 1]
    }
}
