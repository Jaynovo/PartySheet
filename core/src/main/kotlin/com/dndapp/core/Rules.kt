package com.dndapp.core

/*
 * Rules from the 2024 Player's Handbook (D&D 5th edition, 2024 revision).
 * Everything here is pure functions on [Character], so it can be unit tested
 * without Android.
 */

fun abilityModifier(score: Int): Int = Math.floorDiv(score - 10, 2)

fun proficiencyBonus(level: Int): Int = 2 + (level.coerceIn(1, 20) - 1) / 4

fun formatModifier(mod: Int): String = if (mod >= 0) "+$mod" else "$mod"

// ---------------------------------------------------------------------------
// Derived stats
// ---------------------------------------------------------------------------

val Character.proficiencyBonus: Int get() = proficiencyBonus(level)

fun Character.modifier(ability: Ability): Int = abilities.modifier(ability)

fun Character.savingThrowBonus(ability: Ability): Int =
    modifier(ability) + (if (ability in characterClass.savingThrows) proficiencyBonus else 0) + itemSaveBonus

fun Character.skillBonus(skill: Skill): Int {
    val prof = when (skill) {
        in expertise -> proficiencyBonus * 2
        in skillProficiencies -> proficiencyBonus
        else -> 0
    }
    return modifier(skill.ability) + prof
}

val Character.initiative: Int get() = modifier(Ability.DEX)

val Character.passivePerception: Int get() = 10 + skillBonus(Skill.PERCEPTION)

/** 2024 exhaustion: -2 per level to every D20 Test. */
val Character.d20Penalty: Int get() = -2 * exhaustion

/** 2024 exhaustion: speed reduced by 5 ft per level. Heavy armor without the Strength for it: −10 ft. */
val Character.effectiveSpeed: Int
    get() = (speed - 5 * exhaustion - if (armorSlowsYou) 10 else 0).coerceAtLeast(0)

val Character.spellSaveDc: Int?
    get() = characterClass.spellcastingAbility?.let { 8 + proficiencyBonus + modifier(it) }

val Character.spellAttackBonus: Int?
    get() = characterClass.spellcastingAbility?.let { proficiencyBonus + modifier(it) }

// ---------------------------------------------------------------------------
// Hit points
// ---------------------------------------------------------------------------

/**
 * Fixed-value HP: max hit die + CON at level 1, then the 2024 fixed value
 * (die / 2 + 1) + CON per level after that. Minimum 1 HP per level.
 */
fun calculatedMaxHp(characterClass: CharacterClass, level: Int, conScore: Int): Int {
    val con = abilityModifier(conScore)
    val die = characterClass.hitDie
    val first = (die + con).coerceAtLeast(1)
    val perLevel = (die / 2 + 1 + con).coerceAtLeast(1)
    return first + perLevel * (level.coerceIn(1, 20) - 1)
}

val Character.maxHp: Int
    get() = maxHpOverride ?: calculatedMaxHp(characterClass, level, abilities.con)

val Character.hitDiceAvailable: Int get() = (level - hitDiceSpent).coerceAtLeast(0)

val Character.isDying: Boolean get() = currentHp == 0 && !deathSaves.isStable && !deathSaves.isDead

data class DamageResult(
    val character: Character,
    /** DC of the Constitution save to keep concentration, if the character was concentrating. */
    val concentrationSaveDc: Int? = null,
    /** True if this damage killed the character outright (massive damage). */
    val instantDeath: Boolean = false,
)

/** 2024 concentration DC: 10 or half the damage, whichever is higher, max 30. */
fun concentrationDc(damage: Int): Int = (damage / 2).coerceIn(10, 30)

fun Character.takeDamage(amount: Int, critical: Boolean = false): DamageResult {
    if (amount <= 0) return DamageResult(this)
    val absorbed = minOf(tempHp, amount)
    val remaining = amount - absorbed
    var c = copy(tempHp = tempHp - absorbed)
    var instantDeath = false

    if (remaining > 0) {
        if (currentHp == 0) {
            // Damage at 0 HP: one failed death save (two on a critical hit),
            // or death if it equals or exceeds max HP.
            if (remaining >= maxHp) {
                instantDeath = true
                c = c.copy(deathSaves = DeathSaves(failures = 3))
            } else {
                val fails = (deathSaves.failures + if (critical) 2 else 1).coerceAtMost(3)
                c = c.copy(deathSaves = DeathSaves(successes = 0, failures = fails))
            }
        } else if (remaining >= currentHp) {
            val overflow = remaining - currentHp
            c = c.copy(currentHp = 0, deathSaves = DeathSaves())
            if (overflow >= maxHp) {
                instantDeath = true
                c = c.copy(deathSaves = DeathSaves(failures = 3))
            }
        } else {
            c = c.copy(currentHp = currentHp - remaining)
        }
    }

    val wasConcentrating = concentratingOn != null
    // Dropping to 0 HP makes you Incapacitated, which ends concentration.
    if (wasConcentrating && c.currentHp == 0) c = c.copy(concentratingOn = null)
    val dc = if (wasConcentrating && c.concentratingOn != null) concentrationDc(amount) else null
    return DamageResult(c, dc, instantDeath)
}

