package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.model.NetworkQuality
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Monitors real-time network health so requests automatically adapt timeouts,
 * retry strategy, and offline local fallback when mobile signal is unstable.
 */
class NetworkMonitor(context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _quality = MutableStateFlow(evaluateCurrentQuality())
    val quality: StateFlow<NetworkQuality> = _quality.asStateFlow()

    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _quality.value = evaluateCurrentQuality()
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities
        ) {
            _quality.value = classify(networkCapabilities)
        }

        override fun onLost(network: Network) {
            _quality.value = evaluateCurrentQuality()
        }

        override fun onUnavailable() {
            _quality.value = NetworkQuality.OFFLINE
        }
    }

    fun start() {
        if (registered) return
        try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(request, callback)
            registered = true
            _quality.value = evaluateCurrentQuality()
        } catch (_: Exception) {
            _quality.value = evaluateCurrentQuality()
        }
    }

    fun stop() {
        if (!registered) return
        try {
            connectivityManager.unregisterNetworkCallback(callback)
        } catch (_: Exception) {
        } finally {
            registered = false
        }
    }

    fun currentQuality(): NetworkQuality = evaluateCurrentQuality().also { _quality.value = it }

    private fun evaluateCurrentQuality(): NetworkQuality {
        val activeNetwork = connectivityManager.activeNetwork ?: return NetworkQuality.OFFLINE
        val caps = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return NetworkQuality.OFFLINE
        return classify(caps)
    }

    private fun classify(caps: NetworkCapabilities): NetworkQuality {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) return NetworkQuality.OFFLINE
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val downKbps = caps.linkDownstreamBandwidthKbps
        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val isEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)

        return when {
            !validated && downKbps < 150 -> NetworkQuality.WEAK
            isWifi || isEthernet -> if (downKbps in 1..400) NetworkQuality.WEAK else NetworkQuality.FAST
            downKbps in 1..300 -> NetworkQuality.WEAK
            else -> NetworkQuality.FAST
        }
    }
}
