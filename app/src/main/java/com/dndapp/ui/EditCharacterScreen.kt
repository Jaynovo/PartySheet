package com.dndapp.ui

import com.dndapp.core.Compendium
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dndapp.core.Ability
import com.dndapp.core.AbilityScores
import com.dndapp.core.Character
import com.dndapp.core.CharacterClass
import com.dndapp.core.Skill
import com.dndapp.core.Training
import com.dndapp.core.training
import com.dndapp.core.abilityModifier
import com.dndapp.core.calculatedMaxHp
import com.dndapp.core.formatModifier
import com.dndapp.core.maxHp
import com.dndapp.core.newCharacter
import com.dndapp.core.normalized

/** Create a new character ([initial] == null) or edit an existing one. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditCharacterScreen(
    initial: Character?,
    compendium: Compendium,
    onSave: (Character) -> Unit,
    onCancel: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var cls by remember { mutableStateOf(initial?.characterClass ?: CharacterClass.FIGHTER) }
    var subclass by remember { mutableStateOf(initial?.subclass ?: "") }
    var level by remember { mutableStateOf(initial?.level ?: 1) }
    var species by remember { mutableStateOf(initial?.species ?: "") }
    var background by remember { mutableStateOf(initial?.background ?: "") }
    var abilities by remember { mutableStateOf(initial?.abilities ?: AbilityScores()) }
    var ac by remember { mutableStateOf(initial?.armorClass?.toString() ?: "") }
    var autoAc by remember { mutableStateOf(initial?.autoArmorClass ?: true) }
    var extraTraining by remember { mutableStateOf(initial?.extraTraining ?: emptySet()) }
    var speed by remember { mutableStateOf((initial?.speed ?: 30).toString()) }
    var customHp by remember { mutableStateOf(initial?.maxHpOverride != null) }
    var customHpText by remember { mutableStateOf(initial?.maxHpOverride?.toString() ?: "") }
    var proficient by remember { mutableStateOf(initial?.skillProficiencies ?: emptySet()) }
    var expertise by remember { mutableStateOf(initial?.expertise ?: emptySet()) }

    val calcHp = calculatedMaxHp(cls, level, abilities.con)
    val canSave = name.isNotBlank()

    fun save() {
        val override = if (customHp) customHpText.toIntOrNull()?.coerceAtLeast(1) else null
        val defaultAc = 10 + abilityModifier(abilities.dex)
        val base = initial ?: newCharacter(name.trim(), cls, level, abilities)
        val updated = base.copy(
            name = name.trim(),
            characterClass = cls,
            subclass = subclass.trim(),
            level = level,
            species = species.trim(),
            background = background.trim(),
            abilities = abilities,
            armorClass = ac.toIntOrNull() ?: defaultAc,
            autoArmorClass = autoAc,
            extraTraining = extraTraining - cls.training,
            speed = speed.toIntOrNull() ?: 30,
            maxHpOverride = override,
            skillProficiencies = proficient,
            expertise = expertise,
        )
        val result = if (initial == null) {
            updated.copy(currentHp = updated.maxHp)
        } else {
            // Level-ups and CON changes move current HP by the same amount as max HP.
            val delta = updated.maxHp - initial.maxHp
            updated.copy(currentHp = (initial.currentHp + delta).coerceIn(0, updated.maxHp))
        }
        onSave(result.normalized())
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (initial == null) "New character" else "Edit ${initial.name}") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cancel")
                    }
                },
                actions = {
                    TextButton(onClick = ::save, enabled = canSave) {
                        Icon(Icons.Filled.Check, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Save")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )

            ClassPicker(cls, onPick = { cls = it })

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Level", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Stepper(value = level, onChange = { level = it }, range = 1..20)
            }

            OutlinedTextField(
                value = subclass, onValueChange = { subclass = it },
                label = { Text("Subclass (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Suggestions(compendium.subclassesOf(cls).map { it.name }, subclass) { subclass = it }
            OutlinedTextField(
                value = species, onValueChange = { species = it },
                label = { Text("Species") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Suggestions(compendium.species.map { it.name }, species) { species = it }
            OutlinedTextField(
                value = background, onValueChange = { background = it },
                label = { Text("Background") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Suggestions(compendium.backgrounds.map { it.name }, background) { background = it }

            SectionTitle("Ability scores")
            Text(
                "Enter final scores, including the increases from your background.",
                style = MaterialTheme.typography.bodySmall,
            )
            Ability.entries.forEach { a ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.fullName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Modifier ${formatModifier(abilityModifier(abilities[a]))}" +
                                if (a in cls.savingThrows) " · save proficiency" else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Stepper(value = abilities[a], onChange = { abilities = abilities.with(a, it) }, range = 1..30)
                }
            }

            SectionTitle("Combat")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = autoAc, onCheckedChange = { autoAc = it })
                Text("Work out AC from the armor, shield and items equipped on the Items tab")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!autoAc) {
                    NumberField(
                        value = ac, onValueChange = { ac = it },
                        label = "Armor Class", modifier = Modifier.weight(1f),
                    )
                }
                NumberField(
                    value = speed, onValueChange = { speed = it },
                    label = "Speed (ft)", modifier = Modifier.weight(1f),
                )
            }
            if (!autoAc && ac.isEmpty()) {
                Text(
                    "Leave AC empty to use 10 + DEX (${10 + abilityModifier(abilities.dex)}).",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Text("Weapon and armor training", style = MaterialTheme.typography.titleMedium)
            Text(
                "Your class gives the ticked ones. Tap others you get from your species, a feat or your subclass.",
                style = MaterialTheme.typography.bodySmall,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Training.entries.forEach { t ->
                    val fromClass = t in cls.training
                    FilterChip(
                        selected = fromClass || t in extraTraining,
                        enabled = !fromClass,
                        onClick = { extraTraining = if (t in extraTraining) extraTraining - t else extraTraining + t },
                        label = { Text(t.displayName) },
                    )
                }
            }

            Text(
                "Max HP: $calcHp (d${cls.hitDie} hit die, fixed values per level)",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = customHp, onCheckedChange = { customHp = it })
                Text("Use a custom max HP (rolled HP, Tough feat, etc.)")
            }
            if (customHp) {
                NumberField(
                    value = customHpText, onValueChange = { customHpText = it },
                    label = "Custom max HP", modifier = Modifier.fillMaxWidth(),
                )
            }

            SectionTitle("Skills")
            Text("Tap once for proficiency, twice for expertise, three times to clear.", style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Skill.entries.forEach { s ->
                    val state = when (s) {
                        in expertise -> 2
                        in proficient -> 1
                        else -> 0
                    }
                    FilterChip(
                        selected = state > 0,
                        onClick = {
                            when (state) {
                                0 -> proficient = proficient + s
                                1 -> expertise = expertise + s
                                else -> {
                                    proficient = proficient - s
                                    expertise = expertise - s
                                }
                            }
                        },
                        label = { Text(if (state == 2) "${s.displayName} ★" else s.displayName) },
                    )
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** Tappable names from the loaded rules content. Typing something else still works. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Suggestions(options: List<String>, current: String, onPick: (String) -> Unit) {
    if (options.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val selected = option.equals(current.trim(), ignoreCase = true)
            FilterChip(
                selected = selected,
                onClick = { onPick(if (selected) "" else option) },
                label = { Text(option) },
            )
        }
    }
}

@Composable
private fun ClassPicker(selected: CharacterClass, onPick: (CharacterClass) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Class: ${selected.displayName} (d${selected.hitDie})", modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            CharacterClass.entries.forEach { c ->
                DropdownMenuItem(
                    text = { Text(c.displayName) },
                    onClick = { onPick(c); open = false },
                )
            }
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Column {
        Spacer(Modifier.height(8.dp))
        Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        HorizontalDivider(Modifier.padding(top = 4.dp))
    }
}
