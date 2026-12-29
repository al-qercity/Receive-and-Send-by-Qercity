package com.alqercity.wirelessreceive

import com.alqercity.wirelessreceive.security.FilenameSanitizer
import com.alqercity.wirelessreceive.security.FilenameValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilenameSanitizerTest {

    @Test
    fun `accepts safe everyday filenames and unicode`() {
        val cases = listOf(
            "photo.jpg",
            "vacation video 2026.mp4",
            "archive.tar.gz",
            "résumé_final.pdf",
            "日本語ファイル.txt",
            "report (final) v2.docx",
            "file+plus.bin"
        )
        for (name in cases) {
            val result = FilenameSanitizer.validate(name)
            assertTrue("Expected '$name' to be valid, got $result", result is FilenameValidationResult.Valid)
            assertEquals(name, (result as FilenameValidationResult.Valid).name)
        }
    }

    @Test
    fun `decodes url encoded filenames and preserves plus signs`() {
        val encoded = "my%20video%20(4K)%2Bfinal.mp4"
        val result = FilenameSanitizer.decodeUrlFilename(encoded)
        assertTrue(result is FilenameValidationResult.Valid)
        assertEquals("my video (4K)+final.mp4", (result as FilenameValidationResult.Valid).name)
    }

    @Test
    fun `blocks path traversal and encoded separators`() {
        val rawBad = listOf(
            "..",
            ".",
            "../secret.txt",
            "..\\secret.txt",
            "folder/file.txt",
            "folder\\file.txt",
            "a..b.txt"
        )
        for (name in rawBad) {
            val result = FilenameSanitizer.validate(name)
            assertTrue("Expected '$name' to be rejected", result is FilenameValidationResult.Rejected)
        }

        val encodedBad = listOf(
            "..%2Fetc%2Fpasswd",
            "..%5Cwindows%5Csystem32",
            "good%00.jpg",
            "sub%2fdir.txt"
        )
        for (name in encodedBad) {
            val result = FilenameSanitizer.decodeUrlFilename(name)
            assertTrue("Expected '$name' to be rejected", result is FilenameValidationResult.Rejected)
        }
    }

    @Test
    fun `blocks null bytes control characters forbidden symbols and reserved names`() {
        val bad = listOf(
            "",
            "   ",
            "bad\u0000name.txt",
            "bad\nname.txt",
            "bad\tname.txt",
            "file<name>.txt",
            "file:name.txt",
            "file*?.txt",
            "file|name.txt",
            ".hidden",
            " leading.txt",
            "trailing.txt ",
            "trailing.",
            "CON",
            "con.txt",
            "PRN.doc",
            "AUX",
            "NUL",
            "COM1.log",
            "LPT9.bin",
            "a".repeat(200) + ".txt"
        )
        for (name in bad) {
            val result = FilenameSanitizer.validate(name)
            assertTrue("Expected '$name' to be rejected, got $result", result is FilenameValidationResult.Rejected)
        }
    }

    @Test
    fun `renames duplicates using name (1) pattern`() {
        val existing = mutableSetOf("photo.jpg", "photo (1).jpg")
        val next = FilenameSanitizer.uniqueName("photo.jpg") { it in existing }
        assertEquals("photo (2).jpg", next)

        val unique = FilenameSanitizer.uniqueName("new.jpg") { it in existing }
        assertEquals("new.jpg", unique)

        val extLessExisting = setOf("README", "README (1)")
        assertEquals("README (2)", FilenameSanitizer.uniqueName("README") { it in extLessExisting })
    }
}
