package date.shiverlight.balance.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import date.shiverlight.balance.designsystem.CategoryIcon
import date.shiverlight.balance.designsystem.DesignTokens
import date.shiverlight.balance.designsystem.ReceiptDashedDivider
import date.shiverlight.balance.domain.AmountParser
import date.shiverlight.balance.domain.CategoryDetailSummary
import date.shiverlight.balance.domain.DateHelper
import date.shiverlight.balance.domain.InsightsPeriodMode
import date.shiverlight.balance.domain.InsightsSummary
import date.shiverlight.balance.domain.ReceiptPrivacyMode
import date.shiverlight.balance.domain.ReceiptSnapshot
import date.shiverlight.balance.domain.ReceiptSnapshotBuilder
import date.shiverlight.balance.domain.SceneComparisonSummary
import date.shiverlight.balance.domain.SceneDetailSummary
import date.shiverlight.balance.domain.SceneFilter
import date.shiverlight.balance.domain.SceneGroupKey
import date.shiverlight.balance.domain.SceneMetricMode
import date.shiverlight.balance.domain.SceneTimeRange
import date.shiverlight.balance.domain.TransactionRecord
import date.shiverlight.balance.domain.TransactionType
import date.shiverlight.balance.domain.TrendMetricMode
import date.shiverlight.balance.domain.TrendPoint
import kotlin.math.abs
import kotlin.math.max

