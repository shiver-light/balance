import SwiftUI

struct CategoryManagementView: View {
    @Environment(\.appTheme) private var theme
    @Bindable var viewModel: LedgerViewModel
    @State var selectedType: TransactionType = .expense
    @State var initialEditCategory: CategoryRecord? = nil

    @State private var showCreateSheet = false
    @State private var editingCategory: CategoryRecord?
    @State private var editMode: EditMode = .inactive
    @State private var errorMessage: String?

    var body: some View {
        List {
            Section {
                Picker("分类类型", selection: $selectedType) {
                    Text("支出分类").tag(TransactionType.expense)
                    Text("收入分类").tag(TransactionType.income)
                }
                .pickerStyle(.segmented)
                .listRowBackground(Color.clear)
                .listRowInsets(EdgeInsets(top: 6, leading: 0, bottom: 6, trailing: 0))
            }

            if let errorMessage {
                Section {
                    Text(errorMessage)
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.expense)
                }
            }

            Section {
                let active = viewModel.activeCategories(for: selectedType)
                ForEach(active) { cat in
                    let isFallback = cat.id == DefaultCategories.otherExpenseId || cat.id == DefaultCategories.otherIncomeId
                    HStack(spacing: DesignTokens.Spacing.md) {
                        CategoryIconView(iconKey: cat.icon, size: 16, color: theme.primaryText)
                        Text(cat.name)
                            .font(DesignTokens.Typography.body)
                            .foregroundStyle(theme.primaryText)
                        Spacer()
                        if isFallback {
                            Text("默认兜底")
                                .font(DesignTokens.Typography.caption)
                                .foregroundStyle(theme.secondaryText)
                        }
                    }
                    .contentShape(Rectangle())
                    .onTapGesture {
                        editingCategory = cat
                    }
                    .swipeActions(edge: .trailing, allowsFullSwipe: false) {
                        if !isFallback {
                            Button("归档") {
                                do {
                                    try viewModel.archiveCategory(id: cat.id)
                                    errorMessage = nil
                                } catch {
                                    errorMessage = error.localizedDescription
                                }
                            }
                            .tint(theme.secondaryText)
                        }
                        Button("编辑") {
                            editingCategory = cat
                        }
                        .tint(theme.accent)
                    }
                }
                .onMove { source, destination in
                    viewModel.moveActiveCategories(type: selectedType, from: source, to: destination)
                }
            } header: {
                HStack {
                    Text("分类列表（点击编辑，左滑归档）")
                        .textCase(nil)
                    Spacer()
                    if viewModel.activeCategories(for: selectedType).count > 1 {
                        Button(editMode == .active ? "完成" : "排序") {
                            editMode = (editMode == .active) ? .inactive : .active
                        }
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.accent)
                    }
                }
            }

            let archived = viewModel.archivedCategories(for: selectedType)
            if !archived.isEmpty {
                Section("已归档分类") {
                    ForEach(archived) { cat in
                        HStack(spacing: DesignTokens.Spacing.md) {
                            CategoryIconView(iconKey: cat.icon, size: 16, color: theme.secondaryText)
                            Text(cat.name)
                                .font(DesignTokens.Typography.body)
                                .foregroundStyle(theme.secondaryText)
                            Spacer()
                            Button("恢复") {
                                try? viewModel.restoreCategory(id: cat.id)
                            }
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.accent)
                        }
                    }
                }
            }
        }
        .environment(\.editMode, $editMode)
        .scrollContentBackground(.hidden)
        .background(theme.background)
        .navigationTitle("分类管理")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button {
                    showCreateSheet = true
                } label: {
                    Image(systemName: "plus")
                        .foregroundStyle(theme.accent)
                }
                .accessibilityLabel("新增分类")
            }
        }
        .onAppear {
            if let initialEditCategory {
                editingCategory = initialEditCategory
                self.initialEditCategory = nil
            }
        }
        .sheet(isPresented: $showCreateSheet) {
            CategoryEditorSheet(
                existing: nil,
                type: selectedType,
                onSave: { name, icon in
                    _ = try viewModel.createCategory(name: name, type: selectedType, icon: icon)
                },
                onRestoreArchived: { archived in
                    try? viewModel.restoreCategory(id: archived.id)
                }
            )
            .presentationDetents([.medium, .large])
        }
        .sheet(item: $editingCategory) { cat in
            CategoryEditorSheet(
                existing: cat,
                type: cat.type,
                onSave: { name, icon in
                    try viewModel.updateCategory(id: cat.id, name: name, icon: icon)
                },
                onRestoreArchived: { archived in
                    try? viewModel.restoreCategory(id: archived.id)
                }
            )
            .presentationDetents([.medium, .large])
        }
    }
}

