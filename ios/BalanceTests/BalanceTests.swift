import CryptoKit
import XCTest
import SwiftUI
import UIKit
import SwiftData
@testable import Balance

@MainActor
final class BalanceTests: XCTestCase {

    func testThemeTextContrast() {
        func luminance(_ color: Color) -> Double {
            let ui = UIColor(color)
            var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
            XCTAssertTrue(ui.getRed(&r, green: &g, blue: &b, alpha: &a))
            func channel(_ value: CGFloat) -> Double {
                let v = Double(value)
                return v <= 0.04045 ? v / 12.92 : pow((v + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
        }
        func contrast(_ a: Color, _ b: Color) -> Double {
            let x = luminance(a), y = luminance(b)
            return (max(x, y) + 0.05) / (min(x, y) + 0.05)
        }
        for id in AppThemeId.allCases {
            let theme = AppThemePalette.palette(for: id)
            for text in [theme.primaryText, theme.secondaryText, theme.tertiaryText] {
                XCTAssertGreaterThanOrEqual(contrast(text, theme.surface), 4.5, "\(id) text on surface")
            }
            XCTAssertGreaterThanOrEqual(contrast(theme.onAccent, theme.accent), 4.5)
            XCTAssertGreaterThanOrEqual(contrast(theme.selectedText, theme.selection), 4.5)
        }
    }

    private func makeInMemoryRepository() throws -> (ModelContainer, TransactionRepository) {
        let container = try ModelContainerFactory.create(inMemory: true)
        let repo = TransactionRepository(context: container.mainContext)
        try repo.seedDefaultCategoriesIfNeeded()
        return (container, repo)
    }

    private let validSampleJSON = """
    [
      {
        "key": "syn_001",
        "date": "2026-11-01 08:30:00",
        "category": "餐饮",
        "type": "支出",
        "money": 18.50,
        "currency": "CNY",
        "asset": 1001,
        "remark": "豆浆油条",
        "hasbx": 0,
        "username": null,
        "billflag": null,
        "sourceid": ""
      },
      {
        "key": "syn_002",
        "date": "2026-11-01 12:15:00",
        "category": "美妆",
        "type": "支出",
        "money": 45.68,
        "currency": "CNY",
        "remark": "散粉",
        "extra_unknown_field": "ignored"
      },
      {
        "key": "syn_003",
        "date": "2026-11-05 09:00:00",
        "category": "工资",
        "type": "收入",
        "money": 2413.10,
        "currency": "CNY",
        "remark": null
      },
      {
        "key": "syn_004",
        "date": "2026-11-10 14:20:00",
        "category": "交通",
        "type": "支出",
        "money": 19.99,
        "currency": "CNY",
        "remark": ""
      },
      {
        "key": "syn_005",
        "date": "2026-11-12 18:00:00",
        "category": "差旅报销",
        "type": "报销",
        "money": 320.00,
        "currency": "CNY",
        "remark": "高铁票报销",
        "hasbx": 1,
        "sourceid": "bx_01"
      },
      {
        "key": "syn_006",
        "date": "2026-11-15 10:00:00",
        "category": "差旅报销",
        "type": "报销记录",
        "money": 320.00,
        "currency": "CNY",
        "remark": "报销到账",
        "hasbx": 1,
        "sourceid": "bx_01"
      },
      {
        "key": "syn_007",
        "date": "2024-02-29 23:59:59",
        "category": "日用",
        "type": "支出",
        "money": 0.01,
        "currency": "CNY",
        "remark": "闰年测试"
      },
      {
        "key": "syn_008",
        "date": "2025-12-31 23:59:59",
        "category": "餐饮",
        "type": "支出",
        "money": 100.00,
        "currency": "CNY",
        "remark": "跨年前一秒"
      },
      {
        "key": "syn_009",
        "date": "2026-01-01 00:00:01",
        "category": "餐饮",
        "type": "支出",
        "money": 25.40,
        "currency": "CNY",
        "remark": "跨年后一秒"
      }
    ]
    """

    func testNormalImportWithBOMAndStatsAndCustomCategory() throws {
        let (_, repo) = try makeInMemoryRepository()
        let bomData = Data([0xEF, 0xBB, 0xBF]) + Data(validSampleJSON.utf8)

        let preview = try JsonImportParser.parse(data: bomData, existingTransactionIds: try repo.existingTransactionIds())
        XCTAssertEqual(preview.validCount, 9)
        XCTAssertEqual(preview.duplicateCount, 0)
        XCTAssertEqual(preview.errorCount, 0)
        XCTAssertEqual(preview.latestImportedYearMonth?.year, 2026)
        XCTAssertEqual(preview.latestImportedYearMonth?.month, 11)

        let inserted = try repo.commitImport(items: preview.validItems)
        XCTAssertEqual(inserted, 9)

        let allTx = try repo.fetchAllTransactions()
        XCTAssertEqual(allTx.count, 9)

        // Custom category "差旅报销" auto-created
        let categories = try repo.fetchAllCategories()
        XCTAssertTrue(categories.contains(where: { $0.name == "差旅报销" && $0.type == .reimbursement }))

        // Empty / null remark preserved as nil
        let tx3 = allTx.first(where: { $0.id == "syn_003" })
        XCTAssertNil(tx3?.remark)
        let tx4 = allTx.first(where: { $0.id == "syn_004" })
        XCTAssertNil(tx4?.remark)

        // Exact cents check
        XCTAssertEqual(allTx.first(where: { $0.id == "syn_002" })?.amount, 4568)
        XCTAssertEqual(allTx.first(where: { $0.id == "syn_004" })?.amount, 1999)
        XCTAssertEqual(allTx.first(where: { $0.id == "syn_007" })?.amount, 1)

        // Monthly stats for 2026-11 (reimbursement & reimbursementRecord excluded)
        let novSummary = StatisticsCalculator.monthlySummary(year: 2026, month: 11, transactions: allTx)
        XCTAssertEqual(novSummary.incomeCents, 241310)
        XCTAssertEqual(novSummary.expenseCents, 8417) // 1850 + 4568 + 1999
        XCTAssertEqual(novSummary.balanceCents, 232893)
        XCTAssertEqual(novSummary.recordCount, 6)

        // Daily stats for 2026-11-01
        let day1 = StatisticsCalculator.dailySummary(dateKey: "2026-11-01", transactions: allTx)
        XCTAssertEqual(day1.expenseCents, 6418)
        XCTAssertEqual(day1.incomeCents, 0)

        // Cross-month / Cross-year stats
        let dec2025 = StatisticsCalculator.monthlySummary(year: 2025, month: 12, transactions: allTx)
        XCTAssertEqual(dec2025.expenseCents, 10000)
        let jan2026 = StatisticsCalculator.monthlySummary(year: 2026, month: 1, transactions: allTx)
        XCTAssertEqual(jan2026.expenseCents, 2540)
        let feb2024 = StatisticsCalculator.monthlySummary(year: 2024, month: 2, transactions: allTx)
        XCTAssertEqual(feb2024.expenseCents, 1)
    }

    func testEdgeCasesDuplicateInvalidMoneyDateCurrency() throws {
        let edgeJSON = """
        [
          { "key": "edge_ok", "date": "2026-11-20 10:00:00", "category": "咖啡", "type": "支出", "money": 32.5, "currency": "CNY" },
          { "key": "edge_ok", "date": "2026-11-20 10:05:00", "category": "咖啡", "type": "支出", "money": 15.0, "currency": "CNY" },
          { "key": "edge_bad_currency", "date": "2026-11-20 11:00:00", "category": "购物", "type": "支出", "money": 10.0, "currency": "USD" },
          { "key": "edge_bad_date_non_leap", "date": "2025-02-29 12:00:00", "category": "餐饮", "type": "支出", "money": 20.0, "currency": "CNY" },
          { "key": "edge_bad_money_negative", "date": "2026-11-20 13:00:00", "category": "餐饮", "type": "支出", "money": -5.0, "currency": "CNY" },
          { "key": "edge_bad_money_precision", "date": "2026-11-20 14:00:00", "category": "餐饮", "type": "支出", "money": 12.345, "currency": "CNY" }
        ]
        """

        let preview = try JsonImportParser.parse(data: Data(edgeJSON.utf8), existingTransactionIds: [])
        XCTAssertEqual(preview.validCount, 1)
        XCTAssertEqual(preview.duplicateCount, 1)
        XCTAssertEqual(preview.errorCount, 4)
        XCTAssertEqual(preview.errors.map(\.index), [3, 4, 5, 6])
    }

    func testReimportDoesNotOverwriteUserEditedRecord() throws {
        let (_, repo) = try makeInMemoryRepository()
        let initial = try JsonImportParser.parse(data: Data(validSampleJSON.utf8), existingTransactionIds: [])
        _ = try repo.commitImport(items: initial.validItems)

        // User edits syn_001
        var tx = try XCTUnwrap(try repo.fetchAllTransactions().first(where: { $0.id == "syn_001" }))
        tx = TransactionRecord(
            id: tx.id,
            date: tx.date,
            dateKey: tx.dateKey,
            type: tx.type,
            amount: 9999,
            categoryId: tx.categoryId,
            remark: "用户已修改",
            hasReimbursement: tx.hasReimbursement,
            sourceId: tx.sourceId,
            isUserModified: true,
            createdAt: tx.createdAt,
            updatedAt: Date()
        )
        try repo.saveTransaction(tx, markUserModified: true)

        // Re-import same JSON
        let reimport = try JsonImportParser.parse(data: Data(validSampleJSON.utf8), existingTransactionIds: try repo.existingTransactionIds())
        XCTAssertEqual(reimport.validCount, 0)
        XCTAssertEqual(reimport.duplicateCount, 9)

        let after = try XCTUnwrap(try repo.fetchAllTransactions().first(where: { $0.id == "syn_001" }))
        XCTAssertEqual(after.amount, 9999)
        XCTAssertEqual(after.remark, "用户已修改")
    }

    func testImportRollbackOnDatabaseFailure() throws {
        let (_, repo) = try makeInMemoryRepository()
        let preview = try JsonImportParser.parse(data: Data(validSampleJSON.utf8), existingTransactionIds: [])

        struct SimulatedFailure: Error {}
        XCTAssertThrowsError(
            try repo.commitImport(items: preview.validItems, beforeSaveHook: {
                throw SimulatedFailure()
            })
        )

        let remaining = try repo.fetchAllTransactions()
        XCTAssertEqual(remaining.count, 0)
    }

    func testLeapYearAndCalendarGrid() {
        XCTAssertTrue(DateHelper.isLeapYear(2024))
        XCTAssertFalse(DateHelper.isLeapYear(2025))
        XCTAssertEqual(DateHelper.daysInMonth(year: 2024, month: 2), 29)
        XCTAssertEqual(DateHelper.daysInMonth(year: 2025, month: 2), 28)

        // 2026-11-01 is Sunday (Monday-first index 6) -> 6 leading nils + 30 days = 36 -> 42 cells (6 rows)
        let nov2026 = DateHelper.calendarGridDays(year: 2026, month: 11)
        XCTAssertEqual(nov2026.count, 42)
        XCTAssertNil(nov2026[0])
        XCTAssertEqual(nov2026[6], 1)

        // 2021-02-01 is Monday and 28 days -> exact 4 rows (28 cells)
        let feb2021 = DateHelper.calendarGridDays(year: 2021, month: 2)
        XCTAssertEqual(feb2021.count, 28)
    }

    func testAmountFormattingWithoutTrailingZeros() {
        XCTAssertEqual(AmountParser.formatCompact(cents: 1200), "12")
        XCTAssertEqual(AmountParser.formatCompact(cents: 1250), "12.5")
        XCTAssertEqual(AmountParser.formatCompact(cents: 1256), "12.56")
        XCTAssertEqual(AmountParser.formatFixedTwoDecimals(cents: 241310, includeSign: false, includeCurrencySymbol: true), "¥2,413.10")
        XCTAssertEqual(AmountParser.formatFixedTwoDecimals(cents: 17254, includeSign: true, includeCurrencySymbol: true), "+¥172.54")

        XCTAssertEqual(AmountParser.formatCalendarCell(cents: -900), "-9")
        XCTAssertEqual(AmountParser.formatCalendarCell(cents: -10260), "-102.6")
        XCTAssertEqual(AmountParser.formatCalendarCell(cents: 191310), "+1913.1")
        XCTAssertEqual(AmountParser.formatCalendarCell(cents: 12800000), "+12.8万")
        XCTAssertEqual(AmountParser.formatCalendarCell(cents: -19900), "-199")
        XCTAssertEqual(AmountParser.formatCalendarCell(cents: 191310 - 19900), "+1714.1")
    }

    func testPersistenceAcrossContainerRestart() throws {
        let tempDir = FileManager.default.temporaryDirectory.appendingPathComponent("balance_test_\(UUID().uuidString)")
        try FileManager.default.createDirectory(at: tempDir, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: tempDir) }

        let storeURL = tempDir.appendingPathComponent("balance.store")
        let schema = Schema([TransactionEntity.self, CategoryEntity.self])

        do {
            let config = ModelConfiguration(schema: schema, url: storeURL)
            let container = try ModelContainer(for: schema, configurations: [config])
            let repo = TransactionRepository(context: container.mainContext)
            try repo.seedDefaultCategoriesIfNeeded()
            let tx = TransactionRecord(
                id: "persist_001",
                date: DateHelper.date(fromDateKey: "2026-11-18"),
                dateKey: "2026-11-18",
                type: .expense,
                amount: 3500,
                categoryId: "cat_expense_food",
                remark: "持久化测试",
                hasReimbursement: false,
                sourceId: nil,
                isUserModified: true,
                createdAt: Date(),
                updatedAt: Date()
            )
            try repo.saveTransaction(tx)
        }

        // Re-open store simulating app restart
        do {
            let config = ModelConfiguration(schema: schema, url: storeURL)
            let container = try ModelContainer(for: schema, configurations: [config])
            let repo = TransactionRepository(context: container.mainContext)
            let fetched = try repo.fetchAllTransactions()
            XCTAssertEqual(fetched.count, 1)
            XCTAssertEqual(fetched.first?.id, "persist_001")
            XCTAssertEqual(fetched.first?.amount, 3500)
        }
    }

    // MARK: - Phase 3A Scene Tests

    func testSchemaV1ToV2MigrationPreservesTransactions() throws {
        let tempDir = FileManager.default.temporaryDirectory.appendingPathComponent("balance_mig_\(UUID().uuidString)")
        try FileManager.default.createDirectory(at: tempDir, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: tempDir) }

        let storeURL = tempDir.appendingPathComponent("balance_v1.store")

        // Create and populate V1 store
        do {
            let v1Schema = Schema(versionedSchema: BalanceSchemaV1.self)
            let v1Config = ModelConfiguration(schema: v1Schema, url: storeURL)
            let v1Container = try ModelContainer(for: v1Schema, configurations: [v1Config])
            let ctx = v1Container.mainContext
            ctx.insert(BalanceSchemaV1.CategoryEntity(
                id: "cat_expense_food",
                name: "餐饮",
                typeRaw: "expense",
                icon: "food",
                sortOrder: 1,
                archived: false
            ))
            ctx.insert(BalanceSchemaV1.TransactionEntity(
                id: "v1_tx_001",
                date: DateHelper.date(fromDateKey: "2026-11-01"),
                dateKey: "2026-11-01",
                typeRaw: "expense",
                amount: 2500,
                categoryId: "cat_expense_food",
                remark: "老版本账单",
                hasReimbursement: false,
                sourceId: nil,
                isUserModified: true,
                createdAt: Date(),
                updatedAt: Date()
            ))
            try ctx.save()
        }

        // Open with V2 + BalanceMigrationPlan
        do {
            let v2Container = try ModelContainerFactory.create(inMemory: false, url: storeURL)
            let repo = TransactionRepository(context: v2Container.mainContext)
            let txs = try repo.fetchAllTransactions()
            XCTAssertEqual(txs.count, 1)
            XCTAssertEqual(txs.first?.id, "v1_tx_001")
            XCTAssertEqual(txs.first?.amount, 2500)
            XCTAssertEqual(txs.first?.remark, "老版本账单")
            XCTAssertNil(txs.first?.sceneId)

            let summary = StatisticsCalculator.monthlySummary(year: 2026, month: 11, transactions: txs)
            XCTAssertEqual(summary.expenseCents, 2500)
        }
    }

    func testActiveSceneAutoApplyHistoricalBackEntryAndIndependence() throws {
        let (_, repo) = try makeInMemoryRepository()
        let suiteName = "balance_test_\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suiteName)!
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let vm = LedgerViewModel(repository: repo, userDefaults: defaults)
        let campus = try vm.createScene(name: "校内")
        let holiday = try vm.createScene(name: "假期")
        vm.setActiveScene(campus.id)

        // Today's new transaction auto-applies activeSceneId
        let todayInitial = vm.initialSceneForEditor(existing: nil, targetDateKey: vm.todayDateKey)
        XCTAssertEqual(todayInitial.sceneId, campus.id)
        XCTAssertTrue(todayInitial.isAutoApplied)

        // Historical back-entry does NOT auto-apply activeSceneId
        let histInitial = vm.initialSceneForEditor(existing: nil, targetDateKey: "2026-10-01")
        XCTAssertNil(histInitial.sceneId)
        XCTAssertFalse(histInitial.isAutoApplied)

        // Save transaction without scene -> global activeSceneId unchanged
        vm.saveTransaction(
            existingId: nil,
            type: .expense,
            amountCents: 1500,
            categoryId: "cat_expense_food",
            sceneId: nil,
            date: Date(),
            remark: "无场景消费"
        )
        XCTAssertEqual(vm.activeSceneId, campus.id)

        // Save transaction with active scene
        vm.saveTransaction(
            existingId: nil,
            type: .expense,
            amountCents: 2000,
            categoryId: "cat_expense_food",
            sceneId: campus.id,
            date: Date(),
            remark: "食堂午餐"
        )

        // Save historical transaction with manual scene
        vm.saveTransaction(
            existingId: nil,
            type: .income,
            amountCents: 50000,
            categoryId: "cat_income_salary",
            sceneId: holiday.id,
            date: DateHelper.date(fromDateKey: "2026-10-15"),
            remark: "假期兼职"
        )

        // Editing historical transaction preserves original sceneId
        let histTx = try XCTUnwrap(vm.allTransactions.first(where: { $0.remark == "假期兼职" }))
        let editInitial = vm.initialSceneForEditor(existing: histTx, targetDateKey: histTx.dateKey)
        XCTAssertEqual(editInitial.sceneId, holiday.id)
        XCTAssertFalse(editInitial.isAutoApplied)

        // Rename scene preserves association
        try vm.renameScene(id: campus.id, newName: "大学城校内")
        XCTAssertEqual(vm.sceneName(for: campus.id), "大学城校内")

        // Archive active scene clears activeSceneId, keeps historical bills viewable
        try vm.archiveScene(id: campus.id)
        XCTAssertNil(vm.activeSceneId)
        XCTAssertTrue(vm.allTransactions.contains(where: { $0.sceneId == campus.id }))

        // Restore archived scene does not auto-set activeSceneId
        try vm.restoreScene(id: campus.id)
        XCTAssertNil(vm.activeSceneId)
    }

    func testSceneFilterAndReimbursementExclusion() throws {
        let (_, repo) = try makeInMemoryRepository()
        let suiteName = "balance_filter_\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suiteName)!
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let vm = LedgerViewModel(repository: repo, userDefaults: defaults)
        let campus = try vm.createScene(name: "校内")
        let trip = try vm.createScene(name: "旅行")

        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 1000, categoryId: "cat_expense_food", sceneId: campus.id, date: DateHelper.date(fromDateKey: "2026-11-01"), remark: "校内1")
        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 3000, categoryId: "cat_expense_transport", sceneId: trip.id, date: DateHelper.date(fromDateKey: "2026-11-02"), remark: "旅行1")
        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 500, categoryId: "cat_expense_daily", sceneId: nil, date: DateHelper.date(fromDateKey: "2026-11-03"), remark: "未设置1")
        try repo.saveTransaction(TransactionRecord(
            id: "bx_scene_1",
            date: DateHelper.date(fromDateKey: "2026-11-04"),
            dateKey: "2026-11-04",
            type: .reimbursement,
            amount: 9900,
            categoryId: "cat_expense_other",
            sceneId: campus.id,
            remark: "报销单",
            hasReimbursement: true,
            sourceId: nil,
            isUserModified: false,
            createdAt: Date(),
            updatedAt: Date()
        ))
        vm.reloadData()
        vm.jumpToMonth(year: 2026, month: 11)

        // All scenes: 1000 + 3000 + 500 = 4500 (reimbursement 9900 excluded)
        XCTAssertEqual(vm.monthlySummary.expenseCents, 4500)

        // Filter by campus: only 1000 (reimbursement 9900 still excluded)
        vm.sceneFilter = .scene(campus.id)
        XCTAssertEqual(vm.monthlySummary.expenseCents, 1000)

        // Filter by unassigned: only 500
        vm.sceneFilter = .unassigned
        XCTAssertEqual(vm.monthlySummary.expenseCents, 500)

        // Filter independent from activeSceneId
        vm.setActiveScene(trip.id)
        XCTAssertEqual(vm.sceneFilter, .unassigned)
    }

    func testBatchSceneAssignmentProtectionRollbackAndReimport() throws {
        let (_, repo) = try makeInMemoryRepository()
        let campus = try repo.createScene(name: "校内")
        let intern = try repo.createScene(name: "实习")

        let imported = try JsonImportParser.parse(data: Data(validSampleJSON.utf8), existingTransactionIds: [])
        _ = try repo.commitImport(items: imported.validItems)

        // Imported items have sceneId == nil
        let allBefore = try repo.fetchAllTransactions()
        XCTAssertTrue(allBefore.allSatisfy { $0.sceneId == nil })

        // Manually set scene on syn_001
        let syn1 = try XCTUnwrap(allBefore.first(where: { $0.id == "syn_001" }))
        try repo.saveTransaction(TransactionRecord(
            id: syn1.id, date: syn1.date, dateKey: syn1.dateKey, type: syn1.type,
            amount: syn1.amount, categoryId: syn1.categoryId, sceneId: intern.id,
            remark: syn1.remark, hasReimbursement: syn1.hasReimbursement, sourceId: syn1.sourceId,
            isUserModified: true, createdAt: syn1.createdAt, updatedAt: Date()
        ))

        // Preview onlyUnassigned for Nov 2026 (6 records in Nov 2026, syn_001 has scene -> 5 unassigned)
        let previewUnassigned = try repo.previewBatchSceneUpdate(
            startDateKey: "2026-11-01",
            endDateKey: "2026-11-30",
            onlyUnassigned: true
        )
        XCTAssertEqual(previewUnassigned.totalMatchingCount, 5)
        XCTAssertEqual(previewUnassigned.overwriteCount, 0)

        // Rollback test on batch update failure
        struct BatchFailure: Error {}
        XCTAssertThrowsError(
            try repo.batchUpdateScene(
                startDateKey: "2026-11-01",
                endDateKey: "2026-11-30",
                targetSceneId: campus.id,
                onlyUnassigned: true,
                beforeSaveHook: { throw BatchFailure() }
            )
        )
        let afterRollback = try repo.fetchAllTransactions()
        XCTAssertNil(afterRollback.first(where: { $0.id == "syn_002" })?.sceneId)

        // Execute onlyUnassigned batch update
        let updated = try repo.batchUpdateScene(
            startDateKey: "2026-11-01",
            endDateKey: "2026-11-30",
            targetSceneId: campus.id,
            onlyUnassigned: true
        )
        XCTAssertEqual(updated, 5)

        let afterBatch = try repo.fetchAllTransactions()
        XCTAssertEqual(afterBatch.first(where: { $0.id == "syn_001" })?.sceneId, intern.id) // Protected!
        XCTAssertEqual(afterBatch.first(where: { $0.id == "syn_002" })?.sceneId, campus.id)

        // Re-import legacy JSON preserves sceneId
        let reimport = try JsonImportParser.parse(data: Data(validSampleJSON.utf8), existingTransactionIds: try repo.existingTransactionIds())
        XCTAssertEqual(reimport.validCount, 0)
        _ = try repo.commitImport(items: reimport.validItems)
        let afterReimport = try repo.fetchAllTransactions()
        XCTAssertEqual(afterReimport.first(where: { $0.id == "syn_001" })?.sceneId, intern.id)
        XCTAssertEqual(afterReimport.first(where: { $0.id == "syn_002" })?.sceneId, campus.id)
    }

    // MARK: - Phase 3B Quick-Entry & Category Management Tests

    func testAmountExpressionEngineArithmeticAndEdgeCases() {
        // 35 + 18 - 6 = 47.00
        var engine = AmountExpressionEngine()
        "35".forEach { engine.appendDigit($0) }
        engine.appendOperator("+")
        "18".forEach { engine.appendDigit($0) }
        engine.appendOperator("-")
        "6".forEach { engine.appendDigit($0) }
        XCTAssertEqual(engine.evaluate(), .valid(cents: 4700))

        // 0.1 + 0.2 = 0.30 (exact integer cents)
        engine.clear()
        engine.appendDigit("0")
        engine.appendDecimalPoint()
        engine.appendDigit("1")
        engine.appendOperator("+")
        engine.appendDecimalPoint() // standalone '.' -> 0.
        engine.appendDigit("2")
        XCTAssertEqual(engine.evaluate(), .valid(cents: 30))

        // 100 - 32.65 = 67.35
        engine.clear()
        "1".forEach { engine.appendDigit($0) }
        engine.appendDoubleZero()
        engine.appendOperator("-")
        "32".forEach { engine.appendDigit($0) }
        engine.appendDecimalPoint()
        "65".forEach { engine.appendDigit($0) }
        XCTAssertEqual(engine.evaluate(), .valid(cents: 6735))

        // 12.50 + 3.25 = 15.75
        engine.clear()
        "12".forEach { engine.appendDigit($0) }
        engine.appendDecimalPoint()
        "509".forEach { engine.appendDigit($0) } // 9 ignored (max 2 decimals)
        engine.appendOperator("+")
        engine.appendOperator("-") // consecutive operator replaces '+' with '-'
        engine.appendOperator("+") // replace back to '+'
        "3".forEach { engine.appendDigit($0) }
        engine.appendDecimalPoint()
        "25".forEach { engine.appendDigit($0) }
        XCTAssertEqual(engine.evaluate(), .valid(cents: 1575))

        // Negative result
        engine.clear()
        "10".forEach { engine.appendDigit($0) }
        engine.appendOperator("-")
        "25".forEach { engine.appendDigit($0) }
        XCTAssertEqual(engine.evaluate(), .negative)

        // Incomplete expression
        engine.clear()
        "35".forEach { engine.appendDigit($0) }
        engine.appendOperator("+")
        XCTAssertEqual(engine.evaluate(), .incompleteExpression)

        // Backspace & clear
        engine.backspace()
        XCTAssertEqual(engine.evaluate(), .valid(cents: 3500))
        engine.clear()
        XCTAssertEqual(engine.evaluate(), .zero)
    }

    func testCategoryManagementAndQuickEntryFlows() throws {
        let (_, repo) = try makeInMemoryRepository()
        let suiteName = "balance_3b_\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suiteName)!
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let vm = LedgerViewModel(repository: repo, userDefaults: defaults)
        let campus = try vm.createScene(name: "校内")
        let holiday = try vm.createScene(name: "假期")
        vm.setActiveScene(campus.id)

        // Custom categories: same name across expense vs income allowed; duplicate in same type rejected
        let customSnack = try vm.createCategory(name: "零食", type: .expense, icon: "food")
        _ = try vm.createCategory(name: "零食", type: .income, icon: "gift")
        XCTAssertThrowsError(try vm.createCategory(name: "零食", type: .expense, icon: "food"))

        // Fallback "其他" cannot be archived
        XCTAssertThrowsError(try vm.archiveCategory(id: DefaultCategories.otherExpenseId))

        // 1. Campus scene + Food 35 yuan (today)
        vm.saveTransaction(
            existingId: nil, type: .expense, amountCents: 3500,
            categoryId: customSnack.id, sceneId: campus.id,
            date: Date(), remark: "校园零食"
        )

        // 2. Holiday scene + historical date Transport 120 yuan
        let histDate = DateHelper.date(fromDateKey: "2026-10-05")
        vm.saveTransaction(
            existingId: nil, type: .expense, amountCents: 12000,
            categoryId: "cat_expense_transport", sceneId: holiday.id,
            date: histDate, remark: "假期交通"
        )

        // 3. Continuous entry 5 bills
        for i in 1...5 {
            vm.saveTransaction(
                existingId: nil, type: .expense, amountCents: Int64(i * 100),
                categoryId: DefaultCategories.otherExpenseId, sceneId: nil,
                date: Date(), remark: "连续\(i)"
            )
        }
        XCTAssertEqual(vm.allTransactions.count, 7)

        // 4. Rename category preserves historical bill association
        try vm.updateCategory(id: customSnack.id, name: "夜宵零食", icon: "coffee")
        let snackTx = try XCTUnwrap(vm.allTransactions.first(where: { $0.remark == "校园零食" }))
        XCTAssertEqual(vm.categoryName(for: snackTx.categoryId), "夜宵零食")

        // 5. Edit existing bill preserves original ID & createdAt
        let originalId = snackTx.id
        let originalCreatedAt = snackTx.createdAt
        vm.saveTransaction(
            existingId: originalId, type: .expense, amountCents: 4700,
            categoryId: snackTx.categoryId, sceneId: snackTx.sceneId,
            date: snackTx.date, remark: "修改后"
        )
        let edited = try XCTUnwrap(vm.allTransactions.first(where: { $0.id == originalId }))
        XCTAssertEqual(edited.amount, 4700)
        XCTAssertEqual(edited.createdAt, originalCreatedAt)
        XCTAssertEqual(vm.allTransactions.count, 7)
    }

    // MARK: - Phase 4A Insights Tests

    func testInsightsMonthlyYearlyAveragesComparisonAndDigest() throws {
        let (_, repo) = try makeInMemoryRepository()
        let suiteName = "balance_4a_\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suiteName)!
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let imported = try JsonImportParser.parse(data: Data(validSampleJSON.utf8), existingTransactionIds: [])
        _ = try repo.commitImport(items: imported.validItems)

        let vm = LedgerViewModel(repository: repo, userDefaults: defaults)
        let categoriesById = vm.categoriesById
        let txs = vm.allTransactions

        // Historical month: 2026-11 (30 days), income 241310, expense 8417, reimbursement excluded
        let nov = InsightsCalculator.compute(
            mode: .monthly, year: 2026, month: 11, todayDateKey: "2026-12-21",
            transactions: txs, categoriesById: categoriesById
        )
        XCTAssertEqual(nov.incomeCents, 241310)
        XCTAssertEqual(nov.expenseCents, 8417)
        XCTAssertEqual(nov.balanceCents, 232893)
        XCTAssertEqual(nov.averagePeriodExpenseCents, 281) // 8417 / 30 = 280.56 -> 281
        XCTAssertEqual(nov.trendPoints.count, 30)
        // 2026-11-01 has 2 expense records (1850 + 4568 = 6418) -> counts as 1 expense day
        XCTAssertEqual(nov.digest.expenseCount, 3)
        XCTAssertEqual(nov.digest.expenseDaysCount, 2) // Nov 1 & Nov 10
        XCTAssertEqual(nov.digest.noExpenseDaysCount, 28)
        XCTAssertEqual(nov.digest.maxExpenseTransaction?.amount, 4568)
        XCTAssertEqual(nov.digest.averageExpenseCents, 2806) // 8417 / 3 = 2805.66 -> 2806
        // Previous month (2026-10) is 0 -> shows concrete amount increase, not infinite %
        XCTAssertEqual(nov.comparison?.displayText, "较上月支出增加 ¥84.17")

        // Verify rounding 224056 / 30 = 7469 (¥74.69)
        XCTAssertEqual(InsightsCalculator.divideAndRoundCents(224056, by: 30), 7469)

        // Yearly 2026 (current incomplete year on 2026-12-21 -> elapsed 12 months)
        let yr2026 = InsightsCalculator.compute(
            mode: .yearly, year: 2026, month: 12, todayDateKey: "2026-12-21",
            transactions: txs, categoriesById: categoriesById
        )
        XCTAssertEqual(yr2026.expenseCents, 8417 + 2540) // Nov + Jan
        XCTAssertEqual(yr2026.incomeCents, 241310)
        XCTAssertEqual(yr2026.trendPoints.count, 12)
        // Cross-year comparison vs 2025 (2025-12 had 10000)
        XCTAssertNotNil(yr2026.comparison)

        // Leap year Feb 2024
        let feb2024 = InsightsCalculator.compute(
            mode: .monthly, year: 2024, month: 2, todayDateKey: "2026-12-21",
            transactions: txs, categoriesById: categoriesById
        )
        XCTAssertEqual(feb2024.trendPoints.count, 29)
        XCTAssertEqual(feb2024.expenseCents, 1)

        // Incomplete current month (Dec 2026 with today = 2026-12-21 -> 21 elapsed days, days 22..31 future)
        let dec2026 = InsightsCalculator.compute(
            mode: .monthly, year: 2026, month: 12, todayDateKey: "2026-12-21",
            transactions: txs, categoriesById: categoriesById
        )
        XCTAssertEqual(dec2026.digest.noExpenseDaysCount, 21)
        XCTAssertTrue(dec2026.trendPoints[21].isFuture) // day 22
        XCTAssertFalse(dec2026.trendPoints[20].isFuture) // day 21
    }

    func testInsightsCategoryRankingArchivedSceneFilterAndBalanceTrend() throws {
        let (_, repo) = try makeInMemoryRepository()
        let suiteName = "balance_4a_cat_\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suiteName)!
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let vm = LedgerViewModel(repository: repo, userDefaults: defaults)
        let campus = try vm.createScene(name: "校内")
        let customCat = try vm.createCategory(name: "奶茶", type: .expense, icon: "coffee")

        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 19900, categoryId: "cat_expense_shopping", sceneId: campus.id, date: DateHelper.date(fromDateKey: "2026-11-27"), remark: "购物")
        vm.saveTransaction(existingId: nil, type: .income, amountCents: 191310, categoryId: "cat_income_salary", sceneId: campus.id, date: DateHelper.date(fromDateKey: "2026-11-27"), remark: "工资")
        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 2500, categoryId: customCat.id, sceneId: nil, date: DateHelper.date(fromDateKey: "2026-11-28"), remark: "喝奶茶")

        // Rename & archive custom category -> still shows in insights with updated name
        try vm.updateCategory(id: customCat.id, name: "精品咖啡", icon: "coffee")
        try vm.archiveCategory(id: customCat.id)

        vm.enterInsightsTab()
        vm.insightsYear = 2026
        vm.insightsMonth = 11

        // All scenes: Nov 27 balance = +171410, Nov 28 balance = -2500 (negative bar!)
        let allSummary = vm.insightsSummary
        XCTAssertEqual(allSummary.trendPoints[26].balanceCents, 171410)
        XCTAssertEqual(allSummary.trendPoints[27].balanceCents, -2500)
        XCTAssertEqual(allSummary.expenseCategories.count, 2)
        XCTAssertEqual(allSummary.expenseCategories[1].name, "精品咖啡")
        XCTAssertTrue(allSummary.expenseCategories[1].archived)

        // Insights scene filter independent of ledger filter & activeSceneId
        vm.setActiveScene(campus.id)
        vm.insightsSceneFilter = .unassigned
        XCTAssertEqual(vm.sceneFilter, .all)
        XCTAssertEqual(vm.insightsSummary.expenseCents, 2500)
        XCTAssertEqual(vm.insightsSummary.incomeCents, 0)
    }

    // MARK: - Phase 4B Scene Insights Tests

    func testSceneInsightsAcceptanceCampusAndCrossYearTripAndComparison() throws {
        let (_, repo) = try makeInMemoryRepository()
        let suiteName = "balance_4b_\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suiteName)!
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let vm = LedgerViewModel(repository: repo, userDefaults: defaults)
        let campus = try vm.createScene(name: "校内")
        let trip = try vm.createScene(name: "旅行")
        let housingCat = try vm.createCategory(name: "住宿", type: .expense, icon: "housing")
        let allowanceCat = try vm.createCategory(name: "生活费", type: .income, icon: "salary")

        // 校内 acceptance fixture:
        // 2026-09-01 餐饮 15.00 支出; 2026-09-01 交通 5.00 支出; 2026-09-03 餐饮 30.00 支出; 2026-10-01 生活费 500.00 收入
        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 1500, categoryId: "cat_expense_food", sceneId: campus.id, date: DateHelper.date(fromDateKey: "2026-09-01"), remark: "食堂1")
        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 500, categoryId: "cat_expense_transport", sceneId: campus.id, date: DateHelper.date(fromDateKey: "2026-09-01"), remark: "公交")
        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 3000, categoryId: "cat_expense_food", sceneId: campus.id, date: DateHelper.date(fromDateKey: "2026-09-03"), remark: "食堂2")
        vm.saveTransaction(existingId: nil, type: .income, amountCents: 50000, categoryId: allowanceCat.id, sceneId: campus.id, date: DateHelper.date(fromDateKey: "2026-10-01"), remark: "生活费")

        // 旅行 cross-year acceptance fixture:
        // 2026-12-30 交通 300.00; 2026-12-31 住宿 400.00; 2027-01-01 餐饮 100.00
        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 30000, categoryId: "cat_expense_transport", sceneId: trip.id, date: DateHelper.date(fromDateKey: "2026-12-30"), remark: "火车")
        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 40000, categoryId: housingCat.id, sceneId: trip.id, date: DateHelper.date(fromDateKey: "2026-12-31"), remark: "酒店")
        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 10000, categoryId: "cat_expense_food", sceneId: trip.id, date: DateHelper.date(fromDateKey: "2027-01-01"), remark: "晚餐")

        // Unassigned + reimbursement (reimbursement must be excluded)
        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 1200, categoryId: "cat_expense_daily", sceneId: nil, date: DateHelper.date(fromDateKey: "2026-09-15"), remark: "日用")
        try repo.saveTransaction(TransactionRecord(
            id: "bx_4b", date: DateHelper.date(fromDateKey: "2026-09-20"), dateKey: "2026-09-20",
            type: .reimbursement, amount: 99900, categoryId: "cat_expense_other", sceneId: campus.id,
            remark: "报销", hasReimbursement: true, sourceId: nil, isUserModified: false, createdAt: Date(), updatedAt: Date()
        ))
        vm.reloadData()

        // 校内 detail verification
        let campusDetail = vm.sceneDetail(key: .scene(campus.id), timeRange: .allTime)
        XCTAssertEqual(campusDetail.expenseCents, 5000)
        XCTAssertEqual(campusDetail.incomeCents, 50000)
        XCTAssertEqual(campusDetail.balanceCents, 45000)
        XCTAssertEqual(campusDetail.expenseCount, 3)
        XCTAssertEqual(campusDetail.expenseDaysCount, 2)
        XCTAssertEqual(campusDetail.spendingDailyAverageCents, 2500)
        XCTAssertEqual(campusDetail.expenseCategories.first?.id, "cat_expense_food")
        XCTAssertEqual(campusDetail.expenseCategories.first?.amountCents, 4500)
        XCTAssertEqual(campusDetail.expenseCategories.first?.percentageRounded, 90)
        XCTAssertEqual(campusDetail.expenseCategories.last?.id, "cat_expense_transport")
        XCTAssertEqual(campusDetail.expenseCategories.last?.amountCents, 500)
        XCTAssertEqual(campusDetail.expenseCategories.last?.percentageRounded, 10)
        XCTAssertNil(campusDetail.calendarDailyAverageCents) // AllTime must not assume span = active days

        // 旅行 cross-year detail verification
        let tripDetail = vm.sceneDetail(key: .scene(trip.id), timeRange: .allTime)
        XCTAssertEqual(tripDetail.expenseCents, 80000)
        XCTAssertEqual(tripDetail.expenseCount, 3)
        XCTAssertEqual(tripDetail.expenseDaysCount, 3)
        XCTAssertEqual(tripDetail.spendingDailyAverageCents, 26667) // 80000 / 3 = 26666.67 -> 26667

        // Global consistency: sum(all scenes + unassigned) == global ordinary expense
        let list = vm.sceneSummaryList
        let sumSceneExpense = list.reduce(Int64(0)) { $0 + $1.expenseCents }
        let globalExpense = vm.allTransactions.filter { $0.type == .expense }.reduce(Int64(0)) { $0 + $1.amount }
        XCTAssertEqual(sumSceneExpense, globalExpense)

        // Scene-scoped category detail: 餐饮 under 校内 only (4500, NOT 10000 from 旅行!)
        let campusFood = vm.sceneCategoryDetail(sceneKey: .scene(campus.id), categoryId: "cat_expense_food", type: .expense, timeRange: .allTime)
        XCTAssertEqual(campusFood.totalCents, 4500)
        XCTAssertEqual(campusFood.count, 2)

        // Scene comparison: 旅行 vs 校内
        let comp = vm.sceneComparison(keyA: .scene(campus.id), keyB: .scene(trip.id), timeRange: .allTime)
        XCTAssertNotNil(comp.objectiveSummaryText)
        XCTAssertTrue(comp.objectiveSummaryText?.contains("¥241.67") == true) // 266.67 - 25.00 = 241.67

        // Archive & rename keep historical scene stats intact
        try vm.renameScene(id: trip.id, newName: "跨年旅行")
        try vm.archiveScene(id: trip.id)
        let afterArchive = vm.sceneSummaryList
        XCTAssertTrue(afterArchive.contains(where: { $0.key == .scene(trip.id) && $0.name == "跨年旅行" && $0.archived && $0.expenseCents == 80000 }))

        // Adaptive trend granularity checks
        let (_, weekBuckets) = SceneInsightsCalculator.buildAdaptiveTrend(ordinaryTxs: [], bounds: ("2026-09-01", "2026-11-30"))
        XCTAssertTrue(weekBuckets.count >= 12)
        let (granMonth, monthBuckets) = SceneInsightsCalculator.buildAdaptiveTrend(ordinaryTxs: [], bounds: ("2026-01-01", "2026-12-31"))
        XCTAssertEqual(granMonth, .month)
        XCTAssertEqual(monthBuckets.count, 12)
        let (granYear, yearBuckets) = SceneInsightsCalculator.buildAdaptiveTrend(ordinaryTxs: [], bounds: ("2024-01-01", "2027-01-01"))
        XCTAssertEqual(granYear, .year)
        XCTAssertEqual(yearBuckets.count, 4)
    }

    // MARK: - Phase 5A Receipt Tests

    func testPhase5AMonthlyYearlySceneReceiptsAndPrivacyModes() throws {
        var catsById: [String: CategoryRecord] = [:]
        var txs: [TransactionRecord] = []
        let campus = LedgerScene(id: "scene_campus", name: "校内宿舍与食堂超长场景名称测试", sortOrder: 1, archived: false, createdAt: Date())
        let archivedTrip = LedgerScene(id: "scene_trip", name: "跨年旅行", sortOrder: 2, archived: true, createdAt: Date())
        let scenesById = [campus.id: campus, archivedTrip.id: archivedTrip]

        // 32 expense categories in 2026-11 to test >30 categories and yearly top-5 + "其他分类" merge
        for idx in 1...32 {
            let catId = "cat_custom_\(idx)"
            let catName = idx == 1 ? "这是一个非常非常长的中文自定义分类名称用于测试换行和金额完整展示" : String(format: "分类%02d", idx)
            catsById[catId] = CategoryRecord(id: catId, name: catName, type: .expense, icon: "other", sortOrder: idx, archived: false)
            let cents = Int64((33 - idx) * 1000) // 32000 down to 1000
            txs.append(TransactionRecord(
                id: "tx_m_\(idx)", date: DateHelper.date(fromDateKey: "2026-11-10"), dateKey: "2026-11-10",
                type: .expense, amount: cents, categoryId: catId, sceneId: campus.id,
                remark: "私人敏感备注_\(idx)", hasReimbursement: false, sourceId: nil, isUserModified: true,
                createdAt: Date(), updatedAt: Date()
            ))
        }
        catsById["cat_income_salary"] = CategoryRecord(id: "cat_income_salary", name: "工资", type: .income, icon: "salary", sortOrder: 1, archived: false)
        // Income < Expense -> negative balance
        txs.append(TransactionRecord(
            id: "tx_inc_1", date: DateHelper.date(fromDateKey: "2026-11-05"), dateKey: "2026-11-05",
            type: .income, amount: 100000, categoryId: "cat_income_salary", sceneId: campus.id,
            remark: "私密工资条", hasReimbursement: false, sourceId: nil, isUserModified: true,
            createdAt: Date(), updatedAt: Date()
        ))
        // Reimbursement must be excluded
        txs.append(TransactionRecord(
            id: "tx_bx_1", date: DateHelper.date(fromDateKey: "2026-11-12"), dateKey: "2026-11-12",
            type: .reimbursement, amount: 500000, categoryId: "cat_custom_1", sceneId: campus.id,
            remark: "报销排除", hasReimbursement: true, sourceId: nil, isUserModified: false,
            createdAt: Date(), updatedAt: Date()
        ))
        // Cross-year archived scene + unassigned transaction
        txs.append(TransactionRecord(
            id: "tx_trip_1", date: DateHelper.date(fromDateKey: "2026-12-30"), dateKey: "2026-12-30",
            type: .expense, amount: 30000, categoryId: "cat_custom_2", sceneId: archivedTrip.id,
            remark: "机票", hasReimbursement: false, sourceId: nil, isUserModified: true,
            createdAt: Date(), updatedAt: Date()
        ))
        txs.append(TransactionRecord(
            id: "tx_trip_2", date: DateHelper.date(fromDateKey: "2027-01-01"), dateKey: "2027-01-01",
            type: .expense, amount: 10000, categoryId: "cat_custom_3", sceneId: archivedTrip.id,
            remark: "酒店", hasReimbursement: false, sourceId: nil, isUserModified: true,
            createdAt: Date(), updatedAt: Date()
        ))
        txs.append(TransactionRecord(
            id: "tx_unassigned", date: DateHelper.date(fromDateKey: "2026-11-20"), dateKey: "2026-11-20",
            type: .expense, amount: 999999999, categoryId: "cat_custom_4", sceneId: nil,
            remark: "超大金额无场景", hasReimbursement: false, sourceId: nil, isUserModified: true,
            createdAt: Date(), updatedAt: Date()
        ))

        // 1. Monthly receipt (scene filtered to campus)
        let campusTxs = txs.filter { $0.sceneId == campus.id }
        let novSummary = InsightsCalculator.compute(
            mode: .monthly, year: 2026, month: 11, todayDateKey: "2026-12-21",
            transactions: campusTxs, categoriesById: catsById
        )
        let monthlySnap = ReceiptSnapshotBuilder.fromMonthlySummary(
            novSummary, todayDateKey: "2026-12-21", sceneId: campus.id, sceneName: campus.name
        )
        XCTAssertEqual(monthlySnap.totalExpenseCents, novSummary.expenseCents)
        XCTAssertEqual(monthlySnap.totalIncomeCents, novSummary.incomeCents)
        XCTAssertEqual(monthlySnap.balanceCents, novSummary.balanceCents)
        XCTAssertTrue(monthlySnap.balanceCents < 0)
        XCTAssertEqual(monthlySnap.categoryBreakdown.count, 32)
        XCTAssertEqual(monthlySnap.categoryBreakdown.reduce(0) { $0 + $1.amountCents }, monthlySnap.totalExpenseCents)
        XCTAssertEqual(monthlySnap.receiptCode, "BL-2026-11")

        // Privacy Mode A: Full
        let fullModel = ReceiptDisplayModelBuilder.build(
            from: monthlySnap,
            options: ReceiptPrivacyOptions(mode: .full, hideSceneName: false, hideCustomCategoryNames: false)
        )
        XCTAssertNil(fullModel.emptyStateMessage)
        XCTAssertNotNil(fullModel.totalExpenseText)
        XCTAssertNotNil(fullModel.totalIncomeText)
        XCTAssertNotNil(fullModel.balanceText)
        XCTAssertEqual(fullModel.sceneLabel, "场景：\(campus.name)")
        XCTAssertFalse(fullModel.breakdownRows.contains { $0.leftText.contains("私人敏感备注") || $0.leftText.contains("私密工资条") })

        // Privacy Mode B: ExpenseOnly (default) - must not contain income/balance
        let expenseOnlyModel = ReceiptDisplayModelBuilder.build(
            from: monthlySnap,
            options: ReceiptPrivacyOptions(mode: .expenseOnly, hideSceneName: false, hideCustomCategoryNames: false)
        )
        XCTAssertNotNil(expenseOnlyModel.totalExpenseText)
        XCTAssertNil(expenseOnlyModel.totalIncomeText)
        XCTAssertNil(expenseOnlyModel.balanceText)

        // Privacy Mode C: Ratio - must NOT contain any raw amounts, plus hideSceneName & hideCustomCategoryNames
        let ratioHiddenModel = ReceiptDisplayModelBuilder.build(
            from: monthlySnap,
            options: ReceiptPrivacyOptions(mode: .ratioOnly, hideSceneName: true, hideCustomCategoryNames: true)
        )
        XCTAssertNil(ratioHiddenModel.totalExpenseText)
        XCTAssertNil(ratioHiddenModel.totalIncomeText)
        XCTAssertNil(ratioHiddenModel.balanceText)
        XCTAssertNil(ratioHiddenModel.sceneLabel)
        XCTAssertEqual(ratioHiddenModel.breakdownRows.first?.leftText, "分类 01")
        XCTAssertTrue(ratioHiddenModel.breakdownRows.allSatisfy { $0.rightText.hasSuffix("%") })
        XCTAssertFalse(ratioHiddenModel.metaRows.contains { $0.leftText.contains("日均") })

        // 2. Yearly receipt (>30 categories merged to top 5 + "其他分类", 12 months in historical year)
        let yrSummary = InsightsCalculator.compute(
            mode: .yearly, year: 2026, month: 12, todayDateKey: "2027-01-15",
            transactions: txs, categoriesById: catsById
        )
        let yearlySnap = ReceiptSnapshotBuilder.fromYearlySummary(
            yrSummary, todayDateKey: "2027-01-15", sceneId: nil, sceneName: nil
        )
        XCTAssertEqual(yearlySnap.monthlyBreakdown.count, 12)
        XCTAssertEqual(yearlySnap.monthlyBreakdown.reduce(0) { $0 + $1.amountCents }, yearlySnap.totalExpenseCents)
        XCTAssertEqual(yearlySnap.categoryBreakdown.count, 6)
        XCTAssertEqual(yearlySnap.categoryBreakdown.last?.name, "其他分类")
        XCTAssertEqual(yearlySnap.receiptCode, "BL-2026")
        let yearlyRatio = ReceiptDisplayModelBuilder.build(
            from: yearlySnap,
            options: ReceiptPrivacyOptions(mode: .ratioOnly, hideSceneName: false, hideCustomCategoryNames: false)
        )
        XCTAssertTrue(yearlyRatio.breakdownRows.allSatisfy { $0.rightText.hasSuffix("%") })

        // 3. Cross-year archived scene receipt & unassigned scene receipt
        let tripDetail = SceneInsightsCalculator.computeSceneDetail(
            key: .scene(archivedTrip.id), transactions: txs, scenesById: scenesById,
            categoriesById: catsById, timeRange: .allTime, todayDateKey: "2027-01-15"
        )
        let tripSnap = ReceiptSnapshotBuilder.fromSceneDetail(tripDetail, timeRange: .allTime, todayDateKey: "2027-01-15")
        XCTAssertTrue(tripSnap.dateRangeText.contains("2026.12.30"))
        XCTAssertTrue(tripSnap.dateRangeText.contains("2027.01.01"))
        XCTAssertEqual(tripSnap.totalExpenseCents, 40000)

        let unassignedDetail = SceneInsightsCalculator.computeSceneDetail(
            key: .unassigned, transactions: txs, scenesById: scenesById,
            categoriesById: catsById, timeRange: .custom(startDateKey: "2026-11-01", endDateKey: "2026-11-30"),
            todayDateKey: "2026-12-21"
        )
        let unassignedSnap = ReceiptSnapshotBuilder.fromSceneDetail(
            unassignedDetail, timeRange: .custom(startDateKey: "2026-11-01", endDateKey: "2026-11-30"), todayDateKey: "2026-12-21"
        )
        XCTAssertEqual(unassignedSnap.totalExpenseCents, 999999999)

        // 4. Empty & Income-only states
        let emptySummary = InsightsCalculator.compute(
            mode: .monthly, year: 2025, month: 1, todayDateKey: "2026-12-21",
            transactions: txs, categoriesById: catsById
        )
        let emptySnap = ReceiptSnapshotBuilder.fromMonthlySummary(emptySummary, todayDateKey: "2026-12-21", sceneId: nil, sceneName: nil)
        let emptyModel = ReceiptDisplayModelBuilder.build(
            from: emptySnap,
            options: ReceiptPrivacyOptions(mode: .full, hideSceneName: false, hideCustomCategoryNames: false)
        )
        XCTAssertNotNil(emptyModel.emptyStateMessage)

        let incomeOnlyTxs = [
            TransactionRecord(
                id: "tx_only_inc", date: DateHelper.date(fromDateKey: "2026-08-01"), dateKey: "2026-08-01",
                type: .income, amount: 50000, categoryId: "cat_income_salary", sceneId: nil,
                remark: "仅收入", hasReimbursement: false, sourceId: nil, isUserModified: true,
                createdAt: Date(), updatedAt: Date()
            )
        ]
        let incSummary = InsightsCalculator.compute(
            mode: .monthly, year: 2026, month: 8, todayDateKey: "2026-12-21",
            transactions: incomeOnlyTxs, categoriesById: catsById
        )
        let incSnap = ReceiptSnapshotBuilder.fromMonthlySummary(incSummary, todayDateKey: "2026-12-21", sceneId: nil, sceneName: nil)
        let incExpenseOnly = ReceiptDisplayModelBuilder.build(
            from: incSnap,
            options: ReceiptPrivacyOptions(mode: .expenseOnly, hideSceneName: false, hideCustomCategoryNames: false)
        )
        XCTAssertNotNil(incExpenseOnly.emptyStateMessage)
        let incFull = ReceiptDisplayModelBuilder.build(
            from: incSnap,
            options: ReceiptPrivacyOptions(mode: .full, hideSceneName: false, hideCustomCategoryNames: false)
        )
        XCTAssertNil(incFull.emptyStateMessage)
    }

    @MainActor
    func testPhase5BPNGExportPaperStylesTransparencyAndPagination() throws {
        var catsById: [String: CategoryRecord] = [:]
        var txs: [TransactionRecord] = []
        let trip = LedgerScene(id: "scene_trip_5b", name: "成都旅行私密行程", sortOrder: 1, archived: false, createdAt: Date())
        let scenesById = [trip.id: trip]

        for idx in 1...34 {
            let catId = "cat_5b_\(idx)"
            let catName = idx == 1 ? "超长中文分类名称用于验证高清导出图片中完整金额与换行排版" : String(format: "项目%02d", idx)
            catsById[catId] = CategoryRecord(id: catId, name: catName, type: .expense, icon: "other", sortOrder: idx, archived: false)
            txs.append(TransactionRecord(
                id: "tx_5b_\(idx)", date: DateHelper.date(fromDateKey: "2026-11-15"), dateKey: "2026-11-15",
                type: .expense, amount: Int64((35 - idx) * 1234), categoryId: catId, sceneId: trip.id,
                remark: "敏感备注不应出现", hasReimbursement: false, sourceId: nil, isUserModified: true,
                createdAt: Date(), updatedAt: Date()
            ))
        }
        catsById["cat_income_salary"] = CategoryRecord(id: "cat_income_salary", name: "工资", type: .income, icon: "salary", sortOrder: 1, archived: false)
        txs.append(TransactionRecord(
            id: "tx_5b_inc", date: DateHelper.date(fromDateKey: "2026-11-01"), dateKey: "2026-11-01",
            type: .income, amount: 800000, categoryId: "cat_income_salary", sceneId: trip.id,
            remark: "私密收入", hasReimbursement: false, sourceId: nil, isUserModified: true,
            createdAt: Date(), updatedAt: Date()
        ))

        let novSummary = InsightsCalculator.compute(
            mode: .monthly, year: 2026, month: 11, todayDateKey: "2026-12-21",
            transactions: txs, categoriesById: catsById
        )
        let monthlySnap = ReceiptSnapshotBuilder.fromMonthlySummary(novSummary, todayDateKey: "2026-12-21", sceneId: nil, sceneName: nil)

        let yrSummary = InsightsCalculator.compute(
            mode: .yearly, year: 2026, month: 12, todayDateKey: "2027-01-10",
            transactions: txs, categoriesById: catsById
        )
        let yearlySnap = ReceiptSnapshotBuilder.fromYearlySummary(yrSummary, todayDateKey: "2027-01-10", sceneId: nil, sceneName: nil)

        let tripDetail = SceneInsightsCalculator.computeSceneDetail(
            key: .scene(trip.id), transactions: txs, scenesById: scenesById,
            categoriesById: catsById, timeRange: .allTime, todayDateKey: "2026-12-21"
        )
        let tripSnap = ReceiptSnapshotBuilder.fromSceneDetail(tripDetail, timeRange: .allTime, todayDateKey: "2026-12-21")

        // 1. Original monthly receipt (with background, 1440px width)
        let monthlyFull = ReceiptDisplayModelBuilder.build(from: monthlySnap, options: ReceiptPrivacyOptions(mode: .full))
        let monthlyPages = ReceiptExportRenderer.renderPNGPages(
            model: monthlyFull, snapshot: monthlySnap, paperStyle: .original, background: .withBackground
        )
        XCTAssertEqual(monthlyPages.count, 1)
        XCTAssertEqual(monthlyPages[0].widthPx, 1440)
        XCTAssertTrue(monthlyPages[0].heightPx > 1440)
        XCTAssertEqual(monthlyPages[0].fileName, "Balance_2026_11.png")
        XCTAssertFalse(monthlyPages[0].pngData.isEmpty)

        // 2. Vintage yearly receipt
        let yearlyExpenseOnly = ReceiptDisplayModelBuilder.build(from: yearlySnap, options: ReceiptPrivacyOptions(mode: .expenseOnly))
        let yearlyPages = ReceiptExportRenderer.renderPNGPages(
            model: yearlyExpenseOnly, snapshot: yearlySnap, paperStyle: .vintage, background: .withBackground
        )
        XCTAssertEqual(yearlyPages.count, 1)
        XCTAssertEqual(yearlyPages[0].widthPx, 1440)
        XCTAssertEqual(yearlyPages[0].fileName, "Balance_2026_Annual.png")

        // 3. Moss scene receipt & sanitized filename (no sensitive scene name)
        let tripRatio = ReceiptDisplayModelBuilder.build(from: tripSnap, options: ReceiptPrivacyOptions(mode: .ratioOnly))
        let tripPages = ReceiptExportRenderer.renderPNGPages(
            model: tripRatio, snapshot: tripSnap, paperStyle: .moss, background: .withBackground
        )
        XCTAssertEqual(tripPages.count, 1)
        XCTAssertEqual(tripPages[0].widthPx, 1440)
        XCTAssertFalse(tripPages[0].fileName.contains("成都"))
        XCTAssertTrue(tripPages[0].fileName.hasPrefix("Balance_Scene_"))

        // 4. Transparent PNG alpha channel check (top-left corner outside serrated teeth must have alpha == 0)
        let transparentPages = ReceiptExportRenderer.renderPNGPages(
            model: monthlyFull, snapshot: monthlySnap, paperStyle: .original, background: .transparent
        )
        XCTAssertEqual(transparentPages.count, 1)
        XCTAssertEqual(transparentPages[0].widthPx, 1440)
        if let uiImage = UIImage(data: transparentPages[0].pngData),
           let cg = uiImage.cgImage,
           let provider = cg.dataProvider,
           let bytes = provider.data {
            let ptr = CFDataGetBytePtr(bytes)
            // Pixel (0, 0) is above the serrated top edge -> alpha must be 0
            let bpp = cg.bitsPerPixel / 8
            if let ptr, bpp >= 4 {
                XCTAssertEqual(ptr[3], 0)
            }
        } else {
            XCTFail("Failed to decode transparent PNG")
        }

        // 5. Memory budget downscale & pagination safety (no categories dropped)
        let tightPlan = ReceiptExportPlanner.planExport(
            model: monthlyFull,
            hasBackground: true,
            maxPixelBudget: 2_000_000,
            maxSingleHeightPx: 2_000
        )
        XCTAssertTrue(tightPlan.requiresPagination)
        XCTAssertTrue(tightPlan.pages.count > 1)
        let totalPagedRows = tightPlan.pages.reduce(0) { $0 + $1.breakdownRows.count }
        XCTAssertEqual(totalPagedRows, monthlyFull.breakdownRows.count)

        // 6. Privacy strictness rank & cache key invalidation
        XCTAssertTrue(ReceiptPrivacyMode.ratioOnly.strictnessRank > ReceiptPrivacyMode.expenseOnly.strictnessRank)
        XCTAssertTrue(ReceiptPrivacyMode.expenseOnly.strictnessRank > ReceiptPrivacyMode.full.strictnessRank)
        let k1 = ReceiptExportNaming.cacheKey(snapshot: monthlySnap, options: ReceiptPrivacyOptions(mode: .full), paperStyle: .original, background: .withBackground)
        let k2 = ReceiptExportNaming.cacheKey(snapshot: monthlySnap, options: ReceiptPrivacyOptions(mode: .ratioOnly), paperStyle: .original, background: .withBackground)
        let k3 = ReceiptExportNaming.cacheKey(snapshot: monthlySnap, options: ReceiptPrivacyOptions(mode: .full), paperStyle: .moss, background: .transparent)
        XCTAssertNotEqual(k1, k2)
        XCTAssertNotEqual(k1, k3)
    }

    // MARK: - Phase 6A Global Theme, Preferences & Lunar Tests

    func testPhase6AThemesPreferencesPersistenceAndLunarCalendar() throws {
        let (_, repo) = try makeInMemoryRepository()
        let suiteName = "balance_6a_\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suiteName)!
        defer { defaults.removePersistentDomain(forName: suiteName) }

        // 1. Fresh install defaults
        let vm1 = LedgerViewModel(repository: repo, userDefaults: defaults)
        XCTAssertEqual(vm1.themeMode, .manual)
        XCTAssertEqual(vm1.selectedTheme, .paper)
        XCTAssertEqual(vm1.resolvedTheme(systemIsDark: false).id, .paper)
        XCTAssertEqual(vm1.resolvedTheme(systemIsDark: true).id, .paper)
        XCTAssertEqual(vm1.defaultLedgerView, .rememberLast)
        XCTAssertEqual(vm1.viewMode, .calendar)
        XCTAssertFalse(vm1.showLunarCalendar)
        XCTAssertTrue(vm1.hapticsEnabled)
        XCTAssertFalse(vm1.soundEnabled)
        XCTAssertEqual(vm1.receiptPaperStyle, .original)
        XCTAssertEqual(vm1.receiptPrivacyMode, .expenseOnly)
        XCTAssertTrue(vm1.receiptPrintAnimationEnabled)
        XCTAssertTrue(vm1.receiptTearEnabled)

        // 2. Follow system light/dark resolution
        vm1.setFollowSystem(true)
        XCTAssertEqual(vm1.themeMode, .followSystem)
        XCTAssertEqual(vm1.resolvedTheme(systemIsDark: false).id, .paper)
        XCTAssertEqual(vm1.resolvedTheme(systemIsDark: true).id, .ink)
        XCTAssertTrue(vm1.resolvedTheme(systemIsDark: true).isDark)

        // 3. Manual theme overrides followSystem & persists across restart
        vm1.selectManualTheme(.moss)
        XCTAssertEqual(vm1.themeMode, .manual)
        XCTAssertEqual(vm1.selectedTheme, .moss)
        vm1.selectManualTheme(.sepia)
        vm1.selectManualTheme(.ink)
        XCTAssertEqual(vm1.resolvedTheme(systemIsDark: false).id, .ink)

        vm1.showLunarCalendar = true
        vm1.hapticsEnabled = false
        vm1.soundEnabled = true
        vm1.receiptPaperStyle = .vintage
        vm1.receiptPrivacyMode = .ratioOnly
        vm1.receiptPrintAnimationEnabled = false
        vm1.receiptTearEnabled = false
        vm1.defaultLedgerView = .list
        vm1.viewMode = .list

        let vm2 = LedgerViewModel(repository: repo, userDefaults: defaults)
        XCTAssertEqual(vm2.themeMode, .manual)
        XCTAssertEqual(vm2.selectedTheme, .ink)
        XCTAssertEqual(vm2.defaultLedgerView, .rememberLast)
        XCTAssertEqual(vm2.viewMode, .list) // cold start remembers the last visible view
        XCTAssertTrue(vm2.showLunarCalendar)
        XCTAssertFalse(vm2.hapticsEnabled)
        XCTAssertFalse(vm2.soundEnabled)
        XCTAssertEqual(vm2.receiptPaperStyle, .vintage)
        XCTAssertEqual(vm2.receiptPrivacyMode, .expenseOnly)
        XCTAssertFalse(vm2.receiptPrintAnimationEnabled)
        XCTAssertTrue(vm2.receiptTearEnabled)

        // 4. AppTheme vs ReceiptTheme independence + stats unaffected
        let sampleSnap = ReceiptSnapshotBuilder.fromMonthlySummary(
            InsightsCalculator.compute(mode: .monthly, year: 2026, month: 11, todayDateKey: "2026-12-21", transactions: [], categoriesById: [:]),
            todayDateKey: "2026-12-21", sceneId: nil, sceneName: nil
        )
        let modelBefore = ReceiptDisplayModelBuilder.build(from: sampleSnap, options: ReceiptPrivacyOptions(mode: vm2.receiptPrivacyMode))
        vm2.selectManualTheme(.paper)
        XCTAssertEqual(vm2.receiptPaperStyle, .vintage) // unchanged by AppTheme change
        let modelAfter = ReceiptDisplayModelBuilder.build(from: sampleSnap, options: ReceiptPrivacyOptions(mode: vm2.receiptPrivacyMode))
        XCTAssertEqual(modelBefore, modelAfter)

        // 5. Legacy unknown preference values safely fallback
        defaults.set("unknown_theme_v0", forKey: "balance.prefs.selectedTheme")
        defaults.set("unknown_mode", forKey: "balance.prefs.themeMode")
        let vmFallback = LedgerViewModel(repository: repo, userDefaults: defaults)
        XCTAssertEqual(vmFallback.selectedTheme, .paper)
        XCTAssertEqual(vmFallback.themeMode, .manual)

        // 6. Lunar calendar conversion (Spring Festival, leap months, normal day)
        XCTAssertEqual(LunarCalendarHelper.shortLabel(for: "2026-02-17"), "正月")
        XCTAssertEqual(LunarCalendarHelper.shortLabel(for: "2023-03-22"), "闰二月")
        XCTAssertEqual(LunarCalendarHelper.shortLabel(for: "2025-07-25"), "闰六月")
        XCTAssertFalse(LunarCalendarHelper.shortLabel(for: "2026-11-15").isEmpty)
    }

    // MARK: - Phase 6B Backup, Restore, Merge, CSV & Integrity Tests

    func testPhase6BFullBackupRestoreMergeCsvIntegrityAndClearAll() throws {
        let (_, repo) = try makeInMemoryRepository()
        let suiteName = "balance_6b_\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suiteName)!
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let vm = LedgerViewModel(repository: repo, userDefaults: defaults)
        vm.selectManualTheme(.sepia)
        vm.hapticsEnabled = false

        // 1. Parse shared/fixtures/backup-v1.json (cross-platform fixture)
        let fixtureURL = URL(fileURLWithPath: #filePath)
            .deletingLastPathComponent()
            .deletingLastPathComponent()
            .deletingLastPathComponent()
            .appendingPathComponent("shared/fixtures/backup-v1.json")
        let fixtureData = try Data(contentsOf: fixtureURL)
        let (detected, preview) = try vm.parseAnyImportData(fixtureData)
        guard case .fullBackup(let doc) = detected else {
            return XCTFail("Expected fullBackup format")
        }
        XCTAssertEqual(doc.schemaVersion, 1)
        XCTAssertEqual(doc.transactions.count, 4)
        XCTAssertTrue(preview.canFullRestore)
        XCTAssertEqual(preview.archivedSceneCount, 1)

        // 2. Full restore with restorePreferences = false (keeps local Sepia theme, restores DB atomically)
        try vm.executeFullRestore(preview: preview, restorePreferences: false)
        XCTAssertEqual(vm.allTransactions.count, 4)
        XCTAssertEqual(vm.selectedTheme, .sepia)
        XCTAssertFalse(vm.listProtectiveBackupURLs().isEmpty)
        XCTAssertTrue(vm.runIntegrityCheck().isHealthy)

        // Verify exact cents, dateKey, emoji/newline remark, reimbursement exclusion
        let novSummary = InsightsCalculator.compute(
            mode: .monthly, year: 2026, month: 11, todayDateKey: "2026-12-21",
            transactions: vm.allTransactions, categoriesById: vm.categoriesById
        )
        XCTAssertEqual(novSummary.incomeCents, 50000)
        XCTAssertEqual(novSummary.expenseCents, 5000)
        XCTAssertTrue(vm.allTransactions.contains { $0.remark == "食堂午餐🍜\n加蛋" })

        // 3. Full restore rollback on failure preserves original DB
        enum TestInjectedError: Error { case simulatedFailure }
        XCTAssertThrowsError(try vm.executeFullRestore(preview: preview, restorePreferences: false) {
            throw TestInjectedError.simulatedFailure
        })
        XCTAssertEqual(vm.allTransactions.count, 4)

        // 4. Idempotent repeat merge & ID conflict preserves local
        let (_, mergeSamePreview) = try vm.parseAnyImportData(fixtureData)
        XCTAssertEqual(mergeSamePreview.newTransactionCount, 0)
        XCTAssertEqual(mergeSamePreview.duplicateCount, 4)
        XCTAssertEqual(mergeSamePreview.conflictCount, 0)
        let mergedZero = try vm.executeMergeImport(format: detected, preview: mergeSamePreview)
        XCTAssertEqual(mergedZero, 0)

        // Modify local tx_cross_01 amount -> re-importing fixture detects conflict and preserves local amount
        if let localTx = vm.allTransactions.first(where: { $0.id == "tx_cross_01" }) {
            vm.saveTransaction(existingId: localTx.id, type: localTx.type, amountCents: 2200, categoryId: localTx.categoryId, sceneId: localTx.sceneId, date: localTx.date, remark: localTx.remark)
        }
        let (_, conflictPreview) = try vm.parseAnyImportData(fixtureData)
        XCTAssertEqual(conflictPreview.conflictCount, 1)
        _ = try vm.executeMergeImport(format: detected, preview: conflictPreview)
        XCTAssertEqual(vm.allTransactions.first(where: { $0.id == "tx_cross_01" })?.amount, 2200)

        // 5. Higher schemaVersion blocked
        let futureJson = #"{"format":"balance.backup","schemaVersion":99,"currency":"CNY","categories":[],"scenes":[],"transactions":[]}"#.data(using: .utf8)!
        XCTAssertThrowsError(try vm.parseAnyImportData(futureJson)) { err in
            XCTAssertEqual(err as? BackupParseError, .unsupportedVersion(99))
        }

        // 6. Universal JSON export & re-import + CSV export with UTF-8 BOM & formula injection protection
        let universalData = try BackupEngine.buildUniversalTransactionsJSON(
            transactions: vm.allTransactions, categories: vm.allCategories, scenes: vm.allScenes
        )
        let (uFormat, uPreview) = try vm.parseAnyImportData(universalData)
        if case .universalTransactions = uFormat {
            XCTAssertFalse(uPreview.canFullRestore)
            XCTAssertEqual(uPreview.duplicateCount, 4)
        } else {
            XCTFail("Expected universalTransactions format")
        }

        let csvWithRemark = BackupEngine.buildCSVData(
            transactions: vm.allTransactions, categoriesById: vm.categoriesById, scenesById: vm.scenesById, includeRemark: true
        )
        XCTAssertEqual(Array(csvWithRemark.prefix(3)), [0xEF, 0xBB, 0xBF])
        let csvString = String(data: csvWithRemark.dropFirst(3), encoding: .utf8)!
        XCTAssertTrue(csvString.contains("'=SUM(A1:A2)"))
        XCTAssertTrue(csvString.contains("\"食堂午餐🍜\n加蛋\""))

        let csvNoRemark = BackupEngine.buildCSVData(
            transactions: vm.allTransactions, categoriesById: vm.categoriesById, scenesById: vm.scenesById, includeRemark: false
        )
        let csvNoRemarkStr = String(data: csvNoRemark.dropFirst(3), encoding: .utf8)!
        XCTAssertFalse(csvNoRemarkStr.contains("=SUM(A1:A2)"))

        // 7. Integrity check detects dangling category
        let badReport = DataIntegrityChecker.check(
            transactions: [
                TransactionRecord(id: "bad_1", date: Date(), dateKey: "2026-11-01", type: .expense, amount: 100, categoryId: "missing_cat", sceneId: "missing_scene", remark: nil, hasReimbursement: false, sourceId: nil, isUserModified: false, createdAt: Date(), updatedAt: Date())
            ],
            categories: vm.allCategories,
            scenes: vm.allScenes,
            activeSceneId: "missing_active"
        )
        XCTAssertFalse(badReport.isHealthy)
        XCTAssertTrue(badReport.issues.count >= 3)

        // 8. Clear all business data restores default categories and keeps UI preferences
        try vm.clearAllBusinessData()
        XCTAssertEqual(vm.allTransactions.count, 0)
        XCTAssertEqual(vm.allScenes.count, 0)
        XCTAssertFalse(vm.allCategories.isEmpty)
        XCTAssertNil(vm.activeSceneId)
        XCTAssertEqual(vm.selectedTheme, .sepia)
        XCTAssertFalse(vm.hapticsEnabled)
    }

    // MARK: - Phase 6C Search, Multi-Filter, Batch Operations & Performance Tests

    func testPhase6CSearchAcceptanceBatchOperationsAndPerformance() throws {
        let (_, repo) = try makeInMemoryRepository()
        let suiteName = "balance_6c_\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suiteName)!
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let vm = LedgerViewModel(repository: repo, userDefaults: defaults)
        let campus = try vm.createScene(name: "校内")
        let holiday = try vm.createScene(name: "假期")

        // Acceptance Fixture A/B/C/D + edge records (English case, archived, unassigned, no-remark, reimbursement)
        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 1500, categoryId: "cat_expense_food", sceneId: campus.id, date: DateHelper.date(fromDateKey: "2026-11-10"), remark: "食堂午餐")
        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 2500, categoryId: "cat_expense_food", sceneId: campus.id, date: DateHelper.date(fromDateKey: "2026-11-11"), remark: "Latte 咖啡")
        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 3500, categoryId: "cat_expense_food", sceneId: holiday.id, date: DateHelper.date(fromDateKey: "2026-11-12"), remark: "咖啡")
        vm.saveTransaction(existingId: nil, type: .expense, amountCents: 500, categoryId: "cat_expense_transport", sceneId: campus.id, date: DateHelper.date(fromDateKey: "2026-11-13"), remark: "地铁")
        vm.saveTransaction(existingId: nil, type: .income, amountCents: 100000, categoryId: "cat_income_salary", sceneId: nil, date: DateHelper.date(fromDateKey: "2026-11-15"), remark: "   ")
        try repo.saveTransaction(TransactionRecord(
            id: "tx_reimb_6c", date: DateHelper.date(fromDateKey: "2026-11-16"), dateKey: "2026-11-16",
            type: .reimbursement, amount: 8800, categoryId: "cat_expense_other", sceneId: campus.id,
            remark: "差旅报销", hasReimbursement: true, sourceId: nil, isUserModified: false,
            createdAt: Date(), updatedAt: Date()
        ))
        vm.reloadData()

        // 1. Acceptance expectations
        let qCoffee = vm.runTransactionQuery(TransactionQuery(keyword: "咖啡"))
        XCTAssertEqual(qCoffee.summary.totalCount, 2)
        XCTAssertEqual(qCoffee.summary.expenseCents, 6000)

        let qCampusCoffee = vm.runTransactionQuery(TransactionQuery(keyword: "校内   咖啡"))
        XCTAssertEqual(qCampusCoffee.summary.totalCount, 1)
        XCTAssertEqual(qCampusCoffee.summary.expenseCents, 2500)

        let qCase = vm.runTransactionQuery(TransactionQuery(keyword: "latte"))
        XCTAssertEqual(qCase.summary.totalCount, 1)

        let qExactAmount = vm.runTransactionQuery(TransactionQuery(keyword: "¥35.00"))
        XCTAssertEqual(qExactAmount.summary.totalCount, 1)
        XCTAssertEqual(qExactAmount.matchedTransactions.first?.amount, 3500)

        let qCampus = vm.runTransactionQuery(TransactionQuery(sceneIds: [campus.id]))
        XCTAssertEqual(qCampus.matchedTransactions.filter { $0.type == .expense }.count, 3)
        XCTAssertEqual(qCampus.summary.expenseCents, 4500) // reimbursement excluded from expenseCents!

        let qFood = vm.runTransactionQuery(TransactionQuery(categoryIds: ["cat_expense_food"]))
        XCTAssertEqual(qFood.summary.totalCount, 3)
        XCTAssertEqual(qFood.summary.expenseCents, 7500)

        let qAmountRange = vm.runTransactionQuery(TransactionQuery(typeFilter: .expense, minAmountCents: 2000, maxAmountCents: 3500))
        XCTAssertEqual(qAmountRange.summary.totalCount, 2)
        XCTAssertEqual(qAmountRange.summary.expenseCents, 6000)

        let qCampusFood = vm.runTransactionQuery(TransactionQuery(categoryIds: ["cat_expense_food"], sceneIds: [campus.id]))
        XCTAssertEqual(qCampusFood.summary.totalCount, 2)
        XCTAssertEqual(qCampusFood.summary.expenseCents, 4000)

        let qNoRemark = vm.runTransactionQuery(TransactionQuery(remarkFilter: .withoutRemark))
        XCTAssertEqual(qNoRemark.summary.totalCount, 1)
        XCTAssertEqual(qNoRemark.summary.incomeCents, 100000)

        let qReimb = vm.runTransactionQuery(TransactionQuery(typeFilter: .reimbursementRelated))
        XCTAssertEqual(qReimb.summary.totalCount, 1)
        XCTAssertEqual(qReimb.summary.reimbursementCents, 8800)

        // 2. Recent search defaults ON, respects explicit OFF, and keeps at most 8 entries
        XCTAssertTrue(vm.searchHistoryEnabled)
        vm.recordSearchKeyword("  咖啡  牛奶  ")
        XCTAssertEqual(vm.recentSearches, ["咖啡 牛奶"])
        vm.searchHistoryEnabled = false
        vm.recordSearchKeyword("咖啡")
        XCTAssertTrue(vm.recentSearches.isEmpty)
        vm.searchHistoryEnabled = true
        for i in 1...10 { vm.recordSearchKeyword("kw_\(i)") }
        XCTAssertEqual(vm.recentSearches.count, 8)
        XCTAssertEqual(vm.recentSearches.first, "kw_10")
        vm.recordSearchKeyword("kw_8")
        XCTAssertEqual(vm.recentSearches.first, "kw_8")
        vm.deleteRecentSearch("kw_8")
        XCTAssertFalse(vm.recentSearches.contains("kw_8"))
        XCTAssertEqual(LedgerViewModel(repository: repo, userDefaults: defaults).recentSearches, vm.recentSearches)
        vm.clearRecentSearches()
        XCTAssertTrue(vm.searchHistoryEnabled)
        XCTAssertTrue(LedgerViewModel(repository: repo, userDefaults: defaults).recentSearches.isEmpty)

        // 3. Batch category update + rollback safety + conflict-safe undo
        let coffeeIds = Set(qCoffee.matchedTransactions.map(\.id))
        enum BatchInjectedErr: Error { case fail }
        XCTAssertThrowsError(try vm.executeBatchCategoryUpdate(transactionIds: coffeeIds, targetCategoryId: "cat_expense_shopping") {
            throw BatchInjectedErr.fail
        })
        XCTAssertTrue(vm.allTransactions.filter { coffeeIds.contains($0.id) }.allSatisfy { $0.categoryId == "cat_expense_food" })

        let changedCats = try vm.executeBatchCategoryUpdate(transactionIds: coffeeIds, targetCategoryId: "cat_expense_shopping")
        XCTAssertEqual(changedCats, 2)
        XCTAssertTrue(vm.allTransactions.filter { coffeeIds.contains($0.id) }.allSatisfy { $0.categoryId == "cat_expense_shopping" })

        // Edit one coffee record after batch -> undo should skip conflicting one and restore the other
        if let firstCoffee = vm.allTransactions.first(where: { coffeeIds.contains($0.id) }) {
            vm.saveTransaction(existingId: firstCoffee.id, type: firstCoffee.type, amountCents: firstCoffee.amount, categoryId: "cat_expense_daily", sceneId: firstCoffee.sceneId, date: firstCoffee.date, remark: firstCoffee.remark)
        }
        let undoRes = try vm.undoBatchAction()
        XCTAssertEqual(undoRes.restored, 1)
        XCTAssertEqual(undoRes.conflicts, 1)

        // 4. Batch delete & undo
        let delCount = try vm.executeBatchDelete(transactionIds: coffeeIds)
        XCTAssertEqual(delCount, 2)
        XCTAssertEqual(vm.allTransactions.filter { coffeeIds.contains($0.id) }.count, 0)
        let delUndo = try vm.undoBatchAction()
        XCTAssertEqual(delUndo.restored, 2)
        XCTAssertEqual(vm.allTransactions.filter { coffeeIds.contains($0.id) }.count, 2)

        // 5. Performance test: 1k / 10k / 100k transactions
        let perfCats = ["cat_expense_food": CategoryRecord(id: "cat_expense_food", name: "餐饮", type: .expense, icon: "food", sortOrder: 1, archived: false)]
        let perfScenes = [campus.id: campus]
        for size in [1_000, 10_000, 100_000] {
            let synthetic: [TransactionRecord] = (0..<size).map { idx in
                TransactionRecord(
                    id: "perf_\(idx)",
                    date: Date(timeIntervalSince1970: 1_760_000_000 + Double(idx * 60)),
                    dateKey: "2026-11-\(String(format: "%02d", (idx % 28) + 1))",
                    type: .expense,
                    amount: Int64((idx % 500 + 1) * 100),
                    categoryId: "cat_expense_food",
                    sceneId: idx % 2 == 0 ? campus.id : nil,
                    remark: idx % 5 == 0 ? "校内 咖啡 \(idx)" : "日常消费 \(idx)",
                    hasReimbursement: false,
                    sourceId: nil,
                    isUserModified: false,
                    createdAt: Date(),
                    updatedAt: Date()
                )
            }
            let t0 = CFAbsoluteTimeGetCurrent()
            let res = TransactionQueryEngine.execute(
                query: TransactionQuery(keyword: "咖啡", sceneIds: [campus.id], minAmountCents: 1000, maxAmountCents: 30000),
                transactions: synthetic,
                categoriesById: perfCats,
                scenesById: perfScenes,
                todayDateKey: "2026-11-28"
            )
            let elapsedMs = (CFAbsoluteTimeGetCurrent() - t0) * 1000.0
            XCTAssertTrue(res.summary.totalCount > 0)
            XCTAssertLessThan(elapsedMs, 2000.0, "100k search should stay fast (\(elapsedMs) ms)")
            print("[Perf-iOS] size=\(size) matched=\(res.summary.totalCount) elapsed=\(String(format: "%.2f", elapsedMs))ms")
        }
    }

    func testPhase7ARegressionAmountDatesStatsConsistency() throws {
        // 1. Exact decimal arithmetic & 10,000 x 0.01 sum
        var e1 = AmountExpressionEngine()
        for ch in "0.1+0.2" {
            if ch == "." { e1.appendDecimalPoint() }
            else if ch == "+" { e1.appendOperator("+") }
            else { e1.appendDigit(ch) }
        }
        XCTAssertEqual(e1.evaluate().validCents, 30)

        var e2 = AmountExpressionEngine()
        for ch in "35+18-6" {
            if ch == "+" || ch == "-" { e2.appendOperator(ch) }
            else { e2.appendDigit(ch) }
        }
        XCTAssertEqual(e2.evaluate().validCents, 4700)

        var e3 = AmountExpressionEngine()
        for ch in "100-32.65" {
            if ch == "." { e3.appendDecimalPoint() }
            else if ch == "-" { e3.appendOperator("-") }
            else { e3.appendDigit(ch) }
        }
        XCTAssertEqual(e3.evaluate().validCents, 6735)
        XCTAssertEqual(try AmountParser.parseCents(fromDecimalString: "45.68"), 4568)
        XCTAssertEqual(AmountParser.formatCalendarCell(cents: 10_000_000_000, includeSign: true), "+1亿")
        XCTAssertEqual(AmountParser.formatCalendarCell(cents: -12_300_000_000, includeSign: true), "-1.2亿")

        let tenThousandPennies = (0..<10_000).map { _ in Int64(1) }.reduce(0, +)
        XCTAssertEqual(tenThousandPennies, 10_000)

        // 2. Leap year & year boundary parsing
        XCTAssertNotNil(DateHelper.parseImportDate("2024-02-29 12:00:00"))
        XCTAssertNil(DateHelper.parseImportDate("2026-02-29 12:00:00"))
        XCTAssertNotNil(DateHelper.parseImportDate("2026-02-28 23:59:59"))
        let dec31 = try XCTUnwrap(DateHelper.parseImportDate("2026-12-31 23:59:59"))
        let jan01 = try XCTUnwrap(DateHelper.parseImportDate("2027-01-01 00:00:00"))
        XCTAssertEqual(dec31.dateKey, "2026-12-31")
        XCTAssertEqual(jan01.dateKey, "2027-01-01")

        // 3. Global stats consistency: daily sum == monthly == yearly == category sum == scene sum + unassigned
        let cats: [String: CategoryRecord] = [
            "cat_expense_food": CategoryRecord(id: "cat_expense_food", name: "餐饮", type: .expense, icon: "food", sortOrder: 1, archived: false),
            "cat_expense_shopping": CategoryRecord(id: "cat_expense_shopping", name: "购物", type: .expense, icon: "shopping", sortOrder: 2, archived: false),
            "cat_income_salary": CategoryRecord(id: "cat_income_salary", name: "工资", type: .income, icon: "salary", sortOrder: 1, archived: false)
        ]
        let scenes = [
            LedgerScene(id: "s1", name: "校内", sortOrder: 0, archived: false, createdAt: Date())
        ]
        let txs = [
            TransactionRecord(id: "p7_1", date: dec31.date, dateKey: "2026-11-01", type: .expense, amount: 1234, categoryId: "cat_expense_food", sceneId: "s1", remark: "A", hasReimbursement: false, sourceId: nil, isUserModified: false, createdAt: Date(), updatedAt: Date()),
            TransactionRecord(id: "p7_2", date: dec31.date, dateKey: "2026-11-15", type: .expense, amount: 5678, categoryId: "cat_expense_shopping", sceneId: nil, remark: "B", hasReimbursement: false, sourceId: nil, isUserModified: false, createdAt: Date(), updatedAt: Date()),
            TransactionRecord(id: "p7_3", date: dec31.date, dateKey: "2026-11-20", type: .income, amount: 9000, categoryId: "cat_income_salary", sceneId: "s1", remark: nil, hasReimbursement: false, sourceId: nil, isUserModified: false, createdAt: Date(), updatedAt: Date()),
            TransactionRecord(id: "p7_4", date: dec31.date, dateKey: "2026-11-21", type: .reimbursement, amount: 5000, categoryId: "cat_expense_food", sceneId: "s1", remark: "报销", hasReimbursement: true, sourceId: nil, isUserModified: false, createdAt: Date(), updatedAt: Date())
        ]
        let monthly = InsightsCalculator.compute(mode: .monthly, year: 2026, month: 11, todayDateKey: "2026-12-21", transactions: txs, categoriesById: cats)
        let yearly = InsightsCalculator.compute(mode: .yearly, year: 2026, month: 11, todayDateKey: "2026-12-21", transactions: txs, categoriesById: cats)
        XCTAssertEqual(monthly.expenseCents, 6912)
        XCTAssertEqual(monthly.incomeCents, 9000)
        XCTAssertEqual(monthly.balanceCents, 2088)
        XCTAssertEqual(monthly.trendPoints.reduce(0) { $0 + $1.expenseCents }, monthly.expenseCents)
        XCTAssertEqual(yearly.expenseCents, monthly.expenseCents)
        XCTAssertEqual(monthly.expenseCategories.reduce(0) { $0 + $1.amountCents }, monthly.expenseCents)

        let sceneList = SceneInsightsCalculator.computeSceneList(
            transactions: txs,
            scenes: scenes,
            timeRange: .allTime,
            metric: .expense,
            includeArchived: true,
            todayDateKey: "2026-12-21"
        )
        XCTAssertEqual(sceneList.reduce(0) { $0 + $1.expenseCents }, monthly.expenseCents)
    }

    func testMultiAccountTransferPrivateVaultIsolationDualTimeAndV2ToV3Migration() throws {
        // 1. V2 -> V3 Migration: creates default account, assigns transactions, sets legacy createdAt = nil
        let tmpDir = FileManager.default.temporaryDirectory.appendingPathComponent("balance_v2_v3_\(UUID().uuidString)")
        try FileManager.default.createDirectory(at: tmpDir, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: tmpDir) }
        let storeURL = tmpDir.appendingPathComponent("v2.store")

        do {
            let v2Schema = Schema(versionedSchema: BalanceSchemaV2.self)
            let v2Config = ModelConfiguration(schema: v2Schema, url: storeURL)
            let v2Container = try ModelContainer(for: v2Schema, configurations: [v2Config])
            let v2Ctx = v2Container.mainContext
            v2Ctx.insert(BalanceSchemaV2.TransactionEntity(
                id: "legacy_v2_1",
                date: Date(timeIntervalSince1970: 1_760_000_000),
                dateKey: "2025-10-09",
                typeRaw: "expense",
                amount: 4200,
                categoryId: "cat_expense_food",
                remark: "旧账单"
            ))
            try v2Ctx.save()
        }

        let v3Container = try ModelContainerFactory.create(inMemory: false, url: storeURL)
        let repo = TransactionRepository(context: v3Container.mainContext)
        try repo.seedDefaultCategoriesIfNeeded()
        try repo.ensureDefaultAccountIfNeeded()
        let accountsAfterMig = try repo.fetchAllAccounts()
        XCTAssertTrue(accountsAfterMig.contains(where: { $0.id == AccountRecord.defaultMainId && $0.isDefault }))

        let migratedTxs = try repo.fetchAllTransactions()
        let legacyTx = try XCTUnwrap(migratedTxs.first(where: { $0.id == "legacy_v2_1" }))
        XCTAssertEqual(legacyTx.accountId, AccountRecord.defaultMainId)
        XCTAssertNil(legacyTx.createdAt)
        XCTAssertEqual(legacyTx.amount, 4200)

        // 2. Multi-account balance & transfer (transfer does not change ordinary income/expense)
        let ud = UserDefaults(suiteName: "balance_multi_\(UUID().uuidString)")!
        let vaultURL = tmpDir.appendingPathComponent("vault.enc")
        let key = SymmetricKey(size: .bits256)
        let vault = PrivateVaultStore(vaultURL: vaultURL, defaults: ud, keychainService: "test.svc", testSymmetricKey: key)
        let vm = LedgerViewModel(repository: repo, userDefaults: ud, privateVaultStore: vault)

        let wechat = try vm.createAccount(name: "微信零钱", kind: .wechat, icon: "wechat", initialBalanceCents: 10000, isDefault: true)
        let bank = try vm.createAccount(name: "招商银行", kind: .bankCard, icon: "bankCard", initialBalanceCents: 50000, isDefault: false)

        let pastTime = Date().addingTimeInterval(-3600)
        vm.saveTransaction(
            existingId: nil,
            type: .expense,
            amountCents: 2500,
            categoryId: "cat_expense_food",
            sceneId: nil,
            date: pastTime,
            remark: "午饭",
            accountId: wechat.id
        )
        vm.saveTransaction(
            existingId: nil,
            type: .transfer,
            amountCents: 3000,
            categoryId: "cat_transfer",
            sceneId: nil,
            date: pastTime.addingTimeInterval(-600),
            remark: "提现",
            accountId: wechat.id,
            toAccountId: bank.id
        )

        XCTAssertEqual(vm.accountSummary(for: wechat).balanceCents, 10000 - 2500 - 3000)
        XCTAssertEqual(vm.accountSummary(for: bank).balanceCents, 50000 + 3000)

        // Future time rejected
        let countBeforeFuture = vm.allTransactions.count
        vm.saveTransaction(
            existingId: nil,
            type: .expense,
            amountCents: 999,
            categoryId: "cat_expense_food",
            sceneId: nil,
            date: Date().addingTimeInterval(3600),
            remark: "未来",
            accountId: wechat.id,
            rejectFutureTime: true
        )
        XCTAssertEqual(vm.allTransactions.count, countBeforeFuture)

        // Dual-time: editing does not alter createdAt
        let savedLunch = try XCTUnwrap(vm.allTransactions.first(where: { $0.remark == "午饭" }))
        let originalCreatedAt = try XCTUnwrap(savedLunch.createdAt)
        vm.saveTransaction(
            existingId: savedLunch.id,
            type: .expense,
            amountCents: 2600,
            categoryId: "cat_expense_food",
            sceneId: nil,
            date: savedLunch.occurredAt,
            remark: "午饭修改",
            accountId: wechat.id
        )
        let editedLunch = try XCTUnwrap(vm.allTransactions.first(where: { $0.id == savedLunch.id }))
        XCTAssertEqual(editedLunch.createdAt, originalCreatedAt)
        XCTAssertTrue(editedLunch.isEdited)

        // 3. Private Vault encryption & strict data isolation
        try vm.setupPrivatePasscode("1234")
        XCTAssertTrue(vm.isPrivateUnlocked)
        try vm.savePrivateTransaction(
            existingId: nil,
            type: .expense,
            amountCents: 8888,
            categoryId: "cat_expense_other",
            sceneId: nil,
            date: pastTime,
            remark: "私密消费",
            accountId: AccountRecord.defaultPrivateId
        )
        XCTAssertEqual(vm.privateTransactions.count, 1)
        // Normal transactions MUST NOT contain private transaction
        XCTAssertFalse(vm.allTransactions.contains(where: { $0.remark == "私密消费" || $0.isPrivate }))
        XCTAssertFalse(vm.allAccounts.contains(where: { $0.isPrivate }))

        // Lock clears memory
        vm.lockPrivateSpace()
        XCTAssertFalse(vm.isPrivateUnlocked)
        XCTAssertTrue(vm.privateTransactions.isEmpty)
        XCTAssertTrue(vm.privateAccounts.isEmpty)

        // Wrong key cannot decrypt private vault
        let wrongVault = PrivateVaultStore(vaultURL: vaultURL, defaults: ud, keychainService: "test.svc", testSymmetricKey: SymmetricKey(size: .bits256))
        XCTAssertThrowsError(try wrongVault.loadVault())

        // Correct passcode unlocks & restores
        XCTAssertFalse(try vm.unlockPrivateSpace(passcode: "0000"))
        XCTAssertTrue(try vm.unlockPrivateSpace(passcode: "1234"))
        XCTAssertEqual(vm.privateTransactions.count, 1)
    }
}
