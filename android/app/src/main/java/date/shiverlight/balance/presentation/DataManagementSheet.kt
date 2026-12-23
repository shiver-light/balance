package date.shiverlight.balance.presentation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.activity.compose.BackHandler
import android.util.Log
import date.shiverlight.balance.designsystem.DesignTokens
import date.shiverlight.balance.domain.BackupEngine
import date.shiverlight.balance.domain.BackupImportPreview
import date.shiverlight.balance.domain.DataIntegrityReport
import date.shiverlight.balance.domain.DateHelper
import date.shiverlight.balance.domain.DetectedImportFormat
import date.shiverlight.balance.domain.SceneFilter
import date.shiverlight.balance.domain.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AndroidExportRange(val label: String) {
    ALL("全部时间"),
    CURRENT_MONTH("本月"),
    CURRENT_YEAR("本年")
}

private enum class AndroidExportType(val label: String) {
    ALL("全部类型"),
    EXPENSE("仅支出"),
    INCOME("仅收入")
}

@Composable
fun DataManagementDialog(
    state: LedgerUiState,
    onCreateFullBackupBytes: suspend () -> ByteArray,
    onMarkBackupExported: () -> Unit,
    onParseAnyImportBytes: suspend (ByteArray) -> Pair<DetectedImportFormat, BackupImportPreview>,
    onExecuteMergeImport: suspend (DetectedImportFormat, BackupImportPreview) -> Int,
    onExecuteFullRestore: suspend (BackupImportPreview, Boolean) -> Unit,
    onRunIntegrityCheck: () -> DataIntegrityReport,
    onListProtectiveBackups: () -> List<File>,
    onClearAllBusinessData: suspend () -> Unit,
    onFilterTransactionsForExport: (String?, String?, TransactionType?, String?, SceneFilter) -> List<date.shiverlight.balance.domain.TransactionRecord>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var statusBanner by remember { mutableStateOf<String?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var pickerInFlight by remember { mutableStateOf(false) }
    BackHandler(enabled = !pickerInFlight, onBack = onDismiss)

    var showBackupNotice by remember { mutableStateOf(false) }
    var pendingWriteBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingWriteIsFullBackup by remember { mutableStateOf(false) }

    var pendingImport by remember { mutableStateOf<Pair<DetectedImportFormat, BackupImportPreview>?>(null) }
    var restorePrefsToggle by remember { mutableStateOf(false) }
    var showFullRestoreConfirm by remember { mutableStateOf(false) }

    var showTransferFilterDialog by remember { mutableStateOf(false) }
    var transferIsCsv by remember { mutableStateOf(false) }
    var exportRange by remember { mutableStateOf(AndroidExportRange.ALL) }
    var exportType by remember { mutableStateOf(AndroidExportType.ALL) }
    var csvIncludeRemark by remember { mutableStateOf(true) }

    var integrityReport by remember { mutableStateOf<DataIntegrityReport?>(null) }
    var showProtectiveDialog by remember { mutableStateOf(false) }
    var showClearStep1 by remember { mutableStateOf(false) }
    var showClearStep2 by remember { mutableStateOf(false) }

    val createJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val bytes = pendingWriteBytes
        val isFull = pendingWriteIsFullBackup
        pendingWriteBytes = null
        if (uri == null || bytes == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: throw IllegalStateException("无法写入目标文件")
                }
                if (isFull) {
                    onMarkBackupExported()
                    statusBanner = "完整备份导出成功。"
                } else {
                    statusBanner = "JSON 导出成功。"
                }
                errorBanner = null
            } catch (e: Exception) {
                errorBanner = "导出失败：${e.message}"
            }
        }
    }

    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val bytes = pendingWriteBytes
        pendingWriteBytes = null
        if (uri == null || bytes == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: throw IllegalStateException("无法写入目标文件")
                }
                statusBanner = "CSV 导出成功。"
                errorBanner = null
            } catch (e: Exception) {
                errorBanner = "CSV 导出失败：${e.message}"
            }
        }
    }

    val openImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        pickerInFlight = false
        Log.d("BalanceFilePicker", if (uri == null) "OpenDocument cancelled" else "OpenDocument result received")
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            try {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("无法读取所选文件")
                }
                pendingImport = onParseAnyImportBytes(bytes)
                errorBanner = null
            } catch (e: Exception) {
                errorBanner = e.message ?: "文件解析失败"
            } finally {
                isBusy = false
            }
        }
    }

    fun launchImportPicker() {
        if (isBusy || pickerInFlight) return
        pickerInFlight = true
        Log.d("BalanceFilePicker", "OpenDocument launch from data management")
        try {
            openImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        } catch (error: RuntimeException) {
            pickerInFlight = false
            Log.e("BalanceFilePicker", "OpenDocument launch failed", error)
            errorBanner = "无法打开系统文件选择器"
        }
    }

    fun launchFullBackupExport() {
        scope.launch {
            isBusy = true
            try {
                val bytes = onCreateFullBackupBytes()
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                pendingWriteBytes = bytes
                pendingWriteIsFullBackup = true
                createJsonLauncher.launch("Balance_Backup_$stamp.json")
            } catch (e: Exception) {
                errorBanner = "创建备份失败：${e.message}"
            } finally {
                isBusy = false
            }
        }
    }

    val earliestDate = remember(state.allTransactions) { state.allTransactions.minOfOrNull { it.dateKey } ?: "-" }
    val latestDate = remember(state.allTransactions) { state.allTransactions.maxOfOrNull { it.dateKey } ?: "-" }
    val lastBackupText = remember(state.lastBackupAtIso) {
        val ms = BackupEngine.epochMillisFromIso(state.lastBackupAtIso) ?: return@remember "尚未导出"
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))
    }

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
                TextButton(onClick = onDismiss) { Text("返回", color = DesignTokens.Colors.primaryText) }
                Spacer(modifier = Modifier.weight(1f))
                Text("数据管理", style = DesignTokens.Typography.sectionTitle)
                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.width(56.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
            ) {
                statusBanner?.let {
                    Text(it, style = DesignTokens.Typography.body, color = DesignTokens.Colors.income)
                }
                errorBanner?.let {
                    Text(it, style = DesignTokens.Typography.body, color = DesignTokens.Colors.expense)
                }

                DataSectionHeader("01", "数据概览", "OVERVIEW")
                DataGroupCard {
                    DataInfoRow("账单数量", "${state.allTransactions.size} 笔")
                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    DataInfoRow("分类数量", "${state.allCategories.size} 个")
                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    DataInfoRow("场景数量", "${state.allScenes.size} 个")
                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    DataInfoRow("最早记录日期", earliestDate)
                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    DataInfoRow("最近记录日期", latestDate)
                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    DataInfoRow("上次完整备份", lastBackupText)
                }

                DataSectionHeader("02", "备份与恢复", "BACKUP")
                DataGroupCard {
                    DataActionRow("创建完整备份", "包含账单、分类、场景及偏好设置") {
                        if (!isBusy) showBackupNotice = true
                    }
                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    DataActionRow("从备份恢复", "自动识别完整备份或账单文件并预览") {
                        launchImportPicker()
                    }
                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    DataActionRow("查看备份信息", "本机保护性备份：${onListProtectiveBackups().size} 份") {
                        showProtectiveDialog = true
                    }
                }

                DataSectionHeader("03", "导入与导出", "TRANSFER")
                DataGroupCard {
                    DataActionRow("导入历史账单", "支持历史 JSON / TXT、通用账单与完整备份") {
                        launchImportPicker()
                    }
                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    DataActionRow("导出 JSON", "通用账单格式 (balance.transactions)") {
                        transferIsCsv = false
                        showTransferFilterDialog = true
                    }
                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    DataActionRow("导出 CSV", "UTF-8 BOM，兼容 Excel / Numbers") {
                        transferIsCsv = true
                        showTransferFilterDialog = true
                    }
                }

                DataSectionHeader("04", "数据维护", "MAINTENANCE")
                DataGroupCard {
                    DataActionRow("数据完整性检查", "只读检查主键、关联引用与汇总一致性") {
                        integrityReport = onRunIntegrityCheck()
                    }
                    HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.5.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isBusy) { showClearStep1 = true }
                            .padding(horizontal = DesignTokens.Spacing.lg, vertical = 14.dp)
                    ) {
                        Text("清空全部数据", style = DesignTokens.Typography.body, color = DesignTokens.Colors.destructive)
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }

    if (showBackupNotice) {
        AlertDialog(
            onDismissRequest = { showBackupNotice = false },
            containerColor = DesignTokens.Colors.surface,
            title = { Text("备份安全提示") },
            text = { Text("备份文件包含完整账单，请妥善保管。") },
            confirmButton = {
                TextButton(onClick = {
                    showBackupNotice = false
                    launchFullBackupExport()
                }) { Text("继续导出", color = DesignTokens.Colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showBackupNotice = false }) { Text("取消", color = DesignTokens.Colors.secondaryText) }
            }
        )
    }

    pendingImport?.let { (format, preview) ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            containerColor = DesignTokens.Colors.surface,
            title = { Text("导入与恢复预览") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DataPreviewKV("格式", preview.formatLabel, DesignTokens.Colors.secondaryText)
                    if (preview.schemaVersion > 0) DataPreviewKV("版本", "v${preview.schemaVersion}", DesignTokens.Colors.secondaryText)
                    DataPreviewKV("账单范围", preview.dateRangeText, DesignTokens.Colors.secondaryText)
                    DataPreviewKV("总记录数", "${preview.totalRecordCount} 笔", DesignTokens.Colors.secondaryText)
                    DataPreviewKV("新增账单", "${preview.newTransactionCount} 笔", DesignTokens.Colors.income)
                    DataPreviewKV("重复跳过", "${preview.duplicateCount} 笔", DesignTokens.Colors.secondaryText)
                    DataPreviewKV("冲突保留本地", "${preview.conflictCount} 笔", if (preview.conflictCount > 0) DesignTokens.Colors.expense else DesignTokens.Colors.secondaryText)
                    DataPreviewKV("异常记录", "${preview.errorCount} 笔", if (preview.errorCount > 0) DesignTokens.Colors.expense else DesignTokens.Colors.secondaryText)
                    DataPreviewKV("新增分类/场景", "${preview.newCategoryCount} / ${preview.newSceneCount}", DesignTokens.Colors.secondaryText)
                    if (preview.canFullRestore) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("恢复用户偏好设置", modifier = Modifier.weight(1f), style = DesignTokens.Typography.caption)
                            Switch(checked = restorePrefsToggle, onCheckedChange = { restorePrefsToggle = it })
                        }
                    } else if (preview.fullRestoreBlockedReason != null) {
                        Text(preview.fullRestoreBlockedReason, style = DesignTokens.Typography.caption, color = DesignTokens.Colors.secondaryText)
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (preview.canFullRestore) {
                        TextButton(onClick = { showFullRestoreConfirm = true }) {
                            Text("完整恢复", color = DesignTokens.Colors.destructive)
                        }
                    }
                    TextButton(onClick = {
                        scope.launch {
                            try {
                                val count = onExecuteMergeImport(format, preview)
                                pendingImport = null
                                statusBanner = "已合并导入 $count 笔新账单。"
                                errorBanner = null
                            } catch (e: Exception) {
                                errorBanner = "合并导入失败：${e.message}"
                                pendingImport = null
                            }
                        }
                    }) {
                        Text("合并导入", color = DesignTokens.Colors.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null }) { Text("取消", color = DesignTokens.Colors.secondaryText) }
            }
        )

        if (showFullRestoreConfirm) {
            AlertDialog(
                onDismissRequest = { showFullRestoreConfirm = false },
                containerColor = DesignTokens.Colors.surface,
                title = { Text("确认完整恢复？") },
                text = { Text("完整恢复将替换当前设备中的全部账单、分类和场景，请确认已保存现有数据。") },
                confirmButton = {
                    TextButton(onClick = {
                        showFullRestoreConfirm = false
                        scope.launch {
                            try {
                                onExecuteFullRestore(preview, restorePrefsToggle)
                                pendingImport = null
                                statusBanner = "完整恢复完成，已自动生成本机保护性备份。"
                                errorBanner = null
                            } catch (e: Exception) {
                                errorBanner = "完整恢复失败（已保留原有数据）：${e.message}"
                                pendingImport = null
                            }
                        }
                    }) { Text("确认恢复", color = DesignTokens.Colors.destructive) }
                },
                dismissButton = {
                    TextButton(onClick = { showFullRestoreConfirm = false }) { Text("取消", color = DesignTokens.Colors.secondaryText) }
                }
            )
        }
    }

    if (showTransferFilterDialog) {
        AlertDialog(
            onDismissRequest = { showTransferFilterDialog = false },
            containerColor = DesignTokens.Colors.surface,
            title = { Text(if (transferIsCsv) "导出 CSV" else "导出 JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("时间范围", style = DesignTokens.Typography.caption)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AndroidExportRange.entries.forEach { r ->
                            val sel = exportRange == r
                            Text(
                                text = r.label,
                                color = if (sel) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.clickable { exportRange = r }.padding(vertical = 4.dp)
                            )
                        }
                    }
                    Text("收支类型", style = DesignTokens.Typography.caption)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AndroidExportType.entries.forEach { t ->
                            val sel = exportType == t
                            Text(
                                text = t.label,
                                color = if (sel) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.clickable { exportType = t }.padding(vertical = 4.dp)
                            )
                        }
                    }
                    if (transferIsCsv) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("包含备注列", modifier = Modifier.weight(1f))
                            Switch(checked = csvIncludeRemark, onCheckedChange = { csvIncludeRemark = it })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showTransferFilterDialog = false
                    val (startKey, endKey) = when (exportRange) {
                        AndroidExportRange.ALL -> null to null
                        AndroidExportRange.CURRENT_MONTH -> {
                            val ym = "%04d-%02d".format(state.currentYear, state.currentMonth)
                            val last = DateHelper.daysInMonth(state.currentYear, state.currentMonth)
                            "$ym-01" to "$ym-%02d".format(last)
                        }
                        AndroidExportRange.CURRENT_YEAR -> {
                            val y = "%04d".format(state.currentYear)
                            "$y-01-01" to "$y-12-31"
                        }
                    }
                    val tFilter = when (exportType) {
                        AndroidExportType.ALL -> null
                        AndroidExportType.EXPENSE -> TransactionType.EXPENSE
                        AndroidExportType.INCOME -> TransactionType.INCOME
                    }
                    val filtered = onFilterTransactionsForExport(startKey, endKey, tFilter, null, SceneFilter.All)
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    if (transferIsCsv) {
                        pendingWriteBytes = BackupEngine.buildCsvBytes(
                            transactions = filtered,
                            categoriesById = state.categoriesById,
                            scenesById = state.scenesById,
                            includeRemark = csvIncludeRemark
                        )
                        createCsvLauncher.launch("Balance_Transactions_$stamp.csv")
                    } else {
                        pendingWriteBytes = BackupEngine.buildUniversalTransactionsJson(
                            transactions = filtered,
                            categories = state.allCategories,
                            scenes = state.allScenes
                        )
                        pendingWriteIsFullBackup = false
                        createJsonLauncher.launch("Balance_Transactions_$stamp.json")
                    }
                }) { Text("导出", color = DesignTokens.Colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showTransferFilterDialog = false }) { Text("取消", color = DesignTokens.Colors.secondaryText) }
            }
        )
    }

    integrityReport?.let { report ->
        AlertDialog(
            onDismissRequest = { integrityReport = null },
            containerColor = DesignTokens.Colors.surface,
            title = { Text("数据检查完成") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DataPreviewKV("账单记录", "${report.transactionCount}", DesignTokens.Colors.secondaryText)
                    DataPreviewKV("分类", "${report.categoryCount}", DesignTokens.Colors.secondaryText)
                    DataPreviewKV("场景", "${report.sceneCount}", DesignTokens.Colors.secondaryText)
                    DataPreviewKV("异常记录", "${report.issues.size}", if (report.isHealthy) DesignTokens.Colors.income else DesignTokens.Colors.expense)
                    report.issues.forEach { issue ->
                        Text("${issue.kind}：${issue.detail}", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.expense)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { integrityReport = null }) { Text("完成", color = DesignTokens.Colors.accent) }
            }
        )
    }

    if (showProtectiveDialog) {
        val files = onListProtectiveBackups()
        AlertDialog(
            onDismissRequest = { showProtectiveDialog = false },
            containerColor = DesignTokens.Colors.surface,
            title = { Text("本机保护性备份") },
            text = {
                if (files.isEmpty()) {
                    Text("暂无本机保护性备份。执行完整恢复前会自动创建。")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        files.forEach { file ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showProtectiveDialog = false
                                        scope.launch {
                                            try {
                                                pendingImport = onParseAnyImportBytes(file.readBytes())
                                            } catch (e: Exception) {
                                                errorBanner = "读取保护性备份失败：${e.message}"
                                            }
                                        }
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(file.name, style = DesignTokens.Typography.caption, modifier = Modifier.weight(1f))
                                Text("查看", style = DesignTokens.Typography.caption, color = DesignTokens.Colors.accent)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProtectiveDialog = false }) { Text("完成", color = DesignTokens.Colors.accent) }
            }
        )
    }

    if (showClearStep1) {
        AlertDialog(
            onDismissRequest = { showClearStep1 = false },
            containerColor = DesignTokens.Colors.surface,
            title = { Text("确定清空全部记账数据？") },
            text = { Text("待删除：账单 ${state.allTransactions.size} 笔、分类 ${state.allCategories.size} 个、场景 ${state.allScenes.size} 个。") },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        showClearStep1 = false
                        launchFullBackupExport()
                    }) { Text("先创建备份", color = DesignTokens.Colors.accent) }
                    TextButton(onClick = {
                        showClearStep1 = false
                        showClearStep2 = true
                    }) { Text("继续", color = DesignTokens.Colors.destructive) }
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearStep1 = false }) { Text("取消", color = DesignTokens.Colors.secondaryText) }
            }
        )
    }

    if (showClearStep2) {
        AlertDialog(
            onDismissRequest = { showClearStep2 = false },
            containerColor = DesignTokens.Colors.surface,
            title = { Text("最终确认清空") },
            text = { Text("此操作将清空全部账单、自定义分类与场景，并重置当前记账场景；系统将恢复默认分类，已导出至外部的备份文件与本机保护性备份不会被删除，外观与音效偏好将保留。") },
            confirmButton = {
                TextButton(onClick = {
                    showClearStep2 = false
                    scope.launch {
                        try {
                            onClearAllBusinessData()
                            statusBanner = "已清空全部记账数据并恢复默认分类。"
                            errorBanner = null
                        } catch (e: Exception) {
                            errorBanner = "清空失败：${e.message}"
                        }
                    }
                }) { Text("确认清空", color = DesignTokens.Colors.destructive) }
            },
            dismissButton = {
                TextButton(onClick = { showClearStep2 = false }) { Text("取消", color = DesignTokens.Colors.secondaryText) }
            }
        )
    }
}

@Composable
private fun DataSectionHeader(number: String, cn: String, en: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(number, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = DesignTokens.Colors.accent)
        Text(cn, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = DesignTokens.Colors.primaryText)
        Text(en, fontSize = 10.sp, letterSpacing = 1.5.sp, color = DesignTokens.Colors.tertiaryText)
    }
}

@Composable
private fun DataGroupCard(content: @Composable () -> Unit) {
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
private fun DataInfoRow(title: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = DesignTokens.Spacing.lg, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = DesignTokens.Typography.body, modifier = Modifier.weight(1f))
        Text(value, style = DesignTokens.Typography.bodyAmount, color = DesignTokens.Colors.secondaryText)
    }
}

@Composable
private fun DataActionRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = DesignTokens.Spacing.lg, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = DesignTokens.Typography.body, fontWeight = FontWeight.Medium)
            Text(subtitle, style = DesignTokens.Typography.caption)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = DesignTokens.Colors.tertiaryText, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun DataPreviewKV(label: String, value: String, color: Color) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = DesignTokens.Typography.caption, modifier = Modifier.weight(1f))
        Text(value, style = DesignTokens.Typography.captionAmount, color = color)
    }
}
