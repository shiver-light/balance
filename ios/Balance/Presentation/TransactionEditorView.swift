import SwiftUI
import UIKit

struct TransactionEditorView: View {
    @Environment(\.appTheme) private var theme
    let existingTransaction: TransactionRecord?
    let initialDateKey: String
    let categories: [CategoryRecord]
    let activeScenes: [LedgerScene]
    let allScenesById: [String: LedgerScene]
    let initialSceneId: String?
    let initialSceneIsAutoApplied: Bool
    let todayDateKey: String
    var hapticsEnabled: Bool = true
    var accounts: [AccountRecord] = []
    var initialAccountId: String = AccountRecord.defaultMainId
    let onCreateScene: (String) throws -> LedgerScene
    let onOpenSceneManagement: () -> Void
    let onOpenCategoryManagement: (TransactionType, CategoryRecord?) -> Void
    let onSave: (TransactionType, Int64, String, String?, Date, String?, String, String?) -> Void
    let onDelete: ((String) -> Void)?

    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    @State private var selectedType: TransactionType
    @State private var expressionEngine: AmountExpressionEngine
    @State private var selectedCategoryId: String?
    @State private var selectedSceneId: String?
    @State private var isAutoAppliedScene: Bool
    @State private var selectedDate: Date
    @State private var remark: String
    @State private var selectedAccountId: String
    @State private var selectedToAccountId: String

    @State private var isEditingRemark = false
    @FocusState private var isRemarkFocused: Bool
    @State private var showDatePicker = false
    @State private var showAccountPicker = false
    @State private var showDeleteConfirm = false
    @State private var showDiscardConfirm = false
    @State private var showQuickCreateScene = false
    @State private var quickSceneName = ""
    @State private var errorMessage: String?
    @State private var continuousFeedback: String?
    @State private var isSubmitting = false
    @State private var categoryPageIndex = 0

    init(
        existingTransaction: TransactionRecord?,
        initialDateKey: String,
        categories: [CategoryRecord],
        activeScenes: [LedgerScene],
        allScenesById: [String: LedgerScene],
        initialSceneId: String?,
        initialSceneIsAutoApplied: Bool,
        todayDateKey: String,
        hapticsEnabled: Bool = true,
        accounts: [AccountRecord] = [],
        initialAccountId: String = AccountRecord.defaultMainId,
        onCreateScene: @escaping (String) throws -> LedgerScene,
        onOpenSceneManagement: @escaping () -> Void,
        onOpenCategoryManagement: @escaping (TransactionType, CategoryRecord?) -> Void,
        onSave: @escaping (TransactionType, Int64, String, String?, Date, String?, String, String?) -> Void,
        onDelete: ((String) -> Void)?
    ) {
        self.existingTransaction = existingTransaction
        self.initialDateKey = initialDateKey
        self.categories = categories
        self.activeScenes = activeScenes
        self.allScenesById = allScenesById
        self.initialSceneId = initialSceneId
        self.initialSceneIsAutoApplied = initialSceneIsAutoApplied
        self.todayDateKey = todayDateKey
        self.hapticsEnabled = hapticsEnabled
        self.accounts = accounts
        self.initialAccountId = initialAccountId
        self.onCreateScene = onCreateScene
        self.onOpenSceneManagement = onOpenSceneManagement
        self.onOpenCategoryManagement = onOpenCategoryManagement
        self.onSave = onSave
        self.onDelete = onDelete

        let initType = existingTransaction?.type ?? .expense
        _selectedType = State(initialValue: initType)
        _expressionEngine = State(initialValue: AmountExpressionEngine(initialCents: existingTransaction?.amount))
        _selectedCategoryId = State(initialValue: existingTransaction?.categoryId)
        _selectedSceneId = State(initialValue: initialSceneId)
        _isAutoAppliedScene = State(initialValue: initialSceneIsAutoApplied)
        let defaultOccurred: Date = {
            if let existing = existingTransaction { return existing.date }
            if initialDateKey == todayDateKey { return Date() }
            return DateHelper.date(fromDateKey: initialDateKey)
        }()
        _selectedDate = State(initialValue: defaultOccurred)
        _remark = State(initialValue: existingTransaction?.remark ?? "")
        let activeAccs = accounts.filter { !$0.archived }
        let startAcc = existingTransaction?.accountId ?? (activeAccs.contains(where: { $0.id == initialAccountId }) ? initialAccountId : (activeAccs.first?.id ?? AccountRecord.defaultMainId))
        let startTo = existingTransaction?.toAccountId ?? (activeAccs.first(where: { $0.id != startAcc })?.id ?? "")
        _selectedAccountId = State(initialValue: startAcc)
        _selectedToAccountId = State(initialValue: startTo)
    }

