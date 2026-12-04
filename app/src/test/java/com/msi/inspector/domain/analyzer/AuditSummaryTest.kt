package com.msi.inspector.domain.analyzer

import com.msi.inspector.domain.model.AppAudit
import com.msi.inspector.domain.model.PackageMetadataState
import org.junit.Assert.assertEquals
import org.junit.Test

class AuditSummaryTest {
    @Test
    fun countsIncompleteEvidenceAcrossPackagePermissionsAndSpecialAccess() {
        val applications = listOf(
            app("com.example.complete"),
            app("com.example.metadata").copy(
                packageMetadataAvailable = false,
                packageMetadataState = PackageMetadataState.ACCESS_DENIED
            ),
            app("com.example.permission").copy(
                unclassifiedPermissions = listOf("vendor.permission.UNKNOWN")
            ),
            app("com.example.special").copy(
                specialAccessStateAvailable = false
            ),
            app("com.example.grantstate").copy(
                permissionsWithUnknownGrantState = listOf("android.permission.CAMERA")
            ),
            app("com.example.active").copy(
                specialAccessReasons = listOf("Accessibility enabled"),
                specialAccessStateAvailable = false
            )
        )

        val summary = AuditSummary.from(applications)

        assertEquals(6, summary.totalApplications)
        assertEquals(5, summary.applicationsWithIncompleteEvidence)
        assertEquals(1, summary.activeSpecialAccess)
    }

    @Test
    fun platformPrivilegesDoNotInflateThirdPartyPermissionCounters() {
        val userApp = app("com.example.user").copy(
            grantedSensitive = listOf("android.permission.CAMERA"),
            requestedSpecialAccess = listOf("accessibility")
        )
        val systemApp = app("com.android.platform").copy(
            isSystem = true,
            grantedSensitive = listOf("android.permission.CAMERA"),
            requestedSpecialAccess = listOf("accessibility")
        )

        val summary = AuditSummary.from(listOf(userApp, systemApp))

        assertEquals(1, summary.systemApplications)
        assertEquals(1, summary.userApplications)
        assertEquals(1, summary.applicationsWithSensitivePermissions)
        assertEquals(1, summary.requestedSpecialAccess)
        assertEquals(0, summary.activeSpecialAccess)
    }

    private fun app(packageName: String) = AppAudit(
        label = packageName,
        packageName = packageName,
        version = "1.0",
        installer = "Test",
        isSystem = false,
        grantedSensitive = emptyList(),
        requestedSensitive = emptyList(),
        requestedSpecialAccess = emptyList(),
        signals = emptyList(),
        specialAccessReasons = emptyList(),
        packageMetadataAvailable = true,
        packageMetadataState = PackageMetadataState.AVAILABLE,
        specialAccessStateAvailable = true
    )
}
