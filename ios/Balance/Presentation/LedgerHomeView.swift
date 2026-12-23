import SwiftUI

struct LedgerHomeView: View {
    @Environment(\.appTheme) private var theme
    @Bindable var viewModel: LedgerViewModel
    let onEditTransaction: (TransactionRecord) -> Void
    let onLongPressDay: (Int) -> Void
    let onOpenSettings: () -> Void
    let onOpenSceneManagement: () -> Void
    var onOpenSearch: () -> Void = {}

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var showMonthPicker = false
    @State private var showActiveSceneSheet = false
    @State private var showSceneFilterSheet = false

    @State private var isMultiSelect = false
    @State private var selectedIds: Set<String> = []
    @State private var showBatchCategory = false
    @State private var showBatchScene = false
    @State private var showBatchExport = false
    @State private var showBatchDeleteConfirm = false
    @State private var batchNotice: String?

    private var scopedAllIds: Set<String> {
        if viewModel.viewMode == .calendar {
            return Set(viewModel.selectedDateTransactions.map(\.id))
        } else {
            return Set(viewModel.currentMonthGroupedByDay.flatMap(\.transactions).map(\.id))
        }
    }

    var body: some View {
        ZStack(alignment: .bottom) {
            theme.background.ignoresSafeArea()

            ScrollView {
                VStack(spacing: DesignTokens.Spacing.md) {
                    if isMultiSelect {
                        homeMultiSelectHeader
                    } else {
                        headerBar
                    }
                    monthSwitcherBar
                    monthlyOverviewSection

                    Group {
                        if viewModel.viewMode == .calendar {
                            calendarSection
                        } else {
                            VStack(spacing: DesignTokens.Spacing.xs) {
                                HStack {
                                    Spacer()
                                    Menu {
                                        ForEach(TransactionSortOrder.allCases) { order in
                                            Button {
                                                viewModel.listSortOrder = order
                                            } label: {
                                                HStack {
                                                    Text(order.rawValue)
                                                    if viewModel.listSortOrder == order {
                                                        Image(systemName: "checkmark")
                                                    }
                                                }
                                            }
                                        }
                                    } label: {
                                        HStack(spacing: 4) {
                                            Image(systemName: "arrow.up.arrow.down")
                                                .font(.system(size: 11))
                                            Text(viewModel.listSortOrder.rawValue)
                                                .font(DesignTokens.Typography.caption)
                                        }
                                        .foregroundStyle(theme.secondaryText)
                                        .padding(.horizontal, DesignTokens.Spacing.lg)
                                        .padding(.vertical, 4)
                                    }
                                }

                                LedgerListView(
                                    groups: viewModel.currentMonthGroupedByDay,
                                    categoryName: viewModel.categoryName,
                                    categoryIcon: viewModel.categoryIcon,
                                    sceneName: viewModel.sceneName,
                                    accountName: { viewModel.accountName(for: $0.accountId, isPrivate: $0.isPrivate) },
                                    isMultiSelect: isMultiSelect,
                                selectedIds: selectedIds,
                                onTapTransaction: { tx in
                                    if isMultiSelect {
                                        if selectedIds.contains(tx.id) { selectedIds.remove(tx.id) } else { selectedIds.insert(tx.id) }
                                    } else {
                                        onEditTransaction(tx)
                                    }
                                },
                                onDeleteTransaction: { id in
                                    viewModel.deleteTransaction(id: id)
                                },
                                onLongPressTransaction: { tx in
                                    if !isMultiSelect {
                                        isMultiSelect = true
                                        selectedIds = [tx.id]
                                    }
                                }
                            )
                            }
                        }
                    }
                    .transition(.opacity)
                }
                .padding(.top, DesignTokens.Spacing.xs)
                .padding(.bottom, 96)
            }
            .refreshable {
                onOpenSearch()
            }

            if isMultiSelect {
                BatchActionBar(
                    selectedCount: selectedIds.count,
                    onCategory: { showBatchCategory = true },
                    onScene: { showBatchScene = true },
                    onExport: { showBatchExport = true },
                    onDelete: { showBatchDeleteConfirm = true }
                )
                .padding(.bottom, 64)
            } else {
                if let batchNotice {
                    Text(batchNotice)
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.onAccent)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(theme.primaryText)
                        .clipShape(Capsule())
                        .padding(.bottom, 84)
                        .onTapGesture { self.batchNotice = nil }
                }

                if let filterMsg = viewModel.filterFeedbackMessage {
                    filterFeedbackBanner(filterMsg)
                        .padding(.horizontal, DesignTokens.Spacing.lg)
                        .padding(.bottom, viewModel.showUndoBanner ? 136 : 84)
                }

                if viewModel.showUndoBanner {
                    undoBanner
                        .padding(.horizontal, DesignTokens.Spacing.lg)
                        .padding(.bottom, 84)
                }
            }
        }
        .sheet(isPresented: $showMonthPicker) {
            MonthYearPickerSheet(
                selectedYear: viewModel.currentYear,
                selectedMonth: viewModel.currentMonth,
                onConfirm: { y, m in
                    viewModel.jumpToMonth(year: y, month: m)
                    showMonthPicker = false
                },
                onCancel: {
                    showMonthPicker = false
                }
            )
            .presentationDetents([.height(300)])
        }
        .sheet(isPresented: $showActiveSceneSheet) {
            ActiveScenePickerSheet(
                viewModel: viewModel,
                onManageScenes: {
                    showActiveSceneSheet = false
                    onOpenSceneManagement()
                }
            )
            .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $showSceneFilterSheet) {
            SceneFilterSheet(viewModel: viewModel)
                .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $showBatchCategory) {
            BatchCategoryPickerSheet(viewModel: viewModel, selectedIds: selectedIds) { msg in
                batchNotice = msg; isMultiSelect = false; selectedIds.removeAll()
            }
        }
        .sheet(isPresented: $showBatchScene) {
            BatchScenePickerSheet(viewModel: viewModel, selectedIds: selectedIds) { msg in
                batchNotice = msg; isMultiSelect = false; selectedIds.removeAll()
            }
        }
        .sheet(isPresented: $showBatchExport) {
            BatchExportSheet(viewModel: viewModel, selectedIds: selectedIds) { msg in
                batchNotice = msg; isMultiSelect = false; selectedIds.removeAll()
            }
        }
        .alert("确定删除选中的 \(selectedIds.count) 笔账单？", isPresented: $showBatchDeleteConfirm) {
            Button("取消", role: .cancel) {}
            Button("删除", role: .destructive) {
                if let count = try? viewModel.executeBatchDelete(transactionIds: selectedIds) {
                    batchNotice = "已删除 \(count) 笔账单"
                }
                isMultiSelect = false
                selectedIds.removeAll()
            }
        } message: {
            let selectedTxs = viewModel.allTransactions.filter { selectedIds.contains($0.id) }
            let exp = selectedTxs.filter { $0.type == .expense }.reduce(Int64(0)) { $0 + $1.amount }
            let inc = selectedTxs.filter { $0.type == .income }.reduce(Int64(0)) { $0 + $1.amount }
            Text("支出 \(AmountParser.formatFixedTwoDecimals(cents: exp, includeSign: false, includeCurrencySymbol: true))，收入 \(AmountParser.formatFixedTwoDecimals(cents: inc, includeSign: false, includeCurrencySymbol: true))")
        }
    }

    private var homeMultiSelectHeader: some View {
        let allIds = scopedAllIds
        let isAll = !allIds.isEmpty && allIds.isSubset(of: selectedIds)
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
            Button(isAll ? "取消全选" : "全选") {
                if isAll { selectedIds.removeAll() } else { selectedIds = allIds }
            }
            .foregroundStyle(theme.accent)
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
        .padding(.vertical, 6)
    }

    private var headerBar: some View {
        HStack(alignment: .center, spacing: DesignTokens.Spacing.sm) {
            VStack(alignment: .leading, spacing: 1) {
                Text("余白")
                    .font(DesignTokens.Typography.brandTitle)
                    .foregroundStyle(theme.primaryText)
                Text("B A L A N C E")
                    .font(DesignTokens.Typography.brandSubtitle)
                    .tracking(2.5)
                    .foregroundStyle(theme.secondaryText)
            }
            .layoutPriority(1)

            Spacer(minLength: 8)

            if !viewModel.allScenes.isEmpty {
                Button {
                    showActiveSceneSheet = true
                } label: {
                    HStack(spacing: 3) {
                        Text(viewModel.activeScene?.name ?? "不设置")
                            .font(.system(size: 13, weight: .regular))
                            .foregroundStyle(
                                viewModel.activeScene != nil
                                    ? theme.accent
                                    : theme.secondaryText
                            )
                            .lineLimit(1)
                            .truncationMode(.tail)
                        Image(systemName: "chevron.down")
                            .font(.system(size: 10, weight: .medium))
                            .foregroundStyle(theme.secondaryText)
                    }
                    .frame(maxWidth: 110, alignment: .trailing)
                    .padding(.vertical, 6)
                }
                .accessibilityLabel("当前记账场景")
            }

            HStack(spacing: DesignTokens.Spacing.xs) {
                Button {
                    onOpenSearch()
                } label: {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 17, weight: .regular))
                        .foregroundStyle(theme.primaryText)
                        .frame(width: 32, height: 34)
                }
                .accessibilityLabel("搜索")

                Button {
                    if reduceMotion {
                        viewModel.viewMode = (viewModel.viewMode == .calendar) ? .list : .calendar
                    } else {
                        withAnimation(.easeInOut(duration: 0.16)) {
                            viewModel.viewMode = (viewModel.viewMode == .calendar) ? .list : .calendar
                        }
                    }
                } label: {
                    Image(systemName: viewModel.viewMode == .calendar ? "list.bullet" : "calendar")
                        .font(.system(size: 18, weight: .regular))
                        .foregroundStyle(theme.primaryText)
                        .frame(width: 34, height: 34)
                }
                .accessibilityLabel(viewModel.viewMode == .calendar ? "切换流水视图" : "切换日历视图")

                Button {
                    onOpenSettings()
                } label: {
                    Image(systemName: "gearshape")
                        .font(.system(size: 18, weight: .regular))
                        .foregroundStyle(theme.primaryText)
                        .frame(width: 34, height: 34)
                }
                .accessibilityLabel("设置")
            }
            .layoutPriority(1)
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
    }

    private var monthSwitcherBar: some View {
        VStack(spacing: 4) {
            ZStack {
                HStack(spacing: DesignTokens.Spacing.xl) {
                    Button {
                        shiftMonthAnimated(-1)
                    } label: {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 14, weight: .medium))
                            .foregroundStyle(theme.secondaryText)
                            .frame(width: 32, height: 32)
                    }

                    Button {
                        showMonthPicker = true
                    } label: {
                        Text("\(String(viewModel.currentYear))年\(viewModel.currentMonth)月")
                            .font(DesignTokens.Typography.sectionTitle)
                            .foregroundStyle(theme.primaryText)
                    }

                    Button {
                        shiftMonthAnimated(1)
                    } label: {
                        Image(systemName: "chevron.right")
                            .font(.system(size: 14, weight: .medium))
                            .foregroundStyle(theme.secondaryText)
                            .frame(width: 32, height: 32)
                    }
                }

                HStack {
                    if let filterName = viewModel.sceneFilterDisplayName {
                        Button {
                            viewModel.sceneFilter = .all
                        } label: {
                            HStack(spacing: 3) {
                                Text(filterName)
                                    .lineLimit(1)
                                Text("×")
                            }
                            .font(.system(size: 11, weight: .medium))
                            .foregroundStyle(theme.accent)
                            .padding(.horizontal, 7)
                            .padding(.vertical, 3)
                            .overlay(
                                RoundedRectangle(cornerRadius: 4)
                                    .stroke(theme.accent.opacity(0.4), lineWidth: 0.75)
                            )
                        }
                        .frame(maxWidth: 110, alignment: .leading)
                    }

                    Spacer()

                    if !viewModel.isShowingCurrentMonth || viewModel.selectedDateKey != viewModel.todayDateKey {
                        Button {
                            if reduceMotion {
                                viewModel.returnToToday()
                            } else {
                                withAnimation(.easeInOut(duration: 0.2)) {
                                    viewModel.returnToToday()
                                }
                            }
                        } label: {
                            Text("今")
                                .font(.system(size: 13, weight: .medium))
                                .foregroundStyle(theme.accent)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                        }
                        .accessibilityLabel("返回今天")
                    }
                }
                .padding(.horizontal, DesignTokens.Spacing.lg)
            }
        }
        .frame(maxWidth: .infinity)
    }

    private var monthlyOverviewSection: some View {
        let summary = viewModel.monthlySummary
        let parts = AmountParser.splitFixedTwoDecimals(cents: summary.expenseCents)

        return VStack(spacing: 4) {
            Text("本月支出")
                .font(DesignTokens.Typography.caption)
                .foregroundStyle(theme.secondaryText)

            HStack(alignment: .firstTextBaseline, spacing: 1) {
                Text("¥")
                    .font(DesignTokens.Typography.heroSymbol)
                    .foregroundStyle(theme.primaryText)
                Text(parts.integer)
                    .font(DesignTokens.Typography.heroAmount)
                    .foregroundStyle(theme.primaryText)
                Text(parts.decimal)
                    .font(DesignTokens.Typography.heroDecimal)
                    .foregroundStyle(theme.primaryText)
            }
            .lineLimit(1)
            .minimumScaleFactor(0.6)

            HStack(spacing: DesignTokens.Spacing.xl) {
                Text("收入 \(AmountParser.formatFixedTwoDecimals(cents: summary.incomeCents, includeSign: false, includeCurrencySymbol: false))")
                    .font(DesignTokens.Typography.overviewSub)
                    .foregroundStyle(theme.secondaryText)

                Text("结余 \(AmountParser.formatFixedTwoDecimals(cents: summary.balanceCents, includeSign: true, includeCurrencySymbol: false))")
                    .font(DesignTokens.Typography.overviewSub)
                    .foregroundStyle(summary.balanceCents >= 0 ? theme.income : theme.expense)
            }
            .padding(.top, 2)
        }
        .frame(maxWidth: .infinity)
        .padding(.horizontal, DesignTokens.Spacing.lg)
        .padding(.bottom, DesignTokens.Spacing.xs)
    }

    private var calendarSection: some View {
        VStack(spacing: DesignTokens.Spacing.md) {
            CalendarGridView(
                year: viewModel.currentYear,
                month: viewModel.currentMonth,
                selectedDateKey: viewModel.selectedDateKey,
                todayDateKey: viewModel.todayDateKey,
                displayMode: viewModel.calendarDisplayMode,
                dailySummaries: viewModel.dailySummaries,
                showLunarCalendar: viewModel.showLunarCalendar,
                hapticsEnabled: viewModel.hapticsEnabled,
                onSelectDay: { day in
                    viewModel.selectDay(day)
                },
                onLongPressDay: { day in
                    onLongPressDay(day)
                }
            )
            .padding(.horizontal, DesignTokens.Spacing.md)
            .gesture(
                DragGesture(minimumDistance: 36)
                    .onEnded { value in
                        if value.translation.width < -50 {
                            shiftMonthAnimated(1)
                        } else if value.translation.width > 50 {
                            shiftMonthAnimated(-1)
                        }
                    }
            )

            calendarFilterTabs
                .padding(.horizontal, DesignTokens.Spacing.lg)

            ReceiptDashedDivider()
                .padding(.horizontal, DesignTokens.Spacing.lg)

            DailyReceiptView(
                dateKey: viewModel.selectedDateKey,
                summary: viewModel.selectedDateSummary,
                transactions: viewModel.selectedDateTransactions,
                categoryName: viewModel.categoryName,
                categoryIcon: viewModel.categoryIcon,
                sceneName: viewModel.sceneName,
                accountName: { viewModel.accountName(for: $0.accountId, isPrivate: $0.isPrivate) },
                showSerratedEdge: true,
                isMultiSelect: isMultiSelect,
                selectedIds: selectedIds,
                onTapTransaction: { tx in
                    if isMultiSelect {
                        if selectedIds.contains(tx.id) { selectedIds.remove(tx.id) } else { selectedIds.insert(tx.id) }
                    } else {
                        onEditTransaction(tx)
                    }
                },
                onDeleteTransaction: { id in
                    viewModel.deleteTransaction(id: id)
                },
                onLongPressTransaction: { tx in
                    if !isMultiSelect {
                        isMultiSelect = true
                        selectedIds = [tx.id]
                    }
                }
            )
        }
    }

    private var calendarFilterTabs: some View {
        HStack(spacing: 0) {
            ForEach(CalendarDisplayMode.allCases) { mode in
                let isSelected = viewModel.calendarDisplayMode == mode
                Button {
                    if reduceMotion {
                        viewModel.calendarDisplayMode = mode
                    } else {
                        withAnimation(.easeInOut(duration: 0.15)) {
                            viewModel.calendarDisplayMode = mode
                        }
                    }
                } label: {
                    VStack(spacing: 5) {
                        Text(mode.rawValue)
                            .font(.system(size: 13, weight: isSelected ? .medium : .regular))
                            .foregroundStyle(isSelected ? theme.primaryText : theme.secondaryText)

                        Rectangle()
                            .fill(isSelected ? theme.primaryText : Color.clear)
                            .frame(width: 20, height: 1.5)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 4)
                    .contentShape(Rectangle())
                }
            }

            Button {
                viewModel.showLunarCalendar.toggle()
            } label: {
                Text("农历")
                    .font(.system(size: 11))
                    .foregroundStyle(viewModel.showLunarCalendar ? theme.accent : theme.secondaryText)
                    .frame(width: 34, height: 30)
            }
            .accessibilityLabel(viewModel.showLunarCalendar ? "关闭农历" : "显示农历")

            Button {
                showSceneFilterSheet = true
            } label: {
                Image(systemName: viewModel.sceneFilter == .all ? "line.3.horizontal.decrease" : "line.3.horizontal.decrease.circle.fill")
                    .font(.system(size: 15, weight: .regular))
                    .foregroundStyle(
                        viewModel.sceneFilter == .all
                            ? theme.secondaryText
                            : theme.accent
                    )
                    .frame(width: 34, height: 30)
            }
            .accessibilityLabel("按场景筛选")
        }
    }

    private func shiftMonthAnimated(_ delta: Int) {
        if reduceMotion {
            viewModel.shiftMonth(by: delta)
        } else {
            withAnimation(.easeInOut(duration: 0.2)) {
                viewModel.shiftMonth(by: delta)
            }
        }
    }

    private var undoBanner: some View {
        HStack {
            Text("已删除一笔记录")
                .font(DesignTokens.Typography.body)
                .foregroundStyle(theme.surface)
            Spacer()
            Button("撤销") {
                viewModel.undoDelete()
            }
            .font(DesignTokens.Typography.bodyAmount)
            .foregroundStyle(theme.selection)
            Button {
                viewModel.dismissUndo()
            } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(theme.surface.opacity(0.75))
            }
            .padding(.leading, 8)
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
        .padding(.vertical, DesignTokens.Spacing.md)
        .background(theme.primaryText)
        .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.md))
    }

    private func filterFeedbackBanner(_ message: String) -> some View {
        HStack {
            Text(message)
                .font(DesignTokens.Typography.caption)
                .foregroundStyle(theme.surface)
            Spacer()
            Button("查看全部") {
                viewModel.sceneFilter = .all
                viewModel.filterFeedbackMessage = nil
            }
            .font(DesignTokens.Typography.captionAmount)
            .foregroundStyle(theme.selection)
            Button {
                viewModel.filterFeedbackMessage = nil
            } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(theme.surface.opacity(0.75))
            }
            .padding(.leading, 6)
        }
        .padding(.horizontal, DesignTokens.Spacing.md)
        .padding(.vertical, DesignTokens.Spacing.sm)
        .background(theme.primaryText)
        .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.md))
    }
}

