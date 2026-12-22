import Foundation

enum DateHelper {
    private static let importFormatter: DateFormatter = {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = TimeZone.current
        f.dateFormat = "yyyy-MM-dd HH:mm:ss"
        f.isLenient = false
        return f
    }()

    private static let dateKeyFormatter: DateFormatter = {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = TimeZone.current
        f.dateFormat = "yyyy-MM-dd"
        f.isLenient = false
        return f
    }()

    private static let timeFormatter: DateFormatter = {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = TimeZone.current
        f.dateFormat = "HH:mm"
        return f
    }()

    static var gregorianCalendar: Calendar {
        var cal = Calendar(identifier: .gregorian)
        cal.firstWeekday = 2 // Monday
        cal.timeZone = TimeZone.current
        return cal
    }

    /// Parses "yyyy-MM-dd HH:mm:ss" strictly (e.g., rejects 2025-02-29) and extracts canonical dateKey.
    static func parseImportDate(_ raw: String, timeZone: TimeZone = .current) -> (date: Date, dateKey: String)? {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard trimmed.count >= 19 else { return nil }

        let datePart = String(trimmed.prefix(10))
        let parts = datePart.split(separator: "-")
        guard parts.count == 3,
              let year = Int(parts[0]),
              let month = Int(parts[1]),
              let day = Int(parts[2]),
              (1...12).contains(month),
              (1...daysInMonth(year: year, month: month)).contains(day) else {
            return nil
        }

        let formatter = DateFormatter()
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = timeZone
        formatter.dateFormat = "yyyy-MM-dd HH:mm:ss"
        formatter.isLenient = false

        guard let parsed = formatter.date(from: trimmed) else {
            return nil
        }
        return (parsed, datePart)
    }

    static func dateKey(from date: Date, timeZone: TimeZone = .current) -> String {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = timeZone
        let comps = cal.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", comps.year ?? 1970, comps.month ?? 1, comps.day ?? 1)
    }

    static func yearMonth(from dateKey: String) -> (year: Int, month: Int)? {
        let parts = dateKey.split(separator: "-")
        guard parts.count >= 2, let y = Int(parts[0]), let m = Int(parts[1]) else { return nil }
        return (y, m)
    }

    static func dayOfMonth(from dateKey: String) -> Int? {
        let parts = dateKey.split(separator: "-")
        guard parts.count == 3 else { return nil }
        return Int(parts[2])
    }

    static func makeDateKey(year: Int, month: Int, day: Int) -> String {
        String(format: "%04d-%02d-%02d", year, month, day)
    }

    static func monthKey(year: Int, month: Int) -> String {
        String(format: "%04d-%02d", year, month)
    }

    static func date(fromDateKey key: String, hour: Int = 12, minute: Int = 0) -> Date {
        let parts = key.split(separator: "-")
        guard parts.count == 3,
              let y = Int(parts[0]),
              let m = Int(parts[1]),
              let d = Int(parts[2]) else {
            return Date()
        }
        var comps = DateComponents()
        comps.year = y
        comps.month = m
        comps.day = d
        comps.hour = hour
        comps.minute = minute
        comps.second = 0
        return gregorianCalendar.date(from: comps) ?? Date()
    }

