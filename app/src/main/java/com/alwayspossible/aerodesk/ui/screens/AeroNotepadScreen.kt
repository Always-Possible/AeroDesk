// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.ui.components.AeroButton
import com.alwayspossible.aerodesk.ui.components.AeroOutlinedButton
import com.alwayspossible.aerodesk.ui.components.FluentMenuDivider
import com.alwayspossible.aerodesk.ui.components.FluentMenuPanel
import com.alwayspossible.aerodesk.ui.components.FluentMenuRow
import com.alwayspossible.aerodesk.ui.theme.AeroMonoFamily
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
import java.io.File

private data class NotepadTab(
    val id: String,
    val title: String,
    val content: String,
    val targetFile: File? = null,
    val locationLabel: String = "Unsaved buffer",
    val isDirty: Boolean = false,
    val undoHistory: List<String> = emptyList()
)

@Composable
fun AeroNotepadScreen(
    controller: AeroDeskController,
    pendingOpenFile: File? = null,
    onPendingFileConsumed: () -> Unit = {}
) {
    val palette = LocalAeroPalette.current
    val clipboard = LocalClipboardManager.current

    val tabs = remember {
        mutableStateListOf(
            NotepadTab(
                id = "note-1",
                title = "Untitled.txt",
                content = ""
            )
        )
    }
    var activeIndex by remember { mutableIntStateOf(0) }
    var wordWrap by remember { mutableStateOf(true) }
    var fileMenuOpen by remember { mutableStateOf(false) }
    var editMenuOpen by remember { mutableStateOf(false) }
    var saveAsOpen by remember { mutableStateOf(false) }
    var openPickerFolder by remember { mutableStateOf<String?>(null) } // "Documents" or "D:"
    var statusNotice by remember { mutableStateOf<String?>(null) }

    val activeTab = tabs.getOrNull(activeIndex) ?: tabs.first()

    fun openFileInTab(file: File, locationLabel: String) {
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrElse { err ->
            statusNotice = "Could not open ${file.name}: ${err.message}"
            return
        }
        val existingIdx = tabs.indexOfFirst { it.targetFile?.absolutePath == file.absolutePath }
        if (existingIdx >= 0) {
            activeIndex = existingIdx
            return
        }
        val newTab = NotepadTab(
            id = "note-${System.currentTimeMillis()}",
            title = file.name,
            content = text,
            targetFile = file,
            locationLabel = locationLabel,
            isDirty = false
        )
        if (tabs.size == 1 && !tabs[0].isDirty && tabs[0].targetFile == null && tabs[0].content.isEmpty()) {
            tabs[0] = newTab
            activeIndex = 0
        } else {
            tabs.add(newTab)
            activeIndex = tabs.lastIndex
        }
        statusNotice = "Opened ${file.name}"
    }

    LaunchedEffect(pendingOpenFile?.absolutePath) {
        if (pendingOpenFile != null && pendingOpenFile.exists()) {
            openFileInTab(pendingOpenFile, pendingOpenFile.parentFile?.name ?: "File")
            onPendingFileConsumed()
        }
    }

    fun updateActive(transform: (NotepadTab) -> NotepadTab) {
        if (activeIndex in tabs.indices) {
            tabs[activeIndex] = transform(tabs[activeIndex])
        }
    }

    fun saveTabTo(file: File, locationLabel: String) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(activeTab.content, Charsets.UTF_8)
        }.onSuccess {
            updateActive {
                it.copy(
                    title = file.name,
                    targetFile = file,
                    locationLabel = locationLabel,
                    isDirty = false
                )
            }
            controller.refreshDesktopFolders()
            controller.refreshExplorer()
            statusNotice = "Saved ${file.name}"
        }.onFailure { err ->
            statusNotice = "Save error: ${err.message}"
        }
    }

    fun addNewBlankTab() {
        tabs.add(
            NotepadTab(
                id = "note-${System.currentTimeMillis()}-${tabs.size}",
                title = "Untitled ${tabs.size + 1}.txt",
                content = ""
            )
        )
        activeIndex = tabs.lastIndex
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.windowBg)
            .imePadding()
    ) {
        // Tab Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.sidebarBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { idx, tab ->
                val selected = idx == activeIndex
                Row(
                    modifier = Modifier
                        .widthIn(min = 90.dp, max = 160.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (selected) palette.cardBg else palette.sidebarBg)
                        .border(
                            1.dp,
                            if (selected) palette.accent.copy(alpha = 0.7f) else palette.border,
                            RoundedCornerShape(5.dp)
                        )
                        .clickable { activeIndex = idx }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = (if (tab.isDirty) "• " else "") + tab.title,
                        color = palette.textPrimary,
                        fontFamily = AeroSansFamily,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (tabs.size > 1) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close tab",
                            tint = palette.textSecondary,
                            modifier = Modifier
                                .size(13.dp)
                                .clickable {
                                    tabs.removeAt(idx)
                                    if (activeIndex >= tabs.size) activeIndex = tabs.lastIndex
                                }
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
                    .clickable { addNewBlankTab() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "New tab",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        // Menu Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.titleBarBg)
                .padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "File",
                color = palette.textPrimary,
                fontFamily = AeroSansFamily,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable {
                        editMenuOpen = false
                        fileMenuOpen = !fileMenuOpen
                    }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )

            Text(
                text = "Edit",
                color = palette.textPrimary,
                fontFamily = AeroSansFamily,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable {
                        fileMenuOpen = false
                        editMenuOpen = !editMenuOpen
                    }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )

            statusNotice?.let { msg ->
                Text(
                    text = msg,
                    color = palette.accent,
                    fontFamily = AeroSansFamily,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        HorizontalDivider(color = palette.border)

        // Editor surface + in-window File/Edit Fluent overlays
        val vScroll = rememberScrollState()
        val hScroll = rememberScrollState()
        val editorMod = Modifier
            .fillMaxSize()
            .verticalScroll(vScroll)
            .let { if (wordWrap) it else it.horizontalScroll(hScroll) }
            .padding(10.dp)

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            BasicTextField(
                value = activeTab.content,
                onValueChange = { next ->
                    updateActive {
                        val pushUndo = it.content.length != next.length &&
                            kotlin.math.abs(it.content.length - next.length) > 1 ||
                            it.undoHistory.isEmpty()
                        it.copy(
                            content = next,
                            isDirty = true,
                            undoHistory = if (pushUndo) (it.undoHistory + it.content).takeLast(25) else it.undoHistory
                        )
                    }
                },
                textStyle = TextStyle(
                    color = palette.textPrimary,
                    fontFamily = AeroMonoFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                ),
                cursorBrush = SolidColor(palette.accent),
                modifier = editorMod,
                decorationBox = { inner ->
                    if (activeTab.content.isEmpty()) {
                        Text(
                            text = "Type plain text here...",
                            color = palette.textSecondary.copy(alpha = 0.65f),
                            fontFamily = AeroMonoFamily,
                            fontSize = 12.sp
                        )
                    }
                    inner()
                }
            )

            if (fileMenuOpen || editMenuOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            fileMenuOpen = false
                            editMenuOpen = false
                        }
                ) {
                    if (fileMenuOpen) {
                        FluentMenuPanel(
                            width = 216.dp,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 6.dp, top = 2.dp)
                        ) {
                            FluentMenuRow("New Tab") {
                                fileMenuOpen = false
                                addNewBlankTab()
                            }
                            FluentMenuRow("Open from Documents...") {
                                fileMenuOpen = false
                                openPickerFolder = "Documents"
                            }
                            FluentMenuRow("Open from Phone Storage (D:)...") {
                                fileMenuOpen = false
                                openPickerFolder = "D:"
                            }
                            FluentMenuDivider()
                            FluentMenuRow("Save") {
                                fileMenuOpen = false
                                val existing = activeTab.targetFile
                                if (existing != null) {
                                    saveTabTo(existing, activeTab.locationLabel)
                                } else {
                                    saveAsOpen = true
                                }
                            }
                            FluentMenuRow("Save As...") {
                                fileMenuOpen = false
                                saveAsOpen = true
                            }
                        }
                    } else if (editMenuOpen) {
                        FluentMenuPanel(
                            width = 186.dp,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 46.dp, top = 2.dp)
                        ) {
                            FluentMenuRow("Undo", enabled = activeTab.undoHistory.isNotEmpty()) {
                                editMenuOpen = false
                                val prev = activeTab.undoHistory.lastOrNull() ?: return@FluentMenuRow
                                updateActive {
                                    it.copy(
                                        content = prev,
                                        isDirty = true,
                                        undoHistory = it.undoHistory.dropLast(1)
                                    )
                                }
                            }
                            FluentMenuRow("Copy All") {
                                editMenuOpen = false
                                clipboard.setText(AnnotatedString(activeTab.content))
                                statusNotice = "Copied all text"
                            }
                            FluentMenuRow("Paste at End") {
                                editMenuOpen = false
                                val pasted = clipboard.getText()?.text ?: ""
                                if (pasted.isNotEmpty()) {
                                    updateActive {
                                        it.copy(
                                            undoHistory = (it.undoHistory + it.content).takeLast(20),
                                            content = it.content + pasted,
                                            isDirty = true
                                        )
                                    }
                                }
                            }
                            FluentMenuDivider()
                            FluentMenuRow("Clear Document") {
                                editMenuOpen = false
                                updateActive {
                                    it.copy(
                                        undoHistory = (it.undoHistory + it.content).takeLast(20),
                                        content = "",
                                        isDirty = true
                                    )
                                }
                            }
                            FluentMenuRow("Word Wrap", trailing = if (wordWrap) "ON" else "OFF") {
                                editMenuOpen = false
                                wordWrap = !wordWrap
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = palette.border)

        // Footer
        val lineCount = if (activeTab.content.isEmpty()) 1 else activeTab.content.count { it == '\n' } + 1
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.sidebarBg)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${activeTab.content.length} characters · $lineCount lines | UTF-8",
                color = palette.textSecondary,
                fontFamily = AeroSansFamily,
                fontSize = 11.sp
            )
            Text(
                text = activeTab.locationLabel + if (wordWrap) " · Wrap" else " · No Wrap",
                color = palette.textSecondary,
                fontFamily = AeroSansFamily,
                fontSize = 11.sp
            )
        }
    }

    if (saveAsOpen) {
        var fileNameInput by remember(activeTab.title) { mutableStateOf(activeTab.title) }
        var saveDest by remember { mutableStateOf("Documents") } // "Documents", "Desktop", "D:"
        Dialog(onDismissRequest = { saveAsOpen = false }) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.flyoutBg,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Save File As",
                        color = palette.textPrimary,
                        fontFamily = AeroSansFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Documents", "Desktop", "D:").forEach { dest ->
                            val enabled = dest != "D:" || controller.phoneStorage.hasAllFilesAccess()
                            val selected = saveDest == dest
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (selected) palette.accent.copy(alpha = 0.22f) else palette.cardBg)
                                    .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(5.dp))
                                    .clickable(enabled = enabled) { saveDest = dest }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = dest,
                                    color = if (!enabled) palette.textSecondary.copy(alpha = 0.4f) else palette.textPrimary,
                                    fontFamily = AeroSansFamily,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    BasicTextField(
                        value = fileNameInput,
                        onValueChange = { fileNameInput = it },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.textPrimary, fontFamily = AeroSansFamily, fontSize = 12.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.cardBg, RoundedCornerShape(5.dp))
                            .border(1.dp, palette.border, RoundedCornerShape(5.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        AeroOutlinedButton(text = "Cancel", onClick = { saveAsOpen = false })
                        AeroButton(
                            text = "Save",
                            onClick = {
                                val cleanName = fileNameInput.trim().ifBlank { "Untitled.txt" }
                                val target = when (saveDest) {
                                    "Desktop" -> controller.workspaceFs.resolveSafe("Desktop/$cleanName")
                                    "D:" -> controller.phoneStorage.resolveSafe("Documents/$cleanName")
                                    else -> controller.workspaceFs.resolveSafe("Documents/$cleanName")
                                }
                                if (target != null) {
                                    saveTabTo(target, saveDest)
                                    saveAsOpen = false
                                } else {
                                    statusNotice = "Invalid save destination"
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    openPickerFolder?.let { folderKind ->
        val files = remember(folderKind) {
            when (folderKind) {
                "D:" -> {
                    val docs = controller.phoneStorage.resolveSafe("Documents")
                    val dl = controller.phoneStorage.resolveSafe("Download")
                    (docs?.listFiles()?.toList().orEmpty() + dl?.listFiles()?.toList().orEmpty())
                        .filter { it.isFile && it.length() <= 1024L * 1024L }
                        .sortedBy { it.name.lowercase() }
                }
                else -> {
                    val docs = controller.workspaceFs.resolveSafe("Documents")
                    val desk = controller.workspaceFs.resolveSafe("Desktop")
                    (docs?.listFiles()?.toList().orEmpty() + desk?.listFiles()?.toList().orEmpty())
                        .filter { it.isFile }
                        .sortedBy { it.name.lowercase() }
                }
            }
        }
        Dialog(onDismissRequest = { openPickerFolder = null }) {
            Surface(
                modifier = Modifier.widthIn(min = 280.dp, max = 400.dp),
                shape = RoundedCornerShape(8.dp),
                color = palette.flyoutBg,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Open File ($folderKind)",
                        color = palette.textPrimary,
                        fontFamily = AeroSansFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (files.isEmpty()) {
                        Text(
                            text = if (folderKind == "D:" && !controller.phoneStorage.hasAllFilesAccess()) {
                                "Grant Phone Storage (D:) access in Settings or File Explorer first."
                            } else {
                                "No text files found in $folderKind."
                            },
                            color = palette.textSecondary,
                            fontFamily = AeroSansFamily,
                            fontSize = 12.sp
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            files.take(40).forEach { f ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(palette.cardBg)
                                        .clickable {
                                            openFileInTab(f, folderKind)
                                            openPickerFolder = null
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = f.name,
                                        color = palette.textPrimary,
                                        fontFamily = AeroSansFamily,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = controller.formatBytes(f.length()),
                                        color = palette.textSecondary,
                                        fontFamily = AeroSansFamily,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        AeroOutlinedButton(text = "Close", onClick = { openPickerFolder = null })
                    }
                }
            }
        }
    }
}
