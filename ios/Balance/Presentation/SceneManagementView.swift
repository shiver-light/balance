import SwiftUI

struct SceneManagementView: View {
    @Environment(\.appTheme) private var theme
    @Bindable var viewModel: LedgerViewModel

    @State private var showCreateAlert = false
    @State private var newSceneName = ""
    @State private var renamingScene: LedgerScene?
    @State private var renameText = ""
    @State private var validationError: String?
    @State private var duplicateArchivedCandidate: LedgerScene?
    @State private var editMode: EditMode = .inactive

    var body: some View {
        List {
            if let validationError {
                Section {
                    Text(validationError)
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.expense)
                }
            }

            Section {
                if viewModel.activeScenes.isEmpty {
                    Text("暂无场景，点击右上角 ＋ 创建")
                        .font(DesignTokens.Typography.body)
                        .foregroundStyle(theme.secondaryText)
                        .padding(.vertical, 6)
                } else {
                    ForEach(viewModel.activeScenes) { scene in
                        let isCurrent = viewModel.activeSceneId == scene.id
                        HStack {
                            Text(scene.name)
                                .font(DesignTokens.Typography.body)
                                .foregroundStyle(theme.primaryText)
                                .lineLimit(1)

                            Spacer()

                            if isCurrent {
                                Text("当前")
                                    .font(DesignTokens.Typography.caption)
                                    .foregroundStyle(theme.accent)
                            }
                        }
                        .contentShape(Rectangle())
                        .onTapGesture {
                            if isCurrent {
                                viewModel.setActiveScene(nil)
                            } else {
                                viewModel.setActiveScene(scene.id)
                            }
                        }
                        .swipeActions(edge: .trailing, allowsFullSwipe: false) {
                            Button("归档") {
                                try? viewModel.archiveScene(id: scene.id)
                            }
                            .tint(theme.secondaryText)

                            Button("重命名") {
                                renamingScene = scene
                                renameText = scene.name
                                validationError = nil
                            }
                            .tint(theme.accent)
                        }
                        .contextMenu {
                            Button(isCurrent ? "取消当前场景" : "设为当前场景") {
                                viewModel.setActiveScene(isCurrent ? nil : scene.id)
                            }
                            Button("重命名") {
                                renamingScene = scene
                                renameText = scene.name
                                validationError = nil
                            }
                            Button("归档") {
                                try? viewModel.archiveScene(id: scene.id)
                            }
                        }
                    }
                    .onMove { source, destination in
                        viewModel.moveActiveScenes(from: source, to: destination)
                    }
                }
            } header: {
                HStack {
                    Text("场景列表（点击设为/取消当前，左滑重命名/归档）")
                        .textCase(nil)
                    Spacer()
                    if viewModel.activeScenes.count > 1 {
                        Button(editMode == .active ? "完成" : "排序") {
                            editMode = (editMode == .active) ? .inactive : .active
                        }
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.accent)
                    }
                }
            }

