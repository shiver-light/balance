import SwiftUI

struct LedgerListView: View {
    let groups: [(dateKey: String, transactions: [TransactionRecord], summary: DailySummary)]
    let categoryName: (String) -> String
    let categoryIcon: (String) -> String
    let sceneName: (String?) -> String?
    var accountName: (TransactionRecord) -> String? = { _ in nil }
    var isMultiSelect: Bool = false
    var selectedIds: Set<String> = []
    let onTapTransaction: (TransactionRecord) -> Void
    let onDeleteTransaction: (String) -> Void
    var onLongPressTransaction: ((TransactionRecord) -> Void)? = nil
    @Environment(\.appTheme) private var theme

    var body: some View {
        if groups.isEmpty {
            Text("这一月，还没有记录。")
                .font(DesignTokens.Typography.body)
                .foregroundStyle(theme.secondaryText)
                .frame(maxWidth: .infinity)
                .padding(.vertical, DesignTokens.Spacing.xxl)
        } else {
            VStack(spacing: DesignTokens.Spacing.md) {
                ForEach(groups, id: \.dateKey) { group in
                    DailyReceiptView(
                        dateKey: group.dateKey,
                        summary: group.summary,
                        transactions: group.transactions,
                        categoryName: categoryName,
                        categoryIcon: categoryIcon,
                        sceneName: sceneName,
                        accountName: accountName,
                        showSerratedEdge: false,
                        isMultiSelect: isMultiSelect,
                        selectedIds: selectedIds,
                        onTapTransaction: onTapTransaction,
                        onDeleteTransaction: onDeleteTransaction,
                        onLongPressTransaction: onLongPressTransaction
                    )
                    .background(theme.surface)
                    .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.sm))
                    .overlay {
                        RoundedRectangle(cornerRadius: DesignTokens.Radius.sm)
                            .strokeBorder(theme.divider, lineWidth: 0.75)
                            .allowsHitTesting(false)
                    }
                }
            }
            .padding(.horizontal, DesignTokens.Spacing.lg)
        }
    }
}
