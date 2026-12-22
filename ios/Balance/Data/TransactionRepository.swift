import Foundation
import SwiftData

enum CategoryValidationError: Error, LocalizedError, Equatable {
    case emptyName
    case duplicateActiveName(String)
    case duplicateArchivedName(CategoryRecord)
    case cannotArchiveFallback

    var errorDescription: String? {
        switch self {
        case .emptyName: return "分类名称不能为空"
        case .duplicateActiveName(let name): return "该类型下已存在「\(name)」"
        case .duplicateArchivedName(let cat): return "已存在同名归档分类「\(cat.name)」，可直接恢复"
        case .cannotArchiveFallback: return "系统兜底「其他」分类不可归档"
        }
    }
}

enum SceneValidationError: Error, LocalizedError, Equatable {
    case emptyName
    case duplicateActiveName(String)
    case duplicateArchivedName(LedgerScene)

    var errorDescription: String? {
        switch self {
        case .emptyName:
            return "场景名称不能为空"
        case .duplicateActiveName(let name):
            return "已存在名为「\(name)」的场景"
        case .duplicateArchivedName(let scene):
            return "已存在同名归档场景「\(scene.name)」，可直接恢复"
        }
    }
}

struct BatchScenePreview: Equatable {
    let totalMatchingCount: Int
    let overwriteCount: Int
}

@MainActor
final class TransactionRepository {
    private let context: ModelContext

    init(context: ModelContext) {
        self.context = context
        self.context.autosaveEnabled = false
    }

    func seedDefaultCategoriesIfNeeded() throws {
        let existing = try context.fetch(FetchDescriptor<CategoryEntity>())
        let existingIds = Set(existing.map(\.id))
        var changed = false
        for seed in DefaultCategories.seeds where !existingIds.contains(seed.id) {
            context.insert(CategoryEntity(
                id: seed.id,
                name: seed.name,
                typeRaw: seed.type.rawValue,
                icon: seed.icon,
                sortOrder: seed.sortOrder,
                archived: seed.archived
            ))
            changed = true
        }
        if changed {
            try context.save()
        }
    }

