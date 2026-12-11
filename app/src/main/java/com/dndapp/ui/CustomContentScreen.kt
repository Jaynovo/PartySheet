package com.dndapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dndapp.core.Ability
import com.dndapp.core.BackgroundEntry
import com.dndapp.core.CasterType
import com.dndapp.core.ClassEntry
import com.dndapp.core.ClassFeatureEntry
import com.dndapp.core.Compendium
import com.dndapp.core.ContentPack
import com.dndapp.core.Skill
import com.dndapp.core.SpeciesEntry
import com.dndapp.core.SubclassEntry
import com.dndapp.core.Trait
import com.dndapp.core.Training
import com.dndapp.core.abilityFromName
import com.dndapp.core.skillFromName
import com.dndapp.core.trainingFromName
import com.dndapp.data.ItemSharing

/** What's being edited in the custom content screen. */
private sealed interface Editing {
    data class Cls(val original: ClassEntry?) : Editing
    data class Sub(val original: SubclassEntry?) : Editing
    data class Spc(val original: SpeciesEntry?) : Editing
    data class Bg(val original: BackgroundEntry?) : Editing
}

/**
 * The player's (or DM's) own classes, subclasses, species and backgrounds,
 * kept in one content pack on the phone. They work like content from any
 * other pack, and can be sent to other players as a file.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomContentScreen(
    compendium: Compendium,
    custom: ContentPack,
    onSave: (ContentPack) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<Editing?>(null) }
    var addMenu by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Custom content") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (custom.entryCount > 0) {
                        IconButton(onClick = { ItemSharing.sharePack(context, custom, "Custom content") }) {
                            Icon(Icons.Filled.Share, contentDescription = "Send as file")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            androidx.compose.foundation.layout.Box {
                ExtendedFloatingActionButton(
                    onClick = { addMenu = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("New") },
                )
                DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                    DropdownMenuItem(text = { Text("Class") }, onClick = { editing = Editing.Cls(null); addMenu = false })
                    DropdownMenuItem(text = { Text("Subclass") }, onClick = { editing = Editing.Sub(null); addMenu = false })
                    DropdownMenuItem(text = { Text("Species") }, onClick = { editing = Editing.Spc(null); addMenu = false })
                    DropdownMenuItem(text = { Text("Background") }, onClick = { editing = Editing.Bg(null); addMenu = false })
                }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    "Homebrew made here works like any rules content: pick it when you create or edit a character. " +
                        "Use the share button to send it to your group as a file they can open with Party Sheet.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (custom.entryCount == 0) {
                item { Text("Nothing yet. Tap New to make a class, subclass, species or background.", style = MaterialTheme.typography.bodyMedium) }
            }
            if (custom.classes.isNotEmpty()) item { Header("Classes") }
            items(custom.classes, key = { "c|${it.name}" }) { c ->
                val features = custom.classFeatures.count { it.className.equals(c.name, true) && it.subclass == null }
                EntryRow(c.name, "d${c.hitDie} · ${c.casterType.displayName} · $features features", onClick = { editing = Editing.Cls(c) }) {
                    toDelete = c.name to {
                        onSave(custom.copy(
                            classes = custom.classes - c,
                            classFeatures = custom.classFeatures.filterNot { it.className.equals(c.name, true) && it.subclass == null },
                        ))
                    }
                }
            }
            if (custom.subclasses.isNotEmpty()) item { Header("Subclasses") }
            items(custom.subclasses, key = { "s|${it.className}|${it.name}" }) { s ->
                EntryRow(s.name, s.className, onClick = { editing = Editing.Sub(s) }) {
                    toDelete = s.name to {
                        onSave(custom.copy(
                            subclasses = custom.subclasses - s,
                            classFeatures = custom.classFeatures.filterNot { it.className.equals(s.className, true) && it.subclass == s.name },
                        ))
                    }
                }
            }
            if (custom.species.isNotEmpty()) item { Header("Species") }
            items(custom.species, key = { "p|${it.name}" }) { s ->
                EntryRow(s.name, "${s.size} · ${s.speed} ft · ${s.traits.size} traits", onClick = { editing = Editing.Spc(s) }) {
                    toDelete = s.name to { onSave(custom.copy(species = custom.species - s)) }
                }
            }
            if (custom.backgrounds.isNotEmpty()) item { Header("Backgrounds") }
            items(custom.backgrounds, key = { "b|${it.name}" }) { b ->
                EntryRow(b.name, listOf(b.skills.joinToString(), b.feat).filter { it.isNotBlank() }.joinToString(" · "), onClick = { editing = Editing.Bg(b) }) {
                    toDelete = b.name to { onSave(custom.copy(backgrounds = custom.backgrounds - b)) }
                }
            }
        }
    }

    when (val e = editing) {
        is Editing.Cls -> ClassEditor(
            original = e.original,
            features = e.original?.let { o -> custom.classFeatures.filter { it.className.equals(o.name, true) && it.subclass == null } } ?: emptyList(),
            onSave = { entry, features ->
                val oldName = e.original?.name
                onSave(custom.copy(
                    classes = custom.classes.filterNot { it.name.equals(oldName ?: entry.name, true) } + entry,
                    classFeatures = custom.classFeatures.filterNot { it.className.equals(oldName ?: entry.name, true) && it.subclass == null } + features,
                ))
                editing = null
            },
            onDismiss = { editing = null },
        )
        is Editing.Sub -> SubclassEditor(
            original = e.original,
            classNames = compendium.classes.map { it.name },
            features = e.original?.let { o -> custom.classFeatures.filter { it.className.equals(o.className, true) && it.subclass == o.name } } ?: emptyList(),
            onSave = { entry, features ->
                val o = e.original
                onSave(custom.copy(
                    subclasses = custom.subclasses.filterNot { it == o } + entry,
                    classFeatures = custom.classFeatures.filterNot { o != null && it.className.equals(o.className, true) && it.subclass == o.name } + features,
                ))
                editing = null
            },
            onDismiss = { editing = null },
        )
        is Editing.Spc -> SpeciesEditor(
            original = e.original,
            onSave = { entry ->
                onSave(custom.copy(species = custom.species.filterNot { it == e.original } + entry))
                editing = null
            },
            onDismiss = { editing = null },
        )
        is Editing.Bg -> BackgroundEditor(
            original = e.original,
            originFeats = compendium.feats.filter { it.category.equals("Origin", true) }.map { it.name },
            onSave = { entry ->
                onSave(custom.copy(backgrounds = custom.backgrounds.filterNot { it == e.original } + entry))
                editing = null
            },
            onDismiss = { editing = null },
        )
        null -> {}
    }

    toDelete?.let { (name, delete) ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete $name?") },
            text = { Text("Characters that use it keep their saved numbers, but its features and traits won't show any more.") },
            confirmButton = { TextButton(onClick = { delete(); toDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Header(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun EntryRow(title: String, subtitle: String, onClick: () -> Unit, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete $title") }
        }
    }
}

// ---------------------------------------------------------------------------
// Editors
// ---------------------------------------------------------------------------

/** Full-screen editor frame with Save and Close. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorFrame(
    title: String,
    canSave: Boolean,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") } },
                    actions = {
                        TextButton(onClick = onSave, enabled = canSave) {
                            Icon(Icons.Filled.Check, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Save")
                        }
                    },
                )
            },
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                content()
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, singleLine: Boolean = true) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        singleLine = singleLine, minLines = if (singleLine) 1 else 3, modifier = Modifier.fillMaxWidth(),
    )
}

/** Chips for picking several of [options]. [max] limits how many. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> MultiChips(options: List<T>, selected: Set<T>, label: (T) -> String, max: Int = Int.MAX_VALUE, onChange: (Set<T>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            val on = o in selected
            FilterChip(
                selected = on,
                enabled = on || selected.size < max,
                onClick = { onChange(if (on) selected - o else selected + o) },
                label = { Text(label(o)) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> OneChip(options: List<T>, selected: T, label: (T) -> String, onChange: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            FilterChip(selected = o == selected, onClick = { onChange(o) }, label = { Text(label(o)) })
        }
    }
}

/** A feature or trait being edited: level is ignored for species traits. */
private data class FeatureDraft(val level: Int, val name: String, val description: String)

