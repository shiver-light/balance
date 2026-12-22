import SwiftUI
import UniformTypeIdentifiers

struct SettingsAndImportView: View {
    @Bindable var viewModel: LedgerViewModel
    @Environment(\.dismiss) private var dismiss
    @Environment(\.appTheme) private var theme
    @Environment(\.colorScheme) private var systemColorScheme

    @State private var showFileImporter = false
    @State private var previewResult: ImportPreviewResult?
    @State private var importError: String?
    @State private var statusMessage: String?
    @State private var showActiveScenePicker = false
    @State private var showAccounts = false
    @State private var showPrivateSpace = false

    private var appVersionText: String {
        let ver = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0"
        let build = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "1"
        return "v\(ver) (\(build))"
    }

    private var themeSummaryText: String {
        let active = viewModel.resolvedTheme(systemIsDark: systemColorScheme == .dark)
        switch viewModel.themeMode {
        case .followSystem:
            return "跟随系统 · \(active.id.displayName)"
        case .manual:
            return active.id.displayName
        }
    }

    var body: some View {
        NavigationStack {
            List {
                // Header
                Section {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("设置")
                            .font(DesignTokens.Typography.brandTitle)
                            .foregroundStyle(theme.primaryText)
                        Text("P R E F E R E N C E S")
                            .font(DesignTokens.Typography.brandSubtitle)
                            .tracking(3)
                            .foregroundStyle(theme.secondaryText)
                    }
                    .padding(.vertical, 4)
                    .listRowBackground(Color.clear)
                    .listRowSeparator(.hidden)
                }

                // 01 外观 APPEARANCE
                Section {
                    NavigationLink {
                        ThemePickerView(viewModel: viewModel)
                    } label: {
                        settingsNavRow(title: "主题", value: themeSummaryText)
                    }
                    .listRowBackground(theme.surface)

                    Toggle("显示农历", isOn: $viewModel.showLunarCalendar)
                        .tint(theme.accent)
                        .foregroundStyle(theme.primaryText)
                        .listRowBackground(theme.surface)

                    Picker("默认账本视图", selection: $viewModel.defaultLedgerView) {
                        ForEach(DefaultLedgerView.allCases) { item in
                            Text(item.displayName).tag(item)
                        }
                    }
                    .foregroundStyle(theme.primaryText)
                    .tint(theme.secondaryText)
                    .listRowBackground(theme.surface)
                } header: {
                    numberedSectionHeader(number: "01", cn: "外观", en: "APPEARANCE")
                }

                // 02 记账 BOOKKEEPING
                Section {
                    NavigationLink {
                        CategoryManagementView(viewModel: viewModel)
                    } label: {
                        settingsNavRow(
                            title: "分类管理",
                            value: "\(viewModel.activeCategories(for: .expense).count + viewModel.activeCategories(for: .income).count)"
                        )
                    }
                    .listRowBackground(theme.surface)

                    Button {
                        showAccounts = true
                    } label: {
                        settingsNavRow(
                            title: "账户管理",
                            value: "\(viewModel.activeAccounts.count)"
                        )
                    }
                    .listRowBackground(theme.surface)

                    if !viewModel.hidePrivateEntry {
                        Button {
                            showPrivateSpace = true
                        } label: {
                            settingsNavRow(
                                title: "私密空间",
                                value: ""
                            )
                        }
                        .listRowBackground(theme.surface)
                    }

                    NavigationLink {
                        SceneManagementView(viewModel: viewModel)
                    } label: {
                        settingsNavRow(
                            title: "场景管理",
                            value: viewModel.activeScenes.isEmpty ? "未创建" : "\(viewModel.activeScenes.count)"
                        )
                    }
                    .listRowBackground(theme.surface)

                    Button {
                        showActiveScenePicker = true
                    } label: {
                        settingsNavRow(
                            title: "当前场景",
                            value: viewModel.activeScene?.name ?? "不设置"
                        )
                    }
                    .listRowBackground(theme.surface)

                    Toggle("触觉反馈", isOn: $viewModel.hapticsEnabled)
                        .tint(theme.accent)
                        .foregroundStyle(theme.primaryText)
                        .listRowBackground(theme.surface)

                    Toggle("音效", isOn: $viewModel.soundEnabled)
                        .tint(theme.accent)
                        .foregroundStyle(theme.primaryText)
                        .listRowBackground(theme.surface)

                    Toggle("保存最近搜索", isOn: $viewModel.searchHistoryEnabled)
                        .tint(theme.accent)
                        .foregroundStyle(theme.primaryText)
                        .listRowBackground(theme.surface)
                } header: {
                    numberedSectionHeader(number: "02", cn: "记账", en: "BOOKKEEPING")
                }

                // 03 小票 RECEIPT
                Section {
                    Picker("默认纸张", selection: $viewModel.receiptPaperStyle) {
                        ForEach(ReceiptPaperStyle.allCases) { style in
                            Text(style.displayName).tag(style)
                        }
                    }
                    .foregroundStyle(theme.primaryText)
                    .tint(theme.secondaryText)
                    .listRowBackground(theme.surface)

                    Picker("默认隐私模式", selection: $viewModel.receiptPrivacyMode) {
                        ForEach(ReceiptPrivacyMode.allCases) { mode in
                            Text(mode.rawValue).tag(mode)
                        }
                    }
                    .foregroundStyle(theme.primaryText)
                    .tint(theme.secondaryText)
                    .listRowBackground(theme.surface)

                    Toggle("打印动效", isOn: $viewModel.receiptPrintAnimationEnabled)
                        .tint(theme.accent)
                        .foregroundStyle(theme.primaryText)
                        .listRowBackground(theme.surface)

                    Toggle("撕纸交互", isOn: $viewModel.receiptTearEnabled)
                        .tint(theme.accent)
                        .foregroundStyle(theme.primaryText)
                        .listRowBackground(theme.surface)
                } header: {
                    numberedSectionHeader(number: "03", cn: "小票", en: "RECEIPT")
                }

                // 04 数据 DATA
                Section {
                    NavigationLink {
                        DataManagementView(viewModel: viewModel)
                    } label: {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("数据管理")
                                    .foregroundStyle(theme.primaryText)
                                Text("完整备份、恢复、JSON/CSV 导出与完整性检查")
                                    .font(DesignTokens.Typography.caption)
                                    .foregroundStyle(theme.secondaryText)
                            }
                            Spacer()
                            Text("\(viewModel.allTransactions.count) 笔")
                                .font(DesignTokens.Typography.captionAmount)
                                .foregroundStyle(theme.secondaryText)
                        }
                    }
                    .listRowBackground(theme.surface)

                    Button {
                        importError = nil
                        statusMessage = nil
                        showFileImporter = true
                    } label: {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("导入账单")
                                    .foregroundStyle(theme.primaryText)
                                Text("支持 JSON / TXT（UTF-8 / BOM）、去重与预览")
                                    .font(DesignTokens.Typography.caption)
                                    .foregroundStyle(theme.secondaryText)
                            }
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(theme.tertiaryText)
                        }
                    }
                    .listRowBackground(theme.surface)
                } header: {
                    numberedSectionHeader(number: "04", cn: "数据", en: "DATA")
                }

                if let importError {
                    Section("导入提示") {
                        Text(importError)
                            .font(DesignTokens.Typography.body)
                            .foregroundStyle(theme.expense)
                            .listRowBackground(theme.surface)
                    }
                }

                if let statusMessage {
                    Section("导入结果") {
                        Text(statusMessage)
                            .font(DesignTokens.Typography.body)
                            .foregroundStyle(theme.income)
                            .listRowBackground(theme.surface)
                    }
                }

                if let preview = previewResult {
                    Section("导入预览") {
                        HStack {
                            Text("有效记录").foregroundStyle(theme.primaryText)
                            Spacer()
                            Text("\(preview.validCount) 笔")
                                .font(DesignTokens.Typography.bodyAmount)
                                .foregroundStyle(theme.income)
                        }
                        .listRowBackground(theme.surface)

                        HStack {
                            Text("重复跳过").foregroundStyle(theme.primaryText)
                            Spacer()
                            Text("\(preview.duplicateCount) 笔")
                                .font(DesignTokens.Typography.bodyAmount)
                                .foregroundStyle(theme.secondaryText)
                        }
                        .listRowBackground(theme.surface)

                        HStack {
                            Text("异常跳过").foregroundStyle(theme.primaryText)
                            Spacer()
                            Text("\(preview.errorCount) 笔")
                                .font(DesignTokens.Typography.bodyAmount)
                                .foregroundStyle(preview.errorCount > 0 ? theme.expense : theme.secondaryText)
                        }
                        .listRowBackground(theme.surface)

                        if preview.validCount > 0 {
                            Button {
                                confirmImport(preview)
                            } label: {
                                Text("确认导入 \(preview.validCount) 笔记录")
                                    .fontWeight(.semibold)
                                    .foregroundStyle(theme.accent)
                                    .frame(maxWidth: .infinity, alignment: .center)
                            }
                            .listRowBackground(theme.surface)
                        }
                    }

                    if !preview.errors.isEmpty {
                        Section("异常明细（共 \(preview.errors.count) 条）") {
                            ForEach(preview.errors) { err in
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("第 \(err.index) 条\(err.key.map { " (\($0))" } ?? "")")
                                        .font(DesignTokens.Typography.caption)
                                        .foregroundStyle(theme.primaryText)
                                    Text(err.reason)
                                        .font(DesignTokens.Typography.caption)
                                        .foregroundStyle(theme.expense)
                                }
                                .listRowBackground(theme.surface)
                            }
                        }
                    }
                }

                // 05 关于 ABOUT
                Section {
                    NavigationLink {
                        AboutBalanceView()
                    } label: {
                        settingsNavRow(title: "关于余白", value: "")
                    }
                    .listRowBackground(theme.surface)

                    NavigationLink {
                        PrivacyStatementView()
                    } label: {
                        settingsNavRow(title: "隐私说明", value: "")
                    }
                    .listRowBackground(theme.surface)

                    HStack {
                        Text("当前版本")
                            .foregroundStyle(theme.primaryText)
                        Spacer()
                        Text(appVersionText)
                            .font(DesignTokens.Typography.bodyAmount)
                            .foregroundStyle(theme.secondaryText)
                    }
                    .listRowBackground(theme.surface)
                } header: {
                    numberedSectionHeader(number: "05", cn: "关于", en: "ABOUT")
                } footer: {
                    VStack(spacing: 4) {
                        Text("记下花费，留白生活。")
                            .font(.system(size: 13))
                            .foregroundStyle(theme.secondaryText)
                        Text("B A L A N C E")
                            .font(.system(size: 9, weight: .medium))
                            .tracking(3)
                            .foregroundStyle(theme.tertiaryText)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, DesignTokens.Spacing.xl)
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { dismiss() }
                        .foregroundStyle(theme.accent)
                }
            }
            .fileImporter(
                isPresented: $showFileImporter,
                allowedContentTypes: [.json, .plainText],
                allowsMultipleSelection: false
            ) { result in
                handleFileSelection(result)
            }
            .confirmationDialog("当前记账场景", isPresented: $showActiveScenePicker, titleVisibility: .visible) {
                Button("不设置") { viewModel.setActiveScene(nil) }
                ForEach(viewModel.activeScenes) { scene in
                    Button(scene.name) { viewModel.setActiveScene(scene.id) }
                }
                Button("取消", role: .cancel) {}
            }
            .sheet(isPresented: $showAccounts) {
                AccountsView(
                    viewModel: viewModel,
                    onOpenPrivateSpace: {
                        showAccounts = false
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                            showPrivateSpace = true
                        }
                    },
                    onOpenTransfer: {
                        showAccounts = false
                    }
                )
            }
            .sheet(isPresented: $showPrivateSpace) {
                PrivateSpaceView(viewModel: viewModel)
            }
        }
    }

    private func numberedSectionHeader(number: String, cn: String, en: String) -> some View {
        HStack(spacing: 6) {
            Text(number)
                .font(.system(size: 11, weight: .semibold).monospacedDigit())
                .foregroundStyle(theme.accent)
            Text(cn)
                .font(.system(size: 12, weight: .medium))
                .foregroundStyle(theme.primaryText)
            Text(en)
                .font(.system(size: 10, weight: .regular))
                .tracking(1.5)
                .foregroundStyle(theme.tertiaryText)
        }
        .textCase(nil)
    }

    private func settingsNavRow(title: String, value: String) -> some View {
        HStack {
            Text(title)
                .foregroundStyle(theme.primaryText)
            Spacer()
            if !value.isEmpty {
                Text(value)
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.secondaryText)
            }
        }
    }

    private func handleFileSelection(_ result: Result<[URL], Error>) {
        switch result {
        case .failure(let error):
            importError = "文件选择失败：\(error.localizedDescription)"
        case .success(let urls):
            guard let url = urls.first else { return }
            let accessed = url.startAccessingSecurityScopedResource()
            defer {
                if accessed { url.stopAccessingSecurityScopedResource() }
            }
            do {
                let data = try Data(contentsOf: url)
                let existingIds = viewModel.existingTransactionIds()
                previewResult = try JsonImportParser.parse(data: data, existingTransactionIds: existingIds)
                importError = nil
            } catch {
                previewResult = nil
                importError = error.localizedDescription
            }
        }
    }

    private func confirmImport(_ preview: ImportPreviewResult) {
        do {
            let count = try viewModel.commitImport(preview)
            previewResult = nil
            statusMessage = "已成功导入 \(count) 笔记录，并跳转至最近月份。"
            dismiss()
        } catch {
            importError = "写入失败，已回滚：\(error.localizedDescription)"
        }
    }
}

