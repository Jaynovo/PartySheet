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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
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
import com.dndapp.core.effectiveSpeed
import com.dndapp.core.formatModifier
import com.dndapp.core.initiative
import com.dndapp.core.modifier
import com.dndapp.core.passivePerception
import com.dndapp.core.proficiencyBonus
import com.dndapp.core.savingThrowBonus
import com.dndapp.core.skillBonus
import com.dndapp.core.spellAttackBonus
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
            StatBox("AC", c.armorClass.toString(), Modifier.weight(1f))
            StatBox("Initiative", formatModifier(c.initiative), Modifier.weight(1f))
            StatBox("Speed", "${c.effectiveSpeed} ft", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatBox("Proficiency", formatModifier(c.proficiencyBonus), Modifier.weight(1f))
            StatBox("Passive Perception", c.passivePerception.toString(), Modifier.weight(1f))
        }
        val dc = c.spellSaveDc
        val atk = c.spellAttackBonus
        if (dc != null && atk != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox("Spell save DC", dc.toString(), Modifier.weight(1f))
                StatBox("Spell attack", formatModifier(atk), Modifier.weight(1f))
            }
        }

        SectionTitle("Abilities")
        Ability.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { a ->
                    Card(Modifier.weight(1f)) {
                        Column(
                            Modifier.fillMaxWidth().padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(a.short, style = MaterialTheme.typography.labelLarge)
                            Text(
                                formatModifier(c.modifier(a)),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(c.abilities[a].toString(), style = MaterialTheme.typography.bodyMedium)
                            val prof = a in c.characterClass.savingThrows
                            Text(
                                "Save ${formatModifier(c.savingThrowBonus(a))}" + if (prof) " ●" else "",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }

        SectionTitle("Skills")
        Skill.entries.forEach { s ->
            val marker = when (s) {
                in c.expertise -> "★ "
                in c.skillProficiencies -> "● "
                else -> "○ "
            }
            Row(Modifier.fillMaxWidth()) {
                Text(marker + s.displayName, modifier = Modifier.weight(1f))
                Text("${s.ability.short}  ", style = MaterialTheme.typography.bodySmall)
                Text(formatModifier(c.skillBonus(s)), fontWeight = FontWeight.Bold)
            }
        }
        Text("● proficient   ★ expertise. Change these with the edit button.", style = MaterialTheme.typography.bodySmall)

        SectionTitle("Notes")
        OutlinedTextField(
            value = c.notes,
            onValueChange = { text -> onUpdate { it.copy(notes = text) } },
            placeholder = { Text("Features, equipment, gold, allies…") },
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