@Composable
private fun FeatureListEditor(
    title: String,
    items: List<FeatureDraft>,
    withLevel: Boolean,
    onChange: (List<FeatureDraft>) -> Unit,
) {
    SectionTitle(title)
    items.forEachIndexed { i, f ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (withLevel) {
                        Text("Level", modifier = Modifier.weight(1f))
                        Stepper(value = f.level, onChange = { n -> onChange(items.toMutableList().also { it[i] = f.copy(level = n) }) }, range = 1..20)
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    IconButton(onClick = { onChange(items.filterIndexed { j, _ -> j != i }) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Remove")
                    }
                }
                Field(f.name, { n -> onChange(items.toMutableList().also { it[i] = f.copy(name = n) }) }, "Name")
                Field(f.description, { d -> onChange(items.toMutableList().also { it[i] = f.copy(description = d) }) }, "What it does", singleLine = false)
            }
        }
    }
    OutlinedButton(
        onClick = { onChange(items + FeatureDraft(items.lastOrNull()?.level ?: 1, "", "")) },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(if (withLevel) "Add feature" else "Add trait") }
}

private fun parseLevels(text: String): List<Int> =
    text.split(',', ' ', ';').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..20 }.distinct().sorted()

/** "2, 2, 2, 3, ..." → 20 numbers, or empty if blank. Null if it isn't 20 numbers. */
private fun parseTable(text: String): List<Int>? {
    if (text.isBlank()) return emptyList()
    val nums = text.split(',', ' ', ';').mapNotNull { it.trim().toIntOrNull() }
    return nums.takeIf { it.size == 20 }
}

