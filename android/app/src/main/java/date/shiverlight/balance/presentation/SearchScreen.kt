package date.shiverlight.balance.presentation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import date.shiverlight.balance.designsystem.DesignTokens
import date.shiverlight.balance.designsystem.ReceiptDashedDivider
import date.shiverlight.balance.domain.AmountParser
import date.shiverlight.balance.domain.BackupEngine
import date.shiverlight.balance.domain.CategoryRecord
import date.shiverlight.balance.domain.DateHelper
import date.shiverlight.balance.domain.LedgerScene
import date.shiverlight.balance.domain.SearchRemarkFilter
import date.shiverlight.balance.domain.SearchSortOrder
import date.shiverlight.balance.domain.SearchTimeRange
import date.shiverlight.balance.domain.SearchTypeFilter
import date.shiverlight.balance.domain.TransactionQuery
import date.shiverlight.balance.domain.TransactionQueryEngine
import date.shiverlight.balance.domain.TransactionRecord
import date.shiverlight.balance.domain.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchDialog(
    state: LedgerUiState,
    onRecordSearchKeyword: (String) -> Unit,
    onSetSearchHistoryEnabled: (Boolean) -> Unit,
    onDeleteRecentSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onExecuteBatchCategoryUpdate: suspend (Set<String>, String) -> Int,
    onExecuteBatchSceneUpdate: suspend (Set<String>, String?, Boolean) -> Int,
    onExecuteBatchDelete: suspend (Set<String>) -> Int,
    onUndoBatchAction: suspend () -> Pair<Int, Int>,
    onDismissBatchUndo: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(TransactionQuery()) }
    var debouncedQuery by remember { mutableStateOf(query) }
    var visibleLimit by remember { mutableIntStateOf(80) }

    var showFilterSheet by remember { mutableStateOf(false) }
    var largeThresholdText by remember { mutableStateOf("500") }
    var showLargeThresholdDialog by remember { mutableStateOf(false) }

    var isMultiSelect by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchCategory by remember { mutableStateOf(false) }
    var showBatchScene by remember { mutableStateOf(false) }
    var showBatchExport by remember { mutableStateOf(false) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var batchNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(query) {
        if (isMultiSelect) {
            isMultiSelect = false
            selectedIds = emptySet()
        }
        visibleLimit = 80
        delay(240L)
        debouncedQuery = query
    }

    val result = remember(debouncedQuery, state.allTransactions, state.categoriesById, state.scenesById, state.todayDateKey) {
        TransactionQueryEngine.execute(
            query = debouncedQuery,
            transactions = state.allTransactions,
            categoriesById = state.categoriesById,
            scenesById = state.scenesById,
            todayDateKey = state.todayDateKey
        )
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DesignTokens.Colors.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (isMultiSelect) {
                    val allIds = remember(result.matchedTransactions) { result.matchedTransactions.map { it.id }.toSet() }
                    val isAll = allIds.isNotEmpty() && selectedIds.containsAll(allIds)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DesignTokens.Colors.surface)
                            .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { isMultiSelect = false; selectedIds = emptySet() }) {
                            Text("取消", color = DesignTokens.Colors.primaryText)
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text("已选择 ${selectedIds.size} 笔", style = DesignTokens.Typography.sectionTitle)
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(onClick = { selectedIds = if (isAll) emptySet() else allIds }) {
                            Text(if (isAll) "取消全选" else "全选", color = DesignTokens.Colors.accent)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(DesignTokens.Radius.sm))
                                .background(DesignTokens.Colors.surface)
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = DesignTokens.Colors.secondaryText)
                            BasicTextField(
                                value = query.keyword,
                                onValueChange = { query = query.copy(keyword = it) },
                                singleLine = true,
                                textStyle = DesignTokens.Typography.body,
                                cursorBrush = SolidColor(DesignTokens.Colors.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { onRecordSearchKeyword(query.keyword) }),
                                modifier = Modifier.weight(1f),
                                decorationBox = { inner ->
                                    if (query.keyword.isEmpty()) {
                                        Text("搜索备注、分类、场景或金额", style = DesignTokens.Typography.body, color = DesignTokens.Colors.tertiaryText)
                                    }
                                    inner()
                                }
                            )
                            if (query.keyword.isNotEmpty()) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "清除",
                                    modifier = Modifier.size(16.dp).clickable { query = query.copy(keyword = "") },
                                    tint = DesignTokens.Colors.tertiaryText
                                )
                            }
                        }

                        Icon(
                            Icons.Outlined.FilterList,
                            contentDescription = "筛选",
                            tint = if (query.isEmpty) DesignTokens.Colors.primaryText else DesignTokens.Colors.accent,
                            modifier = Modifier.size(24.dp).clickable { showFilterSheet = true }
                        )

                        TextButton(onClick = onDismiss) {
                            Text("取消", color = DesignTokens.Colors.primaryText)
                        }
                    }
                }

                if (!query.isEmpty) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = DesignTokens.Spacing.lg, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (query.timeRange != SearchTimeRange.All) {
                            SearchFilterChip(query.timeRange.displayLabel) { query = query.copy(timeRange = SearchTimeRange.All) }
                        }
                        if (query.typeFilter != SearchTypeFilter.ALL) {
                            SearchFilterChip(query.typeFilter.label) { query = query.copy(typeFilter = SearchTypeFilter.ALL) }
                        }
                        query.categoryIds.forEach { cid ->
                            SearchFilterChip(state.categoriesById[cid]?.name ?: "分类") {
                                query = query.copy(categoryIds = query.categoryIds - cid)
                            }
                        }
                        if (query.includeUnassignedScene) {
                            SearchFilterChip("未设置场景") { query = query.copy(includeUnassignedScene = false) }
                        }
                        query.sceneIds.forEach { sid ->
                            SearchFilterChip(state.scenesById[sid]?.name ?: "场景") {
                                query = query.copy(sceneIds = query.sceneIds - sid)
                            }
                        }
                        if (query.minAmountCents != null || query.maxAmountCents != null) {
                            val minStr = query.minAmountCents?.let { AmountParser.formatCompact(it) } ?: "0"
                            val maxStr = query.maxAmountCents?.let { AmountParser.formatCompact(it) } ?: "∞"
                            SearchFilterChip("¥$minStr–$maxStr") { query = query.copy(minAmountCents = null, maxAmountCents = null) }
                        }
                        if (query.remarkFilter != SearchRemarkFilter.ALL) {
                            SearchFilterChip(query.remarkFilter.label) { query = query.copy(remarkFilter = SearchRemarkFilter.ALL) }
                        }
                        if (query.sortOrder != SearchSortOrder.DATE_DESC) {
                            SearchFilterChip(query.sortOrder.label) { query = query.copy(sortOrder = SearchSortOrder.DATE_DESC) }
                        }
                        Text(
                            "清空筛选",
                            style = DesignTokens.Typography.caption,
                            color = DesignTokens.Colors.accent,
                            modifier = Modifier.clickable { query = TransactionQuery() }.padding(horizontal = 4.dp)
                        )
                    }
                }

                batchNotice?.let { msg ->
                    Text(
                        text = msg,
                        style = DesignTokens.Typography.caption,
                        color = DesignTokens.Colors.accent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DesignTokens.Colors.selection.copy(alpha = 0.6f))
                            .padding(horizontal = DesignTokens.Spacing.lg, vertical = 6.dp)
                    )
                }

                if (query.isEmpty) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(DesignTokens.Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.lg)
                    ) {
                        Text("快捷筛选", style = DesignTokens.Typography.caption)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ShortcutButton("本月支出", Modifier.weight(1f)) {
                                    query = query.copy(timeRange = SearchTimeRange.ThisMonth, typeFilter = SearchTypeFilter.EXPENSE)
                                }
                                ShortcutButton("本月收入", Modifier.weight(1f)) {
                                    query = query.copy(timeRange = SearchTimeRange.ThisMonth, typeFilter = SearchTypeFilter.INCOME)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ShortcutButton("未设置场景", Modifier.weight(1f)) {
                                    query = query.copy(includeUnassignedScene = true)
                                }
                                ShortcutButton("无备注账单", Modifier.weight(1f)) {
                                    query = query.copy(remarkFilter = SearchRemarkFilter.WITHOUT_REMARK)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ShortcutButton("大额支出 (≥¥$largeThresholdText)", Modifier.weight(1f)) {
                                    showLargeThresholdDialog = true
                                }
                                ShortcutButton("最近 7 天", Modifier.weight(1f)) {
                                    val parts = state.todayDateKey.split("-").mapNotNull { it.toIntOrNull() }
                                    if (parts.size == 3) {
                                        val cal = Calendar.getInstance()
                                        cal.set(parts[0], parts[1] - 1, parts[2], 12, 0, 0)
                                        cal.add(Calendar.DAY_OF_MONTH, -6)
                                        val start = DateHelper.dateKey(cal.timeInMillis)
                                        query = query.copy(timeRange = SearchTimeRange.Custom(start, state.todayDateKey))
                                    }
                                }
                            }
                        }

                        if (query.keyword.isBlank() && !state.searchHistoryEnabled) {
                            Text("重新开启搜索历史", style = DesignTokens.Typography.caption,
                                color = DesignTokens.Colors.accent,
                                modifier = Modifier.clickable { onSetSearchHistoryEnabled(true) })
                        }
                        if (query.keyword.isBlank() && state.searchHistoryEnabled && state.recentSearches.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("最近搜索", style = DesignTokens.Typography.caption, modifier = Modifier.weight(1f))
                                Text("清空", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.accent, modifier = Modifier.clickable { onClearRecentSearches() })
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.recentSearches.forEach { term ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f).clickable {
                                                query = query.copy(keyword = term)
                                                onRecordSearchKeyword(term)
                                            },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(15.dp), tint = DesignTokens.Colors.tertiaryText)
                                            Text(term, style = DesignTokens.Typography.body)
                                        }
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = "删除历史",
                                            modifier = Modifier.size(15.dp).clickable { onDeleteRecentSearch(term) },
                                            tint = DesignTokens.Colors.tertiaryText
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(DesignTokens.Colors.surface)
                                    .padding(DesignTokens.Spacing.lg),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("找到 ${result.summary.totalCount} 笔记录", style = DesignTokens.Typography.caption)
                                if (query.typeFilter == SearchTypeFilter.REIMBURSEMENT_RELATED) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        Text("报销 ${AmountParser.formatFixedTwoDecimals(result.summary.reimbursementCents, false, true)}", style = DesignTokens.Typography.bodyAmount)
                                        Text("报销记录 ${AmountParser.formatFixedTwoDecimals(result.summary.reimbursementRecordCents, false, true)}", style = DesignTokens.Typography.bodyAmount, color = DesignTokens.Colors.secondaryText)
                                    }
                                } else {
                                    val hero = if (query.typeFilter == SearchTypeFilter.INCOME) {
                                        "收入 ${AmountParser.formatFixedTwoDecimals(result.summary.incomeCents, false, true)}"
                                    } else {
                                        "支出 ${AmountParser.formatFixedTwoDecimals(result.summary.expenseCents, false, true)}"
                                    }
                                    Text(hero, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = DesignTokens.Colors.primaryText)
                                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        Text("支出 ${AmountParser.formatFixedTwoDecimals(result.summary.expenseCents, false, true)}", style = DesignTokens.Typography.captionAmount, color = DesignTokens.Colors.expense)
                                        Text("收入 ${AmountParser.formatFixedTwoDecimals(result.summary.incomeCents, false, true)}", style = DesignTokens.Typography.captionAmount, color = DesignTokens.Colors.income)
                                        val sign = if (result.summary.balanceCents >= 0L) "+" else "-"
                                        Text(
                                            "结余 $sign${AmountParser.formatFixedTwoDecimals(abs(result.summary.balanceCents), false, true)}",
                                            style = DesignTokens.Typography.captionAmount,
                                            color = if (result.summary.balanceCents >= 0L) DesignTokens.Colors.income else DesignTokens.Colors.expense
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        if (result.matchedTransactions.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("没有找到相关记录。", style = DesignTokens.Typography.body, color = DesignTokens.Colors.secondaryText)
                                    Text(
                                        "清空筛选",
                                        style = DesignTokens.Typography.caption,
                                        color = DesignTokens.Colors.accent,
                                        modifier = Modifier.clickable { query = TransactionQuery() }
                                    )
                                }
                            }
                        } else if (query.sortOrder.isDateGrouped) {
                            val sliceIds = result.matchedTransactions.take(visibleLimit).map { it.id }.toSet()
                            val visibleGroups = result.dayGroups.filter { grp -> grp.transactions.any { it.id in sliceIds } }
                            items(visibleGroups, key = { it.dateKey }) { group ->
                                val groupIds = group.transactions.map { it.id }.toSet()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(DesignTokens.Colors.surface)
                                        .padding(horizontal = DesignTokens.Spacing.lg)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (isMultiSelect) {
                                            val allGrp = selectedIds.containsAll(groupIds)
                                            Icon(
                                                imageVector = if (allGrp) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = if (allGrp) DesignTokens.Colors.accent else DesignTokens.Colors.tertiaryText,
                                                modifier = Modifier.size(18.dp).clickable {
                                                    selectedIds = if (allGrp) selectedIds - groupIds else selectedIds + groupIds
                                                }
                                            )
                                        }
                                        Text("${DateHelper.formatDotDate(group.dateKey)}  ${DateHelper.weekdayFullChinese(group.dateKey)}", style = DesignTokens.Typography.caption)
                                        Spacer(modifier = Modifier.weight(1f))
                                        if (group.incomeCents > 0L) {
                                            Text("+${AmountParser.formatCompact(group.incomeCents)}", style = DesignTokens.Typography.captionAmount, color = DesignTokens.Colors.income)
                                        }
                                        if (group.expenseCents > 0L) {
                                            Text("-${AmountParser.formatCompact(group.expenseCents)}", style = DesignTokens.Typography.captionAmount, color = DesignTokens.Colors.expense)
                                        }
                                    }
                                    group.transactions.forEach { tx ->
                                        SearchResultRow(
                                            tx = tx,
                                            state = state,
                                            showDate = false,
                                            isMultiSelect = isMultiSelect,
                                            isSelected = tx.id in selectedIds,
                                            onClick = {
                                                if (isMultiSelect) {
                                                    selectedIds = if (tx.id in selectedIds) selectedIds - tx.id else selectedIds + tx.id
                                                } else onEditTransaction(tx)
                                            },
                                            onLongClick = {
                                                if (!isMultiSelect) {
                                                    isMultiSelect = true
                                                    selectedIds = setOf(tx.id)
                                                }
                                            }
                                        )
                                        ReceiptDashedDivider()
                                    }
                                }
                            }
                        } else {
                            val slice = result.matchedTransactions.take(visibleLimit)
                            items(slice, key = { it.id }) { tx ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(DesignTokens.Colors.surface)
                                        .padding(horizontal = DesignTokens.Spacing.lg)
                                ) {
                                    SearchResultRow(
                                        tx = tx,
                                        state = state,
                                        showDate = true,
                                        isMultiSelect = isMultiSelect,
                                        isSelected = tx.id in selectedIds,
                                        onClick = {
                                            if (isMultiSelect) {
                                                selectedIds = if (tx.id in selectedIds) selectedIds - tx.id else selectedIds + tx.id
                                            } else onEditTransaction(tx)
                                        },
                                        onLongClick = {
                                            if (!isMultiSelect) {
                                                isMultiSelect = true
                                                selectedIds = setOf(tx.id)
                                            }
                                        }
                                    )
                                    ReceiptDashedDivider()
                                }
                            }
                        }

                        if (result.matchedTransactions.size > visibleLimit) {
                            item {
                                TextButton(
                                    onClick = { visibleLimit += 80 },
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                                ) {
                                    Text("加载更多（剩余 ${result.matchedTransactions.size - visibleLimit} 笔）", color = DesignTokens.Colors.accent)
                                }
                            }
                        }

                        item { Spacer(modifier = Modifier.height(88.dp)) }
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
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            } else if (state.batchUndoAction != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(DesignTokens.Spacing.lg)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(DesignTokens.Radius.md))
                        .background(DesignTokens.Colors.primaryText)
                        .padding(horizontal = DesignTokens.Spacing.lg, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(state.batchUndoAction.bannerText, color = DesignTokens.Colors.onAccent, style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        scope.launch {
                            val (restored, conflicts) = onUndoBatchAction()
                            batchNotice = if (conflicts > 0) "部分账单（$conflicts 笔）已被修改，已保留最新修改" else "已撤销批量操作（恢复 $restored 笔）"
                        }
                    }) { Text("撤销", color = DesignTokens.Colors.onAccent, fontWeight = FontWeight.SemiBold) }
                    Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = DesignTokens.Colors.onAccent, modifier = Modifier.size(18.dp).clickable { onDismissBatchUndo() })
                }
            }
        }
    }

    if (showFilterSheet) {
        SearchFilterBottomSheet(
            query = query,
            categories = state.allCategories,
            scenes = state.allScenes,
            onApply = { query = it; showFilterSheet = false },
            onDismiss = { showFilterSheet = false }
        )
    }

    if (showLargeThresholdDialog) {
        AlertDialog(
            onDismissRequest = { showLargeThresholdDialog = false },
            containerColor = DesignTokens.Colors.surface,
            title = { Text("大额支出阈值（元）") },
            text = {
                OutlinedTextField(
                    value = largeThresholdText,
                    onValueChange = { largeThresholdText = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val cents = try { AmountParser.parseCents(largeThresholdText) } catch (_: Exception) { 50_000L }
                    query = query.copy(
                        typeFilter = SearchTypeFilter.EXPENSE,
                        minAmountCents = maxOf(100L, cents),
                        maxAmountCents = null,
                        sortOrder = SearchSortOrder.AMOUNT_DESC
                    )
                    showLargeThresholdDialog = false
                }) { Text("筛选", color = DesignTokens.Colors.accent) }
            },
            dismissButton = { TextButton(onClick = { showLargeThresholdDialog = false }) { Text("取消") } }
        )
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
        val exp = selectedTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        val inc = selectedTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val dates = selectedTxs.map { it.dateKey }.sorted()
        val range = if (dates.isEmpty()) "-" else "${dates.first()} — ${dates.last()}"
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            containerColor = DesignTokens.Colors.surface,
            title = { Text("确定删除选中的 ${selectedIds.size} 笔账单？") },
            text = {
                Text("支出 ${AmountParser.formatFixedTwoDecimals(exp, false, true)}，收入 ${AmountParser.formatFixedTwoDecimals(inc, false, true)}\n范围：$range")
            },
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
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SearchFilterChip(label: String, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(DesignTokens.Colors.selection)
            .clickable(onClick = onRemove)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = DesignTokens.Typography.caption, color = DesignTokens.Colors.primaryText)
        Text("×", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.secondaryText)
    }
}

