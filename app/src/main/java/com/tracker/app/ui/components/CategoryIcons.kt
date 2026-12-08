package com.tracker.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight bundled Material Symbols Rounded icons as ImageVectors
 * so we never need to include the heavy material-icons-extended artifact.
 */
object CategoryIcons {

    val allCategoryIconKeys: List<String> = listOf(
        "restaurant",
        "shopping_basket",
        "directions_car",
        "shopping_bag",
        "bolt",
        "home",
        "movie",
        "autorenew",
        "medical_services",
        "flight",
        "school",
        "category",
        "payments",
        "swap_horiz"
    )

    fun forKey(key: String?): ImageVector = when (key) {
        "restaurant" -> Restaurant
        "shopping_basket" -> ShoppingBasket
        "directions_car" -> DirectionsCar
        "shopping_bag" -> ShoppingBag
        "bolt" -> Bolt
        "home" -> Home
        "movie" -> Movie
        "autorenew" -> Autorenew
        "medical_services" -> MedicalServices
        "flight" -> Flight
        "school" -> School
        "payments" -> Payments
        "swap_horiz" -> SwapHoriz
        else -> Category
    }

    val Add: ImageVector by lazy {
        icon("Add") {
            moveTo(11f, 13f); hLineTo(5f); vLineToRelative(-2f); hLineToRelative(6f); vLineTo(5f)
            hLineToRelative(2f); vLineToRelative(6f); hLineToRelative(6f); vLineToRelative(2f)
            hLineToRelative(-6f); vLineToRelative(6f); hLineToRelative(-2f); close()
        }
    }

    val Home: ImageVector by lazy {
        icon("Home") {
            moveTo(4f, 21f); vLineTo(9f); lineTo(12f, 3f); lineTo(20f, 9f); vLineTo(21f)
            hLineTo(14f); vLineTo(14f); hLineTo(10f); vLineTo(21f); close()
        }
    }

    val ReceiptLong: ImageVector by lazy {
        icon("ReceiptLong") {
            moveTo(19.5f, 3.5f); lineTo(18f, 2f); lineTo(16.5f, 3.5f); lineTo(15f, 2f)
            lineTo(13.5f, 3.5f); lineTo(12f, 2f); lineTo(10.5f, 3.5f); lineTo(9f, 2f)
            lineTo(7.5f, 3.5f); lineTo(6f, 2f); vLineTo(16f); hLineTo(3f); vLineTo(19f)
            curveTo(3f, 20.66f, 4.34f, 22f, 6f, 22f); hLineTo(18f)
            curveTo(19.66f, 22f, 21f, 20.66f, 21f, 19f); vLineTo(2f); close()
            moveTo(19f, 19f); curveTo(19f, 19.55f, 18.55f, 20f, 18f, 20f)
            curveTo(17.45f, 20f, 17f, 19.55f, 17f, 19f); vLineTo(16f); hLineTo(8f); vLineTo(5f)
            hLineTo(19f); close()
            moveTo(9f, 7f); hLineTo(17f); vLineTo(9f); hLineTo(9f); close()
            moveTo(9f, 10f); hLineTo(17f); vLineTo(12f); hLineTo(9f); close()
        }
    }

    val Insights: ImageVector by lazy {
        icon("Insights") {
            moveTo(4f, 20f); vLineTo(14f); hLineTo(7f); vLineTo(20f); close()
            moveTo(10.5f, 20f); vLineTo(9f); hLineTo(13.5f); vLineTo(20f); close()
            moveTo(17f, 20f); vLineTo(4f); hLineTo(20f); vLineTo(20f); close()
        }
    }

