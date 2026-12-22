package date.shiverlight.balance.presentation

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import date.shiverlight.balance.data.BalanceDatabase
import date.shiverlight.balance.data.BatchScenePreview
import date.shiverlight.balance.data.DefaultCategories
import date.shiverlight.balance.data.PrivateVaultPayload
import date.shiverlight.balance.data.PrivateVaultStore
import date.shiverlight.balance.data.TransactionRepository
import date.shiverlight.balance.domain.AccountCalculator
import date.shiverlight.balance.domain.AccountKind
import date.shiverlight.balance.domain.AccountRecord
import date.shiverlight.balance.domain.AccountSummary
import date.shiverlight.balance.domain.TransactionSortOrder
import date.shiverlight.balance.designsystem.AppThemeId
import date.shiverlight.balance.designsystem.AppThemePalette
import date.shiverlight.balance.designsystem.DefaultLedgerView
import date.shiverlight.balance.designsystem.ThemeMode
import date.shiverlight.balance.domain.AmountParser
import date.shiverlight.balance.domain.BackupEngine
import date.shiverlight.balance.domain.BackupImportPreview
import date.shiverlight.balance.domain.BackupPreferencesDTO
import date.shiverlight.balance.domain.BatchUndoKind
import date.shiverlight.balance.domain.CalendarDisplayMode
import date.shiverlight.balance.domain.DataIntegrityChecker
import date.shiverlight.balance.domain.DataIntegrityReport
import date.shiverlight.balance.domain.DetectedImportFormat
import date.shiverlight.balance.domain.TransactionQuery
import date.shiverlight.balance.domain.TransactionQueryEngine
import date.shiverlight.balance.domain.TransactionQueryResult
import date.shiverlight.balance.domain.ReceiptExportBackground
import date.shiverlight.balance.domain.ReceiptPaperStyle
import date.shiverlight.balance.domain.ReceiptPrivacyMode
import date.shiverlight.balance.domain.CategoryDetailSummary
import date.shiverlight.balance.domain.CategoryRecord
import date.shiverlight.balance.domain.DailySummary
import date.shiverlight.balance.domain.DateHelper
import date.shiverlight.balance.domain.ImportPreviewResult
import date.shiverlight.balance.domain.InsightsCalculator
import date.shiverlight.balance.domain.InsightsPeriodMode
import date.shiverlight.balance.domain.InsightsSummary
import date.shiverlight.balance.domain.JsonImportParser
import date.shiverlight.balance.domain.LedgerScene
import date.shiverlight.balance.domain.LedgerViewMode
import date.shiverlight.balance.domain.MonthlySummary
import date.shiverlight.balance.domain.SceneComparisonSummary
import date.shiverlight.balance.domain.SceneDetailSummary
import date.shiverlight.balance.domain.SceneFilter
import date.shiverlight.balance.domain.SceneGroupKey
import date.shiverlight.balance.domain.SceneInsightsCalculator
import date.shiverlight.balance.domain.SceneMetricMode
import date.shiverlight.balance.domain.SceneSummaryItem
import date.shiverlight.balance.domain.SceneTimeRange
import date.shiverlight.balance.domain.StatisticsCalculator
import date.shiverlight.balance.domain.TransactionRecord
import date.shiverlight.balance.domain.TransactionType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class DayGroup(
    val dateKey: String,
    val transactions: List<TransactionRecord>,
    val summary: DailySummary
)

data class LedgerUiState(
    val currentYear: Int,
    val currentMonth: Int,
    val selectedDateKey: String,
    val todayDateKey: String,
    val viewMode: LedgerViewMode,
    val calendarDisplayMode: CalendarDisplayMode = CalendarDisplayMode.BOTH,
    val activeSceneId: String? = null,
    val sceneFilter: SceneFilter = SceneFilter.All,
    val allTransactions: List<TransactionRecord> = emptyList(),
    val allCategories: List<CategoryRecord> = emptyList(),
    val categoriesById: Map<String, CategoryRecord> = emptyMap(),
    val allScenes: List<LedgerScene> = emptyList(),
    val scenesById: Map<String, LedgerScene> = emptyMap(),
    val monthlySummary: MonthlySummary = MonthlySummary(2026, 1, 0, 0, 0),
    val dailySummaries: Map<String, DailySummary> = emptyMap(),
    val selectedDateTransactions: List<TransactionRecord> = emptyList(),
    val selectedDateSummary: DailySummary = DailySummary("", 0, 0),
    val monthDayGroups: List<DayGroup> = emptyList(),
    val lastDeletedTransaction: TransactionRecord? = null,
    val showUndoBanner: Boolean = false,
    val filterFeedbackMessage: String? = null,
    val insightsYear: Int = 2026,
    val insightsMonth: Int = 1,
    val insightsPeriodMode: InsightsPeriodMode = InsightsPeriodMode.monthly,
    val insightsSceneFilter: SceneFilter = SceneFilter.All,
    val insightsSummary: InsightsSummary? = null,
    val sceneTimeRange: SceneTimeRange = SceneTimeRange.AllTime,
    val sceneMetricMode: SceneMetricMode = SceneMetricMode.EXPENSE,
    val sceneIncludeArchived: Boolean = true,
    val sceneSummaryList: List<SceneSummaryItem> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.MANUAL,
    val selectedTheme: AppThemeId = AppThemeId.PAPER,
    val defaultLedgerView: DefaultLedgerView = DefaultLedgerView.REMEMBER_LAST,
    val showLunarCalendar: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val soundEnabled: Boolean = false,
    val receiptPaperStyle: ReceiptPaperStyle = ReceiptPaperStyle.ORIGINAL,
    val receiptPrivacyMode: ReceiptPrivacyMode = ReceiptPrivacyMode.EXPENSE_ONLY,
    val receiptPrintAnimationEnabled: Boolean = true,
    val receiptTearEnabled: Boolean = true,
    val receiptExportBackground: ReceiptExportBackground = ReceiptExportBackground.WITH_BACKGROUND,
    val lastBackupAtIso: String? = null,
    val searchHistoryEnabled: Boolean = false,
    val recentSearches: List<String> = emptyList(),
    val allAccounts: List<AccountRecord> = emptyList(),
    val accountsById: Map<String, AccountRecord> = emptyMap(),
    val listSortOrder: TransactionSortOrder = TransactionSortOrder.OCCURRED_TIME_DESC,
    val isPrivateUnlocked: Boolean = false,
    val privateAccounts: List<AccountRecord> = emptyList(),
    val privateTransactions: List<TransactionRecord> = emptyList(),
    val hasPrivatePasscode: Boolean = false,
    val privateBiometricsEnabled: Boolean = false,
    val hidePrivateEntry: Boolean = false,
    val batchUndoAction: BatchUndoKind? = null,
    val batchUndoConflictMessage: String? = null
) {
    val activeAccounts: List<AccountRecord>
        get() = allAccounts.filter { !it.archived }

    val defaultAccount: AccountRecord?
        get() = activeAccounts.firstOrNull { it.isDefault } ?: activeAccounts.firstOrNull()

    val totalAssetsCents: Long
        get() = AccountCalculator.totalAssetsCents(allAccounts, allTransactions)

    val activePrivateAccounts: List<AccountRecord>
        get() = privateAccounts.filter { !it.archived }

    val defaultPrivateAccount: AccountRecord?
        get() = activePrivateAccounts.firstOrNull { it.isDefault } ?: activePrivateAccounts.firstOrNull()
    val activeScenes: List<LedgerScene>
        get() = allScenes.filter { !it.archived }

    val archivedScenes: List<LedgerScene>
        get() = allScenes.filter { it.archived }

    val activeScene: LedgerScene?
        get() = activeSceneId?.let { scenesById[it] }

    val sceneFilterDisplayName: String?
        get() = when (val f = sceneFilter) {
            is SceneFilter.All -> null
            is SceneFilter.Unassigned -> "未设置场景"
            is SceneFilter.Scene -> scenesById[f.sceneId]?.name ?: "已归档场景"
        }

    val insightsSceneFilterDisplayName: String?
        get() = when (val f = insightsSceneFilter) {
            is SceneFilter.All -> null
            is SceneFilter.Unassigned -> "未设置场景"
            is SceneFilter.Scene -> scenesById[f.sceneId]?.name ?: "已归档场景"
        }

    val isInsightsShowingCurrentPeriod: Boolean
        get() {
            val todayYm = DateHelper.yearMonth(todayDateKey)
            return when (insightsPeriodMode) {
                InsightsPeriodMode.monthly, InsightsPeriodMode.scene -> todayYm?.first == insightsYear && todayYm.second == insightsMonth
                InsightsPeriodMode.yearly -> todayYm?.first == insightsYear
            }
        }

    val isShowingCurrentMonth: Boolean
        get() {
            val todayYm = DateHelper.yearMonth(todayDateKey)
            return todayYm?.first == currentYear && todayYm.second == currentMonth
        }
}

class LedgerViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("balance_prefs", Context.MODE_PRIVATE)
    private val receiptPrefs = application.getSharedPreferences("balance_receipt_prefs", Context.MODE_PRIVATE)
    private val viewModePrefKey = "ledger_view_mode"
    private val displayModePrefKey = "ledger_calendar_display_mode"
    private val activeSceneIdPrefKey = "ledger_active_scene_id"
    private val themeModePrefKey = "prefs_theme_mode"
    private val selectedThemePrefKey = "prefs_selected_theme"
    private val defaultLedgerViewPrefKey = "prefs_default_ledger_view"
    private val showLunarPrefKey = "prefs_show_lunar_calendar"
    private val hapticsPrefKey = "prefs_haptics_enabled"
    private val soundPrefKey = "prefs_sound_enabled"
    private val receiptPrivacyPrefKey = "prefs_receipt_privacy_mode"
    private val receiptPrintAnimPrefKey = "prefs_receipt_print_animation"
    private val receiptTearPrefKey = "prefs_receipt_tear_enabled"
    private val lastBackupAtPrefKey = "prefs_last_backup_at_iso"
    private val searchHistoryEnabledPrefKey = "prefs_search_history_enabled"
    private val recentSearchesPrefKey = "prefs_recent_searches"
    private val repository = TransactionRepository(BalanceDatabase.getInstance(application))
    private val privateVaultStore = PrivateVaultStore(application)
    private var hasInitializedInsightsPeriod = false

    private val _uiState = MutableStateFlow(createInitialState())
    val uiState: StateFlow<LedgerUiState> = _uiState.asStateFlow()

    init {
        reloadData()
    }

    private fun createInitialState(): LedgerUiState {
        val today = DateHelper.todayDateKey()
        val ym = DateHelper.yearMonth(today) ?: (2026 to 1)
        val defaultView = DefaultLedgerView.fromRaw(prefs.getString(defaultLedgerViewPrefKey, null))
        val initialViewMode = when (defaultView) {
            DefaultLedgerView.REMEMBER_LAST -> LedgerViewMode.fromRaw(prefs.getString(viewModePrefKey, null))
            DefaultLedgerView.CALENDAR -> LedgerViewMode.CALENDAR
            DefaultLedgerView.LIST -> LedgerViewMode.LIST
        }
        val savedDisplayName = prefs.getString(displayModePrefKey, null)
        val savedDisplay = CalendarDisplayMode.entries.firstOrNull { it.name == savedDisplayName }
            ?: CalendarDisplayMode.BOTH
        val savedActiveSceneId = prefs.getString(activeSceneIdPrefKey, null)
        val themeMode = ThemeMode.fromRaw(prefs.getString(themeModePrefKey, null))
        val selectedTheme = AppThemeId.fromRaw(prefs.getString(selectedThemePrefKey, null))
        val showLunar = prefs.getBoolean(showLunarPrefKey, false)
        val haptics = prefs.getBoolean(hapticsPrefKey, true)
        val sound = prefs.getBoolean(soundPrefKey, false)
        val paperStyleRaw = receiptPrefs.getString("paper_style", null)
        val paperStyle = ReceiptPaperStyle.entries.firstOrNull { it.name == paperStyleRaw } ?: ReceiptPaperStyle.ORIGINAL
        val exportBgRaw = receiptPrefs.getString("export_background", null)
        val exportBg = ReceiptExportBackground.entries.firstOrNull { it.name == exportBgRaw } ?: ReceiptExportBackground.WITH_BACKGROUND
        val privacyRaw = prefs.getString(receiptPrivacyPrefKey, null)
        val privacyMode = ReceiptPrivacyMode.entries.firstOrNull { it.name == privacyRaw } ?: ReceiptPrivacyMode.EXPENSE_ONLY
        val printAnim = prefs.getBoolean(receiptPrintAnimPrefKey, true)
        val tearEnabled = prefs.getBoolean(receiptTearPrefKey, true)
        val lastBackupIso = prefs.getString(lastBackupAtPrefKey, null)
        val searchHistEnabled = prefs.getBoolean(searchHistoryEnabledPrefKey, false)
        val recentRaw = prefs.getString(recentSearchesPrefKey, null)
        val recentList = if (recentRaw.isNullOrEmpty()) emptyList() else recentRaw.split("\n").filter { it.isNotEmpty() }

        return LedgerUiState(
            currentYear = ym.first,
            currentMonth = ym.second,
            selectedDateKey = today,
            todayDateKey = today,
            viewMode = initialViewMode,
            calendarDisplayMode = savedDisplay,
            activeSceneId = savedActiveSceneId,
            sceneFilter = SceneFilter.All, // Session-only
            insightsYear = ym.first,
            insightsMonth = ym.second,
            themeMode = themeMode,
            selectedTheme = selectedTheme,
            defaultLedgerView = defaultView,
            showLunarCalendar = showLunar,
            hapticsEnabled = haptics,
            soundEnabled = sound,
            receiptPaperStyle = paperStyle,
            receiptPrivacyMode = privacyMode,
            receiptPrintAnimationEnabled = printAnim,
            receiptTearEnabled = tearEnabled,
            receiptExportBackground = exportBg,
            lastBackupAtIso = lastBackupIso,
            searchHistoryEnabled = searchHistEnabled,
            recentSearches = recentList,
            hasPrivatePasscode = privateVaultStore.hasPasscode,
            privateBiometricsEnabled = privateVaultStore.isBiometricsEnabled,
            hidePrivateEntry = privateVaultStore.isEntryHidden
        )
    }

    fun selectManualTheme(id: AppThemeId) {
        prefs.edit()
            .putString(selectedThemePrefKey, id.name)
            .putString(themeModePrefKey, ThemeMode.MANUAL.name)
            .apply()
        _uiState.update { it.copy(selectedTheme = id, themeMode = ThemeMode.MANUAL) }
    }

    fun setFollowSystem(enabled: Boolean) {
        val nextMode = if (enabled) ThemeMode.FOLLOW_SYSTEM else ThemeMode.MANUAL
        prefs.edit().putString(themeModePrefKey, nextMode.name).apply()
        _uiState.update { it.copy(themeMode = nextMode) }
    }

    fun setDefaultLedgerView(view: DefaultLedgerView) {
        prefs.edit().putString(defaultLedgerViewPrefKey, view.name).apply()
        _uiState.update { it.copy(defaultLedgerView = view) }
    }

    fun setShowLunarCalendar(enabled: Boolean) {
        prefs.edit().putBoolean(showLunarPrefKey, enabled).apply()
        _uiState.update { it.copy(showLunarCalendar = enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(hapticsPrefKey, enabled).apply()
        _uiState.update { it.copy(hapticsEnabled = enabled) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(soundPrefKey, enabled).apply()
        _uiState.update { it.copy(soundEnabled = enabled) }
    }

    fun setReceiptPaperStyle(style: ReceiptPaperStyle) {
        receiptPrefs.edit().putString("paper_style", style.name).apply()
        _uiState.update { it.copy(receiptPaperStyle = style) }
    }

    fun setReceiptPrivacyMode(mode: ReceiptPrivacyMode) {
        prefs.edit().putString(receiptPrivacyPrefKey, mode.name).apply()
        _uiState.update { it.copy(receiptPrivacyMode = mode) }
    }

    fun setReceiptPrintAnimationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(receiptPrintAnimPrefKey, enabled).apply()
        _uiState.update { it.copy(receiptPrintAnimationEnabled = enabled) }
    }

    fun setReceiptTearEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(receiptTearPrefKey, enabled).apply()
        _uiState.update { it.copy(receiptTearEnabled = enabled) }
    }

    fun setReceiptExportBackground(bg: ReceiptExportBackground) {
        receiptPrefs.edit().putString("export_background", bg.name).apply()
        _uiState.update { it.copy(receiptExportBackground = bg) }
    }

    fun reloadData() {
        viewModelScope.launch {
            repository.seedDefaultCategoriesIfNeeded()
            repository.ensureDefaultAccountIfNeeded()
            val txList = repository.fetchAllTransactions()
            val catList = repository.fetchAllCategories()
            val catMap = catList.associateBy { it.id }
            val sceneList = repository.fetchAllScenes()
            val sceneMap = sceneList.associateBy { it.id }
            val accList = repository.fetchAllAccounts()
            val accMap = accList.associateBy { it.id }

            var activeId = _uiState.value.activeSceneId
            if (activeId != null) {
                val active = sceneMap[activeId]
                if (active == null || active.archived) {
                    activeId = null
                    prefs.edit().remove(activeSceneIdPrefKey).apply()
                }
            }

            _uiState.update { state ->
                recomputeDerived(
                    state.copy(
                        activeSceneId = activeId,
                        allTransactions = txList,
                        allCategories = catList,
                        categoriesById = catMap,
                        allScenes = sceneList,
                        scenesById = sceneMap,
                        allAccounts = accList,
                        accountsById = accMap
                    )
                )
            }
        }
    }

    private fun filterTransactions(txList: List<TransactionRecord>, filter: SceneFilter): List<TransactionRecord> =
        when (filter) {
            is SceneFilter.All -> txList
            is SceneFilter.Unassigned -> txList.filter { it.sceneId.isNullOrEmpty() }
            is SceneFilter.Scene -> txList.filter { it.sceneId == filter.sceneId }
        }

    private fun matchesFilter(tx: TransactionRecord, filter: SceneFilter): Boolean =
        when (filter) {
            is SceneFilter.All -> true
            is SceneFilter.Unassigned -> tx.sceneId.isNullOrEmpty()
            is SceneFilter.Scene -> tx.sceneId == filter.sceneId
        }

    private fun recomputeDerived(state: LedgerUiState): LedgerUiState {
        val tx = filterTransactions(state.allTransactions, state.sceneFilter)
        val y = state.currentYear
        val m = state.currentMonth
        val monthly = StatisticsCalculator.monthlySummary(y, m, tx)
        val dailyMap = StatisticsCalculator.dailySummaries(y, m, tx)
        val selectedTx = tx.filter { it.dateKey == state.selectedDateKey }.sortedByDescending { it.dateEpochMillis }
        val selectedSummary = StatisticsCalculator.dailySummary(state.selectedDateKey, tx)

        val monthPrefix = DateHelper.monthKey(y, m)
        val groups = tx.filter { it.dateKey.startsWith(monthPrefix) }
            .groupBy { it.dateKey }
            .entries
            .sortedByDescending { it.key }
            .map { (key, list) ->
                val sorted = when (state.listSortOrder) {
                    TransactionSortOrder.OCCURRED_TIME_DESC -> list.sortedByDescending { it.dateEpochMillis }
                    TransactionSortOrder.CREATED_TIME_DESC -> list.sortedByDescending { it.createdAtMillis ?: Long.MIN_VALUE }
                }
                DayGroup(key, sorted, StatisticsCalculator.dailySummary(key, sorted))
            }

        val insightsFiltered = filterTransactions(state.allTransactions, state.insightsSceneFilter)
        val computedInsights = InsightsCalculator.compute(
            mode = state.insightsPeriodMode,
            year = state.insightsYear,
            month = state.insightsMonth,
            todayDateKey = state.todayDateKey,
            transactions = insightsFiltered,
            categoriesById = state.categoriesById
        )

        val computedSceneList = SceneInsightsCalculator.computeSceneList(
            transactions = state.allTransactions,
            scenes = state.allScenes,
            timeRange = state.sceneTimeRange,
            metric = state.sceneMetricMode,
            includeArchived = state.sceneIncludeArchived,
            todayDateKey = state.todayDateKey
        )

        return state.copy(
            monthlySummary = monthly,
            dailySummaries = dailyMap,
            selectedDateTransactions = selectedTx,
            selectedDateSummary = selectedSummary,
            monthDayGroups = groups,
            insightsSummary = computedInsights,
            sceneSummaryList = computedSceneList
        )
    }

    fun toggleViewMode() {
        val next = if (_uiState.value.viewMode == LedgerViewMode.CALENDAR) LedgerViewMode.LIST else LedgerViewMode.CALENDAR
        prefs.edit().putString(viewModePrefKey, next.rawValue).apply()
        _uiState.update { it.copy(viewMode = next) }
    }

    fun setCalendarDisplayMode(mode: CalendarDisplayMode) {
        prefs.edit().putString(displayModePrefKey, mode.name).apply()
        _uiState.update { it.copy(calendarDisplayMode = mode) }
    }

    fun setSceneFilter(filter: SceneFilter) {
        _uiState.update { state ->
            recomputeDerived(state.copy(sceneFilter = filter, filterFeedbackMessage = null))
        }
    }

    fun dismissFilterFeedback() {
        _uiState.update { it.copy(filterFeedbackMessage = null) }
    }

    fun setActiveScene(sceneId: String?) {
        if (sceneId == null) {
            prefs.edit().remove(activeSceneIdPrefKey).apply()
        } else {
            prefs.edit().putString(activeSceneIdPrefKey, sceneId).apply()
        }
        _uiState.update { it.copy(activeSceneId = sceneId) }
    }

    fun initialSceneForEditor(existing: TransactionRecord?, targetDateKey: String): Pair<String?, Boolean> {
        if (existing != null) return existing.sceneId to false
        val state = _uiState.value
        val activeId = state.activeSceneId
        return if (targetDateKey == state.todayDateKey && activeId != null && state.scenesById[activeId]?.archived == false) {
            activeId to true
        } else {
            null to false
        }
    }

    fun shiftMonth(delta: Int) {
        val s = _uiState.value
        val (newY, newM) = DateHelper.shiftMonth(s.currentYear, s.currentMonth, delta)
        jumpToMonth(newY, newM)
    }

    fun jumpToMonth(year: Int, month: Int) {
        _uiState.update { state ->
            val todayYm = DateHelper.yearMonth(state.todayDateKey)
            val newSelected = if (todayYm?.first == year && todayYm.second == month) {
                state.todayDateKey
            } else {
                val prevDay = DateHelper.dayOfMonth(state.selectedDateKey) ?: 1
                val maxDay = DateHelper.daysInMonth(year, month)
                DateHelper.makeDateKey(year, month, prevDay.coerceIn(1, maxDay))
            }
            recomputeDerived(
                state.copy(
                    currentYear = year,
                    currentMonth = month,
                    selectedDateKey = newSelected
                )
            )
        }
    }

    fun returnToToday() {
        val today = DateHelper.todayDateKey()
        val ym = DateHelper.yearMonth(today) ?: return
        _uiState.update { state ->
            recomputeDerived(
                state.copy(
                    currentYear = ym.first,
                    currentMonth = ym.second,
                    selectedDateKey = today,
                    todayDateKey = today
                )
            )
        }
    }

    fun selectDay(day: Int) {
        _uiState.update { state ->
            val key = DateHelper.makeDateKey(state.currentYear, state.currentMonth, day)
            recomputeDerived(state.copy(selectedDateKey = key))
        }
    }

    fun saveTransaction(
        existingId: String?,
        type: TransactionType,
        amountCents: Long,
        categoryId: String,
        sceneId: String?,
        epochMillis: Long,
        remark: String?,
        accountId: String? = null,
        toAccountId: String? = null,
        occurredTimeZoneId: String? = null
    ) {
        if (DateHelper.isFutureMinute(epochMillis)) return
        viewModelScope.launch {
            val s = _uiState.value
            val finalCatId = if (type == TransactionType.TRANSFER) "cat_transfer" else categoryId.ifEmpty { DefaultCategories.fallbackCategoryId(type) }
            val tzId = occurredTimeZoneId?.takeIf { it.isNotBlank() } ?: java.time.ZoneId.systemDefault().id
            val zone = runCatching { java.time.ZoneId.of(tzId) }.getOrElse { java.time.ZoneId.systemDefault() }
            val dateKey = DateHelper.dateKey(epochMillis, zone)
            val cleanRemark = remark?.trim()?.takeIf { it.isNotEmpty() }
            val cleanSceneId = sceneId?.takeIf { it.isNotEmpty() }
            val resolvedAccountId = accountId?.takeIf { it.isNotBlank() } ?: (s.defaultAccount?.id ?: AccountRecord.DEFAULT_MAIN_ID)
            val resolvedToAccountId = if (type == TransactionType.TRANSFER) toAccountId?.takeIf { it.isNotBlank() } else null
            if (type == TransactionType.TRANSFER) {
                if (resolvedToAccountId == null || resolvedToAccountId == resolvedAccountId ||
                    s.accountsById[resolvedAccountId] == null || s.accountsById[resolvedToAccountId] == null
                ) return@launch
            }
            val now = System.currentTimeMillis()
            val existing = existingId?.let { id -> s.allTransactions.firstOrNull { it.id == id } }

            val record = TransactionRecord(
                id = existing?.id ?: "tx_${UUID.randomUUID()}",
                dateEpochMillis = epochMillis,
                dateKey = dateKey,
                occurredTimeZoneId = tzId,
                type = type,
                amount = amountCents,
                categoryId = finalCatId,
                accountId = resolvedAccountId,
                toAccountId = resolvedToAccountId,
                sceneId = cleanSceneId,
                remark = cleanRemark,
                hasReimbursement = existing?.hasReimbursement ?: false,
                sourceId = existing?.sourceId,
                isUserModified = existing != null,
                isPrivate = false,
                createdAtMillis = if (existing != null) existing.createdAtMillis else now,
                updatedAtMillis = now
            )
            repository.saveTransaction(record)
            val ym = DateHelper.yearMonth(dateKey)
            val txList = repository.fetchAllTransactions()
            _uiState.update { state ->
                val feedback = if (!matchesFilter(record, state.sceneFilter)) {
                    "记录已保存，当前筛选未显示"
                } else {
                    null
                }
                recomputeDerived(
                    state.copy(
                        currentYear = ym?.first ?: state.currentYear,
                        currentMonth = ym?.second ?: state.currentMonth,
                        selectedDateKey = dateKey,
                        allTransactions = txList,
                        filterFeedbackMessage = feedback
                    )
                )
            }
        }
    }

    fun deleteTransaction(id: String) {
        viewModelScope.launch {
            val snapshot = repository.deleteTransaction(id)
            if (snapshot != null) {
                val txList = repository.fetchAllTransactions()
                _uiState.update { state ->
                    recomputeDerived(
                        state.copy(
                            allTransactions = txList,
                            lastDeletedTransaction = snapshot,
                            showUndoBanner = true
                        )
                    )
                }
            }
        }
    }

    fun undoDelete() {
        val snapshot = _uiState.value.lastDeletedTransaction ?: return
        viewModelScope.launch {
            repository.restoreTransaction(snapshot)
            val txList = repository.fetchAllTransactions()
            _uiState.update { state ->
                recomputeDerived(
                    state.copy(
                        allTransactions = txList,
                        lastDeletedTransaction = null,
                        showUndoBanner = false
                    )
                )
            }
        }
    }

    fun dismissUndo() {
        _uiState.update { it.copy(lastDeletedTransaction = null, showUndoBanner = false) }
    }

    // MARK: - Category Management

    suspend fun createCategory(name: String, type: TransactionType, icon: String): CategoryRecord {
        val created = repository.createCategory(name, type, icon)
        reloadCategoriesSync()
        return created
    }

    suspend fun updateCategory(id: String, name: String, icon: String) {
        repository.updateCategory(id, name, icon)
        reloadCategoriesSync()
    }

    suspend fun archiveCategory(id: String) {
        repository.setCategoryArchived(id, true)
        reloadCategoriesSync()
    }

    suspend fun restoreCategory(id: String) {
        repository.setCategoryArchived(id, false)
        reloadCategoriesSync()
    }

    fun moveActiveCategory(type: TransactionType, id: String, delta: Int) {
        viewModelScope.launch {
            val list = _uiState.value.allCategories
                .filter { !it.archived && it.type == type }
                .sortedBy { it.sortOrder }
                .toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            if (idx == -1) return@launch
            val targetIdx = (idx + delta).coerceIn(0, list.lastIndex)
            if (idx == targetIdx) return@launch
            val moved = list.removeAt(idx)
            list.add(targetIdx, moved)
            repository.updateCategoryOrder(list.map { it.id })
            reloadCategoriesSync()
        }
    }

    private suspend fun reloadCategoriesSync() {
        val catList = repository.fetchAllCategories()
        val catMap = catList.associateBy { it.id }
        _uiState.update { state ->
            state.copy(allCategories = catList, categoriesById = catMap)
        }
    }

    // MARK: - Scene Management

    suspend fun createScene(name: String): LedgerScene {
        val created = repository.createScene(name)
        reloadScenesSync()
        return created
    }

    suspend fun renameScene(id: String, newName: String) {
        repository.renameScene(id, newName)
        reloadScenesSync()
    }

    suspend fun archiveScene(id: String) {
        repository.setSceneArchived(id, true)
        if (_uiState.value.activeSceneId == id) {
            setActiveScene(null)
        }
        reloadScenesSync()
    }

    suspend fun restoreScene(id: String) {
        repository.setSceneArchived(id, false)
        reloadScenesSync()
    }

    fun moveActiveScene(id: String, delta: Int) {
        viewModelScope.launch {
            val list = _uiState.value.activeScenes.toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            if (idx == -1) return@launch
            val targetIdx = (idx + delta).coerceIn(0, list.lastIndex)
            if (idx == targetIdx) return@launch
            val moved = list.removeAt(idx)
            list.add(targetIdx, moved)
            repository.updateSceneOrder(list.map { it.id })
            reloadScenesSync()
        }
    }

    suspend fun previewBatchSceneUpdate(
        startDateKey: String,
        endDateKey: String,
        onlyUnassigned: Boolean
    ): BatchScenePreview = repository.previewBatchSceneUpdate(startDateKey, endDateKey, onlyUnassigned)

    suspend fun batchUpdateScene(
        startDateKey: String,
        endDateKey: String,
        targetSceneId: String?,
        onlyUnassigned: Boolean
    ): Int {
        val count = repository.batchUpdateScene(startDateKey, endDateKey, targetSceneId, onlyUnassigned)
        val txList = repository.fetchAllTransactions()
        _uiState.update { state ->
            recomputeDerived(state.copy(allTransactions = txList))
        }
        return count
    }

    private suspend fun reloadScenesSync() {
        val sceneList = repository.fetchAllScenes()
        val sceneMap = sceneList.associateBy { it.id }
        _uiState.update { state ->
            recomputeDerived(state.copy(allScenes = sceneList, scenesById = sceneMap))
        }
    }

    // MARK: - Insights Actions

    fun enterInsightsTab() {
        if (!hasInitializedInsightsPeriod) {
            hasInitializedInsightsPeriod = true
            _uiState.update { state ->
                recomputeDerived(state.copy(insightsYear = state.currentYear, insightsMonth = state.currentMonth))
            }
        }
    }

    fun setInsightsPeriodMode(mode: InsightsPeriodMode) {
        _uiState.update { state -> recomputeDerived(state.copy(insightsPeriodMode = mode)) }
    }

    fun setInsightsSceneFilter(filter: SceneFilter) {
        _uiState.update { state -> recomputeDerived(state.copy(insightsSceneFilter = filter)) }
    }

    fun shiftInsightsPeriod(delta: Int) {
        _uiState.update { state ->
            when (state.insightsPeriodMode) {
                InsightsPeriodMode.monthly, InsightsPeriodMode.scene -> {
                    val (y, m) = DateHelper.shiftMonth(state.insightsYear, state.insightsMonth, delta)
                    recomputeDerived(state.copy(insightsYear = y, insightsMonth = m))
                }
                InsightsPeriodMode.yearly -> {
                    recomputeDerived(state.copy(insightsYear = state.insightsYear + delta))
                }
            }
        }
    }

    fun jumpInsightsTo(year: Int, month: Int) {
        _uiState.update { state -> recomputeDerived(state.copy(insightsYear = year, insightsMonth = month)) }
    }

    fun returnInsightsToToday() {
        val ym = DateHelper.yearMonth(_uiState.value.todayDateKey) ?: return
        _uiState.update { state -> recomputeDerived(state.copy(insightsYear = ym.first, insightsMonth = ym.second)) }
    }

    fun insightsCategoryDetail(categoryId: String, type: TransactionType): CategoryDetailSummary {
        val state = _uiState.value
        val filtered = filterTransactions(state.allTransactions, state.insightsSceneFilter)
        return InsightsCalculator.categoryDetail(
            categoryId = categoryId,
            type = type,
            mode = state.insightsPeriodMode,
            year = state.insightsYear,
            month = state.insightsMonth,
            transactions = filtered,
            categoriesById = state.categoriesById
        )
    }

    // MARK: - Scene Insights Actions (Phase 4B)

    fun setSceneTimeRange(range: SceneTimeRange) {
        _uiState.update { state -> recomputeDerived(state.copy(sceneTimeRange = range)) }
    }

    fun setSceneMetricMode(metric: SceneMetricMode) {
        _uiState.update { state -> recomputeDerived(state.copy(sceneMetricMode = metric)) }
    }

    fun toggleSceneIncludeArchived() {
        _uiState.update { state -> recomputeDerived(state.copy(sceneIncludeArchived = !state.sceneIncludeArchived)) }
    }

    fun sceneDetail(key: SceneGroupKey, timeRange: SceneTimeRange): SceneDetailSummary {
        val state = _uiState.value
        return SceneInsightsCalculator.computeSceneDetail(
            key = key,
            transactions = state.allTransactions,
            scenesById = state.scenesById,
            categoriesById = state.categoriesById,
            timeRange = timeRange,
            todayDateKey = state.todayDateKey
        )
    }

    fun sceneCategoryDetail(
        sceneKey: SceneGroupKey,
        categoryId: String,
        type: TransactionType,
        timeRange: SceneTimeRange
    ): CategoryDetailSummary {
        val state = _uiState.value
        val ranged = SceneInsightsCalculator.filterByTimeRange(state.allTransactions, timeRange, state.todayDateKey)
        val sceneScoped = ranged.filter { SceneInsightsCalculator.groupKey(it, state.scenesById) == sceneKey }
        val periodTypeTxs = sceneScoped.filter { it.type == type }
        val totalOfType = periodTypeTxs.sumOf { it.amount }
        val catTxs = periodTypeTxs.filter { it.categoryId == categoryId }.sortedByDescending { it.dateEpochMillis }
        val catTotal = catTxs.sumOf { it.amount }
        val avg = InsightsCalculator.divideAndRoundCents(catTotal, catTxs.size)
        val maxCents = catTxs.maxOfOrNull { it.amount } ?: 0L
        val pctText = if (totalOfType > 0L) "${InsightsCalculator.formatPercentageTwoDecimals(catTotal, totalOfType)}%" else "0.00%"
        val category = state.categoriesById[categoryId] ?: CategoryRecord(
            id = categoryId,
            name = "未知分类",
            type = type,
            icon = "other",
            sortOrder = 999,
            archived = false
        )
        return CategoryDetailSummary(
            category = category,
            totalCents = catTotal,
            percentageText = pctText,
            count = catTxs.size,
            averageCents = avg,
            maxCents = maxCents,
            transactions = catTxs
        )
    }

    fun sceneComparison(keyA: SceneGroupKey, keyB: SceneGroupKey, timeRange: SceneTimeRange): SceneComparisonSummary {
        val state = _uiState.value
        return SceneInsightsCalculator.computeComparison(
            keyA = keyA,
            keyB = keyB,
            transactions = state.allTransactions,
            scenesById = state.scenesById,
            categoriesById = state.categoriesById,
            timeRange = timeRange,
            todayDateKey = state.todayDateKey
        )
    }

    // MARK: - Import

    suspend fun parseImportBytes(bytes: ByteArray): ImportPreviewResult {
        val existingIds = repository.existingTransactionIds()
        return JsonImportParser.parse(bytes, existingIds)
    }

    suspend fun commitImport(preview: ImportPreviewResult): Int {
        val count = repository.commitImport(preview.validItems)
        val txList = repository.fetchAllTransactions()
        val catList = repository.fetchAllCategories()
        val catMap = catList.associateBy { it.id }
        _uiState.update { state ->
            val targetYm = preview.latestImportedYearMonth
            val newY = targetYm?.first ?: state.currentYear
            val newM = targetYm?.second ?: state.currentMonth
            val prevDay = DateHelper.dayOfMonth(state.selectedDateKey) ?: 1
            val maxDay = DateHelper.daysInMonth(newY, newM)
            val newSelected = DateHelper.makeDateKey(newY, newM, prevDay.coerceIn(1, maxDay))
            recomputeDerived(
                state.copy(
                    currentYear = newY,
                    currentMonth = newM,
                    selectedDateKey = newSelected,
                    allTransactions = txList,
                    allCategories = catList,
                    categoriesById = catMap
                )
            )
        }
        return count
    }

    // MARK: - Phase 6B Full Backup, Merge, Restore, Export & Integrity

    fun exportPreferencesDTO(): BackupPreferencesDTO {
        val s = _uiState.value
        return BackupPreferencesDTO(
            themeMode = s.themeMode.name.lowercase(),
            selectedTheme = s.selectedTheme.name.lowercase(),
            defaultLedgerView = s.defaultLedgerView.name.lowercase(),
            showLunarCalendar = s.showLunarCalendar,
            hapticsEnabled = s.hapticsEnabled,
            soundEnabled = s.soundEnabled,
            activeSceneId = s.activeSceneId,
            receiptPaperStyle = s.receiptPaperStyle.name.lowercase(),
            receiptPrivacyMode = s.receiptPrivacyMode.name.lowercase(),
            receiptPrintAnimationEnabled = s.receiptPrintAnimationEnabled,
            receiptTearEnabled = s.receiptTearEnabled,
            receiptExportBackground = s.receiptExportBackground.name.lowercase()
        )
    }

    private fun applyRestoredPreferences(p: BackupPreferencesDTO?, validScenes: List<LedgerScene>) {
        if (p == null) return
        p.themeMode?.let { raw ->
            val mapped = if (raw.equals("followSystem", true) || raw.equals("follow_system", true)) ThemeMode.FOLLOW_SYSTEM else ThemeMode.MANUAL
            setFollowSystem(mapped == ThemeMode.FOLLOW_SYSTEM)
        }
        p.selectedTheme?.let { raw ->
            AppThemeId.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }?.let { id ->
                prefs.edit().putString(selectedThemePrefKey, id.name).apply()
                _uiState.update { it.copy(selectedTheme = id) }
            }
        }
        p.defaultLedgerView?.let { raw ->
            val dv = when {
                raw.equals("calendar", true) -> DefaultLedgerView.CALENDAR
                raw.equals("list", true) -> DefaultLedgerView.LIST
                else -> DefaultLedgerView.REMEMBER_LAST
            }
            setDefaultLedgerView(dv)
        }
        p.showLunarCalendar?.let { setShowLunarCalendar(it) }
        p.hapticsEnabled?.let { setHapticsEnabled(it) }
        p.soundEnabled?.let { setSoundEnabled(it) }
        p.receiptPaperStyle?.let { raw ->
            ReceiptPaperStyle.entries.firstOrNull { it.name.equals(raw, true) }?.let { setReceiptPaperStyle(it) }
        }
        p.receiptPrivacyMode?.let { raw ->
            val pm = when {
                raw.equals("full", true) -> ReceiptPrivacyMode.FULL
                raw.equals("ratioOnly", true) || raw.equals("ratio_only", true) -> ReceiptPrivacyMode.RATIO_ONLY
                else -> ReceiptPrivacyMode.EXPENSE_ONLY
            }
            setReceiptPrivacyMode(pm)
        }
        p.receiptPrintAnimationEnabled?.let { setReceiptPrintAnimationEnabled(it) }
        p.receiptTearEnabled?.let { setReceiptTearEnabled(it) }
        p.receiptExportBackground?.let { raw ->
            val bg = if (raw.equals("transparent", true)) ReceiptExportBackground.TRANSPARENT else ReceiptExportBackground.WITH_BACKGROUND
            setReceiptExportBackground(bg)
        }
        val targetActive = p.activeSceneId?.takeIf { sid -> validScenes.any { it.id == sid && !it.archived } }
        setActiveScene(targetActive)
    }

    suspend fun createFullBackupBytes(): ByteArray {
        val ctx = getApplication<Application>()
        val verName = try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "1.0.0"
        } catch (_: Exception) { "1.0.0" }
        val txs = repository.fetchAllTransactions()
        val cats = repository.fetchAllCategories()
        val scenes = repository.fetchAllScenes()
        val doc = BackupEngine.buildBackupDocument(
            transactions = txs,
            categories = cats,
            scenes = scenes,
            preferences = exportPreferencesDTO(),
            appVersion = verName
        )
        return BackupEngine.encodeBackupJson(doc)
    }

    fun markBackupExported() {
        val iso = BackupEngine.isoString(System.currentTimeMillis())
        prefs.edit().putString(lastBackupAtPrefKey, iso).apply()
        _uiState.update { it.copy(lastBackupAtIso = iso) }
    }

    private fun protectiveBackupDir(): java.io.File {
        val dir = java.io.File(getApplication<Application>().filesDir, "protective_backups")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun listProtectiveBackups(): List<java.io.File> {
        return protectiveBackupDir().listFiles()
            ?.filter { it.isFile && it.extension.equals("json", ignoreCase = true) }
            ?.sortedByDescending { it.name }
            ?: emptyList()
    }

    suspend fun createAndVerifyProtectiveBackup(): java.io.File {
        val bytes = createFullBackupBytes()
        val dir = protectiveBackupDir()
        if (dir.usableSpace < bytes.size * 2L + 1_048_576L) {
            throw IllegalStateException("可用存储空间不足，无法安全创建保护性备份。")
        }
        val sdf = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
        val file = java.io.File(dir, "ProtectiveBackup_${sdf.format(java.util.Date())}.json")
        file.writeBytes(bytes)

        val verifyBytes = file.readBytes()
        val (_, verifyPreview) = BackupEngine.parseAnyImport(verifyBytes, emptyList(), emptyList(), emptyList())
        if (!verifyPreview.canFullRestore) {
            file.delete()
            throw IllegalStateException("保护性备份校验失败，已中止恢复。")
        }

        val all = listProtectiveBackups()
        if (all.size > 3) {
            all.drop(3).forEach { it.delete() }
        }
        return file
    }

    suspend fun parseAnyImportBytes(bytes: ByteArray): Pair<DetectedImportFormat, BackupImportPreview> {
        val txs = repository.fetchAllTransactions()
        val cats = repository.fetchAllCategories()
        val scenes = repository.fetchAllScenes()
        return BackupEngine.parseAnyImport(bytes, txs, cats, scenes)
    }

    suspend fun executeMergeImport(format: DetectedImportFormat, preview: BackupImportPreview): Int {
        return when (format) {
            is DetectedImportFormat.LegacyArray -> commitImport(format.preview)
            is DetectedImportFormat.FullBackup, is DetectedImportFormat.UniversalTransactions -> {
                val count = repository.commitMergeImport(
                    categories = preview.categoriesToInsert,
                    scenes = preview.scenesToInsert,
                    transactions = preview.transactionsToInsert
                )
                reloadData()
                val latest = preview.transactionsToInsert.maxOfOrNull { it.dateKey }
                if (latest != null) {
                    val ym = DateHelper.yearMonth(latest)
                    if (ym != null) jumpToMonth(ym.first, ym.second)
                }
                count
            }
        }
    }

    suspend fun executeFullRestore(preview: BackupImportPreview, restorePreferences: Boolean) {
        if (!preview.canFullRestore) {
            throw IllegalStateException(preview.fullRestoreBlockedReason ?: "该文件不支持全量恢复。")
        }
        createAndVerifyProtectiveBackup()
        repository.replaceAllAtomically(
            categories = preview.fullRestoreCategories,
            scenes = preview.fullRestoreScenes,
            transactions = preview.fullRestoreTransactions
        )
        if (restorePreferences) {
            applyRestoredPreferences(preview.preferences, preview.fullRestoreScenes)
        } else {
            val activeId = _uiState.value.activeSceneId
            if (activeId != null && preview.fullRestoreScenes.none { it.id == activeId && !it.archived }) {
                setActiveScene(null)
            }
        }
        reloadData()
        val latest = preview.fullRestoreTransactions.maxOfOrNull { it.dateKey }
        if (latest != null) {
            val ym = DateHelper.yearMonth(latest)
            if (ym != null) jumpToMonth(ym.first, ym.second)
        }
    }

    fun runIntegrityCheck(): DataIntegrityReport {
        val s = _uiState.value
        return DataIntegrityChecker.check(
            transactions = s.allTransactions,
            categories = s.allCategories,
            scenes = s.allScenes,
            activeSceneId = s.activeSceneId
        )
    }

    suspend fun clearAllBusinessData() {
        repository.clearAllBusinessData()
        setActiveScene(null)
        _uiState.update {
            it.copy(
                sceneFilter = SceneFilter.All,
                insightsSceneFilter = SceneFilter.All,
                lastDeletedTransaction = null,
                showUndoBanner = false
            )
        }
        reloadData()
        returnToToday()
    }

    fun filterTransactionsForExport(
        startDateKey: String?,
        endDateKey: String?,
        typeFilter: TransactionType?,
        categoryId: String?,
        sceneFilter: SceneFilter
    ): List<TransactionRecord> {
        return _uiState.value.allTransactions.filter { tx ->
            if (startDateKey != null && tx.dateKey < startDateKey) return@filter false
            if (endDateKey != null && tx.dateKey > endDateKey) return@filter false
            if (typeFilter != null && tx.type != typeFilter) return@filter false
            if (categoryId != null && tx.categoryId != categoryId) return@filter false
            when (sceneFilter) {
                is SceneFilter.All -> true
                is SceneFilter.Unassigned -> tx.sceneId.isNullOrEmpty()
                is SceneFilter.Scene -> tx.sceneId == sceneFilter.sceneId
            }
        }
    }

    // MARK: - Phase 6C Search, Recent History & Batch Operations

    fun runTransactionQuery(query: TransactionQuery): TransactionQueryResult {
        val s = _uiState.value
        return TransactionQueryEngine.execute(
            query = query,
            transactions = s.allTransactions,
            categoriesById = s.categoriesById,
            scenesById = s.scenesById,
            todayDateKey = s.todayDateKey
        )
    }

    fun setSearchHistoryEnabled(enabled: Boolean) {
        val editor = prefs.edit().putBoolean(searchHistoryEnabledPrefKey, enabled)
        if (!enabled) editor.remove(recentSearchesPrefKey)
        editor.apply()
        _uiState.update {
            it.copy(
                searchHistoryEnabled = enabled,
                recentSearches = if (enabled) it.recentSearches else emptyList()
            )
        }
    }

    fun recordSearchKeyword(raw: String) {
        val s = _uiState.value
        if (!s.searchHistoryEnabled) return
        val normalized = raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
        if (normalized.isEmpty()) return
        val updated = (listOf(normalized) + s.recentSearches.filter { it != normalized }).take(8)
        prefs.edit().putString(recentSearchesPrefKey, updated.joinToString("\n")).apply()
        _uiState.update { it.copy(recentSearches = updated) }
    }

    fun deleteRecentSearch(keyword: String) {
        val updated = _uiState.value.recentSearches.filter { it != keyword }
        prefs.edit().putString(recentSearchesPrefKey, updated.joinToString("\n")).apply()
        _uiState.update { it.copy(recentSearches = updated) }
    }

    fun clearRecentSearches() {
        prefs.edit().remove(recentSearchesPrefKey).apply()
        _uiState.update { it.copy(recentSearches = emptyList()) }
    }

    suspend fun executeBatchCategoryUpdate(ids: Set<String>, targetCategoryId: String): Int {
        val prev = repository.batchUpdateCategory(ids, targetCategoryId)
        if (prev.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    batchUndoAction = BatchUndoKind.CategoryChange(prev, targetCategoryId),
                    batchUndoConflictMessage = null
                )
            }
        }
        reloadData()
        return prev.size
    }

    suspend fun executeBatchSceneUpdate(ids: Set<String>, targetSceneId: String?, onlyUnassigned: Boolean): Int {
        val prev = repository.batchUpdateScene(ids, targetSceneId, onlyUnassigned)
        if (prev.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    batchUndoAction = BatchUndoKind.SceneChange(prev, targetSceneId),
                    batchUndoConflictMessage = null
                )
            }
        }
        reloadData()
        return prev.size
    }

    suspend fun executeBatchDelete(ids: Set<String>): Int {
        val deleted = repository.batchDeleteTransactions(ids)
        if (deleted.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    batchUndoAction = BatchUndoKind.Delete(deleted),
                    batchUndoConflictMessage = null
                )
            }
        }
        reloadData()
        return deleted.size
    }

    suspend fun undoBatchAction(): Pair<Int, Int> {
        val s = _uiState.value
        val action = s.batchUndoAction ?: return 0 to 0
        val currentById = s.allTransactions.associateBy { it.id }

        var conflictCount = 0
        val safeSnapshots: List<TransactionRecord>
        val isDeleteUndo: Boolean

        when (action) {
            is BatchUndoKind.Delete -> {
                isDeleteUndo = true
                safeSnapshots = action.deleted.filter { snap ->
                    if (currentById[snap.id] != null) {
                        conflictCount++
                        false
                    } else true
                }
            }
            is BatchUndoKind.CategoryChange -> {
                isDeleteUndo = false
                safeSnapshots = action.previous.filter { snap ->
                    val cur = currentById[snap.id]
                    if (cur == null || cur.categoryId != action.targetCategoryId) {
                        conflictCount++
                        false
                    } else true
                }
            }
            is BatchUndoKind.SceneChange -> {
                isDeleteUndo = false
                safeSnapshots = action.previous.filter { snap ->
                    val cur = currentById[snap.id]
                    if (cur == null || cur.sceneId != action.targetSceneId) {
                        conflictCount++
                        false
                    } else true
                }
            }
        }

        val (restored, repoConflicts) = repository.batchRestoreSnapshots(safeSnapshots, isDeleteUndo)
        val totalConflicts = conflictCount + repoConflicts
        _uiState.update {
            it.copy(
                batchUndoAction = null,
                batchUndoConflictMessage = if (totalConflicts > 0) "部分账单（$totalConflicts 笔）在批量操作后已被修改，已保留最新修改。" else null
            )
        }
        reloadData()
        return restored to totalConflicts
    }

    fun dismissBatchUndo() {
        _uiState.update { it.copy(batchUndoAction = null, batchUndoConflictMessage = null) }
    }

    fun setListSortOrder(order: TransactionSortOrder) {
        _uiState.update { recomputeDerived(it.copy(listSortOrder = order)) }
    }

    fun accountName(id: String, isPrivate: Boolean = false): String {
        val s = _uiState.value
        return if (isPrivate) {
            s.privateAccounts.firstOrNull { it.id == id }?.name ?: "私密账户"
        } else {
            s.accountsById[id]?.name ?: "日常账户"
        }
    }

    fun accountSummary(account: AccountRecord): AccountSummary {
        val s = _uiState.value
        val source = if (account.isPrivate) s.privateTransactions else s.allTransactions
        return AccountCalculator.summarize(account, source)
    }

    suspend fun createAccount(name: String, kind: AccountKind, icon: String, initialBalanceCents: Long, isDefault: Boolean): AccountRecord {
        val acc = repository.createAccount(name, kind, icon, initialBalanceCents, isDefault)
        reloadData()
        return acc
    }

    suspend fun updateAccount(id: String, name: String, kind: AccountKind, icon: String, initialBalanceCents: Long, isDefault: Boolean) {
        repository.updateAccount(id, name, kind, icon, initialBalanceCents, isDefault)
        reloadData()
    }

    suspend fun setAccountArchived(id: String, archived: Boolean) {
        repository.setAccountArchived(id, archived)
        reloadData()
    }

    fun setPrivateBiometricsEnabled(enabled: Boolean) {
        privateVaultStore.isBiometricsEnabled = enabled
        _uiState.update { it.copy(privateBiometricsEnabled = enabled) }
    }

    fun setHidePrivateEntry(hidden: Boolean) {
        privateVaultStore.isEntryHidden = hidden
        _uiState.update { it.copy(hidePrivateEntry = hidden) }
    }

    fun setupPrivatePasscode(passcode: String) {
        privateVaultStore.setPasscode(passcode)
        val payload = privateVaultStore.loadVault()
        privateVaultStore.saveVault(payload)
        _uiState.update {
            it.copy(
                hasPrivatePasscode = true,
                isPrivateUnlocked = true,
                privateAccounts = payload.accounts,
                privateTransactions = payload.transactions
            )
        }
    }

    fun unlockPrivateSpace(passcode: String): Boolean {
        if (!privateVaultStore.verifyPasscode(passcode)) return false
        val payload = privateVaultStore.loadVault()
        _uiState.update {
            it.copy(
                isPrivateUnlocked = true,
                privateAccounts = payload.accounts,
                privateTransactions = payload.transactions
            )
        }
        return true
    }

    fun unlockPrivateSpaceViaBiometrics() {
        if (!privateVaultStore.hasPasscode) return
        val payload = privateVaultStore.loadVault()
        _uiState.update {
            it.copy(
                isPrivateUnlocked = true,
                privateAccounts = payload.accounts,
                privateTransactions = payload.transactions
            )
        }
    }

    fun lockPrivateSpace() {
        _uiState.update {
            it.copy(
                isPrivateUnlocked = false,
                privateAccounts = emptyList(),
                privateTransactions = emptyList()
            )
        }
    }

    fun createPrivateAccount(name: String, kind: AccountKind, icon: String, initialBalanceCents: Long, isDefault: Boolean) {
        val s = _uiState.value
        if (!s.isPrivateUnlocked) return
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val base = if (isDefault || s.privateAccounts.isEmpty()) {
            s.privateAccounts.map { it.copy(isDefault = false) }
        } else {
            s.privateAccounts
        }
        val nextOrder = (base.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val next = base + AccountRecord(
            id = "pacc_${UUID.randomUUID().toString().take(8)}",
            name = trimmed,
            kind = kind,
            icon = icon.ifEmpty { kind.defaultIcon },
            initialBalanceCents = initialBalanceCents,
            isPrivate = true,
            isDefault = isDefault || base.isEmpty(),
            sortOrder = nextOrder,
            archived = false,
            createdAtMillis = System.currentTimeMillis()
        )
        privateVaultStore.saveVault(PrivateVaultPayload(next, s.privateTransactions))
        _uiState.update { it.copy(privateAccounts = next) }
    }

    fun savePrivateTransaction(
        existingId: String?,
        type: TransactionType,
        amountCents: Long,
        categoryId: String,
        sceneId: String?,
        epochMillis: Long,
        remark: String?,
        accountId: String?,
        toAccountId: String? = null
    ) {
        val s = _uiState.value
        if (!s.isPrivateUnlocked || DateHelper.isFutureMinute(epochMillis)) return
        val finalCatId = if (type == TransactionType.TRANSFER) "cat_transfer" else categoryId.ifEmpty { DefaultCategories.fallbackCategoryId(type) }
        val tzId = java.time.ZoneId.systemDefault().id
        val dateKey = DateHelper.dateKey(epochMillis)
        val resolvedAcc = accountId?.takeIf { it.isNotBlank() } ?: (s.defaultPrivateAccount?.id ?: AccountRecord.DEFAULT_PRIVATE_ID)
        val resolvedTo = if (type == TransactionType.TRANSFER) toAccountId?.takeIf { it.isNotBlank() } else null
        if (type == TransactionType.TRANSFER) {
            if (resolvedTo == null || resolvedTo == resolvedAcc ||
                s.privateAccounts.none { it.id == resolvedAcc } || s.privateAccounts.none { it.id == resolvedTo }
            ) return
        }
        val now = System.currentTimeMillis()
        val existing = existingId?.let { id -> s.privateTransactions.firstOrNull { it.id == id } }
        val record = TransactionRecord(
            id = existing?.id ?: "ptx_${UUID.randomUUID()}",
            dateEpochMillis = epochMillis,
            dateKey = dateKey,
            occurredTimeZoneId = tzId,
            type = type,
            amount = amountCents,
            categoryId = finalCatId,
            accountId = resolvedAcc,
            toAccountId = resolvedTo,
            sceneId = sceneId?.takeIf { it.isNotEmpty() },
            remark = remark?.trim()?.takeIf { it.isNotEmpty() },
            hasReimbursement = false,
            sourceId = null,
            isUserModified = existing != null,
            isPrivate = true,
            createdAtMillis = if (existing != null) existing.createdAtMillis else now,
            updatedAtMillis = now
        )
        val next = (listOf(record) + s.privateTransactions.filterNot { it.id == record.id }).sortedByDescending { it.dateEpochMillis }
        privateVaultStore.saveVault(PrivateVaultPayload(s.privateAccounts, next))
        _uiState.update { it.copy(privateTransactions = next) }
    }

    fun deletePrivateTransaction(id: String) {
        val s = _uiState.value
        if (!s.isPrivateUnlocked) return
        val next = s.privateTransactions.filterNot { it.id == id }
        privateVaultStore.saveVault(PrivateVaultPayload(s.privateAccounts, next))
        _uiState.update { it.copy(privateTransactions = next) }
    }
}
