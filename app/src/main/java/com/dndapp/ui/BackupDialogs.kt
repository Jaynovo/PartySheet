package com.dndapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dndapp.core.ConflictChoice
import com.dndapp.data.CharacterViewModel
import java.text.DateFormat
import java.util.Date

/** Asks the player to confirm a restore, and what to do with characters already on the phone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RestoreDialog(
    pending: CharacterViewModel.PendingRestore,
    onRestore: (ConflictChoice) -> Unit,
    onCancel: () -> Unit,
) {
    var choice by remember { mutableStateOf(ConflictChoice.KEEP_BOTH) }
    val backup = pending.backup
    val conflicts = pending.incoming.filter { it.isConflict && it.existing != it.character }
    val same = pending.incoming.count { it.isConflict && it.existing == it.character }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Restore backup?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val made = if (backup.createdAt > 0) {
                    " made " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(backup.createdAt))
                } else ""
                Text(
                    "This backup$made has ${count(backup.characters.size, "character")}" +
                        if (pending.newPacks > 0) " and ${count(pending.newPacks, "content pack")} you don't have yet." else ".",
                )
                if (backup.characters.isNotEmpty()) {
                    Text(backup.characters.joinToString(", ") { it.name }, style = MaterialTheme.typography.bodySmall)
                }
                if (same > 0) {
                    Text(
                        "${count(same, "character")} already on this phone exactly as in the backup will be left alone.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (conflicts.isNotEmpty()) {
                    Text(
                        "Already on this phone, but different: " + conflicts.joinToString(", ") { it.character.name },
                        style = MaterialTheme.typography.titleSmall,
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        ConflictChoice.entries.forEachIndexed { i, c ->
                            SegmentedButton(
                                selected = choice == c,
                                onClick = { choice = c },
                                shape = SegmentedButtonDefaults.itemShape(index = i, count = ConflictChoice.entries.size),
                            ) { Text(c.label) }
                        }
                    }
                    Text(
                        when (choice) {
                            ConflictChoice.KEEP_BOTH -> "The backup's version is added as a copy named \"(restored)\". Nothing is lost."
                            ConflictChoice.REPLACE -> "The phone's version is overwritten by the backup's version."
                            ConflictChoice.SKIP -> "The phone's version stays; the backup's version is ignored."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onRestore(choice) }) { Text("Restore") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

/** Shows the outcome of a restore. */
@Composable
fun RestoreResultDialog(message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Backup restored") },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}

private fun count(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
