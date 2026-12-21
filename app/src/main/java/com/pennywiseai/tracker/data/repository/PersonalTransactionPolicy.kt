package com.pennywiseai.tracker.data.repository

import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.database.entity.ReimbursementStatus
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.database.entity.builtinKey
import com.pennywiseai.tracker.data.database.entity.currentNameFor
import com.pennywiseai.tracker.domain.refund.MoneyBack

/** Only an explicit category default, or the personal template root, can create a claim. */
internal fun List<CategoryEntity>.reimbursementDefaultFor(name: String): Boolean {
    val category = firstOrNull { it.name == name && !it.isHidden && !it.isIncome } ?: return false
    val parent = category.parentId?.let { id -> firstOrNull { it.id == id && !it.isHidden && !it.isIncome } }
    return category.reimbursementDefault ?: parent?.reimbursementDefault ?:
        (parent ?: category).name.lowercase().let { it in setOf("household", "transportation", "education") }
}

/**
 * Archived classifications are retained in history, not used for new SMS. Map only
 * unambiguous equivalents; unknown expenses stay Others, so they can be reviewed.
 * Income has no reimbursement default and an unknown receipt stays Other Income.
 */
internal fun List<CategoryEntity>.activeSmsCategory(name: String, type: TransactionType): String {
    val current = currentNameFor(name)
    if (isEmpty()) return current
    if (type !in setOf(TransactionType.EXPENSE, TransactionType.CREDIT, TransactionType.INCOME)) return current
    val income = type == TransactionType.INCOME
    val row = firstOrNull { it.name == current && it.isIncome == income }
    if (row != null && !row.isHidden) return row.name
    if (row == null && none { it.name == "Household" && !it.isHidden }) return current
    val key = row?.builtinKey ?: current
    val target = if (income) {
        "Other Income"
    } else {
        when (key) {
            "Subscriptions" -> "Digital Subscriptions"
            "Entertainment" -> "Movies & Entertainment"
            "Personal Care" -> "Fragrances & Grooming"
            else -> "Others"
        }
    }
    return firstOrNull { it.name.equals(target, ignoreCase = true) && !it.isHidden && it.isIncome == income }?.name
        ?: if (income) currentNameFor("Income") else "Others"
}

/** New/recategorised rows only. No amounts, links or balances are changed. */
internal fun applyReimbursementDefault(
    row: TransactionEntity,
    defaultEnabled: Boolean,
    hasProtectedLinks: Boolean = false,
): TransactionEntity {
    if (hasProtectedLinks || !MoneyBack.canBePurchase(row) || row.excludedFromAnalytics ||
        row.transactionHash.startsWith("manual_balance_adjustment_") ||
        row.amount.signum() <= 0 || row.refundedTotal != null || row.reimbursedById != null ||
        row.reimbursementStatus == ReimbursementStatus.REIMBURSED || row.reimbursementAutomatic == false ||
        (row.reimbursementAutomatic == null && row.reimbursementStatus != null)
    ) return row
    if (!defaultEnabled && row.reimbursementAutomatic == null) return row
    return row.copy(
        reimbursementStatus = if (defaultEnabled) ReimbursementStatus.PENDING else null,
        reimbursementAutomatic = true,
    )
}
