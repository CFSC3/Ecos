package com.app.ecos.presentation.guest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.app.ecos.core.qr.EcosQrPayload
import com.app.ecos.domain.model.GuestSession
import com.app.ecos.domain.repository.GuestAccessRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class GuestJoinMode {
    SCAN_QR,
    ENTER_CODE
}

data class GuestJoinUiState(
    val mode: GuestJoinMode = GuestJoinMode.SCAN_QR,
    val codeInput: String = "",
    val isJoining: Boolean = false,
    val errorMessage: String? = null
)

class GuestJoinViewModel(
    private val guestAccessRepository: GuestAccessRepository,
    private val clockMillis: () -> Long = System::currentTimeMillis
) : ViewModel() {

    val activeGuestSession: StateFlow<GuestSession?> = guestAccessRepository.activeGuestSession

    private val _uiState = MutableStateFlow(GuestJoinUiState())
    val uiState: StateFlow<GuestJoinUiState> = _uiState.asStateFlow()

    private var lastRejectedQrValue: String? = null
    private var lastRejectedAtMillis: Long = 0L

    fun setMode(mode: GuestJoinMode) {
        _uiState.update { it.copy(mode = mode, errorMessage = null) }
    }

    fun onCodeInputChanged(raw: String) {
        val cleaned = raw
            .uppercase()
            .filter { it in 'A'..'Z' || it in '0'..'9' }
            .take(8)

        _uiState.update { it.copy(codeInput = cleaned, errorMessage = null) }
    }

    fun onQrCodeScanned(
        rawValue: String,
        onJoined: () -> Unit
    ) {
        if (_uiState.value.isJoining) return

        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) return

        val now = clockMillis()
        if (trimmed == lastRejectedQrValue && now - lastRejectedAtMillis < QR_RETRY_COOLDOWN_MS) {
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isJoining = true, errorMessage = null) }

            guestAccessRepository.joinWithQrPayload(trimmed)
                .onSuccess {
                    lastRejectedQrValue = null
                    _uiState.update {
                        it.copy(
                            isJoining = false,
                            codeInput = "",
                            errorMessage = null
                        )
                    }
                    onJoined()
                }
                .onFailure { error ->
                    lastRejectedQrValue = trimmed
                    lastRejectedAtMillis = System.currentTimeMillis()
                    _uiState.update {
                        it.copy(
                            isJoining = false,
                            errorMessage = error.localizedMessage
                                ?: "Não foi possível validar o QR Code."
                        )
                    }
                }
        }
    }

    fun submitShareCode(onJoined: () -> Unit) {
        if (_uiState.value.isJoining) return

        val normalized = EcosQrPayload.normalizeShareCode(_uiState.value.codeInput)
        val cleanLength = normalized.replace("-", "").length
        if (cleanLength !in 6..8) {
            _uiState.update {
                it.copy(errorMessage = "Digite o código completo de 8 caracteres (ex.: XXXX-XXXX).")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isJoining = true, errorMessage = null) }

            guestAccessRepository.joinWithShareCode(normalized)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isJoining = false,
                            codeInput = "",
                            errorMessage = null
                        )
                    }
                    onJoined()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isJoining = false,
                            errorMessage = error.localizedMessage
                                ?: "Não foi possível entrar com este código."
                        )
                    }
                }
        }
    }

    fun endGuestSession() {
        viewModelScope.launch {
            guestAccessRepository.endGuestSession()
            resetForm()
        }
    }

    fun resetForm() {
        lastRejectedQrValue = null
        _uiState.value = GuestJoinUiState()
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    companion object {
        private const val QR_RETRY_COOLDOWN_MS = 2_000L

        fun factory(
            guestAccessRepository: GuestAccessRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(GuestJoinViewModel::class.java)) {
                    "ViewModel desconhecido: ${modelClass.name}"
                }
                return GuestJoinViewModel(guestAccessRepository) as T
            }
        }
    }
}