private val TRAINING_WEAPONS = listOf(Training.SIMPLE_WEAPONS, Training.MARTIAL_WEAPONS)
private val TRAINING_ARMOR = listOf(Training.LIGHT_ARMOR, Training.MEDIUM_ARMOR, Training.HEAVY_ARMOR, Training.SHIELDS)

@Composable
private fun ClassEditor(
    original: ClassEntry?,
    features: List<ClassFeatureEntry>,
    onSave: (ClassEntry, List<ClassFeatureEntry>) -> Unit,
    onDismiss: () -> Unit,
) {
    val o = original ?: ClassEntry(name = "")
    var name by remember { mutableStateOf(o.name) }
    var hitDie by remember { mutableStateOf(o.hitDie) }
    var casterType by remember { mutableStateOf(o.casterType) }
    var spellAbility by remember { mutableStateOf(o.spellAbility ?: Ability.INT) }
    var saves by remember { mutableStateOf(o.saves) }
    var primary by remember { mutableStateOf(o.primaryAbilities.toSet()) }
    var primaryAll by remember { mutableStateOf(o.primaryAbilityAll) }
    var skillChoices by remember { mutableStateOf(o.skillChoices) }
    var skillOptions by remember { mutableStateOf(o.skillOptions.mapNotNull(::skillFromName).toSet()) }
    var training by remember { mutableStateOf(o.training) }
    var mcTraining by remember { mutableStateOf(o.multiclassTrainingSet) }
    var mcSkills by remember { mutableStateOf(o.multiclassSkillChoices) }
    var subclassLevel by remember { mutableStateOf(o.subclassLevel) }
    var featLevels by remember { mutableStateOf(o.featLevels.joinToString(", ")) }
    var cantrips by remember { mutableStateOf(o.cantripsKnown.joinToString(", ")) }
    var prepared by remember { mutableStateOf(o.preparedSpells.joinToString(", ")) }
    var description by remember { mutableStateOf(o.description) }
    var drafts by remember { mutableStateOf(features.map { FeatureDraft(it.level, it.name, it.description) }) }

    val cantripTable = parseTable(cantrips)
    val preparedTable = parseTable(prepared)
    val canSave = name.isNotBlank() && saves.isNotEmpty() && cantripTable != null && preparedTable != null

    EditorFrame(if (original == null) "New class" else "Edit ${original.name}", canSave, onDismiss = onDismiss, onSave = {
        val n = name.trim()
        val entry = ClassEntry(
            name = n,
            hitDie = hitDie,
            casterType = casterType,
            spellcastingAbility = if (casterType == CasterType.NONE) null else spellAbility.fullName,
            savingThrows = saves.sortedBy { it.ordinal }.map { it.fullName },
            primaryAbility = primary.sortedBy { it.ordinal }.map { it.fullName },
            primaryAbilityAll = primaryAll,
            skillChoices = skillChoices,
            skillOptions = skillOptions.sortedBy { it.ordinal }.map { it.displayName },
            weaponTraining = training.filter { it in TRAINING_WEAPONS }.map { it.displayName },
            armorTraining = training.filter { it in TRAINING_ARMOR }.map { it.displayName },
            multiclassTraining = mcTraining.sortedBy { it.ordinal }.map { it.displayName },
            multiclassSkillChoices = mcSkills,
            subclassLevel = subclassLevel,
            featLevels = parseLevels(featLevels),
            cantripsKnown = if (casterType == CasterType.NONE) emptyList() else cantripTable.orEmpty(),
            preparedSpells = if (casterType == CasterType.NONE) emptyList() else preparedTable.orEmpty(),
            description = description.trim(),
        )
        onSave(entry, drafts.filter { it.name.isNotBlank() }.map { ClassFeatureEntry(n, null, it.level, it.name.trim(), it.description.trim()) })
    }) {
        Field(name, { name = it }, "Class name")
        Text("Hit die", style = MaterialTheme.typography.titleMedium)
        OneChip(listOf(6, 8, 10, 12), hitDie, { "d$it" }) { hitDie = it }

        SectionTitle("Spellcasting")
        OneChip(CasterType.entries.filter { it != CasterType.THIRD }, casterType, { it.displayName }) { casterType = it }
        if (casterType != CasterType.NONE) {
            Text("Spellcasting ability", style = MaterialTheme.typography.titleMedium)
            OneChip(Ability.entries, spellAbility, { it.short }) { spellAbility = it }
            Field(cantrips, { cantrips = it }, "Cantrips known, levels 1–20 (optional)")
            Field(prepared, { prepared = it }, "Prepared spells, levels 1–20 (optional)")
            if (cantripTable == null || preparedTable == null) {
                Text("Enter 20 numbers separated by commas, or leave it empty.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }

        SectionTitle("Proficiencies")
        Text("Saving throws (usually two)", style = MaterialTheme.typography.titleMedium)
        MultiChips(Ability.entries, saves, { it.short }, max = 2) { saves = it }
        Text("Weapon and armor training", style = MaterialTheme.typography.titleMedium)
        MultiChips(Training.entries, training, { it.displayName }) { training = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Skills to choose", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Stepper(value = skillChoices, onChange = { skillChoices = it }, range = 0..6)
        }
        Text("From (none ticked: any skill)", style = MaterialTheme.typography.bodySmall)
        MultiChips(Skill.entries, skillOptions, { it.displayName }) { skillOptions = it }

        SectionTitle("Multiclassing")
        Text("Primary ability (13 needed to multiclass)", style = MaterialTheme.typography.titleMedium)
        MultiChips(Ability.entries, primary, { it.short }) { primary = it }
        if (primary.size > 1) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = primaryAll, onCheckedChange = { primaryAll = it })
                Text("Needs all of them (otherwise any one)")
            }
        }
        Text("Training when multiclassing into it", style = MaterialTheme.typography.titleMedium)
        MultiChips(Training.entries, mcTraining, { it.displayName }) { mcTraining = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Skills when multiclassing into it", modifier = Modifier.weight(1f))
            Stepper(value = mcSkills, onChange = { mcSkills = it }, range = 0..3)
        }

        SectionTitle("Progression")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Subclass at level", modifier = Modifier.weight(1f))
            Stepper(value = subclassLevel, onChange = { subclassLevel = it }, range = 1..20)
        }
        Field(featLevels, { featLevels = it }, "Ability Score Improvement levels")
        Field(description, { description = it }, "Description", singleLine = false)

        FeatureListEditor("Class features", drafts, withLevel = true) { drafts = it }
    }
}

