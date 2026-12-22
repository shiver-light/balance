import Foundation
import SwiftUI
import UIKit

@MainActor
@Observable
final class LedgerViewModel {
    private let repository: TransactionRepository
    private let userDefaults: UserDefaults
    private let viewModeKey = "balance.ledger.viewMode"
    private let calendarDisplayModeKey = "balance.ledger.calendarDisplayMode"
    private let activeSceneIdKey = "balance.ledger.activeSceneId"
    private let themeModeKey = "balance.prefs.themeMode"
    private let selectedThemeKey = "balance.prefs.selectedTheme"
    private let defaultLedgerViewKey = "balance.prefs.defaultLedgerView"
    private let showLunarCalendarKey = "balance.prefs.showLunarCalendar"
    private let hapticsEnabledKey = "balance.prefs.hapticsEnabled"
    private let soundEnabledKey = "balance.prefs.soundEnabled"
    private let receiptPaperStyleKey = "balance_receipt_paper_style"
    private let receiptPrivacyModeKey = "balance.prefs.receiptPrivacyMode"
    private let receiptPrintAnimKey = "balance.prefs.receiptPrintAnimationEnabled"
    private let receiptTearKey = "balance.prefs.receiptTearEnabled"
    private let receiptExportBgKey = "balance_receipt_export_background"
    private let lastBackupAtKey = "balance.prefs.lastBackupAt"
    private let searchHistoryEnabledKey = "balance.prefs.searchHistoryEnabled"
    private let recentSearchesKey = "balance.prefs.recentSearches"

    var currentYear: Int
    var currentMonth: Int
    var selectedDateKey: String
    var viewMode: LedgerViewMode {
        didSet {
            userDefaults.set(viewMode.rawValue, forKey: viewModeKey)
        }
    }
    var calendarDisplayMode: CalendarDisplayMode {
        didSet {
            userDefaults.set(calendarDisplayMode.rawValue, forKey: calendarDisplayModeKey)
        }
    }
    var activeSceneId: String? {
        didSet {
            if let activeSceneId {
                userDefaults.set(activeSceneId, forKey: activeSceneIdKey)
            } else {
                userDefaults.removeObject(forKey: activeSceneIdKey)
            }
        }
    }
    var themeMode: ThemeMode {
        didSet { userDefaults.set(themeMode.rawValue, forKey: themeModeKey) }
    }
    var selectedTheme: AppThemeId {
        didSet { userDefaults.set(selectedTheme.rawValue, forKey: selectedThemeKey) }
    }
    var defaultLedgerView: DefaultLedgerView {
        didSet { userDefaults.set(defaultLedgerView.rawValue, forKey: defaultLedgerViewKey) }
    }
    var showLunarCalendar: Bool {
        didSet { userDefaults.set(showLunarCalendar, forKey: showLunarCalendarKey) }
    }
    var hapticsEnabled: Bool {
        didSet { userDefaults.set(hapticsEnabled, forKey: hapticsEnabledKey) }
    }
    var soundEnabled: Bool {
        didSet { userDefaults.set(soundEnabled, forKey: soundEnabledKey) }
    }
    var receiptPaperStyle: ReceiptPaperStyle {
        didSet { userDefaults.set(receiptPaperStyle.rawValue, forKey: receiptPaperStyleKey) }
    }
    var receiptPrivacyMode: ReceiptPrivacyMode {
        didSet { userDefaults.set(receiptPrivacyMode.rawValue, forKey: receiptPrivacyModeKey) }
    }
    var receiptPrintAnimationEnabled: Bool {
        didSet { userDefaults.set(receiptPrintAnimationEnabled, forKey: receiptPrintAnimKey) }
    }
    var receiptTearEnabled: Bool {
        didSet { userDefaults.set(receiptTearEnabled, forKey: receiptTearKey) }
    }
    var receiptExportBackground: ReceiptExportBackground {
        didSet { userDefaults.set(receiptExportBackground.rawValue, forKey: receiptExportBgKey) }
    }
    var lastBackupAtIso: String? {
        didSet {
            if let lastBackupAtIso {
                userDefaults.set(lastBackupAtIso, forKey: lastBackupAtKey)
            } else {
                userDefaults.removeObject(forKey: lastBackupAtKey)
            }
        }
    }
    var searchHistoryEnabled: Bool {
        didSet {
            userDefaults.set(searchHistoryEnabled, forKey: searchHistoryEnabledKey)
            if !searchHistoryEnabled {
                recentSearches = []
            }
        }
    }
    var recentSearches: [String] {
        didSet {
            userDefaults.set(recentSearches, forKey: recentSearchesKey)
        }
    }
    var batchUndoAction: BatchUndoKind?
    var batchUndoConflictMessage: String?
    /// Session-only filter; always resets to .all on app restart.
    var sceneFilter: SceneFilter = .all

    // Insights state (independent from Ledger home browsing & filter)
    var insightsYear: Int
    var insightsMonth: Int
    var insightsPeriodMode: InsightsPeriodMode = .monthly
    var insightsSceneFilter: SceneFilter = .all
    private var hasInitializedInsightsPeriod = false

    // Scene Insights state (Phase 4B, independent of activeSceneId & home/monthly filters)
    var sceneTimeRange: SceneTimeRange = .allTime
    var sceneMetricMode: SceneMetricMode = .expense
    var sceneIncludeArchived: Bool = true

    private(set) var allTransactions: [TransactionRecord] = []
    private(set) var categoriesById: [String: CategoryRecord] = [:]
    private(set) var allCategories: [CategoryRecord] = []
    private(set) var allScenes: [LedgerScene] = []
    private(set) var scenesById: [String: LedgerScene] = [:]
    private(set) var allAccounts: [AccountRecord] = []
    private(set) var accountsById: [String: AccountRecord] = [:]
    var listSortOrder: TransactionSortOrder = .occurredTimeDesc

