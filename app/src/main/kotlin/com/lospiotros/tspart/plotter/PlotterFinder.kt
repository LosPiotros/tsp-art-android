package com.lospiotros.tspart.plotter

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.coroutines.resume

/**
 * Looks for CNCjs on this network, read only: computers that announce themselves on the local
 * network (mDNS: workstation, SSH or web services, as a Raspberry Pi usually does) and the
 * names "polargraph" and "polargraph.local" are tried on CNCjs's default port. Nothing is sent
 * to them; "Save and check" then asks CNCjs itself, with the secret.
 */
object PlotterFinder {
  private const val CNCJS_PORT = 8000
  private val SERVICE_TYPES = listOf("_workstation._tcp.", "_ssh._tcp.", "_http._tcp.")
  private val NAMES = listOf("polargraph.local", "polargraph")
  private const val LISTEN_MS = 3000L
  private const val CONNECT_MS = 800
  private const val MAX_HOSTS = 24

  /** "http://host:8000" for every host that has the CNCjs port open, best guess first. */
  suspend fun find(context: Context): List<String> {
    val hosts = (NAMES + announcedHosts(context)).distinct().take(MAX_HOSTS)
    return withContext(Dispatchers.IO) {
      coroutineScope {
        hosts.map { h -> async { h.takeIf { portOpen(it) } } }.awaitAll()
      }.filterNotNull().map { "http://$it:$CNCJS_PORT" }
    }
  }

  private fun portOpen(host: String): Boolean = runCatching {
    Socket().use { it.connect(InetSocketAddress(host, CNCJS_PORT), CONNECT_MS) }
  }.isSuccess

  /** Host names or addresses announced over mDNS during a few seconds. */
  private suspend fun announcedHosts(context: Context): List<String> {
    val nsd = context.getSystemService(NsdManager::class.java) ?: return emptyList()
    val services = mutableListOf<NsdServiceInfo>()
    val listeners = SERVICE_TYPES.map { type ->
      object : NsdManager.DiscoveryListener {
        override fun onServiceFound(info: NsdServiceInfo) { synchronized(services) { services += info } }
        override fun onServiceLost(info: NsdServiceInfo) = Unit
        override fun onDiscoveryStarted(type: String) = Unit
        override fun onDiscoveryStopped(type: String) = Unit
        override fun onStartDiscoveryFailed(type: String, code: Int) = Unit
        override fun onStopDiscoveryFailed(type: String, code: Int) = Unit
      }.also { l -> runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, l) } }
    }
    try {
      delay(LISTEN_MS)
    } finally {
      listeners.forEach { l -> runCatching { nsd.stopServiceDiscovery(l) } }
    }
    val found = synchronized(services) { services.toList() }.distinctBy { it.serviceName }.take(MAX_HOSTS)
    // one resolve at a time: older Android refuses a second one while the first is running
    return found.mapNotNull { resolve(nsd, it) }
  }

  @Suppress("DEPRECATION")   // resolveService still works; its replacement needs Android 14
  private suspend fun resolve(nsd: NsdManager, info: NsdServiceInfo): String? = withTimeoutOrNull(2000) {
    suspendCancellableCoroutine { cont ->
      runCatching {
        nsd.resolveService(info, object : NsdManager.ResolveListener {
          override fun onResolveFailed(i: NsdServiceInfo, code: Int) { if (cont.isActive) cont.resume(null) }
          override fun onServiceResolved(i: NsdServiceInfo) {
            // IPv4 only: an IPv6 address would need [brackets] in the address field
            if (cont.isActive) cont.resume(i.host?.hostAddress?.takeUnless { ':' in it })
          }
        })
      }.onFailure { if (cont.isActive) cont.resume(null) }
    }
  }
}
