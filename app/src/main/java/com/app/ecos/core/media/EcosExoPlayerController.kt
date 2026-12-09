package com.app.ecos.core.media

import android.content.Context
import android.net.Uri
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.app.ecos.domain.model.MediaSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class EcosExoPlayerController(
    context: Context,
    private val videoCache: EcosVideoCache = EcosVideoCache.getInstance(context),
    override val maxSlots: Int = DEFAULT_MAX_SLOTS
) : VideoPlaybackController {

    private val appContext = context.applicationContext

    private val _slotStates = MutableStateFlow<SlotStateMap>(emptyMap())
    override val slotStates: StateFlow<SlotStateMap> = _slotStates.asStateFlow()

    private val slots = List(maxSlots) { index -> PlayerSlot(index) }
    private var currentAudioFocusTargetId: String? = null

    override fun bindSlotSurface(slotIndex: Int, surface: Surface?) {
        val slot = slots.getOrNull(slotIndex) ?: return
        slot.bindSurface(surface)
        publishSlotStates()
    }

    override fun syncVisibleTargets(
        targets: List<PlaybackTargetRequest>,
        audioFocusTargetId: String?
    ) {
        val limitedTargets = targets.take(maxSlots)
        val visibleIds = limitedTargets.mapTo(HashSet()) { it.targetId }
        currentAudioFocusTargetId = audioFocusTargetId

        // 1. Pausa e libera slots de fotos que saíram da câmera
        slots.forEach { slot ->
            val assignedId = slot.assignedTargetId
            if (assignedId != null && assignedId !in visibleIds) {
                slot.unassignAndPause()
            }
        }

        // 2. Mantém no mesmo slot as fotos que continuam visíveis e aloca slots para as novas
        limitedTargets.forEach { request ->
            val alreadyAssigned = slots.firstOrNull { it.assignedTargetId == request.targetId }
            val slot = alreadyAssigned
                ?: slots.firstOrNull { it.assignedTargetId == null && it.activeSource == request.source }
                ?: slots.firstOrNull { it.assignedTargetId == null }
                ?: return@forEach

            val hasAudio = request.targetId == audioFocusTargetId
            slot.assignAndPlay(
                targetId = request.targetId,
                source = request.source,
                volume = if (hasAudio) 1f else 0f
            )
        }

        // 3. Atualiza volume de todos os slots ativos conforme o foco de áudio
        applyAudioFocus()
        publishSlotStates()
    }

    override fun pauseAll() {
        slots.forEach { it.unassignAndPause() }
        currentAudioFocusTargetId = null
        publishSlotStates()
    }

    override fun stopAndClearAll() {
        slots.forEach { it.stopAndClear() }
        currentAudioFocusTargetId = null
        publishSlotStates()
    }

    override suspend fun precache(sources: List<MediaSource>) {
        val remoteUrls = sources
            .filterIsInstance<MediaSource.RemoteUrl>()
            .map(MediaSource.RemoteUrl::url)
        if (remoteUrls.isNotEmpty()) {
            videoCache.precacheUrls(remoteUrls)
        }
    }

    override fun release() {
        slots.forEach { it.release() }
        currentAudioFocusTargetId = null
        _slotStates.value = emptyMap()
    }

    private fun applyAudioFocus() {
        val focusId = currentAudioFocusTargetId
        slots.forEach { slot ->
            val assignedId = slot.assignedTargetId
            val shouldPlayAudio = assignedId != null && assignedId == focusId
            slot.setVolume(if (shouldPlayAudio) 1f else 0f)
        }
    }

    private fun publishSlotStates() {
        val focusId = currentAudioFocusTargetId
        val nextMap = LinkedHashMap<String, SlotPlaybackState>(maxSlots)
        slots.forEach { slot ->
            val targetId = slot.assignedTargetId ?: return@forEach
            nextMap[targetId] = SlotPlaybackState(
                slotIndex = slot.index,
                isFrameReady = slot.isCurrentSourceRendered,
                videoRotationDegrees = slot.videoRotationDegrees,
                hasAudioFocus = targetId == focusId
            )
        }
        _slotStates.value = nextMap
    }

    private inner class PlayerSlot(val index: Int) {
        var assignedTargetId: String? = null
            private set
        var activeSource: MediaSource? = null
            private set
        var videoRotationDegrees: Int = 0
            private set
        private var renderedSource: MediaSource? = null
        private var boundSurface: Surface? = null
        private var player: ExoPlayer? = null

        val isCurrentSourceRendered: Boolean
            get() = activeSource != null && renderedSource == activeSource

        private val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                videoRotationDegrees = resolveVideoRotationDegrees(fallbackUnapplied = 0)
                publishSlotStates()
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoRotationDegrees = resolveVideoRotationDegrees(
                    fallbackUnapplied = videoSize.unappliedRotationDegrees
                )
                publishSlotStates()
            }

            override fun onRenderedFirstFrame() {
                val expected = activeSource ?: return
                if (player?.currentMediaItem?.mediaId == expected.mediaId()) {
                    renderedSource = expected
                    publishSlotStates()
                }
            }
        }

        fun bindSurface(surface: Surface?) {
            boundSurface = surface
            if (surface == null) {
                renderedSource = null
            }
            player?.setVideoSurface(surface)
        }

        @OptIn(UnstableApi::class)
        fun assignAndPlay(targetId: String, source: MediaSource, volume: Float) {
            assignedTargetId = targetId
            val exo = ensurePlayer()
            exo.volume = volume

            if (activeSource == source && exo.playbackState != Player.STATE_IDLE) {
                if (!exo.isPlaying) {
                    exo.play()
                }
                return
            }

            activeSource = source
            renderedSource = null
            videoRotationDegrees = 0

            val itemBuilder = MediaItem.Builder()
                .setUri(source.toAndroidUri())
                .setMediaId(source.mediaId())

            if (source is MediaSource.RemoteUrl) {
                itemBuilder.setCustomCacheKey(source.url)
            }

            exo.stop()
            exo.clearMediaItems()
            exo.setMediaItem(itemBuilder.build())
            exo.prepare()
            exo.playWhenReady = true
        }

        fun setVolume(volume: Float) {
            player?.volume = volume
        }

        fun unassignAndPause() {
            assignedTargetId = null
            player?.pause()
        }

        fun stopAndClear() {
            assignedTargetId = null
            activeSource = null
            renderedSource = null
            videoRotationDegrees = 0
            player?.let {
                it.stop()
                it.clearMediaItems()
            }
        }

        fun release() {
            assignedTargetId = null
            activeSource = null
            renderedSource = null
            boundSurface = null
            player?.let {
                it.removeListener(listener)
                it.setVideoSurface(null)
                it.release()
            }
            player = null
        }

        @OptIn(UnstableApi::class)
        private fun ensurePlayer(): ExoPlayer {
            player?.let { return it }

            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    MIN_BUFFER_MS,
                    MAX_BUFFER_MS,
                    BUFFER_FOR_PLAYBACK_MS,
                    BUFFER_AFTER_REBUFFER_MS
                )
                .build()

            val mediaSourceFactory = DefaultMediaSourceFactory(videoCache.playbackDataSourceFactory)

            return ExoPlayer.Builder(appContext)
                .setMediaSourceFactory(mediaSourceFactory)
                .setLoadControl(loadControl)
                .build()
                .also { created ->
                    created.repeatMode = Player.REPEAT_MODE_ONE
                    created.addListener(listener)
                    boundSurface?.let { created.setVideoSurface(it) }
                    player = created
                }
        }

        @OptIn(UnstableApi::class)
        private fun resolveVideoRotationDegrees(fallbackUnapplied: Int): Int {
            val exo = player ?: return fallbackUnapplied
            val formatRotation = exo.videoFormat?.rotationDegrees
                ?: exo.currentTracks.groups
                    .asSequence()
                    .filter { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
                    .flatMap { group ->
                        (0 until group.length).asSequence().map { group.getTrackFormat(it) }
                    }
                    .firstOrNull()
                    ?.rotationDegrees
                ?: 0

            val effective = if (formatRotation != 0) formatRotation else fallbackUnapplied
            return ((effective % 360) + 360) % 360
        }
    }

    private fun MediaSource.toAndroidUri(): Uri = when (this) {
        is MediaSource.Asset -> Uri.parse("asset:///$relativePath")
        is MediaSource.LocalFile -> Uri.fromFile(File(absolutePath))
        is MediaSource.RemoteUrl -> Uri.parse(url)
    }

    private fun MediaSource.mediaId(): String = when (this) {
        is MediaSource.Asset -> "asset:$relativePath"
        is MediaSource.LocalFile -> "file:$absolutePath"
        is MediaSource.RemoteUrl -> "remote:$url"
    }

    private companion object {
        const val DEFAULT_MAX_SLOTS = 4
        const val MIN_BUFFER_MS = 1_500
        const val MAX_BUFFER_MS = 5_000
        const val BUFFER_FOR_PLAYBACK_MS = 300
        const val BUFFER_AFTER_REBUFFER_MS = 500
    }
}