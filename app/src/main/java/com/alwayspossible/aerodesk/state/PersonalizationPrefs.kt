// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.state

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import com.alwayspossible.aerodesk.apps.InstalledWineApp
import com.alwayspossible.aerodesk.apps.PinnedWineAppCodec
import java.io.File
import java.io.FileOutputStream

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System default")
}

enum class AccentPreset(val label: String, val colorLong: Long) {
    BLUE("Blue", 0xFF3B82F6),
    CYAN("Cyan", 0xFF0078D4),
    VIOLET("Violet", 0xFF8B5CF6),
    EMERALD("Emerald", 0xFF10B981),
    AMBER("Amber", 0xFFF59E0B)
}

enum class WallpaperPreset(val label: String) {
    MIDNIGHT_RIBBON("Midnight Ribbon"),
    DEEP_GRAPHITE("Deep Graphite"),
    AURORA_SLATE("Aurora Slate"),
    MINIMAL_OBSIDIAN("Minimal Obsidian"),
    CUSTOM_IMAGE("Pick Photo")
}

enum class WallpaperFit(val label: String) {
    FILL("Fill"),
    FIT("Fit"),
    CENTER("Center")
}

enum class TaskbarAlignment {
    CENTER,
    LEFT
}

enum class TaskbarSearchMode(val label: String) {
    HIDE("Hide"),
    ICON_ONLY("Search icon only"),
    ICON_AND_LABEL("Search icon and label"),
    SEARCH_BOX("Search box")
}

enum class StartLayoutMode(val label: String) {
    COLUMNS_4("4 Columns"),
    DEFAULT("Default"),
    COLUMNS_6("6 Columns")
}

enum class StatusbarMode(val label: String) {
    HIDDEN("Hidden"),
    SHOW_ON_TAP("Show on tap")
}

enum class DisplayOrientationMode(val label: String) {
    LANDSCAPE("Landscape"),
    AUTO("Auto"),
    PORTRAIT("Portrait")
}

enum class IconPackMode(val label: String) {
    DEFAULT("AeroDesk Clean"),
    MONOCHROME("Monochrome Slate"),
    HIGH_CONTRAST("High Contrast")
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
    val transparencyEffect: Boolean = true,
    val accentPreset: AccentPreset = AccentPreset.CYAN,
    val wallpaperPreset: WallpaperPreset = WallpaperPreset.MIDNIGHT_RIBBON,
    val wallpaperFit: WallpaperFit = WallpaperFit.FILL,
    val customWallpaperPath: String? = null,
    val taskbarAlignment: TaskbarAlignment = TaskbarAlignment.CENTER,
    val taskbarSearchMode: TaskbarSearchMode = TaskbarSearchMode.SEARCH_BOX,
    val showWidgets: Boolean = true,
    val startLayoutMode: StartLayoutMode = StartLayoutMode.DEFAULT,
    val startSearchFocus: Boolean = false,
    val clockFormat: ClockFormat = ClockFormat.H12,
    val desktopIconSize: DesktopIconSize = DesktopIconSize.MEDIUM,
    val showDesktopIcons: Boolean = true,
    val singleTapOpen: Boolean = true,
    val touchMode: Boolean = true,
    val mousePointerSpeed: Int = 7,
    val brightnessPreview: Float = 0.85f,
    val uiScale: Float = 0.75f,
    val statusbarMode: StatusbarMode = StatusbarMode.HIDDEN,
    val displayOrientation: DisplayOrientationMode = DisplayOrientationMode.LANDSCAPE,
    val rotationLock: Boolean = false,
    val profileName: String = "Administrator",
    val avatarPath: String? = null,
    val explorerShowExtensions: Boolean = true,
    val explorerShowHidden: Boolean = false,
    val iconPackMode: IconPackMode = IconPackMode.DEFAULT,
    val webApps: List<WebAppShortcut> = emptyList(),
    val pinnedAndroidPackages: Set<String> = emptySet(),
    val pinnedWineApps: List<InstalledWineApp> = emptyList(),
    val androidAppLaunchMode: AndroidAppLaunchMode = AndroidAppLaunchMode.PC_FREEFORM,
    val maxEmbeddedWindows: Int = 0, // 0 = Unlimited (default)
    val embeddedTargetFps: Int = 30,
    val includePrereleases: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val lastUpdateCheckMs: Long = 0L,
    val updateEtagApp: String? = null,
    val updateEtagPacks: String? = null
)

