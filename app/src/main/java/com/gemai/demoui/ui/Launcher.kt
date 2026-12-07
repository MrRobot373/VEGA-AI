package com.gemai.demoui.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.gemai.demoui.model.Cockpit
import com.gemai.demoui.platform.AppEntry
import kotlinx.coroutines.delay

private const val COLS = 6
private val tileBg = css("#ffffff14")

/** The "⋯" app tray: profile chips, then the demo apps in order, then every other installed app. */
@Composable
fun AppTray(m: Cockpit) {
    val st = LocalStage.current
    if (m.appToastOpen) {
        Abs(0, 0, st.w, st.h, Modifier.tap { m.toggleAppToast() })
        LaunchedEffect(Unit) { m.refreshApps() }
    }
    val a by animateFloatAsState(if (m.appToastOpen) 1f else 0f, tween(150, easing = EaseOut), label = "tray")
    if (a <= 0f) return
    val pw = 1140f; val ph = 700f
    Abs((st.w - pw) / 2, st.stageH - ph - 24, pw, ph,
        Modifier.graphicsLayer { alpha = a; translationY = 20f * (1 - a) }
            .boxShadow(RoundedCornerShape(24f.dpx), css("#0008"), dy = 16f, blur = 48f)
            .background(css("#161616f7"), RoundedCornerShape(24f.dpx)).tap { }) {
        // Profile header.
        Box(Modifier.at(30, 28, 64, 64).clip(RoundedCornerShape(14f.dpx)).background(css("#3a4552")), contentAlignment = Alignment.Center) {
            BasicText(m.profileName.take(1).uppercase(), style = ts(30f, css("#dfe7f0"), weight = 500, lineHeight = 36f), softWrap = false)
        }
        Txt(m.profileName, 112, 34, ts(24f, Color(0xD9FFFFFF), weight = 500, lineHeight = 30f))
        Txt("Gem profile", 112, 64, ts(18f, Color(0x73FFFFFF), lineHeight = 24f))
        var x = 400f
        for (n in m.profileNames) {
            val sel = n == m.profileName
            Box(Modifier.at(x, 36, 150, 48).clip(RoundedCornerShape(24f.dpx)).background(if (sel) css("#ffffff30") else tileBg).press { m.switchProfile(n) }, contentAlignment = Alignment.Center) {
                BasicText(n, style = ts(18f, if (sel) Color.White else Color(0xB3FFFFFF), weight = if (sel) 500 else 400, lineHeight = 24f), softWrap = false)
            }
            x += 162f
        }
        Abs(30, 108, pw - 60, 1, Modifier.background(Tok.Divider))

        val scroll = rememberScrollState()
        val tileW = (pw - 60) / COLS
        Box(Modifier.at(30, 124, pw - 60, ph - 148).verticalScroll(scroll)) {
            Column {
                m.appList.chunked(COLS).forEach { row ->
                    Row {
                        row.forEach { e -> AppTile(m, e, tileW) }
                    }
                }
                Spacer(Modifier.height(12.dpx))
            }
        }
    }
}

@Composable
private fun AppTile(m: Cockpit, e: AppEntry, w: Float) {
    val icon = remember(e.id, e.pkg) { m.apps.icon(e) }
    Box(Modifier.width(w.dpx).height(150.dpx).press { m.openApp(e) }, contentAlignment = Alignment.TopCenter) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(14.dpx))
            val dim = if (e.installed) 1f else .4f
            Box(Modifier.size(80.dpx).alpha(dim).clip(RoundedCornerShape(20f.dpx)).then(if (icon == null) Modifier.background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(css("#ffffff1f"), css("#ffffff0a")))).border(1.dpx, css("#ffffff14"), RoundedCornerShape(20f.dpx)) else Modifier), contentAlignment = Alignment.Center) {
                if (icon != null) Image(icon, null, Modifier.size(80.dpx), contentScale = ContentScale.Fit)
                else AppGlyph(e.id, 44f)
            }
            Spacer(Modifier.height(10.dpx))
            BasicText(e.label, Modifier.width((w - 12).dpx).alpha(dim), style = ts(17f, css("#dfe4ea"), lineHeight = 22f, align = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!e.installed) BasicText("Install", style = ts(14f, css("#6fb1ff"), lineHeight = 18f), softWrap = false)
        }
    }
}