private struct BrandMarkView: View {
    let size: CGFloat
    let color: Color

    var body: some View {
        Canvas { context, canvasSize in
            let scale = min(canvasSize.width, canvasSize.height) / 1024.0
            let stroke = StrokeStyle(lineWidth: 44.0 * scale, lineCap: .round, lineJoin: .round)
            let rect = CGRect(x: 304 * scale, y: 216 * scale, width: 416 * scale, height: 592 * scale)
            let corner = 44.0 * scale
            context.stroke(Path(roundedRect: rect, cornerRadius: corner), with: .color(color), style: stroke)

            var l1 = Path()
            l1.move(to: CGPoint(x: 392 * scale, y: 452 * scale))
            l1.addLine(to: CGPoint(x: 632 * scale, y: 452 * scale))
            context.stroke(l1, with: .color(color), style: stroke)

            var l2 = Path()
            l2.move(to: CGPoint(x: 392 * scale, y: 572 * scale))
            l2.addLine(to: CGPoint(x: 544 * scale, y: 572 * scale))
            context.stroke(l2, with: .color(color), style: stroke)
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

// MARK: - Theme Picker (2x2 Live-Drawn Mini Ledger Thumbnails)

struct ThemePickerView: View {
    @Bindable var viewModel: LedgerViewModel
    @Environment(\.appTheme) private var theme
    @Environment(\.colorScheme) private var systemColorScheme
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    var body: some View {
        let activeResolved = viewModel.resolvedTheme(systemIsDark: systemColorScheme == .dark)
        let columns = dynamicTypeSize.isAccessibilitySize
            ? [GridItem(.flexible())]
            : [GridItem(.flexible(), spacing: 14), GridItem(.flexible(), spacing: 14)]

        ScrollView {
            VStack(alignment: .leading, spacing: DesignTokens.Spacing.lg) {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("跟随系统")
                            .font(DesignTokens.Typography.body)
                            .foregroundStyle(theme.primaryText)
                        if viewModel.themeMode == .followSystem {
                            Text("当前生效：\(activeResolved.id.displayName) \(activeResolved.id.englishName)")
                                .font(DesignTokens.Typography.caption)
                                .foregroundStyle(theme.accent)
                        } else {
                            Text("浅色使用纸白，深色使用墨夜")
                                .font(DesignTokens.Typography.caption)
                                .foregroundStyle(theme.secondaryText)
                        }
                    }
                    Spacer()
                    Toggle("", isOn: Binding(
                        get: { viewModel.themeMode == .followSystem },
                        set: { viewModel.setFollowSystem($0) }
                    ))
                    .labelsHidden()
                    .tint(theme.accent)
                }
                .padding(DesignTokens.Spacing.lg)
                .background(theme.surface)
                .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.md))

                LazyVGrid(columns: columns, spacing: 14) {
                    ForEach(AppThemeId.allCases) { id in
                        let palette = AppThemePalette.palette(for: id)
                        let isSelected: Bool = {
                            if viewModel.themeMode == .followSystem {
                                return activeResolved.id == id
                            }
                            return viewModel.selectedTheme == id
                        }()

                        Button {
                            viewModel.selectManualTheme(id)
                        } label: {
                            ThemeThumbnailCard(
                                palette: palette,
                                isSelected: isSelected,
                                isSystemActive: viewModel.themeMode == .followSystem && activeResolved.id == id
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            .padding(DesignTokens.Spacing.lg)
        }
        .background(theme.background.ignoresSafeArea())
        .navigationTitle("主题")
        .navigationBarTitleDisplayMode(.inline)
    }
}

private struct ThemeThumbnailCard: View {
    let palette: AppThemePalette
    let isSelected: Bool
    let isSystemActive: Bool

    var body: some View {
        VStack(spacing: 8) {
            // Live-drawn mini ledger preview using actual theme tokens & fictitious amounts
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text("余白")
                        .font(.system(size: 10, weight: .semibold, design: .serif))
                        .foregroundStyle(palette.primaryText)
                    Spacer()
                    Text("¥1,280.00")
                        .font(.system(size: 10, weight: .semibold).monospacedDigit())
                        .foregroundStyle(palette.primaryText)
                }

                // Mini 7-column calendar preview
                HStack(spacing: 3) {
                    ForEach(11...17, id: \.self) { day in
                        let selectedDay = day == 15
                        VStack(spacing: 1) {
                            Text("\(day)")
                                .font(.system(size: 7.5).monospacedDigit())
                                .foregroundStyle(selectedDay ? palette.accent : palette.primaryText)
                            if day == 12 {
                                Text("-42")
                                    .font(.system(size: 6).monospacedDigit())
                                    .foregroundStyle(palette.expense)
                            } else if day == 15 {
                                Text("+320")
                                    .font(.system(size: 6).monospacedDigit())
                                    .foregroundStyle(palette.income)
                            } else {
                                Text(" ")
                                    .font(.system(size: 6))
                            }
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 3)
                        .background(selectedDay ? palette.selection : Color.clear)
                        .clipShape(RoundedRectangle(cornerRadius: 3))
                    }
                }

                Spacer(minLength: 4)

                HStack {
                    Spacer()
                    Circle()
                        .fill(palette.accent)
                        .frame(width: 18, height: 18)
                        .overlay(
                            Image(systemName: "plus")
                                .font(.system(size: 9, weight: .bold))
                                .foregroundStyle(palette.onAccent)
                        )
                    Spacer()
                }
            }
            .padding(10)
            .frame(height: 112)
            .background(palette.background)
            .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.sm))
            .overlay(
                RoundedRectangle(cornerRadius: DesignTokens.Radius.sm)
                    .stroke(isSelected ? palette.accent : palette.divider, lineWidth: isSelected ? 2 : 0.75)
            )

            HStack(spacing: 4) {
                Text("\(palette.id.displayName) \(palette.id.englishName)")
                    .font(.system(size: 13, weight: isSelected ? .semibold : .regular))
                    .foregroundStyle(isSelected ? palette.accent : palette.primaryText)
                Spacer()
                if isSelected {
                    Image(systemName: "checkmark.circle.fill")
                        .font(.system(size: 13))
                        .foregroundStyle(palette.accent)
                }
            }
            .padding(.horizontal, 2)
        }
        .padding(8)
        .background(palette.surface)
        .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.md))
        .overlay(
            RoundedRectangle(cornerRadius: DesignTokens.Radius.md)
                .stroke(isSelected ? palette.accent : palette.divider.opacity(0.7), lineWidth: isSelected ? 1.5 : 0.75)
        )
    }
}