class PersonalizationPrefs(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): PersonalizationState {
        val customPath = prefs.getString(KEY_CUSTOM_WALLPAPER, null)?.takeIf {
            File(it).exists()
        }
        val avatar = prefs.getString(KEY_AVATAR_PATH, null)?.takeIf {
            File(it).exists()
        }
        val wallpaper = enumOrDefault(
            prefs.getString(KEY_WALLPAPER, null),
            WallpaperPreset.MIDNIGHT_RIBBON
        ).let { preset ->
            if (preset == WallpaperPreset.CUSTOM_IMAGE && customPath == null) {
                WallpaperPreset.MIDNIGHT_RIBBON
            } else {
                preset
            }
        }

        return PersonalizationState(
            themeMode = enumOrDefault(prefs.getString(KEY_THEME, null), ThemeMode.DARK),
            transparencyEffect = prefs.getBoolean(KEY_TRANSPARENCY, true),
            accentPreset = enumOrDefault(prefs.getString(KEY_ACCENT, null), AccentPreset.CYAN),
            wallpaperPreset = wallpaper,
            wallpaperFit = enumOrDefault(prefs.getString(KEY_WALLPAPER_FIT, null), WallpaperFit.FILL),
            customWallpaperPath = customPath,
            taskbarAlignment = enumOrDefault(
                prefs.getString(KEY_TASKBAR_ALIGN, null),
                TaskbarAlignment.CENTER
            ),
            taskbarSearchMode = enumOrDefault(
                prefs.getString(KEY_TASKBAR_SEARCH_MODE, null),
                TaskbarSearchMode.SEARCH_BOX
            ),
            showWidgets = prefs.getBoolean(KEY_SHOW_WIDGETS, true),
            startLayoutMode = enumOrDefault(
                prefs.getString(KEY_START_LAYOUT_MODE, null),
                StartLayoutMode.DEFAULT
            ),
            startSearchFocus = prefs.getBoolean(KEY_START_SEARCH_FOCUS, false),
            clockFormat = enumOrDefault(prefs.getString(KEY_CLOCK_FORMAT, null), ClockFormat.H12),
            desktopIconSize = enumOrDefault(
                prefs.getString(KEY_ICON_SIZE, null),
                DesktopIconSize.MEDIUM
            ),
            showDesktopIcons = prefs.getBoolean(KEY_SHOW_ICONS, true),
            singleTapOpen = prefs.getBoolean(KEY_SINGLE_TAP, true),
            touchMode = prefs.getBoolean(KEY_TOUCH_MODE, true),
            mousePointerSpeed = prefs.getInt(KEY_MOUSE_SPEED, 7).coerceIn(1, 10),
            brightnessPreview = prefs.getFloat(KEY_BRIGHTNESS, 0.85f).coerceIn(0.25f, 1.0f),
            uiScale = prefs.getFloat(KEY_UI_SCALE, 0.75f).let { raw ->
                when {
                    raw <= 0.80f -> 0.75f
                    raw <= 0.92f -> 0.85f
                    raw <= 1.12f -> 1.0f
                    else -> 1.25f
                }
            },
            statusbarMode = enumOrDefault(
                prefs.getString(KEY_STATUSBAR_MODE, null),
                StatusbarMode.HIDDEN
            ),
            displayOrientation = enumOrDefault(
                prefs.getString(KEY_DISPLAY_ORIENTATION, null),
                DisplayOrientationMode.LANDSCAPE
            ),
            rotationLock = prefs.getBoolean(KEY_ROTATION_LOCK, false),
            profileName = prefs.getString(KEY_PROFILE_NAME, "Administrator")
                ?.takeIf { it.isNotBlank() } ?: "Administrator",
            avatarPath = avatar,
            explorerShowExtensions = prefs.getBoolean(KEY_EXPLORER_SHOW_EXT, true),
            explorerShowHidden = prefs.getBoolean(KEY_EXPLORER_SHOW_HIDDEN, false),
            iconPackMode = enumOrDefault(
                prefs.getString(KEY_ICON_PACK, null),
                IconPackMode.DEFAULT
            ),
            webApps = WebAppShortcutCodec.decode(prefs.getString(KEY_WEB_APPS, null)),
            pinnedAndroidPackages = prefs.getStringSet(KEY_PINNED_ANDROID_APPS, emptySet())
                ?.toSet().orEmpty(),
            pinnedWineApps = PinnedWineAppCodec.decode(prefs.getString(KEY_PINNED_WINE_APPS, null)),
            androidAppLaunchMode = enumOrDefault(
                prefs.getString(KEY_ANDROID_LAUNCH_MODE, null),
                AndroidAppLaunchMode.PC_FREEFORM
            ),
            maxEmbeddedWindows = prefs.getInt(KEY_MAX_EMBEDDED_WINDOWS, 0).coerceAtLeast(0),
            embeddedTargetFps = prefs.getInt(KEY_EMBEDDED_TARGET_FPS, 30).let {
                if (it == 60) 60 else 30
            },
            includePrereleases = prefs.getBoolean(KEY_INCLUDE_PRERELEASES, false),
            autoCheckUpdates = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true),
            lastUpdateCheckMs = prefs.getLong(KEY_LAST_UPDATE_CHECK_MS, 0L),
            updateEtagApp = prefs.getString(KEY_UPDATE_ETAG_APP, null),
            updateEtagPacks = prefs.getString(KEY_UPDATE_ETAG_PACKS, null)
        )
    }

    fun save(state: PersonalizationState) {
        prefs.edit()
            .putString(KEY_THEME, state.themeMode.name)
            .putBoolean(KEY_TRANSPARENCY, state.transparencyEffect)
            .putString(KEY_ACCENT, state.accentPreset.name)
            .putString(KEY_WALLPAPER, state.wallpaperPreset.name)
            .putString(KEY_WALLPAPER_FIT, state.wallpaperFit.name)
            .putString(KEY_CUSTOM_WALLPAPER, state.customWallpaperPath)
            .putString(KEY_TASKBAR_ALIGN, state.taskbarAlignment.name)
            .putString(KEY_TASKBAR_SEARCH_MODE, state.taskbarSearchMode.name)
            .putBoolean(KEY_SHOW_WIDGETS, state.showWidgets)
            .putString(KEY_START_LAYOUT_MODE, state.startLayoutMode.name)
            .putBoolean(KEY_START_SEARCH_FOCUS, state.startSearchFocus)
            .putString(KEY_CLOCK_FORMAT, state.clockFormat.name)
            .putString(KEY_ICON_SIZE, state.desktopIconSize.name)
            .putBoolean(KEY_SHOW_ICONS, state.showDesktopIcons)
            .putBoolean(KEY_SINGLE_TAP, state.singleTapOpen)
            .putBoolean(KEY_TOUCH_MODE, state.touchMode)
            .putInt(KEY_MOUSE_SPEED, state.mousePointerSpeed)
            .putFloat(KEY_BRIGHTNESS, state.brightnessPreview)
            .putFloat(KEY_UI_SCALE, state.uiScale)
            .putString(KEY_STATUSBAR_MODE, state.statusbarMode.name)
            .putString(KEY_DISPLAY_ORIENTATION, state.displayOrientation.name)
            .putBoolean(KEY_ROTATION_LOCK, state.rotationLock)
            .putString(KEY_PROFILE_NAME, state.profileName)
            .putString(KEY_AVATAR_PATH, state.avatarPath)
            .putBoolean(KEY_EXPLORER_SHOW_EXT, state.explorerShowExtensions)
            .putBoolean(KEY_EXPLORER_SHOW_HIDDEN, state.explorerShowHidden)
            .putString(KEY_ICON_PACK, state.iconPackMode.name)
            .putString(KEY_WEB_APPS, WebAppShortcutCodec.encode(state.webApps))
            .putStringSet(KEY_PINNED_ANDROID_APPS, state.pinnedAndroidPackages)
            .putString(KEY_PINNED_WINE_APPS, PinnedWineAppCodec.encode(state.pinnedWineApps))
            .putString(KEY_ANDROID_LAUNCH_MODE, state.androidAppLaunchMode.name)
            .putInt(KEY_MAX_EMBEDDED_WINDOWS, state.maxEmbeddedWindows)
            .putInt(KEY_EMBEDDED_TARGET_FPS, state.embeddedTargetFps)
            .putBoolean(KEY_INCLUDE_PRERELEASES, state.includePrereleases)
            .putBoolean(KEY_AUTO_CHECK_UPDATES, state.autoCheckUpdates)
            .putLong(KEY_LAST_UPDATE_CHECK_MS, state.lastUpdateCheckMs)
            .putString(KEY_UPDATE_ETAG_APP, state.updateEtagApp)
            .putString(KEY_UPDATE_ETAG_PACKS, state.updateEtagPacks)
            .apply()
    }

    fun importCustomWallpaper(uri: Uri): Result<String> = importImageFile(uri, "wallpaper", "custom_wallpaper.img")

    fun importAvatar(uri: Uri): Result<String> = importImageFile(uri, "account", "profile_avatar.img")

    private fun importImageFile(uri: Uri, folder: String, filename: String): Result<String> = runCatching {
        val dir = File(appContext.filesDir, folder).apply { mkdirs() }
        val target = File(dir, filename)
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
        private const val KEY_TRANSPARENCY = "transparency_effect"
        private const val KEY_ACCENT = "accent_preset"
        private const val KEY_WALLPAPER = "wallpaper_preset"
        private const val KEY_WALLPAPER_FIT = "wallpaper_fit"
        private const val KEY_CUSTOM_WALLPAPER = "custom_wallpaper_path"
        private const val KEY_TASKBAR_ALIGN = "taskbar_alignment"
        private const val KEY_TASKBAR_SEARCH_MODE = "taskbar_search_mode"
        private const val KEY_SHOW_WIDGETS = "show_widgets"
        private const val KEY_START_LAYOUT_MODE = "start_layout_mode"
        private const val KEY_START_SEARCH_FOCUS = "start_search_focus"
        private const val KEY_CLOCK_FORMAT = "clock_format"
        private const val KEY_ICON_SIZE = "desktop_icon_size"
        private const val KEY_SHOW_ICONS = "show_desktop_icons"
        private const val KEY_SINGLE_TAP = "single_tap_open"
        private const val KEY_TOUCH_MODE = "touch_mode"
        private const val KEY_MOUSE_SPEED = "mouse_pointer_speed"
        private const val KEY_BRIGHTNESS = "brightness_preview"
        private const val KEY_UI_SCALE = "ui_scale"
        private const val KEY_STATUSBAR_MODE = "statusbar_mode"
        private const val KEY_DISPLAY_ORIENTATION = "display_orientation"
        private const val KEY_ROTATION_LOCK = "rotation_lock"
        private const val KEY_PROFILE_NAME = "profile_name"
        private const val KEY_AVATAR_PATH = "avatar_path"
        private const val KEY_EXPLORER_SHOW_EXT = "explorer_show_ext"
        private const val KEY_EXPLORER_SHOW_HIDDEN = "explorer_show_hidden"
        private const val KEY_ICON_PACK = "icon_pack_mode"
        private const val KEY_WEB_APPS = "web_apps_json"
        private const val KEY_PINNED_ANDROID_APPS = "pinned_android_apps"
        private const val KEY_PINNED_WINE_APPS = "pinned_wine_apps_json"
        private const val KEY_ANDROID_LAUNCH_MODE = "android_app_launch_mode"
        private const val KEY_MAX_EMBEDDED_WINDOWS = "max_embedded_windows"
        private const val KEY_EMBEDDED_TARGET_FPS = "embedded_target_fps"
        private const val KEY_INCLUDE_PRERELEASES = "include_prereleases"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
        private const val KEY_LAST_UPDATE_CHECK_MS = "last_update_check_ms"
        private const val KEY_UPDATE_ETAG_APP = "update_etag_app"
        private const val KEY_UPDATE_ETAG_PACKS = "update_etag_packs"
    }
}