@Composable
fun InsightsScreen(
    state: LedgerUiState,
    onSetPeriodMode: (InsightsPeriodMode) -> Unit,
    onShiftPeriod: (Int) -> Unit,
    onJumpToPeriod: (Int, Int) -> Unit,
    onReturnToToday: () -> Unit,
    onSetSceneFilter: (SceneFilter) -> Unit,
    onJumpToLedgerDate: (String) -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onSetSceneTimeRange: (SceneTimeRange) -> Unit,
    onSetSceneMetricMode: (SceneMetricMode) -> Unit,
    onToggleSceneIncludeArchived: () -> Unit,
    onCreateScene: suspend (String) -> date.shiverlight.balance.domain.LedgerScene,
    onOpenSceneManagement: () -> Unit,
    onPaperStyleChange: (date.shiverlight.balance.domain.ReceiptPaperStyle) -> Unit,
    getCategoryDetail: (String, TransactionType) -> CategoryDetailSummary,
    getSceneDetail: (SceneGroupKey, SceneTimeRange) -> SceneDetailSummary,
    getSceneCategoryDetail: (SceneGroupKey, String, TransactionType, SceneTimeRange) -> CategoryDetailSummary,
    getSceneComparison: (SceneGroupKey, SceneGroupKey, SceneTimeRange) -> SceneComparisonSummary,
    modifier: Modifier = Modifier
) {
    val summary = state.insightsSummary ?: return
    var trendMetric by remember { mutableStateOf(TrendMetricMode.expense) }
    var categoryTabType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var showAllCategories by remember { mutableStateOf(false) }
    var selectedChartId by remember { mutableStateOf<Int?>(null) }
    var showPeriodPicker by remember { mutableStateOf(false) }
    var showSceneFilterSheet by remember { mutableStateOf(false) }
    var detailCategoryRoute by remember { mutableStateOf<Pair<String, TransactionType>?>(null) }
    var sceneDetailRoute by remember { mutableStateOf<SceneGroupKey?>(null) }
    var showSceneCompare by remember { mutableStateOf(false) }
    var receiptSnapshot by remember { mutableStateOf<ReceiptSnapshot?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(DesignTokens.Colors.background),
        contentPadding = PaddingValues(top = DesignTokens.Spacing.xs, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.lg)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Spacing.lg),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = "统计", style = DesignTokens.Typography.brandTitle)
                    Text(text = "I N S I G H T S", style = DesignTokens.Typography.brandSubtitle)
                }
                Spacer(modifier = Modifier.weight(1f))
                if (state.insightsPeriodMode != InsightsPeriodMode.scene) {
                    IconButton(onClick = { showSceneFilterSheet = true }) {
                        Icon(
                            imageVector = Icons.Outlined.FilterList,
                            contentDescription = "按场景筛选统计",
                            tint = if (state.insightsSceneFilter == SceneFilter.All) {
                                DesignTokens.Colors.primaryText
                            } else {
                                DesignTokens.Colors.accent
                            }
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                InsightsPeriodMode.entries.forEach { mode ->
                    val isSelected = state.insightsPeriodMode == mode
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable {
                                onSetPeriodMode(mode)
                                selectedChartId = null
                                showAllCategories = false
                            }
                            .padding(horizontal = 24.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                            color = if (isSelected) DesignTokens.Colors.primaryText else DesignTokens.Colors.secondaryText
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(24.dp)
                                .height(1.5.dp)
                                .background(if (isSelected) DesignTokens.Colors.primaryText else Color.Transparent)
                        )
                    }
                }
            }
        }

        if (state.insightsPeriodMode == InsightsPeriodMode.scene) {
            item {
                SceneInsightsListSection(
                    state = state,
                    onSetTimeRange = onSetSceneTimeRange,
                    onSetMetric = onSetSceneMetricMode,
                    onToggleIncludeArchived = onToggleSceneIncludeArchived,
                    onCreateScene = onCreateScene,
                    onOpenDetail = { sceneDetailRoute = it },
                    onOpenCompare = { showSceneCompare = true }
                )
            }
        } else {
            item {
                Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Spacing.lg)
            ) {
                state.insightsSceneFilterDisplayName?.let { name ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .widthIn(max = 104.dp)
                            .border(0.75.dp, DesignTokens.Colors.accent.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                            .clickable { onSetSceneFilter(SceneFilter.All) }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = name,
                            fontSize = 11.sp,
                            color = DesignTokens.Colors.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("×", fontSize = 11.sp, color = DesignTokens.Colors.accent)
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onShiftPeriod(-1); selectedChartId = null }) {
                        Icon(Icons.Outlined.ChevronLeft, contentDescription = "上一周期", tint = DesignTokens.Colors.secondaryText)
                    }
                    val title = if (state.insightsPeriodMode == InsightsPeriodMode.monthly) {
                        "${state.insightsYear}年${state.insightsMonth}月"
                    } else {
                        "${state.insightsYear}年"
                    }
                    Text(
                        text = title,
                        style = DesignTokens.Typography.sectionTitle,
                        modifier = Modifier
                            .clickable { showPeriodPicker = true }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                    IconButton(onClick = { onShiftPeriod(1); selectedChartId = null }) {
                        Icon(Icons.Outlined.ChevronRight, contentDescription = "下一周期", tint = DesignTokens.Colors.secondaryText)
                    }
                }

                if (!state.isInsightsShowingCurrentPeriod) {
                    Text(
                        text = "今",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = DesignTokens.Colors.accent,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .clickable { onReturnToToday(); selectedChartId = null }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        item {
            InsightsOverviewSection(summary)
        }

        item {
            TrendChartSection(
                summary = summary,
                metric = trendMetric,
                selectedId = selectedChartId,
                onSelectMetric = { trendMetric = it },
                onSelectPoint = { selectedChartId = it },
                onJumpToLedgerDate = onJumpToLedgerDate,
                onSwitchToMonth = { m ->
                    onSetPeriodMode(InsightsPeriodMode.monthly)
                    onJumpToPeriod(state.insightsYear, m)
                    selectedChartId = null
                }
            )
        }

        item {
            ReceiptDashedDivider(modifier = Modifier.padding(horizontal = DesignTokens.Spacing.lg))
        }

        item {
            CategoryRankingSection(
                summary = summary,
                selectedType = categoryTabType,
                showAll = showAllCategories,
                onSelectType = { categoryTabType = it; showAllCategories = false },
                onToggleShowAll = { showAllCategories = !showAllCategories },
                onClickCategory = { catId -> detailCategoryRoute = catId to categoryTabType }
            )
        }

        item {
            ReceiptDashedDivider(modifier = Modifier.padding(horizontal = DesignTokens.Spacing.lg))
        }

            item {
                ExpenseDigestSection(summary = summary, onEditTransaction = onEditTransaction)
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val sceneId = (state.insightsSceneFilter as? SceneFilter.Scene)?.sceneId
                            receiptSnapshot = if (state.insightsPeriodMode == InsightsPeriodMode.monthly) {
                                ReceiptSnapshotBuilder.fromMonthlySummary(
                                    summary,
                                    state.todayDateKey,
                                    sceneId,
                                    state.insightsSceneFilterDisplayName
                                )
                            } else {
                                ReceiptSnapshotBuilder.fromYearlySummary(
                                    summary,
                                    state.todayDateKey,
                                    sceneId,
                                    state.insightsSceneFilterDisplayName
                                )
                            }
                        }
                        .padding(vertical = DesignTokens.Spacing.md),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Description, contentDescription = null, tint = DesignTokens.Colors.accent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (state.insightsPeriodMode == InsightsPeriodMode.monthly) "生成月度小票" else "生成年度小票",
                        style = DesignTokens.Typography.body,
                        color = DesignTokens.Colors.accent
                    )
                }
            }
        }
    }

    sceneDetailRoute?.let { key ->
        SceneDetailSheet(
            sceneKey = key,
            initialTimeRange = state.sceneTimeRange,
            scenesById = state.scenesById,
            categoriesById = state.categoriesById,
            getDetail = getSceneDetail,
            getSceneCategoryDetail = getSceneCategoryDetail,
            onEditTransaction = onEditTransaction,
            onDeleteTransaction = onDeleteTransaction,
            onOpenSceneManagement = onOpenSceneManagement,
            defaultPrivacyMode = ReceiptPrivacyMode.EXPENSE_ONLY,
            onPaperStyleChange = onPaperStyleChange,
            printAnimationEnabled = state.receiptPrintAnimationEnabled,
            tearEnabled = state.receiptTearEnabled,
            hapticsEnabled = state.hapticsEnabled,
            onDismiss = { sceneDetailRoute = null }
        )
    }

    if (showSceneCompare) {
        SceneCompareSheet(
            state = state,
            initialTimeRange = state.sceneTimeRange,
            getComparison = getSceneComparison,
            onDismiss = { showSceneCompare = false }
        )
    }

    receiptSnapshot?.let { snap ->
        ReceiptPreviewDialog(
            snapshot = snap,
            defaultPrivacyMode = ReceiptPrivacyMode.EXPENSE_ONLY,
            onPaperStyleChange = onPaperStyleChange,
            printAnimationEnabled = state.receiptPrintAnimationEnabled,
            tearEnabled = state.receiptTearEnabled,
            hapticsEnabled = state.hapticsEnabled,
            onDismiss = { receiptSnapshot = null }
        )
    }

    if (showPeriodPicker) {
        InsightsPeriodPickerDialog(
            mode = state.insightsPeriodMode,
            initialYear = state.insightsYear,
            initialMonth = state.insightsMonth,
            onDismiss = { showPeriodPicker = false },
            onConfirm = { y, m ->
                onJumpToPeriod(y, m)
                selectedChartId = null
                showPeriodPicker = false
            }
        )
    }

    if (showSceneFilterSheet) {
        InsightsSceneFilterSheet(
            state = state,
            onSelectFilter = { filter ->
                onSetSceneFilter(filter)
                showSceneFilterSheet = false
            },
            onDismiss = { showSceneFilterSheet = false }
        )
    }

    detailCategoryRoute?.let { (catId, type) ->
        val detail = getCategoryDetail(catId, type)
        val periodLabel = if (state.insightsPeriodMode == InsightsPeriodMode.monthly) {
            "${state.insightsYear}年${state.insightsMonth}月"
        } else {
            "${state.insightsYear}年"
        }
        CategoryDetailSheet(
            detail = detail,
            periodLabel = periodLabel,
            scenesById = state.scenesById,
            onTapTransaction = onEditTransaction,
            onDismiss = { detailCategoryRoute = null }
        )
    }
}

