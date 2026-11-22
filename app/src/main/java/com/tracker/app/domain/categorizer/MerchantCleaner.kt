package com.tracker.app.domain.categorizer

/**
 * Normalizes messy bank/UPI/card merchant strings into clean display names:
 * - "SWIGGY*BLR 8827" -> "Swiggy"
 * - "UPI-ZOMATO-123456@okicici" -> "Zomato"
 * - "RAZ*BIGBASKET" -> "Bigbasket"
 */
object MerchantCleaner {

    private val gatewayPrefixes = listOf(
        "upi/", "upi-", "upi:", "imps/", "neft/", "pos ", "pos/", "ecom ",
        "raz*", "rzp*", "razp*", "paytm*", "payu*", "billdesk*", "ccav*",
        "cashfree*", "juspay*", "bharatpe*", "phonepe*", "gpay*"
    )

    private val citySuffixes = setOf(
        "blr", "bengaluru", "bangalore", "bom", "mumbai", "del", "delhi", "ncr",
        "ggn", "gurgaon", "gurugram", "noid", "noida", "hyd", "hyderabad",
        "maa", "chennai", "ccu", "kolkata", "pnq", "pune", "amd", "ahmedabad",
        "ind", "in", "india"
    )

    private val knownBrandCapitalization = mapOf(
        "swiggy" to "Swiggy",
        "zomato" to "Zomato",
        "blinkit" to "Blinkit",
        "zepto" to "Zepto",
        "instamart" to "Swiggy Instamart",
        "bigbasket" to "BigBasket",
        "uber" to "Uber",
        "ola" to "Ola",
        "rapido" to "Rapido",
        "irctc" to "IRCTC",
        "redbus" to "redBus",
        "metro" to "Metro",
        "bmrcl" to "Namma Metro",
        "dmrc" to "Delhi Metro",
        "jio" to "Jio",
        "airtel" to "Airtel",
        "bsnl" to "BSNL",
        "bescom" to "BESCOM",
        "netflix" to "Netflix",
        "spotify" to "Spotify",
        "hotstar" to "Hotstar",
        "jiohotstar" to "JioHotstar",
        "amazon" to "Amazon",
        "flipkart" to "Flipkart",
        "myntra" to "Myntra",
        "ajio" to "AJIO",
        "meesho" to "Meesho",
        "nykaa" to "Nykaa",
        "apollo" to "Apollo Pharmacy",
        "1mg" to "1mg",
        "pharmeasy" to "PharmEasy",
        "bookmyshow" to "BookMyShow",
        "makemytrip" to "MakeMyTrip",
        "indigo" to "IndiGo",
        "cred" to "CRED",
        "youtube" to "YouTube",
        "starbucks" to "Starbucks",
        "mcdonalds" to "McDonald's",
        "dominos" to "Domino's",
        "kfc" to "KFC",
        "hpcl" to "HPCL",
        "bpcl" to "BPCL",
        "iocl" to "IndianOil"
    )

    fun clean(raw: String): String {
        var text = raw.trim()
        if (text.isEmpty()) return ""

        // Strip UPI VPA domain if entire string or trailing segment is a VPA like swiggy@okaxis
        if (text.contains("@")) {
            val beforeAt = text.substringBefore("@").trim()
            if (beforeAt.isNotEmpty()) {
                text = beforeAt
            }
        }

        var lower = text.lowercase()
        for (prefix in gatewayPrefixes) {
            if (lower.startsWith(prefix)) {
                text = text.substring(prefix.length).trim()
                lower = text.lowercase()
            }
        }

        // Replace separators (*, /, _, |, -) with spaces
        text = text.replace(Regex("""[*_/|-]+"""), " ")
            .trim()

        val tokens = text.split(Regex("""\s+"""))
            .filter { it.isNotBlank() }
            .toMutableList()

        // Drop trailing numeric store IDs, reference fragments, or city codes
        while (tokens.size > 1) {
            val last = tokens.last().lowercase().trim(',', '.')
            val isNumericOrCode = last.matches(Regex("""#?\d{2,}""")) ||
                last in citySuffixes ||
                last.matches(Regex("""[a-z]{0,2}\d{3,}"""))
            if (isNumericOrCode) {
                tokens.removeAt(tokens.lastIndex)
            } else {
                break
            }
        }

        // Drop leading purely numeric tokens if followed by text
        while (tokens.size > 1 && tokens.first().matches(Regex("""\d{3,}"""))) {
            tokens.removeAt(0)
        }

        if (tokens.isEmpty()) return raw.trim()

        // Check known brand mapping on first token or joined phrase
        val joinedLower = tokens.joinToString(" ").lowercase()
        knownBrandCapitalization[joinedLower]?.let { return it }
        val firstLower = tokens.first().lowercase()
        if (tokens.size == 1) {
            knownBrandCapitalization[firstLower]?.let { return it }
        } else if (knownBrandCapitalization.containsKey(firstLower) && tokens.size <= 2 && tokens[1].length <= 3) {
            return knownBrandCapitalization[firstLower]!!
        }

        return tokens.joinToString(" ") { token ->
            val tLower = token.lowercase()
            knownBrandCapitalization[tLower] ?: token.lowercase()
                .replaceFirstChar { it.uppercaseChar() }
        }
    }

    fun normalizeForMatch(raw: String): String {
        return clean(raw)
            .lowercase()
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
