package date.shiverlight.balance.presentation

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.view.WindowManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import date.shiverlight.balance.designsystem.CategoryIcon
import date.shiverlight.balance.designsystem.DesignTokens
import date.shiverlight.balance.domain.AccountCalculator
import date.shiverlight.balance.domain.AccountKind
import date.shiverlight.balance.domain.AccountRecord
import date.shiverlight.balance.domain.AmountParser
import date.shiverlight.balance.domain.DateHelper
import date.shiverlight.balance.domain.TransactionRecord
import date.shiverlight.balance.domain.TransactionType
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AccountsDialog(
    state: LedgerUiState,
    onCreateAccount: suspend (String, AccountKind, String, Long, Boolean) -> AccountRecord,
    onUpdateAccount: suspend (String, String, AccountKind, String, Long, Boolean) -> Unit,
    onSetArchived: suspend (String, Boolean) -> Unit,
    onReorderAccounts: suspend (List<String>) -> Unit,
    onOpenPrivateSpace: () -> Unit,
    onOpenTransfer: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var showEditor by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<AccountRecord?>(null) }
    var selectedAccount by remember { mutableStateOf<AccountRecord?>(null) }
    var showArchived by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val viewHeight = LocalView.current.height
    val edgePx = with(LocalDensity.current) { 96.dp.toPx() }
    var sortMode by remember { mutableStateOf(false) }
    var openedId by remember { mutableStateOf<String?>(null) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragDistance by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableFloatStateOf(72f) }
    val sourceIds = state.activeAccounts.map { it.id }
    var displayIds by remember(sourceIds) { mutableStateOf(sourceIds) }
    val displayed = displayIds.mapNotNull { id -> state.activeAccounts.firstOrNull { it.id == id } }
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        if (draggingId == null) openedId = null
    }
    fun moveAccount(id: String, delta: Int) {
        val from = displayIds.indexOf(id)
        val to = (from + delta).coerceIn(0, displayIds.lastIndex)
        if (from < 0 || from == to) return
        val next = displayIds.toMutableList(); next.removeAt(from); next.add(to, id)
        displayIds = next
        scope.launch {
            try { onReorderAccounts(next) }
            catch (error: Exception) { displayIds = sourceIds; errorMsg = error.message }
        }
    }


    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DesignTokens.Colors.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) { Text("关闭", color = DesignTokens.Colors.primaryText) }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "账户",
                    style = DesignTokens.Typography.sectionTitle,
                    modifier = Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = onOpenPrivateSpace
                    )
                )
                Spacer(modifier = Modifier.weight(1f))
                if (state.activeAccounts.size > 1) {
                    TextButton(onClick = { sortMode = !sortMode; openedId = null }) {
                        Text(if (sortMode) "完成" else "排序", color = DesignTokens.Colors.accent)
                    }
                }
                if (state.activeAccounts.size >= 2) {
                    IconButton(onClick = onOpenTransfer) {
                        Icon(Icons.Outlined.SwapHoriz, contentDescription = "转账", tint = DesignTokens.Colors.primaryText)
                    }
                }
                IconButton(onClick = { editingAccount = null; showEditor = true }) {
                    Icon(Icons.Outlined.Add, contentDescription = "新建账户", tint = DesignTokens.Colors.primaryText)
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = DesignTokens.Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DesignTokens.Colors.surface, RoundedCornerShape(DesignTokens.Radius.md))
                            .padding(DesignTokens.Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("净资产", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.secondaryText)
                        Text(
                            text = AmountParser.formatFixedTwoDecimals(state.totalAssetsCents, state.totalAssetsCents < 0L, true),
                            style = DesignTokens.Typography.heroAmount,
                            color = DesignTokens.Colors.primaryText
                        )
                    }
                }

                items(displayed, key = { it.id }) { acc ->
                    val sum = AccountCalculator.summarize(acc, state.allTransactions)
                    ManagementGestureRow(
                        id = acc.id, isOpen = openedId == acc.id, isDragging = draggingId == acc.id,
                        dragEnabled = openedId == null, sortMode = sortMode, canArchive = true,
                        onClick = { if (openedId != null) openedId = null else selectedAccount = acc },
                        onOpen = { openedId = acc.id }, onClose = { openedId = null },
                        onEdit = { editingAccount = acc; showEditor = true },
                        onArchive = { scope.launch {
                            try { onSetArchived(acc.id, true) }
                            catch (error: Exception) { errorMsg = error.message }
                        } },
                        onDragStart = { if (openedId == null) { draggingId = acc.id; dragDistance = 0f } },
                        onDrag = { delta, y ->
                            if (y > viewHeight - edgePx) scope.launch { listState.scrollBy(18f) }
                            if (y < edgePx) scope.launch { listState.scrollBy(-18f) }
                            if (draggingId == acc.id) {
                                dragDistance += delta
                                val from = displayIds.indexOf(acc.id)
                                if (kotlin.math.abs(dragDistance) > rowHeight * 0.55f && from >= 0) {
                                    val to = (from + if (dragDistance > 0) 1 else -1).coerceIn(0, displayIds.lastIndex)
                                    if (to != from) {
                                        val next = displayIds.toMutableList(); next.removeAt(from); next.add(to, acc.id)
                                        displayIds = next; dragDistance += if (dragDistance > 0) -rowHeight else rowHeight
                                    }
                                }
                            }
                        },
                        onDragEnd = {
                            if (draggingId == acc.id) {
                                draggingId = null
                                if (displayIds != sourceIds) scope.launch {
                                    try { onReorderAccounts(displayIds) }
                                    catch (error: Exception) { displayIds = sourceIds; errorMsg = error.message }
                                }
                            }
                        },
                        onMoveUp = { moveAccount(acc.id, -1) },
                        onMoveDown = { moveAccount(acc.id, 1) },
                        onHeight = { rowHeight = it.toFloat() }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .padding(DesignTokens.Spacing.lg),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryIcon(iconKey = acc.icon, contentDescription = acc.name, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(acc.name, style = DesignTokens.Typography.body)
                                    if (acc.isDefault) Text("默认", fontSize = 10.sp, color = DesignTokens.Colors.accent,
                                        modifier = Modifier.background(DesignTokens.Colors.selection, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp))
                                }
                                Text("收入 ${AmountParser.formatCompact(sum.incomeCents)} · 支出 ${AmountParser.formatCompact(sum.expenseCents)}",
                                    style = DesignTokens.Typography.caption, color = DesignTokens.Colors.secondaryText)
                            }
                            Text(AmountParser.formatCompact(sum.balanceCents, includeCurrencySymbol = true),
                                style = DesignTokens.Typography.bodyAmount,
                                color = if (sum.balanceCents < 0L) DesignTokens.Colors.expense else DesignTokens.Colors.primaryText)
                        }
                    }
                }

                val archived = state.allAccounts.filter { it.archived }
                if (archived.isNotEmpty()) {
                    item {
                        TextButton(onClick = { showArchived = !showArchived }) {
                            Text(if (showArchived) "收起已归档 (${archived.size})" else "已归档账户 (${archived.size})")
                        }
                        if (showArchived) {
                            archived.forEach { acc ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(acc.name, style = DesignTokens.Typography.body, color = DesignTokens.Colors.secondaryText, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { scope.launch { onSetArchived(acc.id, false) } }) {
                                        Text("恢复", color = DesignTokens.Colors.accent)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        AccountEditorDialog(
            existing = editingAccount,
            onSave = { name, kind, initialCents, isDefault ->
                scope.launch {
                    runCatching {
                        val ex = editingAccount
                        if (ex == null) {
                            onCreateAccount(name, kind, kind.defaultIcon, initialCents, isDefault)
                        } else {
                            onUpdateAccount(ex.id, name, kind, kind.defaultIcon, initialCents, isDefault)
                        }
                        showEditor = false
                    }.onFailure { errorMsg = it.message ?: "保存失败" }
                }
            },
            onArchive = editingAccount?.let { ex ->
                {
                    scope.launch {
                        runCatching {
                            onSetArchived(ex.id, true)
                            showEditor = false
                        }.onFailure { errorMsg = it.message ?: "归档失败" }
                    }
                }
            },
            onDismiss = { showEditor = false }
        )
    }

    selectedAccount?.let { acc ->
        AccountDetailDialog(
            account = acc,
            state = state,
            onDismiss = { selectedAccount = null }
        )
    }

    errorMsg?.let { msg ->
        AlertDialog(
            onDismissRequest = { errorMsg = null },
            confirmButton = { TextButton(onClick = { errorMsg = null }) { Text("确定") } },
            title = { Text("提示") },
            text = { Text(msg) }
        )
    }
}

@Composable
private fun AccountEditorDialog(
    existing: AccountRecord?,
    onSave: (String, AccountKind, Long, Boolean) -> Unit,
    onArchive: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var kind by remember { mutableStateOf(existing?.kind ?: AccountKind.WECHAT) }
    var balanceText by remember {
        mutableStateOf(existing?.let { AmountParser.formatCompact(it.initialBalanceCents).replace(",", "") } ?: "0")
    }
    var isDefault by remember { mutableStateOf(existing?.isDefault ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DesignTokens.Colors.surface,
        title = { Text(if (existing == null) "新建账户" else "编辑账户") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("账户名称") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AccountKind.entries.forEach { k ->
                        Text(
                            text = k.displayName,
                            style = DesignTokens.Typography.caption,
                            color = if (kind == k) DesignTokens.Colors.onAccent else DesignTokens.Colors.primaryText,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (kind == k) DesignTokens.Colors.accent else DesignTokens.Colors.background)
                                .clickable { kind = k }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    label = { Text("初始余额（元）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("设为默认账户", modifier = Modifier.weight(1f))
                    Switch(checked = isDefault, onCheckedChange = { isDefault = it })
                }
                if (onArchive != null) {
                    TextButton(onClick = onArchive) {
                        Text("归档此账户", color = DesignTokens.Colors.destructive)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val raw = balanceText.trim()
                val cents = if (raw.isEmpty()) 0L else {
                    val unsigned = raw.removePrefix("-")
                    val parsed = runCatching { AmountParser.parseCents(unsigned) }.getOrNull() ?: return@TextButton
                    if (raw.startsWith("-")) -parsed else parsed
                }
                onSave(name, kind, cents, isDefault)
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun AccountDetailDialog(
    account: AccountRecord,
    state: LedgerUiState,
    onDismiss: () -> Unit
) {
    val source = if (account.isPrivate) state.privateTransactions else state.allTransactions
    val summary = AccountCalculator.summarize(account, source)
    val txs = AccountCalculator.transactionsForAccount(account.id, account.isPrivate, source).sortedByDescending { it.dateEpochMillis }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DesignTokens.Colors.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) { Text("返回") }
                Spacer(modifier = Modifier.weight(1f))
                Text(account.name, style = DesignTokens.Typography.sectionTitle)
                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.width(56.dp))
            }

            LazyColumn(
                modifier = Modifier.weight(1f).padding(horizontal = DesignTokens.Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DesignTokens.Colors.surface, RoundedCornerShape(DesignTokens.Radius.md))
                            .padding(DesignTokens.Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("当前余额", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.secondaryText)
                        Text(
                            text = AmountParser.formatFixedTwoDecimals(summary.balanceCents, summary.balanceCents < 0L, true),
                            style = DesignTokens.Typography.heroAmount
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text("收入 ${AmountParser.formatCompact(summary.incomeCents, includeCurrencySymbol = true)}", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.income)
                            Text("支出 ${AmountParser.formatCompact(summary.expenseCents, includeCurrencySymbol = true)}", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.expense)
                        }
                    }
                }

                items(txs, key = { it.id }) { tx ->
                    val cat = state.categoriesById[tx.categoryId]
                    val accName = if (tx.isPrivate) state.privateAccounts.firstOrNull { it.id == tx.accountId }?.name else state.accountsById[tx.accountId]?.name
                    TransactionRow(
                        transaction = tx,
                        categoryName = if (tx.type == TransactionType.TRANSFER) "转账" else (cat?.name ?: "其他"),
                        categoryIcon = if (tx.type == TransactionType.TRANSFER) "transfer" else (cat?.icon ?: "other"),
                        sceneName = tx.sceneId?.let { state.scenesById[it]?.name },
                        timeText = DateHelper.formatTime(tx.dateEpochMillis, tx.occurredTimeZoneId),
                        accountName = accName,
                        onClick = {}
                    )
                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                }
            }
        }
    }
}

@Composable
fun TransactionDetailDialog(
    transaction: TransactionRecord,
    categoryName: String,
    accountName: String,
    toAccountName: String?,
    sceneName: String?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val timeTitle = when (transaction.type) {
        TransactionType.INCOME -> "收入时间"
        TransactionType.TRANSFER -> "转账时间"
        else -> "消费时间"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DesignTokens.Colors.surface,
        title = { Text("账单详情") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = AmountParser.formatFixedTwoDecimals(
                        if (transaction.type == TransactionType.EXPENSE) -transaction.amount else transaction.amount,
                        transaction.type != TransactionType.TRANSFER,
                        true
                    ),
                    style = DesignTokens.Typography.heroAmount,
                    color = when (transaction.type) {
                        TransactionType.INCOME -> DesignTokens.Colors.income
                        TransactionType.EXPENSE -> DesignTokens.Colors.expense
                        else -> DesignTokens.Colors.primaryText
                    }
                )
                DetailRow("支付账户", if (toAccountName != null) "$accountName → $toAccountName" else accountName)
                DetailRow(timeTitle, DateHelper.formatFullDateTime(transaction.occurredAtMillis, transaction.occurredTimeZoneId))
                DetailRow("记录时间", transaction.createdAtMillis?.let { DateHelper.formatFullDateTime(it) } ?: "未知")
                if (transaction.isEdited) {
                    DetailRow("最后修改时间", DateHelper.formatFullDateTime(transaction.updatedAtMillis))
                }
                if (!sceneName.isNullOrEmpty()) DetailRow("场景", sceneName)
                if (!transaction.remark.isNullOrEmpty()) DetailRow("备注", transaction.remark)
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { onDismiss(); onDelete() }) { Text("删除", color = DesignTokens.Colors.destructive) }
                TextButton(onClick = { onDismiss(); onEdit() }) { Text("编辑", color = DesignTokens.Colors.accent) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = DesignTokens.Typography.caption, color = DesignTokens.Colors.secondaryText, modifier = Modifier.weight(1f))
        Text(value, style = DesignTokens.Typography.captionAmount, color = DesignTokens.Colors.primaryText)
    }
}

@Composable
fun PrivateSpaceDialog(
    state: LedgerUiState,
    onSetupPasscode: (String) -> Unit,
    onUnlockPasscode: (String) -> Boolean,
    onUnlockBiometrics: () -> Unit,
    onLock: () -> Unit,
    onSetBiometrics: (Boolean) -> Unit,
    onSetHideEntry: (Boolean) -> Unit,
    onCreatePrivateAccount: (String, AccountKind, String, Long, Boolean) -> Unit,
    onSavePrivateTransaction: (String?, TransactionType, Long, String, String?, Long, String?, String?, String?) -> Unit,
    onDeletePrivateTransaction: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var passcode by remember { mutableStateOf("") }
    var confirmPasscode by remember { mutableStateOf("") }
    var authError by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showCreateAccount by remember { mutableStateOf(false) }
    var showPrivateTxEditor by remember { mutableStateOf(false) }

    // FLAG_SECURE & auto-lock on background
    DisposableEffect(lifecycleOwner) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                onLock()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            lifecycleOwner.lifecycle.removeObserver(observer)
            onLock()
        }
    }

    Dialog(onDismissRequest = { onLock(); onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DesignTokens.Colors.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { onLock(); onDismiss() }) { Text("退出") }
                Spacer(modifier = Modifier.weight(1f))
                Text("私密空间", style = DesignTokens.Typography.sectionTitle)
                Spacer(modifier = Modifier.weight(1f))
                if (state.isPrivateUnlocked) {
                    TextButton(onClick = onLock) { Text("锁定") }
                    IconButton(onClick = { showPrivateTxEditor = true }) {
                        Icon(Icons.Outlined.Add, contentDescription = "私密记账")
                    }
                } else {
                    Spacer(modifier = Modifier.width(56.dp))
                }
            }

            if (!state.isPrivateUnlocked) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = DesignTokens.Colors.accent, modifier = Modifier.size(36.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(if (state.hasPrivatePasscode) "解锁私密空间" else "设置私密空间密码", style = DesignTokens.Typography.sectionTitle)
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = passcode,
                        onValueChange = { passcode = it },
                        label = { Text("至少 4 位密码") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    if (!state.hasPrivatePasscode) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = confirmPasscode,
                            onValueChange = { confirmPasscode = it },
                            label = { Text("确认密码") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                    }
                    authError?.let {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(it, style = DesignTokens.Typography.caption, color = DesignTokens.Colors.expense)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            authError = null
                            if (state.hasPrivatePasscode) {
                                if (onUnlockPasscode(passcode)) passcode = "" else authError = "密码错误"
                            } else {
                                if (passcode.length < 4) { authError = "密码至少需要 4 位"; return@Button }
                                if (passcode != confirmPasscode) { authError = "两次密码不一致"; return@Button }
                                onSetupPasscode(passcode)
                                passcode = ""; confirmPasscode = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DesignTokens.Colors.accent)
                    ) {
                        Text(if (state.hasPrivatePasscode) "解锁" else "设置并进入")
                    }
                    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                    if (state.hasPrivatePasscode && state.privateBiometricsEnabled && km?.isDeviceSecure == true) {
                        TextButton(onClick = onUnlockBiometrics) {
                            Text("快捷设备认证解锁", color = DesignTokens.Colors.accent)
                        }
                    }
                }
            } else {
                val totalAssets = AccountCalculator.totalAssetsCents(state.privateAccounts, state.privateTransactions)
                val exp = state.privateTransactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
                val inc = state.privateTransactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
                val q = searchQuery.trim().lowercase()
                val filtered = if (q.isEmpty()) state.privateTransactions else state.privateTransactions.filter {
                    (it.remark?.lowercase()?.contains(q) == true) ||
                        (state.categoriesById[it.categoryId]?.name?.lowercase()?.contains(q) == true)
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).padding(horizontal = DesignTokens.Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DesignTokens.Colors.surface, RoundedCornerShape(DesignTokens.Radius.md))
                                .padding(DesignTokens.Spacing.lg)
                        ) {
                            Text("私密净资产", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.secondaryText)
                            Text(AmountParser.formatFixedTwoDecimals(totalAssets, totalAssets < 0L, true), style = DesignTokens.Typography.heroAmount)
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Text("收入 ${AmountParser.formatCompact(inc, includeCurrencySymbol = true)}", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.income)
                                Text("支出 ${AmountParser.formatCompact(exp, includeCurrencySymbol = true)}", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.expense)
                            }
                        }
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("私密账户 (${state.activePrivateAccounts.size})", style = DesignTokens.Typography.sectionTitle, modifier = Modifier.weight(1f))
                            TextButton(onClick = { showCreateAccount = true }) { Text("新建") }
                        }
                        state.activePrivateAccounts.forEach { acc ->
                            val sum = AccountCalculator.summarize(acc, state.privateTransactions)
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                Text(acc.name, style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
                                Text(AmountParser.formatCompact(sum.balanceCents, includeCurrencySymbol = true), style = DesignTokens.Typography.bodyAmount)
                            }
                        }
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("允许设备快捷解锁", modifier = Modifier.weight(1f))
                            Switch(checked = state.privateBiometricsEnabled, onCheckedChange = onSetBiometrics)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("隐藏「私密空间」设置入口", modifier = Modifier.weight(1f))
                            Switch(checked = state.hidePrivateEntry, onCheckedChange = onSetHideEntry)
                        }
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("搜索私密账单") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                    items(filtered, key = { it.id }) { tx ->
                        val cat = state.categoriesById[tx.categoryId]
                        val accName = state.privateAccounts.firstOrNull { it.id == tx.accountId }?.name
                        TransactionRow(
                            transaction = tx,
                            categoryName = if (tx.type == TransactionType.TRANSFER) "转账" else (cat?.name ?: "其他"),
                            categoryIcon = if (tx.type == TransactionType.TRANSFER) "transfer" else (cat?.icon ?: "other"),
                            sceneName = null,
                            timeText = DateHelper.formatTime(tx.dateEpochMillis, tx.occurredTimeZoneId),
                            accountName = accName,
                            onClick = {},
                            onLongClick = { onDeletePrivateTransaction(tx.id) }
                        )
                    }
                }
            }
        }
    }

    if (showCreateAccount) {
        AccountEditorDialog(
            existing = null,
            onSave = { name, kind, initialCents, isDefault ->
                onCreatePrivateAccount(name, kind, kind.defaultIcon, initialCents, isDefault)
                showCreateAccount = false
            },
            onArchive = null,
            onDismiss = { showCreateAccount = false }
        )
    }

    if (showPrivateTxEditor) {
        var amountStr by remember { mutableStateOf("") }
        var remarkStr by remember { mutableStateOf("") }
        var txType by remember { mutableStateOf(TransactionType.EXPENSE) }
        var accId by remember { mutableStateOf(state.defaultPrivateAccount?.id ?: AccountRecord.DEFAULT_PRIVATE_ID) }
        AlertDialog(
            onDismissRequest = { showPrivateTxEditor = false },
            containerColor = DesignTokens.Colors.surface,
            title = { Text("私密记账") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(TransactionType.EXPENSE, TransactionType.INCOME).forEach { t ->
                            Text(
                                text = t.displayName,
                                color = if (txType == t) DesignTokens.Colors.onAccent else DesignTokens.Colors.primaryText,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (txType == t) DesignTokens.Colors.accent else DesignTokens.Colors.background)
                                    .clickable { txType = t }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text("金额（元）") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(value = remarkStr, onValueChange = { remarkStr = it }, label = { Text("备注") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cents = runCatching { AmountParser.parseCents(amountStr) }.getOrNull() ?: return@TextButton
                    if (cents <= 0L) return@TextButton
                    val fallbackCat = if (txType == TransactionType.INCOME) "cat_income_other" else "cat_expense_other"
                    onSavePrivateTransaction(null, txType, cents, fallbackCat, null, System.currentTimeMillis(), remarkStr, accId, null)
                    showPrivateTxEditor = false
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showPrivateTxEditor = false }) { Text("取消") } }
        )
    }
}
