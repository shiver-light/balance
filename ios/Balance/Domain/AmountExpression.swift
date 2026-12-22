import Foundation

enum AmountExpressionStatus: Equatable, Sendable {
    case valid(cents: Int64)
    case zero
    case negative
    case incompleteExpression
    case overflow

    var validCents: Int64? {
        if case .valid(let cents) = self { return cents }
        return nil
    }

    var errorMessage: String? {
        switch self {
        case .valid: return nil
        case .zero: return "请输入大于 0 的金额"
        case .negative: return "计算结果不能为负数"
        case .incompleteExpression: return "请先完成算式输入"
        case .overflow: return "金额超出支持范围"
        }
    }
}

/// Pure integer-cent arithmetic expression engine (no Float/Double, no eval).
struct AmountExpressionEngine: Equatable, Sendable {
    static let maxAmountCents: Int64 = 999_999_999_99 // ~10 billion yuan

    enum Token: Equatable, Sendable {
        case operand(String)
        case op(Character) // '+' or '-'
    }

    private(set) var tokens: [Token] = []

    init(initialCents: Int64? = nil) {
        if let cents = initialCents, cents > 0 {
            tokens = [.operand(AmountParser.formatCompact(cents: cents).replacingOccurrences(of: ",", with: ""))]
        }
    }

    var isEmpty: Bool {
        tokens.isEmpty
    }

    var hasOperator: Bool {
        tokens.contains {
            if case .op = $0 { return true }
            return false
        }
    }

    var expressionDisplayText: String {
        if tokens.isEmpty { return "0.00" }
        return tokens.map { token in
            switch token {
            case .operand(let str): return str
            case .op(let ch): return " \(ch) "
            }
        }.joined()
    }

    mutating func appendDigit(_ digit: Character) {
        guard digit.isNumber else { return }
        if case .operand(let current) = tokens.last {
            if let dotIndex = current.firstIndex(of: ".") {
                let fracCount = current.distance(from: dotIndex, to: current.endIndex) - 1
                if fracCount >= 2 { return }
                let updated = current + String(digit)
                if (try? AmountParser.parseCents(fromDecimalString: updated)) ?? Int64.max > Self.maxAmountCents { return }
                tokens[tokens.count - 1] = .operand(updated)
            } else {
                let updated = (current == "0") ? String(digit) : (current + String(digit))
                if (try? AmountParser.parseCents(fromDecimalString: updated)) ?? Int64.max > Self.maxAmountCents { return }
                tokens[tokens.count - 1] = .operand(updated)
            }
        } else {
            tokens.append(.operand(String(digit)))
        }
    }

    mutating func appendDoubleZero() {
        if case .operand(let current) = tokens.last {
            if current == "0" { return }
            if let dotIndex = current.firstIndex(of: ".") {
                let fracCount = current.distance(from: dotIndex, to: current.endIndex) - 1
                if fracCount >= 2 { return }
                let toAdd = (fracCount == 1) ? "0" : "00"
                let updated = current + toAdd
                if (try? AmountParser.parseCents(fromDecimalString: updated)) ?? Int64.max > Self.maxAmountCents { return }
                tokens[tokens.count - 1] = .operand(updated)
            } else {
                let updated = current + "00"
                if (try? AmountParser.parseCents(fromDecimalString: updated)) ?? Int64.max > Self.maxAmountCents { return }
                tokens[tokens.count - 1] = .operand(updated)
            }
        } else {
            tokens.append(.operand("0"))
        }
    }

    mutating func appendDecimalPoint() {
        if case .operand(let current) = tokens.last {
            if current.contains(".") { return }
            tokens[tokens.count - 1] = .operand(current + ".")
        } else {
            tokens.append(.operand("0."))
        }
    }

    mutating func appendOperator(_ op: Character) {
        guard op == "+" || op == "-" else { return }
        if tokens.isEmpty {
            tokens = [.operand("0"), .op(op)]
            return
        }
        switch tokens.last {
        case .op:
            tokens[tokens.count - 1] = .op(op)
        case .operand(let str):
            let normalized = str.hasSuffix(".") ? String(str.dropLast()) : str
            tokens[tokens.count - 1] = .operand(normalized)
            tokens.append(.op(op))
        case .none:
            break
        }
    }

    mutating func backspace() {
        guard let last = tokens.last else { return }
        switch last {
        case .op:
            tokens.removeLast()
        case .operand(var str):
            str.removeLast()
            if str.isEmpty {
                tokens.removeLast()
            } else {
                tokens[tokens.count - 1] = .operand(str)
            }
        }
    }

    mutating func clear() {
        tokens.removeAll()
    }

    func evaluate() -> AmountExpressionStatus {
        guard !tokens.isEmpty else { return .zero }
        if case .op = tokens.last {
            return .incompleteExpression
        }

        var total: Int64 = 0
        var pendingOp: Character = "+"

        for token in tokens {
            switch token {
            case .op(let ch):
                pendingOp = ch
            case .operand(let raw):
                let clean = raw.hasSuffix(".") ? String(raw.dropLast()) : raw
                guard let value = try? AmountParser.parseCents(fromDecimalString: clean.isEmpty ? "0" : clean) else {
                    return .overflow
                }
                if pendingOp == "+" {
                    let (next, overflow) = total.addingReportingOverflow(value)
                    if overflow || next > Self.maxAmountCents { return .overflow }
                    total = next
                } else {
                    let (next, overflow) = total.subtractingReportingOverflow(value)
                    if overflow { return .overflow }
                    total = next
                }
            }
        }

        if total < 0 { return .negative }
        if total == 0 { return .zero }
        return .valid(cents: total)
    }

    /// Formats the live preview value (partial sum if trailing operator, or evaluated result).
    var previewCents: Int64 {
        var working = tokens
        if case .op = working.last {
            working.removeLast()
        }
        guard !working.isEmpty else { return 0 }
        var copy = AmountExpressionEngine()
        copy.tokens = working
        switch copy.evaluate() {
        case .valid(let c): return c
        case .zero: return 0
        case .negative:
            // Compute actual negative for preview
            var total: Int64 = 0
            var pendingOp: Character = "+"
            for token in working {
                switch token {
                case .op(let ch): pendingOp = ch
                case .operand(let raw):
                    let clean = raw.hasSuffix(".") ? String(raw.dropLast()) : raw
                    let val = (try? AmountParser.parseCents(fromDecimalString: clean.isEmpty ? "0" : clean)) ?? 0
                    total = (pendingOp == "+") ? (total + val) : (total - val)
                }
            }
            return total
        case .incompleteExpression, .overflow:
            return 0
        }
    }

    var formattedDisplayAmount: String {
        if tokens.isEmpty { return "0.00" }
        if !hasOperator, case .operand(let raw) = tokens.first {
            // Preserve live typing state (e.g. "12.", "12.5", "0.")
            return formatTypingOperand(raw)
        }
        return AmountParser.formatFixedTwoDecimals(cents: previewCents, includeSign: false, includeCurrencySymbol: false)
    }

    private func formatTypingOperand(_ raw: String) -> String {
        let parts = raw.split(separator: ".", omittingEmptySubsequences: false)
        let intVal = Int64(parts[0]) ?? 0
        let grouped = AmountParser.formatCompact(cents: intVal * 100)
        if parts.count == 2 {
            return "\(grouped).\(parts[1])"
        }
        return grouped
    }
}
