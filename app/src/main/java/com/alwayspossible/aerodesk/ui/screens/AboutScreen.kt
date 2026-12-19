// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.BuildConfig
import com.alwayspossible.aerodesk.R
import com.alwayspossible.aerodesk.ui.components.GlassCard
import com.alwayspossible.aerodesk.ui.components.KeyValueRow
import com.alwayspossible.aerodesk.ui.components.StatusPill
import com.alwayspossible.aerodesk.ui.theme.AeroColors

private const val REPO_URL = "https://github.com/alwayspossible0-pixal/AeroDesk"

@Composable
fun AboutScreen() {
    val uriHandler = LocalUriHandler.current
    val channelBadge = BuildConfig.RELEASE_CHANNEL.uppercase().ifEmpty { "ALPHA" }
    val channelColor = when (channelBadge) {
        "STABLE" -> AeroColors.AccentGreen
        "RC" -> AeroColors.AccentCyan
        "BETA" -> AeroColors.AccentCyanSoft
        else -> AeroColors.AccentAmber
    }
    val signingState = if (BuildConfig.IS_SIGNED_RELEASE) "Signed Release" else "Debug Build"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_background),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize()
                    )
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_foreground),
                        contentDescription = "AeroDesk Launcher Icon",
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "AeroDesk",
                        color = AeroColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Powered by Always Possible",
                        color = AeroColors.AccentCyanSoft,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(text = channelBadge, color = channelColor)
                        StatusPill(
                            text = signingState,
                            color = if (BuildConfig.IS_SIGNED_RELEASE) {
                                AeroColors.AccentGreen
                            } else {
                                AeroColors.TextSecondary
                            }
                        )
                    }
                }
            }
        }

        GlassCard {
            Text(
                text = "Build Metadata",
                color = AeroColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            KeyValueRow("Version Name", BuildConfig.VERSION_NAME, monospaceValue = true)
            KeyValueRow("Version Code", BuildConfig.VERSION_CODE.toString(), monospaceValue = true)
            KeyValueRow("Release Channel", channelBadge, monospaceValue = true)
            KeyValueRow("Signing State", signingState)
            KeyValueRow("Package ID", BuildConfig.APPLICATION_ID, monospaceValue = true)
        }

        GlassCard {
            Text(
                text = "Licensing & Repository",
                color = AeroColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            KeyValueRow(
                "License",
                "GPL-3.0 Dual License (GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial)"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        runCatching { uriHandler.openUri(REPO_URL) }
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "GitHub Repository",
                    color = AeroColors.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(0.42f)
                )
                Text(
                    text = REPO_URL,
                    color = AeroColors.AccentCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(0.58f)
                )
            }
        }

        GlassCard {
            Text(
                text = "Third-Party Notices Summary",
                color = AeroColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "AeroDesk builds on AndroidX, Jetpack Compose, Material 3, and Kotlin Coroutines (Apache-2.0). " +
                    "Planned Milestone 2 downloadable runtime packs reference Mesa Turnip, Vortek, bcn_layer, Wine, DXVK, " +
                    "vkd3d-proton, and ARM64 Linux developer toolchains under their respective upstream open-source licenses " +
                    "(see THIRD_PARTY_NOTICES.md). Remote Windows (RDP/Moonlight) is deferred to v2.",
                color = AeroColors.TextSecondary,
                fontSize = 11.sp
            )
        }
    }
}
