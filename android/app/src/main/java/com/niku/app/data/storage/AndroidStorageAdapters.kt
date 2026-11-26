package com.niku.app.data.storage

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.StatFs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class AndroidNetworkMonitor(context: Context) : NetworkMonitor {
    private val appContext = context.applicationContext
    private val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val _state = MutableStateFlow(readCurrentNetworkState())

    override val stateFlow: StateFlow<NetworkState> = _state.asStateFlow()
    override val currentState: NetworkState get() = _state.value

    init {
        runCatching {
            cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _state.value = readCurrentNetworkState()
                }

                override fun onLost(network: Network) {
                    _state.value = readCurrentNetworkState()
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities
                ) {
                    _state.value = mapCapabilities(networkCapabilities)
                }
            })
        }
    }

    private fun readCurrentNetworkState(): NetworkState {
        val manager = cm ?: return NetworkState(NetworkKind.OFFLINE, isMetered = true)
        val active = manager.activeNetwork ?: return NetworkState(NetworkKind.OFFLINE, isMetered = true)
        val caps = manager.getNetworkCapabilities(active)
            ?: return NetworkState(NetworkKind.OFFLINE, isMetered = true)
        return mapCapabilities(caps)
    }

    private fun mapCapabilities(caps: NetworkCapabilities): NetworkState {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) return NetworkState(NetworkKind.OFFLINE, isMetered = true)
        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        val isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        return if (isWifi && !isMetered) {
            NetworkState(NetworkKind.WIFI, isMetered = false)
        } else if (isWifi) {
            NetworkState(NetworkKind.WIFI, isMetered = true)
        } else {
            NetworkState(NetworkKind.CELLULAR, isMetered = isMetered)
        }
    }
}

class AndroidDiskSpaceProvider(private val targetDir: File) : DiskSpaceProvider {
    override fun availableBytes(): Long {
        return runCatching {
            if (!targetDir.exists()) targetDir.mkdirs()
            StatFs(targetDir.absolutePath).availableBytes
        }.getOrDefault(0L)
    }
}