fun Character.heal(amount: Int): Character {
    if (amount <= 0 || deathSaves.isDead) return this
    val healed = (currentHp + amount).coerceAtMost(maxHp)
    return copy(
        currentHp = healed,
        deathSaves = if (currentHp == 0) DeathSaves() else deathSaves,
    )
}

/** Temporary HP don't stack: keep whichever is higher. */
fun Character.grantTempHp(amount: Int): Character =
    copy(tempHp = maxOf(tempHp, amount.coerceAtLeast(0)))

fun Character.clearTempHp(): Character = copy(tempHp = 0)

/** Sets current HP directly (clamped to 0..max). */
fun Character.setCurrentHp(value: Int): Character = copy(currentHp = value.coerceIn(0, maxHp))

enum class DeathSaveRoll { SUCCESS, FAILURE, NAT_20, NAT_1 }

fun Character.rollDeathSave(roll: DeathSaveRoll): Character {
    if (currentHp > 0 || deathSaves.isDead || deathSaves.isStable) return this
    return when (roll) {
        DeathSaveRoll.NAT_20 -> copy(currentHp = 1, deathSaves = DeathSaves())
        DeathSaveRoll.SUCCESS -> copy(deathSaves = deathSaves.copy(successes = deathSaves.successes + 1))
        DeathSaveRoll.FAILURE -> copy(deathSaves = deathSaves.copy(failures = deathSaves.failures + 1))
        DeathSaveRoll.NAT_1 -> copy(deathSaves = deathSaves.copy(failures = (deathSaves.failures + 2).coerceAtMost(3)))
    }
}

/**
 * Spends one Hit Point Die during a short rest. [roll] is the die result;
 * the character regains roll + CON modifier (minimum 1).
 */
fun Character.spendHitDie(roll: Int): Character {
    if (hitDiceAvailable <= 0 || currentHp >= maxHp) return this
    val gained = (roll.coerceIn(1, characterClass.hitDie) + modifier(Ability.CON)).coerceAtLeast(1)
    return copy(
        hitDiceSpent = hitDiceSpent + 1,
        currentHp = (currentHp + gained).coerceAtMost(maxHp),
    )
}

// ---------------------------------------------------------------------------
// Rests
// ---------------------------------------------------------------------------

/** Short rest: Warlock Pact Magic slots come back. Hit dice are spent separately. */
fun Character.shortRest(): Character = copy(pactSlotsUsed = 0)

/**
 * 2024 long rest: regain all HP and all spent Hit Point Dice, all spell slots,
 * lose temporary HP, and reduce exhaustion by 1.
 */
fun Character.longRest(): Character {
    if (deathSaves.isDead) return this
    return copy(
        currentHp = maxHp,
        tempHp = 0,
        hitDiceSpent = 0,
        deathSaves = DeathSaves(),
        spellSlotsUsed = List(9) { 0 },
        pactSlotsUsed = 0,
        exhaustion = (exhaustion - 1).coerceAtLeast(0),
    )
}

// ---------------------------------------------------------------------------
// Spell slots
// ---------------------------------------------------------------------------

private val FULL_CASTER_SLOTS: List<List<Int>> = listOf(
    listOf(2),
    listOf(3),
    listOf(4, 2),
    listOf(4, 3),
    listOf(4, 3, 2),
    listOf(4, 3, 3),
    listOf(4, 3, 3, 1),
    listOf(4, 3, 3, 2),
    listOf(4, 3, 3, 3, 1),
    listOf(4, 3, 3, 3, 2),
    listOf(4, 3, 3, 3, 2, 1),
    listOf(4, 3, 3, 3, 2, 1),
    listOf(4, 3, 3, 3, 2, 1, 1),
    listOf(4, 3, 3, 3, 2, 1, 1),
    listOf(4, 3, 3, 3, 2, 1, 1, 1),
    listOf(4, 3, 3, 3, 2, 1, 1, 1),
    listOf(4, 3, 3, 3, 2, 1, 1, 1, 1),
    listOf(4, 3, 3, 3, 3, 1, 1, 1, 1),
    listOf(4, 3, 3, 3, 3, 2, 1, 1, 1),
    listOf(4, 3, 3, 3, 3, 2, 2, 1, 1),
)

