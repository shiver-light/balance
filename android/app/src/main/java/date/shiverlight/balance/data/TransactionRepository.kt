package date.shiverlight.balance.data

import androidx.room.withTransaction
import date.shiverlight.balance.domain.AccountKind
import date.shiverlight.balance.domain.AccountRecord
import date.shiverlight.balance.domain.CategoryRecord
import date.shiverlight.balance.domain.LedgerScene
import date.shiverlight.balance.domain.ParsedImportItem
import date.shiverlight.balance.domain.TransactionRecord
import date.shiverlight.balance.domain.TransactionType
import java.util.UUID

sealed class CategoryValidationException(message: String) : IllegalArgumentException(message) {
    class EmptyName : CategoryValidationException("分类名称不能为空")
    class DuplicateActiveName(name: String) : CategoryValidationException("该类型下已存在「$name」")
    class DuplicateArchivedName(val archivedCategory: CategoryRecord) :
        CategoryValidationException("已存在同名归档分类「${archivedCategory.name}」，可直接恢复")
    class CannotArchiveFallback : CategoryValidationException("系统兜底「其他」分类不可归档")
}

sealed class SceneValidationException(message: String) : IllegalArgumentException(message) {
    class EmptyName : SceneValidationException("场景名称不能为空")
    class DuplicateActiveName(name: String) : SceneValidationException("已存在名为「$name」的场景")
    class DuplicateArchivedName(val archivedScene: LedgerScene) :
        SceneValidationException("已存在同名归档场景「${archivedScene.name}」，可直接恢复")
}

data class BatchScenePreview(
    val totalMatchingCount: Int,
    val overwriteCount: Int
)

class TransactionRepository(private val database: BalanceDatabase) {
    private val dao = database.balanceDao()

    suspend fun seedDefaultCategoriesIfNeeded() {
        val entities = DefaultCategories.seeds.map {
            CategoryEntity(
                id = it.id,
                name = it.name,
                typeRaw = it.type.rawValue,
                icon = it.icon,
                sortOrder = it.sortOrder,
                archived = it.archived
            )
        }
        dao.insertCategoriesIgnore(entities)
    }

