// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.workspace

import java.util.Locale

/**
 * Single consistent binary (1024-based) storage formatter across This PC,
 * Settings, Task Manager, Quick Settings, and Low Storage notifications.
 */
object StorageFormatter {

    const val BYTES_PER_KIB = 1024.0
    const val BYTES_PER_MIB = 1024.0 * 1024.0
    const val BYTES_PER_GIB = 1024.0 * 1024.0 * 1024.0
    const val LOW_STORAGE_THRESHOLD_MB = 20L * 1024L // 20 GiB

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L).toDouble()
        return when {
            safe >= BYTES_PER_GIB -> String.format(Locale.US, "%.1f GiB", safe / BYTES_PER_GIB)
            safe >= BYTES_PER_MIB -> String.format(Locale.US, "%.1f MiB", safe / BYTES_PER_MIB)
            safe >= BYTES_PER_KIB -> String.format(Locale.US, "%.0f KiB", safe / BYTES_PER_KIB)
            else -> "$bytes B"
        }
    }

    fun formatMb(mb: Long): String {
        val safe = mb.coerceAtLeast(0L)
        return if (safe >= 1024L) {
            String.format(Locale.US, "%.1f GiB", safe.toDouble() / 1024.0)
        } else {
            "$safe MiB"
        }
    }
}
