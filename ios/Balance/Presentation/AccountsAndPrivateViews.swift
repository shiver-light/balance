import SwiftUI

struct AccountsView: View {
    @Environment(\.appTheme) private var theme
    @Environment(\.dismiss) private var dismiss
    @Bindable var viewModel: LedgerViewModel
    let onOpenPrivateSpace: () -> Void
    let onOpenTransfer: () -> Void

    @State private var showEditor = false
    @State private var editingAccount: AccountRecord?
    @State private var selectedAccount: AccountRecord?
    @State private var showArchived = false
    @State private var errorMessage: String?

    var body: some View {
        NavigationStack {
            List {
                Section {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("净资产")
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.secondaryText)
                        Text(AmountParser.formatFixedTwoDecimals(cents: viewModel.totalAssetsCents, includeSign: viewModel.totalAssetsCents < 0, includeCurrencySymbol: true))
                            .font(DesignTokens.Typography.heroAmount)
                            .foregroundStyle(theme.primaryText)
                    }
                    .padding(.vertical, 6)
                    .listRowBackground(theme.surface)
                }

                Section("常用账户") {
                    ForEach(viewModel.activeAccounts) { acc in
                        let summary = viewModel.accountSummary(for: acc)
                        Button {
                            selectedAccount = acc
                        } label: {
                            HStack(spacing: DesignTokens.Spacing.md) {
                                CategoryIconView(iconKey: acc.icon, size: 18, color: theme.primaryText)
                                VStack(alignment: .leading, spacing: 2) {
                                    HStack(spacing: 6) {
                                        Text(acc.name)
                                            .font(DesignTokens.Typography.body)
                                            .foregroundStyle(theme.primaryText)
                                        if acc.isDefault {
                                            Text("默认")
                                                .font(.system(size: 10, weight: .medium))
                                                .foregroundStyle(theme.accent)
                                                .padding(.horizontal, 5)
                                                .padding(.vertical, 1)
                                                .background(theme.selection)
                                                .clipShape(RoundedRectangle(cornerRadius: 4))
                                        }
                                    }
                                    Text("收入 \(AmountParser.formatCompact(cents: summary.incomeCents)) · 支出 \(AmountParser.formatCompact(cents: summary.expenseCents))")
                                        .font(DesignTokens.Typography.caption)
                                        .foregroundStyle(theme.secondaryText)
                                }
                                Spacer()
                                Text(AmountParser.formatCompact(cents: summary.balanceCents, includeCurrencySymbol: true))
                                    .font(DesignTokens.Typography.bodyAmount)
                                    .foregroundStyle(summary.balanceCents < 0 ? theme.expense : theme.primaryText)
                            }
                        }
                        .swipeActions(edge: .trailing) {
                            Button("编辑") {
                                editingAccount = acc
                                showEditor = true
                            }
                            .tint(theme.accent)
                            Button("归档") {
                                do {
                                    try viewModel.setAccountArchived(id: acc.id, archived: true)
                                } catch {
                                    errorMessage = error.localizedDescription
                                }
                            }
                            .tint(theme.secondaryText)
                        }
                        .listRowBackground(theme.surface)
                    }
                }

                let archived = viewModel.allAccounts.filter(\.archived)
                if !archived.isEmpty {
                    Section {
                        DisclosureGroup("已归档账户 (\(archived.count))", isExpanded: $showArchived) {
                            ForEach(archived) { acc in
                                HStack {
                                    Text(acc.name)
                                        .font(DesignTokens.Typography.body)
                                        .foregroundStyle(theme.secondaryText)
                                    Spacer()
                                    Button("恢复") {
                                        try? viewModel.setAccountArchived(id: acc.id, archived: false)
                                    }
                                    .font(DesignTokens.Typography.caption)
                                    .foregroundStyle(theme.accent)
                                }
                            }
                        }
                        .listRowBackground(theme.surface)
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
                ToolbarItem(placement: .principal) {
                    Text("账户")
                        .font(DesignTokens.Typography.sectionTitle)
                        .foregroundStyle(theme.primaryText)
                        .onLongPressGesture(minimumDuration: 2.0) {
                            onOpenPrivateSpace()
                        }
                }
                ToolbarItem(placement: .primaryAction) {
                    HStack(spacing: 12) {
                        if viewModel.activeAccounts.count >= 2 {
                            Button("转账") { onOpenTransfer() }
                                .font(DesignTokens.Typography.body)
                        }
                        Button {
                            editingAccount = nil
                            showEditor = true
                        } label: {
                            Image(systemName: "plus")
                        }
                    }
                }
            }
            .sheet(isPresented: $showEditor) {
                AccountEditorSheet(
                    existing: editingAccount,
                    onSave: { name, kind, initialCents, isDefault in
                        if let existing = editingAccount {
                            try viewModel.updateAccount(id: existing.id, name: name, kind: kind, icon: kind.defaultIcon, initialBalanceCents: initialCents, isDefault: isDefault)
                        } else {
                            _ = try viewModel.createAccount(name: name, kind: kind, icon: kind.defaultIcon, initialBalanceCents: initialCents, isDefault: isDefault)
                        }
                    }
                )
            }
            .sheet(item: $selectedAccount) { acc in
                AccountDetailSheet(account: acc, viewModel: viewModel)
            }
            .alert("提示", isPresented: Binding(get: { errorMessage != nil }, set: { if !$0 { errorMessage = nil } })) {
                Button("确定", role: .cancel) {}
            } message: {
                Text(errorMessage ?? "")
            }
        }
    }
}

