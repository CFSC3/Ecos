package com.app.ecos.presentation.create

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.ecos.domain.model.NormalizedCropRect
import com.app.ecos.domain.model.PrintFormat
import com.app.ecos.domain.model.PrintOrientation
import com.app.ecos.domain.model.TrackingQualityLevel
import com.app.ecos.domain.model.TrackingQualityReport
import com.app.ecos.ui.theme.EcosGradients
import com.app.ecos.ui.theme.EcosPalette
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun PrintFormatSelector(
    selectedFormat: PrintFormat,
    selectedOrientation: PrintOrientation,
    onFormatSelected: (PrintFormat) -> Unit,
    onOrientationSelected: (PrintOrientation) -> Unit,
    modifier: Modifier = Modifier
) {
    val effectiveOrientation = selectedFormat.resolveOrientation(selectedOrientation)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Formato de impressão",
                style = MaterialTheme.typography.titleSmall,
                color = EcosPalette.MistWhite,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = selectedFormat.displayName(effectiveOrientation),
                style = MaterialTheme.typography.labelSmall,
                color = EcosPalette.AuraCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PrintFormat.entries.forEach { format ->
                FormatOptionChip(
                    format = format,
                    orientation = format.resolveOrientation(selectedOrientation),
                    isSelected = format == selectedFormat,
                    onClick = { onFormatSelected(format) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (selectedFormat.supportsLandscape) {
            Spacer(modifier = Modifier.height(10.dp))

            OrientationToggleBar(
                selectedOrientation = effectiveOrientation,
                onOrientationSelected = onOrientationSelected
            )
        }
    }
}

@Composable
private fun OrientationToggleBar(
    selectedOrientation: PrintOrientation,
    onOrientationSelected: (PrintOrientation) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(EcosPalette.IndigoSurface)
            .border(1.dp, EcosPalette.GlassBorder, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PrintOrientation.entries.forEach { orientation ->
            val isSelected = orientation == selectedOrientation
            val shape = RoundedCornerShape(10.dp)
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) EcosPalette.ElevatedSurface else Color.Transparent,
                animationSpec = tween(200),
                label = "orientation_bg"
            )
            val strokeBrush: Brush = if (isSelected) {
                EcosGradients.LivingEcho
            } else {
                SolidColor(Color.Transparent)
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(bgColor)
                    .border(width = 1.dp, brush = strokeBrush, shape = shape)
                    .clickable { onOrientationSelected(orientation) }
                    .padding(vertical = 8.dp, horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                OrientationMiniGlyph(
                    orientation = orientation,
                    isSelected = isSelected
                )

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = orientation.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) EcosPalette.MistWhite else EcosPalette.LavenderMuted,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun OrientationMiniGlyph(
    orientation: PrintOrientation,
    isSelected: Boolean
) {
    val color = if (isSelected) EcosPalette.AuraCyan else EcosPalette.LavenderMuted.copy(alpha = 0.75f)
    Canvas(modifier = Modifier.size(16.dp)) {
        val rectWidth = if (orientation == PrintOrientation.PORTRAIT) size.width * 0.56f else size.width * 0.88f
        val rectHeight = if (orientation == PrintOrientation.PORTRAIT) size.height * 0.88f else size.height * 0.56f
        val left = (size.width - rectWidth) / 2f
        val top = (size.height - rectHeight) / 2f

        drawRoundRect(
            color = color,
            topLeft = Offset(left, top),
            size = Size(rectWidth, rectHeight),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = Stroke(width = 1.4.dp.toPx())
        )
    }
}

@Composable
private fun FormatOptionChip(
    format: PrintFormat,
    orientation: PrintOrientation,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    val backgroundColor by animateColorAsState(
        targetValue = if (isSelected) EcosPalette.ElevatedSurface else EcosPalette.IndigoSurface,
        animationSpec = tween(220),
        label = "format_bg"
    )
    val borderBrush: Brush = if (isSelected) {
        EcosGradients.LivingEcho
    } else {
        SolidColor(EcosPalette.GlassBorder)
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .border(width = if (isSelected) 1.5.dp else 1.dp, brush = borderBrush, shape = shape)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FormatMiniIcon(
            format = format,
            orientation = orientation,
            isSelected = isSelected
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = format.shortLabel(orientation),
            style = MaterialTheme.typography.labelMedium,
            color = if (isSelected) EcosPalette.MistWhite else EcosPalette.LavenderMuted,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )

        Text(
            text = format.aspectRatioLabel(orientation),
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected) EcosPalette.AuraCyan else EcosPalette.LavenderMuted.copy(alpha = 0.7f),
            fontSize = 10.sp
        )
    }
}

@Composable
private fun FormatMiniIcon(
    format: PrintFormat,
    orientation: PrintOrientation,
    isSelected: Boolean
) {
    val strokeColor = if (isSelected) EcosPalette.AuraCyan else EcosPalette.LavenderMuted.copy(alpha = 0.75f)
    val fillColor = if (isSelected) EcosPalette.AuraBlue.copy(alpha = 0.22f) else Color.Transparent

    Canvas(modifier = Modifier.size(28.dp)) {
        val ratio = format.totalWidthMm(orientation) / format.totalHeightMm(orientation)
        val maxSide = size.minDimension * 0.88f
        val (rectWidth, rectHeight) = if (ratio >= 1f) {
            maxSide to (maxSide / ratio)
        } else {
            (maxSide * ratio) to maxSide
        }
        val left = (size.width - rectWidth) / 2f
        val top = (size.height - rectHeight) / 2f

        drawRoundRect(
            color = fillColor,
            topLeft = Offset(left, top),
            size = Size(rectWidth, rectHeight),
            cornerRadius = CornerRadius(3.dp.toPx())
        )
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset(left, top),
            size = Size(rectWidth, rectHeight),
            cornerRadius = CornerRadius(3.dp.toPx()),
            style = Stroke(width = 1.5.dp.toPx())
        )

        if (format.hasPhysicalBorder) {
            val sideInset = rectWidth * (format.imageMarginHorizontalMm / format.totalWidthMm(orientation))
            val topInset = rectHeight * (format.imageMarginTopMm / format.totalHeightMm(orientation))
            val windowW = rectWidth * (format.imageWidthMm(orientation) / format.totalWidthMm(orientation))
            val windowH = rectHeight * (format.imageHeightMm(orientation) / format.totalHeightMm(orientation))

            drawRect(
                color = strokeColor.copy(alpha = 0.85f),
                topLeft = Offset(left + sideInset, top + topInset),
                size = Size(windowW, windowH),
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }
}

@Composable
fun InteractiveCropPreview(
    previewFrame: Bitmap?,
    format: PrintFormat,
    orientation: PrintOrientation,
    cropRect: NormalizedCropRect,
    zoom: Float,
    panX: Float,
    panY: Float,
    isLoadingFrame: Boolean,
    onCropChanged: (zoom: Float, panX: Float, panY: Float) -> Unit,
    onResetCrop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latestZoom by rememberUpdatedState(zoom)
    val latestPanX by rememberUpdatedState(panX)
    val latestPanY by rememberUpdatedState(panY)
    val latestCrop by rememberUpdatedState(cropRect)
    val latestOnCropChanged by rememberUpdatedState(onCropChanged)

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val imageBitmap = remember(previewFrame) { previewFrame?.asImageBitmap() }
    val effectiveOrientation = format.resolveOrientation(orientation)
    val outerAspectRatio = format.totalWidthMm(effectiveOrientation) / format.totalHeightMm(effectiveOrientation)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(290.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(EcosPalette.IndigoSurface)
                .border(1.dp, EcosGradients.GlassStroke, RoundedCornerShape(22.dp))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else 1f
            val (frameWidth, frameHeight) = if (outerAspectRatio >= containerRatio) {
                maxWidth to (maxWidth / outerAspectRatio)
            } else {
                (maxHeight * outerAspectRatio) to maxHeight
            }

            Box(
                modifier = Modifier
                    .width(frameWidth)
                    .height(frameHeight)
                    .then(
                        if (format.hasPhysicalBorder) {
                            Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFFF7F8FC))
                                .border(1.dp, Color(0xFFD5DBE8), RoundedCornerShape(4.dp))
                        } else {
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.5.dp, EcosGradients.LivingEcho, RoundedCornerShape(10.dp))
                        }
                    )
            ) {
                val windowModifier = if (format.hasPhysicalBorder) {
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 10.dp,
                            end = 10.dp,
                            top = 10.dp
                        )
                        .aspectRatio(format.aspectRatio(effectiveOrientation))
                        .clip(RoundedCornerShape(2.dp))
                } else {
                    Modifier.fillMaxSize()
                }

                Box(
                    modifier = windowModifier
                        .background(EcosPalette.DeepNight)
                        .onSizeChanged { viewportSize = it }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                val widthPx = viewportSize.width.toFloat()
                                val heightPx = viewportSize.height.toFloat()
                                if (widthPx <= 0f || heightPx <= 0f) return@detectTransformGestures

                                val nextZoom = (latestZoom * gestureZoom).coerceIn(1f, 3f)
                                val currentCrop = latestCrop

                                val maxOffsetX = (1f - currentCrop.width) / 2f
                                val maxOffsetY = (1f - currentCrop.height) / 2f

                                val deltaPanX = if (maxOffsetX > 0.0005f) {
                                    (-pan.x / widthPx * currentCrop.width) / maxOffsetX
                                } else {
                                    0f
                                }
                                val deltaPanY = if (maxOffsetY > 0.0005f) {
                                    (-pan.y / heightPx * currentCrop.height) / maxOffsetY
                                } else {
                                    0f
                                }

                                latestOnCropChanged(
                                    nextZoom,
                                    (latestPanX + deltaPanX).coerceIn(-1f, 1f),
                                    (latestPanY + deltaPanY).coerceIn(-1f, 1f)
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (imageBitmap != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val srcLeft = (cropRect.left * imageBitmap.width).roundToInt()
                                .coerceIn(0, max(0, imageBitmap.width - 1))
                            val srcTop = (cropRect.top * imageBitmap.height).roundToInt()
                                .coerceIn(0, max(0, imageBitmap.height - 1))
                            val srcWidth = (cropRect.width * imageBitmap.width).roundToInt()
                                .coerceIn(1, imageBitmap.width - srcLeft)
                            val srcHeight = (cropRect.height * imageBitmap.height).roundToInt()
                                .coerceIn(1, imageBitmap.height - srcTop)

                            drawImage(
                                image = imageBitmap,
                                srcOffset = IntOffset(srcLeft, srcTop),
                                srcSize = IntSize(srcWidth, srcHeight),
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(
                                    size.width.roundToInt().coerceAtLeast(1),
                                    size.height.roundToInt().coerceAtLeast(1)
                                )
                            )

                            val gridColor = EcosPalette.MistWhite.copy(alpha = 0.22f)
                            val strokePx = 0.75.dp.toPx()
                            drawLine(gridColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), strokePx)
                            drawLine(gridColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), strokePx)
                            drawLine(gridColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), strokePx)
                            drawLine(gridColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), strokePx)
                        }
                    }

                    if (isLoadingFrame) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(EcosPalette.DeepNight.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = EcosPalette.AuraCyan,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = String.format(Locale.US, "Zoom %.1fx", zoom),
                style = MaterialTheme.typography.labelMedium,
                color = EcosPalette.LavenderMuted,
                modifier = Modifier.width(68.dp)
            )

            Slider(
                value = zoom,
                onValueChange = { nextZoom -> onCropChanged(nextZoom, panX, panY) },
                valueRange = 1f..3f,
                colors = SliderDefaults.colors(
                    thumbColor = EcosPalette.AuraCyan,
                    activeTrackColor = EcosPalette.AuraSkyBlue,
                    inactiveTrackColor = EcosPalette.ElevatedSurface
                ),
                modifier = Modifier.weight(1f)
            )

            TextButton(
                onClick = onResetCrop,
                enabled = zoom > 1.01f || panX != 0f || panY != 0f
            ) {
                Text(
                    text = "Centralizar",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (zoom > 1.01f || panX != 0f || panY != 0f) {
                        EcosPalette.AuraCyan
                    } else {
                        EcosPalette.LavenderMuted.copy(alpha = 0.45f)
                    }
                )
            }
        }

        Text(
            text = "Arraste ou faça pinça sobre a foto para ajustar o enquadramento",
            style = MaterialTheme.typography.labelSmall,
            color = EcosPalette.LavenderMuted.copy(alpha = 0.8f)
        )
    }
}