// MARK: - About & Privacy Pages

struct AboutBalanceView: View {
    @Environment(\.appTheme) private var theme

    private var versionString: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0"
    }

    private var buildString: String {
        Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "1"
    }

    var body: some View {
        ScrollView {
            VStack(spacing: DesignTokens.Spacing.xl) {
                Spacer(minLength: 24)

                BrandMarkView(size: 56, color: theme.accent)

                VStack(spacing: 4) {
                    Text("余白")
                        .font(.system(size: 28, weight: .semibold, design: .serif))
                        .foregroundStyle(theme.primaryText)
                    Text("B A L A N C E")
                        .font(.system(size: 10, weight: .medium))
                        .tracking(3.5)
                        .foregroundStyle(theme.secondaryText)
                }

                VStack(spacing: 8) {
                    Text("记下花费，留白生活。")
                        .font(DesignTokens.Typography.sectionTitle)
                        .foregroundStyle(theme.primaryText)
                    Text("每一笔消费，都是生活留下的痕迹。\n愿你有所花费，也有所余留。")
                        .font(DesignTokens.Typography.body)
                        .foregroundStyle(theme.secondaryText)
                        .multilineTextAlignment(.center)
                }

                #if DEBUG
                Text("Debug Build")
                    .font(DesignTokens.Typography.caption)
                    .foregroundStyle(theme.secondaryText)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 4)
                    .overlay(
                        RoundedRectangle(cornerRadius: DesignTokens.Radius.sm)
                            .stroke(theme.divider, lineWidth: 1)
                    )
                #endif

                VStack(spacing: 0) {
                    infoRow(title: "应用版本", value: versionString)
                    Divider().background(theme.divider)
                    infoRow(title: "Build Number", value: buildString)
                }
                .background(theme.surface)
                .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.md))
                .padding(.horizontal, DesignTokens.Spacing.lg)

                NavigationLink {
                    PrivacyStatementView()
                } label: {
                    HStack {
                        Text("隐私说明")
                            .foregroundStyle(theme.primaryText)
                        Spacer()
                        Image(systemName: "chevron.right")
                            .font(.system(size: 12))
                            .foregroundStyle(theme.tertiaryText)
                    }
                    .padding(DesignTokens.Spacing.lg)
                    .background(theme.surface)
                    .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.md))
                }
                .padding(.horizontal, DesignTokens.Spacing.lg)
            }
            .padding(.vertical, DesignTokens.Spacing.xl)
        }
        .background(theme.background.ignoresSafeArea())
        .navigationTitle("关于余白")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func infoRow(title: String, value: String) -> some View {
        HStack {
            Text(title).foregroundStyle(theme.primaryText)
            Spacer()
            Text(value)
                .font(DesignTokens.Typography.bodyAmount)
                .foregroundStyle(theme.secondaryText)
        }
        .padding(DesignTokens.Spacing.lg)
    }
}