@Composable
private fun SubclassEditor(
    original: SubclassEntry?,
    classNames: List<String>,
    features: List<ClassFeatureEntry>,
    onSave: (SubclassEntry, List<ClassFeatureEntry>) -> Unit,
    onDismiss: () -> Unit,
) {
    var className by remember { mutableStateOf(original?.className ?: classNames.firstOrNull() ?: "") }
    var name by remember { mutableStateOf(original?.name ?: "") }
    var summary by remember { mutableStateOf(original?.summary ?: "") }
    var description by remember { mutableStateOf(original?.description ?: "") }
    var casts by remember { mutableStateOf(original?.casterType == CasterType.THIRD) }
    var spellAbility by remember { mutableStateOf(original?.spellcastingAbility?.let(::abilityFromName) ?: Ability.INT) }
    var drafts by remember { mutableStateOf(features.map { FeatureDraft(it.level, it.name, it.description) }.ifEmpty { listOf(FeatureDraft(3, "", "")) }) }

    EditorFrame(if (original == null) "New subclass" else "Edit ${original.name}", name.isNotBlank() && className.isNotBlank(), onDismiss = onDismiss, onSave = {
        val n = name.trim()
        onSave(
            SubclassEntry(
                className = className, name = n, summary = summary.trim(), description = description.trim(),
                casterType = if (casts) CasterType.THIRD else null,
                spellcastingAbility = if (casts) spellAbility.fullName else null,
            ),
            drafts.filter { it.name.isNotBlank() }.map { ClassFeatureEntry(className, n, it.level, it.name.trim(), it.description.trim()) },
        )
    }) {
        Text("Class", style = MaterialTheme.typography.titleMedium)
        OneChip(classNames, className, { it }) { className = it }
        Field(name, { name = it }, "Subclass name")
        Field(summary, { summary = it }, "Short summary")
        Field(description, { description = it }, "Description", singleLine = false)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = casts, onCheckedChange = { casts = it })
            Text("Adds spellcasting, like Eldritch Knight (one-third caster)")
        }
        if (casts) OneChip(Ability.entries, spellAbility, { it.short }) { spellAbility = it }
        FeatureListEditor("Subclass features", drafts, withLevel = true) { drafts = it }
    }
}

