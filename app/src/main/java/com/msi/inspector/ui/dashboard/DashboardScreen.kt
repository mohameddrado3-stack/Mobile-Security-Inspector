package com.msi.inspector.ui.dashboard

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.msi.inspector.design.theme.MsiColors
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.msi.inspector.R
import com.msi.inspector.design.components.MsiActionTile
import com.msi.inspector.ui.dashboard.BatteryUsageCard
import com.msi.inspector.design.components.MsiBrandHeader
import com.msi.inspector.design.components.MsiCard
import com.msi.inspector.design.components.MsiDivider
import com.msi.inspector.design.components.MsiIconBadge
import com.msi.inspector.design.components.MsiKeyValueRow
import com.msi.inspector.design.components.MsiMetricCard
import com.msi.inspector.design.components.MsiMetricRow
import com.msi.inspector.design.components.MsiSectionHeading
import com.msi.inspector.design.components.MsiStatusChip
import com.msi.inspector.design.theme.MsiTheme
import com.msi.inspector.design.theme.msiSemanticColors
import com.msi.inspector.domain.analyzer.AppFilter
import com.msi.inspector.domain.analyzer.AuditSummary
import com.msi.inspector.domain.model.DeviceSecurityEvidence
import com.msi.inspector.domain.model.EvidenceAvailability
import com.msi.inspector.ui.state.MsiUiState
import com.msi.inspector.ui.navigation.MsiDestination
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val HeroShape = RoundedCornerShape(24.dp)
private val ButtonShape = RoundedCornerShape(14.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: MsiUiState,
    onScan: () -> Unit,
    onNavigate: (MsiDestination) -> Unit,
    onShareReport: () -> Unit,
    onOpenFilter: (AppFilter) -> Unit = {},
    activeMonitoringEnabled: Boolean = false
) {
    var showIndicatorInfo by remember { mutableStateOf(false) }
    val semantic = msiSemanticColors()
    val summary = AuditSummary.from(state.applications)
    val indicatorTitle = when {
        state.applications.isEmpty() && state.lastScanAt == null -> "لم يُفحص بعد"
        state.applications.isEmpty() && state.lastScanAt != null && !state.hasLoadedScanSnapshot -> "بيانات الفحص غير محمّلة"
        state.applications.isEmpty() && state.hasLoadedScanSnapshot -> "لم تظهر تطبيقات"
        summary.activeSpecialAccess > 0 -> "يحتاج انتباه"
        summary.applicationsWithIncompleteEvidence > 0 -> "بيانات غير مكتملة"
        summary.requestedSpecialAccess > 0 -> "يحتاج مراجعة"
        else -> "هادئ"
    }
    val indicatorAccent = when (indicatorTitle) {
        "يحتاج انتباه" -> semantic.attention
        "يحتاج مراجعة", "بيانات غير مكتملة", "بيانات الفحص غير محمّلة" -> semantic.review
        "لم تظهر تطبيقات" -> semantic.calm
        else -> semantic.calm
    }
    val indicatorIcon = when (indicatorTitle) {
        "يحتاج انتباه" -> R.drawable.ic_msi_shield_alert
        "يحتاج مراجعة" -> R.drawable.ic_msi_shield_eye
        "هادئ" -> R.drawable.ic_msi_shield_check
        "بيانات غير مكتملة", "بيانات الفحص غير محمّلة", "لم تظهر تطبيقات" -> R.drawable.ic_msi_info
        else -> R.drawable.ic_msi_shield
    }
    val indicatorDescription = when (indicatorTitle) {
        "بيانات غير مكتملة" -> "بعض بيانات التطبيقات غير متاحة؛ النقص لا يعني وجود خطر."
        "بيانات الفحص غير محمّلة" -> "أعد الفحص لتحميل القائمة الحالية."
        "لم تظهر تطبيقات" -> "لم يُرجع Android تطبيقات قابلة للعرض."
        "هادئ" -> "لم تظهر مؤشرات الوصول الخاص المحددة في آخر فحص."
        else -> "توجد مؤشرات وصول خاص نشطة تحتاج مراجعة السياق."
    }
    val previous = state.history.getOrNull(1)
    val ambientMotion = rememberInfiniteTransition(label = "dashboard-ambient")
    val heroPulse by ambientMotion.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "hero-pulse"
    )
    val heroGlow by ambientMotion.animateFloat(
        initialValue = 0.20f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse),
        label = "hero-glow"
    )
    PullToRefreshBox(
        isRefreshing = state.isScanning,
        onRefresh = onScan,
        modifier = Modifier.fillMaxSize()
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        MsiBrandHeader()
        Column(
            modifier = Modifier.fillMaxWidth().clip(HeroShape)
                .background(Brush.verticalGradient(listOf(
                    MsiColors.Cyan.copy(alpha = 0.12f),
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                )))
                .border(1.dp, MsiColors.Outline, HeroShape).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("مركز مراقبة MSI", style = MaterialTheme.typography.titleLarge)
                    Text("مؤشرات محلية للجهاز والتطبيقات",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                }
                AnimatedContent(targetState = activeMonitoringEnabled,
                    transitionSpec = { fadeIn(animationSpec = spring(stiffness = 420f)) togetherWith fadeOut(animationSpec = spring(stiffness = 420f)) },
                    label = "monitoring-state") { active ->
                    MsiStatusChip(if (active) "المراقبة نشطة" else "المراقبة متوقفة",
                        if (active) semantic.calm else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                val actualProgress = if (state.isScanning && state.scanTotal > 0) {
                    (state.scanProgress.toFloat() / state.scanTotal.toFloat()).coerceIn(0f, 1f)
                } else null
                SecurityGauge(progress = actualProgress, monitoringActive = activeMonitoringEnabled)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("مؤشر الانتباه", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge)
                    Text(indicatorTitle, color = indicatorAccent,
                        style = MaterialTheme.typography.headlineSmall)
                    Text(indicatorDescription, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                    Text(
                        when {
                            state.isScanning && actualProgress != null ->
                                "تقدّم الفحص ${state.scanProgress.coerceAtMost(state.scanTotal)} / ${state.scanTotal}"
                            state.isScanning -> "جارٍ تجهيز بيانات الفحص"
                            state.lastScanAt != null -> "آخر فحص: ${formatLocalDate(state.lastScanAt)}"
                            else -> "لم يبدأ فحص بعد"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            if (state.isScanning) {
                val progress = if (state.scanTotal > 0)
                    state.scanProgress.toFloat() / state.scanTotal.toFloat() else 0f
                LinearProgressIndicator(progress = progress.coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)),
                    color = MsiColors.Cyan, trackColor = MaterialTheme.colorScheme.surfaceVariant)
            }
            val haptic = LocalHapticFeedback.current
            Button(
                onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onScan() },
                enabled = !state.isScanning,
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().height(54.dp)
                    .background(
                        Brush.horizontalGradient(listOf(MsiColors.Cyan, Color(0xFF3B82F6))),
                        RoundedCornerShape(50)
                    ),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = MsiColors.ButtonText,
                    disabledContainerColor = Color.Transparent,
                    disabledContentColor = MsiColors.ButtonText.copy(alpha = 0.75f)
                )
            ) {
                Icon(painter = painterResource(R.drawable.ic_msi_refresh),
                    contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(9.dp))
                Text(
                    when {
                        state.isScanning -> "جارٍ الفحص"
                        state.applications.isEmpty() && state.lastScanAt != null && !state.hasLoadedScanSnapshot ->
                            "تحميل قائمة التطبيقات الحالية"
                        state.lastScanAt == null -> "ابدأ الفحص"
                        else -> "إعادة الفحص"
                    },
                    style = MaterialTheme.typography.titleSmall)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { showIndicatorInfo = true }) { Text("كيف حُسب المؤشر؟") }
                if (state.error != null) Text(state.error, color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
            }
        }

        val deviceEvidence = state.deviceSecurity
        val adbValue = deviceEvidence?.let { displayDeviceEvidence(it.adbEnabled) } ?: "لم يُفحص"
        val developerValue = deviceEvidence?.let { displayDeviceEvidence(it.developerOptionsEnabled) } ?: "لم يُفحص"
        val networkValue = when (state.vpnActive) { true -> "نشط"; false -> "غير نشط"; null -> "غير معروف" }
        val adbAccent = if (
            deviceEvidence != null &&
            deviceEvidence.adbEnabled.availability == EvidenceAvailability.AVAILABLE &&
            deviceEvidence.adbEnabled.value == "disabled"
        ) semantic.calm else semantic.review
        val developerAccent = if (
            deviceEvidence != null &&
            deviceEvidence.developerOptionsEnabled.availability == EvidenceAvailability.AVAILABLE &&
            deviceEvidence.developerOptionsEnabled.value == "disabled"
        ) semantic.calm else semantic.review
        val beamTransition = if (state.isScanning) rememberInfiniteTransition(label = "dashboard-scan-beam") else null
        val beamPosition by if (beamTransition != null) {
            beamTransition.animateFloat(-0.35f, 1.35f,
                infiniteRepeatable(tween(1600), RepeatMode.Restart), label = "scan-beam-position")
        } else remember { mutableStateOf(0f) }

        MsiSectionHeading("مؤشرات الجهاز", "حالة مختصرة من آخر قراءة متاحة.")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecurityStatusTile("حالة ADB", adbValue, "تصحيح USB", R.drawable.ic_msi_tools,
                adbAccent, state.isScanning, beamPosition, Modifier.weight(1f))
            SecurityStatusTile("خيارات المطوّر", developerValue, "إعدادات المطوّر",
                R.drawable.ic_msi_search, developerAccent, state.isScanning, beamPosition,
                Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecurityStatusTile("الشبكة / VPN", networkValue, "وقت آخر فحص",
                R.drawable.ic_msi_network,
                when (state.vpnActive) { true -> semantic.info; false -> semantic.calm; null -> semantic.review },
                state.isScanning, beamPosition, Modifier.weight(1f))
            SecurityStatusTile("أحداث التطبيقات", state.timelineEvents.size.toString(),
                "أحداث في السجل المحلي", R.drawable.ic_msi_timeline, semantic.info,
                state.isScanning, beamPosition, Modifier.weight(1f),
                onClick = { onNavigate(MsiDestination.TIMELINE) })
        }

        BatteryUsageCard(
            summary = state.batteryUsage,
            isLoading = state.isLoadingBatteryUsage,
            isTrackingEnabled = state.batteryTrackingEnabled
        )

        MsiSectionHeading("مؤشرات الفحص", "كل بطاقة تفتح التطبيقات المرتبطة بالمؤشر.")
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MsiMetricCard(
                title = "إجمالي التطبيقات",
                value = summary.totalApplications.toString(),
                detail = "تطبيقات ظهرت للنظام",
                accent = semantic.calm,
                iconRes = R.drawable.ic_msi_apps,
                onClick = { onOpenFilter(AppFilter.ALL) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            MsiMetricCard(
                title = "وصول خاص نشط",
                value = summary.activeSpecialAccess.toString(),
                detail = "يستحق مراجعة السياق",
                accent = semantic.attention,
                iconRes = R.drawable.ic_msi_key,
                onClick = { onOpenFilter(AppFilter.ACTIVE_SPECIAL) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MsiMetricCard(
                title = "صلاحيات حساسة",
                value = summary.applicationsWithSensitivePermissions.toString(),
                detail = "لدى التطبيقات",
                accent = semantic.info,
                iconRes = R.drawable.ic_msi_eye,
                onClick = { onOpenFilter(AppFilter.SENSITIVE) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            MsiMetricCard(
                title = "طلبات وصول خاص",
                value = summary.requestedSpecialAccess.toString(),
                detail = "لا تعني أنها مفعّلة",
                accent = semantic.review,
                iconRes = R.drawable.ic_msi_permissions,
                onClick = { onOpenFilter(AppFilter.REQUESTED_SPECIAL) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
        MsiMetricRow(
            title = "بيانات فحص غير مكتملة",
            value = summary.applicationsWithIncompleteEvidence.toString(),
            detail = "تطبيقات تحتاج مراجعة حدود القراءة",
            accent = semantic.review,
            iconRes = R.drawable.ic_msi_warning,
            onClick = { onOpenFilter(AppFilter.INCOMPLETE) }
        )

        MsiCard {
            MsiSectionHeading("تغيّر منذ آخر فحص")
            if (previous == null) {
                Text(
                    "سيظهر التغيّر بعد إتمام فحص ثانٍ. السجلات القديمة قبل هذا الإصدار لا تحتوي على تفاصيل التطبيقات.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                DeltaLine("عدد التطبيقات", summary.totalApplications - previous.totalApplications, neutral = true)
                MsiDivider()
                DeltaLine("وصول خاص نشط", summary.activeSpecialAccess - previous.activeSpecialAccess)
                MsiDivider()
                DeltaLine("طلبات وصول خاص", summary.requestedSpecialAccess - previous.requestedSpecialAccess)
                MsiDivider()
                DeltaLine(
                    "تطبيقات بصلاحيات حساسة",
                    summary.applicationsWithSensitivePermissions - previous.sensitivePermissions
                )
            }
        }

        MsiCard {
            MsiSectionHeading("أمان نظام Android", "لقطة مؤشرات النظام من آخر فحص محفوظ.")
            val device = state.deviceSecurity
            if (device == null) {
                Text(
                    "لا توجد لقطة أمان للنظام في سجل الفحص بعد. ابدأ فحصًا لقراءة البيانات المتاحة.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                Column {
                    MsiKeyValueRow("إصدار Android", displayDeviceEvidence(device.androidRelease))
                    MsiDivider()
                    MsiKeyValueRow("مستوى تصحيح الأمان", displayDeviceEvidence(device.securityPatch))
                    MsiDivider()
                    MsiKeyValueRow("قفل الشاشة", displayDeviceEvidence(device.secureScreenLock))
                    MsiDivider()
                    MsiKeyValueRow("تشفير التخزين", displayDeviceEvidence(device.storageEncryption))
                    MsiDivider()
                    MsiKeyValueRow("حالة ADB", displayDeviceEvidence(device.adbEnabled))
                }
                Text(
                    "آخر قراءة: ${formatLocalDate(device.collectedAt)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            OutlinedButton(
                onClick = { onNavigate(MsiDestination.TOOLS) },
                shape = ButtonShape,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("تفاصيل أمان النظام") }
        }

        MsiCard {
            MsiSectionHeading("آخر الأحداث")
            val latestEvents = state.timelineEvents.take(3)
            if (latestEvents.isEmpty()) {
                Text(
                    "لا توجد أحداث مسجلة بعد. ستظهر تغيّرات الأدلة بين الفحوصات هنا.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                latestEvents.forEachIndexed { index, event ->
                    if (index > 0) MsiDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            event.title,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            event.details,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            formatLocalDate(event.occurredAt),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = { onNavigate(MsiDestination.HISTORY) },
                shape = ButtonShape,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("عرض سجل الأحداث") }
        }

        MsiCard {
            MsiSectionHeading("حالة اتصال الجهاز")
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                MsiIconBadge(
                    iconRes = R.drawable.ic_msi_network,
                    tint = when (state.vpnActive) {
                        true -> semantic.info
                        false -> MaterialTheme.colorScheme.onSurfaceVariant
                        null -> semantic.review
                    },
                    size = 40.dp
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        when (state.vpnActive) {
                            true -> "تم رصد VPN على الشبكة الافتراضية الحالية التي يراها MSI."
                            false -> "رُصد عدم وجود اتصال VPN نشط وقت الفحص."
                            null -> "تعذّر تحديد حالة VPN من بيانات Android المتاحة."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "تعكس المعلومة الشبكة الافتراضية التي يراها MSI فقط؛ ولا تحدد التطبيق الذي أنشأ VPN أو مسارات اتصال كل التطبيقات.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        MsiSectionHeading("الوصول السريع")
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MsiActionTile(
                title = "التطبيقات",
                iconRes = R.drawable.ic_msi_apps,
                onClick = { onNavigate(MsiDestination.APPLICATIONS) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            MsiActionTile(
                title = "الصلاحيات",
                iconRes = R.drawable.ic_msi_permissions,
                onClick = { onNavigate(MsiDestination.PERMISSIONS) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MsiActionTile(
                title = "سجل الفحص",
                iconRes = R.drawable.ic_msi_history,
                onClick = { onNavigate(MsiDestination.HISTORY) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            MsiActionTile(
                title = "تصدير التقرير",
                iconRes = R.drawable.ic_msi_export,
                onClick = onShareReport,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
        Text(
            "مبدأ MSI: إظهار الأدلة المتاحة وحدودها، وترك قرارات تغيير الصلاحيات للمستخدم داخل إعدادات Android.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = 12.dp)
        )
    }
    }

    if (showIndicatorInfo) {
        AlertDialog(
            onDismissRequest = { showIndicatorInfo = false },
            title = { Text("طريقة حساب مؤشر الانتباه") },
            text = {
                Text(
                    "يحتاج انتباه: عند رصد خدمة إمكانية وصول مفعّلة أو مسؤول جهاز نشط. بيانات غير مكتملة: عندما يتعذر التحقق من بعض مصادر الوصول الخاص، ولا يجوز افتراض أنها غير مفعّلة. يحتاج مراجعة: عند وجود طلب إعداد وصول خاص دون إثبات تفعيله. هادئ: لم تظهر المؤشرات المحددة ضمن البيانات التي أمكن قراءتها فقط. هذا المؤشر ليس شهادة أمان شاملة."
                )
            },
            confirmButton = {
                TextButton(onClick = { showIndicatorInfo = false }) { Text("فهمت") }
            }
        )
    }
}

@Composable
private fun SecurityGauge(progress: Float?, monitoringActive: Boolean) {
    val pulseTransition = if (monitoringActive) {
        rememberInfiniteTransition(label = "monitoring-gauge-pulse")
    } else null
    val scale by if (pulseTransition != null) {
        pulseTransition.animateFloat(
            initialValue = 0.97f,
            targetValue = 1.035f,
            animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
            label = "monitoring-gauge-scale"
        )
    } else remember { mutableStateOf(1f) }
    Box(Modifier.size(142.dp).graphicsLayer { scaleX = scale; scaleY = scale },
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            if (monitoringActive) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(MsiColors.Cyan.copy(alpha = 0.18f), Color.Transparent)
                    ),
                    radius = size.minDimension * 0.29f
                )
            }
            val stroke = 9.dp.toPx()
            val inset = stroke / 2f
            val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
            drawArc(MsiColors.GaugeTrack, -90f, 360f, false, Offset(inset, inset), arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round))
            if (progress != null) drawArc(MsiColors.Cyan, -90f, 360f * progress, false,
                Offset(inset, inset), arcSize, style = Stroke(width = stroke, cap = StrokeCap.Round))
            else if (monitoringActive) drawArc(MsiColors.Cyan.copy(alpha = 0.9f), -90f, 72f,
                false, Offset(inset, inset), arcSize, style = Stroke(width = stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painter = painterResource(R.drawable.ic_msi_shield), contentDescription = "شعار MSI",
                tint = MsiColors.Cyan, modifier = Modifier.size(35.dp))
            Text(if (progress != null) "${(progress * 100f).roundToInt()}%" else "MSI",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"))
            if (progress != null) Text("تقدم الفحص",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun SecurityStatusTile(
    title: String, value: String, detail: String, iconRes: Int, accent: Color,
    isScanning: Boolean, beamPosition: Float, modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(20.dp)
    val action = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    Card(
        modifier = modifier
            .shadow(
                elevation = if (accent == MsiColors.Critical || accent == MsiColors.Warning) 9.dp else 0.dp,
                shape = shape,
                ambientColor = accent.copy(alpha = 0.18f),
                spotColor = accent.copy(alpha = 0.18f)
            )
            .heightIn(min = 126.dp).then(action)
            .drawWithContent {
                drawContent()
                if (isScanning) {
                    val x = size.width * beamPosition
                    drawRect(brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, MsiColors.Cyan.copy(alpha = 0.13f), Color.Transparent),
                        start = Offset(x - size.width * 0.22f, 0f),
                        end = Offset(x + size.width * 0.22f, size.height)
                    ))
                }
            }
            .semantics { contentDescription = "$title: $value. $detail" },
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
        border = BorderStroke(1.dp, if (accent == MsiColors.Critical || accent == MsiColors.Warning)
            accent.copy(alpha = 0.58f) else MsiColors.Outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                MsiIconBadge(iconRes = iconRes, tint = accent, size = 36.dp)
                MsiStatusChip(text = value, color = accent)
            }
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DeltaLine(label: String, delta: Int, neutral: Boolean = false) {
    val semantic = msiSemanticColors()
    val color: Color = when {
        delta == 0 || neutral -> MaterialTheme.colorScheme.onSurfaceVariant
        delta > 0 -> semantic.review
        else -> semantic.calm
    }
    val sign = if (delta > 0) "+" else ""
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        MsiStatusChip(text = "\u200E$sign$delta", color = color)
    }
}

private fun displayDeviceEvidence(evidence: DeviceSecurityEvidence): String =
    when (evidence.availability) {
        EvidenceAvailability.UNAVAILABLE -> "غير متاح"
        EvidenceAvailability.UNSUPPORTED -> "غير مدعوم"
        EvidenceAvailability.ACCESS_DENIED -> "رفض Android الوصول"
        EvidenceAvailability.ERROR -> "تعذرت القراءة"
        EvidenceAvailability.AVAILABLE -> when (evidence.value) {
            "enabled" -> "مفعّل"
            "disabled" -> "غير مفعّل"
            "active" -> "التشفير نشط"
            "active_per_user" -> "التشفير نشط والمفتاح مرتبط بالمستخدم أو الملف الشخصي"
            "active_default_key" -> "التشفير نشط لكن المفتاح الافتراضي غير محمي ببيانات اعتماد المستخدم"
            "inactive" -> "غير نشط"
            "activating" -> "جارٍ التفعيل"
            else -> evidence.value ?: "غير متاح"
        }
    }

private fun formatLocalDate(time: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault())
        .apply { timeZone = TimeZone.getDefault() }
        .format(Date(time))

@Preview(showBackground = true)
@Composable
private fun DashboardScreenPreview() {
    MsiTheme {
        DashboardScreen(
            state = MsiUiState(),
            onScan = {},
            onNavigate = {},
            onShareReport = {},
            onOpenFilter = {}
        )
    }
}
