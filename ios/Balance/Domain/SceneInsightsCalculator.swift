import Foundation

enum SceneTimeRange: Equatable, Hashable, Sendable {
    case allTime
    case currentMonth
    case currentYear
    case custom(startDateKey: String, endDateKey: String)

    var displayLabel: String {
        switch self {
        case .allTime: return "全部时间"
        case .currentMonth: return "本月"
        case .currentYear: return "本年"
        case .custom(let start, let end):
            let s = min(start, end).replacingOccurrences(of: "-", with: ".")
            let e = max(start, end).replacingOccurrences(of: "-", with: ".")
            return "\(s) — \(e)"
        }
    }

    func resolvedBounds(todayDateKey: String) -> (startKey: String, endKey: String)? {
        switch self {
        case .allTime:
            return nil
        case .currentMonth:
            guard let ym = DateHelper.yearMonth(from: todayDateKey) else { return nil }
            let last = DateHelper.daysInMonth(year: ym.year, month: ym.month)
            return (
                DateHelper.makeDateKey(year: ym.year, month: ym.month, day: 1),
                DateHelper.makeDateKey(year: ym.year, month: ym.month, day: last)
            )
        case .currentYear:
            guard let ym = DateHelper.yearMonth(from: todayDateKey) else { return nil }
            return (
                DateHelper.makeDateKey(year: ym.year, month: 1, day: 1),
                DateHelper.makeDateKey(year: ym.year, month: 12, day: 31)
            )
        case .custom(let start, let end):
            return (min(start, end), max(start, end))
        }
    }
}

enum SceneMetricMode: String, CaseIterable, Identifiable {
    case expense = "支出"
    case income = "收入"
    case balance = "结余"

    var id: String { rawValue }
}

enum SceneGroupKey: Equatable, Hashable, Identifiable, Sendable {
    case scene(String)
    case unassigned
    case orphan(String)

    var id: String {
        switch self {
        case .scene(let id): return "scene_\(id)"
        case .unassigned: return "unassigned"
        case .orphan(let id): return "orphan_\(id)"
        }
    }
}

enum TrendGranularity: String, Equatable, Sendable {
    case day = "按日"
    case week = "按周"
    case month = "按月"
    case year = "按年"
}

struct SceneSummaryItem: Identifiable, Equatable, Sendable {
    let key: SceneGroupKey
    let name: String
    let sortOrder: Int
    let archived: Bool
    let isUnassigned: Bool
    let expenseCents: Int64
    let incomeCents: Int64
    let balanceCents: Int64
    let expenseCount: Int
    let incomeCount: Int
    let totalCount: Int
    let sharePercentageRounded: Int?
    let shareFraction: Double // 0..1 for expense/income, -1..1 for balance

    var id: String { key.id }

    func amountCents(for metric: SceneMetricMode) -> Int64 {
        switch metric {
        case .expense: return expenseCents
        case .income: return incomeCents
        case .balance: return balanceCents
        }
    }

    func count(for metric: SceneMetricMode) -> Int {
        switch metric {
        case .expense: return expenseCount
        case .income: return incomeCount
        case .balance: return totalCount
        }
    }
}

struct SceneTrendBucket: Identifiable, Equatable, Sendable {
    let id: Int
    let label: String
    let rangeLabel: String
    let expenseCents: Int64
    let incomeCents: Int64

    var balanceCents: Int64 { incomeCents - expenseCents }

    func valueCents(for metric: TrendMetricMode) -> Int64 {
        switch metric {
        case .expense: return expenseCents
        case .income: return incomeCents
        case .balance: return balanceCents
        }
    }
}

struct SceneDetailSummary: Equatable, Sendable {
    let key: SceneGroupKey
    let name: String
    let archived: Bool
    let firstDateKey: String?
    let lastDateKey: String?
    let recordSpanDays: Int
    let expenseCents: Int64
    let incomeCents: Int64
    let balanceCents: Int64
    let expenseCount: Int
    let incomeCount: Int
    let expenseDaysCount: Int
    let spendingDailyAverageCents: Int64
    let calendarDailyAverageCents: Int64? // non-nil only when explicit bounded date range is chosen
    let averagePerExpenseCents: Int64
    let maxExpenseTransaction: TransactionRecord?
    let trendGranularity: TrendGranularity
    let trendBuckets: [SceneTrendBucket]
    let expenseCategories: [CategoryStatItem]
    let incomeCategories: [CategoryStatItem]
    let dayGroups: [(dateKey: String, transactions: [TransactionRecord], summary: DailySummary)]