    private var isEditMode: Bool { existingTransaction != nil }
    private var isOrdinaryType: Bool { selectedType == .expense || selectedType == .income }
    private var activeAccountsList: [AccountRecord] { accounts.filter { !$0.archived } }

    private var displayedCategories: [CategoryRecord] {
        var list = categories
            .filter { !$0.archived && $0.type == selectedType }
            .sorted { $0.sortOrder < $1.sortOrder }
        if let existingId = existingTransaction?.categoryId,
           !list.contains(where: { $0.id == existingId }),
           let archivedCat = categories.first(where: { $0.id == existingId }) {
            list.append(archivedCat)
        }
        return list
    }

    private var categoryPages: [[CategoryRecord]] {
        let cats = displayedCategories
        guard !cats.isEmpty else { return [[]] }
        var pages: [[CategoryRecord]] = []
        var idx = 0
        while idx < cats.count {
            let end = min(idx + 8, cats.count)
            pages.append(Array(cats[idx..<end]))
            idx = end
        }
        return pages
    }

    private var displayedScenes: [LedgerScene] {
        var list = activeScenes
        if let existingId = existingTransaction?.sceneId,
           !list.contains(where: { $0.id == existingId }),
           let archivedScene = allScenesById[existingId] {
            list.append(archivedScene)
        }
        return list
    }

    private var hasUnsavedChanges: Bool {
        let trimmedRemark = remark.trimmingCharacters(in: .whitespacesAndNewlines)
        if let tx = existingTransaction {
            let currentCents = expressionEngine.evaluate().validCents ?? -1
            return selectedType != tx.type ||
                currentCents != tx.amount ||
                selectedCategoryId != tx.categoryId ||
                selectedSceneId != tx.sceneId ||
                DateHelper.dateKey(from: selectedDate) != tx.dateKey ||
                trimmedRemark != (tx.remark ?? "")
        } else {
            return !expressionEngine.isEmpty || !trimmedRemark.isEmpty
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            topBar

            ScrollView(showsIndicators: false) {
                VStack(spacing: DesignTokens.Spacing.md) {
                    typeSwitchBar
                    amountDisplaySection
                    if selectedType == .transfer {
                        transferAccountSection
                    } else {
                        categoryPagedGrid
                    }
                    sceneSelectorSection
                    remarkAndDateRow
                    timeAndAccountBar

                    if let errorMessage {
                        Text(errorMessage)
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.expense)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }

                    if let continuousFeedback {
                        Text(continuousFeedback)
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.income)
                            .frame(maxWidth: .infinity, alignment: .center)
                    }

                    if let tx = existingTransaction, onDelete != nil {
                        Button(role: .destructive) {
                            showDeleteConfirm = true
                        } label: {
                            Text("删除这笔记录")
                                .font(DesignTokens.Typography.caption)
                                .foregroundStyle(theme.expense)
                                .padding(.vertical, 6)
                        }
                        .confirmationDialog("确认删除这笔账单？", isPresented: $showDeleteConfirm, titleVisibility: .visible) {
                            Button("删除", role: .destructive) {
                                onDelete?(tx.id)
                                dismiss()
                            }
                            Button("取消", role: .cancel) {}
                        }
                    }
                }
                .padding(.horizontal, DesignTokens.Spacing.lg)
                .padding(.bottom, DesignTokens.Spacing.sm)
            }

