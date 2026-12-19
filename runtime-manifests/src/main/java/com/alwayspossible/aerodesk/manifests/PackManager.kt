// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.manifests

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/**
 * Parses AeroDesk runtime pack manifests, performs resumable HTTP(S) downloads,
 * enforces free-space preflight and SHA-256 verification, and extracts .tar.gz/.zip
 * archives safely against path traversal.
 */
class PackManager {

    fun parseManifest(jsonString: String): PackManifest {
        val root = JSONObject(jsonString)
        val schema = root.optString("schema", "1.0")
        val packsArray = root.optJSONArray("packs")

        val packs = buildList {
            if (packsArray != null) {
                for (i in 0 until packsArray.length()) {
                    val obj = packsArray.optJSONObject(i) ?: continue
                    val licensesArray = obj.optJSONArray("licenses")
                    val licenses = buildList {
                        if (licensesArray != null) {
                            for (j in 0 until licensesArray.length()) {
                                val entry = licensesArray.optString(j).trim()
                                if (entry.isNotEmpty()) add(entry)
                            }
                        }
                    }

                    add(
                        RuntimePack(
                            id = obj.optString("id"),
                            name = obj.optString("name", obj.optString("id")),
                            url = obj.optString("url"),
                            sha256 = obj.optString("sha256"),
                            minRamMb = obj.optLong("minRamMb", 0L),
                            approxSizeMb = obj.optLong("approxSizeMb", 0L),
                            licenses = licenses
                        )
                    )
                }
            }
        }

        return PackManifest(schema = schema, packs = packs)
    }

