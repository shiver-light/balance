import SwiftUI
import Charts

struct SceneInsightsListView: View {
    @Environment(\.appTheme) private var theme
    @Bindable var viewModel: LedgerViewModel
    let onEditTransaction: (TransactionRecord) -> Void

    @State private var showTimeRangeSheet = false
    @State private var showCreateScene = false
    @State private var newSceneName = ""
    @State private var createError: String?
    @State private var showCompareSheet = false
    @State private var selectedSceneRoute: SceneGroupKey? = nil

    var body: some View {
        let items = viewModel.sceneSummaryList

        VStack(spacing: DesignTokens.Spacing.md) {
            // Top bar: TimeRange v | Metric v | Compare
            HStack(spacing: DesignTokens.Spacing.md) {
                Button {
                    showTimeRangeSheet = true
                } label: {
                    HStack(spacing: 3) {
                        Text(viewModel.sceneTimeRange.displayLabel)
                            .lineLimit(1)
                        Image(systemName: "chevron.down")
                            .font(.system(size: 10, weight: .medium))
                    }
                    .font(.system(size: 13, weight: .medium))
                    .foregroundStyle(theme.primaryText)
                }

                Spacer()

                if items.count >= 2 {
                    Button {
                        showCompareSheet = true
                    } label: {
                        Text("对比")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(theme.accent)
                    }
                }

                Menu {
                    ForEach(SceneMetricMode.allCases) { metric in
                        Button {
                            viewModel.sceneMetricMode = metric
                        } label: {
                            HStack {
                                Text(metric.rawValue)
                                if viewModel.sceneMetricMode == metric {
                                    Image(systemName: "checkmark")
                                }
                            }
                        }
                    }
                    Divider()
                    Button(viewModel.sceneIncludeArchived ? "隐藏已归档场景" : "显示已归档场景") {
                        viewModel.sceneIncludeArchived.toggle()
                    }
                } label: {
                    HStack(spacing: 3) {
                        Text(viewModel.sceneMetricMode.rawValue)
                        Image(systemName: "chevron.down")
                            .font(.system(size: 10, weight: .medium))
                    }
                    .font(.system(size: 13, weight: .medium))
                    .foregroundStyle(theme.primaryText)
                }
            }
            .padding(.horizontal, DesignTokens.Spacing.lg)

            if viewModel.allScenes.isEmpty {
                VStack(spacing: DesignTokens.Spacing.md) {
                    Text("为不同的生活，留下一笔记录。")
                        .font(DesignTokens.Typography.body)
                        .foregroundStyle(theme.secondaryText)
                    Button("新建场景") {
                        newSceneName = ""
                        createError = nil
                        showCreateScene = true
                    }
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.accent)
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, DesignTokens.Spacing.xl)
            }

            if let createError {
                Text(createError)
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.expense)
                    .padding(.horizontal, DesignTokens.Spacing.lg)
            }

            if items.isEmpty {
                Text("这一段时间，还没有记录。")
                    .font(DesignTokens.Typography.body)
                    .foregroundStyle(theme.secondaryText)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, DesignTokens.Spacing.xl)
            } else {
                VStack(spacing: 0) {
                    ForEach(Array(items.enumerated()), id: \.element.id) { idx, item in
                        Button {
                            selectedSceneRoute = item.key
                        } label: {
                            SceneListRowView(item: item, metric: viewModel.sceneMetricMode)
                        }
                        if idx < items.count - 1 {
                            ReceiptDashedDivider()
                                .padding(.horizontal, DesignTokens.Spacing.lg)
                        }
                    }
                }
            }
        }
        .navigationDestination(item: $selectedSceneRoute) { key in
            SceneDetailView(
                viewModel: viewModel,
                sceneKey: key,
                initialTimeRange: viewModel.sceneTimeRange,
                onEditTransaction: onEditTransaction
            )
        }
        .sheet(isPresented: $showTimeRangeSheet) {
            SceneTimeRangePickerSheet(
                currentRange: viewModel.sceneTimeRange,
                onSelect: { newRange in
                    viewModel.sceneTimeRange = newRange
                    showTimeRangeSheet = false
                }
            )
            .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $showCompareSheet) {
            SceneCompareView(viewModel: viewModel, initialTimeRange: viewModel.sceneTimeRange)
        }
        .alert("新建场景", isPresented: $showCreateScene) {
            TextField("例如：校内、假期、旅行", text: $newSceneName)
            Button("取消", role: .cancel) {}
            Button("创建") {
                do {
                    _ = try viewModel.createScene(name: newSceneName)
                    createError = nil
                } catch {
                    createError = error.localizedDescription
                }
            }
        }
    }
}

