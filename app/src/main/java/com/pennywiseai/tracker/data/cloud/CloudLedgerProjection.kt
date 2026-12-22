package com.pennywiseai.tracker.data.cloud

import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionTagName
import com.pennywiseai.tracker.data.ledger.countedAmount
import com.pennywiseai.tracker.data.ledger.totalsType
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Deliberately not a backup: excludes message bodies, account numbers, references and notes. */
@Serializable
internal data class CloudLedgerRow(
    val date: String,
    val merchant: String,
    val category: String,
    val type: String,
    val currency: String,
    val amount: String,
    val counted: String,
    val totalsType: String,
    val reimbursement: String,
    val tags: List<String>
)

internal object CloudLedgerProjection {
    // Conservative headroom under Firestore's document limit (including keys and metadata).
    const val MAX_ROWS = 4_000
    const val MAX_BYTES = 650_000

    fun rows(transactions: List<TransactionEntity>, tags: List<TransactionTagName>): Map<String, String> {
        val names = tags.groupBy({ it.transactionId }, { it.name })
        return transactions.filterNot { it.isDeleted }.associate { tx ->
            "r${tx.id}" to Json.encodeToString(
                CloudLedgerRow(
                    date = tx.dateTime.toString(),
                    merchant = tx.merchantName,
                    category = tx.category,
                    type = tx.transactionType.name,
                    currency = tx.currency,
                    amount = tx.amount.toPlainString(),
                    counted = tx.countedAmount().toPlainString(),
                    totalsType = tx.totalsType.name,
                    reimbursement = tx.reimbursementStatus?.name.orEmpty(),
                    tags = names[tx.id].orEmpty().distinct().sorted()
                )
            )
        }.also { rows ->
            require(rows.size <= MAX_ROWS && rows.entries.sumOf {
                it.key.length.toLong() + it.value.encodeToByteArray().size + 64
            } <= MAX_BYTES) { "Web ledger exceeds current size limit" }
        }
    }

    /** A changed record replaces its own field, and a deleted record removes it. */
    fun changed(old: Map<String, String>, next: Map<String, String>): Set<String> =
        (old.keys + next.keys).filterTo(mutableSetOf()) { old[it] != next[it] }
}