/** The last real app opened, at the right end of the dock; tapping it returns to that app. */
@Composable
fun RecentSlot(m: Cockpit) {
    val e = m.recentApp ?: return
    val icon = remember(e.id) { m.apps.icon(e) }
    Abs(1848, 34, 52, 52, Modifier.clip(RoundedCornerShape(14f.dpx)).press { m.openApp(e) }) {
        if (icon != null) Image(icon, null, Modifier.size(52.dpx), contentScale = ContentScale.Fit)
        else Box(Modifier.size(52.dpx).background(tileBg), contentAlignment = Alignment.Center) { AppGlyph(e.id, 30f) }
    }
}

/** Startup splash. */
@Composable
fun BootScreen(m: Cockpit) {
    val st = LocalStage.current
    if (m.bootDone) return
    LaunchedEffect(Unit) { delay(1800); m.bootDone = true }
    val a by animateFloatAsState(1f, tween(900), label = "boot")
    Abs(0, 0, st.w, st.h, Modifier.background(Color.Black).tap { }) {
        Box(Modifier.at(0, 0, st.w, st.h).alpha(a), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText("GEM", style = ts(120f, Color.White, weight = 300, lineHeight = 130f, spacing = 24f), softWrap = false)
                Spacer(Modifier.height(10.dpx))
                BasicText("Starting", style = ts(22f, Color(0x66FFFFFF), lineHeight = 28f), softWrap = false)
            }
        }
    }
}

/** First-run steps: make Gem the Home app, then the optional permissions. Re-openable from Settings. */
@Composable
fun SetupWizard(m: Cockpit, onGrant: (String) -> Unit) {
    val st = LocalStage.current
    if (!m.setupOpen) return
    val home = m.apps.isDefaultHome()
    val c = m.caps
    Abs(0, 0, st.w, st.h, Modifier.background(css("#000000cc")).tap { }) {
        Abs((st.w - 980) / 2, (st.stageH - 820) / 2, 980, 820, Modifier.background(css("#1a1a1a"), RoundedCornerShape(28f.dpx))) {
            Txt("Set up Gem", 48, 40, ts(36f, weight = 500, lineHeight = 44f))
            Txt("Each step is optional. You can reopen this from Settings.", 48, 92, ts(20f, Color(0x80FFFFFF), lineHeight = 28f))
            val rows = listOf(
                Triple("Make Gem the Home app", home, "home"),
                Triple("Show the dock over other apps", c.overlayAllowed, "overlay"),
                Triple("Read notifications (WhatsApp, Telegram, calls)", c.notificationAccess, "notif"),
                Triple("Microphone for \"Hey Gem\"", c.microphone, "mic"),
                Triple("Contacts, calls and SMS", m.contactsReal, "phone"),
                Triple("Music files and calendar on this tablet", m.localMusic.allowed() && m.calendarAllowed, "media"),
            )
            rows.forEachIndexed { i, (label, ok, key) ->
                val y = 150 + i * 88
                Abs(48, y, 884, 72, Modifier.background(css("#ffffff10"), RoundedCornerShape(16f.dpx))) {
                    Txt(label, 24, 22, ts(22f, lineHeight = 28f))
                    if (ok) Txt("Done", 0, 22, ts(20f, Tok.Green, lineHeight = 28f, align = TextAlign.End), w = 860)
                    else Box(Modifier.at(704, 12, 160, 48).clip(RoundedCornerShape(24f.dpx)).background(Tok.SwitchOn).press { onGrant(key) }, contentAlignment = Alignment.Center) {
                        BasicText("Allow", style = ts(20f, lineHeight = 26f), softWrap = false)
                    }
                }
            }
            Box(Modifier.at(732, 728, 200, 56).clip(RoundedCornerShape(28f.dpx)).background(css("#ffffff24")).press { m.finishSetup() }, contentAlignment = Alignment.Center) {
                BasicText("Done", style = ts(22f, weight = 500, lineHeight = 28f), softWrap = false)
            }
        }
    }
}
