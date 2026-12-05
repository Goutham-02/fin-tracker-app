package com.tracker.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.tracker.app.data.local.dao.AccountTagDao
import com.tracker.app.data.local.dao.BudgetDao
import com.tracker.app.data.local.dao.CategoryDao
import com.tracker.app.data.local.dao.PendingParseDao
import com.tracker.app.data.local.dao.RuleDao
import com.tracker.app.data.local.dao.TransactionDao
import com.tracker.app.data.local.entity.AccountTagEntity
import com.tracker.app.data.local.entity.BudgetEntity
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.PendingParseEntity
import com.tracker.app.data.local.entity.RuleEntity
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSplitEntity
import com.tracker.app.data.local.entity.ReimbursementEntity
import com.tracker.app.data.local.entity.ReimbursementPaymentEntity
import com.tracker.app.data.local.entity.DuplicateDecisionEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Database(
    entities = [
        TransactionEntity::class,
        CategoryEntity::class,
        RuleEntity::class,
        BudgetEntity::class,
        PendingParseEntity::class,
        AccountTagEntity::class,
        TransactionSplitEntity::class,
        ReimbursementEntity::class,
        ReimbursementPaymentEntity::class,
        DuplicateDecisionEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class TrackerDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun categoryDao(): CategoryDao
    abstract fun ruleDao(): RuleDao
    abstract fun budgetDao(): BudgetDao
    abstract fun pendingParseDao(): PendingParseDao
    abstract fun accountTagDao(): AccountTagDao

    companion object {
        @Volatile
        private var instance: TrackerDatabase? = null

        fun getInstance(context: Context): TrackerDatabase {
            return instance ?: synchronized(this) {
                instance ?: buildDatabase(context.applicationContext).also { instance = it }
            }
        }

        private fun buildDatabase(context: Context): TrackerDatabase {
            return Room.databaseBuilder(
                context,
                TrackerDatabase::class.java,
                "tracker.db"
            )
                .addMigrations(MIGRATION_1_2)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                            instance?.let { database ->
                                if (database.categoryDao().count() == 0) {
                                    database.categoryDao().insertAll(SeedData.defaultCategories)
                                }
                            }
                        }
                    }
                })
                .build()
        }

        internal val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN mySharePaise INTEGER")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS transaction_splits (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        transactionId INTEGER NOT NULL,
                        categoryId INTEGER,
                        amountPaise INTEGER NOT NULL,
                        mySharePaise INTEGER NOT NULL,
                        FOREIGN KEY(transactionId) REFERENCES transactions(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(categoryId) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )""".trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_splits_transactionId ON transaction_splits(transactionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_splits_categoryId ON transaction_splits(categoryId)")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS reimbursements (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        transactionId INTEGER NOT NULL,
                        person TEXT NOT NULL,
                        amountOwedPaise INTEGER NOT NULL,
                        FOREIGN KEY(transactionId) REFERENCES transactions(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_reimbursements_transactionId ON reimbursements(transactionId)")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS reimbursement_payments (
                        reimbursementId INTEGER NOT NULL,
                        paymentTransactionId INTEGER NOT NULL,
                        PRIMARY KEY(reimbursementId, paymentTransactionId),
                        FOREIGN KEY(reimbursementId) REFERENCES reimbursements(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(paymentTransactionId) REFERENCES transactions(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_reimbursement_payments_paymentTransactionId ON reimbursement_payments(paymentTransactionId)")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS duplicate_decisions (
                        firstTransactionId INTEGER NOT NULL,
                        secondTransactionId INTEGER NOT NULL,
                        decision TEXT NOT NULL,
                        decidedAt INTEGER NOT NULL,
                        PRIMARY KEY(firstTransactionId, secondTransactionId),
                        FOREIGN KEY(firstTransactionId) REFERENCES transactions(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(secondTransactionId) REFERENCES transactions(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )""".trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_duplicate_decisions_secondTransactionId ON duplicate_decisions(secondTransactionId)")
            }
        }
    }
}
