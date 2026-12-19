// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.state

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

enum class ThemeMode {
    DARK,
    LIGHT
}

enum class AccentPreset(val label: String, val colorLong: Long) {
    BLUE("Blue", 0xFF3B82F6),
    CYAN("Cyan", 0xFF0078D4),
    VIOLET("Violet", 0xFF8B5CF6),
    EMERALD("Emerald", 0xFF10B981),
    AMBER("Amber", 0xFFF59E0B)
}

enum class WallpaperPreset(val label: String) {
    SLATE_DARK("Neutral Slate"),
    MICA_BLUE("Mica Depth"),
    AURORA_CYAN("Geometric Prism"),
    SOLID_CHARCOAL("Solid Charcoal"),
    SOLID_OBSIDIAN("Solid Obsidian"),
    CUSTOM_IMAGE("Custom Photo")
}

enum class TaskbarAlignment {
    CENTER,
    LEFT
}

enum class ClockFormat {
    H12,
    H24
}

enum class DesktopIconSize(val label: String, val iconDp: Float, val cellWidthDp: Float) {
    SMALL("Small icons", 30f, 76f),
    MEDIUM("Medium icons", 38f, 88f),
    LARGE("Large icons", 46f, 100f)
}

enum class AndroidAppLaunchMode(val label: String) {
    PC_FREEFORM("PC Freeform Window"),
    EMBEDDED_VIRTUAL_DISPLAY("Embedded VirtualDisplay"),
    STANDARD_FULLSCREEN("Standard Fullscreen")
}

data class PersonalizationState(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.CYAN,
    val wallpaperPreset: WallpaperPreset = WallpaperPreset.SLATE_DARK,
    val customWallpaperPath: String? = null,
    val taskbarAlignment: TaskbarAlignment = TaskbarAlignment.CENTER,
    val clockFormat: ClockFormat = ClockFormat.H12,
    val desktopIconSize: DesktopIconSize = DesktopIconSize.MEDIUM,
    val showDesktopIcons: Boolean = true,
    val singleTapOpen: Boolean = true,
    val touchMode: Boolean = true,
    val brightnessPreview: Float = 0.85f,
    val pinnedAndroidPackages: Set<String> = emptySet(),
    val androidAppLaunchMode: AndroidAppLaunchMode = AndroidAppLaunchMode.PC_FREEFORM,
    val maxEmbeddedWindows: Int = 0, // 0 = Unlimited (default)
    val embeddedTargetFps: Int = 30
)

class PersonalizationPrefs(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): PersonalizationState {
        val customPath = prefs.getString(KEY_CUSTOM_WALLPAPER, null)?.takeIf {
            File(it).exists()
        }
        val wallpaper = enumOrDefault(
            prefs.getString(KEY_WALLPAPER, null),
            WallpaperPreset.SLATE_DARK
        ).let { preset ->
            if (preset == WallpaperPreset.CUSTOM_IMAGE && customPath == null) {
                WallpaperPreset.SLATE_DARK
            } else {
                preset
            }
        }

