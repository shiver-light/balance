import Foundation

// MARK: - Cross-Platform Backup & Transfer DTOs (schemaVersion 1)

struct BackupSummaryDTO: Codable, Equatable, Sendable {
    let transactionCount: Int
    let categoryCount: Int
    let sceneCount: Int
    let totalIncomeCents: Int64
    let totalExpenseCents: Int64
}

struct BackupCategoryDTO: Codable, Equatable, Sendable {
    let id: String
    let name: String
    let type: String
    let icon: String
    let sortOrder: Int
    let archived: Bool
}

struct BackupSceneDTO: Codable, Equatable, Sendable {
    let id: String
    let name: String
    let sortOrder: Int
    let archived: Bool
    let createdAt: String
}

struct BackupTransactionDTO: Codable, Equatable, Sendable {
    let id: String
    let dateKey: String
    let time: String
    let type: String
    let amount: Int64
    let categoryId: String
    let sceneId: String?
    let remark: String?
    let hasReimbursement: Bool
    let sourceId: String?
    let isUserModified: Bool
    let createdAt: String
    let updatedAt: String
}

struct BackupPreferencesDTO: Codable, Equatable, Sendable {
    let themeMode: String?
    let selectedTheme: String?
    let defaultLedgerView: String?
    let showLunarCalendar: Bool?
    let hapticsEnabled: Bool?
    let soundEnabled: Bool?
    let activeSceneId: String?
    let receiptPaperStyle: String?
    let receiptPrivacyMode: String?
    let receiptPrintAnimationEnabled: Bool?
    let receiptTearEnabled: Bool?
    let receiptExportBackground: String?
}

struct BalanceBackupDocument: Codable, Equatable, Sendable {
    let format: String
    let schemaVersion: Int
    let appVersion: String
    let exportedAt: String
    let currency: String
    let summary: BackupSummaryDTO?
    let categories: [BackupCategoryDTO]
    let scenes: [BackupSceneDTO]
    let transactions: [BackupTransactionDTO]
    let preferences: BackupPreferencesDTO?
}

struct UniversalTransactionDTO: Codable, Equatable, Sendable {
    let id: String
    let dateKey: String
    let time: String
    let type: String
    let amountCents: Int64
    let categoryId: String
    let categoryName: String
    let sceneId: String?
    let sceneName: String?
    let remark: String?
    let hasReimbursement: Bool
    let sourceId: String?
    let isUserModified: Bool
    let createdAt: String
    let updatedAt: String
}

struct UniversalTransactionsDocument: Codable, Equatable, Sendable {
    let format: String
    let schemaVersion: Int
    let exportedAt: String
    let currency: String
    let amountUnit: String
    let categories: [BackupCategoryDTO]
    let scenes: [BackupSceneDTO]
    let transactions: [UniversalTransactionDTO]
}

// MARK: - Format Detection & Validation

enum DetectedImportFormat: Equatable {
    case fullBackup(BalanceBackupDocument)
    case universalTransactions(UniversalTransactionsDocument)
    case legacyArray(ImportPreviewResult)

    var formatDisplayName: String {
        switch self {
        case .fullBackup: return "余白完整备份 (balance.backup)"
        case .universalTransactions: return "余白通用账单 (balance.transactions)"
        case .legacyArray: return "历史 JSON 数组"
        }
    }
}

enum BackupParseError: LocalizedError, Equatable {
    case emptyFile
    case invalidJson(String)
    case unsupportedFormat
    case unsupportedVersion(Int)
    case unsupportedCurrency(String)
    case corruptedData(String)

    var errorDescription: String? {
        switch self {
        case .emptyFile: return "文件内容为空。"
        case .invalidJson(let msg): return "JSON 解析失败：\(msg)"
        case .unsupportedFormat: return "不支持的文件格式，请选择余白备份、通用账单或历史账单文件。"
        case .unsupportedVersion(let ver): return "备份版本过高（v\(ver)），请升级余白至最新版本后再恢复。"
        case .unsupportedCurrency(let cur): return "当前仅支持 CNY 币种，检测到不支持的币种：\(cur)。"
        case .corruptedData(let msg): return "备份数据损坏或不完整：\(msg)"
        }
    }
}