private struct ActiveScenePickerSheet: View {
    @Environment(\.appTheme) private var theme
    @Bindable var viewModel: LedgerViewModel
    let onManageScenes: () -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var showCreateAlert = false
    @State private var newName = ""
    @State private var errorMsg: String?

    var body: some View {
        NavigationStack {
            List {
                if let errorMsg {
                    Section {
                        Text(errorMsg)
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.expense)
                    }
                }

                Section {
                    Button {
                        viewModel.setActiveScene(nil)
                        dismiss()
                    } label: {
                        HStack {
                            Text("不设置")
                                .foregroundStyle(theme.primaryText)
                            Spacer()
                            if viewModel.activeSceneId == nil {
                                Image(systemName: "checkmark")
                                    .foregroundStyle(theme.accent)
                            }
                        }
                    }

                    ForEach(viewModel.activeScenes) { scene in
                        Button {
                            viewModel.setActiveScene(scene.id)
                            dismiss()
                        } label: {
                            HStack {
                                Text(scene.name)
                                    .foregroundStyle(theme.primaryText)
                                Spacer()
                                if viewModel.activeSceneId == scene.id {
                                    Image(systemName: "checkmark")
                                        .foregroundStyle(theme.accent)
                                }
                            }
                        }
                    }
                }

                Section {
                    Button {
                        newName = ""
                        errorMsg = nil
                        showCreateAlert = true
                    } label: {
                        Label("新建场景", systemImage: "plus")
                            .foregroundStyle(theme.accent)
                    }

                    Button("管理场景") {
                        onManageScenes()
                    }
                    .foregroundStyle(theme.primaryText)
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationTitle("当前记账场景")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                        .foregroundStyle(theme.secondaryText)
                }
            }
            .alert("新建场景", isPresented: $showCreateAlert) {
                TextField("例如：校内、假期、实习", text: $newName)
                Button("取消", role: .cancel) {}
                Button("创建") {
                    do {
                        let created = try viewModel.createScene(name: newName)
                        viewModel.setActiveScene(created.id)
                        dismiss()
                    } catch {
                        errorMsg = error.localizedDescription
                    }
                }
            }
        }
    }
}

