import Foundation

enum ReceiptType: String, Equatable, Sendable {
    case monthly
    case yearly
    case scene

    var navTitle: String {
        switch self {
        case .monthly: return "月度小票"
        case .yearly: return "年度小票"
        case .scene: return "场景小票"
        }
    }
}

enum ReceiptPrivacyMode: String, CaseIterable, Identifiable, Sendable {
    case expenseOnly = "仅支出"
    case full = "完整"
    case ratioOnly = "比例"

    var id: String { rawValue }

    var strictnessRank: Int {
        switch self {
        case .full: return 0
        case .expenseOnly: return 1
        case .ratioOnly: return 2
        }
    }
}

enum ReceiptPaperStyle: String, CaseIterable, Identifiable, Sendable {
    case original
    case vintage
    case moss

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .original: return "原纸"
        case .vintage: return "旧纸"
        case .moss: return "苔纸"
        }
    }

    var codeLabel: String {
        switch self {
        case .original: return "01 Original"
        case .vintage: return "02 Vintage"
        case .moss: return "03 Moss"
        }
    }

    var paperHex: UInt32 {
        switch self {
        case .original: return 0xFFFDF7
        case .vintage: return 0xF1E6CF
        case .moss: return 0xE6ECE1
        }
    }

    var textHex: UInt32 {
        switch self {
        case .original: return 0x292824
        case .vintage: return 0x514331
        case .moss: return 0x304839
        }
    }

    var secondaryTextHex: UInt32 {
        switch self {
        case .original: return 0x77736B
        case .vintage: return 0x74634D
        case .moss: return 0x637363
        }
    }

    var dividerHex: UInt32 {
        switch self {
        case .original: return 0xAAA69D
        case .vintage: return 0xAA987B
        case .moss: return 0xA2B09D
        }
    }
}

enum ReceiptExportBackground: String, CaseIterable, Identifiable, Sendable {
    case withBackground
    case transparent

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .withBackground: return "带背景"
        case .transparent: return "纯小票"
        }
    }
}

enum ReceiptInteractionState: Equatable, Sendable {
    case idle
    case printing
    case ready
    case tearing
    case detached
}

enum ReceiptExportState: Equatable, Sendable {
    case idle
    case rendering
    case saving
    case sharing
    case failed(String)

    var isBusy: Bool {
        switch self {
        case .rendering, .saving, .sharing: return true
        case .idle, .failed: return false
        }
    }
}

struct ReceiptExportPlan: Equatable, Sendable {
    let targetWidthPx: Int
    let scaleFactor: Double
    let requiresPagination: Bool
    let pages: [ReceiptDisplayModel]
}

enum ReceiptExportPlanner {
    static let defaultTargetWidthPx = 1440
    static let minTargetWidthPx = 720
    static let logicalPaperWidthPt: Double = 360.0
    static let maxPixelBudget = 24_000_000
    static let maxSingleHeightPx = 12_000

    static func estimateHeightPt(for model: ReceiptDisplayModel, hasBackground: Bool) -> Double {
        var pt: Double = 150.0 // header + brand + serrated edges
        if model.emptyStateMessage != nil {
            pt += 90.0
        } else {
            if !model.breakdownRows.isEmpty {
                pt += 36.0 + Double(model.breakdownRows.count) * 27.0
            }
            let totalRowsCount = [model.totalExpenseText, model.totalIncomeText, model.balanceText].compactMap { $0 }.count
            if totalRowsCount > 0 {
                pt += 24.0 + Double(totalRowsCount) * 24.0
            }
            if !model.metaRows.isEmpty {
                pt += 24.0 + Double(model.metaRows.count) * 24.0
            }
        }
        pt += 130.0 // barcode + code + footer
        if hasBackground {
            pt += 72.0
        }
        return pt
    }

