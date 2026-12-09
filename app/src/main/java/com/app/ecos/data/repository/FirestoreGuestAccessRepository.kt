package com.app.ecos.data.repository

import com.app.ecos.core.qr.EcosQrPayload
import com.app.ecos.data.remote.EcosFirebasePaths
import com.app.ecos.domain.model.GuestPass
import com.app.ecos.domain.model.GuestSession
import com.app.ecos.domain.repository.AlbumRepository
import com.app.ecos.domain.repository.AuthRepository
import com.app.ecos.domain.repository.GuestAccessRepository
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.concurrent.TimeUnit

class FirestoreGuestAccessRepository(
    private val authRepository: AuthRepository,
    private val albumRepository: AlbumRepository,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : GuestAccessRepository {

    // Mantido apenas em RAM: encerrar o processo encerra a sessão no próximo cold start
    private val _activeGuestSession = MutableStateFlow<GuestSession?>(null)
    override val activeGuestSession: StateFlow<GuestSession?> = _activeGuestSession.asStateFlow()

    override suspend fun createGuestPass(
        hostId: String,
        albumId: String,
        shareCode: String,
        durationHours: Long
    ): Result<GuestPass> = withContext(ioDispatcher) {
        runCatching {
            val normalizedCode = EcosQrPayload.normalizeShareCode(shareCode)
            require(hostId.isNotBlank()) { "Usuário não autenticado." }
            require(albumId.isNotBlank()) { "Álbum inválido." }
            require(normalizedCode.isNotBlank()) { "Código de compartilhamento inválido." }

            val nowMillis = System.currentTimeMillis()
            val expiresAtMillis = nowMillis + TimeUnit.HOURS.toMillis(durationHours.coerceAtLeast(1L))
            val expiresTimestamp = Timestamp(Date(expiresAtMillis))

            val payload = hashMapOf<String, Any>(
                FIELD_HOST_ID to hostId,
                FIELD_INITIAL_ALBUM_ID to albumId,
                FIELD_SHARE_CODE to normalizedCode,
                FIELD_ACTIVE to true,
                FIELD_CREATED_AT to FieldValue.serverTimestamp(),
                FIELD_EXPIRES_AT to expiresTimestamp
            )

            guestPassesCollection()
                .document(normalizedCode)
                .set(payload)
                .await()

            GuestPass(
                passId = normalizedCode,
                hostId = hostId,
                initialAlbumId = albumId,
                shareCode = normalizedCode,
                active = true,
                createdAtMillis = nowMillis,
                expiresAtMillis = expiresAtMillis
            )
        }
    }

    override suspend fun getActivePassForAlbum(
        hostId: String,
        albumId: String,
        shareCode: String
    ): Result<GuestPass?> = withContext(ioDispatcher) {
        runCatching {
            val normalizedCode = EcosQrPayload.normalizeShareCode(shareCode)
            if (normalizedCode.isBlank()) return@runCatching null

            val snapshot = guestPassesCollection()
                .document(normalizedCode)
                .get()
                .await()

            val pass = snapshot.toGuestPass() ?: return@runCatching null
            if (pass.hostId != hostId || pass.initialAlbumId != albumId) {
                return@runCatching null
            }

            if (pass.isUsable()) pass else null
        }
    }

    override suspend fun revokeGuestPass(passId: String): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching {
                val normalizedId = EcosQrPayload.normalizeShareCode(passId)
                if (normalizedId.isBlank()) return@runCatching

                val docRef = guestPassesCollection().document(normalizedId)
                val snapshot = docRef.get().await()
                if (snapshot.exists()) {
                    docRef.delete().await()
                }
                Unit
            }
        }

    override suspend fun joinWithQrPayload(rawQrValue: String): Result<GuestSession> {
        val parsed = EcosQrPayload.parse(rawQrValue)
            ?: return Result.failure(
                IllegalArgumentException("QR Code inválido. Escaneie um QR Code gerado pelo app Ecos.")
            )
        return joinByPassId(
            passId = parsed.passId,
            requestedAlbumId = parsed.albumId
        )
    }

    override suspend fun joinWithShareCode(rawCode: String): Result<GuestSession> {
        val normalized = EcosQrPayload.normalizeShareCode(rawCode)
        val cleanLength = normalized.replace("-", "").length
        if (cleanLength !in 6..8) {
            return Result.failure(
                IllegalArgumentException("Digite um código válido (ex.: XXXX-XXXX).")
            )
        }
        return joinByPassId(
            passId = normalized,
            requestedAlbumId = null
        )
    }

    private suspend fun joinByPassId(
        passId: String,
        requestedAlbumId: String?
    ): Result<GuestSession> = withContext(ioDispatcher) {
        runCatching {

            if (_activeGuestSession.value == null) {
                albumRepository.selectActiveAlbum(null)
            }

            val guestUser = authRepository.signInAnonymously().getOrThrow()

            val passSnapshot = guestPassesCollection()
                .document(passId)
                .get()
                .await()

            if (!passSnapshot.exists()) {
                throw IllegalStateException(
                    "Convite inválido ou revogado. Peça um novo QR Code ao anfitrião."
                )
            }

            val pass = passSnapshot.toGuestPass()
                ?: throw IllegalStateException("Dados do convite estão incompletos.")
            val expiresTimestamp = passSnapshot.getTimestamp(FIELD_EXPIRES_AT)
                ?: throw IllegalStateException("Convite sem validade definida.")

            if (!pass.active) {
                throw IllegalStateException("Este convite foi revogado pelo anfitrião.")
            }
            if (pass.isExpired()) {
                throw IllegalStateException("Este convite expirou. Peça um novo QR Code ao anfitrião.")
            }

            val targetAlbumId = requestedAlbumId?.takeIf { it.isNotBlank() } ?: pass.initialAlbumId
            val currentSession = _activeGuestSession.value
            val canReuseHostSession = currentSession != null &&
                    currentSession.anonymousUid == guestUser.uid &&
                    currentSession.hostId == pass.hostId &&
                    !currentSession.isExpired()

            // Na primeira entrada (ou troca de anfitrião/passe mais novo), registra ecos_guestSessions/{uid}
            val effectiveExpiresAtMillis = if (canReuseHostSession &&
                currentSession.expiresAtMillis >= pass.expiresAtMillis
            ) {
                currentSession.expiresAtMillis
            } else {
                val sessionPayload = hashMapOf<String, Any>(
                    FIELD_PASS_ID to pass.passId,
                    FIELD_HOST_ID to pass.hostId,
                    FIELD_CREATED_AT to FieldValue.serverTimestamp(),
                    FIELD_EXPIRES_AT to expiresTimestamp
                )
                guestSessionsCollection()
                    .document(guestUser.uid)
                    .set(sessionPayload)
                    .await()
                pass.expiresAtMillis
            }

            // Valida acesso ao álbum alvo (coberto pelas Security Rules via ecos_guestSessions)
            val albumSnapshot = firestore
                .collection(EcosFirebasePaths.COLLECTION_ALBUMS)
                .document(targetAlbumId)
                .get()
                .await()

            if (!albumSnapshot.exists()) {
                throw IllegalStateException("Álbum não encontrado.")
            }

            val albumOwnerId = albumSnapshot.getString(FIELD_OWNER_ID).orEmpty()
            val isSharingEnabled = albumSnapshot.getBoolean(FIELD_IS_SHARING_ENABLED) ?: true
            if (albumOwnerId != pass.hostId || !isSharingEnabled) {
                throw IllegalStateException("O compartilhamento deste álbum está pausado pelo anfitrião.")
            }

            val albumName = albumSnapshot.getString(FIELD_NAME)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: "Álbum compartilhado"

            val session = GuestSession(
                anonymousUid = guestUser.uid,
                passId = pass.passId,
                hostId = pass.hostId,
                activeAlbumId = targetAlbumId,
                activeAlbumName = albumName,
                expiresAtMillis = effectiveExpiresAtMillis
            )

            albumRepository.selectActiveAlbum(targetAlbumId)
            _activeGuestSession.value = session
            session
        }
    }

    override suspend fun endGuestSession(): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            _activeGuestSession.value = null
            albumRepository.selectActiveAlbum(null)
            authRepository.signOut().getOrThrow()
            Unit
        }
    }

    override fun clearInMemorySession() {
        _activeGuestSession.value = null
    }

    private fun guestPassesCollection() = firestore
        .collection(EcosFirebasePaths.COLLECTION_GUEST_PASSES)

    private fun guestSessionsCollection() = firestore
        .collection(EcosFirebasePaths.COLLECTION_GUEST_SESSIONS)

    private fun DocumentSnapshot.toGuestPass(): GuestPass? {
        val hostId = getString(FIELD_HOST_ID)?.takeIf { it.isNotBlank() } ?: return null
        val initialAlbumId = getString(FIELD_INITIAL_ALBUM_ID)?.takeIf { it.isNotBlank() } ?: return null
        val expiresAtMillis = getTimestamp(FIELD_EXPIRES_AT)?.toDate()?.time ?: return null
        val createdAtMillis = getTimestamp(FIELD_CREATED_AT)?.toDate()?.time ?: 0L
        val active = getBoolean(FIELD_ACTIVE) ?: false
        val shareCode = getString(FIELD_SHARE_CODE)?.takeIf { it.isNotBlank() } ?: id

        return GuestPass(
            passId = id,
            hostId = hostId,
            initialAlbumId = initialAlbumId,
            shareCode = shareCode,
            active = active,
            createdAtMillis = createdAtMillis,
            expiresAtMillis = expiresAtMillis
        )
    }

    private companion object {
        const val FIELD_HOST_ID = "hostId"
        const val FIELD_INITIAL_ALBUM_ID = "initialAlbumId"
        const val FIELD_SHARE_CODE = "shareCode"
        const val FIELD_ACTIVE = "active"
        const val FIELD_CREATED_AT = "createdAt"
        const val FIELD_EXPIRES_AT = "expiresAt"
        const val FIELD_PASS_ID = "passId"
        const val FIELD_OWNER_ID = "ownerId"
        const val FIELD_IS_SHARING_ENABLED = "isSharingEnabled"
        const val FIELD_NAME = "name"
    }
}