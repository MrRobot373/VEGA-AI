package com.gemai.ivi2

import android.content.pm.PackageInfo
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Tube
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowWebView
import org.robolectric.util.ReflectionHelpers
import java.util.concurrent.TimeUnit

/** Android may end the web page's process at any time (memory, a crash). An app that doesn't answer that is ended too. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class TubeTest {
    private lateinit var tube: Tube
    private val gone = object : RenderProcessGoneDetail() { override fun didCrash() = false; override fun rendererPriorityAtExit() = 0 }
    private fun pass(ms: Long) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS) }
    private fun finder() = ReflectionHelpers.getField<WebView?>(tube, "finder")
    private fun end(v: WebView) = shadowOf(v).webViewClient.onRenderProcessGone(v, gone)

    @Before fun unit() { Ivi.forget(); ShadowWebView.setCurrentWebViewPackage(PackageInfo().apply { packageName = "com.google.android.webview" }); tube = Ivi.get(ApplicationProvider.getApplicationContext()).tube }

    @Test fun aLostSearchPageIsOpenedOnceMore() {
        tube.search("Hanuman Chalisa", true); val first = finder()!!
        assertTrue("answered, or Android ends the app", end(first)); pass(600)
        assertNotSame(first, finder()); assertEquals(Tube.State.SEARCHING, tube.state); assertEquals("Hanuman Chalisa", tube.query)
        assertTrue(end(finder()!!)); pass(600); assertEquals(Tube.State.STOPPED, tube.state)
        tube.search("old songs", true); assertEquals(Tube.State.SEARCHING, tube.state)
    }

    @Test fun aPageThatHangsIsGivenUp() { tube.search("Hanuman Chalisa", true); pass(Tube.PATIENCE + 3500); assertEquals(Tube.State.STOPPED, tube.state) }

    @Test fun aLostPlayerIsReplacedAndGoesOn() {
        tube.pretend((1..3).map { Tube.Video("abcdefghij$it", "Song $it", "Channel", "4:00") }, playing = 1); val first = tube.player; val made = tube.made
        assertTrue(end(first)); pass(600)
        assertNotSame(first, tube.player); assertEquals(made + 1, tube.made); assertEquals(1, tube.index); assertTrue(tube.onScreen)
        assertTrue(end(tube.player)); pass(600); assertEquals(Tube.State.STOPPED, tube.state)
    }
}
