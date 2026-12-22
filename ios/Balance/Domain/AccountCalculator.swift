import Foundation

struct AccountSummary: Identifiable, Equatable, Sendable {
    let account: AccountRecord
    let incomeCents: Int64
    let expenseCents: Int64
    let transferInCents: Int64
    let transferOutCents: Int64
    let balanceCents: Int64
    let transactionCount: Int

    var id: String { account.id }
}

enum AccountCalculator {
    static func summarize(
        account: AccountRecord,
        transactions: [TransactionRecord]
    ) -> AccountSummary {
        var income: Int64 = 0
        var expense: Int64 = 0
        var transferIn: Int64 = 0
        var transferOut: Int64 = 0
        var count = 0

        for tx in transactions {
            guard tx.isPrivate == account.isPrivate else { continue }
            if tx.type == .transfer {
                if tx.accountId == account.id {
                    transferOut += tx.amount
                    count += 1
                }
                if tx.toAccountId == account.id {
                    transferIn += tx.amount
                    count += 1
                }
            } else if tx.accountId == account.id {
                if tx.type == .income {
                    income += tx.amount
                } else if tx.type == .expense {
                    expense += tx.amount
                }
                count += 1
            }
        }

        let balance = account.initialBalanceCents + income - expense + transferIn - transferOut
        return AccountSummary(
            account: account,
            incomeCents: income,
            expenseCents: expense,
            transferInCents: transferIn,
            transferOutCents: transferOut,
            balanceCents: balance,
            transactionCount: count
        )
    }

    static func totalAssetsCents(
        accounts: [AccountRecord],
        transactions: [TransactionRecord]
    ) -> Int64 {
        accounts
            .filter { !$0.archived }
            .reduce(Int64(0)) { acc, item in
                acc + summarize(account: item, transactions: transactions).balanceCents
            }
    }

    static func transactions(
        for accountId: String,
        isPrivate: Bool,
        from allTransactions: [TransactionRecord]
    ) -> [TransactionRecord] {
        allTransactions.filter { tx in
            tx.isPrivate == isPrivate && (tx.accountId == accountId || (tx.type == .transfer && tx.toAccountId == accountId))
        }
    }
}
