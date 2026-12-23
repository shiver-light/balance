package date.shiverlight.balance.presentation

import android.content.pm.PackageManager
import android.os.Build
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
import date.shiverlight.balance.designsystem.DesignTokens
import date.shiverlight.balance.designsystem.ReceiptDashedDivider
import date.shiverlight.balance.designsystem.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAndImportSheet(
    state: LedgerUiState,
    onSelectManualTheme: (AppThemeId) -> Unit,
    onSetFollowSystem: (Boolean) -> Unit,
    onOpenCategoryManagement: () -> Unit,
    onOpenSceneManagement: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenPrivateSpace: () -> Unit,
    onOpenDataManagement: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val resolvedPalette = remember(state.themeMode, state.selectedTheme, systemDark) {
        AppThemePalette.resolve(state.themeMode, state.selectedTheme, systemDark)
    }
    var showThemePicker by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    val (versionName, versionCode) = remember(context) {
        try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
            (info.versionName ?: "1.0.0") to code.toString()
        } catch (_: Exception) { "1.0.0" to "1" }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DesignTokens.Colors.background
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("设置", style = DesignTokens.Typography.brandTitle)
                    Text("P R E F E R E N C E S", style = DesignTokens.Typography.brandSubtitle)
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("完成", color = DesignTokens.Colors.accent) }
            }
            NumberedSectionHeader("01", "账本", "LEDGER")
            SettingsGroupContainer {
                SettingsNavRow("账户管理", "${state.activeAccounts.size}") { onDismiss(); onOpenAccounts() }
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsNavRow("分类管理", "${state.allCategories.count { !it.archived }}") { onDismiss(); onOpenCategoryManagement() }
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsNavRow("场景管理", "${state.activeScenes.size}") { onDismiss(); onOpenSceneManagement() }
                if (!state.hidePrivateEntry) {
                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    SettingsNavRow("私密空间", "") { onDismiss(); onOpenPrivateSpace() }
                }
            }
            NumberedSectionHeader("02", "偏好", "PREFERENCES")
            SettingsGroupContainer {
                SettingsNavRow("主题", if (state.themeMode == ThemeMode.FOLLOW_SYSTEM) "跟随系统 · ${resolvedPalette.id.displayName}" else resolvedPalette.id.displayName) { showThemePicker = true }
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsNavRow("数据管理", "${state.allTransactions.size} 笔") { onDismiss(); onOpenDataManagement() }
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                SettingsNavRow("关于余白", "v$versionName") { showAboutDialog = true }
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = DesignTokens.Spacing.xl),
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
            themeMode = state.themeMode, selectedTheme = state.selectedTheme,
            resolvedPalette = resolvedPalette, onToggleFollowSystem = onSetFollowSystem,
            onSelectTheme = onSelectManualTheme, onDismiss = { showThemePicker = false }
        )
    }
    if (showAboutDialog) {
        AboutBalanceDialog(versionName = versionName, versionCode = versionCode,
            onOpenPrivacy = { showAboutDialog = false; showPrivacyDialog = true },
            onDismiss = { showAboutDialog = false })
    }
    if (showPrivacyDialog) PrivacyStatementDialog(onDismiss = { showPrivacyDialog = false })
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
