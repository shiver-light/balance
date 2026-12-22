package date.shiverlight.balance.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface BalanceDao {
    @Query("SELECT * FROM transactions WHERE isPrivate = 0 ORDER BY dateEpochMillis DESC")
    suspend fun getAllTransactions(): List<TransactionEntity>

    @Query("SELECT id FROM transactions WHERE isPrivate = 0")
    suspend fun getAllTransactionIds(): List<String>

    @Query("SELECT * FROM transactions WHERE id = :id AND isPrivate = 0 LIMIT 1")
    suspend fun getTransactionById(id: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(entity: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransactionsIgnore(entities: List<TransactionEntity>)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransactionById(id: String)

    @Query("DELETE FROM transactions WHERE id IN (:ids)")
    suspend fun deleteTransactionsByIds(ids: List<String>)

    @Query("UPDATE transactions SET categoryId = :categoryId, isUserModified = 1, updatedAtMillis = :updatedAtMillis WHERE id IN (:ids)")
    suspend fun batchUpdateCategoryByIds(ids: List<String>, categoryId: String, updatedAtMillis: Long): Int

    @Query("UPDATE transactions SET sceneId = :sceneId, updatedAtMillis = :updatedAtMillis WHERE id IN (:ids)")
    suspend fun batchUpdateSceneByIds(ids: List<String>, sceneId: String?, updatedAtMillis: Long): Int

    @Query(
        """
        UPDATE transactions
        SET sceneId = :targetSceneId, updatedAtMillis = :updatedAtMillis
        WHERE dateKey >= :startDateKey AND dateKey <= :endDateKey
        """
    )
    suspend fun batchUpdateAllInDateRange(
        startDateKey: String,
        endDateKey: String,
        targetSceneId: String?,
        updatedAtMillis: Long
    ): Int

    @Query(
        """
        UPDATE transactions
        SET sceneId = :targetSceneId, updatedAtMillis = :updatedAtMillis
        WHERE dateKey >= :startDateKey AND dateKey <= :endDateKey
          AND (sceneId IS NULL OR sceneId = '')
        """
    )
    suspend fun batchUpdateUnassignedInDateRange(
        startDateKey: String,
        endDateKey: String,
        targetSceneId: String?,
        updatedAtMillis: Long
    ): Int

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC")
    suspend fun getAllCategories(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoriesIgnore(entities: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(entity: CategoryEntity)

    @Query("UPDATE categories SET name = :name, icon = :icon WHERE id = :id")
    suspend fun updateCategory(id: String, name: String, icon: String)

    @Query("UPDATE categories SET archived = :archived WHERE id = :id")
    suspend fun setCategoryArchived(id: String, archived: Boolean)

    @Query("UPDATE categories SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateCategorySortOrder(id: String, sortOrder: Int)

    @Query("SELECT * FROM scenes ORDER BY sortOrder ASC, createdAtMillis ASC")
    suspend fun getAllScenes(): List<SceneEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScene(entity: SceneEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertScenesIgnore(entities: List<SceneEntity>)

    @Query("DELETE FROM transactions")
    suspend fun deleteAllTransactions()

    @Query("DELETE FROM scenes")
    suspend fun deleteAllScenes()

    @Query("DELETE FROM categories")
    suspend fun deleteAllCategories()

    @Query("UPDATE scenes SET name = :name WHERE id = :id")
    suspend fun renameScene(id: String, name: String)

    @Query("UPDATE scenes SET archived = :archived WHERE id = :id")
    suspend fun setSceneArchived(id: String, archived: Boolean)

    @Query("UPDATE scenes SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSceneSortOrder(id: String, sortOrder: Int)

    @Query("SELECT * FROM accounts WHERE isPrivate = 0 ORDER BY sortOrder ASC, createdAtMillis ASC")
    suspend fun getAllAccounts(): List<AccountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(entity: AccountEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAccountIgnore(entity: AccountEntity)

    @Query("UPDATE accounts SET isDefault = CASE WHEN id = :id THEN 1 ELSE 0 END WHERE isPrivate = 0")
    suspend fun setDefaultAccount(id: String)

    @Query("UPDATE accounts SET archived = :archived WHERE id = :id")
    suspend fun setAccountArchived(id: String, archived: Boolean)
}