private struct SceneListRowView: View {
    @Environment(\.appTheme) private var theme
    let item: SceneSummaryItem
    let metric: SceneMetricMode

    var body: some View {
        let amount = item.amountCents(for: metric)
        let count = item.count(for: metric)

        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .firstTextBaseline, spacing: DesignTokens.Spacing.sm) {
                Text(item.name)
                    .font(DesignTokens.Typography.body)
                    .foregroundStyle(theme.primaryText)
                    .lineLimit(1)

                if item.archived {
                    Text("已归档")
                        .font(.system(size: 10))
                        .foregroundStyle(theme.secondaryText)
                        .padding(.horizontal, 4)
                        .padding(.vertical, 1)
                        .overlay(
                            RoundedRectangle(cornerRadius: 3)
                                .stroke(theme.divider, lineWidth: 0.75)
                        )
                }

                Spacer()

                Text("\(count) 笔")
                    .font(DesignTokens.Typography.captionAmount)
                    .foregroundStyle(theme.secondaryText)

                Text(AmountParser.formatFixedTwoDecimals(
                    cents: amount,
                    includeSign: metric == .balance,
                    includeCurrencySymbol: true
                ))
                .font(DesignTokens.Typography.bodyAmount)
                .foregroundStyle(amountColor(amount))

                if let pct = item.sharePercentageRounded {
                    Text("\(pct)%")
                        .font(DesignTokens.Typography.captionAmount)
                        .foregroundStyle(theme.secondaryText)
                        .frame(width: 34, alignment: .trailing)
                }
            }

            if metric == .balance {
                // Zero-baseline bidirectional bar
                GeometryReader { geo in
                    let mid = geo.size.width / 2.0
                    let barWidth = max(2, mid * CGFloat(abs(item.shareFraction)))
                    ZStack(alignment: .leading) {
                        Rectangle()
                            .fill(theme.divider.opacity(0.4))
                            .frame(height: 3)
                        Rectangle()
                            .fill(amount >= 0 ? theme.accent : theme.expense)
                            .frame(width: barWidth, height: 3)
                            .offset(x: amount >= 0 ? mid : (mid - barWidth))
                        Rectangle()
                            .fill(theme.secondaryText.opacity(0.5))
                            .frame(width: 1, height: 7)
                            .offset(x: mid)
                    }
                }
                .frame(height: 7)
            } else {
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        RoundedRectangle(cornerRadius: 2)
                            .fill(theme.divider.opacity(0.45))
                            .frame(height: 3)
                        RoundedRectangle(cornerRadius: 2)
                            .fill(metric == .expense ? theme.accent : theme.income)
                            .frame(width: max(4, geo.size.width * CGFloat(max(0, item.shareFraction))), height: 3)
                    }
                }
                .frame(height: 3)
            }
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
        .padding(.vertical, DesignTokens.Spacing.md)
    }

    private func amountColor(_ amount: Int64) -> Color {
        switch metric {
        case .expense: return theme.primaryText
        case .income: return theme.income
        case .balance: return amount >= 0 ? theme.income : theme.expense
        }
    }
}

struct SceneDetailView: View {
    @Environment(\.appTheme) private var theme
    @Bindable var viewModel: LedgerViewModel
    let sceneKey: SceneGroupKey
    @State var timeRange: SceneTimeRange
    let onEditTransaction: (TransactionRecord) -> Void

    @State private var trendMetric: TrendMetricMode = .expense
    @State private var selectedBucketId: Int? = nil
    @State private var categoryTabType: TransactionType = .expense
    @State private var showAllCategories = false
    @State private var showTimeRangeSheet = false
    @State private var showBatchSheet = false
    @State private var selectedCategoryRoute: CategoryDetailRoute? = nil
    @State private var sceneReceiptSnapshot: ReceiptSnapshot? = nil