    static func == (lhs: SceneDetailSummary, rhs: SceneDetailSummary) -> Bool {
        lhs.key == rhs.key &&
        lhs.expenseCents == rhs.expenseCents &&
        lhs.incomeCents == rhs.incomeCents &&
        lhs.expenseCount == rhs.expenseCount &&
        lhs.expenseDaysCount == rhs.expenseDaysCount &&
        lhs.trendGranularity == rhs.trendGranularity
    }
}

struct SceneCategoryCompareRow: Identifiable, Equatable, Sendable {
    let id: String // categoryId
    let name: String
    let icon: String
    let amountACents: Int64
    let amountBCents: Int64
    var combinedCents: Int64 { amountACents + amountBCents }
}

struct SceneComparisonSummary: Equatable, Sendable {
    let sceneA: SceneDetailSummary
    let sceneB: SceneDetailSummary
    let categoryRows: [SceneCategoryCompareRow]
    let objectiveSummaryText: String?
}

enum SceneInsightsCalculator {

    static func filterByTimeRange(
        transactions: [TransactionRecord],
        timeRange: SceneTimeRange,
        todayDateKey: String
    ) -> [TransactionRecord] {
        guard let bounds = timeRange.resolvedBounds(todayDateKey: todayDateKey) else {
            return transactions
        }
        return transactions.filter { $0.dateKey >= bounds.startKey && $0.dateKey <= bounds.endKey }
    }

    static func groupKey(for tx: TransactionRecord, scenesById: [String: LedgerScene]) -> SceneGroupKey {
        guard let sid = tx.sceneId, !sid.isEmpty else {
            return .unassigned
        }
        if scenesById[sid] != nil {
            return .scene(sid)
        }
        return .orphan(sid)
    }

    static func computeSceneList(
        transactions: [TransactionRecord],
        scenes: [LedgerScene],
        timeRange: SceneTimeRange,
        metric: SceneMetricMode,
        includeArchived: Bool,
        todayDateKey: String
    ) -> [SceneSummaryItem] {
        let scenesById = Dictionary(uniqueKeysWithValues: scenes.map { ($0.id, $0) })
        let ranged = filterByTimeRange(transactions: transactions, timeRange: timeRange, todayDateKey: todayDateKey)

        struct Acc {
            var expense: Int64 = 0
            var income: Int64 = 0
            var expenseCount = 0
            var incomeCount = 0
        }
        var grouped: [SceneGroupKey: Acc] = [:]

        for scene in scenes {
            if !scene.archived {
                grouped[.scene(scene.id)] = Acc()
            }
        }

        for tx in ranged where tx.type.isOrdinaryStatIncluded {
            let key = groupKey(for: tx, scenesById: scenesById)
            var acc = grouped[key] ?? Acc()
            if tx.type == .expense {
                acc.expense += tx.amount
                acc.expenseCount += 1
            } else if tx.type == .income {
                acc.income += tx.amount
                acc.incomeCount += 1
            }
            grouped[key] = acc
        }

        // Filter out archived scenes if hidden, or archived scenes with 0 records
        let filteredKeys = grouped.keys.filter { key in
            switch key {
            case .scene(let id):
                guard let scene = scenesById[id] else { return false }
                if scene.archived {
                    let acc = grouped[key] ?? Acc()
                    return includeArchived && (acc.expenseCount + acc.incomeCount > 0)
                }
                return true
            case .unassigned, .orphan:
                let acc = grouped[key] ?? Acc()
                return acc.expenseCount + acc.incomeCount > 0
            }
        }

        let totalForMetric: Int64 = {
            switch metric {
            case .expense:
                return filteredKeys.reduce(0) { $0 + (grouped[$1]?.expense ?? 0) }
            case .income:
                return filteredKeys.reduce(0) { $0 + (grouped[$1]?.income ?? 0) }
            case .balance:
                return filteredKeys.map { abs((grouped[$0]?.income ?? 0) - (grouped[$0]?.expense ?? 0)) }.max() ?? 1
            }
        }()

        return filteredKeys.map { key in
            let acc = grouped[key] ?? Acc()
            let balance = acc.income - acc.expense
            let name: String
            let sortOrder: Int
            let archived: Bool
            let isUnassigned: Bool

            switch key {
            case .scene(let id):
                let s = scenesById[id]
                name = s?.name ?? "未知场景"
                sortOrder = s?.sortOrder ?? 999
                archived = s?.archived ?? false
                isUnassigned = false
            case .unassigned:
                name = "未设置场景"
                sortOrder = 9999
                archived = false
                isUnassigned = true
            case .orphan(let id):
                name = "未知场景(\(id.prefix(6)))"
                sortOrder = 9998
                archived = false
                isUnassigned = false
            }

            let val: Int64 = {
                switch metric {
                case .expense: return acc.expense
                case .income: return acc.income
                case .balance: return balance
                }
            }()

            let sharePct: Int? = (metric == .balance)
                ? nil
                : InsightsCalculator.roundedPercentage(val, of: totalForMetric)

            let shareFraction: Double = {
                if metric == .balance {
                    return totalForMetric > 0 ? Double(val) / Double(totalForMetric) : 0.0
                }
                return totalForMetric > 0 ? Double(val) / Double(totalForMetric) : 0.0
            }()

            return SceneSummaryItem(
                key: key,
                name: name,
                sortOrder: sortOrder,
                archived: archived,
                isUnassigned: isUnassigned,
                expenseCents: acc.expense,
                incomeCents: acc.income,
                balanceCents: balance,
                expenseCount: acc.expenseCount,
                incomeCount: acc.incomeCount,
                totalCount: acc.expenseCount + acc.incomeCount,
                sharePercentageRounded: sharePct,
                shareFraction: shareFraction
            )
        }.sorted { lhs, rhs in
            let lv = lhs.amountCents(for: metric)
            let rv = rhs.amountCents(for: metric)
            if lv != rv { return lv > rv }
            if lhs.sortOrder != rhs.sortOrder { return lhs.sortOrder < rhs.sortOrder }
            return lhs.id < rhs.id
        }
    }