@Composable
private fun InsightsOverviewSection(summary: InsightsSummary) {
    val (intPart, decPart) = AmountParser.splitFixedTwoDecimals(summary.expenseCents)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = if (summary.periodMode == InsightsPeriodMode.monthly) "本月支出" else "全年支出",
            style = DesignTokens.Typography.caption
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text("¥", style = DesignTokens.Typography.heroSymbol, modifier = Modifier.padding(bottom = 4.dp, end = 2.dp))
            Text(intPart, style = DesignTokens.Typography.heroAmount, maxLines = 1)
            Text(decPart, style = DesignTokens.Typography.heroDecimal, modifier = Modifier.padding(bottom = 3.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            OverviewMetricColumn(
                label = "收入",
                value = AmountParser.formatFixedTwoDecimals(summary.incomeCents, includeSign = false, includeCurrencySymbol = false),
                color = DesignTokens.Colors.primaryText
            )
            OverviewMetricColumn(
                label = "结余",
                value = AmountParser.formatFixedTwoDecimals(summary.balanceCents, includeSign = true, includeCurrencySymbol = false),
                color = if (summary.balanceCents >= 0L) DesignTokens.Colors.income else DesignTokens.Colors.expense
            )
            OverviewMetricColumn(
                label = if (summary.periodMode == InsightsPeriodMode.monthly) "日均支出" else "月均支出",
                value = AmountParser.formatFixedTwoDecimals(summary.averagePeriodExpenseCents, includeSign = false, includeCurrencySymbol = false),
                color = DesignTokens.Colors.primaryText
            )
        }
        summary.comparison?.let { comp ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(comp.displayText, style = DesignTokens.Typography.caption)
        }
    }
}

