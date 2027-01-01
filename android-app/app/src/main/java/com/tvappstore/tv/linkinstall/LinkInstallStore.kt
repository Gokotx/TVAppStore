package com.tvappstore.tv.linkinstall

import android.content.Context
import android.content.SharedPreferences
import com.tvappstore.tv.install.InstallManager
import com.tvappstore.tv.install.InstalledAppInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent, schema-versioned storage for link-pushed install records. Stored as one JSON
 * document in SharedPreferences; writes are committed off the main thread and corrupt entries
 * are skipped instead of crashing the app.
 */
class LinkInstallStore(
    context: Context,
    private val installManager: InstallManager? = null,
) {
    companion object {
        private const val PREFS = "link_install_records"
        private const val KEY_JSON = "records_json"
        private const val SCHEMA_VERSION = 1
        private const val MAX_RECORDS = 100
    }

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private val _records = MutableStateFlow<List<LinkInstallRecord>>(emptyList())
    val records: StateFlow<List<LinkInstallRecord>> = _records.asStateFlow()

    init {
        synchronized(lock) {
            _records.value = decode(prefs.getString(KEY_JSON, null))
        }
    }

    fun get(packageName: String): LinkInstallRecord? =
        _records.value.firstOrNull { it.packageName == packageName }

    fun recordInstalled(
        packageName: String,
        label: String?,
        versionCode: Long,
        versionName: String?,
        sourceUrl: String,
        apkUrl: String,
        apkTitle: String? = null,
        apkFileName: String? = null,
        hintVersion: String? = null,
        signatureSha256: String? = null,
    ): LinkInstallRecord? {
        if (packageName.isBlank() || sourceUrl.isBlank() || apkUrl.isBlank() || versionCode <= 0L) return null
        val now = System.currentTimeMillis()
        val updated = synchronized(lock) {
            val existing = _records.value.firstOrNull { it.packageName == packageName }
            val record = LinkInstallRecord(
                packageName = packageName,
                label = label?.trim()?.takeIf { it.isNotBlank() } ?: existing?.label ?: packageName,
                installedVersionCode = versionCode,
                installedVersionName = versionName?.takeIf { it.isNotBlank() },
                installedAt = now,
                sourceUrl = sourceUrl,
                apkUrl = apkUrl,
                apkTitle = apkTitle?.trim()?.takeIf { it.isNotBlank() } ?: existing?.apkTitle,
                apkFileName = apkFileName?.takeIf { it.isNotBlank() } ?: existing?.apkFileName,
                hintVersion = hintVersion?.takeIf { it.isNotBlank() } ?: existing?.hintVersion,
                signatureSha256 = signatureSha256?.takeIf { it.isNotBlank() } ?: existing?.signatureSha256,
            )
            val next = (listOf(record) + _records.value.filterNot { it.packageName == packageName })
                .sortedByDescending { it.installedAt }
                .take(MAX_RECORDS)
            _records.value = next
            persistLocked(next)
            record
        }
        return updated
    }

    /** Called only after strict install verification reports success for an update. */
    fun markUpdated(packageName: String, versionCode: Long, versionName: String?, apkUrl: String? = null) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            var changed = false
            val next = _records.value.map { record ->
                if (record.packageName != packageName) {
                    record
                } else {
                    changed = true
                    record.copy(
                        installedVersionCode = versionCode.coerceAtLeast(record.installedVersionCode),
                        installedVersionName = versionName?.takeIf { it.isNotBlank() } ?: record.installedVersionName,
                        installedAt = now,
                        apkUrl = apkUrl?.takeIf { it.isNotBlank() }
                            ?: record.updateApkUrl?.takeIf { it.isNotBlank() }
                            ?: record.apkUrl,
                        updateCheckedAt = 0L,
                        updateLatestVersionCode = null,
                        updateLatestVersionName = null,
                        updateApkUrl = null,
                        updateAvailable = false,
                        updateError = null,
                        updateEtag = null,
                        updateLastModified = null,
                        updateSizeBytes = null,
                        pageEtag = null,
                        pageLastModified = null,
                    )
                }
            }
            if (changed) {
                _records.value = next
                persistLocked(next)
            }
        }
    }

    fun remove(packageName: String) {
        synchronized(lock) {
            val next = _records.value.filterNot { it.packageName == packageName }
            if (next.size != _records.value.size) {
                _records.value = next
                persistLocked(next)
            }
        }
    }

    fun updateFound(
        packageName: String,
        checkedAt: Long,
        latestVersionCode: Long,
        latestVersionName: String?,
        apkUrl: String,
        etag: String?,
        lastModified: String?,
        sizeBytes: Long?,
        pageEtag: String?,
        pageLastModified: String?,
    ) {
        synchronized(lock) {
            val next = _records.value.map { record ->
                if (record.packageName != packageName || latestVersionCode <= record.installedVersionCode) {
                    record
                } else {
                    record.copy(
                        updateCheckedAt = checkedAt,
                        updateLatestVersionCode = latestVersionCode,
                        updateLatestVersionName = latestVersionName,
                        updateApkUrl = apkUrl,
                        updateAvailable = true,
                        updateError = null,
                        updateEtag = etag,
                        updateLastModified = lastModified,
                        updateSizeBytes = sizeBytes,
                        pageEtag = pageEtag ?: record.pageEtag,
                        pageLastModified = pageLastModified ?: record.pageLastModified,
                    )
                }
            }
            if (next != _records.value) {
                _records.value = next
                persistLocked(next)
            }
        }
    }

    fun updateNotFound(
        packageName: String,
        checkedAt: Long,
        pageEtag: String?,
        pageLastModified: String?,
    ) {
        synchronized(lock) {
            val next = _records.value.map { record ->
                if (record.packageName != packageName) {
                    record
                } else {
                    record.copy(
                        updateCheckedAt = checkedAt,
                        updateLatestVersionCode = null,
                        updateLatestVersionName = null,
                        updateApkUrl = null,
                        updateAvailable = false,
                        updateError = null,
                        updateEtag = null,
                        updateLastModified = null,
                        updateSizeBytes = null,
                        pageEtag = pageEtag ?: record.pageEtag,
                        pageLastModified = pageLastModified ?: record.pageLastModified,
                    )
                }
            }
            if (next != _records.value) {
                _records.value = next
                persistLocked(next)
            }
        }
    }

    /** Page returned 304: nothing changed since the last check. */
    fun markCheckFresh(
        packageName: String,
        checkedAt: Long,
        pageEtag: String?,
        pageLastModified: String?,
    ) {
        synchronized(lock) {
            val next = _records.value.map { record ->
                if (record.packageName != packageName) {
                    record
                } else {
                    record.copy(
                        updateCheckedAt = checkedAt,
                        updateError = null,
                        pageEtag = pageEtag ?: record.pageEtag,
                        pageLastModified = pageLastModified ?: record.pageLastModified,
                    )
                }
            }
            if (next != _records.value) {
                _records.value = next
                persistLocked(next)
            }
        }
    }

    fun checkFailed(packageName: String, checkedAt: Long, error: String) {
        synchronized(lock) {
            val next = _records.value.map { record ->
                if (record.packageName != packageName) {
                    record
                } else {
                    val latest = record.updateLatestVersionCode
                    val stillNewer = latest != null && latest > record.installedVersionCode
                    record.copy(
                        updateCheckedAt = checkedAt,
                        updateError = error.take(80),
                        updateAvailable = record.updateAvailable && stillNewer,
                        updateLatestVersionCode = if (stillNewer) latest else null,
                        updateLatestVersionName = if (stillNewer) record.updateLatestVersionName else null,
                        updateApkUrl = if (stillNewer) record.updateApkUrl else null,
                    )
                }
            }
            if (next != _records.value) {
                _records.value = next
                persistLocked(next)
            }
        }
    }

    /**
     * Aligns records with the device's installed packages: removes records for uninstalled apps
     * and clears an available update once the installed version catches up.
     */
    fun reconcileInstalled(installed: Map<String, InstalledAppInfo>) {
        synchronized(lock) {
            var changed = false
            val next = _records.value.mapNotNull { record ->
                val now = installed[record.packageName]
                if (now == null) {
                    changed = true
                    null
                } else {
                    val versionAdvanced = now.versionCode > record.installedVersionCode ||
                        (now.versionCode == record.installedVersionCode &&
                            !now.versionName.isNullOrBlank() &&
                            now.versionName != record.installedVersionName)
                    val latest = record.updateLatestVersionCode
                    val caughtUp = latest != null && now.versionCode >= latest
                    if (!versionAdvanced && !caughtUp) {
                        record
                    } else {
                        changed = true
                        record.copy(
                            installedVersionCode = now.versionCode,
                            installedVersionName = now.versionName ?: record.installedVersionName,
                            updateLatestVersionCode = if (caughtUp) null else record.updateLatestVersionCode,
                            updateLatestVersionName = if (caughtUp) null else record.updateLatestVersionName,
                            updateApkUrl = if (caughtUp) null else record.updateApkUrl,
                            updateAvailable = if (caughtUp) false else record.updateAvailable,
                            updateEtag = if (caughtUp) null else record.updateEtag,
                            updateLastModified = if (caughtUp) null else record.updateLastModified,
                            updateSizeBytes = if (caughtUp) null else record.updateSizeBytes,
                            updateCheckedAt = if (caughtUp) 0L else record.updateCheckedAt,
                        )
                    }
                }
            }
            if (changed) {
                _records.value = next
                persistLocked(next)
            }
        }
    }

    fun reconcileInstalledAsync(installed: Map<String, InstalledAppInfo>) {
        if (installed.isEmpty()) return
        scope.launch { reconcileInstalled(installed) }
    }

    /**
     * Reconciles against the device's live package state off the main thread. Never uses the
     * cached Installed-tab snapshot, which can be stale right after an install and would
     * otherwise delete a freshly recorded install.
     */
    fun reconcileWithDeviceAsync() {
        val manager = installManager ?: return
        scope.launch {
            val current = _records.value
            if (current.isEmpty()) return@launch
            val installed = HashMap<String, InstalledAppInfo>(current.size)
            for (record in current) {
                manager.getInstalledInfo(record.packageName)?.let { installed[record.packageName] = it }
            }
            reconcileInstalled(installed)
        }
    }

    private fun persistLocked(records: List<LinkInstallRecord>) {
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)
        val array = JSONArray()
        for (record in records) array.put(encode(record))
        root.put("records", array)
        prefs.edit().putString(KEY_JSON, root.toString()).apply()
    }

    private fun encode(record: LinkInstallRecord): JSONObject = JSONObject().apply {
        put("packageName", record.packageName)
        put("label", record.label)
        put("installedVersionCode", record.installedVersionCode)
        put("installedVersionName", record.installedVersionName ?: JSONObject.NULL)
        put("installedAt", record.installedAt)
        put("sourceUrl", record.sourceUrl)
        put("apkUrl", record.apkUrl)
        put("apkTitle", record.apkTitle ?: JSONObject.NULL)
        put("apkFileName", record.apkFileName ?: JSONObject.NULL)
        put("hintVersion", record.hintVersion ?: JSONObject.NULL)
        put("signatureSha256", record.signatureSha256 ?: JSONObject.NULL)
        put("updateCheckedAt", record.updateCheckedAt)
        put("updateLatestVersionCode", record.updateLatestVersionCode ?: JSONObject.NULL)
        put("updateLatestVersionName", record.updateLatestVersionName ?: JSONObject.NULL)
        put("updateApkUrl", record.updateApkUrl ?: JSONObject.NULL)
        put("updateAvailable", record.updateAvailable)
        put("updateError", record.updateError ?: JSONObject.NULL)
        put("updateEtag", record.updateEtag ?: JSONObject.NULL)
        put("updateLastModified", record.updateLastModified ?: JSONObject.NULL)
        put("updateSizeBytes", record.updateSizeBytes ?: JSONObject.NULL)
        put("pageEtag", record.pageEtag ?: JSONObject.NULL)
        put("pageLastModified", record.pageLastModified ?: JSONObject.NULL)
    }

    private fun decode(raw: String?): List<LinkInstallRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val root = JSONObject(raw)
            if (root.optInt("schemaVersion", 0) != SCHEMA_VERSION) return emptyList()
            val array = root.optJSONArray("records") ?: return emptyList()
            val records = ArrayList<LinkInstallRecord>(array.length())
            val seen = HashSet<String>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val record = runCatching { decodeRecord(item) }.getOrNull() ?: continue
                if (seen.add(record.packageName)) records.add(record)
            }
            records.sortedByDescending { it.installedAt }.take(MAX_RECORDS)
        }.getOrDefault(emptyList())
    }

    private fun decodeRecord(item: JSONObject): LinkInstallRecord? {
        val pkg = item.optString("packageName", "").trim()
        val source = item.optString("sourceUrl", "").trim()
        val apk = item.optString("apkUrl", "").trim()
        val code = item.optLong("installedVersionCode", 0L)
        if (pkg.isEmpty() || source.isEmpty() || apk.isEmpty() || code <= 0L) return null
        return LinkInstallRecord(
            packageName = pkg,
            label = item.optString("label", pkg).takeIf { it.isNotBlank() } ?: pkg,
            installedVersionCode = code,
            installedVersionName = item.stringOrNull("installedVersionName"),
            installedAt = item.optLong("installedAt", 0L),
            sourceUrl = source,
            apkUrl = apk,
            apkTitle = item.stringOrNull("apkTitle"),
            apkFileName = item.stringOrNull("apkFileName"),
            hintVersion = item.stringOrNull("hintVersion"),
            signatureSha256 = item.stringOrNull("signatureSha256"),
            updateCheckedAt = item.optLong("updateCheckedAt", 0L),
            updateLatestVersionCode = item.longOrNull("updateLatestVersionCode"),
            updateLatestVersionName = item.stringOrNull("updateLatestVersionName"),
            updateApkUrl = item.stringOrNull("updateApkUrl"),
            updateAvailable = item.optBoolean("updateAvailable", false),
            updateError = item.stringOrNull("updateError"),
            updateEtag = item.stringOrNull("updateEtag"),
            updateLastModified = item.stringOrNull("updateLastModified"),
            updateSizeBytes = item.longOrNull("updateSizeBytes"),
            pageEtag = item.stringOrNull("pageEtag"),
            pageLastModified = item.stringOrNull("pageLastModified"),
        )
    }

    private fun JSONObject.stringOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key, "").takeIf { it.isNotBlank() }

    private fun JSONObject.longOrNull(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key, 0L).takeIf { it > 0L }
}
