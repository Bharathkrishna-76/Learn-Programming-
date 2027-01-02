package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

enum class NetworkQuality {
    ONLINE,
    LOW,
    OFFLINE,
}

class NetworkMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val connectivityManager = appContext.getSystemService(ConnectivityManager::class.java)

    fun currentQuality(): NetworkQuality {
        val cm = connectivityManager ?: return NetworkQuality.OFFLINE
        val network = cm.activeNetwork ?: return NetworkQuality.OFFLINE
        val caps = cm.getNetworkCapabilities(network) ?: return NetworkQuality.OFFLINE
        return evaluateCapabilities(caps)
    }

    fun observeNetworkQuality(): Flow<NetworkQuality> = callbackFlow {
        val cm = connectivityManager
        if (cm == null) {
            trySend(NetworkQuality.OFFLINE)
            awaitClose {}
            return@callbackFlow
        }

        trySend(currentQuality())

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(currentQuality())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(evaluateCapabilities(networkCapabilities))
            }

            override fun onLost(network: Network) {
                trySend(currentQuality())
            }

            override fun onUnavailable() {
                trySend(NetworkQuality.OFFLINE)
            }
        }

        try {
            cm.registerDefaultNetworkCallback(callback)
        } catch (_: Exception) {
            trySend(currentQuality())
        }

        awaitClose {
            try {
                cm.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
    }.distinctUntilChanged()

    companion object {
        internal const val LOW_BANDWIDTH_KBPS_THRESHOLD = 750

        fun evaluateCapabilities(caps: NetworkCapabilities?): NetworkQuality {
            if (caps == null) return NetworkQuality.OFFLINE
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (!hasInternet) return NetworkQuality.OFFLINE

            val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val downKbps = caps.linkDownstreamBandwidthKbps
            return if (!isValidated || (downKbps in 1..LOW_BANDWIDTH_KBPS_THRESHOLD)) {
                NetworkQuality.LOW
            } else {
                NetworkQuality.ONLINE
            }
        }
    }
}