    static func computeSceneDetail(
        key: SceneGroupKey,
        transactions: [TransactionRecord],
        scenesById: [String: LedgerScene],
        categoriesById: [String: CategoryRecord],
        timeRange: SceneTimeRange,
        todayDateKey: String
    ) -> SceneDetailSummary {
        let ranged = filterByTimeRange(transactions: transactions, timeRange: timeRange, todayDateKey: todayDateKey)
        let sceneTxs = ranged.filter { groupKey(for: $0, scenesById: scenesById) == key }
        let ordinaryTxs = sceneTxs.filter { $0.type.isOrdinaryStatIncluded }

        var expense: Int64 = 0
        var income: Int64 = 0
        var expenseCount = 0
        var incomeCount = 0
        var expenseDaysSet = Set<String>()
        var maxExpenseTx: TransactionRecord?

        for tx in ordinaryTxs {
            if tx.type == .expense {
                expense += tx.amount
                expenseCount += 1
                expenseDaysSet.insert(tx.dateKey)
                if maxExpenseTx == nil || tx.amount > maxExpenseTx!.amount {
                    maxExpenseTx = tx
                }
            } else if tx.type == .income {
                income += tx.amount
                incomeCount += 1
            }
        }

        let sortedOrdinaryKeys = ordinaryTxs.map(\.dateKey).sorted()
        let firstKey = sortedOrdinaryKeys.first
        let lastKey = sortedOrdinaryKeys.last

        let spanDays: Int
        if let f = firstKey, let l = lastKey {
            spanDays = daysBetweenInclusive(startKey: f, endKey: l)
        } else {
            spanDays = 0
        }

        let expenseDaysCount = expenseDaysSet.count
        let spendingDailyAvg = InsightsCalculator.divideAndRoundCents(expense, by: expenseDaysCount)
        let avgPerExpense = InsightsCalculator.divideAndRoundCents(expense, by: expenseCount)

        let calendarDailyAvg: Int64?
        if let bounds = timeRange.resolvedBounds(todayDateKey: todayDateKey) {
            let naturalDays = daysBetweenInclusive(startKey: bounds.startKey, endKey: bounds.endKey)
            calendarDailyAvg = InsightsCalculator.divideAndRoundCents(expense, by: naturalDays)
        } else {
            calendarDailyAvg = nil
        }

        // Trend bounds: explicit timeRange bounds or [firstKey, lastKey]
        let trendBounds: (String, String)? = timeRange.resolvedBounds(todayDateKey: todayDateKey)
            ?? (firstKey != nil && lastKey != nil ? (firstKey!, lastKey!) : nil)
        let (granularity, buckets) = buildAdaptiveTrend(ordinaryTxs: ordinaryTxs, bounds: trendBounds)

        let expenseCats = buildCategoryStats(type: .expense, totalCents: expense, transactions: ordinaryTxs, categoriesById: categoriesById)
        let incomeCats = buildCategoryStats(type: .income, totalCents: income, transactions: ordinaryTxs, categoriesById: categoriesById)

        let groupedByDay = Dictionary(grouping: sceneTxs, by: \.dateKey)
        let dayGroups = groupedByDay.keys.sorted(by: >).map { dKey in
            let list = (groupedByDay[dKey] ?? []).sorted { $0.date > $1.date }
            let summary = StatisticsCalculator.dailySummary(dateKey: dKey, transactions: list)
            return (dKey, list, summary)
        }

        let name: String
        let archived: Bool
        switch key {
        case .scene(let id):
            name = scenesById[id]?.name ?? "未知场景"
            archived = scenesById[id]?.archived ?? false
        case .unassigned:
            name = "未设置场景"
            archived = false
        case .orphan(let id):
            name = "未知场景(\(id.prefix(6)))"
            archived = false
        }

        return SceneDetailSummary(
            key: key,
            name: name,
            archived: archived,
            firstDateKey: firstKey,
            lastDateKey: lastKey,
            recordSpanDays: spanDays,
            expenseCents: expense,
            incomeCents: income,
            balanceCents: income - expense,
            expenseCount: expenseCount,
            incomeCount: incomeCount,
            expenseDaysCount: expenseDaysCount,
            spendingDailyAverageCents: spendingDailyAvg,
            calendarDailyAverageCents: calendarDailyAvg,
            averagePerExpenseCents: avgPerExpense,
            maxExpenseTransaction: maxExpenseTx,
            trendGranularity: granularity,
            trendBuckets: buckets,
            expenseCategories: expenseCats,
            incomeCategories: incomeCats,
            dayGroups: dayGroups
        )
    }

