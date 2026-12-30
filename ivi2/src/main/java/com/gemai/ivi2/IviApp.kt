package com.gemai.ivi2

import android.app.Activity
import android.app.Application
import android.os.Bundle

/** Knows whether this app's own screen is in front; everything else hangs off [com.gemai.ivi2.core.Ivi]. */
class IviApp : Application() {
    override fun onCreate() {
        super.onCreate()
        comeBack()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(a: Activity) { shown = true; com.gemai.ivi2.core.Ivi.get(a).visible = true }
            override fun onActivityStopped(a: Activity) { shown = false; if (!a.isChangingConfigurations) com.gemai.ivi2.core.Ivi.get(a).visible = false }
            override fun onActivityCreated(a: Activity, b: Bundle?) = Unit
            override fun onActivityResumed(a: Activity) = Unit
            override fun onActivityPaused(a: Activity) = Unit
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) = Unit
            override fun onActivityDestroyed(a: Activity) = Unit
        })
    }

    @Volatile private var shown = false
    /**
     * A driver should never be left with an empty screen: after a crash the app opens again by itself and notes what
     * happened (files/crash.txt). Not twice within a minute, so a fault at the start can't go round in circles.
     */
    private fun comeBack() {
        val system = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            val f = java.io.File(filesDir, "crash.txt"); val now = System.currentTimeMillis(); val again = now - f.lastModified() < 60_000
            runCatching { f.writeText("${java.util.Date(now)}\n${android.util.Log.getStackTraceString(e)}") }
            android.util.Log.e("GemIvi", "crash", e)
            if (!shown || again) { system?.uncaughtException(t, e); return@setDefaultUncaughtExceptionHandler }
            runCatching { startActivity(android.content.Intent(this, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)) }
            android.os.Process.killProcess(android.os.Process.myPid())
        }
    }
}
