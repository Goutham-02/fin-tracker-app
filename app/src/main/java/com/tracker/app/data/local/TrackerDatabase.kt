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
        AccountTagEntity::class
    ],
    version = 1,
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
    }
}
