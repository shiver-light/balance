import Foundation

enum SearchTimeRange: Equatable, Sendable {
    case all
    case today
    case thisWeek
    case thisMonth
    case lastMonth
    case thisYear
    case lastYear
    case custom(startDateKey: String, endDateKey: String)

    var displayLabel: String {
        switch self {
        case .all: return "全部时间"
        case .today: return "今天"
        case .thisWeek: return "本周"
        case .thisMonth: return "本月"
        case .lastMonth: return "上月"
        case .thisYear: return "本年"
        case .lastYear: return "上年"
        case .custom(let s, let e):
            return "\(s.replacingOccurrences(of: "-", with: "."))–\(e.replacingOccurrences(of: "-", with: "."))"
        }
    }

    func dateBounds(todayDateKey: String) -> (start: String, end: String)? {
        switch self {
        case .all:
            return nil
        case .today:
            return (todayDateKey, todayDateKey)
        case .thisWeek:
            let todayDate = DateHelper.date(fromDateKey: todayDateKey)
            var cal = Calendar(identifier: .gregorian)
            cal.firstWeekday = 2 // Monday
            let weekday = cal.component(.weekday, from: todayDate)
            let daysFromMonday = (weekday - 2 + 7) % 7
            let monday = cal.date(byAdding: .day, value: -daysFromMonday, to: todayDate) ?? todayDate
            let sunday = cal.date(byAdding: .day, value: 6, to: monday) ?? todayDate
            return (DateHelper.dateKey(from: monday), DateHelper.dateKey(from: sunday))
        case .thisMonth:
            guard let ym = DateHelper.yearMonth(from: todayDateKey) else { return nil }
            let m = String(format: "%04d-%02d", ym.year, ym.month)
            let last = DateHelper.daysInMonth(year: ym.year, month: ym.month)
            return ("\(m)-01", "\(m)-\(String(format: "%02d", last))")
        case .lastMonth:
            guard let ym = DateHelper.yearMonth(from: todayDateKey) else { return nil }
            let prev = DateHelper.shiftMonth(year: ym.year, month: ym.month, by: -1)
            let m = String(format: "%04d-%02d", prev.year, prev.month)
            let last = DateHelper.daysInMonth(year: prev.year, month: prev.month)
            return ("\(m)-01", "\(m)-\(String(format: "%02d", last))")
        case .thisYear:
            guard let ym = DateHelper.yearMonth(from: todayDateKey) else { return nil }
            let y = String(format: "%04d", ym.year)
            return ("\(y)-01-01", "\(y)-12-31")
        case .lastYear:
            guard let ym = DateHelper.yearMonth(from: todayDateKey) else { return nil }
            let y = String(format: "%04d", ym.year - 1)
            return ("\(y)-01-01", "\(y)-12-31")
        case .custom(let s, let e):
            return (min(s, e), max(s, e))
        }
    }
}

enum SearchTypeFilter: String, CaseIterable, Identifiable, Sendable {
    case all = "全部"
    case expense = "支出"
    case income = "收入"
    case reimbursementRelated = "报销相关"

    var id: String { rawValue }
}

enum SearchRemarkFilter: String, CaseIterable, Identifiable, Sendable {
    case all = "全部"
    case withRemark = "有备注"
    case withoutRemark = "无备注"

    var id: String { rawValue }
}

enum SearchSortOrder: String, CaseIterable, Identifiable, Sendable {
    case dateDesc = "时间从新到旧"
    case dateAsc = "时间从旧到新"
    case amountDesc = "金额从高到低"
    case amountAsc = "金额从低到高"

    var id: String { rawValue }

    var isDateGrouped: Bool {
        self == .dateDesc || self == .dateAsc
    }
}

struct TransactionQuery: Equatable, Sendable {
    var keyword: String = ""
    var timeRange: SearchTimeRange = .all
    var typeFilter: SearchTypeFilter = .all
    var categoryIds: Set<String> = []
    var sceneIds: Set<String> = []
    var includeUnassignedScene: Bool = false
    var minAmountCents: Int64? = nil
    var maxAmountCents: Int64? = nil
    var remarkFilter: SearchRemarkFilter = .all
    var sortOrder: SearchSortOrder = .dateDesc

