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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import date.shiverlight.balance.domain.LedgerScene
import date.shiverlight.balance.domain.ReceiptPaperStyle
import date.shiverlight.balance.domain.ReceiptSnapshot
import date.shiverlight.balance.domain.ReceiptSnapshotBuilder
import date.shiverlight.balance.domain.SceneComparisonSummary
import date.shiverlight.balance.domain.SceneDetailSummary
import date.shiverlight.balance.domain.SceneGroupKey
import date.shiverlight.balance.domain.SceneMetricMode
import date.shiverlight.balance.domain.SceneSummaryItem
import date.shiverlight.balance.domain.SceneTimeRange
import date.shiverlight.balance.domain.TransactionRecord
import date.shiverlight.balance.domain.TransactionType
import date.shiverlight.balance.domain.TrendMetricMode
import date.shiverlight.balance.domain.TrendPoint
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

@Composable
fun SceneInsightsListSection(
    state: LedgerUiState,
    onSetTimeRange: (SceneTimeRange) -> Unit,
    onSetMetric: (SceneMetricMode) -> Unit,
    onToggleIncludeArchived: () -> Unit,
    onCreateScene: suspend (String) -> LedgerScene,
    onOpenDetail: (SceneGroupKey) -> Unit,
    onOpenCompare: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val items = state.sceneSummaryList
    var showTimeRangeSheet by remember { mutableStateOf(false) }
    var metricMenuExpanded by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var createError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignTokens.Spacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { showTimeRangeSheet = true }
            ) {
                Text(state.sceneTimeRange.displayLabel, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
            }

            Spacer(modifier = Modifier.weight(1f))

            if (items.size >= 2) {
                Text(
                    text = "对比",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = DesignTokens.Colors.accent,
                    modifier = Modifier
                        .clickable(onClick = onOpenCompare)
                        .padding(horizontal = 8.dp)
                )
            }

            Box {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { metricMenuExpanded = true }
                ) {
                    Text(state.sceneMetricMode.label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                DropdownMenu(expanded = metricMenuExpanded, onDismissRequest = { metricMenuExpanded = false }) {
                    SceneMetricMode.entries.forEach { m ->
                        DropdownMenuItem(
                            text = { Text(m.label) },
                            onClick = {
                                onSetMetric(m)
                                metricMenuExpanded = false
                            }
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(if (state.sceneIncludeArchived) "隐藏已归档场景" else "显示已归档场景") },
                        onClick = {
                            onToggleIncludeArchived()
                            metricMenuExpanded = false
                        }
                    )
                }
            }
        }

        if (state.allScenes.isEmpty()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = DesignTokens.Spacing.xl)
            ) {
                Text("为不同的生活，留下一笔记录。", style = DesignTokens.Typography.body, color = DesignTokens.Colors.secondaryText)
                Text(
                    text = "新建场景",
                    style = DesignTokens.Typography.caption,
                    color = DesignTokens.Colors.accent,
                    modifier = Modifier.clickable {
                        newName = ""
                        createError = null
                        showCreateDialog = true
                    }
                )
            }
        }

        createError?.let {
            Text(it, style = DesignTokens.Typography.caption, color = DesignTokens.Colors.expense, modifier = Modifier.padding(horizontal = DesignTokens.Spacing.lg))
        }

        if (items.isEmpty()) {
            Text(
                text = "这一段时间，还没有记录。",
                style = DesignTokens.Typography.body,
                color = DesignTokens.Colors.secondaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = DesignTokens.Spacing.xl)
            )
        } else {
            items.forEachIndexed { idx, item ->
                SceneListRow(
                    item = item,
                    metric = state.sceneMetricMode,
                    onClick = { onOpenDetail(item.key) }
                )
                if (idx < items.lastIndex) {
                    ReceiptDashedDivider(modifier = Modifier.padding(horizontal = DesignTokens.Spacing.lg))
                }
            }
        }
    }

    if (showTimeRangeSheet) {
        SceneTimeRangeSheet(
            currentRange = state.sceneTimeRange,
            onSelect = {
                onSetTimeRange(it)
                showTimeRangeSheet = false
            },
            onDismiss = { showTimeRangeSheet = false }
        )
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = DesignTokens.Colors.paper,
            title = { Text("新建场景") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("例如：校内、假期、旅行") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            onCreateScene(newName)
                            createError = null
                            showCreateDialog = false
                        } catch (e: Exception) {
                            createError = e.message
                            showCreateDialog = false
                        }
                    }
                }) { Text("创建", color = DesignTokens.Colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("取消", color = DesignTokens.Colors.secondaryText) }
            }
        )
    }
}