@Composable
private fun OverviewMetricColumn(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 11.sp, color = DesignTokens.Colors.secondaryText)
        Text(value, style = DesignTokens.Typography.overviewSub, color = color, maxLines = 1)
    }
}

@Composable
private fun TrendChartSection(
    summary: InsightsSummary,
    metric: TrendMetricMode,
    selectedId: Int?,
    onSelectMetric: (TrendMetricMode) -> Unit,
    onSelectPoint: (Int?) -> Unit,
    onJumpToLedgerDate: (String) -> Unit,
    onSwitchToMonth: (Int) -> Unit
) {
    val selectedPoint = selectedId?.let { id -> summary.trendPoints.firstOrNull { it.id == id } }
    val hasAnyData = summary.trendPoints.any { !it.isFuture && it.valueCents(metric) != 0L }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Spacing.lg)
            .clickable(enabled = selectedId != null) { onSelectPoint(null) },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("消费趋势", style = DesignTokens.Typography.sectionTitle)
            Spacer(modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TrendMetricMode.entries.forEach { m ->
                    val active = metric == m
                    Text(
                        text = m.label,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
                        modifier = Modifier.clickable { onSelectMetric(m) }
                    )
                }
            }
        }

        if (selectedPoint != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val valText = AmountParser.formatFixedTwoDecimals(
                    selectedPoint.valueCents(metric),
                    includeSign = metric == TrendMetricMode.balance,
                    includeCurrencySymbol = true
                )
                Text("${selectedPoint.label}  $valText", style = DesignTokens.Typography.captionAmount)
                Spacer(modifier = Modifier.weight(1f))
                if (summary.periodMode == InsightsPeriodMode.monthly && !selectedPoint.isFuture) {
                    Text(
                        text = "查看当日账单 ›",
                        style = DesignTokens.Typography.caption,
                        color = DesignTokens.Colors.accent,
                        modifier = Modifier.clickable { onJumpToLedgerDate(selectedPoint.dateKeyOrMonthKey) }
                    )
                } else if (summary.periodMode == InsightsPeriodMode.yearly && !selectedPoint.isFuture) {
                    Text(
                        text = "查看该月统计 ›",
                        style = DesignTokens.Typography.caption,
                        color = DesignTokens.Colors.accent,
                        modifier = Modifier.clickable { onSwitchToMonth(selectedPoint.id) }
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "取消选中",
                    tint = DesignTokens.Colors.secondaryText,
                    modifier = Modifier
                        .size(14.dp)
                        .clickable { onSelectPoint(null) }
                )
            }
        }

        if (!hasAnyData && summary.totalRecordCount == 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("这一段时间，还没有记录。", style = DesignTokens.Typography.body, color = DesignTokens.Colors.secondaryText)
            }
        } else {
            BarTrendCanvas(
                points = summary.trendPoints,
                metric = metric,
                selectedId = selectedId,
                onSelectPoint = onSelectPoint
            )
        }
    }
}