    var isEmpty: Bool {
        keywordTokens.isEmpty
            && timeRange == .all
            && typeFilter == .all
            && categoryIds.isEmpty
            && sceneIds.isEmpty
            && !includeUnassignedScene
            && minAmountCents == nil
            && maxAmountCents == nil
            && remarkFilter == .all
    }

    var keywordTokens: [String] {
        keyword
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .split(whereSeparator: { $0.isWhitespace })
            .map { String($0).lowercased() }
    }

    var hasAmountRangeError: Bool {
        if let minC = minAmountCents, let maxC = maxAmountCents {
            return minC > maxC
        }
        return false
    }
}

struct SearchResultSummary: Equatable, Sendable {
    let totalCount: Int
    let expenseCents: Int64
    let incomeCents: Int64
    let balanceCents: Int64
    let reimbursementCents: Int64
    let reimbursementRecordCents: Int64
}

struct SearchDayGroup: Identifiable, Equatable, Sendable {
    let dateKey: String
    let transactions: [TransactionRecord]
    let expenseCents: Int64
    let incomeCents: Int64

    var id: String { dateKey }
}

struct TransactionQueryResult: Equatable, Sendable {
    let matchedTransactions: [TransactionRecord]
    let summary: SearchResultSummary
    let dayGroups: [SearchDayGroup]
}

