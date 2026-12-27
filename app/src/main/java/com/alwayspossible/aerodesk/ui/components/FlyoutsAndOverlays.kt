// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.BuildConfig
import com.alwayspossible.aerodesk.apps.InstalledAndroidApp
import com.alwayspossible.aerodesk.apps.InstalledWineApp
import com.alwayspossible.aerodesk.state.AeroDeskUiState
import com.alwayspossible.aerodesk.state.AndroidAppLaunchMode
import com.alwayspossible.aerodesk.state.ExplorerLocation
import com.alwayspossible.aerodesk.state.NotificationSeverity
import com.alwayspossible.aerodesk.state.SettingsCategory
import com.alwayspossible.aerodesk.state.StartLayoutMode
import com.alwayspossible.aerodesk.state.StartMenuFilter
import com.alwayspossible.aerodesk.state.StartMenuTab
import com.alwayspossible.aerodesk.state.ThemeMode
import com.alwayspossible.aerodesk.state.WebAppShortcut
import com.alwayspossible.aerodesk.state.WindowKind
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
import com.alwayspossible.aerodesk.workspace.StorageFormatter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class StartAppEntry(
    val title: String,
    val subtitle: String,
    val glyph: DesktopGlyph,
    val kind: WindowKind,
    val explorerLocation: ExplorerLocation? = null,
    val settingsCategory: SettingsCategory? = null
)

