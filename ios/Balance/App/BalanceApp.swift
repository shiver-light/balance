import SwiftUI
import SwiftData

@main
struct BalanceApp: App {
    private let container: ModelContainer
    @State private var viewModel: LedgerViewModel

    init() {
        do {
            let container = try ModelContainerFactory.create(inMemory: false)
            self.container = container
            let repo = TransactionRepository(context: container.mainContext)
            _viewModel = State(initialValue: LedgerViewModel(repository: repo))
        } catch {
            fatalError("Failed to initialize SwiftData ModelContainer: \(error)")
        }
    }

    var body: some Scene {
        WindowGroup {
            ThemedRootView(viewModel: viewModel)
        }
    }
}

private struct ThemedRootView: View {
    @Environment(\.colorScheme) private var systemColorScheme
    @Bindable var viewModel: LedgerViewModel

    var body: some View {
        let theme = viewModel.resolvedTheme(systemIsDark: systemColorScheme == .dark)
        RootTabView(viewModel: viewModel)
            .environment(\.appTheme, theme)
            .tint(theme.accent)
            .preferredColorScheme(viewModel.themeMode == .followSystem ? nil : (theme.isDark ? .dark : .light))
    }
}
