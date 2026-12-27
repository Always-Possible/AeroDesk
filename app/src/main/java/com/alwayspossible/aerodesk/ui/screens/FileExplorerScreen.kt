// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.BuildConfig
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.state.AeroDeskUiState
import com.alwayspossible.aerodesk.state.DesktopSortMode
import com.alwayspossible.aerodesk.state.ExplorerLocation
import com.alwayspossible.aerodesk.state.ExplorerViewMode
import com.alwayspossible.aerodesk.ui.components.AeroButton
import com.alwayspossible.aerodesk.ui.components.AeroGlyphIcon
import com.alwayspossible.aerodesk.ui.components.AeroOutlinedButton
import com.alwayspossible.aerodesk.ui.components.DesktopGlyph
import com.alwayspossible.aerodesk.ui.components.GlassCard
import com.alwayspossible.aerodesk.ui.components.KeyValueRow
import com.alwayspossible.aerodesk.ui.components.StatusPill
import com.alwayspossible.aerodesk.ui.theme.AeroColors
import com.alwayspossible.aerodesk.ui.theme.AeroMonoFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
import com.alwayspossible.aerodesk.workspace.StorageFormatter
import com.alwayspossible.aerodesk.workspace.WorkspaceEntry

@Composable
fun FileExplorerScreen(
    state: AeroDeskUiState,
    controller: AeroDeskController
) {
    val palette = LocalAeroPalette.current
    val context = LocalContext.current

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("New folder") }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by remember { mutableStateOf("") }
    var showPhoneDeleteConfirm by remember { mutableStateOf(false) }
    var pendingExeEntry by remember { mutableStateOf<com.alwayspossible.aerodesk.workspace.WorkspaceEntry?>(null) }

    val legacyStoragePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        controller.refreshPhoneStorageStatus()
    }

    val requestPhoneStorageAccess = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            controller.openPhoneStorageSettings()
        } else {
            legacyStoragePermLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            controller.openSafPhoneFolder(uri)
        }
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("New Folder") },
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
                        controller.createExplorerFolder(newFolderName.ifBlank { "New folder" })
                        newFolderName = "New folder"
                        showNewFolderDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Item") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                    label = { Text("New name") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.renameSelectedExplorerEntry(renameInput)
                        showRenameDialog = false
                    }
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (pendingExeEntry != null) {
        val exe = pendingExeEntry!!
        AlertDialog(
            onDismissRequest = { pendingExeEntry = null },
            title = { Text("Run Windows Executable", fontSize = 14.sp) },
            text = {
                Text(
                    text = "Launch '${exe.name}' with Wine (Box64 + Turnip Vulkan)?",
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingExeEntry = null
                    controller.runExplorerEntryWithWine(exe)
                }) { Text("Run with Wine (Box64)") }
            },
            dismissButton = {
                Row {
                    if (state.explorerLocation == ExplorerLocation.PHONE_STORAGE) {
                        TextButton(onClick = {
                            pendingExeEntry = null
                            controller.openExplorerEntry(exe)
                        }) { Text("Open with Android") }
                    }
                    TextButton(onClick = { pendingExeEntry = null }) { Text("Cancel") }
                }
            }
        )
    }

    if (showPhoneDeleteConfirm) {
        val selName = state.explorerSelectedRelPath?.substringAfterLast('/').orEmpty()
        AlertDialog(
            onDismissRequest = { showPhoneDeleteConfirm = false },
            title = { Text("Delete from Phone Storage?") },
            text = {
                Text(
                    "This permanently deletes '$selName' from shared Phone Storage (D:) without moving to Workspace Recycle Bin."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPhoneDeleteConfirm = false
                        controller.deleteSelectedExplorerEntry()
                    }
                ) { Text("Delete", color = palette.red) }
            },
            dismissButton = {
                TextButton(onClick = { showPhoneDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (state.explorerPreviewFileTitle != null) {
        AlertDialog(
            onDismissRequest = { controller.closeExplorerFilePreview() },
            title = { Text(state.explorerPreviewFileTitle, fontSize = 14.sp) },
            text = {
                Column(
                    modifier = Modifier
                        .height(220.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = state.explorerPreviewFileContent.orEmpty(),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { controller.closeExplorerFilePreview() }) { Text("Close") }
            }
        )
    }

    if (state.explorerPropertiesOpen) {
        ThisPcPropertiesDialog(
            state = state,
            onRecheckRoot = { controller.recheckPrivilege() },
            onDismiss = { controller.setExplorerPropertiesOpen(false) }
        )
    }

    val isWorkspaceWritable = state.explorerLocation in listOf(
        ExplorerLocation.DESKTOP,
        ExplorerLocation.DOWNLOADS,
        ExplorerLocation.DOCUMENTS,
        ExplorerLocation.PICTURES
    ) || (state.explorerLocation == ExplorerLocation.PHONE_STORAGE && state.hasPhoneStoragePermission)
    val isRecycleBin = state.explorerLocation == ExplorerLocation.RECYCLE_BIN
    val hasSelection = state.explorerSelectedRelPath != null

    Column(modifier = Modifier.fillMaxSize()) {
        // Explorer Top Tab Bar (+ / close)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.titleBarBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            state.explorerTabs.forEachIndexed { idx, tab ->
                val active = idx == state.activeExplorerTabIndex
                Row(
                    modifier = Modifier
                        .widthIn(min = 95.dp, max = 170.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (active) palette.cardBg else palette.sidebarBg)
                        .border(
                            1.dp,
                            if (active) palette.accent.copy(alpha = 0.7f) else palette.border,
                            RoundedCornerShape(5.dp)
                        )
                        .clickable { controller.selectExplorerTab(idx) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = tab.label,
                        color = if (active) palette.textPrimary else palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.explorerTabs.size > 1) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close tab",
                            tint = palette.textSecondary,
                            modifier = Modifier
                                .size(13.dp)
                                .clickable { controller.closeExplorerTab(idx) }
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(palette.cardBg)
                    .border(1.dp, palette.border, RoundedCornerShape(4.dp))
                    .clickable { controller.addExplorerTab(ExplorerLocation.HOME) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "New Explorer tab",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        HorizontalDivider(color = palette.border)

        // Top Command Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.sidebarBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (isWorkspaceWritable) {
                val selectedEntry = state.explorerEntries.firstOrNull {
                    it.relativePath == state.explorerSelectedRelPath
                }
                if (selectedEntry != null && !selectedEntry.isDirectory &&
                    selectedEntry.name.endsWith(".exe", ignoreCase = true)
                ) {
                    CommandBarButton(Icons.Rounded.PlayArrow, "Run with Wine (Box64)") {
                        controller.runExplorerEntryWithWine(selectedEntry)
                    }
                }
                CommandBarButton(Icons.Rounded.CreateNewFolder, "New") { showNewFolderDialog = true }
                CommandBarButton(Icons.Rounded.ContentCut, "Cut", enabled = hasSelection) {
                    controller.copyOrCutSelected(isCut = true)
                }
                CommandBarButton(Icons.Rounded.ContentCopy, "Copy", enabled = hasSelection) {
                    controller.copyOrCutSelected(isCut = false)
                }
                CommandBarButton(
                    Icons.Rounded.ContentPaste,
                    "Paste",
                    enabled = state.explorerClipboard != null
                ) { controller.pasteIntoCurrentFolder() }
                CommandBarButton(Icons.Rounded.DriveFileRenameOutline, "Rename", enabled = hasSelection) {
                    renameInput = state.explorerSelectedRelPath?.substringAfterLast('/').orEmpty()
                    showRenameDialog = true
                }
                CommandBarButton(Icons.Rounded.Delete, "Delete", enabled = hasSelection) {
                    if (state.explorerLocation == ExplorerLocation.PHONE_STORAGE) {
                        showPhoneDeleteConfirm = true
                    } else {
                        controller.deleteSelectedExplorerEntry()
                    }
                }
            } else if (isRecycleBin) {
                CommandBarButton(Icons.Rounded.Restore, "Restore", enabled = hasSelection) {
                    controller.restoreSelectedFromRecycleBin()
                }
                CommandBarButton(Icons.Rounded.Restore, "Restore all", enabled = state.explorerEntries.isNotEmpty()) {
                    controller.restoreAllRecycleBin()
                }
                CommandBarButton(Icons.Rounded.DeleteSweep, "Empty Bin", enabled = state.explorerEntries.isNotEmpty()) {
                    controller.emptyRecycleBin()
                }
            }

            CommandBarButton(Icons.Rounded.FolderOpen, "Phone Folder") {
                safLauncher.launch(null)
            }
            CommandBarButton(Icons.Rounded.Sort, if (state.explorerSortMode == DesktopSortMode.NAME) "Sort: Name" else "Sort: Type") {
                val next = if (state.explorerSortMode == DesktopSortMode.NAME) {
                    DesktopSortMode.TYPE
                } else {
                    DesktopSortMode.NAME
                }
                controller.setExplorerSortMode(next)
            }
            CommandBarButton(
                icon = if (state.explorerViewMode == ExplorerViewMode.LIST) Icons.Rounded.GridView else Icons.Rounded.List,
                label = if (state.explorerViewMode == ExplorerViewMode.LIST) "Grid" else "List"
            ) {
                val next = if (state.explorerViewMode == ExplorerViewMode.LIST) {
                    ExplorerViewMode.GRID
                } else {
                    ExplorerViewMode.LIST
                }
                controller.setExplorerViewMode(next)
            }
            CommandBarButton(Icons.Rounded.Refresh, "Refresh") { controller.refreshExplorer() }
            CommandBarButton(Icons.Rounded.Info, "Properties") { controller.setExplorerPropertiesOpen(true) }
        }

        HorizontalDivider(color = palette.border)

        // Navigation + Address Breadcrumbs + Search Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            NavIconButton(Icons.Rounded.ArrowBack, "Back", state.explorerBackStack.isNotEmpty()) {
                controller.explorerBack()
            }
            NavIconButton(Icons.Rounded.ArrowForward, "Forward", state.explorerForwardStack.isNotEmpty()) {
                controller.explorerForward()
            }
            NavIconButton(Icons.Rounded.ArrowUpward, "Up", state.explorerLocation != ExplorerLocation.THIS_PC) {
                controller.explorerUp()
            }

            // Address Bar Breadcrumbs
            Surface(
                modifier = Modifier.weight(1f).height(30.dp),
                shape = RoundedCornerShape(5.dp),
                color = palette.cardBg,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "This PC",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable {
                            controller.navigateExplorer(ExplorerLocation.THIS_PC)
                        }
                    )
                    if (state.explorerLocation != ExplorerLocation.THIS_PC) {
                        Text("›", color = palette.textSecondary, fontSize = 11.sp)
                        val locLabel = if (state.explorerLocation == ExplorerLocation.SAF_TREE) {
                            state.safTreeLabel
                        } else {
                            state.explorerLocation.label
                        }
                        Text(
                            text = locLabel,
                            color = palette.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (state.explorerLocation == ExplorerLocation.PHONE_STORAGE &&
                            state.phoneStorageRelPath.isNotEmpty()
                        ) {
                            Text(
                                text = "› ${state.phoneStorageRelPath.replace('/', '›')}",
                                color = palette.textSecondary,
                                fontSize = 11.sp
                            )
                        } else if (state.explorerLocation == ExplorerLocation.WINE_C_DRIVE &&
                            state.wineCRelPath.isNotEmpty()
                        ) {
                            Text(
                                text = "› ${state.wineCRelPath.replace('/', '›')}",
                                color = palette.textSecondary,
                                fontSize = 11.sp
                            )
                        } else {
                            val sub = state.explorerRelPath.substringAfter('/', "")
                            if (state.explorerLocation.relPath != null &&
                                state.explorerRelPath != state.explorerLocation.relPath &&
                                sub.isNotEmpty()
                            ) {
                                Text("› $sub", color = palette.textSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // Compact Search Filter
            Surface(
                modifier = Modifier.width(136.dp).height(30.dp),
                shape = RoundedCornerShape(5.dp),
                color = palette.cardBg,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                    androidx.compose.foundation.text.BasicTextField(
                        value = state.explorerSearchQuery,
                        onValueChange = { controller.setExplorerSearchQuery(it) },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = palette.textPrimary,
                            fontSize = 11.sp
                        ),
                        decorationBox = { inner ->
                            if (state.explorerSearchQuery.isEmpty()) {
                                Text("Filter", color = palette.textSecondary, fontSize = 11.sp)
                            }
                            inner()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        HorizontalDivider(color = palette.border)

        // Split Navigation Pane + Content Pane
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Left Sidebar
            Column(
                modifier = Modifier
                    .width(150.dp)
                    .fillMaxHeight()
                    .background(palette.sidebarBg)
                    .verticalScroll(rememberScrollState())
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ExplorerLocation.entries.forEach { loc ->
                    if (loc == ExplorerLocation.SAF_TREE && state.safTreeUri == null) return@forEach
                    val selected = state.explorerLocation == loc
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (selected) palette.accent.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable { controller.navigateExplorer(loc) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when (loc) {
                                ExplorerLocation.HOME -> Icons.Rounded.Home
                                ExplorerLocation.THIS_PC -> Icons.Rounded.Computer
                                ExplorerLocation.RECYCLE_BIN -> Icons.Rounded.Delete
                                ExplorerLocation.WINE_C_DRIVE, ExplorerLocation.Z_DRIVE -> Icons.Rounded.Storage
                                else -> Icons.Rounded.FolderOpen
                            },
                            contentDescription = null,
                            tint = if (selected) palette.accent else palette.textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (loc == ExplorerLocation.SAF_TREE) state.safTreeLabel else loc.label,
                            color = if (selected) palette.textPrimary else palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            VerticalDivider(color = palette.border)

            // Right Content Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(10.dp)
            ) {
                when (state.explorerLocation) {
                    ExplorerLocation.HOME -> ExplorerHomeView(state, controller)
                    ExplorerLocation.THIS_PC -> ThisPcView(state, controller) {
                        safLauncher.launch(null)
                    }
                    ExplorerLocation.PHONE_STORAGE -> PhoneStorageView(
                        state = state,
                        controller = controller,
                        onRequestPermission = requestPhoneStorageAccess,
                        onOpenSaf = { safLauncher.launch(null) },
                        onExeOpen = { entry -> controller.runExplorerEntryWithWine(entry) }
                    )
                    ExplorerLocation.SAF_TREE -> SafFolderView(state, controller)
                    else -> WorkspaceEntriesView(state, controller) { entry ->
                        controller.runExplorerEntryWithWine(entry)
                    }
                }
            }
        }

        // Bottom Status Bar
        HorizontalDivider(color = palette.border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.sidebarBg)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val count = if (state.explorerLocation == ExplorerLocation.SAF_TREE) {
                state.safEntries.size
            } else {
                state.explorerEntries.size
            }
            Text(
                text = state.explorerStatusMessage ?: "$count item(s)",
                color = palette.textSecondary,
                fontSize = 10.sp
            )
            if (state.explorerClipboard != null) {
                Text(
                    text = "Clipboard: ${state.explorerClipboard.name}",
                    color = palette.accent,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun ExplorerHomeView(
    state: AeroDeskUiState,
    controller: AeroDeskController
) {
    val palette = LocalAeroPalette.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Quick access", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                ExplorerLocation.DESKTOP,
                ExplorerLocation.DOWNLOADS,
                ExplorerLocation.DOCUMENTS,
                ExplorerLocation.PICTURES
            ).forEach { loc ->
                Surface(
                    modifier = Modifier.width(120.dp).clickable { controller.navigateExplorer(loc) },
                    shape = RoundedCornerShape(6.dp),
                    color = palette.cardBg,
                    border = BorderStroke(1.dp, palette.border)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AeroGlyphIcon(DesktopGlyph.FOLDER, size = 20.dp, accent = palette.accent)
                        Text(loc.label, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        Text("Recent", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        state.recommendedItems.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        if (item.explorerLocation != null) {
                            controller.navigateExplorer(item.explorerLocation)
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(item.title, color = palette.textPrimary, fontSize = 12.sp)
                Text(item.subtitle, color = palette.textSecondary, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun ThisPcView(
    state: AeroDeskUiState,
    controller: AeroDeskController,
    onOpenPhoneFolder: () -> Unit
) {
    val palette = LocalAeroPalette.current
    val totalPhoneBytes = (state.telemetry?.totalStorageMb ?: state.profile?.totalInternalStorageMb ?: 0L) * 1024L * 1024L
    val freePhoneBytes = (state.telemetry?.freeStorageMb ?: state.profile?.freeInternalStorageMb ?: 0L) * 1024L * 1024L
    val usedPhoneBytes = (totalPhoneBytes - freePhoneBytes).coerceAtLeast(0L)
    val phoneRatio = if (totalPhoneBytes > 0L) usedPhoneBytes.toFloat() / totalPhoneBytes.toFloat() else 0f

    val workspaceQuotaBytes = 4L * 1024L * 1024L * 1024L // 4 GB logical workspace view
    val workspaceUsed = state.workspaceUsedBytes
    val workspaceRatio = (workspaceUsed.toFloat() / workspaceQuotaBytes.toFloat()).coerceIn(0.01f, 1f)

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Folders", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                ExplorerLocation.DESKTOP,
                ExplorerLocation.DOCUMENTS,
                ExplorerLocation.DOWNLOADS,
                ExplorerLocation.PICTURES
            ).forEach { loc ->
                Surface(
                    modifier = Modifier.width(126.dp).clickable { controller.navigateExplorer(loc) },
                    shape = RoundedCornerShape(6.dp),
                    color = palette.cardBg,
                    border = BorderStroke(1.dp, palette.border)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AeroGlyphIcon(DesktopGlyph.FOLDER, size = 22.dp, accent = palette.accent)
                        Text(loc.label, color = palette.textPrimary, fontSize = 12.sp)
                    }
                }
            }
        }

        Text("Devices and drives", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DriveCard(
                title = "Local Disk (C:)",
                subtitle = if (controller.isWinePackInstalled()) "Wine prefix · Program Files" else "Install Wine pack to browse",
                ratio = 0.22f,
                onClick = { controller.navigateExplorer(ExplorerLocation.WINE_C_DRIVE) }
            )
            DriveCard(
                title = "Workspace (W:)",
                subtitle = "${controller.formatBytes(workspaceUsed)} used in app sandbox",
                ratio = workspaceRatio,
                onClick = { controller.navigateExplorer(ExplorerLocation.DESKTOP) }
            )
            DriveCard(
                title = "Phone Storage (D:)",
                subtitle = if (totalPhoneBytes > 0L) {
                    "${controller.formatBytes(freePhoneBytes)} free of ${controller.formatBytes(totalPhoneBytes)}"
                } else {
                    "Measuring storage..."
                },
                ratio = phoneRatio,
                onClick = { controller.navigateExplorer(ExplorerLocation.PHONE_STORAGE) }
            )
            DriveCard(
                title = "Runtime Sandbox (Z:)",
                subtitle = "App files root",
                ratio = 0.08f,
                onClick = { controller.navigateExplorer(ExplorerLocation.Z_DRIVE) }
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AeroOutlinedButton(text = "Open Phone Folder (SAF)", onClick = onOpenPhoneFolder)
            AeroOutlinedButton(text = "This PC Properties", onClick = { controller.setExplorerPropertiesOpen(true) })
        }

        if (state.externalStorageSummary.isNotEmpty()) {
            Text(state.externalStorageSummary, color = palette.textSecondary, fontSize = 11.sp)
        }
    }
}

@Composable
private fun PhoneStorageView(
    state: AeroDeskUiState,
    controller: AeroDeskController,
    onRequestPermission: () -> Unit,
    onOpenSaf: () -> Unit,
    onExeOpen: (com.alwayspossible.aerodesk.workspace.WorkspaceEntry) -> Unit
) {
    val palette = LocalAeroPalette.current
    if (!state.hasPhoneStoragePermission) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassCard {
                Text(
                    text = "Phone Storage (D:) Access Required",
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Grant All Files Access so AeroDesk File Explorer can browse and manage folders like Download, Documents, Pictures, and DCIM on /storage/emulated/0. Or use SAF to pick a single folder.",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AeroButton(text = "Grant Phone Storage Access", onClick = onRequestPermission)
                    AeroOutlinedButton(text = "Open Phone Folder (SAF)", onClick = onOpenSaf)
                }
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.phoneRestrictedNotice != null) {
            GlassCard(borderColor = palette.amber.copy(alpha = 0.6f)) {
                Text(
                    text = state.phoneRestrictedNotice,
                    color = palette.amber,
                    fontSize = 11.sp
                )
                AeroOutlinedButton(text = "Open Phone Folder (SAF)", onClick = onOpenSaf)
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            WorkspaceEntriesView(state = state, controller = controller, onExeOpen = onExeOpen)
        }
    }
}

@Composable
private fun DriveCard(
    title: String,
    subtitle: String,
    ratio: Float,
    onClick: () -> Unit
) {
    val palette = LocalAeroPalette.current
    val barColor = if (ratio >= 0.90f) AeroColors.DriveRed else AeroColors.DriveBlue

    Surface(
        modifier = Modifier.width(235.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.border)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Storage,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                LinearProgressIndicator(
                    progress = { ratio.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(2.dp)),
                    color = barColor,
                    trackColor = palette.border
                )
                Text(subtitle, color = palette.textSecondary, fontSize = 10.sp)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkspaceEntriesView(
    state: AeroDeskUiState,
    controller: AeroDeskController,
    onExeOpen: (com.alwayspossible.aerodesk.workspace.WorkspaceEntry) -> Unit
) {
    val palette = LocalAeroPalette.current
    val q = state.explorerSearchQuery.trim()
    val items = remember(state.explorerEntries, q) {
        if (q.isEmpty()) state.explorerEntries else state.explorerEntries.filter {
            it.name.contains(q, ignoreCase = true)
        }
    }

    if (items.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = if (state.explorerLocation == ExplorerLocation.RECYCLE_BIN) {
                    "Recycle Bin is empty."
                } else {
                    "This folder is empty."
                },
                color = palette.textSecondary,
                fontSize = 12.sp
            )
        }
        return
    }

    if (state.explorerViewMode == ExplorerViewMode.GRID) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items, key = { it.relativePath }) { entry ->
                val selected = state.explorerSelectedRelPath == entry.relativePath
                Surface(
                    modifier = Modifier.combinedClickable(
                        onClick = {
                            if (selected) {
                                if (!entry.isDirectory && entry.name.endsWith(".exe", ignoreCase = true)) {
                                    onExeOpen(entry)
                                } else {
                                    controller.openExplorerEntry(entry)
                                }
                            } else {
                                controller.selectExplorerEntry(entry.relativePath)
                            }
                        },
                        onDoubleClick = {
                            if (!entry.isDirectory && entry.name.endsWith(".exe", ignoreCase = true)) {
                                onExeOpen(entry)
                            } else {
                                controller.openExplorerEntry(entry)
                            }
                        }
                    ),
                    shape = RoundedCornerShape(6.dp),
                    color = if (selected) palette.accent.copy(alpha = 0.22f) else Color.Transparent,
                    border = if (selected) BorderStroke(1.dp, palette.accent) else null
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AeroGlyphIcon(
                            glyph = if (entry.isDirectory) DesktopGlyph.FOLDER else DesktopGlyph.DOCUMENT,
                            size = 28.dp,
                            accent = palette.accent
                        )
                        Text(
                            text = entry.name,
                            color = palette.textPrimary,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items.forEach { entry ->
                val selected = state.explorerSelectedRelPath == entry.relativePath
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (selected) palette.accent.copy(alpha = 0.20f) else Color.Transparent)
                        .combinedClickable(
                            onClick = {
                                if (selected) {
                                    if (!entry.isDirectory && entry.name.endsWith(".exe", ignoreCase = true)) {
                                        onExeOpen(entry)
                                    } else {
                                        controller.openExplorerEntry(entry)
                                    }
                                } else {
                                    controller.selectExplorerEntry(entry.relativePath)
                                }
                            },
                            onDoubleClick = {
                                if (!entry.isDirectory && entry.name.endsWith(".exe", ignoreCase = true)) {
                                    onExeOpen(entry)
                                } else {
                                    controller.openExplorerEntry(entry)
                                }
                            }
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AeroGlyphIcon(
                            glyph = if (entry.isDirectory) DesktopGlyph.FOLDER else DesktopGlyph.DOCUMENT,
                            size = 18.dp,
                            accent = palette.accent
                        )
                        Column {
                            Text(entry.name, color = palette.textPrimary, fontSize = 12.sp)
                            if (entry.originalPath != null) {
                                Text("Original: ${entry.originalPath}", color = palette.textSecondary, fontSize = 10.sp)
                            }
                        }
                    }
                    Text(
                        text = if (entry.isDirectory) "Folder" else controller.formatBytes(entry.sizeBytes),
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SafFolderView(
    state: AeroDeskUiState,
    controller: AeroDeskController
) {
    val palette = LocalAeroPalette.current
    if (state.safEntries.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Empty phone folder.", color = palette.textSecondary, fontSize = 12.sp)
        }
        return
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        state.safEntries.forEach { entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(5.dp))
                    .clickable {
                        if (entry.isDirectory) controller.openSafSubfolder(entry.documentId)
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AeroGlyphIcon(
                        glyph = if (entry.isDirectory) DesktopGlyph.FOLDER else DesktopGlyph.DOCUMENT,
                        size = 18.dp,
                        accent = palette.accent
                    )
                    Text(entry.name, color = palette.textPrimary, fontSize = 12.sp)
                }
                Text(
                    text = if (entry.isDirectory) "Folder" else controller.formatBytes(entry.sizeBytes),
                    color = palette.textSecondary,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun ThisPcPropertiesDialog(
    state: AeroDeskUiState,
    onRecheckRoot: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalAeroPalette.current
    val p = state.profile
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("This PC — System Properties", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.height(280.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (p == null) {
                    Text("Profiling device hardware...", color = palette.textSecondary, fontSize = 12.sp)
                } else {
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("AeroDesk Edition", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            StatusPill("v${BuildConfig.VERSION_NAME}")
                        }
                        KeyValueRow("Publisher", "Always Possible")
                        KeyValueRow("Device", "${p.manufacturer} ${p.deviceModel}")
                        KeyValueRow("OS", "Android ${p.androidRelease} (SDK ${p.androidSdkInt})")
                        KeyValueRow("ABIs", p.supportedAbis.joinToString(", "))
                        KeyValueRow("RAM", "${StorageFormatter.formatMb(p.availableRamMb)} / ${StorageFormatter.formatMb(p.totalRamMb)} free (cap ${StorageFormatter.formatMb(p.ramCapMb)} / ${p.ramCapPercent}%)")
                        KeyValueRow("GPU", "${p.gpuRenderer} (${p.gpuFamily.name})")
                        KeyValueRow("Driver Pack", p.driverPackId, monospaceValue = true)
                        KeyValueRow("Backend", p.recommendedBackend.name, monospaceValue = true)
                        KeyValueRow("/dev/kvm · AVF", "${p.hasDevKvm} · ${p.hasAvfSystemFeature}")
                        KeyValueRow("Privilege Mode", p.privilegeMode.name)
                        KeyValueRow("Root Diagnostic", state.privilegeSnapshot?.statusDetail ?: p.rootGrantVerified.toString())
                    }
                    AeroOutlinedButton(text = "Re-check Root", onClick = onRecheckRoot)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun CommandBarButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val palette = LocalAeroPalette.current
    val alpha = if (enabled) 1f else 0.4f
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = palette.textPrimary.copy(alpha = alpha),
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            color = palette.textPrimary.copy(alpha = alpha),
            fontSize = 11.sp
        )
    }
}

@Composable
private fun NavIconButton(
    icon: ImageVector,
    desc: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalAeroPalette.current
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(5.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = if (enabled) palette.textPrimary else palette.textSecondary.copy(alpha = 0.4f),
            modifier = Modifier.size(15.dp)
        )
    }
}
