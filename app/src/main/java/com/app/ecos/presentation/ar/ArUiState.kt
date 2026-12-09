package com.app.ecos.presentation.ar

import com.app.ecos.domain.model.ArTargetMedia

enum class TrackingStatus {
    SCANNING,
    TARGET_LOCKED,
    ERROR
}

data class ArUiState(
    val hasCameraPermission: Boolean = false,
    val isLoadingTargets: Boolean = true,
    val trackingStatus: TrackingStatus = TrackingStatus.SCANNING,
    val activeTargets: List<ArTargetMedia> = emptyList(),
    val readyTargetCount: Int = 0,
    val isPreparingVideo: Boolean = false,
    val errorMessage: String? = null
) {
    val isAnyVideoFrameReady: Boolean
        get() = readyTargetCount > 0
}