package com.msi.inspector.domain.web

import java.net.IDN
import java.net.URI
import java.util.Locale

enum class WebLinkReviewLevel {
    REVIEW,
    CAUTION,
    NO_CLEAR_INDICATORS
}

data class WebLinkAnalysis(
    val input: String,
    val normalizedUrl: String?,
    val host: String?,
    val level: WebLinkReviewLevel,
    val findings: List<String>,
    val riskScore: Int = 0
)

object WebLinkAnalyzer {
    private val shortenerHosts = setOf(
        "bit.ly", "t.co", "tinyurl.com", "goo.gl", "rebrand.ly",
        "cutt.ly", "is.gd", "ow.ly", "tiny.cc", "rb.gy"
    )

    private val knownBrands = setOf(
        "paypal", "microsoft", "google", "apple", "amazon", "facebook",
        "instagram", "whatsapp", "netflix", "steam", "telegram", "binance"
    )

    private val credentialWords = setOf(
        "login", "signin", "verify", "verification", "account", "wallet",
        "password", "secure", "update", "recover", "support"
    )

    fun analyze(input: String): WebLinkAnalysis {
        val candidate = extractUrl(input)
        if (candidate.isBlank()) {
            return WebLinkAnalysis(
                input = input,
                normalizedUrl = null,
                host = null,
                level = WebLinkReviewLevel.REVIEW,
                findings = listOf("لم يتم العثور على رابط صالح."),
                riskScore = 100
            )
        }

        val normalized = if ("://" in candidate) candidate else "https://$candidate"
        val uri = runCatching { URI(normalized) }.getOrNull() ?: return invalid(input)
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return invalid(input)

        val rawHost = uri.host?.trim('[', ']')
            ?: uri.rawAuthority?.substringAfterLast('@')?.substringBefore(':')?.trim('[', ']')
            ?: return invalid(input)
        val normalizedHost = rawHost.lowercase(Locale.ROOT)
        val ipAddress = isIpAddress(normalizedHost)
        val asciiHost = if (ipAddress) normalizedHost else {
            runCatching { IDN.toASCII(normalizedHost) }.getOrNull() ?: return invalid(input)
        }

        val findings = mutableListOf<String>()
        var score = 0
        fun add(points: Int, finding: String) {
            score += points
            findings += finding
        }

        if (uri.userInfo != null) add(60, "يحتوي الرابط على بيانات قبل اسم النطاق؛ لا تدخل بياناتك عبره.")
        if (asciiHost.startsWith("xn--") || asciiHost.contains(".xn--")) {
            add(35, "النطاق يستخدم ترميز Punycode وقد يخفي تشابهًا بصريًا في الاسم.")
        }
        if (ipAddress) add(38, "الرابط يستخدم عنوان IP بدل اسم نطاق واضح.")

        val shortened = shortenerHosts.any { asciiHost == it || asciiHost.endsWith(".$it") }
        if (shortened) add(35, "الرابط مختصر؛ الوجهة النهائية غير ظاهرة قبل تتبع التحويل.")
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            add(12, "الاتصال يستخدم HTTP غير المشفر.")
        }
        if (uri.port > 0 && uri.port !in setOf(80, 443)) {
            add(8, "الرابط يستخدم منفذًا غير معتاد.")
        }

        val labels = asciiHost.split('.')
        val subdomains = labels.dropLast(2)
        val deceptiveBrand = knownBrands.any { brand ->
            subdomains.any { it == brand || it.startsWith("$brand-") || it.endsWith("-$brand") }
        }
        if (deceptiveBrand) {
            add(22, "اسم علامة معروفة يظهر داخل نطاق فرعي بينما النطاق الأساسي مختلف.")
        }
        val suspiciousSubdomain = subdomains.any { label ->
            credentialWords.any { word ->
                label == word || label.startsWith("$word-") || label.endsWith("-$word")
            }
        }
        if (suspiciousSubdomain && !deceptiveBrand) {
            add(8, "النطاق الفرعي يستخدم كلمات مرتبطة بتسجيل الدخول أو التحقق.")
        }
        if (labels.size > 5) add(6, "اسم النطاق يحتوي على مستويات فرعية كثيرة.")
        if (asciiHost.count { it == '-' } >= 3) add(6, "اسم النطاق يحتوي على عدد ملحوظ من الشرطات.")

        val pathWords = (uri.rawPath ?: "").lowercase(Locale.ROOT)
            .split('/', '-', '_', '.')
        if (credentialWords.any(pathWords::contains)) {
            findings += "مسار الصفحة يحتوي على كلمات شائعة في صفحات تسجيل الدخول؛ هذا ليس دليلًا منفردًا على التصيّد."
        }

        score = score.coerceIn(0, 100)
        val level = when {
            score >= 35 -> WebLinkReviewLevel.REVIEW
            score >= 12 -> WebLinkReviewLevel.CAUTION
            else -> WebLinkReviewLevel.NO_CLEAR_INDICATORS
        }
        if (findings.isEmpty()) findings += "لم تظهر مؤشرات شكلية واضحة في الرابط."

        return WebLinkAnalysis(
            input = input,
            normalizedUrl = normalized,
            host = runCatching { IDN.toUnicode(asciiHost) }.getOrDefault(normalizedHost),
            level = level,
            findings = findings.distinct(),
            riskScore = score
        )
    }

    private fun extractUrl(text: String): String {
        val trimmed = text.trim()
        val explicit = Regex(
            """[A-Za-z][A-Za-z0-9+.-]*://[^\s<>"']+""",
            RegexOption.IGNORE_CASE
        ).find(trimmed)
        val bareDomain = Regex(
            """(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\.)+[A-Za-z]{2,}(?::\d{1,5})?(?:/[^\s<>"']*)?""",
            RegexOption.IGNORE_CASE
        ).find(trimmed)
        return (explicit?.value ?: bareDomain?.value ?: trimmed)
            .trimEnd('.', ',', ';', ')', ']', '}', '،')
    }

    private fun invalid(input: String) = WebLinkAnalysis(
        input = input,
        normalizedUrl = null,
        host = null,
        level = WebLinkReviewLevel.REVIEW,
        findings = listOf("تعذر تحليل بنية الرابط. لم يتم فتحه."),
        riskScore = 100
    )

    private fun isIpAddress(host: String): Boolean {
        val ipv4 = host.split('.')
        if (ipv4.size == 4 && ipv4.all { part ->
                part.isNotEmpty() && part.all(Char::isDigit) &&
                    part.toIntOrNull()?.let { it in 0..255 } == true
            }) return true
        return ':' in host
    }
}
