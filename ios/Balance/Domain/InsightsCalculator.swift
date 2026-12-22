import Foundation

enum InsightsPeriodMode: String, CaseIterable, Identifiable {
    case monthly = "月度"
    case yearly = "年度"
    case scene = "场景"

    var id: String { rawValue }
}

enum TrendMetricMode: String, CaseIterable, Identifiable {
    case expense = "支出"
    case income = "收入"
    case balance = "结余"

    var id: String { rawValue }
}

struct PeriodComparison: Equatable, Sendable {
    enum Kind: Equatable, Sendable {
        case decrease(percentText: String)
        case increase(percentText: String)
        case increaseAmount(amountCents: Int64)
        case flat
    }

    let kind: Kind
    let isMonthly: Bool

    var displayText: String {
        let periodLabel = isMonthly ? "上月" : "上年"
        switch kind {
        case .decrease(let pct):
            return "较\(periodLabel)支出减少 \(pct)%"
        case .increase(let pct):
            return "较\(periodLabel)支出增加 \(pct)%"
        case .increaseAmount(let cents):
            return "较\(periodLabel)支出增加 \(AmountParser.formatFixedTwoDecimals(cents: cents, includeSign: false, includeCurrencySymbol: true))"
        case .flat:
            return "与\(periodLabel)支出持平"
        }
    }
}

struct TrendPoint: Identifiable, Equatable, Sendable {
    let id: Int // day (1..31) or month (1..12)
    let label: String
    let dateKeyOrMonthKey: String
    let expenseCents: Int64
    let incomeCents: Int64
    let isFuture: Bool

    var balanceCents: Int64 { incomeCents - expenseCents }

    func valueCents(for metric: TrendMetricMode) -> Int64 {
        switch metric {
        case .expense: return expenseCents
        case .income: return incomeCents
        case .balance: return balanceCents
        }
    }
}

struct CategoryStatItem: Identifiable, Equatable, Sendable {
    let id: String // categoryId
    let name: String
    let icon: String
    let sortOrder: Int
    let archived: Bool
    let amountCents: Int64
    let count: Int
    let percentageRounded: Int // 0..100
    let shareFraction: Double // 0.0..1.0 for progress bar rendering
}

struct ExpenseDigest: Equatable, Sendable {
    let expenseCount: Int
    let expenseDaysCount: Int
    let noExpenseDaysCount: Int
    let maxExpenseTransaction: TransactionRecord?
    let averageExpenseCents: Int64
}

struct InsightsSummary: Equatable, Sendable {
    let periodMode: InsightsPeriodMode
    let year: Int
    let month: Int
    let incomeCents: Int64
    let expenseCents: Int64
    let balanceCents: Int64
    let averagePeriodExpenseCents: Int64 // daily avg for monthly, monthly avg for yearly
    let comparison: PeriodComparison?
    let trendPoints: [TrendPoint]
    let expenseCategories: [CategoryStatItem]
    let incomeCategories: [CategoryStatItem]
    let digest: ExpenseDigest
    let totalRecordCount: Int
}

struct CategoryDetailSummary: Equatable, Sendable {
    let category: CategoryRecord
    let totalCents: Int64
    let percentageText: String
    let count: Int
    let averageCents: Int64
    let maxCents: Int64
    let transactions: [TransactionRecord]
}

enum InsightsCalculator {
    static func divideAndRoundCents(_ totalCents: Int64, by divisor: Int) -> Int64 {
        guard divisor > 0, totalCents != 0 else { return 0 }
        let d = Int64(divisor)
        if totalCents > 0 {
            return (totalCents + d / 2) / d
        } else {
            return -((-totalCents + d / 2) / d)
        }
    }

    static func roundedPercentage(_ part: Int64, of total: Int64) -> Int {
        guard total > 0, part > 0 else { return 0 }
        return Int((part * 100 + total / 2) / total)
    }

    static func formatPercentageTwoDecimals(_ numerator: Int64, denominator: Int64) -> String {
        guard denominator > 0 else { return "0.00" }
        let dec = (Decimal(numerator) / Decimal(denominator)) * Decimal(100)
        var value = dec
        var rounded = Decimal()
        NSDecimalRound(&rounded, &value, 2, .plain)
        let formatter = NumberFormatter()
        formatter.numberStyle = .decimal
        formatter.minimumFractionDigits = 2
        formatter.maximumFractionDigits = 2
        formatter.groupingSeparator = ""
        return formatter.string(from: rounded as NSDecimalNumber) ?? "0.00"
    }