    static func planExport(
        model: ReceiptDisplayModel,
        hasBackground: Bool,
        maxPixelBudget: Int = defaultMaxPixelBudget,
        maxSingleHeightPx: Int = defaultMaxSingleHeightPx
    ) -> ReceiptExportPlan {
        let estHeightPt = estimateHeightPt(for: model, hasBackground: hasBackground)
        let fullHeightPx = Int(ceil(estHeightPt * (Double(defaultTargetWidthPx) / logicalPaperWidthPt)))
        if defaultTargetWidthPx * fullHeightPx <= maxPixelBudget && fullHeightPx <= maxSingleHeightPx {
            return ReceiptExportPlan(
                targetWidthPx: defaultTargetWidthPx,
                scaleFactor: Double(defaultTargetWidthPx) / logicalPaperWidthPt,
                requiresPagination: false,
                pages: [model]
            )
        }

        // Try downscaling width within [minTargetWidthPx, defaultTargetWidthPx]
        let budgetWidth = Int(floor(sqrt(Double(maxPixelBudget) * logicalPaperWidthPt / max(1.0, estHeightPt))))
        let heightCapWidth = Int(floor(Double(maxSingleHeightPx) * logicalPaperWidthPt / max(1.0, estHeightPt)))
        let candidateWidth = min(defaultTargetWidthPx, min(budgetWidth, heightCapWidth))
        if candidateWidth >= minTargetWidthPx {
            let scaledWidth = (candidateWidth / 16) * 16
            let scaledHeightPx = Int(ceil(estHeightPt * (Double(scaledWidth) / logicalPaperWidthPt)))
            if scaledWidth >= minTargetWidthPx && scaledWidth * scaledHeightPx <= maxPixelBudget && scaledHeightPx <= maxSingleHeightPx {
                return ReceiptExportPlan(
                    targetWidthPx: scaledWidth,
                    scaleFactor: Double(scaledWidth) / logicalPaperWidthPt,
                    requiresPagination: false,
                    pages: [model]
                )
            }
        }

        // Paginate along natural breakdownRow boundaries
        let pageWidth = 1080
        let scale = Double(pageWidth) / logicalPaperWidthPt
        let maxPageHeightPt = min(Double(maxSingleHeightPx) / scale, Double(maxPixelBudget / pageWidth) / scale)
        let maxRowsPerPage = max(8, Int(floor((maxPageHeightPt - 380.0) / 27.0)))
        let pages = splitModel(model, maxRowsPerPage: maxRowsPerPage)
        return ReceiptExportPlan(
            targetWidthPx: pageWidth,
            scaleFactor: scale,
            requiresPagination: pages.count > 1,
            pages: pages
        )
    }

    private static let defaultMaxPixelBudget = maxPixelBudget
    private static let defaultMaxSingleHeightPx = maxSingleHeightPx

    static func splitModel(_ model: ReceiptDisplayModel, maxRowsPerPage: Int) -> [ReceiptDisplayModel] {
        guard model.emptyStateMessage == nil, model.breakdownRows.count > maxRowsPerPage, maxRowsPerPage > 0 else {
            return [model]
        }
        var chunks: [[ReceiptDisplayRow]] = []
        var idx = 0
        while idx < model.breakdownRows.count {
            let end = min(idx + maxRowsPerPage, model.breakdownRows.count)
            chunks.append(Array(model.breakdownRows[idx..<end]))
            idx = end
        }
        let totalPages = chunks.count
        return chunks.enumerated().map { pageIdx, rows in
            let isFirst = pageIdx == 0
            let isLast = pageIdx == totalPages - 1
            let pageTag = "第 \(pageIdx + 1)/\(totalPages) 页"
            let mergedSubtitle = [model.subtitle, pageTag].compactMap { $0 }.joined(separator: " · ")
            return ReceiptDisplayModel(
                receiptType: model.receiptType,
                title: model.title,
                subtitle: mergedSubtitle,
                dateRangeText: model.dateRangeText,
                spanNote: isFirst ? model.spanNote : nil,
                sceneLabel: isFirst ? model.sceneLabel : nil,
                breakdownHeader: model.breakdownHeader,
                breakdownRows: rows,
                totalExpenseText: isLast ? model.totalExpenseText : nil,
                totalIncomeText: isLast ? model.totalIncomeText : nil,
                balanceText: isLast ? model.balanceText : nil,
                isBalanceNegative: model.isBalanceNegative,
                metaRows: isLast ? model.metaRows : [],
                barcodeBars: isLast ? model.barcodeBars : [],
                receiptCode: "\(model.receiptCode) (\(pageIdx + 1)/\(totalPages))",
                footerText: isLast ? model.footerText : "CONTINUED ON NEXT PAGE",
                emptyStateMessage: nil
            )
        }
    }
}

