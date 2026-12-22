package date.shiverlight.balance.domain

import java.math.BigDecimal
import java.math.RoundingMode

enum class InsightsPeriodMode(val label: String) {
    monthly("月度"),
    yearly("年度"),
    scene("场景")
}

enum class TrendMetricMode(val label: String) {
    expense("支出"),
    income("收入"),
    balance("结余")
}

data class PeriodComparison(
    val displayText: String
)

data class TrendPoint(
    val id: Int, // day 1..31 or month 1..12
    val label: String,
    val dateKeyOrMonthKey: String,
    val expenseCents: Long,
    val incomeCents: Long,
    val isFuture: Boolean
) {
    val balanceCents: Long get() = incomeCents - expenseCents

    fun valueCents(metric: TrendMetricMode): Long = when (metric) {
        TrendMetricMode.expense -> expenseCents
        TrendMetricMode.income -> incomeCents
        TrendMetricMode.balance -> balanceCents
    }
}

data class CategoryStatItem(
    val id: String,
    val name: String,
    val icon: String,
    val sortOrder: Int,
    val archived: Boolean,
    val amountCents: Long,
    val count: Int,
    val percentageRounded: Int,
    val shareFraction: Float
)

data class ExpenseDigest(
    val expenseCount: Int,
    val expenseDaysCount: Int,
    val noExpenseDaysCount: Int,
    val maxExpenseTransaction: TransactionRecord?,
    val averageExpenseCents: Long
)

data class InsightsSummary(
    val periodMode: InsightsPeriodMode,
    val year: Int,
    val month: Int,
    val incomeCents: Long,
    val expenseCents: Long,
    val balanceCents: Long,
    val averagePeriodExpenseCents: Long,
    val comparison: PeriodComparison?,
    val trendPoints: List<TrendPoint>,
    val expenseCategories: List<CategoryStatItem>,
    val incomeCategories: List<CategoryStatItem>,
    val digest: ExpenseDigest,
    val totalRecordCount: Int
)

data class CategoryDetailSummary(
    val category: CategoryRecord,
    val totalCents: Long,
    val percentageText: String,
    val count: Int,
    val averageCents: Long,
    val maxCents: Long,
    val transactions: List<TransactionRecord>
)

object InsightsCalculator {
    fun divideAndRoundCents(totalCents: Long, divisor: Int): Long {
        if (divisor <= 0 || totalCents == 0L) return 0L
        val d = divisor.toLong()
        return if (totalCents > 0L) {
            (totalCents + d / 2L) / d
        } else {
            -((-totalCents + d / 2L) / d)
        }
    }

    fun roundedPercentage(part: Long, total: Long): Int {
        if (total <= 0L || part <= 0L) return 0
        return ((part * 100L + total / 2L) / total).toInt()
    }