private fun padTo9(slots: List<Int>): List<Int> = slots + List(9 - slots.size) { 0 }

/**
 * Maximum spell slots per spell level (index 0 = 1st level). In the 2024 rules
 * Paladins and Rangers cast from level 1, and their table equals the full
 * caster table at half their level, rounded up. Warlocks return all zeros:
 * see [pactSlotCount].
 */
fun maxSpellSlots(casterType: CasterType, level: Int): List<Int> {
    val lvl = level.coerceIn(1, 20)
    return when (casterType) {
        CasterType.FULL -> padTo9(FULL_CASTER_SLOTS[lvl - 1])
        CasterType.HALF -> padTo9(FULL_CASTER_SLOTS[(lvl + 1) / 2 - 1])
        CasterType.NONE, CasterType.PACT -> List(9) { 0 }
    }
}

fun pactSlotCount(level: Int): Int = when (level.coerceIn(1, 20)) {
    1 -> 1
    in 2..10 -> 2
    in 11..16 -> 3
    else -> 4
}

fun pactSlotLevel(level: Int): Int = ((level.coerceIn(1, 20) + 1) / 2).coerceAtMost(5)

val Character.maxSpellSlots: List<Int> get() = maxSpellSlots(characterClass.casterType, level)

val Character.isPactCaster: Boolean get() = characterClass.casterType == CasterType.PACT

val Character.pactSlotsMax: Int get() = if (isPactCaster) pactSlotCount(level) else 0

val Character.pactSlotsLevel: Int get() = if (isPactCaster) pactSlotLevel(level) else 0

fun Character.slotsRemaining(spellLevel: Int): Int {
    if (spellLevel !in 1..9) return 0
    return (maxSpellSlots[spellLevel - 1] - spellSlotsUsed.getOrElse(spellLevel - 1) { 0 }).coerceAtLeast(0)
}

val Character.pactSlotsRemaining: Int get() = (pactSlotsMax - pactSlotsUsed).coerceAtLeast(0)

/** Highest spell level this character has slots for. */
val Character.highestSlotLevel: Int
    get() = if (isPactCaster) pactSlotsLevel else maxSpellSlots.indexOfLast { it > 0 } + 1

fun Character.expendSlot(spellLevel: Int): Character? {
    if (slotsRemaining(spellLevel) <= 0) return null
    val used = spellSlotsUsed.toMutableList().also { it[spellLevel - 1] += 1 }
    return copy(spellSlotsUsed = used)
}

fun Character.restoreSlot(spellLevel: Int): Character {
    if (spellLevel !in 1..9) return this
    val current = spellSlotsUsed.getOrElse(spellLevel - 1) { 0 }
    if (current <= 0) return this
    val used = spellSlotsUsed.toMutableList().also { it[spellLevel - 1] = current - 1 }
    return copy(spellSlotsUsed = used)
}

fun Character.expendPactSlot(): Character? =
    if (pactSlotsRemaining > 0) copy(pactSlotsUsed = pactSlotsUsed + 1) else null

fun Character.restorePactSlot(): Character =
    copy(pactSlotsUsed = (pactSlotsUsed - 1).coerceAtLeast(0))

/**
 * Casts [spell]. Cantrips and rituals cast as rituals cost nothing. Leveled
 * spells use a slot of [slotLevel] (Warlocks always use a Pact Magic slot).
 * Returns null if no slot is available. Concentration spells replace the
 * current concentration.
 */
fun Character.castSpell(spell: Spell, slotLevel: Int = spell.level, asRitual: Boolean = false): Character? {
    val afterSlot: Character = when {
        spell.level == 0 -> this
        asRitual && spell.ritual -> this
        isPactCaster -> if (spell.level <= pactSlotsLevel) expendPactSlot() else null
        slotLevel < spell.level -> null
        else -> expendSlot(slotLevel)
    } ?: return null
    return if (spell.concentration) afterSlot.copy(concentratingOn = spell.name) else afterSlot
}

/** Keeps slot usage valid after a level or class change. */
fun Character.normalized(): Character {
    val max = maxSpellSlots
    val used = List(9) { i -> spellSlotsUsed.getOrElse(i) { 0 }.coerceIn(0, max[i]) }
    return copy(
        level = level.coerceIn(1, 20),
        spellSlotsUsed = used,
        pactSlotsUsed = pactSlotsUsed.coerceIn(0, pactSlotsMax),
        hitDiceSpent = hitDiceSpent.coerceIn(0, level),
        currentHp = currentHp.coerceIn(0, maxHp),
        exhaustion = exhaustion.coerceIn(0, 6),
    )
}
