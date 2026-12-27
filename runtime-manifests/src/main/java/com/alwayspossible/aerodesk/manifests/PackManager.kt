// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.manifests

import android.content.Context
import android.os.StatFs
import android.system.Os
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

data class FileDownloadResult(
    val success: Boolean,
    val file: File?,
    val message: String,
    val cancelled: Boolean = false,
    val attemptsUsed: Int = 1
)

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
                            licenses = licenses,
                            version = obj.optString("version", ""),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            minFreeSpaceMb = obj.optLong("minFreeSpaceMb", 0L)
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

    fun getInstalledVersion(context: Context, packId: String): String? {
        val meta = getInstalledPackMetadata(context, packId) ?: return null
        return meta.optString("version", "").trim().takeIf { it.isNotEmpty() }
    }

    fun isUpdateAvailable(context: Context, pack: RuntimePack): Boolean {
        if (getInstalledPackDir(context, pack.id) == null) return false
        if (pack.version.isBlank() || isPlaceholderUrl(pack.url) || isPlaceholderHash(pack.sha256)) {
            return false
        }
        val installedVer = getInstalledVersion(context, pack.id)
        return installedVer == null || installedVer != pack.version
    }

    fun checkFreeSpaceForPack(
        context: Context,
        approxSizeMb: Long,
        explicitMinFreeMb: Long = 0L
    ): Pair<Boolean, Long> {
        val availableBytes = runCatching {
            StatFs(context.filesDir.absolutePath).availableBytes
        }.getOrDefault(0L)
        val availableMb = availableBytes / BYTES_PER_MB
        val requiredMb = when {
            explicitMinFreeMb > 0L -> explicitMinFreeMb
            approxSizeMb > 0L -> (approxSizeMb * SAFETY_SPACE_MULTIPLIER).toLong()
            else -> 64L
        }
        return Pair(availableMb >= requiredMb, availableMb)
    }

    suspend fun computeSha256(
        file: File,
        onProgress: ((bytesRead: Long, totalBytes: Long, percent: Int) -> Unit)? = null
    ): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(32768)
        val total = file.length().coerceAtLeast(1L)
        var readTotal = 0L
        var lastEmitNs = 0L
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
                readTotal += read
                if (onProgress != null) {
                    val nowNs = System.nanoTime()
                    if (nowNs - lastEmitNs >= 150_000_000L || readTotal >= total) {
                        val pct = ((readTotal * 100L) / total).toInt().coerceIn(0, 100)
                        onProgress(readTotal, total, pct)
                        lastEmitNs = nowNs
                    }
                }
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun verifyBeforeUnpack(
        archiveFile: File,
        pack: RuntimePack,
        expectedSha256Override: String? = null,
        onProgress: ((PackProgress) -> Unit)? = null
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

        val actual = computeSha256(archiveFile) { bytesRead, totalBytes, pct ->
            onProgress?.invoke(
                PackProgress(
                    bytesRead = bytesRead,
                    totalBytes = totalBytes,
                    bytesPerSec = 0L,
                    phase = "Verifying SHA-256",
                    stage = PackStage.VERIFYING,
                    progressPercent = pct,
                    detailText = "Verifying SHA-256... $pct%"
                )
            )
        }.lowercase()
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

    suspend fun downloadFileResumable(
        url: String,
        destFile: File,
        expectedSizeBytes: Long = -1L,
        isCancelled: () -> Boolean = { false },
        onProgress: (PackProgress) -> Unit = {},
        onLog: (level: String, message: String) -> Unit = { _, _ -> }
    ): FileDownloadResult = withContext(Dispatchers.IO) {
        try {
            destFile.parentFile?.mkdirs()
            val partFile = File(destFile.parentFile, "${destFile.name}.part")
            val maxAttempts = RETRY_DELAYS_MS.size + 1
            var resetFromZeroOn416Done = false
            var lastError = "Download failed"
            var attempt = 1

            while (attempt <= maxAttempts) {
                if (isCancelled()) {
                    return@withContext FileDownloadResult(
                        success = false,
                        file = null,
                        message = "Download cancelled (partial file kept for resume).",
                        cancelled = true,
                        attemptsUsed = attempt
                    )
                }

                var existingBytes = if (partFile.exists()) partFile.length() else 0L
                var conn: HttpURLConnection? = null
                var shouldRetry = false
                var immediateRetry = false

                try {
                    if (attempt > 1) {
                        onProgress(
                            PackProgress(
                                bytesRead = existingBytes,
                                totalBytes = expectedSizeBytes,
                                bytesPerSec = 0L,
                                phase = "Retrying ($attempt/$maxAttempts)"
                            )
                        )
                    } else if (existingBytes > 0L) {
                        onLog("INFO", "Resuming ${destFile.name} from $existingBytes bytes...")
                    }

                    conn = openFollowingRedirects(url, existingBytes)
                    if (conn == null) {
                        lastError = "Unable to resolve redirect chain for $url"
                        shouldRetry = true
                    } else {
                        val code = conn.responseCode
                        when {
                            code == 416 && existingBytes > 0L && !resetFromZeroOn416Done -> {
                                onLog("WARN", "Server returned HTTP 416 for ${destFile.name}; resetting partial file and restarting from byte 0.")
                                runCatching { partFile.delete() }
                                resetFromZeroOn416Done = true
                                immediateRetry = true
                            }
                            code == HttpURLConnection.HTTP_OK || code == HttpURLConnection.HTTP_PARTIAL -> {
                                val append = code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L
                                if (!append) {
                                    if (existingBytes > 0L) {
                                        onLog("INFO", "Server ignored Range header (HTTP 200); restarting ${destFile.name} from byte 0.")
                                    }
                                    existingBytes = 0L
                                }

                                val contentLen = conn.contentLengthLong
                                val totalBytes = when {
                                    contentLen > 0L -> existingBytes + contentLen
                                    expectedSizeBytes > 0L -> expectedSizeBytes
                                    else -> -1L
                                }
                                val buffer = ByteArray(32768)
                                var downloaded = existingBytes
                                var windowBytes = 0L
                                var windowStartNs = System.nanoTime()

                                conn.inputStream.use { input ->
                                    FileOutputStream(partFile, append).use { output ->
                                        while (true) {
                                            if (isCancelled()) {
                                                return@withContext FileDownloadResult(
                                                    success = false,
                                                    file = null,
                                                    message = "Download cancelled (partial file kept for resume).",
                                                    cancelled = true,
                                                    attemptsUsed = attempt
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
                                                val pct = if (totalBytes > 0L) {
                                                    ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                                } else 0
                                                onProgress(
                                                    PackProgress(
                                                        bytesRead = downloaded,
                                                        totalBytes = totalBytes,
                                                        bytesPerSec = speed,
                                                        phase = "Downloading",
                                                        stage = PackStage.DOWNLOADING,
                                                        progressPercent = pct
                                                    )
                                                )
                                                windowBytes = 0L
                                                windowStartNs = nowNs
                                            }
                                        }
                                    }
                                }

                                if (destFile.exists()) destFile.delete()
                                if (!partFile.renameTo(destFile)) {
                                    partFile.copyTo(destFile, overwrite = true)
                                    partFile.delete()
                                }

                                onProgress(
                                    PackProgress(
                                        bytesRead = downloaded,
                                        totalBytes = downloaded,
                                        bytesPerSec = 0L,
                                        phase = "Downloaded",
                                        stage = PackStage.DOWNLOADING,
                                        progressPercent = 100
                                    )
                                )
                                return@withContext FileDownloadResult(
                                    success = true,
                                    file = destFile,
                                    message = "Downloaded ${destFile.name} ($downloaded bytes).",
                                    attemptsUsed = attempt
                                )
                            }
                            code == 408 || code == 429 || code in 500..599 -> {
                                lastError = "Server error HTTP $code"
                                shouldRetry = true
                            }
                            else -> {
                                val msg = "Download failed with HTTP $code from $url"
                                onLog("ERROR", msg)
                                return@withContext FileDownloadResult(
                                    success = false,
                                    file = null,
                                    message = msg,
                                    attemptsUsed = attempt
                                )
                            }
                        }
                    }
                } catch (t: Throwable) {
                    val friendly = when (t) {
                        is UnknownHostException -> "DNS lookup failed (${t.message ?: "no internet or host unreachable"})"
                        is java.net.SocketTimeoutException -> "Connection timed out (${t.message ?: "slow link"})"
                        else -> "${t::class.java.simpleName}: ${t.message ?: "network error"}"
                    }
                    lastError = friendly
                    shouldRetry = true
                } finally {
                    runCatching { conn?.disconnect() }
                }

                if (immediateRetry) {
                    continue
                }

                if (shouldRetry && attempt < maxAttempts) {
                    val delayMs = RETRY_DELAYS_MS[attempt - 1]
                    onLog(
                        "WARN",
                        "Download interrupted for ${destFile.name} (attempt $attempt/$maxAttempts): $lastError. Retrying in ${delayMs / 1000}s..."
                    )
                    val steps = (delayMs / 250L).coerceAtLeast(1L)
                    for (step in 0 until steps) {
                        if (isCancelled()) {
                            return@withContext FileDownloadResult(
                                success = false,
                                file = null,
                                message = "Download cancelled (partial file kept for resume).",
                                cancelled = true,
                                attemptsUsed = attempt
                            )
                        }
                        delay(250L)
                    }
                    attempt++
                } else {
                    break
                }
            }

            val finalMsg = "Download failed after $attempt attempt(s): $lastError"
            onLog("ERROR", finalMsg)
            FileDownloadResult(
                success = false,
                file = null,
                message = finalMsg,
                attemptsUsed = attempt
            )
        } catch (t: Throwable) {
            val msg = "Download error: ${t.message ?: t::class.java.simpleName}"
            onLog("ERROR", msg)
            FileDownloadResult(success = false, file = null, message = msg)
        }
    }

    suspend fun downloadPack(
        context: Context,
        pack: RuntimePack,
        isCancelled: () -> Boolean = { false },
        onProgress: (PackProgress) -> Unit = {},
        onLog: (level: String, message: String) -> Unit = { _, _ -> }
    ): PackDownloadResult = withContext(Dispatchers.IO) {
        try {
            if (isPlaceholderHash(pack.sha256) || isPlaceholderUrl(pack.url)) {
                return@withContext PackDownloadResult(
                    success = false,
                    archiveFile = null,
                    message = "Placeholder URL/hash (${pack.sha256}): hosted Milestone 2 archive is not published yet. Use 'Import Local Pack' for offline testing."
                )
            }

            val (enoughSpace, availMb) = checkFreeSpaceForPack(context, pack.approxSizeMb, pack.minFreeSpaceMb)
            if (!enoughSpace) {
                val neededMb = if (pack.minFreeSpaceMb > 0L) {
                    pack.minFreeSpaceMb
                } else {
                    (pack.approxSizeMb * SAFETY_SPACE_MULTIPLIER).toLong()
                }
                val msg = "Insufficient storage: ${availMb} MB free, need ~${neededMb} MB."
                onLog("ERROR", msg)
                return@withContext PackDownloadResult(
                    success = false,
                    archiveFile = null,
                    message = msg
                )
            }

            val safeId = sanitizePackId(pack.id)
            val ext = detectArchiveExt(pack.url)
            val finalFile = File(stagingDir(context), "$safeId.$ext")

            onLog("INFO", "Starting resumable download for ${pack.id} (${pack.version.ifBlank { "latest" }})...")
            val dl = downloadFileResumable(
                url = pack.url,
                destFile = finalFile,
                expectedSizeBytes = pack.sizeBytes,
                isCancelled = isCancelled,
                onProgress = onProgress,
                onLog = onLog
            )
            if (!dl.success || dl.file == null) {
                return@withContext PackDownloadResult(
                    success = false,
                    archiveFile = null,
                    message = dl.message
                )
            }

            val verify = verifyBeforeUnpack(dl.file, pack, onProgress = onProgress)
            if (!verify.verified) {
                dl.file.delete()
                onLog("ERROR", verify.reason)
                return@withContext PackDownloadResult(false, null, verify.reason)
            }

            onLog("INFO", "SHA-256 verified for ${pack.id}: ${verify.actualSha256?.take(12)}...")
            PackDownloadResult(
                success = true,
                archiveFile = dl.file,
                message = "Downloaded and verified ${pack.id} (${verify.actualSha256?.take(12)}...)"
            )
        } catch (t: Throwable) {
            val msg = "Download error: ${t.message ?: t::class.java.simpleName}"
            onLog("ERROR", msg)
            PackDownloadResult(
                success = false,
                archiveFile = null,
                message = msg
            )
        }
    }

    suspend fun installDownloadedPack(
        context: Context,
        pack: RuntimePack,
        onProgress: (PackProgress) -> Unit = {}
    ): PackInstallResult = withContext(Dispatchers.IO) {
        val archive = getDownloadedArchive(context, pack.id)
            ?: return@withContext PackInstallResult(false, null, null, "No downloaded archive for ${pack.id}.")
        val verify = verifyBeforeUnpack(archive, pack, onProgress = onProgress)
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
            val archiveLen = archiveFile.length().coerceAtLeast(1L)
            onProgress(
                PackProgress(
                    bytesRead = 0L,
                    totalBytes = archiveLen,
                    bytesPerSec = 0L,
                    phase = "Extracting",
                    stage = PackStage.EXTRACTING,
                    progressPercent = 0,
                    entryCount = 0,
                    detailText = "Extracting rootfs... 0% (0 files)"
                )
            )
            val name = archiveFile.name.lowercase()
            var lastEmitNs = 0L
            val emitExtractProgress: (Long, Int) -> Unit = { compressedRead, entryCount ->
                val nowNs = System.nanoTime()
                if (nowNs - lastEmitNs >= 150_000_000L || compressedRead >= archiveLen) {
                    val pct = ((compressedRead * 100L) / archiveLen).toInt().coerceIn(0, 100)
                    onProgress(
                        PackProgress(
                            bytesRead = compressedRead,
                            totalBytes = archiveLen,
                            bytesPerSec = 0L,
                            phase = "Extracting",
                            stage = PackStage.EXTRACTING,
                            progressPercent = pct,
                            entryCount = entryCount,
                            detailText = "Extracting rootfs... $pct% (${"%,d".format(entryCount)} files)"
                        )
                    )
                    lastEmitNs = nowNs
                }
            }
            val fileCount = when {
                name.endsWith(".zip") -> extractZipSafely(archiveFile, destDir, emitExtractProgress)
                name.endsWith(".tar.gz") || name.endsWith(".tgz") -> extractTarGzSafely(archiveFile, destDir, emitExtractProgress)
                else -> error("Unsupported archive format '${archiveFile.name}'. Use .tar.gz or .zip.")
            }

            val meta = JSONObject().apply {
                put("packId", pack.id)
                put("version", pack.version)
                put("sha256", actualSha256)
                put("source", sourceTag)
                put("fileCount", fileCount)
                put("installedAtEpochMs", System.currentTimeMillis())
            }
            File(destDir, MARKER_FILE).writeText(meta.toString(2))

            // Free staged archive storage immediately after verified extraction
            if (archiveFile.exists()) {
                runCatching { archiveFile.delete() }
            }

            onProgress(
                PackProgress(
                    bytesRead = archiveLen,
                    totalBytes = archiveLen,
                    bytesPerSec = 0L,
                    phase = "Installed",
                    stage = PackStage.INSTALLED,
                    progressPercent = 100,
                    entryCount = fileCount,
                    detailText = "Installed (${"%,d".format(fileCount)} files)"
                )
            )

            PackInstallResult(
                success = true,
                installDir = destDir,
                computedSha256 = actualSha256,
                message = "Installed $fileCount entry(s) for ${pack.id} (archive cleaned up, sha256=${actualSha256.take(12)}...)"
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

    private class CountingInputStream(private val delegate: InputStream) : InputStream() {
        @Volatile
        var bytesRead: Long = 0L
            private set

        override fun read(): Int {
            val r = delegate.read()
            if (r >= 0) bytesRead++
            return r
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val r = delegate.read(b, off, len)
            if (r > 0) bytesRead += r
            return r
        }

        override fun close() = delegate.close()
    }

    private fun extractZipSafely(
        archiveFile: File,
        destDir: File,
        onExtractProgress: ((compressedBytesRead: Long, entryCount: Int) -> Unit)? = null
    ): Int {
        val destCanonical = destDir.canonicalFile
        var count = 0
        val counting = CountingInputStream(BufferedInputStream(FileInputStream(archiveFile), 32768))
        ZipInputStream(counting).use { zis ->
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
                    onExtractProgress?.invoke(counting.bytesRead, count)
                }
                zis.closeEntry()
            }
        }
        onExtractProgress?.invoke(archiveFile.length(), count)
        return count
    }

    private fun extractTarGzSafely(
        archiveFile: File,
        destDir: File,
        onExtractProgress: ((compressedBytesRead: Long, entryCount: Int) -> Unit)? = null
    ): Int {
        val destCanonical = destDir.canonicalFile
        var count = 0
        val pendingHardlinks = mutableListOf<Pair<File, String>>()
        val counting = CountingInputStream(BufferedInputStream(FileInputStream(archiveFile), 32768))

        GZIPInputStream(counting, 32768).use { gz ->
            val header = ByteArray(512)
            val buf = ByteArray(32768)
            var nextLongName: String? = null
            var nextLongLinkName: String? = null
            var nextPaxPath: String? = null
            var nextPaxLinkPath: String? = null

            while (true) {
                val readHeader = readExact(gz, header)
                if (readHeader == 0 || isAllZero(header)) break
                if (readHeader < 512) error("Truncated tar header")

                val typeFlag = header[156].toInt().toChar()
                val size = parseTarSize(header, 124, 12)
                val rawName = readNullTerminated(header, 0, 100)
                val rawLink = readNullTerminated(header, 157, 100)
                val prefix = readNullTerminated(header, 345, 155)
                val ustarName = if (prefix.isNotEmpty()) "$prefix/$rawName" else rawName
                val entryName = nextPaxPath ?: nextLongName ?: ustarName
                val linkTarget = nextPaxLinkPath ?: nextLongLinkName ?: rawLink
                nextPaxPath = null
                nextPaxLinkPath = null
                nextLongName = null
                nextLongLinkName = null

                when (typeFlag) {
                    'L' -> {
                        val nameBytes = readBytesFixed(gz, size.toInt().coerceAtLeast(0))
                        skipPadding(gz, size)
                        nextLongName = String(nameBytes, StandardCharsets.UTF_8).trimEnd('\u0000', '\n')
                    }
                    'K' -> {
                        val linkBytes = readBytesFixed(gz, size.toInt().coerceAtLeast(0))
                        skipPadding(gz, size)
                        nextLongLinkName = String(linkBytes, StandardCharsets.UTF_8).trimEnd('\u0000', '\n')
                    }
                    'x' -> {
                        val paxBytes = readBytesFixed(gz, size.toInt().coerceAtLeast(0))
                        skipPadding(gz, size)
                        val paxText = String(paxBytes, StandardCharsets.UTF_8)
                        nextPaxPath = parsePaxField(paxText, "path")
                        nextPaxLinkPath = parsePaxField(paxText, "linkpath")
                    }
                    'g' -> {
                        skipFully(gz, size)
                        skipPadding(gz, size)
                    }
                    '5' -> {
                        val target = resolveSafeEntryLexical(destCanonical, entryName)
                        if (target != destCanonical) {
                            target.mkdirs()
                            val mode = parseTarOctal(header, 100, 8)
                            applyPosixMode(target, mode)
                        }
                        skipFully(gz, size)
                        skipPadding(gz, size)
                    }
                    '2' -> {
                        // Symlink inside rootfs: verify target does not escape rootfs root
                        val target = resolveSafeEntryLexical(destCanonical, entryName)
                        if (target != destCanonical && linkTarget.isNotEmpty()) {
                            verifyLinkTargetContained(entryName, linkTarget, isSymlink = true)
                            target.parentFile?.mkdirs()
                            if (target.exists() || isSymlink(target)) {
                                target.delete()
                            }
                            runCatching { Os.symlink(linkTarget, target.absolutePath) }
                            count++
                        }
                        skipFully(gz, size)
                        skipPadding(gz, size)
                    }
                    '1' -> {
                        // Hardlink inside rootfs: link after extraction passes
                        val target = resolveSafeEntryLexical(destCanonical, entryName)
                        if (target != destCanonical && linkTarget.isNotEmpty()) {
                            verifyLinkTargetContained(entryName, linkTarget, isSymlink = false)
                            pendingHardlinks.add(target to linkTarget)
                        }
                        skipFully(gz, size)
                        skipPadding(gz, size)
                    }
                    '0', '\u0000' -> {
                        val target = resolveSafeEntryLexical(destCanonical, entryName)
                        target.parentFile?.mkdirs()
                        if (isSymlink(target)) {
                            target.delete()
                        }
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
                        applyPosixMode(target, mode)
                        count++
                        onExtractProgress?.invoke(counting.bytesRead, count)
                    }
                    else -> {
                        skipFully(gz, size)
                        skipPadding(gz, size)
                    }
                }
            }
        }

        var remainingHardlinks = pendingHardlinks.toList()
        var pass = 0
        while (remainingHardlinks.isNotEmpty() && pass < 2) {
            pass++
            val deferred = mutableListOf<Pair<File, String>>()
            for ((target, linkPath) in remainingHardlinks) {
                val src = resolveSafeEntryLexical(destCanonical, linkPath)
                if (src.exists() && !src.isDirectory) {
                    target.parentFile?.mkdirs()
                    if (target.exists() || isSymlink(target)) target.delete()
                    val linked = runCatching {
                        Os.link(src.absolutePath, target.absolutePath)
                        true
                    }.getOrDefault(false)
                    if (!linked) {
                        runCatching { src.copyTo(target, overwrite = true) }
                    }
                    count++
                } else if (isSymlink(src)) {
                    target.parentFile?.mkdirs()
                    if (target.exists() || isSymlink(target)) target.delete()
                    val symTarget = runCatching { Os.readlink(src.absolutePath) }.getOrNull()
                    if (!symTarget.isNullOrEmpty()) {
                        runCatching { Os.symlink(symTarget, target.absolutePath) }
                        count++
                    }
                } else {
                    deferred.add(target to linkPath)
                }
            }
            if (deferred.size == remainingHardlinks.size) break
            remainingHardlinks = deferred
        }

        onExtractProgress?.invoke(archiveFile.length(), count)
        return count
    }

    private fun applyPosixMode(file: File, tarMode: Long) {
        val perms = (tarMode and 0x1FFL).toInt()
        if (perms != 0) {
            val ok = runCatching {
                Os.chmod(file.absolutePath, perms)
                true
            }.getOrDefault(false)
            if (!ok && (tarMode and 0b001_000_000L) != 0L) {
                runCatching { file.setExecutable(true, false) }
            }
        } else if ((tarMode and 0b001_000_000L) != 0L) {
            runCatching { file.setExecutable(true, false) }
        }
    }

    private fun isSymlink(file: File): Boolean = runCatching {
        val lstat = Os.lstat(file.absolutePath)
        (lstat.st_mode and 0xF000) == 0xA000
    }.getOrDefault(false)

    private fun normalizeSegments(rawPath: String, allowEscapeCheck: Boolean = true): List<String> {
        val stack = ArrayDeque<String>()
        for (part in rawPath.replace('\\', '/').split('/')) {
            when {
                part.isEmpty() || part == "." -> Unit
                part == ".." -> {
                    if (stack.isEmpty()) {
                        if (allowEscapeCheck) error("Blocked path traversal entry: $rawPath")
                    } else {
                        stack.removeLast()
                    }
                }
                else -> stack.addLast(part)
            }
        }
        return stack.toList()
    }

    private fun resolveSafeEntryLexical(destCanonical: File, rawEntryName: String): File {
        val stripped = rawEntryName.trim().trimStart('/')
        if (stripped.isEmpty() || stripped == ".") return destCanonical
        val normalized = normalizeSegments(stripped, allowEscapeCheck = true)
        if (normalized.isEmpty()) return destCanonical
        val rel = normalized.joinToString("/")
        return File(destCanonical, rel)
    }

    private fun verifyLinkTargetContained(entryName: String, linkTarget: String, isSymlink: Boolean) {
        if (linkTarget.startsWith('/')) {
            // Inside a chroot rootfs, absolute symlinks stay rooted inside the pack dir
            normalizeSegments(linkTarget.trimStart('/'), allowEscapeCheck = true)
        } else if (isSymlink) {
            val parentSegments = normalizeSegments(entryName.trimStart('/'), allowEscapeCheck = true).dropLast(1)
            val combined = ArrayDeque(parentSegments)
            for (part in linkTarget.replace('\\', '/').split('/')) {
                when {
                    part.isEmpty() || part == "." -> Unit
                    part == ".." -> {
                        if (combined.isEmpty()) {
                            error("Blocked escaping symlink '$entryName' -> '$linkTarget'")
                        }
                        combined.removeLast()
                    }
                    else -> combined.addLast(part)
                }
            }
        } else {
            normalizeSegments(linkTarget, allowEscapeCheck = true)
        }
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

    private fun parsePaxField(paxText: String, key: String): String? {
        val prefix = "$key="
        for (line in paxText.lines()) {
            val idx = line.indexOf(' ')
            if (idx <= 0) continue
            val kv = line.substring(idx + 1)
            if (kv.startsWith(prefix)) {
                return kv.removePrefix(prefix).trim()
            }
        }
        return null
    }

    private fun openFollowingRedirects(initialUrl: String, resumeFromBytes: Long): HttpURLConnection? {
        var currentUrl = initialUrl
        repeat(6) {
            val parsed = URL(currentUrl)
            val conn = (parsed.openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "AeroDesk")
                if (resumeFromBytes > 0L) {
                    setRequestProperty("Range", "bytes=$resumeFromBytes-")
                }
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) return null
                currentUrl = URL(parsed, loc).toString()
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
        private const val CONNECT_TIMEOUT_MS = 30_000
        private const val READ_TIMEOUT_MS = 60_000
        private val RETRY_DELAYS_MS = longArrayOf(2_000L, 4_000L, 8_000L, 12_000L, 16_000L)
        private const val MARKER_FILE = ".aerodesk_installed"
        private val SHA256_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")
    }
}
