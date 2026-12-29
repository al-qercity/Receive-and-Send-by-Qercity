package com.alqercity.wirelessreceive.security

import java.net.URLDecoder
import java.nio.charset.StandardCharsets

sealed interface FilenameValidationResult {
    data class Valid(val name: String) : FilenameValidationResult
    data class Rejected(val reason: String) : FilenameValidationResult
}

object FilenameSanitizer {
    const val MAX_FILENAME_BYTES = 240
    const val MAX_FILENAME_CHARS = 180

    private val RESERVED_NAMES = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    )

    private val FORBIDDEN_CHARS = setOf('<', '>', ':', '"', '/', '\\', '|', '?', '*')

    /**
     * Decodes a URL-encoded filename query parameter strictly (never converting '+' to space incorrectly
     * if percent-encoded, while handling standard encodeURIComponent outputs safely).
     */
    fun decodeUrlFilename(rawEncoded: String): FilenameValidationResult {
        if (rawEncoded.isBlank()) {
            return FilenameValidationResult.Rejected("The file name is empty.")
        }
        // Reject raw encoded null bytes or path separators before decoding too.
        val lower = rawEncoded.lowercase()
        if (lower.contains("%00") || lower.contains("%2f") || lower.contains("%5c")) {
            return FilenameValidationResult.Rejected("The file name contains unsafe path characters.")
        }
        val decoded = try {
            // Preserve literal '+' signs while decoding standard %XX sequences.
            URLDecoder.decode(rawEncoded.replace("+", "%2B"), StandardCharsets.UTF_8.name())
        } catch (_: Exception) {
            return FilenameValidationResult.Rejected("The file name could not be read.")
        }
        return validate(decoded)
    }

    /**
     * Strictly validates a plain filename so it can never escape the destination folder
     * or corrupt storage across Android, Windows, macOS, or Linux.
     */
    fun validate(rawName: String): FilenameValidationResult {
        if (rawName.isBlank()) {
            return FilenameValidationResult.Rejected("The file name is empty.")
        }

        // Check control characters and null bytes.
        for (ch in rawName) {
            if (ch == '\u0000' || ch.code < 0x20 || ch.code == 0x7F) {
                return FilenameValidationResult.Rejected("The file name contains hidden control characters.")
            }
            if (ch in FORBIDDEN_CHARS) {
                return FilenameValidationResult.Rejected("The file name contains an unsafe character ('$ch').")
            }
        }

        // Block path traversal patterns explicitly.
        if (rawName == "." || rawName == ".." || rawName.contains("..")) {
            return FilenameValidationResult.Rejected("The file name cannot contain path traversal sequences ('..').")
        }

        // Block hidden dotfiles or trailing dots/spaces that break FAT/Windows/SAF.
        if (rawName.startsWith(".") || rawName.startsWith(" ")) {
            return FilenameValidationResult.Rejected("The file name cannot start with a dot or space.")
        }
        if (rawName.endsWith(".") || rawName.endsWith(" ")) {
            return FilenameValidationResult.Rejected("The file name cannot end with a dot or space.")
        }

        // Reject reserved system device names (with or without extension).
        val baseName = rawName.substringBefore('.').trim().uppercase()
        if (baseName in RESERVED_NAMES) {
            return FilenameValidationResult.Rejected("'$baseName' is a reserved system name and cannot be saved.")
        }

        if (rawName.length > MAX_FILENAME_CHARS ||
            rawName.toByteArray(StandardCharsets.UTF_8).size > MAX_FILENAME_BYTES
        ) {
            return FilenameValidationResult.Rejected("The file name is too long to save safely.")
        }

        return FilenameValidationResult.Valid(rawName)
    }

    /**
     * Resolves filename collisions using "name (1).ext", "name (2).ext", etc.
     * Supports compound archive extensions gracefully? Standard single-dot split matches desktop OS behavior.
     */
    fun uniqueName(desiredName: String, exists: (String) -> Boolean): String {
        if (!exists(desiredName)) return desiredName

        val dotIndex = desiredName.lastIndexOf('.')
        val hasExtension = dotIndex > 0 && dotIndex < desiredName.length - 1
        val stem = if (hasExtension) desiredName.substring(0, dotIndex) else desiredName
        val ext = if (hasExtension) desiredName.substring(dotIndex) else ""

        var counter = 1
        while (counter < 10_000) {
            val suffix = " ($counter)"
            val maxStemLen = (MAX_FILENAME_CHARS - ext.length - suffix.length).coerceAtLeast(1)
            val candidateStem = if (stem.length > maxStemLen) stem.substring(0, maxStemLen).trimEnd() else stem
            val candidate = "$candidateStem$suffix$ext"
            if (!exists(candidate)) {
                return candidate
            }
            counter++
        }
        return "${stem.take(100)} (${System.currentTimeMillis()})$ext"
    }
}
