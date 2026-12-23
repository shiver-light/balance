import SwiftUI
import Charts

struct InsightsView: View {
    @Environment(\.appTheme) private var theme
    @Bindable var viewModel: LedgerViewModel
    let onEditTransaction: (TransactionRecord) -> Void
    let onJumpToLedgerDate: (String) -> Void

    @State private var trendMetric: TrendMetricMode = .expense
    @State private var categoryTabType: TransactionType = .expense
    @State private var showAllCategories = false
    @State private var selectedChartX: Int? = nil
    @State private var showPeriodPicker = false
    @State private var showSceneFilterSheet = false
    @State private var selectedCategoryRoute: CategoryDetailRoute? = nil
    @State private var receiptSnapshot: ReceiptSnapshot? = nil

    private struct CategoryDetailRoute: Identifiable, Hashable {
        let categoryId: String
        let type: TransactionType
        var id: String { "\(type.rawValue)_\(categoryId)" }
    }

    var body: some View {
        let summary = viewModel.insightsSummary

        NavigationStack {
            ScrollView {
                VStack(spacing: DesignTokens.Spacing.lg) {
                    headerBar
                    periodModeTabs
                    if viewModel.insightsPeriodMode == .scene {
                        SceneInsightsListView(
                            viewModel: viewModel,
                            onEditTransaction: onEditTransaction
                        )
                    } else {
                        periodSwitcherBar
                        overviewSection(summary)
                        trendChartSection(summary)
                        ReceiptDashedDivider()
                            .padding(.horizontal, DesignTokens.Spacing.lg)
                        categoryRankingSection(summary)
                        ReceiptDashedDivider()
                            .padding(.horizontal, DesignTokens.Spacing.lg)
                        expenseDigestSection(summary)

                        Button {
                            let sceneId: String? = {
                                if case .scene(let id) = viewModel.insightsSceneFilter { return id }
                                return nil
                            }()
                            if viewModel.insightsPeriodMode == .monthly {
                                receiptSnapshot = ReceiptSnapshotBuilder.fromMonthlySummary(
                                    summary,
                                    todayDateKey: viewModel.todayDateKey,
                                    sceneId: sceneId,
                                    sceneName: viewModel.insightsSceneFilterDisplayName
                                )
                            } else {
                                receiptSnapshot = ReceiptSnapshotBuilder.fromYearlySummary(
                                    summary,
                                    todayDateKey: viewModel.todayDateKey,
                                    sceneId: sceneId,
                                    sceneName: viewModel.insightsSceneFilterDisplayName
                                )
                            }
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: "doc.text")
                                    .font(.system(size: 14))
                                Text(viewModel.insightsPeriodMode == .monthly ? "生成月度小票" : "生成年度小票")
                                    .font(DesignTokens.Typography.body)
                            }
                            .foregroundStyle(theme.accent)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, DesignTokens.Spacing.md)
                        }
                        .padding(.horizontal, DesignTokens.Spacing.lg)
                    }
                }
                .padding(.top, DesignTokens.Spacing.xs)
                .padding(.bottom, 96)
            }
            .background(theme.background.ignoresSafeArea())
            .navigationDestination(item: $selectedCategoryRoute) { route in
                CategoryDetailView(
                    viewModel: viewModel,
                    categoryId: route.categoryId,
                    type: route.type,
                    onEditTransaction: onEditTransaction
                )
            }
            .sheet(isPresented: $showPeriodPicker) {
                InsightsPeriodPickerSheet(
                    mode: viewModel.insightsPeriodMode,
                    selectedYear: viewModel.insightsYear,
                    selectedMonth: viewModel.insightsMonth,
                    onConfirm: { y, m in
                        viewModel.insightsYear = y
                        viewModel.insightsMonth = m
                        selectedChartX = nil
                        showPeriodPicker = false
                    },
                    onCancel: { showPeriodPicker = false }
                )
                .presentationDetents([.height(300)])
            }
            .sheet(isPresented: $showSceneFilterSheet) {
                InsightsSceneFilterSheet(viewModel: viewModel)
                    .presentationDetents([.medium, .large])
            }
            .fullScreenCover(item: $receiptSnapshot) { snap in
                ReceiptPreviewView(
                    snapshot: snap,
                    defaultPrivacyMode: .expenseOnly,
                    printAnimationEnabled: viewModel.receiptPrintAnimationEnabled,
                    tearEnabled: viewModel.receiptTearEnabled,
                    hapticsEnabled: viewModel.hapticsEnabled,
                    onPaperStyleChange: { viewModel.receiptPaperStyle = $0 }
                )
            }
        }
    }

    private var headerBar: some View {
        HStack(alignment: .center) {
            VStack(alignment: .leading, spacing: 1) {
                Text("统计")
                    .font(DesignTokens.Typography.brandTitle)
                    .foregroundStyle(theme.primaryText)
                Text("I N S I G H T S")
                    .font(DesignTokens.Typography.brandSubtitle)
                    .tracking(2.5)
                    .foregroundStyle(theme.secondaryText)
            }

            Spacer()

            if viewModel.insightsPeriodMode != .scene {
                Button {
                    showSceneFilterSheet = true
                } label: {
                    Image(systemName: viewModel.insightsSceneFilter == .all ? "line.3.horizontal.decrease" : "line.3.horizontal.decrease.circle.fill")
                        .font(.system(size: 18, weight: .regular))
                        .foregroundStyle(
                            viewModel.insightsSceneFilter == .all
                                ? theme.primaryText
                                : theme.accent
                        )
                        .frame(width: 36, height: 36)
                }
                .accessibilityLabel("按场景筛选统计")
            }
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
    }

    private var periodModeTabs: some View {
        HStack(spacing: DesignTokens.Spacing.xxl) {
            ForEach(InsightsPeriodMode.allCases) { mode in
                let isSelected = viewModel.insightsPeriodMode == mode
                Button {
                    viewModel.insightsPeriodMode = mode
                    selectedChartX = nil
                    showAllCategories = false
                } label: {
                    VStack(spacing: 4) {
                        Text(mode.rawValue)
                            .font(.system(size: 14, weight: isSelected ? .medium : .regular))
                            .foregroundStyle(isSelected ? theme.primaryText : theme.secondaryText)
                        Rectangle()
                            .fill(isSelected ? theme.primaryText : Color.clear)
                            .frame(width: 24, height: 1.5)
                    }
                    .padding(.vertical, 2)
                }
            }
        }
    }

    private var periodSwitcherBar: some View {
        ZStack {
            HStack(spacing: DesignTokens.Spacing.xl) {
                Button {
                    viewModel.shiftInsightsPeriod(by: -1)
                    selectedChartX = nil
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundStyle(theme.secondaryText)
                        .frame(width: 32, height: 32)
                }

                Button {
                    showPeriodPicker = true
                } label: {
                    let title = viewModel.insightsPeriodMode == .monthly
                        ? "\(String(viewModel.insightsYear))年\(viewModel.insightsMonth)月"
                        : "\(String(viewModel.insightsYear))年"
                    Text(title)
                        .font(DesignTokens.Typography.sectionTitle)
                        .foregroundStyle(theme.primaryText)
                }

                Button {
                    viewModel.shiftInsightsPeriod(by: 1)
                    selectedChartX = nil
                } label: {
                    Image(systemName: "chevron.right")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundStyle(theme.secondaryText)
                        .frame(width: 32, height: 32)
                }
            }

            HStack {
                if let filterName = viewModel.insightsSceneFilterDisplayName {
                    Button {
                        viewModel.insightsSceneFilter = .all
                    } label: {
                        HStack(spacing: 3) {
                            Text(filterName).lineLimit(1)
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

                if !viewModel.isInsightsShowingCurrentPeriod {
                    Button {
                        viewModel.returnInsightsToToday()
                        selectedChartX = nil
                    } label: {
                        Text("今")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(theme.accent)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                    }
                }
            }
            .padding(.horizontal, DesignTokens.Spacing.lg)
        }
    }

    private func overviewSection(_ summary: InsightsSummary) -> some View {
        let parts = AmountParser.splitFixedTwoDecimals(cents: summary.expenseCents)
        return VStack(spacing: 4) {
            Text(summary.periodMode == .monthly ? "本月支出" : "全年支出")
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
                overviewMetricColumn(
                    label: "收入",
                    value: AmountParser.formatFixedTwoDecimals(cents: summary.incomeCents, includeSign: false, includeCurrencySymbol: false),
                    color: theme.primaryText
                )
                overviewMetricColumn(
                    label: "结余",
                    value: AmountParser.formatFixedTwoDecimals(cents: summary.balanceCents, includeSign: true, includeCurrencySymbol: false),
                    color: summary.balanceCents >= 0 ? theme.income : theme.expense
                )
                overviewMetricColumn(
                    label: summary.periodMode == .monthly ? "日均支出" : "月均支出",
                    value: AmountParser.formatFixedTwoDecimals(cents: summary.averagePeriodExpenseCents, includeSign: false, includeCurrencySymbol: false),
                    color: theme.primaryText
                )
            }
            .padding(.top, 6)

            if let comparison = summary.comparison {
                Text(comparison.displayText)
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.secondaryText)
                    .padding(.top, 4)
            }
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
    }

    private func overviewMetricColumn(label: String, value: String, color: Color) -> some View {
        VStack(spacing: 2) {
            Text(label)
                .font(.system(size: 11))
                .foregroundStyle(theme.secondaryText)
            Text(value)
                .font(DesignTokens.Typography.overviewSub)
                .foregroundStyle(color)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
        }
    }

    private func trendChartSection(_ summary: InsightsSummary) -> some View {
        let selectedPoint = selectedChartX.flatMap { x in summary.trendPoints.first(where: { $0.id == x }) }
        let hasAnyData = summary.trendPoints.contains { !$0.isFuture && $0.valueCents(for: trendMetric) != 0 }

        return VStack(alignment: .leading, spacing: DesignTokens.Spacing.sm) {
            HStack {
                Text("消费趋势")
                    .font(DesignTokens.Typography.sectionTitle)
                    .foregroundStyle(theme.primaryText)

                Spacer()

                HStack(spacing: 14) {
                    ForEach(TrendMetricMode.allCases) { metric in
                        let active = trendMetric == metric
                        Button {
                            trendMetric = metric
                        } label: {
                            Text(metric.rawValue)
                                .font(.system(size: 12, weight: active ? .semibold : .regular))
                                .foregroundStyle(active ? theme.accent : theme.secondaryText)
                        }
                    }
                }
            }

            if let pt = selectedPoint {
                HStack {
                    let val = pt.valueCents(for: trendMetric)
                    let valText = AmountParser.formatFixedTwoDecimals(
                        cents: val,
                        includeSign: trendMetric == .balance,
                        includeCurrencySymbol: true
                    )
                    Text("\(pt.label)  \(valText)")
                        .font(DesignTokens.Typography.captionAmount)
                        .foregroundStyle(theme.primaryText)

                    Spacer()

                    if viewModel.insightsPeriodMode == .monthly && !pt.isFuture {
                        Button("查看当日账单 ›") {
                            onJumpToLedgerDate(pt.dateKeyOrMonthKey)
                        }
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.accent)
                    } else if viewModel.insightsPeriodMode == .yearly && !pt.isFuture {
                        Button("查看该月统计 ›") {
                            viewModel.insightsPeriodMode = .monthly
                            viewModel.insightsMonth = pt.id
                            selectedChartX = nil
                        }
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.accent)
                    }

                    Button {
                        selectedChartX = nil
                    } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 10, weight: .semibold))
                            .foregroundStyle(theme.secondaryText)
                    }
                    .padding(.leading, 6)
                }
                .padding(.vertical, 4)
            }

            if !hasAnyData && summary.totalRecordCount == 0 {
                Text("这一段时间，还没有记录。")
                    .font(DesignTokens.Typography.body)
                    .foregroundStyle(theme.secondaryText)
                    .frame(maxWidth: .infinity)
                    .frame(height: 150)
            } else {
                Chart(summary.trendPoints) { pt in
                    let val = pt.isFuture ? 0.0 : Double(pt.valueCents(for: trendMetric)) / 100.0
                    let isSelected = selectedChartX == pt.id
                    let barColor: Color = {
                        if isSelected {
                            return (val < 0) ? theme.expense : theme.accent
                        } else if val < 0 {
                            return theme.expense.opacity(0.65)
                        } else {
                            return theme.chartSecondary
                        }
                    }()

                    BarMark(
                        x: .value("周期", pt.id),
                        y: .value("金额", val)
                    )
                    .foregroundStyle(barColor)
                    .cornerRadius(2)

                    if trendMetric == .balance {
                        RuleMark(y: .value("零", 0))
                            .lineStyle(StrokeStyle(lineWidth: 0.75))
                            .foregroundStyle(theme.divider)
                    }
                }
                .chartXScale(domain: 1...(summary.trendPoints.last?.id ?? 12))
                .chartXSelection(value: $selectedChartX)
                .chartYAxis {
                    AxisMarks(position: .leading, values: .automatic(desiredCount: 3)) { _ in
                        AxisGridLine(stroke: StrokeStyle(lineWidth: 0.5, dash: [3, 3]))
                            .foregroundStyle(theme.divider.opacity(0.7))
                        AxisValueLabel()
                            .font(.system(size: 10).monospacedDigit())
                            .foregroundStyle(theme.secondaryText)
                    }
                }
                .chartXAxis {
                    let stride = summary.periodMode == .monthly ? [1, 10, 20, summary.trendPoints.count] : [1, 4, 7, 10, 12]
                    AxisMarks(values: stride) { value in
                        if let intVal = value.as(Int.self) {
                            AxisValueLabel {
                                Text(summary.periodMode == .monthly ? "\(intVal)" : "\(intVal)月")
                                    .font(.system(size: 10).monospacedDigit())
                                    .foregroundStyle(theme.secondaryText)
                            }
                        }
                    }
                }
                .frame(height: 160)
            }
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
        .contentShape(Rectangle())
        .onTapGesture {
            if selectedChartX != nil {
                selectedChartX = nil
            }
        }
    }

    private func categoryRankingSection(_ summary: InsightsSummary) -> some View {
        let items = (categoryTabType == .expense) ? summary.expenseCategories : summary.incomeCategories
        let visibleItems = showAllCategories ? items : Array(items.prefix(5))

        return VStack(alignment: .leading, spacing: DesignTokens.Spacing.md) {
            HStack {
                Text("分类构成")
                    .font(DesignTokens.Typography.sectionTitle)
                    .foregroundStyle(theme.primaryText)

                Spacer()

                HStack(spacing: 14) {
                    ForEach([TransactionType.expense, TransactionType.income], id: \.self) { type in
                        let active = categoryTabType == type
                        Button {
                            categoryTabType = type
                            showAllCategories = false
                        } label: {
                            Text(type == .expense ? "支出分类" : "收入分类")
                                .font(.system(size: 12, weight: active ? .semibold : .regular))
                                .foregroundStyle(active ? theme.accent : theme.secondaryText)
                        }
                    }
                }
            }

            if items.isEmpty {
                Text("这一段时间，还没有记录。")
                    .font(DesignTokens.Typography.body)
                    .foregroundStyle(theme.secondaryText)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, DesignTokens.Spacing.lg)
            } else {
                VStack(spacing: DesignTokens.Spacing.md) {
                    ForEach(visibleItems) { item in
                        Button {
                            selectedCategoryRoute = CategoryDetailRoute(categoryId: item.id, type: categoryTabType)
                        } label: {
                            VStack(spacing: 6) {
                                HStack(spacing: DesignTokens.Spacing.sm) {
                                    CategoryIconView(iconKey: item.icon, size: 15, color: theme.primaryText)
                                    Text(item.archived ? "\(item.name) (已归档)" : item.name)
                                        .font(DesignTokens.Typography.body)
                                        .foregroundStyle(theme.primaryText)
                                        .lineLimit(1)

                                    Spacer()

                                    Text(AmountParser.formatFixedTwoDecimals(cents: item.amountCents, includeSign: false, includeCurrencySymbol: true))
                                        .font(DesignTokens.Typography.bodyAmount)
                                        .foregroundStyle(theme.primaryText)

                                    Text("\(item.percentageRounded)%")
                                        .font(DesignTokens.Typography.captionAmount)
                                        .foregroundStyle(theme.secondaryText)
                                        .frame(width: 38, alignment: .trailing)
                                }

                                GeometryReader { geo in
                                    ZStack(alignment: .leading) {
                                        RoundedRectangle(cornerRadius: 2)
                                            .fill(theme.divider.opacity(0.45))
                                            .frame(height: 3)
                                        RoundedRectangle(cornerRadius: 2)
                                            .fill(categoryTabType == .expense ? theme.accent : theme.income)
                                            .frame(width: max(4, geo.size.width * CGFloat(item.shareFraction)), height: 3)
                                    }
                                }
                                .frame(height: 3)
                            }
                        }
                    }

                    if items.count > 5 {
                        Button {
                            showAllCategories.toggle()
                        } label: {
                            Text(showAllCategories ? "收起" : "查看全部 (\(items.count))")
                                .font(DesignTokens.Typography.caption)
                                .foregroundStyle(theme.accent)
                                .frame(maxWidth: .infinity)
                                .padding(.top, 4)
                        }
                    }
                }
            }
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
    }

    private func expenseDigestSection(_ summary: InsightsSummary) -> some View {
        let digest = summary.digest
        return VStack(alignment: .leading, spacing: DesignTokens.Spacing.sm) {
            Text("消费记录摘要")
                .font(DesignTokens.Typography.sectionTitle)
                .foregroundStyle(theme.primaryText)

            digestRow(title: "支出笔数", value: "\(digest.expenseCount) 笔")
            digestRow(title: "有支出记录的天数", value: "\(digest.expenseDaysCount) 天")
            digestRow(title: "无支出记录的天数", value: "\(digest.noExpenseDaysCount) 天")

            if let maxTx = digest.maxExpenseTransaction {
                Button {
                    onEditTransaction(maxTx)
                } label: {
                    HStack {
                        Text("最大单笔支出")
                            .font(DesignTokens.Typography.body)
                            .foregroundStyle(theme.secondaryText)
                        Spacer()
                        Text(AmountParser.formatFixedTwoDecimals(cents: maxTx.amount, includeSign: false, includeCurrencySymbol: true))
                            .font(DesignTokens.Typography.bodyAmount)
                            .foregroundStyle(theme.accent)
                        Image(systemName: "chevron.right")
                            .font(.system(size: 11))
                            .foregroundStyle(theme.secondaryText)
                    }
                    .padding(.vertical, 3)
                }
            } else {
                digestRow(title: "最大单笔支出", value: "¥0.00")
            }

            digestRow(
                title: "平均单笔支出",
                value: AmountParser.formatFixedTwoDecimals(cents: digest.averageExpenseCents, includeSign: false, includeCurrencySymbol: true)
            )
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
    }

    private func digestRow(title: String, value: String) -> some View {
        HStack {
            Text(title)
                .font(DesignTokens.Typography.body)
                .foregroundStyle(theme.secondaryText)
            Spacer()
            Text(value)
                .font(DesignTokens.Typography.bodyAmount)
                .foregroundStyle(theme.primaryText)
        }
        .padding(.vertical, 3)
    }
}