@Composable
private fun BarTrendCanvas(
    points: List<TrendPoint>,
    metric: TrendMetricMode,
    selectedId: Int?,
    onSelectPoint: (Int?) -> Unit
) {
    val normalColor = DesignTokens.Colors.chartSecondary
    val accentColor = DesignTokens.Colors.accent
    val expenseColor = DesignTokens.Colors.expense
    val dividerColor = DesignTokens.Colors.divider

    val values = points.map { if (it.isFuture) 0L else it.valueCents(metric) }
    val maxVal = max(1L, values.maxOfOrNull { it } ?: 1L)
    val minVal = if (metric == TrendMetricMode.balance) minOf(0L, values.minOfOrNull { it } ?: 0L) else 0L
    val totalRange = max(1L, maxVal - minVal)

    fun pickIndex(x: Float, width: Float): Int? {
        if (points.isEmpty() || width <= 0f) return null
        val idx = ((x / width) * points.size).toInt().coerceIn(0, points.lastIndex)
        return points[idx].id
    }

    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        onSelectPoint(pickIndex(offset.x, size.width.toFloat()))
                    }
                }
                .pointerInput(points) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        onSelectPoint(pickIndex(change.position.x, size.width.toFloat()))
                    }
                }
        ) {
            val count = points.size
            if (count == 0) return@Canvas
            val slotW = size.width / count
            val barW = (slotW * 0.62f).coerceAtLeast(3f)
            val zeroY = size.height * (maxVal.toFloat() / totalRange.toFloat())

            if (metric == TrendMetricMode.balance) {
                drawLine(
                    color = dividerColor,
                    start = Offset(0f, zeroY),
                    end = Offset(size.width, zeroY),
                    strokeWidth = 1.dp.toPx()
                )
            }

            points.forEachIndexed { idx, pt ->
                val v = if (pt.isFuture) 0L else pt.valueCents(metric)
                if (v == 0L) return@forEachIndexed
                val barH = (abs(v).toFloat() / totalRange.toFloat()) * size.height
                val left = idx * slotW + (slotW - barW) / 2f
                val top = if (v >= 0L) zeroY - barH else zeroY
                val isSelected = selectedId == pt.id
                val color = when {
                    isSelected && v < 0L -> expenseColor
                    isSelected -> accentColor
                    v < 0L -> expenseColor.copy(alpha = 0.65f)
                    else -> normalColor
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(barW, max(2f, barH)),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val labels = if (points.size > 12) listOf("1", "10", "20", "${points.size}") else listOf("1月", "4月", "7月", "10月", "12月")
            labels.forEach { l ->
                Text(l, fontSize = 10.sp, color = DesignTokens.Colors.secondaryText, style = DesignTokens.Typography.captionAmount)
            }
        }
    }
}

