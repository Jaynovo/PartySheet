package com.dndapp.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import com.dndapp.core.Ability
import com.dndapp.core.Character
import com.dndapp.core.Compendium
import com.dndapp.core.LevelUpChoices
import com.dndapp.core.Skill
import com.dndapp.core.Spell
import com.dndapp.core.abilityModifier
import com.dndapp.core.formatModifier
import com.dndapp.core.levelUp
import com.dndapp.core.maxHp
import com.dndapp.core.pactSlotsLevel
import com.dndapp.core.pactSlotsMax
import com.dndapp.core.planLevelUp
import com.dndapp.core.proficiencyBonus
import kotlin.random.Random

/**
 * Guided level up: pick the class, then HP, new features and the choices the
 * level asks for (subclass, Ability Score Improvement or feat, spells, skills).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LevelUpScreen(
    character: Character,
    compendium: Compendium,
    onDone: (Character) -> Unit,
    onCancel: () -> Unit,
) {
    val c = character
    var className by remember { mutableStateOf(c.primaryClass.name) }
    val plan = c.planLevelUp(className, compendium)

    // Choices; reset when the class changes.
    var rollHp by remember(className) { mutableStateOf(false) }
    var rollText by remember(className) { mutableStateOf("") }
    var subclass by remember(className) { mutableStateOf("") }
    var featMode by remember(className) { mutableStateOf(FeatMode.ASI) }
    var otherFeat by remember(className) { mutableStateOf("") }
    var increases by remember(className) { mutableStateOf(mapOf<Ability, Int>()) }
    var newSkills by remember(className) { mutableStateOf(setOf<Skill>()) }
    var newSpells by remember(className) { mutableStateOf(listOf<Spell>()) }
    var browsing by remember { mutableStateOf(false) }
    var pickingFeat by remember { mutableStateOf(false) }
    var expandedFeature by remember { mutableStateOf<String?>(null) }

    val budget = when {
        !plan.getsFeat -> 0
        featMode == FeatMode.ASI -> 2
        else -> 1 // Most 2024 feats (and Epic Boons) also raise one score by 1.
    }
    val used = increases.values.sum()
    val cap = if (plan.epicBoon) 30 else 20
    val roll = rollText.toIntOrNull()?.takeIf { it in 1..plan.hitDie }
    val conMod = abilityModifier(c.abilities.con + (increases[Ability.CON] ?: 0))
    val hpGain = if (rollHp && roll != null) (roll + conMod).coerceAtLeast(1) + c.hpPerLevelBonus else plan.fixedHp

    fun choices() = LevelUpChoices(
        hpRoll = if (rollHp) roll else null,
        subclass = subclass,
        abilityIncreases = increases.filterValues { it > 0 },
        feat = when {
            !plan.getsFeat -> ""
            featMode == FeatMode.ASI -> "Ability Score Improvement"
            else -> otherFeat
        },
        newSkills = newSkills,
        newSpells = newSpells,
    )

    val ready = plan.allowed && (!rollHp || roll != null) && (featMode != FeatMode.OTHER || !plan.getsFeat || otherFeat.isNotBlank())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Level up ${c.name}") },
                navigationIcon = {
                    IconButton(onClick = onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cancel") }
                },
                actions = {
                    TextButton(onClick = { onDone(c.levelUp(className, compendium, choices())) }, enabled = ready) {
                        Icon(Icons.Filled.Check, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Done")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // --- Class -------------------------------------------------------
            SectionTitle("Class")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                c.classes.forEach { cl ->
                    FilterChip(
                        selected = cl.isNamed(className),
                        onClick = { className = cl.name },
                        label = { Text("${cl.name} ${cl.level} → ${cl.level + 1}") },
                    )
                }
            }
            MulticlassPicker(
                options = compendium.classes.filter { e -> !c.hasClass(e.name) }.map { it.name },
                selected = className.takeIf { !c.hasClass(it) },
                onPick = { className = it },
            )
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "${plan.className} level ${plan.newClassLevel} · character level ${plan.newCharacterLevel}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (plan.proficiencyBonusAfter > c.proficiencyBonus) {
                        Text("Proficiency Bonus goes up to ${formatModifier(plan.proficiencyBonusAfter)}.")
                    }
                    if (plan.isNewClass) {
                        Text("New class. You don't get its saving throws; you do get its Hit Point Dice and the training below.")
                    }
                    plan.problems.forEach {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (!plan.allowed) return@Column

            // --- Hit points ----------------------------------------------------
            SectionTitle("Hit points")
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { rollHp = false }) {
                RadioButton(selected = !rollHp, onClick = { rollHp = false })
                Text("Take the fixed value: ${plan.fixedHp} (d${plan.hitDie} → ${plan.hitDie / 2 + 1}, CON ${formatModifier(abilityModifier(c.abilities.con))})")
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { rollHp = true }) {
                RadioButton(selected = rollHp, onClick = { rollHp = true })
                Text("Roll a d${plan.hitDie}")
            }
            if (rollHp) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    NumberField(value = rollText, onValueChange = { rollText = it }, label = "d${plan.hitDie} roll", modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { rollText = Random.nextInt(1, plan.hitDie + 1).toString() }) { Text("Roll for me") }
                }
            }
            Text("Max HP ${c.maxHp} → ${c.maxHp + hpGain} (+$hpGain)", style = MaterialTheme.typography.titleMedium)

            // --- Features -------------------------------------------------------
            SectionTitle("New features")
            if (plan.features.isEmpty()) {
                Text(
                    "No features for ${plan.className} level ${plan.newClassLevel} in the loaded content. Import a pack that has them (Settings), or check your book.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            plan.features.forEach { f ->
                val key = "${f.subclass}|${f.name}"
                Card(Modifier.fillMaxWidth().clickable { expandedFeature = if (expandedFeature == key) null else key }) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(f.name, style = MaterialTheme.typography.titleMedium)
                        f.subclass?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        if (expandedFeature == key) Text(f.description.replace("**", ""), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // --- Subclass -------------------------------------------------------
            if (plan.choosesSubclass) {
                SectionTitle("Subclass")
                Text("${plan.className} level ${plan.newClassLevel}: choose your subclass.", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    plan.subclassOptions.forEach { s ->
                        FilterChip(
                            selected = s.name.equals(subclass.trim(), ignoreCase = true),
                            onClick = { subclass = s.name },
                            label = { Text(s.name) },
                        )
                    }
                }
                OutlinedTextField(
                    value = subclass, onValueChange = { subclass = it },
                    label = { Text("Subclass") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                compendium.subclassFor(plan.className, subclass)?.let { s ->
                    Text(s.summary.ifBlank { s.description }.take(300), style = MaterialTheme.typography.bodySmall)
                    val subFeatures = compendium.featuresAt(plan.className, s.name, plan.newClassLevel).filter { it.subclass != null }
                    if (subFeatures.isNotEmpty()) {
                        Text("You also get: " + subFeatures.joinToString { it.name }, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // --- Feat / ASI ----------------------------------------------------
            if (plan.getsFeat) {
                SectionTitle(if (plan.epicBoon) "Epic Boon or feat" else "Ability Score Improvement or feat")
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { featMode = FeatMode.ASI; increases = emptyMap() }) {
                    RadioButton(selected = featMode == FeatMode.ASI, onClick = { featMode = FeatMode.ASI; increases = emptyMap() })
                    Text("Ability Score Improvement: +2 to one score, or +1 to two")
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { featMode = FeatMode.OTHER; increases = emptyMap() }) {
                    RadioButton(selected = featMode == FeatMode.OTHER, onClick = { featMode = FeatMode.OTHER; increases = emptyMap() })
                    Text(if (plan.epicBoon) "An Epic Boon or another feat" else "Another feat")
                }
                if (featMode == FeatMode.OTHER) {
                    OutlinedButton(onClick = { pickingFeat = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(otherFeat.ifBlank { "Choose a feat" })
                    }
                    compendium.featNamed(otherFeat)?.let { f ->
                        if (f.prerequisite.isNotBlank()) Text("Prerequisite: ${f.prerequisite}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        "If the feat raises an ability score, add it below (up to +1).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text("Points left: ${budget - used}", style = MaterialTheme.typography.bodyMedium)
                Ability.entries.forEach { a ->
                    val now = c.abilities[a]
                    val add = increases[a] ?: 0
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${a.fullName} $now" + if (add > 0) " → ${now + add}" else "", modifier = Modifier.weight(1f))
                        Stepper(
                            value = add,
                            onChange = { n -> increases = increases + (a to n) },
                            range = 0..minOf(featMode.maxPerAbility, cap - now, add + budget - used).coerceAtLeast(0),
                            display = { if (it == 0) "0" else "+$it" },
                        )
                    }
                }
            }

            // --- Spells ----------------------------------------------------------
            val slotLines = plan.slotChanges.mapIndexedNotNull { i, d -> if (d > 0) "+$d ${ordinal(i + 1)}-level" else null }
            val pactChanged = plan.pactSlotsAfter > 0 && (plan.pactSlotsAfter != c.pactSlotsMax || plan.pactSlotLevelAfter != c.pactSlotsLevel)
            if (plan.newCantrips > 0 || plan.newPreparedSpells > 0 || slotLines.isNotEmpty() || pactChanged) {
                SectionTitle("Spells")
                if (slotLines.isNotEmpty()) Text("New spell slots: ${slotLines.joinToString()}")
                if (pactChanged) Text("Pact Magic: ${plan.pactSlotsAfter} slots of ${ordinal(plan.pactSlotLevelAfter)} level")
                val picks = buildList {
                    if (plan.newCantrips > 0) add("${plan.newCantrips} cantrip${if (plan.newCantrips > 1) "s" else ""}")
                    if (plan.newPreparedSpells > 0) {
                        add("${plan.newPreparedSpells} more prepared spell${if (plan.newPreparedSpells > 1) "s" else ""} (up to ${ordinal(plan.maxSpellLevel)} level)")
                    }
                }
                if (picks.isNotEmpty()) Text("You can add ${picks.joinToString(" and ")}.")
                newSpells.forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (s.level == 0) "${s.name} (cantrip)" else "${s.name} (${ordinal(s.level)})", modifier = Modifier.weight(1f))
                        IconButton(onClick = { newSpells = newSpells - s }) { Icon(Icons.Filled.Close, contentDescription = "Remove ${s.name}") }
                    }
                }
                OutlinedButton(onClick = { browsing = true }, modifier = Modifier.fillMaxWidth()) { Text("Choose spells") }
            }

            // --- New class: training and skills ----------------------------------
            if (plan.isNewClass && (plan.newTraining.isNotEmpty() || plan.skillChoices > 0)) {
                SectionTitle("Proficiencies")
                if (plan.newTraining.isNotEmpty()) Text("Training: " + plan.newTraining.joinToString { it.displayName })
                if (plan.skillChoices > 0) {
                    Text("Pick ${plan.skillChoices} skill${if (plan.skillChoices > 1) "s" else ""}:", style = MaterialTheme.typography.bodyMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        plan.skillOptions.sortedBy { it.displayName }.forEach { s ->
                            val on = s in newSkills
                            FilterChip(
                                selected = on,
                                enabled = on || newSkills.size < plan.skillChoices,
                                onClick = { newSkills = if (on) newSkills - s else newSkills + s },
                                label = { Text(s.displayName) },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onDone(c.levelUp(className, compendium, choices())) },
                enabled = ready,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Level up to ${plan.newCharacterLevel}") }
            if (plan.getsFeat && used < budget) {
                Text("You still have ${budget - used} ability point${if (budget - used > 1) "s" else ""} to spend.", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (browsing) {
        SpellBrowser(
            compendium = compendium,
            classNames = listOf(plan.className),
            known = (c.spells + newSpells).map { it.name.lowercase() }.toSet(),
            onAdd = { entry, _ -> newSpells = newSpells + entry.toSpell().copy(sourceClass = plan.className) },
            onDismiss = { browsing = false },
            maxLevel = plan.maxSpellLevel,
            title = "Spells for ${plan.className}",
        )
    }

    if (pickingFeat) {
        FeatPicker(
            compendium = compendium,
            taken = c.feats.toSet(),
            onPick = { otherFeat = it; pickingFeat = false },
            onDismiss = { pickingFeat = false },
        )
    }
}

private enum class FeatMode(val maxPerAbility: Int) { ASI(2), OTHER(1) }

@Composable
private fun MulticlassPicker(options: List<String>, selected: String?, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(selected?.let { "Multiclass: $it" } ?: "Take a level in a new class (multiclass)", modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { name ->
                DropdownMenuItem(text = { Text(name) }, onClick = { onPick(name); open = false })
            }
        }
    }
}
