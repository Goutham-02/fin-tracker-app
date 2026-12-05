package com.tracker.app.data.backup

import androidx.room.withTransaction
import com.tracker.app.data.local.TrackerDatabase
import com.tracker.app.data.local.entity.AccountTagEntity
import com.tracker.app.data.local.entity.BudgetEntity
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.RuleEntity
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.local.entity.TransactionType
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

data class RestoreSummary(
    val categoriesCount: Int,
    val transactionsCount: Int,
    val rulesCount: Int,
    val budgetsCount: Int
)

class BackupExportManager(
    private val database: TrackerDatabase
) {
    private val csvDateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)

    suspend fun exportCsv(outputStream: OutputStream): Int = withContext(Dispatchers.IO) {
        val transactions = database.transactionDao().getAllOnce()
        val categories = database.categoryDao().getAllOnce().associateBy { it.id }

        outputStream.bufferedWriter().use { writer ->
            writer.write("id,date,type,merchant,note,category,amount_inr,source,account_last4,ref_no\n")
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
                        put("isIgnoredFromReview", t.isIgnoredFromReview)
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

            for (i in 0 until transactionsJson.length()) {
                val obj = transactionsJson.getJSONObject(i)
                val oldCatId = if (obj.isNull("categoryId")) null else obj.getLong("categoryId")
                val mappedCatId = oldCatId?.let { oldIdToNewId[it] }
                database.transactionDao().insert(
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
                        linkedTransactionId = null,
                        isIgnoredFromReview = obj.optBoolean("isIgnoredFromReview", false)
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

        RestoreSummary(
            categoriesCount = categoriesJson.length(),
            transactionsCount = transactionsJson.length(),
            rulesCount = rulesJson.length(),
            budgetsCount = budgetsJson.length()
        )
    }

    private fun csvEscape(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n')
        if (!needsQuotes) return value
        return "\"${value.replace("\"", "\"\"")}\""
    }
}
