package com.msi.inspector.data.history

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SecurityInspectionHistoryStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun webHistoryPersistsOnlyTheDomainNotTheFullUrl() {
        val store = SecurityInspectionHistoryStore(context)
        store.clear()

        store.record(
            type = SecurityInspectionHistoryStore.TYPE_WEB,
            target = "https://example.com/login?token=private#section",
            verdict = "يحتاج مراجعة",
            score = 15
        )

        val entry = store.load(SecurityInspectionHistoryStore.TYPE_WEB).single()
        assertEquals("example.com", entry.target)
        assertEquals("يحتاج مراجعة", entry.verdict)
        assertEquals(15, entry.score)
    }

    @Test
    fun APKHistoryRejectsPathsAndStoresOnlyPackageIdentifiers() {
        val store = SecurityInspectionHistoryStore(context)
        store.clear()

        store.record(
            type = SecurityInspectionHistoryStore.TYPE_APK,
            target = "/storage/emulated/0/Download/sample.apk",
            verdict = "مؤشرات منخفضة",
            score = 0
        )
        assertEquals(0, store.load(SecurityInspectionHistoryStore.TYPE_APK).size)

        store.record(
            type = SecurityInspectionHistoryStore.TYPE_APK,
            target = "com.example.sample",
            verdict = "مؤشرات منخفضة",
            score = 0
        )
        assertEquals(
            "com.example.sample",
            store.load(SecurityInspectionHistoryStore.TYPE_APK).single().target
        )
    }

    @Test
    fun historyCanBeClearedByTypeWithoutDeletingOtherRecords() {
        val store = SecurityInspectionHistoryStore(context)
        store.clear()
        store.record(SecurityInspectionHistoryStore.TYPE_WEB, "example.com", "مؤشرات منخفضة", 0)
        store.record(SecurityInspectionHistoryStore.TYPE_APK, "com.example.sample", "يحتاج مراجعة", 25)

        store.clear(SecurityInspectionHistoryStore.TYPE_WEB)

        assertEquals(0, store.load(SecurityInspectionHistoryStore.TYPE_WEB).size)
        assertEquals(1, store.load(SecurityInspectionHistoryStore.TYPE_APK).size)
    }
}
