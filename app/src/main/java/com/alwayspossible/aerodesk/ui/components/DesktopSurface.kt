// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
            BuiltinDesktopShortcut("notepad", "AeroNotepad", DesktopGlyph.NOTEPAD) {
                onOpenWindow(WindowKind.NOTEPAD, null, null)
            },
            BuiltinDesktopShortcut("music", "AeroMusic", DesktopGlyph.MUSIC) {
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

        // Desktop Right-Click / Long-Press Context Menu
        Box(modifier = Modifier.padding(start = 16.dp, top = 16.dp)) {
            DropdownMenu(
                expanded = contextMenuExpanded,
                onDismissRequest = { contextMenuExpanded = false },
                offset = DpOffset(12.dp, 12.dp),
                containerColor = palette.flyoutBg
            ) {
                if (!viewSubmenu && !sortSubmenu && !newSubmenu) {
                    DropdownMenuItem(
                        text = { Text("View  ›", fontSize = 12.sp) },
                        onClick = { viewSubmenu = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Sort by  ›", fontSize = 12.sp) },
                        onClick = { sortSubmenu = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Refresh", fontSize = 12.sp) },
                        onClick = {
                            onRefreshDesktop()
                            contextMenuExpanded = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Paste", fontSize = 12.sp) },
                        enabled = hasClipboard,
                        onClick = {
                            onPasteToDesktop()
                            contextMenuExpanded = false
                        }
                    )
                    HorizontalDivider(color = palette.border)
                    DropdownMenuItem(
                        text = { Text("New  ›", fontSize = 12.sp) },
                        onClick = { newSubmenu = true }
                    )
                    HorizontalDivider(color = palette.border)
                    DropdownMenuItem(
                        text = { Text("Display settings", fontSize = 12.sp) },
                        onClick = {
                            contextMenuExpanded = false
                            onOpenWindow(WindowKind.SETTINGS, null, SettingsCategory.SYSTEM)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Personalize", fontSize = 12.sp) },
                        onClick = {
                            contextMenuExpanded = false
                            onOpenWindow(WindowKind.SETTINGS, null, SettingsCategory.PERSONALIZATION)
                        }
                    )
                } else if (newSubmenu) {
                    DropdownMenuItem(
                        text = { Text("‹ Back", fontSize = 12.sp) },
                        onClick = { newSubmenu = false }
                    )
                    DropdownMenuItem(
                        text = { Text("Folder", fontSize = 12.sp) },
                        onClick = {
                            contextMenuExpanded = false
                            newSubmenu = false
                            showNewFolderDialog = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Text Document", fontSize = 12.sp) },
                        onClick = {
                            contextMenuExpanded = false
                            newSubmenu = false
                            onCreateDesktopTextDoc()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Web App", fontSize = 12.sp) },
                        onClick = {
                            contextMenuExpanded = false
                            newSubmenu = false
                            onOpenWebAppInstaller()
                        }
                    )
                } else if (viewSubmenu) {
                    DropdownMenuItem(
                        text = { Text("‹ Back", fontSize = 12.sp) },
                        onClick = { viewSubmenu = false }
                    )
                    DesktopIconSize.entries.forEach { sizeOption ->
                        val mark = if (personalization.desktopIconSize == sizeOption) "● " else "   "
                        DropdownMenuItem(
                            text = { Text("$mark${sizeOption.label}", fontSize = 12.sp) },
                            onClick = {
                                onChangeIconSize(sizeOption)
                                contextMenuExpanded = false
                            }
                        )
                    }
                    HorizontalDivider(color = palette.border)
                    val iconsCheck = if (personalization.showDesktopIcons) "✓ " else "   "
                    DropdownMenuItem(
                        text = { Text("${iconsCheck}Show desktop icons", fontSize = 12.sp) },
                        onClick = {
                            onToggleShowIcons(!personalization.showDesktopIcons)
                            contextMenuExpanded = false
                        }
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text("‹ Back", fontSize = 12.sp) },
                        onClick = { sortSubmenu = false }
                    )
                    DropdownMenuItem(
                        text = { Text("Name", fontSize = 12.sp) },
                        onClick = {
                            onSortDesktop(DesktopSortMode.NAME)
                            contextMenuExpanded = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Item type", fontSize = 12.sp) },
                        onClick = {
                            onSortDesktop(DesktopSortMode.TYPE)
                            contextMenuExpanded = false
                        }
                    )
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
