// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.alwayspossible.aerodesk.workspace.PhoneStorageManager
import com.alwayspossible.aerodesk.workspace.WorkspaceFs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class BrowserBookmark(
    val title: String,
    val url: String
)

data class BrowserHistoryEntry(
    val title: String,
    val url: String,
    val visitedAtMs: Long
)

enum class BrowserDownloadStatus {
    DOWNLOADING,
    SAVED,
    FAILED
}

data class BrowserDownloadItem(
    val id: String,
    val fileName: String,
    val url: String,
    val targetLabel: String,
    val bytesRead: Long = 0L,
    val totalBytes: Long = -1L,
    val status: BrowserDownloadStatus = BrowserDownloadStatus.DOWNLOADING,
    val error: String? = null
)

data class BrowserTab(
    val id: String,
    val title: String,
    val url: String,
    val isNewTabPage: Boolean = false,
    val isPrivate: Boolean = false,
    val desktopSite: Boolean = true,
    val zoomPercent: Int = DEFAULT_DESKTOP_ZOOM,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val favicon: ImageBitmap? = null,
    val errorReason: String? = null,
    val failedUrl: String? = null,
    val isRendererCrashed: Boolean = false,
    val webViewGeneration: Int = 0
)

data class BrowserUiState(
    val tabs: List<BrowserTab> = emptyList(),
    val activeTabIndex: Int = 0,
    val bookmarks: List<BrowserBookmark> = DEFAULT_BOOKMARKS,
    val speedDial: List<BrowserBookmark> = DEFAULT_SPEED_DIAL,
    val history: List<BrowserHistoryEntry> = emptyList(),
    val downloads: List<BrowserDownloadItem> = emptyList(),
    val showBookmarksBar: Boolean = true,
    val focusMode: Boolean = false,
    val forceDarkPages: Boolean = false,
    val menuOpen: Boolean = false,
    val findBarOpen: Boolean = false,
    val findQuery: String = "",
    val findActiveMatch: Int = 0,
    val findTotalMatches: Int = 0,
    val customFullscreenView: View? = null,
    val toastMessage: String? = null
) {
    val activeTab: BrowserTab?
        get() = tabs.getOrNull(activeTabIndex) ?: tabs.firstOrNull()
}

const val DEFAULT_DESKTOP_ZOOM = 100
val BROWSER_ZOOM_PRESETS = listOf(50, 67, 75, 80, 90, 100, 110, 125, 150)

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

private val DEFAULT_BOOKMARKS = listOf(
    BrowserBookmark("DuckDuckGo", "https://duckduckgo.com"),
    BrowserBookmark("Google", "https://google.com"),
    BrowserBookmark("GitHub", "https://github.com"),
    BrowserBookmark("YouTube", "https://www.youtube.com"),
    BrowserBookmark("code-server", "http://127.0.0.1:8443")
)

private val DEFAULT_SPEED_DIAL = listOf(
    BrowserBookmark("code-server", "http://127.0.0.1:8443"),
    BrowserBookmark("GitHub", "https://github.com"),
    BrowserBookmark("DuckDuckGo", "https://duckduckgo.com"),
    BrowserBookmark("Google", "https://google.com"),
    BrowserBookmark("YouTube", "https://www.youtube.com")
)

/**
 * Lifecycle-safe per-tab WebView pool & browser state controller.
 * Retaining WebViews here ensures switching tabs or moving/resizing the
 * floating window never reloads pages or drops live code-server WebSockets.
 */
