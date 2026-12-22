import Foundation

enum TransactionType: String, Codable, CaseIterable, Sendable {
    case expense
    case income
    case reimbursement
    case reimbursementRecord

    var displayName: String {
        switch self {
        case .expense: return "支出"
        case .income: return "收入"
        case .reimbursement: return "报销"
        case .reimbursementRecord: return "报销记录"
        }
    }

    var isOrdinaryStatIncluded: Bool {
        self == .expense || self == .income
    }
}

enum CalendarDisplayMode: String, CaseIterable, Identifiable {
    case both = "收支"
    case balance = "结余"
    case income = "收入"
    case expense = "支出"

    var id: String { rawValue }
}

enum LedgerViewMode: String, CaseIterable {
    case calendar
    case list
}

enum SceneFilter: Equatable, Hashable, Sendable {
    case all
    case unassigned
    case scene(String)
}

struct LedgerScene: Identifiable, Equatable, Sendable {
    let id: String
    let name: String
    let sortOrder: Int
    let archived: Bool
    let createdAt: Date
}

struct TransactionRecord: Identifiable, Equatable, Sendable {
    let id: String
    let date: Date
    let dateKey: String
    let type: TransactionType
    let amount: Int64
    let categoryId: String
    let sceneId: String?
    let remark: String?
    let hasReimbursement: Bool
    let sourceId: String?
    let isUserModified: Bool
    let createdAt: Date
    let updatedAt: Date

    init(
        id: String,
        date: Date,
        dateKey: String,
        type: TransactionType,
        amount: Int64,
        categoryId: String,
        sceneId: String? = nil,
        remark: String? = nil,
        hasReimbursement: Bool,
        sourceId: String?,
        isUserModified: Bool,
        createdAt: Date,
        updatedAt: Date
    ) {
        self.id = id
        self.date = date
        self.dateKey = dateKey
        self.type = type
        self.amount = amount
        self.categoryId = categoryId
        self.sceneId = sceneId
        self.remark = remark
        self.hasReimbursement = hasReimbursement
        self.sourceId = sourceId
        self.isUserModified = isUserModified
        self.createdAt = createdAt
        self.updatedAt = updatedAt
    }
}

struct CategoryRecord: Identifiable, Equatable, Sendable {
    let id: String
    let name: String
    let type: TransactionType
    let icon: String
    let sortOrder: Int
    let archived: Bool
}

struct DailySummary: Equatable, Sendable {
    let dateKey: String
    let incomeCents: Int64
    let expenseCents: Int64

    var balanceCents: Int64 {
        incomeCents - expenseCents
    }
}

struct MonthlySummary: Equatable, Sendable {
    let year: Int
    let month: Int
    let incomeCents: Int64
    let expenseCents: Int64
    let recordCount: Int

    var balanceCents: Int64 {
        incomeCents - expenseCents
    }
}
