// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.apps

import android.content.Context
import com.alwayspossible.aerodesk.backend.WineBackend
import com.alwayspossible.aerodesk.manifests.PackManager
import com.alwayspossible.aerodesk.privilege.PrivilegeKind
import com.alwayspossible.aerodesk.privilege.PrivilegeProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class InstalledWineApp(
    val id: String,
    val name: String,
    val chrootExePath: String,
    val windowsPath: String,
    val sourceDir: String
)

object PinnedWineAppCodec {
    fun encode(apps: List<InstalledWineApp>): String {
        val arr = JSONArray()
        apps.forEach { app ->
            arr.put(
                JSONObject()
                    .put("id", app.id)
                    .put("name", app.name)
                    .put("chrootExePath", app.chrootExePath)
                    .put("windowsPath", app.windowsPath)
                    .put("sourceDir", app.sourceDir)
            )
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<InstalledWineApp> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val chroot = obj.optString("chrootExePath").trim()
                    val name = obj.optString("name").trim()
                    if (chroot.isEmpty() || name.isEmpty()) continue
                    add(
                        InstalledWineApp(
                            id = obj.optString("id").ifBlank { chroot.lowercase() },
                            name = name,
                            chrootExePath = chroot,
                            windowsPath = obj.optString("windowsPath").ifBlank { chrootToWindowsPath(chroot) },
                            sourceDir = obj.optString("sourceDir")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun chrootToWindowsPath(chrootPath: String): String {
        val prefix = "/root/.wine/drive_c/"
        return if (chrootPath.startsWith(prefix)) {
            "C:\\" + chrootPath.removePrefix(prefix).replace('/', '\\')
        } else {
            chrootPath
        }
    }
}

/**
 * Lightweight indexer for Windows apps installed inside the Wine prefix (drive_c).
 * Scans Start Menu .lnk shortcuts and Program Files executables via direct I/O or a
 * single ROOT_SU shell call when /root/.wine is root-owned.
 */
class WineAppIndexer(
    private val context: Context,
    private val packManager: PackManager
) {
    @Volatile
    private var cachedApps: List<InstalledWineApp> = emptyList()

    fun getCached(): List<InstalledWineApp> = cachedApps

    suspend fun scanInstalledApps(provider: PrivilegeProvider): List<InstalledWineApp> =
        withContext(Dispatchers.IO) {
            val packDir = packManager.getInstalledPackDir(context, WineBackend.PACK_ID)
            if (packDir == null) {
                cachedApps = emptyList()
                return@withContext emptyList()
            }
            val driveCDir = File(packDir, "root/.wine/drive_c")
            val discovered = if (driveCDir.exists() && driveCDir.isDirectory && driveCDir.canRead()) {
                scanDirect(driveCDir)
            } else if (provider.kind == PrivilegeKind.ROOT_SU) {
                scanViaRoot(provider, packDir)
            } else {
                emptyList()
            }
            val sorted = discovered
                .distinctBy { it.chrootExePath.lowercase() }
                .sortedBy { it.name.lowercase() }
            cachedApps = sorted
            sorted
        }

    private fun scanDirect(driveCDir: File): List<InstalledWineApp> {
        val byChroot = linkedMapOf<String, InstalledWineApp>()
        val lnkDirs = listOf(
            File(driveCDir, "ProgramData/Microsoft/Windows/Start Menu/Programs"),
            File(driveCDir, "users/root/AppData/Roaming/Microsoft/Windows/Start Menu/Programs")
        )
        for (dir in lnkDirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            dir.walkTopDown().maxDepth(4).filter { it.isFile && it.name.endsWith(".lnk", ignoreCase = true) }
                .forEach { lnk ->
                    val label = lnk.name.removeSuffix(".lnk").removeSuffix(".LNK").trim()
                    if (isIgnoredName(label)) return@forEach
                    val winTarget = runCatching { extractExePathFromLnk(lnk.readBytes()) }.getOrNull()
                    if (winTarget != null) {
                        val chroot = windowsToChrootPath(winTarget)
                        if (chroot != null && !isIgnoredExe(chroot.substringAfterLast('/'))) {
                            byChroot[chroot.lowercase()] = InstalledWineApp(
                                id = chroot.lowercase(),
                                name = label,
                                chrootExePath = chroot,
                                windowsPath = winTarget,
                                sourceDir = lnk.parentFile?.name.orEmpty()
                            )
                        }
                    }
                }
        }

        val pfDirs = listOf(
            File(driveCDir, "Program Files"),
            File(driveCDir, "Program Files (x86)")
        )
        for (pf in pfDirs) {
            if (!pf.exists() || !pf.isDirectory) continue
            pf.walkTopDown().maxDepth(3).filter { it.isFile && it.name.endsWith(".exe", ignoreCase = true) }
                .forEach { exe ->
                    val exeName = exe.name
                    if (isIgnoredExe(exeName)) return@forEach
                    val rel = exe.relativeTo(driveCDir).path.replace(File.separatorChar, '/')
                    val chroot = "/root/.wine/drive_c/$rel"
                    val key = chroot.lowercase()
                    if (key !in byChroot) {
                        val winPath = "C:\\" + rel.replace('/', '\\')
                        val pretty = friendlyExeName(exeName, exe.parentFile?.name.orEmpty())
                        byChroot[key] = InstalledWineApp(
                            id = key,
                            name = pretty,
                            chrootExePath = chroot,
                            windowsPath = winPath,
                            sourceDir = exe.parentFile?.name.orEmpty()
                        )
                    }
                }
        }
        return byChroot.values.toList()
    }

    private suspend fun scanViaRoot(provider: PrivilegeProvider, packDir: File): List<InstalledWineApp> {
        val rootPath = runCatching { packDir.canonicalPath }.getOrNull() ?: return emptyList()
        val rq = rootPath.replace("'", "'\\''")
        val script = buildString {
            appendLine("R='$rq'")
            appendLine("D=\"\$R/root/.wine/drive_c\"")
            appendLine("[ -d \"\$D\" ] || exit 0")
            appendLine("chmod 0755 \"\$R/root\" \"\$R/root/.wine\" \"\$D\" 2>/dev/null || true")
            appendLine("for sub in 'ProgramData/Microsoft/Windows/Start Menu/Programs' 'users/root/AppData/Roaming/Microsoft/Windows/Start Menu/Programs'; do")
            appendLine("  if [ -d \"\$D/\$sub\" ]; then")
            appendLine("    find \"\$D/\$sub\" -maxdepth 4 -type f -iname '*.lnk' 2>/dev/null | while IFS= read -r f; do")
            appendLine("      tgt=\"\"")
            appendLine("      if command -v chroot >/dev/null 2>&1 && [ -x \"\$R/usr/bin/python3\" ]; then")
            appendLine("        rel=\"\${f#\$D/}\"")
            appendLine("        tgt=\$(chroot \"\$R\" /usr/bin/python3 -c \"import re,sys; d=open(sys.argv[1],'rb').read(); p=re.compile(r'([A-Za-z]:\\\\[ -~]{2,220}\\.exe)',re.I); m=p.search(d.decode('latin-1','ignore')) or p.search(d.decode('utf-16le','ignore')); print(m.group(1) if m else '')\" \"/root/.wine/drive_c/\$rel\" 2>/dev/null || true)")
            appendLine("      fi")
            appendLine("      if [ -z \"\$tgt\" ]; then tgt=\$(grep -aoE '[A-Za-z]:\\\\[ -~]{2,220}\\.exe' \"\$f\" 2>/dev/null | head -n1 || true); fi")
            appendLine("      rel=\"\${f#\$D/}\"")
            appendLine("      printf 'LNK\\t%s\\t%s\\n' \"\$rel\" \"\$tgt\"")
            appendLine("    done")
            appendLine("  fi")
            appendLine("done")
            appendLine("for pf in 'Program Files' 'Program Files (x86)'; do")
            appendLine("  if [ -d \"\$D/\$pf\" ]; then")
            appendLine("    find \"\$D/\$pf\" -maxdepth 3 -type f -iname '*.exe' 2>/dev/null | while IFS= read -r f; do")
            appendLine("      rel=\"\${f#\$D/}\"")
            appendLine("      printf 'EXE\\t%s\\n' \"\$rel\"")
            appendLine("    done")
            appendLine("  fi")
            appendLine("done")
        }
        val res = runCatching { provider.exec(script, timeoutMs = 10_000L) }.getOrNull() ?: return emptyList()
        val byChroot = linkedMapOf<String, InstalledWineApp>()
        res.stdout.lineSequence().forEach { line ->
            val parts = line.split('\t')
            when (parts.firstOrNull()) {
                "LNK" -> {
                    if (parts.size >= 3) {
                        val rel = parts[1].trim()
                        val winTarget = parts[2].trim()
                        val label = rel.substringAfterLast('/').removeSuffix(".lnk").removeSuffix(".LNK").trim()
                        if (label.isNotEmpty() && !isIgnoredName(label) && winTarget.isNotEmpty()) {
                            val chroot = windowsToChrootPath(winTarget)
                            if (chroot != null && !isIgnoredExe(chroot.substringAfterLast('/'))) {
                                byChroot[chroot.lowercase()] = InstalledWineApp(
                                    id = chroot.lowercase(),
                                    name = label,
                                    chrootExePath = chroot,
                                    windowsPath = winTarget,
                                    sourceDir = rel.substringBeforeLast('/', "")
                                )
                            }
                        }
                    }
                }
                "EXE" -> {
                    if (parts.size >= 2) {
                        val rel = parts[1].trim().trimStart('/')
                        val exeName = rel.substringAfterLast('/')
                        if (rel.isNotEmpty() && !isIgnoredExe(exeName)) {
                            val chroot = "/root/.wine/drive_c/$rel"
                            val key = chroot.lowercase()
                            if (key !in byChroot) {
                                val parent = rel.substringBeforeLast('/', "").substringAfterLast('/')
                                byChroot[key] = InstalledWineApp(
                                    id = key,
                                    name = friendlyExeName(exeName, parent),
                                    chrootExePath = chroot,
                                    windowsPath = "C:\\" + rel.replace('/', '\\'),
                                    sourceDir = parent
                                )
                            }
                        }
                    }
                }
            }
        }
        return byChroot.values.toList()
    }

    private fun extractExePathFromLnk(bytes: ByteArray): String? {
        val ascii = String(bytes, Charsets.ISO_8859_1)
        val regex = Regex("""([A-Za-z]:\\[ -~]{2,220}\.exe)""", RegexOption.IGNORE_CASE)
        regex.find(ascii)?.let { return it.groupValues[1] }
        val utf16 = runCatching { String(bytes, Charsets.UTF_16LE) }.getOrNull().orEmpty()
        regex.find(utf16)?.let { return it.groupValues[1] }
        return null
    }

    private fun windowsToChrootPath(winPath: String): String? {
        val cleaned = winPath.trim().trim('"').replace('/', '\\')
        if (!cleaned.matches(Regex("^[cC]:\\\\.+"))) return null
        return "/root/.wine/drive_c/" + cleaned.substring(3).replace('\\', '/')
    }

    private fun isIgnoredName(label: String): Boolean {
        val low = label.lowercase()
        return low.contains("uninstall") ||
            low.contains("remove ") ||
            low.endsWith(" help") ||
            low.contains("readme") ||
            low.contains("website") ||
            low.contains("documentation")
    }

    private fun isIgnoredExe(exeName: String): Boolean {
        val low = exeName.lowercase()
        if (low in BUILTIN_IGNORED_EXES) return true
        return low.startsWith("unins") ||
            low.contains("uninstall") ||
            low.contains("crash") ||
            low.contains("reporter") ||
            low.contains("updater") ||
            low.contains("elevat") ||
            low.contains("helper") ||
            low.contains("setup") ||
            low.contains("installer") ||
            low.contains("vcredist") ||
            low.contains("dxsetup") ||
            low.contains("webview") ||
            low.contains("service")
    }

    private fun friendlyExeName(exeName: String, folderName: String): String {
        val low = exeName.lowercase()
        KNOWN_FRIENDLY_NAMES[low]?.let { return it }
        val base = exeName.substringBeforeLast('.')
        return if (folderName.isNotBlank() &&
            !folderName.equals("Program Files", ignoreCase = true) &&
            !folderName.equals("Program Files (x86)", ignoreCase = true) &&
            !base.contains(folderName, ignoreCase = true) &&
            base.length <= 6
        ) {
            "$folderName ($base)"
        } else {
            base
        }
    }

    companion object {
        private val BUILTIN_IGNORED_EXES = setOf(
            "iexplore.exe",
            "wmplayer.exe",
            "wordpad.exe",
            "notepad.exe",
            "winefile.exe",
            "winedbg.exe",
            "regedit.exe",
            "cmd.exe",
            "msiexec.exe",
            "explorer.exe",
            "rundll32.exe",
            "svchost.exe",
            "services.exe",
            "conhost.exe",
            "7z.exe",
            "7zg.exe"
        )

        private val KNOWN_FRIENDLY_NAMES = mapOf(
            "7zfm.exe" to "7-Zip File Manager",
            "notepad++.exe" to "Notepad++",
            "vlc.exe" to "VLC Media Player",
            "sumatrapdf.exe" to "SumatraPDF",
            "putty.exe" to "PuTTY",
            "winrar.exe" to "WinRAR",
            "gimp.exe" to "GIMP",
            "inkscape.exe" to "Inkscape"
        )
    }
}
