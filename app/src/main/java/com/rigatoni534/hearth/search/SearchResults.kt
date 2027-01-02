@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.search

import android.content.Intent
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.apps.AppEntry
import com.rigatoni534.hearth.hearth
import com.rigatoni534.hearth.home.IconImage
import com.rigatoni534.hearth.panels.groupShape
import com.rigatoni534.hearth.settings.Part
import com.rigatoni534.hearth.settings.SettingsActivity
import com.rigatoni534.hearth.ui.SmallIcon
import com.rigatoni534.hearth.ui.pressSquish
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Everything that's found besides the apps. Each kind comes in as it's ready, and keeps its place. */
@Stable
class Found {
    var answer by mutableStateOf<Answer?>(null)
    var todo by mutableStateOf<Finds?>(null)
    var shortcuts by mutableStateOf<Finds?>(null)
    var settings by mutableStateOf<Finds?>(null)
    var people by mutableStateOf<Finds?>(null)
    var files by mutableStateOf<Finds?>(null)
    var web by mutableStateOf<Finds?>(null)

    val groups get() = listOfNotNull(todo, shortcuts, settings, people, files, web)

    fun clear() {
        answer = null
        todo = null
        shortcuts = null
        settings = null
        people = null
        files = null
        web = null
    }
}

@Composable
fun rememberFound(query: String, apps: List<AppEntry>): Found {
    val context = LocalContext.current
    val search = context.hearth.search
    val found = remember { Found() }
    LaunchedEffect(query) {
        if (query.isBlank()) return@LaunchedEffect found.clear()
        found.answer = answerTo(query, clock24 = android.text.format.DateFormat.is24HourFormat(context))
        found.todo = search.todo(query)
        found.settings = search.settings(query)
        // The suggestions stay until there are new ones, so the list doesn't jump with every letter.
        found.web = search.web(query, found.web?.all.orEmpty().drop(1).filter { it.id.startsWith("web:") && it.name.startsWith(query.trim(), ignoreCase = true) }.map { it.name })
        // Not for every letter of someone who types fast.
        delay(140)
        launch { found.shortcuts = search.shortcuts(query, apps) }
        launch { found.people = search.people(query) }
        launch { found.files = search.files(query) }
        launch {
            val more = search.suggestions(query)
            if (more.isNotEmpty()) found.web = search.web(query, more)
        }
    }
    return found
}

/** The answer, above everything else. Touch it to copy it. */
fun LazyGridScope.answer(found: Found, onCopy: (String) -> Unit) {
    val answer = found.answer ?: return
    item("answer", { GridItemSpan(maxLineSpan) }) {
        val scheme = MaterialTheme.colorScheme
        val press = remember { MutableInteractionSource() }
        Row(
            Modifier.animateItem().fillMaxWidth().padding(vertical = 4.dp).pressSquish(press, 0.98f).clip(RoundedCornerShape(28.dp)).background(scheme.primaryContainer)
                .clickable(press, LocalIndication.current, role = Role.Button, onClickLabel = "Copy") { onCopy(answer.text) }.padding(horizontal = 24.dp, vertical = 16.dp),
            Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(answer.asked, color = scheme.onPrimaryContainer.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(answer.text, color = scheme.onPrimaryContainer, style = MaterialTheme.typography.headlineMediumEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(painterResource(R.drawable.ic_copy), null, Modifier.size(24.dp), scheme.onPrimaryContainer)
        }
    }
}

fun LazyGridScope.finds(found: Found) {
    for (group in found.groups) {
        item("group:${group.kind}", { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.animateItem().fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(3.dp)) {
                Text(group.kind.label, Modifier.padding(start = 8.dp, bottom = 3.dp), MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmallEmphasized)
                for ((i, find) in group.all.withIndex()) FindRow(find, i, group.all.size)
            }
        }
    }
    item("what", { GridItemSpan(maxLineSpan) }) {
        val context = LocalContext.current
        Box(Modifier.animateItem().fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButton({ context.startActivity(Intent(context, SettingsActivity::class.java).putExtra(SettingsActivity.Open, Part.Search.name)) }) { Text("Choose what's searched") }
        }
    }
}

@Composable
private fun FindRow(find: Find, i: Int, n: Int) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().pressSquish(press, 0.98f).clip(groupShape(i, n)).background(scheme.surfaceContainerHighest.copy(alpha = 0.7f))
            .clickable(press, LocalIndication.current, role = Role.Button) { find.go(context) }.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { if (find.image?.icon != null) IconImage(find.image, size = 32.dp) else SmallIcon(find.icon) }
        Column(Modifier.weight(1f)) {
            Text(find.name, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (find.about != null) Text(find.about, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        find.also?.let { also -> FilledTonalIconButton({ also.go(context) }, IconButtonDefaults.shapes()) { Icon(painterResource(also.icon), also.name) } }
    }
}
