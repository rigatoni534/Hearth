package com.rigatoni534.hearth

import com.rigatoni534.hearth.wallpaper.PhoneColors
import com.rigatoni534.hearth.wallpaper.Backs
import android.app.Application
import android.content.Context
import com.rigatoni534.hearth.apps.AppStore
import com.rigatoni534.hearth.apps.Looks
import com.rigatoni534.hearth.apps.ShortcutStore
import com.rigatoni534.hearth.apps.Usage
import com.rigatoni534.hearth.better.Betters
import com.rigatoni534.hearth.home.DockPicks
import com.rigatoni534.hearth.home.HomeLayout
import com.rigatoni534.hearth.home.SearchWidget
import com.rigatoni534.hearth.news.NewsStore
import com.rigatoni534.hearth.search.Search
import com.rigatoni534.hearth.update.Updates
import com.rigatoni534.hearth.weather.WeatherNews
import com.rigatoni534.hearth.weather.WeatherStore
import com.rigatoni534.hearth.widgets.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Keeps the apps, the layout and the widgets for as long as Hearth runs, so coming home never waits for them. */
class HearthApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs by lazy { Prefs(this) }
    val usage by lazy { Usage(this) }
    val looks by lazy { Looks(this) }
    val layout by lazy { HomeLayout(this, scope) }
    val apps by lazy { AppStore(this, scope, layout, usage, prefs, looks, betters) }
    val betters by lazy { Betters(this, scope, layout) }
    val shortcuts by lazy { ShortcutStore(this, scope, prefs) }
    val widgets by lazy { Widgets(this, layout, shortcuts, betters) }
    val searchWidget by lazy { SearchWidget(this, layout, widgets) }
    val search by lazy { Search(this) }
    val picks by lazy { DockPicks(this, apps, layout, usage, prefs, looks) }
    val backs by lazy { Backs(this, prefs) }
    val phoneColors by lazy { PhoneColors(this) }
    val weather by lazy { WeatherStore(this, scope, prefs) }
    val weatherNews by lazy { WeatherNews(this) }
    val news by lazy { NewsStore(this, scope, prefs) }
    val updates by lazy { Updates(this, scope, prefs) }

    override fun onCreate() {
        super.onCreate()
        // Android forgets these when the phone restarts.
        if (!BuildConfig.TV && weatherNews.wanted.isNotEmpty()) weatherNews.plan()
    }
}

val Context.hearth get() = applicationContext as HearthApp
