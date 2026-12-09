package com.app.ecos.presentation.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.app.ecos.presentation.ar.TrackingStatus
import com.app.ecos.ui.theme.EcosGradients
import com.app.ecos.ui.theme.EcosPalette

@Composable
fun LivingReticle(
    status: TrackingStatus,
    modifier: Modifier = Modifier
) {
    val isScanning = status == TrackingStatus.SCANNING
    val isLocked = status == TrackingStatus.TARGET_LOCKED

    val reticleAlpha by animateFloatAsState(
        targetValue = if (isLocked) 0f else 1f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "reticle_alpha"
    )

    val lockExpansion by animateFloatAsState(
        targetValue = if (isLocked) 1.12f else 1f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "reticle_expansion"
    )

    if (reticleAlpha <= 0.01f) return

    val transition = rememberInfiniteTransition(label = "living_reticle")

    val breathScale by transition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_scale"
    )

    val echoProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "echo_progress"
    )

    val sweepProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sweep_progress"
    )

    val activeBrush = when (status) {
        TrackingStatus.SCANNING -> EcosGradients.LivingEcho
        TrackingStatus.TARGET_LOCKED -> EcosGradients.ActivePulse
        TrackingStatus.ERROR -> Brush.linearGradient(
            listOf(EcosPalette.ErrorRose, EcosPalette.AuraPink)
        )
    }

    val effectiveScale = (if (isScanning) breathScale else 1f) * lockExpansion

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(256.dp)) {
            val frameWidth = size.width * 0.84f * effectiveScale
            val frameHeight = size.height * 0.92f * effectiveScale
            val left = (size.width - frameWidth) / 2f
            val top = (size.height - frameHeight) / 2f
            val bounds = Rect(left, top, left + frameWidth, top + frameHeight)

            if (isScanning) {
                drawLightSweep(
                    bounds = bounds,
                    progress = sweepProgress,
                    alpha = reticleAlpha * 0.28f
                )
                drawCenterEcho(
                    center = bounds.center,
                    maxRadius = frameWidth * 0.26f,
                    progress = echoProgress,
                    brush = activeBrush,
                    alpha = reticleAlpha
                )
            }

            drawCornerBrackets(
                bounds = bounds,
                brush = activeBrush,
                alpha = reticleAlpha
            )
        }
    }
}

private fun DrawScope.drawCornerBrackets(
    bounds: Rect,
    brush: Brush,
    alpha: Float
) {
    val cornerRadius = 22.dp.toPx()
    val armLength = 24.dp.toPx()
    val diameter = cornerRadius * 2f
    val stroke = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)

    val path = Path().apply {
        // Superior esquerdo
        moveTo(bounds.left, bounds.top + cornerRadius + armLength)
        lineTo(bounds.left, bounds.top + cornerRadius)
        arcTo(
            rect = Rect(bounds.left, bounds.top, bounds.left + diameter, bounds.top + diameter),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        lineTo(bounds.left + cornerRadius + armLength, bounds.top)

        // Superior direito
        moveTo(bounds.right - cornerRadius - armLength, bounds.top)
        lineTo(bounds.right - cornerRadius, bounds.top)
        arcTo(
            rect = Rect(bounds.right - diameter, bounds.top, bounds.right, bounds.top + diameter),
            startAngleDegrees = 270f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        lineTo(bounds.right, bounds.top + cornerRadius + armLength)

        // Inferior direito
        moveTo(bounds.right, bounds.bottom - cornerRadius - armLength)
        lineTo(bounds.right, bounds.bottom - cornerRadius)
        arcTo(
            rect = Rect(bounds.right - diameter, bounds.bottom - diameter, bounds.right, bounds.bottom),
            startAngleDegrees = 0f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        lineTo(bounds.right - cornerRadius - armLength, bounds.bottom)

        // Inferior esquerdo
        moveTo(bounds.left + cornerRadius + armLength, bounds.bottom)
        lineTo(bounds.left + cornerRadius, bounds.bottom)
        arcTo(
            rect = Rect(bounds.left, bounds.bottom - diameter, bounds.left + diameter, bounds.bottom),
            startAngleDegrees = 90f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        lineTo(bounds.left, bounds.bottom - cornerRadius - armLength)
    }

    drawPath(
        path = path,
        brush = brush,
        alpha = alpha,
        style = stroke
    )
}

private fun DrawScope.drawCenterEcho(
    center: Offset,
    maxRadius: Float,
    progress: Float,
    brush: Brush,
    alpha: Float
) {
    val ringRadius = 6.dp.toPx() + (maxRadius * progress)
    val ringAlpha = (1f - progress) * 0.60f * alpha

    drawCircle(
        brush = brush,
        radius = ringRadius,
        center = center,
        alpha = ringAlpha,
        style = Stroke(width = 1.6.dp.toPx())
    )

    drawCircle(
        color = EcosPalette.MistWhite,
        radius = 3.5.dp.toPx(),
        center = center,
        alpha = 0.90f * alpha
    )
}

private fun DrawScope.drawLightSweep(
    bounds: Rect,
    progress: Float,
    alpha: Float
) {
    val sweepY = bounds.top + (bounds.height * progress)
    val bandHeight = 46.dp.toPx()

    val sweepBrush = Brush.verticalGradient(
        colors = listOf(
            Color.Transparent,
            EcosPalette.AuraCyan.copy(alpha = alpha * 0.85f),
            EcosPalette.AuraViolet.copy(alpha = alpha),
            EcosPalette.AuraPink.copy(alpha = alpha * 0.75f),
            Color.Transparent
        ),
        startY = sweepY - bandHeight / 2f,
        endY = sweepY + bandHeight / 2f
    )

    drawRect(
        brush = sweepBrush,
        topLeft = Offset(bounds.left + 12.dp.toPx(), (sweepY - bandHeight / 2f).coerceAtLeast(bounds.top)),
        size = Size(
            width = (bounds.width - 24.dp.toPx()).coerceAtLeast(0f),
            height = bandHeight.coerceAtMost(bounds.height)
        )
    )
}