package com.rigatoni534.hearth.together

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.CoroutineScope

/** A link to every music app that the user allows. */
class Players(private val context: Context, private val scope: CoroutineScope) {
    private val links = mutableStateMapOf<String, PlayerLink>()
    private var started = false

    fun of(app: String): PlayerLink? = links[app]

    /** The one that plays, or else one that has a song on. */
    val now: PlayerLink? get() = links.values.let { all -> all.firstOrNull { it.playing } ?: all.firstOrNull { it.song != null } ?: all.firstOrNull() }

    fun allow(apps: List<String>) {
        for (gone in links.keys - apps.toSet()) links.remove(gone)?.stop()
        for (new in apps) if (new !in links) links[new] = PlayerLink(context, scope, new).also { if (started) it.start() }
    }

    fun start() {
        started = true
        links.values.forEach(PlayerLink::start)
    }

    fun stop() {
        started = false
        links.values.forEach(PlayerLink::stop)
    }
}