// MARK: - Integrity Checker

struct IntegrityIssue: Identifiable, Equatable, Sendable {
    let id = UUID()
    let kind: String
    let detail: String
}

struct DataIntegrityReport: Equatable, Sendable {
    let transactionCount: Int
    let categoryCount: Int
    let sceneCount: Int
    let issues: [IntegrityIssue]

    var isHealthy: Bool { issues.isEmpty }
}

enum DataIntegrityChecker {
    static func check(
        transactions: [TransactionRecord],
        categories: [CategoryRecord],
        scenes: [LedgerScene],
        activeSceneId: String?
    ) -> DataIntegrityReport {
        var issues: [IntegrityIssue] = []

        var seenTxIds = Set<String>()
        var dupTxCount = 0
        var invalidAmountCount = 0
        var invalidDateCount = 0
        var danglingCategoryCount = 0
        var danglingSceneCount = 0
        var typeMismatchCount = 0

        let catsById = Dictionary(categories.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        let scenesById = Dictionary(scenes.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })

        var totalExpense: Int64 = 0
        var totalIncome: Int64 = 0

        for tx in transactions {
            if !seenTxIds.insert(tx.id).inserted {
                dupTxCount += 1
            }
            if tx.amount < 0 {
                invalidAmountCount += 1
            }
            if DateHelper.parseImportDate("\(tx.dateKey) 00:00:00") == nil {
                invalidDateCount += 1
            }
            if let cat = catsById[tx.categoryId] {
                if tx.type.isOrdinaryStatIncluded && cat.type != tx.type {
                    typeMismatchCount += 1
                }
            } else {
                danglingCategoryCount += 1
            }
            if let sid = tx.sceneId, !sid.isEmpty, scenesById[sid] == nil {
                danglingSceneCount += 1
            }
            if tx.type == .expense { totalExpense += tx.amount }
            if tx.type == .income { totalIncome += tx.amount }
        }

        if dupTxCount > 0 { issues.append(IntegrityIssue(kind: "重复账单 ID", detail: "发现 \(dupTxCount) 笔重复主键")) }
        if invalidAmountCount > 0 { issues.append(IntegrityIssue(kind: "无效金额", detail: "发现 \(invalidAmountCount) 笔负数金额")) }
        if invalidDateCount > 0 { issues.append(IntegrityIssue(kind: "非法日期", detail: "发现 \(invalidDateCount) 笔非法日期")) }
        if danglingCategoryCount > 0 { issues.append(IntegrityIssue(kind: "失效分类引用", detail: "发现 \(danglingCategoryCount) 笔账单缺少对应分类")) }
        if danglingSceneCount > 0 { issues.append(IntegrityIssue(kind: "失效场景引用", detail: "发现 \(danglingSceneCount) 笔账单缺少对应场景")) }
        if typeMismatchCount > 0 { issues.append(IntegrityIssue(kind: "分类类型不匹配", detail: "发现 \(typeMismatchCount) 笔账单与分类收支类型不一致")) }

        if let activeId = activeSceneId, !activeId.isEmpty {
            if let scene = scenesById[activeId] {
                if scene.archived {
                    issues.append(IntegrityIssue(kind: "无效当前场景", detail: "当前场景「\(scene.name)」已被归档"))
                }
            } else {
                issues.append(IntegrityIssue(kind: "无效当前场景", detail: "当前场景 ID 已不存在"))
            }
        }

        // Cross-check category vs global totals
        let catExpSum = transactions.filter { $0.type == .expense && catsById[$0.categoryId] != nil }.reduce(Int64(0)) { $0 + $1.amount }
        let catIncSum = transactions.filter { $0.type == .income && catsById[$0.categoryId] != nil }.reduce(Int64(0)) { $0 + $1.amount }
        if catExpSum != totalExpense || catIncSum != totalIncome {
            issues.append(IntegrityIssue(kind: "汇总一致性异常", detail: "全局收支与分类汇总不一致"))
        }

        return DataIntegrityReport(
            transactionCount: transactions.count,
            categoryCount: categories.count,
            sceneCount: scenes.count,
            issues: issues
        )
    }
}

