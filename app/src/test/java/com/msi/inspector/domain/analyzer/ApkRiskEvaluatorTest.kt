package com.msi.inspector.domain.analyzer

import com.msi.inspector.domain.model.ApkInspectionResult
import com.msi.inspector.domain.model.ApkSystemPackageStatus
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkRiskEvaluatorTest {
    @Test
    fun sensitivePermissionsAloneDoNotRaiseApkRiskScore() {
        val result = ApkRiskEvaluator.evaluate(
            report().copy(
                dangerousPermissions = listOf(
                    "android.permission.CAMERA",
                    "android.permission.RECORD_AUDIO",
                    "android.permission.ACCESS_FINE_LOCATION"
                )
            )
        )

        assertEquals(0, result.score)
        assertEquals(ApkRiskBand.LOW_INDICATORS, result.band)
    }

    @Test
    fun verifiedSystemPackagePrivilegesAndExpectedComponentsAreContextual() {
        val result = ApkRiskEvaluator.evaluate(
            report().copy(
                dangerousPermissions = listOf("android.permission.CAMERA"),
                unprotectedExportedComponents = listOf("Activity: SystemActivity"),
                codeIndicators = listOf("تشغيل أوامر نظام", "خدمة إمكانية الوصول"),
                systemPackageStatus = ApkSystemPackageStatus.VERIFIED_SIGNATURE
            )
        )

        assertEquals(0, result.score)
        assertEquals(ApkRiskBand.LOW_INDICATORS, result.band)
    }

    @Test
    fun failedArchiveIntegrityIsReportedAsUnverifiedNotMalware() {
        val result = ApkRiskEvaluator.evaluate(
            report().copy(archiveIntegrityVerified = false)
        )

        assertEquals(ApkRiskBand.INTEGRITY_UNVERIFIED, result.band)
        assertEquals("سلامة الملف غير مؤكدة", result.label)
        assertTrue(result.findings.any { it.contains("سلامة") })
    }

    @Test
    fun systemPackageSignerMismatchRequiresReviewWithoutCallingItMalware() {
        val result = ApkRiskEvaluator.evaluate(
            report().copy(
                systemPackageStatus = ApkSystemPackageStatus.SIGNATURE_MISMATCH
            )
        )

        assertEquals(ApkRiskBand.REVIEW, result.band)
        assertTrue(result.findings.any { it.contains("شهادة التوقيع") })
    }

    private fun report() = ApkInspectionResult(
        cachedFile = File("sample.apk"),
        fileName = "sample.apk",
        fileSizeBytes = 1024,
        fileSha256 = "A".repeat(64),
        appName = "Sample",
        packageName = "com.example.sample",
        versionName = "1.0",
        targetSdk = 35,
        isDebuggable = false,
        mayAllowCleartextTraffic = false,
        requestedPermissions = emptyList(),
        dangerousPermissions = emptyList(),
        unclassifiedPermissions = emptyList(),
        signerSha256 = "B".repeat(64),
        archiveEntryCount = 5,
        dexFileCount = 1,
        nativeLibraryCount = 0,
        archiveIntegrityVerified = true,
        exportedComponentCount = 0,
        unprotectedExportedComponents = emptyList(),
        codeIndicators = emptyList(),
        warnings = emptyList()
    )
}
