// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.alwayspossible.aerodesk.state.WebAppIconKind
import com.alwayspossible.aerodesk.state.WebAppShortcut
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette

@Composable
fun WebAppInstallerDialog(
    onDismiss: () -> Unit,
    onInstall: (WebAppShortcut, Boolean) -> Unit
) {
    val palette = LocalAeroPalette.current
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://") }
    var iconKind by remember { mutableStateOf(WebAppIconKind.GLOBE) }
    var createShortcut by remember { mutableStateOf(true) }
    var desktopMode by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.widthIn(min = 300.dp, max = 420.dp),
            shape = RoundedCornerShape(8.dp),
            color = palette.flyoutBg,
            border = BorderStroke(1.dp, palette.border)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Install Web App",
                    color = palette.textPrimary,
                    fontFamily = AeroSansFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Pin any website as a standalone resizable desktop window without browser chrome.",
                    color = palette.textSecondary,
                    fontFamily = AeroSansFamily,
                    fontSize = 11.sp
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "App Name",
                        color = palette.textSecondary,
                        fontFamily = AeroSansFamily,
                        fontSize = 11.sp
                    )
                    BasicTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            errorMsg = null
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = palette.textPrimary,
                            fontFamily = AeroSansFamily,
                            fontSize = 12.sp
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.cardBg, RoundedCornerShape(5.dp))
                            .border(1.dp, palette.border, RoundedCornerShape(5.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        decorationBox = { inner ->
                            if (name.isEmpty()) {
                                Text(
                                    text = "e.g. GitHub, YouTube, Docs",
                                    color = palette.textSecondary,
                                    fontFamily = AeroSansFamily,
                                    fontSize = 12.sp
                                )
                            }
                            inner()
                        }
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "URL",
                        color = palette.textSecondary,
                        fontFamily = AeroSansFamily,
                        fontSize = 11.sp
                    )
                    BasicTextField(
                        value = url,
                        onValueChange = {
                            url = it
                            errorMsg = null
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = palette.textPrimary,
                            fontFamily = AeroSansFamily,
                            fontSize = 12.sp
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.cardBg, RoundedCornerShape(5.dp))
                            .border(1.dp, palette.border, RoundedCornerShape(5.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Icon Style",
                        color = palette.textSecondary,
                        fontFamily = AeroSansFamily,
                        fontSize = 11.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WebAppIconKind.entries.forEach { kind ->
                            val selected = iconKind == kind
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (selected) palette.accent.copy(alpha = 0.22f) else palette.cardBg)
                                    .border(
                                        1.dp,
                                        if (selected) palette.accent else palette.border,
                                        RoundedCornerShape(5.dp)
                                    )
                                    .clickable { iconKind = kind }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = kind.name.lowercase().replaceFirstChar { it.uppercase() },
                                    color = if (selected) palette.accent else palette.textPrimary,
                                    fontFamily = AeroSansFamily,
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { createShortcut = !createShortcut },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = createShortcut, onCheckedChange = { createShortcut = it })
                    Text(
                        text = "Create desktop shortcut",
                        color = palette.textPrimary,
                        fontFamily = AeroSansFamily,
                        fontSize = 12.sp
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { desktopMode = !desktopMode },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = desktopMode, onCheckedChange = { desktopMode = it })
                    Text(
                        text = "Request Desktop Site (Windows NT 10.0)",
                        color = palette.textPrimary,
                        fontFamily = AeroSansFamily,
                        fontSize = 12.sp
                    )
                }

                errorMsg?.let { msg ->
                    Text(
                        text = msg,
                        color = palette.red,
                        fontFamily = AeroSansFamily,
                        fontSize = 11.sp
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    AeroOutlinedButton(text = "Cancel", onClick = onDismiss)
                    AeroButton(
                        text = "Install & Open",
                        onClick = {
                            val cleanName = name.trim()
                            var cleanUrl = url.trim()
                            if (cleanName.isEmpty()) {
                                errorMsg = "Enter an app name."
                                return@AeroButton
                            }
                            if (!cleanUrl.startsWith("http://", true) &&
                                !cleanUrl.startsWith("https://", true)
                            ) {
                                cleanUrl = "https://$cleanUrl"
                            }
                            if (cleanUrl == "https://" || !cleanUrl.contains('.')) {
                                errorMsg = "Enter a valid website URL (e.g. https://github.com)."
                                return@AeroButton
                            }
                            val shortcut = WebAppShortcut(
                                id = "webapp-${System.currentTimeMillis()}",
                                name = cleanName,
                                url = cleanUrl,
                                iconKind = iconKind,
                                showOnDesktop = createShortcut,
                                desktopMode = desktopMode
                            )
                            onInstall(shortcut, true)
                        }
                    )
                }
            }
        }
    }
}
