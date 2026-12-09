package com.app.ecos.core.media

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(UnstableApi::class)
class EcosVideoCache private constructor(
    appContext: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val cacheDir = File(appContext.cacheDir, CACHE_FOLDER_NAME)
    private val databaseProvider = StandaloneDatabaseProvider(appContext)
    private val simpleCache: SimpleCache = SimpleCache(
        cacheDir,
        LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
        databaseProvider
    )

    private val httpFactory = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)

    private val upstreamFactory = DefaultDataSource.Factory(appContext, httpFactory)

    val playbackDataSourceFactory: CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(simpleCache)
        .setUpstreamDataSourceFactory(upstreamFactory)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private val downloadDataSourceFactory: CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(simpleCache)
        .setUpstreamDataSourceFactory(httpFactory)

    suspend fun precacheUrls(urls: List<String>) = withContext(ioDispatcher) {
        val uniqueUrls = urls.asSequence()
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinct()
            .toList()

        for (url in uniqueUrls) {
            currentCoroutineContext().ensureActive()
            precacheSingleUrl(url)
        }
    }

    private suspend fun precacheSingleUrl(url: String) {
        val contentLength = ContentMetadata.getContentLength(simpleCache.getContentMetadata(url))
        if (contentLength != C.LENGTH_UNSET.toLong()) {
            val requiredBytes = minOf(contentLength, PRECACHE_BYTES_PER_VIDEO)
            if (simpleCache.getCachedBytes(url, 0L, requiredBytes) >= requiredBytes) {
                return
            }
        }

        val dataSpec = DataSpec.Builder()
            .setUri(Uri.parse(url))
            .setKey(url)
            .setPosition(0L)
            .setLength(PRECACHE_BYTES_PER_VIDEO)
            .build()

        val writer = CacheWriter(
            downloadDataSourceFactory.createDataSourceForDownloading(),
            dataSpec,
            null,
            null
        )

        val cancellationHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
            if (cause != null) {
                writer.cancel()
            }
        }

        try {
            writer.cache()
        } catch (_: Throwable) {
            currentCoroutineContext().ensureActive()
        } finally {
            cancellationHandle.dispose()
        }
    }

    suspend fun clearAll() = withContext(ioDispatcher) {
        runCatching {
            simpleCache.keys.toList().forEach { key ->
                simpleCache.removeResource(key)
            }
        }
        Unit
    }

    companion object {
        private const val CACHE_FOLDER_NAME = "ecos_video_cache"
        private const val MAX_CACHE_BYTES = 150L * 1024L * 1024L
        private const val PRECACHE_BYTES_PER_VIDEO = 3L * 1024L * 1024L

        @Volatile
        private var instance: EcosVideoCache? = null

        fun getInstance(context: Context): EcosVideoCache {
            return instance ?: synchronized(this) {
                instance ?: EcosVideoCache(context.applicationContext).also { instance = it }
            }
        }
    }
}