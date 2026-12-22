package date.shiverlight.balance.domain

enum class ReceiptType(val navTitle: String) {
    MONTHLY("月度小票"),
    YEARLY("年度小票"),
    SCENE("场景小票")
}

enum class ReceiptPrivacyMode(val label: String, val strictnessRank: Int) {
    EXPENSE_ONLY("仅支出", 1),
    FULL("完整", 0),
    RATIO_ONLY("比例", 2)
}

enum class ReceiptPaperStyle(
    val displayName: String,
    val codeLabel: String,
    val paperHex: Long,
    val textHex: Long,
    val secondaryTextHex: Long,
    val dividerHex: Long
) {
    ORIGINAL("原纸", "01 Original", 0xFFFFFDF7, 0xFF292824, 0xFF77736B, 0xFFAAA69D),
    VINTAGE("旧纸", "02 Vintage", 0xFFF1E6CF, 0xFF514331, 0xFF74634D, 0xFFAA987B),
    MOSS("苔纸", "03 Moss", 0xFFE6ECE1, 0xFF304839, 0xFF637363, 0xFFA2B09D)
}

enum class ReceiptExportBackground(val displayName: String) {
    WITH_BACKGROUND("带背景"),
    TRANSPARENT("纯小票")
}

enum class ReceiptInteractionState {
    IDLE, PRINTING, READY, TEARING, DETACHED
}

sealed interface ReceiptExportState {
    val isBusy: Boolean get() = this is Rendering || this is Saving || this is Sharing
    data object Idle : ReceiptExportState
    data object Rendering : ReceiptExportState
    data object Saving : ReceiptExportState
    data object Sharing : ReceiptExportState
    data class Failed(val message: String) : ReceiptExportState
}

data class ReceiptExportPlan(
    val targetWidthPx: Int,
    val scaleFactor: Float,
    val requiresPagination: Boolean,
    val pages: List<ReceiptDisplayModel>
)

object ReceiptExportPlanner {
    const val DEFAULT_TARGET_WIDTH_PX = 1440
    const val MIN_TARGET_WIDTH_PX = 720
    const val LOGICAL_PAPER_WIDTH_DP = 360f
    const val MAX_PIXEL_BUDGET = 24_000_000
    const val MAX_SINGLE_HEIGHT_PX = 12_000

    fun estimateHeightDp(model: ReceiptDisplayModel, hasBackground: Boolean): Float {
        var dp = 150f
        if (model.emptyStateMessage != null) {
            dp += 90f
        } else {
            if (model.breakdownRows.isNotEmpty()) {
                dp += 36f + model.breakdownRows.size * 27f
            }
            val totalRowsCount = listOfNotNull(model.totalExpenseText, model.totalIncomeText, model.balanceText).size
            if (totalRowsCount > 0) {
                dp += 24f + totalRowsCount * 24f
            }
            if (model.metaRows.isNotEmpty()) {
                dp += 24f + model.metaRows.size * 24f
            }
        }
        dp += 130f
        if (hasBackground) dp += 72f
        return dp
    }

