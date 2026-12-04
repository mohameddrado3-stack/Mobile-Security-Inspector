package com.msi.inspector.domain.model

import java.io.File

enum class ApkSystemPackageStatus {
    NOT_INSTALLED_SYSTEM,
    VERIFIED_SIGNATURE,
    SIGNATURE_MISMATCH,
    SIGNATURE_UNAVAILABLE
}

data class ApkInspectionResult(
    val cachedFile: File,
    val fileName: String,
    val fileSizeBytes: Long,
    val fileSha256: String,
    val appName: String,
    val packageName: String,
    val versionName: String,
    val targetSdk: Int,
    val isDebuggable: Boolean,
    val mayAllowCleartextTraffic: Boolean,
    val requestedPermissions: List<String>,
    val dangerousPermissions: List<String>,
    val unclassifiedPermissions: List<String>,
    val signerSha256: String?,
    val archiveEntryCount: Int,
    val dexFileCount: Int,
    val nativeLibraryCount: Int,
    val archiveIntegrityVerified: Boolean,
    val exportedComponentCount: Int,
    val unprotectedExportedComponents: List<String>,
    val codeIndicators: List<String>,
    val warnings: List<String>,
    val systemPackageStatus: ApkSystemPackageStatus = ApkSystemPackageStatus.NOT_INSTALLED_SYSTEM
)
