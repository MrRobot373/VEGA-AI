package com.gemai.demoui.platform

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.core.app.NotificationManagerCompat
import kotlin.math.roundToInt

/**
 * What this tablet or head unit can actually do. Screens use it to enable, adapt or hide
 * features (calls without a SIM, cameras, the dock over other apps, notification reading).
 */
data class DeviceCaps(
    val androidVersion: Int,
    val telephony: Boolean,
    val simReady: Boolean,
    val camera: Boolean,
    val bluetooth: Boolean,
    val gps: Boolean,
    val microphone: Boolean,
    val overlayAllowed: Boolean,
    val notificationAccess: Boolean,
    val ramGb: Float,
    val screenWidthPx: Int,
    val screenHeightPx: Int,
) {
    /** A: full offline voice stack and effects; B: lighter models; C: basics only. */
    val tier: Char get() = when { ramGb >= 7f -> 'A'; ramGb >= 3.5f -> 'B'; else -> 'C' }
    val canCall: Boolean get() = telephony && simReady
    val aspect: Float get() = maxOf(screenWidthPx, screenHeightPx).toFloat() / minOf(screenWidthPx, screenHeightPx).coerceAtLeast(1)

    fun summary() = "Android $androidVersion · tier $tier · ${"%.1f".format(ramGb)} GB · ${screenWidthPx}×$screenHeightPx" +
        " · SIM ${if (canCall) "ready" else "none"} · camera ${yn(camera)} · Bluetooth ${yn(bluetooth)} · GPS ${yn(gps)}" +
        " · overlay ${yn(overlayAllowed)} · notifications ${yn(notificationAccess)}"

    private fun yn(b: Boolean) = if (b) "yes" else "no"

    companion object {
        fun detect(context: Context): DeviceCaps {
            val pm = context.packageManager
            fun has(f: String) = pm.hasSystemFeature(f)
            val tm = context.getSystemService(TelephonyManager::class.java)
            val telephony = has(PackageManager.FEATURE_TELEPHONY) && tm != null
            val mem = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it) }
            val dm = context.resources.displayMetrics
            return DeviceCaps(
                androidVersion = Build.VERSION.RELEASE.substringBefore('.').toIntOrNull() ?: Build.VERSION.SDK_INT,
                telephony = telephony,
                simReady = telephony && tm?.simState == TelephonyManager.SIM_STATE_READY,
                camera = has(PackageManager.FEATURE_CAMERA_ANY),
                bluetooth = has(PackageManager.FEATURE_BLUETOOTH),
                gps = has(PackageManager.FEATURE_LOCATION_GPS),
                microphone = has(PackageManager.FEATURE_MICROPHONE),
                overlayAllowed = Settings.canDrawOverlays(context),
                notificationAccess = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context),
                ramGb = (mem.totalMem / 1e8).roundToInt() / 10f,
                screenWidthPx = dm.widthPixels,
                screenHeightPx = dm.heightPixels,
            )
        }
    }
}
