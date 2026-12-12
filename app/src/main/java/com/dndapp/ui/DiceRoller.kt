package com.dndapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dndapp.core.Attack
import com.dndapp.core.Character
import com.dndapp.core.D20Result
import com.dndapp.core.DiceExpression
import com.dndapp.core.RollMode
import com.dndapp.core.RollResult
import com.dndapp.core.Spell
import com.dndapp.core.d20Penalty
import com.dndapp.core.formatModifier
import com.dndapp.core.highestSlotLevel
import com.dndapp.core.roll
import com.dndapp.core.rollD20
import com.dndapp.core.spellAttackBonus
import com.dndapp.core.spellcastingAbilityFor
import com.dndapp.core.spellDice
import com.dndapp.core.spellSaveDc

/** One line of damage dice in a roll: label, what was rolled and the total. */
private data class RolledPart(val label: String, val result: RollResult)

@Composable
private fun RollModeChips(mode: RollMode, onChange: (RollMode) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = mode == RollMode.ADVANTAGE,
            onClick = { onChange(if (mode == RollMode.ADVANTAGE) RollMode.NORMAL else RollMode.ADVANTAGE) },
            label = { Text("Advantage") },
        )
        FilterChip(
            selected = mode == RollMode.DISADVANTAGE,
            onClick = { onChange(if (mode == RollMode.DISADVANTAGE) RollMode.NORMAL else RollMode.DISADVANTAGE) },
            label = { Text("Disadvantage") },
        )
    }
}

