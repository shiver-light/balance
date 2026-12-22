package date.shiverlight.balance.domain

data class AccountSummary(
    val account: AccountRecord,
    val incomeCents: Long,
    val expenseCents: Long,
    val transferInCents: Long,
    val transferOutCents: Long,
    val balanceCents: Long,
    val transactionCount: Int
)

object AccountCalculator {
    fun summarize(account: AccountRecord, transactions: List<TransactionRecord>): AccountSummary {
        var income = 0L
        var expense = 0L
        var transferIn = 0L
        var transferOut = 0L
        var count = 0

        for (tx in transactions) {
            if (tx.isPrivate != account.isPrivate) continue
            if (tx.type == TransactionType.TRANSFER) {
                if (tx.accountId == account.id) {
                    transferOut += tx.amount
                    count++
                }
                if (tx.toAccountId == account.id) {
                    transferIn += tx.amount
                    count++
                }
            } else if (tx.accountId == account.id) {
                when (tx.type) {
                    TransactionType.INCOME -> income += tx.amount
                    TransactionType.EXPENSE -> expense += tx.amount
                    else -> {}
                }
                count++
            }
        }

        val balance = account.initialBalanceCents + income - expense + transferIn - transferOut
        return AccountSummary(
            account = account,
            incomeCents = income,
            expenseCents = expense,
            transferInCents = transferIn,
            transferOutCents = transferOut,
            balanceCents = balance,
            transactionCount = count
        )
    }

    fun totalAssetsCents(accounts: List<AccountRecord>, transactions: List<TransactionRecord>): Long =
        accounts.filter { !it.archived }.sumOf { summarize(it, transactions).balanceCents }

    fun transactionsForAccount(
        accountId: String,
        isPrivate: Boolean,
        allTransactions: List<TransactionRecord>
    ): List<TransactionRecord> =
        allTransactions.filter { tx ->
            tx.isPrivate == isPrivate && (tx.accountId == accountId || (tx.type == TransactionType.TRANSFER && tx.toAccountId == accountId))
        }
}
