package com.rigatoni534.hearth.home

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.apps.AppEntry
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.news.Beside
import com.rigatoni534.hearth.news.OverlayLink
import com.rigatoni534.hearth.news.SideHint

/** Puts what the user picked to the left of the first page. */
@Composable
internal fun LeftOfPages(pages: Pages) {
    val context = LocalContext.current
    val hearth = context.hearth
    val view = LocalView.current
    val activity = LocalActivity.current as? ComponentActivity
    val beside = hearth.prefs.beside
    DisposableEffect(beside, activity) {
        pages.before = beside == Beside.News
        // An app's page that doesn't want to slide in here opens as the app it is.
        pages.pulled = if (beside is Beside.Over || beside is Beside.App) {
            {
                val entry = sideApp(hearth.apps.apps, beside)
                if (entry != null) hearth.apps.open(entry, view, Rect(0f, view.height * 0.4f, view.width * 0.25f, view.height * 0.6f))
                else if (beside is Beside.Over) runCatching { context.packageManager.getLaunchIntentForPackage(beside.app)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            }
        } else null
        val link = (beside as? Beside.Over)?.let { over -> activity?.let { OverlayLink(it, over.app, pages::slidOver) } }
        link?.connect()
        pages.over = link
        if (beside != Beside.News && pages.wanted < 0) pages.goTo(0)
        onDispose {
            link?.disconnect()
            pages.over = null
        }
    }
    LifecycleResumeEffect(pages.over) {
        val link = pages.over
        link?.resume()
        onPauseOrDispose { link?.pause() }
    }
}

private fun sideApp(all: List<AppEntry>, beside: Beside): AppEntry? = when (beside) {
    is Beside.App -> all.firstOrNull { it.key == beside.key }
    is Beside.Over -> all.firstOrNull { it.component.packageName == beside.app }
    else -> null
}

/** The app that's about to open, coming along with the finger. */
@Composable
internal fun PullHint(pages: Pages, frost: Backdrop?, modifier: Modifier = Modifier) {
    val hearth = LocalContext.current.hearth
    val seen by remember(pages) { derivedStateOf { pages.pull > 0f } }
    if (!seen) return
    val app = sideApp(hearth.apps.apps, hearth.prefs.beside) ?: return
    SideHint({ pages.pull }, frost, modifier) { IconImage(app, size = it) }
}