    suspend fun ensureDefaultAccountIfNeeded() {
        val existing = dao.getAllAccounts()
        if (existing.isEmpty()) {
            dao.insertAccountIgnore(
                AccountEntity(
                    id = AccountRecord.DEFAULT_MAIN_ID,
                    name = "日常账户",
                    kindRaw = AccountKind.CASH.rawValue,
                    icon = AccountKind.CASH.defaultIcon,
                    initialBalanceCents = 0L,
                    isPrivate = false,
                    isDefault = true,
                    sortOrder = 0,
                    archived = false,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun fetchAllAccounts(): List<AccountRecord> =
        dao.getAllAccounts().map { it.toRecord() }

    suspend fun createAccount(nameRaw: String, kind: AccountKind, icon: String, initialBalanceCents: Long, isDefault: Boolean): AccountRecord {
        val trimmed = nameRaw.trim()
        require(trimmed.isNotEmpty()) { "账户名称不能为空" }
        val existing = fetchAllAccounts()
        val nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val makeDefault = isDefault || existing.isEmpty()
        val entity = AccountEntity(
            id = "acc_${UUID.randomUUID().toString().take(8)}",
            name = trimmed,
            kindRaw = kind.rawValue,
            icon = icon.ifEmpty { kind.defaultIcon },
            initialBalanceCents = initialBalanceCents,
            isPrivate = false,
            isDefault = makeDefault,
            sortOrder = nextOrder,
            archived = false,
            createdAtMillis = System.currentTimeMillis()
        )
        database.withTransaction {
            dao.upsertAccount(entity)
            if (makeDefault) {
                dao.setDefaultAccount(entity.id)
            }
        }
        return entity.toRecord()
    }

    suspend fun updateAccount(id: String, nameRaw: String, kind: AccountKind, icon: String, initialBalanceCents: Long, isDefault: Boolean) {
        val trimmed = nameRaw.trim()
        require(trimmed.isNotEmpty()) { "账户名称不能为空" }
        val all = dao.getAllAccounts()
        val target = all.firstOrNull { it.id == id } ?: return
        database.withTransaction {
            dao.upsertAccount(
                target.copy(
                    name = trimmed,
                    kindRaw = kind.rawValue,
                    icon = icon.ifEmpty { kind.defaultIcon },
                    initialBalanceCents = initialBalanceCents,
                    isDefault = if (isDefault) true else target.isDefault
                )
            )
            if (isDefault) dao.setDefaultAccount(id)
        }
    }

    suspend fun setAccountArchived(id: String, archived: Boolean) {
        val all = dao.getAllAccounts()
        val target = all.firstOrNull { it.id == id } ?: return
        val activeCount = all.count { !it.archived }
        require(!(archived && activeCount <= 1)) { "至少保留一个可用账户" }
        database.withTransaction {
            dao.setAccountArchived(id, archived)
            if (archived && target.isDefault) {
                all.firstOrNull { it.id != id && !it.archived }?.let { next ->
                    dao.setDefaultAccount(next.id)
                }
            }
        }
    }

    suspend fun fetchAllTransactions(): List<TransactionRecord> =
        dao.getAllTransactions().map { it.toRecord() }

    suspend fun fetchAllCategories(): List<CategoryRecord> =
        dao.getAllCategories().map { it.toRecord() }

    suspend fun fetchAllScenes(): List<LedgerScene> =
        dao.getAllScenes().map { it.toRecord() }

    suspend fun existingTransactionIds(): Set<String> =
        dao.getAllTransactionIds().toSet()

    suspend fun saveTransaction(record: TransactionRecord) {
        val existing = dao.getTransactionById(record.id)
        dao.upsertTransaction(
            TransactionEntity(
                id = record.id,
                dateEpochMillis = record.dateEpochMillis,
                dateKey = record.dateKey,
                occurredTimeZoneId = record.occurredTimeZoneId,
                typeRaw = record.type.rawValue,
                amount = record.amount,
                categoryId = record.categoryId,
                accountId = record.accountId,
                toAccountId = record.toAccountId,
                sceneId = record.sceneId,
                remark = record.remark,
                hasReimbursement = record.hasReimbursement,
                sourceId = record.sourceId,
                isUserModified = record.isUserModified,
                isPrivate = false,
                createdAtMillis = existing?.createdAtMillis ?: record.createdAtMillis,
                updatedAtMillis = record.updatedAtMillis
            )
        )
    }

    suspend fun deleteTransaction(id: String): TransactionRecord? {
        val existing = dao.getTransactionById(id)?.toRecord() ?: return null
        dao.deleteTransactionById(id)
        return existing
    }

    suspend fun restoreTransaction(snapshot: TransactionRecord) {
        saveTransaction(snapshot)
    }

    // MARK: - Category CRUD

    suspend fun createCategory(rawName: String, type: date.shiverlight.balance.domain.TransactionType, icon: String): CategoryRecord {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) throw CategoryValidationException.EmptyName()

        val sameType = fetchAllCategories().filter { it.type == type }
        val conflict = sameType.firstOrNull { it.name == trimmed }
        if (conflict != null) {
            if (conflict.archived) throw CategoryValidationException.DuplicateArchivedName(conflict)
            else throw CategoryValidationException.DuplicateActiveName(trimmed)
        }

        val nextOrder = (sameType.filter { it.sortOrder < 99 }.maxOfOrNull { it.sortOrder } ?: 0) + 1
        val entity = CategoryEntity(
            id = "cat_custom_${UUID.randomUUID()}",
            name = trimmed,
            typeRaw = type.rawValue,
            icon = icon.ifEmpty { "other" },
            sortOrder = nextOrder,
            archived = false
        )
        dao.upsertCategory(entity)
        return entity.toRecord()
    }

    suspend fun updateCategory(id: String, rawName: String, icon: String) {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) throw CategoryValidationException.EmptyName()

        val all = fetchAllCategories()
        val target = all.firstOrNull { it.id == id } ?: return
        val conflict = all.firstOrNull { it.id != id && it.type == target.type && it.name == trimmed }
        if (conflict != null) {
            if (conflict.archived) throw CategoryValidationException.DuplicateArchivedName(conflict)
            else throw CategoryValidationException.DuplicateActiveName(trimmed)
        }
        dao.updateCategory(id, trimmed, icon.ifEmpty { "other" })
    }

    suspend fun setCategoryArchived(id: String, archived: Boolean) {
        if (archived && (id == DefaultCategories.OTHER_EXPENSE_ID || id == DefaultCategories.OTHER_INCOME_ID)) {
            throw CategoryValidationException.CannotArchiveFallback()
        }
        dao.setCategoryArchived(id, archived)
    }

    suspend fun updateCategoryOrder(orderedIds: List<String>) {
        database.withTransaction {
            orderedIds.forEachIndexed { index, id ->
                dao.updateCategorySortOrder(id, index + 1)
            }
        }
    }

    // MARK: - Scene CRUD

    suspend fun createScene(rawName: String): LedgerScene {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) throw SceneValidationException.EmptyName()

        val all = fetchAllScenes()
        val conflict = all.firstOrNull { it.name == trimmed }
        if (conflict != null) {
            if (conflict.archived) {
                throw SceneValidationException.DuplicateArchivedName(conflict)
            } else {
                throw SceneValidationException.DuplicateActiveName(trimmed)
            }
        }

        val nextOrder = (all.maxOfOrNull { it.sortOrder } ?: 0) + 1
        val now = System.currentTimeMillis()
        val entity = SceneEntity(
            id = "scene_${UUID.randomUUID()}",
            name = trimmed,
            sortOrder = nextOrder,
            archived = false,
            createdAtMillis = now
        )
        dao.upsertScene(entity)
        return entity.toRecord()
    }

    suspend fun renameScene(id: String, rawName: String) {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) throw SceneValidationException.EmptyName()

        val all = fetchAllScenes()
        val conflict = all.firstOrNull { it.id != id && it.name == trimmed }
        if (conflict != null) {
            if (conflict.archived) {
                throw SceneValidationException.DuplicateArchivedName(conflict)
            } else {
                throw SceneValidationException.DuplicateActiveName(trimmed)
            }
        }
        dao.renameScene(id, trimmed)
    }

