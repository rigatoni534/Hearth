package com.rigatoni534.hearth.home

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.hearth.Prefs
import com.rigatoni534.hearth.apps.AppStore
import com.rigatoni534.hearth.apps.Looks
import com.rigatoni534.hearth.apps.Usage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Fills the dock's empty places with apps that are opened often and aren't on the homescreen yet. */
class DockPicks(
    private val context: Context, private val apps: AppStore, private val layout: HomeLayout, private val usage: Usage, private val prefs: Prefs,
    private val looks: Looks,
) {
    /** The app in each empty place, by its key. */
    var picks by mutableStateOf<Map<Int, String>>(emptyMap())
        private set

    suspend fun refresh() {
        val taken = layout.items.filter { it.place == HomeItem.Place.Dock }.map { it.x }.toSet()
        val empty = (0 until layout.size.dock).filter { it !in taken }
        val all = apps.apps
        if (!prefs.suggestions || empty.isEmpty() || all.isEmpty()) {
            picks = emptyMap()
            return
        }
        val here = layout.items.map { it.key }.toSet()
        val best = withContext(Dispatchers.IO) {
            val opened = usage.byKey()
            val seen = usage.byPackage()
            val usual = usualPackages()
            all.filter { it.key !in here && !looks.of(it.key).hidden && !apps.isHearth(it) }.mapNotNull { app ->
                val own = app.user == android.os.Process.myUserHandle()
                val often = maxOf(opened[app.key] ?: 0.0, if (own) seen[app.component.packageName] ?: 0.0 else 0.0)
                // Until there's something to go by: what most people keep there.
                val start = if (own) usual.indexOf(app.component.packageName).let { if (it < 0) 0.0 else 0.5 - it * 0.05 } else 0.0
                (app.key to often + start).takeIf { it.second > 0.0 }
            }.sortedByDescending { it.second }.map { it.first }.distinctBy { it.substringBefore('/') + it.substringAfterLast('#') }.take(empty.size)
        }
        // The ones that were there already stay where they are.
        val kept = picks.filter { (slot, key) -> slot in empty && key in best }
        val rest = best.filter { it !in kept.values }.iterator()
        picks = kept + empty.filter { it !in kept }.mapNotNull { slot -> if (rest.hasNext()) slot to rest.next() else null }
    }

    private fun usualPackages(): List<String> {
        val pm = context.packageManager
        // The one that's set for it, or the one the phone came with.
        fun by(intent: Intent) = pm.resolveActivity(intent, 0)?.activityInfo?.packageName?.takeIf { it != "android" }
            ?: pm.queryIntentActivities(intent, 0).map { it.activityInfo }.firstOrNull { it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0 }?.packageName
        return listOfNotNull(
            by(Intent(Intent.ACTION_DIAL)),
            runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull(),
            currentBrowser(context),
            by(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
            by(Intent(Settings.ACTION_SETTINGS)),
            "com.android.vending",
        ).distinct()
    }
}
