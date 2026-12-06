package com.gemai.demoui.apps

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

data class Note(val id: Long, val text: String, val time: Long)
data class Reminder(val id: Long, val text: String, val due: Long, val done: Boolean = false)

/** Schedules reminders with the system alarm service so they fire even when the app is closed. */
object ReminderScheduler {
    private const val CHANNEL = "reminders"

    private fun pending(ctx: Context, r: Reminder): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, r.id.toInt(),
            Intent(ctx, ReminderReceiver::class.java).putExtra("text", r.text).putExtra("id", r.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun schedule(ctx: Context, r: Reminder) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // Inexact-while-idle needs no special permission; it can be a few minutes late in deep sleep.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.due, pending(ctx, r))
    }

    fun cancel(ctx: Context, r: Reminder) {
        (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(ctx, r))
    }

    fun notify(ctx: Context, id: Long, text: String) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH))
        val n = NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Reminder").setContentText(text).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH).build()
        try { NotificationManagerCompat.from(ctx).notify(id.toInt(), n) } catch (_: SecurityException) {}
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ReminderScheduler.notify(context, intent.getLongExtra("id", 0L), intent.getStringExtra("text") ?: "Reminder")
    }
}
