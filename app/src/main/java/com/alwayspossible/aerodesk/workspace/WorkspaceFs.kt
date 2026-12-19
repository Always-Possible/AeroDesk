// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.workspace

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import org.json.JSONObject
import java.io.File

data class WorkspaceEntry(
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val originalPath: String? = null
)

data class SafEntry(
    val name: String,
    val documentId: String,
    val isDirectory: Boolean,
    val sizeBytes: Long
)

/**
 * Manages AeroDesk's real app-private Windows-style workspace filesystem
 * (`filesDir/desktop-fs/{Desktop,Documents,Downloads,Pictures,RecycleBin}`)
 * and optional SAF folder browsing via DocumentsContract.
 */
class WorkspaceFs(context: Context) {

    private val appContext = context.applicationContext
    val rootDir: File = File(appContext.filesDir, "desktop-fs")
    private val recycleMetaFile = File(rootDir, ".recycle_meta.json")

    init {
        ensureInitialized()
    }

    fun ensureInitialized() {
        listOf(
            "Desktop",
            "Documents",
            "Downloads",
            "Pictures",
            "RecycleBin"
        ).forEach { folder ->
            File(rootDir, folder).mkdirs()
        }
        val welcomeFile = File(File(rootDir, "Documents"), "Welcome to AeroDesk.txt")
        if (!welcomeFile.exists()) {
            runCatching {
                welcomeFile.writeText(
                    "AeroDesk Workspace\nPowered by Always Possible\n\n" +
                        "This directory is stored safely inside AeroDesk's app-private workspace.\n" +
                        "Use 'Open Phone Folder' in File Explorer to browse external folders via Android SAF.\n"
                )
            }
        }
    }

    fun resolveSafe(relativePath: String): File? {
        val cleaned = relativePath.trim().trimStart('/')
        val candidate = if (cleaned.isEmpty()) rootDir else File(rootDir, cleaned)
        val rootCanonical = runCatching { rootDir.canonicalFile }.getOrNull() ?: return null
        val targetCanonical = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
        return if (targetCanonical.path == rootCanonical.path ||
            targetCanonical.path.startsWith(rootCanonical.path + File.separator)
        ) {
            targetCanonical
        } else {
            null
        }
    }

