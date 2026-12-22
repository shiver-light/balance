package date.shiverlight.balance.presentation

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import date.shiverlight.balance.designsystem.AppThemeId
import date.shiverlight.balance.designsystem.AppThemePalette
import date.shiverlight.balance.designsystem.DefaultLedgerView
import date.shiverlight.balance.designsystem.DesignTokens
import date.shiverlight.balance.designsystem.ReceiptDashedDivider
import date.shiverlight.balance.designsystem.ThemeMode
import date.shiverlight.balance.domain.ImportPreviewResult
import date.shiverlight.balance.domain.ReceiptPaperStyle
import date.shiverlight.balance.domain.ReceiptPrivacyMode
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAndImportSheet(
    state: LedgerUiState,
    onSelectManualTheme: (AppThemeId) -> Unit,
    onSetFollowSystem: (Boolean) -> Unit,
    onSetDefaultLedgerView: (DefaultLedgerView) -> Unit,
    onSetShowLunarCalendar: (Boolean) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
    onSetSoundEnabled: (Boolean) -> Unit,
    onSetSearchHistoryEnabled: (Boolean) -> Unit,
    onSetReceiptPaperStyle: (ReceiptPaperStyle) -> Unit,
    onSetReceiptPrivacyMode: (ReceiptPrivacyMode) -> Unit,
    onSetReceiptPrintAnimationEnabled: (Boolean) -> Unit,
    onSetReceiptTearEnabled: (Boolean) -> Unit,
    onSetActiveScene: (String?) -> Unit,
    onOpenCategoryManagement: () -> Unit,
    onOpenSceneManagement: () -> Unit,
    onOpenAccounts: () -> Unit = {},
    onOpenPrivateSpace: () -> Unit = {},
    onOpenDataManagement: () -> Unit,
    onParseBytes: suspend (ByteArray) -> ImportPreviewResult,
    onCommitImport: suspend (ImportPreviewResult) -> Int,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val systemDark = isSystemInDarkTheme()
    val resolvedPalette = remember(state.themeMode, state.selectedTheme, systemDark) {
        AppThemePalette.resolve(state.themeMode, state.selectedTheme, systemDark)
    }

    var preview by remember { mutableStateOf<ImportPreviewResult?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showThemePicker by remember { mutableStateOf(false) }
    var showActiveSceneDialog by remember { mutableStateOf(false) }
    var showDefaultViewDialog by remember { mutableStateOf(false) }
    var showReceiptPaperDialog by remember { mutableStateOf(false) }
    var showReceiptPrivacyDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }

    val (versionName, versionCode) = remember(context) {
        try {
            val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pInfo.longVersionCode else @Suppress("DEPRECATION") pInfo.versionCode.toLong()
            (pInfo.versionName ?: "1.0.0") to code.toString()
        } catch (_: Exception) {
            "1.0.0" to "1"
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("无法读取所选文件")
                preview = onParseBytes(bytes)
                errorMsg = null
            } catch (e: Exception) {
                preview = null
                errorMsg = e.message ?: "文件解析失败"
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DesignTokens.Colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("设置", style = DesignTokens.Typography.brandTitle)
                    Text("P R E F E R E N C E S", style = DesignTokens.Typography.brandSubtitle)
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text("完成", color = DesignTokens.Colors.accent)
                }
            }

            // 01 外观 APPEARANCE
            NumberedSectionHeader("01", "外观", "APPEARANCE")
            SettingsGroupContainer {
                SettingsNavRow(
                    title = "主题",
                    value = if (state.themeMode == ThemeMode.FOLLOW_SYSTEM) "跟随系统 · ${resolvedPalette.id.displayName}" else resolvedPalette.id.displayName,
                    onClick = { showThemePicker = true }
                )
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsToggleRow("显示农历", state.showLunarCalendar, onSetShowLunarCalendar)
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsNavRow("默认账本视图", state.defaultLedgerView.displayName) { showDefaultViewDialog = true }
            }

            // 02 记账 BOOKKEEPING
            NumberedSectionHeader("02", "记账", "BOOKKEEPING")
            SettingsGroupContainer {
                SettingsNavRow(
                    title = "分类管理",
                    value = "${state.allCategories.count { !it.archived }}",
                    onClick = {
                        onDismiss()
                        onOpenCategoryManagement()
                    }
                )
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsNavRow(
                    title = "账户管理",
                    value = "${state.activeAccounts.size}",
                    onClick = {
                        onDismiss()
                        onOpenAccounts()
                    }
                )
                if (!state.hidePrivateEntry) {
                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    SettingsNavRow(
                        title = "私密空间",
                        value = "",
                        onClick = {
                            onDismiss()
                            onOpenPrivateSpace()
                        }
                    )
                }
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsNavRow(
                    title = "场景管理",
                    value = if (state.activeScenes.isEmpty()) "未创建" else "${state.activeScenes.size}",
                    onClick = {
                        onDismiss()
                        onOpenSceneManagement()
                    }
                )
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsNavRow(
                    title = "当前场景",
                    value = state.activeScene?.name ?: "不设置",
                    onClick = { showActiveSceneDialog = true }
                )
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsToggleRow("触觉反馈", state.hapticsEnabled, onSetHapticsEnabled)
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsToggleRow("音效", state.soundEnabled, onSetSoundEnabled)
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsToggleRow("保存最近搜索", state.searchHistoryEnabled, onSetSearchHistoryEnabled)
            }

            // 03 小票 RECEIPT
            NumberedSectionHeader("03", "小票", "RECEIPT")
            SettingsGroupContainer {
                SettingsNavRow("默认纸张", state.receiptPaperStyle.displayName) { showReceiptPaperDialog = true }
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsNavRow("默认隐私模式", state.receiptPrivacyMode.label) { showReceiptPrivacyDialog = true }
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsToggleRow("打印动效", state.receiptPrintAnimationEnabled, onSetReceiptPrintAnimationEnabled)
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsToggleRow("撕纸交互", state.receiptTearEnabled, onSetReceiptTearEnabled)
            }

            // 04 数据 DATA
            NumberedSectionHeader("04", "数据", "DATA")
            SettingsGroupContainer {
                SettingsNavRow(
                    title = "数据管理",
                    value = "${state.allTransactions.size} 笔",
                    onClick = {
                        onDismiss()
                        onOpenDataManagement()
                    }
                )
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            filePickerLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        }
                        .padding(horizontal = DesignTokens.Spacing.lg, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("导入账单", style = DesignTokens.Typography.body, fontWeight = FontWeight.Medium)
                        Text("支持 JSON / TXT（UTF-8 / BOM）、去重与预览", style = DesignTokens.Typography.caption)
                    }
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = DesignTokens.Colors.tertiaryText)
                }
            }

            errorMsg?.let { msg ->
                Text(text = msg, color = DesignTokens.Colors.expense, style = DesignTokens.Typography.body)
            }

            preview?.let { p ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DesignTokens.Colors.surface, RoundedCornerShape(DesignTokens.Radius.sm))
                        .border(0.75.dp, DesignTokens.Colors.divider, RoundedCornerShape(DesignTokens.Radius.sm))
                        .padding(DesignTokens.Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                ) {
                    Text("导入预览", style = DesignTokens.Typography.sectionTitle)
                    ReceiptDashedDivider()
                    PreviewRow("有效记录", "${p.validCount} 笔", DesignTokens.Colors.income)
                    PreviewRow("重复跳过", "${p.duplicateCount} 笔", DesignTokens.Colors.secondaryText)
                    PreviewRow(
                        "异常跳过",
                        "${p.errorCount} 笔",
                        if (p.errorCount > 0) DesignTokens.Colors.expense else DesignTokens.Colors.secondaryText
                    )

                    if (p.validCount > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = DesignTokens.Spacing.sm)
                                .clip(RoundedCornerShape(DesignTokens.Radius.sm))
                                .background(DesignTokens.Colors.accent)
                                .clickable {
                                    scope.launch {
                                        try {
                                            onCommitImport(p)
                                            onDismiss()
                                        } catch (e: Exception) {
                                            errorMsg = "写入失败，已回滚：${e.message}"
                                        }
                                    }
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("确认导入 ${p.validCount} 笔记录", color = DesignTokens.Colors.onAccent, fontWeight = FontWeight.Medium)
                        }
                    }

                    if (p.errors.isNotEmpty()) {
                        ReceiptDashedDivider()
                        Text("异常明细", style = DesignTokens.Typography.caption)
                        p.errors.forEach { err ->
                            Text(
                                text = "第 ${err.index} 条${err.key?.let { " ($it)" } ?: ""}：${err.reason}",
                                style = DesignTokens.Typography.caption,
                                color = DesignTokens.Colors.expense
                            )
                        }
                    }
                }
            }

            // 05 关于 ABOUT
            NumberedSectionHeader("05", "关于", "ABOUT")
            SettingsGroupContainer {
                SettingsNavRow("关于余白", "") { showAboutDialog = true }
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsNavRow("隐私说明", "") { showPrivacyDialog = true }
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DesignTokens.Spacing.lg, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("当前版本", style = DesignTokens.Typography.body)
                    Spacer(modifier = Modifier.weight(1f))
                    Text("v$versionName ($versionCode)", style = DesignTokens.Typography.bodyAmount, color = DesignTokens.Colors.secondaryText)
                }
            }

            // Footer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = DesignTokens.Spacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("记下花费，留白生活。", fontSize = 13.sp, color = DesignTokens.Colors.secondaryText)
                Text("B A L A N C E", fontSize = 9.sp, letterSpacing = 3.sp, color = DesignTokens.Colors.tertiaryText)
            }
        }
    }

    if (showThemePicker) {
        ThemePickerDialog(
            themeMode = state.themeMode,
            selectedTheme = state.selectedTheme,
            resolvedPalette = resolvedPalette,
            onToggleFollowSystem = onSetFollowSystem,
            onSelectTheme = onSelectManualTheme,
            onDismiss = { showThemePicker = false }
        )
    }

    if (showActiveSceneDialog) {
        SimpleChoiceDialog(
            title = "当前记账场景",
            options = listOf("不设置" to (state.activeSceneId == null)) + state.activeScenes.map { it.name to (state.activeSceneId == it.id) },
            onSelectIndex = { idx ->
                if (idx == 0) onSetActiveScene(null) else onSetActiveScene(state.activeScenes[idx - 1].id)
                showActiveSceneDialog = false
            },
            onDismiss = { showActiveSceneDialog = false }
        )
    }

    if (showDefaultViewDialog) {
        SimpleChoiceDialog(
            title = "默认账本视图",
            options = DefaultLedgerView.entries.map { it.displayName to (state.defaultLedgerView == it) },
            onSelectIndex = { idx ->
                onSetDefaultLedgerView(DefaultLedgerView.entries[idx])
                showDefaultViewDialog = false
            },
            onDismiss = { showDefaultViewDialog = false }
        )
    }

    if (showReceiptPaperDialog) {
        SimpleChoiceDialog(
            title = "默认小票纸张",
            options = ReceiptPaperStyle.entries.map { it.displayName to (state.receiptPaperStyle == it) },
            onSelectIndex = { idx ->
                onSetReceiptPaperStyle(ReceiptPaperStyle.entries[idx])
                showReceiptPaperDialog = false
            },
            onDismiss = { showReceiptPaperDialog = false }
        )
    }

    if (showReceiptPrivacyDialog) {
        SimpleChoiceDialog(
            title = "默认隐私模式",
            options = ReceiptPrivacyMode.entries.map { it.label to (state.receiptPrivacyMode == it) },
            onSelectIndex = { idx ->
                onSetReceiptPrivacyMode(ReceiptPrivacyMode.entries[idx])
                showReceiptPrivacyDialog = false
            },
            onDismiss = { showReceiptPrivacyDialog = false }
        )
    }

    if (showAboutDialog) {
        AboutBalanceDialog(
            versionName = versionName,
            versionCode = versionCode,
            onOpenPrivacy = {
                showAboutDialog = false
                showPrivacyDialog = true
            },
            onDismiss = { showAboutDialog = false }
        )
    }

    if (showPrivacyDialog) {
        PrivacyStatementDialog(onDismiss = { showPrivacyDialog = false })
    }
}

