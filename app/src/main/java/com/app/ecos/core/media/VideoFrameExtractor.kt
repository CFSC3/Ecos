package com.app.ecos.core.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.app.ecos.domain.model.NormalizedCropRect
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class VideoMetadata(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int
) {
    val aspectRatio: Float
        get() = if (height > 0) width.toFloat() / height.toFloat() else 1f
}

interface VideoFrameExtractor {
    suspend fun readMetadata(videoUri: Uri): VideoMetadata

    suspend fun extractFrame(
        videoUri: Uri,
        timestampMs: Long,
        maxDimensionPx: Int = 1_280,
        exact: Boolean = true
    ): Bitmap?

    suspend fun extractCroppedFrame(
        videoUri: Uri,
        timestampMs: Long,
        cropRect: NormalizedCropRect,
        maxDimensionPx: Int? = null
    ): Bitmap?

    suspend fun extractTimelineThumbnails(
        videoUri: Uri,
        count: Int = 8,
        maxThumbnailPx: Int = 240
    ): List<Bitmap>
}

class AndroidVideoFrameExtractor(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : VideoFrameExtractor {

    override suspend fun readMetadata(videoUri: Uri): VideoMetadata = withContext(ioDispatcher) {
        withRetriever(videoUri) { retriever ->
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L

            val rawWidth = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()
                ?: 0

            val rawHeight = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()
                ?: 0

            val rotation = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull()
                ?: 0

            val isRotated = rotation == 90 || rotation == 270
            VideoMetadata(
                durationMs = durationMs,
                width = if (isRotated) rawHeight else rawWidth,
                height = if (isRotated) rawWidth else rawHeight,
                rotationDegrees = rotation
            )
        }
    }

    override suspend fun extractFrame(
        videoUri: Uri,
        timestampMs: Long,
        maxDimensionPx: Int,
        exact: Boolean
    ): Bitmap? = withContext(ioDispatcher) {
        withRetriever(videoUri) { retriever ->
            val timeUs = timestampMs.coerceAtLeast(0L) * 1_000L
            val option = if (exact) {
                MediaMetadataRetriever.OPTION_CLOSEST
            } else {
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            }

            extractFrameInternal(
                retriever = retriever,
                timeUs = timeUs,
                option = option,
                maxDimensionPx = maxDimensionPx
            )
        }
    }

    override suspend fun extractCroppedFrame(
        videoUri: Uri,
        timestampMs: Long,
        cropRect: NormalizedCropRect,
        maxDimensionPx: Int?
    ): Bitmap? = withContext(ioDispatcher) {
        withRetriever(videoUri) { retriever ->
            val timeUs = timestampMs.coerceAtLeast(0L) * 1_000L
            val fullFrame = retriever.getFrameAtTime(
                timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST
            ) ?: return@withRetriever null

            try {
                val cropped = cropBitmap(fullFrame, cropRect)
                if (maxDimensionPx != null && maxDimensionPx > 0) {
                    scaleDownIfNeeded(cropped, maxDimensionPx)
                } else {
                    cropped
                }
            } finally {
                if (!fullFrame.isRecycled) {
                    fullFrame.recycle()
                }
            }
        }
    }

    override suspend fun extractTimelineThumbnails(
        videoUri: Uri,
        count: Int,
        maxThumbnailPx: Int
    ): List<Bitmap> = withContext(ioDispatcher) {
        if (count <= 0) return@withContext emptyList()

        withRetriever(videoUri) { retriever ->
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L

            if (durationMs == 0L) {
                val single = extractFrameInternal(
                    retriever = retriever,
                    timeUs = 0L,
                    option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    maxDimensionPx = maxThumbnailPx
                )
                return@withRetriever listOfNotNull(single)
            }

            val thumbnails = ArrayList<Bitmap>(count)
            val denominator = max(1, count - 1)

            for (index in 0 until count) {
                coroutineContext.ensureActive()
                val fraction = if (count == 1) 0f else index.toFloat() / denominator.toFloat()
                val timestampMs = (durationMs * fraction).toLong()

                val frame = extractFrameInternal(
                    retriever = retriever,
                    timeUs = timestampMs * 1_000L,
                    option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    maxDimensionPx = maxThumbnailPx
                )
                if (frame != null) {
                    thumbnails.add(frame)
                }
            }

            thumbnails
        }
    }

    private inline fun <T> withRetriever(
        videoUri: Uri,
        block: (MediaMetadataRetriever) -> T
    ): T {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, videoUri)
            block(retriever)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractFrameInternal(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        option: Int,
        maxDimensionPx: Int
    ): Bitmap? {
        if (maxDimensionPx > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            return retriever.getScaledFrameAtTime(
                timeUs,
                option,
                maxDimensionPx,
                maxDimensionPx
            )
        }

        val rawBitmap = retriever.getFrameAtTime(timeUs, option) ?: return null
        return if (maxDimensionPx > 0) {
            scaleDownIfNeeded(rawBitmap, maxDimensionPx)
        } else {
            rawBitmap
        }
    }

    private fun cropBitmap(source: Bitmap, cropRect: NormalizedCropRect): Bitmap {
        val leftPx = (cropRect.left * source.width).roundToInt().coerceIn(0, source.width - 1)
        val topPx = (cropRect.top * source.height).roundToInt().coerceIn(0, source.height - 1)
        val rightPx = (cropRect.right * source.width).roundToInt().coerceIn(leftPx + 1, source.width)
        val bottomPx = (cropRect.bottom * source.height).roundToInt().coerceIn(topPx + 1, source.height)

        val widthPx = max(1, rightPx - leftPx)
        val heightPx = max(1, bottomPx - topPx)

        return Bitmap.createBitmap(source, leftPx, topPx, widthPx, heightPx)
    }

    private fun scaleDownIfNeeded(source: Bitmap, maxDimensionPx: Int): Bitmap {
        val largestSide = max(source.width, source.height)
        if (largestSide <= maxDimensionPx) return source

        val scale = maxDimensionPx.toFloat() / largestSide.toFloat()
        val targetWidth = max(1, (source.width * scale).roundToInt())
        val targetHeight = max(1, (source.height * scale).roundToInt())

        val scaled = Bitmap.createScaledBitmap(
            source,
            min(source.width, targetWidth),
            min(source.height, targetHeight),
            true
        )
        if (scaled !== source && !source.isRecycled) {
            source.recycle()
        }
        return scaled
    }
}