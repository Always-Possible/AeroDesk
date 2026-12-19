// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.R
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily

private val SplashWhite = Color(0xFFFFFFFF)
private val SplashLavenderBand = Color(0xFFF3F0FF)
private val SplashViolet = Color(0xFF7C3AED)
private val SplashInk = Color(0xFF0F0F14)
private val SplashTrack = Color(0xFFE5E7EB)

/**
 * Clean Concept 3 AeroDesk boot/loading screen supporting both 16:9 landscape
 * and 9:16 portrait viewports with smooth scale/fade entry and slim progress bar.
 */
@Composable
fun AeroDeskSplashScreen(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val entryAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entryAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
        )
    }

    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0.08f, 1f),
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "splashProgress"
    )

    val logoScale = 0.90f + (0.10f * entryAnim.value)
    val logoAlpha = entryAnim.value

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SplashWhite)
    ) {
        val isLandscape = maxWidth > maxHeight

        // Ultra-subtle pale lavender-grey diagonal edge/corner bands keeping center pure white
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            if (isLandscape) {
                val leftBand = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w * 0.19f, 0f)
                    lineTo(w * 0.08f, h)
                    lineTo(0f, h)
                    close()
                }
                val rightBand = Path().apply {
                    moveTo(w, 0f)
                    lineTo(w * 0.92f, 0f)
                    lineTo(w * 0.81f, h)
                    lineTo(w, h)
                    close()
                }
                drawPath(path = leftBand, color = SplashLavenderBand)
                drawPath(path = rightBand, color = SplashLavenderBand)
            } else {
                val topLeftCorner = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w * 0.56f, 0f)
                    lineTo(0f, h * 0.24f)
                    close()
                }
                val bottomRightCorner = Path().apply {
                    moveTo(w, h)
                    lineTo(w * 0.44f, h)
                    lineTo(w, h * 0.76f)
                    close()
                }
                drawPath(path = topLeftCorner, color = SplashLavenderBand)
                drawPath(path = bottomRightCorner, color = SplashLavenderBand)
            }
        }

        // Center Hero Lockup (Concept 3 mark + AeroDesk wordmark only)
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .scale(logoScale)
                .alpha(logoAlpha),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_aerodesk_mark),
                contentDescription = "AeroDesk",
                modifier = Modifier.size(if (isLandscape) 84.dp else 98.dp)
            )
            Spacer(modifier = Modifier.height(if (isLandscape) 12.dp else 16.dp))
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = SplashViolet, fontWeight = FontWeight.Bold)) {
                        append("Aero")
                    }
                    withStyle(SpanStyle(color = SplashInk, fontWeight = FontWeight.Bold)) {
                        append("Desk")
                    }
                },
                fontFamily = AeroSansFamily,
                fontSize = if (isLandscape) 28.sp else 32.sp,
                letterSpacing = (-0.5).sp
            )
        }

        // Bottom Ultra-Slim Horizontal Progress Bar (4 dp)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (isLandscape) 30.dp else 56.dp)
                .fillMaxWidth(if (isLandscape) 0.34f else 0.58f)
                .widthIn(min = 180.dp, max = 260.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(SplashTrack)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedProgress)
                    .clip(RoundedCornerShape(999.dp))
                    .background(SplashViolet)
            )
        }
    }
}
