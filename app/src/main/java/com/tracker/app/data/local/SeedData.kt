package com.tracker.app.data.local

import com.tracker.app.data.local.entity.CategoryEntity

object SeedData {
    const val CATEGORY_FOOD = "Food & Dining"
    const val CATEGORY_GROCERIES = "Groceries"
    const val CATEGORY_TRANSPORT = "Transport"
    const val CATEGORY_SHOPPING = "Shopping"
    const val CATEGORY_BILLS = "Bills & Utilities"
    const val CATEGORY_RENT = "Rent"
    const val CATEGORY_ENTERTAINMENT = "Entertainment"
    const val CATEGORY_SUBSCRIPTIONS = "Subscriptions"
    const val CATEGORY_HEALTH = "Health"
    const val CATEGORY_TRAVEL = "Travel"
    const val CATEGORY_EDUCATION = "Education"
    const val CATEGORY_OTHER = "Other"
    const val CATEGORY_INCOME = "Income"
    const val CATEGORY_TRANSFERS = "Transfers"

    val defaultCategories: List<CategoryEntity> = listOf(
        CategoryEntity(
            name = CATEGORY_FOOD,
            icon = "restaurant",
            colorHex = 0xFFE57373,
            isDefault = true,
            isExcludedFromTotals = false
        ),
        CategoryEntity(
            name = CATEGORY_GROCERIES,
            icon = "shopping_basket",
            colorHex = 0xFF81C784,
            isDefault = true,
            isExcludedFromTotals = false
        ),
        CategoryEntity(
            name = CATEGORY_TRANSPORT,
            icon = "directions_car",
            colorHex = 0xFF64B5F6,
            isDefault = true,
            isExcludedFromTotals = false
        ),
        CategoryEntity(
            name = CATEGORY_SHOPPING,
            icon = "shopping_bag",
            colorHex = 0xFFBA68C8,
            isDefault = true,
            isExcludedFromTotals = false
        ),
        CategoryEntity(
            name = CATEGORY_BILLS,
            icon = "bolt",
            colorHex = 0xFFFFB74D,
            isDefault = true,
            isExcludedFromTotals = false
        ),
        CategoryEntity(
            name = CATEGORY_RENT,
            icon = "home",
            colorHex = 0xFF4DB6AC,
            isDefault = true,
            isExcludedFromTotals = false
        ),
        CategoryEntity(
            name = CATEGORY_ENTERTAINMENT,
            icon = "movie",
            colorHex = 0xFFF06292,
            isDefault = true,
            isExcludedFromTotals = false
        ),
        CategoryEntity(
            name = CATEGORY_SUBSCRIPTIONS,
            icon = "autorenew",
            colorHex = 0xFF7986CB,
            isDefault = true,
            isExcludedFromTotals = false
        ),
        CategoryEntity(
            name = CATEGORY_HEALTH,
            icon = "medical_services",
            colorHex = 0xFFEF5350,
            isDefault = true,
            isExcludedFromTotals = false
        ),
        CategoryEntity(
            name = CATEGORY_TRAVEL,
            icon = "flight",
            colorHex = 0xFF4DD0E1,
            isDefault = true,
            isExcludedFromTotals = false
        ),
        CategoryEntity(
            name = CATEGORY_EDUCATION,
            icon = "school",
            colorHex = 0xFFFFD54F,
            isDefault = true,
            isExcludedFromTotals = false
        ),
        CategoryEntity(
            name = CATEGORY_OTHER,
            icon = "category",
            colorHex = 0xFF90A4AE,
            isDefault = true,
            isExcludedFromTotals = false
        ),
        CategoryEntity(
            name = CATEGORY_INCOME,
            icon = "payments",
            colorHex = 0xFF81C995,
            isDefault = true,
            isExcludedFromTotals = false
        ),
        CategoryEntity(
            name = CATEGORY_TRANSFERS,
            icon = "swap_horiz",
            colorHex = 0xFF78909C,
            isDefault = true,
            isExcludedFromTotals = true
        )
    )
}