@Composable
private fun NumberedSectionHeader(number: String, cn: String, en: String) {
    Row(
        modifier = Modifier.padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(number, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = DesignTokens.Colors.accent)
        Text(cn, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = DesignTokens.Colors.primaryText)
        Text(en, fontSize = 10.sp, letterSpacing = 1.5.sp, color = DesignTokens.Colors.tertiaryText)
    }
}

@Composable
private fun SettingsGroupContainer(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesignTokens.Radius.md))
            .background(DesignTokens.Colors.surface)
    ) {
        content()
    }
}

@Composable
private fun SettingsNavRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = DesignTokens.Spacing.lg, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
        if (value.isNotEmpty()) {
            Text(value, style = DesignTokens.Typography.caption, color = DesignTokens.Colors.secondaryText)
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = DesignTokens.Colors.tertiaryText, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SettingsToggleRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = DesignTokens.Spacing.lg, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SimpleChoiceDialog(
    title: String,
    options: List<Pair<String, Boolean>>,
    onSelectIndex: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DesignTokens.Colors.surface,
        title = { Text(title, color = DesignTokens.Colors.primaryText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEachIndexed { idx, (label, selected) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectIndex(idx) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            color = if (selected) DesignTokens.Colors.accent else DesignTokens.Colors.primaryText,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Text("✓", color = DesignTokens.Colors.accent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭", color = DesignTokens.Colors.accent)
            }
        }
    )
}

@Composable
private fun ThemePickerDialog(
    themeMode: ThemeMode,
    selectedTheme: AppThemeId,
    resolvedPalette: AppThemePalette,
    onToggleFollowSystem: (Boolean) -> Unit,
    onSelectTheme: (AppThemeId) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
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
                TextButton(onClick = onDismiss) {
                    Text("返回", color = DesignTokens.Colors.primaryText)
                }
                Spacer(modifier = Modifier.weight(1f))
                Text("主题", style = DesignTokens.Typography.sectionTitle)
                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.width(56.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(DesignTokens.Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.lg)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(DesignTokens.Radius.md))
                        .background(DesignTokens.Colors.surface)
                        .padding(horizontal = DesignTokens.Spacing.lg, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("跟随系统", style = DesignTokens.Typography.body)
                        Text(
                            text = if (themeMode == ThemeMode.FOLLOW_SYSTEM) "当前生效：${resolvedPalette.id.displayName} ${resolvedPalette.id.englishName}" else "浅色使用纸白，深色使用墨夜",
                            style = DesignTokens.Typography.caption,
                            color = if (themeMode == ThemeMode.FOLLOW_SYSTEM) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText
                        )
                    }
                    Switch(
                        checked = themeMode == ThemeMode.FOLLOW_SYSTEM,
                        onCheckedChange = onToggleFollowSystem
                    )
                }

                val rows = AppThemeId.entries.chunked(2)
                rows.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { id ->
                            val p = AppThemePalette.forId(id)
                            val isSelected = if (themeMode == ThemeMode.FOLLOW_SYSTEM) resolvedPalette.id == id else selectedTheme == id
                            ThemeThumbnailCard(
                                palette = p,
                                isSelected = isSelected,
                                onClick = { onSelectTheme(id) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeThumbnailCard(
    palette: AppThemePalette,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(DesignTokens.Radius.md))
            .background(palette.surface)
            .border(
                width = if (isSelected) 1.5.dp else 0.75.dp,
                color = if (isSelected) palette.accent else palette.divider,
                shape = RoundedCornerShape(DesignTokens.Radius.md)
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(DesignTokens.Radius.sm))
                .background(palette.background)
                .border(
                    width = if (isSelected) 1.5.dp else 0.75.dp,
                    color = if (isSelected) palette.accent else palette.divider,
                    shape = RoundedCornerShape(DesignTokens.Radius.sm)
                )
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("余白", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif, color = palette.primaryText)
                Spacer(modifier = Modifier.weight(1f))
                Text("¥1,280.00", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = palette.primaryText)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                (11..17).forEach { day ->
                    val sel = day == 15
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (sel) palette.selection else Color.Transparent)
                            .padding(vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("$day", fontSize = 7.5.sp, color = if (sel) palette.accent else palette.primaryText)
                        Text(
                            text = when (day) {
                                12 -> "-42"
                                15 -> "+320"
                                else -> " "
                            },
                            fontSize = 6.sp,
                            color = when (day) {
                                12 -> palette.expense
                                15 -> palette.income
                                else -> Color.Transparent
                            }
                        )
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(palette.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = palette.onAccent, modifier = Modifier.size(10.dp))
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${palette.id.displayName} ${palette.id.englishName}",
                fontSize = 13.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected) palette.accent else palette.primaryText,
                modifier = Modifier.weight(1f)
            )
            if (isSelected) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = palette.accent, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun AboutBalanceDialog(
    versionName: String,
    versionCode: String,
    onOpenPrivacy: () -> Unit,
    onDismiss: () -> Unit
) {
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
                TextButton(onClick = onDismiss) { Text("返回", color = DesignTokens.Colors.primaryText) }
                Spacer(modifier = Modifier.weight(1f))
                Text("关于余白", style = DesignTokens.Typography.sectionTitle)
                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.width(56.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(DesignTokens.Spacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xl)
            ) {
                Spacer(modifier = Modifier.height(16.dp))
                BrandMarkCanvas(tint = DesignTokens.Colors.accent)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("余白", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif, color = DesignTokens.Colors.primaryText)
                    Text("B A L A N C E", fontSize = 10.sp, letterSpacing = 3.5.sp, color = DesignTokens.Colors.secondaryText)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("记下花费，留白生活。", style = DesignTokens.Typography.sectionTitle)
                    Text("每一笔消费，都是生活留下的痕迹。\n愿你有所花费，也有所余留。", style = DesignTokens.Typography.body, color = DesignTokens.Colors.secondaryText, textAlign = TextAlign.Center)
                }
                val ctx = LocalContext.current
                val isDebugBuild = (ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                if (isDebugBuild) {
                    Text(
                        text = "Debug Build",
                        style = DesignTokens.Typography.caption,
                        color = DesignTokens.Colors.secondaryText,
                        modifier = Modifier
                            .border(1.dp, DesignTokens.Colors.divider, RoundedCornerShape(DesignTokens.Radius.sm))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                SettingsGroupContainer {
                    PreviewRowPadding("应用版本", versionName)
                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    PreviewRowPadding("Build Number", versionCode)
                }
                SettingsGroupContainer {
                    SettingsNavRow("隐私说明", "", onClick = onOpenPrivacy)
                }
            }
        }
    }
}

@Composable
private fun PreviewRowPadding(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = DesignTokens.Spacing.lg, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = DesignTokens.Typography.body)
        Spacer(modifier = Modifier.weight(1f))
        Text(value, style = DesignTokens.Typography.bodyAmount, color = DesignTokens.Colors.secondaryText)
    }
}

@Composable
private fun BrandMarkCanvas(tint: Color, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(
        modifier = modifier
            .size(56.dp)
            .let { it }
    ) {
        val scale = size.minDimension / 1024f
        val strokeW = 44f * scale
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(
            width = strokeW,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
            join = androidx.compose.ui.graphics.StrokeJoin.Round
        )
        drawRoundRect(
            color = tint,
            topLeft = androidx.compose.ui.geometry.Offset(304f * scale, 216f * scale),
            size = androidx.compose.ui.geometry.Size(416f * scale, 592f * scale),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(44f * scale, 44f * scale),
            style = stroke
        )
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(392f * scale, 452f * scale),
            end = androidx.compose.ui.geometry.Offset(632f * scale, 452f * scale),
            strokeWidth = strokeW,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(392f * scale, 572f * scale),
            end = androidx.compose.ui.geometry.Offset(544f * scale, 572f * scale),
            strokeWidth = strokeW,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
    }
}

@Composable
private fun PrivacyStatementDialog(onDismiss: () -> Unit) {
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
                TextButton(onClick = onDismiss) { Text("返回", color = DesignTokens.Colors.primaryText) }
                Spacer(modifier = Modifier.weight(1f))
                Text("隐私说明", style = DesignTokens.Typography.sectionTitle)
                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.width(56.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(DesignTokens.Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
            ) {
                PrivacyBlock("数据存储位置", "您的全部账单、分类、场景和偏好设置均保存在本机应用私有目录内的 Room / SQLite 本地数据库与 SharedPreferences 中，余白不提供账号系统，也不自建云端服务器。")
                PrivacyBlock("网络与数据收集", "余白默认完全离线运行，不发起网络请求，不接入广告、用户追踪或第三方统计 SDK，也不会收集或上传您的个人财务记录。")
                PrivacyBlock("JSON / TXT 导入", "导入历史账单时，应用仅通过系统文件选择器读取您主动选中的单个文件并在本地解析入库，不会扫描设备上的其他文件。")
                PrivacyBlock("相册保存与系统分享", "Android 10 及以上版本通过 MediaStore 将小票 PNG 写入 Pictures/Balance，无需广泛存储权限（旧版系统仅在需要时申请写入权限）；点击分享时通过 FileProvider 授予临时只读 URI，由您自行选择接收应用。")
                PrivacyBlock("本地删除与系统备份说明", "您可以在应用内删除单笔账单或卸载应用以清除本机数据。请注意：应用清单当前启用了 Android allowBackup，若您在系统设置中开启了系统备份功能，系统可能会按其自身机制备份应用数据。")
            }
        }
    }
}

@Composable
private fun PrivacyBlock(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesignTokens.Radius.md))
            .background(DesignTokens.Colors.surface)
            .padding(DesignTokens.Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, style = DesignTokens.Typography.sectionTitle)
        Text(body, style = DesignTokens.Typography.body, color = DesignTokens.Colors.secondaryText)
    }
}

@Composable
private fun PreviewRow(label: String, value: String, valueColor: Color) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(text = label, style = DesignTokens.Typography.body)
        Spacer(modifier = Modifier.weight(1f))
        Text(text = value, style = DesignTokens.Typography.bodyAmount, color = valueColor)
    }
}
