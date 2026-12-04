package com.msi.inspector.data.apk

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.msi.inspector.domain.model.ApkInspectionResult
import com.msi.inspector.domain.model.ApkSystemPackageStatus
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AndroidApkInspector(context: Context) {
    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager

    suspend fun inspect(uri: Uri): ApkInspectionResult = withContext(Dispatchers.IO) {
        val fileName = displayName(uri).ifBlank { "selected.apk" }

        val directory = File(appContext.cacheDir, "apk-scan").apply { mkdirs() }
        directory.listFiles()
            ?.filter { it.isFile && it.lastModified() < System.currentTimeMillis() - CACHE_RETENTION_MS }
            ?.forEach { it.delete() }
        val cachedFile = File.createTempFile("msi-inspect-", ".apk", directory)

        try {
            copyBounded(uri, cachedFile)
            val containsManifest = try {
                ZipFile(cachedFile).use { it.getEntry("AndroidManifest.xml") != null }
            } catch (_: Exception) {
                throw IllegalArgumentException("الملف المحدد ليس أرشيف APK صالحًا أو أن بنيته تالفة.")
            }
            if (!containsManifest) {
                throw IllegalArgumentException("لم يتم العثور على AndroidManifest داخل الملف. اختر APK وليس ZIP أو AAB.")
            }
            val archive = try {
                ApkArchiveAnalyzer.analyze(cachedFile)
            } catch (_: Exception) {
                throw IllegalArgumentException("تعذر تحليل ملفات APK الداخلية. قد يكون الملف تالفًا أو غير مدعوم.")
            }
            val packageInfo = packageManager.getPackageArchiveInfo(
                cachedFile.absolutePath,
                packageInfoFlags()
            ) ?: throw IllegalArgumentException(
                "الملف ليس حزمة APK قابلة للقراءة بواسطة Android، أو أن Manifest تالف."
            )

            val applicationInfo = packageInfo.applicationInfo
                ?: throw IllegalArgumentException("ملف APK لا يحتوي على بيانات تطبيق قابلة للقراءة.")
            applicationInfo.sourceDir = cachedFile.absolutePath
            applicationInfo.publicSourceDir = cachedFile.absolutePath

            val requested = packageInfo.requestedPermissions.orEmpty().distinct()
            val dangerous = mutableListOf<String>()
            val unclassified = mutableListOf<String>()
            requested.forEach { permission ->
                val protection = runCatching {
                    packageManager.getPermissionInfo(permission, 0).protectionLevel and
                        PermissionInfo.PROTECTION_MASK_BASE
                }.getOrNull()
                when (protection) {
                    PermissionInfo.PROTECTION_DANGEROUS -> dangerous += permission
                    null -> unclassified += permission
                }
            }

            val exportedComponents = exportedComponents(packageInfo)
            val unprotectedComponents = exportedComponents
                .filter { it.permission.isNullOrBlank() }
                .map { "${it.kind}: ${it.name}" }

            val targetSdk = applicationInfo.targetSdkVersion
            val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
            val cleartextTraffic = targetSdk < Build.VERSION_CODES.P ||
                applicationInfo.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC != 0
            val signingFingerprint = signingCertificate(packageInfo)
            val systemPackageStatus = installedSystemPackageStatus(packageInfo)
            val isVerifiedSystemPackage =
                systemPackageStatus == ApkSystemPackageStatus.VERIFIED_SIGNATURE

            val warnings = buildList {
                addAll(
                    if (isVerifiedSystemPackage) {
                        archive.warnings.filterNot {
                            it.contains("مراجع إلى واجهات Android حساسة")
                        }
                    } else {
                        archive.warnings
                    }
                )
                when (systemPackageStatus) {
                    ApkSystemPackageStatus.VERIFIED_SIGNATURE ->
                        add("تمت مطابقة الملف مع تطبيق نظام مثبت عبر سلسلة شهادة التوقيع.")
                    ApkSystemPackageStatus.SIGNATURE_MISMATCH ->
                        add("اسم الحزمة يطابق تطبيق نظام مثبتًا، لكن شهادة التوقيع مختلفة؛ لم تتم مطابقة هوية النظام.")
                    ApkSystemPackageStatus.SIGNATURE_UNAVAILABLE ->
                        add("وُجد تطبيق نظام بالاسم نفسه، لكن تعذر التحقق من تطابق شهادة التوقيع.")
                    ApkSystemPackageStatus.NOT_INSTALLED_SYSTEM -> Unit
                }
                if (!archive.integrityVerified) {
                    add("لم يتم تأكيد سلامة كل عناصر ZIP؛ لا تثبّت الملف اعتمادًا على هذا الفحص وحده.")
                }
                if (debuggable) add("علامة debuggable مفعّلة في ملف التطبيق.")
                if (dangerous.isNotEmpty() && !isVerifiedSystemPackage) {
                    add("يطلب الملف ${dangerous.size} صلاحية مصنفة حساسة من Android.")
                } else if (dangerous.isNotEmpty()) {
                    add("صلاحيات الوصول الحساسة هنا ضمن تطبيق نظام تمت مطابقة توقيعه؛ لا تُعد خطرًا منفردًا.")
                }
                if (unclassified.isNotEmpty()) {
                    add("تعذر تصنيف ${unclassified.size} صلاحية على هذا الجهاز.")
                }
                if (cleartextTraffic) {
                    add("إعداد Manifest أو مستوى Android المستهدف يشير إلى أن HTTP غير المشفر قد يكون مسموحًا.")
                }
                if (signingFingerprint == null) add("تعذر استخراج بصمة شهادة التوقيع.")
                if (targetSdk < 28) {
                    add("يستهدف التطبيق مستوى Android قديمًا نسبيًا؛ راجع توافقه وتحديثاته.")
                }
                if (unprotectedComponents.isNotEmpty() && !isVerifiedSystemPackage) {
                    add("يحتوي الملف على ${unprotectedComponents.size} مكوّنًا مصدّرًا دون صلاحية حماية معلنة؛ راجع الحاجة إلى إتاحته.")
                } else if (unprotectedComponents.isNotEmpty()) {
                    add("المكونات المصدّرة جزء من تطبيق نظام مطابق؛ تُعرض كمعلومة ولا تُصنف خطرًا تلقائيًا.")
                }
                if (isEmpty()) add("لم تظهر مؤشرات المراجعة المحددة في هذا الفحص.")
            }

            ApkInspectionResult(
                cachedFile = cachedFile,
                fileName = fileName,
                fileSizeBytes = cachedFile.length(),
                fileSha256 = archive.sha256,
                appName = runCatching { applicationInfo.loadLabel(packageManager).toString() }
                    .getOrDefault(packageInfo.packageName),
                packageName = packageInfo.packageName,
                versionName = packageInfo.versionName ?: "غير متاح",
                targetSdk = targetSdk,
                isDebuggable = debuggable,
                mayAllowCleartextTraffic = cleartextTraffic,
                requestedPermissions = requested,
                dangerousPermissions = dangerous,
                unclassifiedPermissions = unclassified,
                signerSha256 = signingFingerprint,
                archiveEntryCount = archive.entryCount,
                dexFileCount = archive.dexFileCount,
                nativeLibraryCount = archive.nativeLibraryCount,
                archiveIntegrityVerified = archive.integrityVerified,
                exportedComponentCount = exportedComponents.size,
                unprotectedExportedComponents = unprotectedComponents,
                codeIndicators = archive.codeIndicators,
                warnings = warnings.distinct(),
                systemPackageStatus = systemPackageStatus
            )
        } catch (error: Exception) {
            cachedFile.delete()
            throw error
        }
    }

    private fun installedSystemPackageStatus(
        scannedPackageInfo: PackageInfo
    ): ApkSystemPackageStatus {
        val installedApplication = runCatching {
            packageManager.getApplicationInfo(scannedPackageInfo.packageName, 0)
        }.getOrNull() ?: return ApkSystemPackageStatus.NOT_INSTALLED_SYSTEM

        val systemFlags = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
        if (installedApplication.flags and systemFlags == 0) {
            return ApkSystemPackageStatus.NOT_INSTALLED_SYSTEM
        }

        val installedPackageInfo = runCatching {
            packageManager.getPackageInfo(scannedPackageInfo.packageName, packageInfoFlags())
        }.getOrNull() ?: return ApkSystemPackageStatus.SIGNATURE_UNAVAILABLE

        val scannedSigners = signingCertificateHistoryDigests(scannedPackageInfo)
        val installedSigners = signingCertificateHistoryDigests(installedPackageInfo)
        if (scannedSigners.isEmpty() || installedSigners.isEmpty()) {
            return ApkSystemPackageStatus.SIGNATURE_UNAVAILABLE
        }

        return if (scannedSigners.intersect(installedSigners).isNotEmpty()) {
            ApkSystemPackageStatus.VERIFIED_SIGNATURE
        } else {
            ApkSystemPackageStatus.SIGNATURE_MISMATCH
        }
    }

    @Suppress("DEPRECATION")
    private fun signingCertificateHistoryDigests(packageInfo: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = packageInfo.signingInfo
            (signingInfo?.apkContentsSigners.orEmpty().toList() +
                signingInfo?.signingCertificateHistory.orEmpty().toList()).distinct()
        } else {
            packageInfo.signatures?.toList().orEmpty()
        }
        return signatures.map { signature ->
            val digest = MessageDigest.getInstance("SHA-256")
            digest.digest(signature.toByteArray())
                .joinToString("") { byte -> "%02X".format(byte) }
        }.toSet()
    }

    private data class ExportedComponent(
        val kind: String,
        val name: String,
        val permission: String?
    )

    private fun exportedComponents(packageInfo: PackageInfo): List<ExportedComponent> =
        buildList {
            packageInfo.activities.orEmpty().filter { it.exported }.forEach {
                add(ExportedComponent("Activity", it.name, it.permission))
            }
            packageInfo.services.orEmpty().filter { it.exported }.forEach {
                add(ExportedComponent("Service", it.name, it.permission))
            }
            packageInfo.receivers.orEmpty().filter { it.exported }.forEach {
                add(ExportedComponent("Receiver", it.name, it.permission))
            }
            packageInfo.providers.orEmpty().filter { it.exported }.forEach {
                add(ExportedComponent("Provider", it.name, it.readPermission ?: it.writePermission))
            }
        }

    private fun displayName(uri: Uri): String {
        val name = runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index) else null
                } else null
            }
        }.getOrNull()
        return name?.takeIf(String::isNotBlank)
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf(String::isNotBlank)
            ?: "selected.apk"
    }

    private fun copyBounded(uri: Uri, destination: File) {
        val input = appContext.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("تعذر فتح ملف APK المحدد.")
        var total = 0L
        input.use { source ->
            FileOutputStream(destination).use { target ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_APK_SIZE_BYTES) {
                        throw IllegalArgumentException("حجم الملف أكبر من الحد المدعوم لفحص APK.")
                    }
                    target.write(buffer, 0, count)
                }
                target.flush()
            }
        }
        if (total == 0L) throw IllegalArgumentException("ملف APK فارغ.")
    }

    @Suppress("DEPRECATION")
    private fun packageInfoFlags(): Int {
        val common = PackageManager.GET_META_DATA or
            PackageManager.GET_PERMISSIONS or
            PackageManager.GET_ACTIVITIES or
            PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or
            PackageManager.GET_PROVIDERS

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            common or PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            common or PackageManager.GET_SIGNATURES
        }
    }

    @Suppress("DEPRECATION")
    private fun signingCertificate(packageInfo: PackageInfo): String? {
        val certificates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.apkContentsSigners?.toList().orEmpty()
        } else {
            packageInfo.signatures?.toList().orEmpty()
        }
        if (certificates.isEmpty()) return null
        val digest = MessageDigest.getInstance("SHA-256")
        return certificates.joinToString(System.lineSeparator()) { certificate ->
            digest.digest(certificate.toByteArray())
                .joinToString("") { byte -> "%02X".format(byte) }
        }
    }

    companion object {
        private const val MAX_APK_SIZE_BYTES = 512L * 1024L * 1024L
        private const val CACHE_RETENTION_MS = 48L * 60L * 60L * 1000L
    }
}
