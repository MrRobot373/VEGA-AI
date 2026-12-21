package com.gemai.demoui.ui

import android.content.Context
import android.graphics.SurfaceTexture
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import com.google.android.filament.Box
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.ToneMapper
import com.google.android.filament.VertexBuffer
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.FilamentInstance
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.KTX1Loader
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * The live 3D car of the sidebar: the prototype's studio scene (camera framing, orbit, key/rim light, softbox
 * reflections, satin floor with the car's reflection) rendered by Filament into a translucent TextureView.
 *
 * Each car file (`vehicles/<id>/car.glb`) carries one animation per moving part, named `gem_<part>` and running
 * from closed (t = 0) to open (its end), and an empty node `gem_anchor_<part>` riding on the part for its label.
 *
 * All units here are stage units (the 1920 × 1080 design canvas); [stageW] × [stageH] is the view's size.
 */
class LiveCar(context: Context) {
    companion object {
        const val TAG = "LiveCar"
        val PARTS = listOf("hood", "trunk", "charge", "door_fl", "door_fr", "door_rl", "door_rr", "sunroof")
        private const val MOTION_MS = 1050f
        private const val RESET_DELAY_MS = 5000L
        private const val RESET_MS = 700f
        private val OPEN_YAW = rad(-48f)
        private val OPEN_ELEVATION = rad(3f)
        val MIN_ELEVATION = rad(2f) - OPEN_ELEVATION
        val MAX_ELEVATION = rad(65f) - OPEN_ELEVATION
        private const val TARGET_Y = 0.65f
        // Lamps glow this much brighter at the peak of a lock flash.
        private const val FLASH_GAIN = 3f
        // Filament weighs emissive light by the camera exposure; this brings the prototype's lamp values back.
        private const val EMISSIVE_GAIN = 9.6f
        private fun rad(d: Float) = d * Math.PI.toFloat() / 180f
        private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

        @Volatile private var nativeReady: Boolean? = null
        /** Failed-start counter, kept per installed build: an update gets a fresh try. */
        private fun prefs(ctx: Context): android.content.SharedPreferences {
            val p = ctx.getSharedPreferences("live3d", Context.MODE_PRIVATE)
            val build = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime } catch (_: Throwable) { 0L }
            if (p.getLong("build", -1) != build) p.edit().putLong("build", build).putInt("strikes", 0).commit()
            return p
        }
        /**
         * False under Robolectric, when the native renderer can't load, or when the 3D view died three times in a row
         * before drawing the car (a GPU driver that can't run it); the caller then shows the still renders.
         */
        fun available(ctx: Context): Boolean {
            nativeReady?.let { return it }
            val ok = try {
                if (Build.FINGERPRINT == "robolectric" || Build.FINGERPRINT.isNullOrEmpty()) false
                else if (prefs(ctx).getInt("strikes", 0) >= 3) { Log.w(TAG, "3D off: it failed to start three times running on this build"); false }
                else { Utils.init(); true }
            } catch (t: Throwable) { Log.w(TAG, "3D unavailable", t); false }
            nativeReady = ok
            return ok
        }
    }

    /** A label point projected into the view: stage x / y, leader length and how visible its side is. */
    class Anchor(val x: Float, val y: Float, val line: Float, val facing: Float)

    private val app = context.applicationContext
    private val engine = Engine.create()
    private val renderer: Renderer = engine.createRenderer()
    private val scene: Scene = engine.createScene()
    private val view: View = engine.createView()
    private val camera: Camera = engine.createCamera(EntityManager.get().create())
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private var swapChain: SwapChain? = null
    private val choreographer = Choreographer.getInstance()
    private val main = Handler(Looper.getMainLooper())
    private val materials = UbershaderProvider(engine)
    private val assetLoader = AssetLoader(engine, materials, EntityManager.get())
    private val resourceLoader = ResourceLoader(engine, true)
    private var ibl: IndirectLight? = null
    private var iblCube: com.google.android.filament.Texture? = null
    private val lights = IntArray(2)
    private val studio = mutableListOf<Int>()
    private val studioMaterials = mutableListOf<Material>()
    private val studioInstances = mutableListOf<MaterialInstance>()
    private val buffers = mutableListOf<Any>()
    private var floorMi: MaterialInstance? = null
    private var textureView: TextureView? = null
    private var viewW = 1; private var viewH = 1

    // Inputs (set from Compose on the main thread)
    var stageW = 1920f; var stageH = 1080f; var lift = 0f
    var progress = 0f
        set(v) {
            val p = v.coerceIn(0f, 1f)
            if (field == 0f && p > 0f || p == 0f) { userYaw = 0f; userElevation = 0f; reset = null }
            field = p; invalidate()
        }
    var onReady: (Boolean) -> Unit = {}
    var onAnchors: (Map<String, Anchor>) -> Unit = {}

    // Car
    private var carId: String? = null
    private var asset: FilamentAsset? = null
    private var real: FilamentInstance? = null
    private var mirror: FilamentInstance? = null
    private var loading = false
    private var shown = false
    private val clip = HashMap<String, Int>()
    private val duration = HashMap<String, Float>()
    private val anchorEntity = HashMap<String, Int>()
    private val pickPart = HashMap<Int, String>()
    private class Lamp(val mi: MaterialInstance, val r: Float, val g: Float, val b: Float, val strength: Float, val useStrength: Boolean)
    private val lamps = mutableListOf<Lamp>()

    // Part motion: value 0 (closed) … 1 (open), smoothstep over 1.05 s per full travel like the prototype.
    private class Motion(val from: Float, val to: Float, val at: Long, val ms: Float)
    private val value = HashMap<String, Float>()
    private val target = HashMap<String, Float>()
    private val motion = HashMap<String, Motion>()

    // Orbit
    private var userYaw = 0f
    private var userElevation = 0f
    private var dragging = false
    private var lastDrag = 0L
    private class Reset(val at: Long, val yaw: Float, val elevation: Float)
    private var reset: Reset? = null
    private var flashAt = 0L

    private var scheduled = false
    private var destroyed = false
    private var extraFrames = 0
    private val frame = Choreographer.FrameCallback { t -> scheduled = false; draw(t) }

    private var goodFrames = 0
    /** Part poses changed since they were last applied to the model. */
    private var posesDirty = true
    private var anchorsAt = 0L
    private var lastAnchors: Map<String, Anchor> = emptyMap()

    init {
        prefs(app).let { it.edit().putInt("strikes", it.getInt("strikes", 0) + 1).commit() }
        view.scene = scene
        view.camera = camera
        view.blendMode = View.BlendMode.TRANSLUCENT
        renderer.clearOptions = renderer.clearOptions.apply { clear = true; clearColor = floatArrayOf(0f, 0f, 0f, 0f) }
        // ACES with the prototype's exposure (three.js ACESFilmic at 0.9): lights and sky scaled by 0.9 below.
        view.colorGrading = ColorGrading.Builder().toneMapper(ToneMapper.ACESLegacy()).build(engine)
        view.bloomOptions = view.bloomOptions.apply { enabled = true; strength = 0.12f; threshold = true; levels = 3 }
        // A slower head-unit GPU drops the render resolution a little instead of dropping frames while the car turns.
        view.dynamicResolutionOptions = view.dynamicResolutionOptions.apply {
            enabled = true; homogeneousScaling = true; minScale = 0.6f; maxScale = 1f; quality = View.QualityLevel.MEDIUM
        }
        view.multiSampleAntiAliasingOptions = view.multiSampleAntiAliasingOptions.apply { enabled = true; sampleCount = 4 }
        view.antiAliasing = View.AntiAliasing.NONE
        camera.setExposure(1f)

        KTX1Loader.createIndirectLight(engine, asset("vehicles/studio_ibl.ktx")).let { b ->
            iblCube = b.cubemap
            ibl = b.indirectLight?.also { it.intensity = 0.85f * 0.9f; scene.indirectLight = it }
        }
        lights[0] = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL).color(1f, 0.955f, 0.89f).intensity(1.25f * 0.9f)
            .direction(3.5f, -6f, 4f).castShadows(true)
            .shadowOptions(LightManager.ShadowOptions().apply { mapSize = 1024; constantBias = 0.0005f; normalBias = 1f })
            .build(engine, lights[0])
        lights[1] = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL).color(0.71f, 0.78f, 0.95f).intensity(0.7f * 0.9f)
            .direction(-3f, -3f, -4f).castShadows(false).build(engine, lights[1])
        scene.addEntities(lights)
        buildStudio()

        uiHelper.isOpaque = false
        uiHelper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { engine.destroySwapChain(it) }
                swapChain = engine.createSwapChain(surface, uiHelper.swapChainFlags)
                invalidate()
            }
            override fun onDetachedFromSurface() {
                swapChain?.let { engine.destroySwapChain(it); engine.flushAndWait() }
                swapChain = null
            }
            override fun onResized(width: Int, height: Int) {
                viewW = max(1, width); viewH = max(1, height)
                view.viewport = Viewport(0, 0, viewW, viewH)
                invalidate()
            }
        }
    }

    fun attach(tv: TextureView) { textureView = tv; uiHelper.attachTo(tv) }

    private fun asset(path: String): ByteBuffer {
        val bytes = app.assets.open(path).use { it.readBytes() }
        return ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.flip() }
    }

    // ---------------------------------------------------------------- studio: satin floor + shadow catcher

    private fun buildStudio() {
        fun material(path: String) = asset(path).let { Material.Builder().payload(it, it.remaining()).build(engine) }.also { studioMaterials += it }
        val floorMat = material("vehicles/studio_floor.filamat")
        val shadowMat = material("vehicles/studio_shadow.filamat")
        val floor = floorMat.createInstance().apply { setParameter("strength", 0f); setParameter("reflection", 0.07f) }
        val shadow = shadowMat.createInstance().apply { setParameter("opacity", 0.42f) }
        studioInstances += floor; studioInstances += shadow
        floorMi = floor
        studio += plane(40f, -0.018f, floor, 0, false)
        studio += plane(6f, -0.01f, shadow, 1, true)
        scene.addEntities(studio.toIntArray())
    }

    private fun plane(half: Float, y: Float, mi: MaterialInstance, priority: Int, receive: Boolean): Int {
        // position, uv (world x/z), tangent frame (a quaternion turning +Z onto the floor's +Y normal)
        val stride = 28
        val vb = VertexBuffer.Builder().vertexCount(4).bufferCount(1)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, stride)
            .attribute(VertexBuffer.VertexAttribute.UV0, 0, VertexBuffer.AttributeType.FLOAT2, 12, stride)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 0, VertexBuffer.AttributeType.SHORT4, 20, stride)
            .normalized(VertexBuffer.VertexAttribute.TANGENTS)
            .build(engine)
        val data = ByteBuffer.allocateDirect(4 * stride).order(ByteOrder.nativeOrder())
        for ((x, z) in listOf(-half to -half, -half to half, half to half, half to -half)) {
            data.putFloat(x).putFloat(y).putFloat(z).putFloat(x).putFloat(z)
            data.putShort(-23170).putShort(0).putShort(0).putShort(23170)
        }
        data.flip(); vb.setBufferAt(engine, 0, data)
        val ib = IndexBuffer.Builder().indexCount(6).bufferType(IndexBuffer.Builder.IndexType.USHORT).build(engine)
        val idx = ByteBuffer.allocateDirect(12).order(ByteOrder.nativeOrder())
        shortArrayOf(0, 1, 2, 0, 2, 3).forEach { idx.putShort(it) }
        idx.flip(); ib.setBuffer(engine, idx)
        buffers += vb; buffers += ib
        val e = EntityManager.get().create()
        RenderableManager.Builder(1).boundingBox(Box(0f, y, 0f, half, 0.01f, half))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib).material(0, mi)
            .priority(priority).castShadows(false).receiveShadows(receive).culling(false)
            .build(engine, e)
        return e
    }

    // ---------------------------------------------------------------- car

    /** Loads `vehicles/<id>/car.glb` (read off the main thread, decoded by Filament's job system). */
    fun load(id: String) {
        if (id == carId || destroyed) return
        carId = id
        dropCar()
        posesDirty = true; lastAnchors = emptyMap()
        loading = true
        Thread({
            val buf = try { asset("vehicles/$id/car.glb") } catch (t: Throwable) { null }
            main.post {
                if (destroyed || carId != id) return@post
                if (buf == null) { loading = false; onReady(false); return@post }
                val slots = arrayOfNulls<FilamentInstance>(2)
                val a = assetLoader.createInstancedAsset(buf, slots)
                if (a == null || slots[0] == null || slots[1] == null) { loading = false; onReady(false); return@post }
                asset = a; real = slots[0]; mirror = slots[1]
                // Lamp base colours come straight from the file (the loader doesn't expose them).
                lampsFromJson(buf)
                resourceLoader.asyncBeginLoad(a)
                invalidate()
            }
        }, "car-load").start()
    }

    private val lampBase = HashMap<String, FloatArray>()
    private fun lampsFromJson(buf: ByteBuffer) {
        lampBase.clear()
        try {
            val b = buf.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            val len = b.getInt(12)
            val json = ByteArray(len); b.position(20); b.get(json)
            val mats = org.json.JSONObject(String(json)).optJSONArray("materials") ?: return
            for (i in 0 until mats.length()) {
                val m = mats.getJSONObject(i)
                val name = m.optString("name")
                if (name != "headlight" && name != "tail-light") continue
                val f = m.optJSONArray("emissiveFactor") ?: continue
                val s = m.optJSONObject("extensions")?.optJSONObject("KHR_materials_emissive_strength")?.optDouble("emissiveStrength", 1.0) ?: 1.0
                lampBase[name] = floatArrayOf(f.getDouble(0).toFloat(), f.getDouble(1).toFloat(), f.getDouble(2).toFloat(), s.toFloat())
            }
        } catch (_: Throwable) { }
    }

    private fun finishLoad() {
        val a = asset ?: return
        val r = real ?: return
        val m = mirror ?: return
        a.releaseSourceData()
        val tm = engine.transformManager
        val rm = engine.renderableManager
        // The mirrored twin under the floor is the reflection; only the expanded view shows it (layer 2).
        tm.setTransform(tm.getInstance(m.root), floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, -0.036f, 0f, 1f))
        for (e in r.entities) rm.getInstance(e).takeIf { it != 0 }?.let { rm.setCastShadows(it, true); rm.setReceiveShadows(it, true) }
        for (e in m.entities) rm.getInstance(e).takeIf { it != 0 }?.let { rm.setCastShadows(it, false); rm.setReceiveShadows(it, false); rm.setLayerMask(it, 0xff, 0x2); rm.setCulling(it, false) }
        // Doors and lids swing outside their closed bounds.
        for (e in r.entities) rm.getInstance(e).takeIf { it != 0 }?.let { rm.setCulling(it, false) }

        val anim = r.animator
        clip.clear(); duration.clear()
        for (i in 0 until anim.animationCount) {
            val n = anim.getAnimationName(i)
            if (n.startsWith("gem_")) { clip[n.removePrefix("gem_")] = i; duration[n.removePrefix("gem_")] = anim.getAnimationDuration(i) }
        }
        anchorEntity.clear(); pickPart.clear()
        val hosts = HashMap<Int, String>()
        for (e in r.entities) {
            val n = a.getName(e) ?: continue
            if (!n.startsWith("gem_anchor_")) continue
            val part = n.removePrefix("gem_anchor_")
            anchorEntity[part] = e
            if (part in clip) tm.getParent(tm.getInstance(e)).takeIf { it != 0 }?.let { hosts[it] = part }
        }
        for (e in r.entities) {
            if (rm.getInstance(e) == 0) continue
            var p = e
            while (p != 0) { hosts[p]?.let { pickPart[e] = it }; if (e in pickPart) break; p = tm.getParent(tm.getInstance(p)) }
        }
        lamps.clear()
        for (mi in r.materialInstances + m.materialInstances) {
            val base = lampBase[mi.name] ?: continue
            val useS = mi.material.hasParameter("emissiveStrength")
            lamps += Lamp(mi, base[0], base[1], base[2], base[3], useS)
        }
        setLamps(1f)
        for (part in PARTS) value[part] = target[part] ?: 0f
        posesDirty = true
        scene.addEntities(r.entities)
        scene.addEntities(m.entities)
        shown = true
        loading = false
        onReady(true)
        invalidate()
    }

    private fun setLamps(k: Float) {
        for (l in lamps) {
            val gain = EMISSIVE_GAIN * k
            if (l.useStrength) { l.mi.setParameter("emissiveFactor", l.r, l.g, l.b); l.mi.setParameter("emissiveStrength", l.strength * gain) }
            else l.mi.setParameter("emissiveFactor", l.r * l.strength * gain, l.g * l.strength * gain, l.b * l.strength * gain)
        }
    }

    private fun dropCar() {
        val a = asset ?: return
        scene.removeEntities(a.entities)
        real?.let { scene.removeEntities(it.entities) }; mirror?.let { scene.removeEntities(it.entities) }
        assetLoader.destroyAsset(a)
        asset = null; real = null; mirror = null; shown = false
        lamps.clear(); clip.clear(); anchorEntity.clear(); pickPart.clear()
    }

    fun has(part: String) = part in clip

    /** Sets where each part should be (1 = open); parts glide there. */
    fun setTargets(t: Map<String, Boolean>) {
        val now = System.nanoTime() / 1_000_000
        for ((part, open) in t) {
            val to = if (open) 1f else 0f
            if (target[part] == to) continue
            target[part] = to
            if (!shown) { value[part] = to; posesDirty = true; continue }
            val from = value[part] ?: 0f
            motion[part] = Motion(from, to, now, max(220f, abs(to - from) * MOTION_MS))
        }
        invalidate()
    }

    fun flash() { flashAt = System.nanoTime() / 1_000_000; invalidate() }

    // ---------------------------------------------------------------- orbit and touch

    fun dragBy(dxFrac: Float, dyFrac: Float) {
        reset = null; dragging = true
        userYaw -= dxFrac * (2 * Math.PI).toFloat()
        userElevation = (userElevation + dyFrac * (Math.PI / 2).toFloat()).coerceIn(MIN_ELEVATION, MAX_ELEVATION)
        invalidate()
    }

    fun dragEnd() {
        dragging = false
        invalidate()
        lastDrag = System.nanoTime() / 1_000_000
        main.removeCallbacks(resetRunnable)
        if (userYaw != 0f || userElevation != 0f) main.postDelayed(resetRunnable, RESET_DELAY_MS)
    }

    private val resetRunnable = Runnable {
        if (dragging || destroyed) return@Runnable
        userYaw = atan2(sin(userYaw), cos(userYaw))
        reset = Reset(System.nanoTime() / 1_000_000, userYaw, userElevation)
        invalidate()
    }

    /** True while the user has turned the car away from the reference view. */
    val orbiting: Boolean get() = userYaw != 0f || userElevation != 0f

    /** Which part (if any) is under a touch at view pixel [x], [y] (top-left origin). */
    fun pick(x: Float, y: Float, onPart: (String) -> Unit) {
        if (!shown) return
        view.pick(x.toInt(), (viewH - y).toInt(), main) { r -> pickPart[r.renderable]?.let(onPart) }
        invalidate()
    }

    // ---------------------------------------------------------------- frame

    fun invalidate() {
        extraFrames = 2
        if (!scheduled && !destroyed) { scheduled = true; choreographer.postFrameCallback(frame) }
    }

    private var eye = FloatArray(3)
    private var frustum = FloatArray(4) // left, right, bottom, top at the near plane

    private fun draw(frameTimeNanos: Long) {
        if (destroyed) return
        val now = System.nanoTime() / 1_000_000
        var busy = false
        if (loading && asset != null) {
            resourceLoader.asyncUpdateLoad()
            if (resourceLoader.asyncGetLoadProgress() >= 1f) finishLoad() else busy = true
        }
        reset?.let {
            val k = min(1f, (now - it.at) / RESET_MS)
            val rem = (1 - k) * (1 - k) * (1 - k)
            userYaw = it.yaw * rem; userElevation = it.elevation * rem
            if (k >= 1f) reset = null else busy = true
        }
        // Parts
        for ((part, mo) in motion.entries.toList()) {
            val t = min(1f, (now - mo.at) / mo.ms)
            val e = t * t * (3 - 2 * t)
            value[part] = mo.from + (mo.to - mo.from) * e
            posesDirty = true
            if (t >= 1f) motion.remove(part) else busy = true
        }
        if (shown && posesDirty) {
            posesDirty = false
            for (inst in listOfNotNull(real, mirror)) {
                val anim = inst.animator
                // gltfio wraps time by the clip length, so "fully open" stays a hair short of the end.
                for ((part, i) in clip) { val d = duration[part] ?: 0f; anim.applyAnimation(i, min((value[part] ?: 0f) * d, d * 0.9995f)) }
                anim.updateBoneMatrices()
            }
        }
        if (shown) {
            // Lock flash: two quick blinks of the lamps.
            val ft = now - flashAt
            if (ft in 0..600) {
                val ph = (ft % 300) / 300f
                val a = if (ph < 0.4f) ph / 0.4f else 1f - (ph - 0.4f) / 0.6f
                setLamps(1f + FLASH_GAIN * a); busy = true
            } else if (ft in 601..2000) setLamps(1f)
        }
        placeCamera()
        floorMi?.setParameter("strength", progress)
        view.setVisibleLayers(0x2, if (progress > 0f) 0x2 else 0)
        // Labels follow the car, but not while a finger turns it: they hide then (Compose would relayout every frame).
        if (shown && !dragging && (now - anchorsAt >= 33 || !busy)) { anchorsAt = now; publishAnchors() }

        val sc = swapChain
        // beginFrame skips a frame when the GPU is behind; keep asking until the latest state is on screen.
        var rendered = false
        if (sc != null && uiHelper.isReadyToRender && renderer.beginFrame(sc, frameTimeNanos)) {
            rendered = true
            renderer.render(view)
            renderer.endFrame()
            if (shown && goodFrames < 20 && ++goodFrames == 20) prefs(app).edit().putInt("strikes", 0).apply()
        }
        if (busy || dragging || (!rendered && sc != null)) extraFrames = 2
        if (extraFrames-- > 0 || busy) { scheduled = true; choreographer.postFrameCallback(frame) }
    }

    private fun placeCamera() {
        val p = progress
        // The prototype's framing (three.js setViewOffset): a 35° lens over a 630-high frame whose width grows
        // from 580 to 1400 as the sidebar opens; this view is a centred window of it, lifted 235 above.
        val fullW = 580f + 820f * p
        val fullH = 630f
        val offX = (fullW - stageW) / 2f
        val offY = -235f - lift
        val near = 0.1f
        val top0 = near * tan(rad(17.5f))
        val k = 2f * top0 / fullH
        val left = -fullW / 2f * k + offX * k
        val right = left + stageW * k
        val top = top0 - offY * k
        val bottom = top - stageH * k
        frustum = floatArrayOf(left, right, bottom, top)
        camera.setProjection(Camera.Projection.PERSPECTIVE, left.toDouble(), right.toDouble(), bottom.toDouble(), top.toDouble(), near.toDouble(), 100.0)

        val yaw = lerp(rad(180f), OPEN_YAW + (2 * Math.PI).toFloat(), p) + userYaw * p
        val el = lerp(rad(74f), OPEN_ELEVATION, p) + userElevation * p
        val orbitDistance = lerp(4.8f, 8.8f, max(0f, userElevation / MAX_ELEVATION))
        val d = lerp(12.9f, orbitDistance, p)
        eye = floatArrayOf(sin(yaw) * cos(el) * d, TARGET_Y + sin(el) * d, -cos(yaw) * cos(el) * d)
        camera.lookAt(eye[0].toDouble(), eye[1].toDouble(), eye[2].toDouble(), 0.0, TARGET_Y.toDouble(), 0.0, 0.0, 1.0, 0.0)
    }

    private val world = FloatArray(16)
    private fun publishAnchors() {
        val tm = engine.transformManager
        // Camera basis
        val fx = -eye[0]; val fy = TARGET_Y - eye[1]; val fz = -eye[2]
        val fl = sqrt(fx * fx + fy * fy + fz * fz)
        val f = floatArrayOf(fx / fl, fy / fl, fz / fl)
        var r = floatArrayOf(f[1] * 0f - f[2] * 1f, f[2] * 0f - f[0] * 0f, f[0] * 1f - f[1] * 0f) // f × up
        val rl = sqrt(r[0] * r[0] + r[1] * r[1] + r[2] * r[2]); r = floatArrayOf(r[0] / rl, r[1] / rl, r[2] / rl)
        val u = floatArrayOf(r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0])
        val (left, right, bottom, top) = frustum.toList()
        val dist = sqrt(eye[0] * eye[0] + eye[2] * eye[2]).coerceAtLeast(0.001f)
        val out = HashMap<String, Anchor>()
        for ((part, e) in anchorEntity) {
            tm.getWorldTransform(tm.getInstance(e), world)
            val vx = world[12] - eye[0]; val vy = world[13] - eye[1]; val vz = world[14] - eye[2]
            val zc = vx * f[0] + vy * f[1] + vz * f[2]
            if (zc <= 0.01f) continue
            val xn = (vx * r[0] + vy * r[1] + vz * r[2]) * 0.1f / zc
            val yn = (vx * u[0] + vy * u[1] + vz * u[2]) * 0.1f / zc
            val sx = (xn - left) / (right - left) * stageW
            val sy = (top - yn) / (top - bottom) * stageH
            val line = max(16f, min(62f + progress * 58f, sy - 292f - lift))
            // Door labels fade out on the far side of the car.
            val facing = if (part.startsWith("door_")) ((if (world[12] < 0) -eye[0] else eye[0]) / dist * 4f + 0.5f).coerceIn(0f, 1f) else 1f
            out[part] = Anchor(sx, sy, line, facing)
        }
        // Nothing moved on screen (a part opening on the far side, a lamp flash): no relayout.
        val same = out.size == lastAnchors.size && out.all { (k, a) -> lastAnchors[k]?.let { b -> abs(a.x - b.x) < 0.5f && abs(a.y - b.y) < 0.5f && abs(a.line - b.line) < 0.5f && abs(a.facing - b.facing) < 0.01f } == true }
        if (same) return
        lastAnchors = out
        onAnchors(out)
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        choreographer.removeFrameCallback(frame)
        main.removeCallbacks(resetRunnable)
        uiHelper.detach()
        dropCar()
        scene.removeEntities(studio.toIntArray())
        studio.forEach { engine.destroyEntity(it); EntityManager.get().destroy(it) }
        studioInstances.forEach { engine.destroyMaterialInstance(it) }
        studioMaterials.forEach { engine.destroyMaterial(it) }
        buffers.forEach { when (it) { is VertexBuffer -> engine.destroyVertexBuffer(it); is IndexBuffer -> engine.destroyIndexBuffer(it) } }
        lights.forEach { engine.destroyEntity(it); EntityManager.get().destroy(it) }
        ibl?.let { engine.destroyIndirectLight(it) }
        iblCube?.let { engine.destroyTexture(it) }
        resourceLoader.destroy()
        assetLoader.destroy()
        materials.destroyMaterials(); materials.destroy()
        swapChain?.let { engine.destroySwapChain(it) }
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(camera.entity)
        EntityManager.get().destroy(camera.entity)
        engine.destroy()
    }
}
