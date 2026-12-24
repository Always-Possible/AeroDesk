// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.state.NetworkTransport
import com.alwayspossible.aerodesk.state.WebAppShortcut
import com.alwayspossible.aerodesk.ui.components.AeroButton
import com.alwayspossible.aerodesk.ui.components.AeroOutlinedButton
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

private data class BrowserTabState(
    val id: String,
    val title: String,
    val url: String,
    val desktopSite: Boolean = true,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val errorReason: String? = null,
    val failedUrl: String? = null
)

private data class QuickBookmark(
    val title: String,
    val url: String
)

private val DEFAULT_BOOKMARKS = listOf(
    QuickBookmark("DuckDuckGo", "https://duckduckgo.com"),
    QuickBookmark("Google", "https://google.com"),
    QuickBookmark("GitHub", "https://github.com"),
    QuickBookmark("localhost:8443", "http://localhost:8443")
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AeroBrowserScreen(
    controller: AeroDeskController,
    standaloneWebApp: WebAppShortcut? = null,
    pendingOpenUrl: String? = null,
    onPendingUrlConsumed: () -> Unit = {}
) {
    val palette = LocalAeroPalette.current
    val state by controller.uiState.collectAsState()
    val scope = rememberCoroutineScope()

    val isStandalone = standaloneWebApp != null
    val tabs = remember(standaloneWebApp?.id) {
        mutableStateListOf(
            BrowserTabState(
                id = standaloneWebApp?.id ?: "tab-1",
                title = standaloneWebApp?.name ?: "DuckDuckGo",
                url = standaloneWebApp?.url ?: "https://duckduckgo.com",
                desktopSite = standaloneWebApp?.desktopMode ?: true
            )
        )
    }
    var activeTabIndex by remember(standaloneWebApp?.id) { mutableIntStateOf(0) }
    val activeTab = tabs.getOrNull(activeTabIndex) ?: tabs.first()
    var addressInput by remember(activeTab.id, activeTab.url) { mutableStateOf(activeTab.url) }
    var downloadNotice by remember { mutableStateOf<String?>(null) }

    val webViews = remember(standaloneWebApp?.id) { mutableStateMapOf<String, WebView>() }

    DisposableEffect(standaloneWebApp?.id) {
        onDispose {
            webViews.values.forEach { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.destroy()
                }
            }
            webViews.clear()
        }
    }

    LaunchedEffect(activeTab.id, activeTab.url) {
        addressInput = activeTab.url
    }

    LaunchedEffect(pendingOpenUrl) {
        if (!isStandalone && !pendingOpenUrl.isNullOrBlank()) {
            val existingIdx = tabs.indexOfFirst { it.url == pendingOpenUrl }
            if (existingIdx >= 0) {
                activeTabIndex = existingIdx
                tabs[existingIdx] = tabs[existingIdx].copy(desktopSite = true, errorReason = null)
                webViews[tabs[existingIdx].id]?.loadUrl(pendingOpenUrl)
            } else {
                val nextId = "tab-${System.currentTimeMillis()}-${tabs.size}"
                val title = if (pendingOpenUrl.contains("127.0.0.1:8443")) "code-server" else pendingOpenUrl
                tabs.add(
                    BrowserTabState(
                        id = nextId,
                        title = title,
                        url = pendingOpenUrl,
                        desktopSite = true
                    )
                )
                activeTabIndex = tabs.lastIndex
            }
            onPendingUrlConsumed()
        }
    }

    fun updateTab(id: String, transform: (BrowserTabState) -> BrowserTabState) {
        val idx = tabs.indexOfFirst { it.id == id }
        if (idx >= 0) {
            tabs[idx] = transform(tabs[idx])
        }
    }

    fun normalizeUrlInput(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "https://duckduckgo.com"
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            return trimmed
        }
        return if (!trimmed.contains(' ') && trimmed.contains('.')) {
            "https://$trimmed"
        } else {
            val q = URLEncoder.encode(trimmed, "UTF-8")
            "https://duckduckgo.com/?q=$q"
        }
    }

    fun navigateActive(rawInput: String) {
        val target = normalizeUrlInput(rawInput)
        addressInput = target
        updateTab(activeTab.id) {
            it.copy(url = target, errorReason = null, failedUrl = null, isLoading = true)
        }
        webViews[activeTab.id]?.loadUrl(target)
    }

    fun addNewTab(url: String = "https://duckduckgo.com", title: String = "New Tab") {
        val nextId = "tab-${System.currentTimeMillis()}-${tabs.size}"
        tabs.add(
            BrowserTabState(
                id = nextId,
                title = title,
                url = url,
                desktopSite = true
            )
        )
        activeTabIndex = tabs.lastIndex
    }

    fun closeTab(index: Int) {
        if (tabs.size <= 1) return
        val removed = tabs.removeAt(index)
        webViews.remove(removed.id)?.let { wv ->
            runCatching {
                wv.stopLoading()
                wv.destroy()
            }
        }
        if (activeTabIndex >= tabs.size) {
            activeTabIndex = tabs.lastIndex
        } else if (activeTabIndex > index) {
            activeTabIndex -= 1
        }
    }

    fun applyDesktopMode(webView: WebView, desktopSite: Boolean) {
        webView.settings.apply {
            userAgentString = if (desktopSite) DESKTOP_USER_AGENT else null
            useWideViewPort = desktopSite
            loadWithOverviewMode = desktopSite
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
        }
    }

    fun downloadToWorkspace(url: String, contentDisposition: String?, mimeType: String?) {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
            downloadNotice = "Only HTTP/HTTPS downloads are supported."
            return
        }
        val guessed = URLUtil.guessFileName(url, contentDisposition, mimeType)
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "download_${System.currentTimeMillis()}.bin" }
        downloadNotice = "Downloading $guessed to Downloads..."
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    controller.workspaceFs.ensureInitialized()
                    val downloadsDir = controller.workspaceFs.resolveSafe("Downloads")
                        ?: error("Downloads directory unavailable")
                    var dest = File(downloadsDir, guessed)
                    if (dest.exists()) {
                        val base = dest.nameWithoutExtension
                        val ext = dest.extension.let { if (it.isNotEmpty()) ".$it" else "" }
                        dest = File(downloadsDir, "${base}_${System.currentTimeMillis()}$ext")
                    }
                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15_000
                        readTimeout = 30_000
                        setRequestProperty("User-Agent", DESKTOP_USER_AGENT)
                    }
                    try {
                        if (conn.responseCode !in 200..299) {
                            error("HTTP ${conn.responseCode}")
                        }
                        conn.inputStream.use { input ->
                            FileOutputStream(dest).use { out ->
                                input.copyTo(out, bufferSize = 16384)
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                    dest.name
                }
            }
            res.onSuccess { savedName ->
                controller.refreshExplorer()
                downloadNotice = "Saved to Downloads: $savedName"
            }.onFailure { err ->
                downloadNotice = "Download failed: ${err.message}"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.windowBg)
            .imePadding()
    ) {
        if (!isStandalone) {
            // Browser Multi-Tab Bar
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
                    val selected = idx == activeTabIndex
                    Row(
                        modifier = Modifier
                            .widthIn(min = 100.dp, max = 180.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (selected) palette.cardBg else palette.sidebarBg)
                            .border(
                                1.dp,
                                if (selected) palette.accent.copy(alpha = 0.7f) else palette.border,
                                RoundedCornerShape(5.dp)
                            )
                            .clickable { activeTabIndex = idx }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tab.title.ifBlank { "Tab" },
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
                                    .clickable { closeTab(idx) }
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
                        .clickable { addNewTab() },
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

            // Address & Controls Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.titleBarBg)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BrowserNavButton(
                    icon = Icons.Rounded.ArrowBack,
                    enabled = activeTab.canGoBack,
                    onClick = { webViews[activeTab.id]?.goBack() }
                )
                BrowserNavButton(
                    icon = Icons.Rounded.ArrowForward,
                    enabled = activeTab.canGoForward,
                    onClick = { webViews[activeTab.id]?.goForward() }
                )
                BrowserNavButton(
                    icon = Icons.Rounded.Refresh,
                    enabled = true,
                    onClick = { webViews[activeTab.id]?.reload() }
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(palette.cardBg)
                        .border(1.dp, palette.border, RoundedCornerShape(5.dp))
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = if (activeTab.url.startsWith("https://")) palette.green else palette.textSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                    BasicTextField(
                        value = addressInput,
                        onValueChange = { addressInput = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = palette.textPrimary,
                            fontFamily = AeroSansFamily,
                            fontSize = 12.sp
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { navigateActive(addressInput) }),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Toggle Desktop User-Agent + Wide Viewport
                Row(
                    modifier = Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (activeTab.desktopSite) palette.accent.copy(alpha = 0.22f) else palette.cardBg)
                        .border(
                            1.dp,
                            if (activeTab.desktopSite) palette.accent else palette.border,
                            RoundedCornerShape(5.dp)
                        )
                        .clickable {
                            val nextMode = !activeTab.desktopSite
                            updateTab(activeTab.id) { it.copy(desktopSite = nextMode) }
                            webViews[activeTab.id]?.let { wv ->
                                applyDesktopMode(wv, nextMode)
                                wv.reload()
                            }
                        }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DesktopWindows,
                        contentDescription = "Desktop Site",
                        tint = if (activeTab.desktopSite) palette.accent else palette.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (activeTab.desktopSite) "Desktop" else "Mobile",
                        color = if (activeTab.desktopSite) palette.accent else palette.textSecondary,
                        fontFamily = AeroSansFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Bookmarks Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.sidebarBg)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DEFAULT_BOOKMARKS.forEach { bm ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { navigateActive(bm.url) }
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = bm.title,
                            color = palette.textSecondary,
                            fontFamily = AeroSansFamily,
                            fontSize = 11.sp
                        )
                    }
                }
                state.personalization.webApps.forEach { wa ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.accent.copy(alpha = 0.12f))
                            .clickable { navigateActive(wa.url) }
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = wa.name,
                            color = palette.accent,
                            fontFamily = AeroSansFamily,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        } else {
            // Standalone minimal bar for installed Web Apps
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.sidebarBg)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BrowserNavButton(
                        icon = Icons.Rounded.ArrowBack,
                        enabled = activeTab.canGoBack,
                        onClick = { webViews[activeTab.id]?.goBack() }
                    )
                    BrowserNavButton(
                        icon = Icons.Rounded.Refresh,
                        enabled = true,
                        onClick = { webViews[activeTab.id]?.reload() }
                    )
                    Text(
                        text = activeTab.url,
                        color = palette.textSecondary,
                        fontFamily = AeroSansFamily,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 260.dp)
                    )
                }
                AeroOutlinedButton(
                    text = if (activeTab.desktopSite) "Desktop Mode: ON" else "Mobile Mode",
                    onClick = {
                        val nextMode = !activeTab.desktopSite
                        updateTab(activeTab.id) { it.copy(desktopSite = nextMode) }
                        webViews[activeTab.id]?.let { wv ->
                            applyDesktopMode(wv, nextMode)
                            wv.reload()
                        }
                    }
                )
            }
        }

        if (activeTab.isLoading) {
            LinearProgressIndicator(
                progress = { (activeTab.progress.coerceIn(5, 100)) / 100f },
                color = palette.accent,
                trackColor = palette.border,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )
        } else {
            HorizontalDivider(color = palette.border)
        }

        downloadNotice?.let { notice ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.cardBg)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = notice,
                        color = palette.textPrimary,
                        fontFamily = AeroSansFamily,
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = "Dismiss",
                    color = palette.accent,
                    fontFamily = AeroSansFamily,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable { downloadNotice = null }
                )
            }
        }

        // WebView host
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            key(activeTab.id) {
                val tabId = activeTab.id
                AndroidView(
                    factory = { ctx ->
                        val cached = webViews[tabId]
                        if (cached != null) {
                            (cached.parent as? ViewGroup)?.removeView(cached)
                            cached
                        } else {
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                CookieManager.getInstance().setAcceptCookie(true)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.databaseEnabled = true
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                settings.setSupportMultipleWindows(false)
                                settings.javaScriptCanOpenWindowsAutomatically = false
                                applyDesktopMode(this, activeTab.desktopSite)

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val reqUrl = request?.url?.toString() ?: return false
                                        return !(reqUrl.startsWith("http://", true) || reqUrl.startsWith("https://", true))
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        if (request?.isForMainFrame != true) return
                                        val netOffline = state.networkStatus.transport == NetworkTransport.OFFLINE
                                        val code = error?.errorCode ?: 0
                                        val desc = error?.description?.toString().orEmpty()
                                        val reason = when {
                                            netOffline -> "No internet connection (${state.networkStatus.label})"
                                            code == ERROR_HOST_LOOKUP || desc.contains("ERR_NAME_NOT_RESOLVED", true) ->
                                                "DNS failed (ERR_NAME_NOT_RESOLVED)"
                                            code == ERROR_TIMEOUT || desc.contains("TIMED_OUT", true) ->
                                                "Connection timed out"
                                            code == ERROR_CONNECT ->
                                                "Could not connect to host"
                                            else -> desc.ifBlank { "Page failed to load (code $code)" }
                                        }
                                        val badUrl = request.url?.toString() ?: activeTab.url
                                        updateTab(tabId) {
                                            it.copy(
                                                isLoading = false,
                                                errorReason = reason,
                                                failedUrl = badUrl,
                                                url = badUrl
                                            )
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        if (url == "about:blank") return
                                        updateTab(tabId) {
                                            it.copy(
                                                url = url ?: it.url,
                                                title = view?.title?.takeIf { t -> t.isNotBlank() } ?: it.title,
                                                isLoading = false,
                                                canGoBack = view?.canGoBack() ?: false,
                                                canGoForward = view?.canGoForward() ?: false
                                            )
                                        }
                                    }
                                }

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        updateTab(tabId) {
                                            it.copy(
                                                isLoading = newProgress < 100,
                                                progress = newProgress,
                                                canGoBack = view?.canGoBack() ?: false,
                                                canGoForward = view?.canGoForward() ?: false
                                            )
                                        }
                                    }

                                    override fun onReceivedTitle(view: WebView?, title: String?) {
                                        if (!title.isNullOrBlank()) {
                                            updateTab(tabId) { it.copy(title = title) }
                                        }
                                    }
                                }

                                setDownloadListener { dlUrl, _, contentDisposition, mimeType, _ ->
                                    downloadToWorkspace(dlUrl, contentDisposition, mimeType)
                                }

                                loadUrl(activeTab.url)
                                webViews[tabId] = this
                            }
                        }
                    },
                    onRelease = { view ->
                        (view.parent as? ViewGroup)?.removeView(view)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (activeTab.errorReason != null) {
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
                            .widthIn(min = 280.dp, max = 430.dp)
                            .padding(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PublicOff,
                                    contentDescription = null,
                                    tint = palette.amber,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column {
                                    Text(
                                        text = "Page unavailable",
                                        color = palette.textPrimary,
                                        fontFamily = AeroSansFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = activeTab.errorReason,
                                        color = palette.amber,
                                        fontFamily = AeroSansFamily,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            Text(
                                text = "URL: ${activeTab.failedUrl ?: activeTab.url}\nNetwork: ${state.networkStatus.label}",
                                color = palette.textSecondary,
                                fontFamily = AeroSansFamily,
                                fontSize = 11.sp
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AeroButton(
                                    text = "Retry",
                                    onClick = { navigateActive(activeTab.failedUrl ?: activeTab.url) }
                                )
                                DEFAULT_BOOKMARKS.forEach { bm ->
                                    AeroOutlinedButton(
                                        text = bm.title,
                                        onClick = { navigateActive(bm.url) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserNavButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalAeroPalette.current
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(palette.cardBg)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) palette.textPrimary else palette.textSecondary.copy(alpha = 0.4f),
            modifier = Modifier.size(15.dp)
        )
    }
}
