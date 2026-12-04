package com.msi.inspector.domain.analyzer

import com.msi.inspector.domain.model.AppAudit
import com.msi.inspector.domain.model.PackageMetadataState
import org.junit.Assert.assertEquals
import org.junit.Test

class AppFilterTest {
    @Test
    fun incompleteFilterIncludesEveryApplicationWithPartialEvidence() {
        val metadataDenied = app("com.example.denied").copy(
            packageMetadataAvailable = false,
            packageMetadataState = PackageMetadataState.ACCESS_DENIED
        )
        val unknownPermission = app("com.example.permission").copy(
            unclassifiedPermissions = listOf("vendor.permission.UNKNOWN")
        )
        val specialAccessUnavailable = app("com.example.special").copy(
            specialAccessStateAvailable = false
        )
        val unknownGrantState = app("com.example.grantstate").copy(
            permissionsWithUnknownGrantState = listOf("android.permission.CAMERA")
        )
        val complete = app("com.example.complete")

        val result = filterApplications(
            applications = listOf(
                metadataDenied,
                unknownPermission,
                specialAccessUnavailable,
                unknownGrantState,
                complete
            ),
            query = "",
            filter = AppFilter.INCOMPLETE
        )

        assertEquals(
            listOf("com.example.denied", "com.example.permission", "com.example.special", "com.example.grantstate"),
            result.map { it.packageName }
        )
    }

    @Test
    fun systemAppsStayOutOfThirdPartyPermissionFilters() {
        val userApp = app("com.example.user").copy(
            grantedSensitive = listOf("android.permission.CAMERA"),
            requestedSpecialAccess = listOf("accessibility")
        )
        val systemApp = app("com.android.platform").copy(
            isSystem = true,
            grantedSensitive = listOf("android.permission.CAMERA"),
            requestedSpecialAccess = listOf("accessibility")
        )
        val applications = listOf(userApp, systemApp)

        val requested = filterApplications(applications, "", AppFilter.REQUESTED_SPECIAL)
        val sensitive = filterApplications(applications, "", AppFilter.SENSITIVE)
        val system = filterApplications(applications, "", AppFilter.SYSTEM)

        assertEquals(listOf("com.example.user"), requested.map { it.packageName })
        assertEquals(listOf("com.example.user"), sensitive.map { it.packageName })
        assertEquals(listOf("com.android.platform"), system.map { it.packageName })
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
