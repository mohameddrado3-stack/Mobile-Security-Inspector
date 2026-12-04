package com.msi.inspector.domain.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebLinkAnalyzerTest {
    @Test
    fun httpsUrlWithoutVisibleIndicatorsDoesNotClaimVerifiedSafety() {
        val result = WebLinkAnalyzer.analyze("https://example.com/path")
        assertEquals(WebLinkReviewLevel.NO_CLEAR_INDICATORS, result.level)
        assertTrue(result.findings.any { it.contains("لم تظهر مؤشرات شكلية") })
    }

    @Test
    fun plainHttpUrlNeedsConnectionReview() {
        val result = WebLinkAnalyzer.analyze("http://example.com")
        assertEquals(WebLinkReviewLevel.CAUTION, result.level)
        assertTrue(result.findings.any { it.contains("HTTP") })
    }

    @Test
    fun urlShortenerIsMarkedForReviewWithoutCallingItMalicious() {
        val result = WebLinkAnalyzer.analyze("https://bit.ly/example")
        assertEquals(WebLinkReviewLevel.REVIEW, result.level)
        assertTrue(result.findings.any { it.contains("مختصر") })
    }

    @Test
    fun credentialsInAuthorityAreMarkedForReview() {
        val result = WebLinkAnalyzer.analyze("https://user:pass@example.com/login")
        assertEquals(WebLinkReviewLevel.REVIEW, result.level)
        assertTrue(result.findings.any { it.contains("بيانات قبل اسم النطاق") })
    }

    @Test
    fun deceptiveBrandSubdomainRaisesReviewScore() {
        val result = WebLinkAnalyzer.analyze("https://paypal.login.example.com/verify")

        assertEquals(WebLinkReviewLevel.REVIEW, result.level)
        assertTrue(result.riskScore >= 35)
        assertTrue(result.findings.any { it.contains("علامة معروفة") })
    }

    @Test
    fun cleanHttpsUrlDoesNotReceiveAnArtificialSafetyScore() {
        val result = WebLinkAnalyzer.analyze("https://example.com/help")

        assertEquals(0, result.riskScore)
        assertEquals(WebLinkReviewLevel.NO_CLEAR_INDICATORS, result.level)
    }

    @Test
    fun extractsUrlFromTextSharedByBrowser() {
        val result = WebLinkAnalyzer.analyze("شاهد هذا الرابط https://example.com/page الآن")
        assertEquals("example.com", result.host)
        assertEquals("https://example.com/page", result.normalizedUrl)
    }
    @Test
    fun invalidAndUnsupportedLinksAreNotScoredAsMalware() {
        val malformed = WebLinkAnalyzer.analyze("not a valid web address")
        val unsupported = WebLinkAnalyzer.analyze("ftp://example.com/file")

        assertEquals(WebLinkReviewLevel.REVIEW, malformed.level)
        assertEquals(WebLinkReviewLevel.REVIEW, unsupported.level)
        assertEquals(null, malformed.normalizedUrl)
        assertEquals(null, unsupported.normalizedUrl)
        assertEquals(0, malformed.riskScore)
        assertEquals(0, unsupported.riskScore)
    }

    @Test
    fun rejectsNonHttpSchemesInsteadOfTreatingThemAsWebLinks() {
        val fileResult = WebLinkAnalyzer.analyze("file:///data/local/tmp/page.html")
        val ftpResult = WebLinkAnalyzer.analyze("ftp://example.com/file.apk")

        assertEquals(WebLinkReviewLevel.REVIEW, fileResult.level)
        assertEquals(null, fileResult.normalizedUrl)
        assertEquals(WebLinkReviewLevel.REVIEW, ftpResult.level)
        assertEquals(null, ftpResult.normalizedUrl)
    }

}
