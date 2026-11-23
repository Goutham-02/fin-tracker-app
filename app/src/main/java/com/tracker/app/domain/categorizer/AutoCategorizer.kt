package com.tracker.app.domain.categorizer

import com.tracker.app.data.local.SeedData
import com.tracker.app.data.local.dao.CategoryDao
import com.tracker.app.data.local.dao.MerchantCategoryHistory
import com.tracker.app.data.local.dao.RuleDao
import com.tracker.app.data.local.dao.TransactionDao
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.RuleEntity
import com.tracker.app.data.local.entity.TransactionType
import kotlin.math.max
import kotlin.math.min

data class CategorizationResult(
    val categoryId: Long?,
    val confidence: Float,
    val matchedLayer: Int
)

/**
 * 4-layer on-device auto-categorizer (cheapest first):
 * Layer 1: Learned rules (past user assignments). Always wins.
 * Layer 2: Built-in Indian merchant dictionary.
 * Layer 3: Fuzzy match against past categorized transactions (similarity >= 0.8).
 * Layer 4: Uncategorized (null, confidence 0f).
 */
class AutoCategorizer(
    private val ruleDao: RuleDao,
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao
) {

    suspend fun categorize(
        merchantOrNote: String,
        type: TransactionType = TransactionType.EXPENSE
    ): CategorizationResult {
        val categories = categoryDao.getAllOnce()
        val rules = ruleDao.getAllOnce()
        val history = transactionDao.getRecentCategorizedMerchants()
        return categorizeInMemory(
            merchantOrNote = merchantOrNote,
            type = type,
            categories = categories,
            rules = rules,
            history = history
        )
    }

    fun categorizeInMemory(
        merchantOrNote: String,
        type: TransactionType,
        categories: List<CategoryEntity>,
        rules: List<RuleEntity>,
        history: List<MerchantCategoryHistory>
    ): CategorizationResult {
        val normalized = MerchantCleaner.normalizeForMatch(merchantOrNote)

        // Transfers & Income still check Layer 1 learned rules first, otherwise use sensible type defaults
        if (normalized.isNotEmpty()) {
            // Layer 1: Learned rules (exact first, then contained keyword ordered by hitCount & length)
            val exactRule = rules.firstOrNull { it.keyword == normalized }
            if (exactRule != null && categories.any { it.id == exactRule.categoryId }) {
                return CategorizationResult(exactRule.categoryId, confidence = 1.0f, matchedLayer = 1)
            }
            val substringRule = rules
                .filter { it.keyword.length >= 2 && normalized.contains(it.keyword) }
                .maxWithOrNull(compareBy<RuleEntity> { it.hitCount }.thenBy { it.keyword.length })
            if (substringRule != null && categories.any { it.id == substringRule.categoryId }) {
                return CategorizationResult(substringRule.categoryId, confidence = 1.0f, matchedLayer = 1)
            }
        }

        if (type == TransactionType.TRANSFER) {
            val transferCat = categories.firstOrNull {
                it.name.equals(SeedData.CATEGORY_TRANSFERS, ignoreCase = true)
            }
            if (transferCat != null) {
                return CategorizationResult(transferCat.id, confidence = 0.95f, matchedLayer = 2)
            }
        }

        if (type == TransactionType.INCOME) {
            val incomeCat = categories.firstOrNull {
                it.name.equals(SeedData.CATEGORY_INCOME, ignoreCase = true)
            }
            if (incomeCat != null) {
                return CategorizationResult(incomeCat.id, confidence = 0.9f, matchedLayer = 2)
            }
        }

        if (normalized.isEmpty()) {
            return CategorizationResult(null, confidence = 0f, matchedLayer = 4)
        }

        // Layer 2: Built-in Indian merchant dictionary (word-boundary or brand substring >= 6 chars)
        val normalizedTokens = normalized.split(" ").filter { it.isNotBlank() }.toSet()
        val dictMatch = MerchantDictionary.keywordToCategoryName.entries
            .filter { (kw, _) ->
                val cleanKw = kw.trim()
                if (cleanKw.contains(" ")) {
                    normalized.contains(cleanKw)
                } else {
                    cleanKw in normalizedTokens ||
                        (cleanKw.length >= 6 && normalized.contains(cleanKw))
                }
            }
            .maxByOrNull { it.key.length }

        if (dictMatch != null) {
            val cat = categories.firstOrNull { it.name.equals(dictMatch.value, ignoreCase = true) }
            if (cat != null) {
                return CategorizationResult(cat.id, confidence = 0.85f, matchedLayer = 2)
            }
        }

        // Layer 3: Fuzzy match against past categorized transactions (similarity >= 0.8)
        var bestHistoryMatch: MerchantCategoryHistory? = null
        var bestSim = 0.0
        for (item in history) {
            val histNorm = MerchantCleaner.normalizeForMatch(item.merchant)
            if (histNorm.isEmpty()) continue
            val sim = tokenSimilarity(normalized, histNorm)
            if (sim >= FUZZY_THRESHOLD && sim > bestSim) {
                bestSim = sim
                bestHistoryMatch = item
            }
        }
        if (bestHistoryMatch != null && categories.any { it.id == bestHistoryMatch.categoryId }) {
            return CategorizationResult(
                categoryId = bestHistoryMatch.categoryId,
                confidence = 0.70f,
                matchedLayer = 3
            )
        }

        // Layer 4: Uncategorized
        return CategorizationResult(null, confidence = 0f, matchedLayer = 4)
    }

    /**
     * Returns up to 3 suggested categories synchronously for live chips in AddTransactionSheet.
     */
    fun suggestTop3(
        text: String,
        type: TransactionType,
        categories: List<CategoryEntity>,
        rules: List<RuleEntity>
    ): List<CategoryEntity> {
        if (categories.isEmpty()) return emptyList()
        val picked = linkedSetOf<CategoryEntity>()
        val normalized = MerchantCleaner.normalizeForMatch(text)

        if (normalized.isNotEmpty()) {
            // Matching rules
            rules.filter {
                it.keyword == normalized ||
                    (it.keyword.length >= 2 && normalized.contains(it.keyword)) ||
                    (normalized.length >= 2 && it.keyword.contains(normalized))
            }.sortedByDescending { it.hitCount }
                .forEach { rule ->
                    categories.firstOrNull { it.id == rule.categoryId }?.let { picked += it }
                }

            // Matching dictionary entries
            MerchantDictionary.keywordToCategoryName.entries
                .filter { (kw, _) ->
                    val k = kw.trim()
                    normalized.contains(k) || (normalized.length >= 3 && k.contains(normalized))
                }
                .sortedByDescending { it.key.length }
                .forEach { (_, catName) ->
                    categories.firstOrNull { it.name.equals(catName, ignoreCase = true) }
                        ?.let { picked += it }
                }

            // Matching category names directly
            categories.filter { cat ->
                cat.name.lowercase().contains(normalized) ||
                    normalized.split(" ").any { tok -> tok.length >= 3 && cat.name.lowercase().contains(tok) }
            }.forEach { picked += it }
        }

        val fallbackNames = when (type) {
            TransactionType.INCOME -> listOf(SeedData.CATEGORY_INCOME, SeedData.CATEGORY_OTHER)
            TransactionType.TRANSFER -> listOf(SeedData.CATEGORY_TRANSFERS, SeedData.CATEGORY_OTHER)
            else -> listOf(
                SeedData.CATEGORY_FOOD,
                SeedData.CATEGORY_GROCERIES,
                SeedData.CATEGORY_TRANSPORT,
                SeedData.CATEGORY_SHOPPING
            )
        }
        for (name in fallbackNames) {
            if (picked.size >= 3) break
            categories.firstOrNull { it.name.equals(name, ignoreCase = true) }?.let { picked += it }
        }
        for (cat in categories) {
            if (picked.size >= 3) break
            picked += cat
        }
        return picked.take(3)
    }

    suspend fun learnRule(merchantOrNote: String, categoryId: Long) {
        val cleaned = MerchantCleaner.normalizeForMatch(merchantOrNote)
        if (cleaned.length < 2) return
        val existing = ruleDao.getByKeyword(cleaned)
        val newHits = if (existing != null && existing.categoryId == categoryId) {
            existing.hitCount + 1
        } else {
            1
        }
        ruleDao.upsert(
            RuleEntity(
                keyword = cleaned,
                categoryId = categoryId,
                hitCount = newHits,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    companion object {
        const val FUZZY_THRESHOLD = 0.80

        /**
         * Normalized similarity combining token Jaccard and character Levenshtein ratio.
         */
        fun tokenSimilarity(a: String, b: String): Double {
            if (a == b) return 1.0
            if (a.isEmpty() || b.isEmpty()) return 0.0

            val tokensA = a.split(" ").filter { it.isNotBlank() }.toSet()
            val tokensB = b.split(" ").filter { it.isNotBlank() }.toSet()
            val jaccard = if (tokensA.isNotEmpty() && tokensB.isNotEmpty()) {
                val intersection = tokensA.intersect(tokensB).size.toDouble()
                val union = tokensA.union(tokensB).size.toDouble()
                intersection / union
            } else 0.0

            val charSim = levenshteinSimilarity(a, b)
            return max(jaccard, charSim)
        }

        private fun levenshteinSimilarity(s1: String, s2: String): Double {
            val maxLen = max(s1.length, s2.length)
            if (maxLen == 0) return 1.0
            val dp = IntArray(s2.length + 1) { it }
            for (i in 1..s1.length) {
                var prev = dp[0]
                dp[0] = i
                for (j in 1..s2.length) {
                    val temp = dp[j]
                    dp[j] = if (s1[i - 1] == s2[j - 1]) {
                        prev
                    } else {
                        1 + min(prev, min(dp[j], dp[j - 1]))
                    }
                    prev = temp
                }
            }
            return 1.0 - (dp[s2.length].toDouble() / maxLen.toDouble())
        }
    }
}
