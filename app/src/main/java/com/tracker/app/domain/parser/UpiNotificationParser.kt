package com.tracker.app.domain.parser

import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.domain.categorizer.MerchantCleaner
import kotlin.math.roundToLong

data class ParsedUpiNotification(
    val amountPaise: Long,
    val type: TransactionType,
    val payeeName: String,
    val refNo: String?,
    val packageName: String
)

object UpiNotificationParser {

    const val PACKAGE_GPAY = "com.google.android.apps.nbu.paisa.user"
    const val PACKAGE_PHONEPE = "com.phonepe.app"
    const val PACKAGE_BHIM = "in.org.npci.upiapp"

    val SUPPORTED_PACKAGES: Set<String> = setOf(
        PACKAGE_GPAY,
        PACKAGE_PHONEPE,
        PACKAGE_BHIM
    )

    private val ignoreRegex = Regex(
        """(?i)\b(?:pending|processing|awaiting|failed|declined|unsuccessful|expired|cancelled|canceled|requested|collect\s*request|wants\s*to\s*collect|has\s*requested|reminder|bill\s*(?:is\s*)?due|due\s*on|scratch\s*card|won\s*(?:a\s*)?(?:reward|cashback)|cashback\s*(?:offer|up\s*to|waiting)|reward|offer|refer\s*(?:and|&)\s*earn|invite|spin\s*(?:and|&)\s*win|autopay\s*(?:reminder|upcoming)|mandate\s*scheduled)\b"""
    )

    private val refundRegex = Regex("""(?i)\b(?:refund(?:ed)?|revers(?:al|ed)|credited\s*back)\b""")
    private val paidRegex = Regex(
        """(?i)\b(?:paid(?!\s+you\b)|sent(?!\s+you\b)|transferred(?!\s+to\s+you\b)|debited|deducted|(?:bill\s+)?payment\s+(?:of\s+)?(?:₹|rs\.?|inr)?\s*[\d,.]+\s*(?:to|for|at|is\s+(?:complete|completed|successful|done)|was\s+(?:complete|completed|successful|done)|has\s+been\s+(?:completed|processed)|completed|complete|successful|succeeded|done)|(?:bill\s+)?payment\s+(?:is\s+|was\s+)?(?:completed|complete|successful|succeeded|done)|(?:₹|rs\.?|inr)\s*[\d,.]+\s+(?:bill\s+)?(?:payment\s+)?(?:paid|completed|complete|successful|succeeded|done)|bill\s+(?:of\s+)?(?:₹|rs\.?|inr)?\s*[\d,.]+\s+(?:is\s+|was\s+)?(?:paid|settled|cleared)|recharged?\s+(?:for\s+)?(?:₹|rs\.?|inr)?\s*[\d,.]+)"""
    )
    private val receivedRegex = Regex("""(?i)\b(?:received|credited|got\s*paid|deposited|paid\s+you|sent\s+you)\b""")

    private val amountRegex = Regex("""(?i)(?:₹|rs\.?|inr)\s*([0-9][0-9,]*(?:\.\d{1,2})?)""")
    private val refNoRegex = Regex("""(?i)\b(?:upi\s*(?:ref|id)|ref(?:\s*no)?|utr|txn\s*id)\s*[:.#-]?\s*([A-Z0-9]{6,22})\b""")

    private val paidToPayeeRegex = Regex(
        """(?i)(?:paid|sent|transferred)\s+(?:₹|rs\.?|inr)?\s*[0-9][0-9,]*(?:\.\d{1,2})?\s+to\s+([A-Za-z0-9 .&'_\-]{2,45}?)(?=\s*(?:\.|,|!|·|\bvia\b|\busing\b|\bfrom\b|\bwith\b|\bon\b|\bref\b|\bupi\b|\(|\n|$))"""
    )
    private val receivedFromPayeeRegex = Regex(
        """(?i)(?:received|got\s*paid)\s+(?:₹|rs\.?|inr)?\s*[0-9][0-9,]*(?:\.\d{1,2})?\s+from\s+([A-Za-z0-9 .&'_\-]{2,45}?)(?=\s*(?:\.|,|!|·|\bvia\b|\busing\b|\binto\b|\bin\b|\bon\b|\bref\b|\bupi\b|\(|\n|$))"""
    )
    private val titlePayeeRegex = Regex(
        """(?i)^([A-Za-z0-9 .&'_\-]{2,40}?)\s+(?:paid\s+you|sent\s+you)"""
    )
    private val toMerchantGenericRegex = Regex(
        """(?i)\b(?:to|at|from)\s+([A-Za-z0-9 .&'_\-]{2,40}?)(?=\s*(?:\.|,|!|·|\bvia\b|\busing\b|\bon\b|\bref\b|\bupi\b|\(|\n|$))"""
    )
    private val billForPayeeRegex = Regex(
        """(?i)\b(?:bill\s+payment|payment|paid|recharged?)\s+(?:of\s+)?(?:₹|rs\.?|inr)?\s*[0-9][0-9,]*(?:\.\d{1,2})?\s+for\s+([A-Za-z0-9 .&'_\-]{2,45}?)(?=\s*(?:\.|,|!|·|\bwas\b|\bis\b|\bvia\b|\busing\b|\bfrom\b|\bwith\b|\bon\b|\bref\b|\bupi\b|\(|\n|$))"""
    )

