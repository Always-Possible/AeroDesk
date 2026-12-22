// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.state

import org.json.JSONArray
import org.json.JSONObject

enum class WebAppIconKind(val label: String) {
    GLOBE("Browser Globe"),
    CODE("Developer / Docs"),
    MEDIA("Video / Media"),
    MAIL("Mail / Chat"),
    WORK("Productivity")
}

data class WebAppShortcut(
    val id: String,
    val name: String,
    val url: String,
    val iconKind: WebAppIconKind = WebAppIconKind.GLOBE,
    val showOnDesktop: Boolean = true,
    val desktopMode: Boolean = true
)

object WebAppShortcutCodec {
    fun encode(list: List<WebAppShortcut>): String {
        val arr = JSONArray()
        for (item in list) {
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("url", item.url)
                    .put("iconKind", item.iconKind.name)
                    .put("showOnDesktop", item.showOnDesktop)
                    .put("desktopMode", item.desktopMode)
            )
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<WebAppShortcut> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim()
                    val url = obj.optString("url").trim()
                    if (id.isEmpty() || name.isEmpty() || url.isEmpty()) continue
                    val iconKind = runCatching {
                        WebAppIconKind.valueOf(obj.optString("iconKind", WebAppIconKind.GLOBE.name))
                    }.getOrDefault(WebAppIconKind.GLOBE)
                    add(
                        WebAppShortcut(
                            id = id,
                            name = name,
                            url = url,
                            iconKind = iconKind,
                            showOnDesktop = obj.optBoolean("showOnDesktop", true),
                            desktopMode = obj.optBoolean("desktopMode", true)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
