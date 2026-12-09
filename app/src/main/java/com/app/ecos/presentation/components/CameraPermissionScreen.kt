package com.app.ecos.presentation.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.ecos.ui.theme.EcosGradients
import com.app.ecos.ui.theme.EcosPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CameraPermissionScreen(
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EcosPalette.DeepNight)
    ) {
        LivingAuroraBackdrop(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            BrandHeader()

            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                EchoFrameEmblem(modifier = Modifier.size(188.dp))

                Spacer(modifier = Modifier.height(32.dp))

                Text(
                    text = "Dê vida às suas fotos",
                    style = MaterialTheme.typography.headlineMedium,
                    color = EcosPalette.MistWhite,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "O Ecos usa sua câmera para reconhecer quadros e Polaroids e projetar memórias em movimento sobre eles.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = EcosPalette.LavenderMuted,
                    textAlign = TextAlign.Center,
                    lineHeight = 23.sp
                )
            }

            PermissionActionButton(
                label = "Ativar Câmera",
                onClick = onRequestPermission,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun BrandHeader() {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(EcosPalette.GlassFill)
            .border(1.dp, EcosGradients.GlassStroke, RoundedCornerShape(50))
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Text(
            text = "ECOS • AR",
            style = MaterialTheme.typography.labelMedium,
            color = EcosPalette.MistWhite,
            letterSpacing = 2.4.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun LivingAuroraBackdrop(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "aurora_transition")
    val orbitAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aurora_orbit"
    )

    Canvas(modifier = modifier) {
        val cyanCenter = Offset(
            x = size.width * (0.24f + 0.08f * cos(orbitAngle)),
            y = size.height * (0.22f + 0.06f * sin(orbitAngle))
        )
        val violetCenter = Offset(
            x = size.width * (0.78f - 0.08f * cos(orbitAngle)),
            y = size.height * (0.48f + 0.07f * sin(orbitAngle))
        )
        val pinkCenter = Offset(
            x = size.width * (0.45f + 0.10f * sin(orbitAngle)),
            y = size.height * (0.82f - 0.05f * cos(orbitAngle))
        )

        drawGlowOrb(center = cyanCenter, radius = size.width * 0.65f, color = EcosPalette.AuraCyan, alpha = 0.24f)
        drawGlowOrb(center = violetCenter, radius = size.width * 0.72f, color = EcosPalette.AuraViolet, alpha = 0.26f)
        drawGlowOrb(center = pinkCenter, radius = size.width * 0.60f, color = EcosPalette.AuraPink, alpha = 0.20f)
    }
}

private fun DrawScope.drawGlowOrb(
    center: Offset,
    radius: Float,
    color: Color,
    alpha: Float
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), Color.Transparent),
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center
    )
}

@Composable
private fun EchoFrameEmblem(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "echo_emblem")
    val waveProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_progress"
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxRadius = size.minDimension * 0.48f
        val minRadius = size.minDimension * 0.28f

        // Duas ondas de eco defasadas
        listOf(waveProgress, (waveProgress + 0.5f) % 1f).forEach { progress ->
            val currentRadius = minRadius + (maxRadius - minRadius) * progress
            val ringAlpha = (1f - progress) * 0.62f
            drawCircle(
                brush = EcosGradients.LivingEcho,
                radius = currentRadius,
                center = center,
                alpha = ringAlpha,
                style = Stroke(width = 2.dp.toPx())
            )
        }

        // Base circular translúcida
        drawCircle(
            color = EcosPalette.IndigoSurface.copy(alpha = 0.92f),
            radius = minRadius,
            center = center
        )

        // Moldura estilizada estilo Polaroid
        val frameWidth = minRadius * 0.88f
        val frameHeight = minRadius * 1.04f
        val frameTopLeft = Offset(
            x = center.x - frameWidth / 2f,
            y = center.y - frameHeight / 2f
        )

        drawRoundRect(
            color = EcosPalette.MistWhite,
            topLeft = frameTopLeft,
            size = Size(frameWidth, frameHeight),
            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
            style = Stroke(width = 2.2.dp.toPx())
        )

        // Janela interna iluminada da foto
        val innerPadding = frameWidth * 0.14f
        val innerSize = frameWidth - (innerPadding * 2f)
        drawRoundRect(
            brush = EcosGradients.LivingEcho,
            topLeft = Offset(frameTopLeft.x + innerPadding, frameTopLeft.y + innerPadding),
            size = Size(innerSize, innerSize),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            alpha = 0.88f
        )
    }
}

@Composable
private fun PermissionActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .height(58.dp)
            .clip(shape)
            .background(EcosGradients.LivingEcho)
            .border(1.dp, EcosPalette.MistWhite.copy(alpha = 0.25f), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = EcosPalette.MistWhite,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp
        )
    }
}