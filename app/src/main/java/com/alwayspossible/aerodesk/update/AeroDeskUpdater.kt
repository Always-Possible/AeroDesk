// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.alwayspossible.aerodesk.diagnostics.AeroDiagnostics
import com.alwayspossible.aerodesk.diagnostics.LogCategory
import com.alwayspossible.aerodesk.diagnostics.LogLevel
import com.alwayspossible.aerodesk.manifests.PackManager
import com.alwayspossible.aerodesk.manifests.PackManifest
import com.alwayspossible.aerodesk.manifests.PackProgress
import com.alwayspossible.aerodesk.manifests.RuntimePack
import com.alwayspossible.aerodesk.privilege.PrivilegeKind
import com.alwayspossible.aerodesk.privilege.PrivilegeProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val channelRank: Int, // 0=alpha, 1=beta, 2=rc, 3=stable
    val prereleaseNum: Int
) : Comparable<SemVer> {

    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        if (channelRank != other.channelRank) return channelRank.compareTo(other.channelRank)
        return prereleaseNum.compareTo(other.prereleaseNum)
    }

    companion object {
        private val REGEX = Regex("^v?(\\d+)\\.(\\d+)\\.(\\d+)(?:-([a-zA-Z]+)(?:\\.(\\d+))?)?.*$")

        fun parse(raw: String): SemVer? {
            val match = REGEX.matchEntire(raw.trim()) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].toIntOrNull() ?: return null
            val preTag = match.groupValues[4].lowercase()
            val preNum = match.groupValues[5].toIntOrNull() ?: 0
            val rank = when {
                preTag.isEmpty() -> 3
                preTag.startsWith("rc") -> 2
                preTag.startsWith("beta") -> 1
                preTag.startsWith("alpha") -> 0
                else -> 0
            }
            return SemVer(major, minor, patch, rank, if (rank == 3) Int.MAX_VALUE else preNum)
        }
    }
}

data class AppUpdateInfo(
    val tag: String,
    val versionName: String,
    val isPrerelease: Boolean,
    val releaseNotes: String,
    val publishedAt: String,
    val apkName: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val sha256SumsUrl: String?,
    val expectedSha256: String?,
    val updateAvailable: Boolean
)

data class PackUpdateEntry(
    val pack: RuntimePack,
    val installedVersion: String?,
    val latestVersion: String,
    val installed: Boolean,
    val updateAvailable: Boolean,
    val isPlaceholder: Boolean
)

data class UpdateCheckResult(
    val appUpdate: AppUpdateInfo?,
    val packUpdates: List<PackUpdateEntry>,
    val updatedEtagApp: String?,
    val updatedEtagPacks: String?,
    val error: String?,
    val checkedAtMs: Long
)

data class ApkInstallOutcome(
    val success: Boolean,
    val message: String,
    val needsUnknownSourcesPermission: Boolean = false
)

data class AeroDeskUpdateUiState(
    val checking: Boolean = false,
    val appUpdate: AppUpdateInfo? = null,
    val packUpdates: List<PackUpdateEntry> = emptyList(),
    val error: String? = null,
    val lastCheckedMs: Long = 0L,
    val apkDownloadProgress: PackProgress? = null,
    val downloadedApkPath: String? = null,
    val downloadedApkSha256: String? = null,
    val installStatus: String? = null,
    val unknownSourcesNeeded: Boolean = false
) {
    val hasAnyUpdate: Boolean
        get() = (appUpdate?.updateAvailable == true) || packUpdates.any { it.updateAvailable }
}

