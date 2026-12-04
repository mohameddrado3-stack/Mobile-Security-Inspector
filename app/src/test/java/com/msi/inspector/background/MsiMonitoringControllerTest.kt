package com.msi.inspector.background

import com.msi.inspector.background.MsiMonitoringController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MsiMonitoringControllerTest {
    @Test
    fun requestToStartDoesNotMarkServiceEnabledBeforeForegroundStartup() {
        val context = RuntimeEnvironment.getApplication()
        MsiMonitoringController.disable(context)

        MsiMonitoringController.markStartRequested(context)

        assertTrue(MsiMonitoringController.isStartRequested(context))
        assertFalse(MsiMonitoringController.isEnabled(context))

        MsiMonitoringController.markStartFailed(context)
        assertFalse(MsiMonitoringController.isStartRequested(context))
        assertFalse(MsiMonitoringController.isEnabled(context))
    }

    @Test
    fun scanOutcomeIsStoredLocallyAndSuccessClearsPreviousFailure() {
        val context = RuntimeEnvironment.getApplication()
        MsiMonitoringController.recordScanFailed(context, "IllegalStateException: private detail")

        assertEquals("IllegalStateExceptionprivatedetail", MsiMonitoringController.lastScanError(context))
        assertNull(MsiMonitoringController.lastScanCompletedAt(context))

        MsiMonitoringController.recordScanSucceeded(context, 123456L)

        assertEquals(123456L, MsiMonitoringController.lastScanCompletedAt(context))
        assertNull(MsiMonitoringController.lastScanError(context))
    }

    @Test
    fun serviceIsOnlyMarkedEnabledAfterForegroundStartupAcknowledgement() {
        val context = RuntimeEnvironment.getApplication()
        MsiMonitoringController.disable(context)

        MsiMonitoringController.markStartRequested(context)
        assertFalse(MsiMonitoringController.isEnabled(context))

        MsiMonitoringController.markStarted(context)

        assertTrue(MsiMonitoringController.isEnabled(context))
        assertFalse(MsiMonitoringController.isStartRequested(context))

        MsiMonitoringController.disable(context)
        assertFalse(MsiMonitoringController.isEnabled(context))
        assertFalse(MsiMonitoringController.isStartRequested(context))
    }
}
