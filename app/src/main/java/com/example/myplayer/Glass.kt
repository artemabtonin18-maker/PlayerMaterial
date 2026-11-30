package com.example.myplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

// Имитация стекла: полупрозрачная заливка, светлая обводка и мягкий блик сверху.
// Блик рисуется поверх содержимого полупрозрачным слоем, поэтому текст остаётся читаемым.
@Composable
fun Modifier.liquidGlass(
    enabled: Boolean,
    shape: Shape = RoundedCornerShape(24.dp)
): Modifier {
    if (!enabled) {
        return this
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant, shape)
    }

    val a = PlayerHolder.settings.glassAlpha
    val base = MaterialTheme.colorScheme.surface

    return this
        .clip(shape)
        .background(
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.25f * a),
                    base.copy(alpha = 0.55f * a),
                    base.copy(alpha = 0.7f * a)
                )
            ),
            shape
        )
        .border(
            1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.7f * a),
                    Color.White.copy(alpha = 0.05f * a)
                )
            ),
            shape
        )
        .drawWithContent {
            drawContent()
            val outline = shape.createOutline(size, layoutDirection, this)
            drawOutline(
                outline = outline,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.18f * a),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.3f
                ),
                alpha = 1f
            )
        }
}

// Фон экрана, на котором видно стекло.
@Composable
fun Modifier.glassBackdrop(): Modifier {
    val scheme = MaterialTheme.colorScheme
    return this.background(
        Brush.verticalGradient(
            listOf(scheme.primaryContainer, scheme.background, scheme.tertiaryContainer)
        )
    )
}