    // Private Space (strictly isolated in encrypted PrivateVaultStore; empty in memory when locked)
    let privateVaultStore: PrivateVaultStore
    private(set) var isPrivateUnlocked: Bool = false
    private(set) var privateAccounts: [AccountRecord] = []
    private(set) var privateTransactions: [TransactionRecord] = []
    var hasPrivatePasscode: Bool { privateVaultStore.hasPasscode }
    var privateBiometricsEnabled: Bool {
        get { privateVaultStore.isBiometricsEnabled }
        set { privateVaultStore.isBiometricsEnabled = newValue }
    }
    var hidePrivateEntry: Bool {
        get { privateVaultStore.isEntryHidden }
        set { privateVaultStore.isEntryHidden = newValue }
    }

    var lastDeletedTransaction: TransactionRecord?
    var showUndoBanner: Bool = false
    var filterFeedbackMessage: String?

    init(
        repository: TransactionRepository,
        userDefaults: UserDefaults = .standard,
        privateVaultStore: PrivateVaultStore? = nil
    ) {
        self.repository = repository
        self.userDefaults = userDefaults
        self.privateVaultStore = privateVaultStore ?? PrivateVaultStore(defaults: userDefaults)

        let todayKey = DateHelper.dateKey(from: Date())
        let ym = DateHelper.yearMonth(from: todayKey) ?? (2026, 1)
        self.currentYear = ym.year
        self.currentMonth = ym.month
        self.selectedDateKey = todayKey
        self.insightsYear = ym.year
        self.insightsMonth = ym.month

        let defaultView: DefaultLedgerView
        if let rawDefault = userDefaults.string(forKey: defaultLedgerViewKey),
           let parsedDefault = DefaultLedgerView(rawValue: rawDefault) {
            defaultView = parsedDefault
        } else {
            defaultView = .rememberLast
        }
        self.defaultLedgerView = defaultView

        switch defaultView {
        case .rememberLast:
            if let savedRaw = userDefaults.string(forKey: viewModeKey),
               let savedMode = LedgerViewMode(rawValue: savedRaw) {
                self.viewMode = savedMode
            } else {
                self.viewMode = .calendar
            }
        case .calendar:
            self.viewMode = .calendar
        case .list:
            self.viewMode = .list
        }

        if let savedDisplayRaw = userDefaults.string(forKey: calendarDisplayModeKey),
           let savedDisplay = CalendarDisplayMode(rawValue: savedDisplayRaw) {
            self.calendarDisplayMode = savedDisplay
        } else {
            self.calendarDisplayMode = .both
        }

        self.themeMode = ThemeMode(rawValue: userDefaults.string(forKey: themeModeKey) ?? "") ?? .manual
        self.selectedTheme = AppThemeId(rawValue: userDefaults.string(forKey: selectedThemeKey) ?? "") ?? .paper
        self.showLunarCalendar = userDefaults.object(forKey: showLunarCalendarKey) as? Bool ?? false
        self.hapticsEnabled = userDefaults.object(forKey: hapticsEnabledKey) as? Bool ?? true
        self.soundEnabled = userDefaults.object(forKey: soundEnabledKey) as? Bool ?? false
        self.receiptPaperStyle = ReceiptPaperStyle(rawValue: userDefaults.string(forKey: receiptPaperStyleKey) ?? "") ?? .original
        self.receiptPrivacyMode = ReceiptPrivacyMode(rawValue: userDefaults.string(forKey: receiptPrivacyModeKey) ?? "") ?? .expenseOnly
        self.receiptPrintAnimationEnabled = userDefaults.object(forKey: receiptPrintAnimKey) as? Bool ?? true
        self.receiptTearEnabled = userDefaults.object(forKey: receiptTearKey) as? Bool ?? true
        self.receiptExportBackground = ReceiptExportBackground(rawValue: userDefaults.string(forKey: receiptExportBgKey) ?? "") ?? .withBackground
        self.lastBackupAtIso = userDefaults.string(forKey: lastBackupAtKey)
        self.searchHistoryEnabled = userDefaults.object(forKey: searchHistoryEnabledKey) as? Bool ?? false
        self.recentSearches = userDefaults.stringArray(forKey: recentSearchesKey) ?? []

        self.activeSceneId = userDefaults.string(forKey: activeSceneIdKey)

        reloadData()
    }

    func resolvedTheme(systemIsDark: Bool) -> AppThemePalette {
        AppThemePalette.resolve(themeMode: themeMode, selectedTheme: selectedTheme, systemIsDark: systemIsDark)
    }

    func selectManualTheme(_ id: AppThemeId) {
        selectedTheme = id
        themeMode = .manual
    }

    func setFollowSystem(_ enabled: Bool) {
        themeMode = enabled ? .followSystem : .manual
    }

    func reloadData() {
        do {
            try repository.seedDefaultCategoriesIfNeeded()
            try repository.ensureDefaultAccountIfNeeded()
            allTransactions = try repository.fetchAllTransactions()
            allCategories = try repository.fetchAllCategories()
            categoriesById = Dictionary(uniqueKeysWithValues: allCategories.map { ($0.id, $0) })
            allScenes = try repository.fetchAllScenes()
            scenesById = Dictionary(uniqueKeysWithValues: allScenes.map { ($0.id, $0) })
            allAccounts = try repository.fetchAllAccounts()
            accountsById = Dictionary(uniqueKeysWithValues: allAccounts.map { ($0.id, $0) })

            if let activeId = activeSceneId,
               let active = scenesById[activeId],
               active.archived {
                activeSceneId = nil
            } else if let activeId = activeSceneId, scenesById[activeId] == nil {
                activeSceneId = nil
            }
        } catch {
            // Keep existing state on unexpected fetch error
        }
    }

    var activeScenes: [LedgerScene] {
        allScenes.filter { !$0.archived }
    }

    var archivedScenes: [LedgerScene] {
        allScenes.filter { $0.archived }
    }

    var activeScene: LedgerScene? {
        activeSceneId.flatMap { scenesById[$0] }
    }

    var filteredTransactions: [TransactionRecord] {
        switch sceneFilter {
        case .all:
            return allTransactions
        case .unassigned:
            return allTransactions.filter { $0.sceneId == nil || $0.sceneId?.isEmpty == true }
        case .scene(let id):
            return allTransactions.filter { $0.sceneId == id }
        }
    }

    var sceneFilterDisplayName: String? {
        switch sceneFilter {
        case .all:
            return nil
        case .unassigned:
            return "未设置场景"
        case .scene(let id):
            return scenesById[id]?.name ?? "已归档场景"
        }
    }

