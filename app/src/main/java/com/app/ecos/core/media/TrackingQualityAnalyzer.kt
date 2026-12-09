package com.app.ecos.core.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import com.app.ecos.domain.model.NormalizedCropRect
import com.app.ecos.domain.model.TrackingQualityIssue
import com.app.ecos.domain.model.TrackingQualityLevel
import com.app.ecos.domain.model.TrackingQualityReport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

interface TrackingQualityAnalyzer {
    suspend fun analyze(
        bitmap: Bitmap,
        cropRect: NormalizedCropRect = NormalizedCropRect.Full
    ): TrackingQualityReport
}

class LocalTrackingQualityAnalyzer(
    private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default
) : TrackingQualityAnalyzer {

    override suspend fun analyze(
        bitmap: Bitmap,
        cropRect: NormalizedCropRect
    ): TrackingQualityReport = withContext(computationDispatcher) {
        if (bitmap.isRecycled || bitmap.width < MIN_VALID_SIDE_PX || bitmap.height < MIN_VALID_SIDE_PX) {
            return@withContext TrackingQualityReport(
                score = 0,
                level = TrackingQualityLevel.LOW,
                issues = listOf(TrackingQualityIssue.LOW_CONTRAST)
            )
        }

        val sampleBitmap = createAnalysisSample(bitmap, cropRect)
        try {
            evaluateSample(sampleBitmap)
        } finally {
            if (!sampleBitmap.isRecycled) {
                sampleBitmap.recycle()
            }
        }
    }

    private fun createAnalysisSample(
        source: Bitmap,
        cropRect: NormalizedCropRect
    ): Bitmap {
        val readableSource = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            source.config == Bitmap.Config.HARDWARE
        ) {
            source.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            source
        }

        try {
            val leftPx = (cropRect.left * readableSource.width).roundToInt().coerceIn(0, readableSource.width - 1)
            val topPx = (cropRect.top * readableSource.height).roundToInt().coerceIn(0, readableSource.height - 1)
            val rightPx = (cropRect.right * readableSource.width).roundToInt().coerceIn(leftPx + 1, readableSource.width)
            val bottomPx = (cropRect.bottom * readableSource.height).roundToInt().coerceIn(topPx + 1, readableSource.height)

            val cropWidth = max(1, rightPx - leftPx)
            val cropHeight = max(1, bottomPx - topPx)

            val scale = minOf(1f, ANALYSIS_MAX_SIDE_PX.toFloat() / max(cropWidth, cropHeight).toFloat())
            val targetWidth = max(MIN_VALID_SIDE_PX, (cropWidth * scale).roundToInt())
            val targetHeight = max(MIN_VALID_SIDE_PX, (cropHeight * scale).roundToInt())

            val output = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(
                readableSource,
                Rect(leftPx, topPx, rightPx, bottomPx),
                Rect(0, 0, targetWidth, targetHeight),
                paint
            )
            return output
        } finally {
            if (readableSource !== source && !readableSource.isRecycled) {
                readableSource.recycle()
            }
        }
    }

    private fun evaluateSample(sample: Bitmap): TrackingQualityReport {
        val width = sample.width
        val height = sample.height
        val totalPixels = width * height
        val pixels = IntArray(totalPixels)
        sample.getPixels(pixels, 0, width, 0, 0, width, height)

        val luminance = FloatArray(totalPixels)
        var lumSum = 0.0
        for (i in 0 until totalPixels) {
            val pixel = pixels[i]
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            val y = 0.299f * r + 0.587f * g + 0.114f * b
            luminance[i] = y
            lumSum += y
        }

        val meanLuminance = (lumSum / totalPixels).toFloat()

        var varianceSum = 0.0
        for (i in 0 until totalPixels) {
            val diff = luminance[i] - meanLuminance
            varianceSum += diff * diff
        }
        val contrastStdDev = sqrt(varianceSum / totalPixels).toFloat()

        var lapSum = 0.0
        var lapSqSum = 0.0
        var strongEdgeCount = 0
        var interiorPixels = 0

        for (y in 1 until height - 1) {
            val rowOffset = y * width
            for (x in 1 until width - 1) {
                val index = rowOffset + x
                val center = luminance[index]
                val left = luminance[index - 1]
                val right = luminance[index + 1]
                val top = luminance[index - width]
                val bottom = luminance[index + width]

                val laplacian = (4f * center) - left - right - top - bottom
                lapSum += laplacian
                lapSqSum += laplacian * laplacian

                val gradientMagnitude = abs(right - left) + abs(bottom - top)
                if (gradientMagnitude >= EDGE_GRADIENT_THRESHOLD) {
                    strongEdgeCount++
                }
                interiorPixels++
            }
        }

        val laplacianVariance = if (interiorPixels > 0) {
            val lapMean = lapSum / interiorPixels
            ((lapSqSum / interiorPixels) - (lapMean * lapMean)).coerceAtLeast(0.0).toFloat()
        } else {
            0f
        }

        val edgeDensity = if (interiorPixels > 0) {
            strongEdgeCount.toFloat() / interiorPixels.toFloat()
        } else {
            0f
        }

        val issues = mutableListOf<TrackingQualityIssue>()
        if (meanLuminance < DARK_LUMINANCE_THRESHOLD) {
            issues.add(TrackingQualityIssue.TOO_DARK)
        } else if (meanLuminance > BRIGHT_LUMINANCE_THRESHOLD) {
            issues.add(TrackingQualityIssue.TOO_BRIGHT)
        }

        if (laplacianVariance < BLUR_LAPLACIAN_THRESHOLD) {
            issues.add(TrackingQualityIssue.BLURRY)
        }

        if (contrastStdDev < LOW_CONTRAST_STDDEV_THRESHOLD || edgeDensity < LOW_EDGE_DENSITY_THRESHOLD) {
            issues.add(TrackingQualityIssue.LOW_CONTRAST)
        }

        val lightingScore = when {
            meanLuminance < DARK_LUMINANCE_THRESHOLD -> (meanLuminance / DARK_LUMINANCE_THRESHOLD).coerceIn(0f, 1f)
            meanLuminance > BRIGHT_LUMINANCE_THRESHOLD -> ((255f - meanLuminance) / (255f - BRIGHT_LUMINANCE_THRESHOLD)).coerceIn(0f, 1f)
            else -> 1f
        }
        val contrastScore = (contrastStdDev / TARGET_CONTRAST_STDDEV).coerceIn(0f, 1f)
        val sharpnessScore = (laplacianVariance / TARGET_LAPLACIAN_VARIANCE).coerceIn(0f, 1f)
        val textureScore = (edgeDensity / TARGET_EDGE_DENSITY).coerceIn(0f, 1f)

        val weightedScore = (
                sharpnessScore * 45f +
                        contrastScore * 25f +
                        textureScore * 15f +
                        lightingScore * 15f
                ).roundToInt().coerceIn(0, 100)

        val finalScore = if (
            meanLuminance < EXTREME_DARK_THRESHOLD || meanLuminance > EXTREME_BRIGHT_THRESHOLD
        ) {
            weightedScore.coerceAtMost(45)
        } else {
            weightedScore
        }

        val level = when {
            finalScore >= 75 && issues.isEmpty() -> TrackingQualityLevel.EXCELLENT
            finalScore >= 50 -> TrackingQualityLevel.GOOD
            else -> TrackingQualityLevel.LOW
        }

        return TrackingQualityReport(
            score = finalScore,
            level = level,
            issues = issues
        )
    }

    private companion object {
        const val MIN_VALID_SIDE_PX = 4
        const val ANALYSIS_MAX_SIDE_PX = 180

        const val DARK_LUMINANCE_THRESHOLD = 48f
        const val BRIGHT_LUMINANCE_THRESHOLD = 215f
        const val EXTREME_DARK_THRESHOLD = 28f
        const val EXTREME_BRIGHT_THRESHOLD = 235f

        const val LOW_CONTRAST_STDDEV_THRESHOLD = 26f
        const val TARGET_CONTRAST_STDDEV = 55f

        const val BLUR_LAPLACIAN_THRESHOLD = 110f
        const val TARGET_LAPLACIAN_VARIANCE = 450f

        const val EDGE_GRADIENT_THRESHOLD = 40f
        const val LOW_EDGE_DENSITY_THRESHOLD = 0.08f
        const val TARGET_EDGE_DENSITY = 0.25f
    }
}