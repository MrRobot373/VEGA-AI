package com.vega.drive.three

import android.content.Context
import android.opengl.Matrix
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.EntityManager
import com.google.android.filament.LightManager
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Renderer
import com.google.android.filament.SwapChain
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.FilamentAsset
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** A part that moves with a value: rotation of [angle] radians about [axis] and/or translation by [move], times the value. */
class Motion(val node: String, val axis: FloatArray? = null, val angle: Float = 0f, val move: FloatArray? = null)

/** A material that glows with a value (seat heating, charge-port LED): emissive colour times value. */
class Glow(val material: String, val r: Float, val g: Float, val b: Float, val strength: Float)

/** Where the camera looks from: yaw/pitch in radians around [target], [distance] metres away, vertical [fov] degrees. */
data class CameraPose(
    val yaw: Float, val pitch: Float, val distance: Float,
    val tx: Float, val ty: Float, val tz: Float, val fov: Float = 30f,
    val minPitch: Float = 0.02f, val maxPitch: Float = 1.2f, val yawRange: Float = Float.MAX_VALUE,
)

/** What a GLB offers to the UI: named motions, glows, nodes that spin, anchors projected to the screen. */
class SceneModel(
    val file: String,
    val motions: Map<String, List<Motion>> = emptyMap(),
    val glows: Map<String, Glow> = emptyMap(),
    val spinNodes: List<String> = emptyList(),
    val anchors: List<String> = emptyList(),
    /** Fixed emissive strengths so lamps and screens read as lit under Filament's physical exposure. */
    val emissiveStrength: Map<String, Float> = emptyMap(),
    val paintMaterial: String? = null,
)

/**
 * Renders one GLB into a TextureView with a transparent background, so it sits on the Compose UI like any other
 * element. Draws only while something moves (parts, camera, spin) or after a resize: an idle 3D view costs nothing.
 */
