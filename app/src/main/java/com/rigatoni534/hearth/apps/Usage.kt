package com.rigatoni534.hearth.apps

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import androidx.core.content.edit
import kotlin.math.pow

/**
 * Which apps are opened often. Hearth counts what's opened from the homescreen by itself, and with Android's
 * usage access it also knows about apps that were opened some other way. It all stays on the phone.
 */
class Usage(private val context: Context) {
    private val store = context.getSharedPreferences("opens", Context.MODE_PRIVATE)

    /** An open counts for half as much two weeks later: new ones count for more, so the old ones needn't change. */
    private fun worth(at: Long) = 2.0.pow((at - Start) / 1000.0 / 60 / 60 / 24 / 14)

    fun opened(key: String) {
        val before = store.getString(key, null)?.toDoubleOrNull() ?: 0.0
        store.edit { putString(key, (before + worth(System.currentTimeMillis())).toString()) }
    }

    /** How often each app was opened lately, by its key. */
    fun byKey(): Map<String, Double> {
        val now = worth(System.currentTimeMillis())
        return store.all.mapNotNull { (key, v) -> (v as? String)?.toDoubleOrNull()?.let { key to it / now } }.toMap()
    }

    val allowed: Boolean
        get() {
            val ops = context.getSystemService(AppOpsManager::class.java)
            @Suppress("DEPRECATION")
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            else ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            return mode == AppOpsManager.MODE_ALLOWED
        }

    /** How often each app came to the front this week, by its package. Empty without usage access. */
    @SuppressLint("MissingPermission") // The TV app never asks for it, so there it's never allowed.
    fun byPackage(): Map<String, Double> {
        if (!allowed) return emptyMap()
        val now = System.currentTimeMillis()
        val events = context.getSystemService(UsageStatsManager::class.java)?.queryEvents(now - 7L * 24 * 60 * 60 * 1000, now) ?: return emptyMap()
        val counts = HashMap<String, Double>()
        val event = UsageEvents.Event()
        var last = ""
        while (events.getNextEvent(event)) {
            @Suppress("DEPRECATION")
            if (event.eventType != UsageEvents.Event.MOVE_TO_FOREGROUND) continue
            // Moving around inside an app isn't opening it again.
            if (event.packageName != last) counts.merge(event.packageName, 1.0, Double::plus)
            last = event.packageName
        }
        return counts
    }

    private companion object {
        /** The start of 2026. */
        const val Start = 1_767_225_600_000L
    }
}
