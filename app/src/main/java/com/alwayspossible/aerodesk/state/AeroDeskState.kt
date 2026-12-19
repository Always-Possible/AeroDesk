// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.state

import android.content.Context
import com.alwayspossible.aerodesk.backend.AvfVmBackend
import com.alwayspossible.aerodesk.backend.BackendPrepareResult
import com.alwayspossible.aerodesk.backend.LinuxDevBackend
import com.alwayspossible.aerodesk.backend.RuntimeBackend
import com.alwayspossible.aerodesk.backend.WineBackend
import com.alwayspossible.aerodesk.core.profiler.CapabilityProfiler
import com.alwayspossible.aerodesk.core.profiler.DeviceProfile
import com.alwayspossible.aerodesk.hostbridge.HostBridgeClient
import com.alwayspossible.aerodesk.hostbridge.HostBridgeDaemon
import com.alwayspossible.aerodesk.hostbridge.TelemetryCollector
import com.alwayspossible.aerodesk.hostbridge.TelemetrySnapshot
import com.alwayspossible.aerodesk.manifests.PackManager
import com.alwayspossible.aerodesk.manifests.PackManifest
import com.alwayspossible.aerodesk.privilege.PrivilegeManager
import com.alwayspossible.aerodesk.privilege.PrivilegeSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

enum class WindowKind(val defaultTitle: String) {
    PROFILER("Device Profiler"),
    EXPLORER("File Explorer (Z:\\)"),
    BACKENDS("Runtime Backends & Packs"),
    SETTINGS("Settings & Host Bridge"),
    ABOUT("About AeroDesk")
}

data class DesktopWindow(
    val id: String,
    val kind: WindowKind,
    val title: String,
    val xDp: Float,
    val yDp: Float,
    val widthDp: Float,
    val heightDp: Float,
    val minimized: Boolean = false,
    val maximized: Boolean = false,
    val zIndex: Int = 1
)

data class ExplorerEntry(
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long
)

data class BackendCardState(
    val backend: RuntimeBackend,
    val supported: Boolean,
    val prepareResult: BackendPrepareResult? = null,
    val lastLaunchMessage: String? = null
)

data class AeroDeskUiState(
    val isProfiling: Boolean = true,
    val profile: DeviceProfile? = null,
    val privilegeSnapshot: PrivilegeSnapshot? = null,
    val forceUnrootedTestMode: Boolean = false,
    val telemetry: TelemetrySnapshot? = null,
    val hostBridgeRunning: Boolean = false,
    val hostBridgeSocketPath: String = "",
    val hostBridgeTokenPreview: String = "",
    val hostBridgeShellExecEnabled: Boolean = false,
    val hostBridgeLog: List<String> = emptyList(),
    val phantomProcessGuide: String = "",
    val backendCards: List<BackendCardState> = emptyList(),
    val packManifest: PackManifest? = null,
    val manifestError: String? = null,
    val explorerCurrentRelativePath: String = "",
    val explorerEntries: List<ExplorerEntry> = emptyList(),
    val explorerError: String? = null,
    val windows: List<DesktopWindow> = listOf(
        DesktopWindow(
            id = "win-profiler",
            kind = WindowKind.PROFILER,
            title = WindowKind.PROFILER.defaultTitle,
            xDp = 16f,
            yDp = 16f,
            widthDp = 360f,
            heightDp = 480f,
            maximized = false,
            zIndex = 1
        )
    ),
    val startMenuOpen: Boolean = false,
    val trayExpanded: Boolean = false
)

