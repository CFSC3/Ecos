package com.app.ecos.presentation.create

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.ecos.core.print.EcosFileShareHelper
import com.app.ecos.domain.model.PrintFormat
import com.app.ecos.domain.model.PrintOrientation
import com.app.ecos.ui.theme.EcosGradients
import com.app.ecos.ui.theme.EcosPalette

@Composable
fun CreateEchoScreen(
    viewModel: CreateEchoViewModel,
    fileShareHelper: EcosFileShareHelper,
    onBackToScanner: () -> Unit,
    backLabel: String = "← Início",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }
    var actionFeedbackError by remember { mutableStateOf<String?>(null) }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            actionFeedbackError = null
            viewModel.onVideoSelected(uri)
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        val capturedUri = pendingCaptureUri
        pendingCaptureUri = null
        if (success && capturedUri != null) {
            actionFeedbackError = null
            viewModel.onVideoSelected(capturedUri)
        }
    }

    fun launchVideoRecorder() {
        runCatching {
            val captureUri = fileShareHelper.createVideoCaptureUri()
            pendingCaptureUri = captureUri
            captureVideoLauncher.launch(captureUri)
        }.onFailure { error ->
            pendingCaptureUri = null
            actionFeedbackError = error.localizedMessage
                ?: "Não foi possível abrir a câmera para gravar o vídeo."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchVideoRecorder()
        } else {
            actionFeedbackError = "Permissão de câmera necessária para gravar um novo vídeo."
        }
    }

    fun onPickFromGallery() {
        actionFeedbackError = null
        videoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
        )
    }

    fun onRecordVideo() {
        actionFeedbackError = null
        val hasCameraPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (hasCameraPermission) {
            launchVideoRecorder()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    BackHandler(enabled = true) {
        if (uiState.isProcessing) {
            viewModel.cancelProcessing()
        } else {
            onBackToScanner()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EcosPalette.DeepNight)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            StudioTopBar(
                backLabel = backLabel,
                hasVideoSelected = uiState.hasVideoSelected && uiState.createdResult == null,
                isProcessing = uiState.isProcessing,
                onBack = onBackToScanner,
                onChangeVideo = ::onPickFromGallery
            )

            val visibleError = actionFeedbackError ?: uiState.errorMessage
            if (visibleError != null) {
                ErrorBanner(
                    message = visibleError,
                    onDismiss = {
                        actionFeedbackError = null
                        viewModel.clearError()
                    },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }

            when {
                uiState.createdResult != null -> {
                    val result = uiState.createdResult!!
                    CreatedEchoSuccessContent(
                        result = result,
                        onSharePdf = {
                            fileShareHelper.sharePdf(result.pdfFile, result.target.title)
                                .onFailure { actionFeedbackError = it.localizedMessage }
                        },
                        onOpenPdf = {
                            fileShareHelper.openPdf(result.pdfFile)
                                .onFailure { actionFeedbackError = it.localizedMessage }
                        },
                        onCreateAnother = {
                            actionFeedbackError = null
                            viewModel.startNewEcho()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                uiState.isLoadingVideo -> {
                    LoadingVideoContent(modifier = Modifier.weight(1f))
                }

                !uiState.hasVideoSelected -> {
                    EmptyVideoSelectionContent(
                        onPickFromGallery = ::onPickFromGallery,
                        onRecordVideo = ::onRecordVideo,
                        modifier = Modifier.weight(1f)
                    )
                }

                else -> {
                    EchoEditorContent(
                        uiState = uiState,
                        onTitleChanged = viewModel::onTitleChanged,
                        onFormatSelected = viewModel::onFormatSelected,
                        onOrientationSelected = viewModel::onOrientationSelected,
                        onCropChanged = viewModel::onCropChanged,
                        onResetCrop = viewModel::onResetCrop,
                        onTimestampChanged = viewModel::onTimestampChanged,
                        onSaveAndGeneratePdf = viewModel::saveAndGeneratePdf,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (uiState.isProcessing) {
            ProcessingProgressOverlay(
                stage = uiState.processingStage,
                progress = uiState.processingProgress,
                onCancel = viewModel::cancelProcessing
            )
        }
    }
}

@Composable
private fun StudioTopBar(
    backLabel: String,
    hasVideoSelected: Boolean,
    isProcessing: Boolean,
    onBack: () -> Unit,
    onChangeVideo: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(EcosPalette.GlassFill)
                .border(1.dp, EcosGradients.GlassStroke, RoundedCornerShape(50))
                .clickable(enabled = !isProcessing, onClick = onBack)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = backLabel,
                style = MaterialTheme.typography.labelMedium,
                color = EcosPalette.MistWhite,
                fontWeight = FontWeight.SemiBold
            )
        }

        Text(
            text = "NOVO ECO",
            style = MaterialTheme.typography.labelLarge,
            color = EcosPalette.MistWhite,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.6.sp
        )

        if (hasVideoSelected) {
            TextButton(
                onClick = onChangeVideo,
                enabled = !isProcessing
            ) {
                Text(
                    text = "Trocar",
                    style = MaterialTheme.typography.labelMedium,
                    color = EcosPalette.AuraCyan
                )
            }
        } else {
            Spacer(modifier = Modifier.width(64.dp))
        }
    }
}

@Composable
private fun EmptyVideoSelectionContent(
    onPickFromGallery: () -> Unit,
    onRecordVideo: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        StudioEmblem()

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Crie uma foto viva",
            style = MaterialTheme.typography.headlineSmall,
            color = EcosPalette.MistWhite,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Escolha um vídeo, selecione o melhor frame, ajuste o formato físico (retrato ou paisagem) e gere o PDF A4 em 300 DPI pronto para imprimir.",
            style = MaterialTheme.typography.bodyMedium,
            color = EcosPalette.LavenderMuted,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(28.dp))

        GradientPrimaryButton(
            text = "Escolher vídeo da galeria",
            onClick = onPickFromGallery,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        SecondaryOutlineButton(
            text = "Gravar vídeo agora",
            onClick = onRecordVideo,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(28.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(EcosPalette.IndigoSurface)
                .border(1.dp, EcosPalette.GlassBorder, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Dicas para um rastreamento perfeito",
                style = MaterialTheme.typography.labelLarge,
                color = EcosPalette.AuraCyan,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "• Prefira vídeos bem iluminados e com detalhes visuais nítidos.",
                style = MaterialTheme.typography.bodySmall,
                color = EcosPalette.LavenderMuted
            )
            Text(
                text = "• Imprima o PDF em papel fosco (matte) na escala 100% / Tamanho Real.",
                style = MaterialTheme.typography.bodySmall,
                color = EcosPalette.LavenderMuted
            )
        }
    }
}

@Composable
private fun StudioEmblem() {
    Box(
        modifier = Modifier
            .size(92.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        EcosPalette.AuraBlue.copy(alpha = 0.28f),
                        EcosPalette.IndigoSurface
                    )
                )
            )
            .border(1.5.dp, EcosGradients.LivingEcho, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(44.dp)) {
            val stroke = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawRoundRect(
                brush = EcosGradients.LivingEcho,
                topLeft = Offset(4.dp.toPx(), 4.dp.toPx()),
                size = Size(size.width - 8.dp.toPx(), size.height - 8.dp.toPx()),
                cornerRadius = CornerRadius(6.dp.toPx()),
                style = stroke
            )

            val playPath = Path().apply {
                moveTo(size.width * 0.42f, size.height * 0.34f)
                lineTo(size.width * 0.66f, size.height * 0.50f)
                lineTo(size.width * 0.42f, size.height * 0.66f)
                close()
            }
            drawPath(
                path = playPath,
                color = EcosPalette.AuraCyan
            )
        }
    }
}

@Composable
private fun LoadingVideoContent(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                color = EcosPalette.AuraCyan,
                strokeWidth = 3.dp
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Carregando vídeo...",
                style = MaterialTheme.typography.bodyMedium,
                color = EcosPalette.LavenderMuted
            )
        }
    }
}