    static func isLeapYear(_ year: Int) -> Bool {
        (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
    }

    static func daysInMonth(year: Int, month: Int) -> Int {
        switch month {
        case 1, 3, 5, 7, 8, 10, 12: return 31
        case 4, 6, 9, 11: return 30
        case 2: return isLeapYear(year) ? 29 : 28
        default: return 30
        }
    }

    /// Returns weekday index where Monday = 0, Tuesday = 1, ..., Sunday = 6.
    static func mondayBasedWeekday(year: Int, month: Int, day: Int) -> Int {
        let date = date(fromDateKey: makeDateKey(year: year, month: month, day: day))
        let weekday = gregorianCalendar.component(.weekday, from: date) // 1=Sun, 2=Mon..7=Sat
        return (weekday + 5) % 7
    }

    /// Builds a Monday-first calendar grid of 4, 5, or 6 rows (nil for leading/trailing non-month cells).
    static func calendarGridDays(year: Int, month: Int) -> [Int?] {
        let totalDays = daysInMonth(year: year, month: month)
        let leadingBlanks = mondayBasedWeekday(year: year, month: month, day: 1)
        var cells: [Int?] = Array(repeating: nil, count: leadingBlanks)
        for day in 1...totalDays {
            cells.append(day)
        }
        let remainder = cells.count % 7
        if remainder != 0 {
            cells.append(contentsOf: Array(repeating: nil as Int?, count: 7 - remainder))
        }
        return cells
    }

    static func weekdayChinese(from dateKey: String) -> String {
        let date = date(fromDateKey: dateKey)
        let idx = gregorianCalendar.component(.weekday, from: date)
        let names = ["", "周日", "周一", "周二", "周三", "周四", "周五", "周六"]
        return names[idx]
    }

    static func weekdayFullChinese(from dateKey: String) -> String {
        let date = date(fromDateKey: dateKey)
        let idx = gregorianCalendar.component(.weekday, from: date)
        let names = ["", "星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"]
        return names[idx]
    }

    static func formatDotDate(_ dateKey: String) -> String {
        let parts = dateKey.split(separator: "-")
        guard parts.count == 3, let m = Int(parts[1]), let d = Int(parts[2]) else {
            return dateKey
        }
        return "\(m).\(d)"
    }

    static func formatDisplayDate(_ dateKey: String) -> String {
        let parts = dateKey.split(separator: "-")
        guard parts.count == 3, let m = Int(parts[1]), let d = Int(parts[2]) else {
            return dateKey
        }
        return "\(m)月\(d)日"
    }

    static func formatEditorDateLabel(dateKey: String, todayKey: String) -> String {
        if dateKey == todayKey { return "今天" }
        let todayDate = date(fromDateKey: todayKey)
        if let yesterday = gregorianCalendar.date(byAdding: .day, value: -1, to: todayDate),
           dateKey == Self.dateKey(from: yesterday) {
            return "昨天"
        }
        let targetYM = yearMonth(from: dateKey)
        let todayYM = yearMonth(from: todayKey)
        let parts = dateKey.split(separator: "-")
        guard parts.count == 3, let y = Int(parts[0]), let m = Int(parts[1]), let d = Int(parts[2]) else {
            return dateKey
        }
        if let ty = todayYM?.year, ty != y {
            return "\(y)年\(m)月\(d)日"
        }
        return "\(m)月\(d)日"
    }

    static func formatTime(_ date: Date, timeZoneId: String? = nil) -> String {
        let tz = timeZoneId.flatMap { TimeZone(identifier: $0) } ?? TimeZone.current
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = tz
        f.dateFormat = "HH:mm"
        return f.string(from: date)
    }

    static func formatFullDateTime(_ date: Date, timeZoneId: String? = nil) -> String {
        let tz = timeZoneId.flatMap { TimeZone(identifier: $0) } ?? TimeZone.current
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = tz
        f.dateFormat = "yyyy-MM-dd HH:mm"
        return f.string(from: date)
    }

    static func formatEditorTimeBadge(date: Date, dateKey: String, todayKey: String, timeZoneId: String? = nil) -> String {
        let label = formatEditorDateLabel(dateKey: dateKey, todayKey: todayKey)
        return "\(label) \(formatTime(date, timeZoneId: timeZoneId))"
    }

    static func isFutureMinute(_ date: Date, now: Date = Date()) -> Bool {
        // Allow up to end of current minute
        let cal = Calendar(identifier: .gregorian)
        let targetMin = cal.dateComponents([.year, .month, .day, .hour, .minute], from: date)
        let nowMin = cal.dateComponents([.year, .month, .day, .hour, .minute], from: now)
        guard let d1 = cal.date(from: targetMin), let d2 = cal.date(from: nowMin) else {
            return date > now
        }
        return d1 > d2
    }

    static func shiftMonth(year: Int, month: Int, by delta: Int) -> (year: Int, month: Int) {
        let total = year * 12 + (month - 1) + delta
        let newYear = total / 12
        let newMonth = (total % 12) + 1
        return (newYear, newMonth)
    }
}
