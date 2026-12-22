package date.shiverlight.balance.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

sealed interface SceneTimeRange {
    data object AllTime : SceneTimeRange
    data object CurrentMonth : SceneTimeRange
    data object CurrentYear : SceneTimeRange
    data class Custom(val startDateKey: String, val endDateKey: String) : SceneTimeRange

    val displayLabel: String
        get() = when (this) {
            is AllTime -> "全部时间"
            is CurrentMonth -> "本月"
            is CurrentYear -> "本年"
            is Custom -> "${minOf(startDateKey, endDateKey).replace("-", ".")} — ${maxOf(startDateKey, endDateKey).replace("-", ".")}"
        }

    fun resolvedBounds(todayDateKey: String): Pair<String, String>? = when (this) {
        is AllTime -> null
        is CurrentMonth -> {
            val ym = DateHelper.yearMonth(todayDateKey) ?: return null
            val last = DateHelper.daysInMonth(ym.first, ym.second)
            DateHelper.makeDateKey(ym.first, ym.second, 1) to DateHelper.makeDateKey(ym.first, ym.second, last)
        }
        is CurrentYear -> {
            val ym = DateHelper.yearMonth(todayDateKey) ?: return null
            DateHelper.makeDateKey(ym.first, 1, 1) to DateHelper.makeDateKey(ym.first, 12, 31)
        }
        is Custom -> minOf(startDateKey, endDateKey) to maxOf(startDateKey, endDateKey)
    }
}

enum class SceneMetricMode(val label: String) {
    EXPENSE("支出"),
    INCOME("收入"),
    BALANCE("结余")
}

sealed interface SceneGroupKey {
    data class Scene(val sceneId: String) : SceneGroupKey
    data object Unassigned : SceneGroupKey
    data class Orphan(val sceneId: String) : SceneGroupKey

    val stableKey: String
        get() = when (this) {
            is Scene -> "scene_$sceneId"
            is Unassigned -> "unassigned"
            is Orphan -> "orphan_$sceneId"
        }
}

enum class TrendGranularity(val label: String) {
    DAY("按日"),
    WEEK("按周"),
    MONTH("按月"),
    YEAR("按年")
}

data class SceneSummaryItem(
    val key: SceneGroupKey,
    val name: String,
    val sortOrder: Int,
    val archived: Boolean,
    val isUnassigned: Boolean,
    val expenseCents: Long,
    val incomeCents: Long,
    val balanceCents: Long,
    val expenseCount: Int,
    val incomeCount: Int,
    val totalCount: Int,
    val sharePercentageRounded: Int?,
    val shareFraction: Float
) {
    fun amountCents(metric: SceneMetricMode): Long = when (metric) {
        SceneMetricMode.EXPENSE -> expenseCents
        SceneMetricMode.INCOME -> incomeCents
        SceneMetricMode.BALANCE -> balanceCents
    }

    fun count(metric: SceneMetricMode): Int = when (metric) {
        SceneMetricMode.EXPENSE -> expenseCount
        SceneMetricMode.INCOME -> incomeCount
        SceneMetricMode.BALANCE -> totalCount
    }
}

data class SceneTrendBucket(
    val id: Int,
    val label: String,
    val rangeLabel: String,
    val expenseCents: Long,
    val incomeCents: Long
) {
    val balanceCents: Long get() = incomeCents - expenseCents

    fun valueCents(metric: TrendMetricMode): Long = when (metric) {
        TrendMetricMode.expense -> expenseCents
        TrendMetricMode.income -> incomeCents
        TrendMetricMode.balance -> balanceCents
    }
}

data class SceneDayGroup(
    val dateKey: String,
    val transactions: List<TransactionRecord>,
    val summary: DailySummary
)

data class SceneDetailSummary(
    val key: SceneGroupKey,
    val name: String,
    val archived: Boolean,
    val firstDateKey: String?,
    val lastDateKey: String?,
    val recordSpanDays: Int,
    val expenseCents: Long,
    val incomeCents: Long,
    val balanceCents: Long,
    val expenseCount: Int,
    val incomeCount: Int,
    val expenseDaysCount: Int,
    val spendingDailyAverageCents: Long,
    val calendarDailyAverageCents: Long?,
    val averagePerExpenseCents: Long,
    val maxExpenseTransaction: TransactionRecord?,
    val trendGranularity: TrendGranularity,
    val trendBuckets: List<SceneTrendBucket>,
    val expenseCategories: List<CategoryStatItem>,
    val incomeCategories: List<CategoryStatItem>,
    val dayGroups: List<SceneDayGroup>
)

