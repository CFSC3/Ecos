package com.app.ecos.core.media

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.app.ecos.domain.model.NormalizedCropRect
import com.app.ecos.domain.model.PrintFormat
import com.app.ecos.domain.model.PrintOrientation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

interface VideoTranscoder {
    suspend fun transcode(
        inputUri: Uri,
        outputFile: File,
        format: PrintFormat,
        cropRect: NormalizedCropRect,
        orientation: PrintOrientation = PrintOrientation.PORTRAIT,
        onProgress: (Float) -> Unit = {}
    ): File
}

@OptIn(UnstableApi::class)
class Media3VideoTranscoder(
    private val context: Context
) : VideoTranscoder {

    override suspend fun transcode(
        inputUri: Uri,
        outputFile: File,
        format: PrintFormat,
        cropRect: NormalizedCropRect,
        orientation: PrintOrientation,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.Main.immediate) {
        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) {
            outputFile.delete()
        }

        val (targetWidth, targetHeight) = resolveOutputDimensions(format, orientation)
        val videoEffects = buildVideoEffects(
            cropRect = cropRect,
            outputWidth = targetWidth,
            outputHeight = targetHeight
        )

        val editedMediaItem = EditedMediaItem.Builder(MediaItem.fromUri(inputUri))
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate(TARGET_VIDEO_BITRATE_BPS)
                    .build()
            )
            .setEnableFallback(true)
            .build()

        suspendCancellableCoroutine { continuation ->
            var progressJob: Job? = null

            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    progressJob?.cancel()
                    onProgress(1f)
                    if (continuation.isActive) {
                        continuation.resume(outputFile)
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    progressJob?.cancel()
                    if (outputFile.exists()) {
                        outputFile.delete()
                    }
                    if (continuation.isActive) {
                        continuation.resumeWithException(exportException)
                    }
                }
            }

            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoderFactory)
                .addListener(listener)
                .build()

            val progressHolder = ProgressHolder()
            progressJob = CoroutineScope(continuation.context).launch {
                while (isActive) {
                    val state = transformer.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress((progressHolder.progress / 100f).coerceIn(0f, 0.99f))
                    }
                    delay(PROGRESS_POLL_INTERVAL_MS)
                }
            }

            continuation.invokeOnCancellation {
                progressJob?.cancel()
                transformer.cancel()
                if (outputFile.exists()) {
                    outputFile.delete()
                }
            }

            transformer.start(editedMediaItem, outputFile.absolutePath)
        }
    }

    private fun buildVideoEffects(
        cropRect: NormalizedCropRect,
        outputWidth: Int,
        outputHeight: Int
    ): List<Effect> {
        val effects = mutableListOf<Effect>()

        if (cropRect != NormalizedCropRect.Full) {
            val ndcLeft = (cropRect.left * 2f - 1f).coerceIn(-1f, 0.98f)
            val ndcRight = (cropRect.right * 2f - 1f).coerceIn(ndcLeft + 0.02f, 1f)
            val ndcTop = (1f - cropRect.top * 2f).coerceIn(-0.98f, 1f)
            val ndcBottom = (1f - cropRect.bottom * 2f).coerceIn(-1f, ndcTop - 0.02f)

            effects.add(Crop(ndcLeft, ndcRight, ndcBottom, ndcTop))
        }

        effects.add(
            Presentation.createForWidthAndHeight(
                outputWidth,
                outputHeight,
                Presentation.LAYOUT_SCALE_TO_FIT
            )
        )
        effects.add(FrameDropEffect.createDefaultFrameDropEffect(TARGET_FPS))

        return effects
    }

    private fun resolveOutputDimensions(
        format: PrintFormat,
        orientation: PrintOrientation
    ): Pair<Int, Int> {
        val portraitDimensions = when (format) {
            PrintFormat.FRAME_10X15 -> 720 to 1080
            PrintFormat.FRAME_15X21 -> 720 to 1008
            PrintFormat.FRAME_20X25 -> 720 to 900
            PrintFormat.POLAROID -> 720 to 720
        }

        return when (format.resolveOrientation(orientation)) {
            PrintOrientation.PORTRAIT -> portraitDimensions
            PrintOrientation.LANDSCAPE -> portraitDimensions.second to portraitDimensions.first
        }
    }

    private companion object {
        const val TARGET_FPS = 30f
        const val TARGET_VIDEO_BITRATE_BPS = 3_500_000
        const val PROGRESS_POLL_INTERVAL_MS = 100L
    }
}