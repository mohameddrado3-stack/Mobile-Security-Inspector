package com.msi.inspector.domain.analyzer

import com.msi.inspector.domain.model.ApkInspectionResult
import com.msi.inspector.domain.model.ApkSystemPackageStatus

enum class ApkRiskBand {
    LOW_INDICATORS,
    REVIEW,
    HIGH_INDICATORS,
    INTEGRITY_UNVERIFIED
}

data class ApkRiskAssessment(
    val score: Int,
    val band: ApkRiskBand,
    val label: String,
    val findings: List<String>
)

object ApkRiskEvaluator {
    fun evaluate(report: ApkInspectionResult): ApkRiskAssessment {
        val verifiedSystem = report.systemPackageStatus ==
            ApkSystemPackageStatus.VERIFIED_SIGNATURE
        var score = 0
        val findings = mutableListOf<String>()

        if (!report.archiveIntegrityVerified) {
            score += 60
            findings += "تعذر تأكيد سلامة جميع عناصر الأرشيف وملفات DEX."
        }
        if (report.systemPackageStatus == ApkSystemPackageStatus.SIGNATURE_MISMATCH) {
            score += 35
            findings += "اسم الحزمة يطابق تطبيق نظام مثبتًا لكن سلسلة شهادة التوقيع لا تتطابق."
        } else if (report.systemPackageStatus == ApkSystemPackageStatus.SIGNATURE_UNAVAILABLE) {
            findings += "تعذر تأكيد مطابقة شهادة توقيع تطبيق النظام."
        }
        if (!verifiedSystem && report.isDebuggable) {
            score += 20
            findings += "علامة Debuggable مفعّلة."
        }
        if (!verifiedSystem && report.mayAllowCleartextTraffic) {
            score += 12
            findings += "قد يسمح إعداد التطبيق باتصالات HTTP غير المشفرة."
        }
        if (!verifiedSystem && report.unprotectedExportedComponents.isNotEmpty()) {
            val points = (report.unprotectedExportedComponents.size * 8).coerceAtMost(24)
            score += points
            findings += "توجد مكونات مصدّرة دون صلاحية حماية معلنة."
        }
        if (!verifiedSystem && report.codeIndicators.isNotEmpty()) {
            val points = (report.codeIndicators.size * 5).coerceAtMost(20)
            score += points
            findings += "ظهرت مراجع برمجية حساسة تحتاج مراجعة السياق."
        }
        if (!verifiedSystem && report.targetSdk < 28) {
            score += 8
            findings += "مستوى Android المستهدف قديم نسبيًا."
        }
        if (report.signerSha256.isNullOrBlank()) {
            findings += "بصمة شهادة التوقيع غير متاحة؛ بيانات الثقة غير مكتملة."
        }
        if (report.unclassifiedPermissions.isNotEmpty()) {
            findings += "بعض الصلاحيات لم يمكن تصنيفها على هذا الجهاز."
        }

        val normalizedScore = score.coerceIn(0, 100)
        val band = when {
            !report.archiveIntegrityVerified -> ApkRiskBand.INTEGRITY_UNVERIFIED
            normalizedScore >= 60 -> ApkRiskBand.HIGH_INDICATORS
            normalizedScore >= 20 -> ApkRiskBand.REVIEW
            else -> ApkRiskBand.LOW_INDICATORS
        }
        val label = when (band) {
            ApkRiskBand.LOW_INDICATORS -> "مؤشرات منخفضة"
            ApkRiskBand.REVIEW -> "يحتاج مراجعة"
            ApkRiskBand.HIGH_INDICATORS -> "مؤشرات مرتفعة"
            ApkRiskBand.INTEGRITY_UNVERIFIED -> "سلامة الملف غير مؤكدة"
        }
        if (findings.isEmpty()) findings += "لم تظهر مؤشرات المراجعة المحددة."
        return ApkRiskAssessment(
            score = normalizedScore,
            band = band,
            label = label,
            findings = findings.distinct()
        )
    }
}
