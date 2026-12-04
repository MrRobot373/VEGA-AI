package com.vega.drive.three

import android.util.Log
import android.view.TextureView
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView

/**
 * A 3D model on the Compose UI. Values, glows, paint and the camera pose are plain parameters: change them and the
 * model animates there. Dragging orbits the camera. Where Filament cannot run (screenshot tests, a GPU without
 * OpenGL ES 3), a still image of the same model is shown instead.
 */
@Composable
fun Model3D(
    model: SceneModel,
    pose: CameraPose,
    @DrawableRes fallback: Int,
    modifier: Modifier = Modifier,
    values: Map<String, Float> = emptyMap(),
    glows: Map<String, Float> = emptyMap(),
    paint: FloatArray? = null,
    spin: Float = 0f,
    interactive: Boolean = true,
    onAnchors: ((Map<String, Offset>) -> Unit)? = null,
) {
    var failed by remember { mutableStateOf(!Engine3D.ready) }
    if (failed) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Image(painterResource(fallback), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
        return
    }
    val holder = remember { arrayOfNulls<Scene3D>(1) }
    val anchorsCb by rememberUpdatedState(onAnchors)
    Box(
        modifier.pointerInput(interactive) {
            if (interactive) detectDragGestures { change, drag -> change.consume(); holder[0]?.orbit(drag.x, drag.y) }
        },
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { tv ->
                    holder[0] = runCatching { Scene3D(ctx, model, tv) }
                        .onFailure { Log.e("Model3D", "3D view failed for ${model.file}", it); failed = true }
                        .getOrNull()
                    holder[0]?.onProjected = { m -> anchorsCb?.invoke(m.mapValues { (_, v) -> Offset(v[0], v[1]) }) }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
    SideEffect {
        val s = holder[0] ?: return@SideEffect
        s.setPose(pose)
        for ((k, v) in values) s.setValue(k, v)
        for ((k, v) in glows) s.setGlow(k, v)
        paint?.let { s.setPaint(it[0], it[1], it[2]) }
        s.setSpin(spin)
    }
    DisposableEffect(Unit) { onDispose { holder[0]?.destroy(); holder[0] = null } }
}
