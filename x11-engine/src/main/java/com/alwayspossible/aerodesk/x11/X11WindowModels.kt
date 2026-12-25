// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.x11

import org.json.JSONObject
import java.io.File

/**
 * Mapped visible top-level Win32/X11 window geometry exported every 250 ms
 * by /opt/aerodesk/x11-window-watch.py into <rootfs>/tmp/aerodesk-x11-windows.json.
 */
data class X11WindowInfo(
    val id: String,
    val title: String,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val decorated: Boolean,
    val windowType: String
) {
    fun contains(px: Float, py: Float): Boolean {
        return px >= x && px <= (x + width) && py >= y && py <= (y + height)
    }
}

object X11WindowListParser {
    fun parseFile(file: File): List<X11WindowInfo> {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return emptyList()
        return runCatching { parseJson(file.readText()) }.getOrDefault(emptyList())
    }

    fun parseJson(jsonText: String): List<X11WindowInfo> {
        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("windows") ?: return emptyList()
        val out = ArrayList<X11WindowInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            val w = obj.optInt("width", 0)
            val h = obj.optInt("height", 0)
            if (id.isEmpty() || w <= 2 || h <= 2) continue
            out.add(
                X11WindowInfo(
                    id = id,
                    title = obj.optString("title", "Windows App"),
                    x = obj.optInt("x", 0),
                    y = obj.optInt("y", 0),
                    width = w,
                    height = h,
                    decorated = obj.optBoolean("decorated", true),
                    windowType = obj.optString("windowType", "NORMAL")
                )
            )
        }
        return out
    }
}
