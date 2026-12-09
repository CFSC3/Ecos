package com.app.ecos.presentation.guest

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.ecos.ui.theme.EcosGradients
import com.app.ecos.ui.theme.EcosPalette
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import kotlinx.coroutines.delay
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

@Composable
fun GuestJoinScreen(
    viewModel: GuestJoinViewModel,
    isSwitchingRoom: Boolean,
    onBack: () -> Unit,
    onJoinedSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    BackHandler(enabled = !uiState.isJoining) {
        viewModel.clearError()
        onBack()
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
                .imePadding()
        ) {
            GuestJoinTopBar(
                title = if (isSwitchingRoom) "TROCAR CÔMODO" else "MODO VISITANTE",
                backLabel = if (isSwitchingRoom) "← Início" else "← Voltar",
                enabled = !uiState.isJoining,
                onBack = {
                    viewModel.clearError()
                    onBack()
                }
            )

            GuestModeToggle(
                selectedMode = uiState.mode,
                enabled = !uiState.isJoining,
                onSelectMode = viewModel::setMode,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )

            if (uiState.errorMessage != null) {
                GuestErrorBanner(
                    message = uiState.errorMessage!!,
                    onDismiss = viewModel::clearError,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }

            when (uiState.mode) {
                GuestJoinMode.SCAN_QR -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (!hasCameraPermission) {
                            QrPermissionCard(
                                onRequestPermission = {
                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                },
                                onSwitchToCode = {
                                    viewModel.setMode(GuestJoinMode.ENTER_CODE)
                                }
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.88f)
                                    .clip(RoundedCornerShape(28.dp))
                                    .background(EcosPalette.IndigoSurface)
                                    .border(1.5.dp, EcosGradients.LivingEcho, RoundedCornerShape(28.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                QrCameraPreview(
                                    isScanningEnabled = !uiState.isJoining,
                                    onQrDetected = { raw ->
                                        viewModel.onQrCodeScanned(
                                            rawValue = raw,
                                            onJoined = onJoinedSuccess
                                        )
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )

                                QrScannerReticleOverlay(
                                    modifier = Modifier.size(210.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(18.dp))

                            Text(
                                text = if (isSwitchingRoom) {
                                    "Aponte para o QR Code do outro cômodo para trocar de álbum instantaneamente."
                                } else {
                                    "Aponte para o QR Code gerado no celular do anfitrião para entrar sem criar conta."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = EcosPalette.LavenderMuted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                    }
                }

                GuestJoinMode.ENTER_CODE -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = if (isSwitchingRoom) {
                                "Digite o código do álbum"
                            } else {
                                "Entrar com código curto"
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            color = EcosPalette.MistWhite,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "Peça ao anfitrião para abrir o QR Code do álbum e informe o código exibido abaixo dele (ex.: 7K9M-2P4X).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = EcosPalette.LavenderMuted,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        OutlinedTextField(
                            value = uiState.codeInput,
                            onValueChange = viewModel::onCodeInputChanged,
                            singleLine = true,
                            enabled = !uiState.isJoining,
                            label = { Text("Código do convite") },
                            placeholder = { Text("XXXX-XXXX") },
                            visualTransformation = ShareCodeVisualTransformation,
                            textStyle = MaterialTheme.typography.headlineSmall.copy(
                                color = EcosPalette.AuraCyan,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                letterSpacing = 3.sp
                            ),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Ascii,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    viewModel.submitShareCode(onJoined = onJoinedSuccess)
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = EcosPalette.AuraCyan,
                                unfocusedTextColor = EcosPalette.AuraCyan,
                                focusedBorderColor = EcosPalette.AuraCyan,
                                unfocusedBorderColor = EcosPalette.GlassBorder,
                                focusedLabelColor = EcosPalette.AuraCyan,
                                unfocusedLabelColor = EcosPalette.LavenderMuted,
                                cursorColor = EcosPalette.AuraCyan,
                                focusedContainerColor = EcosPalette.IndigoSurface,
                                unfocusedContainerColor = EcosPalette.IndigoSurface
                            ),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        val canSubmit = uiState.codeInput.replace("-", "").length in 6..8 && !uiState.isJoining
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (canSubmit) {
                                        EcosGradients.LivingEcho
                                    } else {
                                        EcosGradients.GlassStroke
                                    }
                                )
                                .clickable(enabled = canSubmit) {
                                    viewModel.submitShareCode(onJoined = onJoinedSuccess)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isSwitchingRoom) "Trocar para este álbum" else "Entrar como visitante",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (canSubmit) EcosPalette.DeepNight else EcosPalette.LavenderMuted,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        if (uiState.isJoining) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(EcosPalette.DeepNight.copy(alpha = 0.82f))
                    .clickable(enabled = false, onClick = {}),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .background(EcosPalette.IndigoSurface)
                        .border(1.2.dp, EcosGradients.LivingEcho, RoundedCornerShape(22.dp))
                        .padding(horizontal = 28.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = EcosPalette.AuraCyan)
                    Text(
                        text = if (isSwitchingRoom) {
                            "Carregando álbum..."
                        } else {
                            "Validando convite..."
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = EcosPalette.MistWhite,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun GuestJoinTopBar(
    title: String,
    backLabel: String,
    enabled: Boolean,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(EcosPalette.GlassFill)
                .border(1.dp, EcosGradients.GlassStroke, RoundedCornerShape(50))
                .clickable(enabled = enabled, onClick = onBack)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = backLabel,
                style = MaterialTheme.typography.labelMedium,
                color = EcosPalette.MistWhite,
                fontWeight = FontWeight.SemiBold
            )
        }

        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = EcosPalette.AuraCyan,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.6.sp
        )

        Spacer(modifier = Modifier.size(64.dp, 1.dp))
    }
}

@Composable
private fun GuestModeToggle(
    selectedMode: GuestJoinMode,
    enabled: Boolean,
    onSelectMode: (GuestJoinMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(EcosPalette.IndigoSurface)
            .border(1.dp, EcosPalette.GlassBorder, RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        GuestModeChip(
            label = "Escanear QR Code",
            selected = selectedMode == GuestJoinMode.SCAN_QR,
            enabled = enabled,
            onClick = { onSelectMode(GuestJoinMode.SCAN_QR) },
            modifier = Modifier.weight(1f)
        )
        GuestModeChip(
            label = "Digitar código",
            selected = selectedMode == GuestJoinMode.ENTER_CODE,
            enabled = enabled,
            onClick = { onSelectMode(GuestJoinMode.ENTER_CODE) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun GuestModeChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) EcosGradients.LivingEcho else EcosGradients.GlassStroke
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) EcosPalette.DeepNight else EcosPalette.MistWhite,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun QrPermissionCard(
    onRequestPermission: () -> Unit,
    onSwitchToCode: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(EcosPalette.IndigoSurface)
            .border(1.dp, EcosPalette.GlassBorder, RoundedCornerShape(24.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Permissão de câmera",
            style = MaterialTheme.typography.titleLarge,
            color = EcosPalette.MistWhite,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Libere a câmera para escanear o QR Code do álbum e depois apontar para as fotos vivas em Realidade Aumentada.",
            style = MaterialTheme.typography.bodyMedium,
            color = EcosPalette.LavenderMuted,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(22.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(EcosGradients.LivingEcho)
                .clickable(onClick = onRequestPermission),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Permitir câmera",
                style = MaterialTheme.typography.titleSmall,
                color = EcosPalette.DeepNight,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        TextButton(onClick = onSwitchToCode) {
            Text(
                text = "Prefiro digitar o código curto",
                color = EcosPalette.AuraCyan
            )
        }
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun QrCameraPreview(
    isScanningEnabled: Boolean,
    onQrDetected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestScanningEnabled by rememberUpdatedState(isScanningEnabled)
    val latestOnQrDetected by rememberUpdatedState(onQrDetected)

    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        BarcodeScanning.getClient(options)
    }

    var boundCameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    LaunchedEffect(previewView, lifecycleOwner) {
        delay(200L)
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                val provider = runCatching { providerFuture.get() }.getOrNull() ?: return@addListener
                boundCameraProvider = provider

                val previewUseCase = Preview.Builder().build().apply {
                    surfaceProvider = previewView.surfaceProvider
                }

                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    if (!latestScanningEnabled) {
                        imageProxy.close()
                        return@setAnalyzer
                    }

                    val mediaImage = imageProxy.image
                    if (mediaImage == null) {
                        imageProxy.close()
                        return@setAnalyzer
                    }

                    val inputImage = InputImage.fromMediaImage(
                        mediaImage,
                        imageProxy.imageInfo.rotationDegrees
                    )

                    barcodeScanner.process(inputImage)
                        .addOnSuccessListener { barcodes ->
                            val rawValue = barcodes
                                .firstOrNull { !it.rawValue.isNullOrBlank() }
                                ?.rawValue
                            if (!rawValue.isNullOrBlank() && latestScanningEnabled) {
                                latestOnQrDetected(rawValue)
                            }
                        }
                        .addOnCompleteListener {
                            imageProxy.close()
                        }
                }

                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        previewUseCase,
                        imageAnalysis
                    )
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { boundCameraProvider?.unbindAll() }
            runCatching { barcodeScanner.close() }
            runCatching { analysisExecutor.shutdown() }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

@Composable
private fun QrScannerReticleOverlay(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = 3.5.dp.toPx()
        val corner = size.width * 0.18f
        val maxX = size.width
        val maxY = size.height

        drawLine(EcosPalette.AuraCyan, Offset(0f, corner), Offset(0f, 0f), stroke, StrokeCap.Round)
        drawLine(EcosPalette.AuraCyan, Offset(0f, 0f), Offset(corner, 0f), stroke, StrokeCap.Round)

        drawLine(EcosPalette.AuraCyan, Offset(maxX - corner, 0f), Offset(maxX, 0f), stroke, StrokeCap.Round)
        drawLine(EcosPalette.AuraCyan, Offset(maxX, 0f), Offset(maxX, corner), stroke, StrokeCap.Round)

        drawLine(EcosPalette.AuraCyan, Offset(0f, maxY - corner), Offset(0f, maxY), stroke, StrokeCap.Round)
        drawLine(EcosPalette.AuraCyan, Offset(0f, maxY), Offset(corner, maxY), stroke, StrokeCap.Round)

        drawLine(EcosPalette.AuraCyan, Offset(maxX - corner, maxY), Offset(maxX, maxY), stroke, StrokeCap.Round)
        drawLine(EcosPalette.AuraCyan, Offset(maxX, maxY - corner), Offset(maxX, maxY), stroke, StrokeCap.Round)
    }
}

@Composable
private fun GuestErrorBanner(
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

private object ShareCodeVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val formatted = if (raw.length > 4) {
            "${raw.substring(0, 4)}-${raw.substring(4)}"
        } else {
            raw
        }

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, raw.length)
                val mapped = if (clamped > 4) clamped + 1 else clamped
                return mapped.coerceIn(0, formatted.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, formatted.length)
                val mapped = if (clamped > 4) clamped - 1 else clamped
                return mapped.coerceIn(0, raw.length)
            }
        }

        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}