    static func compute(
        mode: InsightsPeriodMode,
        year: Int,
        month: Int,
        todayDateKey: String,
        transactions: [TransactionRecord],
        categoriesById: [String: CategoryRecord]
    ) -> InsightsSummary {
        switch mode {
        case .monthly, .scene:
            return computeMonthly(
                year: year,
                month: month,
                todayDateKey: todayDateKey,
                transactions: transactions,
                categoriesById: categoriesById
            )
        case .yearly:
            return computeYearly(
                year: year,
                month: month,
                todayDateKey: todayDateKey,
                transactions: transactions,
                categoriesById: categoriesById
            )
        }
    }

    private static func computeMonthly(
        year: Int,
        month: Int,
        todayDateKey: String,
        transactions: [TransactionRecord],
        categoriesById: [String: CategoryRecord]
    ) -> InsightsSummary {
        let monthPrefix = DateHelper.monthKey(year: year, month: month)
        let monthTxs = transactions.filter { $0.dateKey.hasPrefix(monthPrefix) }
        let todayYM = DateHelper.yearMonth(from: todayDateKey) ?? (2026, 1)
        let todayDay = DateHelper.dayOfMonth(from: todayDateKey) ?? 1

        let isCurrentMonth = (year == todayYM.year && month == todayYM.month)
        let isFutureMonth = (year > todayYM.year) || (year == todayYM.year && month > todayYM.month)
        let totalDays = DateHelper.daysInMonth(year: year, month: month)

        let elapsedDays: Int
        if isFutureMonth {
            elapsedDays = 0
        } else if isCurrentMonth {
            elapsedDays = min(todayDay, totalDays)
        } else {
            elapsedDays = totalDays
        }

        var income: Int64 = 0
        var expense: Int64 = 0
        var expenseUpToToday: Int64 = 0
        var dailyExpense: [Int: Int64] = [:]
        var dailyIncome: [Int: Int64] = [:]

        for tx in monthTxs {
            let day = DateHelper.dayOfMonth(from: tx.dateKey) ?? 0
            switch tx.type {
            case .income:
                income += tx.amount
                if day > 0 { dailyIncome[day, default: 0] += tx.amount }
            case .expense:
                expense += tx.amount
                if isCurrentMonth && tx.dateKey <= todayDateKey {
                    expenseUpToToday += tx.amount
                }
                if day > 0 { dailyExpense[day, default: 0] += tx.amount }
            case .reimbursement, .reimbursementRecord, .transfer:
                break
            }
        }

        let avgDaily: Int64
        if isFutureMonth || elapsedDays == 0 {
            avgDaily = 0
        } else if isCurrentMonth {
            avgDaily = divideAndRoundCents(expenseUpToToday, by: elapsedDays)
        } else {
            avgDaily = divideAndRoundCents(expense, by: totalDays)
        }

        // Trend points for every day in month
        let trendPoints: [TrendPoint] = (1...totalDays).map { day in
            let isFuture = isFutureMonth || (isCurrentMonth && day > todayDay)
            return TrendPoint(
                id: day,
                label: "\(day)日",
                dateKeyOrMonthKey: DateHelper.makeDateKey(year: year, month: month, day: day),
                expenseCents: isFuture ? 0 : (dailyExpense[day] ?? 0),
                incomeCents: isFuture ? 0 : (dailyIncome[day] ?? 0),
                isFuture: isFuture
            )
        }

        // Period comparison vs previous month
        let comparison: PeriodComparison?
        if isFutureMonth {
            comparison = nil
        } else {
            let prevYM = DateHelper.shiftMonth(year: year, month: month, by: -1)
            let prevPrefix = DateHelper.monthKey(year: prevYM.year, month: prevYM.month)
            let prevDays = DateHelper.daysInMonth(year: prevYM.year, month: prevYM.month)
            let currentComparableExpense = isCurrentMonth ? expenseUpToToday : expense
            let prevCutoffDay = isCurrentMonth ? min(todayDay, prevDays) : prevDays
            let prevCutoffKey = DateHelper.makeDateKey(year: prevYM.year, month: prevYM.month, day: prevCutoffDay)

            let prevExpense = transactions
                .filter { $0.type == .expense && $0.dateKey.hasPrefix(prevPrefix) && $0.dateKey <= prevCutoffKey }
                .reduce(Int64(0)) { $0 + $1.amount }

            comparison = makeComparison(current: currentComparableExpense, previous: prevExpense, isMonthly: true)
        }

        let expenseCats = buildCategoryStats(type: .expense, totalCents: expense, transactions: monthTxs, categoriesById: categoriesById)
        let incomeCats = buildCategoryStats(type: .income, totalCents: income, transactions: monthTxs, categoriesById: categoriesById)
        let digest = buildDigest(transactions: monthTxs, totalExpense: expense, elapsedDays: elapsedDays, cutoffDateKey: isCurrentMonth ? todayDateKey : nil)

        return InsightsSummary(
            periodMode: .monthly,
            year: year,
            month: month,
            incomeCents: income,
            expenseCents: expense,
            balanceCents: income - expense,
            averagePeriodExpenseCents: avgDaily,
            comparison: comparison,
            trendPoints: trendPoints,
            expenseCategories: expenseCats,
            incomeCategories: incomeCats,
            digest: digest,
            totalRecordCount: monthTxs.count
        )
    }

