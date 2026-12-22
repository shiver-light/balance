import SwiftUI

struct CategoryDetailView: View {
    @Bindable var viewModel: LedgerViewModel
    let categoryId: String
    let type: TransactionType
    let sceneScope: (key: SceneGroupKey, timeRange: SceneTimeRange, sceneName: String)?
    let onEditTransaction: (TransactionRecord) -> Void
    @Environment(\.appTheme) private var theme

    init(
        viewModel: LedgerViewModel,
        categoryId: String,
        type: TransactionType,
        sceneScope: (key: SceneGroupKey, timeRange: SceneTimeRange, sceneName: String)? = nil,
        onEditTransaction: @escaping (TransactionRecord) -> Void
    ) {
        self.viewModel = viewModel
        self.categoryId = categoryId
        self.type = type
        self.sceneScope = sceneScope
        self.onEditTransaction = onEditTransaction
    }

    var body: some View {
        let detail: CategoryDetailSummary = {
            if let scope = sceneScope {
                return viewModel.sceneCategoryDetail(
                    sceneKey: scope.key,
                    categoryId: categoryId,
                    type: type,
                    timeRange: scope.timeRange
                )
            } else {
                return viewModel.insightsCategoryDetail(categoryId: categoryId, type: type)
            }
        }()
        let periodLabel: String = {
            if let scope = sceneScope {
                return "\(scope.sceneName) · \(scope.timeRange.displayLabel)"
            }
            return viewModel.insightsPeriodMode == .monthly
                ? "\(String(viewModel.insightsYear))年\(viewModel.insightsMonth)月"
                : "\(String(viewModel.insightsYear))年"
        }()

        ScrollView {
            VStack(alignment: .leading, spacing: DesignTokens.Spacing.lg) {
                VStack(alignment: .leading, spacing: DesignTokens.Spacing.xs) {
                    HStack(spacing: DesignTokens.Spacing.sm) {
                        CategoryIconView(iconKey: detail.category.icon, size: 20, color: theme.primaryText)
                        Text(detail.category.archived ? "\(detail.category.name) (已归档)" : detail.category.name)
                            .font(DesignTokens.Typography.brandTitle)
                            .foregroundStyle(theme.primaryText)
                        Spacer()
                        Text(periodLabel)
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.secondaryText)
                    }

                    Text(AmountParser.formatFixedTwoDecimals(cents: detail.totalCents, includeSign: false, includeCurrencySymbol: true))
                        .font(DesignTokens.Typography.heroAmount)
                        .foregroundStyle(theme.primaryText)
                        .padding(.top, 4)

                    HStack(spacing: DesignTokens.Spacing.lg) {
                        Text("占比 \(detail.percentageText)")
                        Text("\(detail.count) 笔")
                        Text("均 \(AmountParser.formatFixedTwoDecimals(cents: detail.averageCents, includeSign: false, includeCurrencySymbol: true))")
                        Text("最大 \(AmountParser.formatFixedTwoDecimals(cents: detail.maxCents, includeSign: false, includeCurrencySymbol: true))")
                    }
                    .font(DesignTokens.Typography.captionAmount)
                    .foregroundStyle(theme.secondaryText)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
                }
                .padding(.horizontal, DesignTokens.Spacing.lg)

                ReceiptDashedDivider(color: theme.divider)
                    .padding(.horizontal, DesignTokens.Spacing.lg)

                if detail.transactions.isEmpty {
                    Text("该分类暂无记录。")
                        .font(DesignTokens.Typography.body)
                        .foregroundStyle(theme.secondaryText)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, DesignTokens.Spacing.xl)
                } else {
                    VStack(spacing: 0) {
                        ForEach(Array(detail.transactions.enumerated()), id: \.element.id) { idx, tx in
                            VStack(alignment: .leading, spacing: 0) {
                                Text("\(DateHelper.formatDotDate(tx.dateKey))  \(DateHelper.weekdayFullChinese(from: tx.dateKey))")
                                    .font(.system(size: 11))
                                    .foregroundStyle(theme.secondaryText)
                                    .padding(.top, 6)

                                TransactionRowView(
                                    transaction: tx,
                                    categoryName: detail.category.name,
                                    categoryIcon: detail.category.icon,
                                    sceneName: viewModel.sceneName(for: tx.sceneId)
                                )
                            }
                            .contentShape(Rectangle())
                            .onTapGesture {
                                onEditTransaction(tx)
                            }

                            if idx < detail.transactions.count - 1 {
                                ReceiptDashedDivider(color: theme.divider)
                            }
                        }
                    }
                    .padding(.horizontal, DesignTokens.Spacing.lg)
                    .background(theme.surface)
                }
            }
            .padding(.top, DesignTokens.Spacing.md)
            .padding(.bottom, 48)
        }
        .background(theme.background.ignoresSafeArea())
        .navigationTitle("分类详情")
        .navigationBarTitleDisplayMode(.inline)
    }
}