    fun planExport(
        model: ReceiptDisplayModel,
        hasBackground: Boolean,
        maxPixelBudget: Int = MAX_PIXEL_BUDGET,
        maxSingleHeightPx: Int = MAX_SINGLE_HEIGHT_PX
    ): ReceiptExportPlan {
        val estHeightDp = estimateHeightDp(model, hasBackground)
        val fullHeightPx = kotlin.math.ceil(estHeightDp * (DEFAULT_TARGET_WIDTH_PX / LOGICAL_PAPER_WIDTH_DP)).toInt()
        if (DEFAULT_TARGET_WIDTH_PX * fullHeightPx <= maxPixelBudget && fullHeightPx <= maxSingleHeightPx) {
            return ReceiptExportPlan(
                targetWidthPx = DEFAULT_TARGET_WIDTH_PX,
                scaleFactor = DEFAULT_TARGET_WIDTH_PX / LOGICAL_PAPER_WIDTH_DP,
                requiresPagination = false,
                pages = listOf(model)
            )
        }

        val budgetWidth = kotlin.math.floor(
            kotlin.math.sqrt(maxPixelBudget.toDouble() * LOGICAL_PAPER_WIDTH_DP / estHeightDp.coerceAtLeast(1f))
        ).toInt()
        val heightCapWidth = kotlin.math.floor(
            maxSingleHeightPx.toDouble() * LOGICAL_PAPER_WIDTH_DP / estHeightDp.coerceAtLeast(1f)
        ).toInt()
        val candidateWidth = minOf(DEFAULT_TARGET_WIDTH_PX, budgetWidth, heightCapWidth)
        if (candidateWidth >= MIN_TARGET_WIDTH_PX) {
            val scaledWidth = (candidateWidth / 16) * 16
            val scaledHeightPx = kotlin.math.ceil(estHeightDp * (scaledWidth / LOGICAL_PAPER_WIDTH_DP)).toInt()
            if (scaledWidth >= MIN_TARGET_WIDTH_PX && scaledWidth * scaledHeightPx <= maxPixelBudget && scaledHeightPx <= maxSingleHeightPx) {
                return ReceiptExportPlan(
                    targetWidthPx = scaledWidth,
                    scaleFactor = scaledWidth / LOGICAL_PAPER_WIDTH_DP,
                    requiresPagination = false,
                    pages = listOf(model)
                )
            }
        }

        val pageWidth = 1080
        val scale = pageWidth / LOGICAL_PAPER_WIDTH_DP
        val maxPageHeightDp = minOf(maxSingleHeightPx / scale, (maxPixelBudget / pageWidth) / scale)
        val maxRowsPerPage = kotlin.math.floor((maxPageHeightDp - 380f) / 27f).toInt().coerceAtLeast(8)
        val pages = splitModel(model, maxRowsPerPage)
        return ReceiptExportPlan(
            targetWidthPx = pageWidth,
            scaleFactor = scale,
            requiresPagination = pages.size > 1,
            pages = pages
        )
    }

    fun splitModel(model: ReceiptDisplayModel, maxRowsPerPage: Int): List<ReceiptDisplayModel> {
        if (model.emptyStateMessage != null || model.breakdownRows.size <= maxRowsPerPage || maxRowsPerPage <= 0) {
            return listOf(model)
        }
        val chunks = model.breakdownRows.chunked(maxRowsPerPage)
        val totalPages = chunks.size
        return chunks.mapIndexed { pageIdx, rows ->
            val isFirst = pageIdx == 0
            val isLast = pageIdx == totalPages - 1
            val pageTag = "第 ${pageIdx + 1}/$totalPages 页"
            val mergedSubtitle = listOfNotNull(model.subtitle, pageTag).joinToString(" · ")
            ReceiptDisplayModel(
                receiptType = model.receiptType,
                title = model.title,
                subtitle = mergedSubtitle,
                dateRangeText = model.dateRangeText,
                spanNote = if (isFirst) model.spanNote else null,
                sceneLabel = if (isFirst) model.sceneLabel else null,
                breakdownHeader = model.breakdownHeader,
                breakdownRows = rows,
                totalExpenseText = if (isLast) model.totalExpenseText else null,
                totalIncomeText = if (isLast) model.totalIncomeText else null,
                balanceText = if (isLast) model.balanceText else null,
                isBalanceNegative = model.isBalanceNegative,
                metaRows = if (isLast) model.metaRows else emptyList(),
                barcodeBars = if (isLast) model.barcodeBars else emptyList(),
                receiptCode = "${model.receiptCode} (${pageIdx + 1}/$totalPages)",
                footerText = if (isLast) model.footerText else "CONTINUED ON NEXT PAGE",
                emptyStateMessage = null
            )
        }
    }
}

