package com.msi.inspector.background

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.msi.inspector.background.MsiMonitoringController
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MsiMonitoringControllerTest {
    @Test
    fun requestToStartDoesNotMarkServiceEnabledBeforeForegroundStartup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        MsiMonitoringController.disable(context)

        MsiMonitoringController.markStartRequested(context)

        assertTrue(MsiMonitoringController.isStartRequested(context))
        assertFalse(MsiMonitoringController.isEnabled(context))

        MsiMonitoringController.markStartFailed(context)
        assertFalse(MsiMonitoringController.isStartRequested(context))
        assertFalse(MsiMonitoringController.isEnabled(context))
    }

    @Test
    fun serviceIsOnlyMarkedEnabledAfterForegroundStartupAcknowledgement() {
        val context = ApplicationProvider.getApplicationContext<Context>()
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
