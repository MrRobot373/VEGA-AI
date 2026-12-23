package com.gemai.ivi2

import android.app.Activity
import android.app.Application
import android.os.Bundle

/** Knows whether this app's own screen is in front; everything else hangs off [com.gemai.ivi2.core.Ivi]. */
class IviApp : Application() {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(a: Activity) { com.gemai.ivi2.core.Ivi.get(a).visible = true }
            override fun onActivityStopped(a: Activity) { if (!a.isChangingConfigurations) com.gemai.ivi2.core.Ivi.get(a).visible = false }
            override fun onActivityCreated(a: Activity, b: Bundle?) = Unit
            override fun onActivityResumed(a: Activity) = Unit
            override fun onActivityPaused(a: Activity) = Unit
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) = Unit
            override fun onActivityDestroyed(a: Activity) = Unit
        })
    }
}
