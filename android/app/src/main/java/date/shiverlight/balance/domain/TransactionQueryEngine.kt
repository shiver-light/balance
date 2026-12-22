package date.shiverlight.balance.domain

import java.util.Calendar

sealed interface SearchTimeRange {
    val displayLabel: String

    data object All : SearchTimeRange { override val displayLabel = "全部时间" }
    data object Today : SearchTimeRange { override val displayLabel = "今天" }
    data object ThisWeek : SearchTimeRange { override val displayLabel = "本周" }
    data object ThisMonth : SearchTimeRange { override val displayLabel = "本月" }
    data object LastMonth : SearchTimeRange { override val displayLabel = "上月" }
    data object ThisYear : SearchTimeRange { override val displayLabel = "本年" }
    data object LastYear : SearchTimeRange { override val displayLabel = "上年" }
    data class Custom(val startDateKey: String, val endDateKey: String) : SearchTimeRange {
        override val displayLabel: String
            get() = "${startDateKey.replace("-", ".")}–${endDateKey.replace("-", ".")}"
    }

    fun dateBounds(todayDateKey: String): Pair<String, String>? {
        return when (this) {
            All -> null
            Today -> todayDateKey to todayDateKey
            ThisWeek -> {
                val parts = todayDateKey.split("-").mapNotNull { it.toIntOrNull() }
                if (parts.size != 3) null else {
                    val cal = Calendar.getInstance().apply {
                        firstDayOfWeek = Calendar.MONDAY
                        set(parts[0], parts[1] - 1, parts[2], 12, 0, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    val dow = cal.get(Calendar.DAY_OF_WEEK)
                    val daysFromMonday = (dow - Calendar.MONDAY + 7) % 7
                    cal.add(Calendar.DAY_OF_MONTH, -daysFromMonday)
                    val startKey = DateHelper.dateKey(cal.timeInMillis)
                    cal.add(Calendar.DAY_OF_MONTH, 6)
                    val endKey = DateHelper.dateKey(cal.timeInMillis)
                    startKey to endKey
                }
            }
            ThisMonth -> {
                val ym = DateHelper.yearMonth(todayDateKey) ?: return null
                val m = "%04d-%02d".format(ym.first, ym.second)
                val last = DateHelper.daysInMonth(ym.first, ym.second)
                "$m-01" to "$m-%02d".format(last)
            }
            LastMonth -> {
                val ym = DateHelper.yearMonth(todayDateKey) ?: return null
                val prev = DateHelper.shiftMonth(ym.first, ym.second, -1)
                val m = "%04d-%02d".format(prev.first, prev.second)
                val last = DateHelper.daysInMonth(prev.first, prev.second)
                "$m-01" to "$m-%02d".format(last)
            }
            ThisYear -> {
                val ym = DateHelper.yearMonth(todayDateKey) ?: return null
                val y = "%04d".format(ym.first)
                "$y-01-01" to "$y-12-31"
            }
            LastYear -> {
                val ym = DateHelper.yearMonth(todayDateKey) ?: return null
                val y = "%04d".format(ym.first - 1)
                "$y-01-01" to "$y-12-31"
            }
            is Custom -> minOf(startDateKey, endDateKey) to maxOf(startDateKey, endDateKey)
        }
    }
}

enum class SearchTypeFilter(val label: String) {
    ALL("全部"),
    EXPENSE("支出"),
    INCOME("收入"),
    REIMBURSEMENT_RELATED("报销相关")
}

enum class SearchRemarkFilter(val label: String) {
    ALL("全部"),
    WITH_REMARK("有备注"),
    WITHOUT_REMARK("无备注")
}

enum class SearchSortOrder(val label: String) {
    DATE_DESC("时间从新到旧"),
    DATE_ASC("时间从旧到新"),
    AMOUNT_DESC("金额从高到低"),
    AMOUNT_ASC("金额从低到高");

    val isDateGrouped: Boolean get() = this == DATE_DESC || this == DATE_ASC
}

data class TransactionQuery(
    val keyword: String = "",
    val timeRange: SearchTimeRange = SearchTimeRange.All,
    val typeFilter: SearchTypeFilter = SearchTypeFilter.ALL,
    val categoryIds: Set<String> = emptySet(),
    val sceneIds: Set<String> = emptySet(),
    val includeUnassignedScene: Boolean = false,
    val minAmountCents: Long? = null,
    val maxAmountCents: Long? = null,
    val remarkFilter: SearchRemarkFilter = SearchRemarkFilter.ALL,
    val sortOrder: SearchSortOrder = SearchSortOrder.DATE_DESC
) {
    val keywordTokens: List<String>
        get() = keyword.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.map { it.lowercase() }

    val isEmpty: Boolean
        get() = keywordTokens.isEmpty() &&
            timeRange == SearchTimeRange.All &&
            typeFilter == SearchTypeFilter.ALL &&
            categoryIds.isEmpty() &&
            sceneIds.isEmpty() &&
            !includeUnassignedScene &&
            minAmountCents == null &&
            maxAmountCents == null &&
            remarkFilter == SearchRemarkFilter.ALL

    val hasAmountRangeError: Boolean
        get() = minAmountCents != null && maxAmountCents != null && minAmountCents > maxAmountCents
}

data class SearchResultSummary(
    val totalCount: Int,
    val expenseCents: Long,
    val incomeCents: Long,
    val balanceCents: Long,
    val reimbursementCents: Long,
    val reimbursementRecordCents: Long
)

data class SearchDayGroup(
    val dateKey: String,
    val transactions: List<TransactionRecord>,
    val expenseCents: Long,
    val incomeCents: Long
)

data class TransactionQueryResult(
    val matchedTransactions: List<TransactionRecord>,
    val summary: SearchResultSummary,
    val dayGroups: List<SearchDayGroup>
)

object TransactionQueryEngine {
    fun parseExactAmountToken(token: String): Long? {
        val cleaned = token
            .replace("¥", "")
            .replace("￥", "")
            .replace(",", "")
            .trim()
        if (cleaned.isEmpty()) return null
        if (!cleaned.all { it in '0'..'9' || it == '.' }) return null
        return try {
            AmountParser.parseCents(cleaned)
        } catch (_: Exception) {
            null
        }
    }

    fun execute(
        query: TransactionQuery,
        transactions: List<TransactionRecord>,
        categoriesById: Map<String, CategoryRecord>,
        scenesById: Map<String, LedgerScene>,
        todayDateKey: String
    ): TransactionQueryResult {
        if (query.hasAmountRangeError) {
            return TransactionQueryResult(
                matchedTransactions = emptyList(),
                summary = SearchResultSummary(0, 0L, 0L, 0L, 0L, 0L),
                dayGroups = emptyList()
            )
        }

        val bounds = query.timeRange.dateBounds(todayDateKey)
        val tokens = query.keywordTokens
        val parsedTokenAmounts = tokens.map { it to parseExactAmountToken(it) }
        val hasSceneFilter = query.sceneIds.isNotEmpty() || query.includeUnassignedScene

        val matched = ArrayList<TransactionRecord>(minOf(transactions.size, 256))
        var expenseTotal = 0L
        var incomeTotal = 0L
        var reimbTotal = 0L
        var reimbRecordTotal = 0L

        for (tx in transactions) {
            if (bounds != null && (tx.dateKey < bounds.first || tx.dateKey > bounds.second)) continue

            when (query.typeFilter) {
                SearchTypeFilter.ALL -> Unit
                SearchTypeFilter.EXPENSE -> if (tx.type != TransactionType.EXPENSE) continue
                SearchTypeFilter.INCOME -> if (tx.type != TransactionType.INCOME) continue
                SearchTypeFilter.REIMBURSEMENT_RELATED ->
                    if (tx.type != TransactionType.REIMBURSEMENT && tx.type != TransactionType.REIMBURSEMENT_RECORD) continue
            }

            if (query.categoryIds.isNotEmpty() && tx.categoryId !in query.categoryIds) continue

            if (hasSceneFilter) {
                val sid = tx.sceneId
                val isUnassigned = sid.isNullOrEmpty()
                val matchesUnassigned = query.includeUnassignedScene && isUnassigned
                val matchesScene = !isUnassigned && sid in query.sceneIds
                if (!matchesUnassigned && !matchesScene) continue
            }

            if (query.minAmountCents != null && tx.amount < query.minAmountCents) continue
            if (query.maxAmountCents != null && tx.amount > query.maxAmountCents) continue

            val trimmedRemark = tx.remark?.trim() ?: ""
            when (query.remarkFilter) {
                SearchRemarkFilter.ALL -> Unit
                SearchRemarkFilter.WITH_REMARK -> if (trimmedRemark.isEmpty()) continue
                SearchRemarkFilter.WITHOUT_REMARK -> if (trimmedRemark.isNotEmpty()) continue
            }

            if (parsedTokenAmounts.isNotEmpty()) {
                val remarkLower = (tx.remark ?: "").lowercase()
                val catLower = (categoriesById[tx.categoryId]?.name ?: "").lowercase()
                val sceneLower = (tx.sceneId?.let { scenesById[it]?.name } ?: "").lowercase()

                var allMatch = true
                for ((token, exactCents) in parsedTokenAmounts) {
                    val textMatch = remarkLower.contains(token) || catLower.contains(token) || sceneLower.contains(token)
                    val amountMatch = exactCents != null && tx.amount == exactCents
                    if (!textMatch && !amountMatch) {
                        allMatch = false
                        break
                    }
                }
                if (!allMatch) continue
            }

            matched.add(tx)
            when (tx.type) {
                TransactionType.EXPENSE -> expenseTotal += tx.amount
                TransactionType.INCOME -> incomeTotal += tx.amount
                TransactionType.REIMBURSEMENT -> reimbTotal += tx.amount
                TransactionType.REIMBURSEMENT_RECORD -> reimbRecordTotal += tx.amount
                TransactionType.TRANSFER -> Unit
            }
        }

        matched.sortWith { a, b ->
            when (query.sortOrder) {
                SearchSortOrder.DATE_DESC -> {
                    val dk = b.dateKey.compareTo(a.dateKey)
                    if (dk != 0) dk else {
                        val ms = b.dateEpochMillis.compareTo(a.dateEpochMillis)
                        if (ms != 0) ms else a.id.compareTo(b.id)
                    }
                }
                SearchSortOrder.DATE_ASC -> {
                    val dk = a.dateKey.compareTo(b.dateKey)
                    if (dk != 0) dk else {
                        val ms = a.dateEpochMillis.compareTo(b.dateEpochMillis)
                        if (ms != 0) ms else a.id.compareTo(b.id)
                    }
                }
                SearchSortOrder.AMOUNT_DESC -> {
                    val am = b.amount.compareTo(a.amount)
                    if (am != 0) am else {
                        val ms = b.dateEpochMillis.compareTo(a.dateEpochMillis)
                        if (ms != 0) ms else a.id.compareTo(b.id)
                    }
                }
                SearchSortOrder.AMOUNT_ASC -> {
                    val am = a.amount.compareTo(b.amount)
                    if (am != 0) am else {
                        val ms = b.dateEpochMillis.compareTo(a.dateEpochMillis)
                        if (ms != 0) ms else a.id.compareTo(b.id)
                    }
                }
            }
        }

        val dayGroups = mutableListOf<SearchDayGroup>()
        if (query.sortOrder.isDateGrouped) {
            var currentKey: String? = null
            var currentList = mutableListOf<TransactionRecord>()
            var dayExp = 0L
            var dayInc = 0L

            fun flush() {
                val key = currentKey
                if (key != null && currentList.isNotEmpty()) {
                    dayGroups.add(SearchDayGroup(key, currentList, dayExp, dayInc))
                }
            }

            for (tx in matched) {
                if (tx.dateKey != currentKey) {
                    flush()
                    currentKey = tx.dateKey
                    currentList = mutableListOf()
                    dayExp = 0L
                    dayInc = 0L
                }
                currentList.add(tx)
                if (tx.type == TransactionType.EXPENSE) dayExp += tx.amount
                if (tx.type == TransactionType.INCOME) dayInc += tx.amount
            }
            flush()
        }

        return TransactionQueryResult(
            matchedTransactions = matched,
            summary = SearchResultSummary(
                totalCount = matched.size,
                expenseCents = expenseTotal,
                incomeCents = incomeTotal,
                balanceCents = incomeTotal - expenseTotal,
                reimbursementCents = reimbTotal,
                reimbursementRecordCents = reimbRecordTotal
            ),
            dayGroups = dayGroups
        )
    }
}

sealed interface BatchUndoKind {
    val bannerText: String
    data class CategoryChange(val previous: List<TransactionRecord>, val targetCategoryId: String) : BatchUndoKind {
        override val bannerText get() = "已修改 ${previous.size} 笔账单分类"
    }
    data class SceneChange(val previous: List<TransactionRecord>, val targetSceneId: String?) : BatchUndoKind {
        override val bannerText get() = "已修改 ${previous.size} 笔账单场景"
    }
    data class Delete(val deleted: List<TransactionRecord>) : BatchUndoKind {
        override val bannerText get() = "已删除 ${deleted.size} 笔账单"
    }
}
