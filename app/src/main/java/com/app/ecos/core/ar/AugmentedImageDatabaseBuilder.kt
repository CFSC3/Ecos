package com.app.ecos.core.ar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.app.ecos.domain.model.ArTargetMedia
import com.app.ecos.domain.model.MediaSource
import com.google.ar.core.AugmentedImageDatabase
import com.google.ar.core.Session
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.roundToInt

class AugmentedImageDatabaseBuilder(
    private val context: Context,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) {

    suspend fun buildAsync(
        session: Session,
        targets: List<ArTargetMedia>
    ): AugmentedImageDatabase = withContext(computeDispatcher) {
        val database = AugmentedImageDatabase(session)

        targets.forEach { target ->
            coroutineContext.ensureActive()
            val bitmap = decodeScaledBitmap(target.targetImage, MAX_AR_IMAGE_SIDE_PX)
                ?: return@forEach
            try {
                runCatching {
                    database.addImage(
                        target.id,
                        bitmap,
                        target.physicalWidthMeters
                    )
                }
            } finally {
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }

        database
    }

    private fun decodeScaledBitmap(source: MediaSource, maxSidePx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        when (source) {
            is MediaSource.Asset -> runCatching {
                context.assets.open(source.relativePath).use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
            }.getOrNull() ?: return null

            is MediaSource.LocalFile -> {
                BitmapFactory.decodeFile(source.absolutePath, bounds)
            }

            is MediaSource.RemoteUrl -> return null
        }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxSidePx)
        }

        val decoded = when (source) {
            is MediaSource.Asset -> runCatching {
                context.assets.open(source.relativePath).use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOptions)
                }
            }.getOrNull()

            is MediaSource.LocalFile -> runCatching {
                BitmapFactory.decodeFile(source.absolutePath, decodeOptions)
            }.getOrNull()

            is MediaSource.RemoteUrl -> null
        } ?: return null

        val maxDim = max(decoded.width, decoded.height)
        if (maxDim <= maxSidePx) return decoded

        val scale = maxSidePx.toFloat() / maxDim.toFloat()
        val targetWidth = (decoded.width * scale).roundToInt().coerceAtLeast(1)
        val targetHeight = (decoded.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true)
        if (scaled !== decoded && !decoded.isRecycled) {
            decoded.recycle()
        }
        return scaled
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxSidePx: Int): Int {
        var inSampleSize = 1
        var longest = max(width, height)
        while (longest / 2 >= maxSidePx) {
            inSampleSize *= 2
            longest /= 2
        }
        return inSampleSize
    }

    private companion object {
        const val MAX_AR_IMAGE_SIDE_PX = 640
    }
}