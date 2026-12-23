import SwiftUI
import UniformTypeIdentifiers

struct SearchView: View {
    @Bindable var viewModel: LedgerViewModel
    let onEditTransaction: (TransactionRecord) -> Void
    @Environment(\.dismiss) private var dismiss
    @Environment(\.appTheme) private var theme

    @State private var query = TransactionQuery()
    @State private var debouncedResult: TransactionQueryResult?
    @State private var debounceTask: Task<Void, Never>?
    @State private var visibleLimit = 80

    @State private var showFilterSheet = false
    @State private var largeExpenseThresholdText = "500"
    @State private var showLargeExpensePrompt = false

    // Multi-select & batch state
    @State private var isMultiSelect = false
    @State private var selectedIds: Set<String> = []
    @State private var showBatchCategory = false
    @State private var showBatchScene = false
    @State private var showBatchExport = false
    @State private var showBatchDeleteConfirm = false
    @State private var batchNotice: String?

    @FocusState private var isSearchFieldFocused: Bool

    private var activeResult: TransactionQueryResult {
        debouncedResult ?? viewModel.runTransactionQuery(query)
    }

    var body: some View {
        NavigationStack {
            ZStack(alignment: .bottom) {
                VStack(spacing: 0) {
                    if isMultiSelect {
                        multiSelectHeader
                    } else {
                        searchHeader
                    }

                    if !query.isEmpty {
                        activeFilterChipsBar
                    }

                    if let batchNotice {
                        Text(batchNotice)
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.accent)
                            .padding(.horizontal, DesignTokens.Spacing.lg)
                            .padding(.vertical, 6)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(theme.selection.opacity(0.6))
                    }

                    if query.isEmpty {
                        initialShortcutsAndHistory
                    } else {
                        resultsContent
                    }
                }
                .background(theme.background)

                if isMultiSelect {
                    BatchActionBar(
                        selectedCount: selectedIds.count,
                        onCategory: { showBatchCategory = true },
                        onScene: { showBatchScene = true },
                        onExport: { showBatchExport = true },
                        onDelete: { showBatchDeleteConfirm = true }
                    )
                } else if let undo = viewModel.batchUndoAction {
                    batchUndoBanner(undo)
                }
            }
            .onAppear {
                isSearchFieldFocused = true
                recomputeImmediate()
            }
            .onDisappear {
                debounceTask?.cancel()
            }
            .onChange(of: query) { _, _ in
                if isMultiSelect {
                    isMultiSelect = false
                    selectedIds.removeAll()
                }
                visibleLimit = 80
                scheduleDebouncedSearch()
            }
            .onChange(of: viewModel.allTransactions) { _, _ in
                recomputeImmediate()
            }
            .sheet(isPresented: $showFilterSheet) {
                SearchFilterSheet(
                    query: $query,
                    categories: viewModel.allCategories,
                    scenes: viewModel.allScenes
                )
            }
            .sheet(isPresented: $showBatchCategory) {
                BatchCategoryPickerSheet(
                    viewModel: viewModel,
                    selectedIds: selectedIds,
                    onDone: { msg in
                        batchNotice = msg
                        isMultiSelect = false
                        selectedIds.removeAll()
                    }
                )
            }
            .sheet(isPresented: $showBatchScene) {
                BatchScenePickerSheet(
                    viewModel: viewModel,
                    selectedIds: selectedIds,
                    onDone: { msg in
                        batchNotice = msg
                        isMultiSelect = false
                        selectedIds.removeAll()
                    }
                )
            }
            .sheet(isPresented: $showBatchExport) {
                BatchExportSheet(
                    viewModel: viewModel,
                    selectedIds: selectedIds,
                    onDone: { msg in
                        batchNotice = msg
                        isMultiSelect = false
                        selectedIds.removeAll()
                    }
                )
            }
            .alert("确定删除选中的 \(selectedIds.count) 笔账单？", isPresented: $showBatchDeleteConfirm) {
                Button("取消", role: .cancel) {}
                Button("删除", role: .destructive) {
                    do {
                        let frozen = selectedIds
                        let count = try viewModel.executeBatchDelete(transactionIds: frozen)
                        isMultiSelect = false
                        selectedIds.removeAll()
                        batchNotice = "已删除 \(count) 笔账单"
                    } catch {
                        batchNotice = "删除失败：\(error.localizedDescription)"
                    }
                }
            } message: {
                let selectedTxs = viewModel.allTransactions.filter { selectedIds.contains($0.id) }
                let exp = selectedTxs.filter { $0.type == .expense }.reduce(Int64(0)) { $0 + $1.amount }
                let inc = selectedTxs.filter { $0.type == .income }.reduce(Int64(0)) { $0 + $1.amount }
                let dates = selectedTxs.map(\.dateKey).sorted()
                let range = dates.isEmpty ? "-" : "\(dates.first!) — \(dates.last!)"
                Text("支出 \(AmountParser.formatFixedTwoDecimals(cents: exp, includeSign: false, includeCurrencySymbol: true))，收入 \(AmountParser.formatFixedTwoDecimals(cents: inc, includeSign: false, includeCurrencySymbol: true))\n范围：\(range)")
            }
            .alert("大额支出阈值（元）", isPresented: $showLargeExpensePrompt) {
                TextField("500", text: $largeExpenseThresholdText)
                    .keyboardType(.decimalPad)
                Button("取消", role: .cancel) {}
                Button("筛选") {
                    let cents = (try? AmountParser.parseCents(fromDecimalString: largeExpenseThresholdText)) ?? 50_000
                    query.typeFilter = .expense
                    query.minAmountCents = max(100, cents)
                    query.maxAmountCents = nil
                    query.sortOrder = .amountDesc
                }
            }
        }
    }

    private var searchHeader: some View {
        HStack(spacing: DesignTokens.Spacing.sm) {
            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass")
                    .font(.system(size: 14))
                    .foregroundStyle(theme.secondaryText)
                TextField("搜索备注、分类、场景或金额", text: $query.keyword)
                    .font(DesignTokens.Typography.body)
                    .foregroundStyle(theme.primaryText)
                    .focused($isSearchFieldFocused)
                    .submitLabel(.search)
                    .onSubmit {
                        viewModel.recordSearchKeyword(query.keyword)
                    }
                if !query.keyword.isEmpty {
                    Button {
                        query.keyword = ""
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.system(size: 14))
                            .foregroundStyle(theme.tertiaryText)
                    }
                }
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 8)
            .background(theme.surface)
            .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.sm))

            Button {
                showFilterSheet = true
            } label: {
                Image(systemName: "line.3.horizontal.decrease.circle")
                    .font(.system(size: 20))
                    .foregroundStyle(query.isEmpty ? theme.primaryText : theme.accent)
            }
            .accessibilityLabel("筛选")

            Button("取消") {
                dismiss()
            }
            .font(DesignTokens.Typography.body)
            .foregroundStyle(theme.primaryText)
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
        .padding(.vertical, DesignTokens.Spacing.sm)
    }

    private var multiSelectHeader: some View {
        let allMatchedIds = Set(activeResult.matchedTransactions.map(\.id))
        let isAllSelected = !allMatchedIds.isEmpty && allMatchedIds.isSubset(of: selectedIds)
        return HStack {
            Button("取消") {
                isMultiSelect = false
                selectedIds.removeAll()
            }
            .foregroundStyle(theme.primaryText)
            Spacer()
            Text("已选择 \(selectedIds.count) 笔")
                .font(DesignTokens.Typography.sectionTitle)
                .foregroundStyle(theme.primaryText)
            Spacer()
            Button(isAllSelected ? "取消全选" : "全选") {
                if isAllSelected {
                    selectedIds.removeAll()
                } else {
                    selectedIds = allMatchedIds
                }
            }
            .foregroundStyle(theme.accent)
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
        .padding(.vertical, DesignTokens.Spacing.md)
        .background(theme.surface)
    }

    private var activeFilterChipsBar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                if query.timeRange != .all {
                    chip(query.timeRange.displayLabel) { query.timeRange = .all }
                }
                if query.typeFilter != .all {
                    chip(query.typeFilter.rawValue) { query.typeFilter = .all }
                }
                ForEach(Array(query.categoryIds), id: \.self) { cid in
                    chip(viewModel.categoryName(for: cid)) { query.categoryIds.remove(cid) }
                }
                if query.includeUnassignedScene {
                    chip("未设置场景") { query.includeUnassignedScene = false }
                }
                ForEach(Array(query.sceneIds), id: \.self) { sid in
                    chip(viewModel.sceneName(for: sid) ?? "场景") { query.sceneIds.remove(sid) }
                }
                if query.minAmountCents != nil || query.maxAmountCents != nil {
                    let minStr = query.minAmountCents.map { AmountParser.formatCompact(cents: $0) } ?? "0"
                    let maxStr = query.maxAmountCents.map { AmountParser.formatCompact(cents: $0) } ?? "∞"
                    chip("¥\(minStr)–\(maxStr)") {
                        query.minAmountCents = nil
                        query.maxAmountCents = nil
                    }
                }
                if query.remarkFilter != .all {
                    chip(query.remarkFilter.rawValue) { query.remarkFilter = .all }
                }
                if query.sortOrder != .dateDesc {
                    chip(query.sortOrder.rawValue) { query.sortOrder = .dateDesc }
                }
                Button("清空筛选") {
                    query = TransactionQuery()
                }
                .font(DesignTokens.Typography.caption)
                .foregroundStyle(theme.accent)
            }
            .padding(.horizontal, DesignTokens.Spacing.lg)
            .padding(.vertical, 6)
        }
    }

    private func chip(_ label: String, onRemove: @escaping () -> Void) -> some View {
        Button(action: onRemove) {
            HStack(spacing: 4) {
                Text(label)
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.primaryText)
                Text("×")
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.secondaryText)
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 5)
            .background(theme.selection)
            .clipShape(Capsule())
        }
    }

    private var initialShortcutsAndHistory: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: DesignTokens.Spacing.xl) {
                VStack(alignment: .leading, spacing: DesignTokens.Spacing.sm) {
                    Text("快捷筛选")
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.secondaryText)

                    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                        shortcutButton("本月支出") {
                            query.timeRange = .thisMonth
                            query.typeFilter = .expense
                        }
                        shortcutButton("本月收入") {
                            query.timeRange = .thisMonth
                            query.typeFilter = .income
                        }
                        shortcutButton("未设置场景") {
                            query.includeUnassignedScene = true
                        }
                        shortcutButton("无备注账单") {
                            query.remarkFilter = .withoutRemark
                        }
                        shortcutButton("大额支出 (≥¥\(largeExpenseThresholdText))") {
                            showLargeExpensePrompt = true
                        }
                        shortcutButton("最近 7 天") {
                            let today = DateHelper.date(fromDateKey: viewModel.todayDateKey)
                            let start = Calendar.current.date(byAdding: .day, value: -6, to: today) ?? today
                            query.timeRange = .custom(startDateKey: DateHelper.dateKey(from: start), endDateKey: viewModel.todayDateKey)
                        }
                    }
                }

                if query.keyword.isEmpty && !viewModel.searchHistoryEnabled {
                    Button("重新开启搜索历史") { viewModel.searchHistoryEnabled = true }
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.accent)
                }

                if query.keyword.isEmpty && viewModel.searchHistoryEnabled && !viewModel.recentSearches.isEmpty {
                    VStack(alignment: .leading, spacing: DesignTokens.Spacing.sm) {
                        HStack {
                            Text("最近搜索")
                                .font(DesignTokens.Typography.caption)
                                .foregroundStyle(theme.secondaryText)
                            Spacer()
                            Button("清空") {
                                viewModel.clearRecentSearches()
                            }
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.accent)
                        }

                        ForEach(viewModel.recentSearches, id: \.self) { term in
                            HStack {
                                Button {
                                    query.keyword = term
                                    viewModel.recordSearchKeyword(term)
                                } label: {
                                    HStack(spacing: 8) {
                                        Image(systemName: "clock")
                                            .font(.system(size: 13))
                                            .foregroundStyle(theme.tertiaryText)
                                        Text(term)
                                            .font(DesignTokens.Typography.body)
                                            .foregroundStyle(theme.primaryText)
                                    }
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                }
                                Button {
                                    viewModel.deleteRecentSearch(term)
                                } label: {
                                    Image(systemName: "xmark")
                                        .font(.system(size: 12))
                                        .foregroundStyle(theme.tertiaryText)
                                }
                            }
                            .padding(.vertical, 6)
                        }
                    }
                }
            }
            .padding(DesignTokens.Spacing.lg)
        }
    }

    private func shortcutButton(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(DesignTokens.Typography.caption)
                .foregroundStyle(theme.primaryText)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(theme.surface)
                .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.sm))
        }
    }

    private var resultsContent: some View {
        let res = activeResult
        return ScrollView {
            VStack(alignment: .leading, spacing: DesignTokens.Spacing.md) {
                summaryHeader(res.summary)

                if res.matchedTransactions.isEmpty {
                    VStack(spacing: 12) {
                        Text("没有找到相关记录。")
                            .font(DesignTokens.Typography.body)
                            .foregroundStyle(theme.secondaryText)
                        Button("清空筛选") {
                            query = TransactionQuery()
                        }
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.accent)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, DesignTokens.Spacing.xxl)
                } else if query.sortOrder.isDateGrouped {
                    let slice = Array(res.matchedTransactions.prefix(visibleLimit))
                    let sliceIds = Set(slice.map(\.id))
                    let groups = res.dayGroups.filter { grp in grp.transactions.contains { sliceIds.contains($0.id) } }

                    VStack(spacing: 0) {
                        ForEach(groups) { group in
                            let groupIds = Set(group.transactions.map(\.id))
                            VStack(alignment: .leading, spacing: 0) {
                                HStack {
                                    if isMultiSelect {
                                        let allInGroup = groupIds.isSubset(of: selectedIds)
                                        Button {
                                            if allInGroup {
                                                selectedIds.subtract(groupIds)
                                            } else {
                                                selectedIds.formUnion(groupIds)
                                            }
                                        } label: {
                                            Image(systemName: allInGroup ? "checkmark.circle.fill" : "circle")
                                                .foregroundStyle(allInGroup ? theme.accent : theme.tertiaryText)
                                        }
                                    }
                                    Text("\(DateHelper.formatDotDate(group.dateKey))  \(DateHelper.weekdayFullChinese(from: group.dateKey))")
                                        .font(DesignTokens.Typography.caption)
                                        .foregroundStyle(theme.secondaryText)
                                    Spacer()
                                    HStack(spacing: 8) {
                                        if group.incomeCents > 0 {
                                            Text("+\(AmountParser.formatCompact(cents: group.incomeCents))")
                                                .font(DesignTokens.Typography.captionAmount)
                                                .foregroundStyle(theme.income)
                                        }
                                        if group.expenseCents > 0 {
                                            Text("-\(AmountParser.formatCompact(cents: group.expenseCents))")
                                                .font(DesignTokens.Typography.captionAmount)
                                                .foregroundStyle(theme.expense)
                                        }
                                    }
                                }
                                .padding(.vertical, 8)

                                ForEach(group.transactions) { tx in
                                    searchTransactionRow(tx, showDate: false)
                                    ReceiptDashedDivider(color: theme.divider)
                                }
                            }
                            .padding(.horizontal, DesignTokens.Spacing.lg)
                            .background(theme.surface)
                        }
                    }

                    if res.matchedTransactions.count > visibleLimit {
                        Button("加载更多（剩余 \(res.matchedTransactions.count - visibleLimit) 笔）") {
                            visibleLimit += 80
                        }
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.accent)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                    }
                } else {
                    let slice = Array(res.matchedTransactions.prefix(visibleLimit))
                    VStack(spacing: 0) {
                        ForEach(slice) { tx in
                            searchTransactionRow(tx, showDate: true)
                            ReceiptDashedDivider(color: theme.divider)
                        }
                    }
                    .padding(.horizontal, DesignTokens.Spacing.lg)
                    .background(theme.surface)

                    if res.matchedTransactions.count > visibleLimit {
                        Button("加载更多（剩余 \(res.matchedTransactions.count - visibleLimit) 笔）") {
                            visibleLimit += 80
                        }
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.accent)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                    }
                }
            }
            .padding(.bottom, 96)
        }
    }

    private func summaryHeader(_ summary: SearchResultSummary) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("找到 \(summary.totalCount) 笔记录")
                .font(DesignTokens.Typography.caption)
                .foregroundStyle(theme.secondaryText)

            if query.typeFilter == .reimbursementRelated {
                HStack(spacing: DesignTokens.Spacing.lg) {
                    Text("报销 \(AmountParser.formatFixedTwoDecimals(cents: summary.reimbursementCents, includeSign: false, includeCurrencySymbol: true))")
                        .font(DesignTokens.Typography.bodyAmount)
                        .foregroundStyle(theme.primaryText)
                    Text("报销记录 \(AmountParser.formatFixedTwoDecimals(cents: summary.reimbursementRecordCents, includeSign: false, includeCurrencySymbol: true))")
                        .font(DesignTokens.Typography.bodyAmount)
                        .foregroundStyle(theme.secondaryText)
                }
            } else {
                let heroText = query.typeFilter == .income
                    ? "收入 \(AmountParser.formatFixedTwoDecimals(cents: summary.incomeCents, includeSign: false, includeCurrencySymbol: true))"
                    : "支出 \(AmountParser.formatFixedTwoDecimals(cents: summary.expenseCents, includeSign: false, includeCurrencySymbol: true))"
                Text(heroText)
                    .font(.system(size: 20, weight: .semibold).monospacedDigit())
                    .foregroundStyle(theme.primaryText)

                HStack(spacing: DesignTokens.Spacing.lg) {
                    Text("支出 \(AmountParser.formatFixedTwoDecimals(cents: summary.expenseCents, includeSign: false, includeCurrencySymbol: true))")
                        .foregroundStyle(theme.expense)
                    Text("收入 \(AmountParser.formatFixedTwoDecimals(cents: summary.incomeCents, includeSign: false, includeCurrencySymbol: true))")
                        .foregroundStyle(theme.income)
                    let balSign = summary.balanceCents >= 0 ? "+" : "-"
                    Text("结余 \(balSign)\(AmountParser.formatFixedTwoDecimals(cents: abs(summary.balanceCents), includeSign: false, includeCurrencySymbol: true))")
                        .foregroundStyle(summary.balanceCents >= 0 ? theme.income : theme.expense)
                }
                .font(DesignTokens.Typography.captionAmount)
            }
        }
        .padding(DesignTokens.Spacing.lg)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(theme.surface)
    }

    private func searchTransactionRow(_ tx: TransactionRecord, showDate: Bool) -> some View {
        let isSelected = selectedIds.contains(tx.id)
        return HStack(spacing: 10) {
            if isMultiSelect {
                Image(systemName: isSelected ? "checkmark.circle.fill" : "circle")
                    .font(.system(size: 18))
                    .foregroundStyle(isSelected ? theme.accent : theme.tertiaryText)
            }
            VStack(alignment: .leading, spacing: 2) {
                if showDate {
                    Text(DateHelper.formatDotDate(tx.dateKey))
                        .font(.system(size: 10).monospacedDigit())
                        .foregroundStyle(theme.tertiaryText)
                }
                TransactionRowView(
                    transaction: tx,
                    categoryName: viewModel.categoryName(for: tx.categoryId),
                    categoryIcon: viewModel.categoryIcon(for: tx.categoryId),
                    sceneName: viewModel.sceneName(for: tx.sceneId)
                )
            }
        }
        .contentShape(Rectangle())
        .onTapGesture {
            if isMultiSelect {
                if isSelected { selectedIds.remove(tx.id) } else { selectedIds.insert(tx.id) }
            } else {
                onEditTransaction(tx)
            }
        }
        .onLongPressGesture(minimumDuration: 0.45) {
            if !isMultiSelect {
                isMultiSelect = true
                selectedIds = [tx.id]
            }
        }
    }

    private func batchUndoBanner(_ undo: BatchUndoKind) -> some View {
        HStack {
            Text(undo.bannerText)
                .font(DesignTokens.Typography.body)
                .foregroundStyle(theme.onAccent)
            Spacer()
            Button("撤销") {
                do {
                    let res = try viewModel.undoBatchAction()
                    if res.conflicts > 0 {
                        batchNotice = viewModel.batchUndoConflictMessage
                    } else {
                        batchNotice = "已撤销批量操作（恢复 \(res.restored) 笔）"
                    }
                } catch {
                    batchNotice = "撤销失败：\(error.localizedDescription)"
                }
            }
            .fontWeight(.semibold)
            .foregroundStyle(theme.onAccent)
            Button {
                viewModel.dismissBatchUndo()
            } label: {
                Image(systemName: "xmark")
                    .foregroundStyle(theme.onAccent.opacity(0.8))
            }
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
        .padding(.vertical, 12)
        .background(theme.primaryText)
        .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.md))
        .padding(DesignTokens.Spacing.lg)
    }

    private func scheduleDebouncedSearch() {
        debounceTask?.cancel()
        let capturedQuery = query
        debounceTask = Task { @MainActor in
            try? await Task.sleep(nanoseconds: 240_000_000)
            guard !Task.isCancelled else { return }
            debouncedResult = viewModel.runTransactionQuery(capturedQuery)
        }
    }

    private func recomputeImmediate() {
        debounceTask?.cancel()
        debouncedResult = viewModel.runTransactionQuery(query)
    }
}

