package com.gemai.demoui.platform

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Gem's optional "send for me" access (Android Settings › Accessibility › Gem). When the driver turns it on, a
 * WhatsApp or Telegram message dictated by voice is sent without touching the screen: Gem opens the chat, types the
 * text when the app could not take it from the link, presses Send and returns. It acts only for a few seconds after
 * a voice request, only in those two apps, and reads nothing else.
 */
class GemAccess : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())

    override fun onServiceConnected() { instance = this; watch?.on(this) }
    override fun onDestroy() { if (instance === this) { instance = null; watch?.off() }; super.onDestroy() }
    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e != null) watch?.event(e)
        val job = pending ?: return
        if (System.currentTimeMillis() > job.until) { pending = null; return }
        if (e?.packageName?.toString() != job.pkg) return
        main.removeCallbacksAndMessages(null)
        main.postDelayed({ tryJob() }, 350)
    }

    private fun tryJob() {
        val job = pending ?: return
        // Never act on a stale request: after the time is up, a chat the driver opens by hand is theirs.
        if (System.currentTimeMillis() > job.until) { pending = null; return }
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != job.pkg) return
        if (job.text != null && !job.typed) {
            val box = find(root) { it.isEditable } ?: return
            box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, job.text) })
            pending = job.copy(typed = true)
            main.postDelayed({ tryJob() }, 400); return
        }
        val send = root.findAccessibilityNodeInfosByViewId("com.whatsapp:id/send").firstOrNull()
            ?: find(root) { n -> n.isClickable && n.contentDescription?.toString()?.let { it.equals("Send", true) || it.equals("भेजें", true) } == true }
            ?: return
        if (send.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            pending = null
            // back to Gem's screen after the tick shows
            main.postDelayed({ packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) } }, 700)
        }
    }

    private fun find(n: AccessibilityNodeInfo, test: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (test(n)) return n
        for (i in 0 until n.childCount) n.getChild(i)?.let { c -> find(c, test)?.let { return it } }
        return null
    }

    /** A part of the app that follows one other app the driver chose (the second look: the unit's own phone app). */
    interface Watch { fun on(service: AccessibilityService); fun off(); fun event(e: AccessibilityEvent) }

    private data class Job(val pkg: String, val text: String?, val until: Long, val typed: Boolean = false)

    companion object {
        @Volatile private var instance: GemAccess? = null
        @Volatile private var pending: Job? = null
        @Volatile var watch: Watch? = null; set(v) { field = v; instance?.let { v?.on(it) } }
        /** True when the driver has turned the access on. */
        val running: Boolean get() = instance != null
        /** Presses Send in [pkg]'s chat once it opens (typing [text] first when given); gives up after 8 seconds. */
        fun sendWhenReady(pkg: String, text: String?) {
            pending = Job(pkg, text, System.currentTimeMillis() + 8000)
            instance?.let { s -> s.main.postDelayed({ s.tryJob() }, 900) }
        }
    }
}
