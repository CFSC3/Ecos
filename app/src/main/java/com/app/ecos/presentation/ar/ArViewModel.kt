package com.app.ecos.presentation.ar

import android.view.Surface
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.app.ecos.core.media.PlaybackTargetRequest
import com.app.ecos.core.media.SlotStateMap
import com.app.ecos.core.media.VideoPlaybackController
import com.app.ecos.domain.model.ArTargetMedia
import com.app.ecos.domain.repository.TargetMediaRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ArViewModel(
    private val repository: TargetMediaRepository,
    private val playbackController: VideoPlaybackController
) : ViewModel() {

    val maxSimultaneousSlots: Int = playbackController.maxSlots

    private val _uiState = MutableStateFlow(ArUiState())
    val uiState: StateFlow<ArUiState> = _uiState.asStateFlow()

    private val _targets = MutableStateFlow<List<ArTargetMedia>>(emptyList())
    val targets: StateFlow<List<ArTargetMedia>> = _targets.asStateFlow()

    val slotStates: StateFlow<SlotStateMap> = playbackController.slotStates

    private var precacheJob: Job? = null
    private var lastSyncedTargetIds: List<String> = emptyList()
    private var lastAudioFocusId: String? = null

    init {
        observePlaybackState()
        observeTargets()
        loadTargets()
    }

    private fun observePlaybackState() {
        viewModelScope.launch {
            playbackController.slotStates.collect { slots ->
                _uiState.update { state ->
                    val readyCount = slots.values.count { it.isFrameReady }
                    val hasActive = state.activeTargets.isNotEmpty()
                    state.copy(
                        readyTargetCount = readyCount,
                        trackingStatus = when {
                            readyCount > 0 -> TrackingStatus.TARGET_LOCKED
                            state.errorMessage != null -> TrackingStatus.ERROR
                            else -> TrackingStatus.SCANNING
                        },
                        isPreparingVideo = hasActive && readyCount == 0
                    )
                }
            }
        }
    }

    private fun observeTargets() {
        viewModelScope.launch {
            repository.observeActiveAlbumTargets().collect { updatedTargets ->
                _targets.value = updatedTargets

                val validIds = updatedTargets.mapTo(HashSet()) { it.id }
                if (lastSyncedTargetIds.any { it !in validIds }) {
                    onScannerInactive()
                }

                startBackgroundPrecache(updatedTargets)
            }
        }
    }

    private fun loadTargets() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingTargets = true, errorMessage = null) }

            repository.loadActiveAlbumTargets()
                .onSuccess { loadedTargets ->
                    _targets.value = loadedTargets
                    startBackgroundPrecache(loadedTargets)
                    _uiState.update { state ->
                        state.copy(
                            isLoadingTargets = false,
                            trackingStatus = if (state.readyTargetCount > 0) {
                                TrackingStatus.TARGET_LOCKED
                            } else {
                                TrackingStatus.SCANNING
                            }
                        )
                    }
                }
                .onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            isLoadingTargets = false,
                            trackingStatus = TrackingStatus.ERROR,
                            errorMessage = throwable.message ?: "Não foi possível carregar as memórias."
                        )
                    }
                }
        }
    }

    private fun startBackgroundPrecache(targets: List<ArTargetMedia>) {
        precacheJob?.cancel()
        if (targets.isEmpty()) return
        precacheJob = viewModelScope.launch {
            playbackController.precache(targets.map(ArTargetMedia::video))
        }
    }

    fun onCameraPermissionChanged(granted: Boolean) {
        _uiState.update { it.copy(hasCameraPermission = granted) }
    }

    fun onSlotSurfaceChanged(slotIndex: Int, surface: Surface?) {
        playbackController.bindSlotSurface(slotIndex, surface)
    }

    fun onVisibleTargetsUpdated(
        orderedTargetIds: List<String>,
        audioFocusTargetId: String?
    ) {
        val limitedIds = orderedTargetIds.distinct().take(maxSimultaneousSlots)
        if (limitedIds == lastSyncedTargetIds && audioFocusTargetId == lastAudioFocusId) {
            return
        }

        lastSyncedTargetIds = limitedIds
        lastAudioFocusId = audioFocusTargetId

        if (limitedIds.isEmpty()) {
            onAllTargetsLost()
            return
        }

        val targetsById = _targets.value.associateBy(ArTargetMedia::id)
        val resolvedTargets = limitedIds.mapNotNull { targetsById[it] }
        if (resolvedTargets.isEmpty()) {
            onAllTargetsLost()
            return
        }

        playbackController.syncVisibleTargets(
            targets = resolvedTargets.map { PlaybackTargetRequest(it.id, it.video) },
            audioFocusTargetId = audioFocusTargetId
        )

        val readyCount = playbackController.slotStates.value.values.count { it.isFrameReady }
        _uiState.update {
            it.copy(
                activeTargets = resolvedTargets,
                readyTargetCount = readyCount,
                trackingStatus = if (readyCount > 0) TrackingStatus.TARGET_LOCKED else TrackingStatus.SCANNING,
                isPreparingVideo = readyCount == 0,
                errorMessage = null
            )
        }
    }

    fun onAllTargetsLost() {
        if (lastSyncedTargetIds.isEmpty() && _uiState.value.activeTargets.isEmpty()) return

        lastSyncedTargetIds = emptyList()
        lastAudioFocusId = null
        playbackController.pauseAll()
        _uiState.update {
            it.copy(
                trackingStatus = TrackingStatus.SCANNING,
                activeTargets = emptyList(),
                readyTargetCount = 0,
                isPreparingVideo = false
            )
        }
    }

    fun onScannerInactive() {
        lastSyncedTargetIds = emptyList()
        lastAudioFocusId = null
        playbackController.stopAndClearAll()
        _uiState.update {
            it.copy(
                trackingStatus = TrackingStatus.SCANNING,
                activeTargets = emptyList(),
                readyTargetCount = 0,
                isPreparingVideo = false
            )
        }
    }

    fun onArError(message: String) {
        _uiState.update {
            it.copy(
                trackingStatus = TrackingStatus.ERROR,
                isPreparingVideo = false,
                errorMessage = message
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        precacheJob?.cancel()
        playbackController.release()
    }

    companion object {
        fun provideFactory(
            repository: TargetMediaRepository,
            playbackController: VideoPlaybackController
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(ArViewModel::class.java)) {
                    "ViewModel desconhecido: ${modelClass.name}"
                }
                return ArViewModel(repository, playbackController) as T
            }
        }
    }
}