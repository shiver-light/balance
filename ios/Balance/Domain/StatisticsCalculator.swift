import Foundation

enum StatisticsCalculator {
    static func monthlySummary(year: Int, month: Int, transactions: [TransactionRecord]) -> MonthlySummary {
        let prefix = DateHelper.monthKey(year: year, month: month)
        var income: Int64 = 0
        var expense: Int64 = 0
        var count = 0

        for tx in transactions where tx.dateKey.hasPrefix(prefix) {
            count += 1
            switch tx.type {
            case .income:
                income += tx.amount
            case .expense:
                expense += tx.amount
            case .reimbursement, .reimbursementRecord, .transfer:
                break // Excluded from ordinary income/expense/balance
            }
        }

        return MonthlySummary(
            year: year,
            month: month,
            incomeCents: income,
            expenseCents: expense,
            recordCount: count
        )
    }

    static func dailySummaries(year: Int, month: Int, transactions: [TransactionRecord]) -> [String: DailySummary] {
        let prefix = DateHelper.monthKey(year: year, month: month)
        var map: [String: (income: Int64, expense: Int64)] = [:]

        for tx in transactions where tx.dateKey.hasPrefix(prefix) {
            var current = map[tx.dateKey] ?? (0, 0)
            switch tx.type {
            case .income:
                current.income += tx.amount
            case .expense:
                current.expense += tx.amount
            case .reimbursement, .reimbursementRecord, .transfer:
                break
            }
            map[tx.dateKey] = current
        }

        return map.mapValues { DailySummary(dateKey: "", incomeCents: $0.income, expenseCents: $0.expense) }
            .reduce(into: [String: DailySummary]()) { result, pair in
                result[pair.key] = DailySummary(dateKey: pair.key, incomeCents: pair.value.incomeCents, expenseCents: pair.value.expenseCents)
            }
    }

    static func dailySummary(dateKey: String, transactions: [TransactionRecord]) -> DailySummary {
        var income: Int64 = 0
        var expense: Int64 = 0
        for tx in transactions where tx.dateKey == dateKey {
            switch tx.type {
            case .income:
                income += tx.amount
            case .expense:
                expense += tx.amount
            case .reimbursement, .reimbursementRecord, .transfer:
                break
            }
        }
        return DailySummary(dateKey: dateKey, incomeCents: income, expenseCents: expense)
    }
}
