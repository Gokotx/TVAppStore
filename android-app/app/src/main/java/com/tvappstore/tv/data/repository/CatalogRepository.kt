package com.tvappstore.tv.data.repository

import android.content.Context
import android.util.Log
import com.tvappstore.tv.data.local.AppDao
import com.tvappstore.tv.data.local.AppEntity
import com.tvappstore.tv.data.local.FavoriteEntity
import com.tvappstore.tv.data.local.SyncStateEntity
import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.data.model.Catalog
import com.tvappstore.tv.data.model.CatalogHomeFeed
import com.tvappstore.tv.data.network.NetworkSourceHealthManager
import com.tvappstore.tv.network.MirrorResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Serializable
private data class StoredHomeFeed(
    val catalogVersion: Long,
    val feed: CatalogHomeFeed,
)

class CatalogRepository(
    private val context: Context,
    private val dao: AppDao,
    val healthManager: NetworkSourceHealthManager = NetworkSourceHealthManager(),
    private val remoteCatalogUrls: List<String> = emptyList(),
    private val mirrorResolver: MirrorResolver? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private data class DecodedApp(val rawJson: String, val app: AppEntry)
    private val decodedCache = ConcurrentHashMap<String, DecodedApp>()

    private val feedPrefs = context.getSharedPreferences(FEED_PREFS, Context.MODE_PRIVATE)
    private val dataPrefs = context.getSharedPreferences(DATA_PREFS, Context.MODE_PRIVATE)
    private val bootstrapMutex = Mutex()
    @Volatile
    private var bootstrapSeeded = false
    private val _homeFeed = MutableStateFlow(readStoredFeed()?.feed)

    /** Server-published home feed (catalog.homeFeed), persisted across launches. */
    val homeFeed: StateFlow<CatalogHomeFeed?> = _homeFeed.asStateFlow()

    fun observeApps(): Flow<List<AppEntry>> =
        dao.observeAllApps()
            .map { rows -> decodeRows(rows) }
            .flowOn(Dispatchers.Default)

    fun observeApp(id: String): Flow<AppEntry?> =
        dao.observeAppById(id)
            .map { row -> row?.let { decodeCached(it.id, it.rawJson) } }
            .flowOn(Dispatchers.Default)

    fun searchApps(query: String): Flow<List<AppEntry>> {
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) observeApps()
        else dao.searchAppsLocal(trimmed)
            .map { rows -> decodeRows(rows) }
            .flowOn(Dispatchers.Default)
    }

    fun observeFavoriteIds(): Flow<Set<String>> = dao.observeFavoriteIds().map { it.toSet() }

    suspend fun toggleFavorite(appId: String, currentlyFavorite: Boolean) {
        if (currentlyFavorite) dao.removeFavorite(appId)
        else dao.addFavorite(FavoriteEntity(appId = appId, createdAt = System.currentTimeMillis()))
    }

    suspend fun ensureBootstrapSeeded() = withContext(Dispatchers.IO) {
        if (bootstrapSeeded) return@withContext
        bootstrapMutex.withLock {
            if (bootstrapSeeded) return@withLock
            seedBootstrapCatalog()
            bootstrapSeeded = true
        }
    }

    private suspend fun seedBootstrapCatalog() {
        val raw = context.assets.open("bootstrap_catalog.json").bufferedReader().use { it.readText() }
        val catalog = json.decodeFromString<Catalog>(raw)
        storeFeed(catalog)
        val currentState = dao.getSyncState()
        val hasApps = dao.countApps() > 0
        val storedSchema = dataPrefs.getInt(KEY_DATA_SCHEMA_VERSION, 0)
        val schemaOutdated = hasApps && storedSchema < CatalogPersistence.DATA_SCHEMA_VERSION
        if (hasApps && currentState != null &&
            currentState.catalogVersion >= catalog.catalogVersion && !schemaOutdated
        ) {
            return
        }
        if (!hasApps || currentState == null || catalog.catalogVersion >= currentState.catalogVersion) {
            // Bundled catalog is current or newer: rebuild rows so newly added fields are
            // populated even when catalogVersion is unchanged (e.g. app-level versionName).
            dao.replaceCatalogApps(catalog.apps.map { it.toEntity() })
            val sameVersion = currentState != null && currentState.catalogVersion == catalog.catalogVersion
            dao.saveSyncState(
                SyncStateEntity(
                    key = "default",
                    catalogVersion = catalog.catalogVersion,
                    etag = if (sameVersion) currentState?.etag else null,
                    lastModified = if (sameVersion) currentState?.lastModified else null,
                    lastSyncedAt = System.currentTimeMillis(),
                )
            )
        } else {
            // Persisted catalog is newer than the bundled one (e.g. pulled from remote).
            // Re-encode rows with the current model and backfill derivable fields.
            val migrated = dao.getAllApps().mapNotNull { row ->
                val app = decodeApp(row.rawJson) ?: return@mapNotNull null
                val normalized = CatalogPersistence.normalizeForCurrentSchema(app)
                if (normalized == app) row
                else row.copy(rawJson = json.encodeToString(normalized))
            }
            if (migrated.isNotEmpty()) dao.upsertApps(migrated)
        }
        dataPrefs.edit().putInt(KEY_DATA_SCHEMA_VERSION, CatalogPersistence.DATA_SCHEMA_VERSION).apply()
    }

    /**
     * Non-blocking remote refresh supporting ETag / 304, mirror fallback in mainland
     * China and monotonic version check. A newer catalog also replaces the persisted
     * server-side home feed, so recommendation changes reach the UI automatically.
     * Returns Result without ever throwing to the UI layer.
     */
    suspend fun syncRemoteCatalog(): Result<Boolean> = withContext(Dispatchers.IO) {
        if (remoteCatalogUrls.isEmpty()) return@withContext Result.success(false)
        val prevState = dao.getSyncState()
        Log.i(TAG, "catalog sync start: localVersion=" + (prevState?.catalogVersion ?: 0L))
        var anySucceeded = false
        for (url in remoteCatalogUrls) {
            val sourceName = "catalog:$url"
            // A foreground open always gets one real refresh attempt. Health cooldowns
            // still record failures, but must not suppress the per-open catalog sync.
            val ordered = mirrorResolver?.orderCandidates(url)?.takeIf { it.isNotEmpty() } ?: listOf(url)
            // jsDelivr can cache branch content, so try pass-through proxies / direct first
            // and keep it as a last resort for catalog updates.
            val candidates = ordered.filterNot { it.contains("jsdelivr.net", ignoreCase = true) } +
                ordered.filter { it.contains("jsdelivr.net", ignoreCase = true) }
            var lastError: Throwable? = null
            for (candidate in candidates) {
                val start = System.currentTimeMillis()
                try {
                    val reqBuilder = Request.Builder().url(candidate)
                    prevState?.etag?.let { reqBuilder.header("If-None-Match", it) }
                    prevState?.lastModified?.let { reqBuilder.header("If-Modified-Since", it) }
                    httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        val latency = System.currentTimeMillis() - start
                        if (resp.code == 304) {
                            healthManager.recordSuccess(sourceName, latency)
                            Log.i(TAG, "catalog sync 304: version=" + (prevState?.catalogVersion ?: 0L))
                            return@withContext Result.success(false)
                        }
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        val body = resp.body?.string() ?: error("Empty catalog body")
                        val catalog = json.decodeFromString<Catalog>(body)
                        // Rollback protection (signature check added in Phase 4)
                        if (prevState != null && catalog.catalogVersion < prevState.catalogVersion) {
                            error("Catalog version rollback rejected (${catalog.catalogVersion} < ${prevState.catalogVersion})")
                        }
                        val versionChanged = prevState == null || catalog.catalogVersion > prevState.catalogVersion
                        val feedChanged = storeFeed(catalog)
                        if (versionChanged || feedChanged) {
                            dao.replaceCatalogApps(catalog.apps.map { it.toEntity() })
                        }
                        dao.saveSyncState(
                            SyncStateEntity(
                                key = "default",
                                catalogVersion = maxOf(catalog.catalogVersion, prevState?.catalogVersion ?: 0L),
                                etag = resp.header("ETag"),
                                lastModified = resp.header("Last-Modified"),
                                lastSyncedAt = System.currentTimeMillis(),
                            )
                        )
                        healthManager.recordSuccess(sourceName, latency)
                        anySucceeded = true
                        Log.i(
                            TAG,
                            "catalog sync updated: version=" + catalog.catalogVersion +
                                " apps=" + catalog.apps.size +
                                " versionChanged=" + versionChanged +
                                " feedChanged=" + feedChanged,
                        )
                        return@withContext Result.success(versionChanged || feedChanged)
                    }
                } catch (err: Throwable) {
                    lastError = err
                    Log.w(TAG, "catalog candidate failed: " + err.javaClass.simpleName + ": " + err.message)
                }
            }
            if (lastError != null) {
                healthManager.recordFailure(
                    sourceName = sourceName,
                    error = lastError.message ?: "unknown error",
                    isTimeout = lastError is SocketTimeoutException,
                )
            }
        }
        if (!anySucceeded) Log.w(TAG, "catalog sync failed: all sources failed")
        Result.success(false)
    }

    private fun readStoredFeed(): StoredHomeFeed? {
        val raw = feedPrefs.getString(KEY_HOME_FEED, null) ?: return null
        return runCatching { json.decodeFromString<StoredHomeFeed>(raw) }.getOrNull()
    }

    /** Persist the catalog's server-side home feed; returns true when it changed. */
    private fun storeFeed(catalog: Catalog): Boolean {
        val feed = catalog.homeFeed ?: return false
        val stored = readStoredFeed()
        if (stored != null && stored.catalogVersion > catalog.catalogVersion) return false
        if (stored != null && stored.catalogVersion == catalog.catalogVersion && stored.feed == feed) {
            _homeFeed.value = feed
            return false
        }
        feedPrefs.edit()
            .putString(KEY_HOME_FEED, json.encodeToString(StoredHomeFeed(catalog.catalogVersion, feed)))
            .apply()
        _homeFeed.value = feed
        return true
    }

    private fun decodeRows(rows: List<AppEntity>): List<AppEntry> =
        rows.mapNotNull { row -> decodeCached(row.id, row.rawJson) }

    private fun decodeCached(id: String, rawJson: String): AppEntry? {
        val cached = decodedCache[id]
        if (cached != null && cached.rawJson == rawJson) return cached.app
        val decoded = decodeApp(rawJson) ?: return null
        decodedCache[id] = DecodedApp(rawJson, decoded)
        return decoded
    }

    private fun decodeApp(raw: String): AppEntry? =
        runCatching { json.decodeFromString<AppEntry>(raw) }.getOrNull()

    private fun AppEntry.toEntity(): AppEntity = AppEntity(
        id = id,
        packageName = packageName,
        name = name,
        nameEn = nameEn,
        summary = summary,
        primaryCategoryId = categories.firstOrNull { it.isPrimary }?.id
            ?: categories.firstOrNull()?.id
            ?: "other",
        pinyin = pinyin,
        pinyinInitials = pinyinInitials,
        tags = tags.joinToString(" "),
        developer = developer,
        compatLevel = compatibility.level.name,
        compatScore = compatibility.score,
        compatConfidence = compatibility.confidence,
        featured = featured,
        rawJson = json.encodeToString(this),
        updatedAt = updatedAt,
    )

    private companion object {
        const val TAG = "CatalogRepository"
        const val FEED_PREFS = "catalog_home_feed"
        const val KEY_HOME_FEED = "feed_v1"
        const val DATA_PREFS = "catalog_data_state"
        const val KEY_DATA_SCHEMA_VERSION = "schema_version"
    }
}