    fun formatPercentageTwoDecimals(numerator: Long, denominator: Long): String {
        if (denominator <= 0L) return "0.00"
        return BigDecimal.valueOf(numerator)
            .multiply(BigDecimal(100))
            .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP)
            .toPlainString()
    }

    fun compute(
        mode: InsightsPeriodMode,
        year: Int,
        month: Int,
        todayDateKey: String,
        transactions: List<TransactionRecord>,
        categoriesById: Map<String, CategoryRecord>
    ): InsightsSummary = when (mode) {
        InsightsPeriodMode.monthly, InsightsPeriodMode.scene -> computeMonthly(year, month, todayDateKey, transactions, categoriesById)
        InsightsPeriodMode.yearly -> computeYearly(year, month, todayDateKey, transactions, categoriesById)
    }

    private fun computeMonthly(
        year: Int,
        month: Int,
        todayDateKey: String,
        transactions: List<TransactionRecord>,
        categoriesById: Map<String, CategoryRecord>
    ): InsightsSummary {
        val monthPrefix = DateHelper.monthKey(year, month)
        val monthTxs = transactions.filter { it.dateKey.startsWith(monthPrefix) }
        val todayYm = DateHelper.yearMonth(todayDateKey) ?: (2026 to 1)
        val todayDay = DateHelper.dayOfMonth(todayDateKey) ?: 1

        val isCurrentMonth = (year == todayYm.first && month == todayYm.second)
        val isFutureMonth = (year > todayYm.first) || (year == todayYm.first && month > todayYm.second)
        val totalDays = DateHelper.daysInMonth(year, month)

        val elapsedDays = when {
            isFutureMonth -> 0
            isCurrentMonth -> minOf(todayDay, totalDays)
            else -> totalDays
        }

        var income = 0L
        var expense = 0L
        var expenseUpToToday = 0L
        val dailyExpense = mutableMapOf<Int, Long>()
        val dailyIncome = mutableMapOf<Int, Long>()

        for (tx in monthTxs) {
            val day = DateHelper.dayOfMonth(tx.dateKey) ?: 0
            when (tx.type) {
                TransactionType.INCOME -> {
                    income += tx.amount
                    if (day > 0) dailyIncome[day] = (dailyIncome[day] ?: 0L) + tx.amount
                }
                TransactionType.EXPENSE -> {
                    expense += tx.amount
                    if (isCurrentMonth && tx.dateKey <= todayDateKey) {
                        expenseUpToToday += tx.amount
                    }
                    if (day > 0) dailyExpense[day] = (dailyExpense[day] ?: 0L) + tx.amount
                }
                TransactionType.REIMBURSEMENT, TransactionType.REIMBURSEMENT_RECORD, TransactionType.TRANSFER -> Unit
            }
        }

        val avgDaily = when {
            isFutureMonth || elapsedDays == 0 -> 0L
            isCurrentMonth -> divideAndRoundCents(expenseUpToToday, elapsedDays)
            else -> divideAndRoundCents(expense, totalDays)
        }

        val trendPoints = (1..totalDays).map { day ->
            val isFuture = isFutureMonth || (isCurrentMonth && day > todayDay)
            TrendPoint(
                id = day,
                label = "${day}日",
                dateKeyOrMonthKey = DateHelper.makeDateKey(year, month, day),
                expenseCents = if (isFuture) 0L else (dailyExpense[day] ?: 0L),
                incomeCents = if (isFuture) 0L else (dailyIncome[day] ?: 0L),
                isFuture = isFuture
            )
        }

        val comparison = if (isFutureMonth) {
            null
        } else {
            val (prevY, prevM) = DateHelper.shiftMonth(year, month, -1)
            val prevPrefix = DateHelper.monthKey(prevY, prevM)
            val prevDays = DateHelper.daysInMonth(prevY, prevM)
            val currentComparable = if (isCurrentMonth) expenseUpToToday else expense
            val prevCutoffDay = if (isCurrentMonth) minOf(todayDay, prevDays) else prevDays
            val prevCutoffKey = DateHelper.makeDateKey(prevY, prevM, prevCutoffDay)

            val prevExpense = transactions
                .filter { it.type == TransactionType.EXPENSE && it.dateKey.startsWith(prevPrefix) && it.dateKey <= prevCutoffKey }
                .sumOf { it.amount }
            makeComparison(currentComparable, prevExpense, isMonthly = true)
        }

        val expenseCats = buildCategoryStats(TransactionType.EXPENSE, expense, monthTxs, categoriesById)
        val incomeCats = buildCategoryStats(TransactionType.INCOME, income, monthTxs, categoriesById)
        val digest = buildDigest(monthTxs, expense, elapsedDays, if (isCurrentMonth) todayDateKey else null)

        return InsightsSummary(
            periodMode = InsightsPeriodMode.monthly,
            year = year,
            month = month,
            incomeCents = income,
            expenseCents = expense,
            balanceCents = income - expense,
            averagePeriodExpenseCents = avgDaily,
            comparison = comparison,
            trendPoints = trendPoints,
            expenseCategories = expenseCats,
            incomeCategories = incomeCats,
            digest = digest,
            totalRecordCount = monthTxs.size
        )
    }

    private fun computeYearly(
        year: Int,
        month: Int,
        todayDateKey: String,
        transactions: List<TransactionRecord>,
        categoriesById: Map<String, CategoryRecord>
    ): InsightsSummary {
        val yearPrefix = String.format("%04d-", year)
        val yearTxs = transactions.filter { it.dateKey.startsWith(yearPrefix) }
        val todayYm = DateHelper.yearMonth(todayDateKey) ?: (2026 to 1)

        val isCurrentYear = (year == todayYm.first)
        val isFutureYear = (year > todayYm.first)
        val elapsedMonths = when {
            isFutureYear -> 0
            isCurrentYear -> todayYm.second
            else -> 12
        }

        var elapsedDaysInYear = 0
        if (!isFutureYear) {
            if (isCurrentYear) {
                for (m in 1 until todayYm.second) {
                    elapsedDaysInYear += DateHelper.daysInMonth(year, m)
                }
                elapsedDaysInYear += DateHelper.dayOfMonth(todayDateKey) ?: 1
            } else {
                for (m in 1..12) {
                    elapsedDaysInYear += DateHelper.daysInMonth(year, m)
                }
            }
        }

        var income = 0L
        var expense = 0L
        var expenseUpToToday = 0L
        val monthlyExpense = mutableMapOf<Int, Long>()
        val monthlyIncome = mutableMapOf<Int, Long>()

        for (tx in yearTxs) {
            val m = DateHelper.yearMonth(tx.dateKey)?.second ?: 0
            when (tx.type) {
                TransactionType.INCOME -> {
                    income += tx.amount
                    if (m > 0) monthlyIncome[m] = (monthlyIncome[m] ?: 0L) + tx.amount
                }
                TransactionType.EXPENSE -> {
                    expense += tx.amount
                    if (isCurrentYear && tx.dateKey <= todayDateKey) {
                        expenseUpToToday += tx.amount
                    }
                    if (m > 0) monthlyExpense[m] = (monthlyExpense[m] ?: 0L) + tx.amount
                }
                TransactionType.REIMBURSEMENT, TransactionType.REIMBURSEMENT_RECORD, TransactionType.TRANSFER -> Unit
            }
        }

        val avgMonthly = when {
            isFutureYear || elapsedMonths == 0 -> 0L
            isCurrentYear -> divideAndRoundCents(expenseUpToToday, elapsedMonths)
            else -> divideAndRoundCents(expense, 12)
        }

        val trendPoints = (1..12).map { m ->
            val isFuture = isFutureYear || (isCurrentYear && m > todayYm.second)
            TrendPoint(
                id = m,
                label = "${m}月",
                dateKeyOrMonthKey = DateHelper.monthKey(year, m),
                expenseCents = if (isFuture) 0L else (monthlyExpense[m] ?: 0L),
                incomeCents = if (isFuture) 0L else (monthlyIncome[m] ?: 0L),
                isFuture = isFuture
            )
        }

        val comparison = if (isFutureYear) {
            null
        } else {
            val prevYear = year - 1
            val prevPrefix = String.format("%04d-", prevYear)
            val currentComparable = if (isCurrentYear) expenseUpToToday else expense
            val prevCutoffKey = if (isCurrentYear) {
                val todayDay = DateHelper.dayOfMonth(todayDateKey) ?: 1
                val maxDay = DateHelper.daysInMonth(prevYear, todayYm.second)
                DateHelper.makeDateKey(prevYear, todayYm.second, minOf(todayDay, maxDay))
            } else {
                DateHelper.makeDateKey(prevYear, 12, 31)
            }

            val prevExpense = transactions
                .filter { it.type == TransactionType.EXPENSE && it.dateKey.startsWith(prevPrefix) && it.dateKey <= prevCutoffKey }
                .sumOf { it.amount }
            makeComparison(currentComparable, prevExpense, isMonthly = false)
        }

        val expenseCats = buildCategoryStats(TransactionType.EXPENSE, expense, yearTxs, categoriesById)
        val incomeCats = buildCategoryStats(TransactionType.INCOME, income, yearTxs, categoriesById)
        val digest = buildDigest(yearTxs, expense, elapsedDaysInYear, if (isCurrentYear) todayDateKey else null)

        return InsightsSummary(
            periodMode = InsightsPeriodMode.yearly,
            year = year,
            month = month,
            incomeCents = income,
            expenseCents = expense,
            balanceCents = income - expense,
            averagePeriodExpenseCents = avgMonthly,
            comparison = comparison,
            trendPoints = trendPoints,
            expenseCategories = expenseCats,
            incomeCategories = incomeCats,
            digest = digest,
            totalRecordCount = yearTxs.size
        )
    }

    private fun makeComparison(current: Long, previous: Long, isMonthly: Boolean): PeriodComparison? {
        val label = if (isMonthly) "上月" else "上年"
        if (previous == 0L) {
            if (current == 0L) return null
            val formatted = AmountParser.formatFixedTwoDecimals(current, includeSign = false, includeCurrencySymbol = true)
            return PeriodComparison("较${label}支出增加 $formatted")
        }
        return when {
            current == previous -> PeriodComparison("与${label}支出持平")
            current < previous -> {
                val pct = formatPercentageTwoDecimals(previous - current, previous)
                PeriodComparison("较${label}支出减少 $pct%")
            }
            else -> {
                val pct = formatPercentageTwoDecimals(current - previous, previous)
                PeriodComparison("较${label}支出增加 $pct%")
            }
        }
    }

    private fun buildCategoryStats(
        type: TransactionType,
        totalCents: Long,
        transactions: List<TransactionRecord>,
        categoriesById: Map<String, CategoryRecord>
    ): List<CategoryStatItem> {
        val totals = mutableMapOf<String, Long>()
        val counts = mutableMapOf<String, Int>()
        for (tx in transactions) {
            if (tx.type != type) continue
            totals[tx.categoryId] = (totals[tx.categoryId] ?: 0L) + tx.amount
            counts[tx.categoryId] = (counts[tx.categoryId] ?: 0) + 1
        }
        return totals.map { (catId, amount) ->
            val cat = categoriesById[catId]
            CategoryStatItem(
                id = catId,
                name = cat?.name ?: "未知分类",
                icon = cat?.icon ?: "other",
                sortOrder = cat?.sortOrder ?: 999,
                archived = cat?.archived ?: false,
                amountCents = amount,
                count = counts[catId] ?: 0,
                percentageRounded = roundedPercentage(amount, totalCents),
                shareFraction = if (totalCents > 0L) amount.toFloat() / totalCents.toFloat() else 0f
            )
        }.sortedWith(compareByDescending<CategoryStatItem> { it.amountCents }.thenBy { it.sortOrder }.thenBy { it.id })
    }

    private fun buildDigest(
        transactions: List<TransactionRecord>,
        totalExpense: Long,
        elapsedDays: Int,
        cutoffDateKey: String?
    ): ExpenseDigest {
        val expenses = transactions.filter { it.type == TransactionType.EXPENSE }
        val elapsedExpenses = if (cutoffDateKey == null) expenses else expenses.filter { it.dateKey <= cutoffDateKey }
        val expenseDays = elapsedExpenses.map { it.dateKey }.toSet().size
        val noExpenseDays = maxOf(0, elapsedDays - expenseDays)
        val maxTx = expenses.maxWithOrNull(compareBy<TransactionRecord> { it.amount }.thenBy { it.dateEpochMillis })
        val avgTx = divideAndRoundCents(totalExpense, expenses.size)
        return ExpenseDigest(
            expenseCount = expenses.size,
            expenseDaysCount = expenseDays,
            noExpenseDaysCount = noExpenseDays,
            maxExpenseTransaction = maxTx,
            averageExpenseCents = avgTx
        )
    }

    fun categoryDetail(
        categoryId: String,
        type: TransactionType,
        mode: InsightsPeriodMode,
        year: Int,
        month: Int,
        transactions: List<TransactionRecord>,
        categoriesById: Map<String, CategoryRecord>
    ): CategoryDetailSummary {
        val prefix = if (mode == InsightsPeriodMode.monthly) DateHelper.monthKey(year, month) else String.format("%04d-", year)
        val periodTypeTxs = transactions.filter { it.type == type && it.dateKey.startsWith(prefix) }
        val totalOfType = periodTypeTxs.sumOf { it.amount }
        val catTxs = periodTypeTxs.filter { it.categoryId == categoryId }.sortedByDescending { it.dateEpochMillis }
        val catTotal = catTxs.sumOf { it.amount }
        val avg = divideAndRoundCents(catTotal, catTxs.size)
        val maxCents = catTxs.maxOfOrNull { it.amount } ?: 0L
        val pctText = if (totalOfType > 0L) "${formatPercentageTwoDecimals(catTotal, totalOfType)}%" else "0.00%"
        val category = categoriesById[categoryId] ?: CategoryRecord(
            id = categoryId,
            name = "未知分类",
            type = type,
            icon = "other",
            sortOrder = 999,
            archived = false
        )
        return CategoryDetailSummary(
            category = category,
            totalCents = catTotal,
            percentageText = pctText,
            count = catTxs.size,
            averageCents = avg,
            maxCents = maxCents,
            transactions = catTxs
        )
    }
}