@Composable
private fun SceneListRow(
    item: SceneSummaryItem,
    metric: SceneMetricMode,
    onClick: () -> Unit
) {
    val amount = item.amountCents(metric)
    val count = item.count(metric)
    val amountColor = when (metric) {
        SceneMetricMode.EXPENSE -> DesignTokens.Colors.primaryText
        SceneMetricMode.INCOME -> DesignTokens.Colors.income
        SceneMetricMode.BALANCE -> if (amount >= 0L) DesignTokens.Colors.income else DesignTokens.Colors.expense
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.md),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = item.name,
                style = DesignTokens.Typography.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (item.archived) {
                Text(
                    text = "已归档",
                    fontSize = 10.sp,
                    color = DesignTokens.Colors.secondaryText,
                    modifier = Modifier
                        .border(0.75.dp, DesignTokens.Colors.divider, RoundedCornerShape(3.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text("$count 笔", style = DesignTokens.Typography.captionAmount, color = DesignTokens.Colors.secondaryText)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = AmountParser.formatFixedTwoDecimals(amount, includeSign = metric == SceneMetricMode.BALANCE, includeCurrencySymbol = true),
                style = DesignTokens.Typography.bodyAmount,
                color = amountColor
            )
            item.sharePercentageRounded?.let { pct ->
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$pct%",
                    style = DesignTokens.Typography.captionAmount,
                    color = DesignTokens.Colors.secondaryText,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(34.dp)
                )
            }
        }

        if (metric == SceneMetricMode.BALANCE) {
            val dividerColor = DesignTokens.Colors.divider
            val accentColor = DesignTokens.Colors.accent
            val expenseColor = DesignTokens.Colors.expense
            val secondaryTextColor = DesignTokens.Colors.secondaryText
            Canvas(modifier = Modifier.fillMaxWidth().height(7.dp)) {
                val mid = size.width / 2f
                drawRect(color = dividerColor.copy(alpha = 0.4f), topLeft = Offset(0f, 2.dp.toPx()), size = Size(size.width, 3.dp.toPx()))
                val bw = max(2f, mid * abs(item.shareFraction))
                val left = if (amount >= 0L) mid else (mid - bw)
                drawRect(
                    color = if (amount >= 0L) accentColor else expenseColor,
                    topLeft = Offset(left, 2.dp.toPx()),
                    size = Size(bw, 3.dp.toPx())
                )
                drawLine(color = secondaryTextColor.copy(alpha = 0.5f), start = Offset(mid, 0f), end = Offset(mid, size.height), strokeWidth = 1.dp.toPx())
            }
        } else {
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
                        .background(if (metric == SceneMetricMode.EXPENSE) DesignTokens.Colors.accent else DesignTokens.Colors.income)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SceneDetailSheet(
    sceneKey: SceneGroupKey,
    initialTimeRange: SceneTimeRange,
    scenesById: Map<String, LedgerScene>,
    categoriesById: Map<String, date.shiverlight.balance.domain.CategoryRecord>,
    getDetail: (SceneGroupKey, SceneTimeRange) -> SceneDetailSummary,
    getSceneCategoryDetail: (SceneGroupKey, String, TransactionType, SceneTimeRange) -> CategoryDetailSummary,
    onEditTransaction: (TransactionRecord) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onOpenSceneManagement: () -> Unit,
    defaultPrivacyMode: date.shiverlight.balance.domain.ReceiptPrivacyMode = date.shiverlight.balance.domain.ReceiptPrivacyMode.EXPENSE_ONLY,
    printAnimationEnabled: Boolean = true,
    tearEnabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    onPaperStyleChange: (ReceiptPaperStyle) -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var timeRange by remember { mutableStateOf(initialTimeRange) }
    var trendMetric by remember { mutableStateOf(TrendMetricMode.expense) }
    var selectedBucketId by remember { mutableStateOf<Int?>(null) }
    var categoryTabType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var showAllCategories by remember { mutableStateOf(false) }
    var showTimeRangeSheet by remember { mutableStateOf(false) }
    var catDetailRoute by remember { mutableStateOf<Pair<String, TransactionType>?>(null) }
    var sceneReceiptSnapshot by remember { mutableStateOf<ReceiptSnapshot?>(null) }

    val detail = getDetail(sceneKey, timeRange)
    val (intPart, decPart) = AmountParser.splitFixedTwoDecimals(detail.expenseCents)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DesignTokens.Colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = DesignTokens.Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.lg)
        ) {
            Column(modifier = Modifier.padding(horizontal = DesignTokens.Spacing.lg), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(detail.name, style = DesignTokens.Typography.brandTitle, modifier = Modifier.weight(1f))
                    Text(
                        text = timeRange.displayLabel,
                        style = DesignTokens.Typography.caption,
                        color = DesignTokens.Colors.accent,
                        modifier = Modifier.clickable { showTimeRangeSheet = true }
                    )
                    if (timeRange !is SceneTimeRange.AllTime) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "全部时间",
                            style = DesignTokens.Typography.caption,
                            color = DesignTokens.Colors.secondaryText,
                            modifier = Modifier.clickable { timeRange = SceneTimeRange.AllTime; selectedBucketId = null }
                        )
                    }
                }
                if (detail.firstDateKey != null && detail.lastDateKey != null) {
                    Text(
                        text = "记录跨度 ${detail.firstDateKey.replace("-", ".")} — ${detail.lastDateKey.replace("-", ".")}（${detail.recordSpanDays} 天）",
                        style = DesignTokens.Typography.caption
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("累计支出", style = DesignTokens.Typography.caption)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("¥", style = DesignTokens.Typography.heroSymbol, modifier = Modifier.padding(bottom = 4.dp, end = 2.dp))
                    Text(intPart, style = DesignTokens.Typography.heroAmount)
                    Text(decPart, style = DesignTokens.Typography.heroDecimal, modifier = Modifier.padding(bottom = 3.dp))
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("收入", fontSize = 11.sp, color = DesignTokens.Colors.secondaryText)
                        Text(AmountParser.formatFixedTwoDecimals(detail.incomeCents, includeSign = false, includeCurrencySymbol = false), style = DesignTokens.Typography.overviewSub)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("结余", fontSize = 11.sp, color = DesignTokens.Colors.secondaryText)
                        Text(
                            AmountParser.formatFixedTwoDecimals(detail.balanceCents, includeSign = true, includeCurrencySymbol = false),
                            style = DesignTokens.Typography.overviewSub,
                            color = if (detail.balanceCents >= 0L) DesignTokens.Colors.income else DesignTokens.Colors.expense
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("支出笔数", fontSize = 11.sp, color = DesignTokens.Colors.secondaryText)
                        Text("${detail.expenseCount}", style = DesignTokens.Typography.overviewSub)
                    }
                }
            }

            // Adaptive Trend Chart
            Column(modifier = Modifier.padding(horizontal = DesignTokens.Spacing.lg), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("消费趋势（${detail.trendGranularity.label}）", style = DesignTokens.Typography.sectionTitle, modifier = Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TrendMetricMode.entries.forEach { m ->
                            Text(
                                text = m.label,
                                fontSize = 12.sp,
                                fontWeight = if (trendMetric == m) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (trendMetric == m) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
                                modifier = Modifier.clickable { trendMetric = m }
                            )
                        }
                    }
                }

                selectedBucketId?.let { bid ->
                    detail.trendBuckets.firstOrNull { it.id == bid }?.let { b ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${b.rangeLabel}  ${AmountParser.formatFixedTwoDecimals(b.valueCents(trendMetric), includeSign = trendMetric == TrendMetricMode.balance, includeCurrencySymbol = true)}",
                                style = DesignTokens.Typography.captionAmount,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(14.dp).clickable { selectedBucketId = null })
                        }
                    }
                }

                val chartPoints = detail.trendBuckets.map {
                    TrendPoint(it.id, it.label, it.rangeLabel, it.expenseCents, it.incomeCents, false)
                }
                if (chartPoints.isEmpty()) {
                    Text("这一段时间，还没有记录。", style = DesignTokens.Typography.body, color = DesignTokens.Colors.secondaryText)
                } else {
                    SceneBucketCanvas(
                        points = chartPoints,
                        metric = trendMetric,
                        selectedId = selectedBucketId,
                        onSelect = { selectedBucketId = it }
                    )
                }
            }

            ReceiptDashedDivider(modifier = Modifier.padding(horizontal = DesignTokens.Spacing.lg))

            // Category Ranking
            val catItems = if (categoryTabType == TransactionType.EXPENSE) detail.expenseCategories else detail.incomeCategories
            val visibleCats = if (showAllCategories) catItems else catItems.take(5)
            Column(modifier = Modifier.padding(horizontal = DesignTokens.Spacing.lg), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("分类构成", style = DesignTokens.Typography.sectionTitle, modifier = Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(TransactionType.EXPENSE to "支出分类", TransactionType.INCOME to "收入分类").forEach { (t, l) ->
                            Text(
                                text = l,
                                fontSize = 12.sp,
                                fontWeight = if (categoryTabType == t) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (categoryTabType == t) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
                                modifier = Modifier.clickable { categoryTabType = t; showAllCategories = false }
                            )
                        }
                    }
                }
                visibleCats.forEach { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { catDetailRoute = item.id to categoryTabType },
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CategoryIcon(iconKey = item.icon, contentDescription = item.name, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(item.name, style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
                            Text(AmountParser.formatFixedTwoDecimals(item.amountCents, includeSign = false, includeCurrencySymbol = true), style = DesignTokens.Typography.bodyAmount)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("${item.percentageRounded}%", style = DesignTokens.Typography.captionAmount, color = DesignTokens.Colors.secondaryText, modifier = Modifier.width(34.dp), textAlign = TextAlign.End)
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(DesignTokens.Colors.divider.copy(alpha = 0.45f))) {
                            Box(modifier = Modifier.fillMaxWidth(item.shareFraction.coerceIn(0.02f, 1f)).height(3.dp).background(DesignTokens.Colors.accent))
                        }
                    }
                }
                if (catItems.size > 5) {
                    Text(
                        text = if (showAllCategories) "收起" else "查看全部 (${catItems.size})",
                        style = DesignTokens.Typography.caption,
                        color = DesignTokens.Colors.accent,
                        modifier = Modifier.align(Alignment.CenterHorizontally).clickable { showAllCategories = !showAllCategories }
                    )
                }
            }

            ReceiptDashedDivider(modifier = Modifier.padding(horizontal = DesignTokens.Spacing.lg))

            // Scene Digest
            Column(modifier = Modifier.padding(horizontal = DesignTokens.Spacing.lg), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("场景消费摘要", style = DesignTokens.Typography.sectionTitle)
                SceneDigestRow("支出笔数", "${detail.expenseCount} 笔")
                SceneDigestRow("收入笔数", "${detail.incomeCount} 笔")
                SceneDigestRow("有支出记录的天数", "${detail.expenseDaysCount} 天")
                SceneDigestRow("消费日均支出", AmountParser.formatFixedTwoDecimals(detail.spendingDailyAverageCents, includeSign = false, includeCurrencySymbol = true))
                detail.calendarDailyAverageCents?.let {
                    SceneDigestRow("自然日均支出", AmountParser.formatFixedTwoDecimals(it, includeSign = false, includeCurrencySymbol = true))
                }
                SceneDigestRow("平均单笔支出", AmountParser.formatFixedTwoDecimals(detail.averagePerExpenseCents, includeSign = false, includeCurrencySymbol = true))
                SceneDigestRow("最大单笔支出", AmountParser.formatFixedTwoDecimals(detail.maxExpenseTransaction?.amount ?: 0L, includeSign = false, includeCurrencySymbol = true))
                SceneDigestRow("第一笔记录日期", detail.firstDateKey?.replace("-", ".") ?: "—")
                SceneDigestRow("最后一笔记录日期", detail.lastDateKey?.replace("-", ".") ?: "—")
            }

            if (sceneKey is SceneGroupKey.Unassigned) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DesignTokens.Spacing.lg)
                        .clip(RoundedCornerShape(DesignTokens.Radius.sm))
                        .background(DesignTokens.Colors.paper)
                        .border(0.75.dp, DesignTokens.Colors.divider, RoundedCornerShape(DesignTokens.Radius.sm))
                        .clickable {
                            onDismiss()
                            onOpenSceneManagement()
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("批量设置这些账单的场景", style = DesignTokens.Typography.body, color = DesignTokens.Colors.accent)
                }
            }

            ReceiptDashedDivider(modifier = Modifier.padding(horizontal = DesignTokens.Spacing.lg))

            Text("历史账单", style = DesignTokens.Typography.sectionTitle, modifier = Modifier.padding(horizontal = DesignTokens.Spacing.lg))
            detail.dayGroups.forEachIndexed { idx, group ->
                DailyReceiptCard(
                    dateKey = group.dateKey,
                    summary = group.summary,
                    transactions = group.transactions,
                    categoriesById = categoriesById,
                    scenesById = scenesById,
                    showSerratedEdge = idx == detail.dayGroups.lastIndex,
                    onTapTransaction = onEditTransaction,
                    onDeleteTransaction = onDeleteTransaction
                )
                if (idx < detail.dayGroups.lastIndex) {
                    ReceiptDashedDivider(modifier = Modifier.background(DesignTokens.Colors.paper).padding(horizontal = DesignTokens.Spacing.lg))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        sceneReceiptSnapshot = ReceiptSnapshotBuilder.fromSceneDetail(
                            detail = detail,
                            timeRange = timeRange,
                            todayDateKey = DateHelper.todayDateKey()
                        )
                    }
                    .padding(vertical = DesignTokens.Spacing.md),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Description, contentDescription = null, tint = DesignTokens.Colors.accent, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("生成场景小票", style = DesignTokens.Typography.body, color = DesignTokens.Colors.accent)
            }
        }
    }

    if (showTimeRangeSheet) {
        SceneTimeRangeSheet(
            currentRange = timeRange,
            onSelect = { timeRange = it; selectedBucketId = null; showTimeRangeSheet = false },
            onDismiss = { showTimeRangeSheet = false }
        )
    }

    catDetailRoute?.let { (catId, type) ->
        val catDetail = getSceneCategoryDetail(sceneKey, catId, type, timeRange)
        AlertDialog(
            onDismissRequest = { catDetailRoute = null },
            containerColor = DesignTokens.Colors.paper,
            title = { Text("${detail.name} · ${catDetail.category.name}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${AmountParser.formatFixedTwoDecimals(catDetail.totalCents, includeSign = false, includeCurrencySymbol = true)}（占 ${catDetail.percentageText} · ${catDetail.count} 笔）",
                        style = DesignTokens.Typography.bodyAmount
                    )
                    ReceiptDashedDivider()
                    catDetail.transactions.forEach { tx ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { catDetailRoute = null; onEditTransaction(tx) }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tx.remark?.takeIf { it.isNotEmpty() } ?: DateHelper.formatDotDate(tx.dateKey), modifier = Modifier.weight(1f), style = DesignTokens.Typography.body)
                            Text(AmountParser.formatFixedTwoDecimals(tx.amount, includeSign = false, includeCurrencySymbol = true), style = DesignTokens.Typography.bodyAmount)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { catDetailRoute = null }) { Text("关闭", color = DesignTokens.Colors.accent) } }
        )
    }

    sceneReceiptSnapshot?.let { snap ->
        ReceiptPreviewDialog(
            snapshot = snap,
            defaultPrivacyMode = defaultPrivacyMode,
            onPaperStyleChange = onPaperStyleChange,
            printAnimationEnabled = printAnimationEnabled,
            tearEnabled = tearEnabled,
            hapticsEnabled = hapticsEnabled,
            onDismiss = { sceneReceiptSnapshot = null }
        )
    }
}