class BrowserController(
    context: Context,
    private val workspaceFs: WorkspaceFs,
    private val phoneStorage: PhoneStorageManager,
    private val isNetworkOffline: () -> Boolean,
    private val getNetworkLabel: () -> String,
    private val isDarkTheme: () -> Boolean = { true },
    private val onRefreshExplorer: () -> Unit
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val webViews = mutableMapOf<String, WebView>()
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<BrowserUiState> = _state.asStateFlow()

    init {
        ensureAtLeastOneTab()
    }

    private fun loadInitialState(): BrowserUiState {
        val bookmarks = decodeBookmarks(prefs.getString(KEY_BOOKMARKS, null)) ?: DEFAULT_BOOKMARKS
        val speedDial = decodeBookmarks(prefs.getString(KEY_SPEED_DIAL, null)) ?: DEFAULT_SPEED_DIAL
        val history = decodeHistory(prefs.getString(KEY_HISTORY, null))
        return BrowserUiState(
            bookmarks = bookmarks,
            speedDial = speedDial,
            history = history,
            showBookmarksBar = prefs.getBoolean(KEY_SHOW_BOOKMARKS, true),
            forceDarkPages = prefs.getBoolean(KEY_FORCE_DARK, false)
        )
    }

    fun ensureAtLeastOneTab() {
        if (_state.value.tabs.isEmpty()) {
            openNewTab(isNewTabPage = true)
        }
    }

    fun getOrCreateWebView(tab: BrowserTab): WebView {
        val existing = webViews[tab.id]
        if (existing != null) {
            (existing.parent as? ViewGroup)?.removeView(existing)
            return existing
        }
        return createWebView(tab).also { wv ->
            webViews[tab.id] = wv
            if (!tab.isNewTabPage && tab.url.isNotBlank() && tab.url != "about:blank") {
                wv.loadUrl(tab.url)
            }
        }
    }

    fun syncThemeBackground(isDark: Boolean) {
        val bg = if (isDark) WEBVIEW_DARK_BG else WEBVIEW_LIGHT_BG
        webViews.values.forEach { wv ->
            runCatching { wv.setBackgroundColor(bg) }
        }
    }

    fun setMenuOpen(open: Boolean) {
        _state.update { it.copy(menuOpen = open) }
    }

    fun handleBackPress(): Boolean {
        val ui = _state.value
        if (ui.customFullscreenView != null) {
            exitFullscreenVideo()
            return true
        }
        if (ui.menuOpen) {
            setMenuOpen(false)
            return true
        }
        if (ui.findBarOpen) {
            setFindBarOpen(false)
            return true
        }
        val active = ui.activeTab ?: return false
        val wv = webViews[active.id]
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
            return true
        }
        return false
    }

    fun reloadTabAfterCrash() {
        val tab = _state.value.activeTab ?: return
        val targetUrl = tab.failedUrl ?: tab.url
        webViews.remove(tab.id)?.let { old ->
            runCatching {
                (old.parent as? ViewGroup)?.removeView(old)
                old.destroy()
            }
        }
        updateTab(tab.id) {
            it.copy(
                isRendererCrashed = false,
                webViewGeneration = it.webViewGeneration + 1,
                errorReason = null,
                failedUrl = null,
                isLoading = true,
                url = targetUrl
            )
        }
    }

    fun openNewTab(
        url: String = "",
        title: String = "New Tab",
        isNewTabPage: Boolean = url.isBlank(),
        isPrivate: Boolean = false,
        desktopSite: Boolean = !isLocalHostUrl(url),
        zoomPercent: Int = 100
    ): BrowserTab {
        val id = "tab-${System.currentTimeMillis()}-${_state.value.tabs.size}"
        val cleanUrl = if (isNewTabPage) "" else normalizeUrl(url)
        val tab = BrowserTab(
            id = id,
            title = if (isNewTabPage) (if (isPrivate) "Private Tab" else "New Tab") else title,
            url = cleanUrl,
            isNewTabPage = isNewTabPage,
            isPrivate = isPrivate,
            desktopSite = desktopSite,
            zoomPercent = zoomPercent
        )
        _state.update { s ->
            val next = s.tabs + tab
            s.copy(tabs = next, activeTabIndex = next.lastIndex)
        }
        return tab
    }

    fun openUrl(
        rawUrl: String,
        desktopSite: Boolean? = null,
        zoomPercent: Int = 100,
        collapseBookmarksIfLocal: Boolean = true
    ) {
        val normalized = normalizeUrl(rawUrl)
        val isLocal = isLocalHostUrl(normalized)
        val resolvedDesktop = desktopSite ?: !isLocal
        val resolvedZoom = if (isLocal) 100 else zoomPercent
        val existingIdx = _state.value.tabs.indexOfFirst { !it.isNewTabPage && it.url == normalized }
        if (existingIdx >= 0) {
            val tab = _state.value.tabs[existingIdx]
            updateTab(tab.id) {
                it.copy(
                    desktopSite = resolvedDesktop,
                    zoomPercent = resolvedZoom,
                    errorReason = null,
                    failedUrl = null,
                    isRendererCrashed = false
                )
            }
            _state.update { s ->
                s.copy(
                    activeTabIndex = existingIdx,
                    menuOpen = false,
                    showBookmarksBar = if (collapseBookmarksIfLocal && isLocal) false else s.showBookmarksBar
                )
            }
            webViews[tab.id]?.let { wv ->
                applyDesktopAndZoom(wv, resolvedDesktop, resolvedZoom, _state.value.forceDarkPages)
                wv.loadUrl(normalized)
            }
        } else {
            val label = when {
                normalized.contains("127.0.0.1:8443") || normalized.contains("localhost:8443") -> "code-server"
                normalized.contains("127.0.0.1:6080") || normalized.contains("localhost:6080") -> "Wine Desktop"
                else -> normalized.removePrefix("https://").removePrefix("http://").substringBefore('/')
            }
            val active = _state.value.activeTab
            if (active != null && active.isNewTabPage && !active.isPrivate) {
                updateTab(active.id) {
                    it.copy(
                        title = label,
                        url = normalized,
                        isNewTabPage = false,
                        desktopSite = resolvedDesktop,
                        zoomPercent = resolvedZoom,
                        errorReason = null,
                        failedUrl = null,
                        isRendererCrashed = false,
                        isLoading = true
                    )
                }
                if (collapseBookmarksIfLocal && isLocal) {
                    _state.update { it.copy(showBookmarksBar = false, menuOpen = false) }
                }
                webViews[active.id]?.let { wv ->
                    applyDesktopAndZoom(wv, resolvedDesktop, resolvedZoom, _state.value.forceDarkPages)
                    wv.loadUrl(normalized)
                }
            } else {
                openNewTab(
                    url = normalized,
                    title = label,
                    isNewTabPage = false,
                    desktopSite = resolvedDesktop,
                    zoomPercent = resolvedZoom
                )
                if (collapseBookmarksIfLocal && isLocal) {
                    _state.update { it.copy(showBookmarksBar = false, menuOpen = false) }
                }
            }
        }
    }

    fun selectTab(index: Int) {
        if (index in _state.value.tabs.indices) {
            _state.update { it.copy(activeTabIndex = index, findBarOpen = false) }
        }
    }

    fun closeTab(index: Int) {
        val currentTabs = _state.value.tabs
        if (index !in currentTabs.indices) return
        val removed = currentTabs[index]
        webViews.remove(removed.id)?.let { wv ->
            runCatching {
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.stopLoading()
                wv.destroy()
            }
        }
        val remaining = currentTabs.toMutableList().apply { removeAt(index) }
        if (remaining.isEmpty()) {
            _state.update { it.copy(tabs = emptyList(), activeTabIndex = 0) }
            openNewTab(isNewTabPage = true)
        } else {
            val nextActive = when {
                _state.value.activeTabIndex >= remaining.size -> remaining.lastIndex
                _state.value.activeTabIndex > index -> _state.value.activeTabIndex - 1
                else -> _state.value.activeTabIndex
            }.coerceIn(0, remaining.lastIndex)
            _state.update { it.copy(tabs = remaining, activeTabIndex = nextActive) }
        }
    }

    fun navigateActive(rawInput: String) {
        val tab = _state.value.activeTab ?: return
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return
        val target = normalizeUrl(trimmed)
        val isLocal = isLocalHostUrl(target)
        val wasCrashed = tab.isRendererCrashed
        updateTab(tab.id) {
            it.copy(
                url = target,
                isNewTabPage = false,
                isLoading = true,
                errorReason = null,
                failedUrl = null,
                isRendererCrashed = false,
                webViewGeneration = if (wasCrashed) it.webViewGeneration + 1 else it.webViewGeneration,
                desktopSite = if (isLocal) false else it.desktopSite,
                zoomPercent = if (isLocal) 100 else it.zoomPercent
            )
        }
        if (!wasCrashed) {
            webViews[tab.id]?.let { wv ->
                if (isLocal) {
                    applyDesktopAndZoom(wv, false, 100, _state.value.forceDarkPages)
                }
                wv.loadUrl(target)
            }
        }
    }

    fun goBack() {
        val tab = _state.value.activeTab ?: return
        webViews[tab.id]?.let { wv ->
            if (wv.canGoBack()) wv.goBack()
        }
    }

    fun goForward() {
        val tab = _state.value.activeTab ?: return
        webViews[tab.id]?.let { wv ->
            if (wv.canGoForward()) wv.goForward()
        }
    }

    fun reloadOrStop() {
        val tab = _state.value.activeTab ?: return
        if (tab.isRendererCrashed) {
            reloadTabAfterCrash()
            return
        }
        val wv = webViews[tab.id] ?: return
        if (tab.isLoading) {
            wv.stopLoading()
            updateTab(tab.id) { it.copy(isLoading = false) }
        } else {
            updateTab(tab.id) { it.copy(errorReason = null, failedUrl = null, isLoading = true) }
            if (tab.failedUrl != null) {
                wv.loadUrl(tab.failedUrl)
            } else {
                wv.reload()
            }
        }
    }

    fun toggleDesktopSite() {
        val tab = _state.value.activeTab ?: return
        val nextDesktop = !tab.desktopSite
        val nextZoom = if (nextDesktop) DEFAULT_DESKTOP_ZOOM else 100
        updateTab(tab.id) { it.copy(desktopSite = nextDesktop, zoomPercent = nextZoom) }
        webViews[tab.id]?.let { wv ->
            applyDesktopAndZoom(wv, nextDesktop, nextZoom, _state.value.forceDarkPages)
            wv.reload()
        }
    }

    fun setActiveZoom(percent: Int) {
        val tab = _state.value.activeTab ?: return
        val clamped = percent.coerceIn(50, 150)
        updateTab(tab.id) { it.copy(zoomPercent = clamped) }
        webViews[tab.id]?.let { wv ->
            applyZoomOnly(wv, clamped)
        }
    }

    fun stepZoom(direction: Int) {
        val tab = _state.value.activeTab ?: return
        val currentIdx = BROWSER_ZOOM_PRESETS.indexOfFirst { it >= tab.zoomPercent }
            .let { if (it < 0) BROWSER_ZOOM_PRESETS.lastIndex else it }
        val nextIdx = (currentIdx + direction).coerceIn(0, BROWSER_ZOOM_PRESETS.lastIndex)
        setActiveZoom(BROWSER_ZOOM_PRESETS[nextIdx])
    }

    fun toggleFocusMode() {
        _state.update { it.copy(focusMode = !it.focusMode) }
    }

    fun setFocusMode(enabled: Boolean) {
        _state.update { it.copy(focusMode = enabled) }
    }

    fun toggleBookmarksBar() {
        val next = !_state.value.showBookmarksBar
        prefs.edit().putBoolean(KEY_SHOW_BOOKMARKS, next).apply()
        _state.update { it.copy(showBookmarksBar = next) }
    }

    fun toggleForceDarkPages() {
        val next = !_state.value.forceDarkPages
        prefs.edit().putBoolean(KEY_FORCE_DARK, next).apply()
        _state.update { it.copy(forceDarkPages = next) }
        webViews.forEach { (id, wv) ->
            val tab = _state.value.tabs.firstOrNull { it.id == id }
            if (tab != null) {
                applyForceDark(wv, next, tab.url)
            }
        }
    }

    fun toggleBookmarkForActive() {
        val tab = _state.value.activeTab ?: return
        if (tab.isNewTabPage || tab.url.isBlank()) return
        val current = _state.value.bookmarks
        val exists = current.any { it.url == tab.url }
        val next = if (exists) {
            current.filterNot { it.url == tab.url }
        } else {
            current + BrowserBookmark(tab.title.ifBlank { tab.url }.take(28), tab.url)
        }
        saveBookmarks(next)
        _state.update {
            it.copy(
                bookmarks = next,
                toastMessage = if (exists) "Removed bookmark" else "Bookmarked ${tab.title.take(24)}"
            )
        }
    }

    fun removeBookmark(url: String) {
        val next = _state.value.bookmarks.filterNot { it.url == url }
        saveBookmarks(next)
        _state.update { it.copy(bookmarks = next) }
    }

    fun addSpeedDial(title: String, rawUrl: String) {
        val cleanUrl = normalizeUrl(rawUrl)
        val cleanTitle = title.trim().ifBlank { cleanUrl.removePrefix("https://").removePrefix("http://").substringBefore('/') }
        val next = (_state.value.speedDial.filterNot { it.url == cleanUrl } + BrowserBookmark(cleanTitle, cleanUrl)).take(12)
        prefs.edit().putString(KEY_SPEED_DIAL, encodeBookmarks(next)).apply()
        _state.update { it.copy(speedDial = next) }
    }

    fun removeSpeedDial(url: String) {
        val next = _state.value.speedDial.filterNot { it.url == url }
        prefs.edit().putString(KEY_SPEED_DIAL, encodeBookmarks(next)).apply()
        _state.update { it.copy(speedDial = next) }
    }

    fun setFindBarOpen(open: Boolean) {
        _state.update {
            it.copy(
                findBarOpen = open,
                findQuery = if (open) it.findQuery else "",
                findActiveMatch = 0,
                findTotalMatches = 0
            )
        }
        if (!open) {
            val tab = _state.value.activeTab ?: return
            webViews[tab.id]?.clearMatches()
        }
    }

    fun updateFindQuery(query: String) {
        _state.update { it.copy(findQuery = query) }
        val tab = _state.value.activeTab ?: return
        val wv = webViews[tab.id] ?: return
        if (query.isEmpty()) {
            wv.clearMatches()
            _state.update { it.copy(findActiveMatch = 0, findTotalMatches = 0) }
        } else {
            wv.findAllAsync(query)
        }
    }

    fun findNext(forward: Boolean) {
        val tab = _state.value.activeTab ?: return
        webViews[tab.id]?.findNext(forward)
    }

    fun exitFullscreenVideo() {
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        _state.update { it.copy(customFullscreenView = null) }
    }

    fun clearToast() {
        _state.update { it.copy(toastMessage = null) }
    }

    fun showToast(msg: String) {
        _state.update { it.copy(toastMessage = msg) }
    }

    fun clearBrowsingData() {
        prefs.edit().remove(KEY_HISTORY).apply()
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
            webViews.values.forEach { it.clearCache(true) }
        }
        _state.update { it.copy(history = emptyList(), toastMessage = "Browsing data cleared") }
    }

    fun destroyAllTabs() {
        exitFullscreenVideo()
        webViews.values.forEach { wv ->
            runCatching {
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.stopLoading()
                wv.destroy()
            }
        }
        webViews.clear()
        _state.update { it.copy(tabs = emptyList(), activeTabIndex = 0, findBarOpen = false) }
    }

    fun isLocalHostUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.startsWith("http://127.0.0.1") ||
            lower.startsWith("http://localhost") ||
            lower.startsWith("https://127.0.0.1") ||
            lower.startsWith("https://localhost")
    }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "https://duckduckgo.com"
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            return trimmed
        }
        if (trimmed.startsWith("localhost", true) || trimmed.startsWith("127.0.0.1")) {
            return "http://$trimmed"
        }
        return if (!trimmed.contains(' ') && trimmed.contains('.')) {
            "https://$trimmed"
        } else {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            "https://duckduckgo.com/?q=$encoded"
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(initialTab: BrowserTab): WebView {
        val tabId = initialTab.id
        return WebView(appContext).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(if (isDarkTheme()) WEBVIEW_DARK_BG else WEBVIEW_LIGHT_BG)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isNestedScrollingEnabled = true
            isFocusable = true
            isFocusableInTouchMode = true

            CookieManager.getInstance().setAcceptCookie(true)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                mediaPlaybackRequiresUserGesture = false
                setSupportMultipleWindows(true)
                javaScriptCanOpenWindowsAutomatically = false
                cacheMode = if (initialTab.isPrivate) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            }

            applyDesktopAndZoom(this, initialTab.desktopSite, initialTab.zoomPercent, _state.value.forceDarkPages)

            setFindListener { activeOrdinal, numberOfMatches, _ ->
                _state.update {
                    it.copy(
                        findActiveMatch = if (numberOfMatches > 0) activeOrdinal + 1 else 0,
                        findTotalMatches = numberOfMatches
                    )
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val reqUrl = request?.url?.toString() ?: return false
                    return !(reqUrl.startsWith("http://", true) || reqUrl.startsWith("https://", true))
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    updateTab(tabId) {
                        it.copy(
                            url = url ?: it.url,
                            isNewTabPage = false,
                            isLoading = true,
                            errorReason = null,
                            failedUrl = null,
                            favicon = favicon?.asImageBitmap() ?: it.favicon
                        )
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    val crashedUrl = view?.url
                        ?: _state.value.tabs.firstOrNull { it.id == tabId }?.url.orEmpty()
                    webViews.remove(tabId)?.let { crashed ->
                        runCatching {
                            (crashed.parent as? ViewGroup)?.removeView(crashed)
                            crashed.destroy()
                        }
                    }
                    updateTab(tabId) {
                        it.copy(
                            isLoading = false,
                            isRendererCrashed = true,
                            failedUrl = crashedUrl,
                            errorReason = "Tab renderer restarted — Tap Reload"
                        )
                    }
                    return true
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame != true) return
                    val offline = isNetworkOffline()
                    val code = error?.errorCode ?: 0
                    val desc = error?.description?.toString().orEmpty()
                    val reason = when {
                        offline && !isLocalHostUrl(request.url?.toString().orEmpty()) ->
                            "No internet connection (${getNetworkLabel()})"
                        code == ERROR_HOST_LOOKUP || desc.contains("ERR_NAME_NOT_RESOLVED", true) ->
                            "DNS failed (ERR_NAME_NOT_RESOLVED)"
                        code == ERROR_TIMEOUT || desc.contains("TIMED_OUT", true) ->
                            "Connection timed out"
                        code == ERROR_CONNECT ->
                            "Could not connect to host"
                        else -> desc.ifBlank { "Page failed to load (code $code)" }
                    }
                    val badUrl = request.url?.toString() ?: _state.value.tabs.firstOrNull { it.id == tabId }?.url.orEmpty()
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
                    if (url == null || url == "about:blank") return
                    val tab = _state.value.tabs.firstOrNull { it.id == tabId }
                    val pageTitle = view?.title?.takeIf { it.isNotBlank() }
                        ?: when {
                            url.contains(":6080") -> "Wine Desktop"
                            isLocalHostUrl(url) -> "code-server"
                            else -> url
                        }
                    updateTab(tabId) {
                        it.copy(
                            url = url,
                            title = pageTitle,
                            isLoading = false,
                            canGoBack = view?.canGoBack() ?: false,
                            canGoForward = view?.canGoForward() ?: false
                        )
                    }
                    if (view != null && tab != null) {
                        applyZoomOnly(view, tab.zoomPercent)
                        applyForceDark(view, _state.value.forceDarkPages, url)
                        if (!tab.isPrivate) {
                            recordHistory(pageTitle, url)
                        }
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
                    if (!title.isNullOrBlank() && title != "about:blank") {
                        updateTab(tabId) { it.copy(title = title) }
                    }
                }

                override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                    if (icon != null) {
                        updateTab(tabId) { it.copy(favicon = icon.asImageBitmap()) }
                    }
                }

                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?
                ): Boolean {
                    val newTab = openNewTab(url = "about:blank", title = "New Tab", isNewTabPage = false)
                    val newWv = getOrCreateWebView(newTab)
                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                    transport.webView = newWv
                    resultMsg.sendToTarget()
                    return true
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view == null) return
                    customViewCallback?.onCustomViewHidden()
                    customViewCallback = callback
                    _state.update { it.copy(customFullscreenView = view) }
                }

                override fun onHideCustomView() {
                    exitFullscreenVideo()
                }
            }

            setDownloadListener { dlUrl, _, contentDisposition, mimeType, _ ->
                startDownload(dlUrl, contentDisposition, mimeType)
            }
        }
    }

    private fun applyDesktopAndZoom(
        webView: WebView,
        desktopSite: Boolean,
        zoomPercent: Int,
        forceDark: Boolean
    ) {
        webView.settings.apply {
            userAgentString = if (desktopSite) DESKTOP_USER_AGENT else null
            useWideViewPort = desktopSite
            loadWithOverviewMode = desktopSite
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            textZoom = zoomPercent.coerceIn(50, 150)
        }
        // Always keep native 100% full-bleed viewport so 100vw x 100vh apps never shrink
        webView.setInitialScale(0)
        applyForceDark(webView, forceDark, webView.url.orEmpty())
    }

    private fun applyZoomOnly(webView: WebView, zoomPercent: Int) {
        val clamped = zoomPercent.coerceIn(50, 150)
        webView.settings.textZoom = clamped
        webView.setInitialScale(0)
        // Clear any leftover CSS zoom so html/body always remain 100% full-bleed
        val clearJs = "(function(){try{document.documentElement.style.zoom='';if(document.body)document.body.style.zoom='';}catch(e){}})();"
        runCatching { webView.evaluateJavascript(clearJs, null) }
    }

    private fun applyForceDark(webView: WebView, enabled: Boolean, url: String) {
        if (isLocalHostUrl(url)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                webView.settings.isAlgorithmicDarkeningAllowed = enabled
            }
        } else {
            val js = if (enabled) {
                "(function(){if(!document.getElementById('aerodesk-dark-css')){var s=document.createElement('style');s.id='aerodesk-dark-css';s.innerHTML='html{filter:invert(0.92) hue-rotate(180deg)!important;}img,video,canvas{filter:invert(1) hue-rotate(180deg)!important;}';document.head.appendChild(s);}})();"
            } else {
                "(function(){var s=document.getElementById('aerodesk-dark-css');if(s)s.remove();})();"
            }
            runCatching { webView.evaluateJavascript(js, null) }
        }
    }

    private fun startDownload(url: String, contentDisposition: String?, mimeType: String?) {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
            showToast("Only HTTP/HTTPS downloads supported")
            return
        }
        val guessed = URLUtil.guessFileName(url, contentDisposition, mimeType)
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "download_${System.currentTimeMillis()}.bin" }
        val usePhoneDownloads = phoneStorage.hasAllFilesAccess()
        val targetLabel = if (usePhoneDownloads) "D:\\Download" else "Workspace Downloads"
        val itemId = "dl-${System.currentTimeMillis()}"
        _state.update { s ->
            s.copy(
                downloads = (listOf(
                    BrowserDownloadItem(id = itemId, fileName = guessed, url = url, targetLabel = targetLabel)
                ) + s.downloads).take(20),
                toastMessage = "Downloading $guessed..."
            )
        }

        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = if (usePhoneDownloads) {
                        phoneStorage.resolveSafe("Download") ?: error("Download dir unavailable")
                    } else {
                        workspaceFs.ensureInitialized()
                        workspaceFs.resolveSafe("Downloads") ?: error("Downloads dir unavailable")
                    }
                    dir.mkdirs()
                    var dest = File(dir, guessed)
                    if (dest.exists()) {
                        val base = dest.nameWithoutExtension
                        val ext = dest.extension.let { if (it.isNotEmpty()) ".$it" else "" }
                        dest = File(dir, "${base}_${System.currentTimeMillis()}$ext")
                    }
                    val conn = openRedirected(url) ?: error("Could not connect")
                    try {
                        if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
                        val total = conn.contentLengthLong
                        var copied = 0L
                        val buf = ByteArray(16384)
                        conn.inputStream.use { input ->
                            FileOutputStream(dest).use { out ->
                                while (true) {
                                    val r = input.read(buf)
                                    if (r <= 0) break
                                    out.write(buf, 0, r)
                                    copied += r
                                }
                            }
                        }
                        Triple(dest.name, copied, total)
                    } finally {
                        conn.disconnect()
                    }
                }
            }
            res.onSuccess { (savedName, copied, total) ->
                onRefreshExplorer()
                _state.update { s ->
                    s.copy(
                        downloads = s.downloads.map { d ->
                            if (d.id == itemId) {
                                d.copy(
                                    fileName = savedName,
                                    bytesRead = copied,
                                    totalBytes = total,
                                    status = BrowserDownloadStatus.SAVED
                                )
                            } else d
                        },
                        toastMessage = "Saved $savedName to $targetLabel"
                    )
                }
            }.onFailure { err ->
                _state.update { s ->
                    s.copy(
                        downloads = s.downloads.map { d ->
                            if (d.id == itemId) {
                                d.copy(status = BrowserDownloadStatus.FAILED, error = err.message)
                            } else d
                        },
                        toastMessage = "Download failed: ${err.message}"
                    )
                }
            }
        }
    }

    private fun openRedirected(initialUrl: String): HttpURLConnection? {
        var current = initialUrl
        repeat(6) {
            val parsed = URL(current)
            val conn = (parsed.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 45_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", DESKTOP_USER_AGENT)
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) return null
                current = URL(parsed, loc).toString()
            } else {
                return conn
            }
        }
        return null
    }

    private fun updateTab(id: String, transform: (BrowserTab) -> BrowserTab) {
        _state.update { s ->
            val updated = s.tabs.map { if (it.id == id) transform(it) else it }
            s.copy(tabs = updated)
        }
    }

    private fun recordHistory(title: String, url: String) {
        if (url == "about:blank") return
        val next = (listOf(BrowserHistoryEntry(title.take(40), url, System.currentTimeMillis())) +
            _state.value.history.filterNot { it.url == url }).take(60)
        prefs.edit().putString(KEY_HISTORY, encodeHistory(next)).apply()
        _state.update { it.copy(history = next) }
    }

    private fun saveBookmarks(list: List<BrowserBookmark>) {
        prefs.edit().putString(KEY_BOOKMARKS, encodeBookmarks(list)).apply()
    }

    private fun encodeBookmarks(list: List<BrowserBookmark>): String {
        val arr = JSONArray()
        list.forEach { b -> arr.put(JSONObject().put("title", b.title).put("url", b.url)) }
        return arr.toString()
    }

    private fun decodeBookmarks(raw: String?): List<BrowserBookmark>? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val u = o.optString("url").trim()
                    if (u.isEmpty()) continue
                    add(BrowserBookmark(o.optString("title", u), u))
                }
            }
        }.getOrNull()
    }

    private fun encodeHistory(list: List<BrowserHistoryEntry>): String {
        val arr = JSONArray()
        list.forEach { h ->
            arr.put(JSONObject().put("title", h.title).put("url", h.url).put("ts", h.visitedAtMs))
        }
        return arr.toString()
    }

    private fun decodeHistory(raw: String?): List<BrowserHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val u = o.optString("url").trim()
                    if (u.isEmpty()) continue
                    add(BrowserHistoryEntry(o.optString("title", u), u, o.optLong("ts", 0L)))
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "aerodesk_browser"
        private const val KEY_BOOKMARKS = "bookmarks_json"
        private const val KEY_SPEED_DIAL = "speed_dial_json"
        private const val KEY_HISTORY = "history_json"
        private const val KEY_SHOW_BOOKMARKS = "show_bookmarks_bar"
        private const val KEY_FORCE_DARK = "force_dark_pages"
        private const val WEBVIEW_DARK_BG = 0xFF14151B.toInt()
        private const val WEBVIEW_LIGHT_BG = 0xFFF3F4F7.toInt()
    }
}