        return PersonalizationState(
            themeMode = enumOrDefault(prefs.getString(KEY_THEME, null), ThemeMode.DARK),
            accentPreset = enumOrDefault(prefs.getString(KEY_ACCENT, null), AccentPreset.CYAN),
            wallpaperPreset = wallpaper,
            customWallpaperPath = customPath,
            taskbarAlignment = enumOrDefault(
                prefs.getString(KEY_TASKBAR_ALIGN, null),
                TaskbarAlignment.CENTER
            ),
            clockFormat = enumOrDefault(prefs.getString(KEY_CLOCK_FORMAT, null), ClockFormat.H12),
            desktopIconSize = enumOrDefault(
                prefs.getString(KEY_ICON_SIZE, null),
                DesktopIconSize.MEDIUM
            ),
            showDesktopIcons = prefs.getBoolean(KEY_SHOW_ICONS, true),
            singleTapOpen = prefs.getBoolean(KEY_SINGLE_TAP, true),
            touchMode = prefs.getBoolean(KEY_TOUCH_MODE, true),
            brightnessPreview = prefs.getFloat(KEY_BRIGHTNESS, 0.85f).coerceIn(0.25f, 1.0f),
            pinnedAndroidPackages = prefs.getStringSet(KEY_PINNED_ANDROID_APPS, emptySet())
                ?.toSet().orEmpty(),
            androidAppLaunchMode = enumOrDefault(
                prefs.getString(KEY_ANDROID_LAUNCH_MODE, null),
                AndroidAppLaunchMode.PC_FREEFORM
            ),
            maxEmbeddedWindows = prefs.getInt(KEY_MAX_EMBEDDED_WINDOWS, 0).coerceAtLeast(0),
            embeddedTargetFps = prefs.getInt(KEY_EMBEDDED_TARGET_FPS, 30).let {
                if (it == 60) 60 else 30
            }
        )
    }

    fun save(state: PersonalizationState) {
        prefs.edit()
            .putString(KEY_THEME, state.themeMode.name)
            .putString(KEY_ACCENT, state.accentPreset.name)
            .putString(KEY_WALLPAPER, state.wallpaperPreset.name)
            .putString(KEY_CUSTOM_WALLPAPER, state.customWallpaperPath)
            .putString(KEY_TASKBAR_ALIGN, state.taskbarAlignment.name)
            .putString(KEY_CLOCK_FORMAT, state.clockFormat.name)
            .putString(KEY_ICON_SIZE, state.desktopIconSize.name)
            .putBoolean(KEY_SHOW_ICONS, state.showDesktopIcons)
            .putBoolean(KEY_SINGLE_TAP, state.singleTapOpen)
            .putBoolean(KEY_TOUCH_MODE, state.touchMode)
            .putFloat(KEY_BRIGHTNESS, state.brightnessPreview)
            .putStringSet(KEY_PINNED_ANDROID_APPS, state.pinnedAndroidPackages)
            .putString(KEY_ANDROID_LAUNCH_MODE, state.androidAppLaunchMode.name)
            .putInt(KEY_MAX_EMBEDDED_WINDOWS, state.maxEmbeddedWindows)
            .putInt(KEY_EMBEDDED_TARGET_FPS, state.embeddedTargetFps)
            .apply()
    }

    fun importCustomWallpaper(uri: Uri): Result<String> = runCatching {
        val dir = File(appContext.filesDir, "wallpaper").apply { mkdirs() }
        val target = File(dir, "custom_wallpaper.img")
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output, bufferSize = 16384)
            }
        } ?: error("Cannot open selected image stream")

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(target.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            target.delete()
            error("Selected file is not a valid image")
        }
        target.absolutePath
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, fallback: T): T {
        if (raw.isNullOrBlank()) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }

    companion object {
        private const val PREFS_NAME = "aerodesk_personalization"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_ACCENT = "accent_preset"
        private const val KEY_WALLPAPER = "wallpaper_preset"
        private const val KEY_CUSTOM_WALLPAPER = "custom_wallpaper_path"
        private const val KEY_TASKBAR_ALIGN = "taskbar_alignment"
        private const val KEY_CLOCK_FORMAT = "clock_format"
        private const val KEY_ICON_SIZE = "desktop_icon_size"
        private const val KEY_SHOW_ICONS = "show_desktop_icons"
        private const val KEY_SINGLE_TAP = "single_tap_open"
        private const val KEY_TOUCH_MODE = "touch_mode"
        private const val KEY_BRIGHTNESS = "brightness_preview"
        private const val KEY_PINNED_ANDROID_APPS = "pinned_android_apps"
        private const val KEY_ANDROID_LAUNCH_MODE = "android_app_launch_mode"
        private const val KEY_MAX_EMBEDDED_WINDOWS = "max_embedded_windows"
        private const val KEY_EMBEDDED_TARGET_FPS = "embedded_target_fps"
    }
}