class AeroDeskController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val profiler = CapabilityProfiler(appContext)
    private val privilegeManager = PrivilegeManager(appContext)
    private val hostBridgeDaemon = HostBridgeDaemon(appContext)
    private val hostBridgeClient = HostBridgeClient(
        socketFile = hostBridgeDaemon.socketFile,
        sessionTokenHex = hostBridgeDaemon.sessionTokenHex
    )
    private val packManager = PackManager()
    private val backends: List<RuntimeBackend> = listOf(
        WineBackend(),
        LinuxDevBackend(),
        AvfVmBackend()
    )

    private val _uiState = MutableStateFlow(AeroDeskUiState())
    val uiState: StateFlow<AeroDeskUiState> = _uiState.asStateFlow()

    private var telemetryJob: Job? = null
    private var nextZIndex = 2

    fun initialize() {
        startHostBridge()
        loadRuntimeManifest()
        refreshProfile()
        startTelemetryPolling()
    }

    fun shutdown() {
        telemetryJob?.cancel()
        hostBridgeDaemon.stop()
    }

    private fun startHostBridge() {
        val result = hostBridgeDaemon.start()
        val token = hostBridgeDaemon.sessionTokenHex
        val masked = if (token.length >= 12) {
            "${token.take(6)}••••${token.takeLast(6)} (256-bit)"
        } else {
            "Session token active"
        }

        _uiState.update { state ->
            state.copy(
                hostBridgeRunning = result.isSuccess && hostBridgeDaemon.isRunning(),
                hostBridgeSocketPath = hostBridgeDaemon.socketFile.absolutePath,
                hostBridgeTokenPreview = masked,
                hostBridgeLog = state.hostBridgeLog + if (result.isSuccess) {
                    "Daemon listening on ${hostBridgeDaemon.socketFile.absolutePath}"
                } else {
                    "Daemon start error: ${result.exceptionOrNull()?.message}"
                }
            )
        }

        scope.launch {
            val guideRes = hostBridgeClient.call("process.fix_limits")
            guideRes.onSuccess { json ->
                val guide = json.optJSONObject("result")?.optString("guideText").orEmpty()
                if (guide.isNotEmpty()) {
                    _uiState.update { it.copy(phantomProcessGuide = guide) }
                }
            }
            refreshExplorer("")
        }
    }

    private fun startTelemetryPolling() {
        telemetryJob?.cancel()
        telemetryJob = scope.launch {
            while (isActive) {
                val snapshot = runCatching {
                    TelemetryCollector.collect(appContext)
                }.getOrNull()
                if (snapshot != null) {
                    _uiState.update { it.copy(telemetry = snapshot) }
                }
                delay(4_000L)
            }
        }
    }

    private fun loadRuntimeManifest() {
        scope.launch(Dispatchers.IO) {
            runCatching {
                appContext.assets.open("packs.json").bufferedReader().use { it.readText() }
            }.mapCatching { raw ->
                packManager.parseManifest(raw)
            }.onSuccess { manifest ->
                _uiState.update { it.copy(packManifest = manifest, manifestError = null) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(manifestError = err.message ?: "Failed to load packs.json")
                }
            }
        }
    }

    fun refreshProfile() {
        val forceUnrooted = _uiState.value.forceUnrootedTestMode
        _uiState.update { it.copy(isProfiling = true) }

        scope.launch {
            val snapshot = privilegeManager.evaluate(forceUnrootedTestMode = forceUnrooted)
            hostBridgeDaemon.updatePrivilegeProvider(snapshot.activeProvider)

            val profile = profiler.profile(
                rootGrantVerified = snapshot.rootStatus.granted,
                shizukuAvailable = snapshot.shizukuStatus.granted,
                forceUnrootedTestMode = forceUnrooted
            )

            val cards = backends.map { backend ->
                val supported = backend.supports(profile)
                val prepared = runCatching { backend.prepare(profile) }.getOrNull()
                BackendCardState(
                    backend = backend,
                    supported = supported,
                    prepareResult = prepared
                )
            }

            _uiState.update {
                it.copy(
                    isProfiling = false,
                    profile = profile,
                    privilegeSnapshot = snapshot,
                    backendCards = cards
                )
            }
        }
    }

    fun setForceUnrootedTestMode(enabled: Boolean) {
        _uiState.update { it.copy(forceUnrootedTestMode = enabled) }
        refreshProfile()
    }

    fun setHostBridgeShellExecEnabled(enabled: Boolean) {
        hostBridgeDaemon.setShellExecEnabled(enabled)
        _uiState.update { state ->
            state.copy(
                hostBridgeShellExecEnabled = enabled,
                hostBridgeLog = (state.hostBridgeLog + "shell.exec ${if (enabled) "ENABLED by user" else "DISABLED"}").takeLast(20)
            )
        }
    }

    fun runHostBridgeRpcTest(method: String, params: JSONObject = JSONObject()) {
        scope.launch {
            val result = hostBridgeClient.call(method, params)
            val entry = result.fold(
                onSuccess = { json -> "$method -> $json" },
                onFailure = { err -> "$method FAILED: ${err.message}" }
            )
            _uiState.update { state ->
                state.copy(hostBridgeLog = (state.hostBridgeLog + entry).takeLast(20))
            }
        }
    }

    fun prepareBackend(backendId: String) {
        val profile = _uiState.value.profile ?: return
        scope.launch {
            val updated = _uiState.value.backendCards.map { card ->
                if (card.backend.id == backendId) {
                    card.copy(prepareResult = card.backend.prepare(profile))
                } else {
                    card
                }
            }
            _uiState.update { it.copy(backendCards = updated) }
        }
    }

    fun launchBackendStub(backendId: String) {
        val profile = _uiState.value.profile ?: return
        scope.launch {
            val updated = _uiState.value.backendCards.map { card ->
                if (card.backend.id == backendId) {
                    val launchResult = card.backend.launch(profile)
                    card.copy(lastLaunchMessage = launchResult.message)
                } else {
                    card
                }
            }
            _uiState.update { it.copy(backendCards = updated) }
        }
    }

    fun refreshExplorer(relativePath: String) {
        scope.launch {
            val response = hostBridgeClient.call(
                method = "storage.list",
                params = JSONObject().put("path", relativePath)
            )
            response.onSuccess { json ->
                val errObj = json.optJSONObject("error")
                if (errObj != null) {
                    _uiState.update {
                        it.copy(explorerError = errObj.optString("message", "Storage error"))
                    }
                    return@onSuccess
                }
                val resultObj = json.optJSONObject("result")
                val arr = resultObj?.optJSONArray("entries")
                val parsed = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            add(
                                ExplorerEntry(
                                    name = item.optString("name"),
                                    isDirectory = item.optBoolean("isDirectory"),
                                    sizeBytes = item.optLong("sizeBytes", 0L)
                                )
                            )
                        }
                    }
                }
                _uiState.update {
                    it.copy(
                        explorerCurrentRelativePath = relativePath,
                        explorerEntries = parsed,
                        explorerError = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(explorerError = err.message ?: "Host Bridge unavailable")
                }
            }
        }
    }

    fun openWindow(kind: WindowKind) {
        _uiState.update { state ->
            val existing = state.windows.firstOrNull { it.kind == kind }
            val z = nextZIndex++
            if (existing != null) {
                state.copy(
                    windows = state.windows.map {
                        if (it.id == existing.id) it.copy(minimized = false, zIndex = z) else it
                    },
                    startMenuOpen = false,
                    trayExpanded = false
                )
            } else {
                val offset = (state.windows.size % 4) * 24f
                val created = DesktopWindow(
                    id = "win-${kind.name.lowercase()}",
                    kind = kind,
                    title = kind.defaultTitle,
                    xDp = 16f + offset,
                    yDp = 16f + offset,
                    widthDp = 350f,
                    heightDp = 460f,
                    zIndex = z
                )
                state.copy(
                    windows = state.windows + created,
                    startMenuOpen = false,
                    trayExpanded = false
                )
            }
        }
    }

    fun focusWindow(id: String) {
        val z = nextZIndex++
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map {
                    if (it.id == id) it.copy(minimized = false, zIndex = z) else it
                },
                startMenuOpen = false,
                trayExpanded = false
            )
        }
    }

    fun closeWindow(id: String) {
        _uiState.update { state ->
            state.copy(windows = state.windows.filterNot { it.id == id })
        }
    }

    fun toggleMinimize(id: String) {
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map {
                    if (it.id == id) it.copy(minimized = !it.minimized) else it
                }
            )
        }
    }

    fun toggleMaximize(id: String) {
        val z = nextZIndex++
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map {
                    if (it.id == id) {
                        it.copy(maximized = !it.maximized, minimized = false, zIndex = z)
                    } else {
                        it
                    }
                }
            )
        }
    }

    fun moveWindow(id: String, deltaXDp: Float, deltaYDp: Float, maxWidthDp: Float, maxHeightDp: Float) {
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map { win ->
                    if (win.id == id && !win.maximized) {
                        val maxX = (maxWidthDp - 120f).coerceAtLeast(0f)
                        val maxY = (maxHeightDp - 80f).coerceAtLeast(0f)
                        win.copy(
                            xDp = (win.xDp + deltaXDp).coerceIn(0f, maxX),
                            yDp = (win.yDp + deltaYDp).coerceIn(0f, maxY)
                        )
                    } else {
                        win
                    }
                }
            )
        }
    }

    fun resizeWindow(id: String, deltaWDp: Float, deltaHDp: Float, maxWidthDp: Float, maxHeightDp: Float) {
        _uiState.update { state ->
            state.copy(
                windows = state.windows.map { win ->
                    if (win.id == id && !win.maximized) {
                        val maxW = (maxWidthDp - win.xDp).coerceAtLeast(260f)
                        val maxH = (maxHeightDp - win.yDp).coerceAtLeast(220f)
                        win.copy(
                            widthDp = (win.widthDp + deltaWDp).coerceIn(260f, maxW),
                            heightDp = (win.heightDp + deltaHDp).coerceIn(220f, maxH)
                        )
                    } else {
                        win
                    }
                }
            )
        }
    }

    fun toggleStartMenu() {
        _uiState.update {
            it.copy(startMenuOpen = !it.startMenuOpen, trayExpanded = false)
        }
    }

    fun toggleTrayExpanded() {
        _uiState.update {
            it.copy(trayExpanded = !it.trayExpanded, startMenuOpen = false)
        }
    }

    fun dismissOverlays() {
        _uiState.update {
            it.copy(startMenuOpen = false, trayExpanded = false)
        }
    }
}