    fun parse(
        packageName: String,
        title: String,
        text: String,
        bigText: String = ""
    ): ParsedUpiNotification? {
        if (packageName !in SUPPORTED_PACKAGES) return null

        val combined = listOf(title.trim(), bigText.trim().ifEmpty { text.trim() })
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
            .replace('\n', ' ')
            .replace(Regex("""[\s\u00A0\u2007\u202F]+"""), " ")
            .trim()
        if (combined.isEmpty()) return null

        if (ignoreRegex.containsMatchIn(combined)) return null

        val isRefund = refundRegex.containsMatchIn(combined)
        val isPaid = paidRegex.containsMatchIn(combined)
        val isReceived = receivedRegex.containsMatchIn(combined) ||
            titlePayeeRegex.containsMatchIn(title.trim())

        if (!isRefund && !isPaid && !isReceived) return null

        val amountStr = amountRegex.find(combined)?.groupValues?.getOrNull(1)?.replace(",", "")
            ?: return null
        val amountPaise = amountStr.toDoubleOrNull()?.let { (it * 100.0).roundToLong() }
            ?: return null
        if (amountPaise <= 0L) return null

        val type = when {
            isRefund -> TransactionType.REFUND
            isReceived && !isPaid -> TransactionType.INCOME
            isPaid -> TransactionType.EXPENSE
            else -> TransactionType.INCOME
        }

        val rawPayee = extractPayee(title.trim(), combined, type)
        val cleanedPayee = MerchantCleaner.clean(rawPayee).ifBlank { rawPayee }
        val refNo = refNoRegex.find(combined)?.groupValues?.getOrNull(1)

        return ParsedUpiNotification(
            amountPaise = amountPaise,
            type = type,
            payeeName = cleanedPayee,
            refNo = refNo,
            packageName = packageName
        )
    }

    private fun extractPayee(
        title: String,
        combined: String,
        type: TransactionType
    ): String {
        if (type == TransactionType.INCOME) {
            receivedFromPayeeRegex.find(combined)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { isUsefulPayee(it) }?.let { return it }
            titlePayeeRegex.find(title)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { isUsefulPayee(it) }?.let { return it }
            Regex("""(?i)(?:^|·\s*)([A-Za-z0-9 .&'_\-]{2,40}?)\s+(?:paid\s+you|sent\s+you)""")
                .find(combined)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { isUsefulPayee(it) }?.let { return it }
        }

        paidToPayeeRegex.find(combined)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { isUsefulPayee(it) }?.let { return it }

        toMerchantGenericRegex.find(combined)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { isUsefulPayee(it) }?.let { return it }

        billForPayeeRegex.find(combined)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { isUsefulPayee(it) }?.let { return it }

        // GPay sometimes uses payee name directly as notification title (e.g., title="Swiggy", text="Paid ₹340")
        val cleanedTitle = title.replace(amountRegex, "").trim()
        val genericTitles = setOf(
            "google pay", "gpay", "phonepe", "bhim", "payment successful",
            "payment complete", "payment completed", "bill payment", "bill paid",
            "bill payment successful", "recharge successful",
            "money sent", "money received", "paid", "received", "upi payment", "refund received"
        )
        if (cleanedTitle.length >= 2 &&
            cleanedTitle.lowercase() !in genericTitles &&
            !cleanedTitle.lowercase().startsWith("paid ") &&
            !cleanedTitle.lowercase().startsWith("sent ") &&
            !cleanedTitle.lowercase().startsWith("received ") &&
            !cleanedTitle.lowercase().startsWith("you paid") &&
            !cleanedTitle.lowercase().startsWith("payment ")
        ) {
            return cleanedTitle
        }

        return when (type) {
            TransactionType.INCOME -> "UPI Credit"
            TransactionType.REFUND -> "UPI Refund"
            else -> "UPI Payment"
        }
    }

    private fun isUsefulPayee(candidate: String): Boolean {
        val lower = candidate.lowercase().trim()
        if (lower.length < 2) return false
        return lower !in setOf("you", "your bank", "bank", "upi", "wallet", "account")
    }
}