struct AccountEditorSheet: View {
    @Environment(\.appTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    let existing: AccountRecord?
    let onSave: (String, AccountKind, Int64, Bool) throws -> Void

    @State private var name: String
    @State private var kind: AccountKind
    @State private var balanceText: String
    @State private var isDefault: Bool
    @State private var errorMessage: String?

    init(existing: AccountRecord?, onSave: @escaping (String, AccountKind, Int64, Bool) throws -> Void) {
        self.existing = existing
        self.onSave = onSave
        _name = State(initialValue: existing?.name ?? "")
        _kind = State(initialValue: existing?.kind ?? .wechat)
        _balanceText = State(initialValue: existing.map { AmountParser.formatCompact(cents: $0.initialBalanceCents).replacingOccurrences(of: ",", with: "") } ?? "0")
        _isDefault = State(initialValue: existing?.isDefault ?? false)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("基本信息") {
                    TextField("账户名称（如 微信零钱）", text: $name)
                    Picker("账户类型", selection: $kind) {
                        ForEach(AccountKind.allCases) { k in
                            Text(k.displayName).tag(k)
                        }
                    }
                    TextField("初始余额（元）", text: $balanceText)
                        .keyboardType(.decimalPad)
                    Toggle("设为默认账户", isOn: $isDefault)
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .foregroundStyle(theme.primaryText)
            .tint(theme.accent)
            .navigationTitle(existing == nil ? "新建账户" : "编辑账户")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        let trimmedBalance = balanceText.trimmingCharacters(in: .whitespacesAndNewlines)
                        let cents: Int64
                        if trimmedBalance.isEmpty {
                            cents = 0
                        } else if let parsed = try? AmountParser.parseCents(fromDecimalString: trimmedBalance.replacingOccurrences(of: "-", with: "")) {
                            cents = trimmedBalance.hasPrefix("-") ? -parsed : parsed
                        } else {
                            errorMessage = "请输入有效的初始余额"
                            return
                        }
                        do {
                            try onSave(name, kind, cents, isDefault)
                            dismiss()
                        } catch {
                            errorMessage = error.localizedDescription
                        }
                    }
                }
            }
            .alert("无法保存", isPresented: Binding(get: { errorMessage != nil }, set: { if !$0 { errorMessage = nil } })) {
                Button("确定", role: .cancel) {}
            } message: {
                Text(errorMessage ?? "")
            }
        }
    }
}

struct AccountDetailSheet: View {
    @Environment(\.appTheme) private var theme
    @Environment(\.dismiss) private var dismiss
    let account: AccountRecord
    @Bindable var viewModel: LedgerViewModel

