import SwiftUI

struct CalendarGridView: View {
    let year: Int
    let month: Int
    let selectedDateKey: String
    let todayDateKey: String
    let displayMode: CalendarDisplayMode
    let dailySummaries: [String: DailySummary]
    var showLunarCalendar: Bool = false
    var hapticsEnabled: Bool = true
    let onSelectDay: (Int) -> Void
    let onLongPressDay: (Int) -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.appTheme) private var theme
    private let weekdayLabels = ["一", "二", "三", "四", "五", "六", "日"]
    private let columns = Array(repeating: GridItem(.flexible(), spacing: 0), count: 7)

    var body: some View {
        let cells = DateHelper.calendarGridDays(year: year, month: month)

        VStack(spacing: DesignTokens.Spacing.xs) {
            LazyVGrid(columns: columns, spacing: 0) {
                ForEach(weekdayLabels, id: \.self) { label in
                    Text(label)
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.secondaryText)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 4)
                }
            }

            LazyVGrid(columns: columns, spacing: 2) {
                ForEach(Array(cells.enumerated()), id: \.offset) { _, day in
                    if let day {
                        let dateKey = DateHelper.makeDateKey(year: year, month: month, day: day)
                        let summary = dailySummaries[dateKey]
                        CalendarDayCell(
                            day: day,
                            dateKey: dateKey,
                            isSelected: dateKey == selectedDateKey,
                            isToday: dateKey == todayDateKey,
                            displayMode: displayMode,
                            summary: summary,
                            showLunarCalendar: showLunarCalendar
                        )
                        .contentShape(Rectangle())
                        .onTapGesture {
                            if reduceMotion {
                                onSelectDay(day)
                            } else {
                                withAnimation(.easeInOut(duration: 0.12)) {
                                    onSelectDay(day)
                                }
                            }
                        }
                        .onLongPressGesture(minimumDuration: 0.45) {
                            if hapticsEnabled {
                                UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                            }
                            onLongPressDay(day)
                        }
                    } else {
                        Color.clear
                            .frame(height: 56)
                    }
                }
            }
        }
    }
}

private struct CalendarDayCell: View {
    let day: Int
    let dateKey: String
    let isSelected: Bool
    let isToday: Bool
    let displayMode: CalendarDisplayMode
    let summary: DailySummary?
    let showLunarCalendar: Bool

    @Environment(\.appTheme) private var theme

    private var hasAnyRecord: Bool {
        (summary?.incomeCents ?? 0) > 0 || (summary?.expenseCents ?? 0) > 0
    }

    var body: some View {
        VStack(spacing: 1) {
            Text("\(day)")
                .font(DesignTokens.Typography.calendarDay)
                .fontWeight(isSelected ? .semibold : .regular)
                .foregroundStyle(dayTextColor)

            Rectangle()
                .fill(isToday ? theme.accent : Color.clear)
                .frame(width: 10, height: 1.5)
                .padding(.bottom, 1)

            amountLines
                .frame(height: 26, alignment: .top)
        }
        .frame(maxWidth: .infinity)
        .frame(height: 56)
        .padding(.horizontal, 1)
        .background(
            RoundedRectangle(cornerRadius: DesignTokens.Radius.sm)
                .fill(isSelected ? theme.selection : Color.clear)
        )
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(dayAccessibilityLabel)
        .accessibilityAddTraits(.isButton)
    }

    private var dayAccessibilityLabel: String {
        let income = summary?.incomeCents ?? 0
        let expense = summary?.expenseCents ?? 0
        var parts = ["\(day)日"]
        if isToday { parts.append("今天") }
        if expense > 0 { parts.append("支出 \(AmountParser.formatCompact(cents: expense))") }
        if income > 0 { parts.append("收入 \(AmountParser.formatCompact(cents: income))") }
        if expense == 0 && income == 0 { parts.append("无记录") }
        return parts.joined(separator: "，")
    }

    private var dayTextColor: Color {
        if isSelected {
            return theme.accent
        } else if hasAnyRecord || isToday {
            return theme.primaryText
        } else {
            return theme.secondaryText.opacity(0.75)
        }
    }

    @ViewBuilder
    private var amountLines: some View {
        let income = summary?.incomeCents ?? 0
        let expense = summary?.expenseCents ?? 0

        if !hasAnyRecord {
            if showLunarCalendar {
                let lunar = LunarCalendarHelper.shortLabel(for: dateKey)
                if !lunar.isEmpty {
                    Text(lunar)
                        .font(.system(size: 9.5))
                        .foregroundStyle(isSelected ? theme.accent.opacity(0.85) : theme.tertiaryText)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                }
            }
        } else {
            switch displayMode {
            case .both:
                VStack(spacing: 0) {
                    if expense > 0 {
                        compactAmountText(
                            AmountParser.formatCalendarCell(cents: -expense, includeSign: true),
                            color: theme.expense
                        )
                    }
                    if income > 0 {
                        compactAmountText(
                            AmountParser.formatCalendarCell(cents: income, includeSign: true),
                            color: theme.income
                        )
                    }
                }
            case .balance:
                let bal = income - expense
                let color = bal >= 0 ? theme.income : theme.expense
                compactAmountText(
                    AmountParser.formatCalendarCell(cents: bal, includeSign: true),
                    color: color
                )
            case .income:
                if income > 0 {
                    compactAmountText(
                        AmountParser.formatCalendarCell(cents: income, includeSign: true),
                        color: theme.income
                    )
                }
            case .expense:
                if expense > 0 {
                    compactAmountText(
                        AmountParser.formatCalendarCell(cents: -expense, includeSign: true),
                        color: theme.expense
                    )
                }
            }
        }
    }

    private func compactAmountText(_ text: String, color: Color) -> some View {
        Text(text)
            .font(DesignTokens.Typography.calendarAmount)
            .foregroundStyle(color)
            .lineLimit(1)
            .minimumScaleFactor(0.65)
    }
}
