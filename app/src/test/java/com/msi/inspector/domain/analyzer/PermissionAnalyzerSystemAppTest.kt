package com.msi.inspector.domain.analyzer

import com.msi.inspector.domain.model.AppAudit
import org.junit.Assert.assertEquals
import org.junit.Test

class PermissionAnalyzerSystemAppTest {
    @Test
    fun systemPermissionsDoNotAppearInThirdPartyPermissionOverview() {
        val systemApp = app("com.android.platform").copy(
            isSystem = true,
            grantedSensitive = listOf("android.permission.RECORD_AUDIO"),
            requestedSensitive = listOf("android.permission.RECORD_AUDIO")
        )
        val thirdPartyApp = app("com.example.audio").copy(
            grantedSensitive = listOf("android.permission.CAMERA"),
            requestedSensitive = listOf("android.permission.CAMERA")
        )

        val categories = PermissionAnalyzer.categories(listOf(systemApp, thirdPartyApp))

        assertEquals(1, categories.size)
        assertEquals("الكاميرا", categories.single().title)
        assertEquals(1, categories.single().applicationCount)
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
        specialAccessReasons = emptyList()
    )
}
