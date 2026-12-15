package com.verbum.core.network.sync

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deterministic SHA-256 content hashing (stable across app restarts and devices).
 */
object ContentHash {
    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    fun sha256Hex(text: String): String = sha256Hex(text.toByteArray(Charsets.UTF_8))
}

/**
 * Persistent sync metadata for a single cached remote resource (LitCal year,
 * open-source prayer feed, daily Mass date, or online Bible CSV).
 */
data class ResourceSyncMetadata(
    val etag: String? = null,
    val lastModified: String? = null,
    val contentSha256: String,
    val lastCheckedAtMillis: Long,
    val lastUpdatedAtMillis: Long,
) {
    fun needsOnlineCheck(intervalMillis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean {
        return (nowMillis - lastCheckedAtMillis) >= intervalMillis
    }
}

/**
 * Result of a conditional HTTP sync check (`If-None-Match` / `If-Modified-Since` + SHA-256 diff).
 */
sealed class ConditionalFetchOutcome {
    /** Upstream returned HTTP 304 OR identical SHA-256 bytes — do NOT overwrite local cache. */
    data class NotModified(val etag: String?, val lastModified: String?) : ConditionalFetchOutcome()

    /** Upstream returned genuinely different bytes — update local cache atomically. */
    data class Updated(
        val bytes: ByteArray,
        val sha256: String,
        val etag: String?,
        val lastModified: String?,
    ) : ConditionalFetchOutcome()

    /** Network unavailable, timeout, or non-2xx/304 status — keep existing offline cache intact. */
    data class Unavailable(val statusCode: Int? = null) : ConditionalFetchOutcome()
}

/**
 * Shared durable offline storage directories in `context.filesDir/verbum_offline_cache/`
 * (NOT `context.cacheDir`, so Android never evicts 30+ day offline liturgical or prayer caches
 * under storage pressure). Includes legacy `cacheDir` lookup for transparent migration.
 */
object OfflineStoragePaths {
    fun persistentDirectory(context: Context, subfolder: String): File {
        return File(File(context.filesDir, "verbum_offline_cache"), subfolder).apply { mkdirs() }
    }

    fun legacyCacheDirectory(context: Context, subfolder: String): File {
        return File(context.cacheDir, subfolder)
    }

    fun atomicWriteBytes(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.writeBytes(bytes)
            tmp.delete()
        }
    }

    fun atomicWriteText(target: File, text: String) {
        atomicWriteBytes(target, text.toByteArray(Charsets.UTF_8))
    }
}

/**
 * Thread-safe persistent metadata registry tracking ETags, Last-Modified headers, SHA-256 hashes,
 * and last-checked timestamps so online sync only overwrites local storage when upstream content actually changed.
 */
@Singleton
class SyncMetadataStore(private val storageDir: File) {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        OfflineStoragePaths.persistentDirectory(context, "sync_meta")
    )

    private val mutex = Mutex()
    private val file: File = File(storageDir, "sync_metadata_v1.json")
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val mapAdapter = moshi.adapter<Map<String, ResourceSyncMetadata>>(
        Types.newParameterizedType(Map::class.java, String::class.java, ResourceSyncMetadata::class.java)
    )

    private var entries: MutableMap<String, ResourceSyncMetadata> = mutableMapOf()
    private var isLoaded = false

    suspend fun metadata(key: String): ResourceSyncMetadata? = mutex.withLock {
        ensureLoaded()
        entries[key]
    }

    suspend fun recordCheckedUnchanged(
        key: String,
        etag: String? = null,
        lastModified: String? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ) = mutex.withLock {
        ensureLoaded()
        val current = entries[key] ?: return@withLock
        entries[key] = current.copy(
            etag = etag?.takeIf { it.isNotBlank() } ?: current.etag,
            lastModified = lastModified?.takeIf { it.isNotBlank() } ?: current.lastModified,
            lastCheckedAtMillis = nowMillis,
        )
        persist()
    }

    suspend fun recordUpdated(
        key: String,
        sha256: String,
        etag: String? = null,
        lastModified: String? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ) = mutex.withLock {
        ensureLoaded()
        entries[key] = ResourceSyncMetadata(
            etag = etag?.takeIf { it.isNotBlank() },
            lastModified = lastModified?.takeIf { it.isNotBlank() },
            contentSha256 = sha256,
            lastCheckedAtMillis = nowMillis,
            lastUpdatedAtMillis = nowMillis,
        )
        persist()
    }

    suspend fun remove(key: String) = mutex.withLock {
        ensureLoaded()
        if (entries.remove(key) != null) {
            persist()
        }
    }

    private fun ensureLoaded() {
        if (isLoaded) return
        isLoaded = true
        if (!file.exists()) return
        val loaded = runCatching { mapAdapter.fromJson(file.readText()) }.getOrNull() ?: return
        entries = loaded.toMutableMap()
    }

    private fun persist() {
        runCatching {
            val json = mapAdapter.toJson(entries)
            OfflineStoragePaths.atomicWriteText(file, json)
        }
    }
}

/**
 * Performs conditional HTTP GET requests using stored `ETag` / `Last-Modified` headers
 * and verifies deterministic SHA-256 content hashes before signalling an update.
 */
object ConditionalHTTPFetcher {
    fun fetch(
        url: String,
        accept: String,
        extraHeaders: Map<String, String> = emptyMap(),
        existingMetadata: ResourceSyncMetadata?,
        client: OkHttpClient,
    ): ConditionalFetchOutcome {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", accept)
            .get()

        for ((header, value) in extraHeaders) {
            builder.header(header, value)
        }
        existingMetadata?.etag?.takeIf { it.isNotBlank() }?.let {
            builder.header("If-None-Match", it)
        }
        existingMetadata?.lastModified?.takeIf { it.isNotBlank() }?.let {
            builder.header("If-Modified-Since", it)
        }

        return try {
            client.newCall(builder.build()).execute().use { response ->
                val newEtag = response.header("ETag") ?: existingMetadata?.etag
                val newLastMod = response.header("Last-Modified") ?: existingMetadata?.lastModified

                if (response.code == 304) {
                    return ConditionalFetchOutcome.NotModified(etag = newEtag, lastModified = newLastMod)
                }
                if (!response.isSuccessful) {
                    return ConditionalFetchOutcome.Unavailable(statusCode = response.code)
                }
                val bytes = response.body?.bytes()
                    ?: return ConditionalFetchOutcome.Unavailable(statusCode = response.code)
                if (bytes.isEmpty()) {
                    return ConditionalFetchOutcome.Unavailable(statusCode = response.code)
                }

                val sha = ContentHash.sha256Hex(bytes)
                if (existingMetadata != null && existingMetadata.contentSha256 == sha) {
                    return ConditionalFetchOutcome.NotModified(etag = newEtag, lastModified = newLastMod)
                }

                ConditionalFetchOutcome.Updated(
                    bytes = bytes,
                    sha256 = sha,
                    etag = newEtag,
                    lastModified = newLastMod,
                )
            }
        } catch (_: Exception) {
            ConditionalFetchOutcome.Unavailable(statusCode = null)
        }
    }
}
