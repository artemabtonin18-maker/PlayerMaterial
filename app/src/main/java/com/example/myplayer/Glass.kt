package com.example.myplayer

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

// AGSL-шейдер: преломление у краёв карточки и световой блик по контуру.
// uniform shader content — это сама карточка (её слой), шейдер читает пиксели из него.
private const val GLASS_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float strength;
uniform float rimWidth;
uniform float highlight;

half4 main(float2 coord) {
    float2 center = resolution * 0.5;
    float2 fromEdge = min(coord, resolution - coord);
    float d = min(fromEdge.x, fromEdge.y);
    float rim = 1.0 - smoothstep(0.0, rimWidth, d);
    float2 dir = normalize(coord - center + float2(0.001, 0.001));
    float2 p = clamp(coord - dir * rim * strength, float2(0.0), resolution);
    half4 c = content.eval(p);
    half glow = half(rim * highlight);
    return half4(c.rgb + glow * c.a, c.a);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun newGlassShader(): RuntimeShader = RuntimeShader(GLASS_AGSL)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun newGlassEffect(shader: RuntimeShader): RenderEffect =
    RenderEffect.createRuntimeShaderEffect(shader, "content")

// Имитация стекла: полупрозрачная заливка, светлый градиент, светлая обводка.
// На Android 13+ добавляется шейдерное преломление по краям и блик.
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
    val density = LocalDensity.current.density

    var sizePx by remember { mutableStateOf(IntSize.Zero) }
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) newGlassShader() else null
    }
    val effect = remember(shader) {
        shader?.let { newGlassEffect(it).asComposeRenderEffect() }
    }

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
        .onSizeChanged { sizePx = it }
        .graphicsLayer {
            if (shader != null && effect != null) {
                shader.setFloatUniform("resolution", sizePx.width.toFloat(), sizePx.height.toFloat())
                shader.setFloatUniform("strength", 8f * a)
                shader.setFloatUniform("rimWidth", 28f * density)
                shader.setFloatUniform("highlight", 0.35f * a)
                renderEffect = effect
            }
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
