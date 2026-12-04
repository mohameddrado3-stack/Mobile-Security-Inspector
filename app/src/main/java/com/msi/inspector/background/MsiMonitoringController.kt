package com.msi.inspector.background

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object MsiMonitoringController {
    private const val PREFERENCES_NAME = "msi_preferences"
    private const val KEY_ENABLED = "active_monitoring_enabled"
    private const val KEY_START_REQUESTED = "active_monitoring_start_requested"
    private const val KEY_LAST_SCAN_COMPLETED_AT = "active_monitoring_last_scan_completed_at"
    private const val KEY_LAST_SCAN_ERROR = "active_monitoring_last_scan_error"
    private const val PERIODIC_WORK_NAME = "msi_active_monitoring_periodic"
    private const val EVENT_WORK_NAME = "msi_active_monitoring_event_scan"

    const val ACTION_START = "com.msi.inspector.action.START_MONITORING"

    fun isEnabled(context: Context): Boolean =
        preferences(context).getBoolean(KEY_ENABLED, false)

    fun isStartRequested(context: Context): Boolean =
        preferences(context).getBoolean(KEY_START_REQUESTED, false)

    fun lastScanCompletedAt(context: Context): Long? =
        preferences(context).getLong(KEY_LAST_SCAN_COMPLETED_AT, 0L).takeIf { it > 0L }

    fun lastScanError(context: Context): String? =
        preferences(context).getString(KEY_LAST_SCAN_ERROR, null)

    fun recordScanSucceeded(
        context: Context,
        completedAtMillis: Long = System.currentTimeMillis()
    ) {
        preferences(context).edit()
            .putLong(KEY_LAST_SCAN_COMPLETED_AT, completedAtMillis)
            .remove(KEY_LAST_SCAN_ERROR)
            .apply()
    }

    fun recordScanFailed(context: Context, failureType: String) {
        val safeFailureType = failureType
            .substringBefore(':')
            .substringBefore(' ')
            .filter { it.isLetterOrDigit() || it == '_' }
            .take(48)
            .ifBlank { "UnknownFailure" }
        preferences(context).edit()
            .putString(KEY_LAST_SCAN_ERROR, safeFailureType)
            .apply()
    }

    fun markStartRequested(context: Context) {
        preferences(context).edit()
            .putBoolean(KEY_START_REQUESTED, true)
            .putBoolean(KEY_ENABLED, false)
            .apply()
    }

    @Synchronized
    fun enable(context: Context) {
        val appContext = context.applicationContext
        if (isEnabled(appContext) || isStartRequested(appContext)) return
        markStartRequested(appContext)
        try {
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, MsiMonitoringService::class.java).setAction(ACTION_START)
            )
        } catch (exception: Exception) {
            markStartFailed(appContext)
            throw exception
        }
    }

    fun markStarted(context: Context) {
        val appContext = context.applicationContext
        preferences(appContext).edit()
            .putBoolean(KEY_START_REQUESTED, false)
            .putBoolean(KEY_ENABLED, true)
            .apply()

        runCatching {
            val periodicRequest =
                PeriodicWorkRequestBuilder<MsiMonitoringWorker>(6, TimeUnit.HOURS)
                    .setConstraints(
                        Constraints.Builder()
                            .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                            .setRequiresBatteryNotLow(true)
                            .build()
                    )
                    .build()

            WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                periodicRequest
            )
        }
    }

    fun markStartFailed(context: Context) {
        val appContext = context.applicationContext
        preferences(appContext).edit()
            .putBoolean(KEY_ENABLED, false)
            .putBoolean(KEY_START_REQUESTED, false)
            .apply()
        cancelMonitoringWork(appContext)
    }

    fun disable(context: Context) {
        val appContext = context.applicationContext
        preferences(appContext).edit()
            .putBoolean(KEY_ENABLED, false)
            .putBoolean(KEY_START_REQUESTED, false)
            .apply()

        cancelMonitoringWork(appContext)
        runCatching {
            appContext.stopService(Intent(appContext, MsiMonitoringService::class.java))
        }
    }

    fun queueEventScan(context: Context) {
        val appContext = context.applicationContext
        if (!isEnabled(appContext)) return

        val request = OneTimeWorkRequestBuilder<MsiMonitoringWorker>()
            .setInitialDelay(2, TimeUnit.SECONDS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .build()
            )
            .build()

        runCatching {
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                EVENT_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }

    private fun cancelMonitoringWork(context: Context) {
        runCatching {
            val workManager = WorkManager.getInstance(context)
            workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
            workManager.cancelUniqueWork(EVENT_WORK_NAME)
        }
    }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
}
