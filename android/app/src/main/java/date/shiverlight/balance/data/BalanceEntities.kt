package date.shiverlight.balance.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import date.shiverlight.balance.domain.CategoryRecord
import date.shiverlight.balance.domain.LedgerScene
import date.shiverlight.balance.domain.TransactionRecord
import date.shiverlight.balance.domain.TransactionType

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey val id: String,
    val dateEpochMillis: Long,
    val dateKey: String,
    val typeRaw: String,
    val amount: Long,
    val categoryId: String,
    val sceneId: String? = null,
    val remark: String?,
    val hasReimbursement: Boolean,
    val sourceId: String?,
    val isUserModified: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toRecord(): TransactionRecord = TransactionRecord(
        id = id,
        dateEpochMillis = dateEpochMillis,
        dateKey = dateKey,
        type = TransactionType.fromRaw(typeRaw),
        amount = amount,
        categoryId = categoryId,
        sceneId = sceneId,
        remark = remark,
        hasReimbursement = hasReimbursement,
        sourceId = sourceId,
        isUserModified = isUserModified,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )
}

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val typeRaw: String,
    val icon: String,
    val sortOrder: Int,
    val archived: Boolean
) {
    fun toRecord(): CategoryRecord = CategoryRecord(
        id = id,
        name = name,
        type = TransactionType.fromRaw(typeRaw),
        icon = icon,
        sortOrder = sortOrder,
        archived = archived
    )
}

@Entity(tableName = "scenes")
data class SceneEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sortOrder: Int,
    val archived: Boolean,
    val createdAtMillis: Long
) {
    fun toRecord(): LedgerScene = LedgerScene(
        id = id,
        name = name,
        sortOrder = sortOrder,
        archived = archived,
        createdAtMillis = createdAtMillis
    )
}
