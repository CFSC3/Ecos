package com.app.ecos.domain.model

data class NormalizedCropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    init {
        require(left in 0f..1f && right in 0f..1f) {
            "As coordenadas horizontais do recorte devem estar entre 0.0 e 1.0."
        }
        require(top in 0f..1f && bottom in 0f..1f) {
            "As coordenadas verticais do recorte devem estar entre 0.0 e 1.0."
        }
        require(right > left && bottom > top) {
            "O recorte precisa ter largura e altura maiores que zero."
        }
    }

    val width: Float
        get() = right - left

    val height: Float
        get() = bottom - top

    val centerX: Float
        get() = (left + right) / 2f

    val centerY: Float
        get() = (top + bottom) / 2f

    companion object {
        val Full = NormalizedCropRect(
            left = 0f,
            top = 0f,
            right = 1f,
            bottom = 1f
        )

        fun centeredForAspectRatio(
            sourceWidth: Int,
            sourceHeight: Int,
            targetAspectRatio: Float,
            zoom: Float = 1f,
            panX: Float = 0f,
            panY: Float = 0f
        ): NormalizedCropRect {
            if (sourceWidth <= 0 || sourceHeight <= 0 || targetAspectRatio <= 0f) {
                return Full
            }

            val sourceAspectRatio = sourceWidth.toFloat() / sourceHeight.toFloat()

            val baseWidth: Float
            val baseHeight: Float
            if (sourceAspectRatio > targetAspectRatio) {
                baseHeight = 1f
                baseWidth = (targetAspectRatio / sourceAspectRatio).coerceIn(0.05f, 1f)
            } else {
                baseWidth = 1f
                baseHeight = (sourceAspectRatio / targetAspectRatio).coerceIn(0.05f, 1f)
            }

            val safeZoom = zoom.coerceIn(1f, 4f)
            val cropWidth = (baseWidth / safeZoom).coerceIn(0.05f, 1f)
            val cropHeight = (baseHeight / safeZoom).coerceIn(0.05f, 1f)

            val maxOffsetX = (1f - cropWidth) / 2f
            val maxOffsetY = (1f - cropHeight) / 2f

            val targetCenterX = 0.5f + panX.coerceIn(-1f, 1f) * maxOffsetX
            val targetCenterY = 0.5f + panY.coerceIn(-1f, 1f) * maxOffsetY

            val left = (targetCenterX - cropWidth / 2f).coerceIn(0f, 1f - cropWidth)
            val top = (targetCenterY - cropHeight / 2f).coerceIn(0f, 1f - cropHeight)
            val right = (left + cropWidth).coerceAtMost(1f)
            val bottom = (top + cropHeight).coerceAtMost(1f)

            return NormalizedCropRect(
                left = left,
                top = top,
                right = right,
                bottom = bottom
            )
        }
    }
}