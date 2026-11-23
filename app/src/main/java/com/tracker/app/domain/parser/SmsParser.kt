package com.tracker.app.domain.parser

import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.domain.categorizer.MerchantCleaner
import kotlin.math.roundToLong

sealed class SmsParseOutcome {
    data class Parsed(
        val amountPaise: Long,
        val type: TransactionType,
        val merchant: String,
        val accountLast4: String?,
        val refNo: String?,
        val availableBalancePaise: Long?,
        val timestampMs: Long,
        val isAtmWithdrawal: Boolean = false
    ) : SmsParseOutcome()

    data class Unparsed(
        val sender: String,
        val body: String,
        val receivedAt: Long
    ) : SmsParseOutcome()

    data object Ignored : SmsParseOutcome()
}

object SmsParser {

    // Ignore rules (OTPs, promos, reminders, failed txns, balance-only)
    private val otpRegex = Regex("""(?i)\b(?:otp|one[\s-]*time\s*password|verification\s*code|do\s*not\s*share|cvv|mpin)\b""")
    private val failedRegex = Regex("""(?i)\b(?:failed|declined|unsuccessful|could\s*not\s*be\s*processed|rejected|insufficient\s*(?:funds|balance)|timed\s*out|cancelled|canceled)\b""")
    private val promoRegex = Regex("""(?i)\b(?:pre-?approved|apply\s*now|eligible\s*for|loan\s*offer|cashback\s*up\s*to|flat\s*\d+%\s*off|reward\s*points?\s*(?:expir|redeem)|avail\s*now|congratulations|upgrade\s*your\s*card|exclusive\s*offer|click\s*here)\b""")
    private val statementReminderRegex = Regex("""(?i)\b(?:statement\s*(?:is|has\s*been)\s*(?:generated|ready)|e-?statement|payment\s*(?:is\s*)?due|minimum\s*(?:amount\s*)?due|kindly\s*pay|overdue|auto-?debit\s*scheduled|mandate\s*(?:created|upcoming|will\s*be\s*executed))\b""")

    private val refundRegex = Regex("""(?i)\b(?:refund(?:ed)?|revers(?:al|ed)|credited\s*back|chargeback)\b""")
    private val transferRegex = Regex("""(?i)\b(?:credit\s*card\s*(?:bill\s*)?payment|payment\s*(?:received\s*)?(?:for|towards)\s*(?:your\s*)?(?:credit\s*card|cc)|card\s*bill|own\s*account|self[\s-]*transfer|transferred\s*to\s*your|wallet\s*(?:top[\s-]*up|load|reload|recharge)|added\s*to\s*(?:paytm|amazon\s*pay|mobikwik|phonepe)\s*wallet|fastag\s*recharge)\b""")
    private val atmRegex = Regex("""(?i)\b(?:atm|cash\s*withdrawn|withdrawn\s*at\s*atm|atm\s*wdl)\b""")

    private val debitCuesRegex = Regex("""(?i)\b(?:debited|spent|paid|withdrawn|deducted|sent|purchase|charged|txn\s*of|dr\.?|emi\s*(?:of|debited|paid))\b""")
    private val creditCuesRegex = Regex("""(?i)\b(?:credited|received|deposited|cr\.?|salary)\b""")

    private val amountRegex = Regex(
        """(?i)(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.\d{1,2})?)|([0-9][0-9,]*(?:\.\d{1,2})?)\s*(?:rs\.?|inr)"""
    )
    private val cueAmountRegex = Regex(
        """(?i)\b(?:debited|credited|spent|paid|withdrawn|deducted)\s*(?:by|for|of|with)?\s*([0-9][0-9,]*(?:\.\d{1,2})?)\b"""
    )
    private val balanceRegex = Regex(
        """(?i)(?:avl\.?\s*bal(?:ance)?|avail(?:able)?\s*bal(?:ance)?|bal(?:ance)?|a/c\s*bal)\s*(?:is|:)?\s*(?:rs\.?|inr|₹)?\s*([0-9][0-9,]*(?:\.\d{1,2})?)"""
    )
    private val accountLast4Regex = Regex(
        """(?i)(?:a/c|acct|account|card|xx+|x{2,}|\*{2,}|ending\s*(?:with|in)?)\s*(?:no\.?\s*)?(?:xx+|\*+|x+)?(\d{4})\b"""
    )
    private val refNoRegex = Regex(
        """(?i)\b(?:upi\s*ref(?:\s*no)?|refno|ref(?:\s*no)?|rrn|utr|imps\s*ref(?:\s*no)?|txn\s*id)\s*[:.#-]?\s*([A-Z0-9]{6,22})\b"""
    )
    private val vpaRegex = Regex("""\b([a-zA-Z0-9._-]+@[a-zA-Z0-9]+)\b""")
    private val merchantAtToInfoRegex = Regex(
        """(?i)\b(?:info\s*:\s*|towards\s+|at\s+|to\s+|paid\s*to\s+|by\s+|via\s+upi\s*to\s+)([A-Za-z0-9*&._'/\- ]{2,42}?)(?=\s*(?:\.|,|;|\bon\b|\bref\b|\bupi\b|\bavl\b|\bbal\b|\bnot\b|\bif\b|\bcall\b|$))"""
    )
    private val transactionHintRegex = Regex(
        """(?i)\b(?:debited|credited|spent|paid|withdrawn|txn|transaction|upi|imps|neft|rtgs|emi|rs\.?|inr|₹)\b"""
    )

