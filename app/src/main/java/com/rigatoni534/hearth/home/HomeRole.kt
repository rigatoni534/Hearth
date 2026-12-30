package com.rigatoni534.hearth.home

import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect

/** Whether Hearth is the phone's homescreen, and how to ask for that. */
class HomeRole(val held: Boolean, val ask: () -> Unit)

/**
 * Keeps an eye on the home role, and asks for it by itself once when the app is first opened.
 * After that it only asks when [HomeRole.ask] is called.
 */
@Composable
fun rememberHomeRole(): HomeRole {
    val context = LocalContext.current
    var held by remember { mutableStateOf(isHome(context)) }
    var asked by rememberSaveable { mutableStateOf(false) }
    var askedAt by remember { mutableLongStateOf(0L) }
    var byHand by remember { mutableStateOf(false) }

    val request = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        held = isHome(context)
        // Android stops showing its dialog after it's been turned down twice, and answers at once.
        // Someone who tapped the button still wants to get there, so open the setting instead.
        if (!held && byHand && SystemClock.elapsedRealtime() - askedAt < 500) openHomeSettings(context)
    }
    fun ask(tapped: Boolean) {
        byHand = tapped
        askedAt = SystemClock.elapsedRealtime()
        val intent = roleIntent(context)
        try {
            if (intent != null) return request.launch(intent)
        } catch (_: ActivityNotFoundException) {
            // Some TVs have the role but no dialog for it.
        }
        if (tapped) openHomeSettings(context)
    }

    // It can also be changed in Android's settings.
    LifecycleResumeEffect(Unit) {
        held = isHome(context)
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        if (!held && !asked) {
            asked = true
            ask(tapped = false)
        }
    }
    return HomeRole(held) { ask(tapped = true) }
}

private fun isHome(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roles = context.getSystemService(RoleManager::class.java)
        if (roles?.isRoleAvailable(RoleManager.ROLE_HOME) == true) return roles.isRoleHeld(RoleManager.ROLE_HOME)
    }
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    return context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == context.packageName
}

/** Android's own "set as home app" dialog, or null where there isn't one (before Android 10). */
private fun roleIntent(context: Context): Intent? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    val roles = context.getSystemService(RoleManager::class.java) ?: return null
    return if (roles.isRoleAvailable(RoleManager.ROLE_HOME)) roles.createRequestRoleIntent(RoleManager.ROLE_HOME) else null
}

private fun openHomeSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}