    private struct CategoryDetailRoute: Identifiable, Hashable {
        let categoryId: String
        let type: TransactionType
        var id: String { "\(type.rawValue)_\(categoryId)" }
    }

    init(
        viewModel: LedgerViewModel,
        sceneKey: SceneGroupKey,
        initialTimeRange: SceneTimeRange,
        onEditTransaction: @escaping (TransactionRecord) -> Void
    ) {
        self.viewModel = viewModel
        self.sceneKey = sceneKey
        _timeRange = State(initialValue: initialTimeRange)
        self.onEditTransaction = onEditTransaction
    }

    var body: some View {
        let detail = viewModel.sceneDetail(key: sceneKey, timeRange: timeRange)

        ScrollView {
            VStack(spacing: DesignTokens.Spacing.lg) {
                headerSection(detail)
                overviewSection(detail)
                trendSection(detail)
                ReceiptDashedDivider().padding(.horizontal, DesignTokens.Spacing.lg)
                categorySection(detail)
                ReceiptDashedDivider().padding(.horizontal, DesignTokens.Spacing.lg)
                digestSection(detail)

                if sceneKey == .unassigned {
                    Button {
                        showBatchSheet = true
                    } label: {
                        Text("批量设置这些账单的场景")
                            .font(DesignTokens.Typography.body)
                            .foregroundStyle(theme.accent)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, DesignTokens.Spacing.md)
                            .background(theme.surface)
                            .overlay(
                                RoundedRectangle(cornerRadius: DesignTokens.Radius.sm)
                                    .stroke(theme.divider, lineWidth: 0.75)
                            )
                    }
                    .padding(.horizontal, DesignTokens.Spacing.lg)
                }

                ReceiptDashedDivider().padding(.horizontal, DesignTokens.Spacing.lg)
                historyBillsSection(detail)

                Button {
                    sceneReceiptSnapshot = ReceiptSnapshotBuilder.fromSceneDetail(
                        detail,
                        timeRange: timeRange,
                        todayDateKey: viewModel.todayDateKey
                    )
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "doc.text")
                            .font(.system(size: 14))
                        Text("生成场景小票")
                            .font(DesignTokens.Typography.body)
                    }
                    .foregroundStyle(theme.accent)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, DesignTokens.Spacing.md)
                }
                .padding(.horizontal, DesignTokens.Spacing.lg)
            }
            .padding(.top, DesignTokens.Spacing.sm)
            .padding(.bottom, 48)
        }
        .background(theme.background.ignoresSafeArea())
        .navigationTitle(detail.name)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button(timeRange == .allTime ? "筛选时间" : "全部时间") {
                    if timeRange == .allTime {
                        showTimeRangeSheet = true
                    } else {
                        timeRange = .allTime
                        selectedBucketId = nil
                    }
                }
                .font(DesignTokens.Typography.caption)
                .foregroundStyle(theme.accent)
            }
        }
        .sheet(isPresented: $showTimeRangeSheet) {
            SceneTimeRangePickerSheet(currentRange: timeRange) { newRange in
                timeRange = newRange
                selectedBucketId = nil
                showTimeRangeSheet = false
            }
            .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $showBatchSheet) {
            NavigationStack {
                BatchSceneAssignmentView(viewModel: viewModel)
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("完成") { showBatchSheet = false }
                                .foregroundStyle(theme.accent)
                        }
                    }
            }
        }
        .navigationDestination(item: $selectedCategoryRoute) { route in
            CategoryDetailView(
                viewModel: viewModel,
                categoryId: route.categoryId,
                type: route.type,
                sceneScope: (sceneKey, timeRange, detail.name),
                onEditTransaction: onEditTransaction
            )
        }
        .fullScreenCover(item: $sceneReceiptSnapshot) { snap in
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

    private func headerSection(_ detail: SceneDetailSummary) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Text(detail.name)
                    .font(DesignTokens.Typography.brandTitle)
                    .foregroundStyle(theme.primaryText)
                if detail.archived {
                    Text("已归档")
                        .font(.system(size: 11))
                        .foregroundStyle(theme.secondaryText)
                        .padding(.horizontal, 5)
                        .padding(.vertical, 1)
                        .overlay(RoundedRectangle(cornerRadius: 3).stroke(theme.divider, lineWidth: 0.75))
                }
                Spacer()
                Button {
                    showTimeRangeSheet = true
                } label: {
                    HStack(spacing: 3) {
                        Text(timeRange.displayLabel)
                        Image(systemName: "chevron.down").font(.system(size: 10))
                    }
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.accent)
                }
            }

            if let first = detail.firstDateKey, let last = detail.lastDateKey {
                let spanText = "\(first.replacingOccurrences(of: "-", with: ".")) — \(last.replacingOccurrences(of: "-", with: "."))"
                Text("记录跨度 \(spanText)（\(detail.recordSpanDays) 天）")
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.secondaryText)
            }
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
    }

    private func overviewSection(_ detail: SceneDetailSummary) -> some View {
        let parts = AmountParser.splitFixedTwoDecimals(cents: detail.expenseCents)
        return VStack(spacing: 4) {
            Text("累计支出")
                .font(DesignTokens.Typography.caption)
                .foregroundStyle(theme.secondaryText)

            HStack(alignment: .firstTextBaseline, spacing: 1) {
                Text("¥").font(DesignTokens.Typography.heroSymbol).foregroundStyle(theme.primaryText)
                Text(parts.integer).font(DesignTokens.Typography.heroAmount).foregroundStyle(theme.primaryText)
                Text(parts.decimal).font(DesignTokens.Typography.heroDecimal).foregroundStyle(theme.primaryText)
            }

            HStack(spacing: DesignTokens.Spacing.xl) {
                VStack(spacing: 2) {
                    Text("收入").font(.system(size: 11)).foregroundStyle(theme.secondaryText)
                    Text(AmountParser.formatFixedTwoDecimals(cents: detail.incomeCents, includeSign: false, includeCurrencySymbol: false))
                        .font(DesignTokens.Typography.overviewSub)
                        .foregroundStyle(theme.primaryText)
                }
                VStack(spacing: 2) {
                    Text("结余").font(.system(size: 11)).foregroundStyle(theme.secondaryText)
                    Text(AmountParser.formatFixedTwoDecimals(cents: detail.balanceCents, includeSign: true, includeCurrencySymbol: false))
                        .font(DesignTokens.Typography.overviewSub)
                        .foregroundStyle(detail.balanceCents >= 0 ? theme.income : theme.expense)
                }
                VStack(spacing: 2) {
                    Text("支出笔数").font(.system(size: 11)).foregroundStyle(theme.secondaryText)
                    Text("\(detail.expenseCount)")
                        .font(DesignTokens.Typography.overviewSub)
                        .foregroundStyle(theme.primaryText)
                }
            }
            .padding(.top, 4)
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
    }

    private func trendSection(_ detail: SceneDetailSummary) -> some View {
        let selectedBucket = selectedBucketId.flatMap { id in detail.trendBuckets.first(where: { $0.id == id }) }
        return VStack(alignment: .leading, spacing: DesignTokens.Spacing.sm) {
            HStack {
                Text("消费趋势（\(detail.trendGranularity.rawValue)）")
                    .font(DesignTokens.Typography.sectionTitle)
                    .foregroundStyle(theme.primaryText)
                Spacer()
                HStack(spacing: 12) {
                    ForEach(TrendMetricMode.allCases) { m in
                        Button {
                            trendMetric = m
                        } label: {
                            Text(m.rawValue)
                                .font(.system(size: 12, weight: trendMetric == m ? .semibold : .regular))
                                .foregroundStyle(trendMetric == m ? theme.accent : theme.secondaryText)
                        }
                    }
                }
            }

            if let b = selectedBucket {
                HStack {
                    let valText = AmountParser.formatFixedTwoDecimals(
                        cents: b.valueCents(for: trendMetric),
                        includeSign: trendMetric == .balance,
                        includeCurrencySymbol: true
                    )
                    Text("\(b.rangeLabel)  \(valText)")
                        .font(DesignTokens.Typography.captionAmount)
                        .foregroundStyle(theme.primaryText)
                    Spacer()
                    Button { selectedBucketId = nil } label: {
                        Image(systemName: "xmark").font(.system(size: 10, weight: .semibold)).foregroundStyle(theme.secondaryText)
                    }
                }
            }

            if detail.trendBuckets.isEmpty {
                Text("这一段时间，还没有记录。")
                    .font(DesignTokens.Typography.body)
                    .foregroundStyle(theme.secondaryText)
                    .frame(maxWidth: .infinity)
                    .frame(height: 140)
            } else {
                Chart(detail.trendBuckets) { bucket in
                    let val = Double(bucket.valueCents(for: trendMetric)) / 100.0
                    let isSelected = selectedBucketId == bucket.id
                    let barColor: Color = {
                        if isSelected {
                            return (val < 0) ? theme.expense : theme.accent
                        } else if val < 0 {
                            return theme.expense.opacity(0.65)
                        } else {
                            return theme.chartSecondary
                        }
                    }()
                    BarMark(x: .value("周期", bucket.id), y: .value("金额", val))
                        .foregroundStyle(barColor)
                        .cornerRadius(2)
                    if trendMetric == .balance {
                        RuleMark(y: .value("零", 0))
                            .lineStyle(StrokeStyle(lineWidth: 0.75))
                            .foregroundStyle(theme.divider)
                    }
                }
                .chartXScale(domain: 1...max(1, detail.trendBuckets.last?.id ?? 1))
                .chartXSelection(value: $selectedBucketId)
                .chartYAxis {
                    AxisMarks(position: .leading, values: .automatic(desiredCount: 3)) { _ in
                        AxisGridLine(stroke: StrokeStyle(lineWidth: 0.5, dash: [3, 3]))
                            .foregroundStyle(theme.divider.opacity(0.7))
                        AxisValueLabel().font(.system(size: 10).monospacedDigit()).foregroundStyle(theme.secondaryText)
                    }
                }
                .chartXAxis {
                    AxisMarks(values: .automatic(desiredCount: 4)) { val in
                        if let intVal = val.as(Int.self), let bucket = detail.trendBuckets.first(where: { $0.id == intVal }) {
                            AxisValueLabel {
                                Text(bucket.label)
                                    .font(.system(size: 10).monospacedDigit())
                                    .foregroundStyle(theme.secondaryText)
                            }
                        }
                    }
                }
                .frame(height: 150)
            }
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
    }

    private func categorySection(_ detail: SceneDetailSummary) -> some View {
        let items = (categoryTabType == .expense) ? detail.expenseCategories : detail.incomeCategories
        let visible = showAllCategories ? items : Array(items.prefix(5))

        return VStack(alignment: .leading, spacing: DesignTokens.Spacing.md) {
            HStack {
                Text("分类构成")
                    .font(DesignTokens.Typography.sectionTitle)
                    .foregroundStyle(theme.primaryText)
                Spacer()
                HStack(spacing: 12) {
                    ForEach([TransactionType.expense, TransactionType.income], id: \.self) { t in
                        Button {
                            categoryTabType = t
                            showAllCategories = false
                        } label: {
                            Text(t == .expense ? "支出分类" : "收入分类")
                                .font(.system(size: 12, weight: categoryTabType == t ? .semibold : .regular))
                                .foregroundStyle(categoryTabType == t ? theme.accent : theme.secondaryText)
                        }
                    }
                }
            }

            if items.isEmpty {
                Text("暂无分类记录。")
                    .font(DesignTokens.Typography.body)
                    .foregroundStyle(theme.secondaryText)
            } else {
                ForEach(visible) { item in
                    Button {
                        selectedCategoryRoute = CategoryDetailRoute(categoryId: item.id, type: categoryTabType)
                    } label: {
                        VStack(spacing: 5) {
                            HStack(spacing: DesignTokens.Spacing.sm) {
                                CategoryIconView(iconKey: item.icon, size: 15, color: theme.primaryText)
                                Text(item.name).font(DesignTokens.Typography.body).foregroundStyle(theme.primaryText).lineLimit(1)
                                Spacer()
                                Text(AmountParser.formatFixedTwoDecimals(cents: item.amountCents, includeSign: false, includeCurrencySymbol: true))
                                    .font(DesignTokens.Typography.bodyAmount).foregroundStyle(theme.primaryText)
                                Text("\(item.percentageRounded)%")
                                    .font(DesignTokens.Typography.captionAmount).foregroundStyle(theme.secondaryText)
                                    .frame(width: 38, alignment: .trailing)
                            }
                            GeometryReader { geo in
                                ZStack(alignment: .leading) {
                                    RoundedRectangle(cornerRadius: 2).fill(theme.divider.opacity(0.45)).frame(height: 3)
                                    RoundedRectangle(cornerRadius: 2).fill(theme.accent)
                                        .frame(width: max(4, geo.size.width * CGFloat(item.shareFraction)), height: 3)
                                }
                            }
                            .frame(height: 3)
                        }
                    }
                }
                if items.count > 5 {
                    Button(showAllCategories ? "收起" : "查看全部 (\(items.count))") {
                        showAllCategories.toggle()
                    }
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.accent)
                    .frame(maxWidth: .infinity)
                }
            }
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
    }

    private func digestSection(_ detail: SceneDetailSummary) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("场景消费摘要").font(DesignTokens.Typography.sectionTitle).foregroundStyle(theme.primaryText)
            digestRow("支出笔数", "\(detail.expenseCount) 笔")
            digestRow("收入笔数", "\(detail.incomeCount) 笔")
            digestRow("有支出记录的天数", "\(detail.expenseDaysCount) 天")
            digestRow("消费日均支出", AmountParser.formatFixedTwoDecimals(cents: detail.spendingDailyAverageCents, includeSign: false, includeCurrencySymbol: true))
            if let calAvg = detail.calendarDailyAverageCents {
                digestRow("自然日均支出", AmountParser.formatFixedTwoDecimals(cents: calAvg, includeSign: false, includeCurrencySymbol: true))
            }
            digestRow("平均单笔支出", AmountParser.formatFixedTwoDecimals(cents: detail.averagePerExpenseCents, includeSign: false, includeCurrencySymbol: true))
            if let maxTx = detail.maxExpenseTransaction {
                Button { onEditTransaction(maxTx) } label: {
                    HStack {
                        Text("最大单笔支出").font(DesignTokens.Typography.body).foregroundStyle(theme.secondaryText)
                        Spacer()
                        Text(AmountParser.formatFixedTwoDecimals(cents: maxTx.amount, includeSign: false, includeCurrencySymbol: true))
                            .font(DesignTokens.Typography.bodyAmount).foregroundStyle(theme.accent)
                    }
                }
            } else {
                digestRow("最大单笔支出", "¥0.00")
            }
            digestRow("第一笔记录日期", detail.firstDateKey?.replacingOccurrences(of: "-", with: ".") ?? "—")
            digestRow("最后一笔记录日期", detail.lastDateKey?.replacingOccurrences(of: "-", with: ".") ?? "—")
        }
        .padding(.horizontal, DesignTokens.Spacing.lg)
    }

    private func digestRow(_ title: String, _ value: String) -> some View {
        HStack {
            Text(title).font(DesignTokens.Typography.body).foregroundStyle(theme.secondaryText)
            Spacer()
            Text(value).font(DesignTokens.Typography.bodyAmount).foregroundStyle(theme.primaryText)
        }
        .padding(.vertical, 2)
    }

    private func historyBillsSection(_ detail: SceneDetailSummary) -> some View {
        VStack(alignment: .leading, spacing: DesignTokens.Spacing.sm) {
            Text("历史账单")
                .font(DesignTokens.Typography.sectionTitle)
                .foregroundStyle(theme.primaryText)
                .padding(.horizontal, DesignTokens.Spacing.lg)

            if detail.dayGroups.isEmpty {
                Text("暂无账单记录。")
                    .font(DesignTokens.Typography.body)
                    .foregroundStyle(theme.secondaryText)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, DesignTokens.Spacing.lg)
            } else {
                LazyVStack(spacing: 0) {
                    ForEach(Array(detail.dayGroups.enumerated()), id: \.element.dateKey) { idx, group in
                        DailyReceiptView(
                            dateKey: group.dateKey,
                            summary: group.summary,
                            transactions: group.transactions,
                            categoryName: viewModel.categoryName,
                            categoryIcon: viewModel.categoryIcon,
                            sceneName: viewModel.sceneName,
                            showSerratedEdge: idx == detail.dayGroups.count - 1,
                            onTapTransaction: onEditTransaction,
                            onDeleteTransaction: { id in viewModel.deleteTransaction(id: id) }
                        )
                        if idx < detail.dayGroups.count - 1 {
                            ReceiptDashedDivider().padding(.horizontal, DesignTokens.Spacing.lg).background(theme.surface)
                        }
                    }
                }
            }
        }
    }
}