@Composable
fun StartMenuOverlay(
    state: AeroDeskUiState,
    onSearchChange: (String) -> Unit,
    onSelectTab: (StartMenuTab) -> Unit,
    onSelectFilter: (StartMenuFilter) -> Unit,
    onToggleAllApps: () -> Unit,
    onTogglePowerMenu: () -> Unit,
    onLaunchApp: (WindowKind, ExplorerLocation?, SettingsCategory?) -> Unit,
    onOpenWebApp: (WebAppShortcut) -> Unit,
    onOpenWorkspaceFolder: (String) -> Unit,
    onLoadAndroidIcon: suspend (String) -> ImageBitmap?,
    onLaunchAndroidApp: (String, String?) -> Unit,
    onOpenAndroidAppInfo: (String) -> Unit,
    onTogglePinAndroidApp: (String) -> Unit,
    onSetAndroidLaunchMode: (AndroidAppLaunchMode) -> Unit,
    onLaunchWineApp: (InstalledWineApp) -> Unit = {},
    onTogglePinWineApp: (InstalledWineApp) -> Unit = {},
    onRefreshWineApps: () -> Unit = {},
    onLock: () -> Unit,
    onRestartShell: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAeroPalette.current
    val searchFocusRequester = remember { FocusRequester() }
    var filterDropdownOpen by remember { mutableStateOf(false) }

    LaunchedEffect(state.startSearchFocused, state.personalization.startSearchFocus) {
        if (state.startSearchFocused || state.personalization.startSearchFocus) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    val allEntries = remember {
        listOf(
            StartAppEntry("File Explorer", "Browse workspace & drives", DesktopGlyph.FILE_EXPLORER, WindowKind.EXPLORER, ExplorerLocation.HOME),
            StartAppEntry("This PC", "Drives & hardware specs", DesktopGlyph.THIS_PC, WindowKind.EXPLORER, ExplorerLocation.THIS_PC),
            StartAppEntry("AeroBrowser", "Desktop WebView browser", DesktopGlyph.BROWSER, WindowKind.BROWSER),
            StartAppEntry("Visual Studio Code", "Native code-server IDE", DesktopGlyph.VS_CODE, WindowKind.VS_CODE),
            StartAppEntry("Wine Desktop", "Native Windows app window", DesktopGlyph.WINE_APP, WindowKind.WINE_APP),
            StartAppEntry("AeroNotepad", "Tabbed text editor", DesktopGlyph.NOTEPAD, WindowKind.NOTEPAD),
            StartAppEntry("AeroMusic", "Local audio player", DesktopGlyph.MUSIC, WindowKind.MUSIC),
            StartAppEntry("Recycle Bin", "Deleted workspace items", DesktopGlyph.RECYCLE_BIN, WindowKind.EXPLORER, ExplorerLocation.RECYCLE_BIN),
            StartAppEntry("Terminal", "AeroDesk console", DesktopGlyph.TERMINAL, WindowKind.TERMINAL),
            StartAppEntry("Task Manager", "Processes & performance", DesktopGlyph.TASK_MANAGER, WindowKind.TASK_MANAGER),
            StartAppEntry("Settings", "System & personalization", DesktopGlyph.SETTINGS, WindowKind.SETTINGS, settingsCategory = SettingsCategory.SYSTEM),
            StartAppEntry("Personalize", "Wallpaper, theme & taskbar", DesktopGlyph.SETTINGS, WindowKind.SETTINGS, settingsCategory = SettingsCategory.PERSONALIZATION),
            StartAppEntry("Apps & Runtimes", "Wine, Linux Dev & AVF", DesktopGlyph.APPS_RUNTIMES, WindowKind.APPS_RUNTIMES),
            StartAppEntry("About AeroDesk", "Version & licensing", DesktopGlyph.ABOUT, WindowKind.ABOUT)
        )
    }

    val gridColumns = when (state.personalization.startLayoutMode) {
        StartLayoutMode.COLUMNS_4 -> 4
        StartLayoutMode.DEFAULT -> 5
        StartLayoutMode.COLUMNS_6 -> 6
    }

    val avatarBitmap = remember(state.personalization.avatarPath) {
        state.personalization.avatarPath?.let { path ->
            runCatching {
                val f = File(path)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
            }.getOrNull()
        }
    }

    val query = state.startSearchQuery.trim()
    val filteredApps = remember(query, state.startShowAllApps) {
        val base = if (state.startShowAllApps) allEntries.sortedBy { it.title } else allEntries
        if (query.isEmpty()) base else base.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.subtitle.contains(query, ignoreCase = true)
        }
    }
    val filteredFolders = remember(query, state.desktopFolders) {
        if (query.isEmpty()) emptyList() else state.desktopFolders.filter {
            it.name.contains(query, ignoreCase = true)
        }
    }
    val filteredAndroidApps = remember(query, state.androidApps) {
        if (query.isEmpty()) state.androidApps else state.androidApps.filter {
            it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }
    val filteredWineApps = remember(query, state.wineApps) {
        if (query.isEmpty()) state.wineApps else state.wineApps.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.windowsPath.contains(query, ignoreCase = true) ||
                it.chrootExePath.contains(query, ignoreCase = true)
        }
    }
    val pinnedWineIds = remember(state.personalization.pinnedWineApps) {
        state.personalization.pinnedWineApps.map { it.chrootExePath.lowercase() }.toSet()
    }
    val pinnedAndroidApps = remember(state.androidApps, state.personalization.pinnedAndroidPackages) {
        val pinned = state.personalization.pinnedAndroidPackages
        state.androidApps.filter { it.packageName in pinned }
    }

    Surface(
        modifier = modifier
            .widthIn(min = 340.dp, max = 520.dp)
            .heightIn(max = 460.dp)
            .padding(horizontal = 12.dp, vertical = 52.dp),
        shape = RoundedCornerShape(10.dp),
        color = palette.flyoutBg,
        border = BorderStroke(1.dp, palette.glassTopRim),
        shadowElevation = 24.dp
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Search Box + Filter Dropdown
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.startSearchQuery,
                    onValueChange = onSearchChange,
                    singleLine = true,
                    placeholder = { Text("Search Windows Shell, Android apps, and files", fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(searchFocusRequester)
                )
                Box {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.clickable { filterDropdownOpen = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FilterList,
                                contentDescription = "Filter",
                                tint = palette.accent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = state.startMenuFilter.label,
                                color = palette.textPrimary,
                                fontSize = 11.sp
                            )
                        }
                    }
                    if (filterDropdownOpen) {
                        FluentMenuPanel(
                            width = 148.dp,
                            modifier = Modifier
                                .padding(top = 28.dp)
                                .zIndex(20f)
                        ) {
                            StartMenuFilter.entries.forEach { f ->
                                FluentMenuRow(
                                    label = f.label,
                                    trailing = if (state.startMenuFilter == f) "●" else null
                                ) {
                                    filterDropdownOpen = false
                                    onSelectFilter(f)
                                }
                            }
                        }
                    }
                }
            }

            // Strict Separation Tabs: Windows Shell | Windows Apps | Android Apps
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StartMenuTab.entries.forEach { tab ->
                    val active = state.startMenuTab == tab
                    val label = when (tab) {
                        StartMenuTab.ANDROID_APPS -> "${tab.label} (${state.androidApps.size})"
                        StartMenuTab.WINDOWS_APPS -> "${tab.label} (${state.wineApps.size})"
                        StartMenuTab.WINDOWS_SHELL -> tab.label
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectTab(tab) },
                        shape = RoundedCornerShape(6.dp),
                        color = if (active) palette.accent.copy(alpha = 0.22f) else palette.cardBg,
                        border = BorderStroke(1.dp, if (active) palette.accent else palette.border)
                    ) {
                        Text(
                            text = label,
                            color = if (active) palette.accent else palette.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 7.dp)
                        )
                    }
                }
            }

            if (query.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .height(230.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (filteredApps.isNotEmpty() || filteredFolders.isNotEmpty()) {
                        Text(
                            text = "AeroDesk Windows Apps & Files",
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        filteredApps.forEach { app ->
                            StartListRow(
                                title = app.title,
                                subtitle = app.subtitle,
                                glyph = app.glyph,
                                accent = palette.accent,
                                onClick = { onLaunchApp(app.kind, app.explorerLocation, app.settingsCategory) }
                            )
                        }
                        filteredFolders.forEach { entry ->
                            StartListRow(
                                title = entry.name,
                                subtitle = "Desktop/${entry.name}",
                                glyph = if (entry.isDirectory) DesktopGlyph.FOLDER else DesktopGlyph.DOCUMENT,
                                accent = palette.accent,
                                onClick = { onOpenWorkspaceFolder(entry.relativePath) }
                            )
                        }
                    }

                    if (filteredWineApps.isNotEmpty()) {
                        Text(
                            text = "Installed Windows Apps",
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        filteredWineApps.take(16).forEach { app ->
                            WineAppListRow(
                                app = app,
                                isPinnedToDesktop = app.chrootExePath.lowercase() in pinnedWineIds,
                                onLaunch = { onLaunchWineApp(app) },
                                onTogglePin = { onTogglePinWineApp(app) }
                            )
                        }
                    }

                    if (filteredAndroidApps.isNotEmpty()) {
                        Text(
                            text = "Android Apps",
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        filteredAndroidApps.take(24).forEach { app ->
                            AndroidAppListRow(
                                app = app,
                                isPinned = app.packageName in state.personalization.pinnedAndroidPackages,
                                onLoadIcon = onLoadAndroidIcon,
                                onLaunch = { onLaunchAndroidApp(app.packageName, app.activityName) },
                                onAppInfo = { onOpenAndroidAppInfo(app.packageName) },
                                onTogglePin = { onTogglePinAndroidApp(app.packageName) }
                            )
                        }
                    }

                    if (filteredApps.isEmpty() && filteredFolders.isEmpty() && filteredWineApps.isEmpty() && filteredAndroidApps.isEmpty()) {
                        Text("No matching results.", color = palette.textSecondary, fontSize = 12.sp)
                    }
                }
            } else if (state.startMenuTab == StartMenuTab.WINDOWS_APPS) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Installed in Wine Local Disk (C:)",
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                    TextButton(onClick = onRefreshWineApps) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh",
                            modifier = Modifier.size(13.dp)
                        )
                        Text(" Refresh", fontSize = 11.sp)
                    }
                }
                if (state.wineAppsLoading) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Scanning C:\\Program Files & Start Menu...", color = palette.textSecondary, fontSize = 12.sp)
                    }
                } else if (filteredWineApps.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("No installed Windows apps indexed yet.", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("Install a 64-bit .exe via Wine or tap Refresh.", color = palette.textSecondary, fontSize = 11.sp)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        filteredWineApps.forEach { app ->
                            WineAppListRow(
                                app = app,
                                isPinnedToDesktop = app.chrootExePath.lowercase() in pinnedWineIds,
                                onLaunch = { onLaunchWineApp(app) },
                                onTogglePin = { onTogglePinWineApp(app) }
                            )
                        }
                    }
                }
            } else if (state.startMenuTab == StartMenuTab.ANDROID_APPS) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val capText = if (state.personalization.maxEmbeddedWindows == 0) {
                        "Unlimited"
                    } else {
                        "${state.personalization.maxEmbeddedWindows}"
                    }
                    Text(
                        text = "${state.personalization.androidAppLaunchMode.label} ($capText)",
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                    TextButton(
                        onClick = {
                            val entries = AndroidAppLaunchMode.entries
                            val nextIdx = (entries.indexOf(state.personalization.androidAppLaunchMode) + 1) % entries.size
                            onSetAndroidLaunchMode(entries[nextIdx])
                        }
                    ) {
                        Text("Switch Mode", fontSize = 11.sp)
                    }
                }
                if (state.androidAppsLoading) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Loading installed Android apps...", color = palette.textSecondary, fontSize = 12.sp)
                    }
                } else if (filteredAndroidApps.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No launchable Android apps found.", color = palette.textSecondary, fontSize = 12.sp)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredAndroidApps, key = { it.packageName }) { app ->
                            AndroidAppGridTile(
                                app = app,
                                isPinned = app.packageName in state.personalization.pinnedAndroidPackages,
                                onLoadIcon = onLoadAndroidIcon,
                                onLaunch = { onLaunchAndroidApp(app.packageName, app.activityName) },
                                onAppInfo = { onOpenAndroidAppInfo(app.packageName) },
                                onTogglePin = { onTogglePinAndroidApp(app.packageName) }
                            )
                        }
                    }
                }
            } else {
                // Windows Shell Tab (strictly separate from Android Apps)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.startShowAllApps) "All AeroDesk Windows Apps" else "Pinned Windows Apps",
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = onToggleAllApps) {
                        Text(
                            text = if (state.startShowAllApps) "‹ Back" else "All apps ›",
                            fontSize = 11.sp
                        )
                    }
                }

                if (!state.startShowAllApps) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridColumns),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(132.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(allEntries) { app ->
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        onLaunchApp(app.kind, app.explorerLocation, app.settingsCategory)
                                    }
                                    .padding(vertical = 5.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AeroGlyphIcon(
                                    glyph = app.glyph,
                                    size = 24.dp,
                                    accent = palette.accent
                                )
                                Text(
                                    text = app.title,
                                    color = palette.textPrimary,
                                    fontSize = 10.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (state.personalization.webApps.isNotEmpty() || state.startMenuFilter == StartMenuFilter.WORK_PINNED) {
                        if (state.personalization.webApps.isNotEmpty()) {
                            Text(
                                text = "Installed Web Apps",
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.personalization.webApps.take(4).forEach { wa ->
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = palette.cardBg,
                                        border = BorderStroke(1.dp, palette.border),
                                        modifier = Modifier.clickable { onOpenWebApp(wa) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AeroGlyphIcon(DesktopGlyph.WEB_APP, size = 15.dp, accent = palette.accent)
                                            Text(wa.name, color = palette.textPrimary, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (pinnedAndroidApps.isNotEmpty()) {
                        Text(
                            text = "Pinned Android Apps",
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(pinnedAndroidApps.take(4), key = { it.packageName }) { app ->
                                AndroidAppGridTile(
                                    app = app,
                                    isPinned = true,
                                    onLoadIcon = onLoadAndroidIcon,
                                    onLaunch = { onLaunchAndroidApp(app.packageName, app.activityName) },
                                    onAppInfo = { onOpenAndroidAppInfo(app.packageName) },
                                    onTogglePin = { onTogglePinAndroidApp(app.packageName) }
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(142.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        filteredApps.forEach { app ->
                            StartListRow(
                                title = app.title,
                                subtitle = app.subtitle,
                                glyph = app.glyph,
                                accent = palette.accent,
                                onClick = {
                                    onLaunchApp(app.kind, app.explorerLocation, app.settingsCategory)
                                }
                            )
                        }
                    }
                }

                // Recommended section
                Text(
                    text = "Recommended",
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.recommendedItems.take(3).forEach { rec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    onLaunchApp(rec.windowKind, rec.explorerLocation, null)
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AeroGlyphIcon(
                                    glyph = rec.windowKind.glyph,
                                    size = 18.dp,
                                    accent = palette.accent
                                )
                                Text(
                                    text = rec.title,
                                    color = palette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                text = rec.subtitle,
                                color = palette.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.border)

            // Bottom Profile + Power Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onLaunchApp(WindowKind.SETTINGS, null, SettingsCategory.ACCOUNTS) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (avatarBitmap != null) {
                        Image(
                            bitmap = avatarBitmap,
                            contentDescription = state.personalization.profileName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(26.dp).clip(CircleShape)
                        )
                    } else {
                        val initials = state.personalization.profileName
                            .split(' ')
                            .filter { it.isNotBlank() }
                            .take(2)
                            .joinToString("") { it.first().uppercaseChar().toString() }
                            .ifEmpty { "AD" }
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .background(palette.accent.copy(alpha = 0.24f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initials,
                                color = palette.accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Column {
                        Text(
                            text = state.personalization.profileName,
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "AeroDesk v${BuildConfig.VERSION_NAME}",
                            color = palette.textSecondary,
                            fontSize = 10.sp
                        )
                    }
                }

                Box {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onTogglePowerMenu),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = "Power",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (state.startPowerMenuOpen) {
                        FluentMenuPanel(
                            width = 160.dp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(y = (-96).dp)
                                .zIndex(20f)
                        ) {
                            FluentMenuRow("Lock Screen", Icons.Rounded.Lock) { onLock() }
                            FluentMenuRow("Restart Shell", Icons.Rounded.Refresh) { onRestartShell() }
                            FluentMenuDivider()
                            FluentMenuRow("Exit AeroDesk", Icons.Rounded.PowerSettingsNew, tint = palette.red) { onExit() }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AndroidAppGridTile(
    app: InstalledAndroidApp,
    isPinned: Boolean,
    onLoadIcon: suspend (String) -> ImageBitmap?,
    onLaunch: () -> Unit,
    onAppInfo: () -> Unit,
    onTogglePin: () -> Unit
) {
    val palette = LocalAeroPalette.current
    var menuOpen by remember { mutableStateOf(false) }
    val iconBitmap by produceState<ImageBitmap?>(initialValue = null, app.packageName) {
        value = onLoadIcon(app.packageName)
    }

    Box {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .pointerInput(app.packageName) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                menuOpen = true
                            }
                        }
                    }
                }
                .combinedClickable(
                    onClick = onLaunch,
                    onLongClick = { menuOpen = true }
                )
                .padding(vertical = 5.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap!!,
                    contentDescription = app.label,
                    modifier = Modifier.size(28.dp).clip(RoundedCornerShape(6.dp))
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Android,
                    contentDescription = app.label,
                    tint = palette.green,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = app.label,
                color = palette.textPrimary,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (menuOpen) {
            FluentMenuPanel(
                width = 138.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(20f)
            ) {
                FluentMenuRow("Open") { menuOpen = false; onLaunch() }
                FluentMenuRow("App info") { menuOpen = false; onAppInfo() }
                FluentMenuRow(if (isPinned) "Unpin" else "Pin to Start") { menuOpen = false; onTogglePin() }
                FluentMenuDivider()
                FluentMenuRow("Close") { menuOpen = false }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AndroidAppListRow(
    app: InstalledAndroidApp,
    isPinned: Boolean,
    onLoadIcon: suspend (String) -> ImageBitmap?,
    onLaunch: () -> Unit,
    onAppInfo: () -> Unit,
    onTogglePin: () -> Unit
) {
    val palette = LocalAeroPalette.current
    var menuOpen by remember { mutableStateOf(false) }
    val iconBitmap by produceState<ImageBitmap?>(initialValue = null, app.packageName) {
        value = onLoadIcon(app.packageName)
    }

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .pointerInput(app.packageName) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                menuOpen = true
                            }
                        }
                    }
                }
                .combinedClickable(
                    onClick = onLaunch,
                    onLongClick = { menuOpen = true }
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap!!,
                    contentDescription = app.label,
                    modifier = Modifier.size(20.dp).clip(RoundedCornerShape(4.dp))
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Android,
                    contentDescription = app.label,
                    tint = palette.green,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(app.label, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text(app.packageName, color = palette.textSecondary, fontSize = 10.sp)
            }
            Text("Android", color = palette.green, fontSize = 10.sp)
        }

        if (menuOpen) {
            FluentMenuPanel(
                width = 152.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .zIndex(20f)
            ) {
                FluentMenuRow("Open") { menuOpen = false; onLaunch() }
                FluentMenuRow("App info") { menuOpen = false; onAppInfo() }
                FluentMenuRow(if (isPinned) "Unpin from Start" else "Pin to Start") { menuOpen = false; onTogglePin() }
                FluentMenuDivider()
                FluentMenuRow("Close") { menuOpen = false }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WineAppListRow(
    app: InstalledWineApp,
    isPinnedToDesktop: Boolean,
    onLaunch: () -> Unit,
    onTogglePin: () -> Unit
) {
    val palette = LocalAeroPalette.current
    var menuOpen by remember { mutableStateOf(false) }

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(palette.cardBg)
                .border(1.dp, palette.border, RoundedCornerShape(6.dp))
                .pointerInput(app.id) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                menuOpen = true
                            }
                        }
                    }
                }
                .combinedClickable(
                    onClick = onLaunch,
                    onLongClick = { menuOpen = true }
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AeroGlyphIcon(
                glyph = DesktopGlyph.WINE_APP,
                size = 20.dp,
                accent = Color(0xFF7C3AED)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.name,
                    color = palette.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.windowsPath,
                    color = palette.textSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color(0xFF7C3AED).copy(alpha = 0.16f)
            ) {
                Text(
                    text = if (isPinnedToDesktop) "Win · Pinned" else "Windows",
                    color = Color(0xFFA78BFA),
                    fontSize = 9.sp,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }

        if (menuOpen) {
            FluentMenuPanel(
                width = 164.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .zIndex(20f)
            ) {
                FluentMenuRow("Open") { menuOpen = false; onLaunch() }
                FluentMenuRow(if (isPinnedToDesktop) "Unpin from Desktop" else "Pin to Desktop") {
                    menuOpen = false
                    onTogglePin()
                }
                FluentMenuDivider()
                FluentMenuRow("Close") { menuOpen = false }
            }
        }
    }
}

@Composable
private fun StartListRow(
    title: String,
    subtitle: String,
    glyph: DesktopGlyph,
    accent: Color,
    onClick: () -> Unit
) {
    val palette = LocalAeroPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AeroGlyphIcon(glyph = glyph, size = 18.dp, accent = accent)
        Column {
            Text(title, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = palette.textSecondary, fontSize = 10.sp)
        }
    }
}

@Composable
fun HiddenTrayFlyout(
    state: AeroDeskUiState,
    onOpenSecuritySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAeroPalette.current
    Surface(
        modifier = modifier
            .width(230.dp)
            .padding(end = 90.dp, bottom = 50.dp),
        shape = RoundedCornerShape(8.dp),
        color = palette.flyoutBg,
        border = BorderStroke(1.dp, palette.border),
        shadowElevation = 18.dp
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("System Services", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onOpenSecuritySettings)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = if (state.hostBridgeRunning) palette.green else palette.red,
                    modifier = Modifier.size(16.dp)
                )
                Column {
                    Text(
                        text = if (state.hostBridgeRunning) "Host Bridge Active" else "Host Bridge Stopped",
                        color = palette.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Mode: ${state.profile?.privilegeMode?.name ?: "STANDARD"}",
                        color = palette.textSecondary,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

@Composable
fun QuickSettingsFlyout(
    state: AeroDeskUiState,
    onToggleTouchMode: () -> Unit,
    onToggleTheme: () -> Unit,
    onToggleForceUnrooted: () -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAeroPalette.current
    val telemetry = state.telemetry

    Surface(
        modifier = modifier
            .width(300.dp)
            .padding(end = 10.dp, bottom = 50.dp),
        shape = RoundedCornerShape(10.dp),
        color = palette.flyoutBg,
        border = BorderStroke(1.dp, palette.border),
        shadowElevation = 22.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quick Settings",
                    color = palette.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                StatusPill(
                    text = state.networkStatus.label,
                    color = if (state.networkStatus.transport == com.alwayspossible.aerodesk.state.NetworkTransport.OFFLINE) {
                        palette.amber
                    } else {
                        palette.accent
                    }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickTile(
                    title = if (state.personalization.touchMode) "Touch Mode" else "Mouse Mode",
                    icon = if (state.personalization.touchMode) Icons.Rounded.TouchApp else Icons.Rounded.Mouse,
                    active = state.personalization.touchMode,
                    modifier = Modifier.weight(1f),
                    onClick = onToggleTouchMode
                )
                QuickTile(
                    title = if (state.personalization.themeMode == ThemeMode.DARK) "Dark Theme" else "Light Theme",
                    icon = if (state.personalization.themeMode == ThemeMode.DARK) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                    active = state.personalization.themeMode == ThemeMode.DARK,
                    modifier = Modifier.weight(1f),
                    onClick = onToggleTheme
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickTile(
                    title = if (state.hostBridgeRunning) "Bridge Online" else "Bridge Offline",
                    icon = Icons.Rounded.Security,
                    active = state.hostBridgeRunning,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenSettings
                )
                QuickTile(
                    title = if (state.forceUnrootedTestMode) "Sim Unrooted" else "Normal Root",
                    icon = Icons.Rounded.DeveloperMode,
                    active = state.forceUnrootedTestMode,
                    modifier = Modifier.weight(1f),
                    onClick = onToggleForceUnrooted
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Display Brightness (${(state.personalization.brightnessPreview * 100).toInt()}%)",
                    color = palette.textSecondary,
                    fontSize = 11.sp
                )
                SlimSlider(
                    value = state.personalization.brightnessPreview,
                    onValueChange = onBrightnessChange,
                    valueRange = 0.25f..1.0f
                )
            }

            HorizontalDivider(color = palette.border)

            if (telemetry != null) {
                val ramRatio = if (telemetry.totalRamMb > 0) {
                    (telemetry.totalRamMb - telemetry.availableRamMb).toFloat() / telemetry.totalRamMb.toFloat()
                } else 0f
                val storageRatio = if (telemetry.totalStorageMb > 0) {
                    (telemetry.totalStorageMb - telemetry.freeStorageMb).toFloat() / telemetry.totalStorageMb.toFloat()
                } else 0f

                CompactMeter(
                    "RAM",
                    "${StorageFormatter.formatMb(telemetry.totalRamMb - telemetry.availableRamMb)} / ${StorageFormatter.formatMb(telemetry.totalRamMb)}",
                    ramRatio
                )
                CompactMeter("Storage", "${StorageFormatter.formatMb(telemetry.freeStorageMb)} free", storageRatio)
                if (telemetry.batteryPercent >= 0) {
                    CompactMeter(
                        "Battery",
                        "${telemetry.batteryPercent}% ${if (telemetry.isCharging) "(Charging)" else ""}",
                        telemetry.batteryPercent / 100f
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickTile(
    title: String,
    icon: ImageVector,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalAeroPalette.current
    Surface(
        modifier = modifier
            .height(50.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (active) palette.accent else palette.cardBg,
        border = BorderStroke(1.dp, if (active) palette.accent else palette.border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (active) Color.White else palette.textPrimary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                color = if (active) Color.White else palette.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactMeter(label: String, valueText: String, ratio: Float) {
    val palette = LocalAeroPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = palette.textSecondary, fontSize = 10.sp)
            Text(valueText, color = palette.textPrimary, fontSize = 10.sp)
        }
        LinearProgressIndicator(
            progress = { ratio.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = palette.accent,
            trackColor = palette.border
        )
    }
}

@Composable
fun CalendarNotificationFlyout(
    state: AeroDeskUiState,
    onOpenSecuritySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAeroPalette.current
    val cal = remember { Calendar.getInstance() }
    val monthHeader = remember {
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
    }
    val todayDay = cal.get(Calendar.DAY_OF_MONTH)
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstOffset = remember {
        val c = Calendar.getInstance()
        c.set(Calendar.DAY_OF_MONTH, 1)
        (c.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
    }

    Surface(
        modifier = modifier
            .width(300.dp)
            .heightIn(max = 360.dp)
            .padding(end = 10.dp, bottom = 50.dp),
        shape = RoundedCornerShape(10.dp),
        color = palette.flyoutBg,
        border = BorderStroke(1.dp, palette.border),
        shadowElevation = 22.dp
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(monthHeader, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa").forEach { d ->
                    Text(d, color = palette.textSecondary, fontSize = 10.sp, modifier = Modifier.width(22.dp), textAlign = TextAlign.Center)
                }
            }

            val totalCells = firstOffset + daysInMonth
            val rows = (totalCells + 6) / 7
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (r in 0 until rows) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        for (c in 0..6) {
                            val cellIdx = r * 7 + c
                            val dayNum = cellIdx - firstOffset + 1
                            val isToday = dayNum == todayDay
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .background(
                                        if (isToday) palette.accent else Color.Transparent,
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (dayNum in 1..daysInMonth) {
                                    Text(
                                        text = dayNum.toString(),
                                        color = if (isToday) Color.White else palette.textPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.border)

            Text("Notifications", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            state.notifications.forEach { n ->
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = palette.cardBg,
                    border = BorderStroke(
                        1.dp,
                        if (n.severity == NotificationSeverity.WARNING) palette.amber.copy(alpha = 0.6f) else palette.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (n.id == "phantom-process") onOpenSecuritySettings()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(7.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        if (n.severity == NotificationSeverity.WARNING) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = palette.amber,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Column {
                            Text(n.title, color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text(n.detail, color = palette.textSecondary, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TaskViewOverlay(
    state: AeroDeskUiState,
    onSelectWindow: (String) -> Unit,
    onCloseWindow: (String) -> Unit,
    onCloseAll: () -> Unit,
    onQuickLaunch: (WindowKind, ExplorerLocation?) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalAeroPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(onClick = onDismiss)
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (state.windows.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.flyoutBg,
                        border = BorderStroke(1.dp, palette.glassTopRim),
                        modifier = Modifier.clickable(enabled = false) {}
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "No open windows on Desktop 1",
                                color = palette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Launch a desktop workspace app to begin multitasking:",
                                color = palette.textSecondary,
                                fontSize = 11.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AeroButton(
                                    text = "File Explorer",
                                    onClick = { onQuickLaunch(WindowKind.EXPLORER, ExplorerLocation.THIS_PC) }
                                )
                                AeroOutlinedButton(
                                    text = "AeroBrowser",
                                    onClick = { onQuickLaunch(WindowKind.BROWSER, null) }
                                )
                                AeroOutlinedButton(
                                    text = "Terminal",
                                    onClick = { onQuickLaunch(WindowKind.TERMINAL, null) }
                                )
                            }
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 180.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.windows, key = { it.id }) { win ->
                        Surface(
                            modifier = Modifier
                                .height(120.dp)
                                .clickable { onSelectWindow(win.id) },
                            shape = RoundedCornerShape(8.dp),
                            color = palette.windowBg,
                            border = BorderStroke(1.dp, palette.borderFocused)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(10.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        AeroGlyphIcon(glyph = win.kind.glyph, size = 16.dp, accent = palette.accent)
                                        Text(
                                            text = win.title,
                                            color = palette.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Close",
                                        tint = palette.textSecondary,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { onCloseWindow(win.id) }
                                    )
                                }
                                val vdInfo = win.embeddedSessionId?.let { state.embeddedSessions[it] }
                                val subText = if (vdInfo != null) {
                                    "${vdInfo.encoderKind.label} · ${if (vdInfo.paused) "Paused" else "${vdInfo.currentFps} fps"}"
                                } else if (win.minimized) {
                                    "Minimized"
                                } else if (win.maximized) {
                                    "Maximized"
                                } else {
                                    "Floating"
                                }
                                Text(
                                    text = subText,
                                    color = palette.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 44.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = palette.accent,
                        modifier = Modifier.clickable(onClick = onDismiss)
                    ) {
                        Text(
                            text = "Desktop 1",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Text(
                        text = "${state.windows.size} open window(s)",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 12.sp
                    )
                }
                if (state.windows.isNotEmpty()) {
                    AeroOutlinedButton(text = "Close all", onClick = onCloseAll)
                }
            }
        }
    }
}

@Composable
fun LockScreenOverlay(
    state: AeroDeskUiState,
    onUnlock: () -> Unit
) {
    val now = remember { Date() }
    val timeStr = remember {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
    }
    val dateStr = remember {
        SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(now)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onUnlock)
    ) {
        WallpaperBackground(personalization = state.personalization)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(32.dp)
        ) {
            Column(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = timeStr,
                    color = Color.White,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Light
                )
                Text(
                    text = dateStr,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Column(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = state.personalization.profileName,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Tap anywhere to sign in to AeroDesk",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp
                )
            }
        }
    }
}
