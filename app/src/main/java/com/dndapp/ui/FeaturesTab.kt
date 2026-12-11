package com.dndapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dndapp.core.Character
import com.dndapp.core.Compendium

/** Class and subclass features, species traits, background and feats, looked up in the loaded packs. */
@Composable
fun FeaturesTab(
    c: Character,
    compendium: Compendium,
    onUpdate: ((Character) -> Character) -> Unit,
) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var addingFeat by remember { mutableStateOf(false) }

    val species = compendium.speciesNamed(c.species)
    val background = compendium.backgroundNamed(c.background)

    fun toggle(key: String) { expanded = if (expanded == key) null else key }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Class features", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                FilterChip(selected = showAll, onClick = { showAll = !showAll }, label = { Text("All levels") })
            }
        }
        // Multiclassed characters get one section per class; features follow the class level.
        c.classes.forEach { cl ->
            val subclass = compendium.subclassFor(cl.name, cl.subclass)
            val all = compendium.featuresFor(cl.name, cl.subclass)
            val upcoming = all.filter { it.level > cl.level }
            if (c.classes.size > 1) item(key = "cls|${cl.name}") { SectionHeader(cl.label) }
            if (cl.subclass.isNotBlank() && subclass == null) {
                item(key = "nosub|${cl.name}") {
                    Hint("No features loaded for \"${cl.subclass}\". Pick a subclass on the edit screen, or import a content pack that has it (Settings on the character list).")
                }
            } else if (subclass != null) {
                item(key = "sub|${cl.name}") { Text("${subclass.name}: ${subclass.summary}", style = MaterialTheme.typography.bodySmall) }
            }
            if (all.isEmpty()) {
                item(key = "none|${cl.name}") { Hint("No class features loaded for ${cl.name}.") }
            }
            val shown = if (showAll) all else all.filter { it.level <= cl.level }
            items(shown, key = { "f|${cl.name}|${it.subclass}|${it.level}|${it.name}" }) { f ->
                val key = "f|${cl.name}|${f.subclass}|${f.level}|${f.name}"
                EntryCard(
                    title = f.name,
                    subtitle = "${cl.name} ${f.level}" + (f.subclass?.let { " · $it" } ?: "") + (if (f.level > cl.level) " · not yet" else ""),
                    body = f.description,
                    expanded = expanded == key,
                    dimmed = f.level > cl.level,
                    onClick = { toggle(key) },
                )
            }
            if (!showAll && upcoming.isNotEmpty()) {
                val next = upcoming.first().level
                item(key = "next|${cl.name}") {
                    Text(
                        "At ${cl.name} level $next: " + upcoming.filter { it.level == next }.joinToString { it.name },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        if (c.species.isNotBlank()) {
            item { SectionHeader("${c.species} traits") }
            if (species == null) {
                item { Hint("\"${c.species}\" isn't in the loaded content.") }
            } else {
                items(species.traits, key = { "s|${it.name}" }) { t ->
                    EntryCard(t.name, null, t.description, expanded == "s|${t.name}", onClick = { toggle("s|${t.name}") })
                }
                if (species.options.isNotEmpty()) {
                    item { Text("Options (depending on your lineage or ancestry)", style = MaterialTheme.typography.bodySmall) }
                    items(species.options, key = { "so|${it.name}" }) { t ->
                        EntryCard(t.name, null, t.description, expanded == "so|${t.name}", dimmed = true, onClick = { toggle("so|${t.name}") })
                    }
                }
            }
        }

        if (c.background.isNotBlank()) {
            item { SectionHeader("Background: ${c.background}") }
            item {
                if (background == null) {
                    Hint("\"${c.background}\" isn't in the loaded content.")
                } else {
                    val lines = listOfNotNull(
                        background.abilityScores.takeIf { it.isNotEmpty() }?.let { "Ability scores: ${it.joinToString()}" },
                        background.feat.takeIf { it.isNotBlank() }?.let { "Feat: $it" },
                        background.skills.takeIf { it.isNotEmpty() }?.let { "Skills: ${it.joinToString()}" },
                        background.tools.takeIf { it.isNotEmpty() }?.let { "Tools: ${it.joinToString()}" },
                        background.equipment.takeIf { it.isNotBlank() }?.let { "Equipment: $it" },
                        background.description.takeIf { it.isNotBlank() },
                    )
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionHeader("Feats", Modifier.weight(1f))
                TextButton(onClick = { addingFeat = true }) { Text("Add feat") }
            }
        }
        if (c.feats.isEmpty()) {
            item { Hint("No feats yet. Your background's Origin feat goes here too.") }
        }
        // Repeatable feats (Ability Score Improvement) can appear more than once, so key by position.
        itemsIndexed(c.feats, key = { i, name -> "feat|$i|$name" }) { i, name ->
            val feat = compendium.featNamed(name)
            val key = "feat|$i|$name"
            EntryCard(
                title = name,
                subtitle = feat?.let { listOf(it.category + " feat", it.prerequisite).filter { s -> s.isNotBlank() }.joinToString(" · ") },
                body = feat?.description ?: "Not in the loaded content.",
                expanded = expanded == key,
                onClick = { toggle(key) },
                action = "Remove" to {
                    onUpdate { ch -> ch.copy(feats = ch.feats.filterIndexed { j, n -> !(j == i && n == name) }) }
                    expanded = null
                },
            )
        }
    }

    if (addingFeat) {
        FeatPicker(
            compendium = compendium,
            taken = c.feats.toSet(),
            onPick = { name -> onUpdate { ch -> ch.copy(feats = ch.feats + name) }; addingFeat = false },
            onDismiss = { addingFeat = false },
        )
    }
}

@Composable
private fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(top = 12.dp),
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun EntryCard(
    title: String,
    subtitle: String?,
    body: String,
    expanded: Boolean,
    dimmed: Boolean = false,
    onClick: () -> Unit,
    action: Pair<String, () -> Unit>? = null,
) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall)
            if (expanded) {
                Text(body.replace("**", ""), style = MaterialTheme.typography.bodyMedium)
                action?.let { (label, run) -> TextButton(onClick = run) { Text(label) } }
            }
        }
    }
}

@Composable
internal fun FeatPicker(
    compendium: Compendium,
    taken: Set<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val feats = compendium.feats.filter {
        (it.repeatable || it.name !in taken) && it.name.contains(query.trim(), ignoreCase = true)
    }.sortedWith(compareBy({ it.category }, { it.name }))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add feat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search") }, singleLine = true)
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    items(feats, key = { it.name }) { f ->
                        Column(Modifier.fillMaxWidth().clickable { onPick(f.name) }.padding(vertical = 8.dp)) {
                            Text(f.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                listOf(f.category, f.prerequisite).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
