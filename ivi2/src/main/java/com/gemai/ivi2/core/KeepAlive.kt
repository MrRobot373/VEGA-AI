package com.gemai.ivi2.core

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.gemai.ivi2.MainActivity
import com.gemai.ivi2.R

/**
 * Keeps Gem listening and the rail on screen while Google Maps or another app is in front. Android asks for a quiet
 * notification in return.
 */
class KeepAlive : Service() {
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        val mic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        var type = 0
        if (Build.VERSION.SDK_INT >= 30 && mic) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        if (Build.VERSION.SDK_INT >= 34) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        val n = NotificationCompat.Builder(this, channel(this, QUIET, "Gem is running", NotificationManager.IMPORTANCE_MIN)).setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Gem IVI is on").setOngoing(true).setSilent(true).setContentIntent(open(this)).setPriority(NotificationCompat.PRIORITY_MIN).build()
        // After a restart from the background Android may refuse the microphone part; the rest still runs.
        val special = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        if (listOf(type, special).distinct().none { t -> runCatching { ServiceCompat.startForeground(this, 1, n, t) }.isSuccess }) stopSelf()
        Ivi.get(this)
        return START_STICKY
    }

    companion object {
        private const val QUIET = "running"
        private const val CALLS = "calls"
        private fun channel(c: Context, id: String, name: String, level: Int): String {
            c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(id, name, level).apply { if (id == CALLS) setSound(null, null); setShowBadge(false) })
            return id
        }
        private fun open(c: Context) = PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        /**
         * Called while this app's screen is in front, so a plain start is allowed. (startForegroundService would put
         * a deadline on it: a unit still busy starting up could miss it, and Android then closes the app.)
         */
        fun start(c: Context) { runCatching { c.startService(Intent(c, KeepAlive::class.java)) } }

        /** Only when the rail may not be drawn over other apps: the call screen comes up through a full-screen notification. */
        fun ring(c: Context, call: LiveCall) {
            val n = NotificationCompat.Builder(c, channel(c, CALLS, "Calls", NotificationManager.IMPORTANCE_HIGH)).setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(call.name).setContentText("Incoming call").setCategory(Notification.CATEGORY_CALL).setPriority(NotificationCompat.PRIORITY_MAX)
                .setOngoing(true).setContentIntent(open(c)).setFullScreenIntent(open(c), true).build()
            runCatching { c.getSystemService(NotificationManager::class.java).notify(2, n) }
            runCatching { c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) }
        }
        fun quiet(c: Context) { runCatching { c.getSystemService(NotificationManager::class.java).cancel(2) } }
    }
}

/** "Start with the car" (off unless chosen in Settings). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED) return
        if (Ivi.get(c).option("startWithCar", false)) runCatching { c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
