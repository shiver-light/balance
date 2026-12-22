import SwiftUI

struct DailyReceiptView: View {
    let dateKey: String
    let summary: DailySummary
    let transactions: [TransactionRecord]
    let categoryName: (String) -> String
    let categoryIcon: (String) -> String
    let sceneName: (String?) -> String?
    let accountName: (TransactionRecord) -> String?
    let showSerratedEdge: Bool
    var isMultiSelect: Bool = false
    var selectedIds: Set<String> = []
    let onTapTransaction: (TransactionRecord) -> Void
    let onDeleteTransaction: (String) -> Void
    var onLongPressTransaction: ((TransactionRecord) -> Void)? = nil
    @Environment(\.appTheme) private var theme

    init(
        dateKey: String,
        summary: DailySummary,
        transactions: [TransactionRecord],
        categoryName: @escaping (String) -> String,
        categoryIcon: @escaping (String) -> String,
        sceneName: @escaping (String?) -> String? = { _ in nil },
        accountName: @escaping (TransactionRecord) -> String? = { _ in nil },
        showSerratedEdge: Bool = true,
        isMultiSelect: Bool = false,
        selectedIds: Set<String> = [],
        onTapTransaction: @escaping (TransactionRecord) -> Void,
        onDeleteTransaction: @escaping (String) -> Void,
        onLongPressTransaction: ((TransactionRecord) -> Void)? = nil
    ) {
        self.dateKey = dateKey
        self.summary = summary
        self.transactions = transactions
        self.categoryName = categoryName
        self.categoryIcon = categoryIcon
        self.sceneName = sceneName
        self.accountName = accountName
        self.showSerratedEdge = showSerratedEdge
        self.isMultiSelect = isMultiSelect
        self.selectedIds = selectedIds
        self.onTapTransaction = onTapTransaction
        self.onDeleteTransaction = onDeleteTransaction
        self.onLongPressTransaction = onLongPressTransaction
    }

