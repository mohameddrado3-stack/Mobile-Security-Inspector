package com.msi.inspector.data.apk

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.Enumeration
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.Locale

data class ApkArchiveAnalysis(
    val sha256: String,
    val entryCount: Int,
    val dexFileCount: Int,
    val nativeLibraryCount: Int,
    val integrityVerified: Boolean,
    val codeIndicators: List<String>,
    val warnings: List<String>
)

object ApkArchiveAnalyzer {
    private const val MAX_ENTRIES = 20_000
    private const val MAX_TOTAL_EXPANDED_BYTES = 536_870_912L
    private const val DEX_HEADER_SIZE = 112
    private const val DEX_SCAN_TAIL_SIZE = 160

    private val codeIndicatorPatterns = linkedMapOf(
        "تشغيل أوامر نظام" to listOf(
            "Ljava/lang/Runtime;",
            "Ljava/lang/ProcessBuilder;"
        ),
        "تحميل كود ديناميكي" to listOf(
            "Ldalvik/system/DexClassLoader;",
            "Ldalvik/system/PathClassLoader;"
        ),
        "إرسال رسائل SMS" to listOf(
            "Landroid/telephony/SmsManager;"
        ),
        "خدمة إمكانية الوصول" to listOf(
            "Landroid/accessibilityservice/AccessibilityService;"
        ),
        "الوصول إلى الكاميرا أو التسجيل" to listOf(
            "Landroid/hardware/Camera;",
            "Landroid/media/MediaRecorder;"
        ),
        "الوصول إلى الموقع" to listOf(
            "Landroid/location/LocationManager;"
        )
    )

    fun analyze(file: File): ApkArchiveAnalysis {
        require(file.isFile && file.length() > 0L) { "ملف APK غير موجود أو فارغ." }

        val sha256 = calculateSha256(file)
        val warnings = linkedSetOf<String>()
        val indicators = linkedSetOf<String>()
        val entryNames = HashSet<String>()
        var entryCount = 0
        var dexCount = 0
        var nativeCount = 0
        var expandedTotal = 0L
        var integrityVerified = true

        ZipFile(file).use { zip ->
            val entries: Enumeration<out ZipEntry> = zip.entries()
            var expansionLimitReached = false
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                entryCount += 1
                if (entryCount > MAX_ENTRIES) {
                    warnings += "عدد عناصر الأرشيف تجاوز حد الفحص."
                    integrityVerified = false
                    break
                }

                val name = entry.name
                if (!entryNames.add(name)) {
                    warnings += "الأرشيف يحتوي على أسماء ملفات مكررة."
                    integrityVerified = false
                }
                if (isUnsafeArchivePath(name)) {
                    warnings += "تم العثور على مسار غير معتاد داخل الأرشيف."
                }

                val lowerName = name.lowercase(Locale.ROOT)
                val isDex = lowerName.matches(Regex("classes(\\d+)?\\.dex"))
                if (isDex) dexCount += 1
                if (lowerName.endsWith(".so")) nativeCount += 1
                if (entry.isDirectory) continue

                val declaredSize = entry.size
                if (declaredSize < 0L ||
                    declaredSize > MAX_TOTAL_EXPANDED_BYTES - expandedTotal
                ) {
                    warnings += "تجاوز الحجم المفكوك حد الفحص؛ لم تكتمل مراجعة الأرشيف."
                    integrityVerified = false
                    break
                }

                val crc = CRC32()
                val header = ByteArray(DEX_HEADER_SIZE)
                var headerSize = 0
                var previousTail = ByteArray(0)
                zip.getInputStream(entry).use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count.toLong() > MAX_TOTAL_EXPANDED_BYTES - expandedTotal) {
                            warnings += "تجاوز الحجم الفعلي المفكوك حد الفحص؛ لم تكتمل مراجعة الأرشيف."
                            integrityVerified = false
                            expansionLimitReached = true
                            break
                        }
                        crc.update(buffer, 0, count)
                        expandedTotal += count

                        if (isDex && headerSize < DEX_HEADER_SIZE) {
                            val copyCount = minOf(count, DEX_HEADER_SIZE - headerSize)
                            System.arraycopy(buffer, 0, header, headerSize, copyCount)
                            headerSize += copyCount
                        }

                        if (isDex) {
                            val combined = ByteArray(previousTail.size + count)
                            System.arraycopy(previousTail, 0, combined, 0, previousTail.size)
                            System.arraycopy(buffer, 0, combined, previousTail.size, count)
                            val chunkText = combined.toString(Charsets.ISO_8859_1)
                            codeIndicatorPatterns.forEach { (label, patterns) ->
                                if (patterns.any(chunkText::contains)) indicators += label
                            }
                            val tailLength = minOf(DEX_SCAN_TAIL_SIZE, combined.size)
                            previousTail = combined.copyOfRange(
                                combined.size - tailLength,
                                combined.size
                            )
                        }
                    }
                }

                if (expansionLimitReached) break

                if (entry.crc >= 0L && crc.value != entry.crc) {
                    warnings += "فشل التحقق من سلامة أحد عناصر الأرشيف."
                    integrityVerified = false
                } else if (entry.crc < 0L) {
                    integrityVerified = false
                }

                if (isDex && !hasValidDexHeader(header, headerSize, entry.size)) {
                    warnings += "ترويسة أحد ملفات DEX غير مكتملة أو غير متوافقة مع حجمه."
                    integrityVerified = false
                }
            }
        }

        if (dexCount == 0) warnings += "لم يتم العثور على ملف DEX داخل الحزمة."
        if (!integrityVerified && warnings.isEmpty()) {
            warnings += "تعذر تأكيد سلامة جميع عناصر الأرشيف."
        }
        if (indicators.isNotEmpty()) {
            warnings += "ظهرت مراجع إلى واجهات Android حساسة؛ وجودها وحده لا يثبت سلوكًا ضارًا."
        }

        return ApkArchiveAnalysis(
            sha256 = sha256,
            entryCount = entryCount,
            dexFileCount = dexCount,
            nativeLibraryCount = nativeCount,
            integrityVerified = integrityVerified,
            codeIndicators = indicators.toList(),
            warnings = warnings.toList()
        )
    }

    private fun calculateSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        BufferedInputStream(FileInputStream(file)).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02X".format(it) }
    }

    private fun isUnsafeArchivePath(name: String): Boolean {
        val normalized = name.replace('\\', '/')
        return normalized.startsWith("/") ||
            normalized.split('/').any { it == ".." } ||
            normalized.contains(":")
    }

    private fun hasValidDexHeader(header: ByteArray, size: Int, entrySize: Long): Boolean {
        if (size < DEX_HEADER_SIZE) return false
        if (header[0] != 'd'.code.toByte() ||
            header[1] != 'e'.code.toByte() ||
            header[2] != 'x'.code.toByte() ||
            header[3] != '\n'.code.toByte() ||
            header[7] != 0.toByte()
        ) return false

        val declaredFileSize = readLittleEndianInt(header, 32)
        val declaredHeaderSize = readLittleEndianInt(header, 36)
        val endianTag = readLittleEndianInt(header, 40)
        return declaredFileSize.toLong() == entrySize &&
            declaredHeaderSize == DEX_HEADER_SIZE &&
            endianTag == 0x12345678
    }

    private fun readLittleEndianInt(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xff) or
            ((bytes[offset + 1].toInt() and 0xff) shl 8) or
            ((bytes[offset + 2].toInt() and 0xff) shl 16) or
            ((bytes[offset + 3].toInt() and 0xff) shl 24)
}
