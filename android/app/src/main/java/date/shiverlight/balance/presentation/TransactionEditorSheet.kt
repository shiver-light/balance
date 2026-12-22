package date.shiverlight.balance.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import date.shiverlight.balance.data.DefaultCategories
import date.shiverlight.balance.designsystem.CategoryIcon
import date.shiverlight.balance.designsystem.DesignTokens
import date.shiverlight.balance.domain.AccountRecord
import date.shiverlight.balance.domain.AmountExpressionEngine
import date.shiverlight.balance.domain.AmountExpressionStatus
import date.shiverlight.balance.domain.CategoryRecord
import date.shiverlight.balance.domain.DateHelper
import date.shiverlight.balance.domain.LedgerScene
import date.shiverlight.balance.domain.TransactionRecord
import date.shiverlight.balance.domain.TransactionType
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TransactionEditorSheet(
    existingTransaction: TransactionRecord?,
    initialDateKey: String,
    categories: List<CategoryRecord>,
    activeScenes: List<LedgerScene>,
    allScenesById: Map<String, LedgerScene>,
    initialSceneId: String?,
    initialSceneIsAutoApplied: Boolean,
    todayDateKey: String,
    accounts: List<AccountRecord> = emptyList(),
    initialAccountId: String = AccountRecord.DEFAULT_MAIN_ID,
    onCreateScene: suspend (String) -> LedgerScene,
    onOpenSceneManagement: () -> Unit,
    onOpenCategoryManagement: (TransactionType, CategoryRecord?) -> Unit,
    onDismiss: () -> Unit,
    onSave: (TransactionType, Long, String, String?, Long, String?, String, String?) -> Unit,
    onDelete: ((String) -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val isEditMode = existingTransaction != null
    var selectedType by remember {
        mutableStateOf(existingTransaction?.type ?: TransactionType.EXPENSE)
    }
    val engine = remember(existingTransaction?.id) {
        AmountExpressionEngine(existingTransaction?.amount)
    }
    var exprTick by remember { mutableIntStateOf(0) }
    var selectedCategoryId by remember {
        mutableStateOf(existingTransaction?.categoryId)
    }
    var selectedSceneId by remember {
        mutableStateOf(initialSceneId)
    }
    var isAutoAppliedScene by remember {
        mutableStateOf(initialSceneIsAutoApplied)
    }
    var selectedMillis by remember {
        mutableLongStateOf(
            existingTransaction?.dateEpochMillis
                ?: if (initialDateKey == todayDateKey) System.currentTimeMillis() else DateHelper.epochMillisFromDateKey(initialDateKey)
        )
    }
    var remark by remember {
        mutableStateOf(existingTransaction?.remark ?: "")
    }
    val activeAccounts = remember(accounts) { accounts.filter { !it.archived } }
    var selectedAccountId by remember {
        mutableStateOf(
            existingTransaction?.accountId
                ?: activeAccounts.firstOrNull { it.id == initialAccountId }?.id
                ?: activeAccounts.firstOrNull()?.id
                ?: AccountRecord.DEFAULT_MAIN_ID
        )
    }
    var selectedToAccountId by remember {
        mutableStateOf(
            existingTransaction?.toAccountId
                ?: activeAccounts.firstOrNull { it.id != selectedAccountId }?.id
                ?: ""
        )
    }

    var isEditingRemark by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var continuousFeedback by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showAccountPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var showQuickCreateScene by remember { mutableStateOf(false) }
    var quickSceneName by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    val isOrdinaryType = selectedType == TransactionType.EXPENSE || selectedType == TransactionType.INCOME

    val displayedCategories = remember(categories, selectedType, existingTransaction) {
        val list = categories.filter { !it.archived && it.type == selectedType }
            .sortedBy { it.sortOrder }
            .toMutableList()
        val existingCatId = existingTransaction?.categoryId
        if (existingCatId != null && list.none { it.id == existingCatId }) {
            categories.firstOrNull { it.id == existingCatId }?.let { list.add(it) }
        }
        list
    }
    val categoryPages = remember(displayedCategories) {
        if (displayedCategories.isEmpty()) listOf(emptyList()) else displayedCategories.chunked(8)
    }
    val displayedScenes = remember(activeScenes, existingTransaction, allScenesById) {
        val list = activeScenes.toMutableList()
        val existingSceneId = existingTransaction?.sceneId
        if (existingSceneId != null && list.none { it.id == existingSceneId }) {
            allScenesById[existingSceneId]?.let { list.add(it) }
        }
        list
    }

    @Suppress("UNUSED_VARIABLE")
    val tickRead = exprTick
    val hasUnsavedChanges: Boolean = run {
        val trimmedRemark = remark.trim()
        if (existingTransaction != null) {
            val currentCents = (engine.evaluate() as? AmountExpressionStatus.Valid)?.cents ?: -1L
            selectedType != existingTransaction.type ||
                currentCents != existingTransaction.amount ||
                selectedCategoryId != existingTransaction.categoryId ||
                selectedSceneId != existingTransaction.sceneId ||
                DateHelper.dateKey(selectedMillis) != existingTransaction.dateKey ||
                trimmedRemark != (existingTransaction.remark ?: "")
        } else {
            !engine.isEmpty || trimmedRemark.isNotEmpty()
        }
    }

    fun attemptClose() {
        if (isEditingRemark) {
            isEditingRemark = false
        } else if (hasUnsavedChanges) {
            showDiscardConfirm = true
        } else {
            onDismiss()
        }
    }

    fun submit(continuous: Boolean) {
        if (isSubmitting) return
        when (val status = engine.evaluate()) {
            is AmountExpressionStatus.Valid -> {
                if (DateHelper.isFutureMinute(selectedMillis)) {
                    errorMessage = "不可选择未来时间"
                    return
                }
                if (selectedType == TransactionType.TRANSFER && (selectedToAccountId.isEmpty() || selectedToAccountId == selectedAccountId)) {
                    errorMessage = "请选择不同的转入账户"
                    return
                }
                isSubmitting = true
                val catId = selectedCategoryId ?: DefaultCategories.fallbackCategoryId(selectedType)
                onSave(selectedType, status.cents, catId, selectedSceneId, selectedMillis, remark, selectedAccountId, if (selectedType == TransactionType.TRANSFER) selectedToAccountId else null)
                if (continuous && !isEditMode) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    engine.clear()
                    exprTick++
                    remark = ""
                    selectedCategoryId = null
                    errorMessage = null
                    continuousFeedback = "已记录，可继续输入下一笔"
                    isSubmitting = false
                } else {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    isSubmitting = false
                    onDismiss()
                }
            }
            else -> {
                errorMessage = status.errorMessage
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { attemptClose() },
        sheetState = sheetState,
        dragHandle = null,
        containerColor = DesignTokens.Colors.background
    ) {
        BackHandler {
            attemptClose()
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // Drag indicator & top bar
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp, bottom = 4.dp)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(DesignTokens.Colors.divider)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DesignTokens.Spacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { attemptClose() }) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = DesignTokens.Colors.secondaryText)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = if (isEditMode) "编辑记录" else "记一笔",
                        style = DesignTokens.Typography.sectionTitle
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (!isEditMode) {
                        TextButton(onClick = { submit(continuous = true) }) {
                            Text("记下一笔", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.accent)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(48.dp))
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = DesignTokens.Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
            ) {
                // Expense / Income / Transfer toggle
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (isOrdinaryType || selectedType == TransactionType.TRANSFER) {
                        val types = if (activeAccounts.size >= 2) {
                            listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER)
                        } else {
                            listOf(TransactionType.EXPENSE, TransactionType.INCOME)
                        }
                        Row(
                            modifier = Modifier
                                .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                                .border(0.75.dp, DesignTokens.Colors.divider, RoundedCornerShape(DesignTokens.Radius.sm))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            types.forEach { type ->
                                val active = selectedType == type
                                Box(
                                    modifier = Modifier
                                        .width(72.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (active) DesignTokens.Colors.selection else Color.Transparent)
                                        .clickable {
                                            selectedType = type
                                            if (selectedCategoryId != null && displayedCategories.none { it.id == selectedCategoryId }) {
                                                selectedCategoryId = null
                                            }
                                        }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = type.displayName,
                                        fontSize = 14.sp,
                                        color = if (active) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = selectedType.displayName,
                            style = DesignTokens.Typography.caption,
                            modifier = Modifier
                                .border(0.75.dp, DesignTokens.Colors.divider, RoundedCornerShape(DesignTokens.Radius.sm))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Amount display
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.End
                ) {
                    if (engine.hasOperator) {
                        Text(
                            text = engine.expressionDisplayText,
                            style = DesignTokens.Typography.captionAmount,
                            color = DesignTokens.Colors.secondaryText,
                            maxLines = 1
                        )
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "¥",
                            fontSize = 24.sp,
                            color = DesignTokens.Colors.secondaryText,
                            modifier = Modifier.padding(bottom = 5.dp, end = 4.dp)
                        )
                        Text(
                            text = engine.formattedDisplayAmount,
                            fontSize = 42.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = DesignTokens.Typography.heroAmount,
                            maxLines = 1
                        )
                    }
                }

                if (selectedType == TransactionType.TRANSFER) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("转出 / 转入账户", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.secondaryText)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            activeAccounts.forEach { acc ->
                                val active = acc.id == selectedAccountId
                                Text(
                                    text = "出: ${acc.name}",
                                    style = DesignTokens.Typography.caption,
                                    color = if (active) DesignTokens.Colors.onAccent else DesignTokens.Colors.primaryText,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(DesignTokens.Radius.sm))
                                        .background(if (active) DesignTokens.Colors.accent else DesignTokens.Colors.surface)
                                        .clickable {
                                            selectedAccountId = acc.id
                                            if (selectedToAccountId == acc.id) {
                                                selectedToAccountId = activeAccounts.firstOrNull { it.id != acc.id }?.id ?: ""
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            activeAccounts.filter { it.id != selectedAccountId }.forEach { acc ->
                                val active = acc.id == selectedToAccountId
                                Text(
                                    text = "入: ${acc.name}",
                                    style = DesignTokens.Typography.caption,
                                    color = if (active) DesignTokens.Colors.onAccent else DesignTokens.Colors.primaryText,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(DesignTokens.Radius.sm))
                                        .background(if (active) DesignTokens.Colors.accent else DesignTokens.Colors.surface)
                                        .clickable { selectedToAccountId = acc.id }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                } else {
                    // Category paged 2x4 grid
                    Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("分类", style = DesignTokens.Typography.caption)
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "管理",
                        style = DesignTokens.Typography.caption,
                        color = DesignTokens.Colors.accent,
                        modifier = Modifier
                            .clickable {
                                onDismiss()
                                onOpenCategoryManagement(selectedType, null)
                            }
                            .padding(vertical = 2.dp)
                    )
                }

                val pagerState = rememberPagerState(pageCount = { categoryPages.size })
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth()
                ) { pageIdx ->
                    val pageCats = categoryPages[pageIdx]
                    val rows = pageCats.chunked(4)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                row.forEach { cat ->
                                    val isSelected = selectedCategoryId == cat.id
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(54.dp)
                                            .clip(RoundedCornerShape(DesignTokens.Radius.sm))
                                            .background(if (isSelected) DesignTokens.Colors.selection else DesignTokens.Colors.paper)
                                            .combinedClickable(
                                                onClick = {
                                                    selectedCategoryId = if (isSelected) null else cat.id
                                                },
                                                onLongClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onDismiss()
                                                    onOpenCategoryManagement(selectedType, cat)
                                                }
                                            )
                                            .padding(horizontal = 4.dp)
                                    ) {
                                        CategoryIcon(
                                            iconKey = cat.icon,
                                            contentDescription = cat.name,
                                            tint = if (isSelected) DesignTokens.Colors.accent else DesignTokens.Colors.primaryText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = cat.name,
                                            fontSize = 12.sp,
                                            color = if (isSelected) DesignTokens.Colors.accent else DesignTokens.Colors.primaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                repeat(4 - row.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                if (categoryPages.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(categoryPages.size) { idx ->
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 3.dp)
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(if (idx == pagerState.currentPage) DesignTokens.Colors.accent else DesignTokens.Colors.divider)
                            )
                        }
                    }
                }

                }

                // Scene selector
                if (displayedScenes.isEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("场景", style = DesignTokens.Typography.caption)
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = "添加场景",
                            style = DesignTokens.Typography.caption,
                            color = DesignTokens.Colors.accent,
                            modifier = Modifier
                                .clickable {
                                    quickSceneName = ""
                                    errorMessage = null
                                    showQuickCreateScene = true
                                }
                                .padding(vertical = 2.dp)
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("场景", style = DesignTokens.Typography.caption)
                        SceneTextTab(
                            title = "无",
                            isSelected = selectedSceneId == null,
                            onClick = {
                                selectedSceneId = null
                                isAutoAppliedScene = false
                            },
                            onLongClick = {}
                        )
                        displayedScenes.forEach { scene ->
                            val isSelected = selectedSceneId == scene.id
                            SceneTextTab(
                                title = if (scene.archived) "${scene.name}(已归档)" else scene.name,
                                isSelected = isSelected,
                                onClick = {
                                    selectedSceneId = if (isSelected) null else scene.id
                                    isAutoAppliedScene = false
                                },
                                onLongClick = {
                                    onDismiss()
                                    onOpenSceneManagement()
                                }
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "快速新建场景",
                            tint = DesignTokens.Colors.secondaryText,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable {
                                    quickSceneName = ""
                                    errorMessage = null
                                    showQuickCreateScene = true
                                }
                        )
                    }
                }

                // Single-line Remark & Date
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isEditingRemark) {
                        OutlinedTextField(
                            value = remark,
                            onValueChange = { remark = it },
                            placeholder = { Text("添加备注") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { isEditingRemark = false }),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { isEditingRemark = false }) {
                            Text("完成", color = DesignTokens.Colors.accent)
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { isEditingRemark = true }
                                .padding(vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                tint = DesignTokens.Colors.secondaryText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = remark.ifEmpty { "添加备注" },
                                style = DesignTokens.Typography.body,
                                color = if (remark.isEmpty()) DesignTokens.Colors.secondaryText else DesignTokens.Colors.primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(DesignTokens.Radius.sm))
                            .background(DesignTokens.Colors.paper)
                            .clickable {
                                isEditingRemark = false
                                showDatePicker = true
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarToday,
                            contentDescription = null,
                            tint = DesignTokens.Colors.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = DateHelper.formatEditorDateLabel(
                                DateHelper.dateKey(selectedMillis),
                                todayDateKey
                            ),
                            style = DesignTokens.Typography.captionAmount,
                            color = DesignTokens.Colors.primaryText
                        )
                    }
                }

                // Lightweight time & account entry row
                val curAccountName = accounts.firstOrNull { it.id == selectedAccountId }?.name ?: "日常账户"
                val timeBadge = DateHelper.formatEditorTimeBadge(
                    selectedMillis,
                    DateHelper.dateKey(selectedMillis),
                    todayDateKey
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { isEditingRemark = false; showDatePicker = true }
                    ) {
                        Icon(Icons.Outlined.Schedule, contentDescription = "交易时间", tint = DesignTokens.Colors.secondaryText, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(timeBadge, style = DesignTokens.Typography.captionAmount, color = DesignTokens.Colors.primaryText)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { isEditingRemark = false; showAccountPicker = true }
                    ) {
                        Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = "账户", tint = DesignTokens.Colors.secondaryText, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(curAccountName, style = DesignTokens.Typography.caption, color = DesignTokens.Colors.primaryText)
                    }
                }

                errorMessage?.let { msg ->
                    Text(text = msg, color = DesignTokens.Colors.expense, style = DesignTokens.Typography.caption)
                }
                continuousFeedback?.let { msg ->
                    Text(text = msg, color = DesignTokens.Colors.income, style = DesignTokens.Typography.caption)
                }

                if (existingTransaction != null && onDelete != null) {
                    Text(
                        text = "删除这笔记录",
                        style = DesignTokens.Typography.caption,
                        color = DesignTokens.Colors.expense,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clickable { showDeleteConfirm = true }
                            .padding(vertical = 4.dp)
                    )
                }
            }

            if (!isEditingRemark) {
                CustomNumericKeypad(
                    onDigit = { ch ->
                        errorMessage = null; continuousFeedback = null
                        engine.appendDigit(ch); exprTick++
                    },
                    onDoubleZero = {
                        errorMessage = null; continuousFeedback = null
                        engine.appendDoubleZero(); exprTick++
                    },
                    onDecimal = {
                        errorMessage = null; continuousFeedback = null
                        engine.appendDecimalPoint(); exprTick++
                    },
                    onOperator = { ch ->
                        errorMessage = null; continuousFeedback = null
                        engine.appendOperator(ch); exprTick++
                    },
                    onBackspace = {
                        errorMessage = null; continuousFeedback = null
                        engine.backspace(); exprTick++
                    },
                    onClearAll = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        errorMessage = null; continuousFeedback = null
                        engine.clear(); exprTick++
                    },
                    onConfirmTap = { submit(continuous = false) },
                    onConfirmLongPress = { if (!isEditMode) submit(continuous = true) }
                )
            }
        }
    }

    if (showAccountPicker) {
        AlertDialog(
            onDismissRequest = { showAccountPicker = false },
            containerColor = DesignTokens.Colors.surface,
            title = { Text("选择账户") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    activeAccounts.forEach { acc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedAccountId = acc.id
                                    if (selectedToAccountId == acc.id) {
                                        selectedToAccountId = activeAccounts.firstOrNull { it.id != acc.id }?.id ?: ""
                                    }
                                    showAccountPicker = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(acc.name, style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
                            if (acc.id == selectedAccountId) {
                                Icon(Icons.Outlined.Check, contentDescription = null, tint = DesignTokens.Colors.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAccountPicker = false }) { Text("关闭") } }
        )
    }

    if (showDatePicker) {
        val zone = java.time.ZoneId.systemDefault()
        val initLdt = java.time.Instant.ofEpochMilli(selectedMillis).atZone(zone).toLocalDateTime()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = selectedMillis)
        val timeState = rememberTimePickerState(initialHour = initLdt.hour, initialMinute = initLdt.minute, is24Hour = true)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val pickedKey = pickerState.selectedDateMillis?.let { DateHelper.dateKey(it, java.time.ZoneOffset.UTC) }
                        ?: DateHelper.dateKey(selectedMillis)
                    val candidate = DateHelper.epochMillisFromDateKey(pickedKey, timeState.hour, timeState.minute, zone)
                    if (DateHelper.isFutureMinute(candidate)) {
                        errorMessage = "不可选择未来时间"
                    } else {
                        selectedMillis = candidate
                        errorMessage = null
                        if (!isEditMode && pickedKey != todayDateKey && isAutoAppliedScene) {
                            selectedSceneId = null
                            isAutoAppliedScene = false
                        }
                        showDatePicker = false
                    }
                }) {
                    Text("确定", color = DesignTokens.Colors.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("取消", color = DesignTokens.Colors.secondaryText)
                }
            }
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("现在" to 0, "今天" to 0, "昨天" to -1, "前天" to -2).forEach { (label, offset) ->
                        Text(
                            text = label,
                            style = DesignTokens.Typography.caption,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(DesignTokens.Colors.background)
                                .clickable {
                                    val now = System.currentTimeMillis()
                                    if (label == "现在") {
                                        selectedMillis = now
                                        showDatePicker = false
                                    } else {
                                        val targetDate = java.time.LocalDate.now(zone).plusDays(offset.toLong())
                                        val targetKey = DateHelper.makeDateKey(targetDate.year, targetDate.monthValue, targetDate.dayOfMonth)
                                        val cand = DateHelper.epochMillisFromDateKey(targetKey, timeState.hour, timeState.minute, zone)
                                        selectedMillis = minOf(cand, now)
                                        showDatePicker = false
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                DatePicker(state = pickerState)
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    TimePicker(state = timeState)
                }
            }
        }
    }

    if (showQuickCreateScene) {
        AlertDialog(
            onDismissRequest = { showQuickCreateScene = false },
            containerColor = DesignTokens.Colors.paper,
            title = { Text("添加场景") },
            text = {
                OutlinedTextField(
                    value = quickSceneName,
                    onValueChange = { quickSceneName = it },
                    placeholder = { Text("例如：校内、假期、实习") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            val created = onCreateScene(quickSceneName)
                            selectedSceneId = created.id
                            isAutoAppliedScene = false
                            errorMessage = null
                            showQuickCreateScene = false
                        } catch (e: Exception) {
                            errorMessage = e.message
                            showQuickCreateScene = false
                        }
                    }
                }) { Text("创建", color = DesignTokens.Colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showQuickCreateScene = false }) {
                    Text("取消", color = DesignTokens.Colors.secondaryText)
                }
            }
        )
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            containerColor = DesignTokens.Colors.paper,
            title = { Text("放弃这笔记录？") },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardConfirm = false
                    onDismiss()
                }) { Text("放弃", color = DesignTokens.Colors.expense) }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) {
                    Text("继续编辑", color = DesignTokens.Colors.accent)
                }
            }
        )
    }

    if (showDeleteConfirm && existingTransaction != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = DesignTokens.Colors.paper,
            title = { Text("确认删除这笔账单？") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete?.invoke(existingTransaction.id)
                    onDismiss()
                }) {
                    Text("删除", color = DesignTokens.Colors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("取消", color = DesignTokens.Colors.secondaryText)
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CustomNumericKeypad(
    onDigit: (Char) -> Unit,
    onDoubleZero: () -> Unit,
    onDecimal: () -> Unit,
    onOperator: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
    onConfirmTap: () -> Unit,
    onConfirmLongPress: () -> Unit
) {
    val rows = listOf(
        listOf("1", "2", "3", "DEL"),
        listOf("4", "5", "6", "+"),
        listOf("7", "8", "9", "-"),
        listOf(".", "0", "00", "OK")
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(DesignTokens.Colors.keyboardBackground)
            .padding(horizontal = DesignTokens.Spacing.md, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { key ->
                    val isOk = key == "OK"
                    val bg = if (isOk) DesignTokens.Colors.accent else DesignTokens.Colors.keyboardKey
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(DesignTokens.Radius.sm))
                            .background(bg)
                            .combinedClickable(
                                onClick = {
                                    when (key) {
                                        "DEL" -> onBackspace()
                                        "OK" -> onConfirmTap()
                                        "+" -> onOperator('+')
                                        "-" -> onOperator('-')
                                        "." -> onDecimal()
                                        "00" -> onDoubleZero()
                                        else -> onDigit(key.first())
                                    }
                                },
                                onLongClick = when (key) {
                                    "DEL" -> onClearAll
                                    "OK" -> onConfirmLongPress
                                    else -> null
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        when (key) {
                            "DEL" -> Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Backspace,
                                contentDescription = "退格",
                                tint = DesignTokens.Colors.secondaryText,
                                modifier = Modifier.size(20.dp)
                            )
                            "OK" -> Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = "确认保存",
                                tint = DesignTokens.Colors.onAccent,
                                modifier = Modifier.size(22.dp)
                            )
                            "+" , "-" -> Text(
                                text = key,
                                fontSize = 24.sp,
                                color = DesignTokens.Colors.secondaryText
                            )
                            else -> Text(
                                text = key,
                                fontSize = if (key == "00") 21.sp else 24.sp,
                                color = DesignTokens.Colors.primaryText,
                                style = DesignTokens.Typography.bodyAmount
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SceneTextTab(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 2.dp)
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
            color = if (isSelected) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(1.5.dp)
                .background(if (isSelected) DesignTokens.Colors.accent else Color.Transparent)
        )
    }
}
