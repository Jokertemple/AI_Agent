package com.example.ai_agent.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log

enum class NetworkStatus {
    EXCELLENT,
    GOOD,
    POOR,
    DISCONNECTED
}

data class NetworkInfo(
    val type: String,
    val status: NetworkStatus,
    val latency: Int,
    val strength: Int
)

class NetworkMonitor(private val context: Context) {
    
    companion object {
        private const val TAG = "NetworkMonitor"
    }
    
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var receiver: BroadcastReceiver? = null
    
    private var currentStatus: NetworkStatus = NetworkStatus.DISCONNECTED
    private var currentInfo: NetworkInfo? = null
    private var statusListeners: MutableList<(NetworkStatus, NetworkInfo) -> Unit> = mutableListOf()
    
    init {
        initMonitor()
    }
    
    private fun initMonitor() {
        connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            registerNetworkCallback()
        } else {
            registerReceiver()
        }
        
        updateCurrentStatus()
    }
    
    fun addStatusListener(listener: (NetworkStatus, NetworkInfo) -> Unit) {
        statusListeners.add(listener)
    }
    
    fun removeStatusListener(listener: (NetworkStatus, NetworkInfo) -> Unit) {
        statusListeners.remove(listener)
    }
    
    private fun registerNetworkCallback() {
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            .build()
        
        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                Log.d(TAG, "Network available: $network")
                updateCurrentStatus()
            }
            
            override fun onLost(network: Network) {
                Log.d(TAG, "Network lost: $network")
                updateCurrentStatus()
            }
            
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                updateCurrentStatus()
            }
            
            override fun onUnavailable() {
                Log.d(TAG, "Network unavailable")
                updateCurrentStatus()
            }
        }
        
        connectivityManager?.registerNetworkCallback(request, networkCallback!!)
    }
    
    private fun registerReceiver() {
        val filter = IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION)
        receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                updateCurrentStatus()
            }
        }
        context.registerReceiver(receiver, filter)
    }
    
    private fun updateCurrentStatus() {
        val cm = connectivityManager ?: return
        val network = cm.activeNetwork
        val capabilities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            cm.getNetworkCapabilities(network)
        } else {
            null
        }
        
        Log.d(TAG, "updateCurrentStatus: network=$network, capabilities=$capabilities")
        
        val newStatus: NetworkStatus
        val newInfo: NetworkInfo
        
        if (network == null || capabilities == null) {
            Log.d(TAG, "No active network or capabilities")
            newStatus = NetworkStatus.DISCONNECTED
            newInfo = NetworkInfo("无网络", NetworkStatus.DISCONNECTED, 0, 0)
        } else {
            val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val hasValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            Log.d(TAG, "hasInternet=$hasInternet, hasValidated=$hasValidated")
            
            if (!hasInternet || !hasValidated) {
                Log.d(TAG, "Network not validated")
                newStatus = NetworkStatus.DISCONNECTED
                newInfo = NetworkInfo("无网络", NetworkStatus.DISCONNECTED, 0, 0)
            } else {
                val isWifi = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                val isCellular = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                val isEthernet = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                
                val bandwidth = capabilities.linkDownstreamBandwidthKbps
                Log.d(TAG, "isWifi=$isWifi, isCellular=$isCellular, bandwidth=$bandwidth kbps")
                
                val latency = when {
                    isWifi || isEthernet -> 20
                    isCellular -> 100
                    else -> 300
                }
                
                val strength = when {
                    isWifi || isEthernet -> 100
                    isCellular -> 70
                    else -> 0
                }
                
                newStatus = when {
                    bandwidth >= 2000 -> NetworkStatus.EXCELLENT
                    bandwidth >= 500 -> NetworkStatus.GOOD
                    bandwidth >= 100 -> NetworkStatus.POOR
                    else -> NetworkStatus.POOR
                }
                
                val typeStr = when {
                    isWifi -> "WiFi"
                    isCellular -> "移动网络"
                    isEthernet -> "以太网"
                    else -> "未知"
                }
                
                Log.d(TAG, "Network type: $typeStr, status: $newStatus")
                newInfo = NetworkInfo(typeStr, newStatus, latency, strength)
            }
        }
        
        currentStatus = newStatus
        currentInfo = newInfo
        notifyStatusChanged(newStatus, newInfo)
    }
    
    private fun notifyStatusChanged(status: NetworkStatus, info: NetworkInfo) {
        Log.d(TAG, "Network status changed: $status - $info")
        statusListeners.forEach { listener ->
            listener(status, info)
        }
    }
    
    fun getCurrentStatus(): NetworkStatus = currentStatus
    
    fun getCurrentInfo(): NetworkInfo? = currentInfo
    
    fun isOnline(): Boolean = currentStatus != NetworkStatus.DISCONNECTED
    
    fun shouldUseOnlineMode(): Boolean {
        return currentStatus == NetworkStatus.EXCELLENT || currentStatus == NetworkStatus.GOOD
    }
    
    fun getRecommendedEngine(): EngineType {
        return when (currentStatus) {
            NetworkStatus.EXCELLENT -> EngineType.ONLINE
            NetworkStatus.GOOD -> EngineType.ONLINE
            NetworkStatus.POOR -> EngineType.OFFLINE
            NetworkStatus.DISCONNECTED -> EngineType.OFFLINE
        }
    }
    
    enum class EngineType {
        ONLINE,
        OFFLINE
    }
    
    fun destroy() {
        Log.d(TAG, "Destroy network monitor")
        try {
            networkCallback?.let {
                connectivityManager?.unregisterNetworkCallback(it)
            }
            receiver?.let {
                context.unregisterReceiver(it)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error unregistering: ${e.message}")
        }
        networkCallback = null
        receiver = null
        statusListeners.clear()
    }
}
