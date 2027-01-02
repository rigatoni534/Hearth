package com.rigatoni534.hearth

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.LifecycleStartEffect
import com.rigatoni534.hearth.home.HomeScreen
import com.rigatoni534.hearth.home.Panel
import com.rigatoni534.hearth.theme.HearthTheme
import com.rigatoni534.hearth.better.Betters
import com.rigatoni534.hearth.together.Players
import com.rigatoni534.hearth.tv.TvHome
import com.rigatoni534.hearth.ui.isTablet
import com.rigatoni534.hearth.widgets.Widgets

class MainActivity : ComponentActivity() {
    private var homePresses by mutableIntStateOf(0)
    private var panel by mutableStateOf<Panel?>(null)

    /** Something else is in front, so the home button brings Hearth back the way it was. */
    private var away = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) read(intent)
        turn(resources.configuration)
        setContent {
            if (BuildConfig.TV) {
                HearthTheme { TvHome() }
                return@setContent
            }
            val scope = rememberCoroutineScope()
            val players = remember { Players(applicationContext, scope) }
            val allowed = hearth.betters.players
            LaunchedEffect(allowed) { players.allow(allowed) }
            LifecycleStartEffect(players) {
                players.start()
                onStopOrDispose { players.stop() }
            }
            // The whole homescreen takes on the colours of the song that's on.
            HearthTheme(songSeed = players.now?.seed?.takeIf { hearth.prefs.songColors }?.let(::Color)) {
                HomeScreen(players, homePresses, panel) { panel = it }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            panel = null
            if (!away) homePresses++
        }
    }

    override fun onStop() {
        super.onStop()
        away = true
    }

    override fun onResume() {
        super.onResume()
        away = false
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        turn(newConfig)
    }

    /** Phones stay upright. Tablets can be held either way, and so can a phone that's unfolded into one. */
    private fun turn(to: Configuration) {
        if (BuildConfig.TV) return
        val wanted = if (to.isTablet) ActivityInfo.SCREEN_ORIENTATION_FULL_USER else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        if (requestedOrientation != wanted) requestedOrientation = wanted
    }

    private fun read(intent: Intent) {
        intent.getStringExtra(Betters.Asked)?.let(hearth.betters::showAsked)
        when (intent.getStringExtra(Show)) {
            ShowWallpapers -> panel = Panel.Wallpapers
            ShowWidgets -> panel = Panel.AddWidget
            ShowPages -> panel = Panel.Pages
            ShowWeather -> panel = Panel.Forecast()
            ShowWeatherPlace -> panel = Panel.Forecast(picking = true)
        }
    }

    /** The widgets' questions come from here, because Android's helper for them only knows this way. */
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode in Widgets.Questions) hearth.widgets.onResult(this, requestCode, resultCode, data)
        else @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
    }

    companion object {
        const val Show = "show"
        const val ShowWallpapers = "wallpapers"
        const val ShowWidgets = "widgets"
        const val ShowPages = "pages"
        const val ShowWeather = "weather"
        const val ShowWeatherPlace = "weather_place"
    }
}