class AeroDeskUpdater(
    private val context: Context,
    private val packManager: PackManager
) {
    private val appContext = context.applicationContext

    fun updatesDir(): File = File(appContext.filesDir, "updates").apply { mkdirs() }

    suspend fun consumeRootInstallLogIfPresent(provider: PrivilegeProvider) = withContext(Dispatchers.IO) {
        if (provider.kind != PrivilegeKind.ROOT_SU) return@withContext
        runCatching {
            val res = provider.exec(
                "if [ -s /data/local/tmp/aerodesk-update.log ]; then cat /data/local/tmp/aerodesk-update.log; rm -f /data/local/tmp/aerodesk-update.log; fi",
                timeoutMs = 5_000L
            )
            val logText = res.stdout.trim()
            if (logText.isNotEmpty()) {
                val lvl = if (logText.contains("Success", ignoreCase = true)) LogLevel.INFO else LogLevel.WARN
                AeroDiagnostics.log(LogCategory.PACK_MANAGER, lvl, "Previous root APK install log: $logText")
            }
        }
    }

    suspend fun checkForUpdates(
        currentVersionName: String,
        includePrereleases: Boolean,
        bundledManifest: PackManifest?,
        installedVersions: Map<String, String>,
        installedPackIds: Set<String>,
        etagApp: String?,
        etagPacks: String?,
        cachedAppUpdate: AppUpdateInfo?,
        cachedPackUpdates: List<PackUpdateEntry>
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        var nextEtagApp = etagApp
        var nextEtagPacks = etagPacks
        var appUpdate: AppUpdateInfo? = cachedAppUpdate
        var errorMsg: String? = null

        // 1. Check AeroDesk APK releases
        try {
            AeroDiagnostics.logInfo(
                LogCategory.PACK_MANAGER,
                "Checking AeroDesk updates (current=$currentVersionName, prereleases=$includePrereleases)..."
            )
            val appResp = fetchJsonWithEtag(APP_RELEASES_URL, etagApp)
            when (appResp.statusCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> {
                    AeroDiagnostics.logInfo(LogCategory.PACK_MANAGER, "AeroDesk release list unchanged (HTTP 304).")
                    appUpdate = appUpdate?.let { cached ->
                        val cmp = compareVersions(cached.versionName, currentVersionName)
                        val allowed = includePrereleases || !cached.isPrerelease
                        cached.copy(updateAvailable = allowed && cmp > 0)
                    }
                }
                HttpURLConnection.HTTP_OK -> {
                    nextEtagApp = appResp.etag ?: etagApp
                    val releases = JSONArray(appResp.body)
                    appUpdate = selectBestAppRelease(releases, currentVersionName, includePrereleases)
                    if (appUpdate != null) {
                        AeroDiagnostics.logInfo(
                            LogCategory.PACK_MANAGER,
                            if (appUpdate.updateAvailable) {
                                "Update available: ${appUpdate.tag} (${appUpdate.apkName})"
                            } else {
                                "AeroDesk is up to date (latest=${appUpdate.tag})."
                            }
                        )
                    }
                }
                else -> {
                    errorMsg = "App update check returned HTTP ${appResp.statusCode}."
                    AeroDiagnostics.logWarn(LogCategory.PACK_MANAGER, errorMsg)
                }
            }
        } catch (t: Throwable) {
            errorMsg = friendlyNetworkError("App update check", t)
            AeroDiagnostics.logWarn(LogCategory.PACK_MANAGER, errorMsg)
        }

        // 2. Check AeroDesk-Packs releases and merge with bundled manifest
        val mergedPacks = linkedMapOf<String, RuntimePack>()
        bundledManifest?.packs?.forEach { mergedPacks[it.id] = it }
        var packUpdates: List<PackUpdateEntry> = cachedPackUpdates

        try {
            val packResp = fetchJsonWithEtag(PACK_RELEASES_URL, etagPacks)
            when (packResp.statusCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> {
                    packUpdates = buildPackEntries(mergedPacks.values.toList(), installedVersions, installedPackIds)
                }
                HttpURLConnection.HTTP_OK -> {
                    nextEtagPacks = packResp.etag ?: etagPacks
                    val releases = JSONArray(packResp.body)
                    mergeRemotePackReleases(releases, mergedPacks)
                    packUpdates = buildPackEntries(mergedPacks.values.toList(), installedVersions, installedPackIds)
                }
                else -> {
                    packUpdates = buildPackEntries(mergedPacks.values.toList(), installedVersions, installedPackIds)
                }
            }
        } catch (t: Throwable) {
            val packErr = friendlyNetworkError("Pack update check", t)
            AeroDiagnostics.logWarn(LogCategory.PACK_MANAGER, packErr)
            if (errorMsg == null) errorMsg = packErr
            packUpdates = buildPackEntries(mergedPacks.values.toList(), installedVersions, installedPackIds)
        }

        UpdateCheckResult(
            appUpdate = appUpdate,
            packUpdates = packUpdates,
            updatedEtagApp = nextEtagApp,
            updatedEtagPacks = nextEtagPacks,
            error = errorMsg,
            checkedAtMs = now
        )
    }

    suspend fun downloadAndVerifyApk(
        update: AppUpdateInfo,
        isCancelled: () -> Boolean,
        onProgress: (PackProgress) -> Unit
    ): Result<Pair<File, String>> = withContext(Dispatchers.IO) {
        try {
            val safeName = update.apkName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val destFile = File(updatesDir(), safeName)

            val dl = packManager.downloadFileResumable(
                url = update.apkUrl,
                destFile = destFile,
                expectedSizeBytes = update.apkSizeBytes,
                isCancelled = isCancelled,
                onProgress = onProgress,
                onLog = { level, msg ->
                    val lvl = when (level) {
                        "ERROR" -> LogLevel.ERROR
                        "WARN" -> LogLevel.WARN
                        else -> LogLevel.INFO
                    }
                    AeroDiagnostics.log(LogCategory.PACK_MANAGER, lvl, "[Update] $msg")
                }
            )
            val downloadedFile = dl.file
            if (!dl.success || downloadedFile == null) {
                return@withContext Result.failure(IllegalStateException(dl.message))
            }

            onProgress(PackProgress(downloadedFile.length(), downloadedFile.length(), 0L, "Verifying SHA-256"))
            var expectedSha = update.expectedSha256?.trim()?.lowercase()?.takeIf { SHA256_REGEX.matches(it) }
            if (expectedSha == null && !update.sha256SumsUrl.isNullOrBlank()) {
                val sumsText = fetchTextFollowingRedirects(update.sha256SumsUrl)
                expectedSha = sumsText?.let { parseSha256ForAsset(it, update.apkName) }
            }
            if (expectedSha == null) {
                downloadedFile.delete()
                val msg = "Missing SHA-256 entry in SHA256SUMS.txt for ${update.apkName}; install blocked."
                AeroDiagnostics.logError(LogCategory.PACK_MANAGER, msg)
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val actualSha = packManager.computeSha256(downloadedFile) { bytesRead, totalBytes, pct ->
                onProgress(
                    PackProgress(
                        bytesRead = bytesRead,
                        totalBytes = totalBytes,
                        bytesPerSec = 0L,
                        phase = "Verifying SHA-256",
                        stage = com.alwayspossible.aerodesk.manifests.PackStage.VERIFYING,
                        progressPercent = pct,
                        detailText = "Verifying SHA-256... $pct%"
                    )
                )
            }.lowercase()
            val matches = MessageDigest.isEqual(
                actualSha.toByteArray(StandardCharsets.UTF_8),
                expectedSha.toByteArray(StandardCharsets.UTF_8)
            )
            if (!matches) {
                downloadedFile.delete()
                val msg = "APK SHA-256 mismatch: expected ${expectedSha.take(12)}..., got ${actualSha.take(12)}..."
                AeroDiagnostics.logError(LogCategory.PACK_MANAGER, msg)
                return@withContext Result.failure(IllegalStateException(msg))
            }

            AeroDiagnostics.logInfo(
                LogCategory.PACK_MANAGER,
                "Verified update APK ${update.apkName} (sha256=${actualSha.take(12)}...)."
            )
            Result.success(downloadedFile to actualSha)
        } catch (t: Throwable) {
            val msg = friendlyNetworkError("APK download", t)
            AeroDiagnostics.logError(LogCategory.PACK_MANAGER, msg)
            Result.failure(IllegalStateException(msg, t))
        }
    }

    suspend fun installVerifiedApk(
        apkFile: File,
        provider: PrivilegeProvider
    ): ApkInstallOutcome = withContext(Dispatchers.IO) {
        if (!apkFile.exists() || !apkFile.isFile) {
            return@withContext ApkInstallOutcome(false, "Verified APK file not found.")
        }

        if (provider.kind == PrivilegeKind.ROOT_SU) {
            return@withContext runCatching {
                val escapedSrc = apkFile.absolutePath.replace("'", "'\\''")
                val stageCmd = "cp -f '$escapedSrc' /data/local/tmp/aerodesk-update.apk && chmod 0644 /data/local/tmp/aerodesk-update.apk && ls -s /data/local/tmp/aerodesk-update.apk"
                val stageRes = provider.exec(stageCmd, timeoutMs = 20_000L)
                if (stageRes.exitCode != 0) {
                    val err = "Root staging failed: ${stageRes.stderr.ifBlank { stageRes.stdout }}"
                    AeroDiagnostics.logError(LogCategory.PACK_MANAGER, err)
                    return@runCatching ApkInstallOutcome(false, err)
                }

                // Detached silent install + relaunch so Android killing AeroDesk during pm install cannot abort it
                val launchCmd = "setsid sh -c 'sleep 1; pm install -r -t /data/local/tmp/aerodesk-update.apk > /data/local/tmp/aerodesk-update.log 2>&1 && rm -f /data/local/tmp/aerodesk-update.apk && am start -n com.alwayspossible.aerodesk/.MainActivity' </dev/null >/dev/null 2>&1 &"
                provider.exec(launchCmd, timeoutMs = 5_000L)
                AeroDiagnostics.logInfo(
                    LogCategory.PACK_MANAGER,
                    "Dispatched detached root silent install for ${apkFile.name}; AeroDesk will restart automatically."
                )
                ApkInstallOutcome(
                    success = true,
                    message = "Installing silently via root — AeroDesk will restart automatically in a few seconds..."
                )
            }.getOrElse { err ->
                val msg = "Root silent install failed: ${err.message ?: err::class.java.simpleName}"
                AeroDiagnostics.logError(LogCategory.PACK_MANAGER, msg)
                ApkInstallOutcome(false, msg)
            }
        }

        // Non-root fallback via PackageInstaller / FileProvider
        return@withContext runCatching {
            if (!appContext.packageManager.canRequestPackageInstalls()) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${appContext.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(permIntent)
                AeroDiagnostics.logWarn(
                    LogCategory.PACK_MANAGER,
                    "Requested 'Install unknown apps' permission for AeroDesk Update."
                )
                return@runCatching ApkInstallOutcome(
                    success = false,
                    message = "Allow 'Install unknown apps' for AeroDesk, then tap Install again.",
                    needsUnknownSourcesPermission = true
                )
            }

            val contentUri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(installIntent)
            AeroDiagnostics.logInfo(
                LogCategory.PACK_MANAGER,
                "Launched Android package installer for ${apkFile.name}."
            )
            ApkInstallOutcome(
                success = true,
                message = "Opened Android package installer for ${apkFile.name}."
            )
        }.getOrElse { err ->
            val msg = "Failed to open package installer: ${err.message ?: err::class.java.simpleName}"
            AeroDiagnostics.logError(LogCategory.PACK_MANAGER, msg)
            ApkInstallOutcome(false, msg)
        }
    }

    private fun selectBestAppRelease(
        releases: JSONArray,
        currentVersionName: String,
        includePrereleases: Boolean
    ): AppUpdateInfo? {
        var best: AppUpdateInfo? = null
        var bestVer: SemVer? = null

        for (i in 0 until releases.length()) {
            val rel = releases.optJSONObject(i) ?: continue
            if (rel.optBoolean("draft", false)) continue
            val isPre = rel.optBoolean("prerelease", false)
            if (isPre && !includePrereleases) continue

            val tag = rel.optString("tag_name", "").trim()
            if (tag.isEmpty()) continue
            val verName = tag.removePrefix("v")
            val parsed = SemVer.parse(tag) ?: continue

            val assets = rel.optJSONArray("assets") ?: continue
            var apkName: String? = null
            var apkUrl: String? = null
            var apkSize = 0L
            var sumsUrl: String? = null

            for (j in 0 until assets.length()) {
                val a = assets.optJSONObject(j) ?: continue
                val name = a.optString("name", "")
                val url = a.optString("browser_download_url", "")
                if (url.isBlank()) continue
                when {
                    name.equals("SHA256SUMS.txt", ignoreCase = true) -> sumsUrl = url
                    name.endsWith(".apk", ignoreCase = true) -> {
                        val preferSigned = name.contains("signed", ignoreCase = true)
                        if (apkName == null || (preferSigned && !apkName.contains("signed", ignoreCase = true))) {
                            apkName = name
                            apkUrl = url
                            apkSize = a.optLong("size", 0L)
                        }
                    }
                }
            }
            if (apkName == null || apkUrl == null) continue

            if (bestVer == null || parsed > bestVer) {
                bestVer = parsed
                val notes = rel.optString("body", "")
                    .lineSequence()
                    .map { it.trimEnd() }
                    .filter { it.isNotBlank() }
                    .take(8)
                    .joinToString("\n")
                    .ifBlank { "AeroDesk release $tag" }
                best = AppUpdateInfo(
                    tag = tag,
                    versionName = verName,
                    isPrerelease = isPre,
                    releaseNotes = notes,
                    publishedAt = rel.optString("published_at", "").take(10),
                    apkName = apkName,
                    apkUrl = apkUrl,
                    apkSizeBytes = apkSize,
                    sha256SumsUrl = sumsUrl,
                    expectedSha256 = null,
                    updateAvailable = compareVersions(verName, currentVersionName) > 0
                )
            }
        }
        return best
    }

    private fun mergeRemotePackReleases(releases: JSONArray, target: LinkedHashMap<String, RuntimePack>) {
        // Parse newest non-draft releases first (GitHub returns newest-first)
        val seenIds = mutableSetOf<String>()
        for (i in 0 until releases.length()) {
            val rel = releases.optJSONObject(i) ?: continue
            if (rel.optBoolean("draft", false)) continue
            val tag = rel.optString("tag_name", "").trim()
            val assets = rel.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val a = assets.optJSONObject(j) ?: continue
                val name = a.optString("name", "")
                val url = a.optString("browser_download_url", "")
                if (name.startsWith("pack-meta-", ignoreCase = true) && name.endsWith(".json", ignoreCase = true) && url.isNotBlank()) {
                    val text = runCatching { fetchTextFollowingRedirects(url) }.getOrNull() ?: continue
                    runCatching {
                        val obj = JSONObject(text)
                        val id = obj.optString("id", "").trim()
                        if (id.isNotEmpty() && id !in seenIds) {
                            val existing = target[id]
                            val dlUrl = obj.optString("url", obj.optString("downloadUrl", "")).trim()
                            val sha = obj.optString("sha256", "").trim()
                            val sizeBytes = obj.optLong("sizeBytes", obj.optLong("size", 0L))
                            val approxMb = if (obj.optLong("approxSizeMb", 0L) > 0L) {
                                obj.optLong("approxSizeMb", 0L)
                            } else if (sizeBytes > 0L) {
                                ((sizeBytes + (1024L * 1024L - 1L)) / (1024L * 1024L))
                            } else {
                                existing?.approxSizeMb ?: 0L
                            }
                            if (dlUrl.isNotEmpty() && SHA256_REGEX.matches(sha)) {
                                seenIds.add(id)
                                target[id] = RuntimePack(
                                    id = id,
                                    name = obj.optString("name", existing?.name ?: id),
                                    url = dlUrl,
                                    sha256 = sha,
                                    minRamMb = obj.optLong("minRamMb", existing?.minRamMb ?: 0L),
                                    approxSizeMb = approxMb,
                                    licenses = existing?.licenses ?: emptyList(),
                                    version = obj.optString("version", tag.ifBlank { existing?.version.orEmpty() }),
                                    sizeBytes = if (sizeBytes > 0L) sizeBytes else existing?.sizeBytes ?: 0L,
                                    minFreeSpaceMb = obj.optLong("minFreeSpaceMb", existing?.minFreeSpaceMb ?: 0L)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun buildPackEntries(
        packs: List<RuntimePack>,
        installedVersions: Map<String, String>,
        installedPackIds: Set<String>
    ): List<PackUpdateEntry> {
        return packs.map { pack ->
            val placeholder = packManager.isPlaceholderHash(pack.sha256) || packManager.isPlaceholderUrl(pack.url)
            val installed = pack.id in installedPackIds
            val installedVer = installedVersions[pack.id]
            val updateAvail = installed && !placeholder && pack.version.isNotBlank() &&
                (installedVer.isNullOrBlank() || installedVer != pack.version)
            PackUpdateEntry(
                pack = pack,
                installedVersion = installedVer,
                latestVersion = pack.version.ifBlank { if (placeholder) "Planned" else "Latest" },
                installed = installed,
                updateAvailable = updateAvail,
                isPlaceholder = placeholder
            )
        }
    }

    private fun compareVersions(a: String, b: String): Int {
        val pa = SemVer.parse(a)
        val pb = SemVer.parse(b)
        if (pa != null && pb != null) return pa.compareTo(pb)
        return a.trim().removePrefix("v").compareTo(b.trim().removePrefix("v"))
    }

    private fun parseSha256ForAsset(sumsText: String, assetName: String): String? {
        for (line in sumsText.lineSequence()) {
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size >= 2) {
                val hash = parts[0].trim().lowercase()
                val fileName = parts[1].trim().removePrefix("*").substringAfterLast('/')
                if (SHA256_REGEX.matches(hash) && fileName.equals(assetName, ignoreCase = true)) {
                    return hash
                }
            }
        }
        return null
    }

    private data class HttpFetchResult(val statusCode: Int, val body: String, val etag: String?)

    private fun fetchJsonWithEtag(url: String, etag: String?): HttpFetchResult {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "AeroDesk")
            if (!etag.isNullOrBlank()) {
                setRequestProperty("If-None-Match", etag)
            }
        }
        return try {
            val code = conn.responseCode
            val respEtag = conn.getHeaderField("ETag")
            val body = if (code == HttpURLConnection.HTTP_OK) {
                conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            } else {
                ""
            }
            HttpFetchResult(code, body, respEtag)
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun fetchTextFollowingRedirects(initialUrl: String): String? {
        var currentUrl = initialUrl
        repeat(6) {
            val parsed = URL(currentUrl)
            val conn = (parsed.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "AeroDesk")
            }
            try {
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location")
                    if (loc.isNullOrBlank()) return null
                    currentUrl = URL(parsed, loc).toString()
                } else if (code == HttpURLConnection.HTTP_OK) {
                    return conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                } else {
                    return null
                }
            } finally {
                runCatching { conn.disconnect() }
            }
        }
        return null
    }

    private fun friendlyNetworkError(label: String, t: Throwable): String {
        return when (t) {
            is UnknownHostException -> "$label failed: no internet or DNS unreachable."
            is java.net.SocketTimeoutException -> "$label timed out. Check connection and try again."
            else -> "$label failed: ${t.message ?: t::class.java.simpleName}"
        }
    }

    companion object {
        private const val APP_RELEASES_URL = "https://api.github.com/repos/Always-Possible/AeroDesk/releases"
        private const val PACK_RELEASES_URL = "https://api.github.com/repos/Always-Possible/AeroDesk-Packs/releases"
        private val SHA256_REGEX = Regex("^[0-9a-f]{64}$")
    }
}