            if !isEditingRemark {
                customNumericKeypad
            }
        }
        .background(theme.background.ignoresSafeArea())
        .interactiveDismissDisabled(hasUnsavedChanges)
        .sheet(isPresented: $showAccountPicker) {
            NavigationStack {
                List {
                    ForEach(activeAccountsList) { acc in
                        Button {
                            selectedAccountId = acc.id
                            if selectedToAccountId == acc.id {
                                selectedToAccountId = activeAccountsList.first(where: { $0.id != acc.id })?.id ?? ""
                            }
                            showAccountPicker = false
                        } label: {
                            HStack {
                                CategoryIconView(iconKey: acc.icon, size: 16, color: theme.primaryText)
                                Text(acc.name)
                                    .foregroundStyle(theme.primaryText)
                                Spacer()
                                if acc.id == selectedAccountId {
                                    Image(systemName: "checkmark")
                                        .foregroundStyle(theme.accent)
                                }
                            }
                        }
                        .listRowBackground(theme.surface)
                    }
                }
                .scrollContentBackground(.hidden)
                .background(theme.background)
                .navigationTitle("选择账户")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("取消") { showAccountPicker = false }
                    }
                }
            }
            .presentationDetents([.medium])
        }
        .sheet(isPresented: $showDatePicker) {
            DatePickerSheet(
                selectedDate: $selectedDate,
                onDone: { newDate in
                    if !isEditMode {
                        let newKey = DateHelper.dateKey(from: newDate)
                        if newKey != todayDateKey && isAutoAppliedScene {
                            selectedSceneId = nil
                            isAutoAppliedScene = false
                        }
                    }
                    showDatePicker = false
                }
            )
            .presentationDetents([.medium])
        }
        .alert("添加场景", isPresented: $showQuickCreateScene) {
            TextField("例如：校内、假期、实习", text: $quickSceneName)
            Button("取消", role: .cancel) {}
            Button("创建") {
                do {
                    let created = try onCreateScene(quickSceneName)
                    selectedSceneId = created.id
                    isAutoAppliedScene = false
                    errorMessage = nil
                } catch {
                    errorMessage = error.localizedDescription
                }
            }
        }
        .alert("放弃这笔记录？", isPresented: $showDiscardConfirm) {
            Button("继续编辑", role: .cancel) {}
            Button("放弃", role: .destructive) { dismiss() }
        }
    }

    private var topBar: some View {
        VStack(spacing: 6) {
            Capsule()
                .fill(theme.divider)
                .frame(width: 36, height: 4)
                .padding(.top, 8)

            HStack {
                Button {
                    attemptClose()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 15, weight: .medium))
                        .foregroundStyle(theme.secondaryText)
                        .frame(width: 32, height: 32)
                }
                .accessibilityLabel("关闭")

                Spacer()

                Text(isEditMode ? "编辑记录" : "记一笔")
                    .font(DesignTokens.Typography.sectionTitle)
                    .foregroundStyle(theme.primaryText)

                Spacer()

                if !isEditMode {
                    Button {
                        submit(continuous: true)
                    } label: {
                        Text("记下一笔")
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.accent)
                    }
                    .accessibilityLabel("保存并继续记下一笔")
                } else {
                    Color.clear.frame(width: 32, height: 32)
                }
            }
            .padding(.horizontal, DesignTokens.Spacing.md)
        }
    }

    @ViewBuilder
    private var typeSwitchBar: some View {
        if isOrdinaryType || selectedType == .transfer {
            let types: [TransactionType] = activeAccountsList.count >= 2
                ? [.expense, .income, .transfer]
                : [.expense, .income]
            HStack(spacing: 0) {
                ForEach(types, id: \.self) { type in
                    let active = selectedType == type
                    Button {
                        selectedType = type
                        if let catId = selectedCategoryId,
                           !displayedCategories.contains(where: { $0.id == catId }) {
                            selectedCategoryId = nil
                        }
                        categoryPageIndex = 0
                    } label: {
                        Text(type.displayName)
                            .font(.system(size: 14, weight: active ? .semibold : .regular))
                            .foregroundStyle(active ? theme.accent : theme.secondaryText)
                            .frame(width: 72, height: 30)
                            .background(active ? theme.selection : Color.clear)
                            .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.sm))
                    }
                }
            }
            .padding(3)
            .background(theme.surface)
            .overlay(
                RoundedRectangle(cornerRadius: DesignTokens.Radius.sm)
                    .stroke(theme.divider, lineWidth: 0.75)
            )
        } else {
            Text(selectedType.displayName)
                .font(DesignTokens.Typography.caption)
                .foregroundStyle(theme.secondaryText)
                .padding(.horizontal, 10)
                .padding(.vertical, 4)
                .overlay(
                    RoundedRectangle(cornerRadius: DesignTokens.Radius.sm)
                        .stroke(theme.divider, lineWidth: 0.75)
                )
        }
    }

    private var amountDisplaySection: some View {
        VStack(alignment: .trailing, spacing: 2) {
            if expressionEngine.hasOperator {
                Text(expressionEngine.expressionDisplayText)
                    .font(DesignTokens.Typography.captionAmount)
                    .foregroundStyle(theme.secondaryText)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
            }

            HStack(alignment: .firstTextBaseline, spacing: 4) {
                Spacer()
                Text("¥")
                    .font(.system(size: 24, weight: .medium))
                    .foregroundStyle(theme.secondaryText)
                Text(expressionEngine.formattedDisplayAmount)
                    .font(.system(size: 42, weight: .semibold).monospacedDigit())
                    .foregroundStyle(theme.primaryText)
                    .lineLimit(1)
                    .minimumScaleFactor(0.5)
            }
        }
        .padding(.vertical, DesignTokens.Spacing.xs)
    }

    private var categoryPagedGrid: some View {
        VStack(spacing: 6) {
            HStack {
                Text("分类")
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.secondaryText)
                Spacer()
                Button("管理") {
                    dismiss()
                    onOpenCategoryManagement(selectedType, nil)
                }
                .font(DesignTokens.Typography.caption)
                .foregroundStyle(theme.accent)
            }

            TabView(selection: $categoryPageIndex) {
                ForEach(Array(categoryPages.enumerated()), id: \.offset) { pageIdx, pageCats in
                    let cols = Array(repeating: GridItem(.flexible(), spacing: 8), count: 4)
                    LazyVGrid(columns: cols, spacing: 8) {
                        ForEach(pageCats) { cat in
                            let isSelected = selectedCategoryId == cat.id
                            VStack(spacing: 4) {
                                CategoryIconView(
                                    iconKey: cat.icon,
                                    size: 18,
                                    color: isSelected ? theme.accent : theme.primaryText
                                )
                                Text(cat.name)
                                    .font(.system(size: 12, weight: isSelected ? .medium : .regular))
                                    .foregroundStyle(isSelected ? theme.accent : theme.primaryText)
                                    .lineLimit(1)
                                    .truncationMode(.tail)
                            }
                            .frame(maxWidth: .infinity)
                            .frame(height: 54)
                            .background(isSelected ? theme.selection : theme.surface)
                            .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.sm))
                            .contentShape(Rectangle())
                            .onLongPressGesture(minimumDuration: 0.45) {
                                if hapticsEnabled {
                                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                                }
                                dismiss()
                                onOpenCategoryManagement(selectedType, cat)
                            }
                            .onTapGesture {
                                if reduceMotion {
                                    selectedCategoryId = isSelected ? nil : cat.id
                                } else {
                                    withAnimation(.easeInOut(duration: 0.12)) {
                                        selectedCategoryId = isSelected ? nil : cat.id
                                    }
                                }
                            }
                        }
                    }
                    .tag(pageIdx)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
            .frame(height: displayedCategories.count > 4 ? 118 : 58)

            if categoryPages.count > 1 {
                HStack(spacing: 5) {
                    ForEach(0..<categoryPages.count, id: \.self) { idx in
                        Circle()
                            .fill(idx == categoryPageIndex ? theme.accent : theme.divider)
                            .frame(width: 5, height: 5)
                    }
                }
            }
        }
    }

    @ViewBuilder
    private var sceneSelectorSection: some View {
        if displayedScenes.isEmpty {
            HStack {
                Text("场景")
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.secondaryText)
                Spacer()
                Button("添加场景") {
                    quickSceneName = ""
                    errorMessage = nil
                    showQuickCreateScene = true
                }
                .font(DesignTokens.Typography.caption)
                .foregroundStyle(theme.accent)
            }
        } else {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: DesignTokens.Spacing.lg) {
                    Text("场景")
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.secondaryText)

                    sceneTabButton(title: "无", isSelected: selectedSceneId == nil) {
                        selectedSceneId = nil
                        isAutoAppliedScene = false
                    }

                    ForEach(displayedScenes) { scene in
                        let isSelected = selectedSceneId == scene.id
                        sceneTabButton(
                            title: scene.archived ? "\(scene.name)(已归档)" : scene.name,
                            isSelected: isSelected
                        ) {
                            selectedSceneId = isSelected ? nil : scene.id
                            isAutoAppliedScene = false
                        }
                        .onLongPressGesture(minimumDuration: 0.45) {
                            dismiss()
                            onOpenSceneManagement()
                        }
                    }

                    Button {
                        quickSceneName = ""
                        errorMessage = nil
                        showQuickCreateScene = true
                    } label: {
                        Image(systemName: "plus")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(theme.secondaryText)
                            .padding(.vertical, 4)
                    }
                    .accessibilityLabel("快速新建场景")
                }
            }
        }
    }

    private func sceneTabButton(title: String, isSelected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 2) {
                Text(title)
                    .font(.system(size: 13, weight: isSelected ? .medium : .regular))
                    .foregroundStyle(isSelected ? theme.accent : theme.secondaryText)
                    .lineLimit(1)
                Rectangle()
                    .fill(isSelected ? theme.accent : Color.clear)
                    .frame(height: 1.5)
            }
        }
    }

    private var remarkAndDateRow: some View {
        HStack(spacing: DesignTokens.Spacing.md) {
            if isEditingRemark {
                HStack(spacing: 6) {
                    Image(systemName: "pencil")
                        .font(.system(size: 13))
                        .foregroundStyle(theme.secondaryText)
                    TextField("添加备注", text: $remark)
                        .font(DesignTokens.Typography.body)
                        .focused($isRemarkFocused)
                        .submitLabel(.done)
                        .onSubmit {
                            isRemarkFocused = false
                            isEditingRemark = false
                        }
                    Button("完成") {
                        isRemarkFocused = false
                        isEditingRemark = false
                    }
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.accent)
                }
            } else {
                Button {
                    isEditingRemark = true
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) {
                        isRemarkFocused = true
                    }
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "pencil")
                            .font(.system(size: 13))
                            .foregroundStyle(theme.secondaryText)
                        Text(remark.isEmpty ? "添加备注" : remark)
                            .font(DesignTokens.Typography.body)
                            .foregroundStyle(remark.isEmpty ? theme.secondaryText : theme.primaryText)
                            .lineLimit(1)
                            .truncationMode(.tail)
                    }
                }
            }

            Spacer()

            Button {
                isRemarkFocused = false
                isEditingRemark = false
                showDatePicker = true
            } label: {
                HStack(spacing: 4) {
                    Image(systemName: "calendar")
                        .font(.system(size: 13))
                        .foregroundStyle(theme.accent)
                    Text(DateHelper.formatEditorDateLabel(
                        dateKey: DateHelper.dateKey(from: selectedDate),
                        todayKey: todayDateKey
                    ))
                    .font(DesignTokens.Typography.captionAmount)
                    .foregroundStyle(theme.primaryText)
                }
                .padding(.horizontal, 8)
                .padding(.vertical, 5)
                .background(theme.surface)
                .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.sm))
            }
        }
        .padding(.vertical, 4)
    }

    private var transferAccountSection: some View {
        VStack(spacing: DesignTokens.Spacing.sm) {
            HStack {
                Text("转出账户")
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.secondaryText)
                Spacer()
                Picker("转出账户", selection: $selectedAccountId) {
                    ForEach(activeAccountsList) { acc in
                        Text(acc.name).tag(acc.id)
                    }
                }
                .tint(theme.primaryText)
            }
            .padding(.horizontal, DesignTokens.Spacing.md)
            .padding(.vertical, DesignTokens.Spacing.sm)
            .background(theme.surface)
            .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.sm))

            HStack {
                Text("转入账户")
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.secondaryText)
                Spacer()
                Picker("转入账户", selection: $selectedToAccountId) {
                    ForEach(activeAccountsList.filter { $0.id != selectedAccountId }) { acc in
                        Text(acc.name).tag(acc.id)
                    }
                }
                .tint(theme.primaryText)
            }
            .padding(.horizontal, DesignTokens.Spacing.md)
            .padding(.vertical, DesignTokens.Spacing.sm)
            .background(theme.surface)
            .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.sm))
        }
    }

    private var timeAndAccountBar: some View {
        let accName = accounts.first(where: { $0.id == selectedAccountId })?.name ?? "日常账户"
        let timeBadge = DateHelper.formatEditorTimeBadge(
            date: selectedDate,
            dateKey: DateHelper.dateKey(from: selectedDate),
            todayKey: todayDateKey
        )
        return HStack(spacing: DesignTokens.Spacing.md) {
            Button {
                isRemarkFocused = false
                isEditingRemark = false
                showDatePicker = true
            } label: {
                HStack(spacing: 4) {
                    Image(systemName: "clock")
                        .font(.system(size: 12))
                        .foregroundStyle(theme.secondaryText)
                    Text(timeBadge)
                        .font(DesignTokens.Typography.captionAmount)
                        .foregroundStyle(theme.primaryText)
                }
            }

            Button {
                isRemarkFocused = false
                isEditingRemark = false
                showAccountPicker = true
            } label: {
                HStack(spacing: 4) {
                    Image(systemName: "creditcard")
                        .font(.system(size: 12))
                        .foregroundStyle(theme.secondaryText)
                    Text(accName)
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.primaryText)
                        .lineLimit(1)
                }
            }
            Spacer()
        }
        .padding(.vertical, 2)
    }

    private var customNumericKeypad: some View {
        let rows: [[KeypadButtonKind]] = [
            [.digit("1"), .digit("2"), .digit("3"), .backspace],
            [.digit("4"), .digit("5"), .digit("6"), .op("+")],
            [.digit("7"), .digit("8"), .digit("9"), .op("-")],
            [.decimal, .digit("0"), .doubleZero, .confirm]
        ]

        return VStack(spacing: 6) {
            ForEach(0..<rows.count, id: \.self) { r in
                HStack(spacing: 6) {
                    ForEach(rows[r], id: \.id) { key in
                        keypadButton(key)
                    }
                }
            }
        }
        .padding(.horizontal, DesignTokens.Spacing.md)
        .padding(.top, 8)
        .padding(.bottom, 12)
        .background(theme.background)
    }

    private func keypadButton(_ key: KeypadButtonKind) -> some View {
        let isConfirm = key == .confirm
        let bgColor: Color = isConfirm ? theme.accent : theme.keyboardKey
        let fgColor: Color = isConfirm ? theme.onAccent : theme.primaryText

        return ZStack {
            RoundedRectangle(cornerRadius: DesignTokens.Radius.sm)
                .fill(bgColor)

            switch key {
            case .digit(let ch):
                Text(String(ch))
                    .font(.system(size: 24, weight: .regular).monospacedDigit())
                    .foregroundStyle(fgColor)
            case .doubleZero:
                Text("00")
                    .font(.system(size: 22, weight: .regular).monospacedDigit())
                    .foregroundStyle(fgColor)
            case .decimal:
                Text(".")
                    .font(.system(size: 24, weight: .semibold))
                    .foregroundStyle(fgColor)
            case .op(let ch):
                Text(String(ch))
                    .font(.system(size: 24, weight: .medium))
                    .foregroundStyle(theme.secondaryText)
            case .backspace:
                Image(systemName: "delete.left")
                    .font(.system(size: 20, weight: .regular))
                    .foregroundStyle(theme.secondaryText)
            case .confirm:
                Image(systemName: "checkmark")
                    .font(.system(size: 22, weight: .semibold))
                    .foregroundStyle(fgColor)
            }
        }
        .frame(maxWidth: .infinity)
        .frame(height: 50)
        .contentShape(Rectangle())
        .onLongPressGesture(minimumDuration: 0.45) {
            handleKeypadLongPress(key)
        }
        .onTapGesture {
            handleKeypadTap(key)
        }
        .accessibilityLabel(key.accessibilityLabel)
    }

    private func handleKeypadTap(_ key: KeypadButtonKind) {
        errorMessage = nil
        continuousFeedback = nil
        switch key {
        case .digit(let ch):
            expressionEngine.appendDigit(ch)
        case .doubleZero:
            expressionEngine.appendDoubleZero()
        case .decimal:
            expressionEngine.appendDecimalPoint()
        case .op(let ch):
            expressionEngine.appendOperator(ch)
        case .backspace:
            expressionEngine.backspace()
        case .confirm:
            submit(continuous: false)
        }
    }

    private func handleKeypadLongPress(_ key: KeypadButtonKind) {
        switch key {
        case .backspace:
            if hapticsEnabled {
                UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            }
            expressionEngine.clear()
            errorMessage = nil
        case .confirm:
            if !isEditMode {
                submit(continuous: true)
            }
        default:
            break
        }
    }

    private func submit(continuous: Bool) {
        guard !isSubmitting else { return }
        switch expressionEngine.evaluate() {
        case .valid(let cents):
            if DateHelper.isFutureMinute(selectedDate) {
                errorMessage = "不可选择未来时间"
                return
            }
            if selectedType == .transfer && (selectedToAccountId.isEmpty || selectedToAccountId == selectedAccountId) {
                errorMessage = "请选择不同的转入账户"
                return
            }
            isSubmitting = true
            let catId = selectedCategoryId ?? DefaultCategories.fallbackCategoryId(for: selectedType)
            onSave(selectedType, cents, catId, selectedSceneId, selectedDate, remark, selectedAccountId, selectedType == .transfer ? selectedToAccountId : nil)
            if continuous && !isEditMode {
                if hapticsEnabled {
                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                }
                expressionEngine.clear()
                remark = ""
                selectedCategoryId = nil
                errorMessage = nil
                continuousFeedback = "已记录，可继续输入下一笔"
                isSubmitting = false
            } else {
                isSubmitting = false
                dismiss()
            }
        case .zero, .negative, .incompleteExpression, .overflow:
            errorMessage = expressionEngine.evaluate().errorMessage
        }
    }

    private func attemptClose() {
        if hasUnsavedChanges {
            showDiscardConfirm = true
        } else {
            dismiss()
        }
    }
}

