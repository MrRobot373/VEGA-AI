package com.vega.drive.three

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.android.filament.Engine
import com.google.android.filament.Filament
import com.google.android.filament.IndirectLight
import com.google.android.filament.Texture
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.IBLPrefilterContext
import com.google.android.filament.utils.Utils
import com.google.android.filament.EntityManager
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * One Filament engine for the whole app, shared by every 3D view (car, cabin, seat): the material ubershaders, the
 * glTF loaders and the studio light are built once. All calls happen on the main thread.
 */
object Engine3D {
    private const val TAG = "Engine3D"

    /** False under Robolectric (no GPU, no native libraries): views draw a flat placeholder instead. */
    val available: Boolean by lazy { Build.FINGERPRINT != "robolectric" && runCatching { Build.SUPPORTED_ABIS.isNotEmpty() }.getOrDefault(false) }

    private var engineOrNull: Engine? = null
    val engine: Engine get() = engineOrNull ?: error("Engine3D.init() not called")
    lateinit var materials: UbershaderProvider; private set
    lateinit var assetLoader: AssetLoader; private set
    lateinit var resourceLoader: ResourceLoader; private set
    var indirectLight: IndirectLight? = null; private set
    private val iblTextures = mutableListOf<Texture>()
    private val modelCache = HashMap<String, ByteBuffer>()

    /** True once the engine is up; false in tests or when the GPU or native libraries are unusable. */
    val ready: Boolean get() = engineOrNull != null

    fun init(context: Context) {
        if (!available || engineOrNull != null) return
        runCatching { initEngine(context) }.onFailure { Log.e(TAG, "3D disabled: engine failed to start", it); engineOrNull = null }
    }

    private fun initEngine(context: Context) {
        Filament.init(); Gltfio.init(); Utils.init()
        val e = Engine.create()
        engineOrNull = e
        materials = UbershaderProvider(e)
        assetLoader = AssetLoader(e, materials, EntityManager.get())
        resourceLoader = ResourceLoader(e, true)
        runCatching { indirectLight = buildStudioLight(e) }.onFailure { Log.w(TAG, "studio light failed; using SH only", it) }
        if (indirectLight == null) indirectLight = IndirectLight.Builder().radiance(3, Studio.radianceSh()).intensity(IBL_INTENSITY).build(e)
        // warm the model cache off the critical path of the first scene
        listOf("car.glb", "cabin.glb", "seat.glb").forEach { runCatching { model(context, it) } }
    }

    /** Bytes of a GLB in assets/models, kept in memory (they are small) so reopening a panel is instant. */
    fun model(context: Context, name: String): ByteBuffer = modelCache.getOrPut(name) {
        context.assets.open("models/$name").use { input ->
            val bytes = input.readBytes()
            ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.flip() }
        }
    }.duplicate()

    const val IBL_INTENSITY = 26_000f

    private fun buildStudioLight(e: Engine): IndirectLight {
        val equirect = Texture.Builder()
            .width(Studio.WIDTH).height(Studio.HEIGHT).levels(1)
            .sampler(Texture.Sampler.SAMPLER_2D)
            .format(Texture.InternalFormat.R11F_G11F_B10F)
            .build(e)
        val pixels = Studio.equirect()
        equirect.setImage(e, 0, Texture.PixelBufferDescriptor(pixels, Texture.Format.RGB, Texture.Type.FLOAT))
        val ctx = IBLPrefilterContext(e)
        val toCube = IBLPrefilterContext.EquirectangularToCubemap(ctx)
        val cube = toCube.run(equirect)
        val specular = IBLPrefilterContext.SpecularFilter(ctx)
        val reflections = specular.run(cube)
        specular.destroy(); toCube.destroy(); ctx.destroy()
        e.destroyTexture(equirect); e.destroyTexture(cube)
        iblTextures += reflections
        return IndirectLight.Builder()
            .reflections(reflections)
            .radiance(3, Studio.radianceSh())
            .intensity(IBL_INTENSITY)
            .build(e)
    }

    fun destroy() {
        val e = engineOrNull ?: return
        indirectLight?.let { e.destroyIndirectLight(it) }; indirectLight = null
        iblTextures.forEach { e.destroyTexture(it) }; iblTextures.clear()
        resourceLoader.destroy(); assetLoader.destroy(); materials.destroyMaterials(); materials.destroy()
        e.destroy(); engineOrNull = null
        modelCache.clear()
    }
}
