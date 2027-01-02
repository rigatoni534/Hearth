package com.rigatoni534.hearth.saver

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.provider.Settings
import android.service.dreams.DreamService
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** The phone's screensaver, for when it charges or stands in a dock. */
class SaverService : DreamService(), LifecycleOwner, SavedStateRegistryOwner {
    private val states = LifecycleRegistry(this)
    private val kept = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = states
    override val savedStateRegistry get() = kept.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        kept.performRestore(null)
        states.currentState = Lifecycle.State.CREATED
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // Any touch ends it.
        isInteractive = false
        isFullscreen = true
        window.decorView.setViewTreeLifecycleOwner(this)
        window.decorView.setViewTreeSavedStateRegistryOwner(this)
        setContentView(ComposeView(this).apply { setContent { PhoneScreensaver() } })
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        states.currentState = Lifecycle.State.RESUMED
    }

    override fun onDreamingStopped() {
        states.currentState = Lifecycle.State.CREATED
        super.onDreamingStopped()
    }

    override fun onDestroy() {
        states.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }

    companion object {
        /** Whether it's the phone's screensaver, or null when Android won't say. */
        fun isOn(context: Context): Boolean? = runCatching {
            Settings.Secure.getString(context.contentResolver, "screensaver_components")?.split(',')?.any { ComponentName.unflattenFromString(it) == ComponentName(context, SaverService::class.java) }
        }.getOrNull()
    }
}

/** A look at it, from the settings. A tap ends it. */
class SaverPreview : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        setContent { Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { finish() } }) { PhoneScreensaver() } }
    }
}
