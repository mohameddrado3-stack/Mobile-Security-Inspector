package com.msi.inspector.ui.web

import android.graphics.Bitmap
import android.net.http.SslError
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.SafeBrowsingResponseCompat
import androidx.webkit.WebResourceErrorCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewClientCompat
import androidx.webkit.WebViewFeature
import com.msi.inspector.design.components.MsiCard
import com.msi.inspector.design.components.MsiSectionHeading
import com.msi.inspector.domain.web.WebLinkAnalysis
import com.msi.inspector.domain.web.WebLinkAnalyzer
import com.msi.inspector.domain.web.WebLinkReviewLevel

@Composable
fun WebProtectionScreen(
    address: String,
    onAddressChanged: (String) -> Unit
) {
    val context = LocalContext.current
    var analysis by remember { mutableStateOf<WebLinkAnalysis?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var safeBrowsingReady by remember { mutableStateOf(false) }
    var pageLoading by remember { mutableStateOf(false) }
    var pageStatus by remember { mutableStateOf("لم يتم فتح أي صفحة بعد.") }
    var pageThreat by remember { mutableStateOf(false) }
    var webViewGeneration by remember { mutableIntStateOf(0) }

    val safeBrowsingSupported = remember {
        WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE) &&
            WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_HIT) &&
            WebViewFeature.isFeatureSupported(
                WebViewFeature.SAFE_BROWSING_RESPONSE_BACK_TO_SAFETY
            )
    }

    DisposableEffect(Unit) {
        onDispose {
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
        }
    }

    val currentAnalysis = analysis ?: remember(address) {
        address.takeIf(String::isNotBlank)?.let(WebLinkAnalyzer::analyze)
    }
    val normalizedUrl = currentAnalysis?.normalizedUrl
    val canOpen = safeBrowsingSupported && safeBrowsingReady && !normalizedUrl.isNullOrBlank()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MsiSectionHeading(
            "حماية الويب",
            "شارك رابطًا من Chrome مع MSI أو الصقه هنا لعرضه داخل WebView مع Google Safe Browsing."
        )

        MsiCard {
            Text("فحص الرابط وفتحه داخل MSI", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = address,
                onValueChange = {
                    onAddressChanged(it)
                    analysis = null
                    pageStatus = "تغير الرابط؛ أعد التحليل قبل فتحه."
                    pageThreat = false
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("الرابط") },
                placeholder = { Text("https://example.com") },
                maxLines = 3
            )
            Button(
                onClick = {
                    analysis = WebLinkAnalyzer.analyze(address)
                    pageStatus = "تم تحليل شكل الرابط. لم يتم فتح الصفحة بعد."
                    pageThreat = false
                    webView?.stopLoading()
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = address.isNotBlank()
            ) {
                Text("تحليل الرابط")
            }

            val report = currentAnalysis
            if (report != null) {
                val heading = when (report.level) {
                    WebLinkReviewLevel.REVIEW -> "مؤشر يستحق المراجعة"
                    WebLinkReviewLevel.CAUTION -> "ملاحظات على الرابط"
                    WebLinkReviewLevel.NO_CLEAR_INDICATORS -> "لم تظهر مؤشرات شكلية واضحة"
                }
                val tone = when (report.level) {
                    WebLinkReviewLevel.REVIEW -> MaterialTheme.colorScheme.error
                    WebLinkReviewLevel.CAUTION -> MaterialTheme.colorScheme.tertiary
                    WebLinkReviewLevel.NO_CLEAR_INDICATORS -> MaterialTheme.colorScheme.primary
                }
                Text(heading, color = tone, style = MaterialTheme.typography.titleSmall)
                Text("النطاق: ${report.host ?: "غير متاح"}", style = MaterialTheme.typography.bodyMedium)
                report.findings.forEach { finding ->
                    Text("• $finding", style = MaterialTheme.typography.bodySmall)
                }
            }

            when {
                !safeBrowsingSupported -> Text(
                    "عارض الحماية غير متاح في إصدار WebView المثبت على هذا الجهاز؛ لن يفتح MSI الرابط على أنه محمي.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
                !safeBrowsingReady -> Text(
                    "جارٍ تهيئة Safe Browsing داخل عارض MSI...",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                else -> Text(
                    "Google Safe Browsing متاح لهذا العارض. الفحص يغطي الروابط التي يصنفها محرك Safe Browsing كتهديدات معروفة، ولا يضمن اكتشاف كل موقع ضار.",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(
                onClick = {
                    val parsed = WebLinkAnalyzer.analyze(address)
                    val url = parsed.normalizedUrl
                    if (url.isNullOrBlank()) {
                        analysis = parsed
                        pageStatus = "تعذر تحليل الرابط؛ لم يتم فتحه."
                    } else if (!safeBrowsingReady) {
                        pageStatus = "Safe Browsing غير جاهز أو غير مدعوم؛ لم يتم فتح الصفحة."
                    } else if (!url.startsWith("https://", ignoreCase = true)) {
                        analysis = parsed
                        pageStatus = "رفض MSI فتح الرابط لأن الاتصال لا يستخدم HTTPS. اختر نسخة HTTPS من الموقع."
                        pageThreat = true
                    } else {
                        analysis = parsed
                        pageThreat = false
                        pageStatus = "جارٍ تحميل الصفحة مع فحص Safe Browsing..."
                        pageLoading = true
                        webView?.loadUrl(url)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = canOpen
            ) {
                Text("افتح في عارض MSI المحمي")
            }
        }

        if (safeBrowsingSupported) {
            MsiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("عارض MSI الآمن", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(
                        onClick = {
                            webView?.stopLoading()
                            pageLoading = false
                            pageThreat = false
                            pageStatus = "تم إيقاف التصفح."
                        },
                        enabled = webView != null
                    ) {
                        Text("إيقاف")
                    }
                }
                if (pageLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Text(
                    pageStatus,
                    color = if (pageThreat) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                key(webViewGeneration) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(460.dp),
                    factory = { viewContext ->
                        WebView(viewContext).apply {
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                allowFileAccess = false
                                allowContentAccess = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                setSupportMultipleWindows(false)
                                javaScriptCanOpenWindowsAutomatically = false
                                loadsImagesAutomatically = true
                            }
                            val safeBrowsingEnabled = runCatching {
                                WebSettingsCompat.setSafeBrowsingEnabled(settings, true)
                                true
                            }.getOrDefault(false)
                            safeBrowsingReady = false
                            if (safeBrowsingEnabled) {
                                WebViewCompat.startSafeBrowsing(viewContext) { initialized ->
                                    safeBrowsingReady = initialized
                                    if (!initialized) {
                                        pageLoading = false
                                        pageStatus = "تعذر تهيئة Google Safe Browsing على هذا الجهاز؛ لن يُفتح الرابط."
                                    } else {
                                        pageStatus = "اكتملت تهيئة Google Safe Browsing. يمكنك فتح الرابط الآن."
                                    }
                                }
                            } else {
                                pageLoading = false
                                pageStatus = "تعذر تفعيل Safe Browsing في إعدادات WebView؛ لن يُفتح الرابط."
                            }

                            setDownloadListener { _, _, _, _, _ ->
                                pageStatus = "تم منع تنزيل الملف من داخل عارض MSI."
                            }
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClientCompat() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest
                                ): Boolean {
                                    val scheme = request.url.scheme?.lowercase()
                                    return scheme != "https"
                                }

                                override fun onPageStarted(
                                    view: WebView,
                                    url: String?,
                                    favicon: Bitmap?
                                ) {
                                    pageLoading = true
                                    pageStatus = "جارٍ فحص وتحميل الصفحة..."
                                }

                                override fun onPageFinished(view: WebView, url: String?) {
                                    pageLoading = false
                                    if (!pageThreat) {
                                        pageStatus =
                                            "اكتمل التحميل. Safe Browsing مفعّل وسيواصل فحص الروابط التي يحمّلها العارض."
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
                                    pageStatus = "حظر Safe Browsing هذا المورد: ${threatLabel(threatType)}."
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
                                    pageStatus = "شهادة HTTPS غير موثوقة أو بها خطأ؛ أوقف MSI الاتصال."
                                    handler.cancel()
                                }

                                override fun onRenderProcessGone(
                                    view: WebView,
                                    detail: android.webkit.RenderProcessGoneDetail
                                ): Boolean {
                                    pageLoading = false
                                    pageStatus = "توقف محرك عرض الصفحة؛ أغلق MSI العارض بأمان. أعد فتحه إذا لزم."
                                    pageThreat = false
                                    safeBrowsingReady = false
                                    webView = null
                                    runCatching { view.destroy() }
                                    webViewGeneration += 1
                                    return true
                                }
                            }
                            webView = this
                        }
                    },
                    update = { view ->
                        if (webView !== view) webView = view
                    }
                    )
                }
                Text(
                    "يُمنع تحميل الملفات والوصول إلى file:// وcontent:// والمحتوى المختلط، كما تُرفض أخطاء شهادات HTTPS. قد لا تعمل بعض المواقع بالكامل بسبب إعدادات الحماية.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        MsiCard {
            Text("حدود الحماية", style = MaterialTheme.typography.titleMedium)
            Text(
                "هذا العارض يستخدم Google Safe Browsing من خلال Android WebView، ولا يراقب كل زيارة في Chrome أو التطبيقات الأخرى. أرسل الرابط إلى MSI من قائمة المشاركة لتفحصه هنا. نتيجة «لم يظهر تهديد معروف» ليست ضمانًا أن الموقع آمن، كما أن الروابط المختصرة والمواقع الجديدة قد لا يكون لها تصنيف معروف بعد.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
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
