import SwiftUI

struct SettingsAndImportView: View {
    @Bindable var viewModel: LedgerViewModel
    @Environment(\.dismiss) private var dismiss
    @Environment(\.appTheme) private var theme
    @State private var showAccounts = false
    @State private var showPrivateSpace = false

    private var version: String {
        "v" + (Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0")
    }

    var body: some View {
        NavigationStack {
            List {
                Section {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("设置").font(DesignTokens.Typography.brandTitle).foregroundStyle(theme.primaryText)
                        Text("P R E F E R E N C E S")
                            .font(DesignTokens.Typography.brandSubtitle)
                            .tracking(3)
                            .foregroundStyle(theme.secondaryText)
                    }
                    .padding(.vertical, 4)
                    .listRowBackground(Color.clear)
                    .listRowSeparator(.hidden)
                }
                Section {
                    Button { showAccounts = true } label: {
                        settingsNavRow("账户管理", "\(viewModel.activeAccounts.count)")
                    }
                    .listRowBackground(theme.surface)
                    NavigationLink { CategoryManagementView(viewModel: viewModel) } label: {
                        settingsNavRow("分类管理", "\(viewModel.activeCategories(for: .expense).count + viewModel.activeCategories(for: .income).count)")
                    }
                    .listRowBackground(theme.surface)
                    NavigationLink { SceneManagementView(viewModel: viewModel) } label: {
                        settingsNavRow("场景管理", "\(viewModel.activeScenes.count)")
                    }
                    .listRowBackground(theme.surface)
                    if !viewModel.hidePrivateEntry {
                        Button { showPrivateSpace = true } label: {
                            settingsNavRow("私密空间", "")
                        }
                        .listRowBackground(theme.surface)
                    }
                } header: {
                    numberedSectionHeader("01", "账本", "LEDGER")
                }
                Section {
                    NavigationLink { ThemePickerView(viewModel: viewModel) } label: {
                        settingsNavRow("主题", viewModel.themeMode == .followSystem ? "跟随系统 · \(theme.id.displayName)" : theme.id.displayName)
                    }
                    .listRowBackground(theme.surface)
                    NavigationLink { DataManagementView(viewModel: viewModel) } label: {
                        settingsNavRow("数据管理", "\(viewModel.allTransactions.count) 笔")
                    }
                    .listRowBackground(theme.surface)
                    NavigationLink { AboutBalanceView() } label: {
                        settingsNavRow("关于余白", version)
                    }
                    .listRowBackground(theme.surface)
                } header: {
                    numberedSectionHeader("02", "偏好", "PREFERENCES")
                } footer: {
                    VStack(spacing: 4) {
                        Text("记下花费，留白生活。")
                            .font(.system(size: 13)).foregroundStyle(theme.secondaryText)
                        Text("B A L A N C E")
                            .font(.system(size: 9, weight: .medium))
                            .tracking(3).foregroundStyle(theme.tertiaryText)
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
                    Button("完成") { dismiss() }.foregroundStyle(theme.accent)
                }
            }
            .sheet(isPresented: $showAccounts) {
                AccountsView(viewModel: viewModel, onOpenPrivateSpace: {
                    showAccounts = false
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) { showPrivateSpace = true }
                }, onOpenTransfer: { showAccounts = false })
            }
            .sheet(isPresented: $showPrivateSpace) { PrivateSpaceView(viewModel: viewModel) }
        }
    }

    private func numberedSectionHeader(_ number: String, _ cn: String, _ en: String) -> some View {
        HStack(spacing: 6) {
            Text(number).font(.system(size: 11, weight: .semibold).monospacedDigit()).foregroundStyle(theme.accent)
            Text(cn).font(.system(size: 12, weight: .medium)).foregroundStyle(theme.primaryText)
            Text(en).font(.system(size: 10)).tracking(1.5).foregroundStyle(theme.tertiaryText)
        }
        .textCase(nil)
    }

    private func settingsNavRow(_ title: String, _ value: String) -> some View {
        HStack {
            Text(title).foregroundStyle(theme.primaryText)
            Spacer()
            if !value.isEmpty {
                Text(value).font(DesignTokens.Typography.caption).foregroundStyle(theme.secondaryText)
            }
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
