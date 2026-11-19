package com.tracker.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tracker.app.data.local.entity.CategoryEntity

@Composable
fun CategoryAvatar(
    category: CategoryEntity?,
    merchantFallback: String = "",
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val baseColor = if (category != null) {
        Color(category.colorHex)
    } else {
        MaterialTheme.colorScheme.primary
    }
    val containerColor = baseColor.copy(alpha = 0.18f)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        if (category != null) {
            Icon(
                imageVector = CategoryIcons.forKey(category.icon),
                contentDescription = category.name,
                tint = baseColor,
                modifier = Modifier.size(size * 0.5f)
            )
        } else {
            val initial = merchantFallback.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
            Text(
                text = initial,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = baseColor
            )
        }
    }
}