class Scene3D(context: Context, private val model: SceneModel, textureView: TextureView) :
    UiHelper.RendererCallback, Choreographer.FrameCallback {

    private val engine = Engine3D.engine
    private val renderer: Renderer = engine.createRenderer()
    private val scene = engine.createScene()
    private val view: View = engine.createView()
    private val cameraEntity = EntityManager.get().create()
    private val camera: Camera = engine.createCamera(cameraEntity)
    private val sun = EntityManager.get().create()
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private var swapChain: SwapChain? = null
    private val asset: FilamentAsset
    private val tm = engine.transformManager
    private val rm = engine.renderableManager

    private class Joint(val entity: Int, val rest: FloatArray, val motion: Motion)
    private class Channel(val joints: List<Joint>) { var value = 0f; var target = 0f }
    private val channels = HashMap<String, Channel>()
    private val spinJoints = ArrayList<Pair<Int, FloatArray>>()
    private var spinSpeed = 0f; private var spinAngle = 0f
    private val anchorEntities = HashMap<String, Int>()
    private val materialsByName = HashMap<String, MutableList<MaterialInstance>>()

    private var pose: CameraPose? = null
    private var yaw = 0f; private var pitch = 0f; private var dist = 5f
    private var tx = 0f; private var ty = 0f; private var tz = 0f; private var fov = 30f
    private var userYaw = 0f; private var userPitch = 0f
    private var width = 1; private var height = 1

    private var scheduled = false
    private var dirtyFrames = 2
    private var lastFrame = 0L
    private var destroyed = false

    /** Called with anchor positions in view pixels whenever the camera or the view size changes. */
    var onProjected: ((Map<String, FloatArray>) -> Unit)? = null

    init {
        view.scene = scene
        view.camera = camera
        view.blendMode = View.BlendMode.TRANSLUCENT
        view.multiSampleAntiAliasingOptions = View.MultiSampleAntiAliasingOptions().apply { enabled = true; sampleCount = 4 }
        view.antiAliasing = View.AntiAliasing.NONE
        view.colorGrading = ColorGrading.Builder().toneMapper(ToneMapper.Filmic()).build(engine)
        view.ambientOcclusionOptions = View.AmbientOcclusionOptions().apply { enabled = false }
        renderer.clearOptions = Renderer.ClearOptions().apply { clear = true; clearColor = doubleArrayOf(0.0, 0.0, 0.0, 0.0) }
        camera.setExposure(16f, 1f / 125f, 100f)
        scene.indirectLight = Engine3D.indirectLight
        LightManager.Builder(LightManager.Type.SUN)
            .color(1f, 0.97f, 0.93f).intensity(55_000f).direction(-0.35f, -1f, -0.45f).sunAngularRadius(1.6f)
            .castShadows(false).build(engine, sun)
        scene.addEntity(sun)

        asset = Engine3D.assetLoader.createAsset(Engine3D.model(context, model.file)) ?: error("cannot load ${model.file}")
        Engine3D.resourceLoader.loadResources(asset)
        asset.releaseSourceData()
        scene.addEntities(asset.entities)
        for (e in asset.renderableEntities) {
            val ri = rm.getInstance(e)
            rm.setCastShadows(ri, false); rm.setReceiveShadows(ri, false)
            for (p in 0 until rm.getPrimitiveCount(ri)) {
                val mi = rm.getMaterialInstanceAt(ri, p)
                val name = runCatching { mi.name }.getOrNull() ?: continue
                materialsByName.getOrPut(name) { mutableListOf() }.let { if (mi !in it) it += mi }
            }
        }
        for ((key, motions) in model.motions) {
            val joints = motions.flatMap { m ->
                asset.getEntitiesByName(m.node).map { e -> Joint(e, tm.getTransform(tm.getInstance(e), FloatArray(16)), m) }
            }
            channels[key] = Channel(joints)
        }
        for (n in model.spinNodes) asset.getEntitiesByName(n).forEach { spinJoints += it to tm.getTransform(tm.getInstance(it), FloatArray(16)) }
        for (n in model.anchors) asset.getFirstEntityByName(n).takeIf { it != 0 }?.let { anchorEntities[n] = it }
        for ((mat, s) in model.emissiveStrength) materialsByName[mat]?.forEach { runCatching { it.setParameter("emissiveStrength", s) } }
        for ((_, g) in model.glows) setGlowInternal(g, 0f)

        uiHelper.isOpaque = false
        uiHelper.renderCallback = this
        textureView.isOpaque = false
        uiHelper.attachTo(textureView)
    }

    // ---------------------------------------------------------------- public controls (main thread)

    fun setValue(key: String, target: Float, animate: Boolean = true) {
        val ch = channels[key] ?: return
        if (ch.target == target && (animate || ch.value == target)) return
        ch.target = target
        if (!animate) { ch.value = target; apply(ch) }
        wake()
    }

    fun setPose(p: CameraPose, animate: Boolean = true) {
        if (p == pose) return
        val first = pose == null
        pose = p; userYaw = 0f; userPitch = 0f
        if (first || !animate) { yaw = p.yaw; pitch = p.pitch; dist = p.distance; tx = p.tx; ty = p.ty; tz = p.tz; fov = p.fov; updateCamera() }
        wake()
    }

    /** Drag in view pixels: orbits the camera around the target, within the pose's limits. */
    fun orbit(dxPx: Float, dyPx: Float) {
        val p = pose ?: return
        val k = 3.2f / width.coerceAtLeast(1)
        userYaw = (userYaw + dxPx * k).coerceIn(-p.yawRange, p.yawRange)
        userPitch = (userPitch + dyPx * k).coerceIn(p.minPitch - p.pitch, p.maxPitch - p.pitch)
        wake()
    }

    /** Re-sends anchor positions (after [onProjected] is set). */
    fun reproject() = project()

    private val glowValues = HashMap<String, Float>()

    fun setGlow(key: String, value: Float) {
        if (glowValues[key] == value) return
        glowValues[key] = value
        model.glows[key]?.let { setGlowInternal(it, value); wake() }
    }

    private var paint: Triple<Float, Float, Float>? = null

    fun setPaint(r: Float, g: Float, b: Float) {
        val name = model.paintMaterial ?: return
        if (paint == Triple(r, g, b)) return
        paint = Triple(r, g, b)
        materialsByName[name]?.forEach { runCatching { it.setParameter("baseColorFactor", r, g, b, 1f) } }
        wake()
    }

    fun setSpin(radPerSec: Float) { if (spinSpeed != radPerSec) { spinSpeed = radPerSec; wake() } }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        Choreographer.getInstance().removeFrameCallback(this)
        uiHelper.detach()
        swapChain?.let { engine.destroySwapChain(it) }; swapChain = null
        scene.removeEntities(asset.entities)
        Engine3D.assetLoader.destroyAsset(asset)
        engine.destroyEntity(sun); EntityManager.get().destroy(sun)
        engine.destroyRenderer(renderer); engine.destroyView(view); engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity); EntityManager.get().destroy(cameraEntity)
    }

    // ---------------------------------------------------------------- internals

    private fun setGlowInternal(g: Glow, v: Float) {
        materialsByName[g.material]?.forEach {
            runCatching { it.setParameter("emissiveFactor", g.r * v, g.g * v, g.b * v); it.setParameter("emissiveStrength", g.strength) }
        }
    }

    private fun apply(ch: Channel) {
        val m = FloatArray(16)
        for (j in ch.joints) {
            System.arraycopy(j.rest, 0, m, 0, 16)
            j.motion.move?.let { Matrix.translateM(m, 0, it[0] * ch.value, it[1] * ch.value, it[2] * ch.value) }
            j.motion.axis?.let { Matrix.rotateM(m, 0, Math.toDegrees((j.motion.angle * ch.value).toDouble()).toFloat(), it[0], it[1], it[2]) }
            tm.setTransform(tm.getInstance(j.entity), m)
        }
    }

    private fun wake() {
        if (destroyed) return
        dirtyFrames = maxOf(dirtyFrames, 1)
        if (!scheduled) { scheduled = true; lastFrame = 0L; Choreographer.getInstance().postFrameCallback(this) }
    }

    override fun doFrame(frameTimeNanos: Long) {
        scheduled = false
        if (destroyed) return
        val dt = if (lastFrame == 0L) 1f / 60 else ((frameTimeNanos - lastFrame) / 1e9f).coerceIn(0f, 0.1f)
        lastFrame = frameTimeNanos
        var moving = false

        for (ch in channels.values) {
            if (ch.value != ch.target) {
                val k = 1 - exp(-dt * 5.5f)
                ch.value += (ch.target - ch.value) * k
                if (abs(ch.target - ch.value) < 0.002f) ch.value = ch.target
                apply(ch); moving = true
            }
        }
        if (spinSpeed != 0f && spinJoints.isNotEmpty()) {
            spinAngle = (spinAngle + spinSpeed * dt) % (2 * Math.PI.toFloat())
            val m = FloatArray(16)
            for ((e, rest) in spinJoints) {
                System.arraycopy(rest, 0, m, 0, 16)
                Matrix.rotateM(m, 0, Math.toDegrees(spinAngle.toDouble()).toFloat(), 0f, 0f, 1f)
                tm.setTransform(tm.getInstance(e), m)
            }
            moving = true
        }
        pose?.let { p ->
            val k = 1 - exp(-dt * 4f)
            val ty0 = p.yaw + userYaw; val tp0 = p.pitch + userPitch
            fun near(a: Float, b: Float) = abs(a - b) < 1e-4f
            if (!(near(yaw, ty0) && near(pitch, tp0) && near(dist, p.distance) && near(tx, p.tx) && near(ty, p.ty) && near(tz, p.tz) && near(fov, p.fov))) {
                yaw += (ty0 - yaw) * k; pitch += (tp0 - pitch) * k; dist += (p.distance - dist) * k
                tx += (p.tx - tx) * k; ty += (p.ty - ty) * k; tz += (p.tz - tz) * k; fov += (p.fov - fov) * k
                updateCamera(); moving = true
            }
        }

        val sc = swapChain
        if (sc != null && (moving || dirtyFrames > 0)) {
            if (renderer.beginFrame(sc, frameTimeNanos)) {
                renderer.render(view); renderer.endFrame()
                if (dirtyFrames > 0) dirtyFrames--
            }
        }
        if (moving || dirtyFrames > 0) { scheduled = true; Choreographer.getInstance().postFrameCallback(this) }
    }

    private fun updateCamera() {
        val cp = cos(pitch); val ex = tx + dist * cp * cos(yaw); val ey = ty + dist * sin(pitch); val ez = tz + dist * cp * sin(yaw)
        camera.lookAt(ex.toDouble(), ey.toDouble(), ez.toDouble(), tx.toDouble(), ty.toDouble(), tz.toDouble(), 0.0, 1.0, 0.0)
        camera.setProjection(fov.toDouble(), width.toDouble() / height.coerceAtLeast(1), 0.05, 60.0, Camera.Fov.VERTICAL)
        project()
    }

    private fun project() {
        val cb = onProjected ?: return
        if (anchorEntities.isEmpty()) return
        val v = camera.getViewMatrix(DoubleArray(16)); val p = camera.getProjectionMatrix(DoubleArray(16))
        val w = DoubleArray(16)
        val out = HashMap<String, FloatArray>()
        for ((name, e) in anchorEntities) {
            tm.getWorldTransform(tm.getInstance(e), w)
            val x = w[12]; val y = w[13]; val z = w[14]
            val vx = v[0] * x + v[4] * y + v[8] * z + v[12]; val vy = v[1] * x + v[5] * y + v[9] * z + v[13]
            val vz = v[2] * x + v[6] * y + v[10] * z + v[14]
            val cx = p[0] * vx + p[4] * vy + p[8] * vz + p[12]; val cy = p[1] * vx + p[5] * vy + p[9] * vz + p[13]
            val cw = p[3] * vx + p[7] * vy + p[11] * vz + p[15]
            if (cw <= 0) continue
            out[name] = floatArrayOf(((cx / cw * 0.5 + 0.5) * width).toFloat(), ((0.5 - cy / cw * 0.5) * height).toFloat())
        }
        cb(out)
    }

    // ---------------------------------------------------------------- UiHelper

    override fun onNativeWindowChanged(surface: Surface) {
        swapChain?.let { engine.destroySwapChain(it) }
        swapChain = engine.createSwapChain(surface, uiHelper.swapChainFlags)
        dirtyFrames = 2; wake()
    }

    override fun onDetachedFromSurface() {
        swapChain?.let { engine.destroySwapChain(it); engine.flushAndWait() }
        swapChain = null
    }

    override fun onResized(width: Int, height: Int) {
        this.width = width; this.height = height
        view.viewport = Viewport(0, 0, width, height)
        updateCamera()
        dirtyFrames = 2; wake()
    }
}
