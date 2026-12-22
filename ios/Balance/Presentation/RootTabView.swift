import SwiftUI

enum RootTab {
    case ledger
    case stats
}

struct RootTabView: View {
    @Bindable var viewModel: LedgerViewModel

    @Environment(\.colorScheme) private var systemColorScheme
    @State private var selectedTab: RootTab = .ledger
    @State private var showEditor = false
    @State private var editingTransaction: TransactionRecord?
    @State private var detailTransaction: TransactionRecord?
    @State private var showSearch = false
    @State private var showSettings = false
    @State private var showSceneManagement = false
    @State private var showCategoryManagement = false
    @State private var categoryMgmtType: TransactionType = .expense
    @State private var categoryMgmtInitialEdit: CategoryRecord? = nil

    var body: some View {
        let theme = viewModel.resolvedTheme(systemIsDark: systemColorScheme == .dark)

        ZStack(alignment: .bottom) {
            Group {
                switch selectedTab {
                case .ledger:
                    LedgerHomeView(
                        viewModel: viewModel,
                        onEditTransaction: { tx in
                            detailTransaction = tx
                        },
                        onLongPressDay: { day in
                            viewModel.selectDay(day)
                            editingTransaction = nil
                            showEditor = true
                        },
                        onOpenSettings: {
                            showSettings = true
                        },
                        onOpenSceneManagement: {
                            showSceneManagement = true
                        },
                        onOpenSearch: {
                            showSearch = true
                        }
                    )
                case .stats:
                    InsightsView(
                        viewModel: viewModel,
                        onEditTransaction: { tx in
                            detailTransaction = tx
                        },
                        onJumpToLedgerDate: { dateKey in
                            if let ym = DateHelper.yearMonth(from: dateKey) {
                                viewModel.jumpToMonth(year: ym.year, month: ym.month)
                                viewModel.selectedDateKey = dateKey
                            }
                            selectedTab = .ledger
                        }
                    )
                }
            }

            bottomNavigationBar(theme: theme)
        }
        .environment(\.appTheme, theme)
        .preferredColorScheme(theme.isDark ? .dark : .light)
        .sheet(isPresented: $showEditor) {
            let initial = viewModel.initialSceneForEditor(
                existing: editingTransaction,
                targetDateKey: viewModel.selectedDateKey
            )
            TransactionEditorView(
                existingTransaction: editingTransaction,
                initialDateKey: viewModel.selectedDateKey,
                categories: viewModel.allCategories,
                activeScenes: viewModel.activeScenes,
                allScenesById: viewModel.scenesById,
                initialSceneId: initial.sceneId,
                initialSceneIsAutoApplied: initial.isAutoApplied,
                todayDateKey: viewModel.todayDateKey,
                hapticsEnabled: viewModel.hapticsEnabled,
                accounts: viewModel.allAccounts,
                initialAccountId: viewModel.defaultAccount?.id ?? AccountRecord.defaultMainId,
                onCreateScene: { name in
                    try viewModel.createScene(name: name)
                },
                onOpenSceneManagement: {
                    showSceneManagement = true
                },
                onOpenCategoryManagement: { type, cat in
                    categoryMgmtType = type
                    categoryMgmtInitialEdit = cat
                    showCategoryManagement = true
                },
                onSave: { type, amountCents, categoryId, sceneId, date, remark, accountId, toAccountId in
                    viewModel.saveTransaction(
                        existingId: editingTransaction?.id,
                        type: type,
                        amountCents: amountCents,
                        categoryId: categoryId,
                        sceneId: sceneId,
                        date: date,
                        remark: remark,
                        accountId: accountId,
                        toAccountId: toAccountId
                    )
                },
                onDelete: editingTransaction == nil ? nil : { id in
                    viewModel.deleteTransaction(id: id)
                }
            )
        }
        .sheet(isPresented: $showSettings) {
            SettingsAndImportView(viewModel: viewModel)
        }
        .sheet(item: $detailTransaction) { tx in
            TransactionDetailSheet(
                transaction: tx,
                categoryName: tx.type == .transfer ? "转账" : viewModel.categoryName(for: tx.categoryId),
                accountName: viewModel.accountName(for: tx.accountId, isPrivate: tx.isPrivate),
                toAccountName: tx.toAccountId.map { viewModel.accountName(for: $0, isPrivate: tx.isPrivate) },
                sceneName: viewModel.sceneName(for: tx.sceneId),
                onEdit: {
                    editingTransaction = tx
                    showEditor = true
                },
                onDelete: {
                    viewModel.deleteTransaction(id: tx.id)
                }
            )
        }
        .fullScreenCover(isPresented: $showSearch) {
            SearchView(viewModel: viewModel) { tx in
                editingTransaction = tx
                showEditor = true
            }
            .environment(\.appTheme, theme)
            .preferredColorScheme(theme.isDark ? .dark : .light)
        }
        .sheet(isPresented: $showSceneManagement) {
            NavigationStack {
                SceneManagementView(viewModel: viewModel)
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("完成") { showSceneManagement = false }
                                .foregroundStyle(DesignTokens.Colors.accent)
                        }
                    }
            }
        }
        .sheet(isPresented: $showCategoryManagement) {
            NavigationStack {
                CategoryManagementView(
                    viewModel: viewModel,
                    selectedType: categoryMgmtType,
                    initialEditCategory: categoryMgmtInitialEdit
                )
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("完成") { showCategoryManagement = false }
                            .foregroundStyle(DesignTokens.Colors.accent)
                    }
                }
            }
        }
    }

    private func bottomNavigationBar(theme: AppThemePalette) -> some View {
        VStack(spacing: 0) {
            Rectangle()
                .fill(theme.divider.opacity(0.6))
                .frame(height: 0.5)

            HStack {
                Button {
                    selectedTab = .ledger
                } label: {
                    VStack(spacing: 3) {
                        Image(systemName: "book")
                            .font(.system(size: 18, weight: selectedTab == .ledger ? .medium : .regular))
                        Text("账本")
                            .font(.system(size: 11, weight: selectedTab == .ledger ? .medium : .regular))
                    }
                    .foregroundStyle(selectedTab == .ledger ? theme.accent : theme.secondaryText)
                    .frame(maxWidth: .infinity)
                }

                Button {
                    editingTransaction = nil
                    showEditor = true
                } label: {
                    Image(systemName: "plus")
                        .font(.system(size: 22, weight: .medium))
                        .foregroundStyle(theme.onAccent)
                        .frame(width: 54, height: 54)
                        .background(theme.accent)
                        .clipShape(Circle())
                }
                .offset(y: -8)
                .accessibilityLabel("记一笔")

                Button {
                    viewModel.enterInsightsTab()
                    selectedTab = .stats
                } label: {
                    VStack(spacing: 3) {
                        Image(systemName: "chart.pie")
                            .font(.system(size: 18, weight: selectedTab == .stats ? .medium : .regular))
                        Text("统计")
                            .font(.system(size: 11, weight: selectedTab == .stats ? .medium : .regular))
                    }
                    .foregroundStyle(selectedTab == .stats ? theme.accent : theme.secondaryText)
                    .frame(maxWidth: .infinity)
                }
            }
            .padding(.horizontal, DesignTokens.Spacing.lg)
            .padding(.top, 6)
            .padding(.bottom, 6)
            .background(theme.background.opacity(0.96))
        }
    }
}
