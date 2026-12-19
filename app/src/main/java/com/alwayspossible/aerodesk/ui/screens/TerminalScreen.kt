// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.state.AeroDeskUiState
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette

@Composable
fun TerminalScreen(
    state: AeroDeskUiState,
    controller: AeroDeskController
) {
    val palette = LocalAeroPalette.current
    var commandInput by remember { mutableStateOf("") }
    var historyCursor by remember { mutableIntStateOf(-1) }
    val scrollState = rememberScrollState()

    LaunchedEffect(state.terminalLines.size) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0C0C0E))
    ) {
        // Quick Commands Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF16161A))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("help", "sysinfo", "ls", "ps", "rootcheck", "fixlimits", "packs", "clear").forEach { quick ->
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xFF232329),
                    border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                    modifier = Modifier.clickable { controller.executeTerminalCommand(quick) }
                ) {
                    Text(
                        text = quick,
                        color = Color(0xFFE2E8F0),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = Color(0x26FFFFFF))

        // Output Buffer
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            state.terminalLines.forEach { line ->
                Text(
                    text = line,
                    color = if (line.startsWith("C:\\")) Color(0xFF38BDF8) else Color(0xFFE2E8F0),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 16.sp
                )
            }
        }

        HorizontalDivider(color = Color(0x26FFFFFF))

        // Input Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF121216))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "C:\\${state.terminalCwdRel.replace('/', '\\')}>",
                color = Color(0xFF34D399),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )

            BasicTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                singleLine = true,
                cursorBrush = SolidColor(palette.accent),
                textStyle = TextStyle(
                    color = Color.White,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        controller.executeTerminalCommand(commandInput)
                        commandInput = ""
                        historyCursor = -1
                    }
                ),
                decorationBox = { inner ->
                    if (commandInput.isEmpty()) {
                        Text(
                            text = "Type a command (e.g. help, sysinfo)...",
                            color = Color(0xFF64748B),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    inner()
                },
                modifier = Modifier.weight(1f)
            )

            if (state.terminalCommandHistory.isNotEmpty()) {
                Text(
                    text = "↑",
                    color = Color(0xFF94A3B8),
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clickable {
                            val hist = state.terminalCommandHistory
                            val nextIdx = if (historyCursor < 0) hist.lastIndex else (historyCursor - 1).coerceAtLeast(0)
                            historyCursor = nextIdx
                            commandInput = hist[nextIdx]
                        }
                        .padding(horizontal = 4.dp)
                )
            }

            Button(
                onClick = {
                    controller.executeTerminalCommand(commandInput)
                    commandInput = ""
                    historyCursor = -1
                }
            ) {
                Text("Run", fontSize = 11.sp)
            }
        }
    }
}