private enum KeypadButtonKind: Equatable, Identifiable {
    case digit(Character)
    case doubleZero
    case decimal
    case op(Character)
    case backspace
    case confirm

    var id: String {
        switch self {
        case .digit(let c): return "d_\(c)"
        case .doubleZero: return "00"
        case .decimal: return "dot"
        case .op(let c): return "op_\(c)"
        case .backspace: return "del"
        case .confirm: return "ok"
        }
    }

    var accessibilityLabel: String {
        switch self {
        case .digit(let c): return String(c)
        case .doubleZero: return "00"
        case .decimal: return "小数点"
        case .op(let c): return c == "+" ? "加" : "减"
        case .backspace: return "退格"
        case .confirm: return "确认保存"
        }
    }
}

private struct DatePickerSheet: View {
    @Environment(\.appTheme) private var theme
    @Binding var selectedDate: Date
    let onDone: (Date) -> Void

    var body: some View {
        NavigationStack {
            VStack(spacing: DesignTokens.Spacing.md) {
                HStack(spacing: DesignTokens.Spacing.sm) {
                    quickTimeChip("现在") {
                        selectedDate = Date()
                    }
                    quickTimeChip("今天") {
                        selectedDate = keepTimeOnDayOffset(0)
                    }
                    quickTimeChip("昨天") {
                        selectedDate = keepTimeOnDayOffset(-1)
                    }
                    quickTimeChip("前天") {
                        selectedDate = keepTimeOnDayOffset(-2)
                    }
                }
                .padding(.horizontal)

                DatePicker("选择日期与时间", selection: $selectedDate, in: ...Date(), displayedComponents: [.date, .hourAndMinute])
                    .datePickerStyle(.graphical)
                    .tint(theme.accent)
                    .padding(.horizontal)
            }
            .navigationTitle("选择时间")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("确定") { onDone(min(selectedDate, Date())) }
                        .foregroundStyle(theme.accent)
                }
            }
        }
    }

    private func quickTimeChip(_ label: String, action: @escaping () -> Void) -> some View {
        Button(label, action: action)
            .font(DesignTokens.Typography.caption)
            .foregroundStyle(theme.primaryText)
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .background(theme.surface)
            .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.sm))
    }

    private func keepTimeOnDayOffset(_ offset: Int) -> Date {
        let cal = Calendar(identifier: .gregorian)
        let now = Date()
        let timeComps = cal.dateComponents([.hour, .minute], from: selectedDate)
        let baseDay = cal.date(byAdding: .day, value: offset, to: now) ?? now
        var dayComps = cal.dateComponents([.year, .month, .day], from: baseDay)
        dayComps.hour = timeComps.hour
        dayComps.minute = timeComps.minute
        let result = cal.date(from: dayComps) ?? now
        return min(result, now)
    }
}
