import SwiftUI

struct StatsPlaceholderView: View {
    @Environment(\.appTheme) private var theme

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()

            VStack(spacing: DesignTokens.Spacing.md) {
                Image(systemName: "chart.bar")
                    .font(.system(size: 32, weight: .light))
                    .foregroundStyle(theme.secondaryText)

                Text("统计与生活小票")
                    .font(DesignTokens.Typography.sectionTitle)
                    .foregroundStyle(theme.primaryText)

                Text("将在后续阶段开放月度收支分析与生活小票生成。")
                    .font(DesignTokens.Typography.body)
                    .foregroundStyle(theme.secondaryText)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, DesignTokens.Spacing.xl)
            }
            .padding(DesignTokens.Spacing.xl)
            .background(theme.surface)
            .overlay(
                RoundedRectangle(cornerRadius: DesignTokens.Radius.sm)
                    .stroke(theme.divider, lineWidth: 0.75)
            )
            .padding(.horizontal, DesignTokens.Spacing.lg)
        }
    }
}
