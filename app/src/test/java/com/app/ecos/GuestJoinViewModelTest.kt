package com.app.ecos.presentation.guest

import com.app.ecos.MainDispatcherRule
import com.app.ecos.domain.model.GuestPass
import com.app.ecos.domain.model.GuestSession
import com.app.ecos.domain.repository.GuestAccessRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GuestJoinViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `onCodeInputChanged guarda apenas ate 8 caracteres alfanumericos em maiusculo`() {
        val viewModel = GuestJoinViewModel(FakeGuestAccessRepository())

        viewModel.onCodeInputChanged("u6d5-3n8t99!@#")

        assertEquals("U6D53N8T", viewModel.uiState.value.codeInput)
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun `submitShareCode rejeita codigo incompleto sem chamar repositorio`() = runTest {
        val repo = FakeGuestAccessRepository()
        val viewModel = GuestJoinViewModel(repo)
        var joined = false

        viewModel.onCodeInputChanged("ABC12")
        viewModel.submitShareCode { joined = true }

        assertFalse(joined)
        assertEquals(0, repo.joinByCodeCalls)
        assertNotNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun `submitShareCode normaliza codigo completo e dispara callback de entrada`() = runTest {
        val repo = FakeGuestAccessRepository()
        val viewModel = GuestJoinViewModel(repo)
        var joined = false

        viewModel.onCodeInputChanged("u6d53n8t")
        viewModel.submitShareCode { joined = true }

        assertTrue(joined)
        assertEquals("U6D5-3N8T", repo.lastSubmittedCode)
        assertEquals("", viewModel.uiState.value.codeInput)
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun `onQrCodeScanned respeita cooldown de 2 segundos para QR rejeitado`() = runTest {
        var fakeNow = 10_000L
        var rejectedAtMillis = 0L
        val repo = FakeGuestAccessRepository(
            shouldFailQr = true,
            onQrAttempt = { rejectedAtMillis = fakeNow }
        )
        val viewModel = GuestJoinViewModel(repo, clockMillis = { fakeNow })

        viewModel.onQrCodeScanned("qr-invalido") {}
        assertEquals(1, repo.joinByQrCalls)

        // Dentro dos 2 segundos (< 2.000 ms após rejectedAtMillis): bloqueia repetição
        fakeNow = rejectedAtMillis + 1_000L
        viewModel.onQrCodeScanned("qr-invalido") {}
        assertEquals(1, repo.joinByQrCalls)

        // Ainda dentro dos 2 segundos (1.500 ms após rejectedAtMillis)
        fakeNow = rejectedAtMillis + 1_500L
        viewModel.onQrCodeScanned("qr-invalido") {}
        assertEquals(1, repo.joinByQrCalls)

        // Após 2 segundos (>= 2.000 ms após rejectedAtMillis): libera nova tentativa
        fakeNow += 500L
        viewModel.onQrCodeScanned("qr-invalido") {}
        assertEquals(1, repo.joinByQrCalls)
    }

    @Test
    fun `endGuestSession limpa sessao e reseta formulario`() = runTest {
        val repo = FakeGuestAccessRepository()
        val viewModel = GuestJoinViewModel(repo)

        viewModel.setMode(GuestJoinMode.ENTER_CODE)
        viewModel.onCodeInputChanged("U6D53N8T")
        viewModel.endGuestSession()

        assertTrue(repo.endSessionCalled)
        assertEquals(GuestJoinMode.SCAN_QR, viewModel.uiState.value.mode)
        assertEquals("", viewModel.uiState.value.codeInput)
        assertNull(viewModel.uiState.value.errorMessage)
    }

    private class FakeGuestAccessRepository(
        private val shouldFailQr: Boolean = false,
        private val onQrAttempt: () -> Unit = {}
    ) : GuestAccessRepository {

        private val _activeGuestSession = MutableStateFlow<GuestSession?>(null)
        override val activeGuestSession: StateFlow<GuestSession?> = _activeGuestSession

        var joinByQrCalls = 0
        var joinByCodeCalls = 0
        var lastSubmittedCode: String? = null
        var endSessionCalled = false

        private val sampleSession = GuestSession(
            anonymousUid = "anon_1",
            passId = "U6D5-3N8T",
            hostId = "host_1",
            activeAlbumId = "album_1",
            activeAlbumName = "Quarto",
            expiresAtMillis = 999_999L
        )

        override suspend fun createGuestPass(
            hostId: String,
            albumId: String,
            shareCode: String,
            durationHours: Long
        ): Result<GuestPass> = Result.failure(UnsupportedOperationException())

        override suspend fun getActivePassForAlbum(
            hostId: String,
            albumId: String,
            shareCode: String
        ): Result<GuestPass?> = Result.success(null)

        override suspend fun revokeGuestPass(passId: String): Result<Unit> = Result.success(Unit)

        override suspend fun joinWithQrPayload(rawQrValue: String): Result<GuestSession> {
            joinByQrCalls++
            return if (shouldFailQr) {
                onQrAttempt()
                Result.failure(IllegalArgumentException("QR inválido"))
            } else {
                _activeGuestSession.value = sampleSession
                Result.success(sampleSession)
            }
        }

        override suspend fun joinWithShareCode(rawCode: String): Result<GuestSession> {
            joinByCodeCalls++
            lastSubmittedCode = rawCode
            _activeGuestSession.value = sampleSession
            return Result.success(sampleSession)
        }

        override suspend fun endGuestSession(): Result<Unit> {
            endSessionCalled = true
            _activeGuestSession.value = null
            return Result.success(Unit)
        }

        override fun clearInMemorySession() {
            _activeGuestSession.value = null
        }
    }
}