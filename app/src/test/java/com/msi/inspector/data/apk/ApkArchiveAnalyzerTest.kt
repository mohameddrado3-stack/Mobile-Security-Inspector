package com.msi.inspector.data.apk

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkArchiveAnalyzerTest {
    @Test
    fun verifiesArchiveAndCountsDexAndNativeLibraries() {
        val file = createApkArchive(
            "classes.dex" to validDex(),
            "lib/arm64-v8a/libsample.so" to byteArrayOf(1, 2, 3),
            "resources.arsc" to byteArrayOf(4, 5, 6)
        )

        val result = ApkArchiveAnalyzer.analyze(file)

        assertEquals(3, result.entryCount)
        assertEquals(1, result.dexFileCount)
        assertEquals(1, result.nativeLibraryCount)
        assertTrue(result.integrityVerified)
        assertEquals(64, result.sha256.length)
        file.delete()
    }

    @Test
    fun findsSensitiveApiReferencesInsideDexContent() {
        val dex = validDex("Ldalvik/system/DexClassLoader;".toByteArray())

        val result = ApkArchiveAnalyzer.analyze(
            createApkArchive("classes.dex" to dex)
        )

        assertTrue(result.codeIndicators.contains("تحميل كود ديناميكي"))
    }

    @Test
    fun flagsInvalidDexHeaderAndMissingDexFiles() {
        val invalid = ApkArchiveAnalyzer.analyze(
            createApkArchive("classes.dex" to ByteArray(20))
        )
        assertFalse(invalid.integrityVerified)
        assertTrue(invalid.warnings.any { it.contains("ترويسة") })

        val noDex = ApkArchiveAnalyzer.analyze(
            createApkArchive("assets/data.bin" to byteArrayOf(8, 9, 10))
        )
        assertEquals(0, noDex.dexFileCount)
        assertTrue(noDex.warnings.any { it.contains("DEX") })
    }

    @Test
    fun flagsPathTraversalEntries() {
        val result = ApkArchiveAnalyzer.analyze(
            createApkArchive("../outside.txt" to byteArrayOf(1))
        )

        assertTrue(result.warnings.any { it.contains("مسار") })
    }

    private fun createApkArchive(vararg entries: Pair<String, ByteArray>): File {
        val file = File.createTempFile("msi-apk-analysis-", ".apk")
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return file
    }

    private fun validDex(extra: ByteArray = ByteArray(0)): ByteArray {
        val payload = "DEX_CONTENT".toByteArray()
        val bytes = ByteArray(112 + payload.size + extra.size)
        val magic = byteArrayOf(
            'd'.code.toByte(),
            'e'.code.toByte(),
            'x'.code.toByte(),
            '\\n'.code.toByte(),
            '0'.code.toByte(),
            '3'.code.toByte(),
            '9'.code.toByte(),
            0
        )
        System.arraycopy(magic, 0, bytes, 0, magic.size)
        putInt(bytes, 32, bytes.size)
        putInt(bytes, 36, 112)
        putInt(bytes, 40, 0x12345678)
        System.arraycopy(payload, 0, bytes, 112, payload.size)
        System.arraycopy(extra, 0, bytes, 112 + payload.size, extra.size)
        return bytes
    }

    private fun putInt(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = value.toByte()
        bytes[offset + 1] = (value ushr 8).toByte()
        bytes[offset + 2] = (value ushr 16).toByte()
        bytes[offset + 3] = (value ushr 24).toByte()
    }
}
