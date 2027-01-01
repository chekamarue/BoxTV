package com.boxtv.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import tv.own.owntv.core.network.ConnectivityObserver

/**
 * BoxTV's verdict on "is this device online", replacing core's default in DI (BUG: imports refused
 * as "offline" on TVs).
 *
 * Core's [isOnlineNow] requires the platform's NET_CAPABILITY_VALIDATED — really "Google's
 * connectivity-check server answered". TV boxes with an ad-blocking DNS (or lazy firmware) never
 * complete that check, report !VALIDATED forever, and then SourceImporter refuses every M3U/Stalker
 * import with "You appear to be offline" over a connection that streams fine — while the phone on
 * the same network, whose platform validation succeeded, imports normally.
 *
 * Fix: when the active network claims INTERNET without VALIDATED, one short DNS probe of Cloudflare's
 * anycast resolver decides instead — an address, not a name, so no DNS is needed to probe DNS, and
 * no HTTP dependency. Any answer (even a refusal) proves the route; a timeout means the interface
 * really is dead and the honest offline banner still applies. Cached 5 s.
 */
class ProbingConnectivityObserver(context: Context) : ConnectivityObserver(context) {

    // Core keeps its Context private; BoxTV owns this one for the same system service lookup.
    private val appContext: Context = context.applicationContext

    private val cm: ConnectivityManager?
        get() = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    override fun isOnlineNow(): Boolean {
        val manager = cm ?: return true
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return true
        return probeUnvalidated()
    }

    /**
     * One minimal DNS query for "." (root NS) to 1.1.1.1, bound to the active network so the probe
     * rides the same interface a sync would. Bound to this caller: callers are background coroutines
     * (import/sync); the offline banner flow is inherited from core and reports the cached verdict
     * via the 20 s poll on Dispatchers.IO, so this must not be called from the main thread.
     */
    @Synchronized
    private fun probeUnvalidated(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - lastProbeAtMs < PROBE_CACHE_MS) return lastProbeResult
        val network = cm?.activeNetwork
        val answer = if (network == null) {
            false
        } else {
            runCatching {
                java.net.DatagramSocket().use { socket ->
                    runCatching { network.bindSocket(socket) } // best effort: same route as sync if it works
                    socket.soTimeout = PROBE_TIMEOUT_MS
                    socket.send(java.net.DatagramPacket(DNS_ROOT_QUERY, DNS_ROOT_QUERY.size, RESOLVER, RESOLVER_PORT))
                    socket.receive(java.net.DatagramPacket(ByteArray(64), 64))
                    true
                }
            }.getOrDefault(false)
        }
        lastProbeAtMs = now
        lastProbeResult = answer
        return answer
    }

    @Volatile private var lastProbeResult = false
    @Volatile private var lastProbeAtMs = 0L

    private companion object {
        /** How long a probe outcome stays trusted, so per-import checks don't re-send packets. */
        const val PROBE_CACHE_MS = 5_000L

        /** One packet beyond this means the interface is dead; the honest offline banner applies. */
        const val PROBE_TIMEOUT_MS = 2_500

        /** Cloudflare's anycast resolver — an address, not a name, so no DNS is needed to probe DNS. */
        val RESOLVER = java.net.InetAddress.getByAddress(byteArrayOf(1, 1, 1, 1))
        const val RESOLVER_PORT = 53

        /** A wire-format DNS query for "." (root NS): id 0, RD off — the smallest legal question. */
        val DNS_ROOT_QUERY = byteArrayOf(0, 0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0)
    }
}
