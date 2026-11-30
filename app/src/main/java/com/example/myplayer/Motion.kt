package com.example.myplayer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch

// Небольшое уменьшение при нажатии, возврат с лёгкой пружиной
fun Modifier.pressScale(): Modifier = composed {
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    Modifier
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = { _ ->
                    scope.launch { scale.animateTo(0.96f, tween(90)) }
                    tryAwaitRelease()
                    scope.launch {
                        scale.animateTo(1f, spring(dampingRatio = 0.5f))
                    }
                }
            )
        }
}

// Появление строки: плавное проявление и подъём снизу при первом показе
fun Modifier.fadeSlideIn(): Modifier = composed {
    val alpha = remember { Animatable(0f) }
    val offset = remember { Animatable(24f) }
    LaunchedEffect(Unit) {
        launch { alpha.animateTo(1f, tween(350)) }
        launch { offset.animateTo(0f, tween(350, easing = FastOutSlowInEasing)) }
    }
    Modifier.graphicsLayer {
        this.alpha = alpha.value
        translationY = offset.value
    }
}