    var monthlySummary: MonthlySummary {
        StatisticsCalculator.monthlySummary(year: currentYear, month: currentMonth, transactions: filteredTransactions)
    }

    var dailySummaries: [String: DailySummary] {
        StatisticsCalculator.dailySummaries(year: currentYear, month: currentMonth, transactions: filteredTransactions)
    }

    var selectedDateTransactions: [TransactionRecord] {
        filteredTransactions
            .filter { $0.dateKey == selectedDateKey }
            .sorted { $0.date > $1.date }
    }

    var selectedDateSummary: DailySummary {
        StatisticsCalculator.dailySummary(dateKey: selectedDateKey, transactions: filteredTransactions)
    }

    var currentMonthGroupedByDay: [(dateKey: String, transactions: [TransactionRecord], summary: DailySummary)] {
        let prefix = DateHelper.monthKey(year: currentYear, month: currentMonth)
        let monthTx = filteredTransactions.filter { $0.dateKey.hasPrefix(prefix) }
        let grouped = Dictionary(grouping: monthTx, by: \.dateKey)
        return grouped.keys.sorted(by: >).map { key in
            let list = (grouped[key] ?? []).sorted { lhs, rhs in
                switch listSortOrder {
                case .occurredTimeDesc:
                    return lhs.date > rhs.date
                case .createdTimeDesc:
                    return (lhs.createdAt ?? .distantPast) > (rhs.createdAt ?? .distantPast)
                }
            }
            let summary = StatisticsCalculator.dailySummary(dateKey: key, transactions: list)
            return (key, list, summary)
        }
    }

    var todayDateKey: String {
        DateHelper.dateKey(from: Date())
    }

    var isShowingCurrentMonth: Bool {
        let todayYM = DateHelper.yearMonth(from: todayDateKey)
        return todayYM?.year == currentYear && todayYM?.month == currentMonth
    }

    func categoryName(for categoryId: String) -> String {
        categoriesById[categoryId]?.name ?? "其他"
    }

    func categoryIcon(for categoryId: String) -> String {
        categoriesById[categoryId]?.icon ?? "other"
    }

    func sceneName(for sceneId: String?) -> String? {
        guard let sceneId, !sceneId.isEmpty else { return nil }
        return scenesById[sceneId]?.name
    }

    func shiftMonth(by delta: Int) {
        let shifted = DateHelper.shiftMonth(year: currentYear, month: currentMonth, by: delta)
        jumpToMonth(year: shifted.year, month: shifted.month)
    }

    func jumpToMonth(year: Int, month: Int) {
        currentYear = year
        currentMonth = month
        let todayYM = DateHelper.yearMonth(from: todayDateKey)
        if todayYM?.year == year && todayYM?.month == month {
            selectedDateKey = todayDateKey
        } else {
            let previousDay = DateHelper.dayOfMonth(from: selectedDateKey) ?? 1
            let maxDay = DateHelper.daysInMonth(year: year, month: month)
            let clampedDay = min(max(1, previousDay), maxDay)
            selectedDateKey = DateHelper.makeDateKey(year: year, month: month, day: clampedDay)
        }
    }

    func returnToToday() {
        let today = todayDateKey
        if let ym = DateHelper.yearMonth(from: today) {
            currentYear = ym.year
            currentMonth = ym.month
        }
        selectedDateKey = today
    }

    func selectDay(_ day: Int) {
        selectedDateKey = DateHelper.makeDateKey(year: currentYear, month: currentMonth, day: day)
    }

    func initialSceneForEditor(existing: TransactionRecord?, targetDateKey: String) -> (sceneId: String?, isAutoApplied: Bool) {
        if let existing {
            return (existing.sceneId, false)
        }
        if targetDateKey == todayDateKey, let activeId = activeSceneId, scenesById[activeId]?.archived == false {
            return (activeId, true)
        }
        return (nil, false)
    }

    func saveTransaction(
        existingId: String?,
        type: TransactionType,
        amountCents: Int64,
        categoryId: String,
        sceneId: String?,
        date: Date,
        remark: String?,
        accountId: String? = nil,
        toAccountId: String? = nil,
        occurredTimeZoneId: String? = nil,
        rejectFutureTime: Bool = false
    ) {
        if rejectFutureTime && DateHelper.isFutureMinute(date) { return }
        let finalCategoryId = (type == .transfer) ? "cat_transfer" : (categoryId.isEmpty ? DefaultCategories.fallbackCategoryId(for: type) : categoryId)
        let tzId = (occurredTimeZoneId?.isEmpty == false) ? occurredTimeZoneId! : TimeZone.current.identifier
        let tz = TimeZone(identifier: tzId) ?? .current
        let dateKey = DateHelper.dateKey(from: date, timeZone: tz)
        let trimmedRemark = remark?.trimmingCharacters(in: .whitespacesAndNewlines)
        let finalRemark = (trimmedRemark?.isEmpty == false) ? trimmedRemark : nil
        let normalizedSceneId = (sceneId?.isEmpty == false) ? sceneId : nil
        let resolvedAccountId = (accountId?.isEmpty == false) ? accountId! : (defaultAccount?.id ?? AccountRecord.defaultMainId)
        let resolvedToAccountId = (type == .transfer && toAccountId?.isEmpty == false) ? toAccountId : nil
        if type == .transfer {
            guard let toId = resolvedToAccountId,
                  toId != resolvedAccountId,
                  accountsById[resolvedAccountId] != nil,
                  accountsById[toId] != nil else { return }
        }
        let now = Date()

        let existing = existingId.flatMap { id in allTransactions.first(where: { $0.id == id }) }
        let record = TransactionRecord(
            id: existing?.id ?? "tx_\(UUID().uuidString.lowercased())",
            date: date,
            dateKey: dateKey,
            occurredTimeZoneId: tzId,
            type: type,
            amount: amountCents,
            categoryId: finalCategoryId,
            accountId: resolvedAccountId,
            toAccountId: resolvedToAccountId,
            sceneId: normalizedSceneId,
            remark: finalRemark,
            hasReimbursement: existing?.hasReimbursement ?? false,
            sourceId: existing?.sourceId,
            isUserModified: existing != nil,
            isPrivate: false,
            createdAt: existing != nil ? existing?.createdAt : now,
            updatedAt: now
        )
        try? repository.saveTransaction(record, markUserModified: true)
        if hapticsEnabled {
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
        }
        reloadData()

        if let ym = DateHelper.yearMonth(from: dateKey) {
            currentYear = ym.year
            currentMonth = ym.month
        }
        selectedDateKey = dateKey

        if !matchesCurrentFilter(record) {
            filterFeedbackMessage = "记录已保存，当前筛选未显示"
        } else {
            filterFeedbackMessage = nil
        }
    }

