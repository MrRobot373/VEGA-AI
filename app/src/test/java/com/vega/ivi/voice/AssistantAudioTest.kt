package com.vega.ivi.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.AudioDeviceInfoBuilder

@RunWith(RobolectricTestRunner::class)
class AssistantAudioTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Test fun ducksMusicWhileSpeakingThenGivesItBack() {
        val a = AssistantAudio(ctx)
        a.begin()
        val req = shadowOf(am).lastAudioFocusRequest
        assertNotNull(req)
        assertEquals(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK, req.durationHint)
        assertEquals(AudioAttributes.USAGE_ASSISTANT, req.audioFocusRequest.audioAttributes.usage)
        assertTrue(a.holding)
        a.end()
        assertFalse(a.holding)
        assertNotNull("focus released so the music comes back", shadowOf(am).lastAbandonedAudioFocusRequest)
    }

    @Test fun leadInOnlyWithBluetoothOutput() {
        val a = AssistantAudio(ctx)
        shadowOf(am).setOutputDevices(listOf(AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER).build()))
        assertFalse(a.bluetoothOut())
        shadowOf(am).setOutputDevices(listOf(AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP).build()))
        assertTrue(a.bluetoothOut())
    }
}