    val Settings: ImageVector by lazy {
        icon("Settings") {
            moveTo(19.14f, 12.94f); curveTo(19.18f, 12.64f, 19.2f, 12.33f, 19.2f, 12f)
            curveTo(19.2f, 11.68f, 19.18f, 11.36f, 19.13f, 11.06f); lineTo(21.16f, 9.48f)
            curveTo(21.34f, 9.34f, 21.39f, 9.07f, 21.28f, 8.87f); lineTo(19.36f, 5.55f)
            curveTo(19.24f, 5.33f, 18.99f, 5.26f, 18.77f, 5.33f); lineTo(16.38f, 6.29f)
            curveTo(15.88f, 5.91f, 15.35f, 5.59f, 14.76f, 5.35f); lineTo(14.4f, 2.81f)
            curveTo(14.36f, 2.57f, 14.16f, 2.4f, 13.92f, 2.4f); hLineTo(10.08f)
            curveTo(9.84f, 2.4f, 9.65f, 2.57f, 9.61f, 2.81f); lineTo(9.25f, 5.35f)
            curveTo(8.66f, 5.59f, 8.12f, 5.92f, 7.63f, 6.29f); lineTo(5.24f, 5.33f)
            curveTo(5.02f, 5.25f, 4.77f, 5.33f, 4.65f, 5.55f); lineTo(2.74f, 8.87f)
            curveTo(2.62f, 9.08f, 2.66f, 9.34f, 2.86f, 9.48f); lineTo(4.89f, 11.06f)
            curveTo(4.84f, 11.36f, 4.8f, 11.69f, 4.8f, 12f); curveTo(4.8f, 12.31f, 4.82f, 12.64f, 4.87f, 12.94f)
            lineTo(2.84f, 14.52f); curveTo(2.66f, 14.66f, 2.61f, 14.93f, 2.72f, 15.13f)
            lineTo(4.64f, 18.45f); curveTo(4.76f, 18.67f, 5.01f, 18.74f, 5.23f, 18.67f)
            lineTo(7.62f, 17.71f); curveTo(8.12f, 18.09f, 8.65f, 18.41f, 9.24f, 18.65f)
            lineTo(9.6f, 21.19f); curveTo(9.65f, 21.43f, 9.84f, 21.6f, 10.08f, 21.6f)
            hLineTo(13.92f); curveTo(14.16f, 21.6f, 14.36f, 21.43f, 14.39f, 21.19f)
            lineTo(14.75f, 18.65f); curveTo(15.34f, 18.41f, 15.88f, 18.09f, 16.37f, 17.71f)
            lineTo(18.76f, 18.67f); curveTo(18.98f, 18.75f, 19.23f, 18.67f, 19.35f, 18.45f)
            lineTo(21.27f, 15.13f); curveTo(21.39f, 14.91f, 21.34f, 14.66f, 21.15f, 14.52f); close()
            moveTo(12f, 15.6f); curveTo(10.02f, 15.6f, 8.4f, 13.98f, 8.4f, 12f)
            curveTo(8.4f, 10.02f, 10.02f, 8.4f, 12f, 8.4f); curveTo(13.98f, 8.4f, 15.6f, 10.02f, 15.6f, 12f)
            curveTo(15.6f, 13.98f, 13.98f, 15.6f, 12f, 15.6f); close()
        }
    }

    val Restaurant: ImageVector by lazy {
        icon("Restaurant") {
            moveTo(11f, 9f); hLineTo(9f); vLineTo(2f); hLineTo(7f); vLineTo(9f); hLineTo(5f); vLineTo(2f); hLineTo(3f)
            vLineTo(9f); curveTo(3f, 11.12f, 4.66f, 12.84f, 6.75f, 12.97f); vLineTo(22f); hLineTo(9.25f)
            vLineTo(12.97f); curveTo(11.34f, 12.84f, 13f, 11.12f, 13f, 9f); vLineTo(2f); hLineTo(11f); close()
            moveTo(16f, 6f); vLineTo(14f); hLineTo(18.5f); vLineTo(22f); hLineTo(21f); vLineTo(2f)
            curveTo(18.24f, 2f, 16f, 4.24f, 16f, 6f); close()
        }
    }