data class SceneCategoryCompareRow(
    val id: String,
    val name: String,
    val icon: String,
    val amountACents: Long,
    val amountBCents: Long
) {
    val combinedCents: Long get() = amountACents + amountBCents
}

data class SceneComparisonSummary(
    val sceneA: SceneDetailSummary,
    val sceneB: SceneDetailSummary,
    val categoryRows: List<SceneCategoryCompareRow>,
    val objectiveSummaryText: String?
)

object SceneInsightsCalculator {

    fun filterByTimeRange(
        transactions: List<TransactionRecord>,
        timeRange: SceneTimeRange,
        todayDateKey: String
    ): List<TransactionRecord> {
        val bounds = timeRange.resolvedBounds(todayDateKey) ?: return transactions
        return transactions.filter { it.dateKey >= bounds.first && it.dateKey <= bounds.second }
    }

    fun groupKey(tx: TransactionRecord, scenesById: Map<String, LedgerScene>): SceneGroupKey {
        val sid = tx.sceneId
        if (sid.isNullOrEmpty()) return SceneGroupKey.Unassigned
        return if (scenesById.containsKey(sid)) SceneGroupKey.Scene(sid) else SceneGroupKey.Orphan(sid)
    }

    fun computeSceneList(
        transactions: List<TransactionRecord>,
        scenes: List<LedgerScene>,
        timeRange: SceneTimeRange,
        metric: SceneMetricMode,
        includeArchived: Boolean,
        todayDateKey: String
    ): List<SceneSummaryItem> {
        val scenesById = scenes.associateBy { it.id }
        val ranged = filterByTimeRange(transactions, timeRange, todayDateKey)

        class Acc {
            var expense = 0L
            var income = 0L
            var expenseCount = 0
            var incomeCount = 0
        }

        val grouped = mutableMapOf<SceneGroupKey, Acc>()
        scenes.filter { !it.archived }.forEach { grouped[SceneGroupKey.Scene(it.id)] = Acc() }

        for (tx in ranged) {
            if (!tx.type.isOrdinaryStatIncluded) continue
            val key = groupKey(tx, scenesById)
            val acc = grouped.getOrPut(key) { Acc() }
            if (tx.type == TransactionType.EXPENSE) {
                acc.expense += tx.amount
                acc.expenseCount++
            } else if (tx.type == TransactionType.INCOME) {
                acc.income += tx.amount
                acc.incomeCount++
            }
        }

        val filteredKeys = grouped.keys.filter { key ->
            when (key) {
                is SceneGroupKey.Scene -> {
                    val s = scenesById[key.sceneId] ?: return@filter false
                    if (s.archived) {
                        val acc = grouped[key]!!
                        includeArchived && (acc.expenseCount + acc.incomeCount > 0)
                    } else true
                }
                is SceneGroupKey.Unassigned, is SceneGroupKey.Orphan -> {
                    val acc = grouped[key]!!
                    acc.expenseCount + acc.incomeCount > 0
                }
            }
        }

        val totalForMetric: Long = when (metric) {
            SceneMetricMode.EXPENSE -> filteredKeys.sumOf { grouped[it]?.expense ?: 0L }
            SceneMetricMode.INCOME -> filteredKeys.sumOf { grouped[it]?.income ?: 0L }
            SceneMetricMode.BALANCE -> filteredKeys.maxOfOrNull {
                val acc = grouped[it]!!
                abs(acc.income - acc.expense)
            } ?: 1L
        }

        return filteredKeys.map { key ->
            val acc = grouped[key]!!
            val balance = acc.income - acc.expense
            val (name, sortOrder, archived, isUnassigned) = when (key) {
                is SceneGroupKey.Scene -> {
                    val s = scenesById[key.sceneId]
                    Quad(s?.name ?: "未知场景", s?.sortOrder ?: 999, s?.archived ?: false, false)
                }
                is SceneGroupKey.Unassigned -> Quad("未设置场景", 9999, false, true)
                is SceneGroupKey.Orphan -> Quad("未知场景(${key.sceneId.take(6)})", 9998, false, false)
            }

            val valMetric = when (metric) {
                SceneMetricMode.EXPENSE -> acc.expense
                SceneMetricMode.INCOME -> acc.income
                SceneMetricMode.BALANCE -> balance
            }
            val sharePct = if (metric == SceneMetricMode.BALANCE) null else InsightsCalculator.roundedPercentage(valMetric, totalForMetric)
            val shareFraction = if (totalForMetric > 0L) valMetric.toFloat() / totalForMetric.toFloat() else 0f

            SceneSummaryItem(
                key = key,
                name = name,
                sortOrder = sortOrder,
                archived = archived,
                isUnassigned = isUnassigned,
                expenseCents = acc.expense,
                incomeCents = acc.income,
                balanceCents = balance,
                expenseCount = acc.expenseCount,
                incomeCount = acc.incomeCount,
                totalCount = acc.expenseCount + acc.incomeCount,
                sharePercentageRounded = sharePct,
                shareFraction = shareFraction
            )
        }.sortedWith(
            compareByDescending<SceneSummaryItem> { it.amountCents(metric) }
                .thenBy { it.sortOrder }
                .thenBy { it.key.stableKey }
        )
    }

