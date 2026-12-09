package com.app.ecos.core.media

import android.view.Surface
import com.app.ecos.domain.model.MediaSource
import kotlinx.coroutines.flow.StateFlow

data class SlotPlaybackState(
    val slotIndex: Int,
    val isFrameReady: Boolean,
    val videoRotationDegrees: Int,
    val hasAudioFocus: Boolean
)

data class PlaybackTargetRequest(
    val targetId: String,
    val source: MediaSource
)

typealias SlotStateMap = kotlin.collections.Map<String, SlotPlaybackState>

interface VideoPlaybackController {
    val maxSlots: Int
    val slotStates: StateFlow<SlotStateMap>

    fun bindSlotSurface(slotIndex: Int, surface: Surface?)
    fun syncVisibleTargets(
        targets: List<PlaybackTargetRequest>,
        audioFocusTargetId: String?
    )
    fun pauseAll()
    fun stopAndClearAll()
    suspend fun precache(sources: List<MediaSource>)
    fun release()
}