@Composable
private fun SceneDigestRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = DesignTokens.Typography.body, color = DesignTokens.Colors.secondaryText)
        Spacer(modifier = Modifier.weight(1f))
        Text(value, style = DesignTokens.Typography.bodyAmount)
    }
}

@Composable
private fun SceneBucketCanvas(
    points: List<TrendPoint>,
    metric: TrendMetricMode,
    selectedId: Int?,
    onSelect: (Int?) -> Unit
) {
    val normalColor = DesignTokens.Colors.chartSecondary
    val accentColor = DesignTokens.Colors.accent
    val expenseColor = DesignTokens.Colors.expense
    val dividerColor = DesignTokens.Colors.divider

    val values = points.map { it.valueCents(metric) }
    val maxVal = max(1L, values.maxOfOrNull { it } ?: 1L)
    val minVal = if (metric == TrendMetricMode.balance) minOf(0L, values.minOfOrNull { it } ?: 0L) else 0L
    val totalRange = max(1L, maxVal - minVal)

    fun pickIndex(x: Float, width: Float): Int? {
        if (points.isEmpty() || width <= 0f) return null
        val idx = ((x / width) * points.size).toInt().coerceIn(0, points.lastIndex)
        return points[idx].id
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .pointerInput(points) {
                detectTapGestures { offset -> onSelect(pickIndex(offset.x, size.width.toFloat())) }
            }
            .pointerInput(points) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onSelect(pickIndex(change.position.x, size.width.toFloat()))
                }
            }
    ) {
        val count = points.size
        if (count == 0) return@Canvas
        val slotW = size.width / count
        val barW = (slotW * 0.62f).coerceAtLeast(3f)
        val zeroY = size.height * (maxVal.toFloat() / totalRange.toFloat())
        if (metric == TrendMetricMode.balance) {
            drawLine(color = dividerColor, start = Offset(0f, zeroY), end = Offset(size.width, zeroY), strokeWidth = 1.dp.toPx())
        }
        points.forEachIndexed { idx, pt ->
            val v = pt.valueCents(metric)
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
            drawRoundRect(color = color, topLeft = Offset(left, top), size = Size(barW, max(2f, barH)), cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SceneCompareSheet(
    state: LedgerUiState,
    initialTimeRange: SceneTimeRange,
    getComparison: (SceneGroupKey, SceneGroupKey, SceneTimeRange) -> SceneComparisonSummary,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val items = state.sceneSummaryList
    var keyA by remember { mutableStateOf(items.getOrNull(0)?.key ?: SceneGroupKey.Unassigned) }
    var keyB by remember { mutableStateOf(items.getOrNull(1)?.key ?: SceneGroupKey.Unassigned) }
    var timeRange by remember { mutableStateOf(initialTimeRange) }
    var showAllCats by remember { mutableStateOf(false) }
    var showTimeRangeSheet by remember { mutableStateOf(false) }
    var menuA by remember { mutableStateOf(false) }
    var menuB by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = DesignTokens.Colors.background) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DesignTokens.Spacing.lg)
                .padding(bottom = DesignTokens.Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("场景对比", style = DesignTokens.Typography.sectionTitle, modifier = Modifier.weight(1f))
                Text(timeRange.displayLabel, style = DesignTokens.Typography.caption, color = DesignTokens.Colors.accent, modifier = Modifier.clickable { showTimeRangeSheet = true })
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Box {
                    Text(items.firstOrNull { it.key == keyA }?.name ?: "选择", color = DesignTokens.Colors.accent, modifier = Modifier.clickable { menuA = true }.padding(8.dp))
                    DropdownMenu(expanded = menuA, onDismissRequest = { menuA = false }) {
                        items.forEach { it -> DropdownMenuItem(text = { Text(it.name) }, onClick = { keyA = it.key; menuA = false }) }
                    }
                }
                Text("vs", style = DesignTokens.Typography.caption)
                Box {
                    Text(items.firstOrNull { it.key == keyB }?.name ?: "选择", color = DesignTokens.Colors.accent, modifier = Modifier.clickable { menuB = true }.padding(8.dp))
                    DropdownMenu(expanded = menuB, onDismissRequest = { menuB = false }) {
                        items.forEach { it -> DropdownMenuItem(text = { Text(it.name) }, onClick = { keyB = it.key; menuB = false }) }
                    }
                }
            }

            if (keyA == keyB) {
                Text("请选择两个不同的场景进行对比", style = DesignTokens.Typography.body, color = DesignTokens.Colors.secondaryText)
            } else {
                val comp = getComparison(keyA, keyB, timeRange)
                comp.objectiveSummaryText?.let { msg ->
                    Text(msg, style = DesignTokens.Typography.body, modifier = Modifier.fillMaxWidth().background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm)).padding(DesignTokens.Spacing.md))
                }
                CompareRow("指标", comp.sceneA.name, comp.sceneB.name, isHeader = true)
                ReceiptDashedDivider()
                CompareRow("总支出", fmtMoney(comp.sceneA.expenseCents), fmtMoney(comp.sceneB.expenseCents))
                CompareRow("总收入", fmtMoney(comp.sceneA.incomeCents), fmtMoney(comp.sceneB.incomeCents))
                CompareRow("结余", fmtMoney(comp.sceneA.balanceCents, sign = true), fmtMoney(comp.sceneB.balanceCents, sign = true))
                CompareRow("支出笔数", "${comp.sceneA.expenseCount}", "${comp.sceneB.expenseCount}")
                CompareRow("有支出天数", "${comp.sceneA.expenseDaysCount}", "${comp.sceneB.expenseDaysCount}")
                CompareRow("消费日均", fmtMoney(comp.sceneA.spendingDailyAverageCents), fmtMoney(comp.sceneB.spendingDailyAverageCents))
                CompareRow("平均单笔", fmtMoney(comp.sceneA.averagePerExpenseCents), fmtMoney(comp.sceneB.averagePerExpenseCents))
                CompareRow("最大单笔", fmtMoney(comp.sceneA.maxExpenseTransaction?.amount ?: 0L), fmtMoney(comp.sceneB.maxExpenseTransaction?.amount ?: 0L))

                ReceiptDashedDivider()
                Text("分类支出对比", style = DesignTokens.Typography.sectionTitle)
                val rows = if (showAllCats) comp.categoryRows else comp.categoryRows.take(5)
                rows.forEach { r ->
                    CompareRow(r.name, fmtMoney(r.amountACents), fmtMoney(r.amountBCents))
                }
                if (comp.categoryRows.size > 5) {
                    Text(
                        text = if (showAllCats) "收起" else "查看全部 (${comp.categoryRows.size})",
                        style = DesignTokens.Typography.caption,
                        color = DesignTokens.Colors.accent,
                        modifier = Modifier.align(Alignment.CenterHorizontally).clickable { showAllCats = !showAllCats }
                    )
                }
            }
        }
    }

    if (showTimeRangeSheet) {
        SceneTimeRangeSheet(currentRange = timeRange, onSelect = { timeRange = it; showTimeRangeSheet = false }, onDismiss = { showTimeRangeSheet = false })
    }
}