    private data class Quad(val name: String, val sortOrder: Int, val archived: Boolean, val isUnassigned: Boolean)

    fun computeSceneDetail(
        key: SceneGroupKey,
        transactions: List<TransactionRecord>,
        scenesById: Map<String, LedgerScene>,
        categoriesById: Map<String, CategoryRecord>,
        timeRange: SceneTimeRange,
        todayDateKey: String
    ): SceneDetailSummary {
        val ranged = filterByTimeRange(transactions, timeRange, todayDateKey)
        val sceneTxs = ranged.filter { groupKey(it, scenesById) == key }
        val ordinaryTxs = sceneTxs.filter { it.type.isOrdinaryStatIncluded }

        var expense = 0L
        var income = 0L
        var expenseCount = 0
        var incomeCount = 0
        val expenseDays = mutableSetOf<String>()
        var maxExpenseTx: TransactionRecord? = null

        for (tx in ordinaryTxs) {
            if (tx.type == TransactionType.EXPENSE) {
                expense += tx.amount
                expenseCount++
                expenseDays.add(tx.dateKey)
                if (maxExpenseTx == null || tx.amount > maxExpenseTx.amount) maxExpenseTx = tx
            } else if (tx.type == TransactionType.INCOME) {
                income += tx.amount
                incomeCount++
            }
        }

        val sortedKeys = ordinaryTxs.map { it.dateKey }.sorted()
        val firstKey = sortedKeys.firstOrNull()
        val lastKey = sortedKeys.lastOrNull()
        val spanDays = if (firstKey != null && lastKey != null) daysBetweenInclusive(firstKey, lastKey) else 0

        val expenseDaysCount = expenseDays.size
        val spendingDailyAvg = InsightsCalculator.divideAndRoundCents(expense, expenseDaysCount)
        val avgPerExpense = InsightsCalculator.divideAndRoundCents(expense, expenseCount)

        val bounds = timeRange.resolvedBounds(todayDateKey)
        val calendarDailyAvg = bounds?.let {
            InsightsCalculator.divideAndRoundCents(expense, daysBetweenInclusive(it.first, it.second))
        }

        val trendBounds = bounds ?: if (firstKey != null && lastKey != null) firstKey to lastKey else null
        val (granularity, buckets) = buildAdaptiveTrend(ordinaryTxs, trendBounds)

        val expenseCats = buildCategoryStats(TransactionType.EXPENSE, expense, ordinaryTxs, categoriesById)
        val incomeCats = buildCategoryStats(TransactionType.INCOME, income, ordinaryTxs, categoriesById)

        val dayGroups = sceneTxs.groupBy { it.dateKey }
            .entries.sortedByDescending { it.key }
            .map { (dk, list) ->
                val sorted = list.sortedByDescending { it.dateEpochMillis }
                SceneDayGroup(dk, sorted, StatisticsCalculator.dailySummary(dk, sorted))
            }

        val (name, archived) = when (key) {
            is SceneGroupKey.Scene -> (scenesById[key.sceneId]?.name ?: "未知场景") to (scenesById[key.sceneId]?.archived ?: false)
            is SceneGroupKey.Unassigned -> "未设置场景" to false
            is SceneGroupKey.Orphan -> "未知场景(${key.sceneId.take(6)})" to false
        }

        return SceneDetailSummary(
            key = key,
            name = name,
            archived = archived,
            firstDateKey = firstKey,
            lastDateKey = lastKey,
            recordSpanDays = spanDays,
            expenseCents = expense,
            incomeCents = income,
            balanceCents = income - expense,
            expenseCount = expenseCount,
            incomeCount = incomeCount,
            expenseDaysCount = expenseDaysCount,
            spendingDailyAverageCents = spendingDailyAvg,
            calendarDailyAverageCents = calendarDailyAvg,
            averagePerExpenseCents = avgPerExpense,
            maxExpenseTransaction = maxExpenseTx,
            trendGranularity = granularity,
            trendBuckets = buckets,
            expenseCategories = expenseCats,
            incomeCategories = incomeCats,
            dayGroups = dayGroups
        )
    }

