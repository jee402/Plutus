package com.pennywiseai.tracker.data.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant

class PaymentNotificationReaderTest {
    private val kotak = PaymentNotificationReader.KOTAK
    private val gpay = PaymentNotificationReader.GPAY
    private val time = 1700000000000L
    private val debit = "₹1.00 sent to Test Merchant\nAmount debited from XX0001. Check out details."

    private fun read(pkg: String, text: String) = PaymentNotificationReader.read(pkg, text, time, "synthetic")

    @Test
    fun kotakDebitExtractsKnownShape() {
        val evidence = requireNotNull(read(kotak, debit))
        assertEquals(BigDecimal("1.00"), evidence.amount)
        assertEquals("INR", evidence.currency)
        assertEquals(PaymentDirection.DEBIT, evidence.direction)
        assertEquals("Test Merchant", evidence.counterparty)
        assertEquals("0001", evidence.accountLastFour)
        assertEquals("Kotak Bank", evidence.bank)
        assertEquals(Instant.ofEpochMilli(time), evidence.postedAt)
        assertNull(evidence.upiReference)
    }

    @Test
    fun gpayDoesNotGuessBank() {
        val evidence = requireNotNull(read(gpay, "You paid ₹12.50 to Test Shop"))
        assertEquals(PaymentDirection.DEBIT, evidence.direction)
        assertNull(evidence.bank)
        assertNull(evidence.accountLastFour)
        assertNull(evidence.upiReference)
    }

    @Test
    fun receivesAndExtractsExplicitReference() {
        val evidence = requireNotNull(read(kotak, "₹25.00 received from Test Sender\nUPI Ref: 012345678901"))
        assertEquals(PaymentDirection.CREDIT, evidence.direction)
        assertEquals("012345678901", evidence.upiReference)
        assertEquals("Test Sender", evidence.counterparty)
    }

    @Test
    fun supportsExplicitSuccessTitleAndPaymentBody() {
        assertNotNull(read(gpay, "Payment successful\nYou paid ₹12.50 to Test Shop"))
    }

    @Test
    fun refusesUnselectedPackageAndNonPaymentWording() {
        assertNull(read("com.example.other", debit))
        listOf(
            "₹1.00 requested from Test Merchant",
            "Payment failed\n₹1.00 sent to Test Merchant",
            "₹1.00 sent to Test Merchant\nPayment pending",
            "₹1.00 sent to Test Merchant\nOTP required",
            "₹1.00 sent to Test Merchant\nCashback offer",
            "₹0 sent to Test Merchant",
            "₹15",
            "Received ₹1 to Test Merchant"
        ).forEach { assertNull(read(kotak, it)) }
    }

    @Test
    fun sameContentAndTimeDifferentSlotsRemainSeparate() {
        val first = PaymentNotificationReader.deliveryKey(kotak, "synthetic-slot-1", time, debit)
        val replay = PaymentNotificationReader.deliveryKey(kotak, "synthetic-slot-1", time, debit)
        assertEquals(first, replay)
        assertNotEquals(first, PaymentNotificationReader.deliveryKey(kotak, "synthetic-slot-2", time, debit))
        assertNotEquals(first, PaymentNotificationReader.deliveryKey(kotak, "synthetic-slot-1", time + 1, debit))
        assertNotEquals(first, PaymentNotificationReader.deliveryKey(gpay, "synthetic-slot-1", time, debit))
    }

    @Test
    fun reviewAliasesAreSeparateFromNormalBankNotifications() {
        assertTrue(PaymentNotificationReader.isReviewAlias(PaymentNotificationReader.REVIEW_ALIAS))
        assertTrue(PaymentNotificationReader.isReviewAlias(PaymentNotificationReader.DISMISSED_ALIAS))
        assertEquals(false, PaymentNotificationReader.isReviewAlias("TestBank"))
    }
}
