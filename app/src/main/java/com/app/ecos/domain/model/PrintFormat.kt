package com.app.ecos.domain.model

import kotlin.math.roundToInt

enum class PrintOrientation(val label: String) {
    PORTRAIT("Retrato"),
    LANDSCAPE("Paisagem")
}

enum class PrintFormat(
    val displayName: String,
    val shortLabel: String,
    val aspectRatioLabel: String,
    val widthMeters: Float,
    val heightMeters: Float,
    val totalWidthMm: Float,
    val totalHeightMm: Float,
    val imageMarginHorizontalMm: Float = 0f,
    val imageMarginTopMm: Float = 0f
) {
    FRAME_10X15(
        displayName = "Quadro Pequeno (10×15 cm)",
        shortLabel = "10×15",
        aspectRatioLabel = "2:3",
        widthMeters = 0.10f,
        heightMeters = 0.15f,
        totalWidthMm = 100f,
        totalHeightMm = 150f
    ),
    FRAME_15X21(
        displayName = "Quadro Médio (15×21 cm)",
        shortLabel = "15×21",
        aspectRatioLabel = "5:7",
        widthMeters = 0.15f,
        heightMeters = 0.21f,
        totalWidthMm = 150f,
        totalHeightMm = 210f
    ),
    FRAME_20X25(
        displayName = "Quadro Grande (20×25 cm)",
        shortLabel = "20×25",
        aspectRatioLabel = "4:5",
        widthMeters = 0.20f,
        heightMeters = 0.25f,
        totalWidthMm = 200f,
        totalHeightMm = 250f
    ),
    POLAROID(
        displayName = "Polaroid (área interna 7,9×7,9 cm)",
        shortLabel = "Polaroid",
        aspectRatioLabel = "1:1",
        widthMeters = 0.079f,
        heightMeters = 0.079f,
        totalWidthMm = 88f,
        totalHeightMm = 107f,
        imageMarginHorizontalMm = 4.5f,
        imageMarginTopMm = 4.5f
    );

    val supportsLandscape: Boolean
        get() = this != POLAROID

    val aspectRatio: Float
        get() = widthMeters / heightMeters

    val imageWidthMm: Float
        get() = widthMeters * 1_000f

    val imageHeightMm: Float
        get() = heightMeters * 1_000f

    val hasPhysicalBorder: Boolean
        get() = totalWidthMm > imageWidthMm || totalHeightMm > imageHeightMm

    fun resolveOrientation(orientation: PrintOrientation): PrintOrientation {
        return if (supportsLandscape) orientation else PrintOrientation.PORTRAIT
    }

    fun widthMeters(orientation: PrintOrientation): Float {
        return when (resolveOrientation(orientation)) {
            PrintOrientation.PORTRAIT -> widthMeters
            PrintOrientation.LANDSCAPE -> heightMeters
        }
    }

    fun heightMeters(orientation: PrintOrientation): Float {
        return when (resolveOrientation(orientation)) {
            PrintOrientation.PORTRAIT -> heightMeters
            PrintOrientation.LANDSCAPE -> widthMeters
        }
    }

    fun totalWidthMm(orientation: PrintOrientation): Float {
        return when (resolveOrientation(orientation)) {
            PrintOrientation.PORTRAIT -> totalWidthMm
            PrintOrientation.LANDSCAPE -> totalHeightMm
        }
    }

    fun totalHeightMm(orientation: PrintOrientation): Float {
        return when (resolveOrientation(orientation)) {
            PrintOrientation.PORTRAIT -> totalHeightMm
            PrintOrientation.LANDSCAPE -> totalWidthMm
        }
    }

    fun imageWidthMm(orientation: PrintOrientation): Float = widthMeters(orientation) * 1_000f

    fun imageHeightMm(orientation: PrintOrientation): Float = heightMeters(orientation) * 1_000f

    fun aspectRatio(orientation: PrintOrientation): Float =
        widthMeters(orientation) / heightMeters(orientation)

    fun shortLabel(orientation: PrintOrientation): String {
        if (resolveOrientation(orientation) == PrintOrientation.PORTRAIT) return shortLabel
        return when (this) {
            FRAME_10X15 -> "15×10"
            FRAME_15X21 -> "21×15"
            FRAME_20X25 -> "25×20"
            POLAROID -> shortLabel
        }
    }

    fun aspectRatioLabel(orientation: PrintOrientation): String {
        if (resolveOrientation(orientation) == PrintOrientation.PORTRAIT) return aspectRatioLabel
        return when (this) {
            FRAME_10X15 -> "3:2"
            FRAME_15X21 -> "7:5"
            FRAME_20X25 -> "5:4"
            POLAROID -> aspectRatioLabel
        }
    }

    fun displayName(orientation: PrintOrientation): String {
        if (resolveOrientation(orientation) == PrintOrientation.PORTRAIT) return displayName
        return when (this) {
            FRAME_10X15 -> "Quadro Pequeno Paisagem (15×10 cm)"
            FRAME_15X21 -> "Quadro Médio Paisagem (21×15 cm)"
            FRAME_20X25 -> "Quadro Grande Paisagem (25×20 cm)"
            POLAROID -> displayName
        }
    }

    fun targetImagePixelsAt(dpi: Int = 300): Pair<Int, Int> {
        return targetImagePixelsAt(PrintOrientation.PORTRAIT, dpi)
    }

    fun targetImagePixelsAt(
        orientation: PrintOrientation,
        dpi: Int = 300
    ): Pair<Int, Int> {
        val widthPx = (imageWidthMm(orientation) / MM_PER_INCH * dpi).roundToInt()
        val heightPx = (imageHeightMm(orientation) / MM_PER_INCH * dpi).roundToInt()
        return widthPx to heightPx
    }

    companion object {
        private const val MM_PER_INCH = 25.4f
    }
}