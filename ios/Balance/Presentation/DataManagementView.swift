import SwiftUI
import UniformTypeIdentifiers

struct BalanceExportFileDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.json, .commaSeparatedText, .plainText] }
    var data: Data

    init(data: Data) {
        self.data = data
    }

    init(configuration: ReadConfiguration) throws {
        self.data = configuration.file.regularFileContents ?? Data()
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: data)
    }
}

private enum ExportRangeOption: String, CaseIterable, Identifiable {
    case all = "全部时间"
    case currentMonth = "本月"
    case currentYear = "本年"
    case custom = "自定义"
    var id: String { rawValue }
}

private enum ExportTypeOption: String, CaseIterable, Identifiable {
    case all = "全部类型"
    case expense = "仅支出"
    case income = "仅收入"
    var id: String { rawValue }
}

struct DataManagementView: View {
    @Bindable var viewModel: LedgerViewModel
    @Environment(\.appTheme) private var theme

    @State private var showFileImporter = false
    @State private var pendingImport: (DetectedImportFormat, BackupImportPreview)?
    @State private var showFullRestoreConfirm = false
    @State private var restorePreferencesToggle = false

    @State private var showBackupNotice = false
    @State private var exportDocument: BalanceExportFileDocument?
    @State private var exportContentType: UTType = .json
    @State private var exportFilename: String = "Balance.json"
    @State private var exportKindIsFullBackup = false
    @State private var showFileExporter = false

    @State private var showTransferExportSheet = false
    @State private var transferExportIsCSV = false
    @State private var exportRange: ExportRangeOption = .all
    @State private var exportType: ExportTypeOption = .all
    @State private var customStart = Date()
    @State private var customEnd = Date()
    @State private var csvIncludeRemark = true

    @State private var integrityReport: DataIntegrityReport?
    @State private var showProtectiveList = false
    @State private var showClearStep1 = false
    @State private var showClearStep2 = false

    @State private var statusBanner: String?
    @State private var errorBanner: String?
    @State private var isBusy = false