    private func matchesCurrentFilter(_ tx: TransactionRecord) -> Bool {
        switch sceneFilter {
        case .all:
            return true
        case .unassigned:
            return tx.sceneId == nil || tx.sceneId?.isEmpty == true
        case .scene(let id):
            return tx.sceneId == id
        }
    }

    func deleteTransaction(id: String) {
        if let snapshot = try? repository.deleteTransaction(id: id) {
            lastDeletedTransaction = snapshot
            showUndoBanner = true
            reloadData()
        }
    }

    func undoDelete() {
        guard let snapshot = lastDeletedTransaction else { return }
        try? repository.restoreTransaction(snapshot)
        lastDeletedTransaction = nil
        showUndoBanner = false
        reloadData()
    }

    func dismissUndo() {
        lastDeletedTransaction = nil
        showUndoBanner = false
    }

    // MARK: - Category Management Actions

    func activeCategories(for type: TransactionType) -> [CategoryRecord] {
        allCategories.filter { !$0.archived && $0.type == type }.sorted { $0.sortOrder < $1.sortOrder }
    }

    func archivedCategories(for type: TransactionType) -> [CategoryRecord] {
        allCategories.filter { $0.archived && $0.type == type }.sorted { $0.sortOrder < $1.sortOrder }
    }

    func createCategory(name: String, type: TransactionType, icon: String) throws -> CategoryRecord {
        let created = try repository.createCategory(name: name, type: type, icon: icon)
        reloadData()
        return created
    }

    func updateCategory(id: String, name: String, icon: String) throws {
        try repository.updateCategory(id: id, name: name, icon: icon)
        reloadData()
    }

    func archiveCategory(id: String) throws {
        try repository.setCategoryArchived(id: id, archived: true)
        reloadData()
    }

    func restoreCategory(id: String) throws {
        try repository.setCategoryArchived(id: id, archived: false)
        reloadData()
    }

    func moveActiveCategories(type: TransactionType, from source: IndexSet, to destination: Int) {
        var list = activeCategories(for: type)
        list.move(fromOffsets: source, toOffset: destination)
        try? repository.updateCategoryOrder(orderedIds: list.map(\.id))
        reloadData()
    }

    // MARK: - Scene Management Actions

    func setActiveScene(_ id: String?) {
        activeSceneId = id
    }

    func createScene(name: String) throws -> LedgerScene {
        let created = try repository.createScene(name: name)
        reloadData()
        return created
    }

    func renameScene(id: String, newName: String) throws {
        try repository.renameScene(id: id, newName: newName)
        reloadData()
    }

    func archiveScene(id: String) throws {
        try repository.setSceneArchived(id: id, archived: true)
        if activeSceneId == id {
            activeSceneId = nil
        }
        reloadData()
    }

    func restoreScene(id: String) throws {
        try repository.setSceneArchived(id: id, archived: false)
        reloadData()
    }

    func moveActiveScenes(from source: IndexSet, to destination: Int) {
        var current = activeScenes
        current.move(fromOffsets: source, toOffset: destination)
        let orderedIds = current.map(\.id)
        try? repository.updateSceneOrder(orderedIds: orderedIds)
        reloadData()
    }

    func previewBatchSceneUpdate(startDateKey: String, endDateKey: String, onlyUnassigned: Bool) throws -> BatchScenePreview {
        try repository.previewBatchSceneUpdate(
            startDateKey: startDateKey,
            endDateKey: endDateKey,
            onlyUnassigned: onlyUnassigned
        )
    }

    func batchUpdateScene(startDateKey: String, endDateKey: String, targetSceneId: String?, onlyUnassigned: Bool) throws -> Int {
        let count = try repository.batchUpdateScene(
            startDateKey: startDateKey,
            endDateKey: endDateKey,
            targetSceneId: targetSceneId,
            onlyUnassigned: onlyUnassigned
        )
        reloadData()
        return count
    }

    // MARK: - Insights Actions & Computed Properties

    func enterInsightsTab() {
        if !hasInitializedInsightsPeriod {
            insightsYear = currentYear
            insightsMonth = currentMonth
            hasInitializedInsightsPeriod = true
        }
    }

    var insightsFilteredTransactions: [TransactionRecord] {
        switch insightsSceneFilter {
        case .all:
            return allTransactions
        case .unassigned:
            return allTransactions.filter { $0.sceneId == nil || $0.sceneId?.isEmpty == true }
        case .scene(let id):
            return allTransactions.filter { $0.sceneId == id }
        }
    }

    var insightsSceneFilterDisplayName: String? {
        switch insightsSceneFilter {
        case .all: return nil
        case .unassigned: return "未设置场景"
        case .scene(let id): return scenesById[id]?.name ?? "已归档场景"
        }
    }

    var insightsSummary: InsightsSummary {
        InsightsCalculator.compute(
            mode: insightsPeriodMode,
            year: insightsYear,
            month: insightsMonth,
            todayDateKey: todayDateKey,
            transactions: insightsFilteredTransactions,
            categoriesById: categoriesById
        )
    }

    func insightsCategoryDetail(categoryId: String, type: TransactionType) -> CategoryDetailSummary {
        InsightsCalculator.categoryDetail(
            categoryId: categoryId,
            type: type,
            mode: insightsPeriodMode,
            year: insightsYear,
            month: insightsMonth,
            transactions: insightsFilteredTransactions,
            categoriesById: categoriesById
        )
    }

    // MARK: - Scene Insights (Phase 4B)

