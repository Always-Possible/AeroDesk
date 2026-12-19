// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.apps

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledAndroidApp(
    val packageName: String,
    val label: String,
    val activityName: String
)

/**
 * Queries launchable Android apps via PackageManager and caches bounded 96x96 icon thumbnails
 * in an LruCache to keep memory usage predictable on 6 GB RAM devices.
 */
class AndroidAppRepository(context: Context) {

    private val appContext = context.applicationContext
    private val pm: PackageManager = appContext.packageManager
    private val iconCache = LruCache<String, ImageBitmap>(MAX_CACHED_ICONS)

    suspend fun loadLaunchableApps(): List<InstalledAndroidApp> = withContext(Dispatchers.IO) {
        runCatching {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }

            val selfPkg = appContext.packageName
            val seen = HashSet<String>()
            resolved.mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == selfPkg || !seen.add(pkg)) return@mapNotNull null
                val label = runCatching {
                    info.loadLabel(pm).toString().trim()
                }.getOrDefault(pkg).ifEmpty { pkg }
                val act = info.activityInfo?.name.orEmpty()
                InstalledAndroidApp(
                    packageName = pkg,
                    label = label,
                    activityName = act
                )
            }.sortedBy { it.label.lowercase() }
        }.getOrDefault(emptyList())
    }

    suspend fun loadIcon(packageName: String): ImageBitmap? {
        iconCache.get(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val drawable = pm.getApplicationIcon(packageName)
                val bitmap = Bitmap.createBitmap(ICON_SIZE_PX, ICON_SIZE_PX, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, ICON_SIZE_PX, ICON_SIZE_PX)
                drawable.draw(canvas)
                bitmap.asImageBitmap().also { img ->
                    iconCache.put(packageName, img)
                }
            }.getOrNull()
        }
    }

    fun launchApp(packageName: String, boundsPx: Rect? = null): Result<Unit> = runCatching {
        val launchIntent = pm.getLaunchIntentForPackage(packageName)
            ?: error("No launchable activity found for $packageName")
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (boundsPx != null) {
            val options = ActivityOptions.makeBasic().setLaunchBounds(boundsPx)
            appContext.startActivity(launchIntent, options.toBundle())
        } else {
            appContext.startActivity(launchIntent)
        }
    }

    fun launchAppOnDisplay(packageName: String, displayId: Int): Result<Unit> = runCatching {
        val launchIntent = pm.getLaunchIntentForPackage(packageName)
            ?: error("No launchable activity found for $packageName")
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = ActivityOptions.makeBasic().setLaunchDisplayId(displayId)
        appContext.startActivity(launchIntent, options.toBundle())
    }

    fun computeCenteredWindowBoundsPx(): Rect {
        val dm = appContext.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val left = (w * 0.12f).toInt()
        val right = (w * 0.88f).toInt()
        val top = (h * 0.08f).toInt()
        val bottom = (h * 0.86f).toInt()
        return Rect(left, top, right.coerceAtLeast(left + 320), bottom.coerceAtLeast(top + 240))
    }

    fun openAppInfo(packageName: String): Result<Unit> = runCatching {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
    }

    companion object {
        private const val ICON_SIZE_PX = 96
        private const val MAX_CACHED_ICONS = 128
    }
}