@Composable
private fun EchoEditorContent(
    uiState: CreateEchoUiState,
    onTitleChanged: (String) -> Unit,
    onFormatSelected: (PrintFormat) -> Unit,
    onOrientationSelected: (PrintOrientation) -> Unit,
    onCropChanged: (zoom: Float, panX: Float, panY: Float) -> Unit,
    onResetCrop: () -> Unit,
    onTimestampChanged: (Long) -> Unit,
    onSaveAndGeneratePdf: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        OutlinedTextField(
            value = uiState.title,
            onValueChange = onTitleChanged,
            singleLine = true,
            label = { Text("Nome da memória (opcional)") },
            placeholder = { Text("Ex.: Pôr do sol na ponta negra") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = EcosPalette.MistWhite,
                unfocusedTextColor = EcosPalette.MistWhite,
                focusedBorderColor = EcosPalette.AuraCyan,
                unfocusedBorderColor = EcosPalette.GlassBorder,
                focusedLabelColor = EcosPalette.AuraCyan,
                unfocusedLabelColor = EcosPalette.LavenderMuted,
                cursorColor = EcosPalette.AuraCyan,
                focusedContainerColor = EcosPalette.IndigoSurface,
                unfocusedContainerColor = EcosPalette.IndigoSurface
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        PrintFormatSelector(
            selectedFormat = uiState.selectedFormat,
            selectedOrientation = uiState.selectedOrientation,
            onFormatSelected = onFormatSelected,
            onOrientationSelected = onOrientationSelected
        )

        InteractiveCropPreview(
            previewFrame = uiState.previewFrame,
            format = uiState.selectedFormat,
            orientation = uiState.effectiveOrientation,
            cropRect = uiState.cropRect,
            zoom = uiState.zoom,
            panX = uiState.panX,
            panY = uiState.panY,
            isLoadingFrame = uiState.isLoadingPreviewFrame,
            onCropChanged = onCropChanged,
            onResetCrop = onResetCrop
        )

        FrameTimelineSelector(
            thumbnails = uiState.timelineThumbnails,
            currentTimestampMs = uiState.frameTimestampMs,
            durationMs = uiState.videoMetadata?.durationMs ?: 0L,
            formattedTimestamp = uiState.formattedTimestamp,
            formattedDuration = uiState.formattedDuration,
            onTimestampChanged = onTimestampChanged
        )

        TrackingQualityBadge(
            report = uiState.qualityReport,
            isAnalyzing = uiState.isAnalyzingQuality
        )

        Spacer(modifier = Modifier.height(4.dp))

        GradientPrimaryButton(
            text = "Salvar e gerar PDF A4 (300 DPI)",
            enabled = uiState.canSaveAndGeneratePdf,
            onClick = onSaveAndGeneratePdf,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun CreatedEchoSuccessContent(
    result: CreatedEchoResult,
    onSharePdf: () -> Unit,
    onOpenPdf: () -> Unit,
    onCreateAnother: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(EcosPalette.AuraActiveGlow.copy(alpha = 0.16f))
                .border(1.5.dp, EcosPalette.AuraActiveGlow, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(34.dp)) {
                val path = Path().apply {
                    moveTo(size.width * 0.18f, size.height * 0.52f)
                    lineTo(size.width * 0.42f, size.height * 0.76f)
                    lineTo(size.width * 0.84f, size.height * 0.26f)
                }
                drawPath(
                    path = path,
                    color = EcosPalette.AuraActiveGlow,
                    style = Stroke(
                        width = 3.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "Foto viva pronta!",
            style = MaterialTheme.typography.headlineSmall,
            color = EcosPalette.MistWhite,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "A memória já foi salva na nuvem, sincronizada com o scanner AR e o PDF A4 em 300 DPI está pronto para impressão.",
            style = MaterialTheme.typography.bodyMedium,
            color = EcosPalette.LavenderMuted,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(22.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(EcosPalette.IndigoSurface)
                .border(1.dp, EcosGradients.GlassStroke, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SummaryInfoRow(label = "Memória", value = result.target.title)
            SummaryInfoRow(
                label = "Formato",
                value = result.target.format.displayName(result.target.effectiveOrientation)
            )
            SummaryInfoRow(label = "Qualidade AR", value = "${result.qualityScore}/100")
            SummaryInfoRow(label = "Arquivo PDF", value = result.pdfFile.name)
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(EcosPalette.ElevatedSurface)
                .border(1.dp, EcosPalette.AuraCyan.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Text(
                text = "Na hora de imprimir, selecione \"Tamanho Real / 100%\" e desative \"Ajustar à página\" para manter as medidas milimétricas exatas.",
                style = MaterialTheme.typography.bodySmall,
                color = EcosPalette.MistWhite
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        GradientPrimaryButton(
            text = "Compartilhar PDF para impressão",
            onClick = onSharePdf,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        SecondaryOutlineButton(
            text = "Abrir PDF",
            onClick = onOpenPdf,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        TextButton(onClick = onCreateAnother) {
            Text(
                text = "Criar outra foto viva",
                style = MaterialTheme.typography.labelLarge,
                color = EcosPalette.AuraCyan
            )
        }
    }
}

@Composable
private fun SummaryInfoRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = EcosPalette.LavenderMuted
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = EcosPalette.MistWhite,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(EcosPalette.ErrorRose.copy(alpha = 0.14f))
            .border(1.dp, EcosPalette.ErrorRose.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = EcosPalette.ErrorRose,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onDismiss) {
            Text(
                text = "OK",
                style = MaterialTheme.typography.labelMedium,
                color = EcosPalette.MistWhite
            )
        }
    }
}

@Composable
private fun GradientPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val shape = RoundedCornerShape(18.dp)
    val backgroundModifier = if (enabled) {
        Modifier.background(EcosGradients.LivingEcho, shape)
    } else {
        Modifier.background(EcosPalette.ElevatedSurface, shape)
    }

    Box(
        modifier = modifier
            .height(54.dp)
            .clip(shape)
            .then(backgroundModifier)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = if (enabled) EcosPalette.DeepNight else EcosPalette.LavenderMuted,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SecondaryOutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .height(50.dp)
            .clip(shape)
            .background(EcosPalette.IndigoSurface)
            .border(1.dp, EcosGradients.GlassStroke, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = EcosPalette.MistWhite,
            fontWeight = FontWeight.SemiBold
        )
    }
}