object ReceiptExportNaming {
    fun sanitizedFileName(snapshot: ReceiptSnapshot, pageIndex: Int? = null, totalPages: Int = 1): String {
        val base = when (snapshot.receiptType) {
            ReceiptType.MONTHLY -> "Balance_${snapshot.receiptCode.removePrefix("BL-").replace("-", "_")}"
            ReceiptType.YEARLY -> "Balance_${snapshot.receiptCode.removePrefix("BL-")}_Annual"
            ReceiptType.SCENE -> "Balance_Scene_${snapshot.receiptCode.removePrefix("BL-S-")}"
        }
        return if (pageIndex != null && totalPages > 1) {
            "${base}_p${pageIndex + 1}.png"
        } else {
            "$base.png"
        }
    }

    fun cacheKey(
        snapshot: ReceiptSnapshot,
        options: ReceiptPrivacyOptions,
        paperStyle: ReceiptPaperStyle,
        background: ReceiptExportBackground
    ): String {
        return "${snapshot.receiptType.name}_${snapshot.receiptCode}_${snapshot.dateRangeText}|${options.mode.name}|${options.hideSceneName}|${options.hideCustomCategoryNames}|${paperStyle.name}|${background.name}"
    }
}

data class ReceiptPrivacyOptions(
    val mode: ReceiptPrivacyMode = ReceiptPrivacyMode.EXPENSE_ONLY,
    val hideSceneName: Boolean = false,
    val hideCustomCategoryNames: Boolean = false
)

data class ReceiptCategoryItem(
    val id: String,
    val name: String,
    val isCustom: Boolean,
    val amountCents: Long,
    val count: Int,
    val percentageRounded: Int
)

data class ReceiptMonthlyItem(
    val id: Int,
    val shortName: String,
    val amountCents: Long,
    val percentageRounded: Int
)

data class ReceiptSnapshot(
    val receiptType: ReceiptType,
    val title: String,
    val subtitle: String?,
    val dateRangeText: String,
    val spanNote: String?,
    val sceneId: String?,
    val sceneName: String?,
    val totalExpenseCents: Long,
    val totalIncomeCents: Long,
    val balanceCents: Long,
    val transactionCount: Int,
    val expenseCount: Int,
    val incomeCount: Int,
    val expenseDayCount: Int,
    val averageLabel: String,
    val averageAmountCents: Long,
    val categoryBreakdown: List<ReceiptCategoryItem>,
    val monthlyBreakdown: List<ReceiptMonthlyItem>,
    val receiptCode: String,
    val footerText: String,
    val hasAnyOrdinaryRecords: Boolean
)

data class ReceiptDisplayRow(
    val id: String,
    val leftText: String,
    val rightText: String
)

data class ReceiptDisplayModel(
    val receiptType: ReceiptType,
    val title: String,
    val subtitle: String?,
    val dateRangeText: String,
    val spanNote: String?,
    val sceneLabel: String?,
    val breakdownHeader: String?,
    val breakdownRows: List<ReceiptDisplayRow>,
    val totalExpenseText: String?,
    val totalIncomeText: String?,
    val balanceText: String?,
    val isBalanceNegative: Boolean,
    val metaRows: List<ReceiptDisplayRow>,
    val barcodeBars: List<Float>,
    val receiptCode: String,
    val footerText: String,
    val emptyStateMessage: String?
)

object ReceiptSnapshotBuilder {
    private val englishMonthsFull = listOf(
        "", "JANUARY", "FEBRUARY", "MARCH", "APRIL", "MAY", "JUNE",
        "JULY", "AUGUST", "SEPTEMBER", "OCTOBER", "NOVEMBER", "DECEMBER"
    )
    private val englishMonthsShort = listOf(
        "", "JAN", "FEB", "MAR", "APR", "MAY", "JUN",
        "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"
    )

