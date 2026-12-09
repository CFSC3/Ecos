package com.app.ecos.data.remote

import android.content.Context
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

class EcosMediaCacheManager(
    context: Context,
    private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val cacheRootDir = File(context.applicationContext.cacheDir, CACHE_ROOT_FOLDER)

    fun targetImageFile(albumId: String, photoId: String): File {
        return File(photoCacheDir(albumId, photoId), TARGET_IMAGE_FILENAME)
    }

    suspend fun cacheLocalTargetImage(
        albumId: String,
        photoId: String,
        sourceFile: File
    ): File = withContext(ioDispatcher) {
        val destination = targetImageFile(albumId, photoId)
        destination.parentFile?.mkdirs()

        val tempFile = File(destination.parentFile, "target_${System.nanoTime()}.tmp")
        try {
            sourceFile.copyTo(tempFile, overwrite = true)
            if (destination.exists()) {
                destination.delete()
            }
            if (!tempFile.renameTo(destination)) {
                tempFile.copyTo(destination, overwrite = true)
                tempFile.delete()
            }
            destination
        } catch (error: Throwable) {
            runCatching { tempFile.delete() }
            throw error
        }
    }

    suspend fun ensureTargetImageCached(
        albumId: String,
        photoId: String,
        downloadUrl: String
    ): File = withContext(ioDispatcher) {
        val destination = targetImageFile(albumId, photoId)
        if (destination.exists() && destination.length() > 0L) {
            return@withContext destination
        }

        destination.parentFile?.mkdirs()
        val tempFile = File(destination.parentFile, "target_${System.nanoTime()}.tmp")
        try {
            storage.getReferenceFromUrl(downloadUrl)
                .getFile(tempFile)
                .await()

            if (destination.exists()) {
                destination.delete()
            }
            if (!tempFile.renameTo(destination)) {
                tempFile.copyTo(destination, overwrite = true)
                tempFile.delete()
            }
            destination
        } catch (error: Throwable) {
            runCatching { tempFile.delete() }
            throw error
        }
    }

    suspend fun evictPhoto(albumId: String, photoId: String) = withContext(ioDispatcher) {
        runCatching { photoCacheDir(albumId, photoId).deleteRecursively() }
        Unit
    }

    suspend fun evictAlbum(albumId: String) = withContext(ioDispatcher) {
        runCatching { File(cacheRootDir, sanitizeSegment(albumId)).deleteRecursively() }
        Unit
    }

    suspend fun clearAll() = withContext(ioDispatcher) {
        runCatching { cacheRootDir.deleteRecursively() }
        Unit
    }

    private fun photoCacheDir(albumId: String, photoId: String): File {
        return File(
            File(cacheRootDir, sanitizeSegment(albumId)),
            sanitizeSegment(photoId)
        )
    }

    private fun sanitizeSegment(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    }

    private companion object {
        const val CACHE_ROOT_FOLDER = "ecos_cloud_cache"
        const val TARGET_IMAGE_FILENAME = "target.jpg"
    }
}