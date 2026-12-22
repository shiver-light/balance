import Foundation
import SwiftData

enum BalanceSchemaV1: VersionedSchema {
    static var versionIdentifier = Schema.Version(1, 0, 0)

    static var models: [any PersistentModel.Type] {
        [TransactionEntity.self, CategoryEntity.self]
    }

    @Model
    final class TransactionEntity {
        @Attribute(.unique) var id: String
        var date: Date
        var dateKey: String
        var typeRaw: String
        var amount: Int64
        var categoryId: String
        var remark: String?
        var hasReimbursement: Bool
        var sourceId: String?
        var isUserModified: Bool
        var createdAt: Date
        var updatedAt: Date

        init(
            id: String,
            date: Date,
            dateKey: String,
            typeRaw: String,
            amount: Int64,
            categoryId: String,
            remark: String? = nil,
            hasReimbursement: Bool = false,
            sourceId: String? = nil,
            isUserModified: Bool = false,
            createdAt: Date = Date(),
            updatedAt: Date = Date()
        ) {
            self.id = id
            self.date = date
            self.dateKey = dateKey
            self.typeRaw = typeRaw
            self.amount = amount
            self.categoryId = categoryId
            self.remark = remark
            self.hasReimbursement = hasReimbursement
            self.sourceId = sourceId
            self.isUserModified = isUserModified
            self.createdAt = createdAt
            self.updatedAt = updatedAt
        }
    }

    @Model
    final class CategoryEntity {
        @Attribute(.unique) var id: String
        var name: String
        var typeRaw: String
        var icon: String
        var sortOrder: Int
        var archived: Bool

        init(
            id: String,
            name: String,
            typeRaw: String,
            icon: String,
            sortOrder: Int,
            archived: Bool = false
        ) {
            self.id = id
            self.name = name
            self.typeRaw = typeRaw
            self.icon = icon
            self.sortOrder = sortOrder
            self.archived = archived
        }
    }
}

enum BalanceSchemaV2: VersionedSchema {
    static var versionIdentifier = Schema.Version(2, 0, 0)

    static var models: [any PersistentModel.Type] {
        [TransactionEntity.self, CategoryEntity.self, LedgerSceneEntity.self]
    }

    @Model
    final class TransactionEntity {
        @Attribute(.unique) var id: String
        var date: Date
        var dateKey: String
        var typeRaw: String
        var amount: Int64
        var categoryId: String
        var sceneId: String?
        var remark: String?
        var hasReimbursement: Bool
        var sourceId: String?
        var isUserModified: Bool
        var createdAt: Date
        var updatedAt: Date

        init(
            id: String,
            date: Date,
            dateKey: String,
            typeRaw: String,
            amount: Int64,
            categoryId: String,
            sceneId: String? = nil,
            remark: String? = nil,
            hasReimbursement: Bool = false,
            sourceId: String? = nil,
            isUserModified: Bool = false,
            createdAt: Date = Date(),
            updatedAt: Date = Date()
        ) {
            self.id = id
            self.date = date
            self.dateKey = dateKey
            self.typeRaw = typeRaw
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

    @Model
    final class CategoryEntity {
        @Attribute(.unique) var id: String
        var name: String
        var typeRaw: String
        var icon: String
        var sortOrder: Int
        var archived: Bool

        init(
            id: String,
            name: String,
            typeRaw: String,
            icon: String,
            sortOrder: Int,
            archived: Bool = false
        ) {
            self.id = id
            self.name = name
            self.typeRaw = typeRaw
            self.icon = icon
            self.sortOrder = sortOrder
            self.archived = archived
        }
    }

    @Model
    final class LedgerSceneEntity {
        @Attribute(.unique) var id: String
        var name: String
        var sortOrder: Int
        var archived: Bool
        var createdAt: Date

        init(
            id: String,
            name: String,
            sortOrder: Int,
            archived: Bool = false,
            createdAt: Date = Date()
        ) {
            self.id = id
            self.name = name
            self.sortOrder = sortOrder
            self.archived = archived
            self.createdAt = createdAt
        }
    }
}

enum BalanceSchemaV3: VersionedSchema {
    static var versionIdentifier = Schema.Version(3, 0, 0)

