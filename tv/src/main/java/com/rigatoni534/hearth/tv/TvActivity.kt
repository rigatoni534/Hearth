package com.rigatoni534.hearth.tv

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.LifecycleStartEffect
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.theme.HearthTheme
import com.rigatoni534.hearth.together.PastaLink

/** Hearth's homescreen on a TV. */
class TvActivity : ComponentActivity() {
    private var homePresses by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val scope = rememberCoroutineScope()
            val pasta = remember { PastaLink(applicationContext, scope) }
            LifecycleStartEffect(pasta) {
                pasta.start()
                onStopOrDispose { pasta.stop() }
            }
            // A room with a TV on is dark often enough.
            HearthTheme(songSeed = pasta.seed?.takeIf { hearth.prefs.songColors }?.let(::Color), dark = true) { TvHome(pasta, homePresses) }
        }
    }

    override fun onResume() {
        super.onResume()
        HomeButton.toGoogle = false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePresses++
    }
}