enum ReceiptExportNaming {
    static func sanitizedFileName(for snapshot: ReceiptSnapshot, pageIndex: Int? = nil, totalPages: Int = 1) -> String {
        let base: String
        switch snapshot.receiptType {
        case .monthly:
            // receiptCode: BL-YYYY-MM
            let normalized = snapshot.receiptCode.replacingOccurrences(of: "BL-", with: "").replacingOccurrences(of: "-", with: "_")
            base = "Balance_\(normalized)"
        case .yearly:
            let normalized = snapshot.receiptCode.replacingOccurrences(of: "BL-", with: "")
            base = "Balance_\(normalized)_Annual"
        case .scene:
            // receiptCode: BL-S-YYYYMMDD or BL-S-ALL
            let suffix = snapshot.receiptCode.replacingOccurrences(of: "BL-S-", with: "")
            base = "Balance_Scene_\(suffix)"
        }
        if let pageIndex, totalPages > 1 {
            return "\(base)_p\(pageIndex + 1).png"
        }
        return "\(base).png"
    }

    static func cacheKey(
        snapshot: ReceiptSnapshot,
        options: ReceiptPrivacyOptions,
        paperStyle: ReceiptPaperStyle,
        background: ReceiptExportBackground
    ) -> String {
        "\(snapshot.id)|\(options.mode.rawValue)|\(options.hideSceneName)|\(options.hideCustomCategoryNames)|\(paperStyle.rawValue)|\(background.rawValue)"
    }
}

struct ReceiptPrivacyOptions: Equatable, Sendable {
    var mode: ReceiptPrivacyMode = .expenseOnly
    var hideSceneName: Bool = false
    var hideCustomCategoryNames: Bool = false
}

struct ReceiptCategoryItem: Identifiable, Equatable, Sendable {
    let id: String
    let name: String
    let isCustom: Bool
    let amountCents: Int64
    let count: Int
    let percentageRounded: Int
}

struct ReceiptMonthlyItem: Identifiable, Equatable, Sendable {
    let id: Int // 1..12
    let shortName: String // JAN..DEC
    let amountCents: Int64
    let percentageRounded: Int
}

struct ReceiptSnapshot: Identifiable, Equatable, Sendable {
    var id: String { "\(receiptType.rawValue)_\(receiptCode)_\(dateRangeText)" }
    let receiptType: ReceiptType
    let title: String
    let subtitle: String?
    let dateRangeText: String
    let spanNote: String?
    let sceneId: String?
    let sceneName: String?
    let totalExpenseCents: Int64
    let totalIncomeCents: Int64
    let balanceCents: Int64
    let transactionCount: Int
    let expenseCount: Int
    let incomeCount: Int
    let expenseDayCount: Int
    let averageLabel: String
    let averageAmountCents: Int64
    let categoryBreakdown: [ReceiptCategoryItem]
    let monthlyBreakdown: [ReceiptMonthlyItem]
    let receiptCode: String
    let footerText: String
    let hasAnyOrdinaryRecords: Bool
}

struct ReceiptDisplayRow: Identifiable, Equatable, Sendable {
    let id: String
    let leftText: String
    let rightText: String
}

/// Privacy-enforced, read-only display model consumed by ReceiptLayoutView and Phase 5B PNG renderer.
struct ReceiptDisplayModel: Equatable, Sendable {
    let receiptType: ReceiptType
    let title: String
    let subtitle: String?
    let dateRangeText: String
    let spanNote: String?
    let sceneLabel: String?
    let breakdownHeader: String?
    let breakdownRows: [ReceiptDisplayRow]
    let totalExpenseText: String?
    let totalIncomeText: String?
    let balanceText: String?
    let isBalanceNegative: Bool
    let metaRows: [ReceiptDisplayRow]
    let barcodeBars: [Double] // Normalized bar widths (1.0, 2.0, 3.0) + gaps
    let receiptCode: String
    let footerText: String
    let emptyStateMessage: String?
}

enum ReceiptSnapshotBuilder {
    private static let englishMonthsFull = [
        "", "JANUARY", "FEBRUARY", "MARCH", "APRIL", "MAY", "JUNE",
        "JULY", "AUGUST", "SEPTEMBER", "OCTOBER", "NOVEMBER", "DECEMBER"
    ]
    private static let englishMonthsShort = [
        "", "JAN", "FEB", "MAR", "APR", "MAY", "JUN",
        "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"
    ]