// MARK: - Filter Sheet

private struct SearchFilterSheet: View {
    @Binding var query: TransactionQuery
    let categories: [CategoryRecord]
    let scenes: [LedgerScene]
    @Environment(\.dismiss) private var dismiss
    @Environment(\.appTheme) private var theme

    @State private var draft: TransactionQuery
    @State private var minText: String
    @State private var maxText: String
    @State private var customStart = Date()
    @State private var customEnd = Date()

    init(query: Binding<TransactionQuery>, categories: [CategoryRecord], scenes: [LedgerScene]) {
        self._query = query
        self.categories = categories
        self.scenes = scenes
        let q = query.wrappedValue
        _draft = State(initialValue: q)
        _minText = State(initialValue: q.minAmountCents.map { AmountParser.formatCompact(cents: $0) } ?? "")
        _maxText = State(initialValue: q.maxAmountCents.map { AmountParser.formatCompact(cents: $0) } ?? "")
    }

    var body: some View {
        NavigationStack {
            List {
                Section("时间范围") {
                    Picker("时间", selection: Binding(
                        get: {
                            switch draft.timeRange {
                            case .all: return 0
                            case .today: return 1
                            case .thisWeek: return 2
                            case .thisMonth: return 3
                            case .lastMonth: return 4
                            case .thisYear: return 5
                            case .lastYear: return 6
                            case .custom: return 7
                            }
                        },
                        set: { idx in
                            switch idx {
                            case 0: draft.timeRange = .all
                            case 1: draft.timeRange = .today
                            case 2: draft.timeRange = .thisWeek
                            case 3: draft.timeRange = .thisMonth
                            case 4: draft.timeRange = .lastMonth
                            case 5: draft.timeRange = .thisYear
                            case 6: draft.timeRange = .lastYear
                            default:
                                draft.timeRange = .custom(
                                    startDateKey: DateHelper.dateKey(from: customStart),
                                    endDateKey: DateHelper.dateKey(from: customEnd)
                                )
                            }
                        }
                    )) {
                        Text("全部时间").tag(0)
                        Text("今天").tag(1)
                        Text("本周").tag(2)
                        Text("本月").tag(3)
                        Text("上月").tag(4)
                        Text("本年").tag(5)
                        Text("上年").tag(6)
                        Text("自定义").tag(7)
                    }
                    if case .custom = draft.timeRange {
                        DatePicker("开始日期", selection: $customStart, displayedComponents: .date)
                        DatePicker("结束日期", selection: $customEnd, displayedComponents: .date)
                    }
                }

                Section("账单类型") {
                    Picker("类型", selection: $draft.typeFilter) {
                        ForEach(SearchTypeFilter.allCases) { t in Text(t.rawValue).tag(t) }
                    }
                    .pickerStyle(.segmented)
                }

                Section("分类（可多选，含已归档）") {
                    let availableCats = categories.filter { cat in
                        switch draft.typeFilter {
                        case .all, .reimbursementRelated: return true
                        case .expense: return cat.type == .expense
                        case .income: return cat.type == .income
                        }
                    }
                    ForEach(availableCats) { cat in
                        let sel = draft.categoryIds.contains(cat.id)
                        Button {
                            if sel { draft.categoryIds.remove(cat.id) } else { draft.categoryIds.insert(cat.id) }
                        } label: {
                            HStack {
                                Text(cat.archived ? "\(cat.name) (已归档)" : cat.name)
                                    .foregroundStyle(theme.primaryText)
                                Spacer()
                                if sel { Image(systemName: "checkmark").foregroundStyle(theme.accent) }
                            }
                        }
                    }
                }

                Section("场景（可多选，含已归档）") {
                    Button {
                        draft.includeUnassignedScene.toggle()
                    } label: {
                        HStack {
                            Text("未设置场景").foregroundStyle(theme.primaryText)
                            Spacer()
                            if draft.includeUnassignedScene { Image(systemName: "checkmark").foregroundStyle(theme.accent) }
                        }
                    }
                    ForEach(scenes) { scene in
                        let sel = draft.sceneIds.contains(scene.id)
                        Button {
                            if sel { draft.sceneIds.remove(scene.id) } else { draft.sceneIds.insert(scene.id) }
                        } label: {
                            HStack {
                                Text(scene.archived ? "\(scene.name) (已归档)" : scene.name)
                                    .foregroundStyle(theme.primaryText)
                                Spacer()
                                if sel { Image(systemName: "checkmark").foregroundStyle(theme.accent) }
                            }
                        }
                    }
                }

                Section("金额范围（元）") {
                    HStack {
                        TextField("最低金额", text: $minText)
                            .keyboardType(.decimalPad)
                        Text("—").foregroundStyle(theme.secondaryText)
                        TextField("最高金额", text: $maxText)
                            .keyboardType(.decimalPad)
                    }
                    if let minC = try? AmountParser.parseCents(fromDecimalString: minText),
                       let maxC = try? AmountParser.parseCents(fromDecimalString: maxText),
                       minC > maxC {
                        Text("最低金额不能大于最高金额").font(DesignTokens.Typography.caption).foregroundStyle(theme.expense)
                    }
                }

                Section("备注") {
                    Picker("备注", selection: $draft.remarkFilter) {
                        ForEach(SearchRemarkFilter.allCases) { r in Text(r.rawValue).tag(r) }
                    }
                    .pickerStyle(.segmented)
                }

                Section("排序") {
                    Picker("排序方式", selection: $draft.sortOrder) {
                        ForEach(SearchSortOrder.allCases) { s in Text(s.rawValue).tag(s) }
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationTitle("筛选条件")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("重置") {
                        draft = TransactionQuery(keyword: draft.keyword)
                        minText = ""
                        maxText = ""
                    }
                    .foregroundStyle(theme.secondaryText)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("查看结果") {
                        draft.minAmountCents = minText.trimmingCharacters(in: .whitespaces).isEmpty ? nil : (try? AmountParser.parseCents(fromDecimalString: minText))
                        draft.maxAmountCents = maxText.trimmingCharacters(in: .whitespaces).isEmpty ? nil : (try? AmountParser.parseCents(fromDecimalString: maxText))
                        if case .custom = draft.timeRange {
                            draft.timeRange = .custom(
                                startDateKey: DateHelper.dateKey(from: customStart),
                                endDateKey: DateHelper.dateKey(from: customEnd)
                            )
                        }
                        if !draft.hasAmountRangeError {
                            query = draft
                            dismiss()
                        }
                    }
                    .foregroundStyle(theme.accent)
                }
            }
        }
    }
}

// MARK: - Shared Batch Action Bar & Sheets

struct BatchActionBar: View {
    let selectedCount: Int
    let onCategory: () -> Void
    let onScene: () -> Void
    let onExport: () -> Void
    let onDelete: () -> Void
    @Environment(\.appTheme) private var theme

