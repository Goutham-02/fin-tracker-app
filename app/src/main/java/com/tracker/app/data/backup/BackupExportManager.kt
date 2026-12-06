package com.tracker.app.data.backup

import androidx.room.withTransaction
import com.tracker.app.data.local.TrackerDatabase
import com.tracker.app.data.local.entity.AccountTagEntity
import com.tracker.app.data.local.entity.BudgetEntity
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.DuplicateDecisionEntity
import com.tracker.app.data.local.entity.PendingParseEntity
import com.tracker.app.data.local.entity.ReimbursementEntity
import com.tracker.app.data.local.entity.ReimbursementPaymentEntity
import com.tracker.app.data.local.entity.RuleEntity
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.local.entity.TransactionSplitEntity
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.data.preferences.ThemeMode
import com.tracker.app.data.preferences.UserPreferencesRepository
import com.tracker.app.data.preferences.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class RestoreSummary(
    val categoriesCount: Int,
    val transactionsCount: Int,
    val rulesCount: Int,
    val budgetsCount: Int,
    val pendingReviewsCount: Int = 0,
    val splitCount: Int = 0
)

class BackupExportManager(
    private val database: TrackerDatabase,
    private val preferences: UserPreferencesRepository? = null
) {
    private val csvDateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)

    suspend fun exportCsv(outputStream: OutputStream): Int = withContext(Dispatchers.IO) {
        val transactions = database.transactionDao().getAllOnce()
        val categories = database.categoryDao().getAllOnce().associateBy { it.id }

        outputStream.bufferedWriter().use { writer ->
            writer.write("id,date,type,merchant,note,category,amount_inr,my_share_inr,source,account_last4,ref_no\n")
            for (tx in transactions) {
                val dateStr = Instant.ofEpochMilli(tx.timestamp)
                    .atZone(ZoneId.systemDefault())
                    .format(csvDateFormat)
                val catName = tx.categoryId?.let { categories[it]?.name } ?: "Uncategorized"
                val amountInr = String.format(Locale.US, "%.2f", tx.amountPaise / 100.0)
                val row = listOf(
                    tx.id.toString(),
                    dateStr,
                    tx.type.name,
                    csvEscape(tx.merchant),
                    csvEscape(tx.note),
                    csvEscape(catName),
                    amountInr,
                    String.format(Locale.US, "%.2f", (tx.mySharePaise ?: tx.amountPaise) / 100.0),
                    tx.source.name,
                    csvEscape(tx.accountLast4 ?: ""),
                    csvEscape(tx.refNo ?: "")
                ).joinToString(",")
                writer.write(row)
                writer.write("\n")
            }
        }
        transactions.size
    }

    suspend fun exportJsonBackup(outputStream: OutputStream): Int = withContext(Dispatchers.IO) {
        val categories = database.categoryDao().getAllOnce()
        val transactions = database.transactionDao().getAllOnce()
        val rules = database.ruleDao().getAllOnce()
        val budgets = database.budgetDao().getAllOnce()
        val splits = database.transactionDao().getAllSplitsOnce()
        val reimbursements = database.transactionDao().getAllReimbursementsOnce()
        val reimbursementPayments = database.transactionDao().getAllReimbursementPaymentsOnce()
        val duplicateDecisions = database.transactionDao().getDuplicateDecisionsOnce()
        val pendingParses = database.pendingParseDao().getAllOnce()
        val settings = preferences?.getSettingsOnce()
        val accountTags = database.accountTagDao().let { dao ->
            // Read synchronously inside a small query or snapshot
            val list = mutableListOf<AccountTagEntity>()
            database.openHelper.readableDatabase.query("SELECT last4, label FROM account_tags").use { c ->
                while (c.moveToNext()) {
                    list += AccountTagEntity(c.getString(0), c.getString(1))
                }
            }
            list
        }

        val root = JSONObject().apply {
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            settings?.let { put("preferences", it.toJson()) }

            put("categories", JSONArray().apply {
                categories.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("icon", c.icon)
                        put("colorHex", c.colorHex)
                        put("isDefault", c.isDefault)
                        put("isExcludedFromTotals", c.isExcludedFromTotals)
                    })
                }
            })

            put("transactions", JSONArray().apply {
                transactions.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        put("amountPaise", t.amountPaise)
                        put("type", t.type.name)
                        put("note", t.note)
                        put("merchant", t.merchant)
                        put("categoryId", t.categoryId ?: JSONObject.NULL)
                        put("timestamp", t.timestamp)
                        put("source", t.source.name)
                        put("confidence", t.confidence.toDouble())
                        put("accountLast4", t.accountLast4 ?: JSONObject.NULL)
                        put("refNo", t.refNo ?: JSONObject.NULL)
                        put("linkedTransactionId", t.linkedTransactionId ?: JSONObject.NULL)
                        put("rawSmsBody", t.rawSmsBody ?: JSONObject.NULL)
                        put("isIgnoredFromReview", t.isIgnoredFromReview)
                        put("mySharePaise", t.mySharePaise ?: t.amountPaise)
                    })
                }
            })

            put("pendingParses", JSONArray().apply {
                pendingParses.forEach { pending ->
                    put(JSONObject().apply {
                        put("sender", pending.sender)
                        put("body", pending.body)
                        put("receivedAt", pending.receivedAt)
                    })
                }
            })

            put("transactionSplits", JSONArray().apply {
                splits.forEach { split ->
                    put(JSONObject().apply {
                        put("transactionId", split.transactionId)
                        put("categoryId", split.categoryId ?: JSONObject.NULL)
                        put("amountPaise", split.amountPaise)
                        put("mySharePaise", split.mySharePaise)
                    })
                }
            })

            put("reimbursements", JSONArray().apply {
                reimbursements.forEach { reimbursement ->
                    put(JSONObject().apply {
                        put("id", reimbursement.id)
                        put("transactionId", reimbursement.transactionId)
                        put("person", reimbursement.person)
                        put("amountOwedPaise", reimbursement.amountOwedPaise)
                    })
                }
            })

            put("reimbursementPayments", JSONArray().apply {
                reimbursementPayments.forEach { payment ->
                    put(JSONObject().apply {
                        put("reimbursementId", payment.reimbursementId)
                        put("paymentTransactionId", payment.paymentTransactionId)
                    })
                }
            })

            put("duplicateDecisions", JSONArray().apply {
                duplicateDecisions.forEach { decision ->
                    put(JSONObject().apply {
                        put("firstTransactionId", decision.firstTransactionId)
                        put("secondTransactionId", decision.secondTransactionId)
                        put("decision", decision.decision)
                        put("decidedAt", decision.decidedAt)
                    })
                }
            })

            put("rules", JSONArray().apply {
                rules.forEach { r ->
                    put(JSONObject().apply {
                        put("keyword", r.keyword)
                        put("categoryId", r.categoryId)
                        put("hitCount", r.hitCount)
                        put("updatedAt", r.updatedAt)
                    })
                }
            })

            put("budgets", JSONArray().apply {
                budgets.forEach { b ->
                    put(JSONObject().apply {
                        put("month", b.month)
                        put("categoryId", b.categoryId ?: JSONObject.NULL)
                        put("limitPaise", b.limitPaise)
                    })
                }
            })

            put("accountTags", JSONArray().apply {
                accountTags.forEach { a ->
                    put(JSONObject().apply {
                        put("last4", a.last4)
                        put("label", a.label)
                    })
                }
            })
        }

        outputStream.bufferedWriter().use { writer ->
            writer.write(root.toString(2))
        }
        transactions.size
    }

    suspend fun restoreJsonBackup(inputStream: InputStream): RestoreSummary = withContext(Dispatchers.IO) {
        val text = inputStream.bufferedReader().use { it.readText() }
        val root = JSONObject(text)

        require(root.optInt("version", -1) == 1) { "Unsupported or invalid Tracker backup" }
        require(listOf("categories", "transactions", "rules", "budgets", "accountTags").all {
            root.optJSONArray(it) != null
        }) { "Tracker backup is missing required data" }

        val categoriesJson = root.optJSONArray("categories") ?: JSONArray()
        val transactionsJson = root.optJSONArray("transactions") ?: JSONArray()
        val rulesJson = root.optJSONArray("rules") ?: JSONArray()
        val budgetsJson = root.optJSONArray("budgets") ?: JSONArray()
        val tagsJson = root.optJSONArray("accountTags") ?: JSONArray()

        database.withTransaction {
            database.transactionDao().deleteAll()
            database.ruleDao().deleteAll()
            database.budgetDao().deleteAll()
            database.pendingParseDao().deleteAll()
            database.openHelper.writableDatabase.execSQL("DELETE FROM account_tags")

            val oldIdToNewId = mutableMapOf<Long, Long>()
            for (i in 0 until categoriesJson.length()) {
                val obj = categoriesJson.getJSONObject(i)
                val oldId = obj.getLong("id")
                val name = obj.getString("name")
                val existing = database.categoryDao().findByName(name)
                val resolvedId = if (existing != null) {
                    database.categoryDao().update(
                        existing.copy(
                            icon = obj.optString("icon", existing.icon),
                            colorHex = obj.optLong("colorHex", existing.colorHex),
                            isExcludedFromTotals = obj.optBoolean("isExcludedFromTotals", existing.isExcludedFromTotals)
                        )
                    )
                    existing.id
                } else {
                    database.categoryDao().insert(
                        CategoryEntity(
                            name = name,
                            icon = obj.optString("icon", "category"),
                            colorHex = obj.optLong("colorHex", 0xFF90A4AE),
                            isDefault = obj.optBoolean("isDefault", false),
                            isExcludedFromTotals = obj.optBoolean("isExcludedFromTotals", false)
                        )
                    )
                }
                oldIdToNewId[oldId] = resolvedId
            }

            val oldTransactionIds = mutableMapOf<Long, Long>()
            val pendingLinks = mutableListOf<Pair<Long, Long>>()
            for (i in 0 until transactionsJson.length()) {
                val obj = transactionsJson.getJSONObject(i)
                val oldCatId = if (obj.isNull("categoryId")) null else obj.getLong("categoryId")
                val mappedCatId = oldCatId?.let { oldIdToNewId[it] }
                val newId = database.transactionDao().insert(
                    TransactionEntity(
                        amountPaise = obj.getLong("amountPaise"),
                        type = TransactionType.entries.firstOrNull {
                            it.name == obj.optString("type")
                        } ?: TransactionType.EXPENSE,
                        note = obj.optString("note", ""),
                        merchant = obj.optString("merchant", ""),
                        categoryId = mappedCatId,
                        timestamp = obj.getLong("timestamp"),
                        source = TransactionSource.entries.firstOrNull {
                            it.name == obj.optString("source")
                        } ?: TransactionSource.MANUAL,
                        confidence = obj.optDouble("confidence", 0.0).toFloat(),
                        accountLast4 = if (obj.isNull("accountLast4")) null else obj.optString("accountLast4"),
                        refNo = if (obj.isNull("refNo")) null else obj.optString("refNo"),
                        rawSmsBody = if (obj.isNull("rawSmsBody")) null else obj.optString("rawSmsBody"),
                        linkedTransactionId = null,
                        isIgnoredFromReview = obj.optBoolean("isIgnoredFromReview", false),
                        mySharePaise = if (obj.has("mySharePaise") && !obj.isNull("mySharePaise")) {
                            obj.getLong("mySharePaise")
                        } else null
                    )
                )
                oldTransactionIds[obj.getLong("id")] = newId
                if (!obj.isNull("linkedTransactionId")) {
                    pendingLinks.add(newId to obj.getLong("linkedTransactionId"))
                }
            }

            for ((newId, oldLinkedId) in pendingLinks) {
                val transaction = database.transactionDao().getById(newId) ?: continue
                database.transactionDao().update(transaction.copy(linkedTransactionId = oldTransactionIds[oldLinkedId]))
            }

            for (i in 0 until root.optJSONArray("pendingParses").orEmpty().length()) {
                val obj = root.getJSONArray("pendingParses").getJSONObject(i)
                database.pendingParseDao().insert(
                    PendingParseEntity(
                        sender = obj.getString("sender"),
                        body = obj.getString("body"),
                        receivedAt = obj.getLong("receivedAt")
                    )
                )
            }

            val splitArray = root.optJSONArray("transactionSplits") ?: JSONArray()
            for (i in 0 until splitArray.length()) {
                val obj = splitArray.getJSONObject(i)
                val mappedTransactionId = oldTransactionIds[obj.getLong("transactionId")] ?: continue
                val oldCategoryId = if (obj.isNull("categoryId")) null else obj.getLong("categoryId")
                database.transactionDao().insertSplit(
                    TransactionSplitEntity(
                        transactionId = mappedTransactionId,
                        categoryId = oldCategoryId?.let { oldIdToNewId[it] },
                        amountPaise = obj.getLong("amountPaise"),
                        mySharePaise = obj.getLong("mySharePaise")
                    )
                )
            }

            val reimbursementIds = mutableMapOf<Long, Long>()
            val reimbursementArray = root.optJSONArray("reimbursements") ?: JSONArray()
            for (i in 0 until reimbursementArray.length()) {
                val obj = reimbursementArray.getJSONObject(i)
                val mappedTransactionId = oldTransactionIds[obj.getLong("transactionId")] ?: continue
                val newId = database.transactionDao().insertReimbursement(
                    ReimbursementEntity(
                        transactionId = mappedTransactionId,
                        person = obj.getString("person"),
                        amountOwedPaise = obj.getLong("amountOwedPaise")
                    )
                )
                reimbursementIds[obj.getLong("id")] = newId
            }

            val paymentArray = root.optJSONArray("reimbursementPayments") ?: JSONArray()
            for (i in 0 until paymentArray.length()) {
                val obj = paymentArray.getJSONObject(i)
                val reimbursementId = reimbursementIds[obj.getLong("reimbursementId")] ?: continue
                val paymentTransactionId = oldTransactionIds[obj.getLong("paymentTransactionId")] ?: continue
                database.transactionDao().insertReimbursementPayment(
                    ReimbursementPaymentEntity(reimbursementId, paymentTransactionId)
                )
            }

            val decisionsArray = root.optJSONArray("duplicateDecisions") ?: JSONArray()
            for (i in 0 until decisionsArray.length()) {
                val obj = decisionsArray.getJSONObject(i)
                val firstId = oldTransactionIds[obj.getLong("firstTransactionId")] ?: continue
                val secondId = oldTransactionIds[obj.getLong("secondTransactionId")] ?: continue
                database.transactionDao().saveDuplicateDecision(
                    DuplicateDecisionEntity(
                        firstTransactionId = minOf(firstId, secondId),
                        secondTransactionId = maxOf(firstId, secondId),
                        decision = obj.getString("decision"),
                        decidedAt = obj.getLong("decidedAt")
                    )
                )
            }

            for (i in 0 until rulesJson.length()) {
                val obj = rulesJson.getJSONObject(i)
                val mappedCatId = oldIdToNewId[obj.getLong("categoryId")] ?: continue
                database.ruleDao().upsert(
                    RuleEntity(
                        keyword = obj.getString("keyword"),
                        categoryId = mappedCatId,
                        hitCount = obj.optInt("hitCount", 1),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }

            for (i in 0 until budgetsJson.length()) {
                val obj = budgetsJson.getJSONObject(i)
                val oldCatId = if (obj.isNull("categoryId")) null else obj.getLong("categoryId")
                val mappedCatId = oldCatId?.let { oldIdToNewId[it] }
                database.budgetDao().upsert(
                    BudgetEntity(
                        month = obj.getString("month"),
                        categoryId = mappedCatId,
                        limitPaise = obj.getLong("limitPaise")
                    )
                )
            }

            for (i in 0 until tagsJson.length()) {
                val obj = tagsJson.getJSONObject(i)
                database.accountTagDao().upsert(
                    AccountTagEntity(
                        last4 = obj.getString("last4"),
                        label = obj.getString("label")
                    )
                )
            }
        }

        root.optJSONObject("preferences")?.let { preferences?.restoreSettings(it.toUserSettings()) }

        RestoreSummary(
            categoriesCount = categoriesJson.length(),
            transactionsCount = transactionsJson.length(),
            rulesCount = rulesJson.length(),
            budgetsCount = budgetsJson.length(),
            pendingReviewsCount = root.optJSONArray("pendingParses")?.length() ?: 0,
            splitCount = root.optJSONArray("transactionSplits")?.length() ?: 0
        )
    }

    suspend fun exportEncryptedBackup(outputStream: OutputStream, password: CharArray): Int =
        withContext(Dispatchers.IO) {
            require(password.size >= MIN_PASSWORD_LENGTH) { "Backup password must be at least 8 characters" }
            val plaintext = ByteArrayOutputStream().also { exportJsonBackup(it) }.toByteArray()
            try {
                val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
                val nonce = ByteArray(NONCE_BYTES).also(SecureRandom()::nextBytes)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, nonce))
                val ciphertext = cipher.doFinal(plaintext)
                DataOutputStream(outputStream).use { output ->
                    output.write(MAGIC)
                    output.write(salt)
                    output.write(nonce)
                    output.writeInt(ciphertext.size)
                    output.write(ciphertext)
                }
                database.transactionDao().getAllOnce().size
            } finally {
                plaintext.fill(0)
            }
        }

    suspend fun previewEncryptedBackup(inputStream: InputStream, password: CharArray): RestoreSummary =
        withContext(Dispatchers.IO) {
            val plaintext = decryptBackup(inputStream, password)
            try {
                val root = JSONObject(plaintext.toString(Charsets.UTF_8))
                validateBackup(root)
                RestoreSummary(
                    categoriesCount = root.getJSONArray("categories").length(),
                    transactionsCount = root.getJSONArray("transactions").length(),
                    rulesCount = root.getJSONArray("rules").length(),
                    budgetsCount = root.getJSONArray("budgets").length(),
                    pendingReviewsCount = root.optJSONArray("pendingParses")?.length() ?: 0,
                    splitCount = root.optJSONArray("transactionSplits")?.length() ?: 0
                )
            } finally {
                plaintext.fill(0)
            }
        }

    suspend fun restoreEncryptedBackup(inputStream: InputStream, password: CharArray): RestoreSummary =
        withContext(Dispatchers.IO) {
            val plaintext = decryptBackup(inputStream, password)
            try {
                restoreJsonBackup(ByteArrayInputStream(plaintext))
            } finally {
                plaintext.fill(0)
            }
        }

    private fun decryptBackup(inputStream: InputStream, password: CharArray): ByteArray {
        require(password.size >= MIN_PASSWORD_LENGTH) { "Backup password must be at least 8 characters" }
        val input = DataInputStream(inputStream)
        val magic = ByteArray(MAGIC.size)
        input.readFully(magic)
        require(magic.contentEquals(MAGIC)) { "This is not a supported encrypted Tracker backup" }
        val salt = ByteArray(SALT_BYTES).also(input::readFully)
        val nonce = ByteArray(NONCE_BYTES).also(input::readFully)
        val length = input.readInt()
        require(length in 16..MAX_BACKUP_BYTES) { "Invalid encrypted backup size" }
        val ciphertext = ByteArray(length).also(input::readFully)
        require(input.read() == -1) { "Unexpected data after encrypted backup" }
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, nonce))
            return cipher.doFinal(ciphertext)
        } catch (_: AEADBadTagException) {
            throw IllegalArgumentException("Incorrect password or damaged backup")
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, PBKDF2_ITERATIONS, 256)
        return try {
            SecretKeySpec(
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,
                "AES"
            )
        } finally {
            spec.clearPassword()
        }
    }

    private fun validateBackup(root: JSONObject) {
        require(root.optInt("version", -1) == 1) { "Unsupported or invalid Tracker backup" }
        require(listOf("categories", "transactions", "rules", "budgets", "accountTags").all {
            root.optJSONArray(it) != null
        }) { "Tracker backup is missing required data" }
    }

    private fun csvEscape(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n')
        if (!needsQuotes) return value
        return "\"${value.replace("\"", "\"\"")}\""
    }

    private fun UserSettings.toJson() = JSONObject().apply {
        put("userName", userName)
        put("themeMode", themeMode.name)
        put("dynamicColor", dynamicColor)
        put("privacyMode", privacyMode)
        put("biometricLockEnabled", biometricLockEnabled)
        put("persistentNotificationEnabled", persistentNotificationEnabled)
        put("nightlyReviewHour", nightlyReviewHour)
        put("nightlyReviewMinute", nightlyReviewMinute)
        put("onboardingCompleted", onboardingCompleted)
        put("customBankSenders", JSONArray(customBankSenders.toList()))
        put("cashWalletEnabled", cashWalletEnabled)
        put("cashWalletBalancePaise", cashWalletBalancePaise)
        put("weeklySummaryEnabled", weeklySummaryEnabled)
        put("monthlySummaryEnabled", monthlySummaryEnabled)
        put("summaryIncomeEnabled", summaryIncomeEnabled)
        put("summaryCategoryChangesEnabled", summaryCategoryChangesEnabled)
        put("summaryUpcomingBillsEnabled", summaryUpcomingBillsEnabled)
        put("summaryReviewCountsEnabled", summaryReviewCountsEnabled)
    }

    private fun JSONObject.toUserSettings(): UserSettings {
        val senders = optJSONArray("customBankSenders") ?: JSONArray()
        return UserSettings(
            userName = optString("userName"),
            themeMode = ThemeMode.entries.firstOrNull { it.name == optString("themeMode") } ?: ThemeMode.DARK,
            dynamicColor = optBoolean("dynamicColor"),
            privacyMode = optBoolean("privacyMode"),
            biometricLockEnabled = optBoolean("biometricLockEnabled"),
            persistentNotificationEnabled = optBoolean("persistentNotificationEnabled", true),
            nightlyReviewHour = optInt("nightlyReviewHour", 21).coerceIn(0, 23),
            nightlyReviewMinute = optInt("nightlyReviewMinute", 30).coerceIn(0, 59),
            onboardingCompleted = optBoolean("onboardingCompleted"),
            customBankSenders = (0 until senders.length()).map { senders.getString(it) }.toSet(),
            cashWalletEnabled = optBoolean("cashWalletEnabled", true),
            cashWalletBalancePaise = optLong("cashWalletBalancePaise"),
            weeklySummaryEnabled = optBoolean("weeklySummaryEnabled", true),
            monthlySummaryEnabled = optBoolean("monthlySummaryEnabled", true),
            summaryIncomeEnabled = optBoolean("summaryIncomeEnabled", true),
            summaryCategoryChangesEnabled = optBoolean("summaryCategoryChangesEnabled", true),
            summaryUpcomingBillsEnabled = optBoolean("summaryUpcomingBillsEnabled", true),
            summaryReviewCountsEnabled = optBoolean("summaryReviewCountsEnabled", true)
        )
    }

    private fun JSONArray?.orEmpty(): JSONArray = this ?: JSONArray()

    companion object {
        private val MAGIC = "TRACKER-ENC-1\n".toByteArray(Charsets.US_ASCII)
        private const val MIN_PASSWORD_LENGTH = 8
        private const val SALT_BYTES = 16
        private const val NONCE_BYTES = 12
        private const val PBKDF2_ITERATIONS = 210_000
        private const val MAX_BACKUP_BYTES = 100 * 1024 * 1024
    }
}
