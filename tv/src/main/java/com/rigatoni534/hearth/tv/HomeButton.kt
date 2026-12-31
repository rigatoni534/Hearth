package com.rigatoni534.hearth.tv

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager

/**
 * Makes the Home button open Hearth. Google TV's homescreen has a higher priority than any app can have, so
 * being the homescreen app isn't enough. This hears the button before Google TV does, and when Google TV's
 * homescreen comes up anyway (when the TV starts, say) it opens Hearth over it.
 */
class HomeButton : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var held = false

    /** Holding Home opens the TV's quick settings, as it does on Google TV. Those are what TVs have for a notification panel: Android's own quick settings do nothing here. */
    private val hold = Runnable {
        held = true
        performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    }

    /** When the TV starts or Hearth has been updated, Google TV's homescreen can be there before this is, and then nothing says so. */
    override fun onServiceConnected() {
        super.onServiceConnected()
        val updated = System.currentTimeMillis() - packageManager.getPackageInfo(packageName, 0).lastUpdateTime
        if (SystemClock.elapsedRealtime() < 120_000 || updated in 0..60_000) openHearth()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                held = false
                main.removeCallbacks(hold)
                main.postDelayed(hold, 500)
            }
            KeyEvent.ACTION_UP -> {
                main.removeCallbacks(hold)
                if (!held && !event.isCanceled) openHearth()
            }
        }
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || toGoogle) return
        if (event.packageName in GoogleHomes && event.className?.endsWith("HomeActivity") == true) openHearth()
    }

    private fun openHearth() {
        toGoogle = false
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClass(this, TvActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        main.removeCallbacks(hold)
        super.onDestroy()
    }

    companion object {
        private val GoogleHomes = listOf("com.google.android.apps.tv.launcherx", "com.google.android.tvlauncher")

        /** The user asked for Google TV's homescreen, so it can stay until Hearth's back. */
        var toGoogle = false

        fun isOn(context: Context) = context.getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any { it.resolveInfo.serviceInfo.packageName == context.packageName }

        /** Google TV's homescreen, or null where there isn't one. */
        fun google(context: Context): Intent? = GoogleHomes.firstNotNullOfOrNull { name ->
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .let { i -> i.resolveActivity(context.packageManager)?.let(i::setComponent) }
        }
    }
}
