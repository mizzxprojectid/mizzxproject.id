package com.example.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

data class DiscoveredAdbService(
    val serviceName: String,
    val serviceType: ServiceKind,
    val host: String,
    val port: Int
) {
    enum class ServiceKind {
        TLS_CONNECT,
        TLS_PAIRING
    }
}

/**
 * Discovers active Android Wireless Debugging endpoints (`_adb-tls-connect._tcp` and
 * `_adb-tls-pairing._tcp`) on the local network / loopback using Android NsdManager.
 */
class AdbMdnsDiscovery(context: Context) {

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val resolveExecutor = Executors.newSingleThreadExecutor()

    private val discoveredMap = ConcurrentHashMap<String, DiscoveredAdbService>()
    private val _services = MutableStateFlow<List<DiscoveredAdbService>>(emptyList())
    val services: StateFlow<List<DiscoveredAdbService>> = _services.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    private var connectListener: NsdManager.DiscoveryListener? = null
    private var pairingListener: NsdManager.DiscoveryListener? = null

    companion object {
        const val SERVICE_TYPE_CONNECT = "_adb-tls-connect._tcp"
        const val SERVICE_TYPE_PAIRING = "_adb-tls-pairing._tcp"
    }

    @Synchronized
    fun startDiscovery() {
        if (_isDiscovering.value) return
        _isDiscovering.value = true

        connectListener = createDiscoveryListener(DiscoveredAdbService.ServiceKind.TLS_CONNECT)
        pairingListener = createDiscoveryListener(DiscoveredAdbService.ServiceKind.TLS_PAIRING)

        runCatching {
            nsdManager.discoverServices(SERVICE_TYPE_CONNECT, NsdManager.PROTOCOL_DNS_SD, connectListener)
        }
        runCatching {
            nsdManager.discoverServices(SERVICE_TYPE_PAIRING, NsdManager.PROTOCOL_DNS_SD, pairingListener)
        }
    }

    @Synchronized
    fun stopDiscovery() {
        if (!_isDiscovering.value) return
        _isDiscovering.value = false
        connectListener?.let { runCatching { nsdManager.stopServiceDiscovery(it) } }
        pairingListener?.let { runCatching { nsdManager.stopServiceDiscovery(it) } }
        connectListener = null
        pairingListener = null
    }

    private fun createDiscoveryListener(kind: DiscoveredAdbService.ServiceKind): NsdManager.DiscoveryListener {
        return object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
            override fun onDiscoveryStarted(serviceType: String?) {}
            override fun onDiscoveryStopped(serviceType: String?) {}

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                resolveService(serviceInfo, kind)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                discoveredMap.remove("${kind.name}:${serviceInfo.serviceName}")
                publishList()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveService(serviceInfo: NsdServiceInfo, kind: DiscoveredAdbService.ServiceKind) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                nsdManager.registerServiceInfoCallback(
                    serviceInfo,
                    resolveExecutor,
                    object : NsdManager.ServiceInfoCallback {
                        override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}
                        override fun onServiceUpdated(info: NsdServiceInfo) {
                            val host = info.hostAddresses
                                .firstOrNull { it is Inet4Address }?.hostAddress
                                ?: info.hostAddresses.firstOrNull()?.hostAddress
                            if (!host.isNullOrBlank() && info.port > 0) {
                                discoveredMap["${kind.name}:${info.serviceName}"] = DiscoveredAdbService(
                                    serviceName = info.serviceName,
                                    serviceType = kind,
                                    host = host,
                                    port = info.port
                                )
                                publishList()
                            }
                            runCatching { nsdManager.unregisterServiceInfoCallback(this) }
                        }

                        override fun onServiceLost() {}
                        override fun onServiceInfoCallbackUnregistered() {}
                    }
                )
            }
        } else {
            runCatching {
                nsdManager.resolveService(
                    serviceInfo,
                    object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo?, errorCode: Int) {}
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            val host = info.host?.hostAddress
                            if (!host.isNullOrBlank() && info.port > 0) {
                                discoveredMap["${kind.name}:${info.serviceName}"] = DiscoveredAdbService(
                                    serviceName = info.serviceName,
                                    serviceType = kind,
                                    host = host,
                                    port = info.port
                                )
                                publishList()
                            }
                        }
                    }
                )
            }
        }
    }

    private fun publishList() {
        _services.value = discoveredMap.values.sortedWith(
            compareBy<DiscoveredAdbService> { it.serviceType }.thenBy { it.serviceName }
        )
    }
}