struct SceneCompareView: View {
    @Environment(\.appTheme) private var theme
    @Bindable var viewModel: LedgerViewModel
    @State var timeRange: SceneTimeRange
    @Environment(\.dismiss) private var dismiss

    @State private var keyA: SceneGroupKey = .unassigned
    @State private var keyB: SceneGroupKey = .unassigned
    @State private var showAllCategories = false
    @State private var showTimeRangeSheet = false
    @State private var initialized = false

    init(viewModel: LedgerViewModel, initialTimeRange: SceneTimeRange) {
        self.viewModel = viewModel
        _timeRange = State(initialValue: initialTimeRange)
    }

    private var availableKeys: [(key: SceneGroupKey, name: String)] {
        viewModel.sceneSummaryList.map { ($0.key, $0.name) }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: DesignTokens.Spacing.lg) {
                    HStack {
                        Picker("场景 A", selection: $keyA) {
                            ForEach(availableKeys, id: \.key) { item in
                                Text(item.name).tag(item.key)
                            }
                        }
                        .tint(theme.accent)

                        Text("vs").font(DesignTokens.Typography.caption).foregroundStyle(theme.secondaryText)

                        Picker("场景 B", selection: $keyB) {
                            ForEach(availableKeys, id: \.key) { item in
                                Text(item.name).tag(item.key)
                            }
                        }
                        .tint(theme.accent)
                    }
                    .padding(.horizontal, DesignTokens.Spacing.lg)

                    if keyA == keyB {
                        Text("请选择两个不同的场景进行对比")
                            .font(DesignTokens.Typography.body)
                            .foregroundStyle(theme.secondaryText)
                            .padding(.vertical, DesignTokens.Spacing.xl)
                    } else {
                        let summary = viewModel.sceneComparison(keyA: keyA, keyB: keyB, timeRange: timeRange)

                        if let text = summary.objectiveSummaryText {
                            Text(text)
                                .font(DesignTokens.Typography.body)
                                .foregroundStyle(theme.primaryText)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(DesignTokens.Spacing.md)
                                .background(theme.surface)
                                .padding(.horizontal, DesignTokens.Spacing.lg)
                        }

                        VStack(spacing: 8) {
                            compareRow("指标", summary.sceneA.name, summary.sceneB.name, isHeader: true)
                            ReceiptDashedDivider()
                            compareRow("总支出", fmt(summary.sceneA.expenseCents), fmt(summary.sceneB.expenseCents))
                            compareRow("总收入", fmt(summary.sceneA.incomeCents), fmt(summary.sceneB.incomeCents))
                            compareRow("结余", fmt(summary.sceneA.balanceCents, sign: true), fmt(summary.sceneB.balanceCents, sign: true))
                            compareRow("支出笔数", "\(summary.sceneA.expenseCount)", "\(summary.sceneB.expenseCount)")
                            compareRow("有支出天数", "\(summary.sceneA.expenseDaysCount)", "\(summary.sceneB.expenseDaysCount)")
                            compareRow("消费日均", fmt(summary.sceneA.spendingDailyAverageCents), fmt(summary.sceneB.spendingDailyAverageCents))
                            compareRow("平均单笔", fmt(summary.sceneA.averagePerExpenseCents), fmt(summary.sceneB.averagePerExpenseCents))
                            compareRow(
                                "最大单笔",
                                fmt(summary.sceneA.maxExpenseTransaction?.amount ?? 0),
                                fmt(summary.sceneB.maxExpenseTransaction?.amount ?? 0)
                            )
                        }
                        .padding(.horizontal, DesignTokens.Spacing.lg)

                        ReceiptDashedDivider().padding(.horizontal, DesignTokens.Spacing.lg)

                        VStack(alignment: .leading, spacing: 8) {
                            Text("分类支出对比")
                                .font(DesignTokens.Typography.sectionTitle)
                                .foregroundStyle(theme.primaryText)

                            let rows = showAllCategories ? summary.categoryRows : Array(summary.categoryRows.prefix(5))
                            ForEach(rows) { row in
                                compareRow(row.name, fmt(row.amountACents), fmt(row.amountBCents))
                            }
                            if summary.categoryRows.count > 5 {
                                Button(showAllCategories ? "收起" : "查看全部 (\(summary.categoryRows.count))") {
                                    showAllCategories.toggle()
                                }
                                .font(DesignTokens.Typography.caption)
                                .foregroundStyle(theme.accent)
                                .frame(maxWidth: .infinity)
                            }
                        }
                        .padding(.horizontal, DesignTokens.Spacing.lg)
                    }
                }
                .padding(.vertical, DesignTokens.Spacing.md)
            }
            .background(theme.background.ignoresSafeArea())
            .navigationTitle("场景对比")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }.foregroundStyle(theme.secondaryText)
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button(timeRange.displayLabel) { showTimeRangeSheet = true }
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.accent)
                }
            }
            .onAppear {
                if !initialized && availableKeys.count >= 2 {
                    keyA = availableKeys[0].key
                    keyB = availableKeys[1].key
                    initialized = true
                }
            }
            .sheet(isPresented: $showTimeRangeSheet) {
                SceneTimeRangePickerSheet(currentRange: timeRange) { r in
                    timeRange = r
                    showTimeRangeSheet = false
                }
                .presentationDetents([.medium, .large])
            }
        }
    }

    private func fmt(_ cents: Int64, sign: Bool = false) -> String {
        AmountParser.formatFixedTwoDecimals(cents: cents, includeSign: sign, includeCurrencySymbol: true)
    }

    private func compareRow(_ label: String, _ valA: String, _ valB: String, isHeader: Bool = false) -> some View {
        HStack {
            Text(label)
                .font(isHeader ? DesignTokens.Typography.caption : DesignTokens.Typography.body)
                .foregroundStyle(theme.secondaryText)
                .frame(maxWidth: .infinity, alignment: .leading)
            Text(valA)
                .font(isHeader ? DesignTokens.Typography.caption : DesignTokens.Typography.bodyAmount)
                .foregroundStyle(theme.primaryText)
                .frame(maxWidth: .infinity, alignment: .trailing)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
            Text(valB)
                .font(isHeader ? DesignTokens.Typography.caption : DesignTokens.Typography.bodyAmount)
                .foregroundStyle(theme.primaryText)
                .frame(maxWidth: .infinity, alignment: .trailing)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
        }
        .padding(.vertical, 3)
    }
}

