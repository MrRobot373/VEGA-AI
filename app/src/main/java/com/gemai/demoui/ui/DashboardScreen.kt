package com.gemai.demoui.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.gemai.demoui.CabinViewModel
import com.gemai.demoui.model.Overlay

private val EaseOutCubic: Easing = Easing { t ->
    val u = 1f - t
    1f - u * u * u
}

@Composable
fun DashboardScreen(model: CabinViewModel) {
    val state = model.state
    val viz = remember { Animatable(if (state.expanded) VIZ_FULL else VIZ_NORMAL) }
    LaunchedEffect(state.expanded) {
        viz.animateTo(if (state.expanded) VIZ_FULL else VIZ_NORMAL, tween(500, easing = EaseOutCubic))
    }
    val vizWidth = viz.value
    val mapWidth = (CANVAS_W - vizWidth).coerceAtLeast(0f)

    Box(Modifier.fillMaxSize().background(Color(GemColors.App))) {
        CockpitStage {
            Box(Modifier.at(0f, 0f, vizWidth, STAGE_H).background(Color(GemColors.Sidebar)).zIndex(1f)) {
                VehiclePane(model, vizWidth)
            }
            if (mapWidth > 1f) {
                MapPane(
                    model = model,
                    modifier = Modifier.at(vizWidth, 0f, mapWidth, STAGE_H).zIndex(1f),
                )
            }
            StatusStrip(
                model = model,
                expanded = state.expanded,
                modifier = Modifier.at(VIZ_NORMAL, 0f, 1340f, 70f).zIndex(10f),
            )
            Box(
                Modifier
                    .at(vizWidth - 24f, 0f, 24f, STAGE_H)
                    .zIndex(20f)
                    .clickable { model.toggleExpanded() },
            ) {
                Box(
                    Modifier
                        .at(8f, 480f, 8f, 120f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF5A5A5E)),
                )
            }
            if (state.overlay == Overlay.Settings && mapWidth > 1f) {
                SettingsPanel(
                    model,
                    Modifier.at(vizWidth, 70f, mapWidth, 1010f).zIndex(12f),
                )
            }
            if (state.overlay == Overlay.Music) {
                MusicPanel(
                    model,
                    Modifier.at(612f, 416f, 1276f, 640f).zIndex(24f),
                )
            }
            if (state.overlay == Overlay.Climate) {
                ClimatePanel(model, Modifier.at(0f, 210f, 1920f, 870f).zIndex(26f))
            }
            if (state.overlay == Overlay.DriverSeat) {
                SeatPanel(model, true, Modifier.at(0f, 210f, 1920f, 870f).zIndex(26f))
            }
            if (state.overlay == Overlay.PassengerSeat) {
                SeatPanel(model, false, Modifier.at(0f, 210f, 1920f, 870f).zIndex(26f))
            }
            if (state.overlay == Overlay.Apps) {
                Box(Modifier.at(0f, 0f, 1920f, STAGE_H).zIndex(30f).clickable { model.closeOverlay() })
                AppsPanel(
                    onClose = model::closeOverlay,
                    modifier = Modifier.at(460f, 660f, 1000f, 400f).zIndex(40f),
                )
            }
            if (state.dialogId != null) {
                SettingsActionDialog(model, Modifier.at(560f, 250f, 800f, 520f).zIndex(50f))
            }
            DockBar(model, Modifier.at(0f, STAGE_H, 1920f, DOCK_H).zIndex(27f))
        }
    }
}
