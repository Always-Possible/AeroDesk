// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk

import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.state.DisplayOrientationMode
import com.alwayspossible.aerodesk.state.StatusbarMode
import com.alwayspossible.aerodesk.ui.AeroDeskShell
import com.alwayspossible.aerodesk.ui.theme.AeroDeskTheme

class MainActivity : ComponentActivity() {

    private lateinit var controller: AeroDeskController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        controller = AeroDeskController(
            context = applicationContext,
            onRequestExit = { finish() }
        )
        controller.initialize()
        configureImmersiveWindow()

        setContent {
            val state by controller.uiState.collectAsState()
            val p = state.personalization

            LaunchedEffect(p.displayOrientation, p.rotationLock) {
                requestedOrientation = when {
                    p.displayOrientation == DisplayOrientationMode.LANDSCAPE ->
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    p.displayOrientation == DisplayOrientationMode.PORTRAIT ->
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    p.rotationLock -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
                    else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }

            LaunchedEffect(p.statusbarMode) {
                applySystemBars(p.statusbarMode)
            }

            AeroDeskTheme(personalization = p) {
                AeroDeskShell(
                    controller = controller,
                    onMinimizeToBackground = { moveTaskToBack(true) }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::controller.isInitialized) {
            controller.refreshPhoneStorageStatus()
            controller.refreshAndroidApps()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ::controller.isInitialized) {
            val mode = if (::controller.isInitialized) {
            controller.uiState.value.personalization.statusbarMode
        } else {
            StatusbarMode.HIDDEN
        }
        applySystemBars(mode)
        }
    }

    override fun onDestroy() {
        if (::controller.isInitialized) {
            controller.shutdown()
        }
        super.onDestroy()
    }

    private fun configureImmersiveWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val mode = if (::controller.isInitialized) {
            controller.uiState.value.personalization.statusbarMode
        } else {
            StatusbarMode.HIDDEN
        }
        applySystemBars(mode)
    }

    private fun applySystemBars(mode: StatusbarMode) {
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        when (mode) {
            StatusbarMode.HIDDEN -> insetsController.hide(WindowInsetsCompat.Type.systemBars())
            StatusbarMode.SHOW_ON_TAP -> {
                insetsController.show(WindowInsetsCompat.Type.statusBars())
                insetsController.hide(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }
}
