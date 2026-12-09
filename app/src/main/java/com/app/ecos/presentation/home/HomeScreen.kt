package com.app.ecos.presentation.home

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.ecos.ui.theme.EcosGradients
import com.app.ecos.ui.theme.EcosPalette

@Composable
fun HomeScreen(
    savedEchoesCount: Int,
    albumsCount: Int = 0,
    activeAlbumName: String? = null,
    userName: String? = null,
    isVisitorMode: Boolean = false,
    visitorSessionExpiresLabel: String? = null,
    onOpenScanner: () -> Unit,
    onOpenAlbums: () -> Unit = {},
    onCreateEcho: () -> Unit,
    onOpenMyEchoes: () -> Unit,
    onScanAnotherRoomQr: (() -> Unit)? = null,
    onSignOut: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EcosPalette.DeepNight)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            EcosPalette.AuraBlue.copy(alpha = 0.22f),
                            EcosPalette.DeepNight.copy(alpha = 0f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 20.dp)
        ) {
            HomeBrandHeader(
                userName = userName,
                isVisitorMode = isVisitorMode,
                onSignOut = onSignOut
            )

            Spacer(modifier = Modifier.height(28.dp))

            ScannerHeroCard(
                activeAlbumName = activeAlbumName,
                onClick = onOpenScanner
            )

            if (isVisitorMode && onScanAnotherRoomQr != null) {
                Spacer(modifier = Modifier.height(26.dp))

                Text(
                    text = "OUTRO CÔMODO OU ÁLBUM",
                    style = MaterialTheme.typography.labelMedium,
                    color = EcosPalette.LavenderMuted,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.6.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                HomeActionCard(
                    title = "Trocar de cômodo (QR Code)",
                    subtitle = "Escaneie o QR Code ou digite o código de outro álbum do anfitrião sem refazer login.",
                    badgeText = "Rápido",
                    icon = { QrCodeGlyph() },
                    onClick = onScanAnotherRoomQr
                )
            }

            if (!isVisitorMode) {
                Spacer(modifier = Modifier.height(26.dp))

                Text(
                    text = "ESTÚDIO E ORGANIZAÇÃO",
                    style = MaterialTheme.typography.labelMedium,
                    color = EcosPalette.LavenderMuted,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.6.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                val albumsBadge = when (albumsCount) {
                    0 -> "Criar"
                    1 -> "1 álbum"
                    else -> "$albumsCount álbuns"
                }

                HomeActionCard(
                    title = "Meus Álbuns na Nuvem",
                    subtitle = if (!activeAlbumName.isNullOrBlank()) {
                        "Álbum ativo: $activeAlbumName • Gerencie cômodos e QR Codes de visitante."
                    } else {
                        "Crie álbuns por cômodo ou tema (Sala, Quarto, Viagens) sincronizados no Firebase."
                    },
                    badgeText = albumsBadge,
                    icon = { AlbumsFolderGlyph() },
                    onClick = onOpenAlbums
                )

                Spacer(modifier = Modifier.height(12.dp))

                HomeActionCard(
                    title = "Criar nova foto viva",
                    subtitle = "Escolha um vídeo, defina retrato ou paisagem e gere o PDF em 300 DPI.",
                    badgeText = null,
                    icon = { CreateEchoGlyph() },
                    onClick = onCreateEcho
                )

                Spacer(modifier = Modifier.height(12.dp))

                val countLabel = when (savedEchoesCount) {
                    0 -> "Vazio"
                    1 -> "1 salva"
                    else -> "$savedEchoesCount salvas"
                }

                HomeActionCard(
                    title = "Meus Ecos e Folha A4",
                    subtitle = "Organize suas memórias e imprima várias fotos juntas na mesma folha A4.",
                    badgeText = countLabel,
                    icon = { PrintSheetGlyph() },
                    onClick = onOpenMyEchoes
                )
            }

            Spacer(modifier = Modifier.weight(1f, fill = true))
            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = when {
                    isVisitorMode && !visitorSessionExpiresLabel.isNullOrBlank() ->
                        "Modo visitante ativo • Acesso válido até $visitorSessionExpiresLabel"
                    isVisitorMode ->
                        "Modo visitante ativo • Apenas visualização em Realidade Aumentada"
                    !activeAlbumName.isNullOrBlank() ->
                        "Álbum ativo: $activeAlbumName • Impressão em 300 DPI"
                    else ->
                        "Conta conectada • Crie um álbum para organizar suas memórias"
                },
                style = MaterialTheme.typography.labelSmall,
                color = EcosPalette.LavenderMuted.copy(alpha = 0.65f),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
private fun HomeBrandHeader(
    userName: String?,
    isVisitorMode: Boolean,
    onSignOut: (() -> Unit)?
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                    letterSpacing = 2.4.sp
                )
                if (isVisitorMode) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(EcosPalette.ElevatedSurface)
                            .border(1.dp, EcosPalette.GlassBorder, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "VISITANTE",
                            style = MaterialTheme.typography.labelSmall,
                            color = EcosPalette.LavenderMuted,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }

            if (onSignOut != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(EcosPalette.GlassFill)
                        .border(1.dp, EcosGradients.GlassStroke, RoundedCornerShape(50))
                        .clickable(onClick = onSignOut)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = when {
                            isVisitorMode -> "Encerrar visita"
                            !userName.isNullOrBlank() -> "$userName • Sair"
                            else -> "Sair"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = EcosPalette.LavenderMuted,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Suas fotos físicas\nem movimento",
            style = MaterialTheme.typography.headlineMedium,
            color = EcosPalette.MistWhite,
            fontWeight = FontWeight.Bold,
            lineHeight = 34.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (isVisitorMode) {
                "Abra o scanner e aponte a câmera para qualquer foto do álbum para assistir à memória."
            } else {
                "Escaneie fotos já impressas ou organize novos Ecos prontos para quadros e Polaroids."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = EcosPalette.LavenderMuted
        )
    }
}

@Composable
private fun ScannerHeroCard(
    activeAlbumName: String?,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(26.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        EcosPalette.ElevatedSurface,
                        EcosPalette.IndigoSurface
                    )
                )
            )
            .border(1.5.dp, EcosGradients.LivingEcho, shape)
            .clickable(onClick = onClick)
            .padding(22.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(EcosPalette.DeepNight)
                    .border(1.dp, EcosGradients.LivingEcho, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                ScannerReticleGlyph()
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(EcosGradients.LivingEcho)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Abrir câmera →",
                    style = MaterialTheme.typography.labelLarge,
                    color = EcosPalette.DeepNight,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "Escanear foto viva",
            style = MaterialTheme.typography.titleLarge,
            color = EcosPalette.MistWhite,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = if (!activeAlbumName.isNullOrBlank()) {
                "Aponte a câmera para qualquer foto impressa do álbum \"$activeAlbumName\" e veja o vídeo ganhar vida em tela limpa."
            } else {
                "Aponte a câmera para uma foto impressa em 10×15, 15×21, 20×25 ou Polaroid e veja o vídeo ganhar vida em tela limpa."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = EcosPalette.LavenderMuted
        )
    }
}

@Composable
private fun HomeActionCard(
    title: String,
    subtitle: String,
    badgeText: String?,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(EcosPalette.IndigoSurface)
            .border(1.dp, EcosGradients.GlassStroke, shape)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(EcosPalette.ElevatedSurface)
                .border(1.dp, EcosPalette.GlassBorder, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = EcosPalette.MistWhite,
                    fontWeight = FontWeight.Bold
                )

                if (badgeText != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(EcosPalette.ElevatedSurface)
                            .border(1.dp, EcosPalette.AuraCyan.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = EcosPalette.AuraCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = EcosPalette.LavenderMuted
            )
        }
    }
}

@Composable
private fun ScannerReticleGlyph() {
    Canvas(modifier = Modifier.size(28.dp)) {
        val strokeWidth = 2.2.dp.toPx()
        val corner = size.width * 0.28f
        val pad = 2.dp.toPx()
        val maxX = size.width - pad
        val maxY = size.height - pad

        drawLine(EcosPalette.AuraCyan, Offset(pad, pad + corner), Offset(pad, pad), strokeWidth, StrokeCap.Round)
        drawLine(EcosPalette.AuraCyan, Offset(pad, pad), Offset(pad + corner, pad), strokeWidth, StrokeCap.Round)

        drawLine(EcosPalette.AuraCyan, Offset(maxX - corner, pad), Offset(maxX, pad), strokeWidth, StrokeCap.Round)
        drawLine(EcosPalette.AuraCyan, Offset(maxX, pad), Offset(maxX, pad + corner), strokeWidth, StrokeCap.Round)

        drawLine(EcosPalette.AuraCyan, Offset(pad, maxY - corner), Offset(pad, maxY), strokeWidth, StrokeCap.Round)
        drawLine(EcosPalette.AuraCyan, Offset(pad, maxY), Offset(pad + corner, maxY), strokeWidth, StrokeCap.Round)

        drawLine(EcosPalette.AuraCyan, Offset(maxX - corner, maxY), Offset(maxX, maxY), strokeWidth, StrokeCap.Round)
        drawLine(EcosPalette.AuraCyan, Offset(maxX, maxY - corner), Offset(maxX, maxY), strokeWidth, StrokeCap.Round)

        drawCircle(
            color = EcosPalette.MistWhite,
            radius = 3.dp.toPx(),
            center = Offset(size.width / 2f, size.height / 2f)
        )
    }
}

@Composable
private fun QrCodeGlyph() {
    Canvas(modifier = Modifier.size(26.dp)) {
        val stroke = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val finder = 8.dp.toPx()
        val pad = 2.dp.toPx()

        drawRoundRect(
            color = EcosPalette.AuraCyan,
            topLeft = Offset(pad, pad),
            size = Size(finder, finder),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = stroke
        )
        drawRoundRect(
            color = EcosPalette.AuraCyan,
            topLeft = Offset(size.width - pad - finder, pad),
            size = Size(finder, finder),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = stroke
        )
        drawRoundRect(
            color = EcosPalette.AuraCyan,
            topLeft = Offset(pad, size.height - pad - finder),
            size = Size(finder, finder),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = stroke
        )

        val dot = 3.dp.toPx()
        drawRect(
            color = EcosPalette.MistWhite,
            topLeft = Offset(size.width - pad - finder, size.height - pad - finder),
            size = Size(dot, dot)
        )
        drawRect(
            color = EcosPalette.MistWhite,
            topLeft = Offset(size.width - pad - dot, size.height - pad - dot),
            size = Size(dot, dot)
        )
    }
}

@Composable
private fun AlbumsFolderGlyph() {
    Canvas(modifier = Modifier.size(26.dp)) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(2.dp.toPx(), 6.dp.toPx())
            lineTo(9.dp.toPx(), 6.dp.toPx())
            lineTo(11.5.dp.toPx(), 9.dp.toPx())
            lineTo(size.width - 2.dp.toPx(), 9.dp.toPx())
            lineTo(size.width - 2.dp.toPx(), size.height - 4.dp.toPx())
            lineTo(2.dp.toPx(), size.height - 4.dp.toPx())
            close()
        }
        drawPath(path = path, brush = EcosGradients.LivingEcho, style = stroke)
    }
}