            Section {
                NavigationLink {
                    ArchivedScenesView(viewModel: viewModel)
                } label: {
                    HStack {
                        Text("已归档场景")
                            .foregroundStyle(theme.primaryText)
                        Spacer()
                        if !viewModel.archivedScenes.isEmpty {
                            Text("\(viewModel.archivedScenes.count)")
                                .font(DesignTokens.Typography.captionAmount)
                                .foregroundStyle(theme.secondaryText)
                        }
                    }
                }

                NavigationLink {
                    BatchSceneAssignmentView(viewModel: viewModel)
                } label: {
                    Text("批量设置账单场景")
                        .foregroundStyle(theme.primaryText)
                }
            }
        }
        .environment(\.editMode, $editMode)
        .scrollContentBackground(.hidden)
        .background(theme.background)
        .navigationTitle("场景管理")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button {
                    newSceneName = ""
                    validationError = nil
                    showCreateAlert = true
                } label: {
                    Image(systemName: "plus")
                        .foregroundStyle(theme.accent)
                }
                .accessibilityLabel("新建场景")
            }
        }
        .alert("新建场景", isPresented: $showCreateAlert) {
            TextField("例如：校内、假期、实习", text: $newSceneName)
            Button("取消", role: .cancel) {}
            Button("创建") {
                do {
                    _ = try viewModel.createScene(name: newSceneName)
                    validationError = nil
                } catch SceneValidationError.duplicateArchivedName(let archived) {
                    duplicateArchivedCandidate = archived
                } catch {
                    validationError = error.localizedDescription
                }
            }
        }
        .alert("重命名场景", isPresented: Binding(
            get: { renamingScene != nil },
            set: { if !$0 { renamingScene = nil } }
        )) {
            TextField("场景名称", text: $renameText)
            Button("取消", role: .cancel) { renamingScene = nil }
            Button("保存") {
                guard let target = renamingScene else { return }
                do {
                    try viewModel.renameScene(id: target.id, newName: renameText)
                    validationError = nil
                } catch SceneValidationError.duplicateArchivedName(let archived) {
                    duplicateArchivedCandidate = archived
                } catch {
                    validationError = error.localizedDescription
                }
                renamingScene = nil
            }
        }
        .alert("发现同名已归档场景", isPresented: Binding(
            get: { duplicateArchivedCandidate != nil },
            set: { if !$0 { duplicateArchivedCandidate = nil } }
        )) {
            Button("取消", role: .cancel) { duplicateArchivedCandidate = nil }
            Button("恢复该场景") {
                if let candidate = duplicateArchivedCandidate {
                    try? viewModel.restoreScene(id: candidate.id)
                }
                duplicateArchivedCandidate = nil
                validationError = nil
            }
        } message: {
            Text("「\(duplicateArchivedCandidate?.name ?? "")」曾被归档，是否直接恢复？")
        }
    }
}

struct ArchivedScenesView: View {
    @Environment(\.appTheme) private var theme
    @Bindable var viewModel: LedgerViewModel

    var body: some View {
        List {
            if viewModel.archivedScenes.isEmpty {
                Text("暂无已归档场景")
                    .font(DesignTokens.Typography.body)
                    .foregroundStyle(theme.secondaryText)
            } else {
                ForEach(viewModel.archivedScenes) { scene in
                    HStack {
                        Text(scene.name)
                            .font(DesignTokens.Typography.body)
                            .foregroundStyle(theme.primaryText)
                        Spacer()
                        Button("恢复") {
                            try? viewModel.restoreScene(id: scene.id)
                        }
                        .font(DesignTokens.Typography.caption)
                        .foregroundStyle(theme.accent)
                    }
                }
            }
        }
        .scrollContentBackground(.hidden)
        .background(theme.background)
        .navigationTitle("已归档场景")
        .navigationBarTitleDisplayMode(.inline)
    }
}

struct BatchSceneAssignmentView: View {
    @Environment(\.appTheme) private var theme
    @Bindable var viewModel: LedgerViewModel
    @Environment(\.dismiss) private var dismiss

    @State private var startDate: Date = DateHelper.date(fromDateKey: DateHelper.monthKey(
        year: Calendar.current.component(.year, from: Date()),
        month: Calendar.current.component(.month, from: Date())
    ) + "-01")
    @State private var endDate: Date = Date()
    @State private var targetSceneId: String?
    @State private var clearExistingScene = false
    @State private var onlyUnassigned = true
    @State private var preview = BatchScenePreview(totalMatchingCount: 0, overwriteCount: 0)
    @State private var showConfirmAlert = false
    @State private var resultMessage: String?

    private var startKey: String { DateHelper.dateKey(from: min(startDate, endDate)) }
    private var endKey: String { DateHelper.dateKey(from: max(startDate, endDate)) }

    private var effectiveTargetId: String? {
        clearExistingScene ? nil : targetSceneId
    }

    private var targetDisplayName: String {
        if clearExistingScene { return "清除已有场景" }
        if let targetSceneId, let scene = viewModel.scenesById[targetSceneId] {
            return scene.name
        }
        return "请选择场景"
    }

    private var canExecute: Bool {
        guard preview.totalMatchingCount > 0 else { return false }
        return clearExistingScene || targetSceneId != nil
    }

