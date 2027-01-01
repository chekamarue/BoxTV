#!/usr/bin/env python3
"""Patch the pinned OwnTV_Core clone so isOnlineNow() probes when VALIDATED is missing.

Why: Android's NET_CAPABILITY_VALIDATED is really "Google's connectivity-check server answered".
TV boxes with ad-blocking DNS or lazy firmware never complete that check, so core's
ConnectivityObserver.isOnlineNow() reports offline forever and SourceImporter refuses every
M3U/Stalker import with "You appear to be offline" over a connection that streams fine (the
phone on the same network validates and imports normally). The fix — probe Cloudflare anycast
with one DNS packet when the network claims INTERNET without VALIDATED — belongs in core, but
this fork cannot push to ahXN00/OwnTV_Core, so it is applied to the source clone the
resolve-core action makes during CI.

The probe is deliberately ASYNC + cached: isOnlineNow() is called from the import path on
Dispatchers.Main (SetupViewModel.runImport -> viewModelScope.launch), so a blocking socket read
would ANR. It returns the last verdict instantly and refreshes the cache on Dispatchers.IO. The
flow callbacks and the 20 s poll keep calling isOnlineNow() unchanged — it is now non-blocking,
so nothing else in the file needs to move.

The patch targets core-1.0.27 exactly. If the pinned tag ever changes and the target text no
longer matches, this script fails loudly on purpose: re-check whether upstream fixed it before
re-targeting.
"""
import sys
from pathlib import Path

TARGET = "core/src/main/java/tv/own/owntv/core/network/ConnectivityObserver.kt"
MARKER = "refreshProbeAsync"

OLD_IMPORT = "import android.net.NetworkRequest\n"
NEW_IMPORT = "import android.net.NetworkRequest\nimport android.os.SystemClock\n"

OLD_ONLINE = """    fun isOnlineNow(): Boolean {
        val manager = cm ?: return true
        val network = manager.activeNetwork ?: return false
        return manager.getNetworkCapabilities(network)?.hasInternet() == true
    }
"""

NEW_ONLINE = """    fun isOnlineNow(): Boolean {
        val manager = cm ?: return true
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return true
        // INTERNET without VALIDATED: the platform never completed Google's connectivity check.
        // Never block the caller (the import path runs this on Dispatchers.Main): answer with the
        // last probe verdict and refresh the cache in the background.
        refreshProbeAsync()
        return lastProbeResult
    }

    // BoxTV patch (see tools/ci/patch_core_connectivity.py): the platform's VALIDATED flag is
    // really "Google's connectivity-check server answered". TVs with ad-blocking DNS or lazy
    // firmware never complete that check and report !VALIDATED forever, so every import was
    // refused as "offline" over a connection that streams fine. When the active network claims
    // INTERNET without VALIDATED, one minimal DNS query for "." to Cloudflare anycast decides
    // instead - an address, not a name, so no DNS is needed to probe DNS. Any answer proves the
    // route; a timeout means the interface is genuinely dead and the honest offline verdict
    // still applies. The probe runs on Dispatchers.IO and its verdict is cached, so isOnlineNow()
    // never blocks and the import path (Dispatchers.Main) can never ANR on it.
    @Volatile private var lastProbeResult = false
    @Volatile private var lastProbeAtMs = 0L
    @Volatile private var probeInFlight = false

    private fun refreshProbeAsync() {
        val manager = cm ?: return
        val network = manager.activeNetwork ?: return
        val caps = manager.getNetworkCapabilities(network) ?: return
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return
        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastProbeAtMs < PROBE_CACHE_MS) return
        if (probeInFlight) return
        probeInFlight = true
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                val answer = runCatching {
                    java.net.DatagramSocket().use { socket ->
                        runCatching { network.bindSocket(socket) }
                        socket.soTimeout = PROBE_TIMEOUT_MS
                        socket.send(java.net.DatagramPacket(DNS_ROOT_QUERY, DNS_ROOT_QUERY.size, RESOLVER, RESOLVER_PORT))
                        // 512 bytes is the classic minimum DNS size; without EDNS0 servers never
                        // answer larger, so this buffer always fits a full response.
                        socket.receive(java.net.DatagramPacket(ByteArray(512), 512))
                        true
                    }
                }.getOrDefault(false)
                lastProbeResult = answer
                lastProbeAtMs = SystemClock.elapsedRealtime()
            } finally {
                probeInFlight = false
            }
        }
    }

    // Warm the cache at construction: DI creates this observer at app start, so by the time the
    // user reaches "Add source" and presses import (many seconds later) the probe has landed.
    // Without this the very first import on an unvalidated TV would still read the cold false and
    // be refused once. Declared after the probe state so initializers run first.
    init { refreshProbeAsync() }
"""

TAIL = """
// BoxTV patch constants (see tools/ci/patch_core_connectivity.py).
private const val PROBE_CACHE_MS = 5_000L
private const val PROBE_TIMEOUT_MS = 2_500
private val RESOLVER = java.net.InetAddress.getByAddress(byteArrayOf(1, 1, 1, 1))
private const val RESOLVER_PORT = 53
// A minimal DNS query for "." (A/IN): id 0, flags RD, QDCOUNT 1, no answers/authority/additional,
// root label (single 0 byte), QTYPE A (0,1), QCLASS IN (0,1). Any reply - even a refusal - proves
// the route works, which is all the verdict needs.
private val DNS_ROOT_QUERY = byteArrayOf(0, 0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 1)
"""


def main() -> int:
    if len(sys.argv) != 2:
        print("usage: patch_core_connectivity.py <core-clone-path>", file=sys.stderr)
        return 2
    path = Path(sys.argv[1]) / TARGET
    if not path.is_file():
        print(f"error: {path} not found — is the core clone layout what this patch expects?", file=sys.stderr)
        return 1
    text = path.read_text(encoding="utf-8")
    if MARKER in text:
        print("core already carries the probe patch — nothing to do.")
        return 0

    for anchor, what in ((OLD_IMPORT, "import anchor"), (OLD_ONLINE, "isOnlineNow() body")):
        if text.count(anchor) != 1:
            print(f"error: {what} not found verbatim in {TARGET} — the pinned core changed; "
                  "re-evaluate this patch (upstream may have fixed it).", file=sys.stderr)
            return 1

    text = text.replace(OLD_IMPORT, NEW_IMPORT, 1)
    text = text.replace(OLD_ONLINE, NEW_ONLINE, 1)
    text = text.rstrip("\n") + "\n" + TAIL
    path.write_text(text, encoding="utf-8")
    print(f"patched {TARGET}: isOnlineNow() now probes INTERNET-without-VALIDATED networks (async, cached).")
    return 0


if __name__ == "__main__":
    sys.exit(main())