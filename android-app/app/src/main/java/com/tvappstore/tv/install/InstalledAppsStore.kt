package com.tvappstore.tv.install

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Cached result of the installed-app scan: package records plus decoded icons. */
data class InstalledAppsSnapshot(
    val records: List<InstalledPackageRecord> = emptyList(),
    val icons: Map<String, ImageBitmap> = emptyMap(),
    val loaded: Boolean = false,
)

/**
 * Process-wide cache of installed TV apps.
 *
 * PackageManager scans and icon decoding are the expensive part of the Installed tab;
 * they used to run on every tab switch. Now the scan happens once, stays in memory, and
 * only re-runs when the package broadcast fires or the user explicitly refreshes.
 */
class InstalledAppsStore(
    private val context: Context,
    private val installManager: InstallManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanMutex = Mutex()

    private val _state = MutableStateFlow(InstalledAppsSnapshot())
    val state: StateFlow<InstalledAppsSnapshot> = _state.asStateFlow()

    @Volatile
    private var dirty = true
    private var receiverRegistered = false

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_PACKAGE_ADDED,
                Intent.ACTION_PACKAGE_REMOVED,
                Intent.ACTION_PACKAGE_REPLACED,
                Intent.ACTION_PACKAGE_FULLY_REMOVED,
                Intent.ACTION_PACKAGE_CHANGED,
                -> dirty = true
            }
        }
    }

    /** Listens for installs/uninstalls so the next visit rescans without polling. */
    fun register() {
        if (receiverRegistered) return
        receiverRegistered = true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_FULLY_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                packageReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
    }

    /** Loads the cache if it was never loaded or a package change made it stale. */
    fun ensureLoaded() {
        if (!dirty && _state.value.loaded) return
        scope.launch { scanNow() }
    }

    /** Explicit user refresh: always rescans and refreshes icons whose version changed. */
    fun refresh() {
        dirty = true
        scope.launch { scanNow() }
    }

    fun markDirty() {
        dirty = true
    }

    private suspend fun scanNow() = scanMutex.withLock {
        if (!dirty && _state.value.loaded) return@withLock
        dirty = false
        val settingsPackages = runCatching { installManager.getSystemSettingsPackages() }
            .getOrDefault(emptySet())
        val records = runCatching { installManager.getAllInstalledPackages() }
            .getOrDefault(emptyList())
            .filter { it.packageName != context.packageName && it.packageName !in settingsPackages }
        val previous = _state.value
        val previousVersions = previous.records.associate { it.packageName to it.versionCode }
        val existingIcons = previous.icons
        val icons = HashMap<String, ImageBitmap>(records.size)
        for (record in records) {
            val pkg = record.packageName
            val cached = existingIcons[pkg]
            if (cached != null && previousVersions[pkg] == record.versionCode) {
                icons[pkg] = cached
                continue
            }
            val decoded = runCatching {
                installManager.getInstalledAppIcon(pkg)
                    ?.toBitmap(192, 192, Bitmap.Config.ARGB_8888)
                    ?.asImageBitmap()
            }.getOrNull()
            if (decoded != null) icons[pkg] = decoded
        }
        _state.value = InstalledAppsSnapshot(records = records, icons = icons, loaded = true)
    }
}
