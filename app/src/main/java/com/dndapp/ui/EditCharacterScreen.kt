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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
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
import com.dndapp.core.BuiltInClasses
import com.dndapp.core.ClassEntry
import com.dndapp.core.ClassLevel
import com.dndapp.core.Skill
import com.dndapp.core.skillFromName
import com.dndapp.core.Training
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
    var rows by remember {
        mutableStateOf(initial?.classes?.map { ClassRow(it.name, it.level, it.subclass) } ?: listOf(ClassRow("Fighter", 1, "")))
    }
    var hpPerLevel by remember { mutableStateOf((initial?.hpPerLevelBonus ?: 0).takeIf { it != 0 }?.toString() ?: "") }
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

    // The rows as the rules see them. A class from a pack that's no longer loaded keeps its saved numbers.
    val classLevels = rows.mapIndexed { i, r ->
        compendium.classLevelFor(r.name, r.level, r.subclass.trim(), first = i == 0)
            ?: initial?.classNamed(r.name)?.copy(level = r.level, subclass = r.subclass.trim())
            ?: ClassLevel(name = r.name, level = r.level, subclass = r.subclass.trim())
    }
    val classTraining = classLevels.flatMap { it.training }.toSet()
    val saves = classLevels.flatMap { it.savingThrows }.toSet()
    val totalLevel = rows.sumOf { it.level }
    val perLevelBonus = hpPerLevel.toIntOrNull() ?: 0
    val calcHp = calculatedMaxHp(classLevels, abilities.con) + (initial?.hpRollAdjustment ?: 0) + perLevelBonus * totalLevel
    val canSave = name.isNotBlank() && totalLevel <= 20

    fun save() {
        val override = if (customHp) customHpText.toIntOrNull()?.coerceAtLeast(1) else null
        val defaultAc = 10 + abilityModifier(abilities.dex)
        val base = initial ?: newCharacter(name.trim(), BuiltInClasses.FIGHTER, 1, abilities)
        val updated = base.copy(
            name = name.trim(),
            classes = classLevels,
            hpPerLevelBonus = perLevelBonus,
            species = species.trim(),
            background = background.trim(),
            abilities = abilities,
            armorClass = ac.toIntOrNull() ?: defaultAc,
            autoArmorClass = autoAc,
            extraTraining = extraTraining - classTraining,
            speed = speed.toIntOrNull() ?: 30,
            maxHpOverride = override,
            skillProficiencies = proficient,
            feats = compendium.backgroundNamed(background.trim())?.feat?.takeIf { it.isNotBlank() && background.trim() != initial?.background }
                ?.let { f -> if (base.feats.any { it.equals(f, ignoreCase = true) }) base.feats else base.feats + f } ?: base.feats,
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

            SectionTitle("Class")
            if (initial != null) {
                Text(
                    "To gain a level, use Level up on the sheet: it walks you through HP, features and choices. Change levels here only to fix mistakes.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            rows.forEachIndexed { i, row ->
                ClassRowEditor(
                    row = row,
                    index = i,
                    compendium = compendium,
                    taken = rows.map { it.name }.toSet() - row.name,
                    maxLevel = 20 - (totalLevel - row.level),
                    abilities = abilities,
                    onChange = { new -> rows = rows.toMutableList().also { it[i] = new } },
                    onRemove = if (i > 0) ({ rows = rows.filterIndexed { j, _ -> j != i } }) else null,
                )
            }
            if (totalLevel < 20) {
                OutlinedButton(
                    onClick = {
                        val next = compendium.classes.firstOrNull { c -> rows.none { it.name.equals(c.name, true) } }
                        if (next != null) rows = rows + ClassRow(next.name, 1, "")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Add another class (multiclass)") }
            }
            Text("Character level $totalLevel", style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                value = species, onValueChange = { species = it },
                label = { Text("Species") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Suggestions(compendium.species.map { it.name }, species) { picked ->
                species = picked
                // A species sets your base speed.
                compendium.speciesNamed(picked)?.let { speed = it.speed.toString() }
            }
            OutlinedTextField(
                value = background, onValueChange = { background = it },
                label = { Text("Background") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Suggestions(compendium.backgrounds.map { it.name }, background) { picked ->
                background = picked
                // A background gives skill proficiencies (and an Origin feat, added on save).
                compendium.backgroundNamed(picked)?.let { bg -> proficient = proficient + bg.skills.mapNotNull(::skillFromName) }
            }
            compendium.backgroundNamed(background)?.let { bg ->
                val hints = listOfNotNull(
                    bg.abilityScores.takeIf { it.isNotEmpty() }?.let { "Raise ${it.joinToString("/")} (+2/+1 or +1/+1/+1) in your scores below." },
                    bg.feat.takeIf { it.isNotBlank() }?.let { "Origin feat: $it (added to your feats when you save)." },
                )
                hints.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }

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
                                if (a in saves) " · save proficiency" else "",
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
                    val fromClass = t in classTraining
                    FilterChip(
                        selected = fromClass || t in extraTraining,
                        enabled = !fromClass,
                        onClick = { extraTraining = if (t in extraTraining) extraTraining - t else extraTraining + t },
                        label = { Text(t.displayName) },
                    )
                }
            }

            Text(
                "Max HP: $calcHp (" + classLevels.joinToString { "d${it.hitDie}" } + " hit dice, fixed values per level" +
                    (if ((initial?.hpRollAdjustment ?: 0) != 0) ", plus rolled HP" else "") + ")",
                style = MaterialTheme.typography.bodyMedium,
            )
            NumberField(
                value = hpPerLevel, onValueChange = { hpPerLevel = it },
                label = "Extra HP per level (Tough: 2, Dwarven Toughness: 1)", modifier = Modifier.fillMaxWidth(),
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

/** One class the character has levels in, as edited on this screen. */
private data class ClassRow(val name: String, val level: Int, val subclass: String)

@Composable
private fun ClassRowEditor(
    row: ClassRow,
    index: Int,
    compendium: Compendium,
    taken: Set<String>,
    maxLevel: Int,
    abilities: AbilityScores,
    onChange: (ClassRow) -> Unit,
    onRemove: (() -> Unit)?,
) {
    val entry = compendium.classNamed(row.name)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    ClassPicker(
                        selected = row.name,
                        hitDie = entry?.hitDie,
                        options = compendium.classes.filter { it.name !in taken },
                        onPick = { onChange(row.copy(name = it.name, subclass = "")) },
                    )
                }
                if (onRemove != null) {
                    IconButton(onClick = onRemove) { Icon(Icons.Filled.Delete, contentDescription = "Remove ${row.name}") }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (index == 0) "Level (starting class)" else "Level", modifier = Modifier.weight(1f))
                Stepper(value = row.level, onChange = { onChange(row.copy(level = it)) }, range = 1..maxLevel.coerceAtLeast(row.level))
            }
            if (index > 0 && entry != null && !entry.meetsMulticlassRequirement(abilities)) {
                Text(
                    "Multiclassing into ${entry.name} needs ${entry.multiclassRequirementText}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            OutlinedTextField(
                value = row.subclass, onValueChange = { onChange(row.copy(subclass = it)) },
                label = { Text("Subclass (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Suggestions(compendium.subclassesOf(row.name).map { it.name }, row.subclass) { onChange(row.copy(subclass = it)) }
        }
    }
}

@Composable
private fun ClassPicker(selected: String, hitDie: Int?, options: List<ClassEntry>, onPick: (ClassEntry) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Class: $selected" + (hitDie?.let { " (d$it)" } ?: ""), modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { c ->
                DropdownMenuItem(
                    text = { Text(if (BuiltInClasses.named(c.name) == null) "${c.name} (custom)" else c.name) },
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