    fun fromMonthlySummary(
        summary: InsightsSummary,
        todayDateKey: String,
        sceneId: String?,
        sceneName: String?
    ): ReceiptSnapshot {
        val monthName = if (summary.month in 1..12) englishMonthsFull[summary.month] else ""
        val title = "$monthName ${summary.year}"

        val todayYm = DateHelper.yearMonth(todayDateKey) ?: (2026 to 1)
        val isCurrentMonth = summary.year == todayYm.first && summary.month == todayYm.second
        val totalDays = DateHelper.daysInMonth(summary.year, summary.month)
        val endDay = if (isCurrentMonth) minOf(DateHelper.dayOfMonth(todayDateKey) ?: totalDays, totalDays) else totalDays
        val startStr = String.format("%04d.%02d.01", summary.year, summary.month)
        val endStr = String.format("%02d.%02d", summary.month, endDay)
        val dateRange = if (isCurrentMonth) "$startStr — $endStr (截至今日)" else "$startStr — $endStr"

        val categories = adjustPercentages(
            summary.expenseCategories.map { item ->
                ReceiptCategoryItem(
                    id = item.id,
                    name = item.name,
                    isCustom = item.id.startsWith("cat_custom_"),
                    amountCents = item.amountCents,
                    count = item.count,
                    percentageRounded = item.percentageRounded
                )
            },
            summary.expenseCents
        )

        return ReceiptSnapshot(
            receiptType = ReceiptType.MONTHLY,
            title = title,
            subtitle = null,
            dateRangeText = dateRange,
            spanNote = null,
            sceneId = sceneId,
            sceneName = sceneName,
            totalExpenseCents = summary.expenseCents,
            totalIncomeCents = summary.incomeCents,
            balanceCents = summary.balanceCents,
            transactionCount = summary.totalRecordCount,
            expenseCount = summary.digest.expenseCount,
            incomeCount = summary.incomeCategories.sumOf { it.count },
            expenseDayCount = summary.digest.expenseDaysCount,
            averageLabel = "日均支出",
            averageAmountCents = summary.averagePeriodExpenseCents,
            categoryBreakdown = categories,
            monthlyBreakdown = emptyList(),
            receiptCode = String.format("BL-%04d-%02d", summary.year, summary.month),
            footerText = "THANK YOU FOR LIVING.",
            hasAnyOrdinaryRecords = summary.expenseCents > 0L || summary.incomeCents > 0L ||
                summary.digest.expenseCount > 0 || summary.incomeCategories.isNotEmpty()
        )
    }

    fun fromYearlySummary(
        summary: InsightsSummary,
        todayDateKey: String,
        sceneId: String?,
        sceneName: String?
    ): ReceiptSnapshot {
        val todayYm = DateHelper.yearMonth(todayDateKey) ?: (2026 to 1)
        val isCurrentYear = summary.year == todayYm.first
        val endStr = if (isCurrentYear) {
            String.format("%02d.%02d (截至今日)", todayYm.second, DateHelper.dayOfMonth(todayDateKey) ?: 1)
        } else {
            "12.31"
        }
        val dateRange = String.format("%04d.01.01 — %s", summary.year, endStr)

        val validMonths = summary.trendPoints.filter { !it.isFuture }
        val rawMonths = validMonths.map { pt ->
            ReceiptMonthlyItem(
                id = pt.id,
                shortName = if (pt.id in 1..12) englishMonthsShort[pt.id] else pt.id.toString(),
                amountCents = pt.expenseCents,
                percentageRounded = InsightsCalculator.roundedPercentage(pt.expenseCents, summary.expenseCents)
            )
        }
        val adjustedMonths = adjustMonthPercentages(rawMonths, summary.expenseCents)

        val allCats = summary.expenseCategories
        val top5 = allCats.take(5)
        val rest = allCats.drop(5)
        val merged = top5.map { item ->
            ReceiptCategoryItem(
                id = item.id,
                name = item.name,
                isCustom = item.id.startsWith("cat_custom_"),
                amountCents = item.amountCents,
                count = item.count,
                percentageRounded = item.percentageRounded
            )
        }.toMutableList()

        if (rest.isNotEmpty()) {
            val restAmount = rest.sumOf { it.amountCents }
            val restCount = rest.sumOf { it.count }
            merged.add(
                ReceiptCategoryItem(
                    id = "__other_merged__",
                    name = "其他分类",
                    isCustom = false,
                    amountCents = restAmount,
                    count = restCount,
                    percentageRounded = InsightsCalculator.roundedPercentage(restAmount, summary.expenseCents)
                )
            )
        }

        return ReceiptSnapshot(
            receiptType = ReceiptType.YEARLY,
            title = summary.year.toString(),
            subtitle = "ANNUAL RECEIPT",
            dateRangeText = dateRange,
            spanNote = null,
            sceneId = sceneId,
            sceneName = sceneName,
            totalExpenseCents = summary.expenseCents,
            totalIncomeCents = summary.incomeCents,
            balanceCents = summary.balanceCents,
            transactionCount = summary.totalRecordCount,
            expenseCount = summary.digest.expenseCount,
            incomeCount = summary.incomeCategories.sumOf { it.count },
            expenseDayCount = summary.digest.expenseDaysCount,
            averageLabel = "月均支出",
            averageAmountCents = summary.averagePeriodExpenseCents,
            categoryBreakdown = adjustPercentages(merged, summary.expenseCents),
            monthlyBreakdown = adjustedMonths,
            receiptCode = "BL-${summary.year}",
            footerText = "A YEAR OF LITTLE THINGS.",
            hasAnyOrdinaryRecords = summary.expenseCents > 0L || summary.incomeCents > 0L ||
                summary.digest.expenseCount > 0 || summary.incomeCategories.isNotEmpty()
        )
    }

