package date.shiverlight.balance.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import date.shiverlight.balance.domain.AccountKind
import date.shiverlight.balance.domain.AccountRecord
import date.shiverlight.balance.domain.CategoryRecord
import date.shiverlight.balance.domain.LedgerScene
import date.shiverlight.balance.domain.TransactionRecord
import date.shiverlight.balance.domain.TransactionType
import java.time.ZoneId

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey val id: String,
    val dateEpochMillis: Long,
    val dateKey: String,
    val occurredTimeZoneId: String = ZoneId.systemDefault().id,
    val typeRaw: String,
    val amount: Long,
    val categoryId: String,
    val accountId: String = AccountRecord.DEFAULT_MAIN_ID,
    val toAccountId: String? = null,
    val sceneId: String? = null,
    val remark: String?,
    val hasReimbursement: Boolean,
    val sourceId: String?,
    val isUserModified: Boolean,
    val isPrivate: Boolean = false,
    val createdAtMillis: Long?,
    val updatedAtMillis: Long
) {
    fun toRecord(): TransactionRecord = TransactionRecord(
        id = id,
        dateEpochMillis = dateEpochMillis,
        dateKey = dateKey,
        occurredTimeZoneId = occurredTimeZoneId.ifBlank { ZoneId.systemDefault().id },
        type = TransactionType.fromRaw(typeRaw),
        amount = amount,
        categoryId = categoryId,
        accountId = accountId.ifBlank { AccountRecord.DEFAULT_MAIN_ID },
        toAccountId = toAccountId,
        sceneId = sceneId,
        remark = remark,
        hasReimbursement = hasReimbursement,
        sourceId = sourceId,
        isUserModified = isUserModified,
        isPrivate = isPrivate,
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

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kindRaw: String,
    val icon: String,
    val initialBalanceCents: Long,
    val isPrivate: Boolean,
    val isDefault: Boolean,
    val sortOrder: Int,
    val archived: Boolean,
    val createdAtMillis: Long
) {
    fun toRecord(): AccountRecord = AccountRecord(
        id = id,
        name = name,
        kind = AccountKind.fromRaw(kindRaw),
        icon = icon,
        initialBalanceCents = initialBalanceCents,
        isPrivate = isPrivate,
        isDefault = isDefault,
        sortOrder = sortOrder,
        archived = archived,
        createdAtMillis = createdAtMillis
    )
}
