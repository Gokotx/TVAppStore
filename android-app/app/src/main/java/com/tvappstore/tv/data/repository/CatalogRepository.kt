package com.tvappstore.tv.data.repository

import android.content.Context
import com.tvappstore.tv.data.local.AppDao
import com.tvappstore.tv.data.local.AppEntity
import com.tvappstore.tv.data.local.FavoriteEntity
import com.tvappstore.tv.data.local.SyncStateEntity
import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.data.model.Catalog
import com.tvappstore.tv.data.network.NetworkSourceHealthManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class CatalogRepository(
    private val context: Context,
    private val dao: AppDao,
    val healthManager: NetworkSourceHealthManager = NetworkSourceHealthManager(),
    private val remoteCatalogUrls: List<String> = emptyList(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private data class DecodedApp(val rawJson: String, val app: AppEntry)
    private val decodedCache = ConcurrentHashMap<String, DecodedApp>()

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
        val raw = context.assets.open("bootstrap_catalog.json").bufferedReader().use { it.readText() }
        val catalog = json.decodeFromString<Catalog>(raw)
        val currentState = dao.getSyncState()
        val hasApps = dao.countApps() > 0
        if (hasApps && currentState != null && currentState.catalogVersion >= catalog.catalogVersion) {
            return@withContext
        }
        dao.replaceCatalogApps(catalog.apps.map { it.toEntity() })
        dao.saveSyncState(
            SyncStateEntity(
                key = "default",
                catalogVersion = catalog.catalogVersion,
                etag = null,
                lastModified = null,
                lastSyncedAt = System.currentTimeMillis(),
            )
        )
    }

    /**
     * Non-blocking remote refresh supporting ETag / 304 and monotonic version check.
     * Returns Result without ever throwing to the UI layer.
     */
    suspend fun syncRemoteCatalog(): Result<Boolean> = withContext(Dispatchers.IO) {
        if (remoteCatalogUrls.isEmpty()) return@withContext Result.success(false)
        val prevState = dao.getSyncState()
        for (url in remoteCatalogUrls) {
            val sourceName = "catalog:$url"
            if (healthManager.getHealth(sourceName).isInCooldown) continue
            val start = System.currentTimeMillis()
            runCatching {
                val reqBuilder = Request.Builder().url(url)
                prevState?.etag?.let { reqBuilder.header("If-None-Match", it) }
                prevState?.lastModified?.let { reqBuilder.header("If-Modified-Since", it) }
                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val latency = System.currentTimeMillis() - start
                    if (resp.code == 304) {
                        healthManager.recordSuccess(sourceName, latency)
                        return@withContext Result.success(false)
                    }
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body?.string() ?: error("Empty catalog body")
                    val catalog = json.decodeFromString<Catalog>(body)
                    // Rollback protection (signature check added in Phase 4)
                    if (prevState != null && catalog.catalogVersion < prevState.catalogVersion) {
                        error("Catalog version rollback rejected (${catalog.catalogVersion} < ${prevState.catalogVersion})")
                    }
                    dao.replaceCatalogApps(catalog.apps.map { it.toEntity() })
                    dao.saveSyncState(
                        SyncStateEntity(
                            key = "default",
                            catalogVersion = catalog.catalogVersion,
                            etag = resp.header("ETag"),
                            lastModified = resp.header("Last-Modified"),
                            lastSyncedAt = System.currentTimeMillis(),
                        )
                    )
                    healthManager.recordSuccess(sourceName, latency)
                    return@withContext Result.success(true)
                }
            }.onFailure { err ->
                healthManager.recordFailure(
                    sourceName = sourceName,
                    error = err.message ?: "unknown error",
                    isTimeout = err is SocketTimeoutException,
                )
            }
        }
        Result.success(false)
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
}