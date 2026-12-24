// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.alwayspossible.aerodesk.hostbridge.vd.VdEncoderKind
import com.alwayspossible.aerodesk.hostbridge.vd.VirtualDisplaySession
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.ui.components.AeroOutlinedButton
import com.alwayspossible.aerodesk.ui.components.FluentMenuDivider
import com.alwayspossible.aerodesk.ui.components.FluentMenuPanel
import com.alwayspossible.aerodesk.ui.components.FluentMenuRow
import com.alwayspossible.aerodesk.ui.components.StatusPill
import com.alwayspossible.aerodesk.ui.theme.AeroMonoFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette

@Composable
fun EmbeddedAppScreen(
    session: VirtualDisplaySession?,
    controller: AeroDeskController
) {
    val palette = LocalAeroPalette.current
    if (session == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Embedded VirtualDisplay session ended.", color = palette.textSecondary, fontSize = 12.sp)
        }
        return
    }

    val sessionState by session.state.collectAsState()
    val fpsLabel = if (sessionState.paused) "Paused" else "${sessionState.currentFps} fps"
    var tipMenuOpen by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.sidebarBg)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                StatusPill(text = sessionState.encoderKind.label)
                Text(
                    text = "Display #${sessionState.displayId} · $fpsLabel · ${sessionState.socketName}",
                    color = palette.textSecondary,
                    fontSize = 10.sp,
                    fontFamily = AeroMonoFamily
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AeroOutlinedButton(
                    text = "Menu",
                    onClick = { tipMenuOpen = !tipMenuOpen }
                )
                AeroOutlinedButton(
                    text = "Pop Out",
                    onClick = { controller.launchAndroidAppDirect(sessionState.packageName) }
                )
            }
        }

        HorizontalDivider(color = palette.border)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black)
                .pointerInput(sessionState.displayId) {
                    detectTapGestures { offset ->
                        val normX = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val normY = (offset.y / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        controller.injectEmbeddedTap(sessionState.displayId, normX, normY)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (tipMenuOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(20f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { tipMenuOpen = false }
                ) {
                    FluentMenuPanel(
                        width = 230.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 6.dp)
                    ) {
                        FluentMenuRow("Tip: Enable 'Desktop site' in app ⋮") { tipMenuOpen = false }
                        FluentMenuDivider()
                        FluentMenuRow("Pop Out (Fullscreen / Freeform)") {
                            tipMenuOpen = false
                            controller.launchAndroidAppDirect(sessionState.packageName)
                        }
                    }
                }
            }
            if (sessionState.encoderKind == VdEncoderKind.JPEG_STREAM) {
                val bmp = sessionState.jpegFrame
                if (bmp != null) {
                    val imgBmp = remember(bmp) { bmp.asImageBitmap() }
                    Image(
                        bitmap = imgBmp,
                        contentDescription = sessionState.appLabel,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    EmbeddedStatusPlaceholder(sessionState.statusDetail)
                }
            } else {
                var attachedSurface: Surface? = remember { null }
                DisposableEffect(session.sessionId) {
                    onDispose {
                        session.attachSurface(null)
                        runCatching { attachedSurface?.release() }
                        attachedSurface = null
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(
                                    surfaceTexture: SurfaceTexture,
                                    width: Int,
                                    height: Int
                                ) {
                                    val s = Surface(surfaceTexture)
                                    attachedSurface = s
                                    session.attachSurface(s)
                                }

                                override fun onSurfaceTextureSizeChanged(
                                    surfaceTexture: SurfaceTexture,
                                    width: Int,
                                    height: Int
                                ) = Unit

                                override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                                    session.attachSurface(null)
                                    runCatching { attachedSurface?.release() }
                                    attachedSurface = null
                                    return true
                                }

                                override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (sessionState.statusDetail.isNotBlank() && sessionState.jpegFrame == null &&
                sessionState.encoderKind == VdEncoderKind.JPEG_STREAM
            ) {
                EmbeddedStatusPlaceholder(sessionState.statusDetail)
            }
        }
    }
}

@Composable
private fun EmbeddedStatusPlaceholder(detail: String) {
    val palette = LocalAeroPalette.current
    Column(
        modifier = Modifier.padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = detail,
            color = palette.textSecondary,
            fontSize = 11.sp
        )
    }
}
