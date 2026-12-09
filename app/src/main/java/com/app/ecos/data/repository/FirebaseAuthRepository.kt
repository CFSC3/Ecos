package com.app.ecos.data.repository

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.app.ecos.data.remote.EcosFirebasePaths
import com.app.ecos.domain.model.EcosUser
import com.app.ecos.domain.repository.AuthRepository
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class FirebaseAuthRepository(
    context: Context,
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : AuthRepository {

    private val appContext = context.applicationContext
    private val credentialManager = CredentialManager.create(appContext)
    private val cleanupScope = CoroutineScope(SupervisorJob() + ioDispatcher)

    @Volatile
    private var discardingAnonymousUid: String? = null
    private var pendingCleanupJob: Job? = null

    private val _currentUser = MutableStateFlow(firebaseAuth.currentUser?.toDomain())
    override val currentUser: StateFlow<EcosUser?> = _currentUser.asStateFlow()

    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        val user = auth.currentUser
        if (user != null && user.isAnonymous && user.uid == discardingAnonymousUid) {
            _currentUser.value = null
        } else {
            _currentUser.value = user?.toDomain()
        }
    }

    init {
        firebaseAuth.addAuthStateListener(authStateListener)
    }

    override suspend fun signInWithGoogle(activityContext: Context): Result<EcosUser> {
        return runCatching {
            val webClientId = resolveWebClientId(activityContext)
            val googleOption = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleOption)
                .build()

            val credentialResponse = try {
                credentialManager.getCredential(
                    context = activityContext,
                    request = request
                )
            } catch (_: GetCredentialCancellationException) {
                throw IllegalStateException("Login cancelado.")
            } catch (error: GetCredentialException) {
                throw IllegalStateException(
                    "Não foi possível conectar com a conta Google. Verifique se o SHA-1 está cadastrado no Firebase.",
                    error
                )
            }

            val credential = credentialResponse.credential
            if (credential !is CustomCredential ||
                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                throw IllegalStateException("Tipo de credencial Google inesperado.")
            }

            val googleIdToken = try {
                GoogleIdTokenCredential.createFrom(credential.data).idToken
            } catch (error: GoogleIdTokenParsingException) {
                throw IllegalStateException("Não foi possível ler o token da conta Google.", error)
            }

            // Aguarda eventual limpeza anônima em andamento antes de autenticar a conta Google
            withTimeoutOrNull(CLEANUP_WAIT_TIMEOUT_MS) { pendingCleanupJob?.join() }

            val firebaseCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
            val authResult = firebaseAuth.signInWithCredential(firebaseCredential).await()
            val firebaseUser = authResult.user
                ?: throw IllegalStateException("Falha ao obter os dados do usuário autenticado.")

            val ecosUser = firebaseUser.toDomain()
            syncUserProfile(ecosUser)
            _currentUser.value = ecosUser
            ecosUser
        }
    }

    override suspend fun signInAnonymously(): Result<EcosUser> = runCatching {
        withTimeoutOrNull(CLEANUP_WAIT_TIMEOUT_MS) { pendingCleanupJob?.join() }

        val existing = firebaseAuth.currentUser
        if (existing != null && existing.isAnonymous && existing.uid != discardingAnonymousUid) {
            val guestUser = existing.toDomain()
            _currentUser.value = guestUser
            return@runCatching guestUser
        }

        if (existing != null && !existing.isAnonymous) {
            firebaseAuth.signOut()
        }

        val authResult = firebaseAuth.signInAnonymously().await()
        val firebaseUser = authResult.user
            ?: throw IllegalStateException("Não foi possível iniciar a sessão de visitante.")

        val guestUser = firebaseUser.toDomain()
        _currentUser.value = guestUser
        guestUser
    }

    override suspend fun signOut(): Result<Unit> = runCatching {
        val current = firebaseAuth.currentUser
        if (current != null && current.isAnonymous) {
            _currentUser.value = null
            cleanupAnonymousAccount(current)
        } else {
            firebaseAuth.signOut()
            runCatching {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }
            _currentUser.value = null
        }
    }

    override fun signOutAnonymousOnColdStart() {
        val user = firebaseAuth.currentUser
        if (user != null && user.isAnonymous) {
            discardingAnonymousUid = user.uid
            _currentUser.value = null
            pendingCleanupJob = cleanupScope.launch {
                cleanupAnonymousAccount(user)
            }
        }
    }

    private suspend fun cleanupAnonymousAccount(user: FirebaseUser) = withContext(ioDispatcher) {
        val uid = user.uid
        discardingAnonymousUid = uid
        try {
            // 1. Remove a sessão no Firestore enquanto o visitante ainda está autenticado
            withTimeoutOrNull(REMOTE_CLEANUP_TIMEOUT_MS) {
                runCatching {
                    firestore
                        .collection(EcosFirebasePaths.COLLECTION_GUEST_SESSIONS)
                        .document(uid)
                        .delete()
                        .await()
                }
            }

            // 2. Exclui o usuário anônimo do Firebase Auth (já encerra a sessão local)
            val deleted = withTimeoutOrNull(REMOTE_CLEANUP_TIMEOUT_MS) {
                runCatching {
                    user.delete().await()
                    true
                }.getOrDefault(false)
            } ?: false

            // Fallback caso o dispositivo esteja offline ou o token tenha expirado
            if (!deleted && firebaseAuth.currentUser?.uid == uid) {
                firebaseAuth.signOut()
            }
        } finally {
            if (discardingAnonymousUid == uid) {
                discardingAnonymousUid = null
            }
        }
    }

    private suspend fun syncUserProfile(user: EcosUser) = withContext(ioDispatcher) {
        val docRef = firestore
            .collection(EcosFirebasePaths.COLLECTION_USERS)
            .document(user.uid)

        val payload = hashMapOf<String, Any>(
            "displayName" to user.displayName,
            "email" to user.email,
            "updatedAt" to FieldValue.serverTimestamp()
        )

        docRef.set(payload, SetOptions.merge()).await()
    }

    private fun resolveWebClientId(context: Context): String {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        val value = if (resId != 0) context.getString(resId).trim() else ""
        require(value.isNotBlank()) {
            "ID do cliente Web não encontrado no google-services.json. Ative o provedor Google no Firebase Console e baixe o google-services.json atualizado para a pasta app/."
        }
        return value
    }

    private fun FirebaseUser.toDomain(): EcosUser = EcosUser(
        uid = uid,
        displayName = displayName?.trim().orEmpty(),
        email = email?.trim().orEmpty(),
        isAnonymous = isAnonymous
    )

    private companion object {
        const val REMOTE_CLEANUP_TIMEOUT_MS = 2_500L
        const val CLEANUP_WAIT_TIMEOUT_MS = 3_000L
    }
}