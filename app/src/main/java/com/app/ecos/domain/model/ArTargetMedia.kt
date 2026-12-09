package com.app.ecos.domain.model

data class ArTargetMedia(
    val id: String,
    val title: String,
    val targetImage: MediaSource,
    val video: MediaSource,
    val format: PrintFormat,
    val orientation: PrintOrientation = PrintOrientation.PORTRAIT
) {
    val effectiveOrientation: PrintOrientation
        get() = format.resolveOrientation(orientation)

    val physicalWidthMeters: Float
        get() = format.widthMeters(effectiveOrientation)

    val physicalHeightMeters: Float
        get() = format.heightMeters(effectiveOrientation)
}