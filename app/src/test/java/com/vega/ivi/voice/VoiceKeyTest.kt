package com.vega.ivi.voice

import android.view.KeyEvent.ACTION_DOWN
import android.view.KeyEvent.ACTION_UP
import android.view.KeyEvent.KEYCODE_BACK
import android.view.KeyEvent.KEYCODE_MEDIA_NEXT
import android.view.KeyEvent.KEYCODE_VOICE_ASSIST
import android.view.KeyEvent.KEYCODE_VOLUME_UP
import com.vega.ivi.voice.VoiceKey.Action.CONSUME
import com.vega.ivi.voice.VoiceKey.Action.LEARNED
import com.vega.ivi.voice.VoiceKey.Action.PASS
import com.vega.ivi.voice.VoiceKey.Action.TRIGGER
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceKeyTest {
    @Test fun standardVoiceKeyTriggersOnRelease() {
        assertEquals(CONSUME, VoiceKey.decide(KEYCODE_VOICE_ASSIST, ACTION_DOWN, 0, 0, false))
        assertEquals(CONSUME, VoiceKey.decide(KEYCODE_VOICE_ASSIST, ACTION_DOWN, 3, 0, false)) // held: no repeats
        assertEquals(TRIGGER, VoiceKey.decide(KEYCODE_VOICE_ASSIST, ACTION_UP, 0, 0, false))
        assertEquals(PASS, VoiceKey.decide(KEYCODE_MEDIA_NEXT, ACTION_UP, 0, 0, false))
    }

    @Test fun learnsAnyHeadUnitKeyThenUsesOnlyThatOne() {
        assertEquals(LEARNED, VoiceKey.decide(KEYCODE_MEDIA_NEXT, ACTION_DOWN, 0, 0, learning = true))
        assertEquals(CONSUME, VoiceKey.decide(KEYCODE_MEDIA_NEXT, ACTION_UP, 0, 0, learning = true))
        assertEquals(TRIGGER, VoiceKey.decide(KEYCODE_MEDIA_NEXT, ACTION_UP, 0, KEYCODE_MEDIA_NEXT, false))
        assertEquals("once learned, the standard key is the head unit's again", PASS, VoiceKey.decide(KEYCODE_VOICE_ASSIST, ACTION_UP, 0, KEYCODE_MEDIA_NEXT, false))
    }

    @Test fun neverTakesBackHomeOrVolume() {
        assertEquals(PASS, VoiceKey.decide(KEYCODE_BACK, ACTION_DOWN, 0, 0, learning = true))
        assertEquals(PASS, VoiceKey.decide(KEYCODE_VOLUME_UP, ACTION_DOWN, 0, 0, learning = true))
        assertEquals(PASS, VoiceKey.decide(KEYCODE_VOLUME_UP, ACTION_UP, 0, KEYCODE_VOLUME_UP, false))
    }
}