    var sceneSummaryList: [SceneSummaryItem] {
        SceneInsightsCalculator.computeSceneList(
            transactions: allTransactions,
            scenes: allScenes,
            timeRange: sceneTimeRange,
            metric: sceneMetricMode,
            includeArchived: sceneIncludeArchived,
            todayDateKey: todayDateKey
        )
    }

    func sceneDetail(key: SceneGroupKey, timeRange: SceneTimeRange) -> SceneDetailSummary {
        SceneInsightsCalculator.computeSceneDetail(
            key: key,
            transactions: allTransactions,
            scenesById: scenesById,
            categoriesById: categoriesById,
            timeRange: timeRange,
            todayDateKey: todayDateKey
        )
    }

    func sceneCategoryDetail(
        sceneKey: SceneGroupKey,
        categoryId: String,
        type: TransactionType,
        timeRange: SceneTimeRange
    ) -> CategoryDetailSummary {
        let ranged = SceneInsightsCalculator.filterByTimeRange(
            transactions: allTransactions,
            timeRange: timeRange,
            todayDateKey: todayDateKey
        )
        let sceneScoped = ranged.filter {
            SceneInsightsCalculator.groupKey(for: $0, scenesById: scenesById) == sceneKey
        }
        let periodTypeTxs = sceneScoped.filter { $0.type == type }
        let totalOfType = periodTypeTxs.reduce(Int64(0)) { $0 + $1.amount }
        let catTxs = periodTypeTxs.filter { $0.categoryId == categoryId }.sorted { $0.date > $1.date }
        let catTotal = catTxs.reduce(Int64(0)) { $0 + $1.amount }
        let avg = InsightsCalculator.divideAndRoundCents(catTotal, by: catTxs.count)
        let maxCents = catTxs.map(\.amount).max() ?? 0
        let pctText = totalOfType > 0 ? "\(InsightsCalculator.formatPercentageTwoDecimals(catTotal, denominator: totalOfType))%" : "0.00%"

        let category = categoriesById[categoryId] ?? CategoryRecord(
            id: categoryId,
            name: "未知分类",
            type: type,
            icon: "other",
            sortOrder: 999,
            archived: false
        )
        return CategoryDetailSummary(
            category: category,
            totalCents: catTotal,
            percentageText: pctText,
            count: catTxs.count,
            averageCents: avg,
            maxCents: maxCents,
            transactions: catTxs
        )
    }

    func sceneComparison(keyA: SceneGroupKey, keyB: SceneGroupKey, timeRange: SceneTimeRange) -> SceneComparisonSummary {
        SceneInsightsCalculator.computeComparison(
            keyA: keyA,
            keyB: keyB,
            transactions: allTransactions,
            scenesById: scenesById,
            categoriesById: categoriesById,
            timeRange: timeRange,
            todayDateKey: todayDateKey
        )
    }

    var isInsightsShowingCurrentPeriod: Bool {
        let todayYM = DateHelper.yearMonth(from: todayDateKey)
        switch insightsPeriodMode {
        case .monthly, .scene:
            return todayYM?.year == insightsYear && todayYM?.month == insightsMonth
        case .yearly:
            return todayYM?.year == insightsYear
        }
    }

    func shiftInsightsPeriod(by delta: Int) {
        switch insightsPeriodMode {
        case .monthly, .scene:
            let shifted = DateHelper.shiftMonth(year: insightsYear, month: insightsMonth, by: delta)
            insightsYear = shifted.year
            insightsMonth = shifted.month
        case .yearly:
            insightsYear += delta
        }
    }

    func returnInsightsToToday() {
        if let ym = DateHelper.yearMonth(from: todayDateKey) {
            insightsYear = ym.year
            insightsMonth = ym.month
        }
    }

    // MARK: - Import

    func existingTransactionIds() -> Set<String> {
        (try? repository.existingTransactionIds()) ?? Set(allTransactions.map(\.id))
    }

    func commitImport(_ preview: ImportPreviewResult) throws -> Int {
        let count = try repository.commitImport(items: preview.validItems)
        reloadData()
        if let ym = preview.latestImportedYearMonth {
            jumpToMonth(year: ym.year, month: ym.month)
        }
        return count
    }

    // MARK: - Phase 6B Full Backup, Merge, Restore, Export & Integrity

    var earliestDateKey: String? {
        allTransactions.map(\.dateKey).min()
    }

    var latestDateKey: String? {
        allTransactions.map(\.dateKey).max()
    }

    func exportPreferencesDTO() -> BackupPreferencesDTO {
        BackupPreferencesDTO(
            themeMode: themeMode.rawValue,
            selectedTheme: selectedTheme.rawValue,
            defaultLedgerView: defaultLedgerView.rawValue,
            showLunarCalendar: showLunarCalendar,
            hapticsEnabled: hapticsEnabled,
            soundEnabled: soundEnabled,
            activeSceneId: activeSceneId,
            receiptPaperStyle: receiptPaperStyle.rawValue,
            receiptPrivacyMode: receiptPrivacyMode.rawValue,
            receiptPrintAnimationEnabled: receiptPrintAnimationEnabled,
            receiptTearEnabled: receiptTearEnabled,
            receiptExportBackground: receiptExportBackground.rawValue
        )
    }

    func applyRestoredPreferences(_ prefs: BackupPreferencesDTO?, validScenes: [LedgerScene]) {
        guard let prefs else { return }
        if let raw = prefs.themeMode, let tm = ThemeMode(rawValue: raw) { themeMode = tm }
        if let raw = prefs.selectedTheme, let th = AppThemeId(rawValue: raw) { selectedTheme = th }
        if let raw = prefs.defaultLedgerView, let dv = DefaultLedgerView(rawValue: raw) { defaultLedgerView = dv }
        if let v = prefs.showLunarCalendar { showLunarCalendar = v }
        if let v = prefs.hapticsEnabled { hapticsEnabled = v }
        if let v = prefs.soundEnabled { soundEnabled = v }
        if let raw = prefs.receiptPaperStyle, let ps = ReceiptPaperStyle(rawValue: raw) { receiptPaperStyle = ps }
        if let raw = prefs.receiptPrivacyMode, let pm = ReceiptPrivacyMode(rawValue: raw) { receiptPrivacyMode = pm }
        if let v = prefs.receiptPrintAnimationEnabled { receiptPrintAnimationEnabled = v }
        if let v = prefs.receiptTearEnabled { receiptTearEnabled = v }
        if let raw = prefs.receiptExportBackground, let bg = ReceiptExportBackground(rawValue: raw) { receiptExportBackground = bg }
        if let sid = prefs.activeSceneId, let scene = validScenes.first(where: { $0.id == sid && !$0.archived }) {
            activeSceneId = scene.id
        } else {
            activeSceneId = nil
        }
    }

