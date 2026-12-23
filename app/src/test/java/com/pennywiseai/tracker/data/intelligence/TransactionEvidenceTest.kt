package com.pennywiseai.tracker.data.intelligence

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant

class TransactionEvidenceTest {
    private val time = Instant.parse("2025-01-01T10:00:00Z")
    private val sms = TransactionEvidence(
        channel = AlertChannel.SMS,
        sourceKey = "synthetic-sms-1",
        postedAt = time,
        direction = PaymentDirection.DEBIT,
        amount = BigDecimal("1.00"),
        currency = "INR",
        bank = "Test bank",
        accountLastFour = "0001",
        upiReference = "012345678901",
        counterparty = "Test merchant"
    )
    private val email = sms.copy(
        channel = AlertChannel.EMAIL,
        sourceKey = "synthetic-email-1",
        postedAt = time.plusSeconds(3600),
        amount = BigDecimal("1")
    )

    private fun assess(incoming: TransactionEvidence, vararg existing: TransactionEvidence): EvidenceMatch =
        TransactionEvidenceMatcher.assess(
            incoming,
            existing.mapIndexed { index, evidence -> EvidenceCandidate("candidate-$index", evidence) }
        )

    @Test
    fun exactReferenceCanMatchDelayedEmailAndPreservesLeadingZero() {
        assertEquals(EvidenceMatch.ExactReference("candidate-0"), assess(email, sms))
        assertEquals(EvidenceMatch.NoMatch, assess(email.copy(upiReference = "112345678901"), sms))
    }

    @Test
    fun differentReferencesAreDifferentPaymentsEvenWithinSeconds() {
        assertEquals(
            EvidenceMatch.NoMatch,
            assess(email.copy(postedAt = time.plusSeconds(3), upiReference = "012345678902"), sms)
        )
    }

    @Test
    fun identicalAmountsWithoutReferenceRequireReview() {
        val notification = email.copy(
            channel = AlertChannel.APP_NOTIFICATION,
            postedAt = time.plusSeconds(3),
            upiReference = null
        )
        assertEquals(EvidenceMatch.Review(listOf("candidate-0")), assess(notification, sms))
        assertEquals(
            EvidenceMatch.Review(listOf("candidate-0", "candidate-1")),
            assess(notification, sms, sms.copy(upiReference = "012345678902"))
        )
    }

    @Test
    fun sameChannelCannotAutomaticallyLinkTwoAlerts() {
        assertEquals(
            EvidenceMatch.Review(listOf("candidate-0")),
            assess(sms.copy(sourceKey = "synthetic-sms-2"), sms)
        )
    }

    @Test
    fun conflictingAccountDirectionCurrencyAmountOrUnknownAccountCannotLink() {
        val invalid = listOf(
            email.copy(bank = "Other bank"),
            email.copy(bank = null),
            email.copy(accountLastFour = null),
            email.copy(accountLastFour = "0002"),
            email.copy(direction = PaymentDirection.CREDIT),
            email.copy(currency = "USD"),
            email.copy(currency = ""),
            email.copy(amount = BigDecimal("2"))
        )
        invalid.forEach { assertEquals(EvidenceMatch.NoMatch, assess(it, sms)) }
    }

    @Test
    fun malformedReferenceCannotAuthorizeAutomaticLink() {
        val malformed = email.copy(upiReference = "not-a-reference", postedAt = time)
        assertEquals(EvidenceMatch.Review(listOf("candidate-0")), assess(malformed, sms))
    }

    @Test
    fun ambiguousReferenceAndLookalikeCannotAuthorizeAutomaticLink() {
        val promptEmail = email.copy(postedAt = time.plusSeconds(1))
        assertEquals(
            EvidenceMatch.Review(listOf("candidate-0", "candidate-1")),
            assess(promptEmail, sms, sms.copy(upiReference = null))
        )
        assertEquals(
            EvidenceMatch.Review(listOf("candidate-0", "candidate-1")),
            assess(email, sms, sms)
        )
    }

    @Test
    fun referenceAndReviewWindowsAreBounded() {
        assertEquals(EvidenceMatch.NoMatch, assess(email.copy(postedAt = time.plusSeconds(86401)), sms))
        assertEquals(EvidenceMatch.NoMatch, assess(email.copy(upiReference = null), sms))
    }

    @Test
    fun legacySourceInferenceDoesNotClaimKnownChannelForBankAliases() {
        val aliases = setOf("TestBank")
        assertEquals(StoredAlertSource.SMS_INFERRED, inferStoredAlertSource("AB-TESTBK-S", "alert", aliases))
        assertEquals(StoredAlertSource.APP_INFERRED, inferStoredAlertSource("com.example.bank", "alert", aliases))
        assertEquals(StoredAlertSource.BANK_ALIAS, inferStoredAlertSource("testbank", "alert", aliases))
        assertEquals(StoredAlertSource.UNKNOWN, inferStoredAlertSource(null, "alert", aliases))
        assertEquals(StoredAlertSource.NO_ALERT, inferStoredAlertSource(null, null, aliases))
    }
}