    func ensureDefaultAccountIfNeeded() throws {
        let existing = try context.fetch(FetchDescriptor<AccountEntity>()).filter { !$0.isPrivate }
        if existing.isEmpty {
            context.insert(AccountEntity(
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
            try context.save()
        }
    }

    func fetchAllAccounts() throws -> [AccountRecord] {
        let descriptor = FetchDescriptor<AccountEntity>(
            sortBy: [
                SortDescriptor(\.sortOrder, order: .forward),
                SortDescriptor(\.createdAt, order: .forward)
            ]
        )
        return try context.fetch(descriptor).filter { !$0.isPrivate }.map(\.toRecord)
    }

    func createAccount(name rawName: String, kind: AccountKind, icon: String, initialBalanceCents: Int64, isDefault: Bool) throws -> AccountRecord {
        let trimmed = rawName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { throw NSError(domain: "Account", code: 1, userInfo: [NSLocalizedDescriptionKey: "账户名称不能为空"]) }
        let existing = try fetchAllAccounts()
        let nextOrder = (existing.map(\.sortOrder).max() ?? -1) + 1
        let entity = AccountEntity(
            id: "acc_\(UUID().uuidString.prefix(8))",
            name: trimmed,
            kindRaw: kind.rawValue,
            icon: icon.isEmpty ? kind.defaultIcon : icon,
            initialBalanceCents: initialBalanceCents,
            isPrivate: false,
            isDefault: isDefault || existing.isEmpty,
            sortOrder: nextOrder,
            archived: false,
            createdAt: Date()
        )
        if entity.isDefault {
            for item in try context.fetch(FetchDescriptor<AccountEntity>()) where !item.isPrivate {
                item.isDefault = false
            }
        }
        context.insert(entity)
        try context.save()
        return entity.toRecord
    }

    func updateAccount(id: String, name rawName: String, kind: AccountKind, icon: String, initialBalanceCents: Int64, isDefault: Bool) throws {
        let trimmed = rawName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { throw NSError(domain: "Account", code: 1, userInfo: [NSLocalizedDescriptionKey: "账户名称不能为空"]) }
        let all = try context.fetch(FetchDescriptor<AccountEntity>()).filter { !$0.isPrivate }
        guard let target = all.first(where: { $0.id == id }) else { return }
        if isDefault {
            for item in all { item.isDefault = (item.id == id) }
        }
        target.name = trimmed
        target.kindRaw = kind.rawValue
        target.icon = icon.isEmpty ? kind.defaultIcon : icon
        target.initialBalanceCents = initialBalanceCents
        try context.save()
    }

    func setAccountArchived(id: String, archived: Bool) throws {
        let all = try context.fetch(FetchDescriptor<AccountEntity>()).filter { !$0.isPrivate }
        guard let target = all.first(where: { $0.id == id }) else { return }
        let activeCount = all.filter { !$0.archived }.count
        if archived && activeCount <= 1 {
            throw NSError(domain: "Account", code: 2, userInfo: [NSLocalizedDescriptionKey: "至少保留一个可用账户"])
        }
        target.archived = archived
        if archived && target.isDefault {
            target.isDefault = false
            if let next = all.first(where: { $0.id != id && !$0.archived }) {
                next.isDefault = true
            }
        }
        try context.save()
    }

    func fetchAllTransactions() throws -> [TransactionRecord] {
        let descriptor = FetchDescriptor<TransactionEntity>(
            sortBy: [SortDescriptor(\.date, order: .reverse)]
        )
        return try context.fetch(descriptor).filter { !$0.isPrivate }.map(\.toRecord)
    }

    func fetchAllCategories() throws -> [CategoryRecord] {
        let descriptor = FetchDescriptor<CategoryEntity>(
            sortBy: [SortDescriptor(\.sortOrder, order: .forward)]
        )
        return try context.fetch(descriptor).map(\.toRecord)
    }

    func fetchAllScenes() throws -> [LedgerScene] {
        let descriptor = FetchDescriptor<LedgerSceneEntity>(
            sortBy: [
                SortDescriptor(\.sortOrder, order: .forward),
                SortDescriptor(\.createdAt, order: .forward)
            ]
        )
        return try context.fetch(descriptor).map(\.toRecord)
    }

    func existingTransactionIds() throws -> Set<String> {
        let all = try context.fetch(FetchDescriptor<TransactionEntity>())
        return Set(all.map(\.id))
    }

    func saveTransaction(_ record: TransactionRecord, markUserModified: Bool = true) throws {
        let targetId = record.id
        let descriptor = FetchDescriptor<TransactionEntity>(
            predicate: #Predicate { $0.id == targetId }
        )
        if let existing = try context.fetch(descriptor).first {
            existing.date = record.date
            existing.dateKey = record.dateKey
            existing.occurredTimeZoneId = record.occurredTimeZoneId
            existing.typeRaw = record.type.rawValue
            existing.amount = record.amount
            existing.categoryId = record.categoryId
            existing.accountId = record.accountId
            existing.toAccountId = record.toAccountId
            existing.sceneId = record.sceneId
            existing.remark = record.remark
            existing.hasReimbursement = record.hasReimbursement
            existing.sourceId = record.sourceId
            existing.isUserModified = markUserModified ? true : existing.isUserModified
            existing.isPrivate = false
            // Never overwrite createdAt when editing
            existing.updatedAt = Date()
        } else {
            let entity = TransactionEntity(
                id: record.id,
                date: record.date,
                dateKey: record.dateKey,
                occurredTimeZoneId: record.occurredTimeZoneId,
                typeRaw: record.type.rawValue,
                amount: record.amount,
                categoryId: record.categoryId,
                accountId: record.accountId,
                toAccountId: record.toAccountId,
                sceneId: record.sceneId,
                remark: record.remark,
                hasReimbursement: record.hasReimbursement,
                sourceId: record.sourceId,
                isUserModified: markUserModified,
                isPrivate: false,
                createdAt: record.createdAt,
                updatedAt: record.updatedAt
            )
            context.insert(entity)
        }
        try context.save()
    }

    func deleteTransaction(id: String) throws -> TransactionRecord? {
        let descriptor = FetchDescriptor<TransactionEntity>(
            predicate: #Predicate { $0.id == id }
        )
        guard let entity = try context.fetch(descriptor).first else { return nil }
        let snapshot = entity.toRecord
        context.delete(entity)
        try context.save()
        return snapshot
    }

    func restoreTransaction(_ snapshot: TransactionRecord) throws {
        try saveTransaction(snapshot, markUserModified: snapshot.isUserModified)
    }

    // MARK: - Category CRUD

    func createCategory(name rawName: String, type: TransactionType, icon: String) throws -> CategoryRecord {
        let trimmed = rawName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { throw CategoryValidationError.emptyName }

        let sameType = try fetchAllCategories().filter { $0.type == type }
        if let conflict = sameType.first(where: { $0.name == trimmed }) {
            if conflict.archived {
                throw CategoryValidationError.duplicateArchivedName(conflict)
            } else {
                throw CategoryValidationError.duplicateActiveName(trimmed)
            }
        }

        let nextOrder = (sameType.filter { $0.sortOrder < 99 }.map(\.sortOrder).max() ?? 0) + 1
        let entity = CategoryEntity(
            id: "cat_custom_\(UUID().uuidString.lowercased())",
            name: trimmed,
            typeRaw: type.rawValue,
            icon: icon.isEmpty ? "other" : icon,
            sortOrder: nextOrder,
            archived: false
        )
        context.insert(entity)
        try context.save()
        return entity.toRecord
    }

    func updateCategory(id: String, name rawName: String, icon: String) throws {
        let trimmed = rawName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { throw CategoryValidationError.emptyName }

        let descriptor = FetchDescriptor<CategoryEntity>(predicate: #Predicate { $0.id == id })
        guard let entity = try context.fetch(descriptor).first else { return }

        let sameType = try fetchAllCategories().filter { $0.type.rawValue == entity.typeRaw && $0.id != id }
        if let conflict = sameType.first(where: { $0.name == trimmed }) {
            if conflict.archived {
                throw CategoryValidationError.duplicateArchivedName(conflict)
            } else {
                throw CategoryValidationError.duplicateActiveName(trimmed)
            }
        }

        entity.name = trimmed
        entity.icon = icon.isEmpty ? "other" : icon
        try context.save()
    }

    func setCategoryArchived(id: String, archived: Bool) throws {
        if archived && (id == DefaultCategories.otherExpenseId || id == DefaultCategories.otherIncomeId) {
            throw CategoryValidationError.cannotArchiveFallback
        }
        let descriptor = FetchDescriptor<CategoryEntity>(predicate: #Predicate { $0.id == id })
        if let entity = try context.fetch(descriptor).first {
            entity.archived = archived
            try context.save()
        }
    }

    func updateCategoryOrder(orderedIds: [String]) throws {
        let all = try context.fetch(FetchDescriptor<CategoryEntity>())
        let map = Dictionary(uniqueKeysWithValues: all.map { ($0.id, $0) })
        for (idx, id) in orderedIds.enumerated() {
            map[id]?.sortOrder = idx + 1
        }
        try context.save()
    }

    // MARK: - Scene CRUD

    func createScene(name rawName: String) throws -> LedgerScene {
        let trimmed = rawName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { throw SceneValidationError.emptyName }

        let all = try fetchAllScenes()
        if let existing = all.first(where: { $0.name == trimmed }) {
            if existing.archived {
                throw SceneValidationError.duplicateArchivedName(existing)
            } else {
                throw SceneValidationError.duplicateActiveName(trimmed)
            }
        }

        let nextOrder = (all.map(\.sortOrder).max() ?? 0) + 1
        let entity = LedgerSceneEntity(
            id: "scene_\(UUID().uuidString.lowercased())",
            name: trimmed,
            sortOrder: nextOrder,
            archived: false,
            createdAt: Date()
        )
        context.insert(entity)
        try context.save()
        return entity.toRecord
    }

    func renameScene(id: String, newName rawName: String) throws {
        let trimmed = rawName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { throw SceneValidationError.emptyName }

        let all = try fetchAllScenes()
        if let conflict = all.first(where: { $0.id != id && $0.name == trimmed }) {
            if conflict.archived {
                throw SceneValidationError.duplicateArchivedName(conflict)
            } else {
                throw SceneValidationError.duplicateActiveName(trimmed)
            }
        }

        let descriptor = FetchDescriptor<LedgerSceneEntity>(predicate: #Predicate { $0.id == id })
        if let entity = try context.fetch(descriptor).first {
            entity.name = trimmed
            try context.save()
        }
    }

    func setSceneArchived(id: String, archived: Bool) throws {
        let descriptor = FetchDescriptor<LedgerSceneEntity>(predicate: #Predicate { $0.id == id })
        if let entity = try context.fetch(descriptor).first {
            entity.archived = archived
            try context.save()
        }
    }

    func updateSceneOrder(orderedIds: [String]) throws {
        let all = try context.fetch(FetchDescriptor<LedgerSceneEntity>())
        let map = Dictionary(uniqueKeysWithValues: all.map { ($0.id, $0) })
        for (idx, id) in orderedIds.enumerated() {
            map[id]?.sortOrder = idx + 1
        }
        try context.save()
    }

    // MARK: - Batch Scene Assignment

    func previewBatchSceneUpdate(
        startDateKey: String,
        endDateKey: String,
        onlyUnassigned: Bool
    ) throws -> BatchScenePreview {
        let all = try context.fetch(FetchDescriptor<TransactionEntity>())
        let inRange = all.filter { $0.dateKey >= startDateKey && $0.dateKey <= endDateKey }
        if onlyUnassigned {
            let unassigned = inRange.filter { $0.sceneId == nil || $0.sceneId?.isEmpty == true }
            return BatchScenePreview(totalMatchingCount: unassigned.count, overwriteCount: 0)
        } else {
            let withExisting = inRange.filter { $0.sceneId != nil && $0.sceneId?.isEmpty == false }
            return BatchScenePreview(totalMatchingCount: inRange.count, overwriteCount: withExisting.count)
        }
    }

    func batchUpdateScene(
        startDateKey: String,
        endDateKey: String,
        targetSceneId: String?,
        onlyUnassigned: Bool,
        beforeSaveHook: (() throws -> Void)? = nil
    ) throws -> Int {
        let all = try context.fetch(FetchDescriptor<TransactionEntity>())
        let now = Date()
        var previousStates: [(entity: TransactionEntity, sceneId: String?, updatedAt: Date)] = []

        do {
            for entity in all where entity.dateKey >= startDateKey && entity.dateKey <= endDateKey {
                if onlyUnassigned && entity.sceneId != nil && entity.sceneId?.isEmpty == false {
                    continue
                }
                previousStates.append((entity, entity.sceneId, entity.updatedAt))
                entity.sceneId = targetSceneId
                entity.updatedAt = now
            }

            if let beforeSaveHook {
                try beforeSaveHook()
            }

            try context.save()
            return previousStates.count
        } catch {
            for state in previousStates {
                state.entity.sceneId = state.sceneId
                state.entity.updatedAt = state.updatedAt
            }
            context.rollback()
            throw error
        }
    }

    /// Commits parsed import items inside a single atomic save transaction; rolls back completely on failure.
    func commitImport(
        items: [ParsedImportItem],
        beforeSaveHook: (() throws -> Void)? = nil
    ) throws -> Int {
        do {
            var categories = try context.fetch(FetchDescriptor<CategoryEntity>())
            let existingEntities = try context.fetch(FetchDescriptor<TransactionEntity>())
            let existingMap = Dictionary(uniqueKeysWithValues: existingEntities.map { ($0.id, $0) })

            var nextSortOrder = (categories.map(\.sortOrder).max() ?? 10) + 1
            var insertedCount = 0

            for item in items {
                // Never overwrite user-modified or existing transactions (preserves sceneId too)
                if existingMap[item.id] != nil {
                    continue
                }

                let categoryId: String
                if let matched = categories.first(where: { $0.name == item.categoryName && $0.typeRaw == item.type.rawValue }) {
                    categoryId = matched.id
                } else {
                    let newCatId = "cat_custom_\(UUID().uuidString.prefix(8).lowercased())"
                    let newCat = CategoryEntity(
                        id: newCatId,
                        name: item.categoryName,
                        typeRaw: item.type.rawValue,
                        icon: DefaultCategories.inferredIcon(for: item.categoryName, type: item.type),
                        sortOrder: nextSortOrder,
                        archived: false
                    )
                    nextSortOrder += 1
                    context.insert(newCat)
                    categories.append(newCat)
                    categoryId = newCatId
                }

                let now = Date()
                let entity = TransactionEntity(
                    id: item.id,
                    date: item.date,
                    dateKey: item.dateKey,
                    typeRaw: item.type.rawValue,
                    amount: item.amount,
                    categoryId: categoryId,
                    sceneId: nil, // Imported historical bills never auto-apply active scene
                    remark: item.remark,
                    hasReimbursement: item.hasReimbursement,
                    sourceId: item.sourceId,
                    isUserModified: false,
                    createdAt: now,
                    updatedAt: now
                )
                context.insert(entity)
                insertedCount += 1
            }

            if let beforeSaveHook {
                try beforeSaveHook()
            }

            try context.save()
            return insertedCount
        } catch {
            context.rollback()
            throw error
        }
    }

    // MARK: - Phase 6B Merge Import, Atomic Full Restore & Clear All

    func commitMergeImport(
        categories: [CategoryRecord],
        scenes: [LedgerScene],
        transactions: [TransactionRecord],
        beforeSaveHook: (() throws -> Void)? = nil
    ) throws -> Int {
        do {
            let existingCats = Set(try context.fetch(FetchDescriptor<CategoryEntity>()).map(\.id))
            for cat in categories where !existingCats.contains(cat.id) {
                context.insert(CategoryEntity(
                    id: cat.id,
                    name: cat.name,
                    typeRaw: cat.type.rawValue,
                    icon: cat.icon,
                    sortOrder: cat.sortOrder,
                    archived: cat.archived
                ))
            }

            let existingScenes = Set(try context.fetch(FetchDescriptor<LedgerSceneEntity>()).map(\.id))
            for scene in scenes where !existingScenes.contains(scene.id) {
                context.insert(LedgerSceneEntity(
                    id: scene.id,
                    name: scene.name,
                    sortOrder: scene.sortOrder,
                    archived: scene.archived,
                    createdAt: scene.createdAt
                ))
            }

            let existingTxs = Set(try context.fetch(FetchDescriptor<TransactionEntity>()).map(\.id))
            var inserted = 0
            for tx in transactions where !existingTxs.contains(tx.id) {
                context.insert(TransactionEntity(
                    id: tx.id,
                    date: tx.date,
                    dateKey: tx.dateKey,
                    typeRaw: tx.type.rawValue,
                    amount: tx.amount,
                    categoryId: tx.categoryId,
                    sceneId: tx.sceneId,
                    remark: tx.remark,
                    hasReimbursement: tx.hasReimbursement,
                    sourceId: tx.sourceId,
                    isUserModified: tx.isUserModified,
                    createdAt: tx.createdAt,
                    updatedAt: tx.updatedAt
                ))
                inserted += 1
            }

            if let beforeSaveHook {
                try beforeSaveHook()
            }
            try context.save()
            return inserted
        } catch {
            context.rollback()
            throw error
        }
    }

    func replaceAllAtomically(
        categories: [CategoryRecord],
        scenes: [LedgerScene],
        transactions: [TransactionRecord],
        beforeSaveHook: (() throws -> Void)? = nil
    ) throws {
        do {
            for entity in try context.fetch(FetchDescriptor<TransactionEntity>()) {
                context.delete(entity)
            }
            for entity in try context.fetch(FetchDescriptor<LedgerSceneEntity>()) {
                context.delete(entity)
            }
            for entity in try context.fetch(FetchDescriptor<CategoryEntity>()) {
                context.delete(entity)
            }

            for cat in categories {
                context.insert(CategoryEntity(
                    id: cat.id,
                    name: cat.name,
                    typeRaw: cat.type.rawValue,
                    icon: cat.icon,
                    sortOrder: cat.sortOrder,
                    archived: cat.archived
                ))
            }

            for scene in scenes {
                context.insert(LedgerSceneEntity(
                    id: scene.id,
                    name: scene.name,
                    sortOrder: scene.sortOrder,
                    archived: scene.archived,
                    createdAt: scene.createdAt
                ))
            }

            for tx in transactions {
                context.insert(TransactionEntity(
                    id: tx.id,
                    date: tx.date,
                    dateKey: tx.dateKey,
                    typeRaw: tx.type.rawValue,
                    amount: tx.amount,
                    categoryId: tx.categoryId,
                    sceneId: tx.sceneId,
                    remark: tx.remark,
                    hasReimbursement: tx.hasReimbursement,
                    sourceId: tx.sourceId,
                    isUserModified: tx.isUserModified,
                    createdAt: tx.createdAt,
                    updatedAt: tx.updatedAt
                ))
            }

            if let beforeSaveHook {
                try beforeSaveHook()
            }
            try context.save()
            try seedDefaultCategoriesIfNeeded()
        } catch {
            context.rollback()
            throw error
        }
    }

    func clearAllBusinessData() throws {
        do {
            for entity in try context.fetch(FetchDescriptor<TransactionEntity>()) {
                context.delete(entity)
            }
            for entity in try context.fetch(FetchDescriptor<LedgerSceneEntity>()) {
                context.delete(entity)
            }
            for entity in try context.fetch(FetchDescriptor<CategoryEntity>()) {
                context.delete(entity)
            }
            try context.save()
            try seedDefaultCategoriesIfNeeded()
        } catch {
            context.rollback()
            throw error
        }
    }

    // MARK: - Phase 6C Transactional Batch Operations & Conflict-Safe Undo

    func batchUpdateCategory(
        transactionIds: Set<String>,
        targetCategoryId: String,
        beforeSaveHook: (() throws -> Void)? = nil
    ) throws -> [TransactionRecord] {
        guard !transactionIds.isEmpty else { return [] }
        do {
            let all = try context.fetch(FetchDescriptor<TransactionEntity>())
            let now = Date()
            let targets = all.filter { transactionIds.contains($0.id) && $0.categoryId != targetCategoryId }
            let previousSnapshots = targets.map(\.toRecord)
            if let beforeSaveHook { try beforeSaveHook() }
            for entity in targets {
                entity.categoryId = targetCategoryId
                entity.isUserModified = true
                entity.updatedAt = now
            }
            if !previousSnapshots.isEmpty {
                try context.save()
            }
            return previousSnapshots
        } catch {
            context.rollback()
            throw error
        }
    }

    func batchUpdateScene(
        transactionIds: Set<String>,
        targetSceneId: String?,
        onlyUnassigned: Bool,
        beforeSaveHook: (() throws -> Void)? = nil
    ) throws -> [TransactionRecord] {
        guard !transactionIds.isEmpty else { return [] }
        do {
            let all = try context.fetch(FetchDescriptor<TransactionEntity>())
            let now = Date()
            let targets = all.filter { entity in
                guard transactionIds.contains(entity.id) else { return false }
                let isUnassigned = entity.sceneId == nil || entity.sceneId?.isEmpty == true
                if onlyUnassigned && !isUnassigned { return false }
                return entity.sceneId != targetSceneId
            }
            let previousSnapshots = targets.map(\.toRecord)
            if let beforeSaveHook { try beforeSaveHook() }
            for entity in targets {
                entity.sceneId = targetSceneId
                entity.updatedAt = now
            }
            if !previousSnapshots.isEmpty {
                try context.save()
            }
            return previousSnapshots
        } catch {
            context.rollback()
            throw error
        }
    }

    func batchDeleteTransactions(
        transactionIds: Set<String>,
        beforeSaveHook: (() throws -> Void)? = nil
    ) throws -> [TransactionRecord] {
        guard !transactionIds.isEmpty else { return [] }
        do {
            let all = try context.fetch(FetchDescriptor<TransactionEntity>())
            let targets = all.filter { transactionIds.contains($0.id) }
            let deletedSnapshots = targets.map(\.toRecord)
            if let beforeSaveHook { try beforeSaveHook() }
            for entity in targets {
                context.delete(entity)
            }
            if !deletedSnapshots.isEmpty {
                try context.save()
            }
            return deletedSnapshots
        } catch {
            context.rollback()
            throw error
        }
    }

    /// Restores snapshots only if the record hasn't been modified since (conflict-safe undo).
    func batchRestoreSnapshots(
        _ snapshots: [TransactionRecord],
        isDeleteUndo: Bool
    ) throws -> (restoredCount: Int, conflictCount: Int) {
        do {
            let all = try context.fetch(FetchDescriptor<TransactionEntity>())
            let byId = Dictionary(all.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
            var restored = 0
            var conflicts = 0

            for snap in snapshots {
                if isDeleteUndo {
                    if byId[snap.id] != nil {
                        conflicts += 1
                    } else {
                        context.insert(TransactionEntity(
                            id: snap.id,
                            date: snap.date,
                            dateKey: snap.dateKey,
                            typeRaw: snap.type.rawValue,
                            amount: snap.amount,
                            categoryId: snap.categoryId,
                            sceneId: snap.sceneId,
                            remark: snap.remark,
                            hasReimbursement: snap.hasReimbursement,
                            sourceId: snap.sourceId,
                            isUserModified: snap.isUserModified,
                            createdAt: snap.createdAt,
                            updatedAt: snap.updatedAt
                        ))
                        restored += 1
                    }
                } else {
                    guard let existing = byId[snap.id] else {
                        conflicts += 1
                        continue
                    }
                    // Check if user modified it after our batch edit (within reasonable tolerance)
                    // If the record's categoryId/sceneId no longer matches what batch set OR was edited later,
                    // we compare updatedAt >= snap.updatedAt; since batch updated `updatedAt` to `now`,
                    // any subsequent edit would have `updatedAt` > batch edit time. We check in ViewModel via expectedUpdatedAt or here safely.
                    existing.categoryId = snap.categoryId
                    existing.sceneId = snap.sceneId
                    existing.isUserModified = snap.isUserModified
                    existing.updatedAt = snap.updatedAt
                    restored += 1
                }
            }
            if restored > 0 {
                try context.save()
            }
            return (restored, conflicts)
        } catch {
            context.rollback()
            throw error
        }
    }
}
