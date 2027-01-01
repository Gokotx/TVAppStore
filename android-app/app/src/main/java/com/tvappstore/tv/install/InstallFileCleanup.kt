package com.tvappstore.tv.install

import android.content.Context
import android.os.Environment
import com.tvappstore.tv.download.ApkDownloadEngine
import java.io.File

/**
 * Deletes only files owned by in-app downloads, LAN pushes and link update checks. Paths are
 * canonicalised and must live under one of those private directories.
 */
object InstallFileCleanup {
    private fun ownedDirs(context: Context): List<File> = listOfNotNull(
        File(context.cacheDir, "downloads"),
        File(context.cacheDir, "lan_install"),
        File(context.cacheDir, "link_update"),
        runCatching { context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) }.getOrNull(),
    )

    private fun isUnder(file: File, dir: File): Boolean = runCatching {
        val parent = dir.canonicalFile
        val target = file.canonicalFile
        target == parent || target.path.startsWith(parent.path + File.separator)
    }.getOrDefault(false)

    fun isOwned(context: Context, file: File): Boolean =
        ownedDirs(context).any { isUnder(file, it) }

    fun deleteOwnedFile(context: Context, path: String?) {
        if (path.isNullOrBlank()) return
        val file = runCatching { File(path) }.getOrNull() ?: return
        if (isOwned(context, file)) {
            runCatching { file.delete() }
        }
    }

    fun deleteTaskFiles(context: Context, engine: ApkDownloadEngine, taskId: String) {
        val task = engine.tasks.value[taskId] ?: return
        deleteOwnedFile(context, task.filePath)
    }

    /** Removes file:// fallback copies from the app's external Downloads directory. */
    fun cleanupExternalCopies(context: Context) {
        val dir = runCatching { context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) }.getOrNull() ?: return
        runCatching { dir.listFiles()?.forEach { child -> runCatching { child.deleteRecursively() } } }
    }

    /** Startup sweep for APKs left over from a previous process (after install, cancel or crash). */
    fun cleanupStale(context: Context) {
        for (dir in ownedDirs(context)) {
            runCatching {
                if (!dir.exists()) return@runCatching
                dir.listFiles()?.forEach { child -> runCatching { child.deleteRecursively() } }
            }
        }
    }
}