    suspend fun setSceneArchived(id: String, archived: Boolean) {
        dao.setSceneArchived(id, archived)
    }

    suspend fun updateSceneOrder(orderedIds: List<String>) {
        database.withTransaction {
            orderedIds.forEachIndexed { index, id ->
                dao.updateSceneSortOrder(id, index + 1)
            }
        }
    }

    // MARK: - Batch Scene Assignment

    suspend fun previewBatchSceneUpdate(
        startDateKey: String,
        endDateKey: String,
        onlyUnassigned: Boolean
    ): BatchScenePreview {
        val inRange = dao.getAllTransactions().filter {
            it.dateKey >= startDateKey && it.dateKey <= endDateKey
        }
        return if (onlyUnassigned) {
            val unassigned = inRange.count { it.sceneId.isNullOrEmpty() }
            BatchScenePreview(totalMatchingCount = unassigned, overwriteCount = 0)
        } else {
            val withExisting = inRange.count { !it.sceneId.isNullOrEmpty() }
            BatchScenePreview(totalMatchingCount = inRange.size, overwriteCount = withExisting)
        }
    }

    suspend fun batchUpdateScene(
        startDateKey: String,
        endDateKey: String,
        targetSceneId: String?,
        onlyUnassigned: Boolean,
        beforeCommitHook: (() -> Unit)? = null
    ): Int {
        var updated = 0
        database.withTransaction {
            val now = System.currentTimeMillis()
            updated = if (onlyUnassigned) {
                dao.batchUpdateUnassignedInDateRange(startDateKey, endDateKey, targetSceneId, now)
            } else {
                dao.batchUpdateAllInDateRange(startDateKey, endDateKey, targetSceneId, now)
            }
            beforeCommitHook?.invoke()
        }
        return updated
    }