    val ShoppingBasket: ImageVector by lazy {
        icon("ShoppingBasket") {
            moveTo(17.21f, 9f); lineTo(12.83f, 2.44f); curveTo(12.64f, 2.16f, 12.32f, 2.02f, 12f, 2.02f)
            curveTo(11.68f, 2.02f, 11.36f, 2.16f, 11.17f, 2.45f); lineTo(6.79f, 9f); hLineTo(2f)
            curveTo(1.45f, 9f, 1f, 9.45f, 1f, 10f); curveTo(1f, 10.09f, 1.01f, 10.18f, 1.04f, 10.27f)
            lineTo(3.58f, 19.54f); curveTo(3.81f, 20.38f, 4.58f, 21f, 5.5f, 21f); hLineTo(18.5f)
            curveTo(19.42f, 21f, 20.19f, 20.38f, 20.43f, 19.54f); lineTo(22.97f, 10.27f)
            lineTo(23f, 10f); curveTo(23f, 9.45f, 22.55f, 9f, 22f, 9f); close()
            moveTo(9f, 9f); lineTo(12f, 4.6f); lineTo(15f, 9f); close()
            moveTo(12f, 17f); curveTo(10.9f, 17f, 10f, 16.1f, 10f, 15f)
            curveTo(10f, 13.9f, 10.9f, 13f, 12f, 13f); curveTo(13.1f, 13f, 14f, 13.9f, 14f, 15f)
            curveTo(14f, 16.1f, 13.1f, 17f, 12f, 17f); close()
        }
    }

    val DirectionsCar: ImageVector by lazy {
        icon("DirectionsCar") {
            moveTo(18.92f, 6.01f); curveTo(18.72f, 5.42f, 18.16f, 5f, 17.5f, 5f); hLineTo(6.5f)
            curveTo(5.84f, 5f, 5.29f, 5.42f, 5.08f, 6.01f); lineTo(3f, 12f); vLineTo(20f)
            curveTo(3f, 20.55f, 3.45f, 21f, 4f, 21f); hLineTo(5f); curveTo(5.55f, 21f, 6f, 20.55f, 6f, 20f)
            vLineTo(19f); hLineTo(18f); vLineTo(20f); curveTo(18f, 20.55f, 18.45f, 21f, 19f, 21f)
            hLineTo(20f); curveTo(20.55f, 21f, 21f, 20.55f, 21f, 20f); vLineTo(12f); close()
            moveTo(6.5f, 16f); curveTo(5.67f, 16f, 5f, 15.33f, 5f, 14.5f); curveTo(5f, 13.67f, 5.67f, 13f, 6.5f, 13f)
            curveTo(7.33f, 13f, 8f, 13.67f, 8f, 14.5f); curveTo(8f, 15.33f, 7.33f, 16f, 6.5f, 16f); close()
            moveTo(17.5f, 16f); curveTo(16.67f, 16f, 16f, 15.33f, 16f, 14.5f); curveTo(16f, 13.67f, 16.67f, 13f, 17.5f, 13f)
            curveTo(18.33f, 13f, 19f, 13.67f, 19f, 14.5f); curveTo(19f, 15.33f, 18.33f, 16f, 17.5f, 16f); close()
            moveTo(5f, 11f); lineTo(6.5f, 6.5f); hLineTo(17.5f); lineTo(19f, 11f); close()
        }
    }

