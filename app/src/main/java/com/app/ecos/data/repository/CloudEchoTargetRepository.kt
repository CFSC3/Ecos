package com.app.ecos.data.repository

import android.net.Uri
import com.app.ecos.data.remote.EcosFirebasePaths
import com.app.ecos.data.remote.EcosMediaCacheManager
import com.app.ecos.domain.model.ArTargetMedia
import com.app.ecos.domain.model.MediaSource
import com.app.ecos.domain.model.PrintFormat
import com.app.ecos.domain.model.PrintOrientation
import com.app.ecos.domain.repository.AlbumRepository
import com.app.ecos.domain.repository.AuthRepository
import com.app.ecos.domain.repository.SaveTargetInput
import com.app.ecos.domain.repository.TargetMediaRepository
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@OptIn(ExperimentalCoroutinesApi::class)
class CloudEchoTargetRepository(
    private val authRepository: AuthRepository,
    private val albumRepository: AlbumRepository,
    private val mediaCacheManager: EcosMediaCacheManager,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : TargetMediaRepository {

    private val cachedTargetsById = ConcurrentHashMap<String, ArTargetMedia>()

    override fun observeActiveAlbumTargets(): Flow<List<ArTargetMedia>> {
        return combine(
            authRepository.currentUser,
            albumRepository.activeAlbumId
        ) { user, albumId ->
            user to albumId
        }.flatMapLatest { (user, albumId) ->
            if (user == null || albumId.isNullOrBlank()) {
                cachedTargetsById.clear()
                flowOf(emptyList())
            } else {
                observeRemotePhotoDocs(albumId)
                    .catch { emit(emptyList()) }
                    .mapLatest { remoteDocs ->
                    val targets = materializeTargets(albumId, remoteDocs)
                    cachedTargetsById.clear()
                    targets.forEach { cachedTargetsById[it.id] = it }
                    targets
                }
            }
        }
    }

    override suspend fun loadActiveAlbumTargets(): Result<List<ArTargetMedia>> =
        withContext(ioDispatcher) {
            runCatching {
                val user = authRepository.currentUser.value
                val albumId = albumRepository.activeAlbumId.value
                if (user == null || albumId.isNullOrBlank()) {
                    cachedTargetsById.clear()
                    return@runCatching emptyList()
                }

                val snapshot = photosCollection(albumId).get().await()
                val remoteDocs = snapshot.documents
                    .mapNotNull { it.toRemotePhotoDoc() }
                    .sortedByDescending { it.createdAtMillis }

                val targets = materializeTargets(albumId, remoteDocs)
                cachedTargetsById.clear()
                targets.forEach { cachedTargetsById[it.id] = it }
                targets
            }
        }

    override suspend fun findById(targetId: String): ArTargetMedia? {
        cachedTargetsById[targetId]?.let { return it }
        return loadActiveAlbumTargets()
            .getOrNull()
            ?.firstOrNull { it.id == targetId }
    }

    override suspend fun saveTarget(input: SaveTargetInput): Result<ArTargetMedia> =
        withContext(ioDispatcher) {
            runCatching {
                val owner = authRepository.currentUser.value
                require(owner != null && !owner.isAnonymous) {
                    "Faça login com sua conta Google para salvar fotos vivas na nuvem."
                }

                val albumId = albumRepository.activeAlbumId.value
                    ?: albumRepository.createAlbum(owner.uid, DEFAULT_ALBUM_NAME).getOrThrow().id

                val sourceTargetFile = File(input.targetImageFilePath)
                val sourceVideoFile = File(input.videoFilePath)
                require(sourceTargetFile.exists()) { "Imagem-gatilho não encontrada para upload." }
                require(sourceVideoFile.exists()) { "Vídeo otimizado não encontrado para upload." }

                val orientation = input.format.resolveOrientation(input.orientation)
                val storageFolder = EcosFirebasePaths.photoStorageFolder(
                    ownerId = owner.uid,
                    albumId = albumId,
                    photoId = input.id
                )
                val targetRef = storage.reference.child("$storageFolder/$TARGET_IMAGE_FILENAME")
                val videoRef = storage.reference.child("$storageFolder/$VIDEO_FILENAME")

                val targetMetadata = StorageMetadata.Builder()
                    .setContentType("image/jpeg")
                    .build()
                val videoMetadata = StorageMetadata.Builder()
                    .setContentType("video/mp4")
                    .build()

                var targetUploaded = false
                var videoUploaded = false

                try {
                    targetRef.putFile(Uri.fromFile(sourceTargetFile), targetMetadata).await()
                    targetUploaded = true
                    val targetDownloadUrl = targetRef.downloadUrl.await().toString()

                    videoRef.putFile(Uri.fromFile(sourceVideoFile), videoMetadata).await()
                    videoUploaded = true
                    val videoDownloadUrl = videoRef.downloadUrl.await().toString()

                    val cachedTargetFile = mediaCacheManager.cacheLocalTargetImage(
                        albumId = albumId,
                        photoId = input.id,
                        sourceFile = sourceTargetFile
                    )

                    val payload = hashMapOf<String, Any>(
                        FIELD_TITLE to input.title,
                        FIELD_FORMAT_TYPE to input.format.name,
                        FIELD_ORIENTATION to orientation.name,
                        FIELD_WIDTH_METERS to input.format.widthMeters(orientation).toDouble(),
                        FIELD_HEIGHT_METERS to input.format.heightMeters(orientation).toDouble(),
                        FIELD_ASPECT_RATIO to input.format.aspectRatioLabel(orientation),
                        FIELD_TARGET_IMAGE_URL to targetDownloadUrl,
                        FIELD_VIDEO_URL to videoDownloadUrl,
                        FIELD_FRAME_TIMESTAMP_MS to input.frameTimestampMs,
                        FIELD_CROP_RECT to mapOf(
                            "left" to input.cropRect.left.toDouble(),
                            "top" to input.cropRect.top.toDouble(),
                            "right" to input.cropRect.right.toDouble(),
                            "bottom" to input.cropRect.bottom.toDouble()
                        ),
                        FIELD_TRACKING_QUALITY_SCORE to input.trackingQualityScore,
                        FIELD_CREATED_AT to FieldValue.serverTimestamp()
                    )

                    photosCollection(albumId)
                        .document(input.id)
                        .set(payload)
                        .await()

                    syncAlbumPhotoCount(albumId)

                    val savedTarget = ArTargetMedia(
                        id = input.id,
                        title = input.title,
                        targetImage = MediaSource.LocalFile(cachedTargetFile.absolutePath),
                        video = MediaSource.RemoteUrl(videoDownloadUrl),
                        format = input.format,
                        orientation = orientation
                    )
                    cachedTargetsById[savedTarget.id] = savedTarget
                    savedTarget
                } catch (error: Throwable) {
                    if (targetUploaded) {
                        runCatching { targetRef.delete().await() }
                    }
                    if (videoUploaded) {
                        runCatching { videoRef.delete().await() }
                    }
                    if (error is CancellationException) throw error
                    throw error
                }
            }
        }

    override suspend fun deleteTarget(targetId: String): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching {
                val owner = authRepository.currentUser.value
                require(owner != null && !owner.isAnonymous) {
                    "Faça login para excluir fotos vivas."
                }

                val albumId = albumRepository.activeAlbumId.value
                    ?: error("Nenhum álbum ativo selecionado.")

                val storageFolder = EcosFirebasePaths.photoStorageFolder(
                    ownerId = owner.uid,
                    albumId = albumId,
                    photoId = targetId
                )

                runCatching {
                    storage.reference.child("$storageFolder/$TARGET_IMAGE_FILENAME").delete().await()
                }
                runCatching {
                    storage.reference.child("$storageFolder/$VIDEO_FILENAME").delete().await()
                }

                photosCollection(albumId)
                    .document(targetId)
                    .delete()
                    .await()

                syncAlbumPhotoCount(albumId)
                mediaCacheManager.evictPhoto(albumId, targetId)
                cachedTargetsById.remove(targetId)
                Unit
            }
        }

    private fun observeRemotePhotoDocs(albumId: String): Flow<List<RemotePhotoDoc>> = callbackFlow {
        val registration = photosCollection(albumId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }

                val docs = snapshot?.documents
                    ?.mapNotNull { it.toRemotePhotoDoc() }
                    ?.sortedByDescending { it.createdAtMillis }
                    .orEmpty()

                trySend(docs)
            }

        awaitClose { registration.remove() }
    }

    private suspend fun materializeTargets(
        albumId: String,
        remoteDocs: List<RemotePhotoDoc>
    ): List<ArTargetMedia> = withContext(ioDispatcher) {
        if (remoteDocs.isEmpty()) return@withContext emptyList()

        coroutineScope {
            remoteDocs.map { doc ->
                async {
                    val cachedFile = runCatching {
                        mediaCacheManager.ensureTargetImageCached(
                            albumId = albumId,
                            photoId = doc.id,
                            downloadUrl = doc.targetImageUrl
                        )
                    }.getOrNull() ?: return@async null

                    ArTargetMedia(
                        id = doc.id,
                        title = doc.title,
                        targetImage = MediaSource.LocalFile(cachedFile.absolutePath),
                        video = MediaSource.RemoteUrl(doc.videoUrl),
                        format = doc.format,
                        orientation = doc.orientation
                    )
                }
            }.awaitAll().filterNotNull()
        }
    }

    private suspend fun syncAlbumPhotoCount(albumId: String) {
        runCatching {
            val count = photosCollection(albumId).get().await().size()
            firestore
                .collection(EcosFirebasePaths.COLLECTION_ALBUMS)
                .document(albumId)
                .update(
                    mapOf(
                        FIELD_PHOTO_COUNT to count,
                        FIELD_UPDATED_AT to FieldValue.serverTimestamp()
                    )
                )
                .await()
        }
    }

    private fun photosCollection(albumId: String) = firestore
        .collection(EcosFirebasePaths.COLLECTION_ALBUMS)
        .document(albumId)
        .collection(EcosFirebasePaths.SUBCOLLECTION_PHOTOS)

    private fun DocumentSnapshot.toRemotePhotoDoc(): RemotePhotoDoc? {
        val targetUrl = getString(FIELD_TARGET_IMAGE_URL)?.takeIf { it.isNotBlank() } ?: return null
        val videoUrl = getString(FIELD_VIDEO_URL)?.takeIf { it.isNotBlank() } ?: return null

        val formatName = getString(FIELD_FORMAT_TYPE)
        val format = PrintFormat.entries.firstOrNull { it.name == formatName }
            ?: PrintFormat.FRAME_10X15

        val orientationName = getString(FIELD_ORIENTATION)
        val orientation = PrintOrientation.entries.firstOrNull { it.name == orientationName }
            ?: PrintOrientation.PORTRAIT

        val title = getString(FIELD_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: "Eco ${format.shortLabel(format.resolveOrientation(orientation))}"

        val createdAtMillis = getTimestamp(FIELD_CREATED_AT)?.toDate()?.time ?: 0L

        return RemotePhotoDoc(
            id = id,
            title = title,
            format = format,
            orientation = format.resolveOrientation(orientation),
            targetImageUrl = targetUrl,
            videoUrl = videoUrl,
            createdAtMillis = createdAtMillis
        )
    }

    private data class RemotePhotoDoc(
        val id: String,
        val title: String,
        val format: PrintFormat,
        val orientation: PrintOrientation,
        val targetImageUrl: String,
        val videoUrl: String,
        val createdAtMillis: Long
    )

    private companion object {
        const val DEFAULT_ALBUM_NAME = "Meu Álbum"
        const val TARGET_IMAGE_FILENAME = "target.jpg"
        const val VIDEO_FILENAME = "video.mp4"

        const val FIELD_TITLE = "title"
        const val FIELD_FORMAT_TYPE = "formatType"
        const val FIELD_ORIENTATION = "orientation"
        const val FIELD_WIDTH_METERS = "widthMeters"
        const val FIELD_HEIGHT_METERS = "heightMeters"
        const val FIELD_ASPECT_RATIO = "aspectRatio"
        const val FIELD_TARGET_IMAGE_URL = "targetImageUrl"
        const val FIELD_VIDEO_URL = "videoUrl"
        const val FIELD_FRAME_TIMESTAMP_MS = "frameTimestampMs"
        const val FIELD_CROP_RECT = "cropRect"
        const val FIELD_TRACKING_QUALITY_SCORE = "trackingQualityScore"
        const val FIELD_CREATED_AT = "createdAt"
        const val FIELD_PHOTO_COUNT = "photoCount"
        const val FIELD_UPDATED_AT = "updatedAt"
    }
}