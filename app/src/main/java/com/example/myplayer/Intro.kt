package com.example.myplayer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Короткая анимация при запуске: логотип появляется с пружиной,
// затем проступает название, всё плавно уходит и открывается основной экран.
@Composable
fun AppIntro(onFinished: () -> Unit) {
    val settings = PlayerHolder.settings
    MyPlayerTheme(themeMode = settings.themeMode, dynamic = settings.dynamicColor) {
        IntroContent(onFinished)
    }
}

@Composable
private fun IntroContent(onFinished: () -> Unit) {
    val glass = PlayerHolder.settings.glassEnabled

    val logoScale = remember { Animatable(0.6f) }
    val logoAlpha = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleShift = remember { Animatable(24f) }
    val screenAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        launch { logoAlpha.animateTo(1f, tween(600)) }
        launch {
            logoScale.animateTo(
                1f,
                spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow)
            )
        }
        delay(350)
        launch { titleAlpha.animateTo(1f, tween(500)) }
        launch { titleShift.animateTo(0f, tween(500, easing = FastOutSlowInEasing)) }
        delay(1100)
        screenAlpha.animateTo(0f, tween(400))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .glassBackdrop()
            .graphicsLayer { alpha = screenAlpha.value },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .graphicsLayer {
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                        alpha = logoAlpha.value
                    }
                    .liquidGlass(glass, RoundedCornerShape(48.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "♫",
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.height(24.dp))

            Text(
                text = "Material Player",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value
                    translationY = titleShift.value
                }
            )
        }
    }
}