@Composable
fun FrameTimelineSelector(
    thumbnails: List<Bitmap>,
    currentTimestampMs: Long,
    durationMs: Long,
    formattedTimestamp: String,
    formattedDuration: String,
    onTimestampChanged: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val fraction = (currentTimestampMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(EcosPalette.IndigoSurface)
            .border(1.dp, EcosGradients.GlassStroke, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Frame da foto impressa",
                style = MaterialTheme.typography.titleSmall,
                color = EcosPalette.MistWhite,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = "$formattedTimestamp / $formattedDuration",
                style = MaterialTheme.typography.labelMedium,
                color = EcosPalette.AuraCyan
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(EcosPalette.DeepNight)
                .border(1.dp, EcosPalette.GlassBorder, RoundedCornerShape(10.dp))
        ) {
            if (thumbnails.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxSize()) {
                    thumbnails.forEach { thumb ->
                        val bitmap = remember(thumb) { thumb.asImageBitmap() }
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Gerando linha do tempo...",
                        style = MaterialTheme.typography.labelSmall,
                        color = EcosPalette.LavenderMuted
                    )
                }
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val indicatorX = (size.width * fraction).coerceIn(2.dp.toPx(), size.width - 2.dp.toPx())
                drawLine(
                    color = EcosPalette.AuraCyan,
                    start = Offset(indicatorX, 0f),
                    end = Offset(indicatorX, size.height),
                    strokeWidth = 3.dp.toPx()
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Slider(
            value = currentTimestampMs.coerceIn(0L, safeDuration).toFloat(),
            onValueChange = { value -> onTimestampChanged(value.roundToInt().toLong()) },
            valueRange = 0f..safeDuration.toFloat(),
            enabled = durationMs > 0L,
            colors = SliderDefaults.colors(
                thumbColor = EcosPalette.AuraCyan,
                activeTrackColor = EcosPalette.AuraBlue,
                inactiveTrackColor = EcosPalette.ElevatedSurface
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun TrackingQualityBadge(
    report: TrackingQualityReport?,
    isAnalyzing: Boolean,
    modifier: Modifier = Modifier
) {
    val accentColor = when (report?.level) {
        TrackingQualityLevel.EXCELLENT -> EcosPalette.AuraActiveGlow
        TrackingQualityLevel.GOOD -> EcosPalette.AuraCyan
        TrackingQualityLevel.LOW -> EcosPalette.WarningGlow
        null -> EcosPalette.LavenderMuted
    }

    val title = when {
        isAnalyzing && report == null -> "Analisando qualidade de rastreamento..."
        report?.level == TrackingQualityLevel.EXCELLENT -> "Excelente para rastreamento AR"
        report?.level == TrackingQualityLevel.GOOD -> "Bom para rastreamento AR"
        report?.level == TrackingQualityLevel.LOW -> "Atenção: rastreamento pode falhar"
        else -> "Qualidade do frame"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(EcosPalette.IndigoSurface)
            .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )

                Spacer(modifier = Modifier.width(10.dp))

                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = EcosPalette.MistWhite,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (isAnalyzing) {
                CircularProgressIndicator(
                    color = accentColor,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            } else if (report != null) {
                Text(
                    text = "${report.score}/100",
                    style = MaterialTheme.typography.labelLarge,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (report != null && report.issues.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            report.issues.forEach { issue ->
                Text(
                    text = "• ${issue.guidanceMessage}",
                    style = MaterialTheme.typography.bodySmall,
                    color = EcosPalette.LavenderMuted,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
fun ProcessingProgressOverlay(
    stage: CreateProcessingStage,
    progress: Float,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val percentage = (progress.coerceIn(0f, 1f) * 100f).roundToInt()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EcosPalette.DeepNight.copy(alpha = 0.84f))
            .clickable(enabled = false, onClick = {}),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(EcosPalette.IndigoSurface)
                .border(1.dp, EcosGradients.LivingEcho, RoundedCornerShape(24.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Preparando Foto Viva",
                style = MaterialTheme.typography.titleMedium,
                color = EcosPalette.MistWhite,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stage.statusLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = EcosPalette.LavenderMuted
            )

            Spacer(modifier = Modifier.height(18.dp))

            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = EcosPalette.AuraCyan,
                trackColor = EcosPalette.ElevatedSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "$percentage%",
                style = MaterialTheme.typography.labelLarge,
                color = EcosPalette.AuraCyan,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            TextButton(onClick = onCancel) {
                Text(
                    text = "Cancelar",
                    color = EcosPalette.ErrorRose
                )
            }
        }
    }
}