    fun daysBetweenInclusive(startKey: String, endKey: String): Int {
        val d1 = LocalDate.parse(minOf(startKey, endKey))
        val d2 = LocalDate.parse(maxOf(startKey, endKey))
        return maxOf(1, ChronoUnit.DAYS.between(d1, d2).toInt() + 1)
    }

    private fun buildAdaptiveTrend(
        ordinaryTxs: List<TransactionRecord>,
        bounds: Pair<String, String>?
    ): Pair<TrendGranularity, List<SceneTrendBucket>> {
        if (bounds == null) return TrendGranularity.DAY to emptyList()
        val days = daysBetweenInclusive(bounds.first, bounds.second)
        val startLd = LocalDate.parse(minOf(bounds.first, bounds.second))
        val endLd = LocalDate.parse(maxOf(bounds.first, bounds.second))

        if (days <= 31) {
            val expMap = mutableMapOf<String, Long>()
            val incMap = mutableMapOf<String, Long>()
            for (tx in ordinaryTxs) {
                if (tx.type == TransactionType.EXPENSE) expMap[tx.dateKey] = (expMap[tx.dateKey] ?: 0L) + tx.amount
                else if (tx.type == TransactionType.INCOME) incMap[tx.dateKey] = (incMap[tx.dateKey] ?: 0L) + tx.amount
            }
            val buckets = mutableListOf<SceneTrendBucket>()
            var cursor = startLd
            var idx = 1
            while (!cursor.isAfter(endLd)) {
                val k = DateHelper.makeDateKey(cursor.year, cursor.monthValue, cursor.dayOfMonth)
                buckets.add(
                    SceneTrendBucket(
                        id = idx++,
                        label = DateHelper.formatDotDate(k),
                        rangeLabel = k.replace("-", "."),
                        expenseCents = expMap[k] ?: 0L,
                        incomeCents = incMap[k] ?: 0L
                    )
                )
                cursor = cursor.plusDays(1)
            }
            return TrendGranularity.DAY to buckets
        } else if (days <= 180) {
            val buckets = mutableListOf<SceneTrendBucket>()
            var cursor = startLd
            var idx = 1
            while (!cursor.isAfter(endLd)) {
                val daysToSunday = 7 - cursor.dayOfWeek.value
                val weekEnd = minOf(cursor.plusDays(daysToSunday.toLong()), endLd)
                val startK = DateHelper.makeDateKey(cursor.year, cursor.monthValue, cursor.dayOfMonth)
                val endK = DateHelper.makeDateKey(weekEnd.year, weekEnd.monthValue, weekEnd.dayOfMonth)
                var exp = 0L
                var inc = 0L
                for (tx in ordinaryTxs) {
                    if (tx.dateKey in startK..endK) {
                        if (tx.type == TransactionType.EXPENSE) exp += tx.amount
                        else if (tx.type == TransactionType.INCOME) inc += tx.amount
                    }
                }
                buckets.add(
                    SceneTrendBucket(
                        id = idx++,
                        label = DateHelper.formatDotDate(startK),
                        rangeLabel = "${startK.replace("-", ".")}—${endK.replace("-", ".")}",
                        expenseCents = exp,
                        incomeCents = inc
                    )
                )
                cursor = weekEnd.plusDays(1)
            }
            return TrendGranularity.WEEK to buckets
        } else {
            val monthSpan = (endLd.year - startLd.year) * 12 + (endLd.monthValue - startLd.monthValue) + 1
            if (monthSpan <= 24) {
                val expMap = mutableMapOf<String, Long>()
                val incMap = mutableMapOf<String, Long>()
                for (tx in ordinaryTxs) {
                    val mk = tx.dateKey.take(7)
                    if (tx.type == TransactionType.EXPENSE) expMap[mk] = (expMap[mk] ?: 0L) + tx.amount
                    else if (tx.type == TransactionType.INCOME) incMap[mk] = (incMap[mk] ?: 0L) + tx.amount
                }
                val buckets = mutableListOf<SceneTrendBucket>()
                var y = startLd.year
                var m = startLd.monthValue
                var idx = 1
                while (y < endLd.year || (y == endLd.year && m <= endLd.monthValue)) {
                    val mk = DateHelper.monthKey(y, m)
                    buckets.add(
                        SceneTrendBucket(
                            id = idx++,
                            label = "${m}月",
                            rangeLabel = "${y}年${m}月",
                            expenseCents = expMap[mk] ?: 0L,
                            incomeCents = incMap[mk] ?: 0L
                        )
                    )
                    val (ny, nm) = DateHelper.shiftMonth(y, m, 1)
                    y = ny
                    m = nm
                }
                return TrendGranularity.MONTH to buckets
            } else {
                val expMap = mutableMapOf<Int, Long>()
                val incMap = mutableMapOf<Int, Long>()
                for (tx in ordinaryTxs) {
                    val y = DateHelper.yearMonth(tx.dateKey)?.first ?: 0
                    if (tx.type == TransactionType.EXPENSE) expMap[y] = (expMap[y] ?: 0L) + tx.amount
                    else if (tx.type == TransactionType.INCOME) incMap[y] = (incMap[y] ?: 0L) + tx.amount
                }
                val buckets = (startLd.year..endLd.year).mapIndexed { i, y ->
                    SceneTrendBucket(
                        id = i + 1,
                        label = "$y",
                        rangeLabel = "${y}年",
                        expenseCents = expMap[y] ?: 0L,
                        incomeCents = incMap[y] ?: 0L
                    )
                }
                return TrendGranularity.YEAR to buckets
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
                percentageRounded = InsightsCalculator.roundedPercentage(amount, totalCents),
                shareFraction = if (totalCents > 0L) amount.toFloat() / totalCents.toFloat() else 0f
            )
        }.sortedWith(compareByDescending<CategoryStatItem> { it.amountCents }.thenBy { it.sortOrder }.thenBy { it.id })
    }