private struct SceneFilterSheet: View {
    @Environment(\.appTheme) private var theme
    @Bindable var viewModel: LedgerViewModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List {
                Section {
                    filterRow(title: "全部场景", filter: .all)
                    filterRow(title: "未设置场景", filter: .unassigned)
                }

                if !viewModel.activeScenes.isEmpty {
                    Section("场景") {
                        ForEach(viewModel.activeScenes) { scene in
                            filterRow(title: scene.name, filter: .scene(scene.id))
                        }
                    }
                }

                if !viewModel.archivedScenes.isEmpty {
                    Section("已归档场景") {
                        ForEach(viewModel.archivedScenes) { scene in
                            filterRow(title: scene.name, filter: .scene(scene.id))
                        }
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationTitle("筛选场景")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                        .foregroundStyle(theme.secondaryText)
                }
            }
        }
    }

    private func filterRow(title: String, filter: SceneFilter) -> some View {
        Button {
            viewModel.sceneFilter = filter
            viewModel.filterFeedbackMessage = nil
            dismiss()
        } label: {
            HStack {
                Text(title)
                    .foregroundStyle(theme.primaryText)
                Spacer()
                if viewModel.sceneFilter == filter {
                    Image(systemName: "checkmark")
                        .foregroundStyle(theme.accent)
                }
            }
        }
    }
}

private struct MonthYearPickerSheet: View {
    @Environment(\.appTheme) private var theme
    @State private var year: Int
    @State private var month: Int
    let onConfirm: (Int, Int) -> Void
    let onCancel: () -> Void

    init(selectedYear: Int, selectedMonth: Int, onConfirm: @escaping (Int, Int) -> Void, onCancel: @escaping () -> Void) {
        _year = State(initialValue: selectedYear)
        _month = State(initialValue: selectedMonth)
        self.onConfirm = onConfirm
        self.onCancel = onCancel
    }

    var body: some View {
        NavigationStack {
            HStack {
                Picker("年", selection: $year) {
                    ForEach(2000...2050, id: \.self) { y in
                        Text("\(String(y))年").tag(y)
                    }
                }
                .pickerStyle(.wheel)

                Picker("月", selection: $month) {
                    ForEach(1...12, id: \.self) { m in
                        Text("\(m)月").tag(m)
                    }
                }
                .pickerStyle(.wheel)
            }
            .navigationTitle("选择年月")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消", action: onCancel)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("确定") { onConfirm(year, month) }
                        .foregroundStyle(theme.accent)
                }
            }
        }
    }
}