    fun isPlaceholderHash(sha256: String): Boolean {
        val trimmed = sha256.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("PLACEHOLDER", ignoreCase = true)) {
            return true
        }
        return !SHA256_HEX_REGEX.matches(trimmed)
    }

    fun isPlaceholderUrl(url: String): Boolean {
        return url.contains("runtime-m2-placeholder", ignoreCase = true) || url.isBlank()
    }

    fun stagingDir(context: Context): File =
        File(context.filesDir, "runtime-packs/archives").apply { mkdirs() }

    fun installBaseDir(context: Context): File =
        File(context.filesDir, "runtime-packs/installed").apply { mkdirs() }

    fun getInstalledPackDir(context: Context, packId: String): File? {
        val dir = File(installBaseDir(context), sanitizePackId(packId))
        val marker = File(dir, MARKER_FILE)
        return if (dir.isDirectory && marker.exists()) dir else null
    }

    fun getDownloadedArchive(context: Context, packId: String): File? {
        val safeId = sanitizePackId(packId)
        val dir = stagingDir(context)
        return dir.listFiles()?.firstOrNull { f ->
            f.isFile && f.name.startsWith("$safeId.") && !f.name.endsWith(".part")
        }
    }

    fun getPackState(context: Context, packId: String): PackInstallState {
        if (getInstalledPackDir(context, packId) != null) return PackInstallState.INSTALLED
        if (getDownloadedArchive(context, packId) != null) return PackInstallState.DOWNLOADED
        return PackInstallState.NOT_INSTALLED
    }

    fun getInstalledPackMetadata(context: Context, packId: String): JSONObject? {
        val dir = getInstalledPackDir(context, packId) ?: return null
        val marker = File(dir, MARKER_FILE)
        return runCatching { JSONObject(marker.readText()) }.getOrNull()
    }

    fun checkFreeSpaceForPack(context: Context, approxSizeMb: Long): Pair<Boolean, Long> {
        val availableBytes = runCatching {
            StatFs(context.filesDir.absolutePath).availableBytes
        }.getOrDefault(0L)
        val availableMb = availableBytes / BYTES_PER_MB
        val requiredMb = if (approxSizeMb > 0L) {
            (approxSizeMb * SAFETY_SPACE_MULTIPLIER).toLong()
        } else {
            64L
        }
        return Pair(availableMb >= requiredMb, availableMb)
    }

    suspend fun computeSha256(file: File): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16384)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun verifyBeforeUnpack(
        archiveFile: File,
        pack: RuntimePack,
        expectedSha256Override: String? = null
    ): PackVerificationResult {
        val expectedRaw = expectedSha256Override?.trim()?.takeIf { it.isNotEmpty() } ?: pack.sha256
        if (isPlaceholderHash(expectedRaw)) {
            return PackVerificationResult(
                verified = false,
                actualSha256 = null,
                reason = "Pack '${pack.id}' uses placeholder digest (${pack.sha256}). Supply a verified SHA-256 or import a local test archive."
            )
        }
        if (!archiveFile.exists() || !archiveFile.isFile) {
            return PackVerificationResult(
                verified = false,
                actualSha256 = null,
                reason = "Archive file not found: ${archiveFile.absolutePath}"
            )
        }

        val actual = computeSha256(archiveFile).lowercase()
        val expected = expectedRaw.trim().lowercase()
        val matches = MessageDigest.isEqual(
            actual.toByteArray(StandardCharsets.UTF_8),
            expected.toByteArray(StandardCharsets.UTF_8)
        )

        return if (matches) {
            PackVerificationResult(
                verified = true,
                actualSha256 = actual,
                reason = "SHA-256 verified for ${pack.id}"
            )
        } else {
            PackVerificationResult(
                verified = false,
                actualSha256 = actual,
                reason = "SHA-256 mismatch for ${pack.id}: expected $expected, got $actual"
            )
        }
    }

    suspend fun downloadPack(
        context: Context,
        pack: RuntimePack,
        isCancelled: () -> Boolean = { false },
        onProgress: (PackProgress) -> Unit = {}
    ): PackDownloadResult = withContext(Dispatchers.IO) {
        if (isPlaceholderHash(pack.sha256) || isPlaceholderUrl(pack.url)) {
            return@withContext PackDownloadResult(
                success = false,
                archiveFile = null,
                message = "Placeholder URL/hash (${pack.sha256}): hosted Milestone 2 archive is not published yet. Use 'Import Local Pack' for offline testing."
            )
        }

        val (enoughSpace, availMb) = checkFreeSpaceForPack(context, pack.approxSizeMb)
        if (!enoughSpace) {
            val neededMb = (pack.approxSizeMb * SAFETY_SPACE_MULTIPLIER).toLong()
            return@withContext PackDownloadResult(
                success = false,
                archiveFile = null,
                message = "Insufficient storage: ${availMb} MB free, need ~${neededMb} MB (2.2x pack size)."
            )
        }

        val safeId = sanitizePackId(pack.id)
        val ext = detectArchiveExt(pack.url)
        val partFile = File(stagingDir(context), "$safeId.$ext.part")
        val finalFile = File(stagingDir(context), "$safeId.$ext")

        var existingBytes = if (partFile.exists()) partFile.length() else 0L
        val conn = openFollowingRedirects(pack.url, existingBytes)
            ?: return@withContext PackDownloadResult(false, null, "Failed to connect to ${pack.url}")

        try {
            val code = conn.responseCode
            val append = code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L
            if (code !in listOf(HttpURLConnection.HTTP_OK, HttpURLConnection.HTTP_PARTIAL)) {
                return@withContext PackDownloadResult(
                    success = false,
                    archiveFile = null,
                    message = "Download failed with HTTP $code from ${pack.url}"
                )
            }
            if (!append) {
                existingBytes = 0L
            }

            val contentLen = conn.contentLengthLong
            val totalBytes = if (contentLen > 0L) existingBytes + contentLen else -1L
            val buffer = ByteArray(32768)
            var downloaded = existingBytes
            var windowBytes = 0L
            var windowStartNs = System.nanoTime()

            conn.inputStream.use { input ->
                FileOutputStream(partFile, append).use { output ->
                    while (true) {
                        if (isCancelled()) {
                            return@withContext PackDownloadResult(
                                success = false,
                                archiveFile = null,
                                message = "Download cancelled (partial file kept for resume)."
                            )
                        }
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        windowBytes += read

                        val nowNs = System.nanoTime()
                        val elapsedNs = nowNs - windowStartNs
                        if (elapsedNs >= 250_000_000L) {
                            val speed = (windowBytes * 1_000_000_000L) / elapsedNs.coerceAtLeast(1L)
                            onProgress(
                                PackProgress(
                                    bytesRead = downloaded,
                                    totalBytes = totalBytes,
                                    bytesPerSec = speed,
                                    phase = "Downloading"
                                )
                            )
                            windowBytes = 0L
                            windowStartNs = nowNs
                        }
                    }
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            onProgress(PackProgress(downloaded, downloaded, 0L, "Verifying SHA-256"))
            val verify = verifyBeforeUnpack(finalFile, pack)
            if (!verify.verified) {
                finalFile.delete()
                return@withContext PackDownloadResult(false, null, verify.reason)
            }

            PackDownloadResult(
                success = true,
                archiveFile = finalFile,
                message = "Downloaded and verified ${pack.id} (${verify.actualSha256?.take(12)}...)"
            )
        } catch (t: Throwable) {
            PackDownloadResult(
                success = false,
                archiveFile = null,
                message = "Download error: ${t.message ?: t::class.java.simpleName}"
            )
        } finally {
            conn.disconnect()
        }
    }

    suspend fun installDownloadedPack(
        context: Context,
        pack: RuntimePack,
        onProgress: (PackProgress) -> Unit = {}
    ): PackInstallResult = withContext(Dispatchers.IO) {
        val archive = getDownloadedArchive(context, pack.id)
            ?: return@withContext PackInstallResult(false, null, null, "No downloaded archive for ${pack.id}.")
        val verify = verifyBeforeUnpack(archive, pack)
        if (!verify.verified) {
            return@withContext PackInstallResult(false, null, verify.actualSha256, verify.reason)
        }
        extractArchiveToPackDir(context, pack, archive, verify.actualSha256.orEmpty(), "verified-download", onProgress)
    }

    suspend fun importLocalPack(
        context: Context,
        inputStreamFactory: () -> InputStream?,
        originalFileName: String,
        pack: RuntimePack,
        expectedSha256Override: String? = null,
        onProgress: (PackProgress) -> Unit = {}
    ): PackInstallResult = withContext(Dispatchers.IO) {
        val lowerName = originalFileName.lowercase()
        if (lowerName.endsWith(".zst") || lowerName.endsWith(".tar.zst")) {
            return@withContext PackInstallResult(
                success = false,
                installDir = null,
                computedSha256 = null,
                message = "Zstandard (.tar.zst) decompression arrives in Phase 2B. Please import a .tar.gz, .tgz, or .zip archive for Phase 2A."
            )
        }

        val (enoughSpace, availMb) = checkFreeSpaceForPack(context, pack.approxSizeMb.coerceAtLeast(32L))
        if (!enoughSpace) {
            return@withContext PackInstallResult(
                success = false,
                installDir = null,
                computedSha256 = null,
                message = "Low internal storage (${availMb} MB free). Free space before importing ${pack.id}."
            )
        }

        val safeId = sanitizePackId(pack.id)
        val ext = when {
            lowerName.endsWith(".zip") -> "zip"
            lowerName.endsWith(".tgz") -> "tgz"
            else -> "tar.gz"
        }
        val localArchive = File(stagingDir(context), "$safeId.$ext")

        try {
            var copied = 0L
            val buf = ByteArray(32768)
            inputStreamFactory()?.use { input ->
                FileOutputStream(localArchive).use { output ->
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        output.write(buf, 0, r)
                        copied += r
                    }
                }
            } ?: return@withContext PackInstallResult(false, null, null, "Cannot open selected archive.")

            onProgress(PackProgress(copied, copied, 0L, "Computing SHA-256"))
            val actualSha = computeSha256(localArchive)

            val expectedClean = expectedSha256Override?.trim()?.takeIf { it.isNotEmpty() }
            if (expectedClean != null || !isPlaceholderHash(pack.sha256)) {
                val verify = verifyBeforeUnpack(localArchive, pack, expectedClean)
                if (!verify.verified) {
                    localArchive.delete()
                    return@withContext PackInstallResult(false, null, actualSha, verify.reason)
                }
            }

            extractArchiveToPackDir(context, pack, localArchive, actualSha, "local-import", onProgress)
        } catch (t: Throwable) {
            PackInstallResult(
                success = false,
                installDir = null,
                computedSha256 = null,
                message = "Import failed: ${t.message ?: t::class.java.simpleName}"
            )
        }
    }

    fun deletePack(context: Context, packId: String): Boolean {
        val safeId = sanitizePackId(packId)
        val installedDir = File(installBaseDir(context), safeId)
        val okInstall = if (installedDir.exists()) installedDir.deleteRecursively() else true
        stagingDir(context).listFiles()?.forEach { f ->
            if (f.name.startsWith("$safeId.")) {
                f.delete()
            }
        }
        return okInstall
    }

    private fun extractArchiveToPackDir(
        context: Context,
        pack: RuntimePack,
        archiveFile: File,
        actualSha256: String,
        sourceTag: String,
        onProgress: (PackProgress) -> Unit
    ): PackInstallResult {
        val safeId = sanitizePackId(pack.id)
        val destDir = File(installBaseDir(context), safeId)
        if (destDir.exists()) destDir.deleteRecursively()
        destDir.mkdirs()

        return try {
            onProgress(PackProgress(0L, archiveFile.length(), 0L, "Extracting"))
            val name = archiveFile.name.lowercase()
            val fileCount = when {
                name.endsWith(".zip") -> extractZipSafely(archiveFile, destDir)
                name.endsWith(".tar.gz") || name.endsWith(".tgz") -> extractTarGzSafely(archiveFile, destDir)
                else -> error("Unsupported archive format '${archiveFile.name}'. Use .tar.gz or .zip.")
            }

            val meta = JSONObject().apply {
                put("packId", pack.id)
                put("sha256", actualSha256)
                put("source", sourceTag)
                put("fileCount", fileCount)
                put("installedAtEpochMs", System.currentTimeMillis())
            }
            File(destDir, MARKER_FILE).writeText(meta.toString(2))
            onProgress(PackProgress(archiveFile.length(), archiveFile.length(), 0L, "Installed"))

            PackInstallResult(
                success = true,
                installDir = destDir,
                computedSha256 = actualSha256,
                message = "Installed $fileCount entry(s) for ${pack.id} (sha256=${actualSha256.take(12)}...)"
            )
        } catch (t: Throwable) {
            destDir.deleteRecursively()
            PackInstallResult(
                success = false,
                installDir = null,
                computedSha256 = actualSha256,
                message = "Extraction error: ${t.message ?: t::class.java.simpleName}"
            )
        }
    }

    private fun extractZipSafely(archiveFile: File, destDir: File): Int {
        val destCanonical = destDir.canonicalFile
        var count = 0
        ZipInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { zis ->
            val buf = ByteArray(16384)
            while (true) {
                val entry = zis.nextEntry ?: break
                val target = resolveSafeEntry(destCanonical, entry.name)
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    FileOutputStream(target).use { out ->
                        while (true) {
                            val r = zis.read(buf)
                            if (r <= 0) break
                            out.write(buf, 0, r)
                        }
                    }
                    count++
                }
                zis.closeEntry()
            }
        }
        return count
    }

    private fun extractTarGzSafely(archiveFile: File, destDir: File): Int {
        val destCanonical = destDir.canonicalFile
        var count = 0
        GZIPInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { gz ->
            val header = ByteArray(512)
            val buf = ByteArray(16384)
            var nextLongName: String? = null
            var nextPaxPath: String? = null

            while (true) {
                val readHeader = readExact(gz, header)
                if (readHeader == 0 || isAllZero(header)) break
                if (readHeader < 512) error("Truncated tar header")

                val typeFlag = header[156].toInt().toChar()
                val size = parseTarSize(header, 124, 12)
                val rawName = readNullTerminated(header, 0, 100)
                val prefix = readNullTerminated(header, 345, 155)
                val ustarName = if (prefix.isNotEmpty()) "$prefix/$rawName" else rawName
                val entryName = nextPaxPath ?: nextLongName ?: ustarName
                nextPaxPath = null
                nextLongName = null

                when (typeFlag) {
                    'L' -> {
                        val nameBytes = readBytesFixed(gz, size.toInt().coerceAtLeast(0))
                        skipPadding(gz, size)
                        nextLongName = String(nameBytes, StandardCharsets.UTF_8).trimEnd('\u0000', '\n')
                    }
                    'x' -> {
                        val paxBytes = readBytesFixed(gz, size.toInt().coerceAtLeast(0))
                        skipPadding(gz, size)
                        nextPaxPath = parsePaxPath(String(paxBytes, StandardCharsets.UTF_8))
                    }
                    'g' -> {
                        skipFully(gz, size)
                        skipPadding(gz, size)
                    }
                    '5' -> {
                        val target = resolveSafeEntry(destCanonical, entryName)
                        target.mkdirs()
                        skipFully(gz, size)
                        skipPadding(gz, size)
                    }
                    '0', '\u0000' -> {
                        val target = resolveSafeEntry(destCanonical, entryName)
                        target.parentFile?.mkdirs()
                        FileOutputStream(target).use { out ->
                            var remaining = size
                            while (remaining > 0) {
                                val toRead = minOf(remaining, buf.size.toLong()).toInt()
                                val r = gz.read(buf, 0, toRead)
                                if (r <= 0) error("Unexpected EOF in tar entry '$entryName'")
                                out.write(buf, 0, r)
                                remaining -= r
                            }
                        }
                        skipPadding(gz, size)
                        val mode = parseTarOctal(header, 100, 8)
                        if ((mode and 0b001_000_000L) != 0L) {
                            runCatching { target.setExecutable(true, false) }
                        }
                        count++
                    }
                    else -> {
                        skipFully(gz, size)
                        skipPadding(gz, size)
                    }
                }
            }
        }
        return count
    }

    private fun resolveSafeEntry(destCanonical: File, rawEntryName: String): File {
        val cleaned = rawEntryName.trimStart('/', '.')
            .let { if (it.isEmpty()) "root" else rawEntryName.trimStart('/') }
        if (cleaned.split('/').any { it == ".." }) {
            error("Blocked path traversal entry: $rawEntryName")
        }
        val target = File(destCanonical, cleaned).canonicalFile
        val rootPath = destCanonical.path
        if (target.path != rootPath && !target.path.startsWith(rootPath + File.separator)) {
            error("Blocked Zip Slip entry: $rawEntryName")
        }
        return target
    }

    private fun readExact(input: InputStream, dest: ByteArray): Int {
        var total = 0
        while (total < dest.size) {
            val r = input.read(dest, total, dest.size - total)
            if (r < 0) break
            total += r
        }
        return total
    }

    private fun readBytesFixed(input: InputStream, len: Int): ByteArray {
        val out = ByteArray(len)
        var total = 0
        while (total < len) {
            val r = input.read(out, total, len - total)
            if (r <= 0) break
            total += r
        }
        return out
    }

    private fun skipFully(input: InputStream, bytes: Long) {
        var rem = bytes
        val sink = ByteArray(4096)
        while (rem > 0) {
            val r = input.read(sink, 0, minOf(rem, sink.size.toLong()).toInt())
            if (r <= 0) break
            rem -= r
        }
    }

    private fun skipPadding(input: InputStream, size: Long) {
        val rem = (size % 512L).toInt()
        if (rem != 0) {
            skipFully(input, (512 - rem).toLong())
        }
    }

    private fun isAllZero(block: ByteArray): Boolean = block.all { it == 0.toByte() }

    private fun readNullTerminated(buf: ByteArray, offset: Int, len: Int): String {
        var end = offset
        val limit = offset + len
        while (end < limit && buf[end] != 0.toByte()) end++
        return String(buf, offset, end - offset, StandardCharsets.UTF_8).trim()
    }

    private fun parseTarOctal(buf: ByteArray, offset: Int, len: Int): Long {
        val str = readNullTerminated(buf, offset, len).trim()
        if (str.isEmpty()) return 0L
        return str.toLongOrNull(8) ?: 0L
    }

    private fun parseTarSize(buf: ByteArray, offset: Int, len: Int): Long {
        val first = buf[offset].toInt() and 0xFF
        if ((first and 0x80) != 0) {
            var v = 0L
            for (i in 1 until len) {
                v = (v shl 8) or (buf[offset + i].toLong() and 0xFFL)
            }
            return v
        }
        return parseTarOctal(buf, offset, len)
    }

    private fun parsePaxPath(paxText: String): String? {
        for (line in paxText.lines()) {
            val idx = line.indexOf(' ')
            if (idx <= 0) continue
            val kv = line.substring(idx + 1)
            if (kv.startsWith("path=")) {
                return kv.removePrefix("path=").trim()
            }
        }
        return null
    }

    private fun openFollowingRedirects(initialUrl: String, resumeFromBytes: Long): HttpURLConnection? {
        var currentUrl = initialUrl
        repeat(5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "AeroDesk-PackManager/1.0")
                if (resumeFromBytes > 0L) {
                    setRequestProperty("Range", "bytes=$resumeFromBytes-")
                }
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) return null
                currentUrl = loc
            } else {
                return conn
            }
        }
        return null
    }

    private fun detectArchiveExt(url: String): String {
        val low = url.lowercase()
        return when {
            low.endsWith(".zip") -> "zip"
            low.endsWith(".tgz") -> "tgz"
            else -> "tar.gz"
        }
    }

    private fun sanitizePackId(packId: String): String =
        packId.replace(Regex("[^a-zA-Z0-9._-]"), "_")

    companion object {
        private const val BYTES_PER_MB = 1024L * 1024L
        private const val SAFETY_SPACE_MULTIPLIER = 2.2
        private const val MARKER_FILE = ".aerodesk_installed"
        private val SHA256_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")
    }
}