    func createFullBackupData() throws -> Data {
        let appVer = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0"
        let txs = try repository.fetchAllTransactions()
        let cats = try repository.fetchAllCategories()
        let scenes = try repository.fetchAllScenes()
        let doc = BackupEngine.buildBackupDocument(
            transactions: txs,
            categories: cats,
            scenes: scenes,
            preferences: exportPreferencesDTO(),
            appVersion: appVer
        )
        return try BackupEngine.encodeBackupJSON(doc)
    }

    func markBackupExported() {
        lastBackupAtIso = BackupEngine.isoString(from: Date())
    }

    func protectiveBackupDirectory() -> URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? FileManager.default.temporaryDirectory
        return base.appendingPathComponent("protective_backups", isDirectory: true)
    }

    func listProtectiveBackupURLs() -> [URL] {
        let dir = protectiveBackupDirectory()
        guard let urls = try? FileManager.default.contentsOfDirectory(
            at: dir,
            includingPropertiesForKeys: [.creationDateKey],
            options: .skipsHiddenFiles
        ) else { return [] }
        return urls
            .filter { $0.pathExtension.lowercased() == "json" }
            .sorted { $0.lastPathComponent > $1.lastPathComponent }
    }

    @discardableResult
    func createAndVerifyProtectiveBackup() throws -> URL {
        let data = try createFullBackupData()
        let dir = protectiveBackupDirectory()
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)

        // Verify disk space >= 2x backup size
        if let attrs = try? FileManager.default.attributesOfFileSystem(forPath: dir.path),
           let freeBytes = attrs[.systemFreeSize] as? NSNumber,
           freeBytes.int64Value < Int64(data.count) * 2 + 1_048_576 {
            throw BackupParseError.corruptedData("可用存储空间不足，无法安全创建保护性备份。")
        }

        let fmt = DateFormatter()
        fmt.dateFormat = "yyyyMMdd_HHmmss"
        let url = dir.appendingPathComponent("ProtectiveBackup_\(fmt.string(from: Date())).json")
        try data.write(to: url, options: .atomic)

        // Verify protective backup can be read and parsed cleanly
        let verifyData = try Data(contentsOf: url)
        let (_, verifyPreview) = try BackupEngine.parseAnyImport(
            data: verifyData,
            existingTransactions: [],
            existingCategories: [],
            existingScenes: []
        )
        guard verifyPreview.canFullRestore else {
            try? FileManager.default.removeItem(at: url)
            throw BackupParseError.corruptedData("保护性备份校验失败，已中止恢复。")
        }

        // Retain up to 3 latest protective backups
        let existing = listProtectiveBackupURLs()
        if existing.count > 3 {
            for old in existing.dropFirst(3) {
                try? FileManager.default.removeItem(at: old)
            }
        }
        return url
    }

    func parseAnyImportData(_ data: Data) throws -> (DetectedImportFormat, BackupImportPreview) {
        let txs = try repository.fetchAllTransactions()
        let cats = try repository.fetchAllCategories()
        let scenes = try repository.fetchAllScenes()
        return try BackupEngine.parseAnyImport(
            data: data,
            existingTransactions: txs,
            existingCategories: cats,
            existingScenes: scenes
        )
    }

    func executeMergeImport(format: DetectedImportFormat, preview: BackupImportPreview) throws -> Int {
        switch format {
        case .legacyArray(let legacyPreview):
            return try commitImport(legacyPreview)
        case .fullBackup, .universalTransactions:
            let count = try repository.commitMergeImport(
                categories: preview.categoriesToInsert,
                scenes: preview.scenesToInsert,
                transactions: preview.transactionsToInsert
            )
            reloadData()
            if let latest = preview.transactionsToInsert.map(\.dateKey).max(),
               let ym = DateHelper.yearMonth(from: latest) {
                jumpToMonth(year: ym.year, month: ym.month)
            }
            return count
        }
    }

    func executeFullRestore(
        preview: BackupImportPreview,
        restorePreferences: Bool,
        beforeSaveHook: (() throws -> Void)? = nil
    ) throws {
        guard preview.canFullRestore else {
            throw BackupParseError.corruptedData(preview.fullRestoreBlockedReason ?? "该文件不支持全量恢复。")
        }
        _ = try createAndVerifyProtectiveBackup()
        let previousPrefs = exportPreferencesDTO()
        let previousScenes = allScenes

        try repository.replaceAllAtomically(
            categories: preview.fullRestoreCategories,
            scenes: preview.fullRestoreScenes,
            transactions: preview.fullRestoreTransactions,
            beforeSaveHook: beforeSaveHook
        )

        if restorePreferences {
            applyRestoredPreferences(preview.preferences, validScenes: preview.fullRestoreScenes)
        } else {
            // Ensure activeSceneId remains valid against restored scenes
            if let activeId = activeSceneId,
               !preview.fullRestoreScenes.contains(where: { $0.id == activeId && !$0.archived }) {
                activeSceneId = nil
            }
            _ = previousPrefs
            _ = previousScenes
        }

        reloadData()
        if let latest = preview.fullRestoreTransactions.map(\.dateKey).max(),
           let ym = DateHelper.yearMonth(from: latest) {
            jumpToMonth(year: ym.year, month: ym.month)
        }
    }

    func runIntegrityCheck() -> DataIntegrityReport {
        DataIntegrityChecker.check(
            transactions: allTransactions,
            categories: allCategories,
            scenes: allScenes,
            activeSceneId: activeSceneId
        )
    }

    func clearAllBusinessData() throws {
        try repository.clearAllBusinessData()
        activeSceneId = nil
        sceneFilter = .all
        insightsSceneFilter = .all
        lastDeletedTransaction = nil
        showUndoBanner = false
        reloadData()
        returnToToday()
    }

    func filterTransactionsForExport(
        startDateKey: String?,
        endDateKey: String?,
        typeFilter: TransactionType?,
        categoryId: String?,
        sceneFilter: SceneFilter
    ) -> [TransactionRecord] {
        allTransactions.filter { tx in
            if let start = startDateKey, tx.dateKey < start { return false }
            if let end = endDateKey, tx.dateKey > end { return false }
            if let typeFilter, tx.type != typeFilter { return false }
            if let categoryId, tx.categoryId != categoryId { return false }
            switch sceneFilter {
            case .all: return true
            case .unassigned: return tx.sceneId == nil || tx.sceneId?.isEmpty == true
            case .scene(let id): return tx.sceneId == id
            }
        }
    }

    // MARK: - Phase 6C Search, Recent History & Batch Operations

    func runTransactionQuery(_ query: TransactionQuery) -> TransactionQueryResult {
        TransactionQueryEngine.execute(
            query: query,
            transactions: allTransactions,
            categoriesById: categoriesById,
            scenesById: scenesById,
            todayDateKey: todayDateKey
        )
    }

    func recordSearchKeyword(_ raw: String) {
        guard searchHistoryEnabled else { return }
        let normalized = raw
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .split(whereSeparator: { $0.isWhitespace })
            .joined(separator: " ")
        guard !normalized.isEmpty else { return }
        var updated = recentSearches.filter { $0 != normalized }
        updated.insert(normalized, at: 0)
        if updated.count > 8 {
            updated = Array(updated.prefix(8))
        }
        recentSearches = updated
    }

    func deleteRecentSearch(_ keyword: String) {
        recentSearches = recentSearches.filter { $0 != keyword }
    }

    func clearRecentSearches() {
        recentSearches = []
    }

    func executeBatchCategoryUpdate(
        transactionIds: Set<String>,
        targetCategoryId: String,
        beforeSaveHook: (() throws -> Void)? = nil
    ) throws -> Int {
        let prev = try repository.batchUpdateCategory(
            transactionIds: transactionIds,
            targetCategoryId: targetCategoryId,
            beforeSaveHook: beforeSaveHook
        )
        if !prev.isEmpty {
            batchUndoAction = .categoryChange(previous: prev, targetCategoryId: targetCategoryId)
            batchUndoConflictMessage = nil
        }
        reloadData()
        return prev.count
    }

    func executeBatchSceneUpdate(
        transactionIds: Set<String>,
        targetSceneId: String?,
        onlyUnassigned: Bool,
        beforeSaveHook: (() throws -> Void)? = nil
    ) throws -> Int {
        let prev = try repository.batchUpdateScene(
            transactionIds: transactionIds,
            targetSceneId: targetSceneId,
            onlyUnassigned: onlyUnassigned,
            beforeSaveHook: beforeSaveHook
        )
        if !prev.isEmpty {
            batchUndoAction = .sceneChange(previous: prev, targetSceneId: targetSceneId)
            batchUndoConflictMessage = nil
        }
        reloadData()
        return prev.count
    }

    func executeBatchDelete(
        transactionIds: Set<String>,
        beforeSaveHook: (() throws -> Void)? = nil
    ) throws -> Int {
        let deleted = try repository.batchDeleteTransactions(
            transactionIds: transactionIds,
            beforeSaveHook: beforeSaveHook
        )
        if !deleted.isEmpty {
            batchUndoAction = .delete(deleted: deleted)
            batchUndoConflictMessage = nil
        }
        reloadData()
        return deleted.count
    }

    func undoBatchAction() throws -> (restored: Int, conflicts: Int) {
        guard let action = batchUndoAction else { return (0, 0) }
        let currentById = Dictionary(allTransactions.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })

        let safeSnapshots: [TransactionRecord]
        var conflictCount = 0
        let isDeleteUndo: Bool

        switch action {
        case .delete(let deleted):
            isDeleteUndo = true
            safeSnapshots = deleted.filter { snap in
                if currentById[snap.id] != nil {
                    conflictCount += 1
                    return false
                }
                return true
            }
        case .categoryChange(let prev, let targetCatId):
            isDeleteUndo = false
            safeSnapshots = prev.filter { snap in
                guard let cur = currentById[snap.id], cur.categoryId == targetCatId else {
                    conflictCount += 1
                    return false
                }
                return true
            }
        case .sceneChange(let prev, let targetSceneId):
            isDeleteUndo = false
            safeSnapshots = prev.filter { snap in
                guard let cur = currentById[snap.id], cur.sceneId == targetSceneId else {
                    conflictCount += 1
                    return false
                }
                return true
            }
        }

        let result = try repository.batchRestoreSnapshots(safeSnapshots, isDeleteUndo: isDeleteUndo)
        let totalConflicts = conflictCount + result.conflictCount
        batchUndoAction = nil
        if totalConflicts > 0 {
            batchUndoConflictMessage = "部分账单（\(totalConflicts) 笔）在批量操作后已被修改，已保留最新修改。"
        } else {
            batchUndoConflictMessage = nil
        }
        reloadData()
        return (result.restoredCount, totalConflicts)
    }

    func dismissBatchUndo() {
        batchUndoAction = nil
        batchUndoConflictMessage = nil
    }

    // MARK: - Accounts & Dual-Time Sorting

    var activeAccounts: [AccountRecord] {
        allAccounts.filter { !$0.archived }
    }

    var defaultAccount: AccountRecord? {
        activeAccounts.first(where: { $0.isDefault }) ?? activeAccounts.first
    }

    var totalAssetsCents: Int64 {
        AccountCalculator.totalAssetsCents(accounts: allAccounts, transactions: allTransactions)
    }

    func accountName(for id: String, isPrivate: Bool = false) -> String {
        if isPrivate {
            return privateAccounts.first(where: { $0.id == id })?.name ?? "私密账户"
        }
        return accountsById[id]?.name ?? "日常账户"
    }

    func accountSummary(for account: AccountRecord) -> AccountSummary {
        let source = account.isPrivate ? privateTransactions : allTransactions
        return AccountCalculator.summarize(account: account, transactions: source)
    }

    func createAccount(name: String, kind: AccountKind, icon: String, initialBalanceCents: Int64, isDefault: Bool) throws -> AccountRecord {
        let created = try repository.createAccount(name: name, kind: kind, icon: icon, initialBalanceCents: initialBalanceCents, isDefault: isDefault)
        reloadData()
        return created
    }

    func updateAccount(id: String, name: String, kind: AccountKind, icon: String, initialBalanceCents: Int64, isDefault: Bool) throws {
        try repository.updateAccount(id: id, name: name, kind: kind, icon: icon, initialBalanceCents: initialBalanceCents, isDefault: isDefault)
        reloadData()
    }

    func setAccountArchived(id: String, archived: Bool) throws {
        try repository.setAccountArchived(id: id, archived: archived)
        reloadData()
    }

    // MARK: - Private Space

    func setupPrivatePasscode(_ passcode: String) throws {
        try privateVaultStore.setPasscode(passcode)
        let payload = try privateVaultStore.loadVault()
        try privateVaultStore.saveVault(payload)
        privateAccounts = payload.accounts
        privateTransactions = payload.transactions
        isPrivateUnlocked = true
    }

    func unlockPrivateSpace(passcode: String) throws -> Bool {
        guard privateVaultStore.verifyPasscode(passcode) else { return false }
        let payload = try privateVaultStore.loadVault()
        privateAccounts = payload.accounts
        privateTransactions = payload.transactions
        isPrivateUnlocked = true
        return true
    }

    func unlockPrivateSpaceWithBiometrics() async -> Bool {
        guard privateVaultStore.hasPasscode, privateVaultStore.isBiometricsEnabled else { return false }
        let ok = await privateVaultStore.authenticateWithBiometrics()
        guard ok else { return false }
        if let payload = try? privateVaultStore.loadVault() {
            privateAccounts = payload.accounts
            privateTransactions = payload.transactions
            isPrivateUnlocked = true
            return true
        }
        return false
    }

    func lockPrivateSpace() {
        isPrivateUnlocked = false
        privateAccounts = []
        privateTransactions = []
    }

    var activePrivateAccounts: [AccountRecord] {
        privateAccounts.filter { !$0.archived }
    }

    var defaultPrivateAccount: AccountRecord? {
        activePrivateAccounts.first(where: { $0.isDefault }) ?? activePrivateAccounts.first
    }

    func createPrivateAccount(name: String, kind: AccountKind, icon: String, initialBalanceCents: Int64, isDefault: Bool) throws {
        guard isPrivateUnlocked else { return }
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        var accounts = privateAccounts
        if isDefault || accounts.isEmpty {
            accounts = accounts.map {
                AccountRecord(id: $0.id, name: $0.name, kind: $0.kind, icon: $0.icon, initialBalanceCents: $0.initialBalanceCents, isPrivate: true, isDefault: false, sortOrder: $0.sortOrder, archived: $0.archived, createdAt: $0.createdAt)
            }
        }
        let nextOrder = (accounts.map(\.sortOrder).max() ?? -1) + 1
        accounts.append(AccountRecord(
            id: "pacc_\(UUID().uuidString.prefix(8))",
            name: trimmed,
            kind: kind,
            icon: icon.isEmpty ? kind.defaultIcon : icon,
            initialBalanceCents: initialBalanceCents,
            isPrivate: true,
            isDefault: isDefault || accounts.isEmpty,
            sortOrder: nextOrder,
            archived: false,
            createdAt: Date()
        ))
        try privateVaultStore.saveVault(PrivateVaultPayload(accounts: accounts, transactions: privateTransactions))
        privateAccounts = accounts
    }

    func savePrivateTransaction(
        existingId: String?,
        type: TransactionType,
        amountCents: Int64,
        categoryId: String,
        sceneId: String?,
        date: Date,
        remark: String?,
        accountId: String?,
        toAccountId: String? = nil
    ) throws {
        guard isPrivateUnlocked, !DateHelper.isFutureMinute(date) else { return }
        let finalCategoryId = (type == .transfer) ? "cat_transfer" : (categoryId.isEmpty ? DefaultCategories.fallbackCategoryId(for: type) : categoryId)
        let tzId = TimeZone.current.identifier
        let dateKey = DateHelper.dateKey(from: date)
        let resolvedAcc = (accountId?.isEmpty == false) ? accountId! : (defaultPrivateAccount?.id ?? AccountRecord.defaultPrivateId)
        let resolvedTo = (type == .transfer && toAccountId?.isEmpty == false) ? toAccountId : nil
        if type == .transfer {
            guard let toId = resolvedTo,
                  toId != resolvedAcc,
                  privateAccounts.contains(where: { $0.id == resolvedAcc }),
                  privateAccounts.contains(where: { $0.id == toId }) else { return }
        }
        let now = Date()
        var list = privateTransactions
        let existing = existingId.flatMap { id in list.first(where: { $0.id == id }) }
        let record = TransactionRecord(
            id: existing?.id ?? "ptx_\(UUID().uuidString.lowercased())",
            date: date,
            dateKey: dateKey,
            occurredTimeZoneId: tzId,
            type: type,
            amount: amountCents,
            categoryId: finalCategoryId,
            accountId: resolvedAcc,
            toAccountId: resolvedTo,
            sceneId: (sceneId?.isEmpty == false) ? sceneId : nil,
            remark: (remark?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty == false) ? remark?.trimmingCharacters(in: .whitespacesAndNewlines) : nil,
            hasReimbursement: false,
            sourceId: nil,
            isUserModified: existing != nil,
            isPrivate: true,
            createdAt: existing != nil ? existing?.createdAt : now,
            updatedAt: now
        )
        list.removeAll { $0.id == record.id }
        list.insert(record, at: 0)
        list.sort { $0.date > $1.date }
        try privateVaultStore.saveVault(PrivateVaultPayload(accounts: privateAccounts, transactions: list))
        privateTransactions = list
    }

    func deletePrivateTransaction(id: String) throws {
        guard isPrivateUnlocked else { return }
        let list = privateTransactions.filter { $0.id != id }
        try privateVaultStore.saveVault(PrivateVaultPayload(accounts: privateAccounts, transactions: list))
        privateTransactions = list
    }
}