private fun fmtMoney(cents: Long, sign: Boolean = false): String =
    AmountParser.formatFixedTwoDecimals(cents, includeSign = sign, includeCurrencySymbol = true)

@Composable
private fun CompareRow(label: String, valA: String, valB: String, isHeader: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = if (isHeader) DesignTokens.Typography.caption else DesignTokens.Typography.body, color = DesignTokens.Colors.secondaryText, modifier = Modifier.weight(1f))
        Text(valA, style = if (isHeader) DesignTokens.Typography.caption else DesignTokens.Typography.bodyAmount, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Text(valB, style = if (isHeader) DesignTokens.Typography.caption else DesignTokens.Typography.bodyAmount, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SceneTimeRangeSheet(
    currentRange: SceneTimeRange,
    onSelect: (SceneTimeRange) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var startMillis by remember {
        mutableStateOf(
            java.time.LocalDate.now().minusDays(30)
                .atStartOfDay(java.time.ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        )
    }
    var endMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = DesignTokens.Colors.background) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DesignTokens.Spacing.lg).padding(bottom = DesignTokens.Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            Text("选择时间范围", style = DesignTokens.Typography.sectionTitle)
            Column(modifier = Modifier.fillMaxWidth().background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))) {
                listOf("全部时间" to SceneTimeRange.AllTime, "本月" to SceneTimeRange.CurrentMonth, "本年" to SceneTimeRange.CurrentYear).forEachIndexed { idx, (label, range) ->
                    Row(modifier = Modifier.fillMaxWidth().clickable { onSelect(range) }.padding(DesignTokens.Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
                        if (currentRange == range) Icon(Icons.Outlined.Check, contentDescription = null, tint = DesignTokens.Colors.accent, modifier = Modifier.size(18.dp))
                    }
                    if (idx < 2) HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                }
            }
            Text("自定义日期范围", style = DesignTokens.Typography.caption)
            Row(modifier = Modifier.fillMaxWidth().background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm)).clickable { pickingStart = true }.padding(DesignTokens.Spacing.md)) {
                Text("开始日期", modifier = Modifier.weight(1f))
                Text(DateHelper.dateKey(startMillis), style = DesignTokens.Typography.bodyAmount, color = DesignTokens.Colors.accent)
            }
            Row(modifier = Modifier.fillMaxWidth().background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm)).clickable { pickingEnd = true }.padding(DesignTokens.Spacing.md)) {
                Text("结束日期", modifier = Modifier.weight(1f))
                Text(DateHelper.dateKey(endMillis), style = DesignTokens.Typography.bodyAmount, color = DesignTokens.Colors.accent)
            }
            Box(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(DesignTokens.Radius.sm)).background(DesignTokens.Colors.accent)
                    .clickable {
                        onSelect(SceneTimeRange.Custom(DateHelper.dateKey(startMillis), DateHelper.dateKey(endMillis)))
                    }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) { Text("应用自定义范围", color = DesignTokens.Colors.paper) }
        }
    }

    if (pickingStart || pickingEnd) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = if (pickingStart) startMillis else endMillis)
        DatePickerDialog(
            onDismissRequest = { pickingStart = false; pickingEnd = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { utc ->
                        val local = DateHelper.epochMillisFromDateKey(DateHelper.dateKey(utc, java.time.ZoneOffset.UTC))
                        if (pickingStart) startMillis = local else endMillis = local
                    }
                    pickingStart = false; pickingEnd = false
                }) { Text("确定", color = DesignTokens.Colors.accent) }
            },
            dismissButton = { TextButton(onClick = { pickingStart = false; pickingEnd = false }) { Text("取消") } }
        ) { DatePicker(state = pickerState) }
    }
}
