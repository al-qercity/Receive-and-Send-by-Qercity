package com.alqercity.wirelessreceive.util

import android.webkit.MimeTypeMap
import java.text.DateFormat
import java.util.Date
import java.util.Locale

object Formatters {

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "0 B"
        if (bytes < 1024L) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB", "PB")
        var value = bytes.toDouble()
        var unitIndex = -1
        do {
            value /= 1024.0
            unitIndex++
        } while (value >= 1024.0 && unitIndex < units.lastIndex)
        return if (value >= 100.0) {
            String.format(Locale.US, "%.0f %s", value, units[unitIndex])
        } else if (value >= 10.0) {
            String.format(Locale.US, "%.1f %s", value, units[unitIndex])
        } else {
            String.format(Locale.US, "%.2f %s", value, units[unitIndex])
        }
    }

    fun formatSpeed(bytesPerSecond: Long): String {
        if (bytesPerSecond <= 0L) return "0 B/s"
        return "${formatBytes(bytesPerSecond)}/s"
    }

    fun formatCountdown(millis: Long): String {
        val totalSeconds = ((millis + 999L) / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%d:%02d", minutes, seconds)
    }

    fun formatTimestamp(millis: Long): String {
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
    }

    fun formatPinSpaced(pin: String): String {
        return if (pin.length == 6) "${pin.substring(0, 3)} ${pin.substring(3, 6)}" else pin
    }

    fun guessMimeType(filename: String): String {
        val ext = filename.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isEmpty()) return "application/octet-stream"
        val androidMime = try {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        } catch (_: Exception) {
            null
        }
        return androidMime ?: when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "mov" -> "video/quicktime"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "7z" -> "application/x-7z-compressed"
            "tar" -> "application/x-tar"
            "gz" -> "application/gzip"
            "txt", "log", "md" -> "text/plain"
            "json" -> "application/json"
            "apk" -> "application/vnd.android.package-archive"
            else -> "application/octet-stream"
        }
    }

    fun friendlyBrowserLabel(userAgent: String?): String {
        if (userAgent.isNullOrBlank()) return "Web browser"
        val ua = userAgent.lowercase(Locale.US)
        val browser = when {
            "edg/" in ua || "edga/" in ua || "edgios/" in ua -> "Edge"
            "opr/" in ua || "opera" in ua -> "Opera"
            "firefox/" in ua || "fxios/" in ua -> "Firefox"
            "chrome/" in ua || "crios/" in ua -> "Chrome"
            "safari/" in ua && "chrome/" !in ua -> "Safari"
            else -> "Web browser"
        }
        val os = when {
            "windows" in ua -> "Windows"
            "android" in ua -> "Android"
            "iphone" in ua || "ipad" in ua || "ipod" in ua -> "iOS"
            "macintosh" in ua || "mac os x" in ua -> "Mac"
            "cros" in ua -> "ChromeOS"
            "linux" in ua -> "Linux"
            else -> "Device"
        }
        return "$browser on $os"
    }

    fun escapeHtml(input: String): String {
        val out = StringBuilder(input.length + 16)
        for (ch in input) {
            when (ch) {
                '&' -> out.append("&amp;")
                '<' -> out.append("&lt;")
                '>' -> out.append("&gt;")
                '"' -> out.append("&quot;")
                '\'' -> out.append("&#39;")
                else -> out.append(ch)
            }
        }
        return out.toString()
    }

    fun escapeJson(input: String): String {
        val out = StringBuilder(input.length + 16)
        for (ch in input) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        out.append(String.format(Locale.US, "\\u%04x", ch.code))
                    } else {
                        out.append(ch)
                    }
                }
            }
        }
        return out.toString()
    }

    fun toHexColor(argb: Int): String {
        return String.format(Locale.US, "#%06X", argb and 0xFFFFFF)
    }

    fun contrastTextHex(argb: Int): String {
        val r = ((argb shr 16) and 0xFF) / 255.0
        val g = ((argb shr 8) and 0xFF) / 255.0
        val b = (argb and 0xFF) / 255.0
        val lum = 0.2126 * linearize(r) + 0.7152 * linearize(g) + 0.0722 * linearize(b)
        return if (lum > 0.42) "#141412" else "#FAF9F6"
    }

    private fun linearize(channel: Double): Double {
        return if (channel <= 0.03928) channel / 12.92 else Math.pow((channel + 0.055) / 1.055, 2.4)
    }
}
