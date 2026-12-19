// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.hostbridge

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import org.json.JSONObject

data class TelemetrySnapshot(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val freeStorageMb: Long,
    val totalStorageMb: Long,
    val thermalStatus: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("batteryPercent", batteryPercent)
        put("isCharging", isCharging)
        put("totalRamMb", totalRamMb)
        put("availableRamMb", availableRamMb)
        put("freeStorageMb", freeStorageMb)
        put("totalStorageMb", totalStorageMb)
        put("thermalStatus", thermalStatus)
    }
}

object TelemetryCollector {
    private const val BYTES_PER_MB = 1024L * 1024L

    fun collect(context: Context): TelemetrySnapshot {
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPercent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).toInt().coerceIn(0, 100)
        } else {
            -1
        }

        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val (totalRamMb, availableRamMb) = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (am != null) {
                val info = ActivityManager.MemoryInfo()
                am.getMemoryInfo(info)
                Pair(info.totalMem / BYTES_PER_MB, info.availMem / BYTES_PER_MB)
            } else {
                Pair(0L, 0L)
            }
        }.getOrDefault(Pair(0L, 0L))

        val (freeStorageMb, totalStorageMb) = runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            Pair(stat.availableBytes / BYTES_PER_MB, stat.totalBytes / BYTES_PER_MB)
        }.getOrDefault(Pair(0L, 0L))

        val thermalStatus = readThermalStatus(context)

        return TelemetrySnapshot(
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            freeStorageMb = freeStorageMb,
            totalStorageMb = totalStorageMb,
            thermalStatus = thermalStatus
        )
    }

    private fun readThermalStatus(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return "API_28_N/A"
        }
        return runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            when (pm?.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "NOMINAL"
                PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT"
                PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE"
                PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
                PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN"
                else -> "UNKNOWN"
            }
        }.getOrDefault("UNKNOWN")
    }
}
