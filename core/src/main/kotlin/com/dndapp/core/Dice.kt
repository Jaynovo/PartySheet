package com.dndapp.core

import kotlin.random.Random

/*
 * Dice: parsing expressions like "2d6 + 1d4 + 3" and rolling them.
 */

data class DiceTerm(val count: Int, val sides: Int) {
    override fun toString() = "${count}d$sides"
}

data class DiceExpression(val dice: List<DiceTerm>, val modifier: Int = 0) {
    val isEmpty: Boolean get() = dice.isEmpty() && modifier == 0

    operator fun plus(other: DiceExpression): DiceExpression = DiceExpression(dice + other.dice, modifier + other.modifier).merged()

    fun plusModifier(add: Int): DiceExpression = copy(modifier = modifier + add)

    /** Adds dice of the same size together: 1d6 + 2d6 = 3d6. */
    fun merged(): DiceExpression {
        val bySides = LinkedHashMap<Int, Int>()
        dice.forEach { bySides[it.sides] = (bySides[it.sides] ?: 0) + it.count }
        return copy(dice = bySides.filter { it.value > 0 }.map { DiceTerm(it.value, it.key) })
    }

    val minimum: Int get() = dice.sumOf { it.count } + modifier
    val maximum: Int get() = dice.sumOf { it.count * it.sides } + modifier

    override fun toString(): String {
        val d = dice.joinToString(" + ")
        return when {
            d.isEmpty() -> modifier.toString()
            modifier > 0 -> "$d + $modifier"
            modifier < 0 -> "$d − ${-modifier}"
            else -> d
        }
    }

    companion object {
        private val TERM = Regex("""([+\-−])?\s*(?:(\d*)\s*[dD]\s*(\d+)|(\d+))""")
        private val FIND = Regex("""\d*[dD]\d+(?:\s*[+\-−]\s*\d+(?![dD\d]))?""")

        /** Parses "2d6+3", "d20", "1d8 + 1d6 - 1". Returns null if the text isn't a dice expression. */
        fun parse(text: String): DiceExpression? {
            val s = text.trim()
            if (s.isEmpty()) return null
            val dice = mutableListOf<DiceTerm>()
            var mod = 0
            var pos = 0
            while (pos < s.length) {
                if (s[pos].isWhitespace()) { pos++; continue }
                val m = TERM.matchAt(s, pos) ?: return null
                if (m.value.isBlank()) return null
                val negative = m.groupValues[1] == "-" || m.groupValues[1] == "−"
                if (pos > 0 && m.groupValues[1].isEmpty()) return null
                if (m.groupValues[3].isNotEmpty()) {
                    val count = m.groupValues[2].ifEmpty { "1" }.toInt()
                    val sides = m.groupValues[3].toInt()
                    if (sides < 1 || count > 100 || negative) return null
                    if (count > 0) dice += DiceTerm(count, sides)
                } else {
                    val n = m.groupValues[4].toInt()
                    mod += if (negative) -n else n
                }
                pos = m.range.last + 1
            }
            return DiceExpression(dice, mod).merged().takeUnless { it.isEmpty }
        }

        /** The first dice expression in a piece of text ("deals 2d6 + 1 Fire damage" → 2d6 + 1). */
        fun find(text: String): DiceExpression? = FIND.find(text)?.let { parse(it.value) }

        fun of(count: Int, sides: Int, modifier: Int = 0) = DiceExpression(listOf(DiceTerm(count, sides)), modifier)
    }
}

data class DieResult(val sides: Int, val value: Int)

data class RollResult(
    val expression: DiceExpression,
    val dice: List<DieResult>,
    val modifier: Int,
    val total: Int,
) {
    /** e.g. "[4, 6] + 3". */
    fun breakdown(): String {
        val d = if (dice.isEmpty()) "" else dice.joinToString(", ", "[", "]") { it.value.toString() }
        return when {
            d.isEmpty() -> modifier.toString()
            modifier > 0 -> "$d + $modifier"
            modifier < 0 -> "$d − ${-modifier}"
            else -> d
        }
    }
}

/**
 * Rolls [expression]. A [critical] hit doubles the number of dice (2024 rules:
 * roll the damage dice twice). [minFace] treats lower results as that number
 * (Great Weapon Fighting: 1s and 2s count as 3).
 */
fun DiceExpression.roll(random: Random = Random.Default, critical: Boolean = false, minFace: Int = 1): RollResult {
    val results = dice.flatMap { term ->
        val n = if (critical) term.count * 2 else term.count
        List(n) { DieResult(term.sides, maxOf(random.nextInt(1, term.sides + 1), minOf(minFace, term.sides))) }
    }
    return RollResult(this, results, modifier, results.sumOf { it.value } + modifier)
}

enum class RollMode { NORMAL, ADVANTAGE, DISADVANTAGE }