    static func daysBetweenInclusive(startKey: String, endKey: String) -> Int {
        let cal = DateHelper.gregorianCalendar
        let d1 = cal.startOfDay(for: DateHelper.date(fromDateKey: min(startKey, endKey)))
        let d2 = cal.startOfDay(for: DateHelper.date(fromDateKey: max(startKey, endKey)))
        let diff = cal.dateComponents([.day], from: d1, to: d2).day ?? 0
        return max(1, diff + 1)
    }

    static func buildAdaptiveTrend(
        ordinaryTxs: [TransactionRecord],
        bounds: (startKey: String, endKey: String)?
    ) -> (TrendGranularity, [SceneTrendBucket]) {
        guard let bounds else { return (.day, []) }
        let days = daysBetweenInclusive(startKey: bounds.startKey, endKey: bounds.endKey)
        let cal = DateHelper.gregorianCalendar
        let startDate = cal.startOfDay(for: DateHelper.date(fromDateKey: bounds.startKey))
        let endDate = cal.startOfDay(for: DateHelper.date(fromDateKey: bounds.endKey))

        if days <= 31 {
            var dailyExp: [String: Int64] = [:]
            var dailyInc: [String: Int64] = [:]
            for tx in ordinaryTxs {
                if tx.type == .expense { dailyExp[tx.dateKey, default: 0] += tx.amount }
                else if tx.type == .income { dailyInc[tx.dateKey, default: 0] += tx.amount }
            }
            var buckets: [SceneTrendBucket] = []
            var cursor = startDate
            var idx = 1
            while cursor <= endDate {
                let key = DateHelper.dateKey(from: cursor)
                let label = DateHelper.formatDotDate(key)
                buckets.append(SceneTrendBucket(
                    id: idx,
                    label: label,
                    rangeLabel: key.replacingOccurrences(of: "-", with: "."),
                    expenseCents: dailyExp[key] ?? 0,
                    incomeCents: dailyInc[key] ?? 0
                ))
                idx += 1
                guard let next = cal.date(byAdding: .day, value: 1, to: cursor) else { break }
                cursor = next
            }
            return (.day, buckets)
        } else if days <= 180 {
            // Weekly (Monday-first)
            var buckets: [SceneTrendBucket] = []
            var cursor = startDate
            var idx = 1
            while cursor <= endDate {
                let weekday = cal.component(.weekday, from: cursor) // 1=Sun, 2=Mon..7=Sat
                let daysToSunday = (weekday == 1) ? 0 : (8 - weekday)
                let weekEndCandidate = cal.date(byAdding: .day, value: daysToSunday, to: cursor) ?? endDate
                let bucketEnd = min(weekEndCandidate, endDate)
                let startK = DateHelper.dateKey(from: cursor)
                let endK = DateHelper.dateKey(from: bucketEnd)

                var exp: Int64 = 0
                var inc: Int64 = 0
                for tx in ordinaryTxs where tx.dateKey >= startK && tx.dateKey <= endK {
                    if tx.type == .expense { exp += tx.amount }
                    else if tx.type == .income { inc += tx.amount }
                }
                buckets.append(SceneTrendBucket(
                    id: idx,
                    label: DateHelper.formatDotDate(startK),
                    rangeLabel: "\(startK.replacingOccurrences(of: "-", with: "."))—\(endK.replacingOccurrences(of: "-", with: "."))",
                    expenseCents: exp,
                    incomeCents: inc
                ))
                idx += 1
                guard let next = cal.date(byAdding: .day, value: 1, to: bucketEnd) else { break }
                cursor = next
            }
            return (.week, buckets)
        } else {
            let startYM = DateHelper.yearMonth(from: bounds.startKey) ?? (2026, 1)
            let endYM = DateHelper.yearMonth(from: bounds.endKey) ?? (2026, 12)
            let monthSpan = (endYM.year - startYM.year) * 12 + (endYM.month - startYM.month) + 1

            if monthSpan <= 24 {
                var monthlyExp: [String: Int64] = [:]
                var monthlyInc: [String: Int64] = [:]
                for tx in ordinaryTxs {
                    let mk = String(tx.dateKey.prefix(7))
                    if tx.type == .expense { monthlyExp[mk, default: 0] += tx.amount }
                    else if tx.type == .income { monthlyInc[mk, default: 0] += tx.amount }
                }
                var buckets: [SceneTrendBucket] = []
                var y = startYM.year
                var m = startYM.month
                var idx = 1
                while (y < endYM.year) || (y == endYM.year && m <= endYM.month) {
                    let mk = DateHelper.monthKey(year: y, month: m)
                    buckets.append(SceneTrendBucket(
                        id: idx,
                        label: "\(m)月",
                        rangeLabel: "\(y)年\(m)月",
                        expenseCents: monthlyExp[mk] ?? 0,
                        incomeCents: monthlyInc[mk] ?? 0
                    ))
                    idx += 1
                    let shifted = DateHelper.shiftMonth(year: y, month: m, by: 1)
                    y = shifted.year
                    m = shifted.month
                }
                return (.month, buckets)
            } else {
                var yearlyExp: [Int: Int64] = [:]
                var yearlyInc: [Int: Int64] = [:]
                for tx in ordinaryTxs {
                    let y = DateHelper.yearMonth(from: tx.dateKey)?.year ?? 0
                    if tx.type == .expense { yearlyExp[y, default: 0] += tx.amount }
                    else if tx.type == .income { yearlyInc[y, default: 0] += tx.amount }
                }
                var buckets: [SceneTrendBucket] = []
                for (idx, y) in (startYM.year...endYM.year).enumerated() {
                    buckets.append(SceneTrendBucket(
                        id: idx + 1,
                        label: "\(y)",
                        rangeLabel: "\(y)年",
                        expenseCents: yearlyExp[y] ?? 0,
                        incomeCents: yearlyInc[y] ?? 0
                    ))
                }
                return (.year, buckets)
            }
        }
    }

