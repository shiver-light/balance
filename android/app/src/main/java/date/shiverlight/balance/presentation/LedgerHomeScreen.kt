package date.shiverlight.balance.presentation

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import date.shiverlight.balance.designsystem.DesignTokens
import date.shiverlight.balance.designsystem.ReceiptDashedDivider
import date.shiverlight.balance.domain.AmountParser
import date.shiverlight.balance.domain.CalendarDisplayMode
import date.shiverlight.balance.domain.LedgerScene
import date.shiverlight.balance.domain.LedgerViewMode
import date.shiverlight.balance.domain.SceneFilter
import date.shiverlight.balance.domain.TransactionRecord
import kotlinx.coroutines.launch

@Composable
fun LedgerHomeScreen(
    state: LedgerUiState,
    onToggleViewMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSceneManagement: () -> Unit,
    onSetActiveScene: (String?) -> Unit,
    onCreateScene: suspend (String) -> LedgerScene,
    onSetSceneFilter: (SceneFilter) -> Unit,
    onShiftMonth: (Int) -> Unit,
    onJumpToMonth: (Int, Int) -> Unit,
    onReturnToToday: () -> Unit,
    onSelectDay: (Int) -> Unit,
    onLongPressDay: (Int) -> Unit,
    onSelectDisplayMode: (CalendarDisplayMode) -> Unit,
    onSetShowLunarCalendar: (Boolean) -> Unit,
    onTapTransaction: (TransactionRecord) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onOpenSearch: () -> Unit = {},
    onSetListSortOrder: (date.shiverlight.balance.domain.TransactionSortOrder) -> Unit = {},
    onExecuteBatchCategoryUpdate: suspend (Set<String>, String) -> Int = { _, _ -> 0 },
    onExecuteBatchSceneUpdate: suspend (Set<String>, String?, Boolean) -> Int = { _, _, _ -> 0 },
    onExecuteBatchDelete: suspend (Set<String>) -> Int = { 0 },
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var showMonthPicker by remember { mutableStateOf(false) }
    var showActiveSceneSheet by remember { mutableStateOf(false) }
    var showSceneFilterSheet by remember { mutableStateOf(false) }

    var isMultiSelect by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchCategory by remember { mutableStateOf(false) }
    var showBatchScene by remember { mutableStateOf(false) }
    var showBatchExport by remember { mutableStateOf(false) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var batchNotice by remember { mutableStateOf<String?>(null) }

    val scopedAllIds = remember(state.viewMode, state.selectedDateTransactions, state.monthDayGroups) {
        if (state.viewMode == LedgerViewMode.CALENDAR) {
            state.selectedDateTransactions.map { it.id }.toSet()
        } else {
            state.monthDayGroups.flatMap { it.transactions }.map { it.id }.toSet()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DesignTokens.Colors.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = DesignTokens.Spacing.xs, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            item {
                if (isMultiSelect) {
                    val isAll = scopedAllIds.isNotEmpty() && selectedIds.containsAll(scopedAllIds)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignTokens.Spacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { isMultiSelect = false; selectedIds = emptySet() }) {
                            Text("取消", color = DesignTokens.Colors.primaryText)
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text("已选择 ${selectedIds.size} 笔", style = DesignTokens.Typography.sectionTitle)
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(onClick = { selectedIds = if (isAll) emptySet() else scopedAllIds }) {
                            Text(if (isAll) "取消全选" else "全选", color = DesignTokens.Colors.accent)
                        }
                    }
                } else {
                    HeaderBar(
                        viewMode = state.viewMode,
                        showSceneEntry = state.allScenes.isNotEmpty(),
                        activeSceneName = state.activeScene?.name,
                        onClickActiveScene = { showActiveSceneSheet = true },
                        onOpenSearch = onOpenSearch,
                        onToggleViewMode = onToggleViewMode,
                        onOpenSettings = onOpenSettings
                    )
                }
            }

            item {
                MonthSwitcherBar(
                    year = state.currentYear,
                    month = state.currentMonth,
                    filterDisplayName = state.sceneFilterDisplayName,
                    showTodayButton = !state.isShowingCurrentMonth || state.selectedDateKey != state.todayDateKey,
                    onClearFilter = { onSetSceneFilter(SceneFilter.All) },
                    onPrevMonth = { onShiftMonth(-1) },
                    onNextMonth = { onShiftMonth(1) },
                    onClickMonthTitle = { showMonthPicker = true },
                    onReturnToToday = onReturnToToday
                )
            }

            item {
                MonthlyOverviewSection(state)
            }

            item {
                Crossfade(
                    targetState = state.viewMode,
                    animationSpec = tween(durationMillis = 160),
                    label = "viewModeCrossfade"
                ) { mode ->
                    if (mode == LedgerViewMode.CALENDAR) {
                        var dragAccum by remember { mutableFloatStateOf(0f) }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = DesignTokens.Spacing.md)
                                    .pointerInput(state.currentYear, state.currentMonth) {
                                        detectHorizontalDragGestures(
                                            onDragStart = { dragAccum = 0f },
                                            onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                                            onDragEnd = {
                                                if (dragAccum < -90f) onShiftMonth(1)
                                                else if (dragAccum > 90f) onShiftMonth(-1)
                                            }
                                        )
                                    },
                                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                            ) {
                                CalendarGrid(
                                    year = state.currentYear,
                                    month = state.currentMonth,
                                    selectedDateKey = state.selectedDateKey,
                                    todayDateKey = state.todayDateKey,
                                    displayMode = state.calendarDisplayMode,
                                    dailySummaries = state.dailySummaries,
                                    showLunarCalendar = state.showLunarCalendar,
                                    hapticsEnabled = state.hapticsEnabled,
                                    onSelectDay = onSelectDay,
                                    onLongPressDay = onLongPressDay
                                )

                                DisplayModeTextTabs(
                                    selected = state.calendarDisplayMode,
                                    isFilterActive = state.sceneFilter != SceneFilter.All,
                                    onSelect = onSelectDisplayMode,
                                    showLunarCalendar = state.showLunarCalendar,
                                    onToggleLunar = { onSetShowLunarCalendar(!state.showLunarCalendar) },
                                    onClickFilter = { showSceneFilterSheet = true },
                                    modifier = Modifier.padding(horizontal = DesignTokens.Spacing.sm)
                                )
                            }

                            ReceiptDashedDivider(
                                modifier = Modifier.padding(horizontal = DesignTokens.Spacing.lg)
                            )

                            DailyReceiptCard(
                                dateKey = state.selectedDateKey,
                                summary = state.selectedDateSummary,
                                transactions = state.selectedDateTransactions,
                                categoriesById = state.categoriesById,
                                scenesById = state.scenesById,
                                accountsById = state.accountsById,
                                showSerratedEdge = true,
                                isMultiSelect = isMultiSelect,
                                selectedIds = selectedIds,
                                onTapTransaction = { tx ->
                                    if (isMultiSelect) {
                                        selectedIds = if (tx.id in selectedIds) selectedIds - tx.id else selectedIds + tx.id
                                    } else onTapTransaction(tx)
                                },
                                onDeleteTransaction = onDeleteTransaction,
                                onLongPressTransaction = { tx ->
                                    if (!isMultiSelect) {
                                        isMultiSelect = true
                                        selectedIds = setOf(tx.id)
                                    }
                                }
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DesignTokens.Spacing.lg, vertical = 4.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val nextOrder = if (state.listSortOrder == date.shiverlight.balance.domain.TransactionSortOrder.OCCURRED_TIME_DESC) {
                                date.shiverlight.balance.domain.TransactionSortOrder.CREATED_TIME_DESC
                            } else {
                                date.shiverlight.balance.domain.TransactionSortOrder.OCCURRED_TIME_DESC
                            }
                            Text(
                                text = "⇅ ${state.listSortOrder.label}",
                                style = DesignTokens.Typography.caption,
                                color = DesignTokens.Colors.secondaryText,
                                modifier = Modifier.clickable { onSetListSortOrder(nextOrder) }
                            )
                        }
                        if (state.monthDayGroups.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = DesignTokens.Spacing.xxl),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "这一月，还没有记录。",
                                    style = DesignTokens.Typography.body,
                                    color = DesignTokens.Colors.secondaryText
                                )
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                state.monthDayGroups.forEachIndexed { index, group ->
                                    DailyReceiptCard(
                                        dateKey = group.dateKey,
                                        summary = group.summary,
                                        transactions = group.transactions,
                                        categoriesById = state.categoriesById,
                                        scenesById = state.scenesById,
                                        accountsById = state.accountsById,
                                        showSerratedEdge = index == state.monthDayGroups.lastIndex,
                                        isMultiSelect = isMultiSelect,
                                        selectedIds = selectedIds,
                                        onTapTransaction = { tx ->
                                            if (isMultiSelect) {
                                                selectedIds = if (tx.id in selectedIds) selectedIds - tx.id else selectedIds + tx.id
                                            } else onTapTransaction(tx)
                                        },
                                        onDeleteTransaction = onDeleteTransaction,
                                        onLongPressTransaction = { tx ->
                                            if (!isMultiSelect) {
                                                isMultiSelect = true
                                                selectedIds = setOf(tx.id)
                                            }
                                        }
                                    )
                                    if (index < state.monthDayGroups.lastIndex) {
                                        ReceiptDashedDivider(
                                            modifier = Modifier
                                                .background(DesignTokens.Colors.paper)
                                                .padding(horizontal = DesignTokens.Spacing.lg)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isMultiSelect) {
            BatchActionBar(
                selectedCount = selectedIds.size,
                onCategory = { showBatchCategory = true },
                onScene = { showBatchScene = true },
                onExport = { showBatchExport = true },
                onDelete = { showBatchDeleteConfirm = true },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp)
            )
        } else {
            batchNotice?.let { msg ->
                Text(
                    text = msg,
                    style = DesignTokens.Typography.caption,
                    color = DesignTokens.Colors.onAccent,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 84.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(DesignTokens.Colors.primaryText)
                        .clickable { batchNotice = null }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }

    if (showBatchCategory) {
        BatchCategoryDialog(
            state = state,
            selectedIds = selectedIds,
            onConfirm = { targetCatId ->
                scope.launch {
                    val count = onExecuteBatchCategoryUpdate(selectedIds, targetCatId)
                    batchNotice = "已修改 $count 笔账单分类"
                    isMultiSelect = false
                    selectedIds = emptySet()
                    showBatchCategory = false
                }
            },
            onDismiss = { showBatchCategory = false }
        )
    }

    if (showBatchScene) {
        BatchSceneDialog(
            state = state,
            selectedIds = selectedIds,
            onConfirm = { targetSceneId, onlyUnassigned ->
                scope.launch {
                    val count = onExecuteBatchSceneUpdate(selectedIds, targetSceneId, onlyUnassigned)
                    batchNotice = "已修改 $count 笔账单场景"
                    isMultiSelect = false
                    selectedIds = emptySet()
                    showBatchScene = false
                }
            },
            onDismiss = { showBatchScene = false }
        )
    }

    if (showBatchExport) {
        BatchExportDialog(
            state = state,
            selectedIds = selectedIds,
            onDone = { msg ->
                batchNotice = msg
                isMultiSelect = false
                selectedIds = emptySet()
                showBatchExport = false
            },
            onDismiss = { showBatchExport = false }
        )
    }

    if (showBatchDeleteConfirm) {
        val selectedTxs = state.allTransactions.filter { it.id in selectedIds }
        val exp = selectedTxs.filter { it.type == date.shiverlight.balance.domain.TransactionType.EXPENSE }.sumOf { it.amount }
        val inc = selectedTxs.filter { it.type == date.shiverlight.balance.domain.TransactionType.INCOME }.sumOf { it.amount }
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            containerColor = DesignTokens.Colors.surface,
            title = { Text("确定删除选中的 ${selectedIds.size} 笔账单？") },
            text = { Text("支出 ${AmountParser.formatFixedTwoDecimals(exp, false, true)}，收入 ${AmountParser.formatFixedTwoDecimals(inc, false, true)}") },
            confirmButton = {
                TextButton(onClick = {
                    val frozen = selectedIds
                    showBatchDeleteConfirm = false
                    scope.launch {
                        val count = onExecuteBatchDelete(frozen)
                        isMultiSelect = false
                        selectedIds = emptySet()
                        batchNotice = "已删除 $count 笔账单"
                    }
                }) { Text("删除", color = DesignTokens.Colors.destructive) }
            },
            dismissButton = { TextButton(onClick = { showBatchDeleteConfirm = false }) { Text("取消") } }
        )
    }

    if (showMonthPicker) {
        MonthYearPickerDialog(
            initialYear = state.currentYear,
            initialMonth = state.currentMonth,
            onDismiss = { showMonthPicker = false },
            onConfirm = { y, m ->
                onJumpToMonth(y, m)
                showMonthPicker = false
            }
        )
    }

    if (showActiveSceneSheet) {
        ActiveScenePickerSheet(
            state = state,
            onSelectScene = { id ->
                onSetActiveScene(id)
                showActiveSceneSheet = false
            },
            onCreateScene = onCreateScene,
            onManageScenes = {
                showActiveSceneSheet = false
                onOpenSceneManagement()
            },
            onDismiss = { showActiveSceneSheet = false }
        )
    }

    if (showSceneFilterSheet) {
        SceneFilterSheet(
            state = state,
            onSelectFilter = { filter ->
                onSetSceneFilter(filter)
                showSceneFilterSheet = false
            },
            onDismiss = { showSceneFilterSheet = false }
        )
    }
}

@Composable
private fun HeaderBar(
    viewMode: LedgerViewMode,
    showSceneEntry: Boolean,
    activeSceneName: String?,
    onClickActiveScene: () -> Unit,
    onOpenSearch: () -> Unit,
    onToggleViewMode: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Spacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(text = "余白", style = DesignTokens.Typography.brandTitle)
            Text(text = "B A L A N C E", style = DesignTokens.Typography.brandSubtitle)
        }
        Spacer(modifier = Modifier.weight(1f))

        if (showSceneEntry) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .widthIn(max = 110.dp)
                    .clickable(onClick = onClickActiveScene)
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                Text(
                    text = activeSceneName ?: "不设置",
                    fontSize = 13.sp,
                    color = if (activeSceneName != null) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "当前记账场景",
                    tint = DesignTokens.Colors.secondaryText,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        IconButton(onClick = onOpenSearch) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = "搜索",
                tint = DesignTokens.Colors.primaryText
            )
        }

        IconButton(onClick = onToggleViewMode) {
            Icon(
                imageVector = if (viewMode == LedgerViewMode.CALENDAR) {
                    Icons.AutoMirrored.Outlined.FormatListBulleted
                } else {
                    Icons.Outlined.CalendarMonth
                },
                contentDescription = if (viewMode == LedgerViewMode.CALENDAR) "切换流水视图" else "切换日历视图",
                tint = DesignTokens.Colors.primaryText
            )
        }

        IconButton(onClick = onOpenSettings) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = "设置",
                tint = DesignTokens.Colors.primaryText
            )
        }
    }
}