    var body: some View {
        let summary = viewModel.accountSummary(for: account)
        let source = account.isPrivate ? viewModel.privateTransactions : viewModel.allTransactions
        let txs = AccountCalculator.transactions(for: account.id, isPrivate: account.isPrivate, from: source)
            .sorted { $0.date > $1.date }

        NavigationStack {
            List {
                Section {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("当前余额")
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.secondaryText)
                        Text(AmountParser.formatFixedTwoDecimals(cents: summary.balanceCents, includeSign: summary.balanceCents < 0, includeCurrencySymbol: true))
                            .font(DesignTokens.Typography.heroAmount)
                            .foregroundStyle(theme.primaryText)
                        HStack(spacing: 16) {
                            Text("收入 \(AmountParser.formatCompact(cents: summary.incomeCents, includeCurrencySymbol: true))")
                                .font(DesignTokens.Typography.caption)
                                .foregroundStyle(theme.income)
                            Text("支出 \(AmountParser.formatCompact(cents: summary.expenseCents, includeCurrencySymbol: true))")
                                .font(DesignTokens.Typography.caption)
                                .foregroundStyle(theme.expense)
                        }
                    }
                    .padding(.vertical, 6)
                    .listRowBackground(theme.surface)
                }

                Section("历史流水 (\(txs.count))") {
                    if txs.isEmpty {
                        Text("暂无记录")
                            .font(DesignTokens.Typography.body)
                            .foregroundStyle(theme.secondaryText)
                            .listRowBackground(theme.surface)
                    } else {
                        ForEach(txs) { tx in
                            TransactionRowView(
                                transaction: tx,
                                categoryName: tx.type == .transfer ? "转账" : viewModel.categoryName(for: tx.categoryId),
                                categoryIcon: tx.type == .transfer ? "transfer" : viewModel.categoryIcon(for: tx.categoryId),
                                sceneName: viewModel.sceneName(for: tx.sceneId),
                                timeText: DateHelper.formatTime(tx.date, timeZoneId: tx.occurredTimeZoneId),
                                accountName: viewModel.accountName(for: tx.accountId, isPrivate: tx.isPrivate)
                            )
                            .listRowBackground(theme.surface)
                        }
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationTitle(account.name)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
            }
        }
    }
}

struct TransactionDetailSheet: View {
    @Environment(\.appTheme) private var theme
    @Environment(\.dismiss) private var dismiss

    let transaction: TransactionRecord
    let categoryName: String
    let accountName: String
    let toAccountName: String?
    let sceneName: String?
    let onEdit: () -> Void
    let onDelete: () -> Void

    private var timeTitle: String {
        switch transaction.type {
        case .income: return "收入时间"
        case .transfer: return "转账时间"
        default: return "消费时间"
        }
    }

    var body: some View {
        NavigationStack {
            List {
                Section {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(transaction.type == .transfer ? "转账" : categoryName)
                            .font(DesignTokens.Typography.sectionTitle)
                            .foregroundStyle(theme.secondaryText)
                        Text(AmountParser.formatFixedTwoDecimals(
                            cents: transaction.type == .expense ? -transaction.amount : transaction.amount,
                            includeSign: transaction.type != .transfer,
                            includeCurrencySymbol: true
                        ))
                        .font(DesignTokens.Typography.heroAmount)
                        .foregroundStyle(
                            transaction.type == .income ? theme.income :
                                (transaction.type == .expense ? theme.expense : theme.primaryText)
                        )
                    }
                    .padding(.vertical, 6)
                    .listRowBackground(theme.surface)
                }

                Section {
                    detailRow("支付账户", value: toAccountName.map { "\(accountName) → \($0)" } ?? accountName)
                    detailRow(timeTitle, value: DateHelper.formatFullDateTime(transaction.occurredAt, timeZoneId: transaction.occurredTimeZoneId))
                    detailRow("记录时间", value: transaction.createdAt.map { DateHelper.formatFullDateTime($0) } ?? "未知")
                    if transaction.isEdited {
                        detailRow("最后修改时间", value: DateHelper.formatFullDateTime(transaction.updatedAt))
                    }
                    if let sceneName, !sceneName.isEmpty {
                        detailRow("场景", value: sceneName)
                    }
                    if let remark = transaction.remark, !remark.isEmpty {
                        detailRow("备注", value: remark)
                    }
                }
                .listRowBackground(theme.surface)

                Section {
                    Button("编辑账单") {
                        dismiss()
                        onEdit()
                    }
                    .foregroundStyle(theme.accent)
                    Button("删除账单", role: .destructive) {
                        dismiss()
                        onDelete()
                    }
                }
                .listRowBackground(theme.surface)
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationTitle("账单详情")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("关闭") { dismiss() }
                }
            }
        }
    }

    private func detailRow(_ title: String, value: String) -> some View {
        HStack {
            Text(title)
                .font(DesignTokens.Typography.body)
                .foregroundStyle(theme.secondaryText)
            Spacer()
            Text(value)
                .font(DesignTokens.Typography.bodyAmount)
                .foregroundStyle(theme.primaryText)
                .multilineTextAlignment(.trailing)
        }
    }
}

