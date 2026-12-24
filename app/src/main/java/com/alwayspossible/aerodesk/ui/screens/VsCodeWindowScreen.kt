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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.alwayspossible.aerodesk.backend.LinuxDevBackend
import com.alwayspossible.aerodesk.manifests.PackInstallState
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.state.AeroDeskUiState
import com.alwayspossible.aerodesk.ui.components.AeroButton
import com.alwayspossible.aerodesk.ui.components.AeroGlyphIcon
import com.alwayspossible.aerodesk.ui.components.DesktopGlyph
import com.alwayspossible.aerodesk.ui.theme.AeroMonoFamily
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily
import com.alwayspossible.aerodesk.workspace.StorageFormatter

private val VSCODE_BG = Color(0xFF1E1E1E)
private val VSCODE_CARD = Color(0xFF252526)
private val VSCODE_BORDER = Color(0xFF3C3C3C)
private val VSCODE_ACCENT = Color(0xFF007ACC)

/**
 * Dedicated chromeless floating window for Visual Studio Code (code-server).
 * Renders edge-to-edge with zero URL bar, zero tabs, and zero browser chrome.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VsCodeWindowScreen(
    state: AeroDeskUiState,
    controller: AeroDeskController
) {
    val packState = state.packStates[LinuxDevBackend.PACK_ID] ?: PackInstallState.NOT_INSTALLED
    val pack = state.packManifest?.packs?.firstOrNull { it.id == LinuxDevBackend.PACK_ID }
    val progress = state.packProgress[LinuxDevBackend.PACK_ID]
    val packMsg = state.packStatusMessages[LinuxDevBackend.PACK_ID]
    val card = state.backendCards.firstOrNull { it.backend.id == "linux-dev" }
    val isRunning = card?.running == true

    var autoStarted by remember { mutableStateOf(false) }
    var rendererCrashed by remember { mutableStateOf(false) }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(packState, isRunning) {
        if (packState == PackInstallState.INSTALLED && !isRunning && !autoStarted) {
            autoStarted = true
            controller.launchBackend("linux-dev")
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VSCODE_BG),
        contentAlignment = Alignment.Center
    ) {
        when {
            packState != PackInstallState.INSTALLED -> {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = VSCODE_CARD,
                    border = BorderStroke(1.dp, VSCODE_BORDER),
                    modifier = Modifier.widthIn(min = 280.dp, max = 420.dp).padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AeroGlyphIcon(DesktopGlyph.VS_CODE, size = 40.dp, accent = VSCODE_ACCENT)
                        Text(
                            text = "Visual Studio Code",
                            color = Color.White,
                            fontFamily = AeroSansFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Install the Linux Dev ARM64 runtime pack to launch Visual Studio Code directly inside AeroDesk.",
                            color = Color(0xFFBDBDBD),
                            fontFamily = AeroSansFamily,
                            fontSize = 11.sp
                        )
                        if (progress != null) {
                            val ratio = if (progress.totalBytes > 0L) {
                                (progress.bytesRead.toFloat() / progress.totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else 0.4f
                            Text(
                                text = "${progress.phase}: ${StorageFormatter.formatBytes(progress.bytesRead)}" +
                                    if (progress.totalBytes > 0L) " / ${StorageFormatter.formatBytes(progress.totalBytes)}" else "",
                                color = Color(0xFF7DD3FC),
                                fontSize = 10.sp
                            )
                            LinearProgressIndicator(
                                progress = { ratio },
                                color = VSCODE_ACCENT,
                                trackColor = VSCODE_BORDER,
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(2.dp))
                            )
                        } else if (pack != null) {
                            AeroButton(
                                text = "Install Linux Dev Pack (${pack.approxSizeMb} MiB)",
                                onClick = { controller.downloadAndVerifyPack(pack) }
                            )
                        }
                        if (!packMsg.isNullOrBlank()) {
                            Text(packMsg, color = Color(0xFF9CA3AF), fontSize = 10.sp)
                        }
                    }
                }
            }

            !isRunning -> {
                val latestLog = state.backendLogs.lastOrNull {
                    it.startsWith("[linux-dev]") || it.startsWith("[code-server]")
                }
                Column(
                    modifier = Modifier.widthIn(max = 420.dp).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AeroGlyphIcon(DesktopGlyph.VS_CODE, size = 40.dp, accent = VSCODE_ACCENT)
                    CircularProgressIndicator(
                        color = VSCODE_ACCENT,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Starting Visual Studio Code...",
                        color = Color.White,
                        fontFamily = AeroSansFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = latestLog ?: card?.lastLaunchMessage ?: "Preparing ARM64 workspace...",
                        color = Color(0xFF9CA3AF),
                        fontFamily = AeroMonoFamily,
                        fontSize = 10.sp
                    )
                    if (card?.lastLaunchMessage != null && !card.running) {
                        AeroButton(
                            text = "Retry Launch",
                            onClick = { controller.launchBackend("linux-dev") }
                        )
                    }
                }
            }

            rendererCrashed -> {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = VSCODE_CARD,
                    border = BorderStroke(1.dp, VSCODE_BORDER)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "VS Code renderer restarted",
                            color = Color.White,
                            fontFamily = AeroSansFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        AeroButton(
                            text = "Reload",
                            onClick = {
                                rendererCrashed = false
                                webViewGeneration += 1
                            }
                        )
                    }
                }
            }

            else -> {
                key(webViewGeneration) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setBackgroundColor(0xFF1E1E1E.toInt())
                                overScrollMode = android.view.View.OVER_SCROLL_NEVER
                                isFocusable = true
                                isFocusableInTouchMode = true
                                CookieManager.getInstance().setAcceptCookie(true)
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    databaseEnabled = true
                                    useWideViewPort = false
                                    loadWithOverviewMode = false
                                    textZoom = 100
                                    setSupportZoom(true)
                                    builtInZoomControls = true
                                    displayZoomControls = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                }
                                setInitialScale(0)
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val u = request?.url?.toString() ?: return false
                                        return !(u.startsWith("http://", true) || u.startsWith("https://", true))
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
                                loadUrl(LinuxDevBackend.CODE_SERVER_WORKSPACE_URL)
                                webViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