@Composable
private fun D20Card(label: String, r: D20Result) {
    val color = when {
        r.isNat20 -> MaterialTheme.colorScheme.primaryContainer
        r.isNat1 -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = color)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelLarge)
                val dice = if (r.rolls.size > 1) r.rolls.joinToString(" / ") + " → ${r.kept}" else r.kept.toString()
                Text("d20: $dice ${formatModifier(r.bonus)}", style = MaterialTheme.typography.bodySmall)
                if (r.isNat20) Text("Natural 20! A critical hit.", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                if (r.isNat1) Text("Natural 1: a miss.", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            }
            Text(r.total.toString(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DamageCard(label: String, parts: List<RolledPart>) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelLarge)
                parts.forEach { p ->
                    Text("${p.label}: ${p.result.breakdown()} = ${p.result.total}", style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(parts.sumOf { it.result.total }.toString(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        }
    }
}

/** Rolls to hit and for damage with a weapon or Unarmed Strike. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttackRollDialog(c: Character, attack: Attack, onDismiss: () -> Unit) {
    var mode by remember { mutableStateOf(RollMode.NORMAL) }
    var twoHanded by remember { mutableStateOf(false) }
    var critical by remember { mutableStateOf(false) }
    var sneak by remember { mutableStateOf(false) }
    var raging by remember { mutableStateOf(false) }
    var hit by remember { mutableStateOf<D20Result?>(null) }
    var damage by remember { mutableStateOf<List<RolledPart>?>(null) }
    val toHit = attack.toHit + c.d20Penalty

    fun rollDamage() {
        val base = if (twoHanded && attack.versatileDamage != null) attack.versatileDamage!! else attack.damage
        val rage = if (raging) attack.rageDamage else 0
        val weapon = base.plusModifier(rage).roll(critical = critical, minFace = if (attack.greatWeaponFighting) 3 else 1)
        damage = buildList {
            add(RolledPart(attack.name + if (attack.damageType.isNotBlank()) " (${attack.damageType})" else "", weapon))
            attack.extraDamage?.let { add(RolledPart(attack.extraDamageText, it.roll(critical = critical))) }
            if (sneak && attack.sneakAttackDice > 0) {
                add(RolledPart("Sneak Attack", DiceExpression.of(attack.sneakAttackDice, 6).roll(critical = critical)))
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(attack.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${formatModifier(toHit)} to hit · ${attack.damage} ${attack.damageType}".trim() +
                        if (c.d20Penalty != 0) " (includes ${c.d20Penalty} from Exhaustion)" else "",
                    style = MaterialTheme.typography.bodyMedium,
                )
                attack.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                RollModeChips(mode) { mode = it }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (attack.versatileDamage != null) {
                        FilterChip(selected = twoHanded, onClick = { twoHanded = !twoHanded }, label = { Text("Two hands (${attack.versatileDamage})") })
                    }
                    if (attack.sneakAttackDice > 0) {
                        FilterChip(selected = sneak, onClick = { sneak = !sneak }, label = { Text("Sneak Attack ${attack.sneakAttackDice}d6") })
                    }
                    if (attack.rageDamage > 0) {
                        FilterChip(selected = raging, onClick = { raging = !raging }, label = { Text("Raging +${attack.rageDamage}") })
                    }
                    FilterChip(selected = critical, onClick = { critical = !critical }, label = { Text("Critical hit") })
                }
                if (attack.greatWeaponFighting) {
                    Text("Great Weapon Fighting: 1s and 2s count as 3s.", style = MaterialTheme.typography.bodySmall)
                }
                hit?.let { D20Card("To hit", it) }
                damage?.let { DamageCard(if (critical) "Damage (critical)" else "Damage", it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = {
                        val r = rollD20(toHit, mode)
                        hit = r
                        critical = r.isNat20
                        damage = null
                    }, modifier = Modifier.weight(1f)) { Text("Roll to hit") }
                    FilledTonalButton(onClick = ::rollDamage, modifier = Modifier.weight(1f)) { Text("Roll damage") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/** Rolls a spell's attack and its damage or healing dice, for the slot level the player picks. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpellRollDialog(c: Character, spell: Spell, onDismiss: () -> Unit) {
    var slot by remember { mutableIntStateOf(spell.level) }
    var mode by remember { mutableStateOf(RollMode.NORMAL) }
    var critical by remember { mutableStateOf(false) }
    var hit by remember { mutableStateOf<D20Result?>(null) }
    var result by remember { mutableStateOf<List<RolledPart>?>(null) }
    val dice = c.spellDice(spell, slot)
    val maxSlot = maxOf(spell.level, c.highestSlotLevel)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Roll ${spell.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (spell.level > 0 && maxSlot > spell.level) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Slot level", modifier = Modifier.weight(1f))
                        Stepper(value = slot, onChange = { slot = it; result = null }, range = spell.level..maxSlot, display = { ordinal(it) })
                    }
                }
                if (dice == null) {
                    Text(
                        "No dice found in this spell's text. Edit the spell and fill in \"Dice to roll\" to roll it here.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Text("${dice.dice} ${dice.effect}".trim(), style = MaterialTheme.typography.titleMedium)
                    dice.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                    val castingAbility = c.spellcastingAbilityFor(spell)
                    val dc = castingAbility?.let { c.spellSaveDc(it) }
                    if (dice.save != null && dc != null) {
                        Text("Targets make a DC $dc ${dice.save!!.fullName} saving throw.", style = MaterialTheme.typography.bodySmall)
                    }
                    val atk = castingAbility?.let { c.spellAttackBonus(it) }
                    if (dice.attackRoll && atk != null) {
                        RollModeChips(mode) { mode = it }
                        hit?.let { D20Card("Spell attack", it) }
                    }
                    if (dice.effect != "healing") {
                        FilterChip(selected = critical, onClick = { critical = !critical }, label = { Text("Critical hit") })
                    }
                    result?.let { DamageCard(if (dice.effect == "healing") "Healing" else if (critical) "Damage (critical)" else "Damage", it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (dice.attackRoll && atk != null) {
                            FilledTonalButton(onClick = {
                                val r = rollD20(atk + c.d20Penalty, mode)
                                hit = r
                                critical = r.isNat20
                                result = null
                            }, modifier = Modifier.weight(1f)) { Text("Roll attack") }
                        }
                        FilledTonalButton(onClick = {
                            result = listOf(RolledPart(dice.dice.toString(), dice.dice.roll(critical = critical && dice.effect != "healing")))
                        }, modifier = Modifier.weight(1f)) { Text(if (dice.effect == "healing") "Roll healing" else "Roll damage") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/** A free dice tray: tap dice to build an expression, or type one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiceTrayDialog(onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("1d20") }
    var result by remember { mutableStateOf<RollResult?>(null) }
    val expr = DiceExpression.parse(text)

    fun add(sides: Int) {
        val current = DiceExpression.parse(text)
        text = (current?.plus(DiceExpression.of(1, sides)) ?: DiceExpression.of(1, sides)).toString().replace("−", "-")
        result = null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Roll dice") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(4, 6, 8, 10, 12, 20, 100).forEach { sides ->
                        OutlinedButton(onClick = { add(sides) }) { Text("d$sides") }
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; result = null },
                    label = { Text("Dice, e.g. 2d6 + 3") },
                    singleLine = true,
                    isError = text.isNotBlank() && expr == null,
                    modifier = Modifier.fillMaxWidth(),
                )
                result?.let { DamageCard("Result", listOf(RolledPart(it.expression.toString(), it))) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { text = ""; result = null }) { Text("Clear") }
                    FilledTonalButton(onClick = { result = expr?.roll() }, enabled = expr != null, modifier = Modifier.weight(1f)) { Text("Roll") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
