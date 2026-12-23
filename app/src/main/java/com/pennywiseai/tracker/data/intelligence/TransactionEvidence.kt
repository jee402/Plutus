package com.pennywiseai.tracker.data.intelligence

import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.util.Locale

/** Legacy fields record a sender, not a verified ingestion channel. */
internal enum class StoredAlertSource {
    SMS_INFERRED,
    APP_INFERRED,
    BANK_ALIAS,
    UNKNOWN,
    NO_ALERT
}

private val packageName = Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+")

internal fun inferStoredAlertSource(
    sender: String?,
    body: String?,
    notificationAliases: Set<String>
): StoredAlertSource {
    val name = sender?.trim().orEmpty()
    return when {
        name.isEmpty() && body.isNullOrBlank() -> StoredAlertSource.NO_ALERT
        name.isEmpty() -> StoredAlertSource.UNKNOWN
        notificationAliases.any { it.equals(name, ignoreCase = true) } -> StoredAlertSource.BANK_ALIAS
        packageName.matches(name) -> StoredAlertSource.APP_INFERRED
        else -> StoredAlertSource.SMS_INFERRED
    }
}

/** Normalised input contract for future notification and email adapters. */
internal enum class AlertChannel {
    SMS,
    APP_NOTIFICATION,
    EMAIL
}

internal enum class PaymentDirection {
    DEBIT,
    CREDIT
}

internal data class TransactionEvidence(
    val channel: AlertChannel,
    // Must identify a single source event, not just its text or notification slot.
    val sourceKey: String,
    val postedAt: Instant,
    val direction: PaymentDirection,
    val amount: BigDecimal,
    val currency: String,
    val bank: String?,
    val accountLastFour: String?,
    val upiReference: String?,
    val counterparty: String?
)

internal sealed interface EvidenceMatch {
    data object NoMatch : EvidenceMatch
    data class ExactReference(val candidateId: String) : EvidenceMatch
    data class Review(val candidateIds: List<String>) : EvidenceMatch
}

internal data class EvidenceCandidate(val id: String, val evidence: TransactionEvidence)

/**
 * Read-only matching policy, deliberately not wired into booking in Alpha 5.1.
 * No reference means no automatic merge. A repeated amount is not a payment ID.
 * Same-channel alerts never qualify for automatic linkage here.
 */
internal object TransactionEvidenceMatcher {
    private val referencePattern = Regex("[0-9]{12}")
    private val accountPattern = Regex("[0-9]{4}")
    private val referenceWindow = Duration.ofHours(24)
    private val reviewWindow = Duration.ofMinutes(2)

    fun assess(incoming: TransactionEvidence, candidates: List<EvidenceCandidate>): EvidenceMatch {
        val exact = mutableSetOf<String>()
        val review = mutableSetOf<String>()
        for ((id, existing) in candidates) {
            if (!compatible(incoming, existing)) continue
            val gap = Duration.between(incoming.postedAt, existing.postedAt).abs()
            val firstRef = reference(incoming.upiReference)
            val secondRef = reference(existing.upiReference)
            // Unknown or malformed reference is not identity evidence.
            if (firstRef != null && secondRef != null) {
                if (firstRef != secondRef || gap > referenceWindow) continue
                if (incoming.channel != existing.channel) {
                    exact.add(id)
                } else {
                    review.add(id)
                }
            } else if (gap <= reviewWindow && sameKnown(incoming.counterparty, existing.counterparty)) {
                // Even cross-channel lookalikes might be two real payments.
                review.add(id)
            }
        }
        val possible = (exact + review).sorted()
        return when {
            exact.size == 1 && possible.size == 1 -> EvidenceMatch.ExactReference(exact.single())
            possible.isNotEmpty() -> EvidenceMatch.Review(possible)
            else -> EvidenceMatch.NoMatch
        }
    }

    private fun compatible(a: TransactionEvidence, b: TransactionEvidence): Boolean =
        a.amount.signum() > 0 && a.amount.compareTo(b.amount) == 0 &&
            a.direction == b.direction &&
            sameKnown(a.currency, b.currency) &&
            sameKnown(a.bank, b.bank) &&
            a.accountLastFour?.let(accountPattern::matches) == true &&
            a.accountLastFour == b.accountLastFour

    private fun reference(value: String?): String? =
        value?.trim()?.takeIf(referencePattern::matches)

    private fun sameKnown(a: String?, b: String?): Boolean {
        val first = a?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return first.isNotEmpty() && first == b?.trim()?.lowercase(Locale.ROOT)
    }
}