// MARK: - Merge & Restore Planners

struct BackupImportPreview: Equatable {
    let formatLabel: String
    let schemaVersion: Int
    let exportedAt: String
    let dateRangeText: String
    let totalRecordCount: Int
    let newTransactionCount: Int
    let duplicateCount: Int
    let conflictCount: Int
    let errorCount: Int
    let newCategoryCount: Int
    let newSceneCount: Int
    let archivedCategoryCount: Int
    let archivedSceneCount: Int
    let sceneAmbiguityCount: Int
    let errors: [ImportRowError]
    let canFullRestore: Bool
    let fullRestoreBlockedReason: String?

    let categoriesToInsert: [CategoryRecord]
    let scenesToInsert: [LedgerScene]
    let transactionsToInsert: [TransactionRecord]
    let fullRestoreCategories: [CategoryRecord]
    let fullRestoreScenes: [LedgerScene]
    let fullRestoreTransactions: [TransactionRecord]
    let preferences: BackupPreferencesDTO?
}

enum BackupEngine {
    static let currentSchemaVersion = 1

    static func stripUtf8Bom(_ data: Data) -> Data {
        if data.count >= 3 && data[0] == 0xEF && data[1] == 0xBB && data[2] == 0xBF {
            return data.subdata(in: 3..<data.count)
        }
        return data
    }