    fun computeComparison(
        keyA: SceneGroupKey,
        keyB: SceneGroupKey,
        transactions: List<TransactionRecord>,
        scenesById: Map<String, LedgerScene>,
        categoriesById: Map<String, CategoryRecord>,
        timeRange: SceneTimeRange,
        todayDateKey: String
    ): SceneComparisonSummary {
        val detailA = computeSceneDetail(keyA, transactions, scenesById, categoriesById, timeRange, todayDateKey)
        val detailB = computeSceneDetail(keyB, transactions, scenesById, categoriesById, timeRange, todayDateKey)

        val mapA = detailA.expenseCategories.associateBy { it.id }
        val mapB = detailB.expenseCategories.associateBy { it.id }
        val allIds = mapA.keys + mapB.keys

        val rows = allIds.map { catId ->
            val cat = categoriesById[catId]
            SceneCategoryCompareRow(
                id = catId,
                name = cat?.name ?: mapA[catId]?.name ?: mapB[catId]?.name ?: "未知分类",
                icon = cat?.icon ?: mapA[catId]?.icon ?: mapB[catId]?.icon ?: "other",
                amountACents = mapA[catId]?.amountCents ?: 0L,
                amountBCents = mapB[catId]?.amountCents ?: 0L
            )
        }.sortedWith(compareByDescending<SceneCategoryCompareRow> { it.combinedCents }.thenBy { it.id })

        val objectiveText = if (detailA.expenseDaysCount > 0 && detailB.expenseDaysCount > 0) {
            val avgA = detailA.spendingDailyAverageCents
            val avgB = detailB.spendingDailyAverageCents
            when {
                avgA == avgB -> "${detailA.name}与${detailB.name}在有支出记录的日子里日均支出相同。"
                avgB > avgA -> {
                    val diff = AmountParser.formatFixedTwoDecimals(avgB - avgA, includeSign = false, includeCurrencySymbol = true)
                    "${detailB.name}有支出记录的日子里，平均每天比${detailA.name}多支出 $diff。"
                }
                else -> {
                    val diff = AmountParser.formatFixedTwoDecimals(avgA - avgB, includeSign = false, includeCurrencySymbol = true)
                    "${detailA.name}有支出记录的日子里，平均每天比${detailB.name}多支出 $diff。"
                }
            }
        } else null

        return SceneComparisonSummary(
            sceneA = detailA,
            sceneB = detailB,
            categoryRows = rows,
            objectiveSummaryText = objectiveText
        )
    }
}