@Composable
private fun CategoryRankingSection(
    summary: InsightsSummary,
    selectedType: TransactionType,
    showAll: Boolean,
    onSelectType: (TransactionType) -> Unit,
    onToggleShowAll: () -> Unit,
    onClickCategory: (String) -> Unit
) {
    val items = if (selectedType == TransactionType.EXPENSE) summary.expenseCategories else summary.incomeCategories
    val visible = if (showAll) items else items.take(5)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("分类构成", style = DesignTokens.Typography.sectionTitle)
            Spacer(modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                listOf(TransactionType.EXPENSE to "支出分类", TransactionType.INCOME to "收入分类").forEach { (type, label) ->
                    val active = selectedType == type
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
                        modifier = Modifier.clickable { onSelectType(type) }
                    )
                }
            }
        }

        if (items.isEmpty()) {
            Text(
                text = "这一段时间，还没有记录。",
                style = DesignTokens.Typography.body,
                color = DesignTokens.Colors.secondaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = DesignTokens.Spacing.lg)
            )
        } else {
            visible.forEach { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onClickCategory(item.id) },
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryIcon(iconKey = item.icon, contentDescription = item.name, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (item.archived) "${item.name} (已归档)" else item.name,
                            style = DesignTokens.Typography.body,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = AmountParser.formatFixedTwoDecimals(item.amountCents, includeSign = false, includeCurrencySymbol = true),
                            style = DesignTokens.Typography.bodyAmount
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${item.percentageRounded}%",
                            style = DesignTokens.Typography.captionAmount,
                            color = DesignTokens.Colors.secondaryText,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(34.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(DesignTokens.Colors.divider.copy(alpha = 0.45f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(item.shareFraction.coerceIn(0.02f, 1f))
                                .height(3.dp)
                                .background(if (selectedType == TransactionType.EXPENSE) DesignTokens.Colors.accent else DesignTokens.Colors.income)
                        )
                    }
                }
            }

            if (items.size > 5) {
                Text(
                    text = if (showAll) "收起" else "查看全部 (${items.size})",
                    style = DesignTokens.Typography.caption,
                    color = DesignTokens.Colors.accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggleShowAll)
                        .padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ExpenseDigestSection(
    summary: InsightsSummary,
    onEditTransaction: (TransactionRecord) -> Unit
) {
    val d = summary.digest
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("消费记录摘要", style = DesignTokens.Typography.sectionTitle)
        DigestRow("支出笔数", "${d.expenseCount} 笔")
        DigestRow("有支出记录的天数", "${d.expenseDaysCount} 天")
        DigestRow("无支出记录的天数", "${d.noExpenseDaysCount} 天")

        val maxTx = d.maxExpenseTransaction
        if (maxTx != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEditTransaction(maxTx) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("最大单笔支出", style = DesignTokens.Typography.body, color = DesignTokens.Colors.secondaryText)
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = AmountParser.formatFixedTwoDecimals(maxTx.amount, includeSign = false, includeCurrencySymbol = true),
                    style = DesignTokens.Typography.bodyAmount,
                    color = DesignTokens.Colors.accent
                )
                Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = DesignTokens.Colors.secondaryText, modifier = Modifier.size(16.dp))
            }
        } else {
            DigestRow("最大单笔支出", "¥0.00")
        }

        DigestRow("平均单笔支出", AmountParser.formatFixedTwoDecimals(d.averageExpenseCents, includeSign = false, includeCurrencySymbol = true))
    }
}

