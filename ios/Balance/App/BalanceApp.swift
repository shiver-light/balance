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
            RootTabView(viewModel: viewModel)
        }
    }
}
