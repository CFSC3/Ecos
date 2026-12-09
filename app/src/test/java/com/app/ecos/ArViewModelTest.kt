package com.app.ecos.presentation.ar

import android.view.Surface
import com.app.ecos.MainDispatcherRule
import com.app.ecos.core.media.PlaybackTargetRequest
import com.app.ecos.core.media.SlotPlaybackState
import com.app.ecos.core.media.SlotStateMap
import com.app.ecos.core.media.VideoPlaybackController
import com.app.ecos.domain.model.ArTargetMedia
import com.app.ecos.domain.model.MediaSource
import com.app.ecos.domain.model.PrintFormat
import com.app.ecos.domain.model.PrintOrientation
import com.app.ecos.domain.repository.SaveTargetInput
import com.app.ecos.domain.repository.TargetMediaRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ArViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val sampleTargets = (1..6).map { index ->
        ArTargetMedia(
            id = "eco_$index",
            title = "Foto $index",
            targetImage = MediaSource.Asset("targets/eco_$index.jpg"),
            video = MediaSource.Asset("videos/eco_$index.mp4"),
            format = PrintFormat.POLAROID,
            orientation = PrintOrientation.PORTRAIT
        )
    }

    @Test
    fun `onVisibleTargetsUpdated limita a 4 slots e define foco de audio no alvo mais proximo`() = runTest {
        val controller = FakePlaybackController(maxSlots = 4)
        val viewModel = ArViewModel(
            repository = FakeTargetMediaRepository(sampleTargets),
            playbackController = controller
        )

        viewModel.onVisibleTargetsUpdated(
            orderedTargetIds = listOf("eco_1", "eco_2", "eco_3", "eco_4", "eco_5", "eco_6"),
            audioFocusTargetId = "eco_2"
        )

        assertEquals(4, viewModel.uiState.value.activeTargets.size)
        assertEquals(
            listOf("eco_1", "eco_2", "eco_3", "eco_4"),
            controller.lastSyncedTargets.map(PlaybackTargetRequest::targetId)
        )
        assertEquals("eco_2", controller.lastAudioFocusTargetId)
        assertEquals(TrackingStatus.SCANNING, viewModel.uiState.value.trackingStatus)
        assertTrue(viewModel.uiState.value.isPreparingVideo)
    }

    @Test
    fun `quando primeiro frame fica pronto o estado muda para TARGET_LOCKED`() = runTest {
        val controller = FakePlaybackController(maxSlots = 4)
        val viewModel = ArViewModel(
            repository = FakeTargetMediaRepository(sampleTargets),
            playbackController = controller
        )

        viewModel.onVisibleTargetsUpdated(
            orderedTargetIds = listOf("eco_1", "eco_2"),
            audioFocusTargetId = "eco_1"
        )

        controller.emitSlotStates(
            mapOf(
                "eco_1" to SlotPlaybackState(
                    slotIndex = 0,
                    isFrameReady = true,
                    videoRotationDegrees = 0,
                    hasAudioFocus = true
                ),
                "eco_2" to SlotPlaybackState(
                    slotIndex = 1,
                    isFrameReady = false,
                    videoRotationDegrees = 90,
                    hasAudioFocus = false
                )
            )
        )

        assertEquals(1, viewModel.uiState.value.readyTargetCount)
        assertEquals(TrackingStatus.TARGET_LOCKED, viewModel.uiState.value.trackingStatus)
        assertFalse(viewModel.uiState.value.isPreparingVideo)
    }

    @Test
    fun `onAllTargetsLost pausa slots e onScannerInactive limpa tudo`() = runTest {
        val controller = FakePlaybackController(maxSlots = 4)
        val viewModel = ArViewModel(
            repository = FakeTargetMediaRepository(sampleTargets),
            playbackController = controller
        )

        viewModel.onVisibleTargetsUpdated(
            orderedTargetIds = listOf("eco_1"),
            audioFocusTargetId = "eco_1"
        )
        viewModel.onAllTargetsLost()

        assertTrue(controller.pauseAllCalls > 0)
        assertTrue(viewModel.uiState.value.activeTargets.isEmpty())
        assertEquals(TrackingStatus.SCANNING, viewModel.uiState.value.trackingStatus)

        viewModel.onScannerInactive()

        assertTrue(controller.stopAndClearAllCalls > 0)
        assertEquals(0, viewModel.uiState.value.readyTargetCount)
        assertFalse(viewModel.uiState.value.isPreparingVideo)
    }

    private class FakeTargetMediaRepository(
        initialTargets: List<ArTargetMedia>
    ) : TargetMediaRepository {

        private val flow = MutableStateFlow(initialTargets)

        override fun observeActiveAlbumTargets(): Flow<List<ArTargetMedia>> = flow

        override suspend fun loadActiveAlbumTargets(): Result<List<ArTargetMedia>> =
            Result.success(flow.value)

        override suspend fun findById(targetId: String): ArTargetMedia? =
            flow.value.firstOrNull { it.id == targetId }

        override suspend fun saveTarget(input: SaveTargetInput): Result<ArTargetMedia> {
            TODO("Not yet implemented")
        }

        override suspend fun deleteTarget(targetId: String): Result<Unit> =
            Result.success(Unit)
    }

    private class FakePlaybackController(
        override val maxSlots: Int = 4
    ) : VideoPlaybackController {

        private val _slotStates = MutableStateFlow<SlotStateMap>(emptyMap())
        override val slotStates: StateFlow<SlotStateMap> = _slotStates

        var lastSyncedTargets: List<PlaybackTargetRequest> = emptyList()
        var lastAudioFocusTargetId: String? = null
        var pauseAllCalls = 0
        var stopAndClearAllCalls = 0

        fun emitSlotStates(states: SlotStateMap) {
            _slotStates.value = states
        }

        override fun bindSlotSurface(slotIndex: Int, surface: Surface?) = Unit

        override fun syncVisibleTargets(
            targets: List<PlaybackTargetRequest>,
            audioFocusTargetId: String?
        ) {
            lastSyncedTargets = targets
            lastAudioFocusTargetId = audioFocusTargetId
        }

        override fun pauseAll() {
            pauseAllCalls++
            _slotStates.value = emptyMap()
        }

        override fun stopAndClearAll() {
            stopAndClearAllCalls++
            _slotStates.value = emptyMap()
        }

        override suspend fun precache(sources: List<MediaSource>) = Unit

        override fun release() = Unit
    }
}