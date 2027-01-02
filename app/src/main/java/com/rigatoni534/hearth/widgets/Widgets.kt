package com.rigatoni534.hearth.widgets

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.util.Log
import android.util.SizeF
import android.widget.Toast
import com.rigatoni534.hearth.apps.ShortcutStore
import com.rigatoni534.hearth.better.Betters
import com.rigatoni534.hearth.home.HomeItem
import com.rigatoni534.hearth.home.HomeLayout
import kotlin.math.ceil

/** Something that can be added to the homescreen, besides an app. */
sealed interface Adding {
    /** One that Hearth draws: its own weather, or what another app describes ([Betters]). */
    /** [label] is the place a weather widget is about. */
    data class Better(val which: String, val label: String = "") : Adding
    class Widget(val info: AppWidgetProviderInfo) : Adding
    class Shortcut(val info: ShortcutInfo) : Adding

    /** An app's screen that makes a shortcut, like picking who to call. */
    class Maker(val info: LauncherActivityInfo) : Adding
}

/** Hosts other apps' widgets, and takes care of what Android and those apps want to ask before one's added. */
class Widgets(private val context: Context, private val layout: HomeLayout, private val shortcuts: ShortcutStore, private val betters: Betters) {
    val manager: AppWidgetManager = AppWidgetManager.getInstance(context)
    val host = AppWidgetHost(context, HostId)
    private val launcher = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)

    /** What a cell of the grid measures, in dp. */
    var cell = SizeF(88f, 100f)

    /** What's being added while Android or the app asks something. */
    private class Waiting(val adding: Adding, val item: HomeItem)
    private var waiting: Waiting? = null
    private var tidied = false

    fun start() {
        if (!tidied) {
            tidied = true
            // Ones that were never finished adding.
            val used = layout.items.map { it.widget }.toSet() + layout.searchWidgetId
            runCatching { host.appWidgetIds.filter { it !in used }.forEach(host::deleteAppWidgetId) }
        }
        // Android throws when all the widgets together are too much to send at once. They come later.
        runCatching { host.startListening() }
    }

    fun stop() {
        runCatching { host.stopListening() }
    }

    // ---- Adding ----

    /** What [adding] is on the homescreen, before it has a place. */
    fun itemFor(adding: Adding): HomeItem = when (adding) {
        is Adding.Better -> betters.find(adding.which)?.let { kind ->
            val (w, h) = kind.cells
            // Something that's as wide as a phone is half of a tablet.
            val most = if (layout.size.columns >= 8) layout.size.columns / 2 else layout.size.columns
            HomeItem(layout.newId(), HomeItem.Kind.Better, w = w.coerceAtMost(if (w == Betters.Whole) most else layout.size.columns), h = h.coerceAtMost(layout.size.rows), key = kind.key, label = kind.label)
        } ?: layout.better(adding.which).copy(label = adding.label)
        is Adding.Widget -> {
            val (w, h) = cells(adding.info)
            HomeItem(
                layout.newId(), HomeItem.Kind.Widget, w = w, h = h, label = adding.info.loadLabel(context.packageManager),
                key = "${adding.info.provider.flattenToString()}#${users.getSerialNumberForUser(adding.info.profile)}",
            )
        }
        is Adding.Shortcut -> HomeItem(layout.newId(), HomeItem.Kind.Shortcut, key = shortcuts.keyOf(adding.info), label = (adding.info.shortLabel ?: "").toString())
        is Adding.Maker -> HomeItem(layout.newId(), HomeItem.Kind.Shortcut, label = adding.info.label.toString())
    }

    /** Adds it at [spot], or wherever there's room. */
    fun add(activity: Activity, adding: Adding, spot: HomeItem? = null) {
        val item = spot ?: layout.roomFor(itemFor(adding)) ?: return noRoom()
        when (adding) {
            is Adding.Better -> {
                val kind = betters.find(adding.which)
                when {
                    kind == null || betters.allowed(kind.app) -> if (put(item)) betters.added(item)
                    else -> betters.ask(kind, item)
                }
            }
            is Adding.Widget -> {
                val new = host.allocateAppWidgetId()
                val wanted = Waiting(adding, item.copy(widget = new))
                waiting = wanted
                if (manager.bindAppWidgetIdIfAllowed(new, adding.info.profile, adding.info.provider, null)) configure(activity, wanted)
                else activity.startActivityForResult(
                    Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, new)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, adding.info.provider)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, adding.info.profile),
                    AskBind,
                )
            }
            is Adding.Shortcut -> {
                shortcuts.pin(item.key)
                if (put(item)) shortcuts.load(listOf(item.key))
            }
            is Adding.Maker -> {
                waiting = Waiting(adding, item)
                try {
                    val sender = launcher.getShortcutConfigActivityIntent(adding.info) ?: return
                    activity.startIntentSenderForResult(sender, AskShortcut, null, 0, 0, 0)
                } catch (e: Exception) {
                    Log.w("Hearth", "The shortcut's screen didn't open", e)
                    say("${adding.info.label} can't be opened right now")
                }
            }
        }
    }

    /** The user said yes to [question]. */
    fun allow(question: Betters.Question) {
        betters.set(question.kind.app, Betters.Access.Allowed)
        // One that's there already was only turned off.
        if (question.spot != null && layout.items.any { it.id == question.spot.id }) return
        val item = question.spot ?: layout.roomFor(itemFor(Adding.Better(question.kind.key))) ?: return noRoom()
        if (put(item)) betters.added(item)
    }

    /** An answer to one of the questions above. */
    fun onResult(activity: Activity, request: Int, result: Int, data: Intent?) {
        val now = waiting ?: return
        when (request) {
            AskBind -> if (result == Activity.RESULT_OK) configure(activity, now) else giveUp(now)
            AskConfigure -> if (result == Activity.RESULT_OK) finish(now) else giveUp(now)
            AskShortcut -> {
                waiting = null
                val made = if (result == Activity.RESULT_OK && data != null) launcher.getPinItemRequest(data) else null
                val info = made?.shortcutInfo
                if (info != null && made.isValid && made.accept()) {
                    val item = now.item.copy(key = shortcuts.keyOf(info), label = (info.shortLabel ?: "").toString())
                    if (put(item)) shortcuts.load(listOf(item.key))
                } else if (result == Activity.RESULT_OK) {
                    say("That app makes shortcuts in an old way that Hearth can't add")
                }
            }
        }
    }

    private fun configure(activity: Activity, now: Waiting) {
        val info = (now.adding as? Adding.Widget)?.info ?: return
        val optional = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            info.widgetFeatures and (AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL or AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE) ==
            (AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL or AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE)
        if (info.configure == null || optional) return finish(now)
        try {
            host.startAppWidgetConfigureActivityForResult(activity, now.item.widget, 0, AskConfigure, null)
        } catch (e: Exception) {
            Log.w("Hearth", "The widget's settings didn't open", e)
            finish(now)
        }
    }

    private fun finish(now: Waiting) {
        waiting = null
        if (!put(now.item)) host.deleteAppWidgetId(now.item.widget)
    }

    private fun giveUp(now: Waiting) {
        waiting = null
        host.deleteAppWidgetId(now.item.widget)
    }

    private fun put(item: HomeItem): Boolean {
        // Its spot can be gone by the time everything's been asked.
        val spot = layout.spotFor(item, item.place, item.x, item.y, item.page) ?: layout.roomFor(item)
        if (spot != null && layout.place(spot) != null) return true
        noRoom()
        return false
    }

    fun remove(item: HomeItem) {
        layout.remove(item.id)
        forget(item)
    }

    /** [item] isn't on the homescreen anymore, or won't be in a moment. */
    fun forget(item: HomeItem) {
        if (item.kind == HomeItem.Kind.Better) betters.removed(item)
        if (item.widget != 0) host.deleteAppWidgetId(item.widget)
        if (item.kind == HomeItem.Kind.Shortcut && layout.items.none { it.key == item.key && it.id != item.id }) shortcuts.unpin(item.key)
    }

    private fun noRoom() = say("There's no room on the homescreen")
    private fun say(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    // ---- Sizes ----

    /** How many cells a widget likes to have. */
    fun cells(info: AppWidgetProviderInfo): Pair<Int, Int> {
        val density = context.resources.displayMetrics.density
        var w = ceil(info.minWidth / density / cell.width).toInt()
        var h = ceil(info.minHeight / density / cell.height).toInt()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (info.targetCellWidth > 0) w = info.targetCellWidth
            if (info.targetCellHeight > 0) h = info.targetCellHeight
        }
        return w.coerceIn(1, layout.size.columns) to h.coerceIn(1, layout.size.rows)
    }

    /** The sizes [item] can have. */
    fun limits(item: HomeItem): Limits {
        if (item.kind == HomeItem.Kind.Better) {
            val kind = betters.find(item.key)?.takeIf { it.service == null } ?: return Limits(1..layout.size.columns, 1..maxOf(item.h, layout.size.rows * 2 / 3))
            fun range(least: Int, most: Int?, now: Int, all: Int) = minOf(least, now)..(most ?: all).coerceIn(now, maxOf(all, now))
            return Limits(range(kind.least.first, kind.most?.first, item.w, layout.size.columns), range(kind.least.second, kind.most?.second, item.h, layout.size.rows))
        }
        val info = if (item.widget != 0) manager.getAppWidgetInfo(item.widget) else null
        if (info == null) return Limits(item.w..item.w, item.h..item.h)
        val density = context.resources.displayMetrics.density
        fun least(resize: Int, min: Int, cell: Float, now: Int) = ceil((if (resize > 0) resize else min) / density / cell).toInt().coerceIn(1, now)
        val wide = info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0
        val tall = info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0
        return Limits(
            if (wide) least(info.minResizeWidth, info.minWidth, cell.width, item.w)..layout.size.columns else item.w..item.w,
            if (tall) least(info.minResizeHeight, info.minHeight, cell.height, item.h)..layout.size.rows else item.h..item.h,
        )
    }

    class Limits(val w: IntRange, val h: IntRange) {
        val any get() = w.first != w.last || h.first != h.last
    }

    /** Tells a widget how big it is, in dp, so it can pick what to show. */
    fun size(widget: Int, width: Float, height: Float) {
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width.toInt())
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width.toInt())
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height.toInt())
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height.toInt())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(width, height)))
            }
        }
        manager.updateAppWidgetOptions(widget, options)
    }

    companion object {
        private const val HostId = 1
        private const val AskBind = 0x4801
        private const val AskConfigure = 0x4802
        private const val AskShortcut = 0x4803
        val Questions = AskBind..AskShortcut
    }
}
