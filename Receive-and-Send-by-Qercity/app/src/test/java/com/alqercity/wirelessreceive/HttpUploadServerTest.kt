package com.alqercity.wirelessreceive

import com.alqercity.wirelessreceive.data.AppPreferences
import com.alqercity.wirelessreceive.data.DirectoryUploadStorage
import com.alqercity.wirelessreceive.data.SavedFileInfo
import com.alqercity.wirelessreceive.data.ThemeMode
import com.alqercity.wirelessreceive.security.PinAuthManager
import com.alqercity.wirelessreceive.server.HttpUploadServer
import com.alqercity.wirelessreceive.server.MdnsResponder
import com.alqercity.wirelessreceive.server.OutgoingDownloadStream
import com.alqercity.wirelessreceive.server.OutgoingFileDescriptor
import com.alqercity.wirelessreceive.server.OutgoingFileStore
import com.alqercity.wirelessreceive.server.TrustedBrowserStore
import com.alqercity.wirelessreceive.server.UploadCallbacks
import com.alqercity.wirelessreceive.util.Formatters
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.Socket
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList

class HttpUploadServerTest {

    private lateinit var tempDir: File
    private lateinit var pinManager: PinAuthManager
    private lateinit var trustedTokens: MutableSet<String>
    private lateinit var savedFiles: CopyOnWriteArrayList<SavedFileInfo>
    private lateinit var outgoingEntries: MutableMap<String, Pair<OutgoingFileDescriptor, ByteArray>>
    private var prefs = AppPreferences(themeMode = ThemeMode.SYSTEM, accentColorArgb = 0xFFFFD400.toInt())
    private var freeBytes: Long = 100L * 1024L * 1024L
    private lateinit var server: HttpUploadServer

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("wireless_receive_test").toFile()
        pinManager = PinAuthManager()
        pinManager.setPinForTesting("246810")
        trustedTokens = mutableSetOf()
        savedFiles = CopyOnWriteArrayList()
        outgoingEntries = LinkedHashMap()

        val trustedStore = object : TrustedBrowserStore {
            override suspend fun isTokenHashTrusted(tokenHash: String, clientIp: String): Boolean {
                return tokenHash in trustedTokens
            }

            override suspend fun addTrustedBrowser(tokenHash: String, browserLabel: String, clientIp: String) {
                trustedTokens.add(tokenHash)
            }
        }

        val outgoingStore = object : OutgoingFileStore {
            override suspend fun listFiles(): List<OutgoingFileDescriptor> {
                return outgoingEntries.values.map { it.first }
            }

            override suspend fun openForDownload(shareId: String): OutgoingDownloadStream? {
                val pair = outgoingEntries[shareId] ?: return null
                return OutgoingDownloadStream(pair.first, pair.second.inputStream())
            }
        }

        val storage = DirectoryUploadStorage(
            directory = tempDir,
            freeBytesProvider = { freeBytes },
            safetyBufferBytes = 0L
        )

