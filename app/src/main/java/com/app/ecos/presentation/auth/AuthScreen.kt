package com.app.ecos.presentation.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.ecos.ui.theme.EcosGradients
import com.app.ecos.ui.theme.EcosPalette

@Composable
fun AuthScreen(
    uiState: AuthUiState,
    onSignInWithGoogle: (android.content.Context) -> Unit,
    onEnterAsVisitor: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EcosPalette.DeepNight)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(360.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            EcosPalette.AuraBlue.copy(alpha = 0.28f),
                            EcosPalette.AuraCyan.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 26.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(EcosGradients.LivingEcho)
                )
                Text(
                    text = "ECOS AR",
                    style = MaterialTheme.typography.labelLarge,
                    color = EcosPalette.AuraCyan,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.6.sp
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                AuthBrandEmblem()

                Spacer(modifier = Modifier.height(28.dp))

                Text(
                    text = "Dê vida às suas\nfotos impressas",
                    style = MaterialTheme.typography.headlineMedium,
                    color = EcosPalette.MistWhite,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    lineHeight = 36.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Entre com sua conta Google para criar álbuns na nuvem, ou acesse como visitante com o QR Code de um álbum.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = EcosPalette.LavenderMuted,
                    textAlign = TextAlign.Center
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (uiState.errorMessage != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(EcosPalette.ErrorRose.copy(alpha = 0.14f))
                            .border(
                                1.dp,
                                EcosPalette.ErrorRose.copy(alpha = 0.6f),
                                RoundedCornerShape(14.dp)
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = EcosPalette.ErrorRose,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissError) {
                            Text(
                                text = "OK",
                                style = MaterialTheme.typography.labelMedium,
                                color = EcosPalette.MistWhite
                            )
                        }
                    }
                }

                GoogleSignInButton(
                    isLoading = uiState.isSigningIn,
                    onClick = { onSignInWithGoogle(context) },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                VisitorAccessButton(
                    enabled = !uiState.isSigningIn,
                    onClick = onEnterAsVisitor,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Visitantes acessam temporariamente sem precisar criar conta.",
                    style = MaterialTheme.typography.labelSmall,
                    color = EcosPalette.LavenderMuted.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun AuthBrandEmblem() {
    Box(
        modifier = Modifier
            .size(108.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        EcosPalette.AuraBlue.copy(alpha = 0.30f),
                        EcosPalette.IndigoSurface
                    )
                )
            )
            .border(1.6.dp, EcosGradients.LivingEcho, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(50.dp)) {
            val stroke = Stroke(
                width = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
            drawRoundRect(
                brush = EcosGradients.LivingEcho,
                topLeft = Offset(7.dp.toPx(), 4.dp.toPx()),
                size = Size(size.width - 14.dp.toPx(), size.height - 8.dp.toPx()),
                cornerRadius = CornerRadius(6.dp.toPx()),
                style = stroke
            )
            drawRect(
                color = EcosPalette.AuraCyan.copy(alpha = 0.7f),
                topLeft = Offset(12.dp.toPx(), 10.dp.toPx()),
                size = Size(size.width - 24.dp.toPx(), size.width - 24.dp.toPx()),
                style = Stroke(width = 1.4.dp.toPx())
            )
            val playPath = Path().apply {
                moveTo(size.width * 0.44f, size.height * 0.32f)
                lineTo(size.width * 0.62f, size.height * 0.43f)
                lineTo(size.width * 0.44f, size.height * 0.54f)
                close()
            }
            drawPath(path = playPath, color = EcosPalette.MistWhite)
        }
    }
}

@Composable
private fun GoogleSignInButton(
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)

    Row(
        modifier = modifier
            .height(56.dp)
            .clip(shape)
            .background(EcosGradients.LivingEcho)
            .clickable(enabled = !isLoading, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = EcosPalette.DeepNight,
                strokeWidth = 2.6.dp,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Conectando...",
                style = MaterialTheme.typography.titleSmall,
                color = EcosPalette.DeepNight,
                fontWeight = FontWeight.Bold
            )
        } else {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(EcosPalette.DeepNight.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "G",
                    style = MaterialTheme.typography.titleSmall,
                    color = EcosPalette.DeepNight,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Continuar com Google",
                style = MaterialTheme.typography.titleSmall,
                color = EcosPalette.DeepNight,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun VisitorAccessButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)

    Row(
        modifier = modifier
            .height(54.dp)
            .clip(shape)
            .background(EcosPalette.IndigoSurface)
            .border(1.2.dp, EcosGradients.GlassStroke, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Sou Visitante (QR Code ou código)",
            style = MaterialTheme.typography.titleSmall,
            color = EcosPalette.AuraCyan,
            fontWeight = FontWeight.Bold
        )
    }
}