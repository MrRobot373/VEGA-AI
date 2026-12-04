package com.vega.drive.three

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * A procedural photo studio used as the image-based light (no HDR file needed): dark floor, soft grey walls, a big
 * overhead softbox and two tall strip lights that draw long highlights along the car's sides. Values are linear
 * radiance in relative units (the scene's IBL intensity scales them).
 */
object Studio {
    const val WIDTH = 512
    const val HEIGHT = 256

    private fun smooth(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f); return t * t * (3 - 2 * t)
    }

    /** Box light in (azimuth, elevation) degrees, soft edges. */
    private fun box(az: Float, el: Float, az0: Float, az1: Float, el0: Float, el1: Float, soft: Float): Float {
        var a = az
        // wrap azimuth into the box's frame
        val mid = (az0 + az1) / 2
        while (a - mid > 180f) a -= 360f
        while (a - mid < -180f) a += 360f
        return smooth(az0 - soft, az0 + soft, a) * (1 - smooth(az1 - soft, az1 + soft, a)) *
            smooth(el0 - soft, el0 + soft, el) * (1 - smooth(el1 - soft, el1 + soft, el))
    }

    /** Radiance for direction (x, y, z), y up. Returns r, g, b into [out]. */
    fun radiance(x: Float, y: Float, z: Float, out: FloatArray) {
        val el = Math.toDegrees(kotlin.math.asin(y.coerceIn(-1f, 1f).toDouble())).toFloat()
        val az = Math.toDegrees(atan2(z.toDouble(), x.toDouble())).toFloat()
        // walls: dark floor -> lighter horizon -> grey ceiling
        val floor = 0.035f
        val horizon = 0.16f
        val ceiling = 0.32f
        var v = when {
            el < 0f -> floor + (horizon - floor) * smooth(-30f, 0f, el)
            else -> horizon + (ceiling - horizon) * smooth(0f, 60f, el)
        }
        // overhead softbox (long axis along the car, x)
        val top = smooth(0.82f, 0.9f, y) * smooth(0.55f, 0.35f, abs(z))
        v += 5.5f * top
        // two tall strips at the sides, slightly in front, and one behind
        v += 3.2f * box(az, el, 55f, 68f, -5f, 42f, 3f)
        v += 3.2f * box(az, el, -125f, -112f, -5f, 42f, 3f)
        v += 1.6f * box(az, el, 170f, 200f, 5f, 25f, 4f)
        // a faint warm bounce from the floor in front of the car
        val warm = smooth(-10f, -35f, el) * smooth(60f, 0f, abs(az)) * 0.05f
        out[0] = v * 0.98f + warm
        out[1] = v * 1.0f + warm * 0.8f
        out[2] = v * 1.04f + warm * 0.6f
    }

    /** Equirectangular image, row 0 = straight up, as linear RGB floats. */
    fun equirect(): FloatBuffer {
        val buf = ByteBuffer.allocateDirect(WIDTH * HEIGHT * 3 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        val c = FloatArray(3)
        for (j in 0 until HEIGHT) {
            val theta = PI * (j + 0.5) / HEIGHT // 0 = up
            val y = cos(theta).toFloat(); val r = sin(theta).toFloat()
            for (i in 0 until WIDTH) {
                val phi = 2 * PI * (i + 0.5) / WIDTH - PI
                radiance(r * cos(phi).toFloat(), y, r * sin(phi).toFloat(), c)
                buf.put(c[0]); buf.put(c[1]); buf.put(c[2])
            }
        }
        buf.flip()
        return buf
    }

    /**
     * Radiance projected on 9 real spherical harmonics (bands 0..2), RGB interleaved, in the order Filament's
     * IndirectLight.Builder.radiance() expects: L00, L1-1, L10, L11, L2-2, L2-1, L20, L21, L22.
     */
    fun radianceSh(samplesTheta: Int = 64, samplesPhi: Int = 128): FloatArray {
        val sh = DoubleArray(27)
        val c = FloatArray(3)
        val dTheta = PI / samplesTheta; val dPhi = 2 * PI / samplesPhi
        for (j in 0 until samplesTheta) {
            val theta = (j + 0.5) * dTheta
            val st = sin(theta)
            for (i in 0 until samplesPhi) {
                val phi = (i + 0.5) * dPhi
                // Filament's SH frame: x right, y up, z towards the viewer
                val x = st * cos(phi); val y = cos(theta); val z = st * sin(phi)
                radiance(x.toFloat(), y.toFloat(), z.toFloat(), c)
                val dw = st * dTheta * dPhi
                val basis = doubleArrayOf(
                    0.282095,
                    0.488603 * y, 0.488603 * z, 0.488603 * x,
                    1.092548 * x * y, 1.092548 * y * z, 0.315392 * (3 * z * z - 1), 1.092548 * x * z, 0.546274 * (x * x - y * y),
                )
                for (k in 0 until 9) for (ch in 0 until 3) sh[k * 3 + ch] += c[ch] * basis[k] * dw
            }
        }
        return FloatArray(27) { sh[it].toFloat() }
    }

    /** Mean radiance (for tests and to sanity-check the intensity). */
    fun meanRadiance(): Float {
        var s = 0.0; var w = 0.0; val c = FloatArray(3)
        for (j in 0 until 64) {
            val theta = PI * (j + 0.5) / 64; val st = sin(theta)
            for (i in 0 until 128) {
                val phi = 2 * PI * (i + 0.5) / 128
                radiance((st * cos(phi)).toFloat(), cos(theta).toFloat(), (st * sin(phi)).toFloat(), c)
                s += (c[0] + c[1] + c[2]) / 3 * st; w += st
            }
        }
        return (s / w).toFloat()
    }
}