@Composable
private fun MonthSwitcherBar(
    year: Int,
    month: Int,
    filterDisplayName: String?,
    showTodayButton: Boolean,
    onClearFilter: () -> Unit,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onClickMonthTitle: () -> Unit,
    onReturnToToday: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Spacing.lg)
    ) {
        if (filterDisplayName != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .widthIn(max = 104.dp)
                    .border(0.75.dp, DesignTokens.Colors.accent.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                    .clickable(onClick = onClearFilter)
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = filterDisplayName,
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
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevMonth) {
                Icon(Icons.Outlined.ChevronLeft, contentDescription = "上个月", tint = DesignTokens.Colors.secondaryText)
            }
            Text(
                text = "${year}年${month}月",
                style = DesignTokens.Typography.sectionTitle,
                modifier = Modifier
                    .clickable(onClick = onClickMonthTitle)
                    .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.xs)
            )
            IconButton(onClick = onNextMonth) {
                Icon(Icons.Outlined.ChevronRight, contentDescription = "下个月", tint = DesignTokens.Colors.secondaryText)
            }
        }

        if (showTodayButton) {
            Text(
                text = "今",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = DesignTokens.Colors.accent,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .clickable(onClick = onReturnToToday)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun MonthlyOverviewSection(state: LedgerUiState) {
    val summary = state.monthlySummary
    val (intPart, decPart) = AmountParser.splitFixedTwoDecimals(summary.expenseCents)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(text = "本月支出", style = DesignTokens.Typography.caption)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "¥",
                style = DesignTokens.Typography.heroSymbol,
                modifier = Modifier.padding(bottom = 4.dp, end = 2.dp)
            )
            Text(
                text = intPart,
                style = DesignTokens.Typography.heroAmount,
                maxLines = 1
            )
            Text(
                text = decPart,
                style = DesignTokens.Typography.heroDecimal,
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xl)) {
            Text(
                text = "收入 ${AmountParser.formatFixedTwoDecimals(summary.incomeCents, includeSign = false, includeCurrencySymbol = false)}",
                style = DesignTokens.Typography.overviewSub,
                color = DesignTokens.Colors.secondaryText
            )
            Text(
                text = "结余 ${AmountParser.formatFixedTwoDecimals(summary.balanceCents, includeSign = true, includeCurrencySymbol = false)}",
                style = DesignTokens.Typography.overviewSub,
                color = if (summary.balanceCents >= 0L) DesignTokens.Colors.income else DesignTokens.Colors.expense
            )
        }
    }
}