private struct InsightsSceneFilterSheet: View {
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
            .navigationTitle("统计场景筛选")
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
            viewModel.insightsSceneFilter = filter
            dismiss()
        } label: {
            HStack {
                Text(title)
                    .foregroundStyle(theme.primaryText)
                Spacer()
                if viewModel.insightsSceneFilter == filter {
                    Image(systemName: "checkmark")
                        .foregroundStyle(theme.accent)
                }
            }
        }
    }
}

private struct InsightsPeriodPickerSheet: View {
    @Environment(\.appTheme) private var theme
    let mode: InsightsPeriodMode
    @State private var year: Int
    @State private var month: Int
    let onConfirm: (Int, Int) -> Void
    let onCancel: () -> Void

    init(
        mode: InsightsPeriodMode,
        selectedYear: Int,
        selectedMonth: Int,
        onConfirm: @escaping (Int, Int) -> Void,
        onCancel: @escaping () -> Void
    ) {
        self.mode = mode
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

                if mode == .monthly {
                    Picker("月", selection: $month) {
                        ForEach(1...12, id: \.self) { m in
                            Text("\(m)月").tag(m)
                        }
                    }
                    .pickerStyle(.wheel)
                }
            }
            .navigationTitle(mode == .monthly ? "选择年月" : "选择年份")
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
