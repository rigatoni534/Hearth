@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.weather

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.panels.groupShape
import com.rigatoni534.hearth.ui.SearchField
import com.rigatoni534.hearth.ui.SmallIcon
import kotlinx.coroutines.delay

/** Where there's weather to add: here, or a place by its name. */
@Composable
internal fun ColumnScope.PlacePicker(store: WeatherStore, onPick: (WeatherPlace) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    var name by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Place>?>(emptyList()) }
    var searched by remember { mutableStateOf("") }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) onPick(WeatherPlace.Here) else refused = true }
    LaunchedEffect(name) {
        if (name.trim().length < 2) {
            found = emptyList()
            searched = ""
            return@LaunchedEffect
        }
        delay(350)
        found = store.search(name)
        searched = name
    }
    Text("Add a place", Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp), scheme.onSurface, style = type.headlineSmallEmphasized)
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
        if (WeatherPlace.Here !in store.places) Button({ if (store.canLocate) onPick(WeatherPlace.Here) else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Icon(painterResource(R.drawable.ic_place), null, Modifier.padding(end = 8.dp).size(24.dp))
            Text("Use my location", style = type.titleMedium)
        }
        Text(
            if (refused) "Hearth isn't allowed to see your location. Pick a city below, or allow it in Hearth's app info." else "Only about where you are, within a kilometer or so. Or find a place:",
            Modifier.padding(horizontal = 8.dp), if (refused) scheme.error else scheme.onSurfaceVariant, style = type.bodyMedium,
        )
        SearchField(name, "City or town", { name = it }, {}, Modifier.fillMaxWidth())
    }
    val places = found
    LazyColumn(
        Modifier.fillMaxWidth().weight(1f).imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (places == null) item { Text("No connection", Modifier.padding(16.dp), scheme.onSurfaceVariant, style = type.bodyLarge) }
        else if (places.isEmpty() && searched.isNotEmpty()) item { Text("Nothing called that", Modifier.padding(16.dp), scheme.onSurfaceVariant, style = type.bodyLarge) }
        else itemsIndexed(places) { i, p ->
            Row(
                Modifier.fillMaxWidth().clip(groupShape(i, places.size)).background(scheme.surfaceContainerHighest.copy(alpha = 0.7f)).clickable(role = Role.Button) { onPick(WeatherPlace.At(p)) }.padding(16.dp),
                Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
            ) {
                SmallIcon(R.drawable.ic_place)
                Column {
                    Text(p.name.substringBefore(", "), style = type.titleMedium, color = scheme.onSurface)
                    p.name.substringAfter(", ", "").takeIf { it.isNotEmpty() }?.let { Text(it, style = type.bodyMedium, color = scheme.onSurfaceVariant) }
                }
            }
        }
    }
}