    static var models: [any PersistentModel.Type] {
        [TransactionEntity.self, CategoryEntity.self, LedgerSceneEntity.self, AccountEntity.self]
    }

    @Model
    final class TransactionEntity {
        @Attribute(.unique) var id: String
        var date: Date
        var dateKey: String
        var occurredTimeZoneId: String = ""
        var typeRaw: String
        var amount: Int64
        var categoryId: String
        var accountId: String = "acc_default_main"
        var toAccountId: String?
        var sceneId: String?
        var remark: String?
        var hasReimbursement: Bool
        var sourceId: String?
        var isUserModified: Bool
        var isPrivate: Bool = false
        var createdAt: Date?
        var updatedAt: Date

        init(
            id: String,
            date: Date,
            dateKey: String,
            occurredTimeZoneId: String = TimeZone.current.identifier,
            typeRaw: String,
            amount: Int64,
            categoryId: String,
            accountId: String = AccountRecord.defaultMainId,
            toAccountId: String? = nil,
            sceneId: String? = nil,
            remark: String? = nil,
            hasReimbursement: Bool = false,
            sourceId: String? = nil,
            isUserModified: Bool = false,
            isPrivate: Bool = false,
            createdAt: Date? = Date(),
            updatedAt: Date = Date()
        ) {
            self.id = id
            self.date = date
            self.dateKey = dateKey
            self.occurredTimeZoneId = occurredTimeZoneId
            self.typeRaw = typeRaw
            self.amount = amount
            self.categoryId = categoryId
            self.accountId = accountId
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

        var toRecord: TransactionRecord {
            TransactionRecord(
                id: id,
                date: date,
                dateKey: dateKey,
                occurredTimeZoneId: occurredTimeZoneId,
                type: TransactionType(rawValue: typeRaw) ?? .expense,
                amount: amount,
                categoryId: categoryId,
                accountId: accountId,
                toAccountId: toAccountId,
                sceneId: sceneId,
                remark: remark,
                hasReimbursement: hasReimbursement,
                sourceId: sourceId,
                isUserModified: isUserModified,
                isPrivate: isPrivate,
                createdAt: createdAt,
                updatedAt: updatedAt
            )
        }
    }

    @Model
    final class CategoryEntity {
        @Attribute(.unique) var id: String
        var name: String
        var typeRaw: String
        var icon: String
        var sortOrder: Int
        var archived: Bool

        init(
            id: String,
            name: String,
            typeRaw: String,
            icon: String,
            sortOrder: Int,
            archived: Bool = false
        ) {
            self.id = id
            self.name = name
            self.typeRaw = typeRaw
            self.icon = icon
            self.sortOrder = sortOrder
            self.archived = archived
        }

        var toRecord: CategoryRecord {
            CategoryRecord(
                id: id,
                name: name,
                type: TransactionType(rawValue: typeRaw) ?? .expense,
                icon: icon,
                sortOrder: sortOrder,
                archived: archived
            )
        }
    }

    @Model
    final class LedgerSceneEntity {
        @Attribute(.unique) var id: String
        var name: String
        var sortOrder: Int
        var archived: Bool
        var createdAt: Date

        init(
            id: String,
            name: String,
            sortOrder: Int,
            archived: Bool = false,
            createdAt: Date = Date()
        ) {
            self.id = id
            self.name = name
            self.sortOrder = sortOrder
            self.archived = archived
            self.createdAt = createdAt
        }

        var toRecord: LedgerScene {
            LedgerScene(
                id: id,
                name: name,
                sortOrder: sortOrder,
                archived: archived,
                createdAt: createdAt
            )
        }
    }