enum TransactionQueryEngine {
    static func parseExactAmountToken(_ token: String) -> Int64? {
        let cleaned = token
            .replacingOccurrences(of: "¥", with: "")
            .replacingOccurrences(of: "￥", with: "")
            .replacingOccurrences(of: ",", with: "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleaned.isEmpty else { return nil }
        // Must contain digits and only valid decimal characters
        let allowed = CharacterSet(charactersIn: "0123456789.")
        guard cleaned.unicodeScalars.allSatisfy({ allowed.contains($0) }) else { return nil }
        return try? AmountParser.parseCents(fromDecimalString: cleaned)
    }

    static func execute(
        query: TransactionQuery,
        transactions: [TransactionRecord],
        categoriesById: [String: CategoryRecord],
        scenesById: [String: LedgerScene],
        todayDateKey: String
    ) -> TransactionQueryResult {
        if query.hasAmountRangeError {
            return TransactionQueryResult(
                matchedTransactions: [],
                summary: SearchResultSummary(
                    totalCount: 0, expenseCents: 0, incomeCents: 0,
                    balanceCents: 0, reimbursementCents: 0, reimbursementRecordCents: 0
                ),
                dayGroups: []
            )
        }

        let bounds = query.timeRange.dateBounds(todayDateKey: todayDateKey)
        let tokens = query.keywordTokens
        let parsedTokenAmounts: [(String, Int64?)] = tokens.map { ($0, parseExactAmountToken($0)) }
        let hasSceneFilter = !query.sceneIds.isEmpty || query.includeUnassignedScene

        var matched: [TransactionRecord] = []
        matched.reserveCapacity(min(transactions.count, 256))

        var expenseTotal: Int64 = 0
        var incomeTotal: Int64 = 0
        var reimbTotal: Int64 = 0
        var reimbRecordTotal: Int64 = 0

        for tx in transactions {
            // 1. Time range
            if let bounds {
                if tx.dateKey < bounds.start || tx.dateKey > bounds.end { continue }
            }

            // 2. Type filter
            switch query.typeFilter {
            case .all: break
            case .expense:
                if tx.type != .expense { continue }
            case .income:
                if tx.type != .income { continue }
            case .reimbursementRelated:
                if tx.type != .reimbursement && tx.type != .reimbursementRecord { continue }
            }

            // 3. Category filter (OR across selected categoryIds)
            if !query.categoryIds.isEmpty && !query.categoryIds.contains(tx.categoryId) {
                continue
            }

            // 4. Scene filter (OR across selected sceneIds + unassigned)
            if hasSceneFilter {
                let sid = tx.sceneId
                let isUnassigned = (sid == nil || sid?.isEmpty == true)
                let matchesUnassigned = query.includeUnassignedScene && isUnassigned
                let matchesScene = !isUnassigned && query.sceneIds.contains(sid!)
                if !matchesUnassigned && !matchesScene { continue }
            }

            // 5. Amount range (inclusive)
            if let minC = query.minAmountCents, tx.amount < minC { continue }
            if let maxC = query.maxAmountCents, tx.amount > maxC { continue }

            // 6. Remark filter
            let trimmedRemark = tx.remark?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            switch query.remarkFilter {
            case .all: break
            case .withRemark:
                if trimmedRemark.isEmpty { continue }
            case .withoutRemark:
                if !trimmedRemark.isEmpty { continue }
            }

            // 7. Keyword tokens (AND across tokens; each token OR across remark, category, scene, exact amount)
            if !parsedTokenAmounts.isEmpty {
                let remarkLower = (tx.remark ?? "").lowercased()
                let catNameLower = (categoriesById[tx.categoryId]?.name ?? "").lowercased()
                let sceneNameLower = (tx.sceneId.flatMap { scenesById[$0]?.name } ?? "").lowercased()

                var allTokensMatch = true
                for (token, exactCents) in parsedTokenAmounts {
                    let textMatch = remarkLower.contains(token)
                        || catNameLower.contains(token)
                        || sceneNameLower.contains(token)
                    let amountMatch = (exactCents != nil && tx.amount == exactCents!)
                    if !textMatch && !amountMatch {
                        allTokensMatch = false
                        break
                    }
                }
                if !allTokensMatch { continue }
            }

            matched.append(tx)
            switch tx.type {
            case .expense: expenseTotal += tx.amount
            case .income: incomeTotal += tx.amount
            case .reimbursement: reimbTotal += tx.amount
            case .reimbursementRecord: reimbRecordTotal += tx.amount
            case .transfer: break
            }
        }

        // Sort with stable ID tie-breaker
        matched.sort { a, b in
            switch query.sortOrder {
            case .dateDesc:
                if a.dateKey != b.dateKey { return a.dateKey > b.dateKey }
                if a.date != b.date { return a.date > b.date }
                return a.id < b.id
            case .dateAsc:
                if a.dateKey != b.dateKey { return a.dateKey < b.dateKey }
                if a.date != b.date { return a.date < b.date }
                return a.id < b.id
            case .amountDesc:
                if a.amount != b.amount { return a.amount > b.amount }
                if a.date != b.date { return a.date > b.date }
                return a.id < b.id
            case .amountAsc:
                if a.amount != b.amount { return a.amount < b.amount }
                if a.date != b.date { return a.date > b.date }
                return a.id < b.id
            }
        }

        var dayGroups: [SearchDayGroup] = []
        if query.sortOrder.isDateGrouped {
            var currentKey: String? = nil
            var currentList: [TransactionRecord] = []
            var dayExp: Int64 = 0
            var dayInc: Int64 = 0

            func flushGroup() {
                if let key = currentKey, !currentList.isEmpty {
                    dayGroups.append(SearchDayGroup(
                        dateKey: key,
                        transactions: currentList,
                        expenseCents: dayExp,
                        incomeCents: dayInc
                    ))
                }
            }

            for tx in matched {
                if tx.dateKey != currentKey {
                    flushGroup()
                    currentKey = tx.dateKey
                    currentList = []
                    dayExp = 0
                    dayInc = 0
                }
                currentList.append(tx)
                if tx.type == .expense { dayExp += tx.amount }
                if tx.type == .income { dayInc += tx.amount }
            }
            flushGroup()
        }

        let summary = SearchResultSummary(
            totalCount: matched.count,
            expenseCents: expenseTotal,
            incomeCents: incomeTotal,
            balanceCents: incomeTotal - expenseTotal,
            reimbursementCents: reimbTotal,
            reimbursementRecordCents: reimbRecordTotal
        )

        return TransactionQueryResult(
            matchedTransactions: matched,
            summary: summary,
            dayGroups: dayGroups
        )
    }
}

// MARK: - Batch Undo Snapshots

enum BatchUndoKind: Equatable {
    case categoryChange(previous: [TransactionRecord], targetCategoryId: String)
    case sceneChange(previous: [TransactionRecord], targetSceneId: String?)
    case delete(deleted: [TransactionRecord])

    var bannerText: String {
        switch self {
        case .categoryChange(let prev, _): return "已修改 \(prev.count) 笔账单分类"
        case .sceneChange(let prev, _): return "已修改 \(prev.count) 笔账单场景"
        case .delete(let deleted): return "已删除 \(deleted.count) 笔账单"
        }
    }
}
