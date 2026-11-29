package com.vega.ivi.core

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class SettingsMigrationTest {
    @Test fun oldInstallsGetWakeLoopOffOnce() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        // a settings file written by the first test build: version field absent, wake word on, other choices kept
        val dir = ctx.filesDir
        dir.listFiles()?.filter { it.name.endsWith(".json") }?.forEach { it.delete() }
        SettingsStore(ctx).updateUser { it.copy(wakeWord = true, privacyMode = true, version = 1) }
        val s = SettingsStore(ctx)
        assertFalse(s.user.value.wakeWord)
        assertEquals(true, s.user.value.privacyMode)
        assertEquals(SETTINGS_VERSION, s.user.value.version)
        // turning it back on afterwards sticks
        s.updateUser { it.copy(wakeWord = true) }
        assertEquals(true, SettingsStore(ctx).user.value.wakeWord)
        assertEquals("en-IN", VoiceLang.AUTO.tag)
    }
}