    var body: some View {
        VStack(spacing: 0) {
            VStack(alignment: .leading, spacing: DesignTokens.Spacing.sm) {
                HStack(alignment: .firstTextBaseline) {
                    Text(DateHelper.formatDotDate(dateKey))
                        .font(DesignTokens.Typography.sectionTitle)
                        .foregroundStyle(theme.primaryText)

                    Text(DateHelper.weekdayFullChinese(from: dateKey))
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.secondaryText)

                    Spacer()

                    dailySummaryText
                }

                if transactions.isEmpty {
                    Text("这一天，还没有记录。")
                        .font(DesignTokens.Typography.body)
                        .foregroundStyle(theme.secondaryText)
                        .frame(maxWidth: .infinity, alignment: .center)
                        .padding(.vertical, DesignTokens.Spacing.xl)
                } else {
                    VStack(spacing: 0) {
                        ForEach(Array(transactions.enumerated()), id: \.element.id) { index, tx in
                            let isRowSelected = selectedIds.contains(tx.id)
                            SwipeToDeleteRow(enabled: !isMultiSelect, onDelete: {
                                onDeleteTransaction(tx.id)
                            }) {
                                HStack(spacing: 10) {
                                    if isMultiSelect {
                                        Image(systemName: isRowSelected ? "checkmark.circle.fill" : "circle")
                                            .font(.system(size: 18))
                                            .foregroundStyle(isRowSelected ? theme.accent : theme.tertiaryText)
                                    }
                                    TransactionRowView(
                                        transaction: tx,
                                        categoryName: tx.type == .transfer ? "转账" : categoryName(tx.categoryId),
                                        categoryIcon: tx.type == .transfer ? "transfer" : categoryIcon(tx.categoryId),
                                        sceneName: sceneName(tx.sceneId),
                                        timeText: DateHelper.formatTime(tx.occurredAt, timeZoneId: tx.occurredTimeZoneId),
                                        accountName: accountName(tx)
                                    )
                                }
                                .background(theme.surface)
                                .contentShape(Rectangle())
                                .onTapGesture {
                                    onTapTransaction(tx)
                                }
                                .onLongPressGesture(minimumDuration: 0.45) {
                                    onLongPressTransaction?(tx)
                                }
                            }

                            if index < transactions.count - 1 {
                                ReceiptDashedDivider(color: theme.divider)
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, DesignTokens.Spacing.lg)
            .padding(.vertical, DesignTokens.Spacing.md)
            .background(theme.surface)

            if showSerratedEdge {
                ReceiptSerratedEdge(fillColor: theme.surface, strokeColor: theme.divider.opacity(0.6))
            }
        }
    }

    @ViewBuilder
    private var dailySummaryText: some View {
        HStack(spacing: DesignTokens.Spacing.sm) {
            if summary.incomeCents > 0 {
                Text("+\(AmountParser.formatCompact(cents: summary.incomeCents))")
                    .font(DesignTokens.Typography.captionAmount)
                    .foregroundStyle(theme.income)
            }
            if summary.expenseCents > 0 {
                Text("-\(AmountParser.formatCompact(cents: summary.expenseCents))")
                    .font(DesignTokens.Typography.captionAmount)
                    .foregroundStyle(theme.expense)
            }
        }
    }
}

private struct SwipeToDeleteRow<Content: View>: View {
    var enabled: Bool = true
    let onDelete: () -> Void
    @ViewBuilder let content: () -> Content

    @Environment(\.appTheme) private var theme
    @State private var offsetX: CGFloat = 0
    private let deleteThreshold: CGFloat = -72

    var body: some View {
        ZStack(alignment: .trailing) {
            HStack {
                Spacer()
                Button {
                    withAnimation(.easeInOut(duration: 0.15)) {
                        offsetX = 0
                    }
                    onDelete()
                } label: {
                    Text("删除")
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.onAccent)
                        .frame(width: 64)
                        .frame(maxHeight: .infinity)
                        .background(theme.destructive)
                }
            }

            content()
                .offset(x: enabled ? offsetX : 0)
                .gesture(
                    DragGesture(minimumDistance: 20)
                        .onChanged { value in
                            guard enabled else { return }
                            if value.translation.width < 0 {
                                offsetX = max(-80, value.translation.width)
                            } else if offsetX < 0 {
                                offsetX = min(0, offsetX + value.translation.width)
                            }
                        }
                        .onEnded { value in
                            guard enabled else { return }
                            withAnimation(.easeOut(duration: 0.15)) {
                                if value.translation.width < deleteThreshold {
                                    offsetX = -68
                                } else {
                                    offsetX = 0
                                }
                            }
                        }
                )
        }
        .clipped()
    }
}

struct TransactionRowView: View {
    let transaction: TransactionRecord
    let categoryName: String
    let categoryIcon: String
    let sceneName: String?
    var timeText: String? = nil
    var accountName: String? = nil

    @Environment(\.appTheme) private var theme

    var body: some View {
        HStack(spacing: DesignTokens.Spacing.md) {
            CategoryIconView(iconKey: categoryIcon, size: 16, color: theme.primaryText)

            VStack(alignment: .leading, spacing: 2) {
                let hasRemark = transaction.remark?.isEmpty == false
                let hasScene = sceneName?.isEmpty == false
                let primaryTitle = hasRemark ? transaction.remark! : categoryName

                Text(primaryTitle)
                    .font(DesignTokens.Typography.body)
                    .foregroundStyle(theme.primaryText)
                    .lineLimit(1)
                    .truncationMode(.tail)

                let subtitleText: String? = {
                    var parts: [String] = []
                    if hasRemark { parts.append(categoryName) }
                    if hasScene, let s = sceneName { parts.append(s) }
                    if let t = timeText, !t.isEmpty { parts.append(t) }
                    if let a = accountName, !a.isEmpty { parts.append(a) }
                    return parts.isEmpty ? nil : parts.joined(separator: " · ")
                }()

                if subtitleText != nil || !transaction.type.isOrdinaryStatIncluded {
                    HStack(spacing: 6) {
                        if let subtitleText {
                            Text(subtitleText)
                                .font(DesignTokens.Typography.caption)
                                .foregroundStyle(theme.secondaryText)
                                .lineLimit(1)
                                .truncationMode(.tail)
                        }

                        if !transaction.type.isOrdinaryStatIncluded {
                            Text(transaction.type.displayName)
                                .font(.system(size: 10, weight: .medium))
                                .foregroundStyle(theme.secondaryText)
                                .padding(.horizontal, 5)
                                .padding(.vertical, 1)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 3)
                                        .stroke(theme.divider, lineWidth: 0.75)
                                )
                        }
                    }
                }
            }

            Spacer(minLength: 8)

            Text(formattedAmount)
                .font(DesignTokens.Typography.bodyAmount)
                .foregroundStyle(amountColor)
                .layoutPriority(1)
        }
        .padding(.vertical, DesignTokens.Spacing.sm)
    }

    private var formattedAmount: String {
        switch transaction.type {
        case .income:
            return "+\(AmountParser.formatCompact(cents: transaction.amount))"
        case .expense:
            return "-\(AmountParser.formatCompact(cents: transaction.amount))"
        case .reimbursement, .reimbursementRecord, .transfer:
            return AmountParser.formatCompact(cents: transaction.amount)
        }
    }

    private var amountColor: Color {
        switch transaction.type {
        case .income: return theme.income
        case .expense: return theme.expense
        case .reimbursement, .reimbursementRecord, .transfer: return theme.secondaryText
        }
    }
}