@Composable
private fun ShortcutButton(title: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(DesignTokens.Radius.sm))
            .background(DesignTokens.Colors.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(title, style = DesignTokens.Typography.caption, color = DesignTokens.Colors.primaryText)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchResultRow(
    tx: TransactionRecord,
    state: LedgerUiState,
    showDate: Boolean,
    isMultiSelect: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val cat = state.categoriesById[tx.categoryId]
    val scene = tx.sceneId?.let { state.scenesById[it]?.name }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (isMultiSelect) {
            Icon(
                imageVector = if (isSelected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isSelected) DesignTokens.Colors.accent else DesignTokens.Colors.tertiaryText,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            if (showDate) {
                Text(DateHelper.formatDotDate(tx.dateKey), fontSize = 10.sp, color = DesignTokens.Colors.tertiaryText)
            }
            TransactionRow(
                transaction = tx,
                categoryName = cat?.name ?: "其他",
                categoryIcon = cat?.icon ?: "other",
                sceneName = scene
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchFilterBottomSheet(
    query: TransactionQuery,
    categories: List<CategoryRecord>,
    scenes: List<LedgerScene>,
    onApply: (TransactionQuery) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf(query) }
    var minText by remember { mutableStateOf(query.minAmountCents?.let { AmountParser.formatCompact(it) } ?: "") }
    var maxText by remember { mutableStateOf(query.maxAmountCents?.let { AmountParser.formatCompact(it) } ?: "") }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DesignTokens.Colors.background) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { draft = TransactionQuery(keyword = draft.keyword); minText = ""; maxText = "" }) {
                    Text("重置", color = DesignTokens.Colors.secondaryText)
                }
                Spacer(modifier = Modifier.weight(1f))
                Text("筛选条件", style = DesignTokens.Typography.sectionTitle)
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    val minC = if (minText.isBlank()) null else try { AmountParser.parseCents(minText) } catch (_: Exception) { null }
                    val maxC = if (maxText.isBlank()) null else try { AmountParser.parseCents(maxText) } catch (_: Exception) { null }
                    val updated = draft.copy(minAmountCents = minC, maxAmountCents = maxC)
                    if (!updated.hasAmountRangeError) onApply(updated)
                }) {
                    Text("查看结果", color = DesignTokens.Colors.accent, fontWeight = FontWeight.SemiBold)
                }
            }

            Text("时间范围", style = DesignTokens.Typography.caption)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    SearchTimeRange.All, SearchTimeRange.Today, SearchTimeRange.ThisWeek,
                    SearchTimeRange.ThisMonth, SearchTimeRange.LastMonth, SearchTimeRange.ThisYear, SearchTimeRange.LastYear
                ).forEach { tr ->
                    val sel = draft.timeRange == tr
                    Text(
                        tr.displayLabel,
                        color = if (sel) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (sel) DesignTokens.Colors.selection else DesignTokens.Colors.surface)
                            .clickable { draft = draft.copy(timeRange = tr) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Text("账单类型", style = DesignTokens.Typography.caption)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchTypeFilter.entries.forEach { tf ->
                    val sel = draft.typeFilter == tf
                    Text(
                        tf.label,
                        color = if (sel) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (sel) DesignTokens.Colors.selection else DesignTokens.Colors.surface)
                            .clickable { draft = draft.copy(typeFilter = tf) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Text("金额范围（元）", style = DesignTokens.Typography.caption)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = minText, onValueChange = { minText = it }, label = { Text("最低") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                Text("—")
                OutlinedTextField(value = maxText, onValueChange = { maxText = it }, label = { Text("最高") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            }

            Text("备注", style = DesignTokens.Typography.caption)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchRemarkFilter.entries.forEach { rf ->
                    val sel = draft.remarkFilter == rf
                    Text(
                        rf.label,
                        color = if (sel) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (sel) DesignTokens.Colors.selection else DesignTokens.Colors.surface)
                            .clickable { draft = draft.copy(remarkFilter = rf) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Text("排序", style = DesignTokens.Typography.caption)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchSortOrder.entries.forEach { so ->
                    val sel = draft.sortOrder == so
                    Text(
                        so.label,
                        color = if (sel) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (sel) DesignTokens.Colors.selection else DesignTokens.Colors.surface)
                            .clickable { draft = draft.copy(sortOrder = so) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Text("分类（多选，含已归档）", style = DesignTokens.Typography.caption)
            val availCats = categories.filter { c ->
                when (draft.typeFilter) {
                    SearchTypeFilter.ALL, SearchTypeFilter.REIMBURSEMENT_RELATED -> true
                    SearchTypeFilter.EXPENSE -> c.type == TransactionType.EXPENSE
                    SearchTypeFilter.INCOME -> c.type == TransactionType.INCOME
                }
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                availCats.forEach { c ->
                    val sel = c.id in draft.categoryIds
                    Text(
                        if (c.archived) "${c.name}(归档)" else c.name,
                        color = if (sel) DesignTokens.Colors.accent else DesignTokens.Colors.primaryText,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (sel) DesignTokens.Colors.selection else DesignTokens.Colors.surface)
                            .clickable {
                                draft = draft.copy(categoryIds = if (sel) draft.categoryIds - c.id else draft.categoryIds + c.id)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Text("场景（多选，含已归档）", style = DesignTokens.Typography.caption)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "未设置场景",
                    color = if (draft.includeUnassignedScene) DesignTokens.Colors.accent else DesignTokens.Colors.primaryText,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (draft.includeUnassignedScene) DesignTokens.Colors.selection else DesignTokens.Colors.surface)
                        .clickable { draft = draft.copy(includeUnassignedScene = !draft.includeUnassignedScene) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
                scenes.forEach { s ->
                    val sel = s.id in draft.sceneIds
                    Text(
                        if (s.archived) "${s.name}(归档)" else s.name,
                        color = if (sel) DesignTokens.Colors.accent else DesignTokens.Colors.primaryText,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (sel) DesignTokens.Colors.selection else DesignTokens.Colors.surface)
                            .clickable {
                                draft = draft.copy(sceneIds = if (sel) draft.sceneIds - s.id else draft.sceneIds + s.id)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun BatchActionBar(
    selectedCount: Int,
    onCategory: () -> Unit,
    onScene: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth().background(DesignTokens.Colors.surface)) {
        HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.75.dp)
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BatchActionButton("分类", Icons.Outlined.GridView, DesignTokens.Colors.primaryText, selectedCount > 0, Modifier.weight(1f), onCategory)
            BatchActionButton("场景", Icons.Outlined.LocalOffer, DesignTokens.Colors.primaryText, selectedCount > 0, Modifier.weight(1f), onScene)
            BatchActionButton("导出", Icons.Outlined.Share, DesignTokens.Colors.primaryText, selectedCount > 0, Modifier.weight(1f), onExport)
            BatchActionButton("删除", Icons.Outlined.Delete, DesignTokens.Colors.destructive, selectedCount > 0, Modifier.weight(1f), onDelete)
        }
    }
}

@Composable
private fun BatchActionButton(
    label: String,
    icon: ImageVector,
    color: androidx.compose.ui.graphics.Color,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.clickable(enabled = enabled, onClick = onClick).padding(vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) color else DesignTokens.Colors.disabled, modifier = Modifier.size(20.dp))
        Text(label, fontSize = 11.sp, color = if (enabled) color else DesignTokens.Colors.disabled)
    }
}

@Composable
fun BatchCategoryDialog(
    state: LedgerUiState,
    selectedIds: Set<String>,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val selectedTxs = state.allTransactions.filter { it.id in selectedIds }
    val hasExpense = selectedTxs.any { it.type == TransactionType.EXPENSE }
    val hasIncome = selectedTxs.any { it.type == TransactionType.INCOME }
    val hasReimb = selectedTxs.any { !it.type.isOrdinaryStatIncluded }
    val mixed = hasExpense && hasIncome
    var targetId by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DesignTokens.Colors.surface,
        title = { Text("批量修改分类") },
        text = {
            if (mixed || hasReimb) {
                Text(if (mixed) "同时选中了支出与收入，请分别处理。" else "报销类型账单受保护，不支持批量修改普通分类。", color = DesignTokens.Colors.expense)
            } else {
                val targetType = if (hasIncome) TransactionType.INCOME else TransactionType.EXPENSE
                val cats = state.allCategories.filter { !it.archived && it.type == targetType }
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    cats.forEach { cat ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { targetId = cat.id }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(cat.name, color = if (targetId == cat.id) DesignTokens.Colors.accent else DesignTokens.Colors.primaryText, modifier = Modifier.weight(1f))
                            if (targetId == cat.id) Text("✓", color = DesignTokens.Colors.accent)
                        }
                    }
                }
            }
        },
        confirmButton = {
            val tid = targetId
            val willModify = if (tid != null) selectedTxs.count { it.categoryId != tid } else 0
            TextButton(enabled = !mixed && !hasReimb && tid != null && willModify > 0, onClick = { tid?.let(onConfirm) }) {
                Text("确认修改 ($willModify)", color = DesignTokens.Colors.accent)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
fun BatchSceneDialog(
    state: LedgerUiState,
    selectedIds: Set<String>,
    onConfirm: (String?, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val selectedTxs = state.allTransactions.filter { it.id in selectedIds }
    var targetSceneId by remember { mutableStateOf<String?>(null) }
    var onlyUnassigned by remember { mutableStateOf(true) }
    val willModify = selectedTxs.count { tx ->
        val isUn = tx.sceneId.isNullOrEmpty()
        if (onlyUnassigned && !isUn) false else tx.sceneId != targetSceneId
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DesignTokens.Colors.surface,
        title = { Text("批量修改场景") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { targetSceneId = null }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("清除场景（未设置）", color = if (targetSceneId == null) DesignTokens.Colors.accent else DesignTokens.Colors.primaryText, modifier = Modifier.weight(1f))
                    if (targetSceneId == null) Text("✓", color = DesignTokens.Colors.accent)
                }
                state.activeScenes.forEach { scene ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { targetSceneId = scene.id }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(scene.name, color = if (targetSceneId == scene.id) DesignTokens.Colors.accent else DesignTokens.Colors.primaryText, modifier = Modifier.weight(1f))
                        if (targetSceneId == scene.id) Text("✓", color = DesignTokens.Colors.accent)
                    }
                }
                HorizontalDivider(color = DesignTokens.Colors.divider)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("仅处理未设置场景的账单", modifier = Modifier.weight(1f), style = DesignTokens.Typography.caption)
                    Switch(checked = onlyUnassigned, onCheckedChange = { onlyUnassigned = it })
                }
            }
        },
        confirmButton = {
            TextButton(enabled = willModify > 0, onClick = { onConfirm(targetSceneId, onlyUnassigned) }) {
                Text("确认修改 ($willModify)", color = DesignTokens.Colors.accent)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
fun BatchExportDialog(
    state: LedgerUiState,
    selectedIds: Set<String>,
    onDone: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val frozenTxs = remember(selectedIds, state.allTransactions) { state.allTransactions.filter { it.id in selectedIds } }
    var includeRemark by remember { mutableStateOf(true) }
    var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }

    val jsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val bytes = pendingBytes; pendingBytes = null
        if (uri != null && bytes != null) {
            scope.launch {
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } }
                onDone("已导出选中 ${frozenTxs.size} 笔账单")
            }
        }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val bytes = pendingBytes; pendingBytes = null
        if (uri != null && bytes != null) {
            scope.launch {
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } }
                onDone("已导出选中 ${frozenTxs.size} 笔账单")
            }
        }
    }

    val exp = frozenTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
    val inc = frozenTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
    val dates = frozenTxs.map { it.dateKey }.sorted()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DesignTokens.Colors.surface,
        title = { Text("批量导出 (${frozenTxs.size} 笔)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("范围：${if (dates.isEmpty()) "-" else "${dates.first()} — ${dates.last()}"}", style = DesignTokens.Typography.caption)
                Text("支出 ${AmountParser.formatFixedTwoDecimals(exp, false, true)} · 收入 ${AmountParser.formatFixedTwoDecimals(inc, false, true)}", style = DesignTokens.Typography.caption)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("CSV 包含备注列", modifier = Modifier.weight(1f))
                    Switch(checked = includeRemark, onCheckedChange = { includeRemark = it })
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = {
                    pendingBytes = BackupEngine.buildUniversalTransactionsJson(frozenTxs, state.allCategories, state.allScenes)
                    jsonLauncher.launch("Balance_Selected_${frozenTxs.size}.json")
                }) { Text("导出 JSON", color = DesignTokens.Colors.accent) }
                TextButton(onClick = {
                    pendingBytes = BackupEngine.buildCsvBytes(frozenTxs, state.categoriesById, state.scenesById, includeRemark)
                    csvLauncher.launch("Balance_Selected_${frozenTxs.size}.csv")
                }) { Text("导出 CSV", color = DesignTokens.Colors.accent) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