    val ShoppingBag: ImageVector by lazy {
        icon("ShoppingBag") {
            moveTo(18f, 6f); hLineTo(16f); curveTo(16f, 3.79f, 14.21f, 2f, 12f, 2f)
            curveTo(9.79f, 2f, 8f, 3.79f, 8f, 6f); hLineTo(6f); curveTo(4.9f, 6f, 4f, 6.9f, 4f, 8f)
            vLineTo(20f); curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f); hLineTo(18f)
            curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f); vLineTo(8f); curveTo(20f, 6.9f, 19.1f, 6f, 18f, 6f); close()
            moveTo(12f, 4f); curveTo(13.1f, 4f, 14f, 4.9f, 14f, 6f); hLineTo(10f)
            curveTo(10f, 4.9f, 10.9f, 4f, 12f, 4f); close()
        }
    }

    val Bolt: ImageVector by lazy {
        icon("Bolt") {
            moveTo(11f, 21f); hLineTo(10f); lineTo(11f, 14f); hLineTo(7.5f)
            curveTo(6.62f, 14f, 6.17f, 12.93f, 6.79f, 12.3f); lineTo(13f, 3f); hLineTo(14f)
            lineTo(13f, 10f); hLineTo(16.5f); curveTo(17.38f, 10f, 17.83f, 11.07f, 17.21f, 11.7f); close()
        }
    }

    val Movie: ImageVector by lazy {
        icon("Movie") {
            moveTo(18f, 4f); lineTo(20f, 8f); hLineTo(17f); lineTo(15f, 4f); hLineTo(13f)
            lineTo(15f, 8f); hLineTo(12f); lineTo(10f, 4f); hLineTo(8f); lineTo(10f, 8f)
            hLineTo(7f); lineTo(5f, 4f); hLineTo(4f); curveTo(2.9f, 4f, 2.01f, 4.9f, 2.01f, 6f)
            lineTo(2f, 18f); curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f); hLineTo(20f)
            curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f); vLineTo(4f); close()
        }
    }

    val Autorenew: ImageVector by lazy {
        icon("Autorenew") {
            moveTo(12f, 6f); vLineTo(9f); lineTo(16f, 5f); lineTo(12f, 1f); vLineTo(4f)
            curveTo(7.58f, 4f, 4f, 7.58f, 4f, 12f); curveTo(4f, 13.57f, 4.46f, 15.03f, 5.24f, 16.26f)
            lineTo(6.7f, 14.8f); curveTo(6.25f, 13.97f, 6f, 13.01f, 6f, 12f)
            curveTo(6f, 8.69f, 8.69f, 6f, 12f, 6f); close()
            moveTo(18.76f, 7.74f); lineTo(17.3f, 9.2f); curveTo(17.74f, 10.04f, 18f, 10.99f, 18f, 12f)
            curveTo(18f, 15.31f, 15.31f, 18f, 12f, 18f); vLineTo(15f); lineTo(8f, 19f)
            lineTo(12f, 23f); vLineTo(20f); curveTo(16.42f, 20f, 20f, 16.42f, 20f, 12f)
            curveTo(20f, 10.43f, 19.54f, 8.97f, 18.76f, 7.74f); close()
        }
    }

    val MedicalServices: ImageVector by lazy {
        icon("MedicalServices") {
            moveTo(20f, 6f); hLineTo(16f); vLineTo(4f); curveTo(16f, 2.9f, 15.1f, 2f, 14f, 2f)
            hLineTo(10f); curveTo(8.9f, 2f, 8f, 2.9f, 8f, 4f); vLineTo(6f); hLineTo(4f)
            curveTo(2.9f, 6f, 2f, 6.9f, 2f, 8f); vLineTo(20f); curveTo(2f, 21.1f, 2.9f, 22f, 4f, 22f)
            hLineTo(20f); curveTo(21.1f, 22f, 22f, 21.1f, 22f, 20f); vLineTo(8f)
            curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f); close()
            moveTo(10f, 4f); hLineTo(14f); vLineTo(6f); hLineTo(10f); close()
            moveTo(16f, 15f); hLineTo(13f); vLineTo(18f); hLineTo(11f); vLineTo(15f); hLineTo(8f)
            vLineTo(13f); hLineTo(11f); vLineTo(10f); hLineTo(13f); vLineTo(13f); hLineTo(16f); close()
        }
    }

    val Flight: ImageVector by lazy {
        icon("Flight") {
            moveTo(21f, 16f); vLineTo(14f); lineTo(13f, 9f); vLineTo(3.5f)
            curveTo(13f, 2.67f, 12.33f, 2f, 11.5f, 2f); curveTo(10.67f, 2f, 10f, 2.67f, 10f, 3.5f)
            vLineTo(9f); lineTo(2f, 14f); vLineTo(16f); lineTo(10f, 13.5f); vLineTo(19f)
            lineTo(8f, 20.5f); vLineTo(22f); lineTo(11.5f, 21f); lineTo(15f, 22f)
            vLineTo(20.5f); lineTo(13f, 19f); vLineTo(13.5f); close()
        }
    }

    val School: ImageVector by lazy {
        icon("School") {
            moveTo(5f, 13.18f); vLineTo(17.18f); lineTo(12f, 21f); lineTo(19f, 17.18f)
            vLineTo(13.18f); lineTo(12f, 17f); close()
            moveTo(12f, 3f); lineTo(1f, 9f); lineTo(12f, 15f); lineTo(21f, 10.09f)
            vLineTo(17f); hLineTo(23f); vLineTo(9f); close()
        }
    }

    val Category: ImageVector by lazy {
        icon("Category") {
            moveTo(12f, 2f); lineTo(6.5f, 11f); hLineTo(17.5f); close()
            moveTo(17.5f, 22f); curveTo(19.99f, 22f, 22f, 19.99f, 22f, 17.5f)
            curveTo(22f, 15.01f, 19.99f, 13f, 17.5f, 13f); curveTo(15.01f, 13f, 13f, 15.01f, 13f, 17.5f)
            curveTo(13f, 19.99f, 15.01f, 22f, 17.5f, 22f); close()
            moveTo(3f, 13.5f); hLineTo(11f); vLineTo(21.5f); hLineTo(3f); close()
        }
    }

    val Payments: ImageVector by lazy {
        icon("Payments") {
            moveTo(19f, 14f); vLineTo(6f); curveTo(19f, 4.9f, 18.1f, 4f, 17f, 4f); hLineTo(3f)
            curveTo(1.9f, 4f, 1f, 4.9f, 1f, 6f); vLineTo(14f); curveTo(1f, 15.1f, 1.9f, 16f, 3f, 16f)
            hLineTo(17f); curveTo(18.1f, 16f, 19f, 15.1f, 19f, 14f); close()
            moveTo(10f, 13f); curveTo(8.34f, 13f, 7f, 11.66f, 7f, 10f)
            curveTo(7f, 8.34f, 8.34f, 7f, 10f, 7f); curveTo(11.66f, 7f, 13f, 8.34f, 13f, 10f)
            curveTo(13f, 11.66f, 11.66f, 13f, 10f, 13f); close()
            moveTo(23f, 7f); vLineTo(18f); curveTo(23f, 19.1f, 22.1f, 20f, 21f, 20f)
            hLineTo(4f); vLineTo(18f); hLineTo(21f); vLineTo(7f); close()
        }
    }

    val SwapHoriz: ImageVector by lazy {
        icon("SwapHoriz") {
            moveTo(6.99f, 11f); lineTo(3f, 15f); lineTo(6.99f, 19f); vLineTo(16f)
            hLineTo(14f); vLineTo(14f); hLineTo(6.99f); close()
            moveTo(21f, 9f); lineTo(17.01f, 5f); vLineTo(8f); hLineTo(10f)
            vLineTo(10f); hLineTo(17.01f); vLineTo(13f); close()
        }
    }

    val Search: ImageVector by lazy {
        icon("Search") {
            moveTo(15.5f, 14f); hLineTo(14.71f); lineTo(14.43f, 13.73f)
            curveTo(15.41f, 12.59f, 16f, 11.11f, 16f, 9.5f); curveTo(16f, 5.91f, 13.09f, 3f, 9.5f, 3f)
            curveTo(5.91f, 3f, 3f, 5.91f, 3f, 9.5f); curveTo(3f, 13.09f, 5.91f, 16f, 9.5f, 16f)
            curveTo(11.11f, 16f, 12.59f, 15.41f, 13.73f, 14.43f); lineTo(14f, 14.71f); vLineTo(15.5f)
            lineTo(19f, 20.49f); lineTo(20.49f, 19f); close()
            moveTo(9.5f, 14f); curveTo(7.01f, 14f, 5f, 11.99f, 5f, 9.5f)
            curveTo(5f, 7.01f, 7.01f, 5f, 9.5f, 5f); curveTo(11.99f, 5f, 14f, 7.01f, 14f, 9.5f)
            curveTo(14f, 11.99f, 11.99f, 14f, 9.5f, 14f); close()
        }
    }

    val Backspace: ImageVector by lazy {
        icon("Backspace") {
            moveTo(22f, 3f); hLineTo(7f); curveTo(6.31f, 3f, 5.77f, 3.35f, 5.41f, 3.88f)
            lineTo(0f, 12f); lineTo(5.41f, 20.11f); curveTo(5.77f, 20.64f, 6.31f, 21f, 7f, 21f)
            hLineTo(22f); curveTo(23.1f, 21f, 24f, 20.1f, 24f, 19f); vLineTo(5f)
            curveTo(24f, 3.9f, 23.1f, 3f, 22f, 3f); close()
            moveTo(19f, 15.59f); lineTo(17.59f, 17f); lineTo(14f, 13.41f); lineTo(10.41f, 17f)
            lineTo(9f, 15.59f); lineTo(12.59f, 12f); lineTo(9f, 8.41f); lineTo(10.41f, 7f)
            lineTo(14f, 10.59f); lineTo(17.59f, 7f); lineTo(19f, 8.41f); lineTo(15.41f, 12f); close()
        }
    }

    val Check: ImageVector by lazy {
        icon("Check") {
            moveTo(9f, 16.17f); lineTo(4.83f, 12f); lineTo(3.41f, 13.41f)
            lineTo(9f, 19f); lineTo(21f, 7f); lineTo(19.59f, 5.59f); close()
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            moveTo(19f, 6.41f); lineTo(17.59f, 5f); lineTo(12f, 10.59f); lineTo(6.41f, 5f)
            lineTo(5f, 6.41f); lineTo(10.59f, 12f); lineTo(5f, 17.59f); lineTo(6.41f, 19f)
            lineTo(12f, 13.41f); lineTo(17.59f, 19f); lineTo(19f, 17.59f); lineTo(13.41f, 12f); close()
        }
    }

    val ChevronDown: ImageVector by lazy {
        icon("ChevronDown") {
            moveTo(7.41f, 8.59f); lineTo(12f, 13.17f); lineTo(16.59f, 8.59f)
            lineTo(18f, 10f); lineTo(12f, 16f); lineTo(6f, 10f); close()
        }
    }

    val ChevronLeft: ImageVector by lazy {
        icon("ChevronLeft") {
            moveTo(15.41f, 7.41f); lineTo(14f, 6f); lineTo(8f, 12f)
            lineTo(14f, 18f); lineTo(15.41f, 16.59f); lineTo(10.83f, 12f); close()
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("ChevronRight") {
            moveTo(10f, 6f); lineTo(8.59f, 7.41f); lineTo(13.17f, 12f)
            lineTo(8.59f, 16.59f); lineTo(10f, 18f); lineTo(16f, 12f); close()
        }
    }

    val Delete: ImageVector by lazy {
        icon("Delete") {
            moveTo(6f, 19f); curveTo(6f, 20.1f, 6.9f, 21f, 8f, 21f); hLineTo(16f)
            curveTo(17.1f, 21f, 18f, 20.1f, 18f, 19f); vLineTo(7f); hLineTo(6f); close()
            moveTo(19f, 4f); hLineTo(15.5f); lineTo(14.5f, 3f); hLineTo(9.5f)
            lineTo(8.5f, 4f); hLineTo(5f); vLineTo(6f); hLineTo(19f); close()
        }
    }

    val Edit: ImageVector by lazy {
        icon("Edit") {
            moveTo(3f, 17.25f); vLineTo(21f); hLineTo(3.75f); lineTo(17.81f, 9.94f)
            lineTo(14.06f, 6.19f); close()
            moveTo(20.71f, 7.04f); curveTo(21.1f, 6.65f, 21.1f, 6.02f, 20.71f, 5.63f)
            lineTo(18.37f, 3.29f); curveTo(17.98f, 2.9f, 17.35f, 2.9f, 16.96f, 3.29f)
            lineTo(15.13f, 5.12f); lineTo(18.88f, 8.87f); close()
        }
    }

    val VisibilityOff: ImageVector by lazy {
        icon("VisibilityOff") {
            moveTo(12f, 7f); curveTo(14.76f, 7f, 17f, 9.24f, 17f, 12f)
            curveTo(17f, 12.65f, 16.87f, 13.26f, 16.64f, 13.83f); lineTo(19.56f, 16.75f)
            curveTo(21.07f, 15.49f, 22.26f, 13.86f, 23f, 12f); curveTo(21.27f, 7.61f, 17f, 4.5f, 12f, 4.5f)
            curveTo(10.6f, 4.5f, 9.26f, 4.75f, 8.02f, 5.2f); lineTo(10.17f, 7.35f)
            curveTo(10.74f, 7.13f, 11.35f, 7f, 12f, 7f); close()
            moveTo(2f, 4.27f); lineTo(4.28f, 6.55f); lineTo(4.74f, 7.01f)
            curveTo(3.08f, 8.3f, 1.78f, 10.02f, 1f, 12f); curveTo(2.73f, 16.39f, 7f, 19.5f, 12f, 19.5f)
            curveTo(13.55f, 19.5f, 15.03f, 19.2f, 16.38f, 18.66f); lineTo(16.8f, 19.08f)
            lineTo(19.73f, 22f); lineTo(21f, 20.73f); lineTo(3.27f, 3f); close()
        }
    }

    val Visibility: ImageVector by lazy {
        icon("Visibility") {
            moveTo(12f, 4.5f); curveTo(7f, 4.5f, 2.73f, 7.61f, 1f, 12f)
            curveTo(2.73f, 16.39f, 7f, 19.5f, 12f, 19.5f); curveTo(17f, 19.5f, 21.27f, 16.39f, 23f, 12f)
            curveTo(21.27f, 7.61f, 17f, 4.5f, 12f, 4.5f); close()
            moveTo(12f, 17f); curveTo(9.24f, 17f, 7f, 14.76f, 7f, 12f)
            curveTo(7f, 9.24f, 9.24f, 7f, 12f, 7f); curveTo(14.76f, 7f, 17f, 9.24f, 17f, 12f)
            curveTo(17f, 14.76f, 14.76f, 17f, 12f, 17f); close()
            moveTo(12f, 9f); curveTo(10.34f, 9f, 9f, 10.34f, 9f, 12f)
            curveTo(9f, 13.66f, 10.34f, 15f, 12f, 15f); curveTo(13.66f, 15f, 15f, 13.66f, 15f, 12f)
            curveTo(15f, 10.34f, 13.66f, 9f, 12f, 9f); close()
        }
    }

    val CalendarToday: ImageVector by lazy {
        icon("CalendarToday") {
            moveTo(19f, 4f); hLineTo(18f); vLineTo(2f); hLineTo(16f); vLineTo(4f); hLineTo(8f); vLineTo(2f)
            hLineTo(6f); vLineTo(4f); hLineTo(5f); curveTo(3.89f, 4f, 3.01f, 4.9f, 3.01f, 6f)
            lineTo(3f, 20f); curveTo(3f, 21.1f, 3.89f, 22f, 5f, 22f); hLineTo(19f)
            curveTo(20.1f, 22f, 21f, 21.1f, 21f, 20f); vLineTo(6f); curveTo(21f, 4.9f, 20.1f, 4f, 19f, 4f); close()
            moveTo(19f, 20f); hLineTo(5f); vLineTo(9f); hLineTo(19f); vLineTo(20f); close()
        }
    }

    val Schedule: ImageVector by lazy {
        icon("Schedule") {
            moveTo(11.99f, 2f); curveTo(6.47f, 2f, 2f, 6.48f, 2f, 12f)
            curveTo(2f, 17.52f, 6.47f, 22f, 11.99f, 22f); curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 6.48f, 17.52f, 2f, 11.99f, 2f); close()
            moveTo(12f, 20f); curveTo(7.58f, 20f, 4f, 16.42f, 4f, 12f)
            curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f); curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
            curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f); close()
            moveTo(12.5f, 7f); hLineTo(11f); vLineTo(13f); lineTo(16.25f, 16.15f)
            lineTo(17f, 14.92f); lineTo(12.5f, 12.25f); close()
        }
    }

    private fun androidx.compose.ui.graphics.vector.PathBuilder.hLineTo(x: Float) =
        horizontalLineTo(x)

    private fun androidx.compose.ui.graphics.vector.PathBuilder.vLineTo(y: Float) =
        verticalLineTo(y)

    private fun androidx.compose.ui.graphics.vector.PathBuilder.hLineToRelative(dx: Float) =
        horizontalLineToRelative(dx)

    private fun androidx.compose.ui.graphics.vector.PathBuilder.vLineToRelative(dy: Float) =
        verticalLineToRelative(dy)

    private inline fun icon(
        name: String,
        block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black), pathBuilder = block)
    }.build()
}
