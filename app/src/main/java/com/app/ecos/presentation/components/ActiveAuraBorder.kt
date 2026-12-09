package com.app.ecos.presentation.components

import android.graphics.Matrix
import android.graphics.SweepGradient
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.app.ecos.ui.theme.EcosGradients
import com.app.ecos.ui.theme.EcosPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ActiveAuraBorder(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val visibility by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "aura_border_visibility"
    )

    if (visibility <= 0.01f) return

    val transition = rememberInfiniteTransition(label = "active_aura_border")

    val rotationDegrees by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6_500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aura_rotation"
    )

    val breathIntensity by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aura_breath"
    )

    val auraColorsArgb = remember {
        EcosGradients.AuraCycleColors.map(Color::toArgb).toIntArray()
    }
    val shaderMatrix = remember { Matrix() }

    Canvas(modifier = modifier.fillMaxSize()) {
        val centerX = size.width / 2f
        val centerY = size.height / 2f

        val sweepShader = SweepGradient(centerX, centerY, auraColorsArgb, null).apply {
            shaderMatrix.reset()
            shaderMatrix.setRotate(rotationDegrees, centerX, centerY)
            setLocalMatrix(shaderMatrix)
        }

        val auraBrush = ShaderBrush(sweepShader)
        val masterAlpha = visibility * breathIntensity

        drawEdgeAuraOrbs(
            angleDegrees = rotationDegrees,
            alpha = visibility * 0.26f
        )

        drawLayeredAuraFrame(
            brush = auraBrush,
            masterAlpha = masterAlpha
        )
    }
}

private fun DrawScope.drawLayeredAuraFrame(
    brush: Brush,
    masterAlpha: Float
) {
    val cornerRadius = CornerRadius(28.dp.toPx(), 28.dp.toPx())

    val glowLayers = listOf(
        76.dp.toPx() to (0.13f * masterAlpha),
        44.dp.toPx() to (0.22f * masterAlpha),
        22.dp.toPx() to (0.36f * masterAlpha),
        9.dp.toPx() to (0.60f * masterAlpha),
        3.dp.toPx() to (0.92f * masterAlpha)
    )

    glowLayers.forEach { (strokeWidth, layerAlpha) ->
        drawRoundRect(
            brush = brush,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = cornerRadius,
            alpha = layerAlpha.coerceIn(0f, 1f),
            style = Stroke(width = strokeWidth)
        )
    }
}

private fun DrawScope.drawEdgeAuraOrbs(
    angleDegrees: Float,
    alpha: Float
) {
    val radians = (angleDegrees * PI / 180.0).toFloat()
    val orbRadius = size.minDimension * 0.44f

    val orbs = listOf(
        Triple(
            Offset(
                x = size.width * (0.5f + 0.50f * cos(radians)),
                y = size.height * (0.5f + 0.50f * sin(radians))
            ),
            EcosPalette.AuraCyan,
            alpha
        ),
        Triple(
            Offset(
                x = size.width * (0.5f + 0.50f * cos(radians + 2.1f)),
                y = size.height * (0.5f + 0.50f * sin(radians + 2.1f))
            ),
            EcosPalette.AuraSkyBlue,
            alpha * 1.1f
        ),
        Triple(
            Offset(
                x = size.width * (0.5f + 0.50f * cos(radians + 4.2f)),
                y = size.height * (0.5f + 0.50f * sin(radians + 4.2f))
            ),
            EcosPalette.AuraBlue,
            alpha
        )
    )

    orbs.forEach { (center, color, orbAlpha) ->
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    color.copy(alpha = orbAlpha.coerceIn(0f, 1f)),
                    Color.Transparent
                ),
                center = center,
                radius = orbRadius
            ),
            radius = orbRadius,
            center = center
        )
    }
}