@Composable
private fun DisplayModeTextTabs(
    selected: CalendarDisplayMode,
    isFilterActive: Boolean,
    onSelect: (CalendarDisplayMode) -> Unit,
    showLunarCalendar: Boolean,
    onToggleLunar: () -> Unit,
    onClickFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CalendarDisplayMode.entries.forEach { mode ->
            val isSelected = mode == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(mode) }
                    .padding(vertical = 4.dp)
            ) {
                Text(
                    text = mode.label,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    color = if (isSelected) DesignTokens.Colors.primaryText else DesignTokens.Colors.secondaryText
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .width(20.dp)
                        .height(1.5.dp)
                        .background(if (isSelected) DesignTokens.Colors.primaryText else Color.Transparent)
                )
            }
        }

        Text("农历", fontSize = 11.sp,
            color = if (showLunarCalendar) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
            modifier = Modifier.clickable(onClick = onToggleLunar).padding(horizontal = 4.dp, vertical = 8.dp))

        IconButton(
            onClick = onClickFilter,
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.FilterList,
                contentDescription = "按场景筛选",
                tint = if (isFilterActive) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActiveScenePickerSheet(
    state: LedgerUiState,
    onSelectScene: (String?) -> Unit,
    onCreateScene: suspend (String) -> LedgerScene,
    onManageScenes: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var showCreateDialog by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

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
            Text("当前记账场景", style = DesignTokens.Typography.sectionTitle)

            errorMsg?.let {
                Text(it, style = DesignTokens.Typography.caption, color = DesignTokens.Colors.expense)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
            ) {
                ScenePickerRow(
                    title = "不设置",
                    selected = state.activeSceneId == null,
                    onClick = { onSelectScene(null) }
                )
                state.activeScenes.forEach { scene ->
                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    ScenePickerRow(
                        title = scene.name,
                        selected = state.activeSceneId == scene.id,
                        onClick = { onSelectScene(scene.id) }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            newName = ""
                            errorMsg = null
                            showCreateDialog = true
                        }
                        .padding(DesignTokens.Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = DesignTokens.Colors.accent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("新建场景", style = DesignTokens.Typography.body, color = DesignTokens.Colors.accent)
                }
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onManageScenes)
                        .padding(DesignTokens.Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("管理场景", style = DesignTokens.Typography.body)
                }
            }
        }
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
                    placeholder = { Text("例如：校内、假期、实习") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            val created = onCreateScene(newName)
                            onSelectScene(created.id)
                            showCreateDialog = false
                        } catch (e: Exception) {
                            errorMsg = e.message
                            showCreateDialog = false
                        }
                    }
                }) { Text("创建", color = DesignTokens.Colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("取消", color = DesignTokens.Colors.secondaryText)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SceneFilterSheet(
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
            Text("筛选场景", style = DesignTokens.Typography.sectionTitle)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
            ) {
                ScenePickerRow("全部场景", state.sceneFilter == SceneFilter.All) {
                    onSelectFilter(SceneFilter.All)
                }
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                ScenePickerRow("未设置场景", state.sceneFilter == SceneFilter.Unassigned) {
                    onSelectFilter(SceneFilter.Unassigned)
                }
            }

            if (state.activeScenes.isNotEmpty()) {
                Text("场景", style = DesignTokens.Typography.caption)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                ) {
                    state.activeScenes.forEachIndexed { idx, scene ->
                        ScenePickerRow(scene.name, state.sceneFilter == SceneFilter.Scene(scene.id)) {
                            onSelectFilter(SceneFilter.Scene(scene.id))
                        }
                        if (idx < state.activeScenes.lastIndex) {
                            HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                        }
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
                    state.archivedScenes.forEachIndexed { idx, scene ->
                        ScenePickerRow(scene.name, state.sceneFilter == SceneFilter.Scene(scene.id)) {
                            onSelectFilter(SceneFilter.Scene(scene.id))
                        }
                        if (idx < state.archivedScenes.lastIndex) {
                            HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScenePickerRow(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(DesignTokens.Spacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = DesignTokens.Typography.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "已选中",
                tint = DesignTokens.Colors.accent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun MonthYearPickerDialog(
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
        title = { Text("选择年月", style = DesignTokens.Typography.sectionTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { year-- }) {
                        Icon(Icons.Outlined.ChevronLeft, contentDescription = "上一年")
                    }
                    Text("${year}年", style = DesignTokens.Typography.sectionTitle, modifier = Modifier.padding(horizontal = 12.dp))
                    IconButton(onClick = { year++ }) {
                        Icon(Icons.Outlined.ChevronRight, contentDescription = "下一年")
                    }
                }
                val monthRows = (1..12).chunked(4)
                monthRows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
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
                                Text(
                                    text = "${m}月",
                                    fontSize = 13.sp,
                                    color = if (selected) DesignTokens.Colors.accent else DesignTokens.Colors.primaryText,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(year, month) }) {
                Text("确定", color = DesignTokens.Colors.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = DesignTokens.Colors.secondaryText)
            }
        }
    )
}