    fun fromSceneDetail(
        detail: SceneDetailSummary,
        timeRange: SceneTimeRange,
        todayDateKey: String
    ): ReceiptSnapshot {
        val dateRange: String
        val spanNote: String?
        if (timeRange is SceneTimeRange.AllTime) {
            if (detail.firstDateKey != null && detail.lastDateKey != null) {
                dateRange = "${detail.firstDateKey.replace("-", ".")} — ${detail.lastDateKey.replace("-", ".")}"
                spanNote = "记录跨度 ${detail.recordSpanDays} 天"
            } else {
                dateRange = timeRange.displayLabel
                spanNote = null
            }
        } else {
            dateRange = timeRange.displayLabel
            spanNote = if (detail.firstDateKey != null && detail.lastDateKey != null) {
                "记录跨度 ${detail.firstDateKey.replace("-", ".")} — ${detail.lastDateKey.replace("-", ".")}"
            } else null
        }

        val categories = adjustPercentages(
            detail.expenseCategories.map { item ->
                ReceiptCategoryItem(
                    id = item.id,
                    name = item.name,
                    isCustom = item.id.startsWith("cat_custom_"),
                    amountCents = item.amountCents,
                    count = item.count,
                    percentageRounded = item.percentageRounded
                )
            },
            detail.expenseCents
        )

        val compactDate = (detail.lastDateKey ?: todayDateKey).replace("-", "")
        return ReceiptSnapshot(
            receiptType = ReceiptType.SCENE,
            title = detail.name,
            subtitle = if (detail.archived) "ARCHIVED SCENE" else "SCENE RECEIPT",
            dateRangeText = dateRange,
            spanNote = spanNote,
            sceneId = detail.key.stableKey,
            sceneName = detail.name,
            totalExpenseCents = detail.expenseCents,
            totalIncomeCents = detail.incomeCents,
            balanceCents = detail.balanceCents,
            transactionCount = detail.expenseCount + detail.incomeCount,
            expenseCount = detail.expenseCount,
            incomeCount = detail.incomeCount,
            expenseDayCount = detail.expenseDaysCount,
            averageLabel = "消费日均支出",
            averageAmountCents = detail.spendingDailyAverageCents,
            categoryBreakdown = categories,
            monthlyBreakdown = emptyList(),
            receiptCode = "BL-S-$compactDate",
            footerText = "A LITTLE TIME ELSEWHERE.",
            hasAnyOrdinaryRecords = detail.expenseCents > 0L || detail.incomeCents > 0L ||
                detail.expenseCount > 0 || detail.incomeCount > 0
        )
    }

