@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.better

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/** Nothing of an app's gets on the homescreen, and none of its code runs for that, before the user says yes here. */
@Composable
fun ConfirmBetter(question: Betters.Question, onAnswer: (Boolean) -> Unit, onNever: () -> Unit) {
    val kind = question.kind
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { onAnswer(false) },
        icon = { BetterIcon(kind, 56.dp) },
        title = { Text(if (question.fromApp) "${kind.appLabel} wants to add a widget" else "Allow ${kind.appLabel}?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (kind.label != kind.appLabel) Text(kind.label, style = MaterialTheme.typography.titleMediumEmphasized, color = scheme.onSurface)
                if (kind.about.isNotBlank()) Text(kind.about)
                Text(if (kind.service != null) "Hearth connects to it while you're on the homescreen, for what's playing." else "It decides what's in the widget, and runs while you're on the homescreen. It learns the widget's size, and nothing else from Hearth.")
                Text(kind.app, style = MaterialTheme.typography.labelMedium)
            }
        },
        confirmButton = { Button({ onAnswer(true) }) { Text("Add") } },
        dismissButton = {
            if (question.fromApp) TextButton(onNever) { Text("Never") }
            TextButton({ onAnswer(false) }) { Text("Not now") }
        },
    )
}
