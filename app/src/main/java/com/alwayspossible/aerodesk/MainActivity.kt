// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.ui.AeroDeskShell
import com.alwayspossible.aerodesk.ui.theme.AeroDeskTheme

class MainActivity : ComponentActivity() {

    private lateinit var controller: AeroDeskController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        controller = AeroDeskController(applicationContext)
        controller.initialize()

        setContent {
            AeroDeskTheme {
                AeroDeskShell(controller = controller)
            }
        }
    }

    override fun onDestroy() {
        if (::controller.isInitialized) {
            controller.shutdown()
        }
        super.onDestroy()
    }
}
