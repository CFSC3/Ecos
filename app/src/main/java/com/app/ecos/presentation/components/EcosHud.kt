package com.app.ecos.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.ecos.presentation.ar.ArUiState
import com.app.ecos.presentation.ar.TrackingStatus
import com.app.ecos.ui.theme.EcosGradients
import com.app.ecos.ui.theme.EcosPalette

@Composable
fun EcosHud(
    uiState: ArUiState,
    hasTargets: Boolean = true,
    onBackClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val showHud = uiState.trackingStatus != TrackingStatus.TARGET_LOCKED
    val hintText = when {
        uiState.errorMessage != null -> uiState.errorMessage
        uiState.isLoadingTargets -> "Carregando fotos do álbum..."
        uiState.isPreparingVideo -> "Sincronizando memória..."
        !hasTargets -> "Este álbum ainda não tem fotos vivas. Crie uma no estúdio."
        else -> "Aponte a câmera para uma foto impressa"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(tween(260)) + slideInVertically(tween(260)) { -it / 2 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (onBackClick != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(EcosPalette.GlassFill)
                            .border(1.dp, EcosGradients.GlassStroke, CircleShape)
                            .clickable(onClick = onBackClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "←",
                            style = MaterialTheme.typography.titleMedium,
                            color = EcosPalette.MistWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                TopStatusPill(
                    status = uiState.trackingStatus,
                    isLoading = uiState.isLoadingTargets,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 3 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 3 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            ScanningHintBar(
                message = hintText,
                isError = uiState.errorMessage != null
            )
        }
    }
}

@Composable
private fun TopStatusPill(
    status: TrackingStatus,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    val dotColor by animateColorAsState(
        targetValue = when {
            isLoading -> EcosPalette.WarningGlow
            status == TrackingStatus.TARGET_LOCKED -> EcosPalette.AuraActiveGlow
            status == TrackingStatus.ERROR -> EcosPalette.ErrorRose
            else -> EcosPalette.AuraCyan
        },
        animationSpec = tween(durationMillis = 320),
        label = "status_dot_color"
    )

    val label = when {
        isLoading -> "PREPARANDO ÁLBUM"
        status == TrackingStatus.TARGET_LOCKED -> "ECO ATIVO"
        status == TrackingStatus.ERROR -> "ATENÇÃO"
        else -> "ESCANEANDO"
    }

    val shape = RoundedCornerShape(50)

    Row(
        modifier = modifier
            .clip(shape)
            .background(EcosPalette.GlassFill)
            .border(1.dp, EcosGradients.GlassStroke, shape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PulsingStatusDot(color = dotColor)

        Spacer(modifier = Modifier.width(10.dp))

        Text(
            text = "ECOS",
            style = MaterialTheme.typography.labelMedium,
            color = EcosPalette.MistWhite,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.8.sp
        )

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = "•",
            style = MaterialTheme.typography.labelMedium,
            color = EcosPalette.LavenderMuted.copy(alpha = 0.6f)
        )

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = EcosPalette.LavenderMuted,
            letterSpacing = 1.2.sp
        )
    }
}

@Composable
private fun PulsingStatusDot(color: Color) {
    val transition = rememberInfiniteTransition(label = "dot_pulse")
    val haloScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 2.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_300),
            repeatMode = RepeatMode.Restart
        ),
        label = "dot_halo_scale"
    )
    val haloAlpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_300),
            repeatMode = RepeatMode.Restart
        ),
        label = "dot_halo_alpha"
    )

    Canvas(modifier = Modifier.size(14.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val coreRadius = 3.2.dp.toPx()

        drawCircle(
            color = color.copy(alpha = haloAlpha),
            radius = coreRadius * haloScale,
            center = center
        )
        drawCircle(
            color = color,
            radius = coreRadius,
            center = center
        )
    }
}

@Composable
private fun ScanningHintBar(
    message: String,
    isError: Boolean
) {
    val shape = RoundedCornerShape(20.dp)
    val borderBrush = if (isError) {
        SolidColor(EcosPalette.ErrorRose.copy(alpha = 0.65f))
    } else {
        EcosGradients.GlassStroke
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(EcosPalette.GlassFill)
            .border(1.dp, borderBrush, shape)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) EcosPalette.ErrorRose else EcosPalette.MistWhite,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}