    private static func computeYearly(
        year: Int,
        month: Int,
        todayDateKey: String,
        transactions: [TransactionRecord],
        categoriesById: [String: CategoryRecord]
    ) -> InsightsSummary {
        let yearPrefix = String(format: "%04d-", year)
        let yearTxs = transactions.filter { $0.dateKey.hasPrefix(yearPrefix) }
        let todayYM = DateHelper.yearMonth(from: todayDateKey) ?? (2026, 1)

        let isCurrentYear = (year == todayYM.year)
        let isFutureYear = (year > todayYM.year)
        let elapsedMonths = isFutureYear ? 0 : (isCurrentYear ? todayYM.month : 12)

        var elapsedDaysInYear = 0
        if !isFutureYear {
            if isCurrentYear {
                for m in 1..<todayYM.month {
                    elapsedDaysInYear += DateHelper.daysInMonth(year: year, month: m)
                }
                elapsedDaysInYear += DateHelper.dayOfMonth(from: todayDateKey) ?? 1
            } else {
                for m in 1...12 {
                    elapsedDaysInYear += DateHelper.daysInMonth(year: year, month: m)
                }
            }
        }

        var income: Int64 = 0
        var expense: Int64 = 0
        var expenseUpToToday: Int64 = 0
        var monthlyExpense: [Int: Int64] = [:]
        var monthlyIncome: [Int: Int64] = [:]

        for tx in yearTxs {
            let m = DateHelper.yearMonth(from: tx.dateKey)?.month ?? 0
            switch tx.type {
            case .income:
                income += tx.amount
                if m > 0 { monthlyIncome[m, default: 0] += tx.amount }
            case .expense:
                expense += tx.amount
                if isCurrentYear && tx.dateKey <= todayDateKey {
                    expenseUpToToday += tx.amount
                }
                if m > 0 { monthlyExpense[m, default: 0] += tx.amount }
            case .reimbursement, .reimbursementRecord, .transfer:
                break
            }
        }

        let avgMonthly: Int64
        if isFutureYear || elapsedMonths == 0 {
            avgMonthly = 0
        } else if isCurrentYear {
            avgMonthly = divideAndRoundCents(expenseUpToToday, by: elapsedMonths)
        } else {
            avgMonthly = divideAndRoundCents(expense, by: 12)
        }

        let trendPoints: [TrendPoint] = (1...12).map { m in
            let isFuture = isFutureYear || (isCurrentYear && m > todayYM.month)
            return TrendPoint(
                id: m,
                label: "\(m)月",
                dateKeyOrMonthKey: DateHelper.monthKey(year: year, month: m),
                expenseCents: isFuture ? 0 : (monthlyExpense[m] ?? 0),
                incomeCents: isFuture ? 0 : (monthlyIncome[m] ?? 0),
                isFuture: isFuture
            )
        }

        let comparison: PeriodComparison?
        if isFutureYear {
            comparison = nil
        } else {
            let prevYear = year - 1
            let prevPrefix = String(format: "%04d-", prevYear)
            let currentComparable = isCurrentYear ? expenseUpToToday : expense
            let prevCutoffKey: String
            if isCurrentYear {
                let todayDay = DateHelper.dayOfMonth(from: todayDateKey) ?? 1
                let maxDay = DateHelper.daysInMonth(year: prevYear, month: todayYM.month)
                prevCutoffKey = DateHelper.makeDateKey(year: prevYear, month: todayYM.month, day: min(todayDay, maxDay))
            } else {
                prevCutoffKey = DateHelper.makeDateKey(year: prevYear, month: 12, day: 31)
            }

            let prevExpense = transactions
                .filter { $0.type == .expense && $0.dateKey.hasPrefix(prevPrefix) && $0.dateKey <= prevCutoffKey }
                .reduce(Int64(0)) { $0 + $1.amount }

            comparison = makeComparison(current: currentComparable, previous: prevExpense, isMonthly: false)
        }

        let expenseCats = buildCategoryStats(type: .expense, totalCents: expense, transactions: yearTxs, categoriesById: categoriesById)
        let incomeCats = buildCategoryStats(type: .income, totalCents: income, transactions: yearTxs, categoriesById: categoriesById)
        let digest = buildDigest(transactions: yearTxs, totalExpense: expense, elapsedDays: elapsedDaysInYear, cutoffDateKey: isCurrentYear ? todayDateKey : nil)

        return InsightsSummary(
            periodMode: .yearly,
            year: year,
            month: month,
            incomeCents: income,
            expenseCents: expense,
            balanceCents: income - expense,
            averagePeriodExpenseCents: avgMonthly,
            comparison: comparison,
            trendPoints: trendPoints,
            expenseCategories: expenseCats,
            incomeCategories: incomeCats,
            digest: digest,
            totalRecordCount: yearTxs.count
        )
    }

