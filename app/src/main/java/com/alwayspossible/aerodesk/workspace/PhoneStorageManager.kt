// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.workspace

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

data class PhoneListResult(
    val entries: List<WorkspaceEntry>,
    val restrictedNotice: String? = null,
    val error: String? = null
)

/**
 * Manages real shared Phone Storage (`/storage/emulated/0`) browsing, file operations,
 * permission checks (`MANAGE_EXTERNAL_STORAGE` on API 30+, runtime storage on API 28-29),
 * and FileProvider opening with graceful handling of Android 11+ restricted paths.
 */
class PhoneStorageManager(context: Context) {

    private val appContext = context.applicationContext

    val phoneRootDir: File
        get() = Environment.getExternalStorageDirectory()

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        } else {
            val readOk = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            val writeOk = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            readOk && writeOk
        }
    }

    fun openAllFilesSettings(): Result<Unit> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appIntent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${appContext.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching {
                appContext.startActivity(appIntent)
                true
            }.getOrDefault(false)

            if (!started) {
                val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(fallback)
            }
        } else {
            val appDetails = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", appContext.packageName, null)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(appDetails)
        }
    }

    fun resolveSafe(relPath: String): File? {
        val root = runCatching { phoneRootDir.canonicalFile }.getOrNull() ?: return null
        val clean = relPath.trim().trimStart('/')
        val candidate = if (clean.isEmpty()) root else File(root, clean)
        val target = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
        return if (target.path == root.path || target.path.startsWith(root.path + File.separator)) {
            target
        } else {
            null
        }
    }

    fun list(relPath: String): PhoneListResult {
        if (!hasAllFilesAccess()) {
            return PhoneListResult(
                entries = emptyList(),
                error = "Phone Storage permission not granted yet."
            )
        }

        val clean = relPath.trim().trim('/')
        if (isAndroidRestrictedSubpath(clean)) {
            return PhoneListResult(
                entries = emptyList(),
                restrictedNotice = "Android 11+ restricts direct access to $clean. Use 'Open Phone Folder (SAF)' if an external app folder grant is supported."
            )
        }

        val dir = resolveSafe(clean)
            ?: return PhoneListResult(entries = emptyList(), error = "Invalid phone storage path")
        if (!dir.exists() || !dir.isDirectory) {
            return PhoneListResult(entries = emptyList(), error = "Directory not found")
        }

        val rawFiles = runCatching { dir.listFiles() }.getOrNull()
            ?: return PhoneListResult(
                entries = emptyList(),
                restrictedNotice = "Folder '$clean' is protected by Android Scoped Storage or cannot be listed directly."
            )

        val rootPath = runCatching { phoneRootDir.canonicalPath }.getOrDefault(phoneRootDir.absolutePath)
        val entries = rawFiles.map { file ->
            val rel = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                .removePrefix(rootPath)
                .trimStart(File.separatorChar)
                .replace(File.separatorChar, '/')
            WorkspaceEntry(
                name = file.name,
                relativePath = rel,
                isDirectory = file.isDirectory,
                sizeBytes = if (file.isFile) file.length() else 0L,
                lastModifiedMs = file.lastModified()
            )
        }

        val notice = if (clean.equals("Android", ignoreCase = true) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            "Note: Android/data and Android/obb are restricted by Android 11+."
        } else {
            null
        }

        return PhoneListResult(entries = entries, restrictedNotice = notice)
    }

    fun createFolder(parentRelPath: String, folderName: String): Result<WorkspaceEntry> = runCatching {
        check(hasAllFilesAccess()) { "Phone Storage access required" }
        val safeName = sanitizeName(folderName)
        val parent = resolveSafe(parentRelPath) ?: error("Invalid phone storage path")
        var candidate = File(parent, safeName)
        var idx = 2
        while (candidate.exists()) {
            candidate = File(parent, "$safeName ($idx)")
            idx++
        }
        if (!candidate.mkdirs()) error("Could not create folder (restricted path?)")
        val rootPath = phoneRootDir.canonicalPath
        val rel = candidate.canonicalPath.removePrefix(rootPath)
            .trimStart(File.separatorChar)
            .replace(File.separatorChar, '/')
        WorkspaceEntry(
            name = candidate.name,
            relativePath = rel,
            isDirectory = true,
            sizeBytes = 0L,
            lastModifiedMs = candidate.lastModified()
        )
    }

    fun rename(relPath: String, newName: String): Result<Unit> = runCatching {
        check(hasAllFilesAccess()) { "Phone Storage access required" }
        val safeName = sanitizeName(newName)
        val src = resolveSafe(relPath) ?: error("Invalid path")
        if (!src.exists()) error("Item not found")
        val dest = File(src.parentFile ?: error("Missing parent"), safeName)
        if (dest.exists()) error("'$safeName' already exists")
        if (!src.renameTo(dest)) error("Rename failed")
    }

    fun copyOrMove(srcRelPath: String, destDirRelPath: String, move: Boolean): Result<Unit> = runCatching {
        check(hasAllFilesAccess()) { "Phone Storage access required" }
        val src = resolveSafe(srcRelPath) ?: error("Invalid source")
        val destDir = resolveSafe(destDirRelPath) ?: error("Invalid destination")
        if (!src.exists() || !destDir.isDirectory) error("Source or destination unavailable")
        if (destDir.canonicalPath.startsWith(src.canonicalPath + File.separator)) {
            error("Cannot place folder inside itself")
        }

        var dest = File(destDir, src.name)
        var idx = 2
        while (dest.exists()) {
            val base = src.nameWithoutExtension
            val ext = src.extension
            val nextName = if (src.isDirectory || ext.isEmpty()) "${src.name} ($idx)" else "$base ($idx).$ext"
            dest = File(destDir, nextName)
            idx++
        }

        if (move) {
            if (!src.renameTo(dest)) {
                src.copyRecursively(dest, overwrite = false)
                src.deleteRecursively()
            }
        } else {
            src.copyRecursively(dest, overwrite = false)
        }
    }

    fun deletePermanent(relPath: String): Result<Unit> = runCatching {
        check(hasAllFilesAccess()) { "Phone Storage access required" }
        val clean = relPath.trim('/')
        require(clean.isNotEmpty()) { "Cannot delete storage root" }
        val target = resolveSafe(clean) ?: error("Invalid path")
        if (!target.exists()) error("Item not found")
        if (!target.deleteRecursively()) error("Delete failed")
    }

    fun openFile(relPath: String): Result<Unit> = runCatching {
        val file = resolveSafe(relPath) ?: error("Invalid file path")
        if (!file.exists() || !file.isFile) error("File not found")
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            file
        )
        val ext = file.extension.lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(viewIntent)
    }

    private fun isAndroidRestrictedSubpath(cleanRel: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val normalized = cleanRel.lowercase()
        return normalized == "android/data" ||
            normalized.startsWith("android/data/") ||
            normalized == "android/obb" ||
            normalized.startsWith("android/obb/")
    }

    private fun sanitizeName(raw: String): String {
        val cleaned = raw.trim().replace('/', '_').replace('\\', '_')
        require(cleaned.isNotEmpty() && cleaned != "." && cleaned != "..") {
            "Invalid name"
        }
        return cleaned
    }
}
