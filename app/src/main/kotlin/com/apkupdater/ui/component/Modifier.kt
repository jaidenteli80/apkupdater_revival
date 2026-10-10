package com.apkupdater.ui.component

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.apkupdater.ui.theme.statusBarColor
import com.apkupdater.util.isDark


@Composable
fun Modifier.liquidGlass(): Modifier {
    val colorScheme = MaterialTheme.colorScheme
    val isDarkTheme = isDark()
    val bgColors = if (isDarkTheme) {
        listOf(
            colorScheme.surface.copy(alpha = 0.88f),
            colorScheme.surfaceVariant.copy(alpha = 0.65f)
        )
    } else {
        listOf(
            Color.White.copy(alpha = 0.90f),
            Color.White.copy(alpha = 0.60f)
        )
    }
    val borderColors = if (isDarkTheme) {
        listOf(
            Color.White.copy(alpha = 0.35f),
            colorScheme.primary.copy(alpha = 0.45f),
            Color.White.copy(alpha = 0.12f)
        )
    } else {
        listOf(
            Color.White.copy(alpha = 0.95f),
            colorScheme.primary.copy(alpha = 0.35f),
            Color.White.copy(alpha = 0.50f)
        )
    }

    return this
        .background(
            brush = Brush.verticalGradient(colors = bgColors),
            shape = RoundedCornerShape(20.dp)
        )
        .border(
            width = 1.5.dp,
            brush = Brush.linearGradient(colors = borderColors),
            shape = RoundedCornerShape(20.dp)
        )
}

fun Modifier.shimmering(enabled: Boolean): Modifier = composed {
    if (enabled) {
        var size by remember { mutableStateOf(IntSize.Zero) }
        val transition = rememberInfiniteTransition("shimmering")
        val color = MaterialTheme.colorScheme.statusBarColor()
        val startOffsetX by transition.animateFloat(
            label = "shimmering",
            initialValue = -2 * size.width.toFloat(),
            targetValue = 2 * size.width.toFloat(),
            animationSpec = infiniteRepeatable(animation = tween(1000))
        )
        background(
            brush = Brush.linearGradient(
                colors = listOf(
                    color.copy(alpha = 0.9f),
                    color.copy(alpha = 0.3f),
                    color.copy(alpha = 0.9f)
                ),
                start = Offset(startOffsetX, 0f),
                end = Offset(startOffsetX + size.width.toFloat(), size.height.toFloat())
            )
        ).onGloballyPositioned {
            size = it.size
        }
    } else {
        Modifier
    }
}
