package com.app.ecos.data.repository

import android.content.Context
import com.app.ecos.data.remote.EcosMediaCacheManager
import com.google.firebase.storage.FirebaseStorage
import com.app.ecos.data.remote.EcosFirebasePaths
import com.app.ecos.domain.model.EcosAlbum
import com.app.ecos.domain.repository.AlbumRepository
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.SecureRandom


class FirestoreAlbumRepository(
context: Context,
private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
private val mediaCacheManager: EcosMediaCacheManager = EcosMediaCacheManager(context),
private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : AlbumRepository {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _activeAlbumId = MutableStateFlow(prefs.getString(KEY_ACTIVE_ALBUM_ID, null))
    override val activeAlbumId: StateFlow<String?> = _activeAlbumId.asStateFlow()

    private val secureRandom = SecureRandom()

    override fun observeOwnerAlbums(ownerId: String): Flow<List<EcosAlbum>> = callbackFlow {
        val registration = firestore
            .collection(EcosFirebasePaths.COLLECTION_ALBUMS)
            .whereEqualTo(FIELD_OWNER_ID, ownerId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }

                val albums = snapshot?.documents
                    ?.mapNotNull { it.toDomainAlbum() }
                    ?.sortedByDescending { it.updatedAtMillis }
                    .orEmpty()

                trySend(albums)
            }

        awaitClose { registration.remove() }
    }

    override fun selectActiveAlbum(albumId: String?) {
        _activeAlbumId.value = albumId
        prefs.edit().apply {
            if (albumId.isNullOrBlank()) {
                remove(KEY_ACTIVE_ALBUM_ID)
            } else {
                putString(KEY_ACTIVE_ALBUM_ID, albumId)
            }
        }.apply()
    }

    override suspend fun createAlbum(ownerId: String, name: String): Result<EcosAlbum> =
        withContext(ioDispatcher) {
            runCatching {
                val cleanName = name.trim()
                require(cleanName.isNotBlank()) { "Digite um nome para o álbum." }
                require(cleanName.length <= MAX_ALBUM_NAME_LENGTH) {
                    "O nome do álbum pode ter no máximo $MAX_ALBUM_NAME_LENGTH caracteres."
                }

                val docRef = firestore
                    .collection(EcosFirebasePaths.COLLECTION_ALBUMS)
                    .document()

                val shareCode = generateShareCode()
                val now = System.currentTimeMillis()

                val payload = hashMapOf<String, Any>(
                    FIELD_OWNER_ID to ownerId,
                    FIELD_NAME to cleanName,
                    FIELD_SHARE_CODE to shareCode,
                    FIELD_IS_SHARING_ENABLED to true,
                    FIELD_PHOTO_COUNT to 0,
                    FIELD_CREATED_AT to FieldValue.serverTimestamp(),
                    FIELD_UPDATED_AT to FieldValue.serverTimestamp()
                )

                docRef.set(payload).await()
                selectActiveAlbum(docRef.id)

                EcosAlbum(
                    id = docRef.id,
                    ownerId = ownerId,
                    name = cleanName,
                    shareCode = shareCode,
                    isSharingEnabled = true,
                    photoCount = 0,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            }
        }

    override suspend fun renameAlbum(albumId: String, newName: String): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching {
                val cleanName = newName.trim()
                require(cleanName.isNotBlank()) { "Digite um nome válido para o álbum." }
                require(cleanName.length <= MAX_ALBUM_NAME_LENGTH) {
                    "O nome do álbum pode ter no máximo $MAX_ALBUM_NAME_LENGTH caracteres."
                }

                firestore
                    .collection(EcosFirebasePaths.COLLECTION_ALBUMS)
                    .document(albumId)
                    .update(
                        mapOf(
                            FIELD_NAME to cleanName,
                            FIELD_UPDATED_AT to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
                Unit
            }
        }

    override suspend fun setSharingEnabled(albumId: String, enabled: Boolean): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching {
                firestore
                    .collection(EcosFirebasePaths.COLLECTION_ALBUMS)
                    .document(albumId)
                    .update(
                        mapOf(
                            FIELD_IS_SHARING_ENABLED to enabled,
                            FIELD_UPDATED_AT to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
                Unit
            }
        }

    override suspend fun regenerateShareCode(albumId: String): Result<String> =
        withContext(ioDispatcher) {
            runCatching {
                val newCode = generateShareCode()
                firestore
                    .collection(EcosFirebasePaths.COLLECTION_ALBUMS)
                    .document(albumId)
                    .update(
                        mapOf(
                            FIELD_SHARE_CODE to newCode,
                            FIELD_UPDATED_AT to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
                newCode
            }
        }

    override suspend fun deleteAlbum(albumId: String): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching {
                val albumRef = firestore
                    .collection(EcosFirebasePaths.COLLECTION_ALBUMS)
                    .document(albumId)

                val albumSnapshot = albumRef.get().await()
                val ownerId = albumSnapshot.getString(FIELD_OWNER_ID)

                val photosSnapshot = albumRef
                    .collection(EcosFirebasePaths.SUBCOLLECTION_PHOTOS)
                    .get()
                    .await()

                if (!photosSnapshot.isEmpty) {
                    if (!ownerId.isNullOrBlank()) {
                        photosSnapshot.documents.forEach { photoDoc ->
                            val folder = EcosFirebasePaths.photoStorageFolder(
                                ownerId = ownerId,
                                albumId = albumId,
                                photoId = photoDoc.id
                            )
                            runCatching {
                                storage.reference.child("$folder/target.jpg").delete().await()
                            }
                            runCatching {
                                storage.reference.child("$folder/video.mp4").delete().await()
                            }
                        }
                    }

                    photosSnapshot.documents.chunked(BATCH_DELETE_LIMIT).forEach { chunk ->
                        val batch = firestore.batch()
                        chunk.forEach { photoDoc -> batch.delete(photoDoc.reference) }
                        batch.commit().await()
                    }
                }

                albumRef.delete().await()
                mediaCacheManager.evictAlbum(albumId)

                if (_activeAlbumId.value == albumId) {
                    selectActiveAlbum(null)
                }
                Unit
            }
        }

    private fun DocumentSnapshot.toDomainAlbum(): EcosAlbum? {
        val ownerId = getString(FIELD_OWNER_ID) ?: return null
        val name = getString(FIELD_NAME)?.takeIf { it.isNotBlank() } ?: return null
        val now = System.currentTimeMillis()
        val createdAt = getTimestamp(FIELD_CREATED_AT)?.toDate()?.time ?: now
        val updatedAt = getTimestamp(FIELD_UPDATED_AT)?.toDate()?.time ?: createdAt

        return EcosAlbum(
            id = id,
            ownerId = ownerId,
            name = name,
            shareCode = getString(FIELD_SHARE_CODE).orEmpty(),
            isSharingEnabled = getBoolean(FIELD_IS_SHARING_ENABLED) ?: true,
            photoCount = getLong(FIELD_PHOTO_COUNT)?.toInt() ?: 0,
            createdAtMillis = createdAt,
            updatedAtMillis = updatedAt
        )
    }

    private fun generateShareCode(): String {
        val raw = buildString(SHARE_CODE_RAW_LENGTH) {
            repeat(SHARE_CODE_RAW_LENGTH) {
                append(SHARE_CODE_ALPHABET[secureRandom.nextInt(SHARE_CODE_ALPHABET.length)])
            }
        }
        return "${raw.substring(0, 4)}-${raw.substring(4, 8)}"
    }

    private companion object {
        const val PREFS_NAME = "ecos_album_prefs"
        const val KEY_ACTIVE_ALBUM_ID = "active_album_id"

        const val FIELD_OWNER_ID = "ownerId"
        const val FIELD_NAME = "name"
        const val FIELD_SHARE_CODE = "shareCode"
        const val FIELD_IS_SHARING_ENABLED = "isSharingEnabled"
        const val FIELD_PHOTO_COUNT = "photoCount"
        const val FIELD_CREATED_AT = "createdAt"
        const val FIELD_UPDATED_AT = "updatedAt"

        const val MAX_ALBUM_NAME_LENGTH = 40
        const val SHARE_CODE_RAW_LENGTH = 8
        const val SHARE_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        const val BATCH_DELETE_LIMIT = 400
    }
}