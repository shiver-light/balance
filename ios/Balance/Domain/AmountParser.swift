import Foundation

enum AmountParser {
    enum ParseError: Error, LocalizedError, Equatable {
        case invalidFormat
        case negativeAmount
        case excessPrecision

        var errorDescription: String? {
            switch self {
            case .invalidFormat: return "金额格式无效"
            case .negativeAmount: return "金额不能为负数"
            case .excessPrecision: return "金额最多支持两位小数"
            }
        }
    }

    /// Parses an exact decimal string into integer cents without Float/Double arithmetic.
    static func parseCents(fromDecimalString raw: String) throws -> Int64 {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { throw ParseError.invalidFormat }
        if trimmed.hasPrefix("-") { throw ParseError.negativeAmount }

        let unsigned = trimmed.hasPrefix("+") ? String(trimmed.dropFirst()) : trimmed
        let parts = unsigned.split(separator: ".", omittingEmptySubsequences: false)
        guard parts.count <= 2 else { throw ParseError.invalidFormat }

        let intPartStr = parts[0].isEmpty ? "0" : String(parts[0])
        guard intPartStr.allSatisfy(\.isNumber), let intPart = Int64(intPartStr) else {
            throw ParseError.invalidFormat
        }

        var fracCents: Int64 = 0
        if parts.count == 2 {
            let fracStr = String(parts[1])
            guard !fracStr.isEmpty, fracStr.allSatisfy(\.isNumber) else {
                throw ParseError.invalidFormat
            }
            if fracStr.count > 2 {
                // Allow trailing zeros beyond 2 digits (e.g. 12.500), reject non-zero precision > 2
                let extra = fracStr.dropFirst(2)
                if extra.contains(where: { $0 != "0" }) {
                    throw ParseError.excessPrecision
                }
            }
            let twoDigits = String(fracStr.prefix(2))
            if twoDigits.count == 1 {
                fracCents = (Int64(twoDigits) ?? 0) * 10
            } else {
                fracCents = Int64(twoDigits) ?? 0
            }
        }

        let (multiplied, overflow1) = intPart.multipliedReportingOverflow(by: 100)
        if overflow1 { throw ParseError.invalidFormat }
        let (total, overflow2) = multiplied.addingReportingOverflow(fracCents)
        if overflow2 { throw ParseError.invalidFormat }
        return total
    }

    static func parseCents(from decimal: Decimal) throws -> Int64 {
        var value = decimal
        var rounded = Decimal()
        NSDecimalRound(&rounded, &value, 2, .plain)
        if rounded != decimal {
            throw ParseError.excessPrecision
        }
        let str = NSDecimalNumber(decimal: decimal).stringValue
        return try parseCents(fromDecimalString: str)
    }

    /// Formats integer cents using exact integer division, trimming meaningless trailing zeros.
    static func formatCompact(cents: Int64, includeSign: Bool = false, includeCurrencySymbol: Bool = false) -> String {
        let absCents = cents == Int64.min ? Int64.max : abs(cents)
        let yuan = absCents / 100
        let fen = absCents % 100

        let integerText = formatGroupedInteger(yuan)
        let decimalPart: String
        if fen == 0 {
            decimalPart = ""
        } else if fen % 10 == 0 {
            decimalPart = ".\(fen / 10)"
        } else {
            decimalPart = String(format: ".%02lld", fen)
        }

        let sign: String
        if cents < 0 {
            sign = "-"
        } else if includeSign && cents > 0 {
            sign = "+"
        } else {
            sign = ""
        }

        let symbol = includeCurrencySymbol ? "¥" : ""
        return "\(sign)\(symbol)\(integerText)\(decimalPart)"
    }

    /// Formats integer cents for calendar cells: no currency symbol, no grouping commas,
    /// trims meaningless trailing zeros, and abbreviates >= 10,000 yuan as 万 (e.g. +128000.00 -> +12.8万).
    static func formatCalendarCell(cents: Int64, includeSign: Bool = true) -> String {
        let absCents = cents == Int64.min ? Int64.max : abs(cents)
        let sign: String
        if cents < 0 {
            sign = "-"
        } else if includeSign && cents > 0 {
            sign = "+"
        } else {
            sign = ""
        }

        if absCents >= 10_000_000_000 {
            // 1亿 = 10,000,000,000 cents; show up to 1 decimal place of 亿 (rounded half-up)
            let tenthsOfYi = (absCents + 500_000_000) / 1_000_000_000
            let whole = tenthsOfYi / 10
            let tenth = tenthsOfYi % 10
            if tenth == 0 {
                return "\(sign)\(whole)亿"
            } else {
                return "\(sign)\(whole).\(tenth)亿"
            }
        }

        if absCents >= 1_000_000 {
            // 1万 = 1,000,000 cents; show up to 1 decimal place of 万 (rounded half-up)
            let tenthsOfWan = (absCents + 50_000) / 100_000
            let whole = tenthsOfWan / 10
            let tenth = tenthsOfWan % 10
            if tenth == 0 {
                return "\(sign)\(whole)万"
            } else {
                return "\(sign)\(whole).\(tenth)万"
            }
        }

        let yuan = absCents / 100
        let fen = absCents % 100
        let decimalPart: String
        if fen == 0 {
            decimalPart = ""
        } else if fen % 10 == 0 {
            decimalPart = ".\(fen / 10)"
        } else {
            decimalPart = String(format: ".%02lld", fen)
        }
        return "\(sign)\(yuan)\(decimalPart)"
    }

    /// Splits integer cents into (integerPartWithGrouping, twoDigitDecimal) for baseline-aligned hero display.
    static func splitFixedTwoDecimals(cents: Int64) -> (integer: String, decimal: String) {
        let absCents = cents == Int64.min ? Int64.max : abs(cents)
        let yuan = absCents / 100
        let fen = absCents % 100
        return (formatGroupedInteger(yuan), String(format: ".%02lld", fen))
    }

    /// Formats integer cents always keeping 2 decimal places (used in monthly hero summary).
    static func formatFixedTwoDecimals(cents: Int64, includeSign: Bool = false, includeCurrencySymbol: Bool = true) -> String {
        let absCents = cents == Int64.min ? Int64.max : abs(cents)
        let yuan = absCents / 100
        let fen = absCents % 100
        let integerText = formatGroupedInteger(yuan)
        let sign: String
        if cents < 0 {
            sign = "-"
        } else if includeSign && cents > 0 {
            sign = "+"
        } else {
            sign = ""
        }
        let symbol = includeCurrencySymbol ? "¥" : ""
        return "\(sign)\(symbol)\(integerText).\(String(format: "%02lld", fen))"
    }

    private static func formatGroupedInteger(_ value: Int64) -> String {
        let str = String(value)
        guard str.count > 3 else { return str }
        var result = ""
        var count = 0
        for ch in str.reversed() {
            if count > 0 && count % 3 == 0 {
                result.append(",")
            }
            result.append(ch)
            count += 1
        }
        return String(result.reversed())
    }
}
