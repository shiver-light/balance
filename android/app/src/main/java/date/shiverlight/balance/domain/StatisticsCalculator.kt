package date.shiverlight.balance.domain

object StatisticsCalculator {
    fun monthlySummary(year: Int, month: Int, transactions: List<TransactionRecord>): MonthlySummary {
        val prefix = DateHelper.monthKey(year, month)
        var income = 0L
        var expense = 0L
        var count = 0

        for (tx in transactions) {
            if (!tx.dateKey.startsWith(prefix)) continue
            count++
            when (tx.type) {
                TransactionType.INCOME -> income += tx.amount
                TransactionType.EXPENSE -> expense += tx.amount
                TransactionType.REIMBURSEMENT, TransactionType.REIMBURSEMENT_RECORD, TransactionType.TRANSFER -> Unit
            }
        }

        return MonthlySummary(
            year = year,
            month = month,
            incomeCents = income,
            expenseCents = expense,
            recordCount = count
        )
    }

    fun dailySummaries(year: Int, month: Int, transactions: List<TransactionRecord>): Map<String, DailySummary> {
        val prefix = DateHelper.monthKey(year, month)
        val map = mutableMapOf<String, Pair<Long, Long>>()

        for (tx in transactions) {
            if (!tx.dateKey.startsWith(prefix)) continue
            val current = map[tx.dateKey] ?: (0L to 0L)
            val updated = when (tx.type) {
                TransactionType.INCOME -> (current.first + tx.amount) to current.second
                TransactionType.EXPENSE -> current.first to (current.second + tx.amount)
                TransactionType.REIMBURSEMENT, TransactionType.REIMBURSEMENT_RECORD, TransactionType.TRANSFER -> current
            }
            map[tx.dateKey] = updated
        }

        return map.mapValues { (key, pair) ->
            DailySummary(dateKey = key, incomeCents = pair.first, expenseCents = pair.second)
        }
    }

    fun dailySummary(dateKey: String, transactions: List<TransactionRecord>): DailySummary {
        var income = 0L
        var expense = 0L
        for (tx in transactions) {
            if (tx.dateKey != dateKey) continue
            when (tx.type) {
                TransactionType.INCOME -> income += tx.amount
                TransactionType.EXPENSE -> expense += tx.amount
                TransactionType.REIMBURSEMENT, TransactionType.REIMBURSEMENT_RECORD, TransactionType.TRANSFER -> Unit
            }
        }
        return DailySummary(dateKey = dateKey, incomeCents = income, expenseCents = expense)
    }
}
