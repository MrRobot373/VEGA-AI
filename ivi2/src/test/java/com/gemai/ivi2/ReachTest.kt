package com.gemai.ivi2

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.gemai.ivi2.core.*
import com.gemai.ivi2.ui.Screen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every button of the car's own pages is there at once, whole, and big enough for a finger on the road. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class ReachTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var turn by mutableIntStateOf(0)

    private fun name(n: SemanticsNode): String = n.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }?.joinToString()
        ?: n.config.getOrElseNullable(SemanticsProperties.Text) { null }?.joinToString { it.text } ?: n.children.joinToString(" ") { name(it) }
    private fun faults(where: String): List<String> {
        val click = SemanticsMatcher("can be tapped") { it.config.contains(SemanticsActions.OnClick) }
        return rule.onAllNodes(click, useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { n ->
            val seen = n.boundsInRoot
            when {
                seen.height < n.size.height - 1 || seen.width < n.size.width - 1 -> "$where: \"${name(n)}\" shows ${seen.width.toInt()}x${seen.height.toInt()} of ${n.size.width}x${n.size.height}"
                n.size.height < 38 || n.size.width < 38 -> "$where: \"${name(n)}\" is only ${n.size.width}x${n.size.height}"
                else -> null
            }
        }
    }

    @Test fun `nothing on the car's pages is hidden, cut off or tiny`() {
        Ivi.forget(); Calls.live.clear(); val ivi = Ivi.get(ApplicationProvider.getApplicationContext<Application>()); ivi.visible = true
        rule.mainClock.autoAdvance = false
        rule.setContent { key(turn) { Screen(ivi, still = true) } }
        val all = mutableListOf<String>()
        fun look(where: String, act: () -> Unit) { rule.runOnIdle { act(); ivi.m.syncCar(); turn++; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }; rule.mainClock.advanceTimeBy(500); rule.waitForIdle(); rule.mainClock.advanceTimeBy(200); all += faults(where) }
        for (t in Tab.entries) look(t.name) { ivi.open(t) }
        // Charge and Fuel are longer than the panel: what is under their fold is reached by scrolling, the rest is there at once.
        fun pages(car: String) { for (p in Ivi.CarPage.entries) look(if (p == Ivi.CarPage.ENERGY) "LONG $car" else "CAR $car ${p.title}") { ivi.open(Tab.CAR); ivi.carPage = p } }
        pages("petrol")
        look("CLIMATE, two zones") { ivi.open(Tab.CLIMATE); ivi.twoZones = true }
        ivi.people.add("Asha"); ivi.people.add("Vikram")
        for (p in listOf("people", "person:Asha", "voice:Asha", "welcome", "screen", "mic", "watch", "try")) look("PAGE $p") { ivi.open(Tab.SETTINGS); ivi.page = p }
        look("PAGE radio") { ivi.keep("radioApp", "x.radio"); ivi.open(Tab.MEDIA); ivi.radioOpen = true }
        look("PAGE valet") { ivi.people.use(People.VALET); ivi.open(Tab.PHONE) }
        rule.runOnIdle { ivi.people.back() }
        look("LIGHTS inside") { ivi.open(Tab.LIGHTS); ivi.lightsInside = true }
        look("LIGHTS, two colours") { ivi.m.setMoodColours(0xFF9A4D, 0x4D9DFF, false) }
        // The electric car, as it comes and with as little as one can order.
        look("CAR electric") { ivi.fit(fresh = true) { ivi.garage.kind = Garage.Kind.ELECTRIC } }; pages("electric"); look("SEATS rear") { ivi.open(Tab.SEATS); ivi.rearSeats = true; ivi.shot = Shot.BELTS }; look("LIGHTS electric") { ivi.open(Tab.LIGHTS) }
        look("LONG this car") { ivi.open(Tab.SETTINGS); ivi.page = "car" }
        look("LONG bare") { ivi.fit { Garage.OPTIONS.forEach { ivi.garage.put(it.id, false) } } }; pages("bare"); look("SEATS bare") { ivi.open(Tab.SEATS) }; look("CLIMATE bare") { ivi.open(Tab.CLIMATE) }; look("LIGHTS bare") { ivi.open(Tab.LIGHTS); ivi.lightsInside = false }
        java.io.File("build/reach.txt").writeText(all.joinToString("\n"))
        val own = all.filter { f -> listOf("CAR", "CLIMATE", "SEATS", "LIGHTS", "MAP", "WEB", "PAGE person", "PAGE voice", "PAGE welcome", "PAGE screen", "PAGE mic", "PAGE valet").any { f.startsWith(it) } }
        assertTrue(own.joinToString("\n"), own.isEmpty())
    }
}
