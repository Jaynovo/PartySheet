package com.dndapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dndapp.core.CharacterClass
import com.dndapp.core.Compendium
import com.dndapp.core.SpellEntry

/** Full-screen list of every loaded spell, filtered by class, level and search text. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpellBrowser(
    compendium: Compendium,
    characterClass: CharacterClass,
    known: Set<String>,
    onAdd: (SpellEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    // Classes without a spell list start on "All" (for feats like Magic Initiate).
    var classOnly by rememberSaveable {
        mutableStateOf(compendium.searchSpells(cls = characterClass).isNotEmpty())
    }
    var level by rememberSaveable { mutableStateOf<Int?>(null) }
    var expanded by remember { mutableStateOf<String?>(null) }
    val results = compendium.searchSpells(query, if (classOnly) characterClass else null, level)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Spells") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                    },
                )
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        label = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = classOnly, onClick = { classOnly = !classOnly },
                            label = { Text("${characterClass.displayName} list") },
                        )
                        FilterChip(selected = level == null, onClick = { level = null }, label = { Text("All levels") })
                        (0..9).forEach { l ->
                            FilterChip(
                                selected = level == l, onClick = { level = if (level == l) null else l },
                                label = { Text(if (l == 0) "Cantrip" else l.toString()) },
                            )
                        }
                    }
                    Text("${results.size} spells", style = MaterialTheme.typography.bodySmall)
                }
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(results, key = { it.name }) { spell ->
                        val have = spell.name.lowercase() in known
                        Card(Modifier.fillMaxWidth().clickable { expanded = if (expanded == spell.name) null else spell.name }) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(spell.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            listOfNotNull(
                                                if (spell.level == 0) "${spell.school} cantrip" else "${ordinal(spell.level)}-level ${spell.school.lowercase()}",
                                                spell.castingTime.takeIf { it.isNotBlank() },
                                                "Concentration".takeIf { spell.concentration },
                                                "Ritual".takeIf { spell.ritual },
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                    FilledTonalButton(onClick = { onAdd(spell) }, enabled = !have) {
                                        Text(if (have) "Added" else "Add")
                                    }
                                }
                                if (expanded == spell.name) {
                                    listOf(
                                        "Range: ${spell.range}", "Components: ${spell.components}",
                                        "Duration: ${spell.duration}", "Classes: ${spell.classes.joinToString()}",
                                    ).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                                    Text(spell.description.replace("**", ""), style = MaterialTheme.typography.bodyMedium)
                                    if (spell.higherLevels.isNotBlank()) {
                                        Text(
                                            (if (spell.level == 0) "Cantrip Upgrade. " else "Using a Higher-Level Spell Slot. ") + spell.higherLevels,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
