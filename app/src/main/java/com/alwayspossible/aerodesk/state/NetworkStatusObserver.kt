// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.state

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

enum class NetworkTransport(val label: String) {
    WIFI("Wi-Fi"),
    CELLULAR("Mobile Data"),
    ETHERNET("Ethernet"),
    OFFLINE("Offline")
}

data class NetworkStatus(
    val transport: NetworkTransport = NetworkTransport.OFFLINE,
    val label: String = "Offline",
    val validated: Boolean = false,
    val metered: Boolean = false,
    val interfaceAddresses: List<String> = emptyList(),
    val dnsServers: List<String> = emptyList()
)

class NetworkStatusObserver(
    context: Context,
    private val onChanged: (NetworkStatus) -> Unit
) {
    private val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = emitCurrent()
        override fun onLost(network: Network) = emitCurrent()
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = emitCurrent()
    }

    fun start() {
        emitCurrent()
        val manager = cm ?: return
        if (!registered) {
            runCatching {
                manager.registerDefaultNetworkCallback(callback)
                registered = true
            }
        }
    }

    fun stop() {
        val manager = cm ?: return
        if (registered) {
            runCatching { manager.unregisterNetworkCallback(callback) }
            registered = false
        }
    }

    fun snapshot(): NetworkStatus {
        val manager = cm ?: return NetworkStatus()
        val active = runCatching { manager.activeNetwork }.getOrNull() ?: return NetworkStatus()
        val caps = runCatching { manager.getNetworkCapabilities(active) }.getOrNull() ?: return NetworkStatus()
        val linkProps = runCatching { manager.getLinkProperties(active) }.getOrNull()

        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> NetworkTransport.WIFI
            else -> NetworkTransport.OFFLINE
        }
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)

        val addrs = linkProps?.linkAddresses
            ?.mapNotNull { it.address?.hostAddress?.substringBefore('%') }
            ?.take(3)
            .orEmpty()
        val dns = linkProps?.dnsServers
            ?.mapNotNull { it.hostAddress?.substringBefore('%') }
            ?.take(3)
            .orEmpty()

        val label = when (transport) {
            NetworkTransport.WIFI -> if (validated) "Wi-Fi (Connected)" else "Wi-Fi (Limited)"
            NetworkTransport.CELLULAR -> if (validated) "Mobile Data (5G/LTE)" else "Mobile Data"
            NetworkTransport.ETHERNET -> "Ethernet (Connected)"
            NetworkTransport.OFFLINE -> "Offline"
        }

        return NetworkStatus(
            transport = transport,
            label = label,
            validated = validated,
            metered = metered,
            interfaceAddresses = addrs,
            dnsServers = dns
        )
    }

    fun emitCurrent() {
        onChanged(snapshot())
    }
}