    private static func makeComparison(current: Int64, previous: Int64, isMonthly: Bool) -> PeriodComparison? {
        if previous == 0 {
            if current == 0 { return nil }
            return PeriodComparison(kind: .increaseAmount(amountCents: current), isMonthly: isMonthly)
        }
        if current == previous {
            return PeriodComparison(kind: .flat, isMonthly: isMonthly)
        } else if current < previous {
            let pct = formatPercentageTwoDecimals(previous - current, denominator: previous)
            return PeriodComparison(kind: .decrease(percentText: pct), isMonthly: isMonthly)
        } else {
            let pct = formatPercentageTwoDecimals(current - previous, denominator: previous)
            return PeriodComparison(kind: .increase(percentText: pct), isMonthly: isMonthly)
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
            let pct = roundedPercentage(amount, of: totalCents)
            let fraction = totalCents > 0 ? Double(amount) / Double(totalCents) : 0.0
            return CategoryStatItem(
                id: catId,
                name: cat?.name ?? "未知分类",
                icon: cat?.icon ?? "other",
                sortOrder: cat?.sortOrder ?? 999,
                archived: cat?.archived ?? false,
                amountCents: amount,
                count: counts[catId] ?? 0,
                percentageRounded: pct,
                shareFraction: fraction
            )
        }
        .sorted { lhs, rhs in
            if lhs.amountCents != rhs.amountCents { return lhs.amountCents > rhs.amountCents }
            if lhs.sortOrder != rhs.sortOrder { return lhs.sortOrder < rhs.sortOrder }
            return lhs.id < rhs.id
        }
    }

    private static func buildDigest(
        transactions: [TransactionRecord],
        totalExpense: Int64,
        elapsedDays: Int,
        cutoffDateKey: String?
    ) -> ExpenseDigest {
        let expenses = transactions.filter { $0.type == .expense }
        let elapsedExpenses = cutoffDateKey == nil ? expenses : expenses.filter { $0.dateKey <= cutoffDateKey! }
        let expenseDays = Set(elapsedExpenses.map(\.dateKey)).count
        let noExpenseDays = max(0, elapsedDays - expenseDays)
        let maxTx = expenses.max { lhs, rhs in
            if lhs.amount != rhs.amount { return lhs.amount < rhs.amount }
            return lhs.date < rhs.date
        }
        let avgTx = divideAndRoundCents(totalExpense, by: expenses.count)

        return ExpenseDigest(
            expenseCount: expenses.count,
            expenseDaysCount: expenseDays,
            noExpenseDaysCount: noExpenseDays,
            maxExpenseTransaction: maxTx,
            averageExpenseCents: avgTx
        )
    }

    static func categoryDetail(
        categoryId: String,
        type: TransactionType,
        mode: InsightsPeriodMode,
        year: Int,
        month: Int,
        transactions: [TransactionRecord],
        categoriesById: [String: CategoryRecord]
    ) -> CategoryDetailSummary {
        let prefix = (mode == .monthly)
            ? DateHelper.monthKey(year: year, month: month)
            : String(format: "%04d-", year)
        let periodTypeTxs = transactions.filter { $0.type == type && $0.dateKey.hasPrefix(prefix) }
        let totalOfType = periodTypeTxs.reduce(Int64(0)) { $0 + $1.amount }
        let catTxs = periodTypeTxs.filter { $0.categoryId == categoryId }.sorted { $0.date > $1.date }
        let catTotal = catTxs.reduce(Int64(0)) { $0 + $1.amount }
        let avg = divideAndRoundCents(catTotal, by: catTxs.count)
        let maxCents = catTxs.map(\.amount).max() ?? 0
        let pctText = totalOfType > 0 ? "\(formatPercentageTwoDecimals(catTotal, denominator: totalOfType))%" : "0.00%"

        let category = categoriesById[categoryId] ?? CategoryRecord(
            id: categoryId,
            name: "未知分类",
            type: type,
            icon: "other",
            sortOrder: 999,
            archived: false
        )

        return CategoryDetailSummary(
            category: category,
            totalCents: catTotal,
            percentageText: pctText,
            count: catTxs.count,
            averageCents: avg,
            maxCents: maxCents,
            transactions: catTxs
        )
    }
}