    private static func buildCategoryStats(
        type: TransactionType,
        totalCents: Int64,
        transactions: [TransactionRecord],
        categoriesById: [String: CategoryRecord]
    ) -> [CategoryStatItem] {
        var totals: [String: Int64] = [:]
        var counts: [String: Int] = [:]
        for tx in transactions where tx.type == type {
            totals[tx.categoryId, default: 0] += tx.amount
            counts[tx.categoryId, default: 0] += 1
        }
        return totals.map { catId, amount in
            let cat = categoriesById[catId]
            return CategoryStatItem(
                id: catId,
                name: cat?.name ?? "未知分类",
                icon: cat?.icon ?? "other",
                sortOrder: cat?.sortOrder ?? 999,
                archived: cat?.archived ?? false,
                amountCents: amount,
                count: counts[catId] ?? 0,
                percentageRounded: InsightsCalculator.roundedPercentage(amount, of: totalCents),
                shareFraction: totalCents > 0 ? Double(amount) / Double(totalCents) : 0.0
            )
        }.sorted { lhs, rhs in
            if lhs.amountCents != rhs.amountCents { return lhs.amountCents > rhs.amountCents }
            if lhs.sortOrder != rhs.sortOrder { return lhs.sortOrder < rhs.sortOrder }
            return lhs.id < rhs.id
        }
    }