@Composable
private fun DigestRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = DesignTokens.Typography.body, color = DesignTokens.Colors.secondaryText)
        Spacer(modifier = Modifier.weight(1f))
        Text(value, style = DesignTokens.Typography.bodyAmount)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDetailSheet(
    detail: CategoryDetailSummary,
    periodLabel: String,
    scenesById: Map<String, date.shiverlight.balance.domain.LedgerScene>,
    onTapTransaction: (TransactionRecord) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DesignTokens.Colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DesignTokens.Spacing.lg)
                .padding(bottom = DesignTokens.Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryIcon(iconKey = detail.category.icon, contentDescription = detail.category.name, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (detail.category.archived) "${detail.category.name} (已归档)" else detail.category.name,
                    style = DesignTokens.Typography.brandTitle,
                    modifier = Modifier.weight(1f)
                )
                Text(periodLabel, style = DesignTokens.Typography.caption)
            }

            Text(
                text = AmountParser.formatFixedTwoDecimals(detail.totalCents, includeSign = false, includeCurrencySymbol = true),
                style = DesignTokens.Typography.heroAmount
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("占比 ${detail.percentageText}", style = DesignTokens.Typography.captionAmount, color = DesignTokens.Colors.secondaryText)
                Text("${detail.count} 笔", style = DesignTokens.Typography.captionAmount, color = DesignTokens.Colors.secondaryText)
                Text("均 ${AmountParser.formatFixedTwoDecimals(detail.averageCents, includeSign = false, includeCurrencySymbol = true)}", style = DesignTokens.Typography.captionAmount, color = DesignTokens.Colors.secondaryText)
                Text("最大 ${AmountParser.formatFixedTwoDecimals(detail.maxCents, includeSign = false, includeCurrencySymbol = true)}", style = DesignTokens.Typography.captionAmount, color = DesignTokens.Colors.secondaryText)
            }

            ReceiptDashedDivider()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                    .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm)
            ) {
                detail.transactions.forEachIndexed { idx, tx ->
                    val sceneName = tx.sceneId?.let { scenesById[it]?.name }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onTapTransaction(tx) }
                            .padding(vertical = 8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                val title = tx.remark?.takeIf { it.isNotEmpty() } ?: detail.category.name
                                Text(title, style = DesignTokens.Typography.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = buildString {
                                    append(DateHelper.formatDotDate(tx.dateKey))
                                    if (!sceneName.isNullOrEmpty()) append(" · $sceneName")
                                }
                                Text(sub, style = DesignTokens.Typography.caption)
                            }
                            Text(
                                text = AmountParser.formatFixedTwoDecimals(tx.amount, includeSign = false, includeCurrencySymbol = true),
                                style = DesignTokens.Typography.bodyAmount
                            )
                        }
                    }
                    if (idx < detail.transactions.lastIndex) {
                        ReceiptDashedDivider()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InsightsSceneFilterSheet(
    state: LedgerUiState,
    onSelectFilter: (SceneFilter) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DesignTokens.Colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignTokens.Spacing.lg)
                .padding(bottom = DesignTokens.Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            Text("统计场景筛选", style = DesignTokens.Typography.sectionTitle)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
            ) {
                InsightsFilterRow("全部场景", state.insightsSceneFilter == SceneFilter.All) { onSelectFilter(SceneFilter.All) }
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                InsightsFilterRow("未设置场景", state.insightsSceneFilter == SceneFilter.Unassigned) { onSelectFilter(SceneFilter.Unassigned) }
            }

            if (state.activeScenes.isNotEmpty()) {
                Text("场景", style = DesignTokens.Typography.caption)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                ) {
                    state.activeScenes.forEachIndexed { idx, s ->
                        InsightsFilterRow(s.name, state.insightsSceneFilter == SceneFilter.Scene(s.id)) {
                            onSelectFilter(SceneFilter.Scene(s.id))
                        }
                        if (idx < state.activeScenes.lastIndex) HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    }
                }
            }

            if (state.archivedScenes.isNotEmpty()) {
                Text("已归档场景", style = DesignTokens.Typography.caption)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                ) {
                    state.archivedScenes.forEachIndexed { idx, s ->
                        InsightsFilterRow(s.name, state.insightsSceneFilter == SceneFilter.Scene(s.id)) {
                            onSelectFilter(SceneFilter.Scene(s.id))
                        }
                        if (idx < state.archivedScenes.lastIndex) HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightsFilterRow(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(DesignTokens.Spacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
        if (selected) {
            Icon(Icons.Outlined.Check, contentDescription = null, tint = DesignTokens.Colors.accent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun InsightsPeriodPickerDialog(
    mode: InsightsPeriodMode,
    initialYear: Int,
    initialMonth: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    var year by remember { mutableIntStateOf(initialYear) }
    var month by remember { mutableIntStateOf(initialMonth) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DesignTokens.Colors.paper,
        title = { Text(if (mode == InsightsPeriodMode.monthly) "选择年月" else "选择年份", style = DesignTokens.Typography.sectionTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { year-- }) { Icon(Icons.Outlined.ChevronLeft, contentDescription = "上一年") }
                    Text("${year}年", style = DesignTokens.Typography.sectionTitle, modifier = Modifier.padding(horizontal = 12.dp))
                    IconButton(onClick = { year++ }) { Icon(Icons.Outlined.ChevronRight, contentDescription = "下一年") }
                }
                if (mode == InsightsPeriodMode.monthly) {
                    (1..12).chunked(4).forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { m ->
                                val selected = m == month
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(DesignTokens.Radius.sm))
                                        .background(if (selected) DesignTokens.Colors.selection else DesignTokens.Colors.background)
                                        .clickable { month = m }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("${m}月", fontSize = 13.sp, color = if (selected) DesignTokens.Colors.accent else DesignTokens.Colors.primaryText)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(year, month) }) { Text("确定", color = DesignTokens.Colors.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消", color = DesignTokens.Colors.secondaryText) } }
    )
}