@Composable
private fun SpeciesEditor(original: SpeciesEntry?, onSave: (SpeciesEntry) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(original?.name ?: "") }
    var size by remember { mutableStateOf(original?.size ?: "Medium") }
    var speed by remember { mutableStateOf((original?.speed ?: 30).toString()) }
    var traits by remember { mutableStateOf<List<FeatureDraft>>(original?.traits?.map { FeatureDraft(1, it.name, it.description) } ?: emptyList()) }
    var options by remember { mutableStateOf<List<FeatureDraft>>(original?.options?.map { FeatureDraft(1, it.name, it.description) } ?: emptyList()) }

    EditorFrame(if (original == null) "New species" else "Edit ${original.name}", name.isNotBlank(), onDismiss = onDismiss, onSave = {
        onSave(SpeciesEntry(
            name = name.trim(), size = size, speed = speed.toIntOrNull() ?: 30,
            traits = traits.filter { it.name.isNotBlank() }.map { Trait(it.name.trim(), it.description.trim()) },
            options = options.filter { it.name.isNotBlank() }.map { Trait(it.name.trim(), it.description.trim()) },
        ))
    }) {
        Field(name, { name = it }, "Species name")
        Text("Size", style = MaterialTheme.typography.titleMedium)
        OneChip(listOf("Small", "Medium", "Medium or Small", "Large"), size, { it }) { size = it }
        NumberField(value = speed, onValueChange = { speed = it }, label = "Speed (ft)", modifier = Modifier.fillMaxWidth())
        FeatureListEditor("Traits", traits, withLevel = false) { traits = it }
        FeatureListEditor("Choices (lineages, ancestries)", options, withLevel = false) { options = it }
    }
}

@Composable
private fun BackgroundEditor(original: BackgroundEntry?, originFeats: List<String>, onSave: (BackgroundEntry) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(original?.name ?: "") }
    var abilities by remember { mutableStateOf<Set<Ability>>(original?.abilityScores?.mapNotNull(::abilityFromName)?.toSet() ?: emptySet()) }
    var feat by remember { mutableStateOf(original?.feat ?: "") }
    var skills by remember { mutableStateOf<Set<Skill>>(original?.skills?.mapNotNull(::skillFromName)?.toSet() ?: emptySet()) }
    var tools by remember { mutableStateOf(original?.tools?.joinToString(", ") ?: "") }
    var equipment by remember { mutableStateOf(original?.equipment ?: "") }
    var description by remember { mutableStateOf(original?.description ?: "") }

    EditorFrame(if (original == null) "New background" else "Edit ${original.name}", name.isNotBlank(), onDismiss = onDismiss, onSave = {
        onSave(BackgroundEntry(
            name = name.trim(),
            abilityScores = abilities.sortedBy { it.ordinal }.map { it.short },
            feat = feat.trim(),
            skills = skills.sortedBy { it.ordinal }.map { it.displayName },
            tools = tools.split(',').map { it.trim() }.filter { it.isNotEmpty() },
            equipment = equipment.trim(),
            description = description.trim(),
        ))
    }) {
        Field(name, { name = it }, "Background name")
        Text("Ability scores (2024: three; +2/+1 or +1/+1/+1 among them)", style = MaterialTheme.typography.titleMedium)
        MultiChips(Ability.entries, abilities, { it.short }, max = 3) { abilities = it }
        Field(feat, { feat = it }, "Origin feat")
        MultiChips(originFeats, setOfNotNull(originFeats.firstOrNull { it.equals(feat.trim(), true) }), { it }, max = 1) { picked ->
            feat = picked.firstOrNull() ?: ""
        }
        Text("Skill proficiencies (usually two)", style = MaterialTheme.typography.titleMedium)
        MultiChips(Skill.entries, skills, { it.displayName }) { skills = it }
        Field(tools, { tools = it }, "Tool proficiencies (comma separated)")
        Field(equipment, { equipment = it }, "Equipment", singleLine = false)
        Field(description, { description = it }, "Description", singleLine = false)
    }
}
