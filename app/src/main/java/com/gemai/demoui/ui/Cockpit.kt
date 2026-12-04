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

/** App.tsx — the 1920×1200 canvas. */
@Composable
fun CockpitScreen(m: Cockpit) {
    val target = if (m.expanded) VIZ_FULL else VIZ_NORMAL
    val viz by animateFloatAsState(target, tween(500, easing = EaseOutCubic), label = "viz")
    val mapViz by animateFloatAsState(target, tween(500, delayMillis = 200, easing = EaseOutCubic), label = "map")
    val navWidth = 1920 - viz
    CockpitStage {
        Box(Modifier.at(0, 0, 1920, 1200).clip(RoundedCornerShape(28f.dpx)).background(Tok.AppBg)) {
            Box(Modifier.at(0, 0, 1920, 1200).clip(RoundedCornerShape(12f.dpx))) {
                // C zone first: the sidebar's music drawer must draw over it.
                if (navWidth > 0.5f) Abs(viz, 0, navWidth, 1080, Modifier.clip(RoundedCornerShape(0))) { if (mapViz < 1919f) Navigate(m) }
                Sidebar(m, viz)
                SettingsPanel(m, viz, navWidth)
                DockMusic(m)
                StatusBar(m.expanded, m.locked)
                Handle(viz) { m.toggleExpanded() }
                ClimatePanel(m)
                SeatPanel(m)
                ControlBar(m)
                PanelDismiss(m)
                DockOverlays(m)
                AppToast(m)
                ScreenCleaning(m)
            }
        }
    }
}
