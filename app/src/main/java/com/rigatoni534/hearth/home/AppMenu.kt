package com.rigatoni534.hearth.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.panels.MenuAt
import com.rigatoni534.hearth.panels.MenuRow
import kotlin.math.roundToInt

/** What holding an app gives you. It's gone as soon as the app is dragged somewhere. */
@Composable
fun AppMenu(dragging: Dragging, frost: Backdrop?, onCustomize: (String) -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val hearth = context.hearth
    val now = dragging.menu
    // It stays as it was while it goes away.
    var shown by remember { mutableStateOf<Held?>(null) }
    if (now != null) shown = now
    val held = shown ?: return
    val item = held.item
    val app = held.app ?: item?.takeIf { it.kind == HomeItem.Kind.App }?.let { hearth.apps.find(it.key) }
    val key = app?.key ?: item?.key ?: return
    val from = with(held.around) { android.graphics.Rect(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt()) }
    fun does(what: () -> Unit) = {
        dragging.menu = null
        what()
    }
    val removable = remember(key) { app != null && hearth.apps.canUninstall(app) }
    val rows = buildList {
        add(MenuRow(R.drawable.ic_open, "Open", onClick = does {
            if (app != null) hearth.apps.open(app, view, from) else if (item != null) hearth.shortcuts.open(hearth.shortcuts.find(item.key, item.label), from)
        }))
        add(MenuRow(R.drawable.ms_info, "App info", onClick = does { hearth.apps.openInfo(app?.key ?: hearth.apps.ofPackage(key.substringBefore('/'))?.key ?: key) }))
        if (app != null) add(MenuRow(R.drawable.ic_edit, "Customize", onClick = does { onCustomize(app.key) }))
        when {
            held.suggested -> add(MenuRow(R.drawable.ms_add, "Keep in the dock", onClick = does { item?.let(hearth.layout::place) }))
            item != null -> add(MenuRow(R.drawable.ms_remove, "Remove", onClick = does { hearth.widgets.remove(item) }))
            app != null -> add(MenuRow(R.drawable.ms_add, "Add to homescreen", onClick = does {
                hearth.layout.roomFor(HomeItem(hearth.layout.newId(), HomeItem.Kind.App, key = app.key))?.let(hearth.layout::place)
            }))
        }
        if (app != null && removable) add(MenuRow(R.drawable.ic_delete, "Uninstall", danger = true, onClick = does { hearth.apps.uninstall(app, context) }))
    }
    key(held) { MenuAt(held.around, frost, rows, open = now != null, onGone = { shown = null }) { dragging.menu = null } }
}
