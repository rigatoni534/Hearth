package com.rigatoni534.hearth.home

import android.app.Activity
import android.app.SearchManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.apps.AppStore
import com.rigatoni534.hearth.ui.frosted
import com.rigatoni534.hearth.ui.pressSquish
import com.rigatoni534.hearth.widgets.Widgets

/** The package of the browser that links open in, or null when the user hasn't picked one. */
fun currentBrowser(context: Context): String? {
    val link = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
    val name = context.packageManager.resolveActivity(link, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    // "android" is the list that asks which one to use.
    return name.takeIf { it != "android" }
}

/** The search widget of whichever browser the phone uses. It follows along when that changes. */
class SearchWidget(context: Context, private val layout: HomeLayout, val widgets: Widgets) {
    private val app = context.applicationContext
    private val manager = widgets.manager
    val host = widgets.host

    var browser by mutableStateOf<String?>(null)
        private set

    /** The widget that's on the homescreen, or 0. */
    var id by mutableIntStateOf(0)
        private set

    /** The browser's search widget, while Android still has to ask whether Hearth may show it. */
    var waiting by mutableStateOf<AppWidgetProviderInfo?>(null)
        private set
    private var checked = false

    val info: AppWidgetProviderInfo? get() = if (id == 0) null else manager.getAppWidgetInfo(id)

    fun refresh() {
        val now = currentBrowser(app)
        if (checked && now == browser && (id == 0 || info != null)) return
        checked = true
        browser = now
        val saved = layout.searchWidgetId
        if (saved != 0 && now != null && manager.getAppWidgetInfo(saved)?.provider?.packageName == now) {
            id = saved
            waiting = null
            return
        }
        if (saved != 0) {
            host.deleteAppWidgetId(saved)
            layout.setSearchWidget(0)
        }
        id = 0
        waiting = now?.let(::searchWidgetOf)
        val provider = waiting ?: return
        // Android remembers a yes, so after the first time this just works.
        val new = host.allocateAppWidgetId()
        if (manager.bindAppWidgetIdIfAllowed(new, provider.provider)) use(new) else host.deleteAppWidgetId(new)
    }

    /** Android's question whether Hearth may show widgets, for the new widget [new]. */
    fun question(new: Int): Intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, new)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, waiting?.provider)

    fun use(new: Int) {
        id = new
        waiting = null
        layout.setSearchWidget(new)
    }

    /** The plain search bar out of all the widgets [name] has. */
    private fun searchWidgetOf(name: String): AppWidgetProviderInfo? {
        val density = app.resources.displayMetrics.density
        return manager.installedProviders
            .filter { it.provider.packageName == name && "search" in it.provider.shortClassName.lowercase() && it.minHeight <= 100 * density }
            // Small ones, and ones with a camera or shortcuts, have longer names than the search bar itself.
            .minByOrNull { it.provider.className.substringAfterLast('.').length }
    }
}

/** The browser's search widget, or a bar like it until there is one. */
@Composable
fun SearchBar(search: SearchWidget, apps: AppStore, frost: Backdrop?, modifier: Modifier = Modifier) {
    LifecycleResumeEffect(search) {
        search.refresh()
        onPauseOrDispose { }
    }
    val info = remember(search.id) { search.info }
    if (info != null) key(search.id) {
        val id = search.id
        BoxWithConstraints(modifier.fillMaxWidth().height(BarHeight)) {
            val width = maxWidth.value
            LaunchedEffect(width) { search.widgets.size(id, width, BarHeight.value) }
            AndroidView(
                factory = { context -> search.host.createView(context, id, info).apply { setPadding(0, 0, 0, 0) } },
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else {
        Placeholder(search, apps, frost, modifier)
    }
}

@Composable
private fun Placeholder(search: SearchWidget, apps: AppStore, frost: Backdrop?, modifier: Modifier) {
    val context = LocalContext.current
    var asking by rememberSaveable { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) search.use(asking) else search.host.deleteAppWidgetId(asking)
        asking = 0
    }
    val browser = apps.ofPackage(search.browser)
    val press = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .height(BarHeight)
            .pressSquish(press, 0.98f)
            .frosted(frost, CircleShape, MaterialTheme.colorScheme.surfaceContainerHigh)
            .clip(CircleShape)
            .clickable(press, LocalIndication.current, role = Role.Button) {
                if (search.waiting != null) {
                    asking = search.host.allocateAppWidgetId()
                    ask.launch(search.question(asking))
                } else {
                    val find = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, "").setPackage(search.browser)
                    try {
                        context.startActivity(find)
                    } catch (_: ActivityNotFoundException) {
                        search.browser?.let(context.packageManager::getLaunchIntentForPackage)?.let(context::startActivity)
                    }
                }
            }
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        browser?.icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(28.dp)) }
        Text(
            when {
                browser == null -> "Search the web"
                search.waiting != null -> "Add ${browser.label}'s search"
                else -> "Search with ${browser.label}"
            },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

val BarHeight = 56.dp