        server = HttpUploadServer(
            port = 0,
            pinAuthManager = pinManager,
            trustedStore = trustedStore,
            storage = storage,
            preferencesProvider = { prefs },
            callbacks = object : UploadCallbacks {
                override fun onFileSaved(savedFile: SavedFileInfo) {
                    savedFiles.add(savedFile)
                }
            },
            bindAddress = InetAddress.getLoopbackAddress(),
            outgoingStore = outgoingStore
        )
        server.start()
    }

    @After
    fun tearDown() {
        server.stop()
        tempDir.deleteRecursively()
    }

    @Test
    fun `portal html includes safety notice accent color and no multipart`() {
        val resp = sendRawHttp("GET / HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n")
        assertTrue(resp.statusLine.contains("200"))
        assertTrue(resp.body.contains("Not encrypted. Use only on a trusted network."))
        assertTrue(resp.body.contains("#FFD400"))
        assertTrue(resp.body.contains("XMLHttpRequest"))
        assertFalse(resp.body.contains("multipart/form-data"))
    }

    @Test
    fun `pin flow trusts browser cookie and rejects untrusted uploads`() {
        val untrusted = sendRawHttp(
            "POST /upload?name=test.txt HTTP/1.1\r\nHost: localhost\r\nContent-Length: 5\r\nConnection: close\r\n\r\nhello"
        )
        assertTrue(untrusted.statusLine.contains("403"))

        val pinBody = """{"pin":"246810"}"""
        val pinResp = sendRawHttp(
            "POST /api/pin HTTP/1.1\r\nHost: localhost\r\nContent-Type: application/json\r\nContent-Length: ${pinBody.length}\r\nConnection: close\r\n\r\n$pinBody"
        )
        assertTrue(pinResp.statusLine.contains("200"))
        val setCookie = pinResp.headers["set-cookie"] ?: ""
        assertTrue(setCookie.contains("HttpOnly"))
        assertTrue(setCookie.contains("SameSite=Strict"))
        val cookiePair = setCookie.substringBefore(';')

        // Upload valid raw file body with URL-encoded name
        val payload = "hello streaming world 12345".toByteArray(StandardCharsets.UTF_8)
        val encodedName = URLEncoder.encode("my note.txt", "UTF-8").replace("+", "%20")
        val upResp = sendRawBytes(
            header = "POST /upload?name=$encodedName HTTP/1.1\r\nHost: localhost\r\nCookie: $cookiePair\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n",
            body = payload
        )
        assertTrue(upResp.statusLine.contains("200"))
        assertTrue(upResp.body.contains("my note.txt"))

        val savedFile = File(tempDir, "my note.txt")
        assertTrue(savedFile.exists())
        assertArrayEquals(payload, savedFile.readBytes())

        // Uploading same filename again renames cleanly as "my note (1).txt"
        val dupResp = sendRawBytes(
            header = "POST /upload?name=$encodedName HTTP/1.1\r\nHost: localhost\r\nCookie: $cookiePair\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n",
            body = payload
        )
        assertTrue(dupResp.statusLine.contains("200"))
        assertTrue(dupResp.body.contains("my note (1).txt"))
        assertTrue(File(tempDir, "my note (1).txt").exists())
        assertEquals(2, savedFiles.size)
    }

    @Test
    fun `rejects unsafe filename and insufficient free space`() {
        val cookiePair = unlockAndGetCookie()

        val traversal = sendRawHttp(
            "POST /upload?name=..%2Fevil.txt HTTP/1.1\r\nHost: localhost\r\nCookie: $cookiePair\r\nContent-Length: 4\r\nConnection: close\r\n\r\ntest"
        )
        assertTrue(traversal.statusLine.contains("400"))

        freeBytes = 10L
        val noSpace = sendRawHttp(
            "POST /upload?name=big.bin HTTP/1.1\r\nHost: localhost\r\nCookie: $cookiePair\r\nContent-Length: 100\r\nConnection: close\r\n\r\n${"x".repeat(100)}"
        )
        assertTrue(noSpace.statusLine.contains("507"))
        assertTrue(noSpace.body.contains("Not enough free space"))
        assertEquals(0, tempDir.listFiles()?.size ?: 0)
    }

    @Test
    fun `deletes partial file when client disconnects early`() {
        val cookiePair = unlockAndGetCookie()

        Socket(InetAddress.getLoopbackAddress(), server.boundPort).use { socket ->
            val out = socket.getOutputStream()
            val header = "POST /upload?name=partial.bin HTTP/1.1\r\nHost: localhost\r\nCookie: $cookiePair\r\nContent-Length: 50000\r\nConnection: close\r\n\r\n"
            out.write(header.toByteArray(StandardCharsets.US_ASCII))
            out.write(ByteArray(1024) { 0x42 })
            out.flush()
            // Close immediately without sending the remaining bytes.
        }

        // Give server worker a brief moment to clean up partial write.
        Thread.sleep(300L)
        assertFalse("Partial file must be deleted on disconnect", File(tempDir, "partial.bin").exists())
        assertEquals(0, savedFiles.size)
    }

    @Test
    fun `enforces batch approval when ask before accepting is enabled`() {
        prefs = prefs.copy(askBeforeAccepting = true)
        val cookiePair = unlockAndGetCookie()

        // Without approval -> 409 Conflict
        val blocked = sendRawHttp(
            "POST /upload?name=doc.txt&batch=b1 HTTP/1.1\r\nHost: localhost\r\nCookie: $cookiePair\r\nContent-Length: 2\r\nConnection: close\r\n\r\nhi"
        )
        assertTrue(blocked.statusLine.contains("409"))

        // Approve batch once -> upload succeeds
        server.resolveBatchApproval("b1", true)
        val allowed = sendRawHttp(
            "POST /upload?name=doc.txt&batch=b1 HTTP/1.1\r\nHost: localhost\r\nCookie: $cookiePair\r\nContent-Length: 2\r\nConnection: close\r\n\r\nhi"
        )
        assertTrue(allowed.statusLine.contains("200"))
        assertTrue(File(tempDir, "doc.txt").exists())
    }

    @Test
    fun `formats file sizes beyond 4 GB safely using Long`() {
        val fiveGb = 5L * 1024L * 1024L * 1024L
        assertEquals("5.00 GB", Formatters.formatBytes(fiveGb))
    }

    @Test
    fun `mdns responder parses receive local query and encodes ipv4 answer`() {
        val query = ByteArrayOutputStream().apply {
            // Header: txId=0x1234, flags=0x0000, qdcount=1
            write(byteArrayOf(0x12, 0x34, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
            // Question: receive.local
            write(7); write("receive".toByteArray(StandardCharsets.UTF_8))
            write(5); write("local".toByteArray(StandardCharsets.UTF_8))
            write(0)
            // Type A (1), Class IN (1)
            write(byteArrayOf(0x00, 0x01, 0x00, 0x01))
        }.toByteArray()

        val matched = MdnsResponder.parseQueryMatching(query, query.size, "receive.local")
        assertTrue(matched != null)
        assertEquals(0x1234, matched!!.transactionId)

        val response = MdnsResponder.buildARecordResponse(0, "receive.local", byteArrayOf(192.toByte(), 168.toByte(), 1, 42), 120)
        // Last 4 bytes must equal the IPv4 address.
        assertArrayEquals(
            byteArrayOf(192.toByte(), 168.toByte(), 1, 42),
            response.copyOfRange(response.size - 4, response.size)
        )
    }

    @Test
    fun `outgoing list and download require trusted pin cookie and stream safely`() {
        val sampleBytes = "hello from phone storage 98765!".toByteArray(StandardCharsets.UTF_8)
        val desc = OutgoingFileDescriptor(
            shareId = "share-abc-123",
            displayName = "trip report \"final\".txt",
            mimeType = "text/plain",
            sizeBytes = sampleBytes.size.toLong()
        )
        outgoingEntries[desc.shareId] = desc to sampleBytes

        // Untrusted requests must return 403
        assertTrue(sendRawHttp("GET /api/outgoing HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n").statusLine.contains("403"))
        assertTrue(sendRawHttp("GET /download?id=share-abc-123 HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n").statusLine.contains("403"))

        val cookiePair = unlockAndGetCookie()

        // Trusted list returns opaque shareId and metadata
        val listResp = sendRawHttp("GET /api/outgoing HTTP/1.1\r\nHost: localhost\r\nCookie: $cookiePair\r\nConnection: close\r\n\r\n")
        assertTrue(listResp.statusLine.contains("200"))
        assertTrue(listResp.body.contains("share-abc-123"))

        // Trusted download streams exact bytes with safe Content-Disposition header
        val dlResp = sendRawHttp("GET /download?id=share-abc-123 HTTP/1.1\r\nHost: localhost\r\nCookie: $cookiePair\r\nConnection: close\r\n\r\n")
        assertTrue(dlResp.statusLine.contains("200"))
        assertEquals(sampleBytes.decodeToString(), dlResp.body)
        val disposition = dlResp.headers["content-disposition"].orEmpty()
        assertTrue(disposition.startsWith("attachment;"))
        assertTrue(disposition.contains("filename*=UTF-8''"))

        // Unknown shareId returns 404
        val missingResp = sendRawHttp("GET /download?id=does-not-exist HTTP/1.1\r\nHost: localhost\r\nCookie: $cookiePair\r\nConnection: close\r\n\r\n")
        assertTrue(missingResp.statusLine.contains("404"))
    }

    @Test
    fun `content disposition strips crlf and quotes safely`() {
        val header = HttpUploadServer.buildContentDisposition("bad\r\nname\"file.txt")
        assertFalse(header.contains("\r"))
        assertFalse(header.contains("\n"))
        assertTrue(header.contains("filename*=UTF-8''"))
    }

    private fun unlockAndGetCookie(): String {
        val pinBody = """{"pin":"246810"}"""
        val pinResp = sendRawHttp(
            "POST /api/pin HTTP/1.1\r\nHost: localhost\r\nContent-Type: application/json\r\nContent-Length: ${pinBody.length}\r\nConnection: close\r\n\r\n$pinBody"
        )
        assertTrue(pinResp.statusLine.contains("200"))
        return (pinResp.headers["set-cookie"] ?: "").substringBefore(';')
    }

    private data class RawResponse(
        val statusLine: String,
        val headers: Map<String, String>,
        val body: String
    )

    private fun sendRawHttp(rawRequest: String): RawResponse {
        return sendRawBytes(rawRequest, ByteArray(0))
    }

    private fun sendRawBytes(header: String, body: ByteArray): RawResponse {
        Socket(InetAddress.getLoopbackAddress(), server.boundPort).use { socket ->
            socket.soTimeout = 5000
            val out = socket.getOutputStream()
            out.write(header.toByteArray(StandardCharsets.US_ASCII))
            if (body.isNotEmpty()) out.write(body)
            out.flush()

            val bytes = socket.getInputStream().readBytes()
            val text = String(bytes, StandardCharsets.UTF_8)
            val split = text.indexOf("\r\n\r\n")
            val head = if (split >= 0) text.substring(0, split) else text
            val respBody = if (split >= 0) text.substring(split + 4) else ""
            val lines = head.split("\r\n")
            val headers = mutableMapOf<String, String>()
            for (i in 1 until lines.size) {
                val c = lines[i].indexOf(':')
                if (c > 0) {
                    headers[lines[i].substring(0, c).trim().lowercase()] = lines[i].substring(c + 1).trim()
                }
            }
            return RawResponse(lines.firstOrNull().orEmpty(), headers, respBody)
        }
    }
}
