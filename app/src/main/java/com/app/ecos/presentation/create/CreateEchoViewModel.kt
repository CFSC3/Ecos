package com.app.ecos.presentation.create

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.app.ecos.core.media.TrackingQualityAnalyzer
import com.app.ecos.core.media.VideoFrameExtractor
import com.app.ecos.core.media.VideoTranscoder
import com.app.ecos.core.print.PrintPdfGenerator
import com.app.ecos.core.print.PrintPdfItem
import com.app.ecos.domain.model.MediaSource
import com.app.ecos.domain.model.NormalizedCropRect
import com.app.ecos.domain.model.PrintFormat
import com.app.ecos.domain.model.PrintOrientation
import com.app.ecos.domain.repository.SaveTargetInput
import com.app.ecos.domain.repository.TargetMediaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class CreateEchoViewModel(
    private val frameExtractor: VideoFrameExtractor,
    private val qualityAnalyzer: TrackingQualityAnalyzer,
    private val videoTranscoder: VideoTranscoder,
    private val pdfGenerator: PrintPdfGenerator,
    private val targetRepository: TargetMediaRepository,
    private val stagingRootDir: File,
    private val createPdfOutputFile: (baseTitle: String) -> File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreateEchoUiState())
    val uiState: StateFlow<CreateEchoUiState> = _uiState.asStateFlow()

    private var videoLoadJob: Job? = null
    private var framePreviewJob: Job? = null
    private var qualityAnalysisJob: Job? = null
    private var savePipelineJob: Job? = null

    fun onVideoSelected(videoUri: Uri) {
        videoLoadJob?.cancel()
        framePreviewJob?.cancel()
        qualityAnalysisJob?.cancel()

        _uiState.update { current ->
            CreateEchoUiState(
                selectedVideoUri = videoUri,
                title = current.title,
                selectedFormat = current.selectedFormat,
                selectedOrientation = current.selectedOrientation,
                isLoadingVideo = true
            )
        }

        videoLoadJob = viewModelScope.launch {
            try {
                val metadata = frameExtractor.readMetadata(videoUri)
                require(metadata.width > 0 && metadata.height > 0) {
                    "Não foi possível ler as dimensões deste vídeo."
                }

                val selectedFormat = _uiState.value.selectedFormat
                val detectedOrientation = if (metadata.width > metadata.height) {
                    PrintOrientation.LANDSCAPE
                } else {
                    PrintOrientation.PORTRAIT
                }
                val effectiveOrientation = selectedFormat.resolveOrientation(detectedOrientation)

                val initialCrop = NormalizedCropRect.centeredForAspectRatio(
                    sourceWidth = metadata.width,
                    sourceHeight = metadata.height,
                    targetAspectRatio = selectedFormat.aspectRatio(effectiveOrientation)
                )

                val initialTimestampMs = (metadata.durationMs / 10L)
                    .coerceIn(0L, metadata.durationMs)

                _uiState.update { state ->
                    state.copy(
                        videoMetadata = metadata,
                        selectedOrientation = detectedOrientation,
                        frameTimestampMs = initialTimestampMs,
                        zoom = 1f,
                        panX = 0f,
                        panY = 0f,
                        cropRect = initialCrop,
                        isLoadingVideo = false,
                        isLoadingPreviewFrame = true,
                        errorMessage = null
                    )
                }

                val thumbnailsTask = launch {
                    val thumbnails = runCatching {
                        frameExtractor.extractTimelineThumbnails(
                            videoUri = videoUri,
                            count = TIMELINE_THUMBNAIL_COUNT,
                            maxThumbnailPx = TIMELINE_THUMBNAIL_MAX_PX
                        )
                    }.getOrDefault(emptyList())

                    _uiState.update { state ->
                        if (state.selectedVideoUri == videoUri) {
                            state.copy(timelineThumbnails = thumbnails)
                        } else {
                            state
                        }
                    }
                }

                loadPreviewFrameAndAnalyze(
                    videoUri = videoUri,
                    timestampMs = initialTimestampMs,
                    debounceMs = 0L
                )

                thumbnailsTask.join()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _uiState.update { state ->
                    state.copy(
                        isLoadingVideo = false,
                        isLoadingPreviewFrame = false,
                        errorMessage = error.localizedMessage
                            ?: "Não foi possível abrir o vídeo selecionado."
                    )
                }
            }
        }
    }

    fun onTitleChanged(newTitle: String) {
        _uiState.update { state ->
            state.copy(
                title = newTitle.take(MAX_TITLE_LENGTH),
                errorMessage = null
            )
        }
    }

    fun onFormatSelected(format: PrintFormat) {
        val currentState = _uiState.value
        val metadata = currentState.videoMetadata
        val effectiveOrientation = format.resolveOrientation(currentState.selectedOrientation)

        val recalculatedCrop = if (metadata != null) {
            NormalizedCropRect.centeredForAspectRatio(
                sourceWidth = metadata.width,
                sourceHeight = metadata.height,
                targetAspectRatio = format.aspectRatio(effectiveOrientation),
                zoom = 1f,
                panX = 0f,
                panY = 0f
            )
        } else {
            NormalizedCropRect.Full
        }

        _uiState.update { state ->
            state.copy(
                selectedFormat = format,
                zoom = 1f,
                panX = 0f,
                panY = 0f,
                cropRect = recalculatedCrop,
                errorMessage = null
            )
        }

        scheduleQualityAnalysis(debounceMs = 80L)
    }

    fun onOrientationSelected(orientation: PrintOrientation) {
        val currentState = _uiState.value
        if (!currentState.selectedFormat.supportsLandscape) return
        if (currentState.selectedOrientation == orientation) return

        val metadata = currentState.videoMetadata
        val recalculatedCrop = if (metadata != null) {
            NormalizedCropRect.centeredForAspectRatio(
                sourceWidth = metadata.width,
                sourceHeight = metadata.height,
                targetAspectRatio = currentState.selectedFormat.aspectRatio(orientation),
                zoom = 1f,
                panX = 0f,
                panY = 0f
            )
        } else {
            NormalizedCropRect.Full
        }

        _uiState.update { state ->
            state.copy(
                selectedOrientation = orientation,
                zoom = 1f,
                panX = 0f,
                panY = 0f,
                cropRect = recalculatedCrop,
                errorMessage = null
            )
        }

        scheduleQualityAnalysis(debounceMs = 80L)
    }

    fun onTimestampChanged(timestampMs: Long) {
        val state = _uiState.value
        val videoUri = state.selectedVideoUri ?: return
        val maxDuration = state.videoMetadata?.durationMs ?: 0L
        val clampedTimestamp = timestampMs.coerceIn(0L, maxDuration)

        if (clampedTimestamp == state.frameTimestampMs) return

        _uiState.update { current ->
            current.copy(
                frameTimestampMs = clampedTimestamp,
                errorMessage = null
            )
        }

        loadPreviewFrameAndAnalyze(
            videoUri = videoUri,
            timestampMs = clampedTimestamp,
            debounceMs = FRAME_SCRUB_DEBOUNCE_MS
        )
    }

    fun onCropChanged(
        zoom: Float = _uiState.value.zoom,
        panX: Float = _uiState.value.panX,
        panY: Float = _uiState.value.panY
    ) {
        val state = _uiState.value
        val metadata = state.videoMetadata ?: return

        val safeZoom = zoom.coerceIn(1f, MAX_CROP_ZOOM)
        val safePanX = panX.coerceIn(-1f, 1f)
        val safePanY = panY.coerceIn(-1f, 1f)

        val updatedCrop = NormalizedCropRect.centeredForAspectRatio(
            sourceWidth = metadata.width,
            sourceHeight = metadata.height,
            targetAspectRatio = state.selectedFormat.aspectRatio(state.effectiveOrientation),
            zoom = safeZoom,
            panX = safePanX,
            panY = safePanY
        )

        _uiState.update { current ->
            current.copy(
                zoom = safeZoom,
                panX = safePanX,
                panY = safePanY,
                cropRect = updatedCrop,
                errorMessage = null
            )
        }

        scheduleQualityAnalysis(debounceMs = CROP_QUALITY_DEBOUNCE_MS)
    }

    fun onResetCrop() {
        onCropChanged(zoom = 1f, panX = 0f, panY = 0f)
    }

    fun saveAndGeneratePdf() {
        val snapshot = _uiState.value
        val videoUri = snapshot.selectedVideoUri ?: return
        if (!snapshot.canSaveAndGeneratePdf) return

        val orientation = snapshot.effectiveOrientation

        savePipelineJob?.cancel()
        savePipelineJob = viewModelScope.launch {
            val targetId = "eco_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val stagingDir = File(stagingRootDir, targetId)

            try {
                updateProcessing(CreateProcessingStage.EXTRACTING_TARGET, 0.08f)

                val (targetWidthPx, targetHeightPx) = snapshot.selectedFormat.targetImagePixelsAt(
                    orientation = orientation,
                    dpi = TARGET_PRINT_DPI
                )
                val maxTargetSidePx = maxOf(targetWidthPx, targetHeightPx)

                val croppedBitmap = frameExtractor.extractCroppedFrame(
                    videoUri = videoUri,
                    timestampMs = snapshot.frameTimestampMs,
                    cropRect = snapshot.cropRect,
                    maxDimensionPx = maxTargetSidePx
                ) ?: error("Não foi possível extrair o frame selecionado do vídeo.")

                val stagingTargetFile = File(stagingDir, "target.jpg")
                val finalQualityScore: Int
                try {
                    val qualityReport = qualityAnalyzer.analyze(
                        bitmap = croppedBitmap,
                        cropRect = NormalizedCropRect.Full
                    )
                    finalQualityScore = qualityReport.score

                    writeJpegFile(
                        bitmap = croppedBitmap,
                        destination = stagingTargetFile,
                        quality = TARGET_JPEG_QUALITY
                    )
                } finally {
                    if (!croppedBitmap.isRecycled) {
                        croppedBitmap.recycle()
                    }
                }

                updateProcessing(CreateProcessingStage.TRANSCODING_VIDEO, 0.16f)

                val stagingVideoFile = File(stagingDir, "video.mp4")
                videoTranscoder.transcode(
                    inputUri = videoUri,
                    outputFile = stagingVideoFile,
                    format = snapshot.selectedFormat,
                    cropRect = snapshot.cropRect,
                    orientation = orientation,
                    onProgress = { transcodeProgress ->
                        val mappedProgress = 0.16f + (transcodeProgress.coerceIn(0f, 1f) * 0.64f)
                        updateProcessing(CreateProcessingStage.TRANSCODING_VIDEO, mappedProgress)
                    }
                )

                updateProcessing(CreateProcessingStage.SAVING_RECORD, 0.84f)

                val resolvedTitle = snapshot.title.trim().ifBlank {
                    "Eco ${snapshot.selectedFormat.shortLabel(orientation)}"
                }

                val savedTarget = targetRepository.saveTarget(
                    SaveTargetInput(
                        id = targetId,
                        title = resolvedTitle,
                        format = snapshot.selectedFormat,
                        orientation = orientation,
                        targetImageFilePath = stagingTargetFile.absolutePath,
                        videoFilePath = stagingVideoFile.absolutePath,
                        frameTimestampMs = snapshot.frameTimestampMs,
                        cropRect = snapshot.cropRect,
                        trackingQualityScore = finalQualityScore
                    )
                ).getOrThrow()

                updateProcessing(CreateProcessingStage.GENERATING_PDF, 0.92f)

                val persistedImagePath = (savedTarget.targetImage as? MediaSource.LocalFile)
                    ?.absolutePath
                    ?: stagingTargetFile.absolutePath

                val pdfOutputFile = createPdfOutputFile(savedTarget.title)
                val generatedPdf = pdfGenerator.generateA4Pdf(
                    items = listOf(
                        PrintPdfItem(
                            title = savedTarget.title,
                            targetImageFile = File(persistedImagePath),
                            format = savedTarget.format,
                            orientation = savedTarget.effectiveOrientation
                        )
                    ),
                    outputFile = pdfOutputFile
                )

                _uiState.update { state ->
                    state.copy(
                        processingStage = CreateProcessingStage.IDLE,
                        processingProgress = 1f,
                        createdResult = CreatedEchoResult(
                            target = savedTarget,
                            pdfFile = generatedPdf,
                            qualityScore = finalQualityScore
                        ),
                        errorMessage = null
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _uiState.update { state ->
                    state.copy(
                        processingStage = CreateProcessingStage.IDLE,
                        processingProgress = 0f,
                        errorMessage = error.localizedMessage
                            ?: "Ocorreu um erro ao processar o vídeo e gerar o PDF."
                    )
                }
            } finally {
                withContext(ioDispatcher) {
                    runCatching { stagingDir.deleteRecursively() }
                }
            }
        }
    }

    fun cancelProcessing() {
        savePipelineJob?.cancel()
        savePipelineJob = null
        _uiState.update { state ->
            state.copy(
                processingStage = CreateProcessingStage.IDLE,
                processingProgress = 0f
            )
        }
    }

    fun startNewEcho() {
        videoLoadJob?.cancel()
        framePreviewJob?.cancel()
        qualityAnalysisJob?.cancel()
        savePipelineJob?.cancel()
        _uiState.value = CreateEchoUiState()
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun loadPreviewFrameAndAnalyze(
        videoUri: Uri,
        timestampMs: Long,
        debounceMs: Long
    ) {
        framePreviewJob?.cancel()
        framePreviewJob = viewModelScope.launch {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }

            _uiState.update { it.copy(isLoadingPreviewFrame = true) }

            val extracted = runCatching {
                frameExtractor.extractFrame(
                    videoUri = videoUri,
                    timestampMs = timestampMs,
                    maxDimensionPx = PREVIEW_FRAME_MAX_PX,
                    exact = true
                )
            }.getOrNull()

            if (_uiState.value.selectedVideoUri != videoUri) return@launch

            _uiState.update { state ->
                state.copy(
                    previewFrame = extracted ?: state.previewFrame,
                    isLoadingPreviewFrame = false
                )
            }

            scheduleQualityAnalysis(debounceMs = 0L)
        }
    }

    private fun scheduleQualityAnalysis(debounceMs: Long) {
        qualityAnalysisJob?.cancel()
        qualityAnalysisJob = viewModelScope.launch {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }

            val current = _uiState.value
            val frame = current.previewFrame ?: return@launch
            val cropRect = current.cropRect

            _uiState.update { it.copy(isAnalyzingQuality = true) }

            val report = runCatching {
                qualityAnalyzer.analyze(bitmap = frame, cropRect = cropRect)
            }.getOrNull()

            _uiState.update { state ->
                state.copy(
                    qualityReport = report ?: state.qualityReport,
                    isAnalyzingQuality = false
                )
            }
        }
    }

    private fun updateProcessing(stage: CreateProcessingStage, progress: Float) {
        _uiState.update { state ->
            state.copy(
                processingStage = stage,
                processingProgress = progress.coerceIn(0f, 1f),
                errorMessage = null
            )
        }
    }

    private suspend fun writeJpegFile(
        bitmap: Bitmap,
        destination: File,
        quality: Int
    ) = withContext(ioDispatcher) {
        destination.parentFile?.mkdirs()
        FileOutputStream(destination).use { output ->
            val saved = bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)
            check(saved) { "Não foi possível salvar a imagem-gatilho em JPEG." }
        }
    }

    override fun onCleared() {
        videoLoadJob?.cancel()
        framePreviewJob?.cancel()
        qualityAnalysisJob?.cancel()
        savePipelineJob?.cancel()
        super.onCleared()
    }

    companion object {
        private const val MAX_TITLE_LENGTH = 60
        private const val MAX_CROP_ZOOM = 3f
        private const val TIMELINE_THUMBNAIL_COUNT = 8
        private const val TIMELINE_THUMBNAIL_MAX_PX = 180
        private const val PREVIEW_FRAME_MAX_PX = 960
        private const val TARGET_PRINT_DPI = 300
        private const val TARGET_JPEG_QUALITY = 92
        private const val FRAME_SCRUB_DEBOUNCE_MS = 90L
        private const val CROP_QUALITY_DEBOUNCE_MS = 180L

        fun factory(
            frameExtractor: VideoFrameExtractor,
            qualityAnalyzer: TrackingQualityAnalyzer,
            videoTranscoder: VideoTranscoder,
            pdfGenerator: PrintPdfGenerator,
            targetRepository: TargetMediaRepository,
            stagingRootDir: File,
            createPdfOutputFile: (baseTitle: String) -> File
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(CreateEchoViewModel::class.java)) {
                    "ViewModel desconhecido: ${modelClass.name}"
                }
                return CreateEchoViewModel(
                    frameExtractor = frameExtractor,
                    qualityAnalyzer = qualityAnalyzer,
                    videoTranscoder = videoTranscoder,
                    pdfGenerator = pdfGenerator,
                    targetRepository = targetRepository,
                    stagingRootDir = stagingRootDir,
                    createPdfOutputFile = createPdfOutputFile
                ) as T
            }
        }
    }
}