    suspend fun commitImport(
        items: List<ParsedImportItem>,
        beforeCommitHook: (() -> Unit)? = null
    ): Int {
        var insertedCount = 0
        database.withTransaction {
            val categories = dao.getAllCategories().toMutableList()
            val existingIds = dao.getAllTransactionIds().toHashSet()
            var nextSortOrder = (categories.maxOfOrNull { it.sortOrder } ?: 10) + 1

            val newCategories = mutableListOf<CategoryEntity>()
            val newTransactions = mutableListOf<TransactionEntity>()
            val now = System.currentTimeMillis()

            for (item in items) {
                if (item.id in existingIds) continue

                val matchedCat = categories.firstOrNull {
                    it.name == item.categoryName && it.typeRaw == item.type.rawValue
                }
                val categoryId = if (matchedCat != null) {
                    matchedCat.id
                } else {
                    val newId = "cat_custom_${UUID.randomUUID().toString().take(8)}"
                    val newCat = CategoryEntity(
                        id = newId,
                        name = item.categoryName,
                        typeRaw = item.type.rawValue,
                        icon = DefaultCategories.inferredIcon(item.categoryName, item.type),
                        sortOrder = nextSortOrder++,
                        archived = false
                    )
                    categories.add(newCat)
                    newCategories.add(newCat)
                    newId
                }

                newTransactions.add(
                    TransactionEntity(
                        id = item.id,
                        dateEpochMillis = item.dateEpochMillis,
                        dateKey = item.dateKey,
                        typeRaw = item.type.rawValue,
                        amount = item.amount,
                        categoryId = categoryId,
                        sceneId = null,
                        remark = item.remark,
                        hasReimbursement = item.hasReimbursement,
                        sourceId = item.sourceId,
                        isUserModified = false,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                )
                existingIds.add(item.id)
                insertedCount++
            }

            if (newCategories.isNotEmpty()) {
                dao.insertCategoriesIgnore(newCategories)
            }
            if (newTransactions.isNotEmpty()) {
                dao.insertTransactionsIgnore(newTransactions)
            }
            beforeCommitHook?.invoke()
        }
        return insertedCount
    }

    suspend fun commitMergeImport(
        categories: List<CategoryRecord>,
        scenes: List<LedgerScene>,
        transactions: List<TransactionRecord>,
        beforeCommitHook: (() -> Unit)? = null
    ): Int {
        var insertedCount = 0
        database.withTransaction {
            if (categories.isNotEmpty()) {
                dao.insertCategoriesIgnore(categories.map {
                    CategoryEntity(it.id, it.name, it.type.rawValue, it.icon, it.sortOrder, it.archived)
                })
            }
            if (scenes.isNotEmpty()) {
                dao.insertScenesIgnore(scenes.map {
                    SceneEntity(it.id, it.name, it.sortOrder, it.archived, it.createdAtMillis)
                })
            }
            if (transactions.isNotEmpty()) {
                val existingIds = dao.getAllTransactionIds().toSet()
                val toInsert = transactions.filter { it.id !in existingIds }.map {
                    TransactionEntity(
                        id = it.id,
                        dateEpochMillis = it.dateEpochMillis,
                        dateKey = it.dateKey,
                        typeRaw = it.type.rawValue,
                        amount = it.amount,
                        categoryId = it.categoryId,
                        sceneId = it.sceneId,
                        remark = it.remark,
                        hasReimbursement = it.hasReimbursement,
                        sourceId = it.sourceId,
                        isUserModified = it.isUserModified,
                        createdAtMillis = it.createdAtMillis,
                        updatedAtMillis = it.updatedAtMillis
                    )
                }
                if (toInsert.isNotEmpty()) {
                    dao.insertTransactionsIgnore(toInsert)
                    insertedCount = toInsert.size
                }
            }
            beforeCommitHook?.invoke()
        }
        return insertedCount
    }

    suspend fun replaceAllAtomically(
        categories: List<CategoryRecord>,
        scenes: List<LedgerScene>,
        transactions: List<TransactionRecord>,
        beforeCommitHook: (() -> Unit)? = null
    ) {
        database.withTransaction {
            dao.deleteAllTransactions()
            dao.deleteAllScenes()
            dao.deleteAllCategories()

            if (categories.isNotEmpty()) {
                dao.insertCategoriesIgnore(categories.map {
                    CategoryEntity(it.id, it.name, it.type.rawValue, it.icon, it.sortOrder, it.archived)
                })
            }
            if (scenes.isNotEmpty()) {
                dao.insertScenesIgnore(scenes.map {
                    SceneEntity(it.id, it.name, it.sortOrder, it.archived, it.createdAtMillis)
                })
            }
            if (transactions.isNotEmpty()) {
                dao.insertTransactionsIgnore(transactions.map {
                    TransactionEntity(
                        id = it.id,
                        dateEpochMillis = it.dateEpochMillis,
                        dateKey = it.dateKey,
                        typeRaw = it.type.rawValue,
                        amount = it.amount,
                        categoryId = it.categoryId,
                        sceneId = it.sceneId,
                        remark = it.remark,
                        hasReimbursement = it.hasReimbursement,
                        sourceId = it.sourceId,
                        isUserModified = it.isUserModified,
                        createdAtMillis = it.createdAtMillis,
                        updatedAtMillis = it.updatedAtMillis
                    )
                })
            }
            beforeCommitHook?.invoke()
        }
        seedDefaultCategoriesIfNeeded()
    }

    suspend fun clearAllBusinessData() {
        database.withTransaction {
            dao.deleteAllTransactions()
            dao.deleteAllScenes()
            dao.deleteAllCategories()
        }
        seedDefaultCategoriesIfNeeded()
    }

    // MARK: - Phase 6C Transactional Batch Operations & Conflict-Safe Undo

    suspend fun batchUpdateCategory(
        transactionIds: Set<String>,
        targetCategoryId: String,
        beforeCommitHook: (() -> Unit)? = null
    ): List<TransactionRecord> {
        if (transactionIds.isEmpty()) return emptyList()
        val previous = mutableListOf<TransactionRecord>()
        database.withTransaction {
            val all = dao.getAllTransactions()
            val toUpdateIds = mutableListOf<String>()
            for (entity in all) {
                if (entity.id in transactionIds && entity.categoryId != targetCategoryId) {
                    previous.add(entity.toRecord())
                    toUpdateIds.add(entity.id)
                }
            }
            if (toUpdateIds.isNotEmpty()) {
                toUpdateIds.chunked(500).forEach { chunk ->
                    dao.batchUpdateCategoryByIds(chunk, targetCategoryId, System.currentTimeMillis())
                }
            }
            beforeCommitHook?.invoke()
        }
        return previous
    }

    suspend fun batchUpdateScene(
        transactionIds: Set<String>,
        targetSceneId: String?,
        onlyUnassigned: Boolean,
        beforeCommitHook: (() -> Unit)? = null
    ): List<TransactionRecord> {
        if (transactionIds.isEmpty()) return emptyList()
        val previous = mutableListOf<TransactionRecord>()
        database.withTransaction {
            val all = dao.getAllTransactions()
            val toUpdateIds = mutableListOf<String>()
            for (entity in all) {
                if (entity.id in transactionIds) {
                    val isUnassigned = entity.sceneId.isNullOrEmpty()
                    if (onlyUnassigned && !isUnassigned) continue
                    if (entity.sceneId == targetSceneId) continue
                    previous.add(entity.toRecord())
                    toUpdateIds.add(entity.id)
                }
            }
            if (toUpdateIds.isNotEmpty()) {
                toUpdateIds.chunked(500).forEach { chunk ->
                    dao.batchUpdateSceneByIds(chunk, targetSceneId, System.currentTimeMillis())
                }
            }
            beforeCommitHook?.invoke()
        }
        return previous
    }

    suspend fun batchDeleteTransactions(
        transactionIds: Set<String>,
        beforeCommitHook: (() -> Unit)? = null
    ): List<TransactionRecord> {
        if (transactionIds.isEmpty()) return emptyList()
        val deleted = mutableListOf<TransactionRecord>()
        database.withTransaction {
            val all = dao.getAllTransactions()
            val toDeleteIds = mutableListOf<String>()
            for (entity in all) {
                if (entity.id in transactionIds) {
                    deleted.add(entity.toRecord())
                    toDeleteIds.add(entity.id)
                }
            }
            if (toDeleteIds.isNotEmpty()) {
                toDeleteIds.chunked(500).forEach { chunk ->
                    dao.deleteTransactionsByIds(chunk)
                }
            }
            beforeCommitHook?.invoke()
        }
        return deleted
    }

    suspend fun batchRestoreSnapshots(
        snapshots: List<TransactionRecord>,
        isDeleteUndo: Boolean
    ): Pair<Int, Int> {
        var restored = 0
        var conflicts = 0
        database.withTransaction {
            val existingIds = dao.getAllTransactionIds().toSet()
            for (snap in snapshots) {
                if (isDeleteUndo) {
                    if (snap.id in existingIds) {
                        conflicts++
                    } else {
                        dao.upsertTransaction(
                            TransactionEntity(
                                id = snap.id,
                                dateEpochMillis = snap.dateEpochMillis,
                                dateKey = snap.dateKey,
                                typeRaw = snap.type.rawValue,
                                amount = snap.amount,
                                categoryId = snap.categoryId,
                                sceneId = snap.sceneId,
                                remark = snap.remark,
                                hasReimbursement = snap.hasReimbursement,
                                sourceId = snap.sourceId,
                                isUserModified = snap.isUserModified,
                                createdAtMillis = snap.createdAtMillis,
                                updatedAtMillis = snap.updatedAtMillis
                            )
                        )
                        restored++
                    }
                } else {
                    if (snap.id !in existingIds) {
                        conflicts++
                    } else {
                        dao.upsertTransaction(
                            TransactionEntity(
                                id = snap.id,
                                dateEpochMillis = snap.dateEpochMillis,
                                dateKey = snap.dateKey,
                                typeRaw = snap.type.rawValue,
                                amount = snap.amount,
                                categoryId = snap.categoryId,
                                sceneId = snap.sceneId,
                                remark = snap.remark,
                                hasReimbursement = snap.hasReimbursement,
                                sourceId = snap.sourceId,
                                isUserModified = snap.isUserModified,
                                createdAtMillis = snap.createdAtMillis,
                                updatedAtMillis = snap.updatedAtMillis
                            )
                        )
                        restored++
                    }
                }
            }
        }
        return restored to conflicts
    }
}