@Composable
private fun CreateEchoGlyph() {
    Canvas(modifier = Modifier.size(26.dp)) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            brush = EcosGradients.LivingEcho,
            topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
            size = Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()),
            cornerRadius = CornerRadius(5.dp.toPx()),
            style = stroke
        )
        val playPath = Path().apply {
            moveTo(size.width * 0.42f, size.height * 0.33f)
            lineTo(size.width * 0.68f, size.height * 0.50f)
            lineTo(size.width * 0.42f, size.height * 0.67f)
            close()
        }
        drawPath(path = playPath, color = EcosPalette.AuraCyan)
    }
}

@Composable
private fun PrintSheetGlyph() {
    Canvas(modifier = Modifier.size(26.dp)) {
        val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val gap = 3.dp.toPx()
        val cellW = (size.width - gap * 3f) / 2f
        val cellH = (size.height - gap * 3f) / 2f

        for (row in 0..1) {
            for (col in 0..1) {
                val left = gap + col * (cellW + gap)
                val top = gap + row * (cellH + gap)
                drawRoundRect(
                    color = if (row == 0 && col == 0) EcosPalette.AuraCyan else EcosPalette.MistWhite.copy(alpha = 0.8f),
                    topLeft = Offset(left, top),
                    size = Size(cellW, cellH),
                    cornerRadius = CornerRadius(2.5.dp.toPx()),
                    style = stroke
                )
            }
        }
    }
}