    private fun adjustPercentages(items: List<ReceiptCategoryItem>, totalCents: Long): List<ReceiptCategoryItem> {
        if (totalCents <= 0L || items.isEmpty()) return items
        val diff = 100 - items.sumOf { it.percentageRounded }
        if (diff == 0) return items
        val copy = items.toMutableList()
        copy[0] = copy[0].copy(percentageRounded = maxOf(0, copy[0].percentageRounded + diff))
        return copy
    }

    private fun adjustMonthPercentages(items: List<ReceiptMonthlyItem>, totalCents: Long): List<ReceiptMonthlyItem> {
        if (totalCents <= 0L || items.isEmpty()) return items
        val diff = 100 - items.sumOf { it.percentageRounded }
        if (diff == 0) return items
        val maxIdx = items.indices.maxByOrNull { items[it].amountCents } ?: return items
        val copy = items.toMutableList()
        copy[maxIdx] = copy[maxIdx].copy(percentageRounded = maxOf(0, copy[maxIdx].percentageRounded + diff))
        return copy
    }
}

object ReceiptDisplayModelBuilder {
    fun build(snapshot: ReceiptSnapshot, options: ReceiptPrivacyOptions): ReceiptDisplayModel {
        val resolvedTitle = if (snapshot.receiptType == ReceiptType.SCENE && options.hideSceneName) {
            "生活场景"
        } else {
            snapshot.title
        }

        val resolvedSceneLabel = if (snapshot.receiptType != ReceiptType.SCENE && !options.hideSceneName && !snapshot.sceneName.isNullOrEmpty()) {
            "场景：${snapshot.sceneName}"
        } else null

        val emptyMsg = when {
            !snapshot.hasAnyOrdinaryRecords -> "这段时间，还没有记录。"
            snapshot.totalExpenseCents == 0L && snapshot.totalIncomeCents > 0L -> when (options.mode) {
                ReceiptPrivacyMode.EXPENSE_ONLY -> "当前周期暂无支出记录，可切换完整模式查看收入。"
                ReceiptPrivacyMode.RATIO_ONLY -> "当前周期暂无支出记录，无法生成支出比例。"
                ReceiptPrivacyMode.FULL -> null
            }
            else -> null
        }

        var customIdx = 1
        fun displayCatName(item: ReceiptCategoryItem): String {
            return if (options.hideCustomCategoryNames && item.isCustom) {
                String.format("分类 %02d", customIdx++)
            } else {
                item.name
            }
        }

        val breakdownHeader: String?
        val breakdownRows: List<ReceiptDisplayRow>
        if (snapshot.receiptType == ReceiptType.YEARLY) {
            val rows = mutableListOf<ReceiptDisplayRow>()
            snapshot.monthlyBreakdown.forEach { m ->
                val right = if (options.mode == ReceiptPrivacyMode.RATIO_ONLY) {
                    "${m.percentageRounded}%"
                } else {
                    AmountParser.formatFixedTwoDecimals(m.amountCents, includeSign = false, includeCurrencySymbol = false)
                }
                rows.add(ReceiptDisplayRow("m_${m.id}", m.shortName, right))
            }
            snapshot.categoryBreakdown.forEach { cat ->
                val name = displayCatName(cat)
                val right = if (options.mode == ReceiptPrivacyMode.RATIO_ONLY) {
                    "${cat.percentageRounded}%"
                } else {
                    "${AmountParser.formatFixedTwoDecimals(cat.amountCents, includeSign = false, includeCurrencySymbol = false)} (${cat.percentageRounded}%)"
                }
                rows.add(ReceiptDisplayRow("c_${cat.id}", name, right))
            }
            breakdownHeader = if (rows.isEmpty()) null else "月份与主要分类"
            breakdownRows = rows
        } else {
            breakdownHeader = null
            breakdownRows = snapshot.categoryBreakdown.map { cat ->
                val name = displayCatName(cat)
                val right = if (options.mode == ReceiptPrivacyMode.RATIO_ONLY) {
                    "${cat.percentageRounded}%"
                } else {
                    AmountParser.formatFixedTwoDecimals(cat.amountCents, includeSign = false, includeCurrencySymbol = false)
                }
                ReceiptDisplayRow(cat.id, name, right)
            }
        }

        val totalExpenseText: String?
        val totalIncomeText: String?
        val balanceText: String?
        val metaRows = mutableListOf<ReceiptDisplayRow>()

        when (options.mode) {
            ReceiptPrivacyMode.FULL -> {
                totalExpenseText = AmountParser.formatFixedTwoDecimals(snapshot.totalExpenseCents, includeSign = false, includeCurrencySymbol = true)
                totalIncomeText = AmountParser.formatFixedTwoDecimals(snapshot.totalIncomeCents, includeSign = false, includeCurrencySymbol = true)
                balanceText = AmountParser.formatFixedTwoDecimals(snapshot.balanceCents, includeSign = true, includeCurrencySymbol = true)
                metaRows.add(ReceiptDisplayRow("count", "记录笔数", "${snapshot.transactionCount}"))
                metaRows.add(ReceiptDisplayRow("avg", snapshot.averageLabel, AmountParser.formatFixedTwoDecimals(snapshot.averageAmountCents, includeSign = false, includeCurrencySymbol = false)))
                metaRows.add(ReceiptDisplayRow("days", "有支出天数", "${snapshot.expenseDayCount}"))
            }
            ReceiptPrivacyMode.EXPENSE_ONLY -> {
                totalExpenseText = AmountParser.formatFixedTwoDecimals(snapshot.totalExpenseCents, includeSign = false, includeCurrencySymbol = true)
                totalIncomeText = null
                balanceText = null
                metaRows.add(ReceiptDisplayRow("exp_count", "支出笔数", "${snapshot.expenseCount}"))
                metaRows.add(ReceiptDisplayRow("avg", snapshot.averageLabel, AmountParser.formatFixedTwoDecimals(snapshot.averageAmountCents, includeSign = false, includeCurrencySymbol = false)))
                metaRows.add(ReceiptDisplayRow("days", "有支出天数", "${snapshot.expenseDayCount}"))
            }
            ReceiptPrivacyMode.RATIO_ONLY -> {
                totalExpenseText = null
                totalIncomeText = null
                balanceText = null
                metaRows.add(ReceiptDisplayRow("exp_count", "支出笔数", "${snapshot.expenseCount}"))
                metaRows.add(ReceiptDisplayRow("days", "有支出天数", "${snapshot.expenseDayCount}"))
            }
        }

        return ReceiptDisplayModel(
            receiptType = snapshot.receiptType,
            title = resolvedTitle,
            subtitle = snapshot.subtitle,
            dateRangeText = snapshot.dateRangeText,
            spanNote = snapshot.spanNote,
            sceneLabel = resolvedSceneLabel,
            breakdownHeader = breakdownHeader,
            breakdownRows = breakdownRows,
            totalExpenseText = totalExpenseText,
            totalIncomeText = totalIncomeText,
            balanceText = balanceText,
            isBalanceNegative = snapshot.balanceCents < 0L,
            metaRows = metaRows,
            barcodeBars = generateDecorativeBarcode("${snapshot.receiptCode}-${snapshot.expenseCount}-${snapshot.categoryBreakdown.count()}"),
            receiptCode = snapshot.receiptCode,
            footerText = snapshot.footerText,
            emptyStateMessage = emptyMsg
        )
    }

    fun generateDecorativeBarcode(seed: String): List<Float> {
        var hash = 5381L
        for (byte in seed.toByteArray(Charsets.UTF_8)) {
            hash = ((hash shl 5) + hash) + (byte.toLong() and 0xFFL)
        }
        val bars = mutableListOf<Float>()
        for (i in 0 until 36) {
            val bit = ((hash ushr (i % 32)) and 0x3L).toInt()
            val w = when (bit) {
                0 -> 1.0f
                1 -> 2.0f
                2 -> 3.0f
                else -> 1.5f
            }
            bars.add(w)
            hash = hash * 6364136223846793005L + 1442695040888963407L
        }
        return bars
    }
}
