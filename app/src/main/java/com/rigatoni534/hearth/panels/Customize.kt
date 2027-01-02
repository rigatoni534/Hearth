@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.panels

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.apps.IconForm
import com.rigatoni534.hearth.apps.IconKind
import com.rigatoni534.hearth.apps.Look
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.home.IconImage
import com.rigatoni534.hearth.settings.Picker
import com.rigatoni534.hearth.settings.PickerIcon
import com.rigatoni534.hearth.settings.Setting
import com.rigatoni534.hearth.ui.TextBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The name and the icon of the app of [key], and whether it's in the tray. Everything shows right away. */
@Composable
fun Customize(key: String, frost: Backdrop?, onGone: () -> Unit) = Sheet(frost, full = false, onGone) { _ ->
    val hearth = LocalContext.current.hearth
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val app = hearth.apps.find(key) ?: return@Sheet
    val look = hearth.looks.of(key)
    fun change(to: Look) = hearth.looks.set(key, to)
    var name by remember(key) { mutableStateOf(look.name ?: app.ownLabel) }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val picture = withContext(Dispatchers.IO) { hearth.looks.keep(uri) }
            if (picture != null) hearth.looks.set(key, hearth.looks.of(key).copy(kind = IconKind.Picture, picture = picture))
        }
    }
    Column(
        Modifier.verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)).padding(horizontal = 16.dp).padding(bottom = 16.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
            IconImage(app, size = 80.dp)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Customize", style = type.headlineSmallEmphasized, color = scheme.onSurface)
                TextBar(name, app.ownLabel, {
                    name = it
                    change(hearth.looks.of(key).copy(name = it.trim().takeIf { new -> new.isNotEmpty() && new != app.ownLabel }))
                }, { focus.clearFocus() }, Modifier.fillMaxWidth())
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Picker(
                "Icon", R.drawable.ms_palette,
                when (look.kind) {
                    null -> "The same as your other apps"
                    IconKind.App -> "The one it came with"
                    IconKind.Glass -> "Made of liquid glass. It bends what's behind it."
                    IconKind.Picture -> "Your own. Tap it again for another one."
                },
                listOf(null) + IconKind.entries, look.kind, { it?.label ?: "Default" }, groupShape(0, 3),
                {
                    if (it == IconKind.Picture && (look.picture == null || look.kind == it)) pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                    else change(look.copy(kind = it))
                },
            ) { one, ink ->
                PickerIcon(
                    when (one) {
                        null -> R.drawable.ms_auto_awesome
                        IconKind.App -> R.drawable.ms_touch_app
                        IconKind.Glass -> R.drawable.ms_water_drop
                        IconKind.Picture -> R.drawable.ic_picture
                    },
                    ink,
                )
            }
            FormPicker(look.form, listOf(null) + IconForm.entries, if (look.form == null) "The same as your other apps" else aboutForm(look.form), 1, 3) { change(look.copy(form = it)) }
            Setting(2, 3, R.drawable.ic_hide, "Hide from the tray", "It stays on your homescreen. Get it back in Hearth's settings.", look.hidden) { change(look.copy(hidden = !look.hidden)) }
        }
        TextButton({
            name = app.ownLabel
            change(Look())
        }, Modifier.align(Alignment.End), enabled = look != Look()) { Text("Reset") }
    }
}

fun aboutForm(form: IconForm) = when (form) {
    IconForm.System -> "The shape your phone uses"
    IconForm.True -> "Not cut at all: whatever edges the app's picture has"
    else -> "Every icon is cut to it"
}

/** Row [i] of [n], with the shapes icons can have. Null is for the same as the others. */
@Composable
internal fun FormPicker(now: IconForm?, all: List<IconForm?>, about: String, i: Int, n: Int, onPick: (IconForm?) -> Unit) =
    Picker("Shape", R.drawable.ic_shapes, about, all, now, { it?.label ?: "Default" }, groupShape(i, n), onPick) { one, ink ->
        when (one) {
            null -> PickerIcon(R.drawable.ms_auto_awesome, ink)
            IconForm.True -> PickerIcon(R.drawable.ic_picture, ink)
            else -> Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(32.dp).background(ink, one.shape)) }
        }
    }
