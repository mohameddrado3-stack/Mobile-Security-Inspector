package com.msi.inspector.domain.analyzer

import com.msi.inspector.domain.model.AppAudit
import com.msi.inspector.domain.model.PackageMetadataState
import org.junit.Assert.assertEquals
import org.junit.Test

class ApplicationOrderingTest {
    @Test
    fun privilegedSystemPackageDoesNotRankAboveThirdPartyFindings() {
        val systemPackage = app("com.android.platform").copy(
            isSystem = true,
            requestedSpecialAccess = listOf("accessibility"),
            grantedSensitive = listOf("android.permission.CAMERA")
        )
        val ordinaryThirdParty = app("com.example.ordinary")
        val flaggedThirdParty = app("com.example.flagged").copy(
            specialAccessReasons = listOf("Accessibility is enabled")
        )

        val result = sortApplications(
            listOf(systemPackage, ordinaryThirdParty, flaggedThirdParty),
            ApplicationSortOrder.INDICATORS
        )

        assertEquals(
            listOf("com.example.flagged", "com.example.ordinary", "com.android.platform"),
            result.map { it.packageName }
        )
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
