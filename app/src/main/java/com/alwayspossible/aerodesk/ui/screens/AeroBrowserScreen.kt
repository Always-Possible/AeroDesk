// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import com.alwayspossible.aerodesk.browser.BrowserController
import com.alwayspossible.aerodesk.browser.BrowserDownloadStatus
import com.alwayspossible.aerodesk.browser.BrowserTab
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.state.ExplorerLocation
import com.alwayspossible.aerodesk.state.WebAppShortcut
import com.alwayspossible.aerodesk.state.WindowKind
import com.alwayspossible.aerodesk.ui.components.AeroButton
import com.alwayspossible.aerodesk.ui.components.AeroOutlinedButton
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
import com.alwayspossible.aerodesk.workspace.StorageFormatter
import kotlinx.coroutines.delay

private val ELECTRIC_VIOLET = Color(0xFF7C3AED)

/**
 * Merged Edge/Chrome-style browser tab strip placed inside WindowFrame's 34 dp top title bar.
 */
@Composable
fun AeroBrowserTabStrip(
    browserController: BrowserController,
    modifier: Modifier = Modifier
) {
    val palette = LocalAeroPalette.current
    val ui by browserController.state.collectAsState()

    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        ui.tabs.forEachIndexed { idx, tab ->
            val selected = idx == ui.activeTabIndex
            Row(
                modifier = Modifier
                    .height(26.dp)
                    .widthIn(min = 84.dp, max = 162.dp)
                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                    .background(
                        when {
                            selected && tab.isPrivate -> Color(0xFF2E1065)
                            selected -> palette.windowBg
                            else -> Color.Transparent
                        }
                    )
                    .border(
                        width = if (selected) 1.dp else 0.dp,
                        color = if (selected) palette.border else Color.Transparent,
                        shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 3.dp, bottomEnd = 3.dp)
                    )
                    .clickable { browserController.selectTab(idx) }
                    .padding(horizontal = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (tab.isPrivate) {
                    Icon(
                        imageVector = Icons.Rounded.VisibilityOff,
                        contentDescription = "Private",
                        tint = Color(0xFFC4B5FD),
                        modifier = Modifier.size(12.dp)
                    )
                } else if (tab.favicon != null) {
                    Image(
                        bitmap = tab.favicon,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp).clip(RoundedCornerShape(2.dp))
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = if (selected) palette.accent else palette.textSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                }

                Text(
                    text = tab.title.ifBlank { "New Tab" },
                    color = if (selected) palette.textPrimary else palette.textSecondary,
                    fontFamily = AeroSansFamily,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close tab",
                    tint = palette.textSecondary,
                    modifier = Modifier
                        .size(13.dp)
                        .clip(CircleShape)
                        .clickable { browserController.closeTab(idx) }
                )
            }
        }

        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(5.dp))
                .clickable { browserController.openNewTab(isNewTabPage = true) },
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
}

