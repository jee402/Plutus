package com.pennywiseai.tracker.data.repository

import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.database.entity.ReimbursementStatus
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDateTime

class PersonalTransactionPolicyTest {
    private val household = CategoryEntity(id = 1, name = "Household", color = "#FFFFFF")
    private val groceries = CategoryEntity(id = 2, name = "Groceries", color = "#FFFFFF", parentId = 1)
    private val personal = CategoryEntity(id = 3, name = "Personal", color = "#FFFFFF")
    private val hidden = CategoryEntity(id = 4, name = "Subscriptions", color = "#FFFFFF", isHidden = true, isSystem = true)
    private val digital = CategoryEntity(id = 5, name = "Digital Subscriptions", color = "#FFFFFF", parentId = 3)
    private val categories = listOf(household, groceries, personal, hidden, digital)

    private fun row() = TransactionEntity(
        amount = BigDecimal("450"), merchantName = "Synthetic shop", category = "Groceries",
        transactionType = TransactionType.EXPENSE, dateTime = LocalDateTime.of(2026, 1, 1, 12, 0),
        transactionHash = "synthetic"
    )

    @Test fun inheritedDefaultsAndOverrides() {
        assertTrue(categories.reimbursementDefaultFor("Groceries"))
        assertFalse(categories.reimbursementDefaultFor("Personal"))
        assertFalse(categories.reimbursementDefaultFor("Subscriptions"))
        assertFalse(listOf(household, groceries.copy(reimbursementDefault = false)).reimbursementDefaultFor("Groceries"))
        assertFalse(listOf(household.copy(reimbursementDefault = false), groceries).reimbursementDefaultFor("Groceries"))
    }

    @Test fun categoryAssignmentsAndManualOverrides() {
        val marked = applyReimbursementDefault(row(), true)
        assertEquals(ReimbursementStatus.PENDING, marked.reimbursementStatus)
        assertEquals(true, marked.reimbursementAutomatic)
        assertNull(applyReimbursementDefault(marked, false).reimbursementStatus)
        val manualOff = marked.copy(reimbursementAutomatic = false, reimbursementStatus = null)
        assertEquals(manualOff, applyReimbursementDefault(manualOff, true))
        val legacy = row().copy(reimbursementStatus = ReimbursementStatus.PENDING)
        assertEquals(legacy, applyReimbursementDefault(legacy, false))
    }

    @Test fun neverAlterLinkedExcludedOrNonExpenseRows() {
        for (txn in listOf(
            row().copy(refundedTotal = BigDecimal("100")),
            row().copy(transactionType = TransactionType.INCOME),
            row().copy(transactionType = TransactionType.TRANSFER),
            row().copy(loanId = 1),
            row().copy(excludedFromAnalytics = true),
            row().copy(isDeleted = true),
            row().copy(transactionHash = "manual_balance_adjustment_1")
        )) assertEquals(txn, applyReimbursementDefault(txn, true))
        val protectedRow = row()
        assertEquals(protectedRow, applyReimbursementDefault(protectedRow, true, hasProtectedLinks = true))
    }

    @Test fun archivedSmsClassificationIsConservative() {
        assertEquals("Digital Subscriptions", categories.activeSmsCategory("Subscriptions", TransactionType.EXPENSE))
        assertEquals("Others", categories.activeSmsCategory("Mystery", TransactionType.EXPENSE))
        assertEquals("Groceries", categories.activeSmsCategory("Groceries", TransactionType.EXPENSE))
        assertEquals("Subscriptions", categories.activeSmsCategory("Subscriptions", TransactionType.TRANSFER))
    }
}