    fun parse(
        sender: String,
        body: String,
        receivedAtMs: Long,
        customBankCodes: Set<String> = emptySet()
    ): SmsParseOutcome {
        if (!BankPatterns.isTransactionalBankSender(sender, customBankCodes)) {
            return SmsParseOutcome.Ignored
        }
        val normalizedBody = body.replace('\n', ' ').replace(Regex("""\s+"""), " ").trim()
        if (normalizedBody.isEmpty()) return SmsParseOutcome.Ignored

        // 1. Check hard IGNORE signals first
        if (otpRegex.containsMatchIn(normalizedBody) ||
            failedRegex.containsMatchIn(normalizedBody) ||
            promoRegex.containsMatchIn(normalizedBody) ||
            statementReminderRegex.containsMatchIn(normalizedBody)
        ) {
            return SmsParseOutcome.Ignored
        }

        val hasDebit = debitCuesRegex.containsMatchIn(normalizedBody)
        val hasCredit = creditCuesRegex.containsMatchIn(normalizedBody)
        val isRefund = refundRegex.containsMatchIn(normalizedBody)
        val isTransfer = transferRegex.containsMatchIn(normalizedBody)

        // Balance-only alert: mentions balance without debit/credit/refund action
        if (!hasDebit && !hasCredit && !isRefund && balanceRegex.containsMatchIn(normalizedBody)) {
            return SmsParseOutcome.Ignored
        }

        // Strip available-balance clause before extracting primary transaction amount
        val balanceMatch = balanceRegex.find(normalizedBody)
        val availableBalancePaise = balanceMatch?.groupValues?.getOrNull(1)
            ?.replace(",", "")
            ?.toDoubleOrNull()
            ?.let { (it * 100.0).roundToLong() }

        val bodyWithoutBalance = if (balanceMatch != null) {
            normalizedBody.removeRange(balanceMatch.range)
        } else {
            normalizedBody
        }

        val amountMatch = amountRegex.find(bodyWithoutBalance)
        val amountStr = amountMatch?.let {
            it.groupValues[1].ifEmpty { it.groupValues[2] }
        }?.replace(",", "")
            ?: cueAmountRegex.find(bodyWithoutBalance)?.groupValues?.getOrNull(1)?.replace(",", "")
        val amountPaise = amountStr?.toDoubleOrNull()?.let { (it * 100.0).roundToLong() }

        if (amountPaise == null || amountPaise <= 0L || (!hasDebit && !hasCredit && !isRefund)) {
            return if (transactionHintRegex.containsMatchIn(normalizedBody)) {
                SmsParseOutcome.Unparsed(sender = sender, body = body, receivedAt = receivedAtMs)
            } else {
                SmsParseOutcome.Ignored
            }
        }

        // Determine transaction type (note: if message has both "credited" and "debited" check order / refund)
        val type = when {
            isRefund -> TransactionType.REFUND
            isTransfer -> TransactionType.TRANSFER
            hasDebit && hasCredit -> {
                val debitIdx = debitCuesRegex.find(normalizedBody)?.range?.first ?: Int.MAX_VALUE
                val creditIdx = creditCuesRegex.find(normalizedBody)?.range?.first ?: Int.MAX_VALUE
                if (debitIdx <= creditIdx) TransactionType.EXPENSE else TransactionType.INCOME
            }
            hasDebit -> TransactionType.EXPENSE
            else -> TransactionType.INCOME
        }

        val accountLast4 = accountLast4Regex.find(normalizedBody)?.groupValues?.getOrNull(1)
        val refNo = refNoRegex.find(normalizedBody)?.groupValues?.getOrNull(1)
        val isAtm = atmRegex.containsMatchIn(normalizedBody)
        val merchant = extractMerchant(normalizedBody, isAtm, type)

        return SmsParseOutcome.Parsed(
            amountPaise = amountPaise,
            type = type,
            merchant = merchant,
            accountLast4 = accountLast4,
            refNo = refNo,
            availableBalancePaise = availableBalancePaise,
            timestampMs = receivedAtMs,
            isAtmWithdrawal = isAtm
        )
    }

    private fun extractMerchant(
        body: String,
        isAtm: Boolean,
        type: TransactionType
    ): String {
        if (isAtm) return "ATM Cash Withdrawal"

        // Check explicit Info:/at/to/towards clause first
        val phraseMatches = merchantAtToInfoRegex.findAll(body).toList()
        for (m in phraseMatches) {
            val candidate = m.groupValues[1].trim()
            if (isValidMerchantCandidate(candidate)) {
                val cleaned = MerchantCleaner.clean(candidate)
                if (cleaned.isNotBlank() && !cleaned.all { it.isDigit() }) {
                    return cleaned
                }
            }
        }

        // Fall back to UPI VPA
        vpaRegex.find(body)?.groupValues?.getOrNull(1)?.let { vpa ->
            val cleaned = MerchantCleaner.clean(vpa)
            if (cleaned.isNotBlank()) return cleaned
        }

        return when (type) {
            TransactionType.INCOME -> "Bank Credit"
            TransactionType.REFUND -> "Refund"
            TransactionType.TRANSFER -> "Transfer"
            TransactionType.EXPENSE -> "Card / Bank Spend"
        }
    }

    private fun isValidMerchantCandidate(candidate: String): Boolean {
        val lower = candidate.lowercase()
        if (lower.length < 2) return false
        val noisePrefixes = listOf(
            "your a/c", "a/c", "account", "card", "rs", "inr", "upi",
            "avl ", "avail", "bal", "date", "time"
        )
        if (noisePrefixes.any { lower.startsWith(it) }) return false
        if (candidate.matches(Regex("""^x*\d+$""", RegexOption.IGNORE_CASE))) return false
        return true
    }
}
