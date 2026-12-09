package com.app.ecos.presentation.create

import android.graphics.Bitmap
import android.net.Uri
import com.app.ecos.core.media.VideoMetadata
import com.app.ecos.domain.model.ArTargetMedia
import com.app.ecos.domain.model.NormalizedCropRect
import com.app.ecos.domain.model.PrintFormat
import com.app.ecos.domain.model.PrintOrientation
import com.app.ecos.domain.model.TrackingQualityReport
import java.io.File
import java.util.Locale

enum class CreateProcessingStage(val statusLabel: String) {
    IDLE(""),
    EXTRACTING_TARGET("Extraindo foto-gatilho em alta resolução..."),
    TRANSCODING_VIDEO("Otimizando vídeo para 720p / 30 fps..."),
    SAVING_RECORD("Enviando foto e vídeo para a nuvem..."),
    GENERATING_PDF("Gerando PDF A4 em 300 DPI...")
}

data class CreatedEchoResult(
    val target: ArTargetMedia,
    val pdfFile: File,
    val qualityScore: Int
)

data class CreateEchoUiState(
    val selectedVideoUri: Uri? = null,
    val videoMetadata: VideoMetadata? = null,
    val title: String = "",
    val selectedFormat: PrintFormat = PrintFormat.FRAME_10X15,
    val selectedOrientation: PrintOrientation = PrintOrientation.PORTRAIT,
    val frameTimestampMs: Long = 0L,
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val cropRect: NormalizedCropRect = NormalizedCropRect.Full,
    val previewFrame: Bitmap? = null,
    val timelineThumbnails: List<Bitmap> = emptyList(),
    val isLoadingVideo: Boolean = false,
    val isLoadingPreviewFrame: Boolean = false,
    val isAnalyzingQuality: Boolean = false,
    val qualityReport: TrackingQualityReport? = null,
    val processingStage: CreateProcessingStage = CreateProcessingStage.IDLE,
    val processingProgress: Float = 0f,
    val createdResult: CreatedEchoResult? = null,
    val errorMessage: String? = null
) {
    val effectiveOrientation: PrintOrientation
        get() = selectedFormat.resolveOrientation(selectedOrientation)

    val isProcessing: Boolean
        get() = processingStage != CreateProcessingStage.IDLE

    val hasVideoSelected: Boolean
        get() = selectedVideoUri != null && videoMetadata != null

    val canSaveAndGeneratePdf: Boolean
        get() = hasVideoSelected && !isLoadingVideo && !isProcessing

    val formattedTimestamp: String
        get() = formatMillis(frameTimestampMs)

    val formattedDuration: String
        get() = formatMillis(videoMetadata?.durationMs ?: 0L)

    private fun formatMillis(millis: Long): String {
        val totalSeconds = (millis.coerceAtLeast(0L) / 1_000L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        val tenths = (millis.coerceAtLeast(0L) % 1_000L) / 100L
        return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }
}