    static func computeComparison(
        keyA: SceneGroupKey,
        keyB: SceneGroupKey,
        transactions: [TransactionRecord],
        scenesById: [String: LedgerScene],
        categoriesById: [String: CategoryRecord],
        timeRange: SceneTimeRange,
        todayDateKey: String
    ) -> SceneComparisonSummary {
        let detailA = computeSceneDetail(
            key: keyA, transactions: transactions, scenesById: scenesById,
            categoriesById: categoriesById, timeRange: timeRange, todayDateKey: todayDateKey
        )
        let detailB = computeSceneDetail(
            key: keyB, transactions: transactions, scenesById: scenesById,
            categoriesById: categoriesById, timeRange: timeRange, todayDateKey: todayDateKey
        )

        let mapA = Dictionary(uniqueKeysWithValues: detailA.expenseCategories.map { ($0.id, $0) })
        let mapB = Dictionary(uniqueKeysWithValues: detailB.expenseCategories.map { ($0.id, $0) })
        let allCatIds = Set(mapA.keys).union(mapB.keys)

        let rows = allCatIds.map { catId -> SceneCategoryCompareRow in
            let cat = categoriesById[catId]
            return SceneCategoryCompareRow(
                id: catId,
                name: cat?.name ?? mapA[catId]?.name ?? mapB[catId]?.name ?? "未知分类",
                icon: cat?.icon ?? mapA[catId]?.icon ?? mapB[catId]?.icon ?? "other",
                amountACents: mapA[catId]?.amountCents ?? 0,
                amountBCents: mapB[catId]?.amountCents ?? 0
            )
        }.sorted { lhs, rhs in
            if lhs.combinedCents != rhs.combinedCents { return lhs.combinedCents > rhs.combinedCents }
            return lhs.id < rhs.id
        }

        let objectiveText: String?
        if detailA.expenseDaysCount > 0 && detailB.expenseDaysCount > 0 {
            let avgA = detailA.spendingDailyAverageCents
            let avgB = detailB.spendingDailyAverageCents
            if avgA == avgB {
                objectiveText = "\(detailA.name)与\(detailB.name)在有支出记录的日子里日均支出相同。"
            } else if avgB > avgA {
                let diff = AmountParser.formatFixedTwoDecimals(cents: avgB - avgA, includeSign: false, includeCurrencySymbol: true)
                objectiveText = "\(detailB.name)有支出记录的日子里，平均每天比\(detailA.name)多支出 \(diff)。"
            } else {
                let diff = AmountParser.formatFixedTwoDecimals(cents: avgA - avgB, includeSign: false, includeCurrencySymbol: true)
                objectiveText = "\(detailA.name)有支出记录的日子里，平均每天比\(detailB.name)多支出 \(diff)。"
            }
        } else {
            objectiveText = nil
        }

        return SceneComparisonSummary(
            sceneA: detailA,
            sceneB: detailB,
            categoryRows: rows,
            objectiveSummaryText: objectiveText
        )
    }
}