struct CategoryEditorSheet: View {
    @Environment(\.appTheme) private var theme
    let existing: CategoryRecord?
    let type: TransactionType
    let onSave: (String, String) throws -> Void
    let onRestoreArchived: (CategoryRecord) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var name: String
    @State private var selectedIcon: String
    @State private var errorMsg: String?
    @State private var duplicateArchivedCandidate: CategoryRecord?

    init(
        existing: CategoryRecord?,
        type: TransactionType,
        onSave: @escaping (String, String) throws -> Void,
        onRestoreArchived: @escaping (CategoryRecord) -> Void
    ) {
        self.existing = existing
        self.type = type
        self.onSave = onSave
        self.onRestoreArchived = onRestoreArchived
        _name = State(initialValue: existing?.name ?? "")
        _selectedIcon = State(initialValue: existing?.icon ?? "other")
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: DesignTokens.Spacing.lg) {
                    VStack(alignment: .leading, spacing: DesignTokens.Spacing.xs) {
                        Text("分类名称")
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.secondaryText)
                        TextField("例如：早餐、宠物、订阅", text: $name)
                            .font(DesignTokens.Typography.body)
                            .padding(DesignTokens.Spacing.md)
                            .background(theme.surface)
                            .overlay(
                                RoundedRectangle(cornerRadius: DesignTokens.Radius.sm)
                                    .stroke(theme.divider, lineWidth: 0.75)
                            )
                    }

                    VStack(alignment: .leading, spacing: DesignTokens.Spacing.sm) {
                        Text("图标选择")
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.secondaryText)

                        let cols = Array(repeating: GridItem(.flexible(), spacing: 8), count: 5)
                        LazyVGrid(columns: cols, spacing: 8) {
                            ForEach(CategoryIconView.allCategoryIconKeys, id: \.self) { key in
                                let isSelected = selectedIcon == key
                                CategoryIconView(
                                    iconKey: key,
                                    size: 18,
                                    color: isSelected ? theme.accent : theme.primaryText
                                )
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .background(isSelected ? theme.selection : theme.surface)
                                .overlay(
                                    RoundedRectangle(cornerRadius: DesignTokens.Radius.sm)
                                        .stroke(isSelected ? theme.accent : theme.divider, lineWidth: 0.75)
                                )
                                .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.sm))
                                .onTapGesture {
                                    selectedIcon = key
                                }
                            }
                        }
                    }

                    if let errorMsg {
                        Text(errorMsg)
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.expense)
                    }
                }
                .padding(DesignTokens.Spacing.lg)
            }
            .background(theme.background)
            .navigationTitle(existing == nil ? "新增\(type.displayName)分类" : "编辑分类")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }
                        .foregroundStyle(theme.secondaryText)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        do {
                            try onSave(name, selectedIcon)
                            dismiss()
                        } catch CategoryValidationError.duplicateArchivedName(let archived) {
                            duplicateArchivedCandidate = archived
                        } catch {
                            errorMsg = error.localizedDescription
                        }
                    }
                    .fontWeight(.semibold)
                    .foregroundStyle(theme.accent)
                }
            }
            .alert("发现同名已归档分类", isPresented: Binding(
                get: { duplicateArchivedCandidate != nil },
                set: { if !$0 { duplicateArchivedCandidate = nil } }
            )) {
                Button("取消", role: .cancel) { duplicateArchivedCandidate = nil }
                Button("恢复该分类") {
                    if let candidate = duplicateArchivedCandidate {
                        onRestoreArchived(candidate)
                        dismiss()
                    }
                }
            } message: {
                Text("「\(duplicateArchivedCandidate?.name ?? "")」曾被归档，是否直接恢复？")
            }
        }
    }
}
