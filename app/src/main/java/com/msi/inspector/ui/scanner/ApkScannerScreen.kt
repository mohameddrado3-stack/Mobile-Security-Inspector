package com.msi.inspector.ui.scanner

import android.content.ClipData
import android.content.Context
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.msi.inspector.data.apk.AndroidApkInspector
import com.msi.inspector.data.history.SecurityInspectionHistoryStore
import com.msi.inspector.design.components.MsiCard
import com.msi.inspector.design.components.MsiSectionHeading
import com.msi.inspector.design.components.MsiStatusChip
import com.msi.inspector.domain.analyzer.ApkRiskBand
import com.msi.inspector.domain.analyzer.ApkRiskEvaluator
import com.msi.inspector.domain.model.ApkSystemPackageStatus
import com.msi.inspector.domain.model.ApkInspectionResult
import kotlinx.coroutines.launch
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.Date

@Composable
fun ApkScannerScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val inspector = remember(context) { AndroidApkInspector(context) }
    val historyStore = remember(context) { SecurityInspectionHistoryStore(context) }
    var recentHistory by remember { mutableStateOf(historyStore.load(SecurityInspectionHistoryStore.TYPE_APK)) }
    var result by remember { mutableStateOf<ApkInspectionResult?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            result = null
            error = null
            scanning = true
            scope.launch {
                try {
                    val inspected = inspector.inspect(uri)
                    result = inspected
                    val assessment = ApkRiskEvaluator.evaluate(inspected)
                    historyStore.record(
                        type = SecurityInspectionHistoryStore.TYPE_APK,
                        target = inspected.packageName,
                        verdict = assessment.label,
                        score = assessment.score.takeIf {
                            assessment.band != ApkRiskBand.INTEGRITY_UNVERIFIED
                        }
                    )
                    recentHistory = historyStore.load(SecurityInspectionHistoryStore.TYPE_APK)
                } catch (exception: Exception) {
                    error = exception.localizedMessage?.takeIf(String::isNotBlank)
                        ?: "تعذر فحص الملف المحدد."
                } finally {
                    scanning = false
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MsiSectionHeading("فحص ملف APK")
        MsiCard {
            Text("اختر ملف APK من ملفات الجهاز.", style = MaterialTheme.typography.bodyMedium)
            Button(
                onClick = { picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !scanning
            ) {
                Text(if (scanning) "جارٍ الفحص..." else "اختيار ملف APK")
            }
            if (scanning) {
                Text(
                    "الحد الأقصى لحجم الملف 512 ميجابايت.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
        }

        if (recentHistory.isNotEmpty()) {
            MsiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("آخر فحوص APK", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = {
                        historyStore.clear(SecurityInspectionHistoryStore.TYPE_APK)
                        recentHistory = emptyList()
                    }) {
                        Text("مسح")
                    }
                }
                recentHistory.take(5).forEach { entry ->
                    Text(entry.target, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        buildString {
                            append(entry.verdict)
                            entry.score?.let { append(" • $it/100") }
                            append(" • ")
                            append(SimpleDateFormat("dd/MM HH:mm", Locale.ROOT).format(Date(entry.scannedAt)))
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        result?.let { report ->
            val assessment = remember(report) { ApkRiskEvaluator.evaluate(report) }
            val assessmentColor = when (assessment.band) {
                ApkRiskBand.LOW_INDICATORS -> MaterialTheme.colorScheme.primary
                ApkRiskBand.REVIEW -> MaterialTheme.colorScheme.tertiary
                ApkRiskBand.HIGH_INDICATORS,
                ApkRiskBand.INTEGRITY_UNVERIFIED -> MaterialTheme.colorScheme.error
            }
            val verifiedSystem = report.systemPackageStatus ==
                ApkSystemPackageStatus.VERIFIED_SIGNATURE

            MsiCard {
                Text("نتيجة الفحص", style = MaterialTheme.typography.titleMedium)
                MsiStatusChip(assessment.label, assessmentColor)
                Text(
                    if (assessment.band == ApkRiskBand.INTEGRITY_UNVERIFIED) "—" else "${assessment.score}/100",
                    color = assessmentColor,
                    style = MaterialTheme.typography.headlineMedium
                )
                if (verifiedSystem) {
                    MsiStatusChip("تطبيق نظام • التوقيع مطابق", MaterialTheme.colorScheme.primary)
                } else if (report.systemPackageStatus == ApkSystemPackageStatus.SIGNATURE_MISMATCH) {
                    MsiStatusChip("توقيع مختلف عن تطبيق النظام المثبت", MaterialTheme.colorScheme.tertiary)
                } else if (report.systemPackageStatus == ApkSystemPackageStatus.SIGNATURE_UNAVAILABLE) {
                    MsiStatusChip("تعذر التحقق من هوية تطبيق النظام", MaterialTheme.colorScheme.tertiary)
                }
                Text(report.appName, style = MaterialTheme.typography.headlineSmall)
                DetailRow("اسم الحزمة", report.packageName)
                DetailRow("الإصدار", report.versionName)
                DetailRow("Android المستهدف", report.targetSdk.toString())
                DetailRow("حجم الملف", formatBytes(report.fileSizeBytes))
                DetailRow("صلاحيات Manifest", report.requestedPermissions.size.toString())
                DetailRow("صلاحيات حساسة", report.dangerousPermissions.size.toString())
                DetailRow("Debuggable", if (report.isDebuggable) "مفعّل" else "غير مفعّل")
                DetailRow(
                    "اتصالات HTTP",
                    if (report.mayAllowCleartextTraffic) "قد تكون مسموحة وفق مستوى الاستهداف وManifest" else "لا تظهر كمسموحة في البيانات المتاحة"
                )
                DetailRow("SHA-256 للملف", report.fileSha256)
                DetailRow("SHA-256 للتوقيع", report.signerSha256 ?: "غير متاح")
                DetailRow("عناصر الأرشيف", report.archiveEntryCount.toString())
                DetailRow("ملفات DEX", report.dexFileCount.toString())
                DetailRow("مكتبات Native", report.nativeLibraryCount.toString())
                DetailRow(
                    "سلامة عناصر ZIP",
                    if (report.archiveIntegrityVerified) "اجتازت فحص CRC وبنية DEX الأساسية"
                    else "تعذر تأكيد سلامة جميع العناصر"
                )
                DetailRow("المكونات المصدّرة", report.exportedComponentCount.toString())
                DetailRow(
                    if (verifiedSystem) "مكونات نظام مصدّرة" else "مكونات مصدّرة دون حماية",
                    if (verifiedSystem) report.exportedComponentCount.toString()
                    else report.unprotectedExportedComponents.size.toString()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("SHA-256", report.fileSha256))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("نسخ البصمة")
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://www.virustotal.com/gui/file/${report.fileSha256}")
                                    )
                                )
                            }.onFailure {
                                error = "تعذر فتح فحص السمعة الخارجي."
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("بحث خارجي بالبصمة")
                    }
                }
                OutlinedButton(
                    onClick = {
                        val shareText = buildString {
                            appendLine("MSI • تقرير فحص APK")
                            appendLine("التطبيق: ${report.appName}")
                            appendLine("الحزمة: ${report.packageName}")
                            appendLine("الإصدار: ${report.versionName}")
                            appendLine("النتيجة: ${assessment.label} (${assessment.score}/100)")
                            appendLine("SHA-256: ${report.fileSha256}")
                            assessment.findings.forEach { appendLine("• $it") }
                            appendLine("النتيجة مؤشرات ساكنة وليست ضمانًا للسلامة.")
                        }
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    },
                                    "مشاركة تقرير MSI"
                                )
                            )
                        }.onFailure { error = "تعذرت مشاركة التقرير." }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("مشاركة التقرير")
                }
            }

            MsiCard {
                Text("أسباب التقييم", style = MaterialTheme.typography.titleMedium)
                assessment.findings.forEach { finding ->
                    Text(finding, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    "الصلاحيات الحساسة وحدها لا ترفع درجة الخطر. والنتيجة لا تثبت أن الملف آمن أو ضار.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            MsiCard {
                Text("مؤشرات إضافية", style = MaterialTheme.typography.titleMedium)
                report.warnings.forEach { warning ->
                    Text(
                        "• $warning",
                        color = MaterialTheme.colorScheme.tertiary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    "النتيجة مبنية على محتويات الملف ولا تضمن سلامته أثناء التشغيل.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (report.codeIndicators.isNotEmpty()) {
                MsiCard {
                    Text("مراجع برمجية حساسة داخل DEX", style = MaterialTheme.typography.titleMedium)
                    report.codeIndicators.forEach { indicator ->
                        Text(
                            indicator,
                            color = MaterialTheme.colorScheme.tertiary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        "وجود هذه المراجع ليس دليلًا منفردًا على الضرر؛ يجب تفسيرها مع وظيفة التطبيق ومصدره.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (report.unprotectedExportedComponents.isNotEmpty()) {
                MsiCard {
                    Text(
                        if (verifiedSystem) "مكونات تطبيق النظام المصدّرة"
                        else "مكوّنات Manifest المصدّرة دون حماية",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (verifiedSystem) {
                        Text(
                            "تمت مطابقة توقيع هذا الملف مع تطبيق النظام المثبت؛ تُعرض هذه المكونات للسياق ولا تُصنف خطرًا تلقائيًا.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    report.unprotectedExportedComponents.forEach { component ->
                        Text(component, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (report.requestedPermissions.isNotEmpty()) {
                MsiCard {
                    Text("كل الصلاحيات المعلنة في Manifest", style = MaterialTheme.typography.titleMedium)
                    report.requestedPermissions.forEach { permission ->
                        val isDangerous = permission in report.dangerousPermissions
                        Text(
                            if (isDangerous) "$permission • حساسة" else permission,
                            color = if (isDangerous && !verifiedSystem) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (report.dangerousPermissions.isNotEmpty()) {
                MsiCard {
                    Text(
                        if (verifiedSystem) "صلاحيات حساسة معلنة من تطبيق النظام"
                        else "الصلاحيات الحساسة المطلوبة",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (verifiedSystem) {
                        Text(
                            "تم التحقق من توقيع تطبيق النظام؛ هذه الصلاحيات لا ترفع درجة الخطر بمفردها.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    report.dangerousPermissions.forEach { permission ->
                        Text(permission, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (report.unclassifiedPermissions.isNotEmpty()) {
                MsiCard {
                    Text("صلاحيات تعذر تصنيفها", style = MaterialTheme.typography.titleMedium)
                    report.unclassifiedPermissions.forEach { permission ->
                        Text(permission, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            MsiCard {
                Text("الخطوة التالية", style = MaterialTheme.typography.titleMedium)
                Text(
                    "لو قررت المتابعة، سيفتح MSI مثبّت Android الرسمي. راجع تحذيرات النظام ومصدر الملف بنفسك؛ MSI لا يتجاوز فحص النظام أو موافقتك.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    onClick = {
                        runCatching {
                            val contentUri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                report.cachedFile
                            )
                            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(contentUri, "application/vnd.android.package-archive")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(installIntent)
                        }.onFailure {
                            error = "تعذر فتح مثبّت Android لهذا الملف. يمكنك الرجوع إلى مدير الملفات ومراجعته يدويًا."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("متابعة إلى مثبّت Android")
                }
                OutlinedButton(
                    onClick = {
                        report.cachedFile.delete()
                        result = null
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("إغلاق التقرير وحذف النسخة المؤقتة")
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Text(
        label,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelSmall
    )
    Text(value, style = MaterialTheme.typography.bodySmall)
}

private fun formatBytes(bytes: Long): String {
    val megabytes = bytes / (1024.0 * 1024.0)
    return String.format(Locale.ROOT, "%.1f MB", megabytes)
}
