import Foundation

enum TransactionType: String, Codable, CaseIterable, Sendable {
    case expense
    case income
    case transfer
    case reimbursement
    case reimbursementRecord

    var displayName: String {
        switch self {
        case .expense: return "支出"
        case .income: return "收入"
        case .transfer: return "转账"
        case .reimbursement: return "报销"
        case .reimbursementRecord: return "报销记录"
        }
    }

    var isOrdinaryStatIncluded: Bool {
        self == .expense || self == .income
    }
}

enum AccountKind: String, Codable, CaseIterable, Identifiable, Sendable {
    case wechat
    case alipay
    case bankCard
    case cash
    case custom

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .wechat: return "微信"
        case .alipay: return "支付宝"
        case .bankCard: return "银行卡"
        case .cash: return "现金"
        case .custom: return "自定义"
        }
    }

    var defaultIcon: String {
        switch self {
        case .wechat: return "wechat"
        case .alipay: return "alipay"
        case .bankCard: return "bankCard"
        case .cash: return "cash"
        case .custom: return "wallet"
        }
    }
}

struct AccountRecord: Identifiable, Equatable, Codable, Sendable {
    static let defaultMainId = "acc_default_main"
    static let defaultPrivateId = "acc_private_default"

    let id: String
    let name: String
    let kind: AccountKind
    let icon: String
    let initialBalanceCents: Int64
    let isPrivate: Bool
    let isDefault: Bool
    let sortOrder: Int
    let archived: Bool
    let createdAt: Date
}

enum TransactionSortOrder: String, CaseIterable, Identifiable, Sendable {
    case occurredTimeDesc = "按交易时间"
    case createdTimeDesc = "按记录时间"

    var id: String { rawValue }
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

struct TransactionRecord: Identifiable, Equatable, Codable, Sendable {
    let id: String
    let date: Date
    let dateKey: String
    let occurredTimeZoneId: String
    let type: TransactionType
    let amount: Int64
    let categoryId: String
    let accountId: String
    let toAccountId: String?
    let sceneId: String?
    let remark: String?
    let hasReimbursement: Bool
    let sourceId: String?
    let isUserModified: Bool
    let isPrivate: Bool
    let createdAt: Date?
    let updatedAt: Date

    var occurredAt: Date { date }

    var isEdited: Bool {
        guard let createdAt else { return isUserModified }
        return updatedAt.timeIntervalSince(createdAt) > 1.0 || isUserModified
    }

    init(
        id: String,
        date: Date,
        dateKey: String,
        occurredTimeZoneId: String = TimeZone.current.identifier,
        type: TransactionType,
        amount: Int64,
        categoryId: String,
        accountId: String = AccountRecord.defaultMainId,
        toAccountId: String? = nil,
        sceneId: String? = nil,
        remark: String? = nil,
        hasReimbursement: Bool,
        sourceId: String?,
        isUserModified: Bool,
        isPrivate: Bool = false,
        createdAt: Date?,
        updatedAt: Date
    ) {
        self.id = id
        self.date = date
        self.dateKey = dateKey
        self.occurredTimeZoneId = occurredTimeZoneId.isEmpty ? TimeZone.current.identifier : occurredTimeZoneId
        self.type = type
        self.amount = amount
        self.categoryId = categoryId
        self.accountId = accountId.isEmpty ? AccountRecord.defaultMainId : accountId
        self.toAccountId = toAccountId
        self.sceneId = sceneId
        self.remark = remark
        self.hasReimbursement = hasReimbursement
        self.sourceId = sourceId
        self.isUserModified = isUserModified
        self.isPrivate = isPrivate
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
