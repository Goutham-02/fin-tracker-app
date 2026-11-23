package com.tracker.app.domain.categorizer

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.tracker.app.data.local.SeedData
import com.tracker.app.data.local.TrackerDatabase
import com.tracker.app.data.local.dao.MerchantCategoryHistory
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.RuleEntity
import com.tracker.app.data.local.entity.TransactionType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutoCategorizerTest {

    private lateinit var db: TrackerDatabase
    private lateinit var categorizer: AutoCategorizer
    private lateinit var categories: List<CategoryEntity>

    @Before
    fun setup() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        db.categoryDao().insertAll(SeedData.defaultCategories)
        categories = db.categoryDao().getAllOnce()
        categorizer = AutoCategorizer(db.ruleDao(), db.categoryDao(), db.transactionDao())
    }

    @After
    fun teardown() {
        db.close()
    }

    private fun catId(name: String): Long =
        categories.first { it.name == name }.id

    @Test
    fun layer1LearnedRuleAlwaysOverridesBuiltInDictionary() = runTest {
        val groceriesId = catId(SeedData.CATEGORY_GROCERIES)
        // User overrides Swiggy -> Groceries (e.g. Swiggy Instamart user preference)
        categorizer.learnRule("SWIGGY*BLR 8827", groceriesId)

        val result = categorizer.categorize("Swiggy", TransactionType.EXPENSE)
        assertThat(result.matchedLayer).isEqualTo(1)
        assertThat(result.categoryId).isEqualTo(groceriesId)
        assertThat(result.confidence).isEqualTo(1.0f)
    }

    @Test
    fun layer2MatchesBuiltInIndianMerchants() = runTest {
        val food = categorizer.categorize("SWIGGY*BLR 8827", TransactionType.EXPENSE)
        assertThat(food.matchedLayer).isEqualTo(2)
        assertThat(food.categoryId).isEqualTo(catId(SeedData.CATEGORY_FOOD))

        val transport = categorizer.categorize("UPI/RAPIDO/8811@ybl", TransactionType.EXPENSE)
        assertThat(transport.matchedLayer).isEqualTo(2)
        assertThat(transport.categoryId).isEqualTo(catId(SeedData.CATEGORY_TRANSPORT))

        val utilities = categorizer.categorize("BESCOM Electricity", TransactionType.EXPENSE)
        assertThat(utilities.matchedLayer).isEqualTo(2)
        assertThat(utilities.categoryId).isEqualTo(catId(SeedData.CATEGORY_BILLS))

        val health = categorizer.categorize("Apollo Pharmacy", TransactionType.EXPENSE)
        assertThat(health.matchedLayer).isEqualTo(2)
        assertThat(health.categoryId).isEqualTo(catId(SeedData.CATEGORY_HEALTH))
    }

    @Test
    fun layer3FuzzyMatchesPastEntriesAtOrAbove0Point8() {
        val foodCatId = catId(SeedData.CATEGORY_FOOD)
        val history = listOf(
            MerchantCategoryHistory("Nagarjuna Chimneys", foodCatId)
        )
        val result = categorizer.categorizeInMemory(
            merchantOrNote = "Nagarjuna Chimney",
            type = TransactionType.EXPENSE,
            categories = categories,
            rules = emptyList<RuleEntity>(),
            history = history
        )
        assertThat(result.matchedLayer).isEqualTo(3)
        assertThat(result.categoryId).isEqualTo(foodCatId)
        assertThat(result.confidence).isEqualTo(0.70f)

        val unrelated = categorizer.categorizeInMemory(
            merchantOrNote = "Completely Different Vendor",
            type = TransactionType.EXPENSE,
            categories = categories,
            rules = emptyList<RuleEntity>(),
            history = history
        )
        assertThat(unrelated.matchedLayer).isEqualTo(4)
        assertThat(unrelated.categoryId).isNull()
    }

    @Test
    fun layer4ReturnsUncategorizedForUnknownMerchants() = runTest {
        val result = categorizer.categorize("Ramesh Enterprises", TransactionType.EXPENSE)
        assertThat(result.matchedLayer).isEqualTo(4)
        assertThat(result.categoryId).isNull()
        assertThat(result.confidence).isEqualTo(0f)
    }
}
