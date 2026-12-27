// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowColumn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.apps.InstalledWineApp
import com.alwayspossible.aerodesk.state.DesktopIconSize
import com.alwayspossible.aerodesk.state.DesktopSortMode
import com.alwayspossible.aerodesk.state.ExplorerLocation
import com.alwayspossible.aerodesk.state.PersonalizationState
import com.alwayspossible.aerodesk.state.SettingsCategory
import com.alwayspossible.aerodesk.state.WebAppShortcut
import com.alwayspossible.aerodesk.state.WindowKind
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
import com.alwayspossible.aerodesk.workspace.WorkspaceEntry

private data class BuiltinDesktopShortcut(
    val id: String,
    val label: String,
    val glyph: DesktopGlyph,
    val onOpen: () -> Unit
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun DesktopSurface(
    personalization: PersonalizationState,
    desktopFolders: List<WorkspaceEntry>,
    hasClipboard: Boolean,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onDismissOverlays: () -> Unit,
    onOpenWindow: (WindowKind, ExplorerLocation?, SettingsCategory?) -> Unit,
    onOpenWebApp: (WebAppShortcut) -> Unit,
    onOpenWebAppInstaller: () -> Unit,
    onLaunchWineApp: (InstalledWineApp) -> Unit = {},
    onTogglePinWineApp: (InstalledWineApp) -> Unit = {},
    onOpenWorkspaceFolder: (String) -> Unit,
    onChangeIconSize: (DesktopIconSize) -> Unit,
    onToggleShowIcons: (Boolean) -> Unit,
    onSortDesktop: (DesktopSortMode) -> Unit,
    onRefreshDesktop: () -> Unit,
    onPasteToDesktop: () -> Unit,
    onCreateDesktopFolder: (String) -> Unit,
    onCreateDesktopTextDoc: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAeroPalette.current
    var contextMenuExpanded by remember { mutableStateOf(false) }
    var viewSubmenu by remember { mutableStateOf(false) }
    var sortSubmenu by remember { mutableStateOf(false) }
    var newSubmenu by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("New folder") }

    val shortcuts = remember(onOpenWindow) {
        listOf(
            BuiltinDesktopShortcut("this_pc", "This PC", DesktopGlyph.THIS_PC) {
                onOpenWindow(WindowKind.EXPLORER, ExplorerLocation.THIS_PC, null)
            },
            BuiltinDesktopShortcut("explorer", "File Explorer", DesktopGlyph.FILE_EXPLORER) {
                onOpenWindow(WindowKind.EXPLORER, ExplorerLocation.HOME, null)
            },
            BuiltinDesktopShortcut("browser", "AeroBrowser", DesktopGlyph.BROWSER) {
                onOpenWindow(WindowKind.BROWSER, null, null)
            },
            BuiltinDesktopShortcut("vscode", "VS Code", DesktopGlyph.VS_CODE) {
                onOpenWindow(WindowKind.VS_CODE, null, null)
            },
            BuiltinDesktopShortcut("notepad", "Notepad", DesktopGlyph.NOTEPAD) {
                onOpenWindow(WindowKind.NOTEPAD, null, null)
            },
            BuiltinDesktopShortcut("music", "Music", DesktopGlyph.MUSIC) {
                onOpenWindow(WindowKind.MUSIC, null, null)
            },
            BuiltinDesktopShortcut("recycle", "Recycle Bin", DesktopGlyph.RECYCLE_BIN) {
                onOpenWindow(WindowKind.EXPLORER, ExplorerLocation.RECYCLE_BIN, null)
            },
            BuiltinDesktopShortcut("terminal", "Terminal", DesktopGlyph.TERMINAL) {
                onOpenWindow(WindowKind.TERMINAL, null, null)
            },
            BuiltinDesktopShortcut("taskmgr", "Task Manager", DesktopGlyph.TASK_MANAGER) {
                onOpenWindow(WindowKind.TASK_MANAGER, null, null)
            },
            BuiltinDesktopShortcut("settings", "Settings", DesktopGlyph.SETTINGS) {
                onOpenWindow(WindowKind.SETTINGS, null, SettingsCategory.SYSTEM)
            },
            BuiltinDesktopShortcut("apps", "Apps & Runtimes", DesktopGlyph.APPS_RUNTIMES) {
                onOpenWindow(WindowKind.APPS_RUNTIMES, null, null)
            }
        )
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("New Desktop Folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    singleLine = true,
                    label = { Text("Folder name") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCreateDesktopFolder(newFolderName.ifBlank { "New folder" })
                        newFolderName = "New folder"
                        showNewFolderDialog = false
                    }
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            onDismissOverlays()
                            contextMenuExpanded = true
                            viewSubmenu = false
                            sortSubmenu = false
                            newSubmenu = false
                        }
                    }
                }
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    onDismissOverlays()
                    onSelect(null)
                },
                onLongClick = {
                    onDismissOverlays()
                    contextMenuExpanded = true
                    viewSubmenu = false
                    sortSubmenu = false
                    newSubmenu = false
                }
            )
    ) {
        if (personalization.showDesktopIcons) {
            FlowColumn(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                maxItemsInEachColumn = 6
            ) {
                shortcuts.forEach { item ->
                    DesktopIconCell(
                        label = item.label,
                        glyph = item.glyph,
                        iconSize = personalization.desktopIconSize,
                        selected = selectedId == item.id,
                        singleTapOpen = personalization.singleTapOpen,
                        accent = palette.accent,
                        onTap = {
                            if (personalization.singleTapOpen) {
                                item.onOpen()
                            } else {
                                onSelect(item.id)
                            }
                        },
                        onDoubleTap = { item.onOpen() },
                        onLongPress = { onSelect(item.id) }
                    )
                }

                personalization.webApps.filter { it.showOnDesktop }.forEach { webApp ->
                    val waId = "wa:${webApp.id}"
                    DesktopIconCell(
                        label = webApp.name,
                        glyph = DesktopGlyph.WEB_APP,
                        iconSize = personalization.desktopIconSize,
                        selected = selectedId == waId,
                        singleTapOpen = personalization.singleTapOpen,
                        accent = palette.accent,
                        onTap = {
                            if (personalization.singleTapOpen) {
                                onOpenWebApp(webApp)
                            } else {
                                onSelect(waId)
                            }
                        },
                        onDoubleTap = { onOpenWebApp(webApp) },
                        onLongPress = { onSelect(waId) }
                    )
                }

                personalization.pinnedWineApps.forEach { wineApp ->
                    val winId = "wine:${wineApp.id}"
                    var wineMenuOpen by remember { mutableStateOf(false) }
                    Box {
                        DesktopIconCell(
                            label = wineApp.name,
                            glyph = DesktopGlyph.WINE_APP,
                            iconSize = personalization.desktopIconSize,
                            selected = selectedId == winId,
                            singleTapOpen = personalization.singleTapOpen,
                            accent = Color(0xFF7C3AED),
                            onTap = {
                                if (personalization.singleTapOpen) {
                                    onLaunchWineApp(wineApp)
                                } else {
                                    onSelect(winId)
                                }
                            },
                            onDoubleTap = { onLaunchWineApp(wineApp) },
                            onLongPress = {
                                onSelect(winId)
                                wineMenuOpen = true
                            }
                        )
                        if (wineMenuOpen) {
                            FluentMenuPanel(
                                width = 156.dp,
                                modifier = Modifier.padding(top = 18.dp, start = 20.dp)
                            ) {
                                FluentMenuRow("Open") {
                                    wineMenuOpen = false
                                    onLaunchWineApp(wineApp)
                                }
                                FluentMenuRow("Unpin from Desktop") {
                                    wineMenuOpen = false
                                    onTogglePinWineApp(wineApp)
                                }
                            }
                        }
                    }
                }

                desktopFolders.forEach { entry ->
                    val entryId = "fs:${entry.relativePath}"
                    val glyph = if (entry.isDirectory) DesktopGlyph.FOLDER else DesktopGlyph.DOCUMENT
                    DesktopIconCell(
                        label = entry.name,
                        glyph = glyph,
                        iconSize = personalization.desktopIconSize,
                        selected = selectedId == entryId,
                        singleTapOpen = personalization.singleTapOpen,
                        accent = palette.accent,
                        onTap = {
                            if (personalization.singleTapOpen) {
                                if (entry.isDirectory) {
                                    onOpenWorkspaceFolder(entry.relativePath)
                                } else {
                                    onOpenWindow(WindowKind.EXPLORER, ExplorerLocation.DESKTOP, null)
                                }
                            } else {
                                onSelect(entryId)
                            }
                        },
                        onDoubleTap = {
                            if (entry.isDirectory) {
                                onOpenWorkspaceFolder(entry.relativePath)
                            } else {
                                onOpenWindow(WindowKind.EXPLORER, ExplorerLocation.DESKTOP, null)
                            }
                        },
                        onLongPress = { onSelect(entryId) }
                    )
                }
            }
        }

        // In-shell Desktop Right-Click / Long-Press Context Menu (zero OEM serif DropdownMenu)
        if (contextMenuExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { contextMenuExpanded = false }
            ) {
                FluentMenuPanel(
                    width = 198.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 18.dp, top = 18.dp)
                ) {
                    if (!viewSubmenu && !sortSubmenu && !newSubmenu) {
                        FluentMenuRow("View", Icons.Rounded.GridView, trailing = "›") { viewSubmenu = true }
                        FluentMenuRow("Sort by", Icons.Rounded.Sort, trailing = "›") { sortSubmenu = true }
                        FluentMenuRow("Refresh", Icons.Rounded.Refresh) {
                            onRefreshDesktop()
                            contextMenuExpanded = false
                        }
                        FluentMenuDivider()
                        FluentMenuRow("Paste", Icons.Rounded.ContentPaste, enabled = hasClipboard) {
                            onPasteToDesktop()
                            contextMenuExpanded = false
                        }
                        FluentMenuRow("New", Icons.Rounded.Add, trailing = "›") { newSubmenu = true }
                        FluentMenuDivider()
                        FluentMenuRow("Display settings", Icons.Rounded.DisplaySettings) {
                            contextMenuExpanded = false
                            onOpenWindow(WindowKind.SETTINGS, null, SettingsCategory.SYSTEM)
                        }
                        FluentMenuRow("Personalize", Icons.Rounded.Palette) {
                            contextMenuExpanded = false
                            onOpenWindow(WindowKind.SETTINGS, null, SettingsCategory.PERSONALIZATION)
                        }
                    } else if (newSubmenu) {
                        FluentMenuRow("Back", Icons.Rounded.ArrowBack) { newSubmenu = false }
                        FluentMenuDivider()
                        FluentMenuRow("Folder", Icons.Rounded.CreateNewFolder) {
                            contextMenuExpanded = false
                            newSubmenu = false
                            showNewFolderDialog = true
                        }
                        FluentMenuRow("Text Document", Icons.Rounded.Description) {
                            contextMenuExpanded = false
                            newSubmenu = false
                            onCreateDesktopTextDoc()
                        }
                        FluentMenuRow("Web App", Icons.Rounded.Language) {
                            contextMenuExpanded = false
                            newSubmenu = false
                            onOpenWebAppInstaller()
                        }
                    } else if (viewSubmenu) {
                        FluentMenuRow("Back", Icons.Rounded.ArrowBack) { viewSubmenu = false }
                        FluentMenuDivider()
                        DesktopIconSize.entries.forEach { sizeOption ->
                            val mark = if (personalization.desktopIconSize == sizeOption) "●" else null
                            FluentMenuRow(sizeOption.label, trailing = mark) {
                                onChangeIconSize(sizeOption)
                                contextMenuExpanded = false
                            }
                        }
                        FluentMenuDivider()
                        FluentMenuRow(
                            label = "Show desktop icons",
                            trailing = if (personalization.showDesktopIcons) "✓" else null
                        ) {
                            onToggleShowIcons(!personalization.showDesktopIcons)
                            contextMenuExpanded = false
                        }
                    } else {
                        FluentMenuRow("Back", Icons.Rounded.ArrowBack) { sortSubmenu = false }
                        FluentMenuDivider()
                        FluentMenuRow("Name") {
                            onSortDesktop(DesktopSortMode.NAME)
                            contextMenuExpanded = false
                        }
                        FluentMenuRow("Item type") {
                            onSortDesktop(DesktopSortMode.TYPE)
                            contextMenuExpanded = false
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DesktopIconCell(
    label: String,
    glyph: DesktopGlyph,
    iconSize: DesktopIconSize,
    selected: Boolean,
    singleTapOpen: Boolean,
    accent: Color,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onLongPress: () -> Unit
) {
    Surface(
        modifier = Modifier
            .width(iconSize.cellWidthDp.dp)
            .combinedClickable(
                onClick = onTap,
                onDoubleClick = { if (!singleTapOpen) onDoubleTap() else onTap() },
                onLongClick = onLongPress
            ),
        shape = RoundedCornerShape(6.dp),
        color = if (selected) accent.copy(alpha = 0.28f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.75f)) else null
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AeroGlyphIcon(glyph = glyph, size = iconSize.iconDp.dp, accent = accent)
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = AeroSansFamily,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    color = Color.White,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.90f),
                        offset = Offset(1f, 1f),
                        blurRadius = 3f
                    )
                ),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