    static func fromMonthlySummary(
        _ summary: InsightsSummary,
        todayDateKey: String,
        sceneId: String?,
        sceneName: String?
    ) -> ReceiptSnapshot {
        let monthName = (1...12).contains(summary.month) ? englishMonthsFull[summary.month] : ""
        let title = "\(monthName) \(summary.year)"

        let todayYM = DateHelper.yearMonth(from: todayDateKey) ?? (2026, 1)
        let isCurrentMonth = (summary.year == todayYM.year && summary.month == todayYM.month)
        let totalDays = DateHelper.daysInMonth(year: summary.year, month: summary.month)
        let endDay = isCurrentMonth ? min(DateHelper.dayOfMonth(from: todayDateKey) ?? totalDays, totalDays) : totalDays
        let startStr = String(format: "%04d.%02d.01", summary.year, summary.month)
        let endStr = String(format: "%02d.%02d", summary.month, endDay)
        let dateRange = isCurrentMonth ? "\(startStr) — \(endStr) (截至今日)" : "\(startStr) — \(endStr)"

        let categories = adjustPercentages(
            summary.expenseCategories.map { item in
                ReceiptCategoryItem(
                    id: item.id,
                    name: item.name,
                    isCustom: item.id.hasPrefix("cat_custom_"),
                    amountCents: item.amountCents,
                    count: item.count,
                    percentageRounded: item.percentageRounded
                )
            },
            totalCents: summary.expenseCents
        )

        let code = String(format: "BL-%04d-%02d", summary.year, summary.month)
        return ReceiptSnapshot(
            receiptType: .monthly,
            title: title,
            subtitle: nil,
            dateRangeText: dateRange,
            spanNote: nil,
            sceneId: sceneId,
            sceneName: sceneName,
            totalExpenseCents: summary.expenseCents,
            totalIncomeCents: summary.incomeCents,
            balanceCents: summary.balanceCents,
            transactionCount: summary.totalRecordCount,
            expenseCount: summary.digest.expenseCount,
            incomeCount: summary.incomeCategories.reduce(0) { $0 + $1.count },
            expenseDayCount: summary.digest.expenseDaysCount,
            averageLabel: "日均支出",
            averageAmountCents: summary.averagePeriodExpenseCents,
            categoryBreakdown: categories,
            monthlyBreakdown: [],
            receiptCode: code,
            footerText: "THANK YOU FOR LIVING.",
            hasAnyOrdinaryRecords: summary.expenseCents > 0 || summary.incomeCents > 0 || summary.digest.expenseCount > 0 || !summary.incomeCategories.isEmpty
        )
    }

    static func fromYearlySummary(
        _ summary: InsightsSummary,
        todayDateKey: String,
        sceneId: String?,
        sceneName: String?
    ) -> ReceiptSnapshot {
        let todayYM = DateHelper.yearMonth(from: todayDateKey) ?? (2026, 1)
        let isCurrentYear = (summary.year == todayYM.year)
        let endStr = isCurrentYear
            ? String(format: "%02d.%02d (截至今日)", todayYM.month, DateHelper.dayOfMonth(from: todayDateKey) ?? 1)
            : "12.31"
        let dateRange = String(format: "%04d.01.01 — %@", summary.year, endStr)

        // Months (past & current only, no future months)
        let validMonths = summary.trendPoints.filter { !$0.isFuture }
        let rawMonths = validMonths.map { pt in
            ReceiptMonthlyItem(
                id: pt.id,
                shortName: (1...12).contains(pt.id) ? englishMonthsShort[pt.id] : "\(pt.id)",
                amountCents: pt.expenseCents,
                percentageRounded: InsightsCalculator.roundedPercentage(pt.expenseCents, of: summary.expenseCents)
            )
        }
        let adjustedMonths = adjustMonthPercentages(rawMonths, totalCents: summary.expenseCents)

        // Top 5 categories + merged "其他分类"
        let allCats = summary.expenseCategories
        let top5 = Array(allCats.prefix(5))
        let rest = Array(allCats.dropFirst(5))
        var mergedCats = top5.map { item in
            ReceiptCategoryItem(
                id: item.id,
                name: item.name,
                isCustom: item.id.hasPrefix("cat_custom_"),
                amountCents: item.amountCents,
                count: item.count,
                percentageRounded: item.percentageRounded
            )
        }
        if !rest.isEmpty {
            let restAmount = rest.reduce(Int64(0)) { $0 + $1.amountCents }
            let restCount = rest.reduce(0) { $0 + $1.count }
            mergedCats.append(ReceiptCategoryItem(
                id: "__other_merged__",
                name: "其他分类",
                isCustom: false,
                amountCents: restAmount,
                count: restCount,
                percentageRounded: InsightsCalculator.roundedPercentage(restAmount, of: summary.expenseCents)
            ))
        }
        let adjustedCats = adjustPercentages(mergedCats, totalCents: summary.expenseCents)

        return ReceiptSnapshot(
            receiptType: .yearly,
            title: "\(summary.year)",
            subtitle: "ANNUAL RECEIPT",
            dateRangeText: dateRange,
            spanNote: nil,
            sceneId: sceneId,
            sceneName: sceneName,
            totalExpenseCents: summary.expenseCents,
            totalIncomeCents: summary.incomeCents,
            balanceCents: summary.balanceCents,
            transactionCount: summary.totalRecordCount,
            expenseCount: summary.digest.expenseCount,
            incomeCount: summary.incomeCategories.reduce(0) { $0 + $1.count },
            expenseDayCount: summary.digest.expenseDaysCount,
            averageLabel: "月均支出",
            averageAmountCents: summary.averagePeriodExpenseCents,
            categoryBreakdown: adjustedCats,
            monthlyBreakdown: adjustedMonths,
            receiptCode: "BL-\(summary.year)",
            footerText: "A YEAR OF LITTLE THINGS.",
            hasAnyOrdinaryRecords: summary.expenseCents > 0 || summary.incomeCents > 0 || summary.digest.expenseCount > 0 || !summary.incomeCategories.isEmpty
        )
    }

