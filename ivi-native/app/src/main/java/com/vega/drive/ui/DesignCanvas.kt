package com.vega.drive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * The UI is designed in units of a 1920x720 head-unit screen. On any other screen, one design unit (dp) is scaled so
 * that at least 1600x720 units fit; the extra width or height goes to the map. Touch targets scale with it.
 */
@Composable
fun DesignCanvas(background: Color, content: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(background)) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        val scale = min(h / 720f, w / 1600f).coerceAtLeast(0.1f)
        CompositionLocalProvider(LocalDensity provides Density(scale, fontScale = 1f)) {
            Box(Modifier.size((w / scale).dp, (h / scale).dp), content = content)
        }
    }
}