    static func isoString(from date: Date) -> String {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime]
        f.timeZone = TimeZone(secondsFromGMT: 0)
        return f.string(from: date)
    }

    static func date(fromIso iso: String) -> Date? {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        if let d = f.date(from: iso) { return d }
        f.formatOptions = [.withInternetDateTime]
        return f.date(from: iso)
    }

    static func timeString(from date: Date) -> String {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = .current
        f.dateFormat = "HH:mm:ss"
        return f.string(from: date)
    }

    static func reconstructDate(dateKey: String, time: String) -> Date? {
        guard DateHelper.parseImportDate("\(dateKey) 00:00:00") != nil else { return nil }
        let parts = time.split(separator: ":").compactMap { Int($0) }
        guard parts.count == 3,
              (0...23).contains(parts[0]),
              (0...59).contains(parts[1]),
              (0...59).contains(parts[2]) else {
            return nil
        }
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = .current
        f.dateFormat = "yyyy-MM-dd HH:mm:ss"
        return f.date(from: "\(dateKey) \(time)")
    }

    // MARK: - Build & Encode Full Backup

    static func buildBackupDocument(
        transactions: [TransactionRecord],
        categories: [CategoryRecord],
        scenes: [LedgerScene],
        preferences: BackupPreferencesDTO?,
        appVersion: String,
        exportedAt: Date = Date()
    ) -> BalanceBackupDocument {
        let totalIncome = transactions.filter { $0.type == .income }.reduce(Int64(0)) { $0 + $1.amount }
        let totalExpense = transactions.filter { $0.type == .expense }.reduce(Int64(0)) { $0 + $1.amount }

        let catDTOs = categories.map {
            BackupCategoryDTO(id: $0.id, name: $0.name, type: $0.type.rawValue, icon: $0.icon, sortOrder: $0.sortOrder, archived: $0.archived)
        }
        let sceneDTOs = scenes.map {
            BackupSceneDTO(id: $0.id, name: $0.name, sortOrder: $0.sortOrder, archived: $0.archived, createdAt: isoString(from: $0.createdAt))
        }
        let txDTOs = transactions.map {
            BackupTransactionDTO(
                id: $0.id,
                dateKey: $0.dateKey,
                time: timeString(from: $0.date),
                type: $0.type.rawValue,
                amount: $0.amount,
                categoryId: $0.categoryId,
                sceneId: $0.sceneId,
                remark: $0.remark,
                hasReimbursement: $0.hasReimbursement,
                sourceId: $0.sourceId,
                isUserModified: $0.isUserModified,
                createdAt: isoString(from: $0.createdAt ?? $0.date),
                updatedAt: isoString(from: $0.updatedAt)
            )
        }
        let summary = BackupSummaryDTO(
            transactionCount: transactions.count,
            categoryCount: categories.count,
            sceneCount: scenes.count,
            totalIncomeCents: totalIncome,
            totalExpenseCents: totalExpense
        )
        return BalanceBackupDocument(
            format: "balance.backup",
            schemaVersion: currentSchemaVersion,
            appVersion: appVersion,
            exportedAt: isoString(from: exportedAt),
            currency: "CNY",
            summary: summary,
            categories: catDTOs,
            scenes: sceneDTOs,
            transactions: txDTOs,
            preferences: preferences
        )
    }

    static func encodeBackupJSON(_ doc: BalanceBackupDocument) throws -> Data {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        return try encoder.encode(doc)
    }

    // MARK: - Universal JSON & CSV Export

    static func buildUniversalTransactionsJSON(
        transactions: [TransactionRecord],
        categories: [CategoryRecord],
        scenes: [LedgerScene],
        exportedAt: Date = Date()
    ) throws -> Data {
        let catsById = Dictionary(categories.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        let scenesById = Dictionary(scenes.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        let usedCatIds = Set(transactions.map(\.categoryId))
        let usedSceneIds = Set(transactions.compactMap(\.sceneId))

        let catDTOs = categories.filter { usedCatIds.contains($0.id) }.map {
            BackupCategoryDTO(id: $0.id, name: $0.name, type: $0.type.rawValue, icon: $0.icon, sortOrder: $0.sortOrder, archived: $0.archived)
        }
        let sceneDTOs = scenes.filter { usedSceneIds.contains($0.id) }.map {
            BackupSceneDTO(id: $0.id, name: $0.name, sortOrder: $0.sortOrder, archived: $0.archived, createdAt: isoString(from: $0.createdAt))
        }
        let txDTOs = transactions.map { tx in
            UniversalTransactionDTO(
                id: tx.id,
                dateKey: tx.dateKey,
                time: timeString(from: tx.date),
                type: tx.type.rawValue,
                amountCents: tx.amount,
                categoryId: tx.categoryId,
                categoryName: catsById[tx.categoryId]?.name ?? "其他",
                sceneId: tx.sceneId,
                sceneName: tx.sceneId.flatMap { scenesById[$0]?.name },
                remark: tx.remark,
                hasReimbursement: tx.hasReimbursement,
                sourceId: tx.sourceId,
                isUserModified: tx.isUserModified,
                createdAt: isoString(from: tx.createdAt ?? tx.date),
                updatedAt: isoString(from: tx.updatedAt)
            )
        }
        let doc = UniversalTransactionsDocument(
            format: "balance.transactions",
            schemaVersion: currentSchemaVersion,
            exportedAt: isoString(from: exportedAt),
            currency: "CNY",
            amountUnit: "cents",
            categories: catDTOs,
            scenes: sceneDTOs,
            transactions: txDTOs
        )
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        return try encoder.encode(doc)
    }

    static func buildCSVData(
        transactions: [TransactionRecord],
        categoriesById: [String: CategoryRecord],
        scenesById: [String: LedgerScene],
        includeRemark: Bool
    ) -> Data {
        var lines: [String] = []
        if includeRemark {
            lines.append("账单ID,日期,时间,类型,金额（元）,币种,分类,场景,备注")
        } else {
            lines.append("账单ID,日期,时间,类型,金额（元）,币种,分类,场景")
        }

        for tx in transactions {
            let amountStr = AmountParser.formatFixedTwoDecimals(cents: tx.amount, includeSign: false, includeCurrencySymbol: false)
                .replacingOccurrences(of: ",", with: "")
            let catName = categoriesById[tx.categoryId]?.name ?? "其他"
            let sceneName = tx.sceneId.flatMap { scenesById[$0]?.name } ?? ""
            var cols = [
                csvEscapeSafe(tx.id, protectFormula: true),
                csvEscapeSafe(tx.dateKey, protectFormula: false),
                csvEscapeSafe(timeString(from: tx.date), protectFormula: false),
                csvEscapeSafe(tx.type.displayName, protectFormula: false),
                csvEscapeSafe(amountStr, protectFormula: false),
                "CNY",
                csvEscapeSafe(catName, protectFormula: true),
                csvEscapeSafe(sceneName, protectFormula: true)
            ]
            if includeRemark {
                cols.append(csvEscapeSafe(tx.remark ?? "", protectFormula: true))
            }
            lines.append(cols.joined(separator: ","))
        }

        let csvString = lines.joined(separator: "\r\n")
        var data = Data([0xEF, 0xBB, 0xBF]) // UTF-8 BOM
        data.append(Data(csvString.utf8))
        return data
    }

    static func csvEscapeSafe(_ raw: String, protectFormula: Bool) -> String {
        var value = raw
        if protectFormula, let first = value.first,
           first == "=" || first == "+" || first == "-" || first == "@" || first == "\t" || first == "\r" {
            value = "'" + value
        }
        let needsQuotes = value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")
        if needsQuotes {
            let escaped = value.replacingOccurrences(of: "\"", with: "\"\"")
            return "\"\(escaped)\""
        }
        return value
    }

    // MARK: - Parse & Detect Format

    static func parseAnyImport(
        data: Data,
        existingTransactions: [TransactionRecord],
        existingCategories: [CategoryRecord],
        existingScenes: [LedgerScene]
    ) throws -> (DetectedImportFormat, BackupImportPreview) {
        let clean = stripUtf8Bom(data)
        guard !clean.isEmpty else { throw BackupParseError.emptyFile }

        let jsonObj: Any
        do {
            jsonObj = try JSONSerialization.jsonObject(with: clean, options: [])
        } catch {
            throw BackupParseError.invalidJson(error.localizedDescription)
        }

        if jsonObj is [Any] {
            let existingIds = Set(existingTransactions.map(\.id))
            let legacy = try JsonImportParser.parse(data: clean, existingTransactionIds: existingIds)
            let dates = legacy.validItems.map(\.dateKey).sorted()
            let rangeText = dates.isEmpty ? "无有效日期" : "\(dates.first!) — \(dates.last!)"
            let preview = BackupImportPreview(
                formatLabel: "历史 JSON 数组",
                schemaVersion: 0,
                exportedAt: "-",
                dateRangeText: rangeText,
                totalRecordCount: legacy.validCount + legacy.duplicateCount + legacy.errorCount,
                newTransactionCount: legacy.validCount,
                duplicateCount: legacy.duplicateCount,
                conflictCount: 0,
                errorCount: legacy.errorCount,
                newCategoryCount: 0,
                newSceneCount: 0,
                archivedCategoryCount: 0,
                archivedSceneCount: 0,
                sceneAmbiguityCount: 0,
                errors: legacy.errors,
                canFullRestore: false,
                fullRestoreBlockedReason: "历史 JSON 仅支持合并导入，不支持全量恢复。",
                categoriesToInsert: [],
                scenesToInsert: [],
                transactionsToInsert: [],
                fullRestoreCategories: [],
                fullRestoreScenes: [],
                fullRestoreTransactions: [],
                preferences: nil
            )
            return (.legacyArray(legacy), preview)
        }

        guard let dict = jsonObj as? [String: Any],
              let format = dict["format"] as? String else {
            throw BackupParseError.unsupportedFormat
        }

        let schemaVer = dict["schemaVersion"] as? Int ?? 0
        if schemaVer > currentSchemaVersion {
            throw BackupParseError.unsupportedVersion(schemaVer)
        }
        if schemaVer < 1 {
            throw BackupParseError.corruptedData("缺少有效的 schemaVersion")
        }

        if format == "balance.backup" {
            let doc = try JSONDecoder().decode(BalanceBackupDocument.self, from: clean)
            if doc.currency != "CNY" {
                throw BackupParseError.unsupportedCurrency(doc.currency)
            }
            let preview = planBackupPreview(
                formatLabel: "余白完整备份 (v\(doc.schemaVersion))",
                schemaVersion: doc.schemaVersion,
                exportedAt: doc.exportedAt,
                categories: doc.categories,
                scenes: doc.scenes,
                txInputs: doc.transactions.map {
                    TxInput(id: $0.id, dateKey: $0.dateKey, time: $0.time, typeRaw: $0.type, amount: $0.amount, categoryId: $0.categoryId, sceneId: $0.sceneId, remark: $0.remark, hasReimbursement: $0.hasReimbursement, sourceId: $0.sourceId, isUserModified: $0.isUserModified, createdAt: $0.createdAt, updatedAt: $0.updatedAt)
                },
                preferences: doc.preferences,
                allowFullRestore: true,
                existingTransactions: existingTransactions,
                existingCategories: existingCategories,
                existingScenes: existingScenes
            )
            return (.fullBackup(doc), preview)
        } else if format == "balance.transactions" {
            let doc = try JSONDecoder().decode(UniversalTransactionsDocument.self, from: clean)
            if doc.currency != "CNY" {
                throw BackupParseError.unsupportedCurrency(doc.currency)
            }
            let preview = planBackupPreview(
                formatLabel: "余白通用账单 (v\(doc.schemaVersion))",
                schemaVersion: doc.schemaVersion,
                exportedAt: doc.exportedAt,
                categories: doc.categories,
                scenes: doc.scenes,
                txInputs: doc.transactions.map {
                    TxInput(id: $0.id, dateKey: $0.dateKey, time: $0.time, typeRaw: $0.type, amount: $0.amountCents, categoryId: $0.categoryId, sceneId: $0.sceneId, remark: $0.remark, hasReimbursement: $0.hasReimbursement, sourceId: $0.sourceId, isUserModified: $0.isUserModified, createdAt: $0.createdAt, updatedAt: $0.updatedAt)
                },
                preferences: nil,
                allowFullRestore: false,
                existingTransactions: existingTransactions,
                existingCategories: existingCategories,
                existingScenes: existingScenes
            )
            return (.universalTransactions(doc), preview)
        } else {
            throw BackupParseError.unsupportedFormat
        }
    }

    private struct TxInput {
        let id: String
        let dateKey: String
        let time: String
        let typeRaw: String
        let amount: Int64
        let categoryId: String
        let sceneId: String?
        let remark: String?
        let hasReimbursement: Bool
        let sourceId: String?
        let isUserModified: Bool
        let createdAt: String
        let updatedAt: String
    }

    private static func planBackupPreview(
        formatLabel: String,
        schemaVersion: Int,
        exportedAt: String,
        categories: [BackupCategoryDTO],
        scenes: [BackupSceneDTO],
        txInputs: [TxInput],
        preferences: BackupPreferencesDTO?,
        allowFullRestore: Bool,
        existingTransactions: [TransactionRecord],
        existingCategories: [CategoryRecord],
        existingScenes: [LedgerScene]
    ) -> BackupImportPreview {
        var errors: [ImportRowError] = []
        var restoreBlockedReason: String? = allowFullRestore ? nil : "通用账单仅支持合并导入。"

        // Parse categories & check duplicates
        var seenCatIds = Set<String>()
        var parsedCats: [CategoryRecord] = []
        for (idx, c) in categories.enumerated() {
            guard !c.id.trimmingCharacters(in: .whitespaces).isEmpty,
                  !c.name.trimmingCharacters(in: .whitespaces).isEmpty,
                  let t = TransactionType(rawValue: c.type) else {
                errors.append(ImportRowError(index: idx + 1, key: c.id, reason: "分类字段无效"))
                restoreBlockedReason = "备份中存在无效分类记录"
                continue
            }
            if !seenCatIds.insert(c.id).inserted {
                restoreBlockedReason = "备份中存在重复分类 ID: \(c.id)"
            }
            parsedCats.append(CategoryRecord(id: c.id, name: c.name, type: t, icon: c.icon.isEmpty ? "other" : c.icon, sortOrder: c.sortOrder, archived: c.archived))
        }

        // Parse scenes & check duplicates
        var seenSceneIds = Set<String>()
        var parsedScenes: [LedgerScene] = []
        for (idx, s) in scenes.enumerated() {
            guard !s.id.trimmingCharacters(in: .whitespaces).isEmpty,
                  !s.name.trimmingCharacters(in: .whitespaces).isEmpty else {
                errors.append(ImportRowError(index: idx + 1, key: s.id, reason: "场景字段无效"))
                restoreBlockedReason = "备份中存在无效场景记录"
                continue
            }
            if !seenSceneIds.insert(s.id).inserted {
                restoreBlockedReason = "备份中存在重复场景 ID: \(s.id)"
            }
            let createdDate = date(fromIso: s.createdAt) ?? Date()
            parsedScenes.append(LedgerScene(id: s.id, name: s.name, sortOrder: s.sortOrder, archived: s.archived, createdAt: createdDate))
        }

        let backupCatIds = Set(parsedCats.map(\.id))
        let backupSceneIds = Set(parsedScenes.map(\.id))

        // Parse transactions & check integrity for full restore
        var seenTxIds = Set<String>()
        var parsedTxs: [TransactionRecord] = []
        for (idx, tx) in txInputs.enumerated() {
            let trimmedId = tx.id.trimmingCharacters(in: .whitespaces)
            guard !trimmedId.isEmpty else {
                errors.append(ImportRowError(index: idx + 1, key: nil, reason: "缺少账单 ID"))
                restoreBlockedReason = "备份中存在缺少 ID 的账单"
                continue
            }
            if !seenTxIds.insert(trimmedId).inserted {
                errors.append(ImportRowError(index: idx + 1, key: trimmedId, reason: "文件内存在重复账单 ID"))
                restoreBlockedReason = "备份中存在重复账单 ID"
                continue
            }
            guard let t = TransactionType(rawValue: tx.typeRaw) else {
                errors.append(ImportRowError(index: idx + 1, key: trimmedId, reason: "未知账单类型 \(tx.typeRaw)"))
                restoreBlockedReason = "备份中存在未知账单类型"
                continue
            }
            guard tx.amount >= 0 else {
                errors.append(ImportRowError(index: idx + 1, key: trimmedId, reason: "账单金额不能为负数"))
                restoreBlockedReason = "备份中存在非法金额"
                continue
            }
            guard let txDate = reconstructDate(dateKey: tx.dateKey, time: tx.time) else {
                errors.append(ImportRowError(index: idx + 1, key: trimmedId, reason: "非法日期或时间 \(tx.dateKey) \(tx.time)"))
                restoreBlockedReason = "备份中存在非法日期"
                continue
            }
            if !backupCatIds.contains(tx.categoryId) {
                restoreBlockedReason = "备份中存在失效分类引用 (\(tx.categoryId))"
            }
            if let sid = tx.sceneId, !sid.isEmpty, !backupSceneIds.contains(sid) {
                restoreBlockedReason = "备份中存在失效场景引用 (\(sid))"
            }
            let cDate = date(fromIso: tx.createdAt) ?? txDate
            let uDate = date(fromIso: tx.updatedAt) ?? txDate
            parsedTxs.append(TransactionRecord(
                id: trimmedId,
                date: txDate,
                dateKey: tx.dateKey,
                type: t,
                amount: tx.amount,
                categoryId: tx.categoryId,
                sceneId: (tx.sceneId?.isEmpty == true) ? nil : tx.sceneId,
                remark: tx.remark,
                hasReimbursement: tx.hasReimbursement,
                sourceId: tx.sourceId,
                isUserModified: tx.isUserModified,
                createdAt: cDate,
                updatedAt: uDate
            ))
        }

        // Merge plan against local DB (non-destructive)
        let localCatsById = Dictionary(existingCategories.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        var catIdMap: [String: String] = [:]
        var catsToInsert: [CategoryRecord] = []

        for c in parsedCats {
            if localCatsById[c.id] != nil {
                catIdMap[c.id] = c.id
            } else if let sameNameLocal = existingCategories.first(where: { $0.type == c.type && $0.name == c.name }) {
                catIdMap[c.id] = sameNameLocal.id
            } else {
                catIdMap[c.id] = c.id
                catsToInsert.append(c)
            }
        }

        let localScenesById = Dictionary(existingScenes.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        var sceneIdMap: [String: String] = [:]
        var scenesToInsert: [LedgerScene] = []
        var sceneAmbiguityCount = 0

        for s in parsedScenes {
            if let localById = localScenesById[s.id] {
                sceneIdMap[s.id] = s.id
                if localById.name != s.name {
                    sceneAmbiguityCount += 1
                }
            } else if let sameNameLocal = existingScenes.first(where: { $0.name == s.name }) {
                sceneIdMap[s.id] = sameNameLocal.id
                sceneAmbiguityCount += 1
            } else {
                sceneIdMap[s.id] = s.id
                scenesToInsert.append(s)
            }
        }

        let localTxsById = Dictionary(existingTransactions.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        var txsToInsert: [TransactionRecord] = []
        var duplicateCount = 0
        var conflictCount = 0

        for tx in parsedTxs {
            let mappedCatId = catIdMap[tx.categoryId] ?? DefaultCategories.fallbackCategoryId(for: tx.type)
            let mappedSceneId = tx.sceneId.flatMap { sceneIdMap[$0] }
            let remapped = TransactionRecord(
                id: tx.id,
                date: tx.date,
                dateKey: tx.dateKey,
                type: tx.type,
                amount: tx.amount,
                categoryId: mappedCatId,
                sceneId: mappedSceneId,
                remark: tx.remark,
                hasReimbursement: tx.hasReimbursement,
                sourceId: tx.sourceId,
                isUserModified: tx.isUserModified,
                createdAt: tx.createdAt,
                updatedAt: tx.updatedAt
            )

            if let localTx = localTxsById[tx.id] {
                let sameContent = localTx.dateKey == remapped.dateKey
                    && localTx.type == remapped.type
                    && localTx.amount == remapped.amount
                    && localTx.categoryId == remapped.categoryId
                    && localTx.sceneId == remapped.sceneId
                    && (localTx.remark ?? "") == (remapped.remark ?? "")
                if sameContent {
                    duplicateCount += 1
                } else {
                    conflictCount += 1
                }
            } else {
                txsToInsert.append(remapped)
            }
        }

        let dates = parsedTxs.map(\.dateKey).sorted()
        let rangeText = dates.isEmpty ? "无账单记录" : "\(dates.first!) — \(dates.last!)"

        return BackupImportPreview(
            formatLabel: formatLabel,
            schemaVersion: schemaVersion,
            exportedAt: exportedAt,
            dateRangeText: rangeText,
            totalRecordCount: txInputs.count,
            newTransactionCount: txsToInsert.count,
            duplicateCount: duplicateCount,
            conflictCount: conflictCount,
            errorCount: errors.count,
            newCategoryCount: catsToInsert.count,
            newSceneCount: scenesToInsert.count,
            archivedCategoryCount: parsedCats.filter(\.archived).count,
            archivedSceneCount: parsedScenes.filter(\.archived).count,
            sceneAmbiguityCount: sceneAmbiguityCount,
            errors: errors,
            canFullRestore: allowFullRestore && restoreBlockedReason == nil,
            fullRestoreBlockedReason: restoreBlockedReason,
            categoriesToInsert: catsToInsert,
            scenesToInsert: scenesToInsert,
            transactionsToInsert: txsToInsert,
            fullRestoreCategories: parsedCats,
            fullRestoreScenes: parsedScenes,
            fullRestoreTransactions: parsedTxs,
            preferences: preferences
        )
    }
}
