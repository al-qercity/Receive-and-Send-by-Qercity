package com.alqercity.wirelessreceive.util

import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

object NetworkUtils {

    data class LocalAddress(
        val ipv4: String,
        val interfaceName: String,
        val address: Inet4Address
    )

    /**
     * Picks the best reachable LAN IPv4 address for Wi-Fi or mobile hotspot clients.
     * Prioritizes wlan/ap/swlan/eth interfaces and ignores loopback, cellular, and VPN tunnels.
     */
    fun findLocalIpv4Address(): LocalAddress? {
        return try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            val candidates = mutableListOf<Pair<Int, LocalAddress>>()

            for (ni in interfaces) {
                if (!ni.isUp || ni.isLoopback || ni.isVirtual) continue
                val name = ni.name.lowercase()
                if (name.startsWith("tun") || name.startsWith("ppp") || name.startsWith("rmnet") || name.startsWith("ccmni")) {
                    continue
                }

                for (addr in Collections.list(ni.inetAddresses)) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        val priority = when {
                            name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("softap") -> 1
                            name.startsWith("wlan") -> 2
                            name.startsWith("eth") -> 3
                            addr.isSiteLocalAddress -> 4
                            else -> 5
                        }
                        candidates.add(priority to LocalAddress(ip, ni.name, addr))
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second
        } catch (_: Exception) {
            null
        }
    }
}