    static func fromSceneDetail(
        _ detail: SceneDetailSummary,
        timeRange: SceneTimeRange,
        todayDateKey: String
    ) -> ReceiptSnapshot {
        let dateRange: String
        let spanNote: String?
        if case .allTime = timeRange {
            if let f = detail.firstDateKey, let l = detail.lastDateKey {
                dateRange = "\(f.replacingOccurrences(of: "-", with: ".")) — \(l.replacingOccurrences(of: "-", with: "."))"
                spanNote = "记录跨度 \(detail.recordSpanDays) 天"
            } else {
                dateRange = timeRange.displayLabel
                spanNote = nil
            }
        } else {
            dateRange = timeRange.displayLabel
            if let f = detail.firstDateKey, let l = detail.lastDateKey {
                spanNote = "记录跨度 \(f.replacingOccurrences(of: "-", with: ".")) — \(l.replacingOccurrences(of: "-", with: "."))"
            } else {
                spanNote = nil
            }
        }

        let categories = adjustPercentages(
            detail.expenseCategories.map { item in
                ReceiptCategoryItem(
                    id: item.id,
                    name: item.name,
                    isCustom: item.id.hasPrefix("cat_custom_"),
                    amountCents: item.amountCents,
                    count: item.count,
                    percentageRounded: item.percentageRounded
                )
            },
            totalCents: detail.expenseCents
        )

        let compactDate = (detail.lastDateKey ?? todayDateKey).replacingOccurrences(of: "-", with: "")
        let code = "BL-S-\(compactDate)"

        return ReceiptSnapshot(
            receiptType: .scene,
            title: detail.name,
            subtitle: detail.archived ? "ARCHIVED SCENE" : "SCENE RECEIPT",
            dateRangeText: dateRange,
            spanNote: spanNote,
            sceneId: detail.key.id,
            sceneName: detail.name,
            totalExpenseCents: detail.expenseCents,
            totalIncomeCents: detail.incomeCents,
            balanceCents: detail.balanceCents,
            transactionCount: detail.expenseCount + detail.incomeCount,
            expenseCount: detail.expenseCount,
            incomeCount: detail.incomeCount,
            expenseDayCount: detail.expenseDaysCount,
            averageLabel: "消费日均支出",
            averageAmountCents: detail.spendingDailyAverageCents,
            categoryBreakdown: categories,
            monthlyBreakdown: [],
            receiptCode: code,
            footerText: "A LITTLE TIME ELSEWHERE.",
            hasAnyOrdinaryRecords: detail.expenseCents > 0 || detail.incomeCents > 0 || detail.expenseCount > 0 || detail.incomeCount > 0
        )
    }

