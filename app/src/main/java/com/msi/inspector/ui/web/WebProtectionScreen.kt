package com.msi.inspector.ui.web

import android.content.ClipboardManager
import android.content.Intent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.net.http.SslError
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.SafeBrowsingResponseCompat
import androidx.webkit.WebResourceErrorCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewClientCompat
import androidx.webkit.WebViewFeature
import com.msi.inspector.data.history.SecurityInspectionHistoryStore
import com.msi.inspector.design.components.MsiCard
import com.msi.inspector.design.components.MsiSectionHeading
import com.msi.inspector.design.components.MsiStatusChip
import com.msi.inspector.domain.web.WebLinkAnalysis
import com.msi.inspector.domain.web.WebLinkAnalyzer

@Composable
fun WebProtectionScreen(
    address: String,
    onAddressChanged: (String) -> Unit
) {
    val context = LocalContext.current
    val historyStore = remember(context) { SecurityInspectionHistoryStore(context) }
    var recentHistory by remember { mutableStateOf(historyStore.load(SecurityInspectionHistoryStore.TYPE_WEB)) }
    var analysis by remember { mutableStateOf<WebLinkAnalysis?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var safeBrowsingReady by remember { mutableStateOf(false) }
    var browserVisible by remember { mutableStateOf(false) }
    var loadedUrl by remember { mutableStateOf("") }
    var pageLoading by remember { mutableStateOf(false) }
    var pageThreat by remember { mutableStateOf(false) }
    var pageStatus by remember { mutableStateOf("أدخل رابطًا لتحليله.") }
    var pageRiskScore by remember { mutableIntStateOf(0) }
    var pageFindings by remember { mutableStateOf<List<String>>(emptyList()) }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val latestWebView by rememberUpdatedState(webView)

    val qrPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                pageStatus = "جارٍ قراءة رمز QR..."
                val extracted = runCatching { readQrCode(context, uri) }.getOrNull()
                if (extracted.isNullOrBlank()) {
                    pageStatus = "لم يتم العثور على رمز QR صالح في الصورة."
                } else {
                    onAddressChanged(extracted.trim())
                    analysis = null
                    pageThreat = false
                    pageRiskScore = 0
                    pageFindings = emptyList()
                    pageStatus = "تم استخراج المحتوى؛ حلّله قبل فتحه."
                }
            }
        }
    }

    val safeBrowsingSupported = remember {
        WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE) &&
            WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_HIT) &&
            WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_RESPONSE_BACK_TO_SAFETY)
    }

    LaunchedEffect(safeBrowsingSupported) {
        if (safeBrowsingSupported) {
            WebViewCompat.startSafeBrowsing(context) { initialized ->
                safeBrowsingReady = initialized
                if (!initialized) pageStatus = "تعذر تهيئة الحماية الآمنة."
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            latestWebView?.let { view ->
                runCatching {
                    view.stopLoading()
                    view.webViewClient = android.webkit.WebViewClient()
                    view.webChromeClient = null
                    view.removeAllViews()
                    view.destroy()
                }
            }
            webView = null
        }
    }

    val currentAnalysis = analysis

    fun analyzeAddress() {
        val parsed = WebLinkAnalyzer.analyze(address)
        analysis = parsed
        if (parsed.normalizedUrl != null && !parsed.host.isNullOrBlank()) {
            val score = parsed.riskScore
            val label = when {
                score >= 65 -> "مؤشرات مرتفعة"
                score >= 12 -> "يحتاج مراجعة"
                else -> "مؤشرات منخفضة"
            }
            historyStore.record(
                type = SecurityInspectionHistoryStore.TYPE_WEB,
                target = parsed.host,
                verdict = label,
                score = score
            )
            recentHistory = historyStore.load(SecurityInspectionHistoryStore.TYPE_WEB)
        }
    }

    fun shareLinkReport(report: WebLinkAnalysis, score: Int, label: String) {
        val shareText = buildString {
            appendLine("MSI • تقرير فحص رابط")
            appendLine("النطاق: ${report.host ?: "غير متاح"}")
            appendLine("النتيجة: $label")
            appendLine("الدرجة الإرشادية: $score/100")
            report.findings.forEach { appendLine("• $it") }
            pageFindings.forEach { appendLine("• $it") }
            appendLine("النتيجة لا تضمن سلامة الموقع؛ اكتشاف التهديد المعروف منفصل عن المؤشرات الشكلية.")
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
        }.onFailure {
            pageStatus = "تعذرت مشاركة التقرير."
        }
    }

    fun closeBrowser() {
        webView?.let { view ->
            runCatching {
                view.stopLoading()
                view.webViewClient = android.webkit.WebViewClient()
                view.webChromeClient = null
                view.removeAllViews()
                view.destroy()
            }
        }
        webView = null
        browserVisible = false
        pageLoading = false
    }

    fun openAddress() {
        val parsed = WebLinkAnalyzer.analyze(address)
        analysis = parsed
        val url = parsed.normalizedUrl
        if (url.isNullOrBlank()) {
            pageStatus = "تعذر تحليل الرابط."
            browserVisible = false
            return
        }
        if (!safeBrowsingSupported || !safeBrowsingReady) {
            pageStatus = "الحماية الآمنة لم تكتمل تهيئتها."
            return
        }
        if (!url.startsWith("https://", ignoreCase = true)) {
            pageStatus = "تم رفض الرابط لأنه لا يستخدم HTTPS."
            return
        }
        pageThreat = false
        pageRiskScore = 0
        pageFindings = emptyList()
        pageStatus = "جارٍ فتح الصفحة."
        loadedUrl = url
        if (webView != null) {
            webView?.loadUrl(url)
        } else {
            browserVisible = true
        }
    }

    val linkScore = currentAnalysis?.riskScore ?: 0
    val combinedScore = maxOf(linkScore, pageRiskScore)
    val invalidLink = currentAnalysis != null && currentAnalysis.normalizedUrl == null
    val verdictText = when {
        invalidLink -> "رابط غير صالح"
        pageThreat -> "تهديد معروف"
        combinedScore >= 65 -> "مؤشرات مرتفعة"
        combinedScore >= 12 -> "يحتاج مراجعة"
        else -> "مؤشرات منخفضة"
    }
    val verdictColor = when {
        invalidLink -> MaterialTheme.colorScheme.tertiary
        pageThreat || combinedScore >= 65 -> MaterialTheme.colorScheme.error
        combinedScore >= 12 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    BackHandler(enabled = browserVisible) {
        if (webView?.canGoBack() == true) webView?.goBack() else closeBrowser()
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            modifier = if (browserVisible) Modifier.fillMaxWidth()
            else Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (browserVisible) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = ::closeBrowser) {
                        Text("×", style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.error)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(Uri.parse(loadedUrl).host ?: "المتصفح المحمي",
                            style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text("اتصال HTTPS محمي", color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(onClick = { if (webView?.canGoBack() == true) webView?.goBack() },
                        enabled = webView?.canGoBack() == true) { Text("رجوع") }
                    OutlinedButton(onClick = { webView?.reload() },
                        enabled = webView != null && !pageLoading) { Text("تحديث") }
                }
                if (pageLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
            MsiSectionHeading("حماية الويب")
            MsiCard {
                OutlinedTextField(
                    value = address,
                    onValueChange = {
                        onAddressChanged(it)
                        analysis = null
                        pageThreat = false
                        pageRiskScore = 0
                        pageFindings = emptyList()
                        pageStatus = "حلّل الرابط بعد تغييره."
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("الرابط") },
                    placeholder = { Text("https://example.com") },
                    maxLines = 2
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = ::analyzeAddress,
                        modifier = Modifier.weight(1f),
                        enabled = address.isNotBlank()
                    ) {
                        Text("تحليل")
                    }
                    OutlinedButton(
                        onClick = ::openAddress,
                        modifier = Modifier.weight(1f),
                        enabled = address.isNotBlank() && safeBrowsingReady
                    ) {
                        Text("فتح محمي")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val copied = runCatching {
                                clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                                    ?.getItemAt(0)?.coerceToText(context)?.toString()
                            }.getOrNull()
                            if (copied.isNullOrBlank()) {
                                pageStatus = "الحافظة لا تحتوي على نص."
                            } else {
                                onAddressChanged(copied.trim())
                                analysis = null
                                pageThreat = false
                                pageRiskScore = 0
                                pageFindings = emptyList()
                                pageStatus = "تم لصق النص؛ حلّله قبل الفتح."
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("لصق من الحافظة")
                    }
                    OutlinedButton(
                        onClick = { qrPicker.launch("image/*") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("فحص QR من صورة")
                    }
                }
                currentAnalysis?.let { report ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MsiStatusChip(verdictText, verdictColor)
                        Text(
                            if (report.normalizedUrl == null) "—" else "${report.riskScore}/100",
                            color = verdictColor,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Text("النطاق: ${report.host ?: "غير متاح"}", style = MaterialTheme.typography.bodyMedium)
                    report.findings.take(5).forEach { finding ->
                        Text(finding, style = MaterialTheme.typography.bodySmall)
                    }
                    if (report.normalizedUrl != null && !report.host.isNullOrBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Intent.ACTION_VIEW,
                                                Uri.parse("https://www.virustotal.com/gui/domain/${Uri.encode(report.host)}")
                                            )
                                        )
                                    }.onFailure { pageStatus = "تعذر فتح بحث السمعة الخارجي." }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("بحث سمعة النطاق")
                            }
                            OutlinedButton(
                                onClick = { shareLinkReport(report, combinedScore, verdictText) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("مشاركة التقرير")
                            }
                        }
                    }
                }
                if (!safeBrowsingSupported) {
                    Text(
                        "حدّث Android System WebView لتشغيل الحماية.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else if (!safeBrowsingReady) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            if (!browserVisible && recentHistory.isNotEmpty()) {
                MsiCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("آخر الروابط المفحوصة", style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(onClick = {
                            historyStore.clear(SecurityInspectionHistoryStore.TYPE_WEB)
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
            }
        }

        if (browserVisible) {
            MsiCard(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                ) {
                    val backgroundColor = android.graphics.Color.WHITE
                    key(webViewGeneration) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { viewContext ->
                                WebView(viewContext).apply {
                                    setBackgroundColor(backgroundColor)
                                    settings.apply {
                                        javaScriptEnabled = true
                                        domStorageEnabled = true
                                        allowFileAccess = false
                                        allowContentAccess = false
                                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                        setSupportMultipleWindows(false)
                                        javaScriptCanOpenWindowsAutomatically = false
                                        loadsImagesAutomatically = true
                                        loadWithOverviewMode = true
                                        useWideViewPort = true
                                    }
                                    WebSettingsCompat.setSafeBrowsingEnabled(settings, true)
                                    isVerticalScrollBarEnabled = true
                                    isHorizontalScrollBarEnabled = false
                                    webChromeClient = WebChromeClient()
                                    webViewClient = object : WebViewClientCompat() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView,
                                            request: WebResourceRequest
                                        ): Boolean = request.url.scheme?.lowercase() != "https"

                                        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                            pageLoading = true
                                            pageStatus = "جارٍ تحميل الصفحة."
                                            pageRiskScore = 0
                                            pageFindings = emptyList()
                                        }

                                        override fun onPageFinished(view: WebView, url: String?) {
                                            pageLoading = false
                                            pageStatus = "اكتمل تحميل الصفحة."
                                            val script = """
                                                (function() {
                                                  var forms = Array.prototype.slice.call(document.forms || []);
                                                  var passwords = document.querySelectorAll('input[type="password"]').length;
                                                  var insecure = forms.filter(function(form) {
                                                    try { return form.action && new URL(form.action, location.href).protocol === 'http:'; }
                                                    catch (e) { return true; }
                                                  }).length;
                                                  var external = forms.filter(function(form) {
                                                    try { return form.action && new URL(form.action, location.href).origin !== location.origin; }
                                                    catch (e) { return false; }
                                                  }).length;
                                                  return [passwords, forms.length, insecure, external].join(',');
                                                })()
                                            """.trimIndent()
                                            view.evaluateJavascript(script) { raw ->
                                                val values = raw?.trim('"')?.split(',').orEmpty()
                                                val passwords = values.getOrNull(0)?.toIntOrNull() ?: 0
                                                val forms = values.getOrNull(1)?.toIntOrNull() ?: 0
                                                val insecure = values.getOrNull(2)?.toIntOrNull() ?: 0
                                                val external = values.getOrNull(3)?.toIntOrNull() ?: 0
                                                pageFindings = buildList {
                                                    if (passwords > 0) add("الصفحة تحتوي على حقل كلمة مرور؛ تحقق من هوية النطاق قبل الإدخال.")
                                                    if (insecure > 0) add("يوجد نموذج يرسل البيانات عبر اتصال غير مشفر.")
                                                    if (external > 0) add("يوجد نموذج يرسل البيانات إلى نطاق مختلف.")
                                                    if (forms == 0) add("لم يتم العثور على نماذج إدخال.")
                                                }
                                                pageRiskScore = (
                                                    insecure * 40 +
                                                        external * 18 +
                                                        if (passwords > 0 && external > 0) 20 else 0
                                                    ).coerceAtMost(100)
                                            }
                                        }

                                        override fun onSafeBrowsingHit(
                                            view: WebView,
                                            request: WebResourceRequest,
                                            threatType: Int,
                                            callback: SafeBrowsingResponseCompat
                                        ) {
                                            pageThreat = true
                                            pageLoading = false
                                            pageRiskScore = 100
                                            pageStatus = "تم حظر تهديد معروف: ${threatLabel(threatType)}."
                                            pageFindings = listOf("اكتشف Safe Browsing تهديدًا وأعاد العارض إلى الأمان.")
                                            callback.backToSafety(true)
                                        }

                                        override fun onReceivedError(
                                            view: WebView,
                                            request: WebResourceRequest,
                                            error: WebResourceErrorCompat
                                        ) {
                                            if (request.isForMainFrame) {
                                                pageLoading = false
                                                pageStatus = "تعذر تحميل الصفحة: ${error.description}."
                                            }
                                        }

                                        override fun onReceivedSslError(
                                            view: WebView,
                                            handler: SslErrorHandler,
                                            error: SslError
                                        ) {
                                            pageLoading = false
                                            pageThreat = false
                                            pageRiskScore = 55
                                            pageStatus = "شهادة HTTPS غير موثوقة؛ تم إلغاء الاتصال. لا يعني ذلك وحده أن الصفحة برمجية ضارة."
                                            handler.cancel()
                                        }

                                        override fun onRenderProcessGone(
                                            view: WebView,
                                            detail: android.webkit.RenderProcessGoneDetail
                                        ): Boolean {
                                            pageLoading = false
                                            pageStatus = "توقف محرك عرض الصفحة؛ افتح العارض مرة أخرى."
                                            webView = null
                                            browserVisible = false
                                            runCatching { view.destroy() }
                                            webViewGeneration += 1
                                            return true
                                        }
                                    }
                                    webView = this
                                    loadUrl(loadedUrl)
                                }
                            }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text(pageStatus, modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                    if (pageLoading) {
                        OutlinedButton(onClick = { webView?.stopLoading(); pageLoading = false }) {
                            Text("إيقاف")
                        }
                    }
                }
                pageFindings.forEach { finding ->
                    Text(finding, style = MaterialTheme.typography.bodySmall)
                }
                if (pageThreat) {
                    MsiStatusChip("تم حظر التهديد", MaterialTheme.colorScheme.error)
                } else if (pageRiskScore >= 65) {
                    MsiStatusChip("مؤشرات صفحة مرتفعة", MaterialTheme.colorScheme.error)
                } else if (pageRiskScore > 0) {
                    MsiStatusChip("مراجعة محتوى الصفحة", MaterialTheme.colorScheme.tertiary)
                }
            }
        }
    }
}

private fun threatLabel(threatType: Int): String = when (threatType) {
    android.webkit.WebViewClient.SAFE_BROWSING_THREAT_MALWARE -> "برمجية ضارة"
    android.webkit.WebViewClient.SAFE_BROWSING_THREAT_PHISHING -> "تصيّد"
    android.webkit.WebViewClient.SAFE_BROWSING_THREAT_UNWANTED_SOFTWARE -> "برنامج غير مرغوب فيه"
    android.webkit.WebViewClient.SAFE_BROWSING_THREAT_BILLING -> "تهديد متعلق بالفوترة"
    else -> "تهديد معروف"
}


private suspend fun readQrCode(context: Context, uri: Uri): String? =
    withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = context.contentResolver.openInputStream(uri)
            ?: return@withContext null
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        var sampleSize = 1
        val largestSide = maxOf(bounds.outWidth, bounds.outHeight)
        while (largestSide / sampleSize > 1800) sampleSize *= 2

        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return@withContext null

        try {
            val width = bitmap.width
            val height = bitmap.height
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            val source = RGBLuminanceSource(width, height, pixels)
            val hints = mapOf(DecodeHintType.TRY_HARDER to true)
            MultiFormatReader().apply { setHints(hints) }
                .decode(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: NotFoundException) {
            null
        } catch (_: Exception) {
            null
        } finally {
            bitmap.recycle()
        }
    }
