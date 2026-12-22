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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import date.shiverlight.balance.data.CategoryValidationException
import date.shiverlight.balance.data.DefaultCategories
import date.shiverlight.balance.designsystem.CategoryIcon
import date.shiverlight.balance.designsystem.DesignTokens
import date.shiverlight.balance.designsystem.allCategoryIconKeys
import date.shiverlight.balance.domain.CategoryRecord
import date.shiverlight.balance.domain.TransactionType
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryManagementSheet(
    state: LedgerUiState,
    initialType: TransactionType = TransactionType.EXPENSE,
    initialEditCategory: CategoryRecord? = null,
    onCreateCategory: suspend (String, TransactionType, String) -> CategoryRecord,
    onUpdateCategory: suspend (String, String, String) -> Unit,
    onArchiveCategory: suspend (String) -> Unit,
    onRestoreCategory: suspend (String) -> Unit,
    onMoveCategory: (TransactionType, String, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var selectedType by remember { mutableStateOf(if (initialType == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf(initialEditCategory) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val activeList = state.allCategories.filter { !it.archived && it.type == selectedType }.sortedBy { it.sortOrder }
    val archivedList = state.allCategories.filter { it.archived && it.type == selectedType }.sortedBy { it.sortOrder }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("完成", color = DesignTokens.Colors.accent)
                }
                Spacer(modifier = Modifier.weight(1f))
                Text("分类管理", style = DesignTokens.Typography.sectionTitle)
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = { showCreateDialog = true; errorMsg = null }) {
                    Icon(Icons.Outlined.Add, contentDescription = "新增分类", tint = DesignTokens.Colors.accent)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DesignTokens.Colors.divider.copy(alpha = 0.4f), RoundedCornerShape(DesignTokens.Radius.sm))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(TransactionType.EXPENSE to "支出分类", TransactionType.INCOME to "收入分类").forEach { (type, label) ->
                    val active = selectedType == type
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (active) DesignTokens.Colors.paper else Color.Transparent)
                            .clickable { selectedType = type }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (active) DesignTokens.Colors.primaryText else DesignTokens.Colors.secondaryText,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                }
            }

            errorMsg?.let { msg ->
                Text(msg, style = DesignTokens.Typography.caption, color = DesignTokens.Colors.expense)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
            ) {
                activeList.forEachIndexed { idx, cat ->
                    val isFallback = cat.id == DefaultCategories.OTHER_EXPENSE_ID || cat.id == DefaultCategories.OTHER_INCOME_ID
                    var menuExpanded by remember { mutableStateOf(false) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingCategory = cat }
                            .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryIcon(iconKey = cat.icon, contentDescription = cat.name, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(DesignTokens.Spacing.md))
                        Text(cat.name, style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
                        if (isFallback) {
                            Text("默认兜底", style = DesignTokens.Typography.caption)
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        if (activeList.size > 1) {
                            IconButton(
                                onClick = { onMoveCategory(selectedType, cat.id, -1) },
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
                                onClick = { onMoveCategory(selectedType, cat.id, 1) },
                                enabled = idx < activeList.lastIndex,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.ArrowDownward,
                                    contentDescription = "下移",
                                    tint = if (idx < activeList.lastIndex) DesignTokens.Colors.secondaryText else DesignTokens.Colors.divider,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Box {
                            TextButton(onClick = { menuExpanded = true }) {
                                Text("操作", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.secondaryText)
                            }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                DropdownMenuItem(
                                    text = { Text("编辑") },
                                    onClick = { menuExpanded = false; editingCategory = cat }
                                )
                                if (!isFallback) {
                                    DropdownMenuItem(
                                        text = { Text("归档") },
                                        onClick = {
                                            menuExpanded = false
                                            scope.launch {
                                                try {
                                                    onArchiveCategory(cat.id)
                                                    errorMsg = null
                                                } catch (e: Exception) {
                                                    errorMsg = e.message
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (idx < activeList.lastIndex) {
                        HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    }
                }
            }

            if (archivedList.isNotEmpty()) {
                Text("已归档分类", style = DesignTokens.Typography.caption)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                ) {
                    archivedList.forEachIndexed { idx, cat ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryIcon(
                                iconKey = cat.icon,
                                contentDescription = cat.name,
                                tint = DesignTokens.Colors.secondaryText,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(DesignTokens.Spacing.md))
                            Text(cat.name, style = DesignTokens.Typography.body, color = DesignTokens.Colors.secondaryText, modifier = Modifier.weight(1f))
                            TextButton(onClick = { scope.launch { onRestoreCategory(cat.id) } }) {
                                Text("恢复", color = DesignTokens.Colors.accent)
                            }
                        }
                        if (idx < archivedList.lastIndex) {
                            HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CategoryEditorDialog(
            existing = null,
            type = selectedType,
            onDismiss = { showCreateDialog = false },
            onSave = { name, icon ->
                onCreateCategory(name, selectedType, icon)
                showCreateDialog = false
            },
            onRestoreArchived = { archived ->
                onRestoreCategory(archived.id)
                showCreateDialog = false
            }
        )
    }

    editingCategory?.let { cat ->
        CategoryEditorDialog(
            existing = cat,
            type = cat.type,
            onDismiss = { editingCategory = null },
            onSave = { name, icon ->
                onUpdateCategory(cat.id, name, icon)
                editingCategory = null
            },
            onRestoreArchived = { archived ->
                onRestoreCategory(archived.id)
                editingCategory = null
            }
        )
    }
}

@Composable
private fun CategoryEditorDialog(
    existing: CategoryRecord?,
    type: TransactionType,
    onDismiss: () -> Unit,
    onSave: suspend (String, String) -> Unit,
    onRestoreArchived: suspend (CategoryRecord) -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var selectedIcon by remember { mutableStateOf(existing?.icon ?: "other") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var duplicateArchived by remember { mutableStateOf<CategoryRecord?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DesignTokens.Colors.paper,
        title = { Text(if (existing == null) "新增${type.displayName}分类" else "编辑分类") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("分类名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("图标选择", style = DesignTokens.Typography.caption)
                val rows = allCategoryIconKeys.chunked(5)
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        row.forEach { key ->
                            val selected = selectedIcon == key
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(DesignTokens.Radius.sm))
                                    .background(if (selected) DesignTokens.Colors.selection else DesignTokens.Colors.background)
                                    .border(
                                        0.75.dp,
                                        if (selected) DesignTokens.Colors.accent else DesignTokens.Colors.divider,
                                        RoundedCornerShape(DesignTokens.Radius.sm)
                                    )
                                    .clickable { selectedIcon = key }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CategoryIcon(
                                    iconKey = key,
                                    contentDescription = key,
                                    tint = if (selected) DesignTokens.Colors.accent else DesignTokens.Colors.primaryText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        repeat(5 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
                errorMsg?.let { Text(it, style = DesignTokens.Typography.caption, color = DesignTokens.Colors.expense) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    try {
                        onSave(name, selectedIcon)
                    } catch (e: CategoryValidationException.DuplicateArchivedName) {
                        duplicateArchived = e.archivedCategory
                    } catch (e: Exception) {
                        errorMsg = e.message
                    }
                }
            }) { Text("保存", color = DesignTokens.Colors.accent) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = DesignTokens.Colors.secondaryText) }
        }
    )

    duplicateArchived?.let { candidate ->
        AlertDialog(
            onDismissRequest = { duplicateArchived = null },
            containerColor = DesignTokens.Colors.paper,
            title = { Text("发现同名已归档分类") },
            text = { Text("「${candidate.name}」曾被归档，是否直接恢复？") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        onRestoreArchived(candidate)
                        duplicateArchived = null
                    }
                }) { Text("恢复该分类", color = DesignTokens.Colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { duplicateArchived = null }) { Text("取消", color = DesignTokens.Colors.secondaryText) }
            }
        )
    }
}