struct PrivateSpaceView: View {
    @Environment(\.appTheme) private var theme
    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var scenePhase
    @Bindable var viewModel: LedgerViewModel

    @State private var passcodeInput = ""
    @State private var confirmPasscodeInput = ""
    @State private var authError: String?
    @State private var searchQuery = ""
    @State private var showAddTx = false
    @State private var showAddAccount = false
    @State private var editingTx: TransactionRecord?

    var body: some View {
        NavigationStack {
            ZStack {
                theme.background.ignoresSafeArea()

                if !viewModel.isPrivateUnlocked {
                    lockView
                } else {
                    unlockedView
                }

                if viewModel.isPrivateUnlocked && scenePhase != .active {
                    Rectangle()
                        .fill(.ultraThinMaterial)
                        .overlay(
                            Text("私密空间已保护")
                                .font(DesignTokens.Typography.sectionTitle)
                                .foregroundStyle(theme.primaryText)
                        )
                        .ignoresSafeArea()
                }
            }
            .navigationTitle("私密空间")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("退出") {
                        viewModel.lockPrivateSpace()
                        dismiss()
                    }
                }
                if viewModel.isPrivateUnlocked {
                    ToolbarItem(placement: .primaryAction) {
                        HStack(spacing: 12) {
                            Button("锁定") {
                                viewModel.lockPrivateSpace()
                            }
                            Button {
                                editingTx = nil
                                showAddTx = true
                            } label: {
                                Image(systemName: "plus")
                            }
                        }
                    }
                }
            }
            .onDisappear {
                viewModel.lockPrivateSpace()
            }
            .onChange(of: scenePhase) { _, next in
                if next == .background && viewModel.isPrivateUnlocked {
                    viewModel.lockPrivateSpace()
                }
            }
            .sheet(isPresented: $showAddAccount) {
                AccountEditorSheet(existing: nil) { name, kind, initialCents, isDefault in
                    try viewModel.createPrivateAccount(name: name, kind: kind, icon: kind.defaultIcon, initialBalanceCents: initialCents, isDefault: isDefault)
                }
            }
            .sheet(isPresented: $showAddTx) {
                PrivateTransactionEditorSheet(
                    existing: editingTx,
                    viewModel: viewModel
                )
            }
        }
    }

    private var lockView: some View {
        VStack(spacing: DesignTokens.Spacing.lg) {
            Spacer()
            Image(systemName: "lock.shield")
                .font(.system(size: 36, weight: .light))
                .foregroundStyle(theme.accent)

            Text(viewModel.hasPrivatePasscode ? "解锁私密空间" : "设置私密空间密码")
                .font(DesignTokens.Typography.sectionTitle)
                .foregroundStyle(theme.primaryText)

            SecureField("输入至少 4 位密码", text: $passcodeInput)
                .textFieldStyle(.roundedBorder)
                .padding(.horizontal, 40)

            if !viewModel.hasPrivatePasscode {
                SecureField("再次确认密码", text: $confirmPasscodeInput)
                    .textFieldStyle(.roundedBorder)
                    .padding(.horizontal, 40)
            }

            if let authError {
                Text(authError)
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.expense)
            }

            Button(viewModel.hasPrivatePasscode ? "解锁" : "确认设置并进入") {
                authError = nil
                if viewModel.hasPrivatePasscode {
                    if (try? viewModel.unlockPrivateSpace(passcode: passcodeInput)) == true {
                        passcodeInput = ""
                    } else {
                        authError = "密码错误"
                    }
                } else {
                    guard passcodeInput.count >= 4 else {
                        authError = "密码至少需要 4 位"
                        return
                    }
                    guard passcodeInput == confirmPasscodeInput else {
                        authError = "两次密码不一致"
                        return
                    }
                    do {
                        try viewModel.setupPrivatePasscode(passcodeInput)
                        passcodeInput = ""
                        confirmPasscodeInput = ""
                    } catch {
                        authError = error.localizedDescription
                    }
                }
            }
            .buttonStyle(.borderedProminent)
            .tint(theme.accent)

            if viewModel.hasPrivatePasscode && viewModel.privateBiometricsEnabled && viewModel.privateVaultStore.canUseBiometrics() {
                Button("使用生物识别解锁") {
                    Task {
                        _ = await viewModel.unlockPrivateSpaceWithBiometrics()
                    }
                }
                .font(DesignTokens.Typography.body)
                .foregroundStyle(theme.accent)
            }
            Spacer()
        }
    }

    private var unlockedView: some View {
        let totalAssets = AccountCalculator.totalAssetsCents(accounts: viewModel.privateAccounts, transactions: viewModel.privateTransactions)
        let exp = viewModel.privateTransactions.filter { $0.type == .expense }.reduce(Int64(0)) { $0 + $1.amount }
        let inc = viewModel.privateTransactions.filter { $0.type == .income }.reduce(Int64(0)) { $0 + $1.amount }
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let filteredTx = q.isEmpty ? viewModel.privateTransactions : viewModel.privateTransactions.filter {
            ($0.remark?.lowercased().contains(q) == true) ||
            viewModel.categoryName(for: $0.categoryId).lowercased().contains(q) ||
            viewModel.accountName(for: $0.accountId, isPrivate: true).lowercased().contains(q)
        }

        return List {
            Section {
                VStack(alignment: .leading, spacing: 6) {
                    Text("私密净资产")
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.secondaryText)
                    Text(AmountParser.formatFixedTwoDecimals(cents: totalAssets, includeSign: totalAssets < 0, includeCurrencySymbol: true))
                        .font(DesignTokens.Typography.heroAmount)
                        .foregroundStyle(theme.primaryText)
                    HStack(spacing: 16) {
                        Text("收入 \(AmountParser.formatCompact(cents: inc, includeCurrencySymbol: true))")
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.income)
                        Text("支出 \(AmountParser.formatCompact(cents: exp, includeCurrencySymbol: true))")
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.expense)
                    }
                }
                .padding(.vertical, 4)
                .listRowBackground(theme.surface)
            }

            Section {
                HStack {
                    Text("私密账户 (\(viewModel.activePrivateAccounts.count))")
                        .font(DesignTokens.Typography.sectionTitle)
                    Spacer()
                    Button("新建") { showAddAccount = true }
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.accent)
                }
                .listRowBackground(theme.surface)

                ForEach(viewModel.activePrivateAccounts) { acc in
                    let sum = viewModel.accountSummary(for: acc)
                    HStack {
                        CategoryIconView(iconKey: acc.icon, size: 16, color: theme.primaryText)
                        Text(acc.name).font(DesignTokens.Typography.body)
                        Spacer()
                        Text(AmountParser.formatCompact(cents: sum.balanceCents, includeCurrencySymbol: true))
                            .font(DesignTokens.Typography.bodyAmount)
                    }
                    .listRowBackground(theme.surface)
                }
            }

            Section("私密安全设置") {
                Toggle("生物识别解锁", isOn: Binding(
                    get: { viewModel.privateBiometricsEnabled },
                    set: { viewModel.privateBiometricsEnabled = $0 }
                ))
                Toggle("隐藏「私密空间」设置入口", isOn: Binding(
                    get: { viewModel.hidePrivateEntry },
                    set: { viewModel.hidePrivateEntry = $0 }
                ))
            }
            .listRowBackground(theme.surface)

            Section("私密流水 (\(filteredTx.count))") {
                TextField("搜索私密账单备注/分类/账户", text: $searchQuery)
                    .listRowBackground(theme.surface)

                ForEach(filteredTx) { tx in
                    TransactionRowView(
                        transaction: tx,
                        categoryName: tx.type == .transfer ? "转账" : viewModel.categoryName(for: tx.categoryId),
                        categoryIcon: tx.type == .transfer ? "transfer" : viewModel.categoryIcon(for: tx.categoryId),
                        sceneName: nil,
                        timeText: DateHelper.formatTime(tx.date, timeZoneId: tx.occurredTimeZoneId),
                        accountName: viewModel.accountName(for: tx.accountId, isPrivate: true)
                    )
                    .contentShape(Rectangle())
                    .onTapGesture {
                        editingTx = tx
                        showAddTx = true
                    }
                    .swipeActions {
                        Button("删除", role: .destructive) {
                            try? viewModel.deletePrivateTransaction(id: tx.id)
                        }
                    }
                    .listRowBackground(theme.surface)
                }
            }
        }
        .scrollContentBackground(.hidden)
        .background(theme.background)
    }
}