    var body: some View {
        List {
            if let statusBanner {
                Section {
                    Text(statusBanner)
                        .font(DesignTokens.Typography.body)
                        .foregroundStyle(theme.income)
                        .listRowBackground(theme.surface)
                }
            }
            if let errorBanner {
                Section {
                    Text(errorBanner)
                        .font(DesignTokens.Typography.body)
                        .foregroundStyle(theme.expense)
                        .listRowBackground(theme.surface)
                }
            }

            // 01 数据概览 OVERVIEW
            Section {
                overviewRow("账单数量", "\(viewModel.allTransactions.count) 笔")
                overviewRow("分类数量", "\(viewModel.allCategories.count) 个")
                overviewRow("场景数量", "\(viewModel.allScenes.count) 个")
                overviewRow("最早记录日期", viewModel.earliestDateKey ?? "-")
                overviewRow("最近记录日期", viewModel.latestDateKey ?? "-")
                overviewRow("上次完整备份", formattedLastBackup)
            } header: {
                sectionHeader("01", "数据概览", "OVERVIEW")
            }

            // 02 备份与恢复 BACKUP
            Section {
                Button {
                    showBackupNotice = true
                } label: {
                    actionRow("创建完整备份", subtitle: "包含账单、分类、场景及偏好设置")
                }
                .disabled(isBusy)
                .listRowBackground(theme.surface)

                Button {
                    errorBanner = nil
                    statusBanner = nil
                    showFileImporter = true
                } label: {
                    actionRow("从备份恢复", subtitle: "自动识别完整备份或账单文件并预览")
                }
                .disabled(isBusy)
                .listRowBackground(theme.surface)

                Button {
                    showProtectiveList = true
                } label: {
                    actionRow("查看备份信息", subtitle: "本机保护性备份：\(viewModel.listProtectiveBackupURLs().count) 份")
                }
                .listRowBackground(theme.surface)
            } header: {
                sectionHeader("02", "备份与恢复", "BACKUP")
            }

            // 03 导入与导出 TRANSFER
            Section {
                Button {
                    errorBanner = nil
                    statusBanner = nil
                    showFileImporter = true
                } label: {
                    actionRow("导入历史账单", subtitle: "支持历史 JSON / TXT、通用账单与完整备份")
                }
                .disabled(isBusy)
                .listRowBackground(theme.surface)

                Button {
                    transferExportIsCSV = false
                    showTransferExportSheet = true
                } label: {
                    actionRow("导出 JSON", subtitle: "通用账单格式 (balance.transactions)")
                }
                .disabled(isBusy)
                .listRowBackground(theme.surface)

                Button {
                    transferExportIsCSV = true
                    showTransferExportSheet = true
                } label: {
                    actionRow("导出 CSV", subtitle: "UTF-8 BOM，兼容 Excel / Numbers")
                }
                .disabled(isBusy)
                .listRowBackground(theme.surface)
            } header: {
                sectionHeader("03", "导入与导出", "TRANSFER")
            }

            // 04 数据维护 MAINTENANCE
            Section {
                Button {
                    integrityReport = viewModel.runIntegrityCheck()
                } label: {
                    actionRow("数据完整性检查", subtitle: "只读检查主键、关联引用与汇总一致性")
                }
                .listRowBackground(theme.surface)

                Button {
                    showClearStep1 = true
                } label: {
                    HStack {
                        Text("清空全部数据")
                            .foregroundStyle(theme.destructive)
                        Spacer()
                    }
                }
                .disabled(isBusy)
                .listRowBackground(theme.surface)
            } header: {
                sectionHeader("04", "数据维护", "MAINTENANCE")
            }
        }
        .scrollContentBackground(.hidden)
        .background(theme.background)
        .navigationTitle("数据管理")
        .navigationBarTitleDisplayMode(.inline)
        .alert("备份安全提示", isPresented: $showBackupNotice) {
            Button("取消", role: .cancel) {}
            Button("继续导出") {
                prepareFullBackupExport()
            }
        } message: {
            Text("备份文件包含完整账单，请妥善保管。")
        }
        .fileImporter(
            isPresented: $showFileImporter,
            allowedContentTypes: [.json, .plainText],
            allowsMultipleSelection: false
        ) { result in
            handleImportSelection(result)
        }
        .fileExporter(
            isPresented: $showFileExporter,
            document: exportDocument,
            contentType: exportContentType,
            defaultFilename: exportFilename
        ) { result in
            switch result {
            case .success:
                if exportKindIsFullBackup {
                    viewModel.markBackupExported()
                    statusBanner = "完整备份导出成功。"
                } else {
                    statusBanner = "导出成功。"
                }
            case .failure(let err):
                errorBanner = "导出失败：\(err.localizedDescription)"
            }
            exportDocument = nil
        }
        .sheet(isPresented: Binding(
            get: { pendingImport != nil },
            set: { if !$0 { pendingImport = nil } }
        )) {
            if let (format, preview) = pendingImport {
                importPreviewSheet(format: format, preview: preview)
            }
        }
        .sheet(isPresented: $showTransferExportSheet) {
            transferExportFilterSheet
        }
        .sheet(item: Binding(
            get: { integrityReport.map { ReportWrapper(report: $0) } },
            set: { if $0 == nil { integrityReport = nil } }
        )) { wrapper in
            integrityReportSheet(wrapper.report)
        }
        .sheet(isPresented: $showProtectiveList) {
            protectiveBackupsSheet
        }
        .alert("确定清空全部记账数据？", isPresented: $showClearStep1) {
            Button("先创建备份") {
                prepareFullBackupExport()
            }
            Button("继续", role: .destructive) {
                showClearStep2 = true
            }
            Button("取消", role: .cancel) {}
        } message: {
            Text("待删除：账单 \(viewModel.allTransactions.count) 笔、分类 \(viewModel.allCategories.count) 个、场景 \(viewModel.allScenes.count) 个。")
        }
        .alert("最终确认清空", isPresented: $showClearStep2) {
            Button("确认清空", role: .destructive) {
                do {
                    try viewModel.clearAllBusinessData()
                    statusBanner = "已清空全部记账数据并恢复默认分类。"
                    errorBanner = nil
                } catch {
                    errorBanner = "清空失败：\(error.localizedDescription)"
                }
            }
            Button("取消", role: .cancel) {}
        } message: {
            Text("此操作将清空全部账单、自定义分类与场景，并重置当前记账场景；系统将恢复默认分类，已导出至外部的备份文件与本机保护性备份不会被删除，外观与音效偏好将保留。")
        }
    }

