package com.tracker.app.domain.parser

/**
 * Bank & UPI transactional SMS sender matching rules.
 *
 * Indian DLT transactional SMS headers look like:
 *   "VM-HDFCBK-S", "AX-ICICIB", "JD-SBIUPI-T", "AD-AXISBK-S"
 *
 * Add your personal bank's 3-8 character header code to [MY_BANKS] below
 * if it isn't already in [KNOWN_BANK_CODES].
 */
object BankPatterns {

    // DLT transactional sender format: 2-letter operator/circle + '-' + 3..8 char header + optional '-S/-T/-G/-P'
    val TRANSACTIONAL_SENDER_REGEX = Regex("""^[A-Z]{2}-[A-Z0-9]{3,8}(-[A-Z])?$""")

    /**
     * Put your own bank header codes here (e.g., "HDFCBK", "ICICIB", "SBIINB")
     * for easy customization.
     */
    val MY_BANKS: Set<String> = setOf(
        "HDFCBK",
        "ICICIB",
        "SBIINB",
        "SBIPSG",
        "SBIUPI",
        "AXISBK",
        "KOTAKB"
    )

    val KNOWN_BANK_CODES: Set<String> = MY_BANKS + setOf(
        // Major Indian banks & payment banks
        "HDFCCC", "HDFCUP",
        "ICICIC", "ICICUP",
        "SBICRD", "SBINB",
        "AXISCC", "AXISBN",
        "KOTAKC",
        "YESBNK", "YESCRD",
        "INDUSB", "INDUSC",
        "PNBSMS", "PNBBNK",
        "BOBTXN", "BOBCRD", "BARODA",
        "IDFCFB", "IDFCBK",
        "FEDBNK", "FEDUPI",
        "CANBNK", "UNIONB", "UBOI",
        "RBLBNK", "RBLCRD",
        "SCBANK", "CITIBK", "HSBCIN", "AMEXIN",
        "AUFB", "AUBANK", "BANDHN", "KVBANK", "IOBCHN", "UCOBNK", "CSBBNK", "SIBSMS",
        "PAYTMB", "PYTM", "AIRBNK", "IPBMSG", "JIOBNK",
        "SLICE", "ONECARD", "JUPITR", "FIBANK", "NIYOBK",
        // Generic bank/UPI keywords inside header IDs
        "UPI", "BNK", "BANK", "CARD"
    )

    fun isTransactionalBankSender(
        sender: String?,
        customBankCodes: Set<String> = emptySet()
    ): Boolean {
        val raw = sender?.trim()?.uppercase() ?: return false
        if (raw.isEmpty()) return false

        // Reject purely numeric personal phone numbers or short numeric codes
        if (raw.all { it.isDigit() || it == '+' || it == ' ' }) return false

        val matchesDltPattern = TRANSACTIONAL_SENDER_REGEX.matches(raw)
        val headerPart = extractHeaderCode(raw)
        val allKnownCodes = KNOWN_BANK_CODES + customBankCodes.map { it.trim().uppercase() }

        val matchesKeyword = allKnownCodes.any { code ->
            code.isNotEmpty() && (headerPart == code || headerPart.contains(code) || raw.contains(code))
        }

        // Require DLT pattern AND known bank/UPI code; if user explicitly added custom sender, allow exact/header match
        val matchesCustom = customBankCodes.any { custom ->
            val c = custom.trim().uppercase()
            c.isNotEmpty() && (headerPart == c || raw == c || raw.contains("-$c"))
        }

        return (matchesDltPattern && matchesKeyword) || matchesCustom
    }

    fun extractHeaderCode(sender: String): String {
        val parts = sender.trim().uppercase().split("-")
        return if (parts.size >= 2) parts[1] else sender.trim().uppercase()
    }
}
