package date.shiverlight.balance

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import date.shiverlight.balance.designsystem.AppThemePalette
import date.shiverlight.balance.designsystem.DesignTokens
import date.shiverlight.balance.designsystem.ProvideBalanceTheme
import date.shiverlight.balance.domain.AccountRecord
import date.shiverlight.balance.domain.CategoryRecord
import date.shiverlight.balance.domain.TransactionRecord
import date.shiverlight.balance.domain.TransactionType
import date.shiverlight.balance.presentation.AccountsDialog
import date.shiverlight.balance.presentation.CategoryManagementSheet
import date.shiverlight.balance.presentation.DataManagementDialog
import date.shiverlight.balance.presentation.InsightsScreen
import date.shiverlight.balance.presentation.LedgerHomeScreen
import date.shiverlight.balance.presentation.LedgerViewModel
import date.shiverlight.balance.presentation.PrivateSpaceDialog
import date.shiverlight.balance.presentation.SceneManagementSheet
import date.shiverlight.balance.presentation.SearchDialog
import date.shiverlight.balance.presentation.SettingsAndImportSheet
import date.shiverlight.balance.presentation.TransactionDetailDialog
import date.shiverlight.balance.presentation.TransactionEditorSheet

private enum class RootTab {
    LEDGER, STATS
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val viewModel: LedgerViewModel = viewModel()
            val state by viewModel.uiState.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val palette = remember(state.themeMode, state.selectedTheme, systemDark) {
                AppThemePalette.resolve(state.themeMode, state.selectedTheme, systemDark)
            }

            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val window = (view.context as? Activity)?.window ?: return@SideEffect
                    @Suppress("DEPRECATION")
                    window.statusBarColor = palette.background.toArgb()
                    @Suppress("DEPRECATION")
                    window.navigationBarColor = palette.background.toArgb()
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !palette.isDark
                    controller.isAppearanceLightNavigationBars = !palette.isDark
                }
            }

            val colorScheme = if (palette.isDark) {
                darkColorScheme(
                    background = palette.background,
                    surface = palette.surface,
                    primary = palette.accent,
                    onPrimary = palette.onAccent,
                    onBackground = palette.primaryText,
                    onSurface = palette.primaryText,
                    secondary = palette.secondaryText,
                    onSecondary = palette.background,
                    tertiary = palette.income,
                    onTertiary = palette.background,
                    surfaceVariant = palette.elevatedSurface,
                    onSurfaceVariant = palette.secondaryText,
                    surfaceTint = palette.accent,
                    outline = palette.divider,
                    outlineVariant = palette.divider,
                    error = palette.destructive,
                    onError = palette.background,
                    errorContainer = palette.selection,
                    onErrorContainer = palette.destructive,
                    primaryContainer = palette.selection,
                    onPrimaryContainer = palette.selectedText,
                    secondaryContainer = palette.selection,
                    onSecondaryContainer = palette.selectedText,
                    tertiaryContainer = palette.selection,
                    onTertiaryContainer = palette.selectedText,
                    inverseSurface = palette.primaryText,
                    inverseOnSurface = palette.background,
                    inversePrimary = palette.accent,
                    scrim = palette.background
                )
            } else {
                lightColorScheme(
                    background = palette.background,
                    surface = palette.surface,
                    primary = palette.accent,
                    onPrimary = palette.onAccent,
                    onBackground = palette.primaryText,
                    onSurface = palette.primaryText,
                    secondary = palette.secondaryText,
                    onSecondary = palette.background,
                    tertiary = palette.income,
                    onTertiary = palette.background,
                    surfaceVariant = palette.elevatedSurface,
                    onSurfaceVariant = palette.secondaryText,
                    surfaceTint = palette.accent,
                    outline = palette.divider,
                    outlineVariant = palette.divider,
                    error = palette.destructive,
                    onError = palette.background,
                    errorContainer = palette.selection,
                    onErrorContainer = palette.destructive,
                    primaryContainer = palette.selection,
                    onPrimaryContainer = palette.selectedText,
                    secondaryContainer = palette.selection,
                    onSecondaryContainer = palette.selectedText,
                    tertiaryContainer = palette.selection,
                    onTertiaryContainer = palette.selectedText,
                    inverseSurface = palette.primaryText,
                    inverseOnSurface = palette.background,
                    inversePrimary = palette.accent,
                    scrim = palette.background
                )
            }

            ProvideBalanceTheme(palette = palette) {
                MaterialTheme(colorScheme = colorScheme) {
                    CompositionLocalProvider(LocalContentColor provides palette.primaryText) {
                        BalanceRootScreen(viewModel = viewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceRootScreen(viewModel: LedgerViewModel) {
    val state by viewModel.uiState.collectAsState()
    val haptics = LocalHapticFeedback.current
    var currentTab by remember { mutableStateOf(RootTab.LEDGER) }
    var showEditor by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<TransactionRecord?>(null) }
    var detailTransaction by remember { mutableStateOf<TransactionRecord?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showAccounts by remember { mutableStateOf(false) }
    var showPrivateSpace by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showDataManagement by remember { mutableStateOf(false) }
    var showSceneManagement by remember { mutableStateOf(false) }
    var showCategoryManagement by remember { mutableStateOf(false) }
    var categoryMgmtType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var categoryMgmtInitialEdit by remember { mutableStateOf<CategoryRecord?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DesignTokens.Colors.background)
            .statusBarsPadding()
    ) {
        when (currentTab) {
            RootTab.LEDGER -> {
                LedgerHomeScreen(
                    state = state,
                    onToggleViewMode = viewModel::toggleViewMode,
                    onOpenSettings = { showSettings = true },
                    onOpenSceneManagement = { showSceneManagement = true },
                    onSetActiveScene = viewModel::setActiveScene,
                    onCreateScene = viewModel::createScene,
                    onSetSceneFilter = viewModel::setSceneFilter,
                    onShiftMonth = viewModel::shiftMonth,
                    onJumpToMonth = viewModel::jumpToMonth,
                    onReturnToToday = viewModel::returnToToday,
                    onSelectDay = viewModel::selectDay,
                    onLongPressDay = { day ->
                        viewModel.selectDay(day)
                        editingTransaction = null
                        showEditor = true
                    },
                    onSelectDisplayMode = viewModel::setCalendarDisplayMode,
                    onTapTransaction = { tx ->
                        detailTransaction = tx
                    },
                    onDeleteTransaction = viewModel::deleteTransaction,
                    onOpenSearch = { showSearch = true },
                    onSetListSortOrder = viewModel::setListSortOrder,
                    onExecuteBatchCategoryUpdate = viewModel::executeBatchCategoryUpdate,
                    onExecuteBatchSceneUpdate = viewModel::executeBatchSceneUpdate,
                    onExecuteBatchDelete = viewModel::executeBatchDelete
                )
            }
            RootTab.STATS -> {
                InsightsScreen(
                    state = state,
                    onSetPeriodMode = viewModel::setInsightsPeriodMode,
                    onShiftPeriod = viewModel::shiftInsightsPeriod,
                    onJumpToPeriod = viewModel::jumpInsightsTo,
                    onReturnToToday = viewModel::returnInsightsToToday,
                    onSetSceneFilter = viewModel::setInsightsSceneFilter,
                    onJumpToLedgerDate = { dateKey ->
                        val ym = date.shiverlight.balance.domain.DateHelper.yearMonth(dateKey)
                        val day = date.shiverlight.balance.domain.DateHelper.dayOfMonth(dateKey)
                        if (ym != null && day != null) {
                            viewModel.jumpToMonth(ym.first, ym.second)
                            viewModel.selectDay(day)
                        }
                        currentTab = RootTab.LEDGER
                    },
                    onEditTransaction = { tx ->
                        editingTransaction = tx
                        showEditor = true
                    },
                    onDeleteTransaction = viewModel::deleteTransaction,
                    onSetSceneTimeRange = viewModel::setSceneTimeRange,
                    onSetSceneMetricMode = viewModel::setSceneMetricMode,
                    onToggleSceneIncludeArchived = viewModel::toggleSceneIncludeArchived,
                    onCreateScene = viewModel::createScene,
                    onOpenSceneManagement = { showSceneManagement = true },
                    getCategoryDetail = viewModel::insightsCategoryDetail,
                    getSceneDetail = viewModel::sceneDetail,
                    getSceneCategoryDetail = viewModel::sceneCategoryDetail,
                    getSceneComparison = viewModel::sceneComparison
                )
            }
        }

        state.filterFeedbackMessage?.let { msg ->
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = DesignTokens.Spacing.lg)
                    .padding(bottom = if (state.showUndoBanner) 136.dp else 84.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DesignTokens.Radius.md))
                    .background(DesignTokens.Colors.primaryText)
                    .padding(horizontal = DesignTokens.Spacing.md, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(msg, color = DesignTokens.Colors.paper, style = DesignTokens.Typography.caption)
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = { viewModel.setSceneFilter(date.shiverlight.balance.domain.SceneFilter.All) }) {
                    Text("查看全部", color = DesignTokens.Colors.selection, style = DesignTokens.Typography.captionAmount)
                }
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "关闭",
                    tint = DesignTokens.Colors.paper.copy(alpha = 0.75f),
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { viewModel.dismissFilterFeedback() }
                )
            }
        }

        if (state.showUndoBanner && currentTab == RootTab.LEDGER) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = DesignTokens.Spacing.lg)
                    .padding(bottom = 84.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DesignTokens.Radius.md))
                    .background(DesignTokens.Colors.primaryText)
                    .padding(horizontal = DesignTokens.Spacing.lg, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("已删除一笔记录", color = DesignTokens.Colors.paper, style = DesignTokens.Typography.body)
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = viewModel::undoDelete) {
                    Text("撤销", color = DesignTokens.Colors.selection, fontWeight = FontWeight.Medium)
                }
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "关闭",
                    tint = DesignTokens.Colors.paper.copy(alpha = 0.75f),
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { viewModel.dismissUndo() }
                )
            }
        }

        BottomNavBar(
            currentTab = currentTab,
            onSelectTab = { tab ->
                if (tab == RootTab.STATS) viewModel.enterInsightsTab()
                currentTab = tab
            },
            onTapAdd = {
                editingTransaction = null
                showEditor = true
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (showEditor) {
        val (initSceneId, initAutoApplied) = viewModel.initialSceneForEditor(
            existing = editingTransaction,
            targetDateKey = state.selectedDateKey
        )
        TransactionEditorSheet(
            existingTransaction = editingTransaction,
            initialDateKey = state.selectedDateKey,
            categories = state.allCategories,
            activeScenes = state.activeScenes,
            allScenesById = state.scenesById,
            initialSceneId = initSceneId,
            initialSceneIsAutoApplied = initAutoApplied,
            todayDateKey = state.todayDateKey,
            accounts = state.allAccounts,
            initialAccountId = state.defaultAccount?.id ?: AccountRecord.DEFAULT_MAIN_ID,
            onCreateScene = viewModel::createScene,
            onOpenSceneManagement = { showSceneManagement = true },
            onOpenCategoryManagement = { type, cat ->
                categoryMgmtType = type
                categoryMgmtInitialEdit = cat
                showCategoryManagement = true
            },
            onDismiss = { showEditor = false },
            onSave = { type, amountCents, categoryId, sceneId, epochMillis, remark, accountId, toAccountId ->
                if (state.hapticsEnabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                viewModel.saveTransaction(
                    existingId = editingTransaction?.id,
                    type = type,
                    amountCents = amountCents,
                    categoryId = categoryId,
                    sceneId = sceneId,
                    epochMillis = epochMillis,
                    remark = remark,
                    accountId = accountId,
                    toAccountId = toAccountId
                )
            },
            onDelete = if (editingTransaction == null) null else { id ->
                viewModel.deleteTransaction(id)
            }
        )
    }

    if (showSettings) {
        SettingsAndImportSheet(
            state = state,
            onSelectManualTheme = viewModel::selectManualTheme,
            onSetFollowSystem = viewModel::setFollowSystem,
            onSetDefaultLedgerView = viewModel::setDefaultLedgerView,
            onSetShowLunarCalendar = viewModel::setShowLunarCalendar,
            onSetHapticsEnabled = viewModel::setHapticsEnabled,
            onSetSoundEnabled = viewModel::setSoundEnabled,
            onSetSearchHistoryEnabled = viewModel::setSearchHistoryEnabled,
            onSetReceiptPaperStyle = viewModel::setReceiptPaperStyle,
            onSetReceiptPrivacyMode = viewModel::setReceiptPrivacyMode,
            onSetReceiptPrintAnimationEnabled = viewModel::setReceiptPrintAnimationEnabled,
            onSetReceiptTearEnabled = viewModel::setReceiptTearEnabled,
            onSetActiveScene = viewModel::setActiveScene,
            onOpenCategoryManagement = {
                categoryMgmtType = TransactionType.EXPENSE
                categoryMgmtInitialEdit = null
                showCategoryManagement = true
            },
            onOpenSceneManagement = { showSceneManagement = true },
            onOpenAccounts = { showAccounts = true },
            onOpenPrivateSpace = { showPrivateSpace = true },
            onOpenDataManagement = { showDataManagement = true },
            onParseBytes = viewModel::parseImportBytes,
            onCommitImport = viewModel::commitImport,
            onDismiss = { showSettings = false }
        )
    }

    detailTransaction?.let { tx ->
        TransactionDetailDialog(
            transaction = tx,
            categoryName = if (tx.type == TransactionType.TRANSFER) "转账" else (state.categoriesById[tx.categoryId]?.name ?: "其他"),
            accountName = viewModel.accountName(tx.accountId, tx.isPrivate),
            toAccountName = tx.toAccountId?.let { viewModel.accountName(it, tx.isPrivate) },
            sceneName = tx.sceneId?.let { state.scenesById[it]?.name },
            onEdit = {
                editingTransaction = tx
                showEditor = true
            },
            onDelete = { viewModel.deleteTransaction(tx.id) },
            onDismiss = { detailTransaction = null }
        )
    }

    if (showAccounts) {
        AccountsDialog(
            state = state,
            onCreateAccount = viewModel::createAccount,
            onUpdateAccount = viewModel::updateAccount,
            onSetArchived = viewModel::setAccountArchived,
            onOpenPrivateSpace = {
                showAccounts = false
                showPrivateSpace = true
            },
            onOpenTransfer = {
                showAccounts = false
                editingTransaction = null
                showEditor = true
            },
            onDismiss = { showAccounts = false }
        )
    }

    if (showPrivateSpace) {
        PrivateSpaceDialog(
            state = state,
            onSetupPasscode = viewModel::setupPrivatePasscode,
            onUnlockPasscode = viewModel::unlockPrivateSpace,
            onUnlockBiometrics = viewModel::unlockPrivateSpaceViaBiometrics,
            onLock = viewModel::lockPrivateSpace,
            onSetBiometrics = viewModel::setPrivateBiometricsEnabled,
            onSetHideEntry = viewModel::setHidePrivateEntry,
            onCreatePrivateAccount = viewModel::createPrivateAccount,
            onSavePrivateTransaction = viewModel::savePrivateTransaction,
            onDeletePrivateTransaction = viewModel::deletePrivateTransaction,
            onDismiss = { showPrivateSpace = false }
        )
    }

    if (showSearch) {
        SearchDialog(
            state = state,
            onRecordSearchKeyword = viewModel::recordSearchKeyword,
            onDeleteRecentSearch = viewModel::deleteRecentSearch,
            onClearRecentSearches = viewModel::clearRecentSearches,
            onEditTransaction = { tx ->
                editingTransaction = tx
                showEditor = true
            },
            onExecuteBatchCategoryUpdate = viewModel::executeBatchCategoryUpdate,
            onExecuteBatchSceneUpdate = viewModel::executeBatchSceneUpdate,
            onExecuteBatchDelete = viewModel::executeBatchDelete,
            onUndoBatchAction = viewModel::undoBatchAction,
            onDismissBatchUndo = viewModel::dismissBatchUndo,
            onDismiss = { showSearch = false }
        )
    }

    if (showDataManagement) {
        DataManagementDialog(
            state = state,
            onCreateFullBackupBytes = viewModel::createFullBackupBytes,
            onMarkBackupExported = viewModel::markBackupExported,
            onParseAnyImportBytes = viewModel::parseAnyImportBytes,
            onExecuteMergeImport = viewModel::executeMergeImport,
            onExecuteFullRestore = viewModel::executeFullRestore,
            onRunIntegrityCheck = viewModel::runIntegrityCheck,
            onListProtectiveBackups = viewModel::listProtectiveBackups,
            onClearAllBusinessData = viewModel::clearAllBusinessData,
            onFilterTransactionsForExport = viewModel::filterTransactionsForExport,
            onDismiss = { showDataManagement = false }
        )
    }

    if (showCategoryManagement) {
        CategoryManagementSheet(
            state = state,
            initialType = categoryMgmtType,
            initialEditCategory = categoryMgmtInitialEdit,
            onCreateCategory = viewModel::createCategory,
            onUpdateCategory = viewModel::updateCategory,
            onArchiveCategory = viewModel::archiveCategory,
            onRestoreCategory = viewModel::restoreCategory,
            onMoveCategory = viewModel::moveActiveCategory,
            onDismiss = { showCategoryManagement = false }
        )
    }

    if (showSceneManagement) {
        SceneManagementSheet(
            state = state,
            onSetActiveScene = viewModel::setActiveScene,
            onCreateScene = viewModel::createScene,
            onRenameScene = viewModel::renameScene,
            onArchiveScene = viewModel::archiveScene,
            onRestoreScene = viewModel::restoreScene,
            onMoveScene = viewModel::moveActiveScene,
            onPreviewBatch = viewModel::previewBatchSceneUpdate,
            onExecuteBatch = viewModel::batchUpdateScene,
            onDismiss = { showSceneManagement = false }
        )
    }
}

@Composable
private fun BottomNavBar(
    currentTab: RootTab,
    onSelectTab: (RootTab) -> Unit,
    onTapAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(DesignTokens.Colors.background.copy(alpha = 0.96f))
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 0.5.dp, color = DesignTokens.Colors.divider.copy(alpha = 0.6f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignTokens.Spacing.lg, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelectTab(RootTab.LEDGER) }
                    .padding(vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Book,
                    contentDescription = "账本",
                    tint = if (currentTab == RootTab.LEDGER) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "账本",
                    fontSize = 11.sp,
                    color = if (currentTab == RootTab.LEDGER) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText
                )
            }

            Box(
                modifier = Modifier
                    .offset(y = (-8).dp)
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(DesignTokens.Colors.accent)
                    .clickable(onClick = onTapAdd),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = "记一笔",
                    tint = DesignTokens.Colors.onAccent,
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelectTab(RootTab.STATS) }
                    .padding(vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PieChart,
                    contentDescription = "统计",
                    tint = if (currentTab == RootTab.STATS) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "统计",
                    fontSize = 11.sp,
                    color = if (currentTab == RootTab.STATS) DesignTokens.Colors.accent else DesignTokens.Colors.secondaryText
                )
            }
        }
    }
}

@Composable
private fun StatsPlaceholderScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DesignTokens.Colors.background)
            .padding(DesignTokens.Spacing.lg),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md),
            modifier = Modifier
                .fillMaxWidth()
                .background(DesignTokens.Colors.paper, RoundedCornerShape(DesignTokens.Radius.sm))
                .border(0.75.dp, DesignTokens.Colors.divider, RoundedCornerShape(DesignTokens.Radius.sm))
                .padding(DesignTokens.Spacing.xl)
        ) {
            Icon(
                imageVector = Icons.Outlined.BarChart,
                contentDescription = null,
                tint = DesignTokens.Colors.secondaryText,
                modifier = Modifier.size(32.dp)
            )
            Text("统计与生活小票", style = DesignTokens.Typography.sectionTitle)
            Text(
                text = "将在后续阶段开放月度收支分析与生活小票生成。",
                style = DesignTokens.Typography.body,
                color = DesignTokens.Colors.secondaryText,
                textAlign = TextAlign.Center
            )
        }
    }
}
