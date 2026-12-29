package com.alqercity.wirelessreceive.server

import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.MulticastSocket
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure-Kotlin mDNS responder that advertises "<hostname>.local" (default "receive.local")
 * over UDP multicast 224.0.0.251:5353 so browsers on the same Wi-Fi or hotspot can open
 * http://receive.local:8080 without typing an IP address.
 */
class MdnsResponder(
    private val fqdn: String = "receive.local",
    private val addressProvider: () -> Inet4Address?,
    private val onStatusChanged: (Boolean) -> Unit = {}
) {
    private val running = AtomicBoolean(false)
    private var socket: MulticastSocket? = null
    private var workerThread: Thread? = null
    private var lastAnnouncedIp: ByteArray? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        workerThread = Thread({
            runLoop()
        }, "mdns-responder").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        val ipBytes = lastAnnouncedIp
        val s = socket
        if (s != null && ipBytes != null) {
            try {
                // Send goodbye packet (TTL = 0) so caches clear quickly.
                sendAnnouncement(s, ipBytes, ttlSeconds = 0)
            } catch (_: Exception) {}
        }
        try {
            s?.leaveGroup(InetAddress.getByName(MDNS_GROUP))
        } catch (_: Exception) {}
        try {
            s?.close()
        } catch (_: Exception) {}
        socket = null
        workerThread?.interrupt()
        workerThread = null
        onStatusChanged(false)
    }

    fun announceNow() {
        val s = socket ?: return
        val ipBytes = addressProvider()?.address ?: return
        try {
            lastAnnouncedIp = ipBytes
            sendAnnouncement(s, ipBytes, ttlSeconds = DEFAULT_TTL_SECONDS)
        } catch (_: Exception) {}
    }

    private fun runLoop() {
        val group = try {
            InetAddress.getByName(MDNS_GROUP)
        } catch (_: Exception) {
            onStatusChanged(false)
            running.set(false)
            return
        }

        val ms = try {
            MulticastSocket(MDNS_PORT).apply {
                reuseAddress = true
                timeToLive = 255
                soTimeout = 1000
                joinGroup(group)
            }
        } catch (_: Exception) {
            onStatusChanged(false)
            running.set(false)
            return
        }

        socket = ms
        onStatusChanged(true)

        // Proactively announce our hostname on startup (RFC 6762).
        addressProvider()?.address?.let { ipBytes ->
            lastAnnouncedIp = ipBytes
            try {
                sendAnnouncement(ms, ipBytes, DEFAULT_TTL_SECONDS)
            } catch (_: Exception) {}
        }

        val buffer = ByteArray(1500)
        var lastReannounceMs = System.currentTimeMillis()
        val normalizedFqdn = fqdn.trimEnd('.').lowercase()

        while (running.get()) {
            try {
                val packet = DatagramPacket(buffer, buffer.size)
                ms.receive(packet)
                val query = parseQueryMatching(buffer, packet.length, normalizedFqdn)
                if (query != null) {
                    val ipBytes = addressProvider()?.address ?: continue
                    lastAnnouncedIp = ipBytes
                    val response = buildARecordResponse(
                        transactionId = if (query.unicastResponse) query.transactionId else 0,
                        fqdn = normalizedFqdn,
                        ipv4 = ipBytes,
                        ttlSeconds = DEFAULT_TTL_SECONDS
                    )
                    val targetAddress = if (query.unicastResponse) packet.address else group
                    val targetPort = if (query.unicastResponse) packet.port else MDNS_PORT
                    ms.send(DatagramPacket(response, response.size, targetAddress, targetPort))
                }
            } catch (_: SocketTimeoutException) {
                // Periodically re-announce when IP changes or every 45 seconds.
                val now = System.currentTimeMillis()
                val currentIp = addressProvider()?.address
                if (currentIp != null) {
                    val ipChanged = lastAnnouncedIp == null || !currentIp.contentEquals(lastAnnouncedIp)
                    if (ipChanged || now - lastReannounceMs > 45_000L) {
                        lastAnnouncedIp = currentIp
                        lastReannounceMs = now
                        try {
                            sendAnnouncement(ms, currentIp, DEFAULT_TTL_SECONDS)
                        } catch (_: Exception) {}
                    }
                }
            } catch (_: Exception) {
                if (!running.get()) break
            }
        }
        onStatusChanged(false)
    }

    private fun sendAnnouncement(ms: MulticastSocket, ipv4: ByteArray, ttlSeconds: Int) {
        val group = InetAddress.getByName(MDNS_GROUP)
        val packetBytes = buildARecordResponse(
            transactionId = 0,
            fqdn = fqdn.trimEnd('.').lowercase(),
            ipv4 = ipv4,
            ttlSeconds = ttlSeconds
        )
        ms.send(DatagramPacket(packetBytes, packetBytes.size, group, MDNS_PORT))
    }

    internal data class MatchedQuery(
        val transactionId: Int,
        val unicastResponse: Boolean
    )

    companion object {
        const val MDNS_GROUP = "224.0.0.251"
        const val MDNS_PORT = 5353
        private const val DEFAULT_TTL_SECONDS = 120
        private const val TYPE_A = 1
        private const val TYPE_ANY = 255
        private const val CLASS_IN = 1
        private const val UNICAST_RESPONSE_BIT = 0x8000
        private const val CACHE_FLUSH_BIT = 0x8000

        /**
         * Safely parses a DNS query packet looking for an A or ANY question for targetFqdn.
         */
        internal fun parseQueryMatching(
            data: ByteArray,
            length: Int,
            targetFqdn: String
        ): MatchedQuery? {
            if (length < 12) return null
            val txId = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)
            val flags = ((data[2].toInt() and 0xFF) shl 8) or (data[3].toInt() and 0xFF)
            // Must be a query (QR bit == 0).
            if ((flags and 0x8000) != 0) return null
            val qdCount = ((data[4].toInt() and 0xFF) shl 8) or (data[5].toInt() and 0xFF)
            if (qdCount <= 0 || qdCount > 32) return null

            var offset = 12
            val targetLower = targetFqdn.trimEnd('.').lowercase()

            for (i in 0 until qdCount) {
                val (name, nextOffset) = readDnsName(data, length, offset) ?: return null
                offset = nextOffset
                if (offset + 4 > length) return null
                val qType = ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
                val qClassRaw = ((data[offset + 2].toInt() and 0xFF) shl 8) or (data[offset + 3].toInt() and 0xFF)
                offset += 4

                val qClass = qClassRaw and 0x7FFF
                val unicastRequested = (qClassRaw and UNICAST_RESPONSE_BIT) != 0
                if (name.equals(targetLower, ignoreCase = true) &&
                    qClass == CLASS_IN &&
                    (qType == TYPE_A || qType == TYPE_ANY)
                ) {
                    return MatchedQuery(txId, unicastRequested)
                }
            }
            return null
        }

        private fun readDnsName(data: ByteArray, length: Int, startOffset: Int): Pair<String, Int>? {
            val sb = StringBuilder()
            var offset = startOffset
            var endOffset = -1
            var jumps = 0

            while (offset < length) {
                val len = data[offset].toInt() and 0xFF
                if (len == 0) {
                    if (endOffset == -1) endOffset = offset + 1
                    break
                }
                if ((len and 0xC0) == 0xC0) {
                    if (offset + 1 >= length) return null
                    val ptr = ((len and 0x3F) shl 8) or (data[offset + 1].toInt() and 0xFF)
                    if (endOffset == -1) endOffset = offset + 2
                    if (++jumps > 10 || ptr >= length) return null
                    offset = ptr
                    continue
                }
                offset++
                if (offset + len > length) return null
                if (sb.isNotEmpty()) sb.append('.')
                sb.append(String(data, offset, len, StandardCharsets.UTF_8))
                offset += len
            }

            return if (endOffset == -1) null else sb.toString() to endOffset
        }

        /**
         * Encodes a standards-compliant mDNS A-record answer packet.
         */
        internal fun buildARecordResponse(
            transactionId: Int,
            fqdn: String,
            ipv4: ByteArray,
            ttlSeconds: Int
        ): ByteArray {
            require(ipv4.size == 4) { "IPv4 address must be 4 bytes" }
            val out = ByteArrayOutputStream(128)
            // Header (12 bytes)
            out.write((transactionId shr 8) and 0xFF)
            out.write(transactionId and 0xFF)
            out.write(0x84) // QR=1, AA=1
            out.write(0x00)
            out.write(0x00); out.write(0x00) // QDCOUNT = 0
            out.write(0x00); out.write(0x01) // ANCOUNT = 1
            out.write(0x00); out.write(0x00) // NSCOUNT = 0
            out.write(0x00); out.write(0x00) // ARCOUNT = 0

            // Answer Name
            for (label in fqdn.trimEnd('.').split('.')) {
                val bytes = label.toByteArray(StandardCharsets.UTF_8)
                out.write(bytes.size)
                out.write(bytes)
            }
            out.write(0x00)

            // Type A (1)
            out.write(0x00); out.write(TYPE_A)
            // Class IN with Cache-Flush bit (0x8001)
            val answerClass = CLASS_IN or CACHE_FLUSH_BIT
            out.write((answerClass shr 8) and 0xFF)
            out.write(answerClass and 0xFF)
            // TTL (4 bytes)
            out.write((ttlSeconds shr 24) and 0xFF)
            out.write((ttlSeconds shr 16) and 0xFF)
            out.write((ttlSeconds shr 8) and 0xFF)
            out.write(ttlSeconds and 0xFF)
            // RDLENGTH (4 bytes)
            out.write(0x00); out.write(0x04)
            // RDATA (IPv4)
            out.write(ipv4)
            return out.toByteArray()
        }
    }
}