struct SceneTimeRangePickerSheet: View {
    @Environment(\.appTheme) private var theme
    let currentRange: SceneTimeRange
    let onSelect: (SceneTimeRange) -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var startDate: Date = Date()
    @State private var endDate: Date = Date()

    var body: some View {
        NavigationStack {
            List {
                Section("预设范围") {
                    Button("全部时间") { onSelect(.allTime) }
                        .foregroundStyle(theme.primaryText)
                    Button("本月") { onSelect(.currentMonth) }
                        .foregroundStyle(theme.primaryText)
                    Button("本年") { onSelect(.currentYear) }
                        .foregroundStyle(theme.primaryText)
                }

                Section("自定义日期范围") {
                    DatePicker("开始日期", selection: $startDate, displayedComponents: .date)
                    DatePicker("结束日期", selection: $endDate, displayedComponents: .date)
                    Button("应用自定义范围") {
                        let s = DateHelper.dateKey(from: min(startDate, endDate))
                        let e = DateHelper.dateKey(from: max(startDate, endDate))
                        onSelect(.custom(startDateKey: s, endDateKey: e))
                    }
                    .foregroundStyle(theme.accent)
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationTitle("选择时间范围")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }.foregroundStyle(theme.secondaryText)
                }
            }
            .onAppear {
                if case .custom(let s, let e) = currentRange {
                    startDate = DateHelper.date(fromDateKey: s)
                    endDate = DateHelper.date(fromDateKey: e)
                }
            }
        }
    }
}
