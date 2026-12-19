// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.manifests

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Parses AeroDesk runtime pack manifests and enforces SHA-256 verification before unpacking.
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

    suspend fun computeSha256(file: File): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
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
        pack: RuntimePack
    ): PackVerificationResult {
        if (isPlaceholderHash(pack.sha256)) {
            return PackVerificationResult(
                verified = false,
                actualSha256 = null,
                reason = "Pack '${pack.id}' still uses a Milestone 2 placeholder digest (${pack.sha256}); refusing unpack."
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
        val expected = pack.sha256.trim().lowercase()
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

    companion object {
        private val SHA256_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")
    }
}
