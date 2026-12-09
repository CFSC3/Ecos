package com.app.ecos.presentation.albums

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.app.ecos.core.qr.EcosQrCodeGenerator
import com.app.ecos.core.qr.EcosQrPayload
import com.app.ecos.domain.model.EcosAlbum
import com.app.ecos.domain.model.GuestPass
import com.app.ecos.domain.repository.AlbumRepository
import com.app.ecos.domain.repository.AuthRepository
import com.app.ecos.domain.repository.GuestAccessRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AlbumQrPassModalState(
    val album: EcosAlbum,
    val pass: GuestPass? = null,
    val qrBitmap: Bitmap? = null,
    val isLoading: Boolean = true,
    val isRevoking: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

data class AlbumsUiState(
    val albums: List<EcosAlbum> = emptyList(),
    val activeAlbumId: String? = null,
    val isLoading: Boolean = true,
    val isMutating: Boolean = false,
    val errorMessage: String? = null,
    val qrPassModal: AlbumQrPassModalState? = null
) {
    val activeAlbum: EcosAlbum?
        get() = albums.firstOrNull { it.id == activeAlbumId } ?: albums.firstOrNull()
}

class AlbumsViewModel(
    private val authRepository: AuthRepository,
    private val albumRepository: AlbumRepository,
    private val guestAccessRepository: GuestAccessRepository,
    private val qrCodeGenerator: EcosQrCodeGenerator = EcosQrCodeGenerator()
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AlbumsUiState(activeAlbumId = albumRepository.activeAlbumId.value)
    )
    val uiState: StateFlow<AlbumsUiState> = _uiState.asStateFlow()

    init {
        observeActiveAlbumSelection()
        observeUserAlbums()
    }

    private fun observeActiveAlbumSelection() {
        viewModelScope.launch {
            albumRepository.activeAlbumId.collect { selectedId ->
                _uiState.update { it.copy(activeAlbumId = selectedId) }
            }
        }
    }

    private fun observeUserAlbums() {
        viewModelScope.launch {
            authRepository.currentUser.collectLatest { user ->
                if (user == null || user.isAnonymous) {
                    _uiState.value = AlbumsUiState(
                        albums = emptyList(),
                        activeAlbumId = null,
                        isLoading = false
                    )
                    return@collectLatest
                }

                _uiState.update { it.copy(isLoading = true, errorMessage = null) }

                albumRepository.observeOwnerAlbums(user.uid)
                    .catch { error ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = error.localizedMessage
                                    ?: "Não foi possível carregar seus álbuns."
                            )
                        }
                    }
                    .collect { albums ->
                        val currentActiveId = albumRepository.activeAlbumId.value
                        val resolvedActiveId = when {
                            albums.isEmpty() -> null
                            currentActiveId != null && albums.any { it.id == currentActiveId } -> currentActiveId
                            else -> albums.first().id
                        }

                        if (resolvedActiveId != currentActiveId) {
                            albumRepository.selectActiveAlbum(resolvedActiveId)
                        }

                        _uiState.update { state ->
                            val updatedModal = state.qrPassModal?.let { modal ->
                                val refreshedAlbum = albums.firstOrNull { it.id == modal.album.id }
                                if (refreshedAlbum != null) modal.copy(album = refreshedAlbum) else null
                            }

                            state.copy(
                                albums = albums,
                                activeAlbumId = resolvedActiveId,
                                isLoading = false,
                                errorMessage = null,
                                qrPassModal = updatedModal
                            )
                        }
                    }
            }
        }
    }

    fun selectAlbum(albumId: String) {
        albumRepository.selectActiveAlbum(albumId)
    }

    fun createAlbum(name: String) {
        val owner = authRepository.currentUser.value
        if (owner == null || owner.isAnonymous) {
            _uiState.update { it.copy(errorMessage = "Faça login para criar um álbum.") }
            return
        }

        runMutation("Não foi possível criar o álbum.") {
            albumRepository.createAlbum(owner.uid, name).map { Unit }
        }
    }

    fun renameAlbum(albumId: String, newName: String) {
        runMutation("Não foi possível renomear o álbum.") {
            albumRepository.renameAlbum(albumId, newName)
        }
    }

    fun setSharingEnabled(albumId: String, enabled: Boolean) {
        val previousCode = _uiState.value.albums.firstOrNull { it.id == albumId }?.shareCode
        runMutation("Não foi possível atualizar o compartilhamento.") {
            if (!enabled && !previousCode.isNullOrBlank()) {
                guestAccessRepository.revokeGuestPass(previousCode)
            }
            albumRepository.setSharingEnabled(albumId, enabled)
        }
    }

    fun regenerateShareCode(albumId: String) {
        val previousCode = _uiState.value.albums.firstOrNull { it.id == albumId }?.shareCode
        runMutation("Não foi possível gerar um novo código.") {
            if (!previousCode.isNullOrBlank()) {
                guestAccessRepository.revokeGuestPass(previousCode)
            }
            albumRepository.regenerateShareCode(albumId).map { Unit }
        }
    }

    fun deleteAlbum(albumId: String) {
        val previousCode = _uiState.value.albums.firstOrNull { it.id == albumId }?.shareCode
        runMutation("Não foi possível excluir o álbum.") {
            if (!previousCode.isNullOrBlank()) {
                guestAccessRepository.revokeGuestPass(previousCode)
            }
            albumRepository.deleteAlbum(albumId)
        }
    }

    fun openAlbumQrPass(album: EcosAlbum) {
        val owner = authRepository.currentUser.value
        if (owner == null || owner.isAnonymous) {
            _uiState.update { it.copy(errorMessage = "Faça login para gerar um QR Code de visitante.") }
            return
        }

        if (!album.isSharingEnabled) {
            _uiState.update {
                it.copy(
                    errorMessage = "Ative o compartilhamento do álbum \"${album.name}\" antes de gerar o QR Code."
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                errorMessage = null,
                qrPassModal = AlbumQrPassModalState(
                    album = album,
                    isLoading = true
                )
            )
        }

        viewModelScope.launch {
            runCatching {
                val shareCode = album.shareCode.ifBlank {
                    albumRepository.regenerateShareCode(album.id).getOrThrow()
                }

                val existingPass = guestAccessRepository
                    .getActivePassForAlbum(owner.uid, album.id, shareCode)
                    .getOrNull()

                val activePass = existingPass ?: guestAccessRepository
                    .createGuestPass(
                        hostId = owner.uid,
                        albumId = album.id,
                        shareCode = shareCode
                    )
                    .getOrThrow()

                val payload = EcosQrPayload.encode(
                    passId = activePass.passId,
                    albumId = album.id
                )
                val bitmap = qrCodeGenerator.generateBitmap(content = payload)

                activePass to bitmap
            }.onSuccess { (pass, bitmap) ->
                _uiState.update { state ->
                    val current = state.qrPassModal ?: return@update state
                    if (current.album.id != album.id) return@update state
                    state.copy(
                        qrPassModal = current.copy(
                            pass = pass,
                            qrBitmap = bitmap,
                            isLoading = false,
                            isRevoking = false,
                            errorMessage = null
                        )
                    )
                }
            }.onFailure { error ->
                _uiState.update { state ->
                    val current = state.qrPassModal ?: return@update state
                    state.copy(
                        qrPassModal = current.copy(
                            isLoading = false,
                            isRevoking = false,
                            errorMessage = error.localizedMessage
                                ?: "Não foi possível gerar o QR Code do álbum."
                        )
                    )
                }
            }
        }
    }

    fun rotateQrPass() {
        val owner = authRepository.currentUser.value ?: return
        val modal = _uiState.value.qrPassModal ?: return
        if (modal.isLoading || modal.isRevoking) return

        _uiState.update { state ->
            state.copy(
                qrPassModal = modal.copy(
                    isLoading = true,
                    statusMessage = null,
                    errorMessage = null
                )
            )
        }

        viewModelScope.launch {
            runCatching {
                val oldCode = modal.pass?.passId ?: modal.album.shareCode
                if (oldCode.isNotBlank()) {
                    guestAccessRepository.revokeGuestPass(oldCode)
                }

                val newCode = albumRepository.regenerateShareCode(modal.album.id).getOrThrow()
                val newPass = guestAccessRepository.createGuestPass(
                    hostId = owner.uid,
                    albumId = modal.album.id,
                    shareCode = newCode
                ).getOrThrow()

                val payload = EcosQrPayload.encode(
                    passId = newPass.passId,
                    albumId = modal.album.id
                )
                val bitmap = qrCodeGenerator.generateBitmap(content = payload)
                newPass to bitmap
            }.onSuccess { (newPass, bitmap) ->
                _uiState.update { state ->
                    val current = state.qrPassModal ?: return@update state
                    state.copy(
                        qrPassModal = current.copy(
                            pass = newPass,
                            qrBitmap = bitmap,
                            isLoading = false,
                            statusMessage = "Novo QR Code gerado. O convite anterior foi invalidado.",
                            errorMessage = null
                        )
                    )
                }
            }.onFailure { error ->
                _uiState.update { state ->
                    val current = state.qrPassModal ?: return@update state
                    state.copy(
                        qrPassModal = current.copy(
                            isLoading = false,
                            errorMessage = error.localizedMessage
                                ?: "Não foi possível renovar o QR Code."
                        )
                    )
                }
            }
        }
    }

    fun revokeActiveQrPass() {
        val modal = _uiState.value.qrPassModal ?: return
        val passId = modal.pass?.passId ?: modal.album.shareCode
        if (passId.isBlank() || modal.isRevoking) return

        _uiState.update { state ->
            state.copy(
                qrPassModal = modal.copy(
                    isRevoking = true,
                    statusMessage = null,
                    errorMessage = null
                )
            )
        }

        viewModelScope.launch {
            guestAccessRepository.revokeGuestPass(passId)
                .onSuccess {
                    _uiState.update { state ->
                        state.copy(qrPassModal = null)
                    }
                }
                .onFailure { error ->
                    _uiState.update { state ->
                        val current = state.qrPassModal ?: return@update state
                        state.copy(
                            qrPassModal = current.copy(
                                isRevoking = false,
                                errorMessage = error.localizedMessage
                                    ?: "Não foi possível revogar o convite."
                            )
                        )
                    }
                }
        }
    }

    fun dismissQrPassModal() {
        _uiState.update { it.copy(qrPassModal = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun runMutation(
        fallbackErrorMessage: String,
        action: suspend () -> Result<Unit>
    ) {
        if (_uiState.value.isMutating) return

        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            action()
                .onSuccess {
                    _uiState.update { it.copy(isMutating = false) }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            errorMessage = error.localizedMessage ?: fallbackErrorMessage
                        )
                    }
                }
        }
    }

    companion object {
        fun factory(
            authRepository: AuthRepository,
            albumRepository: AlbumRepository,
            guestAccessRepository: GuestAccessRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(AlbumsViewModel::class.java)) {
                    "ViewModel desconhecido: ${modelClass.name}"
                }
                return AlbumsViewModel(
                    authRepository = authRepository,
                    albumRepository = albumRepository,
                    guestAccessRepository = guestAccessRepository
                ) as T
            }
        }
    }
}