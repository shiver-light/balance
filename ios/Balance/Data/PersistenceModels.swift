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

        var toRecord: TransactionRecord {
            TransactionRecord(
                id: id,
                date: date,
                dateKey: dateKey,
                type: TransactionType(rawValue: typeRaw) ?? .expense,
                amount: amount,
                categoryId: categoryId,
                sceneId: sceneId,
                remark: remark,
                hasReimbursement: hasReimbursement,
                sourceId: sourceId,
                isUserModified: isUserModified,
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
}

typealias TransactionEntity = BalanceSchemaV2.TransactionEntity
typealias CategoryEntity = BalanceSchemaV2.CategoryEntity
typealias LedgerSceneEntity = BalanceSchemaV2.LedgerSceneEntity

enum BalanceMigrationPlan: SchemaMigrationPlan {
    static var schemas: [any VersionedSchema.Type] {
        [BalanceSchemaV1.self, BalanceSchemaV2.self]
    }

    static var stages: [MigrationStage] {
        [
            MigrationStage.lightweight(fromVersion: BalanceSchemaV1.self, toVersion: BalanceSchemaV2.self)
        ]
    }
}

enum ModelContainerFactory {
    static func create(inMemory: Bool = false, url: URL? = nil) throws -> ModelContainer {
        let schema = Schema(versionedSchema: BalanceSchemaV2.self)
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
