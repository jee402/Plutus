package com.pennywiseai.tracker.data.intelligence

import java.math.BigDecimal
import java.security.MessageDigest
import java.time.Instant

/**
 * Selected English completed-payment notification shapes. Review only: neither a
 * matching title nor the Android package proves a unique settled bank transaction.
 */
internal object PaymentNotificationReader {
    const val KOTAK = "com.kotak811mobilebankingapp.instantsavingsupiscanandpayrecharge"
    const val GPAY = "com.google.android.apps.nbu.paisa.user"
    const val REVIEW_ALIAS = "plutus-payment-review-v1"
    const val DISMISSED_ALIAS = "plutus-payment-reviewed-v1"

    fun supports(packageName: String): Boolean = packageName == KOTAK || packageName == GPAY

    fun isReviewAlias(alias: String): Boolean = alias == REVIEW_ALIAS || alias == DISMISSED_ALIAS

    private const val AMOUNT = """(?:₹|INR\s*|Rs\.?\s*)([0-9]+(?:,[0-9]+)*(?:\.[0-9]{1,2})?)"""
    private val amountFirst = Regex("""^$AMOUNT\s+(sent to|paid to|received from)\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val verbFirst = Regex("""^(?:you\s+)?(sent|paid|received)\s+$AMOUNT\s+(to|from)\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val rejected = Regex(
        """\b(?:failed|declined|pending|requested|request|collect|unsuccessful|cancelled|canceled|reversed|refund|refunded|otp|reward|cashback|offer|processing|scheduled|reminder|not completed|not sent|not paid|not received)\b""",
        RegexOption.IGNORE_CASE
    )
    private val account = Regex("""(?:\b(?:account|a/c)\s+(?:ending\s+)?|[xX*]{2,})([0-9]{4})\b""", RegexOption.IGNORE_CASE)
    private val reference = Regex("""\b(?:UPI\s+(?:reference|ref)(?:\s+(?:number|no\.?))?|RRN)\s*[:#]?\s*([0-9]{12})\b""", RegexOption.IGNORE_CASE)

    fun read(packageName: String, message: String, postedAtMillis: Long, sourceKey: String): TransactionEvidence? {
        if (!supports(packageName) || message.length > 1500 || rejected.containsMatchIn(message)) return null
        val lines = message.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val title = lines.firstOrNull() ?: return null
        val headline = if (title.equals("Payment successful", ignoreCase = true) ||
            title.equals("Money received", ignoreCase = true)
        ) lines.getOrNull(1) ?: return null else title
        val first = amountFirst.matchEntire(headline)
        val second = verbFirst.matchEntire(headline)
        val (amountText, direction, merchant) = when {
            first != null -> Triple(
                first.groupValues[1],
                if (first.groupValues[2].startsWith("received", ignoreCase = true)) PaymentDirection.CREDIT else PaymentDirection.DEBIT,
                first.groupValues[3]
            )
            second != null -> {
                val credit = second.groupValues[1].equals("received", ignoreCase = true)
                if (credit != second.groupValues[3].equals("from", ignoreCase = true)) return null
                Triple(second.groupValues[2], if (credit) PaymentDirection.CREDIT else PaymentDirection.DEBIT, second.groupValues[4])
            }
            else -> return null
        }
        val amount = amountText.replace(",", "").toBigDecimalOrNull() ?: return null
        if (amount <= BigDecimal.ZERO || merchant.isBlank() || merchant.length > 120) return null
        return TransactionEvidence(
            channel = AlertChannel.APP_NOTIFICATION,
            sourceKey = sourceKey,
            postedAt = Instant.ofEpochMilli(postedAtMillis),
            direction = direction,
            amount = amount,
            currency = "INR",
            bank = if (packageName == KOTAK) "Kotak Bank" else null,
            accountLastFour = account.findAll(message).map { it.groupValues[1] }.distinct().toList().singleOrNull(),
            upiReference = reference.findAll(message).map { it.groupValues[1] }.distinct().toList().singleOrNull(),
            counterparty = merchant.trim()
        )
    }

    /** Exact delivery fingerprint, never a minute bucket or amount-only payment identity. */
    fun deliveryKey(packageName: String, notificationKey: String, postedAtMillis: Long, message: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest("$packageName\u0000$notificationKey\u0000$postedAtMillis\u0000$message".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
