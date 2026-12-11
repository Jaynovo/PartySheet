package com.dndapp.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dndapp.core.Character
import com.dndapp.core.DeathSaveRoll
import com.dndapp.core.clearTempHp
import com.dndapp.core.Condition
import com.dndapp.core.activeConditions
import com.dndapp.core.conditionReminders
import com.dndapp.core.toggleCondition
import com.dndapp.core.d20Penalty
import com.dndapp.core.effectiveSpeed
import com.dndapp.core.grantTempHp
import com.dndapp.core.heal
import com.dndapp.core.hitDiceAvailable
import com.dndapp.core.hitDicePools
import com.dndapp.core.hitDiceSummary
import com.dndapp.core.hasPactMagic
import com.dndapp.core.longRest
import com.dndapp.core.maxHp
import com.dndapp.core.rollDeathSave
import com.dndapp.core.setCurrentHp
import com.dndapp.core.shortRest
import com.dndapp.core.spendHitDie
import com.dndapp.core.takeDamage
import kotlin.random.Random

private data class ConcentrationCheck(val dc: Int, val spell: String)

@Composable
fun HpTab(
    c: Character,
    onUpdate: ((Character) -> Character) -> Unit,
    showMessage: (String) -> Unit,
) {
    var amount by rememberSaveable { mutableStateOf("") }
    var critical by rememberSaveable { mutableStateOf(false) }
    var concentrationCheck by remember { mutableStateOf<ConcentrationCheck?>(null) }
    var confirmLongRest by remember { mutableStateOf(false) }
    var hitDieDialog by remember { mutableStateOf(false) }
    val value = amount.toIntOrNull() ?: 0

    fun damage() {
        if (value <= 0) return
        val result = c.takeDamage(value, critical)
        onUpdate { result.character }
        when {
            result.instantDeath -> showMessage("Massive damage: ${c.name} dies outright.")
            result.character.currentHp == 0 && c.currentHp > 0 -> showMessage("${c.name} drops to 0 HP and is dying.")
            c.currentHp == 0 -> showMessage("Damage while dying: death save failure added.")
        }
        val dc = result.concentrationSaveDc
        val spell = result.character.concentratingOn
        if (dc != null && spell != null) concentrationCheck = ConcentrationCheck(dc, spell)
        if (c.concentratingOn != null && result.character.concentratingOn == null) {
            showMessage("Concentration on ${c.concentratingOn} ends.")
        }
        amount = ""
        critical = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // --- Current HP ---------------------------------------------------
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Hit Points", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(onClick = { onUpdate { it.setCurrentHp(it.currentHp - 1) } }) { Text("−") }
                    Text(
                        "${c.currentHp} / ${c.maxHp}",
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    FilledTonalIconButton(onClick = { onUpdate { it.setCurrentHp(it.currentHp + 1) } }) { Text("+") }
                }
                LinearProgressIndicator(
                    progress = { c.currentHp.toFloat() / c.maxHp.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
                if (c.tempHp > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Temporary HP: ${c.tempHp}", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { onUpdate { it.clearTempHp() } }) { Text("Clear") }
                    }
                }
            }
        }

        // --- Damage / heal / temp ----------------------------------------
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(value = amount, onValueChange = { amount = it }, label = "Amount", modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 5, 10).forEach { n ->
                        AssistChip(onClick = { amount = (value + n).toString() }, label = { Text("+$n") })
                    }
                    AssistChip(onClick = { amount = "" }, label = { Text("Clear") })
                }
                if (c.currentHp == 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = critical, onCheckedChange = { critical = it })
                        Text("Critical hit (2 death save failures)")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = ::damage,
                        enabled = value > 0,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f),
                    ) { Text("Damage") }
                    Button(
                        onClick = {
                            val wasDown = c.currentHp == 0
                            onUpdate { it.heal(value) }
                            if (wasDown) showMessage("${c.name} is back on their feet.")
                            amount = ""
                        },
                        enabled = value > 0 && !c.deathSaves.isDead,
                        modifier = Modifier.weight(1f),
                    ) { Text("Heal") }
                    FilledTonalButton(
                        onClick = {
                            if (value <= c.tempHp) showMessage("Temp HP don't stack. Kept the higher value (${c.tempHp}).")
                            onUpdate { it.grantTempHp(value) }
                            amount = ""
                        },
                        enabled = value > 0,
                        modifier = Modifier.weight(1f),
                    ) { Text("Temp HP") }
                }
            }
        }

        // --- Death saves ---------------------------------------------------
        if (c.currentHp == 0) DeathSavesCard(c, onUpdate)

        // --- Concentration -------------------------------------------------
        c.concentratingOn?.let { spell ->
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Concentrating on $spell", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { onUpdate { it.copy(concentratingOn = null) } }) { Text("End") }
                }
            }
        }

        // --- Hit dice and rests -------------------------------------------
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Rest", style = MaterialTheme.typography.titleMedium)
                Text("Hit Point Dice left: ${c.hitDiceSummary}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { hitDieDialog = true },
                        enabled = c.hitDiceAvailable > 0 && c.currentHp < c.maxHp && !c.deathSaves.isDead,
                        modifier = Modifier.weight(1f),
                    ) { Text("Spend Hit Die") }
                    OutlinedButton(
                        onClick = {
                            onUpdate { it.shortRest() }
                            showMessage("Short rest done." + if (c.hasPactMagic) " Pact slots restored." else "")
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Short Rest") }
                }
                Button(onClick = { confirmLongRest = true }, modifier = Modifier.fillMaxWidth()) { Text("Long Rest") }
            }
        }

        // --- Conditions ------------------------------------------------------
        ConditionsCard(c, onUpdate, showMessage)

        // --- Exhaustion ------------------------------------------------------
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Exhaustion", style = MaterialTheme.typography.titleMedium)
                    if (c.exhaustion > 0) {
                        Text(
                            if (c.exhaustion >= 6) "Level 6: the character dies."
                            else "${c.d20Penalty} to D20 Tests, speed ${c.effectiveSpeed} ft",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Stepper(value = c.exhaustion, onChange = { n -> onUpdate { it.copy(exhaustion = n) } }, range = 0..6)
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    concentrationCheck?.let { check ->
        AlertDialog(
            onDismissRequest = { concentrationCheck = null },
            title = { Text("Concentration check") },
            text = { Text("Make a DC ${check.dc} Constitution saving throw to keep concentrating on ${check.spell}.") },
            confirmButton = { TextButton(onClick = { concentrationCheck = null }) { Text("Passed") } },
            dismissButton = {
                TextButton(onClick = {
                    onUpdate { it.copy(concentratingOn = null) }
                    concentrationCheck = null
                }) { Text("Failed") }
            },
        )
    }

    if (confirmLongRest) {
        AlertDialog(
            onDismissRequest = { confirmLongRest = false },
            title = { Text("Take a long rest?") },
            text = { Text("Restores all HP, Hit Point Dice and spell slots, removes temp HP, and lowers exhaustion by 1.") },
            confirmButton = {
                TextButton(onClick = {
                    onUpdate { it.longRest() }
                    confirmLongRest = false
                    showMessage("Long rest done.")
                }) { Text("Rest") }
            },
            dismissButton = { TextButton(onClick = { confirmLongRest = false }) { Text("Cancel") } },
        )
    }

    if (hitDieDialog) {
        HitDieDialog(
            c = c,
            onRoll = { roll, die ->
                val before = c.currentHp
                val after = c.spendHitDie(roll, die)
                onUpdate { it.spendHitDie(roll, die) }
                showMessage("Rolled $roll on the d$die: regained ${after.currentHp - before} HP.")
                hitDieDialog = false
            },
            onDismiss = { hitDieDialog = false },
        )
    }
}

@Composable
private fun DeathSavesCard(c: Character, onUpdate: ((Character) -> Character) -> Unit) {
    val saves = c.deathSaves
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Death Saving Throws", style = MaterialTheme.typography.titleMedium)
            Text("Successes: " + "●".repeat(saves.successes) + "○".repeat(3 - saves.successes.coerceAtMost(3)))
            Text("Failures:  " + "●".repeat(saves.failures) + "○".repeat(3 - saves.failures.coerceAtMost(3)))
            when {
                saves.isDead -> Text("${c.name} is dead.", fontWeight = FontWeight.Bold)
                saves.isStable -> Text("${c.name} is stable at 0 HP.", fontWeight = FontWeight.Bold)
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onUpdate { it.rollDeathSave(DeathSaveRoll.SUCCESS) } }, modifier = Modifier.weight(1f)) { Text("10+") }
                        OutlinedButton(onClick = { onUpdate { it.rollDeathSave(DeathSaveRoll.FAILURE) } }, modifier = Modifier.weight(1f)) { Text("Under 10") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onUpdate { it.rollDeathSave(DeathSaveRoll.NAT_20) } }, modifier = Modifier.weight(1f)) { Text("Natural 20") }
                        OutlinedButton(onClick = { onUpdate { it.rollDeathSave(DeathSaveRoll.NAT_1) } }, modifier = Modifier.weight(1f)) { Text("Natural 1") }
                    }
                }
            }
            if (saves.isDead) {
                TextButton(onClick = { onUpdate { it.copy(deathSaves = com.dndapp.core.DeathSaves()) } }) {
                    Text("Undo (revived by the DM)")
                }
            }
        }
    }
}

