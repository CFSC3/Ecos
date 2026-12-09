package com.app.ecos.presentation.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.ecos.core.print.EcosFileShareHelper
import com.app.ecos.domain.model.ArTargetMedia
import com.app.ecos.domain.model.MediaSource
import com.app.ecos.ui.theme.EcosGradients
import com.app.ecos.ui.theme.EcosPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

@Composable
fun MyEchoesScreen(
    viewModel: MyEchoesViewModel,
    fileShareHelper: EcosFileShareHelper,
    activeAlbumName: String? = null,
    onBack: () -> Unit,
    onCreateNewEcho: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var targetPendingDelete by remember { mutableStateOf<ArTargetMedia?>(null) }
    var shareError by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = true) {
        when {
            uiState.generatedBatchPdf != null -> viewModel.dismissBatchPdfResult()
            uiState.hasSelection -> viewModel.clearSelection()
            else -> onBack()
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
            LibraryTopBar(
                onBack = onBack,
                onCreateNewEcho = onCreateNewEcho
            )

            val visibleError = shareError ?: uiState.errorMessage
            if (visibleError != null) {
                LibraryErrorBanner(
                    message = visibleError,
                    onDismiss = {
                        shareError = null
                        viewModel.clearError()
                    },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }

            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = EcosPalette.AuraCyan)
                    }
                }

                uiState.targets.isEmpty() -> {
                    EmptyLibraryContent(
                        activeAlbumName = activeAlbumName,
                        onCreateNewEcho = onCreateNewEcho,
                        modifier = Modifier.weight(1f)
                    )
                }

                else -> {
                    SelectionToolbar(
                        activeAlbumName = activeAlbumName,
                        totalTargets = uiState.targets.size,
                        selectedCount = uiState.totalSelectedPhotos,
                        onSelectAll = viewModel::selectAll,
                        onClearSelection = viewModel::clearSelection,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = 6.dp,
                            bottom = if (uiState.hasSelection) 128.dp else 28.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = uiState.targets,
                            key = { it.id }
                        ) { target ->
                            val copies = uiState.selectedCopies[target.id] ?: 0
                            EchoLibraryCard(
                                target = target,
                                copiesSelected = copies,
                                onToggleSelect = { viewModel.toggleSelection(target.id) },
                                onIncrementCopies = { viewModel.incrementCopies(target.id) },
                                onDecrementCopies = { viewModel.decrementCopies(target.id) },
                                onRequestDelete = { targetPendingDelete = target }
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.hasSelection,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
        ) {
            BatchPrintBottomBar(
                totalPhotos = uiState.totalSelectedPhotos,
                estimatedPages = uiState.estimatedPages,
                isGenerating = uiState.isGeneratingPdf,
                onGeneratePdf = viewModel::generateBatchPdf
            )
        }

        val batchResult = uiState.generatedBatchPdf
        if (batchResult != null) {
            BatchPdfSuccessOverlay(
                result = batchResult,
                onSharePdf = {
                    fileShareHelper.sharePdf(
                        pdfFile = batchResult.pdfFile,
                        title = "Folha Ecos AR (${batchResult.totalPhotos} fotos)"
                    ).onFailure { shareError = it.localizedMessage }
                },
                onOpenPdf = {
                    fileShareHelper.openPdf(batchResult.pdfFile)
                        .onFailure { shareError = it.localizedMessage }
                },
                onClose = viewModel::dismissBatchPdfResult
            )
        }

        val pendingDelete = targetPendingDelete
        if (pendingDelete != null) {
            AlertDialog(
                onDismissRequest = { targetPendingDelete = null },
                containerColor = EcosPalette.IndigoSurface,
                titleContentColor = EcosPalette.MistWhite,
                textContentColor = EcosPalette.LavenderMuted,
                title = {
                    Text(
                        text = "Excluir foto viva?",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = "A memória \"${pendingDelete.title}\" será removida do álbum na nuvem e do scanner AR."
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteTarget(pendingDelete.id)
                            targetPendingDelete = null
                        }
                    ) {
                        Text(
                            text = "Excluir",
                            color = EcosPalette.ErrorRose,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { targetPendingDelete = null }) {
                        Text(
                            text = "Cancelar",
                            color = EcosPalette.MistWhite
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun LibraryTopBar(
    onBack: () -> Unit,
    onCreateNewEcho: () -> Unit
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
                .clickable(onClick = onBack)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = "← Início",
                style = MaterialTheme.typography.labelMedium,
                color = EcosPalette.MistWhite,
                fontWeight = FontWeight.SemiBold
            )
        }

        Text(
            text = "MEUS ECOS",
            style = MaterialTheme.typography.labelLarge,
            color = EcosPalette.MistWhite,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.6.sp
        )

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(EcosPalette.ElevatedSurface)
                .border(1.dp, EcosGradients.LivingEcho, RoundedCornerShape(50))
                .clickable(onClick = onCreateNewEcho)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = "+ Novo",
                style = MaterialTheme.typography.labelMedium,
                color = EcosPalette.AuraCyan,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SelectionToolbar(
    activeAlbumName: String?,
    totalTargets: Int,
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val albumPrefix = if (!activeAlbumName.isNullOrBlank()) "$activeAlbumName • " else ""

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(EcosPalette.IndigoSurface)
            .border(1.dp, EcosPalette.GlassBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (selectedCount > 0) {
                    "$selectedCount selecionada(s) para folha A4"
                } else {
                    "${albumPrefix}Folha A4 ($totalTargets salva(s))"
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (selectedCount > 0) EcosPalette.AuraCyan else EcosPalette.MistWhite,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(8.dp))

            TextButton(
                onClick = if (selectedCount > 0) onClearSelection else onSelectAll,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (selectedCount > 0) "Limpar" else "Selecionar todas",
                    style = MaterialTheme.typography.labelMedium,
                    color = EcosPalette.AuraCyan
                )
            }
        }

        Text(
            text = "Toque nas fotos para montar um único PDF A4 (cabem até 4 Polaroids ou 2 fotos 10×15 por folha).",
            style = MaterialTheme.typography.bodySmall,
            color = EcosPalette.LavenderMuted
        )
    }
}

@Composable
private fun EchoLibraryCard(
    target: ArTargetMedia,
    copiesSelected: Int,
    onToggleSelect: () -> Unit,
    onIncrementCopies: () -> Unit,
    onDecrementCopies: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val isSelected = copiesSelected > 0
    val shape = RoundedCornerShape(20.dp)
    val borderBrush = if (isSelected) {
        EcosGradients.LivingEcho
    } else {
        SolidColor(EcosPalette.GlassBorder)
    }

    val filePath = (target.targetImage as? MediaSource.LocalFile)?.absolutePath
    val thumbnail by produceState<Bitmap?>(initialValue = null, key1 = filePath) {
        value = if (filePath != null) {
            loadThumbnailBitmap(filePath, maxSidePx = 220)
        } else {
            null
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isSelected) EcosPalette.ElevatedSurface else EcosPalette.IndigoSurface)
            .border(width = if (isSelected) 1.5.dp else 1.dp, brush = borderBrush, shape = shape)
            .clickable(onClick = onToggleSelect)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(66.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(EcosPalette.DeepNight)
                .border(
                    width = 1.dp,
                    color = if (isSelected) EcosPalette.AuraCyan else EcosPalette.GlassBorder,
                    shape = RoundedCornerShape(14.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            val bitmap = thumbnail
            if (bitmap != null) {
                val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = target.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = target.title,
                style = MaterialTheme.typography.titleSmall,
                color = EcosPalette.MistWhite,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            val orientationSuffix = if (target.format.supportsLandscape) {
                " • ${target.effectiveOrientation.label}"
            } else {
                ""
            }
            Text(
                text = "${target.format.shortLabel(target.effectiveOrientation)}$orientationSuffix",
                style = MaterialTheme.typography.labelMedium,
                color = EcosPalette.AuraCyan
            )

            Spacer(modifier = Modifier.height(4.dp))

            if (!isSelected) {
                Text(
                    text = "Excluir",
                    style = MaterialTheme.typography.labelSmall,
                    color = EcosPalette.ErrorRose.copy(alpha = 0.85f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onRequestDelete)
                        .padding(vertical = 2.dp, horizontal = 2.dp)
                )
            } else {
                Text(
                    text = if (copiesSelected == 1) "1 cópia na folha" else "$copiesSelected cópias na folha",
                    style = MaterialTheme.typography.labelSmall,
                    color = EcosPalette.LavenderMuted
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        if (isSelected) {
            CopyStepper(
                count = copiesSelected,
                onDecrement = onDecrementCopies,
                onIncrement = onIncrementCopies
            )
        } else {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(EcosPalette.ElevatedSurface)
                    .border(1.dp, EcosPalette.GlassBorder, CircleShape)
                    .clickable(onClick = onToggleSelect),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+",
                    style = MaterialTheme.typography.titleMedium,
                    color = EcosPalette.AuraCyan,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun CopyStepper(
    count: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(EcosPalette.DeepNight)
            .border(1.dp, EcosPalette.AuraCyan.copy(alpha = 0.6f), RoundedCornerShape(50))
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClick = onDecrement),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "−",
                style = MaterialTheme.typography.titleMedium,
                color = EcosPalette.MistWhite,
                fontWeight = FontWeight.Bold
            )
        }

        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = EcosPalette.AuraCyan,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(24.dp)
        )

        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClick = onIncrement),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "+",
                style = MaterialTheme.typography.titleMedium,
                color = EcosPalette.MistWhite,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun BatchPrintBottomBar(
    totalPhotos: Int,
    estimatedPages: Int,
    isGenerating: Boolean,
    onGeneratePdf: () -> Unit
) {
    val photoLabel = if (totalPhotos == 1) "1 foto" else "$totalPhotos fotos"
    val pageLabel = if (estimatedPages == 1) "1 folha A4" else "$estimatedPages folhas A4"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(EcosPalette.IndigoSurface)
            .border(1.2.dp, EcosGradients.LivingEcho, RoundedCornerShape(22.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$photoLabel • $pageLabel",
                    style = MaterialTheme.typography.titleSmall,
                    color = EcosPalette.MistWhite,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "PDF A4 em 300 DPI com marcas de corte",
                    style = MaterialTheme.typography.labelSmall,
                    color = EcosPalette.LavenderMuted
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Box(
                modifier = Modifier
                    .height(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(EcosGradients.LivingEcho)
                    .clickable(enabled = !isGenerating, onClick = onGeneratePdf)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(
                        color = EcosPalette.DeepNight,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = "Gerar PDF",
                        style = MaterialTheme.typography.labelLarge,
                        color = EcosPalette.DeepNight,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun BatchPdfSuccessOverlay(
    result: BatchPdfResult,
    onSharePdf: () -> Unit,
    onOpenPdf: () -> Unit,
    onClose: () -> Unit
) {
    val photoLabel = if (result.totalPhotos == 1) "1 foto distribuída" else "${result.totalPhotos} fotos distribuídas"
    val pageLabel = if (result.totalPages == 1) "1 folha A4" else "${result.totalPages} folhas A4"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EcosPalette.DeepNight.copy(alpha = 0.84f))
            .clickable(enabled = false, onClick = {}),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(EcosPalette.IndigoSurface)
                .border(1.2.dp, EcosGradients.LivingEcho, RoundedCornerShape(24.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Folha A4 pronta!",
                style = MaterialTheme.typography.titleLarge,
                color = EcosPalette.MistWhite,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "$photoLabel em $pageLabel (300 DPI).",
                style = MaterialTheme.typography.bodyMedium,
                color = EcosPalette.AuraCyan,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Imprima em \"Tamanho Real / 100%\" e desative \"Ajustar à página\" para manter as medidas exatas.",
                style = MaterialTheme.typography.bodySmall,
                color = EcosPalette.LavenderMuted,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(EcosGradients.LivingEcho)
                    .clickable(onClick = onSharePdf),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Compartilhar PDF",
                    style = MaterialTheme.typography.titleSmall,
                    color = EcosPalette.DeepNight,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(EcosPalette.ElevatedSurface)
                    .border(1.dp, EcosGradients.GlassStroke, RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenPdf),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Abrir PDF",
                    style = MaterialTheme.typography.labelLarge,
                    color = EcosPalette.MistWhite,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            TextButton(onClick = onClose) {
                Text(
                    text = "Fechar",
                    color = EcosPalette.LavenderMuted
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryContent(
    activeAlbumName: String?,
    onCreateNewEcho: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = if (!activeAlbumName.isNullOrBlank()) {
                "Nenhum Eco em \"$activeAlbumName\""
            } else {
                "Nenhum Eco criado ainda"
            },
            style = MaterialTheme.typography.headlineSmall,
            color = EcosPalette.MistWhite,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Crie suas fotos vivas no estúdio e depois selecione quantas quiser aqui para economizar papel imprimindo várias na mesma folha A4.",
            style = MaterialTheme.typography.bodyMedium,
            color = EcosPalette.LavenderMuted,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(EcosGradients.LivingEcho)
                .clickable(onClick = onCreateNewEcho),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Criar primeira foto viva",
                style = MaterialTheme.typography.titleSmall,
                color = EcosPalette.DeepNight,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun LibraryErrorBanner(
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

private suspend fun loadThumbnailBitmap(
    filePath: String,
    maxSidePx: Int
): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        var inSampleSize = 1
        var longest = max(bounds.outWidth, bounds.outHeight)
        while (longest / 2 >= maxSidePx) {
            inSampleSize *= 2
            longest /= 2
        }

        val options = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        BitmapFactory.decodeFile(filePath, options)
    }.getOrNull()
}