@Composable
fun AeroBrowserScreen(
    controller: AeroDeskController,
    standaloneWebApp: WebAppShortcut? = null
) {
    if (standaloneWebApp != null) {
        StandaloneWebAppPane(webApp = standaloneWebApp)
        return
    }

    val palette = LocalAeroPalette.current
    val appState by controller.uiState.collectAsState()
    val bc = controller.browserController
    val ui by bc.state.collectAsState()
    val clipboard = LocalClipboardManager.current
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0

    LaunchedEffect(Unit) {
        bc.ensureAtLeastOneTab()
    }

    LaunchedEffect(palette.isDark) {
        bc.syncThemeBackground(palette.isDark)
    }

    val activeTab = ui.activeTab ?: return
    var addressInput by remember(activeTab.id, activeTab.url, activeTab.isNewTabPage) {
        mutableStateOf(if (activeTab.isNewTabPage) "" else activeTab.url)
    }
    var downloadsOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var addDialOpen by remember { mutableStateOf(false) }

    LaunchedEffect(ui.toastMessage) {
        if (ui.toastMessage != null) {
            delay(2_600L)
            bc.clearToast()
        }
    }

    // HTML5 Fullscreen video host
    val fsView = ui.customFullscreenView
    if (fsView != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AndroidView(
                factory = {
                    (fsView.parent as? ViewGroup)?.removeView(fsView)
                    fsView
                },
                modifier = Modifier.fillMaxSize()
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clickable { bc.exitFullscreenVideo() }
            ) {
                Text(
                    text = "Exit Fullscreen",
                    color = Color.White,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
        return
    }

    val isBookmarked = remember(ui.bookmarks, activeTab.url) {
        !activeTab.isNewTabPage && ui.bookmarks.any { it.url == activeTab.url }
    }
    val showBookmarksNow = ui.showBookmarksBar &&
        !ui.focusMode &&
        !imeVisible &&
        !activeTab.isNewTabPage &&
        !bc.isLocalHostUrl(activeTab.url)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.windowBg)
    ) {
        if (!ui.focusMode) {
            // Sleek Single Omnibox Row (36 dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .background(palette.windowBg)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CompactIconButton(
                    icon = Icons.Rounded.ArrowBack,
                    enabled = activeTab.canGoBack,
                    onClick = { bc.goBack() }
                )
                CompactIconButton(
                    icon = Icons.Rounded.ArrowForward,
                    enabled = activeTab.canGoForward,
                    onClick = { bc.goForward() }
                )
                CompactIconButton(
                    icon = if (activeTab.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                    enabled = !activeTab.isNewTabPage,
                    onClick = { bc.reloadOrStop() }
                )

                // Rounded Pill Omnibox
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(palette.cardBg)
                        .border(1.dp, if (activeTab.isPrivate) ELECTRIC_VIOLET.copy(alpha = 0.6f) else palette.border, RoundedCornerShape(13.dp))
                        .padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = when {
                            activeTab.isPrivate -> Icons.Rounded.VisibilityOff
                            activeTab.url.startsWith("https://") -> Icons.Rounded.Lock
                            else -> Icons.Rounded.Search
                        },
                        contentDescription = null,
                        tint = when {
                            activeTab.isPrivate -> Color(0xFFC4B5FD)
                            activeTab.url.startsWith("https://") -> palette.green
                            else -> palette.textSecondary
                        },
                        modifier = Modifier.size(13.dp)
                    )
                    BasicTextField(
                        value = addressInput,
                        onValueChange = { addressInput = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = palette.textPrimary,
                            fontFamily = AeroSansFamily,
                            fontSize = 11.sp
                        ),
                        cursorBrush = SolidColor(ELECTRIC_VIOLET),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { bc.navigateActive(addressInput) }),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (addressInput.isEmpty()) {
                                Text(
                                    text = "Search or enter URL (e.g. localhost:8443)",
                                    color = palette.textSecondary,
                                    fontFamily = AeroSansFamily,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            inner()
                        }
                    )
                    if (addressInput.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear URL",
                            tint = palette.textSecondary,
                            modifier = Modifier
                                .size(13.dp)
                                .clickable { addressInput = "" }
                        )
                    }
                    if (!activeTab.isNewTabPage && activeTab.url.isNotBlank()) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = "Bookmark",
                            tint = if (isBookmarked) Color(0xFFFBBF24) else palette.textSecondary,
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { bc.toggleBookmarkForActive() }
                        )
                    }
                }

                // Compact Zoom Badge (only shown when != 100%)
                if (activeTab.zoomPercent != 100) {
                    Box(
                        modifier = Modifier
                            .height(24.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.cardBg)
                            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                            .clickable { bc.setActiveZoom(100) }
                            .padding(horizontal = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${activeTab.zoomPercent}%",
                            color = palette.accent,
                            fontFamily = AeroSansFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // 1-Tap Focus / Fullscreen Toggle
                CompactIconButton(
                    icon = Icons.Rounded.Fullscreen,
                    enabled = true,
                    onClick = { bc.toggleFocusMode() }
                )

                // Overflow Menu (⋮) — compact in-window Win11 overlay (inherits desktop scale & sans-serif font)
                CompactIconButton(
                    icon = Icons.Rounded.MoreVert,
                    enabled = true,
                    onClick = { bc.setMenuOpen(!ui.menuOpen) }
                )
            }
        }

        // Ultra-thin 2 dp electric violet (#7C3AED) loading bar
        if (activeTab.isLoading && activeTab.progress in 1..99) {
            LinearProgressIndicator(
                progress = { activeTab.progress / 100f },
                color = ELECTRIC_VIOLET,
                trackColor = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )
        } else {
            HorizontalDivider(thickness = 1.dp, color = palette.border)
        }

        // Collapsible Bookmarks Bar (26 dp)
        if (showBookmarksNow) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .background(palette.sidebarBg)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ui.bookmarks.forEach { bm ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { bc.navigateActive(bm.url) }
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = bm.title,
                            color = palette.textSecondary,
                            fontFamily = AeroSansFamily,
                            fontSize = 10.sp
                        )
                    }
                }
            }
            HorizontalDivider(color = palette.border)
        }

        // Inline Find in Page bar
        if (ui.findBarOpen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .background(palette.sidebarBg)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Search, null, tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                BasicTextField(
                    value = ui.findQuery,
                    onValueChange = { bc.updateFindQuery(it) },
                    singleLine = true,
                    textStyle = TextStyle(color = palette.textPrimary, fontSize = 12.sp, fontFamily = AeroSansFamily),
                    cursorBrush = SolidColor(ELECTRIC_VIOLET),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (ui.findQuery.isEmpty()) {
                            Text("Find in page...", color = palette.textSecondary, fontSize = 11.sp)
                        }
                        inner()
                    }
                )
                Text(
                    text = "${ui.findActiveMatch}/${ui.findTotalMatches}",
                    color = palette.textSecondary,
                    fontSize = 10.sp
                )
                CompactIconButton(Icons.Rounded.KeyboardArrowUp, ui.findTotalMatches > 0) { bc.findNext(false) }
                CompactIconButton(Icons.Rounded.KeyboardArrowDown, ui.findTotalMatches > 0) { bc.findNext(true) }
                CompactIconButton(Icons.Rounded.Close, true) { bc.setFindBarOpen(false) }
            }
            HorizontalDivider(color = palette.border)
        }

        // Main Browser Viewport
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (activeTab.isNewTabPage) {
                NewTabStartPage(
                    isPrivate = activeTab.isPrivate,
                    speedDial = ui.speedDial,
                    history = ui.history.take(6),
                    onSearch = { q -> bc.navigateActive(q) },
                    onOpenUrl = { u -> bc.navigateActive(u) },
                    onAddDial = { addDialOpen = true },
                    onRemoveDial = { u -> bc.removeSpeedDial(u) }
                )
            } else {
                // Keep pooled WebView attached cleanly per active tab (zero reload on tab switch or window move/resize)
                if (!activeTab.isRendererCrashed) {
                    key(activeTab.id, activeTab.webViewGeneration) {
                        val tabRef = activeTab
                        AndroidView(
                            factory = { bc.getOrCreateWebView(tabRef) },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                if (activeTab.errorReason != null || activeTab.isRendererCrashed) {
                    BrowserErrorOverlay(
                        tab = activeTab,
                        networkLabel = appState.networkStatus.label,
                        bookmarks = ui.bookmarks.take(4),
                        retryLabel = if (activeTab.isRendererCrashed) "Reload" else "Retry",
                        onRetry = {
                            if (activeTab.isRendererCrashed) {
                                bc.reloadTabAfterCrash()
                            } else {
                                bc.navigateActive(activeTab.failedUrl ?: activeTab.url)
                            }
                        },
                        onOpenUrl = { u -> bc.navigateActive(u) }
                    )
                }
            }

            // Compact In-Window Win11 Overflow Menu Overlay
            if (ui.menuOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) { bc.setMenuOpen(false) }
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = palette.flyoutBg.copy(alpha = 0.97f),
                        border = BorderStroke(1.dp, palette.glassTopRim),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 6.dp)
                            .width(224.dp)
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) {}
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 4.dp)
                        ) {
                            BrowserMenuRow(
                                icon = Icons.Rounded.Add,
                                label = "New Tab",
                                onClick = {
                                    bc.setMenuOpen(false)
                                    bc.openNewTab(isNewTabPage = true)
                                }
                            )
                            BrowserMenuRow(
                                icon = Icons.Rounded.VisibilityOff,
                                label = "New Private Tab",
                                onClick = {
                                    bc.setMenuOpen(false)
                                    bc.openNewTab(isNewTabPage = true, isPrivate = true)
                                }
                            )
                            HorizontalDivider(
                                color = palette.border,
                                modifier = Modifier.padding(vertical = 3.dp, horizontal = 8.dp)
                            )
                            // Compact inline Zoom controls (- / % / +)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(30.dp)
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Zoom",
                                    color = palette.textPrimary,
                                    fontFamily = AeroSansFamily,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(palette.cardBg)
                                        .border(1.dp, palette.border, RoundedCornerShape(4.dp))
                                        .clickable { bc.stepZoom(-1) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Zoom out", tint = palette.textPrimary, modifier = Modifier.size(12.dp))
                                }
                                Text(
                                    text = "${activeTab.zoomPercent}%",
                                    color = palette.textPrimary,
                                    fontFamily = AeroSansFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.width(34.dp),
                                    textAlign = TextAlign.Center
                                )
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(palette.cardBg)
                                        .border(1.dp, palette.border, RoundedCornerShape(4.dp))
                                        .clickable { bc.stepZoom(+1) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Zoom in", tint = palette.textPrimary, modifier = Modifier.size(12.dp))
                                }
                            }
                            BrowserMenuRow(
                                icon = Icons.Rounded.DesktopWindows,
                                label = "Desktop Site",
                                trailing = if (activeTab.desktopSite) "ON" else "OFF",
                                trailingActive = activeTab.desktopSite,
                                onClick = {
                                    bc.setMenuOpen(false)
                                    bc.toggleDesktopSite()
                                }
                            )
                            BrowserMenuRow(
                                icon = Icons.Rounded.Bookmarks,
                                label = "Bookmarks Bar",
                                trailing = if (ui.showBookmarksBar) "ON" else "OFF",
                                trailingActive = ui.showBookmarksBar,
                                onClick = {
                                    bc.setMenuOpen(false)
                                    bc.toggleBookmarksBar()
                                }
                            )
                            BrowserMenuRow(
                                icon = Icons.Rounded.DarkMode,
                                label = "Force Dark",
                                trailing = if (ui.forceDarkPages) "ON" else "OFF",
                                trailingActive = ui.forceDarkPages,
                                onClick = {
                                    bc.setMenuOpen(false)
                                    bc.toggleForceDarkPages()
                                }
                            )
                            HorizontalDivider(
                                color = palette.border,
                                modifier = Modifier.padding(vertical = 3.dp, horizontal = 8.dp)
                            )
                            BrowserMenuRow(
                                icon = Icons.Rounded.FindInPage,
                                label = "Find in Page",
                                onClick = {
                                    bc.setMenuOpen(false)
                                    bc.setFindBarOpen(true)
                                }
                            )
                            BrowserMenuRow(
                                icon = Icons.Rounded.Download,
                                label = "Downloads",
                                trailing = if (ui.downloads.isNotEmpty()) "${ui.downloads.size}" else null,
                                onClick = {
                                    bc.setMenuOpen(false)
                                    downloadsOpen = true
                                }
                            )
                            BrowserMenuRow(
                                icon = Icons.Rounded.History,
                                label = "History",
                                trailing = if (ui.history.isNotEmpty()) "${ui.history.size}" else null,
                                onClick = {
                                    bc.setMenuOpen(false)
                                    historyOpen = true
                                }
                            )
                            if (!activeTab.isNewTabPage && activeTab.url.isNotBlank()) {
                                BrowserMenuRow(
                                    icon = Icons.Rounded.ContentCopy,
                                    label = "Copy URL",
                                    onClick = {
                                        bc.setMenuOpen(false)
                                        clipboard.setText(AnnotatedString(activeTab.url))
                                        bc.showToast("Copied URL")
                                    }
                                )
                                BrowserMenuRow(
                                    icon = Icons.Rounded.OpenInBrowser,
                                    label = "Open in External Browser",
                                    onClick = {
                                        bc.setMenuOpen(false)
                                        controller.openUrlExternal(activeTab.url)
                                    }
                                )
                            }
                            HorizontalDivider(
                                color = palette.border,
                                modifier = Modifier.padding(vertical = 3.dp, horizontal = 8.dp)
                            )
                            BrowserMenuRow(
                                icon = Icons.Rounded.DeleteOutline,
                                label = "Clear Browsing Data",
                                tint = palette.red,
                                onClick = {
                                    bc.setMenuOpen(false)
                                    bc.clearBrowsingData()
                                }
                            )
                        }
                    }
                }
            }

            // Floating Focus Mode Exit Pill
            if (ui.focusMode) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.flyoutBg.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, palette.glassTopRim),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clickable { bc.setFocusMode(false) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.FullscreenExit, null, tint = palette.accent, modifier = Modifier.size(13.dp))
                        Text("Exit Focus", color = palette.textPrimary, fontSize = 10.sp)
                    }
                }
            }

            // Subtle toast notification chip
            ui.toastMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = palette.flyoutBg,
                    border = BorderStroke(1.dp, ELECTRIC_VIOLET.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                ) {
                    Text(
                        text = msg,
                        color = palette.textPrimary,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }

    if (downloadsOpen) {
        Dialog(onDismissRequest = { downloadsOpen = false }) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.flyoutBg,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.widthIn(min = 300.dp, max = 420.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Downloads", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        AeroOutlinedButton(text = "Open in Explorer", onClick = {
                            downloadsOpen = false
                            val loc = if (controller.phoneStorage.hasAllFilesAccess()) {
                                ExplorerLocation.PHONE_STORAGE
                            } else {
                                ExplorerLocation.DOWNLOADS
                            }
                            controller.openWindow(WindowKind.EXPLORER, explorerTarget = loc)
                        })
                    }
                    if (ui.downloads.isEmpty()) {
                        Text("No downloads yet.", color = palette.textSecondary, fontSize = 12.sp)
                    } else {
                        Column(
                            modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ui.downloads.forEach { d ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(palette.cardBg, RoundedCornerShape(5.dp))
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Download, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(d.fileName, color = palette.textPrimary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val statusText = when (d.status) {
                                            BrowserDownloadStatus.DOWNLOADING -> "Downloading to ${d.targetLabel}..."
                                            BrowserDownloadStatus.SAVED -> "Saved (${StorageFormatter.formatBytes(d.bytesRead)}) · ${d.targetLabel}"
                                            BrowserDownloadStatus.FAILED -> "Failed: ${d.error ?: "unknown"}"
                                        }
                                        Text(statusText, color = palette.textSecondary, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        AeroOutlinedButton(text = "Close", onClick = { downloadsOpen = false })
                    }
                }
            }
        }
    }

    if (historyOpen) {
        Dialog(onDismissRequest = { historyOpen = false }) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.flyoutBg,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.widthIn(min = 300.dp, max = 420.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Browsing History", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        AeroOutlinedButton(text = "Clear", textColor = palette.red, onClick = {
                            bc.clearBrowsingData()
                        })
                    }
                    if (ui.history.isEmpty()) {
                        Text("No history recorded.", color = palette.textSecondary, fontSize = 12.sp)
                    } else {
                        Column(
                            modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ui.history.forEach { entry ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(palette.cardBg)
                                        .clickable {
                                            historyOpen = false
                                            bc.navigateActive(entry.url)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text(entry.title, color = palette.textPrimary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(entry.url, color = palette.textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        AeroOutlinedButton(text = "Close", onClick = { historyOpen = false })
                    }
                }
            }
        }
    }

    if (addDialOpen) {
        var titleDraft by remember { mutableStateOf("") }
        var urlDraft by remember { mutableStateOf("https://") }
        Dialog(onDismissRequest = { addDialOpen = false }) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.flyoutBg,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Add Speed Dial Shortcut", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    BasicTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.textPrimary, fontSize = 12.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.cardBg, RoundedCornerShape(5.dp))
                            .border(1.dp, palette.border, RoundedCornerShape(5.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        decorationBox = { inner ->
                            if (titleDraft.isEmpty()) Text("Title", color = palette.textSecondary, fontSize = 12.sp)
                            inner()
                        }
                    )
                    BasicTextField(
                        value = urlDraft,
                        onValueChange = { urlDraft = it },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.textPrimary, fontSize = 12.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.cardBg, RoundedCornerShape(5.dp))
                            .border(1.dp, palette.border, RoundedCornerShape(5.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                        AeroOutlinedButton(text = "Cancel", onClick = { addDialOpen = false })
                        AeroButton(text = "Add", onClick = {
                            if (urlDraft.isNotBlank()) {
                                bc.addSpeedDial(titleDraft, urlDraft)
                            }
                            addDialOpen = false
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun NewTabStartPage(
    isPrivate: Boolean,
    speedDial: List<com.alwayspossible.aerodesk.browser.BrowserBookmark>,
    history: List<com.alwayspossible.aerodesk.browser.BrowserHistoryEntry>,
    onSearch: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onAddDial: () -> Unit,
    onRemoveDial: (String) -> Unit
) {
    val palette = LocalAeroPalette.current
    var query by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = if (isPrivate) "AeroBrowser Private" else "AeroBrowser",
            color = if (isPrivate) Color(0xFFC4B5FD) else palette.textPrimary,
            fontFamily = AeroSansFamily,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold
        )

        Row(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(palette.cardBg)
                .border(1.dp, if (isPrivate) ELECTRIC_VIOLET.copy(alpha = 0.6f) else palette.border, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Search, null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = palette.textPrimary, fontSize = 12.sp, fontFamily = AeroSansFamily),
                cursorBrush = SolidColor(ELECTRIC_VIOLET),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) onSearch(query) }),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (query.isEmpty()) Text("Search the web or enter URL...", color = palette.textSecondary, fontSize = 12.sp)
                    inner()
                }
            )
        }

        // Speed Dial Tiles
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 86.dp),
            modifier = Modifier
                .widthIn(max = 540.dp)
                .fillMaxWidth()
                .height(104.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(speedDial, key = { it.url }) { tile ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.cardBg,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.clickable { onOpenUrl(tile.url) }
                ) {
                    Box(modifier = Modifier.padding(8.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove shortcut",
                            tint = palette.textSecondary.copy(alpha = 0.6f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(11.dp)
                                .clickable { onRemoveDial(tile.url) }
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(palette.accent.copy(alpha = 0.18f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tile.title.take(1).uppercase(),
                                    color = palette.accent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                            Text(
                                text = tile.title,
                                color = palette.textPrimary,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.sidebarBg,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.clickable(onClick = onAddDial)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 15.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                        Text("Add Site", color = palette.textSecondary, fontSize = 10.sp)
                    }
                }
            }
        }

        if (history.isNotEmpty() && !isPrivate) {
            Column(
                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Recently Visited", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                history.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(5.dp))
                            .clickable { onOpenUrl(item.url) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(item.title, color = palette.textPrimary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(0.55f))
                        Text(item.url, color = palette.textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(0.45f))
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserErrorOverlay(
    tab: BrowserTab,
    networkLabel: String,
    bookmarks: List<com.alwayspossible.aerodesk.browser.BrowserBookmark>,
    retryLabel: String = "Retry",
    onRetry: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val palette = LocalAeroPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.windowBg),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = palette.cardBg,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .widthIn(min = 280.dp, max = 440.dp)
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PublicOff, null, tint = palette.amber, modifier = Modifier.size(22.dp))
                    Column {
                        Text("Page unavailable", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(tab.errorReason.orEmpty(), color = palette.amber, fontSize = 11.sp)
                    }
                }
                Text(
                    text = "URL: ${tab.failedUrl ?: tab.url}\nNetwork: $networkLabel",
                    color = palette.textSecondary,
                    fontSize = 11.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AeroButton(text = retryLabel, onClick = onRetry)
                    bookmarks.forEach { bm ->
                        AeroOutlinedButton(text = bm.title, onClick = { onOpenUrl(bm.url) })
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun StandaloneWebAppPane(webApp: WebAppShortcut) {
    val palette = LocalAeroPalette.current
    var currentUrl by remember(webApp.id) { mutableStateOf(webApp.url) }
    var desktopMode by remember(webApp.id) { mutableStateOf(webApp.desktopMode) }
    var rendererCrashed by remember(webApp.id) { mutableStateOf(false) }
    var webViewGeneration by remember(webApp.id) { mutableStateOf(0) }
    var webViewRef by remember(webApp.id) { mutableStateOf<WebView?>(null) }

    val webBgColor = if (palette.isDark) 0xFF14151B.toInt() else 0xFFF3F4F7.toInt()

    LaunchedEffect(webBgColor, webViewRef) {
        runCatching { webViewRef?.setBackgroundColor(webBgColor) }
    }

    DisposableEffect(webApp.id) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.windowBg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .background(palette.sidebarBg)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                CompactIconButton(Icons.Rounded.ArrowBack, !rendererCrashed) { webViewRef?.goBack() }
                CompactIconButton(Icons.Rounded.Refresh, true) {
                    if (rendererCrashed) {
                        rendererCrashed = false
                        webViewGeneration += 1
                    } else {
                        webViewRef?.reload()
                    }
                }
                Text(
                    text = currentUrl,
                    color = palette.textSecondary,
                    fontFamily = AeroSansFamily,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 260.dp)
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable {
                        desktopMode = !desktopMode
                        webViewRef?.apply {
                            settings.userAgentString = if (desktopMode) {
                                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                            } else null
                            settings.useWideViewPort = desktopMode
                            settings.loadWithOverviewMode = desktopMode
                            setInitialScale(0)
                            settings.textZoom = 100
                            reload()
                        }
                    }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.DesktopWindows, null, tint = if (desktopMode) palette.accent else palette.textSecondary, modifier = Modifier.size(13.dp))
                Text(if (desktopMode) "Desktop" else "Mobile", color = palette.textPrimary, fontFamily = AeroSansFamily, fontSize = 10.sp)
            }
        }
        HorizontalDivider(color = palette.border)
        if (rendererCrashed) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().background(palette.windowBg),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.cardBg,
                    border = BorderStroke(1.dp, palette.border)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "App renderer restarted — Tap Reload",
                            color = palette.textPrimary,
                            fontFamily = AeroSansFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        AeroButton(text = "Reload", onClick = {
                            rendererCrashed = false
                            webViewGeneration += 1
                        })
                    }
                }
            }
        } else {
            key(webApp.id, webViewGeneration) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(webBgColor)
                            CookieManager.getInstance().setAcceptCookie(true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.useWideViewPort = desktopMode
                            settings.loadWithOverviewMode = desktopMode
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.textZoom = 100
                            setInitialScale(0)
                            if (desktopMode) {
                                settings.userAgentString =
                                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val u = request?.url?.toString() ?: return false
                                    return !(u.startsWith("http://", true) || u.startsWith("https://", true))
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) currentUrl = url
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    runCatching {
                                        (view?.parent as? ViewGroup)?.removeView(view)
                                        view?.destroy()
                                    }
                                    webViewRef = null
                                    rendererCrashed = true
                                    return true
                                }
                            }
                            webChromeClient = WebChromeClient()
                            loadUrl(currentUrl)
                            webViewRef = this
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun BrowserMenuRow(
    icon: ImageVector,
    label: String,
    trailing: String? = null,
    trailingActive: Boolean = false,
    tint: Color? = null,
    onClick: () -> Unit
) {
    val palette = LocalAeroPalette.current
    val fg = tint ?: palette.textPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(30.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint ?: palette.textSecondary,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            color = fg,
            fontFamily = AeroSansFamily,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Text(
                text = trailing,
                color = if (trailingActive) palette.accent else palette.textSecondary,
                fontFamily = AeroSansFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun CompactIconButton(
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalAeroPalette.current
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(5.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) palette.textPrimary else palette.textSecondary.copy(alpha = 0.35f),
            modifier = Modifier.size(15.dp)
        )
    }
}
