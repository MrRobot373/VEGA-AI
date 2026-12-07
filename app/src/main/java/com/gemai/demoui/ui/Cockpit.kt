package com.gemai.demoui.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.gemai.demoui.model.Cockpit

/** App.tsx — the cockpit canvas (1920×1200 on the prototype's shape, wider or taller on other screens). */
@Composable
fun CockpitScreen(m: Cockpit, onGrant: (String) -> Unit = {}) {
    CockpitStage { CockpitContent(m, onGrant) }
}

@Composable
private fun CockpitContent(m: Cockpit, onGrant: (String) -> Unit) {
    val st = LocalStage.current
    val S = st.stageH
    m.mapViewW = st.mapW; m.mapViewH = S
    val target = if (m.expanded) st.vizFull else VIZ_NORMAL
    val viz by animateFloatAsState(target, tween(500, easing = EaseOutCubic), label = "viz")
    val mapViz by animateFloatAsState(target, tween(500, delayMillis = 200, easing = EaseOutCubic), label = "map")
    val navWidth = st.w - viz
    Box(Modifier.at(0, 0, st.w, st.h).clip(RoundedCornerShape(28f.dpx)).background(Tok.AppBg)) {
        Box(Modifier.at(0, 0, st.w, st.h).clip(RoundedCornerShape(12f.dpx))) {
            // C zone first: the sidebar's music drawer must draw over it.
            if (navWidth > 0.5f) Abs(viz, 0, navWidth, S, Modifier.clip(RoundedCornerShape(0))) { if (mapViz < st.w - 1f) Navigate(m) }
            Sidebar(m, viz)
            SettingsPanel(m, viz, navWidth)
            DockMusic(m)
            BuiltInApps(m)
            StatusBar(m.expanded, m.locked, m.system.clock, m.hazard, m.system.fixed)
            NotificationBell(m)
            VoiceButton(m)
            Handle(viz) { m.toggleExpanded() }
            ClimatePanel(m)
            SeatPanel(m)
            ControlBar(m)
            PanelDismiss(m)
            DockOverlays(m)
            NotificationCentre(m)
            IncomingBanner(m)
            CallScreen(m)
            SosOverlay(m)
            VoiceOverlay(m)
            AppTray(m)
            ScreenCleaning(m)
            PresenterPanel(m)
            SetupWizard(m, onGrant)
            BootScreen(m)
        }
    }
}