@Composable
private fun HitDieDialog(c: Character, onRoll: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    var rollText by remember { mutableStateOf("") }
    val dice = c.hitDicePools.keys.filter { c.hitDiceAvailable(it) > 0 }
    var die by remember { mutableStateOf(dice.firstOrNull() ?: c.primaryClass.hitDie) }
    val roll = rollText.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Spend a Hit Point Die") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dice.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        dice.forEach { d ->
                            FilterChip(selected = die == d, onClick = { die = d }, label = { Text("d$d (${c.hitDiceAvailable(d)} left)") })
                        }
                    }
                }
                Text("Roll your d$die and enter the result, or let the app roll. CON modifier is added for you.")
                NumberField(value = rollText, onValueChange = { rollText = it }, label = "d$die roll", modifier = Modifier.fillMaxWidth())
                OutlinedButton(onClick = { onRoll(Random.nextInt(1, die + 1), die) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Roll for me", textAlign = TextAlign.Center)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { roll?.let { onRoll(it, die) } }, enabled = roll != null && roll in 1..die) { Text("Use roll") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** 2024 conditions: tap to add or remove; tap a name to read what it does. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConditionsCard(c: Character, onUpdate: ((Character) -> Character) -> Unit, showMessage: (String) -> Unit) {
    var reading by remember { mutableStateOf<Condition?>(null) }
    val active = c.activeConditions
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Conditions", style = MaterialTheme.typography.titleMedium)
            Text("Tap to turn on or off. The rules for active conditions are listed below.", style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Condition.entries.forEach { cond ->
                    val set = cond in c.conditions
                    // Shown as on (but not removable) when it comes from another condition or 0 HP.
                    val implied = !set && cond in active
                    FilterChip(
                        selected = set || implied,
                        onClick = {
                            if (implied) {
                                reading = cond
                            } else {
                                val wasConcentrating = c.concentratingOn
                                val after = c.toggleCondition(cond)
                                onUpdate { it.toggleCondition(cond) }
                                if (wasConcentrating != null && after.concentratingOn == null) {
                                    showMessage("${cond.displayName}: concentration on $wasConcentrating ends.")
                                }
                            }
                        },
                        label = { Text(if (implied) "${cond.displayName} *" else cond.displayName) },
                    )
                }
            }
            if (active.any { it !in c.conditions }) {
                Text("* from another condition or from being at 0 HP", style = MaterialTheme.typography.bodySmall)
            }
            val reminders = c.conditionReminders()
            if (reminders.isNotEmpty()) {
                reminders.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
            }
            if (active.isNotEmpty()) {
                FlowRow {
                    active.sortedBy { it.ordinal }.forEach { cond ->
                        TextButton(onClick = { reading = cond }) { Text("${cond.displayName} rules") }
                    }
                }
            }
            if (c.conditions.isNotEmpty()) {
                TextButton(onClick = { onUpdate { it.copy(conditions = emptySet()) } }) { Text("Clear all") }
            }
        }
    }

    reading?.let { cond ->
        AlertDialog(
            onDismissRequest = { reading = null },
            title = { Text(cond.displayName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    cond.effects.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                }
            },
            confirmButton = { TextButton(onClick = { reading = null }) { Text("OK") } },
        )
    }
}