    @Model
    final class AccountEntity {
        @Attribute(.unique) var id: String
        var name: String
        var kindRaw: String
        var icon: String
        var initialBalanceCents: Int64
        var isPrivate: Bool
        var isDefault: Bool
        var sortOrder: Int
        var archived: Bool
        var createdAt: Date

        init(
            id: String,
            name: String,
            kindRaw: String,
            icon: String,
            initialBalanceCents: Int64 = 0,
            isPrivate: Bool = false,
            isDefault: Bool = false,
            sortOrder: Int = 0,
            archived: Bool = false,
            createdAt: Date = Date()
        ) {
            self.id = id
            self.name = name
            self.kindRaw = kindRaw
            self.icon = icon
            self.initialBalanceCents = initialBalanceCents
            self.isPrivate = isPrivate
            self.isDefault = isDefault
            self.sortOrder = sortOrder
            self.archived = archived
            self.createdAt = createdAt
        }

        var toRecord: AccountRecord {
            AccountRecord(
                id: id,
                name: name,
                kind: AccountKind(rawValue: kindRaw) ?? .custom,
                icon: icon,
                initialBalanceCents: initialBalanceCents,
                isPrivate: isPrivate,
                isDefault: isDefault,
                sortOrder: sortOrder,
                archived: archived,
                createdAt: createdAt
            )
        }
    }
}

typealias TransactionEntity = BalanceSchemaV3.TransactionEntity
typealias CategoryEntity = BalanceSchemaV3.CategoryEntity
typealias LedgerSceneEntity = BalanceSchemaV3.LedgerSceneEntity
typealias AccountEntity = BalanceSchemaV3.AccountEntity

enum BalanceMigrationPlan: SchemaMigrationPlan {
    static var schemas: [any VersionedSchema.Type] {
        [BalanceSchemaV1.self, BalanceSchemaV2.self, BalanceSchemaV3.self]
    }

    static var stages: [MigrationStage] {
        [
            MigrationStage.lightweight(fromVersion: BalanceSchemaV1.self, toVersion: BalanceSchemaV2.self),
            MigrationStage.custom(
                fromVersion: BalanceSchemaV2.self,
                toVersion: BalanceSchemaV3.self,
                willMigrate: nil,
                didMigrate: { context in
                    let existingAccounts = try context.fetch(FetchDescriptor<BalanceSchemaV3.AccountEntity>())
                    if !existingAccounts.contains(where: { $0.id == AccountRecord.defaultMainId }) {
                        context.insert(BalanceSchemaV3.AccountEntity(
                            id: AccountRecord.defaultMainId,
                            name: "日常账户",
                            kindRaw: AccountKind.cash.rawValue,
                            icon: AccountKind.cash.defaultIcon,
                            initialBalanceCents: 0,
                            isPrivate: false,
                            isDefault: true,
                            sortOrder: 0,
                            archived: false,
                            createdAt: Date()
                        ))
                    }
                    let tzId = TimeZone.current.identifier
                    let txs = try context.fetch(FetchDescriptor<BalanceSchemaV3.TransactionEntity>())
                    for tx in txs {
                        if tx.accountId.isEmpty {
                            tx.accountId = AccountRecord.defaultMainId
                        }
                        if tx.occurredTimeZoneId.isEmpty {
                            tx.occurredTimeZoneId = tzId
                        }
                        // Legacy records have unknown original creation time
                        tx.createdAt = nil
                    }
                    try context.save()
                }
            )
        ]
    }
}

enum ModelContainerFactory {
    static func create(inMemory: Bool = false, url: URL? = nil) throws -> ModelContainer {
        let schema = Schema(versionedSchema: BalanceSchemaV3.self)
        let config: ModelConfiguration
        if let url {
            config = ModelConfiguration(schema: schema, url: url)
        } else {
            config = ModelConfiguration(schema: schema, isStoredInMemoryOnly: inMemory)
        }
        return try ModelContainer(
            for: schema,
            migrationPlan: BalanceMigrationPlan.self,
            configurations: [config]
        )
    }
}
