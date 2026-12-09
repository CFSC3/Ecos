package com.app.ecos.presentation.auth

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.app.ecos.domain.model.EcosUser
import com.app.ecos.domain.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val isSigningIn: Boolean = false,
    val errorMessage: String? = null
)

class AuthViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {

    val currentUser: StateFlow<EcosUser?> = authRepository.currentUser

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun signInWithGoogle(activityContext: Context) {
        if (_uiState.value.isSigningIn) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSigningIn = true, errorMessage = null) }

            authRepository.signInWithGoogle(activityContext)
                .onSuccess {
                    _uiState.update { it.copy(isSigningIn = false, errorMessage = null) }
                }
                .onFailure { error ->
                    val isCancelled = error.message == "Login cancelado."
                    _uiState.update {
                        it.copy(
                            isSigningIn = false,
                            errorMessage = if (isCancelled) {
                                null
                            } else {
                                error.localizedMessage ?: "Não foi possível entrar com sua conta Google."
                            }
                        )
                    }
                }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            authRepository.signOut()
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            errorMessage = error.localizedMessage ?: "Não foi possível sair da conta."
                        )
                    }
                }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    companion object {
        fun factory(authRepository: AuthRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(AuthViewModel::class.java)) {
                        "ViewModel desconhecido: ${modelClass.name}"
                    }
                    return AuthViewModel(authRepository) as T
                }
            }
    }
}