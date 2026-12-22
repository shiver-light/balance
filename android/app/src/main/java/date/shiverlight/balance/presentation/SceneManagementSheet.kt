package date.shiverlight.balance.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import date.shiverlight.balance.data.BatchScenePreview
import date.shiverlight.balance.data.SceneValidationException
import date.shiverlight.balance.designsystem.DesignTokens
import date.shiverlight.balance.domain.DateHelper
import date.shiverlight.balance.domain.LedgerScene
import kotlinx.coroutines.launch

private enum class ScenePage {
    MAIN, ARCHIVED, BATCH
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SceneManagementSheet(
    state: LedgerUiState,
    onSetActiveScene: (String?) -> Unit,
    onCreateScene: suspend (String) -> LedgerScene,
    onRenameScene: suspend (String, String) -> Unit,
    onArchiveScene: suspend (String) -> Unit,
    onRestoreScene: suspend (String) -> Unit,
    onMoveScene: (String, Int) -> Unit,
    onPreviewBatch: suspend (String, String, Boolean) -> BatchScenePreview,
    onExecuteBatch: suspend (String, String, String?, Boolean) -> Int,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var page by remember { mutableStateOf(ScenePage.MAIN) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var renamingScene by remember { mutableStateOf<LedgerScene?>(null) }
    var renameText by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var duplicateArchivedCandidate by remember { mutableStateOf<LedgerScene?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DesignTokens.Colors.background
    ) {
        when (page) {
            ScenePage.MAIN -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = DesignTokens.Spacing.lg)
                        .padding(bottom = DesignTokens.Spacing.xxl),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("完成", color = DesignTokens.Colors.accent)
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text("场景管理", style = DesignTokens.Typography.sectionTitle)
                        Spacer(modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            newName = ""
                            validationError = null
                            showCreateDialog = true
                        }) {
                            Icon(Icons.Outlined.Add, contentDescription = "新建场景", tint = DesignTokens.Colors.accent)
                        }
                    }

                    validationError?.let { err ->
                        Text(err, style = DesignTokens.Typography.caption, color = DesignTokens.Colors.expense)
                    }

                    if (state.activeScenes.isEmpty()) {
                        Text(
                            text = "暂无场景，点击右上角 ＋ 创建",
                            style = DesignTokens.Typography.body,
                            color = DesignTokens.Colors.secondaryText,
                            modifier = Modifier.padding(vertical = DesignTokens.Spacing.md)
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                        ) {
                            state.activeScenes.forEachIndexed { idx, scene ->
                                val isCurrent = state.activeSceneId == scene.id
                                var menuExpanded by remember { mutableStateOf(false) }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSetActiveScene(if (isCurrent) null else scene.id)
                                        }
                                        .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.md),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = scene.name,
                                        style = DesignTokens.Typography.body,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isCurrent) {
                                        Text(
                                            text = "当前",
                                            style = DesignTokens.Typography.caption,
                                            color = DesignTokens.Colors.accent
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                    }
                                    if (state.activeScenes.size > 1) {
                                        IconButton(
                                            onClick = { onMoveScene(scene.id, -1) },
                                            enabled = idx > 0,
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.ArrowUpward,
                                                contentDescription = "上移",
                                                tint = if (idx > 0) DesignTokens.Colors.secondaryText else DesignTokens.Colors.divider,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onMoveScene(scene.id, 1) },
                                            enabled = idx < state.activeScenes.lastIndex,
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.ArrowDownward,
                                                contentDescription = "下移",
                                                tint = if (idx < state.activeScenes.lastIndex) DesignTokens.Colors.secondaryText else DesignTokens.Colors.divider,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Box {
                                        TextButton(onClick = { menuExpanded = true }) {
                                            Text("操作", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.secondaryText)
                                        }
                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text(if (isCurrent) "取消当前场景" else "设为当前场景") },
                                                onClick = {
                                                    menuExpanded = false
                                                    onSetActiveScene(if (isCurrent) null else scene.id)
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("重命名") },
                                                onClick = {
                                                    menuExpanded = false
                                                    renamingScene = scene
                                                    renameText = scene.name
                                                    validationError = null
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("归档") },
                                                onClick = {
                                                    menuExpanded = false
                                                    scope.launch { onArchiveScene(scene.id) }
                                                }
                                            )
                                        }
                                    }
                                }
                                if (idx < state.activeScenes.lastIndex) {
                                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.75.dp)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                            .clickable { page = ScenePage.ARCHIVED }
                            .padding(DesignTokens.Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("已归档场景", style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
                        if (state.archivedScenes.isNotEmpty()) {
                            Text("${state.archivedScenes.size}", style = DesignTokens.Typography.caption)
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = DesignTokens.Colors.secondaryText)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                            .clickable { page = ScenePage.BATCH }
                            .padding(DesignTokens.Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("批量设置账单场景", style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
                        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = DesignTokens.Colors.secondaryText)
                    }
                }
            }

            ScenePage.ARCHIVED -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = DesignTokens.Spacing.lg)
                        .padding(bottom = DesignTokens.Spacing.xxl),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { page = ScenePage.MAIN }) {
                            Icon(Icons.Outlined.ChevronLeft, contentDescription = "返回")
                        }
                        Text("已归档场景", style = DesignTokens.Typography.sectionTitle)
                    }
                    if (state.archivedScenes.isEmpty()) {
                        Text("暂无已归档场景", style = DesignTokens.Typography.body, color = DesignTokens.Colors.secondaryText)
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                        ) {
                            state.archivedScenes.forEachIndexed { idx, scene ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.md),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(scene.name, style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { scope.launch { onRestoreScene(scene.id) } }) {
                                        Text("恢复", color = DesignTokens.Colors.accent)
                                    }
                                }
                                if (idx < state.archivedScenes.lastIndex) {
                                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                                }
                            }
                        }
                    }
                }
            }

            ScenePage.BATCH -> {
                BatchSceneAssignmentView(
                    state = state,
                    onBack = { page = ScenePage.MAIN },
                    onPreviewBatch = onPreviewBatch,
                    onExecuteBatch = onExecuteBatch
                )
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
                            onCreateScene(newName)
                            validationError = null
                            showCreateDialog = false
                        } catch (e: SceneValidationException.DuplicateArchivedName) {
                            showCreateDialog = false
                            duplicateArchivedCandidate = e.archivedScene
                        } catch (e: Exception) {
                            validationError = e.message
                            showCreateDialog = false
                        }
                    }
                }) {
                    Text("创建", color = DesignTokens.Colors.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("取消", color = DesignTokens.Colors.secondaryText)
                }
            }
        )
    }

    renamingScene?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingScene = null },
            containerColor = DesignTokens.Colors.paper,
            title = { Text("重命名场景") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            onRenameScene(target.id, renameText)
                            validationError = null
                        } catch (e: SceneValidationException.DuplicateArchivedName) {
                            duplicateArchivedCandidate = e.archivedScene
                        } catch (e: Exception) {
                            validationError = e.message
                        }
                        renamingScene = null
                    }
                }) {
                    Text("保存", color = DesignTokens.Colors.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingScene = null }) {
                    Text("取消", color = DesignTokens.Colors.secondaryText)
                }
            }
        )
    }

    duplicateArchivedCandidate?.let { candidate ->
        AlertDialog(
            onDismissRequest = { duplicateArchivedCandidate = null },
            containerColor = DesignTokens.Colors.paper,
            title = { Text("发现同名已归档场景") },
            text = { Text("「${candidate.name}」曾被归档，是否直接恢复？") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        onRestoreScene(candidate.id)
                        duplicateArchivedCandidate = null
                        validationError = null
                    }
                }) {
                    Text("恢复该场景", color = DesignTokens.Colors.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { duplicateArchivedCandidate = null }) {
                    Text("取消", color = DesignTokens.Colors.secondaryText)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BatchSceneAssignmentView(
    state: LedgerUiState,
    onBack: () -> Unit,
    onPreviewBatch: suspend (String, String, Boolean) -> BatchScenePreview,
    onExecuteBatch: suspend (String, String, String?, Boolean) -> Int
) {
    val scope = rememberCoroutineScope()
    val monthStartKey = DateHelper.makeDateKey(state.currentYear, state.currentMonth, 1)
    var startMillis by remember { mutableStateOf(DateHelper.epochMillisFromDateKey(monthStartKey)) }
    var endMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var targetSceneId by remember { mutableStateOf(state.activeSceneId ?: state.activeScenes.firstOrNull()?.id) }
    var clearExisting by remember { mutableStateOf(false) }
    var onlyUnassigned by remember { mutableStateOf(true) }
    var preview by remember { mutableStateOf(BatchScenePreview(0, 0)) }
    var resultMsg by remember { mutableStateOf<String?>(null) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }

    val startKey = minOf(DateHelper.dateKey(startMillis), DateHelper.dateKey(endMillis))
    val endKey = maxOf(DateHelper.dateKey(startMillis), DateHelper.dateKey(endMillis))
    val effectiveTargetId = if (clearExisting) null else targetSceneId
    val targetName = if (clearExisting) "清除已有场景" else (targetSceneId?.let { state.scenesById[it]?.name } ?: "请选择场景")
    val canExecute = preview.totalMatchingCount > 0 && (clearExisting || targetSceneId != null)

    LaunchedEffect(startKey, endKey, onlyUnassigned) {
        preview = onPreviewBatch(startKey, endKey, onlyUnassigned)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.Spacing.lg)
            .padding(bottom = DesignTokens.Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Outlined.ChevronLeft, contentDescription = "返回")
            }
            Text("批量设置账单场景", style = DesignTokens.Typography.sectionTitle)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                .clickable { pickingStart = true }
                .padding(DesignTokens.Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("开始日期", style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
            Text(DateHelper.dateKey(startMillis), style = DesignTokens.Typography.bodyAmount, color = DesignTokens.Colors.accent)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                .clickable { pickingEnd = true }
                .padding(DesignTokens.Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("结束日期", style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
            Text(DateHelper.dateKey(endMillis), style = DesignTokens.Typography.bodyAmount, color = DesignTokens.Colors.accent)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                .padding(horizontal = DesignTokens.Spacing.md, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("清除已有场景", style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
            Switch(
                checked = clearExisting,
                onCheckedChange = {
                    clearExisting = it
                    if (it) onlyUnassigned = false
                }
            )
        }

        if (!clearExisting) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                    .padding(DesignTokens.Spacing.md),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("目标场景", style = DesignTokens.Typography.caption)
                if (state.activeScenes.isEmpty()) {
                    Text("请先创建至少一个可用场景", style = DesignTokens.Typography.caption)
                } else {
                    state.activeScenes.forEach { scene ->
                        val selected = targetSceneId == scene.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (selected) DesignTokens.Colors.selection else DesignTokens.Colors.background)
                                .clickable { targetSceneId = scene.id }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                scene.name,
                                style = DesignTokens.Typography.body,
                                color = if (selected) DesignTokens.Colors.accent else DesignTokens.Colors.primaryText
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                    .padding(horizontal = DesignTokens.Spacing.md, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("仅处理未设置场景的账单", style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
                Switch(checked = onlyUnassigned, onCheckedChange = { onlyUnassigned = it })
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                .border(0.75.dp, DesignTokens.Colors.divider, RoundedCornerShape(DesignTokens.Radius.sm))
                .padding(DesignTokens.Spacing.md),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("${startKey.replace("-", ".")} — ${endKey.replace("-", ".")}", style = DesignTokens.Typography.captionAmount)
            Text("目标操作：$targetName", style = DesignTokens.Typography.body)
            Text("待更新：${preview.totalMatchingCount} 笔", style = DesignTokens.Typography.bodyAmount, color = DesignTokens.Colors.accent)
            if (!onlyUnassigned || clearExisting) {
                Text("其中将覆盖/清除已有场景：${preview.overwriteCount} 笔", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.expense)
            }
        }

        resultMsg?.let { msg ->
            Text(msg, style = DesignTokens.Typography.body, color = DesignTokens.Colors.income)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(DesignTokens.Radius.sm))
                .background(if (canExecute) DesignTokens.Colors.accent else DesignTokens.Colors.divider)
                .clickable(enabled = canExecute) {
                    if (preview.overwriteCount > 0 || clearExisting) {
                        showConfirmDialog = true
                    } else {
                        scope.launch {
                            val updated = onExecuteBatch(startKey, endKey, effectiveTargetId, onlyUnassigned)
                            resultMsg = "已更新 $updated 笔账单的场景。"
                            preview = onPreviewBatch(startKey, endKey, onlyUnassigned)
                        }
                    }
                }
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("执行批量更新", color = DesignTokens.Colors.paper, fontWeight = FontWeight.Medium)
        }
    }

    if (pickingStart || pickingEnd) {
        val initial = if (pickingStart) startMillis else endMillis
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { pickingStart = false; pickingEnd = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { utc ->
                        val k = DateHelper.dateKey(utc, java.time.ZoneOffset.UTC)
                        val local = DateHelper.epochMillisFromDateKey(k)
                        if (pickingStart) startMillis = local else endMillis = local
                    }
                    pickingStart = false
                    pickingEnd = false
                }) { Text("确定", color = DesignTokens.Colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { pickingStart = false; pickingEnd = false }) {
                    Text("取消", color = DesignTokens.Colors.secondaryText)
                }
            }
        ) { DatePicker(state = pickerState) }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            containerColor = DesignTokens.Colors.paper,
            title = { Text("确认批量更新") },
            text = {
                Text(
                    if (clearExisting) "将清除所选日期范围内 ${preview.overwriteCount} 笔账单的场景关联，是否继续？"
                    else "共有 ${preview.overwriteCount} 笔账单已有场景，将被覆盖为「$targetName」，是否继续？"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showConfirmDialog = false
                    scope.launch {
                        val updated = onExecuteBatch(startKey, endKey, effectiveTargetId, onlyUnassigned)
                        resultMsg = "已更新 $updated 笔账单的场景。"
                        preview = onPreviewBatch(startKey, endKey, onlyUnassigned)
                    }
                }) { Text("确认更新", color = DesignTokens.Colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("取消", color = DesignTokens.Colors.secondaryText)
                }
            }
        )
    }
}
