package com.tracker.app.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrackerDatabaseMigrationTest {
    @Test
    fun migrationAddsSplitSchemaAndKeepsExistingTransactions() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "tracker-migration-test.db"
        context.deleteDatabase(name)
        val oldDatabase = VersionOneDatabase(context, name)
        oldDatabase.writableDatabase.execSQL(
            """INSERT INTO categories(id, name, icon, colorHex, isDefault, isExcludedFromTotals)
                VALUES(1, 'Food', 'food', 0, 1, 0)"""
        )
        oldDatabase.writableDatabase.execSQL(
            """INSERT INTO transactions(
                id, amountPaise, type, note, merchant, categoryId, timestamp, source,
                confidence, accountLast4, refNo, linkedTransactionId, rawSmsBody, isIgnoredFromReview
            ) VALUES(7, 12345, 'EXPENSE', 'lunch', 'Cafe', 1, 1000, 'MANUAL', 1.0, NULL, NULL, NULL, NULL, 0)"""
        )
        oldDatabase.close()

        val migrated = Room.databaseBuilder(context, TrackerDatabase::class.java, name)
            .addMigrations(TrackerDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        try {
            val transaction = migrated.transactionDao().getById(7L)
            assertThat(transaction?.merchant).isEqualTo("Cafe")
            assertThat(transaction?.amountPaise).isEqualTo(12_345L)
            assertThat(transaction?.mySharePaise).isNull()
            assertThat(migrated.transactionDao().getAllSplitsOnce()).isEmpty()
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    private class VersionOneDatabase(context: Context, name: String) :
        SQLiteOpenHelper(context, name, null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE categories (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL, icon TEXT NOT NULL, colorHex INTEGER NOT NULL,
                    isDefault INTEGER NOT NULL, isExcludedFromTotals INTEGER NOT NULL
                )"""
            )
            db.execSQL(
                """CREATE TABLE transactions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    amountPaise INTEGER NOT NULL, type TEXT NOT NULL, note TEXT NOT NULL,
                    merchant TEXT NOT NULL, categoryId INTEGER, timestamp INTEGER NOT NULL,
                    source TEXT NOT NULL, confidence REAL NOT NULL, accountLast4 TEXT,
                    refNo TEXT, linkedTransactionId INTEGER, rawSmsBody TEXT,
                    isIgnoredFromReview INTEGER NOT NULL,
                    FOREIGN KEY(categoryId) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE SET NULL
                )"""
            )
            db.execSQL("CREATE INDEX index_transactions_timestamp ON transactions(timestamp)")
            db.execSQL("CREATE INDEX index_transactions_categoryId ON transactions(categoryId)")
            db.execSQL("CREATE INDEX index_transactions_refNo ON transactions(refNo)")
            db.execSQL(
                """CREATE TABLE rules (
                    keyword TEXT NOT NULL PRIMARY KEY, categoryId INTEGER NOT NULL,
                    hitCount INTEGER NOT NULL, updatedAt INTEGER NOT NULL,
                    FOREIGN KEY(categoryId) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE CASCADE
                )"""
            )
            db.execSQL("CREATE INDEX index_rules_categoryId ON rules(categoryId)")
            db.execSQL(
                """CREATE TABLE budgets (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, month TEXT NOT NULL,
                    categoryId INTEGER, limitPaise INTEGER NOT NULL,
                    FOREIGN KEY(categoryId) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE CASCADE
                )"""
            )
            db.execSQL("CREATE UNIQUE INDEX index_budgets_month_categoryId ON budgets(month, categoryId)")
            db.execSQL("CREATE INDEX index_budgets_categoryId ON budgets(categoryId)")
            db.execSQL(
                """CREATE TABLE pending_parses (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    sender TEXT NOT NULL, body TEXT NOT NULL, receivedAt INTEGER NOT NULL
                )"""
            )
            db.execSQL("CREATE TABLE account_tags (last4 TEXT NOT NULL PRIMARY KEY, label TEXT NOT NULL)")
            db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            db.execSQL(
                "INSERT INTO room_master_table(id, identity_hash) VALUES(42, '385c3cb6667d69966592d864f83c3f70')"
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }
}