struct PrivacyStatementView: View {
    @Environment(\.appTheme) private var theme

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: DesignTokens.Spacing.lg) {
                privacyBlock(
                    title: "数据存储位置",
                    body: "您的全部账单、分类、场景和偏好设置均保存在本机应用沙盒内的 SwiftData / SQLite 本地数据库与 UserDefaults 中，余白不提供账号系统，也不自建云端服务器。"
                )
                privacyBlock(
                    title: "网络与数据收集",
                    body: "余白默认完全离线运行，不发起网络请求，不接入广告、用户追踪或第三方统计 SDK，也不会收集或上传您的个人财务记录。"
                )
                privacyBlock(
                    title: "JSON / TXT 导入",
                    body: "导入历史账单时，应用仅通过系统文件选择器读取您主动选中的单个文件并在本地解析入库，不会扫描设备上的其他文件。"
                )
                privacyBlock(
                    title: "相册保存与系统分享",
                    body: "保存生活小票图片时仅申请系统「仅添加照片」权限，不读取您相册中的已有照片；点击分享时通过系统分享面板将您主动选择的脱敏小票 PNG 交给目标应用处理。"
                )
                privacyBlock(
                    title: "本地删除与系统备份说明",
                    body: "您可以在应用内删除单笔账单或卸载应用以清除本机沙盒数据。请注意：若您在系统设置中开启了 iCloud 整机备份或设备加密备份，系统可能会按其自身机制备份本机应用数据。"
                )
            }
            .padding(DesignTokens.Spacing.lg)
        }
        .background(theme.background.ignoresSafeArea())
        .navigationTitle("隐私说明")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func privacyBlock(title: String, body: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(DesignTokens.Typography.sectionTitle)
                .foregroundStyle(theme.primaryText)
            Text(body)
                .font(DesignTokens.Typography.body)
                .foregroundStyle(theme.secondaryText)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(DesignTokens.Spacing.lg)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(theme.surface)
        .clipShape(RoundedRectangle(cornerRadius: DesignTokens.Radius.md))
    }
}
