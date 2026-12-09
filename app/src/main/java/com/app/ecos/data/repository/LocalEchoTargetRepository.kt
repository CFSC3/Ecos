package com.app.ecos.data.repository

import android.content.Context
import com.app.ecos.domain.model.ArTargetMedia
import com.app.ecos.domain.model.MediaSource
import com.app.ecos.domain.model.NormalizedCropRect
import com.app.ecos.domain.model.PrintFormat
import com.app.ecos.domain.model.PrintOrientation
import com.app.ecos.domain.repository.SaveTargetInput
import com.app.ecos.domain.repository.TargetMediaRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class LocalEchoTargetRepository(
    context: Context,
    private val includeBundledSample: Boolean = true,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : TargetMediaRepository {

    private data class StoredTargetRecord(
        val id: String,
        val title: String,
        val format: PrintFormat,
        val orientation: PrintOrientation,
        val targetImageFilePath: String,
        val videoFilePath: String,
        val frameTimestampMs: Long,
        val cropRect: NormalizedCropRect,
        val trackingQualityScore: Int,
        val createdAtMillis: Long
    ) {
        fun toDomain(): ArTargetMedia = ArTargetMedia(
            id = id,
            title = title,
            targetImage = MediaSource.LocalFile(targetImageFilePath),
            video = MediaSource.LocalFile(videoFilePath),
            format = format,
            orientation = format.resolveOrientation(orientation)
        )
    }

    private val targetsRootDir: File = File(context.applicationContext.filesDir, TARGETS_DIR_NAME)
    private val catalogFile: File = File(targetsRootDir, CATALOG_FILE_NAME)
    private val mutex = Mutex()

    @Volatile
    private var hasLoadedFromDisk: Boolean = false
    private val targetsFlow = MutableStateFlow<List<ArTargetMedia>>(emptyList())

    private val bundledSamples: List<ArTargetMedia> = if (includeBundledSample) {
        listOf(
            ArTargetMedia(
                id = "eco_teste_01",
                title = "Memória de Teste",
                targetImage = MediaSource.Asset("targets/foto_teste.png"),
                video = MediaSource.Asset("videos/video_teste.mp4"),
                format = PrintFormat.FRAME_10X15,
                orientation = PrintOrientation.PORTRAIT
            )
        )
    } else {
        emptyList()
    }

    fun createTargetDirectory(targetId: String): File {
        return File(targetsRootDir, targetId).apply { mkdirs() }
    }

    override fun observeActiveAlbumTargets(): Flow<List<ArTargetMedia>> {
        return targetsFlow.onStart {
            if (!hasLoadedFromDisk) {
                loadActiveAlbumTargets()
            }
        }
    }

    override suspend fun loadActiveAlbumTargets(): Result<List<ArTargetMedia>> =
        withContext(ioDispatcher) {
            runCatching {
                mutex.withLock {
                    val persisted = readRecordsLocked()
                    val combined = combineTargets(persisted)
                    targetsFlow.value = combined
                    hasLoadedFromDisk = true
                    combined
                }
            }
        }

    override suspend fun findById(targetId: String): ArTargetMedia? {
        if (!hasLoadedFromDisk) {
            loadActiveAlbumTargets()
        }
        return targetsFlow.value.firstOrNull { it.id == targetId }
    }

    override suspend fun saveTarget(input: SaveTargetInput): Result<ArTargetMedia> =
        withContext(ioDispatcher) {
            runCatching {
                val sourceImage = File(input.targetImageFilePath)
                val sourceVideo = File(input.videoFilePath)

                require(sourceImage.exists() && sourceImage.length() > 0L) {
                    "A imagem-gatilho não foi encontrada para salvar a foto viva."
                }
                require(sourceVideo.exists() && sourceVideo.length() > 0L) {
                    "O vídeo processado não foi encontrado para salvar a foto viva."
                }

                mutex.withLock {
                    val targetDir = createTargetDirectory(input.id)
                    val storedImage = ensureStoredFile(sourceImage, File(targetDir, TARGET_IMAGE_NAME))
                    val storedVideo = ensureStoredFile(sourceVideo, File(targetDir, VIDEO_FILE_NAME))
                    val resolvedOrientation = input.format.resolveOrientation(input.orientation)

                    val record = StoredTargetRecord(
                        id = input.id,
                        title = input.title.trim().ifBlank { "Foto Viva" },
                        format = input.format,
                        orientation = resolvedOrientation,
                        targetImageFilePath = storedImage.absolutePath,
                        videoFilePath = storedVideo.absolutePath,
                        frameTimestampMs = input.frameTimestampMs,
                        cropRect = input.cropRect,
                        trackingQualityScore = input.trackingQualityScore,
                        createdAtMillis = System.currentTimeMillis()
                    )

                    val currentRecords = readRecordsLocked()
                        .filterNot { it.id == record.id }
                        .toMutableList()
                    currentRecords.add(0, record)

                    writeRecordsLocked(currentRecords)

                    val combined = combineTargets(currentRecords)
                    targetsFlow.value = combined
                    hasLoadedFromDisk = true

                    record.toDomain()
                }
            }
        }

    override suspend fun deleteTarget(targetId: String): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching {
                mutex.withLock {
                    val currentRecords = readRecordsLocked()
                    val updatedRecords = currentRecords.filterNot { it.id == targetId }

                    if (updatedRecords.size != currentRecords.size) {
                        writeRecordsLocked(updatedRecords)
                        File(targetsRootDir, targetId).deleteRecursively()
                    }

                    targetsFlow.value = combineTargets(updatedRecords)
                    hasLoadedFromDisk = true
                }
            }
        }

    private fun combineTargets(records: List<StoredTargetRecord>): List<ArTargetMedia> {
        return records.map(StoredTargetRecord::toDomain) + bundledSamples
    }

    private fun ensureStoredFile(source: File, destination: File): File {
        if (source.canonicalPath == destination.canonicalPath) {
            return destination
        }
        destination.parentFile?.mkdirs()
        source.copyTo(destination, overwrite = true)
        return destination
    }

    private fun readRecordsLocked(): List<StoredTargetRecord> {
        if (!catalogFile.exists()) return emptyList()

        val rawJson = runCatching { catalogFile.readText() }.getOrNull()
        if (rawJson.isNullOrBlank()) return emptyList()

        val array = runCatching { JSONArray(rawJson) }.getOrNull() ?: return emptyList()
        val result = ArrayList<StoredTargetRecord>(array.length())

        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val parsed = parseRecord(item) ?: continue

            val imageExists = File(parsed.targetImageFilePath).exists()
            val videoExists = File(parsed.videoFilePath).exists()
            if (imageExists && videoExists) {
                result.add(parsed)
            }
        }

        return result.sortedByDescending(StoredTargetRecord::createdAtMillis)
    }

    private fun writeRecordsLocked(records: List<StoredTargetRecord>) {
        targetsRootDir.mkdirs()
        val array = JSONArray()
        records.forEach { record ->
            array.put(serializeRecord(record))
        }

        val tempFile = File(targetsRootDir, "$CATALOG_FILE_NAME.tmp")
        tempFile.writeText(array.toString(2))
        if (!tempFile.renameTo(catalogFile)) {
            tempFile.copyTo(catalogFile, overwrite = true)
            tempFile.delete()
        }
    }

    private fun serializeRecord(record: StoredTargetRecord): JSONObject {
        val cropJson = JSONObject().apply {
            put("left", record.cropRect.left.toDouble())
            put("top", record.cropRect.top.toDouble())
            put("right", record.cropRect.right.toDouble())
            put("bottom", record.cropRect.bottom.toDouble())
        }

        return JSONObject().apply {
            put("id", record.id)
            put("title", record.title)
            put("format", record.format.name)
            put("orientation", record.orientation.name)
            put("targetImageFilePath", record.targetImageFilePath)
            put("videoFilePath", record.videoFilePath)
            put("frameTimestampMs", record.frameTimestampMs)
            put("cropRect", cropJson)
            put("trackingQualityScore", record.trackingQualityScore)
            put("createdAtMillis", record.createdAtMillis)
        }
    }

    private fun parseRecord(json: JSONObject): StoredTargetRecord? {
        val id = json.optString("id").takeIf(String::isNotBlank) ?: return null
        val formatName = json.optString("format")
        val format = PrintFormat.entries.firstOrNull { it.name == formatName } ?: return null
        val orientationName = json.optString("orientation")
        val orientation = PrintOrientation.entries.firstOrNull { it.name == orientationName }
            ?: PrintOrientation.PORTRAIT
        val imagePath = json.optString("targetImageFilePath").takeIf(String::isNotBlank) ?: return null
        val videoPath = json.optString("videoFilePath").takeIf(String::isNotBlank) ?: return null

        val cropJson = json.optJSONObject("cropRect")
        val cropRect = if (cropJson != null) {
            runCatching {
                NormalizedCropRect(
                    left = cropJson.optDouble("left", 0.0).toFloat(),
                    top = cropJson.optDouble("top", 0.0).toFloat(),
                    right = cropJson.optDouble("right", 1.0).toFloat(),
                    bottom = cropJson.optDouble("bottom", 1.0).toFloat()
                )
            }.getOrDefault(NormalizedCropRect.Full)
        } else {
            NormalizedCropRect.Full
        }

        return StoredTargetRecord(
            id = id,
            title = json.optString("title", "Foto Viva"),
            format = format,
            orientation = format.resolveOrientation(orientation),
            targetImageFilePath = imagePath,
            videoFilePath = videoPath,
            frameTimestampMs = json.optLong("frameTimestampMs", 0L),
            cropRect = cropRect,
            trackingQualityScore = json.optInt("trackingQualityScore", 0).coerceIn(0, 100),
            createdAtMillis = json.optLong("createdAtMillis", 0L)
        )
    }

    private companion object {
        const val TARGETS_DIR_NAME = "ecos_targets"
        const val CATALOG_FILE_NAME = "catalog.json"
        const val TARGET_IMAGE_NAME = "target.jpg"
        const val VIDEO_FILE_NAME = "video.mp4"
    }
}