    private var formattedLastBackup: String {
        guard let iso = viewModel.lastBackupAtIso,
              let date = BackupEngine.date(fromIso: iso) else {
            return "尚未导出"
        }
        let f = DateFormatter()
        f.dateFormat = "yyyy-MM-dd HH:mm"
        return f.string(from: date)
    }

    private func sectionHeader(_ num: String, _ cn: String, _ en: String) -> some View {
        HStack(spacing: 6) {
            Text(num).font(.system(size: 11, weight: .semibold).monospacedDigit()).foregroundStyle(theme.accent)
            Text(cn).font(.system(size: 12, weight: .medium)).foregroundStyle(theme.primaryText)
            Text(en).font(.system(size: 10)).tracking(1.5).foregroundStyle(theme.tertiaryText)
        }
        .textCase(nil)
    }

    private func overviewRow(_ title: String, _ value: String) -> some View {
        HStack {
            Text(title).foregroundStyle(theme.primaryText)
            Spacer()
            Text(value).font(DesignTokens.Typography.bodyAmount).foregroundStyle(theme.secondaryText)
        }
        .listRowBackground(theme.surface)
    }

    private func actionRow(_ title: String, subtitle: String) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).foregroundStyle(theme.primaryText)
                Text(subtitle).font(DesignTokens.Typography.caption).foregroundStyle(theme.secondaryText)
            }
            Spacer()
            Image(systemName: "chevron.right").font(.system(size: 12)).foregroundStyle(theme.tertiaryText)
        }
    }

    private func prepareFullBackupExport() {
        isBusy = true
        defer { isBusy = false }
        do {
            let data = try viewModel.createFullBackupData()
            let fmt = DateFormatter()
            fmt.dateFormat = "yyyyMMdd_HHmmss"
            exportFilename = "Balance_Backup_\(fmt.string(from: Date())).json"
            exportContentType = .json
            exportKindIsFullBackup = true
            exportDocument = BalanceExportFileDocument(data: data)
            showFileExporter = true
        } catch {
            errorBanner = "创建备份失败：\(error.localizedDescription)"
        }
    }

    private func handleImportSelection(_ result: Result<[URL], Error>) {
        switch result {
        case .failure(let err):
            errorBanner = "文件读取失败：\(err.localizedDescription)"
        case .success(let urls):
            guard let url = urls.first else { return }
            let accessed = url.startAccessingSecurityScopedResource()
            defer { if accessed { url.stopAccessingSecurityScopedResource() } }
            do {
                let data = try Data(contentsOf: url)
                let parsed = try viewModel.parseAnyImportData(data)
                pendingImport = parsed
                errorBanner = nil
            } catch {
                errorBanner = error.localizedDescription
            }
        }
    }

    @ViewBuilder
    private func importPreviewSheet(format: DetectedImportFormat, preview: BackupImportPreview) -> some View {
        NavigationStack {
            List {
                Section("文件信息") {
                    previewKV("格式", preview.formatLabel)
                    if preview.schemaVersion > 0 { previewKV("版本", "v\(preview.schemaVersion)") }
                    previewKV("导出时间", preview.exportedAt)
                    previewKV("账单范围", preview.dateRangeText)
                }
                Section("变更预览") {
                    previewKV("总记录数", "\(preview.totalRecordCount) 笔")
                    previewKV("新增账单", "\(preview.newTransactionCount) 笔", color: theme.income)
                    previewKV("重复跳过", "\(preview.duplicateCount) 笔")
                    previewKV("冲突保留本地", "\(preview.conflictCount) 笔", color: preview.conflictCount > 0 ? theme.expense : theme.secondaryText)
                    previewKV("异常记录", "\(preview.errorCount) 笔", color: preview.errorCount > 0 ? theme.expense : theme.secondaryText)
                    previewKV("新增分类 / 场景", "\(preview.newCategoryCount) / \(preview.newSceneCount)")
                    if preview.archivedCategoryCount > 0 || preview.archivedSceneCount > 0 {
                        previewKV("含已归档分类 / 场景", "\(preview.archivedCategoryCount) / \(preview.archivedSceneCount)")
                    }
                    if preview.sceneAmbiguityCount > 0 {
                        previewKV("同名场景映射", "\(preview.sceneAmbiguityCount) 处", color: theme.expense)
                    }
                }
                if !preview.errors.isEmpty {
                    Section("异常明细") {
                        ForEach(preview.errors) { err in
                            VStack(alignment: .leading, spacing: 2) {
                                Text("第 \(err.index) 条\(err.key.map { " (\($0))" } ?? "")")
                                    .font(DesignTokens.Typography.caption)
                                Text(err.reason)
                                    .font(DesignTokens.Typography.caption)
                                    .foregroundStyle(theme.expense)
                            }
                            .listRowBackground(theme.surface)
                        }
                    }
                }
                Section("执行操作") {
                    Button {
                        do {
                            let count = try viewModel.executeMergeImport(format: format, preview: preview)
                            pendingImport = nil
                            statusBanner = "已合并导入 \(count) 笔新账单（冲突与重复已安全保留本地）。"
                        } catch {
                            errorBanner = "合并导入失败：\(error.localizedDescription)"
                            pendingImport = nil
                        }
                    } label: {
                        Text("合并导入（推荐 · 保留本地数据）")
                            .fontWeight(.semibold)
                            .foregroundStyle(theme.accent)
                            .frame(maxWidth: .infinity, alignment: .center)
                    }
                    .listRowBackground(theme.surface)

                    if preview.canFullRestore {
                        Toggle("恢复用户偏好设置", isOn: $restorePreferencesToggle)
                            .tint(theme.accent)
                            .listRowBackground(theme.surface)

                        Button {
                            showFullRestoreConfirm = true
                        } label: {
                            Text("完整恢复（替换全部现有数据）")
                                .foregroundStyle(theme.destructive)
                                .frame(maxWidth: .infinity, alignment: .center)
                        }
                        .listRowBackground(theme.surface)
                    } else if let blocked = preview.fullRestoreBlockedReason {
                        Text(blocked)
                            .font(DesignTokens.Typography.caption)
                            .foregroundStyle(theme.secondaryText)
                            .listRowBackground(theme.surface)
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationTitle("导入与恢复预览")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { pendingImport = nil }.foregroundStyle(theme.primaryText)
                }
            }
            .alert("确认完整恢复？", isPresented: $showFullRestoreConfirm) {
                Button("取消", role: .cancel) {}
                Button("确认恢复", role: .destructive) {
                    do {
                        try viewModel.executeFullRestore(preview: preview, restorePreferences: restorePreferencesToggle)
                        pendingImport = nil
                        statusBanner = "完整恢复完成，已自动生成本机保护性备份。"
                    } catch {
                        errorBanner = "完整恢复失败（已保留原有数据）：\(error.localizedDescription)"
                        pendingImport = nil
                    }
                }
            } message: {
                Text("完整恢复将替换当前设备中的全部账单、分类和场景，请确认已保存现有数据。")
            }
        }
    }

    private func previewKV(_ key: String, _ value: String, color: Color? = nil) -> some View {
        HStack {
            Text(key).foregroundStyle(theme.primaryText)
            Spacer()
            Text(value).font(DesignTokens.Typography.bodyAmount).foregroundStyle(color ?? theme.secondaryText)
        }
        .listRowBackground(theme.surface)
    }

    private var transferExportFilterSheet: some View {
        NavigationStack {
            List {
                Section("时间范围") {
                    Picker("范围", selection: $exportRange) {
                        ForEach(ExportRangeOption.allCases) { opt in Text(opt.rawValue).tag(opt) }
                    }
                    if exportRange == .custom {
                        DatePicker("开始日期", selection: $customStart, displayedComponents: .date)
                        DatePicker("结束日期", selection: $customEnd, displayedComponents: .date)
                    }
                }
                Section("收支类型") {
                    Picker("类型", selection: $exportType) {
                        ForEach(ExportTypeOption.allCases) { opt in Text(opt.rawValue).tag(opt) }
                    }
                }
                if transferExportIsCSV {
                    Section("CSV 选项") {
                        Toggle("包含备注列", isOn: $csvIncludeRemark).tint(theme.accent)
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationTitle(transferExportIsCSV ? "导出 CSV" : "导出 JSON")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { showTransferExportSheet = false }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("导出") {
                        showTransferExportSheet = false
                        executeFilteredTransferExport()
                    }
                    .foregroundStyle(theme.accent)
                }
            }
        }
        .presentationDetents([.medium])
    }

    private func executeFilteredTransferExport() {
        let startKey: String?
        let endKey: String?
        switch exportRange {
        case .all:
            startKey = nil; endKey = nil
        case .currentMonth:
            let m = String(format: "%04d-%02d", viewModel.currentYear, viewModel.currentMonth)
            startKey = "\(m)-01"
            let last = DateHelper.daysInMonth(year: viewModel.currentYear, month: viewModel.currentMonth)
            endKey = "\(m)-\(String(format: "%02d", last))"
        case .currentYear:
            let y = String(format: "%04d", viewModel.currentYear)
            startKey = "\(y)-01-01"; endKey = "\(y)-12-31"
        case .custom:
            let k1 = DateHelper.dateKey(from: customStart)
            let k2 = DateHelper.dateKey(from: customEnd)
            startKey = min(k1, k2); endKey = max(k1, k2)
        }

        let tFilter: TransactionType? = switch exportType {
        case .all: nil
        case .expense: .expense
        case .income: .income
        }
        let filtered = viewModel.filterTransactionsForExport(
            startDateKey: startKey,
            endDateKey: endKey,
            typeFilter: tFilter,
            categoryId: nil,
            sceneFilter: .all
        )

        let fmt = DateFormatter()
        fmt.dateFormat = "yyyyMMdd_HHmmss"
        let stamp = fmt.string(from: Date())

        do {
            let data: Data
            if transferExportIsCSV {
                data = BackupEngine.buildCSVData(
                    transactions: filtered,
                    categoriesById: viewModel.categoriesById,
                    scenesById: viewModel.scenesById,
                    includeRemark: csvIncludeRemark
                )
                exportFilename = "Balance_Transactions_\(stamp).csv"
                exportContentType = .commaSeparatedText
            } else {
                data = try BackupEngine.buildUniversalTransactionsJSON(
                    transactions: filtered,
                    categories: viewModel.allCategories,
                    scenes: viewModel.allScenes
                )
                exportFilename = "Balance_Transactions_\(stamp).json"
                exportContentType = .json
            }
            exportKindIsFullBackup = false
            exportDocument = BalanceExportFileDocument(data: data)
            showFileExporter = true
        } catch {
            errorBanner = "导出失败：\(error.localizedDescription)"
        }
    }

    private struct ReportWrapper: Identifiable {
        let id = UUID()
        let report: DataIntegrityReport
    }

    private func integrityReportSheet(_ report: DataIntegrityReport) -> some View {
        NavigationStack {
            List {
                Section("数据检查完成") {
                    previewKV("账单记录", "\(report.transactionCount)")
                    previewKV("分类", "\(report.categoryCount)")
                    previewKV("场景", "\(report.sceneCount)")
                    previewKV("异常记录", "\(report.issues.count)", color: report.isHealthy ? theme.income : theme.expense)
                }
                if !report.issues.isEmpty {
                    Section("异常详情（只读）") {
                        ForEach(report.issues) { issue in
                            VStack(alignment: .leading, spacing: 2) {
                                Text(issue.kind).font(DesignTokens.Typography.body).foregroundStyle(theme.expense)
                                Text(issue.detail).font(DesignTokens.Typography.caption).foregroundStyle(theme.secondaryText)
                            }
                            .listRowBackground(theme.surface)
                        }
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationTitle("完整性检查")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { integrityReport = nil }.foregroundStyle(theme.accent)
                }
            }
        }
        .presentationDetents([.medium])
    }

    private var protectiveBackupsSheet: some View {
        let urls = viewModel.listProtectiveBackupURLs()
        return NavigationStack {
            List {
                if urls.isEmpty {
                    Text("暂无本机保护性备份。执行完整恢复前会自动创建。")
                        .font(DesignTokens.Typography.body)
                        .foregroundStyle(theme.secondaryText)
                        .listRowBackground(theme.surface)
                } else {
                    ForEach(urls, id: \.absoluteString) { url in
                        Button {
                            showProtectiveList = false
                            if let data = try? Data(contentsOf: url),
                               let parsed = try? viewModel.parseAnyImportData(data) {
                                pendingImport = parsed
                            }
                        } label: {
                            HStack {
                                Text(url.lastPathComponent).foregroundStyle(theme.primaryText)
                                Spacer()
                                Text("查看").font(DesignTokens.Typography.caption).foregroundStyle(theme.accent)
                            }
                        }
                        .listRowBackground(theme.surface)
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationTitle("本机保护性备份")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { showProtectiveList = false }.foregroundStyle(theme.accent)
                }
            }
        }
        .presentationDetents([.medium])
    }
}
