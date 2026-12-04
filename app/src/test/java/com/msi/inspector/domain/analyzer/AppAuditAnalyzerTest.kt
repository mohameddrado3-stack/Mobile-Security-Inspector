package com.msi.inspector.domain.analyzer

import com.msi.inspector.domain.model.CollectedAppEvidence
import com.msi.inspector.domain.model.CollectedDeviceEvidence
import com.msi.inspector.domain.model.CollectedPermissionEvidence
import com.msi.inspector.domain.model.PackageMetadataState
import com.msi.inspector.domain.model.AuditStatus
import com.msi.inspector.domain.model.PermissionProtection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppAuditAnalyzerTest {
    @Test
    fun convertsCollectedPermissionEvidenceWithoutPromotingUnknownPermissions() {
        val now = 2_000_000_000L
        val app = CollectedAppEvidence(
            label = "Example app",
            packageName = "com.example.app",
            version = "1.0",
            installer = "غير معروف",
            isSystem = false,
            permissions = listOf(
                CollectedPermissionEvidence(
                    "android.permission.CAMERA",
                    granted = true,
                    protection = PermissionProtection.DANGEROUS
                ),
                CollectedPermissionEvidence(
                    "android.permission.RECORD_AUDIO",
                    granted = false,
                    protection = PermissionProtection.DANGEROUS
                ),
                CollectedPermissionEvidence(
                    "android.permission.INTERNET",
                    granted = true,
                    protection = PermissionProtection.NON_DANGEROUS
                ),
                CollectedPermissionEvidence(
                    "vendor.permission.UNKNOWN",
                    granted = true,
                    protection = PermissionProtection.UNKNOWN
                )
            ),
            requestedSpecialAccess = listOf("طلب إعداد خاص"),
            accessibilityEnabled = true,
            deviceAdminEnabled = null,
            lastUsedAt = now - 31L * 24L * 60L * 60L * 1000L,
            categoryLabel = "إنتاجية",
            targetSdk = 35,
            firstInstallTime = 10L,
            lastUpdateTime = 20L,
            signingCertificateSha256 = "ABC",
            packageMetadataState = PackageMetadataState.AVAILABLE
        )

        val result = AppAuditAnalyzer.analyze(
            CollectedDeviceEvidence(listOf(app), vpnActive = null, completedAt = now)
        ).applications.single()

        assertEquals(listOf("android.permission.CAMERA"), result.grantedSensitive)
        assertEquals(
            listOf("android.permission.CAMERA", "android.permission.RECORD_AUDIO"),
            result.requestedSensitive
        )
        assertEquals(listOf("vendor.permission.UNKNOWN"), result.unclassifiedPermissions)
        assertFalse(result.grantedSensitive.contains("android.permission.INTERNET"))
        assertEquals(1, result.specialAccessReasons.size)
        assertFalse(result.specialAccessStateAvailable)
        assertTrue(result.signals.any { it.contains("تعذر تحديد مستوى حساسية") })
        assertTrue(result.signals.any { it.contains("30 يومًا") })
        assertEquals(PackageMetadataState.AVAILABLE, result.packageMetadataState)
    }

    @Test
    fun systemAppsAreInformationalEvenWhenTheyUsePrivilegedCapabilities() {
        val now = 2_000_000_000L
        val systemApp = CollectedAppEvidence(
            label = "Android System Component",
            packageName = "com.android.example",
            version = "1.0",
            installer = "النظام",
            isSystem = true,
            permissions = listOf(
                CollectedPermissionEvidence(
                    "android.permission.CAMERA",
                    granted = true,
                    protection = PermissionProtection.DANGEROUS
                )
            ),
            requestedSpecialAccess = listOf("إمكانية الوصول"),
            accessibilityEnabled = true,
            deviceAdminEnabled = true,
            lastUsedAt = now - 40L * 24L * 60L * 60L * 1000L,
            categoryLabel = null,
            targetSdk = 35,
            firstInstallTime = 1L,
            lastUpdateTime = 2L,
            signingCertificateSha256 = "SYSTEM",
            packageMetadataState = PackageMetadataState.AVAILABLE
        )

        val result = AppAuditAnalyzer.analyze(
            CollectedDeviceEvidence(listOf(systemApp), vpnActive = null, completedAt = now)
        ).applications.single()

        assertTrue(result.isSystem)
        assertEquals(AuditStatus.INFORMATIONAL, result.status)
        assertFalse(result.needsReview)
        assertTrue(result.specialAccessReasons.isEmpty())
        assertFalse(result.signals.any { it.contains("30 يومًا") })
        assertTrue(result.signals.any { it.contains("تطبيق نظام") })
    }

    @Test
    fun unavailablePackageMetadataIsPreservedAsUnknownEvidence() {
        val app = CollectedAppEvidence(
            label = "Limited",
            packageName = "com.example.limited",
            version = "غير متاح",
            installer = "غير معروف",
            isSystem = false,
            permissions = emptyList(),
            requestedSpecialAccess = emptyList(),
            accessibilityEnabled = false,
            deviceAdminEnabled = false,
            lastUsedAt = null,
            categoryLabel = null,
            targetSdk = 35,
            firstInstallTime = null,
            lastUpdateTime = null,
            signingCertificateSha256 = null,
            packageMetadataState = PackageMetadataState.ACCESS_DENIED
        )

        val result = AppAuditAnalyzer.analyze(
            CollectedDeviceEvidence(listOf(app), vpnActive = null, completedAt = 100L)
        ).applications.single()

        assertFalse(result.packageMetadataAvailable)
        assertEquals(PackageMetadataState.ACCESS_DENIED, result.packageMetadataState)
        assertTrue(result.signals.any { it.contains("رفض Android الوصول") })
        assertEquals(AuditStatus.INCOMPLETE, result.status)
    }

    @Test
    fun missingPermissionGrantFlagsAreNotReportedAsDenied() {
        val app = CollectedAppEvidence(
            label = "Grant state unavailable",
            packageName = "com.example.grantstate",
            version = "1.0",
            installer = "Test",
            isSystem = false,
            permissions = listOf(
                CollectedPermissionEvidence(
                    "android.permission.CAMERA",
                    granted = false,
                    protection = PermissionProtection.DANGEROUS,
                    grantStateKnown = false
                )
            ),
            requestedSpecialAccess = emptyList(),
            accessibilityEnabled = false,
            deviceAdminEnabled = false,
            lastUsedAt = null,
            categoryLabel = null,
            targetSdk = 35,
            firstInstallTime = null,
            lastUpdateTime = null,
            signingCertificateSha256 = null,
            packageMetadataState = PackageMetadataState.AVAILABLE
        )

        val result = AppAuditAnalyzer.analyze(
            CollectedDeviceEvidence(listOf(app), vpnActive = null, completedAt = 100L)
        ).applications.single()

        assertTrue(result.grantedSensitive.isEmpty())
        assertEquals(listOf("android.permission.CAMERA"), result.requestedSensitive)
        assertEquals(listOf("android.permission.CAMERA"), result.permissionsWithUnknownGrantState)
        assertTrue(result.hasIncompleteEvidence)
        assertEquals(AuditStatus.INCOMPLETE, result.status)
        assertTrue(result.signals.any { it.contains("لم تُحسب كممنوحة أو غير ممنوحة") })
        assertFalse(result.signals.any { it.contains("غير ممنوحة حاليًا") })
    }

    @Test
    fun unknownPermissionClassificationDoesNotBecomeInformationalStatus() {
        val app = CollectedAppEvidence(
            label = "Partially classified",
            packageName = "com.example.partial",
            version = "1.0",
            installer = "غير معروف",
            isSystem = false,
            permissions = listOf(
                CollectedPermissionEvidence(
                    "vendor.permission.UNKNOWN",
                    granted = true,
                    protection = PermissionProtection.UNKNOWN
                )
            ),
            requestedSpecialAccess = emptyList(),
            accessibilityEnabled = false,
            deviceAdminEnabled = false,
            lastUsedAt = null,
            categoryLabel = null,
            targetSdk = 35,
            firstInstallTime = null,
            lastUpdateTime = null,
            signingCertificateSha256 = null,
            packageMetadataState = PackageMetadataState.AVAILABLE
        )

        val result = AppAuditAnalyzer.analyze(
            CollectedDeviceEvidence(listOf(app), vpnActive = null, completedAt = 100L)
        ).applications.single()

        assertEquals(AuditStatus.INCOMPLETE, result.status)
        assertTrue(result.hasIncompleteEvidence)
        assertTrue(result.signals.any { it.contains("تعذر تحديد مستوى حساسية") })
    }
}
