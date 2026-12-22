package com.pennywiseai.tracker.data.cloud

import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionTagName
import com.pennywiseai.tracker.data.database.entity.TransactionType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDateTime

class CloudLedgerProjectionTest {
    private val base = TransactionEntity(
        id = 1, amount = BigDecimal("100.20"), merchantName = "Synthetic merchant",
        category = "Food", transactionType = TransactionType.EXPENSE,
        dateTime = LocalDateTime.parse("2026-01-01T10:00:00"), transactionHash = "synthetic",
        smsBody = "Private message", accountNumber = "1234", description = "Private note",
        refundedTotal = BigDecimal("40.10")
    )

    @Test
    fun projectionIsMinimisedAndRetainsCountedAmount() {
        val rows = CloudLedgerProjection.rows(listOf(base, base.copy(id = 2, isDeleted = true)), listOf(TransactionTagName(1, "Test")))
        assertEquals(setOf("r1"), rows.keys)
        val raw = rows.getValue("r1")
        val json = Json.parseToJsonElement(raw).jsonObject
        assertEquals("100.20", json.getValue("amount").jsonPrimitive.content)
        assertEquals("60.10", json.getValue("counted").jsonPrimitive.content)
        assertFalse(raw.contains("Private"))
        assertFalse(raw.contains("1234"))
        assertFalse(raw.contains("transactionHash"))
    }

    @Test
    fun changesIncludeNewModifiedAndDeletedRowsOnly() {
        assertEquals(setOf("r2", "r3", "r4"), CloudLedgerProjection.changed(
            mapOf("r1" to "same", "r2" to "old", "r3" to "gone"),
            mapOf("r1" to "same", "r2" to "new", "r4" to "added")
        ))
    }
}
