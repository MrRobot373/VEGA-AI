package com.gemai.ivi2.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Tab
import com.gemai.ivi2.core.Web

private val SITES = listOf("News" to "https://news.google.com", "Cricket" to "live cricket score", "Weather" to "weather today", "Wikipedia" to "https://www.wikipedia.org", "Trains" to "train running status", "Traffic" to "traffic news today")

/** The page itself, beside the panel or across the screen. Behind a cover while the car moves. */
@Composable
fun BoxScope.WebPage(ivi: Ivi) {
    if (ivi.tab != Tab.WEB || !ivi.web.open || ivi.people.valet) return
    val w by animateDpAsState(if (ivi.webWide) 1132.dp else 788.dp, tween(280), label = "w"); val h by animateDpAsState(if (ivi.webWide) 664.dp else 600.dp, tween(280), label = "h"); val y by animateDpAsState(if (ivi.webWide) 28.dp else 92.dp, tween(280), label = "y")
    Box(Modifier.offset(22.dp, y).size(w, h).clip(RoundedCornerShape(18.dp)).background(C.panel)) {
        if (ivi.m.car.speedKmh > 0) Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) { Icon("car-front", C.t2, 44.dp); Spacer(Modifier.height(14.dp)); T("The page comes back when the car stands", 20f, C.t2, align = TextAlign.Center) }
        else {
            androidx.compose.runtime.key(ivi.starts, ivi.web.made) { AndroidView({ ivi.web.detached() }, Modifier.fillMaxSize()) }
            if (ivi.web.problem) Column(Modifier.fillMaxSize().background(C.panel), Arrangement.Center, Alignment.CenterHorizontally) { T("This page didn't open", 24f); Spacer(Modifier.height(8.dp)); T("Check the internet connection", 17f, C.t2); Spacer(Modifier.height(18.dp)); Pill("Try again", true) { ivi.web.again() } }
        }
        if (ivi.web.loading < 100) Box(Modifier.fillMaxWidth(ivi.web.loading / 100f).height(3.dp).background(C.cool))
        if (ivi.webWide) Box(Modifier.align(Alignment.TopEnd).offset((-12).dp, 12.dp)) { Round("minimize", "Smaller page", 48.dp, C.panel, glyph = 20.dp) { ivi.touched(); ivi.webWide = false } }
    }
}

@Composable
fun ColumnScope.WebPanel(ivi: Ivi) {
    val w = ivi.web
    Head("Browser") { if (w.open) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (!LocalOver.current) Round("maximize", "Larger page", 38.dp, glyph = 18.dp) { ivi.touched(); ivi.webWide = true }; Round("x", "Close the page", 38.dp, glyph = 18.dp) { ivi.touched(); w.close(); ivi.webWide = false } } }
    if (!w.available) { Empty("Android's web part (WebView) is missing on this unit"); return }
    Item(if (w.open) w.title.ifBlank { Web.host(w.address) } else "Search or type an address", if (w.open) Web.host(w.address) else "", "search", height = 58.dp) { ivi.type("web") }
    if (w.open) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Round("arrow-left", "Back", 56.dp, color = if (w.canBack) C.t else C.t3, glyph = 22.dp) { ivi.touched(); w.back() }; Round("arrow-right", "Forward", 56.dp, color = if (w.canForward) C.t else C.t3, glyph = 22.dp) { ivi.touched(); w.forward() }
        Round("refresh-cw", "Load again", 56.dp, glyph = 21.dp) { ivi.touched(); w.again() }; Round("chevron-up", "Page up", 56.dp) { ivi.touched(); w.scroll(false) }; Round("chevron-down", "Page down", 56.dp) { ivi.touched(); w.scroll(true) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { for (r in SITES.chunked(2)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for ((n, a) in r) Word(n, modifier = Modifier.weight(1f), height = 52.dp) { ivi.touched(); w.go(a) } } }
    Spacer(Modifier.weight(1f))
    T("Say \"search the web for\" and what you want to know.", 15f, C.t3, lines = 2, line = 1.3f)
    Word("Forget pages and sign-ins", modifier = Modifier.fillMaxWidth(), height = 46.dp) { ivi.touched(); w.forget(); ivi.tell("The browser has forgotten everything") }
}