    var body: some View {
        VStack(spacing: 0) {
            Divider().background(theme.divider)
            HStack {
                batchButton("分类", icon: "square.grid.2x2", color: theme.primaryText, action: onCategory)
                batchButton("场景", icon: "tag", color: theme.primaryText, action: onScene)
                batchButton("导出", icon: "square.and.arrow.up", color: theme.primaryText, action: onExport)
                batchButton("删除", icon: "trash", color: theme.destructive, action: onDelete)
            }
            .padding(.horizontal, DesignTokens.Spacing.md)
            .padding(.vertical, 8)
            .background(theme.surface)
        }
        .disabled(selectedCount == 0)
        .opacity(selectedCount == 0 ? 0.5 : 1.0)
    }

    private func batchButton(_ title: String, icon: String, color: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 3) {
                Image(systemName: icon).font(.system(size: 16))
                Text(title).font(.system(size: 11))
            }
            .foregroundStyle(color)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 4)
        }
    }
}

struct BatchCategoryPickerSheet: View {
    @Bindable var viewModel: LedgerViewModel
    let selectedIds: Set<String>
    let onDone: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @Environment(\.appTheme) private var theme
    @State private var targetCat: CategoryRecord?

    var body: some View {
        let selectedTxs = viewModel.allTransactions.filter { selectedIds.contains($0.id) }
        let hasExpense = selectedTxs.contains { $0.type == .expense }
        let hasIncome = selectedTxs.contains { $0.type == .income }
        let hasReimb = selectedTxs.contains { !$0.type.isOrdinaryStatIncluded }
        let mixedOrdinary = hasExpense && hasIncome

        NavigationStack {
            List {
                if mixedOrdinary || hasReimb {
                    Text(mixedOrdinary ? "同时选中了支出与收入，请分别筛选后再批量修改分类。" : "报销类型账单受保护，不支持批量修改普通分类。")
                        .font(DesignTokens.Typography.body)
                        .foregroundStyle(theme.expense)
                        .listRowBackground(theme.surface)
                } else {
                    let targetType: TransactionType = hasIncome ? .income : .expense
                    let cats = viewModel.activeCategories(for: targetType)
                    Section("选择目标分类") {
                        ForEach(cats) { cat in
                            Button {
                                targetCat = cat
                            } label: {
                                HStack {
                                    Text(cat.name).foregroundStyle(theme.primaryText)
                                    Spacer()
                                    if targetCat?.id == cat.id {
                                        Image(systemName: "checkmark").foregroundStyle(theme.accent)
                                    }
                                }
                            }
                            .listRowBackground(theme.surface)
                        }
                    }
                    if let targetCat {
                        let willModify = selectedTxs.filter { $0.categoryId != targetCat.id }.count
                        let unchanged = selectedTxs.count - willModify
                        Section("修改预览") {
                            HStack { Text("已选择"); Spacer(); Text("\(selectedTxs.count) 笔") }.listRowBackground(theme.surface)
                            HStack { Text("实际修改"); Spacer(); Text("\(willModify) 笔").foregroundStyle(theme.accent) }.listRowBackground(theme.surface)
                            HStack { Text("无需修改"); Spacer(); Text("\(unchanged) 笔") }.listRowBackground(theme.surface)
                            Button("确认修改") {
                                do {
                                    let count = try viewModel.executeBatchCategoryUpdate(transactionIds: selectedIds, targetCategoryId: targetCat.id)
                                    dismiss()
                                    onDone("已修改 \(count) 笔账单分类")
                                } catch {
                                    dismiss()
                                    onDone("修改失败：\(error.localizedDescription)")
                                }
                            }
                            .disabled(willModify == 0)
                            .foregroundStyle(theme.accent)
                            .frame(maxWidth: .infinity, alignment: .center)
                            .listRowBackground(theme.surface)
                        }
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationTitle("批量修改分类")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
}

struct BatchScenePickerSheet: View {
    @Bindable var viewModel: LedgerViewModel
    let selectedIds: Set<String>
    let onDone: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @Environment(\.appTheme) private var theme
    @State private var selectedSceneId: String? = nil
    @State private var onlyUnassigned = true

    var body: some View {
        let selectedTxs = viewModel.allTransactions.filter { selectedIds.contains($0.id) }
        let willModify = selectedTxs.filter { tx in
            let isUnassigned = tx.sceneId == nil || tx.sceneId?.isEmpty == true
            if onlyUnassigned && !isUnassigned { return false }
            return tx.sceneId != selectedSceneId
        }.count

        NavigationStack {
            List {
                Section("目标场景") {
                    Button { selectedSceneId = nil } label: {
                        HStack {
                            Text("清除场景（未设置）").foregroundStyle(theme.primaryText)
                            Spacer()
                            if selectedSceneId == nil { Image(systemName: "checkmark").foregroundStyle(theme.accent) }
                        }
                    }.listRowBackground(theme.surface)
                    ForEach(viewModel.activeScenes) { scene in
                        Button { selectedSceneId = scene.id } label: {
                            HStack {
                                Text(scene.name).foregroundStyle(theme.primaryText)
                                Spacer()
                                if selectedSceneId == scene.id { Image(systemName: "checkmark").foregroundStyle(theme.accent) }
                            }
                        }.listRowBackground(theme.surface)
                    }
                }
                Section {
                    Toggle("仅处理未设置场景的账单", isOn: $onlyUnassigned).tint(theme.accent).listRowBackground(theme.surface)
                    HStack { Text("预计修改"); Spacer(); Text("\(willModify) 笔").foregroundStyle(theme.accent) }.listRowBackground(theme.surface)
                    Button("确认修改") {
                        do {
                            let count = try viewModel.executeBatchSceneUpdate(
                                transactionIds: selectedIds,
                                targetSceneId: selectedSceneId,
                                onlyUnassigned: onlyUnassigned
                            )
                            dismiss()
                            onDone("已修改 \(count) 笔账单场景")
                        } catch {
                            dismiss()
                            onDone("修改失败：\(error.localizedDescription)")
                        }
                    }
                    .disabled(willModify == 0)
                    .foregroundStyle(theme.accent)
                    .frame(maxWidth: .infinity, alignment: .center)
                    .listRowBackground(theme.surface)
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationTitle("批量修改场景")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("取消") { dismiss() } }
            }
        }
        .presentationDetents([.medium, .large])
    }
}

struct BatchExportSheet: View {
    @Bindable var viewModel: LedgerViewModel
    let selectedIds: Set<String>
    let onDone: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @Environment(\.appTheme) private var theme

    @State private var csvIncludeRemark = true
    @State private var exportDoc: BalanceExportFileDocument?
    @State private var exportType: UTType = .json
    @State private var exportName = "Balance_Batch.json"
    @State private var showExporter = false

    var body: some View {
        let frozenTxs = viewModel.allTransactions.filter { selectedIds.contains($0.id) }
        let exp = frozenTxs.filter { $0.type == .expense }.reduce(Int64(0)) { $0 + $1.amount }
        let inc = frozenTxs.filter { $0.type == .income }.reduce(Int64(0)) { $0 + $1.amount }
        let dates = frozenTxs.map(\.dateKey).sorted()

        NavigationStack {
            List {
                Section("导出范围（已锁定选中 ID）") {
                    HStack { Text("选中笔数"); Spacer(); Text("\(frozenTxs.count) 笔") }.listRowBackground(theme.surface)
                    HStack { Text("时间范围"); Spacer(); Text(dates.isEmpty ? "-" : "\(dates.first!) — \(dates.last!)") }.listRowBackground(theme.surface)
                    HStack { Text("支出总额"); Spacer(); Text(AmountParser.formatFixedTwoDecimals(cents: exp, includeSign: false, includeCurrencySymbol: true)).foregroundStyle(theme.expense) }.listRowBackground(theme.surface)
                    HStack { Text("收入总额"); Spacer(); Text(AmountParser.formatFixedTwoDecimals(cents: inc, includeSign: false, includeCurrencySymbol: true)).foregroundStyle(theme.income) }.listRowBackground(theme.surface)
                }
                Section("导出格式") {
                    Toggle("CSV 包含备注列", isOn: $csvIncludeRemark).tint(theme.accent).listRowBackground(theme.surface)
                    Button("导出为 JSON (balance.transactions)") {
                        if let data = try? BackupEngine.buildUniversalTransactionsJSON(transactions: frozenTxs, categories: viewModel.allCategories, scenes: viewModel.allScenes) {
                            exportDoc = BalanceExportFileDocument(data: data)
                            exportType = .json
                            exportName = "Balance_Selected_\(frozenTxs.count).json"
                            showExporter = true
                        }
                    }.foregroundStyle(theme.accent).listRowBackground(theme.surface)
                    Button("导出为 CSV (UTF-8 BOM)") {
                        let data = BackupEngine.buildCSVData(transactions: frozenTxs, categoriesById: viewModel.categoriesById, scenesById: viewModel.scenesById, includeRemark: csvIncludeRemark)
                        exportDoc = BalanceExportFileDocument(data: data)
                        exportType = .commaSeparatedText
                        exportName = "Balance_Selected_\(frozenTxs.count).csv"
                        showExporter = true
                    }.foregroundStyle(theme.accent).listRowBackground(theme.surface)
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationTitle("批量导出")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("取消") { dismiss() } }
            }
            .fileExporter(isPresented: $showExporter, document: exportDoc, contentType: exportType, defaultFilename: exportName) { res in
                dismiss()
                if case .success = res {
                    onDone("已导出选中 \(frozenTxs.count) 笔账单")
                }
            }
        }
        .presentationDetents([.medium])
    }
}