private struct PrivateTransactionEditorSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.appTheme) private var theme
    let existing: TransactionRecord?
    @Bindable var viewModel: LedgerViewModel

    @State private var type: TransactionType = .expense
    @State private var amountText: String = ""
    @State private var categoryId: String = "cat_expense_other"
    @State private var accountId: String = AccountRecord.defaultPrivateId
    @State private var toAccountId: String = ""
    @State private var occurredAt: Date = Date()
    @State private var remark: String = ""
    @State private var errorMsg: String?

    var body: some View {
        NavigationStack {
            Form {
                Picker("类型", selection: $type) {
                    Text("支出").tag(TransactionType.expense)
                    Text("收入").tag(TransactionType.income)
                    if viewModel.activePrivateAccounts.count >= 2 {
                        Text("转账").tag(TransactionType.transfer)
                    }
                }
                .pickerStyle(.segmented)

                TextField("金额（元）", text: $amountText)
                    .keyboardType(.decimalPad)

                Picker(type == .transfer ? "转出账户" : "账户", selection: $accountId) {
                    ForEach(viewModel.activePrivateAccounts) { acc in
                        Text(acc.name).tag(acc.id)
                    }
                }

                if type == .transfer {
                    Picker("转入账户", selection: $toAccountId) {
                        ForEach(viewModel.activePrivateAccounts.filter { $0.id != accountId }) { acc in
                            Text(acc.name).tag(acc.id)
                        }
                    }
                } else {
                    Picker("分类", selection: $categoryId) {
                        ForEach(viewModel.allCategories.filter { !$0.archived && $0.type == type }) { cat in
                            Text(cat.name).tag(cat.id)
                        }
                    }
                }

                DatePicker("交易时间", selection: $occurredAt, in: ...Date(), displayedComponents: [.date, .hourAndMinute])
                TextField("备注（可选）", text: $remark)

                if let errorMsg {
                    Text(errorMsg).foregroundStyle(theme.destructive)
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .foregroundStyle(theme.primaryText)
            .tint(theme.accent)
            .navigationTitle(existing == nil ? "私密记账" : "编辑私密账单")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("取消") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        guard let cents = try? AmountParser.parseCents(fromDecimalString: amountText), cents > 0 else {
                            errorMsg = "请输入有效金额"
                            return
                        }
                        guard !DateHelper.isFutureMinute(occurredAt) else {
                            errorMsg = "不可选择未来时间"
                            return
                        }
                        try? viewModel.savePrivateTransaction(
                            existingId: existing?.id,
                            type: type,
                            amountCents: cents,
                            categoryId: categoryId,
                            sceneId: nil,
                            date: occurredAt,
                            remark: remark,
                            accountId: accountId,
                            toAccountId: type == .transfer ? toAccountId : nil
                        )
                        dismiss()
                    }
                }
            }
            .onAppear {
                if let existing {
                    type = existing.type
                    amountText = AmountParser.formatCompact(cents: existing.amount).replacingOccurrences(of: ",", with: "")
                    categoryId = existing.categoryId
                    accountId = existing.accountId
                    toAccountId = existing.toAccountId ?? ""
                    occurredAt = existing.occurredAt
                    remark = existing.remark ?? ""
                } else {
                    accountId = viewModel.defaultPrivateAccount?.id ?? AccountRecord.defaultPrivateId
                    toAccountId = viewModel.activePrivateAccounts.first(where: { $0.id != accountId })?.id ?? ""
                }
            }
        }
    }
}
