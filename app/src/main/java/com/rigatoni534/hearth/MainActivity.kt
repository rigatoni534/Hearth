package com.rigatoni534.hearth

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.LifecycleStartEffect
import com.rigatoni534.hearth.home.HomeScreen
import com.rigatoni534.hearth.theme.HearthTheme
import com.rigatoni534.hearth.together.PastaLink

class MainActivity : ComponentActivity() {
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
            // The whole homescreen takes on the colours of the song that's on.
            HearthTheme(songSeed = pasta.seed?.let(::Color)) { HomeScreen(pasta) }
        }
    }
}
