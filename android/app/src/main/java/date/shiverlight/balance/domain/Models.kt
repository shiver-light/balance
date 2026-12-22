package date.shiverlight.balance.domain

enum class TransactionType(val rawValue: String, val displayName: String) {
    EXPENSE("expense", "支出"),
    INCOME("income", "收入"),
    TRANSFER("transfer", "转账"),
    REIMBURSEMENT("reimbursement", "报销"),
    REIMBURSEMENT_RECORD("reimbursementRecord", "报销记录");

    val isOrdinaryStatIncluded: Boolean
        get() = this == EXPENSE || this == INCOME

    companion object {
        fun fromRaw(raw: String): TransactionType =
            entries.firstOrNull { it.rawValue == raw } ?: EXPENSE
    }
}

enum class AccountKind(val rawValue: String, val displayName: String, val defaultIcon: String) {
    WECHAT("wechat", "微信", "wechat"),
    ALIPAY("alipay", "支付宝", "alipay"),
    BANK_CARD("bankCard", "银行卡", "bankCard"),
    CASH("cash", "现金", "cash"),
    CUSTOM("custom", "自定义", "wallet");

    companion object {
        fun fromRaw(raw: String?): AccountKind =
            entries.firstOrNull { it.rawValue == raw } ?: CUSTOM
    }
}

data class AccountRecord(
    val id: String,
    val name: String,
    val kind: AccountKind,
    val icon: String,
    val initialBalanceCents: Long,
    val isPrivate: Boolean,
    val isDefault: Boolean,
    val sortOrder: Int,
    val archived: Boolean,
    val createdAtMillis: Long
) {
    companion object {
        const val DEFAULT_MAIN_ID = "acc_default_main"
        const val DEFAULT_PRIVATE_ID = "acc_private_default"
    }
}

enum class TransactionSortOrder(val label: String) {
    OCCURRED_TIME_DESC("按交易时间"),
    CREATED_TIME_DESC("按记录时间")
}

enum class CalendarDisplayMode(val label: String) {
    BOTH("收支"),
    BALANCE("结余"),
    INCOME("收入"),
    EXPENSE("支出")
}

enum class LedgerViewMode(val rawValue: String) {
    CALENDAR("calendar"),
    LIST("list");

    companion object {
        fun fromRaw(raw: String?): LedgerViewMode =
            entries.firstOrNull { it.rawValue == raw } ?: CALENDAR
    }
}

sealed interface SceneFilter {
    data object All : SceneFilter
    data object Unassigned : SceneFilter
    data class Scene(val sceneId: String) : SceneFilter
}

data class LedgerScene(
    val id: String,
    val name: String,
    val sortOrder: Int,
    val archived: Boolean,
    val createdAtMillis: Long
)

data class TransactionRecord(
    val id: String,
    val dateEpochMillis: Long,
    val dateKey: String,
    val type: TransactionType,
    val amount: Long,
    val categoryId: String,
    val sceneId: String? = null,
    val remark: String?,
    val hasReimbursement: Boolean,
    val sourceId: String?,
    val isUserModified: Boolean,
    val createdAtMillis: Long?,
    val updatedAtMillis: Long,
    val occurredTimeZoneId: String = java.time.ZoneId.systemDefault().id,
    val accountId: String = AccountRecord.DEFAULT_MAIN_ID,
    val toAccountId: String? = null,
    val isPrivate: Boolean = false
) {
    val occurredAtMillis: Long get() = dateEpochMillis

    val isEdited: Boolean
        get() = if (createdAtMillis == null) isUserModified else (updatedAtMillis - createdAtMillis > 1000L || isUserModified)
}

data class CategoryRecord(
    val id: String,
    val name: String,
    val type: TransactionType,
    val icon: String,
    val sortOrder: Int,
    val archived: Boolean
)

data class DailySummary(
    val dateKey: String,
    val incomeCents: Long,
    val expenseCents: Long
) {
    val balanceCents: Long get() = incomeCents - expenseCents
}

data class MonthlySummary(
    val year: Int,
    val month: Int,
    val incomeCents: Long,
    val expenseCents: Long,
    val recordCount: Int
) {
    val balanceCents: Long get() = incomeCents - expenseCents
}