    private static func adjustPercentages(_ items: [ReceiptCategoryItem], totalCents: Int64) -> [ReceiptCategoryItem] {
        guard totalCents > 0, !items.isEmpty else { return items }
        let sum = items.reduce(0) { $0 + $1.percentageRounded }
        let diff = 100 - sum
        guard diff != 0 else { return items }
        var copy = items
        let first = copy[0]
        copy[0] = ReceiptCategoryItem(
            id: first.id,
            name: first.name,
            isCustom: first.isCustom,
            amountCents: first.amountCents,
            count: first.count,
            percentageRounded: max(0, first.percentageRounded + diff)
        )
        return copy
    }

    private static func adjustMonthPercentages(_ items: [ReceiptMonthlyItem], totalCents: Int64) -> [ReceiptMonthlyItem] {
        guard totalCents > 0, !items.isEmpty else { return items }
        let sum = items.reduce(0) { $0 + $1.percentageRounded }
        let diff = 100 - sum
        guard diff != 0, let maxIdx = items.indices.max(by: { items[$0].amountCents < items[$1].amountCents }) else {
            return items
        }
        var copy = items
        let target = copy[maxIdx]
        copy[maxIdx] = ReceiptMonthlyItem(
            id: target.id,
            shortName: target.shortName,
            amountCents: target.amountCents,
            percentageRounded: max(0, target.percentageRounded + diff)
        )
        return copy
    }
}