data class D20Result(
    /** One die, or two with Advantage or Disadvantage. */
    val rolls: List<Int>,
    val kept: Int,
    val bonus: Int,
) {
    val total: Int get() = kept + bonus
    val isNat20: Boolean get() = kept == 20
    val isNat1: Boolean get() = kept == 1
}

fun rollD20(bonus: Int, mode: RollMode = RollMode.NORMAL, random: Random = Random.Default): D20Result {
    val first = random.nextInt(1, 21)
    if (mode == RollMode.NORMAL) return D20Result(listOf(first), first, bonus)
    val second = random.nextInt(1, 21)
    val kept = if (mode == RollMode.ADVANTAGE) maxOf(first, second) else minOf(first, second)
    return D20Result(listOf(first, second), kept, bonus)
}

// ---------------------------------------------------------------------------
// Spell dice
// ---------------------------------------------------------------------------

data class SpellDice(
    val dice: DiceExpression,
    /** "Fire damage", "healing", or "" if unknown. */
    val effect: String,
    /** True if the spell makes a spell attack roll. */
    val attackRoll: Boolean,
    /** Ability of the saving throw targets make, if any. */
    val save: Ability?,
    /** Extra info: darts, rays or beams to roll separately. */
    val notes: List<String>,
)

private val UPCAST = Regex("""(?:increases|increase) by (\d+)d(\d+) for each (?:spell )?slot level above (\d+)""", RegexOption.IGNORE_CASE)
private val CANTRIP = Regex("""increases by (\d+)d(\d+) when you reach levels? 5""", RegexOption.IGNORE_CASE)
private val MORE_THINGS = Regex("""(?:one more|one additional) (\w+) for each (?:spell )?slot level above (\d+)""", RegexOption.IGNORE_CASE)
private val BEAMS = Regex("""creates two beams at level 5""", RegexOption.IGNORE_CASE)
private val SAVE = Regex("""(Strength|Dexterity|Constitution|Intelligence|Wisdom|Charisma) saving throw""")
private val EFFECT = Regex("""\d+d\d+(?:\s*\+\s*\d+)?\s+(\w+) damage""")

/** Character level tier for cantrip damage: 1 at levels 1–4, 2 at 5–10, 3 at 11–16, 4 at 17+. */
fun cantripTier(level: Int): Int = when {
    level >= 17 -> 4
    level >= 11 -> 3
    level >= 5 -> 2
    else -> 1
}

/**
 * Works out what to roll for [spell] cast with a slot of [slotLevel], from the
 * spell's own "dice" field or its description: base dice, upcasting, cantrip
 * scaling and "plus your spellcasting ability modifier". Null if there's nothing to roll.
 */
fun Character.spellDice(spell: Spell, slotLevel: Int = spell.level): SpellDice? {
    val text = (spell.description + "\n" + spell.higherLevels).replace("**", "")
    val custom = spell.dice.takeIf { it.isNotBlank() }?.let { DiceExpression.parse(it) }
    var dice = custom ?: DiceExpression.find(spell.description.replace("**", "")) ?: return null
    val notes = mutableListOf<String>()

    if (custom == null) {
        if (spell.level == 0) {
            CANTRIP.find(text)?.let { m ->
                val extra = cantripTier(level) - 1
                if (extra > 0) dice += DiceExpression.of(m.groupValues[1].toInt() * extra, m.groupValues[2].toInt())
            }
            if (BEAMS.containsMatchIn(text)) {
                notes += "${cantripTier(level)} beams: roll the attack and damage for each one."
            }
        } else if (slotLevel > spell.level) {
            UPCAST.find(text)?.let { m ->
                val above = (slotLevel - m.groupValues[3].toInt()).coerceAtLeast(0)
                if (above > 0) dice += DiceExpression.of(m.groupValues[1].toInt() * above, m.groupValues[2].toInt())
            }
            MORE_THINGS.find(text)?.let { m ->
                val above = (slotLevel - m.groupValues[2].toInt()).coerceAtLeast(0)
                if (above > 0) notes += "$above more ${m.groupValues[1]}${if (above > 1 && !m.groupValues[1].endsWith("s")) "s" else ""} from the higher slot."
            }
        }
        if (text.contains("plus your spellcasting ability modifier", ignoreCase = true)) {
            characterClass.spellcastingAbility?.let { dice = dice.plusModifier(modifier(it)) }
        }
    }

    val healing = Regex("""regains? (?:a number of )?Hit Points""", RegexOption.IGNORE_CASE).containsMatchIn(text)
    val effect = when {
        healing -> "healing"
        else -> EFFECT.find(text)?.groupValues?.get(1)?.let { "$it damage" } ?: ""
    }
    val save = SAVE.find(text)?.groupValues?.get(1)?.let { name -> Ability.entries.first { it.fullName == name } }
    val attack = text.contains("spell attack", ignoreCase = true)
    return SpellDice(dice, effect, attack, save, notes)
}