    fun list(relativePath: String): Result<List<WorkspaceEntry>> = runCatching {
        ensureInitialized()
        val dir = resolveSafe(relativePath) ?: error("Invalid workspace path")
        if (!dir.exists() || !dir.isDirectory) error("Folder does not exist")

        val rootPath = rootDir.canonicalPath
        val recycleMeta = if (relativePath.trim('/') == "RecycleBin") loadRecycleMeta() else null

        dir.listFiles()
            ?.filter { !it.name.startsWith(".recycle_meta") }
            ?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
            ?.map { file ->
                val rel = file.canonicalPath.removePrefix(rootPath).trimStart(File.separatorChar)
                    .replace(File.separatorChar, '/')
                WorkspaceEntry(
                    name = file.name,
                    relativePath = rel,
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isFile) file.length() else 0L,
                    lastModifiedMs = file.lastModified(),
                    originalPath = recycleMeta?.optString(file.name)?.takeIf { it.isNotBlank() }
                )
            }.orEmpty()
    }

    fun createFolder(parentRelPath: String, folderName: String): Result<WorkspaceEntry> = runCatching {
        val safeName = sanitizeName(folderName)
        val parent = resolveSafe(parentRelPath) ?: error("Invalid target folder")
        var candidate = File(parent, safeName)
        var suffix = 2
        while (candidate.exists()) {
            candidate = File(parent, "$safeName ($suffix)")
            suffix++
        }
        if (!candidate.mkdirs()) error("Failed to create folder")
        val rel = toRelPath(candidate)
        WorkspaceEntry(
            name = candidate.name,
            relativePath = rel,
            isDirectory = true,
            sizeBytes = 0L,
            lastModifiedMs = candidate.lastModified()
        )
    }

    fun createTextFile(parentRelPath: String, fileName: String, content: String): Result<WorkspaceEntry> = runCatching {
        val safeName = sanitizeName(fileName)
        val parent = resolveSafe(parentRelPath) ?: error("Invalid target folder")
        val file = File(parent, safeName)
        file.writeText(content)
        WorkspaceEntry(
            name = file.name,
            relativePath = toRelPath(file),
            isDirectory = false,
            sizeBytes = file.length(),
            lastModifiedMs = file.lastModified()
        )
    }

    fun readText(relPath: String): Result<String> = runCatching {
        val file = resolveSafe(relPath) ?: error("Invalid path")
        if (!file.exists() || !file.isFile) error("File not found")
        val bytes = file.readBytes()
        if (bytes.size > 65536) {
            String(bytes, 0, 65536) + "\n\n[Truncated preview at 64 KB]"
        } else {
            String(bytes)
        }
    }

    fun rename(relPath: String, newName: String): Result<Unit> = runCatching {
        val safeName = sanitizeName(newName)
        val src = resolveSafe(relPath) ?: error("Invalid source path")
        if (!src.exists()) error("Item not found")
        val parent = src.parentFile ?: error("Missing parent")
        val dest = File(parent, safeName)
        if (dest.exists()) error("An item named '$safeName' already exists")
        if (!src.renameTo(dest)) error("Rename failed")
    }

    fun copyOrMove(srcRelPath: String, destDirRelPath: String, move: Boolean): Result<Unit> = runCatching {
        val src = resolveSafe(srcRelPath) ?: error("Invalid source path")
        val destDir = resolveSafe(destDirRelPath) ?: error("Invalid destination folder")
        if (!src.exists() || !destDir.isDirectory) error("Source or destination unavailable")
        if (destDir.canonicalPath.startsWith(src.canonicalPath + File.separator)) {
            error("Cannot place folder inside itself")
        }

        var dest = File(destDir, src.name)
        var idx = 2
        while (dest.exists()) {
            val base = src.nameWithoutExtension
            val ext = src.extension
            val suffixName = if (src.isDirectory || ext.isEmpty()) {
                "${src.name} ($idx)"
            } else {
                "$base ($idx).$ext"
            }
            dest = File(destDir, suffixName)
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

    fun softDelete(relPath: String): Result<Unit> = runCatching {
        val clean = relPath.trim('/')
        if (clean.isEmpty() || clean in TOP_SYSTEM_DIRS) {
            error("System folder '$clean' cannot be deleted")
        }
        val src = resolveSafe(clean) ?: error("Invalid path")
        if (!src.exists()) error("Item not found")

        if (clean.startsWith("RecycleBin/")) {
            src.deleteRecursively()
            val meta = loadRecycleMeta()
            meta.remove(src.name)
            saveRecycleMeta(meta)
            return@runCatching
        }

        val recycleDir = resolveSafe("RecycleBin") ?: error("Recycle Bin unavailable")
        var targetName = src.name
        var target = File(recycleDir, targetName)
        var idx = 2
        while (target.exists()) {
            targetName = "${src.name} ($idx)"
            target = File(recycleDir, targetName)
            idx++
        }

        if (!src.renameTo(target)) {
            src.copyRecursively(target, overwrite = false)
            src.deleteRecursively()
        }

        val meta = loadRecycleMeta()
        meta.put(targetName, clean)
        saveRecycleMeta(meta)
    }

    fun restoreFromRecycleBin(itemName: String): Result<Unit> = runCatching {
        val item = resolveSafe("RecycleBin/$itemName") ?: error("Invalid item")
        if (!item.exists()) error("Recycle Bin item not found")
        val meta = loadRecycleMeta()
        val originalRel = meta.optString(itemName, "Documents/$itemName")
        val originalTarget = resolveSafe(originalRel) ?: resolveSafe("Documents/$itemName")!!
        originalTarget.parentFile?.mkdirs()

        var finalDest = originalTarget
        var idx = 2
        while (finalDest.exists()) {
            val p = finalDest.parentFile ?: break
            finalDest = File(p, "${originalTarget.nameWithoutExtension} ($idx)" +
                if (originalTarget.extension.isNotEmpty()) ".${originalTarget.extension}" else "")
            idx++
        }

        if (!item.renameTo(finalDest)) {
            item.copyRecursively(finalDest, overwrite = false)
            item.deleteRecursively()
        }
        meta.remove(itemName)
        saveRecycleMeta(meta)
    }

    fun restoreAllFromRecycleBin(): Result<Int> = runCatching {
        val entries = list("RecycleBin").getOrThrow()
        var count = 0
        entries.forEach { entry ->
            if (restoreFromRecycleBin(entry.name).isSuccess) count++
        }
        count
    }

    fun emptyRecycleBin(): Result<Unit> = runCatching {
        val recycleDir = resolveSafe("RecycleBin") ?: error("Recycle Bin unavailable")
        recycleDir.listFiles()?.forEach { it.deleteRecursively() }
        saveRecycleMeta(JSONObject())
    }

    fun listSafTree(treeUri: Uri, parentDocumentId: String? = null): Result<List<SafEntry>> = runCatching {
        val docId = parentDocumentId ?: DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )
        val result = mutableListOf<SafEntry>()
        appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            while (cursor.moveToNext()) {
                val childId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else "Unnamed"
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                result.add(SafEntry(name = name, documentId = childId, isDirectory = isDir, sizeBytes = size))
            }
        }
        result.sortedWith(compareByDescending<SafEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    fun usedWorkspaceBytes(): Long {
        return runCatching {
            rootDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    fun tryListExternalStorageSummary(): String {
        return runCatching {
            @Suppress("DEPRECATION")
            val ext = Environment.getExternalStorageDirectory()
            if (ext != null && ext.exists() && ext.canRead()) {
                val count = ext.list()?.size ?: 0
                "External root readable ($count items)"
            } else {
                "Scoped Storage active (use Open Phone Folder via SAF)"
            }
        }.getOrDefault("Scoped Storage active (use Open Phone Folder via SAF)")
    }

    private fun sanitizeName(raw: String): String {
        val cleaned = raw.trim().replace('/', '_').replace('\\', '_')
        require(cleaned.isNotEmpty() && cleaned != "." && cleaned != "..") {
            "Invalid name"
        }
        return cleaned
    }

    private fun toRelPath(file: File): String {
        val rootPath = rootDir.canonicalPath
        return file.canonicalPath.removePrefix(rootPath).trimStart(File.separatorChar)
            .replace(File.separatorChar, '/')
    }

    private fun loadRecycleMeta(): JSONObject {
        return runCatching {
            if (recycleMetaFile.exists()) {
                JSONObject(recycleMetaFile.readText())
            } else {
                JSONObject()
            }
        }.getOrDefault(JSONObject())
    }

    private fun saveRecycleMeta(obj: JSONObject) {
        runCatching { recycleMetaFile.writeText(obj.toString()) }
    }

    companion object {
        private val TOP_SYSTEM_DIRS = setOf("Desktop", "Documents", "Downloads", "Pictures", "RecycleBin")
    }
}