enum ReceiptDisplayModelBuilder {
    static func build(from snapshot: ReceiptSnapshot, options: ReceiptPrivacyOptions) -> ReceiptDisplayModel {
        let resolvedTitle: String = {
            if snapshot.receiptType == .scene && options.hideSceneName {
                return "生活场景"
            }
            return snapshot.title
        }()

        let resolvedSceneLabel: String? = {
            guard snapshot.receiptType != .scene else { return nil }
            guard !options.hideSceneName, let name = snapshot.sceneName, !name.isEmpty else { return nil }
            return "场景：\(name)"
        }()

        let emptyMsg: String? = {
            if !snapshot.hasAnyOrdinaryRecords {
                return "这段时间，还没有记录。"
            }
            if snapshot.totalExpenseCents == 0 && snapshot.totalIncomeCents > 0 {
                switch options.mode {
                case .expenseOnly:
                    return "当前周期暂无支出记录，可切换完整模式查看收入。"
                case .ratioOnly:
                    return "当前周期暂无支出记录，无法生成支出比例。"
                case .full:
                    return nil
                }
            }
            return nil
        }()

        var customIndex = 1
        func displayCategoryName(_ item: ReceiptCategoryItem) -> String {
            if options.hideCustomCategoryNames && item.isCustom {
                let label = String(format: "分类 %02d", customIndex)
                customIndex += 1
                return label
            }
            return item.name
        }

        let breakdownHeader: String?
        let breakdownRows: [ReceiptDisplayRow]

        if snapshot.receiptType == .yearly {
            var rows: [ReceiptDisplayRow] = []
            for m in snapshot.monthlyBreakdown {
                let right = (options.mode == .ratioOnly)
                    ? "\(m.percentageRounded)%"
                    : AmountParser.formatFixedTwoDecimals(cents: m.amountCents, includeSign: false, includeCurrencySymbol: false)
                rows.append(ReceiptDisplayRow(id: "m_\(m.id)", leftText: m.shortName, rightText: right))
            }
            for cat in snapshot.categoryBreakdown {
                let name = displayCategoryName(cat)
                let right = (options.mode == .ratioOnly)
                    ? "\(cat.percentageRounded)%"
                    : "\(AmountParser.formatFixedTwoDecimals(cents: cat.amountCents, includeSign: false, includeCurrencySymbol: false)) (\(cat.percentageRounded)%)"
                rows.append(ReceiptDisplayRow(id: "c_\(cat.id)", leftText: name, rightText: right))
            }
            breakdownHeader = rows.isEmpty ? nil : "月份与主要分类"
            breakdownRows = rows
        } else {
            breakdownHeader = nil
            breakdownRows = snapshot.categoryBreakdown.map { cat in
                let name = displayCategoryName(cat)
                let right = (options.mode == .ratioOnly)
                    ? "\(cat.percentageRounded)%"
                    : AmountParser.formatFixedTwoDecimals(cents: cat.amountCents, includeSign: false, includeCurrencySymbol: false)
                return ReceiptDisplayRow(id: cat.id, leftText: name, rightText: right)
            }
        }

        let totalExpenseText: String?
        let totalIncomeText: String?
        let balanceText: String?
        var metaRows: [ReceiptDisplayRow] = []

        switch options.mode {
        case .full:
            totalExpenseText = AmountParser.formatFixedTwoDecimals(cents: snapshot.totalExpenseCents, includeSign: false, includeCurrencySymbol: true)
            totalIncomeText = AmountParser.formatFixedTwoDecimals(cents: snapshot.totalIncomeCents, includeSign: false, includeCurrencySymbol: true)
            balanceText = AmountParser.formatFixedTwoDecimals(cents: snapshot.balanceCents, includeSign: true, includeCurrencySymbol: true)
            metaRows.append(ReceiptDisplayRow(id: "count", leftText: "记录笔数", rightText: "\(snapshot.transactionCount)"))
            metaRows.append(ReceiptDisplayRow(
                id: "avg",
                leftText: snapshot.averageLabel,
                rightText: AmountParser.formatFixedTwoDecimals(cents: snapshot.averageAmountCents, includeSign: false, includeCurrencySymbol: false)
            ))
            metaRows.append(ReceiptDisplayRow(id: "days", leftText: "有支出天数", rightText: "\(snapshot.expenseDayCount)"))
        case .expenseOnly:
            totalExpenseText = AmountParser.formatFixedTwoDecimals(cents: snapshot.totalExpenseCents, includeSign: false, includeCurrencySymbol: true)
            totalIncomeText = nil
            balanceText = nil
            metaRows.append(ReceiptDisplayRow(id: "exp_count", leftText: "支出笔数", rightText: "\(snapshot.expenseCount)"))
            metaRows.append(ReceiptDisplayRow(
                id: "avg",
                leftText: snapshot.averageLabel,
                rightText: AmountParser.formatFixedTwoDecimals(cents: snapshot.averageAmountCents, includeSign: false, includeCurrencySymbol: false)
            ))
            metaRows.append(ReceiptDisplayRow(id: "days", leftText: "有支出天数", rightText: "\(snapshot.expenseDayCount)"))
        case .ratioOnly:
            totalExpenseText = nil
            totalIncomeText = nil
            balanceText = nil
            metaRows.append(ReceiptDisplayRow(id: "exp_count", leftText: "支出笔数", rightText: "\(snapshot.expenseCount)"))
            metaRows.append(ReceiptDisplayRow(id: "days", leftText: "有支出天数", rightText: "\(snapshot.expenseDayCount)"))
        }

        let bars = generateDecorativeBarcode(seed: "\(snapshot.receiptCode)-\(snapshot.expenseCount)-\(snapshot.categoryBreakdown.count)")

        return ReceiptDisplayModel(
            receiptType: snapshot.receiptType,
            title: resolvedTitle,
            subtitle: snapshot.subtitle,
            dateRangeText: snapshot.dateRangeText,
            spanNote: snapshot.spanNote,
            sceneLabel: resolvedSceneLabel,
            breakdownHeader: breakdownHeader,
            breakdownRows: breakdownRows,
            totalExpenseText: totalExpenseText,
            totalIncomeText: totalIncomeText,
            balanceText: balanceText,
            isBalanceNegative: snapshot.balanceCents < 0,
            metaRows: metaRows,
            barcodeBars: bars,
            receiptCode: snapshot.receiptCode,
            footerText: snapshot.footerText,
            emptyStateMessage: emptyMsg
        )
    }

    /// Deterministic, non-sensitive decorative barcode pattern (never encodes IDs, remarks, or amounts).
    static func generateDecorativeBarcode(seed: String) -> [Double] {
        var hash: UInt64 = 5381
        for byte in seed.utf8 {
            hash = ((hash << 5) &+ hash) &+ UInt64(byte)
        }
        var bars: [Double] = []
        for i in 0..<36 {
            let bit = (hash >> UInt64(i % 64)) & 0x3
            let width: Double
            switch bit {
            case 0: width = 1.0
            case 1: width = 2.0
            case 2: width = 3.0
            default: width = 1.5
            }
            bars.append(width)
            hash = hash &* 6364136223846793005 &+ 1442695040888963407
        }
        return bars
    }
}
