package com.dndapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.dndapp.core.Spell
import com.dndapp.core.DiceExpression
import com.dndapp.core.Compendium
import com.dndapp.core.castSpell
import com.dndapp.core.expendPactSlot
import com.dndapp.core.expendSlot
import com.dndapp.core.highestSlotLevel
import com.dndapp.core.isPactCaster
import com.dndapp.core.hasPactMagic
import com.dndapp.core.maxSpellSlots
import com.dndapp.core.pactSlotsLevel
import com.dndapp.core.pactSlotsMax
import com.dndapp.core.pactSlotsRemaining
import com.dndapp.core.restorePactSlot
import com.dndapp.core.restoreSlot
import com.dndapp.core.slotsRemaining

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpellsTab(
    c: Character,
    compendium: Compendium,
    onUpdate: ((Character) -> Character) -> Unit,
    showMessage: (String) -> Unit,
) {
    var browsing by remember { mutableStateOf(false) }
    var preparedOnly by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Spell?>(null) }
    var adding by remember { mutableStateOf(false) }
    var casting by remember { mutableStateOf<Spell?>(null) }
    var rolling by remember { mutableStateOf<Spell?>(null) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }

    fun doCast(spell: Spell, slotLevel: Int, ritual: Boolean = false, pact: Boolean = c.isPactCaster) {
        val after = c.castSpell(spell, slotLevel, ritual, pact)
        if (after == null) {
            showMessage("No spell slot left for ${spell.name}.")
            return
        }
        onUpdate { it.castSpell(spell, slotLevel, ritual, pact) ?: it }
        val how = when {
            spell.level == 0 -> ""
            ritual -> " as a ritual"
            pact -> " with a Pact slot"
            else -> " with a ${ordinal(slotLevel)}-level slot"
        }
        val conc = if (spell.concentration && c.concentratingOn != null && c.concentratingOn != spell.name) {
            " Concentration on ${c.concentratingOn} ends."
        } else ""
        showMessage("Cast ${spell.name}$how.$conc")
    }

    fun onCastClicked(spell: Spell) {
        // Multiclassed Warlocks pick between a Pact slot and a regular one.
        val needsChoice = spell.level > 0 &&
            (spell.ritual || (c.hasPactMagic && !c.isPactCaster) || (!c.isPactCaster && c.highestSlotLevel > spell.level))
        if (needsChoice) casting = spell else doCast(spell, if (c.isPactCaster) c.pactSlotsLevel else spell.level)
    }

    val visible = c.spells
        .filter { !preparedOnly || it.prepared || it.level == 0 }
        .sortedWith(compareBy({ it.level }, { it.name.lowercase() }))
        .groupBy { it.level }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { SlotsCard(c, onUpdate) }

            c.concentratingOn?.let { name ->
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Concentrating on $name", modifier = Modifier.weight(1f))
                            TextButton(onClick = { onUpdate { it.copy(concentratingOn = null) } }) { Text("End") }
                        }
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Spells", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    FilterChip(selected = preparedOnly, onClick = { preparedOnly = !preparedOnly }, label = { Text("Prepared only") })
                }
            }

            if (c.spells.isEmpty()) {
                item {
                    Text(
                        "No spells yet. Tap \"Browse spells\" to pick from the spell list, or \"Custom\" to type one in.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            visible.forEach { (level, spells) ->
                item(key = "header$level") {
                    Text(
                        if (level == 0) "Cantrips" else "${ordinal(level)} level",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(spells, key = { it.id }) { spell ->
                    SpellRow(
                        spell = spell,
                        expanded = expanded == spell.id,
                        onToggleExpand = { expanded = if (expanded == spell.id) null else spell.id },
                        onTogglePrepared = { checked ->
                            onUpdate { ch -> ch.copy(spells = ch.spells.map { if (it.id == spell.id) it.copy(prepared = checked) else it }) }
                        },
                        onCast = { onCastClicked(spell) },
                        onRoll = { rolling = spell },
                        onEdit = { editing = spell },
                    )
                }
            }
        }

        Row(
            Modifier.align(Alignment.BottomEnd).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(onClick = { adding = true }) { Text("Custom") }
            ExtendedFloatingActionButton(
                onClick = { browsing = true },
                icon = { Icon(Icons.Filled.Search, contentDescription = null) },
                text = { Text("Browse spells") },
            )
        }
    }

    if (browsing) {
        SpellBrowser(
            compendium = compendium,
            classNames = c.classes.map { it.name },
            known = c.spells.map { it.name.lowercase() }.toSet(),
            onAdd = { entry, fromClass ->
                onUpdate { ch ->
                    if (ch.spells.any { it.name.equals(entry.name, ignoreCase = true) }) ch
                    else ch.copy(spells = ch.spells + entry.toSpell().copy(sourceClass = fromClass ?: ""))
                }
                showMessage("Added ${entry.name}.")
            },
            onDismiss = { browsing = false },
        )
    }

    if (adding || editing != null) {
        SpellDialog(
            initial = editing,
            onSave = { spell ->
                onUpdate { ch ->
                    if (ch.spells.any { it.id == spell.id }) ch.copy(spells = ch.spells.map { if (it.id == spell.id) spell else it })
                    else ch.copy(spells = ch.spells + spell)
                }
                adding = false
                editing = null
            },
            onDelete = editing?.let { e ->
                {
                    onUpdate { ch -> ch.copy(spells = ch.spells.filterNot { it.id == e.id }) }
                    editing = null
                }
            },
            onDismiss = { adding = false; editing = null },
        )
    }

    rolling?.let { spell -> SpellRollDialog(c, spell, onDismiss = { rolling = null }) }

    casting?.let { spell ->
        AlertDialog(
            onDismissRequest = { casting = null },
            title = { Text("Cast ${spell.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (c.hasPactMagic && spell.level <= c.pactSlotsLevel) {
                        OutlinedButton(
                            onClick = { doCast(spell, c.pactSlotsLevel, pact = true); casting = null },
                            enabled = c.pactSlotsRemaining > 0,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Pact slot (${ordinal(c.pactSlotsLevel)} level, ${c.pactSlotsRemaining} left)") }
                    }
                    if (!c.isPactCaster) {
                        (spell.level..9).filter { c.maxSpellSlots[it - 1] > 0 }.forEach { lvl ->
                            OutlinedButton(
                                onClick = { doCast(spell, lvl, pact = false); casting = null },
                                enabled = c.slotsRemaining(lvl) > 0,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("${ordinal(lvl)}-level slot (${c.slotsRemaining(lvl)} left)") }
                        }
                    }
                    if (spell.ritual) {
                        FilledTonalButton(
                            onClick = { doCast(spell, spell.level, ritual = true); casting = null },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("As a ritual (+10 minutes, no slot)") }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { casting = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SlotsCard(c: Character, onUpdate: ((Character) -> Character) -> Unit) {
    val levels = (1..9).filter { c.maxSpellSlots[it - 1] > 0 }
    if (levels.isEmpty() && !c.hasPactMagic) {
        Text(
            "No spell slots. You can still list spells from feats or species traits below.",
            style = MaterialTheme.typography.bodyMedium,
        )
        return
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Spell slots", style = MaterialTheme.typography.titleMedium)
            Text("Filled = available. Tap to use or restore one.", style = MaterialTheme.typography.bodySmall)
            if (c.hasPactMagic) {
                SlotRow(
                    label = "Pact (${ordinal(c.pactSlotsLevel)})",
                    max = c.pactSlotsMax,
                    remaining = c.pactSlotsRemaining,
                    onUse = { onUpdate { it.expendPactSlot() ?: it } },
                    onRestore = { onUpdate { it.restorePactSlot() } },
                )
            }
            levels.forEach { lvl ->
                SlotRow(
                    label = ordinal(lvl),
                    max = c.maxSpellSlots[lvl - 1],
                    remaining = c.slotsRemaining(lvl),
                    onUse = { onUpdate { it.expendSlot(lvl) ?: it } },
                    onRestore = { onUpdate { it.restoreSlot(lvl) } },
                )
            }
        }
    }
}

@Composable
private fun SlotRow(label: String, max: Int, remaining: Int, onUse: () -> Unit, onRestore: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.width(96.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(max) { i ->
                val available = i < remaining
                val shape = CircleShape
                Box(
                    Modifier
                        .size(28.dp)
                        .then(
                            if (available) Modifier.background(MaterialTheme.colorScheme.primary, shape)
                            else Modifier.border(2.dp, MaterialTheme.colorScheme.outline, shape)
                        )
                        .clickable { if (available) onUse() else onRestore() },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpellRow(
    spell: Spell,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onTogglePrepared: (Boolean) -> Unit,
    onCast: () -> Unit,
    onRoll: () -> Unit,
    onEdit: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onToggleExpand)) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (spell.level > 0) {
                    Checkbox(checked = spell.prepared, onCheckedChange = onTogglePrepared)
                }
                Column(Modifier.weight(1f).padding(start = if (spell.level > 0) 0.dp else 8.dp)) {
                    Text(spell.name, style = MaterialTheme.typography.titleMedium)
                    val tags = listOfNotNull(
                        spell.castingTime.takeIf { it.isNotBlank() },
                        spell.range.takeIf { it.isNotBlank() },
                        "Concentration".takeIf { spell.concentration },
                        "Ritual".takeIf { spell.ritual },
                    )
                    if (tags.isNotEmpty()) Text(tags.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                }
                FilledTonalButton(onClick = onCast) { Text("Cast") }
            }
            if (expanded) {
                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val details = listOfNotNull(
                        spell.school.takeIf { it.isNotBlank() },
                        spell.components.takeIf { it.isNotBlank() }?.let { "Components: $it" },
                        spell.duration.takeIf { it.isNotBlank() }?.let { "Duration: $it" },
                    )
                    details.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                    if (spell.description.isNotBlank()) Text(spell.description.replace("**", ""), style = MaterialTheme.typography.bodyMedium)
                    if (spell.higherLevels.isNotBlank()) {
                        Text(
                            (if (spell.level == 0) "Cantrip Upgrade. " else "Using a Higher-Level Spell Slot. ") + spell.higherLevels,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Row {
                        TextButton(onClick = onRoll) { Text("Roll dice") }
                        TextButton(onClick = onEdit) { Text("Edit or delete") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpellDialog(
    initial: Spell?,
    onSave: (Spell) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var level by remember { mutableStateOf(initial?.level ?: 1) }
    var school by remember { mutableStateOf(initial?.school ?: "") }
    var castingTime by remember { mutableStateOf(initial?.castingTime ?: "Action") }
    var range by remember { mutableStateOf(initial?.range ?: "") }
    var components by remember { mutableStateOf(initial?.components ?: "") }
    var duration by remember { mutableStateOf(initial?.duration ?: "") }
    var concentration by remember { mutableStateOf(initial?.concentration ?: false) }
    var ritual by remember { mutableStateOf(initial?.ritual ?: false) }
    var prepared by remember { mutableStateOf(initial?.prepared ?: true) }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    var dice by remember { mutableStateOf(initial?.dice ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add spell" else "Edit spell") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Level", modifier = Modifier.weight(1f))
                    Stepper(value = level, onChange = { level = it }, range = 0..9, display = { if (it == 0) "Cantrip" else it.toString() })
                }
                OutlinedTextField(value = school, onValueChange = { school = it }, label = { Text("School") }, singleLine = true)
                OutlinedTextField(value = castingTime, onValueChange = { castingTime = it }, label = { Text("Casting time") }, singleLine = true)
                OutlinedTextField(value = range, onValueChange = { range = it }, label = { Text("Range") }, singleLine = true)
                OutlinedTextField(value = components, onValueChange = { components = it }, label = { Text("Components (V, S, M)") }, singleLine = true)
                OutlinedTextField(value = duration, onValueChange = { duration = it }, label = { Text("Duration") }, singleLine = true)
                FlowRow {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = concentration, onCheckedChange = { concentration = it }); Text("Concentration")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = ritual, onCheckedChange = { ritual = it }); Text("Ritual")
                    }
                    if (level > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = prepared, onCheckedChange = { prepared = it }); Text("Prepared")
                        }
                    }
                }
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, minLines = 3)
                OutlinedTextField(
                    value = dice, onValueChange = { dice = it }, singleLine = true,
                    label = { Text("Dice to roll (optional, e.g. 8d6)") },
                    supportingText = { Text("Leave empty to read the dice from the description.") },
                    isError = dice.isNotBlank() && DiceExpression.parse(dice) == null,
                )
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete spell", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    val base = initial ?: Spell(name = name.trim())
                    onSave(
                        base.copy(
                            name = name.trim(), level = level, school = school.trim(), castingTime = castingTime.trim(),
                            range = range.trim(), components = components.trim(), duration = duration.trim(),
                            concentration = concentration, ritual = ritual, prepared = prepared || level == 0,
                            description = description.trim(), dice = dice.trim(),
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