    var body: some View {
        List {
            Section("日期范围（含起止当天）") {
                DatePicker("开始日期", selection: $startDate, displayedComponents: .date)
                DatePicker("结束日期", selection: $endDate, displayedComponents: .date)
            }

            Section("目标场景") {
                Toggle("清除已有场景", isOn: $clearExistingScene)
                    .tint(theme.accent)
                    .onChange(of: clearExistingScene) { _, isClearing in
                        if isClearing {
                            onlyUnassigned = false
                        }
                        refreshPreview()
                    }

                if !clearExistingScene {
                    if viewModel.activeScenes.isEmpty {
                        Text("请先创建至少一个可用场景")
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.secondaryText)
                    } else {
                        Picker("归属场景", selection: $targetSceneId) {
                            Text("请选择").tag(nil as String?)
                            ForEach(viewModel.activeScenes) { scene in
                                Text(scene.name).tag(scene.id as String?)
                            }
                        }
                    }

                    Toggle("仅处理未设置场景的账单", isOn: $onlyUnassigned)
                        .tint(theme.accent)
                }
            }

            Section("影响预览") {
                HStack {
                    Text("日期范围")
                    Spacer()
                    Text("\(startKey.replacingOccurrences(of: "-", with: ".")) — \(endKey.replacingOccurrences(of: "-", with: "."))")
                        .font(DesignTokens.Typography.captionAmount)
                        .foregroundStyle(theme.secondaryText)
                }
                HStack {
                    Text("目标操作")
                    Spacer()
                    Text(targetDisplayName)
                        .foregroundStyle(theme.primaryText)
                }
                HStack {
                    Text("待更新账单")
                    Spacer()
                    Text("\(preview.totalMatchingCount) 笔")
                        .font(DesignTokens.Typography.bodyAmount)
                        .foregroundStyle(preview.totalMatchingCount > 0 ? theme.accent : theme.secondaryText)
                }
                if !onlyUnassigned || clearExistingScene {
                    HStack {
                        Text("其中将覆盖/清除已有场景")
                        Spacer()
                        Text("\(preview.overwriteCount) 笔")
                            .font(DesignTokens.Typography.bodyAmount)
                            .foregroundStyle(preview.overwriteCount > 0 ? theme.expense : theme.secondaryText)
                    }
                }
            }

            if let resultMessage {
                Section {
                    Text(resultMessage)
                        .font(DesignTokens.Typography.body)
                        .foregroundStyle(theme.income)
                }
            }

            Section {
                Button {
                    if preview.overwriteCount > 0 || clearExistingScene {
                        showConfirmAlert = true
                    } else {
                        executeBatchUpdate()
                    }
                } label: {
                    Text("执行批量更新")
                        .fontWeight(.semibold)
                        .frame(maxWidth: .infinity, alignment: .center)
                        .foregroundStyle(canExecute ? theme.accent : theme.secondaryText)
                }
                .disabled(!canExecute)
            }
        }
        .scrollContentBackground(.hidden)
        .background(theme.background)
        .navigationTitle("批量设置账单场景")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            if targetSceneId == nil {
                targetSceneId = viewModel.activeSceneId ?? viewModel.activeScenes.first?.id
            }
            refreshPreview()
        }
        .onChange(of: startDate) { _, _ in refreshPreview() }
        .onChange(of: endDate) { _, _ in refreshPreview() }
        .onChange(of: onlyUnassigned) { _, _ in refreshPreview() }
        .alert("确认批量更新", isPresented: $showConfirmAlert) {
            Button("取消", role: .cancel) {}
            Button("确认更新", role: clearExistingScene ? .destructive : .none) {
                executeBatchUpdate()
            }
        } message: {
            if clearExistingScene {
                Text("将清除所选日期范围内 \(preview.overwriteCount) 笔账单的场景关联，是否继续？")
            } else {
                Text("共有 \(preview.overwriteCount) 笔账单已有场景，将被覆盖为「\(targetDisplayName)」，是否继续？")
            }
        }
    }

    private func refreshPreview() {
        preview = (try? viewModel.previewBatchSceneUpdate(
            startDateKey: startKey,
            endDateKey: endKey,
            onlyUnassigned: onlyUnassigned
        )) ?? BatchScenePreview(totalMatchingCount: 0, overwriteCount: 0)
    }

    private func executeBatchUpdate() {
        do {
            let count = try viewModel.batchUpdateScene(
                startDateKey: startKey,
                endDateKey: endKey,
                targetSceneId: effectiveTargetId,
                onlyUnassigned: onlyUnassigned
            )
            resultMessage = "已更新 \(count) 笔账单的场景。"
            refreshPreview()
        } catch {
            resultMessage = "批量更新失败，已回滚：\(error.localizedDescription)"
        }
    }
}
