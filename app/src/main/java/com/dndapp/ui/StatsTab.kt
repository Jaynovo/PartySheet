package com.dndapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dndapp.core.Ability
import com.dndapp.core.Character
import com.dndapp.core.Skill
import com.dndapp.core.effectiveArmorClass
import com.dndapp.core.effectiveSpeed
import com.dndapp.core.formatModifier
import com.dndapp.core.initiative
import com.dndapp.core.modifier
import com.dndapp.core.passivePerception
import com.dndapp.core.proficiencyBonus
import com.dndapp.core.savingThrowBonus
import com.dndapp.core.skillBonus
import com.dndapp.core.spellAttackBonus
import com.dndapp.core.spellcastingClasses
import com.dndapp.core.savingThrowProficiencies
import com.dndapp.core.spellSaveDc

@Composable
fun StatsTab(c: Character, onUpdate: ((Character) -> Character) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatBox("AC", c.effectiveArmorClass.toString(), Modifier.weight(1f))
            StatBox("Initiative", formatModifier(c.initiative), Modifier.weight(1f))
            StatBox("Speed", "${c.effectiveSpeed} ft", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatBox("Proficiency", formatModifier(c.proficiencyBonus), Modifier.weight(1f))
            StatBox("Passive Perception", c.passivePerception.toString(), Modifier.weight(1f))
        }
        // One row per spellcasting ability (a Cleric/Wizard has two).
        val casters = c.spellcastingClasses.groupBy { it.effectiveSpellAbility!! }
        casters.forEach { (ability, cls) ->
            val suffix = if (casters.size > 1) " (${cls.joinToString("/") { it.name }})" else ""
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox("Spell save DC$suffix", c.spellSaveDc(ability).toString(), Modifier.weight(1f))
                StatBox("Spell attack$suffix", formatModifier(c.spellAttackBonus(ability)), Modifier.weight(1f))
            }
        }

        SectionTitle("Abilities and skills")
        Ability.entries.forEach { a -> AbilityCard(c, a) }
        Text(
            "● proficient   ★ expertise. Change these with the edit button.",
            style = MaterialTheme.typography.bodySmall,
        )

        SectionTitle("Notes")
        OutlinedTextField(
            value = c.notes,
            onValueChange = { text -> onUpdate { it.copy(notes = text) } },
            placeholder = { Text("Allies, quests, anything else…") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** One ability: score, modifier and saving throw, with its skills listed underneath. */
@Composable
private fun AbilityCard(c: Character, a: Ability) {
    val skills = Skill.entries.filter { it.ability == a }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.width(64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        formatModifier(c.modifier(a)),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(c.abilities[a].toString(), style = MaterialTheme.typography.bodySmall)
                }
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(a.fullName.uppercase(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val prof = a in c.savingThrowProficiencies
                    Text(
                        (if (prof) "● " else "○ ") + "Saving throw",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(formatModifier(c.savingThrowBonus(a)), fontWeight = FontWeight.Bold)
            }
            if (skills.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                skills.forEach { s ->
                    val marker = when (s) {
                        in c.expertise -> "★ "
                        in c.skillProficiencies -> "● "
                        else -> "○ "
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 72.dp, top = 2.dp, bottom = 2.dp)) {
                        Text(marker + s.displayName, modifier = Modifier.weight(1f))
                        Text(formatModifier(c.skillBonus(s)), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
