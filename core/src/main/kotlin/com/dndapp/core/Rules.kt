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

/** Saving throw proficiencies. Only the starting class gives them (2024 multiclassing). */
val Character.savingThrowProficiencies: Set<Ability> get() = classes.flatMap { it.savingThrows }.toSet()

fun Character.savingThrowBonus(ability: Ability): Int =
    modifier(ability) + (if (ability in savingThrowProficiencies) proficiencyBonus else 0) + itemSaveBonus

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

/**
 * 2024 exhaustion: speed reduced by 5 ft per level. Heavy armor without the Strength for it: −10 ft.
 * Grappled, Restrained and the like: 0.
 */
val Character.effectiveSpeed: Int
    get() = if (speedIsZero) 0 else (speed - 5 * exhaustion - if (armorSlowsYou) 10 else 0).coerceAtLeast(0)

/** Classes that cast spells (including Eldritch Knight / Arcane Trickster subclasses). */
val Character.spellcastingClasses: List<ClassLevel>
    get() = classes.filter { it.effectiveSpellAbility != null && it.effectiveCasterType != CasterType.NONE }

/** The first spellcasting class's ability, used where a spell doesn't say which class it's from. */
val Character.spellcastingAbility: Ability?
    get() = spellcastingClasses.firstOrNull()?.effectiveSpellAbility

/** Spellcasting ability for [spell]: its [Spell.sourceClass] if the character has that class. */
fun Character.spellcastingAbilityFor(spell: Spell?): Ability? =
    spell?.sourceClass?.takeIf { it.isNotBlank() }?.let { classNamed(it)?.effectiveSpellAbility } ?: spellcastingAbility

fun Character.spellSaveDc(ability: Ability): Int = 8 + proficiencyBonus + modifier(ability)
fun Character.spellAttackBonus(ability: Ability): Int = proficiencyBonus + modifier(ability)

val Character.spellSaveDc: Int? get() = spellcastingAbility?.let { spellSaveDc(it) }

val Character.spellAttackBonus: Int? get() = spellcastingAbility?.let { spellAttackBonus(it) }

// ---------------------------------------------------------------------------
// Hit points
// ---------------------------------------------------------------------------

/** 2024 fixed HP for one level after the first: half the die + 1, plus CON (minimum 1). */
fun fixedHpPerLevel(hitDie: Int, conScore: Int): Int = (hitDie / 2 + 1 + abilityModifier(conScore)).coerceAtLeast(1)

/**
 * Fixed-value HP: max hit die + CON for the very first level (of the starting
 * class), then the 2024 fixed value (die / 2 + 1) + CON for every other level
 * of every class. Minimum 1 HP per level.
 */
fun calculatedMaxHp(classes: List<ClassLevel>, conScore: Int): Int {
    if (classes.isEmpty()) return 1
    val con = abilityModifier(conScore)
    var total = 0
    classes.forEachIndexed { i, cl ->
        val levels = cl.level.coerceIn(1, 20)
        val fixed = fixedHpPerLevel(cl.hitDie, conScore)
        total += if (i == 0) (cl.hitDie + con).coerceAtLeast(1) + fixed * (levels - 1) else fixed * levels
    }
    return total
}

fun calculatedMaxHp(cls: ClassEntry, level: Int, conScore: Int): Int =
    calculatedMaxHp(listOf(cls.toClassLevel(level)), conScore)

/** Max HP from the rules, before any custom override. */
val Character.calculatedMaxHp: Int
    get() = (calculatedMaxHp(classes, abilities.con) + hpRollAdjustment + hpPerLevelBonus * level).coerceAtLeast(1)

val Character.maxHp: Int
    get() = maxHpOverride ?: calculatedMaxHp

/** Hit Point Dice per die size: 10 -> 5 for a level 5 Fighter. Classes with the same die share a pool. */
val Character.hitDicePools: Map<Int, Int>
    get() = classes.groupBy { it.hitDie }.mapValues { (_, cls) -> cls.sumOf { it.level } }.toSortedMap(reverseOrder())

fun Character.hitDiceAvailable(die: Int): Int =
    ((hitDicePools[die] ?: 0) - (spentHitDice[die] ?: 0)).coerceAtLeast(0)

val Character.hitDiceAvailable: Int get() = hitDicePools.keys.sumOf { hitDiceAvailable(it) }

/** "3 of 5 d10, 2 of 2 d6". */
val Character.hitDiceSummary: String
    get() = hitDicePools.entries.joinToString(", ") { (die, total) -> "${hitDiceAvailable(die)} of $total d$die" }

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

/** The biggest Hit Point Die size the character still has. */
val Character.bestAvailableHitDie: Int?
    get() = hitDicePools.keys.firstOrNull { hitDiceAvailable(it) > 0 }

/**
 * Spends one Hit Point Die of size [die] during a short rest. [roll] is the
 * die result; the character regains roll + CON modifier (minimum 1).
 */
fun Character.spendHitDie(roll: Int, die: Int = bestAvailableHitDie ?: primaryClass.hitDie): Character {
    if (hitDiceAvailable(die) <= 0 || currentHp >= maxHp) return this
    val gained = (roll.coerceIn(1, die) + modifier(Ability.CON)).coerceAtLeast(1)
    return copy(
        spentHitDice = spentHitDice + (die to (spentHitDice[die] ?: 0) + 1),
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
        spentHitDice = emptyMap(),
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

private fun fullTable(casterLevel: Int): List<Int> =
    if (casterLevel < 1) List(9) { 0 } else padTo9(FULL_CASTER_SLOTS[casterLevel.coerceAtMost(20) - 1])

/**
 * Maximum spell slots per spell level (index 0 = 1st level) for a single
 * class. In the 2024 rules Paladins and Rangers cast from level 1, and their
 * table equals the full caster table at half their level, rounded up; Eldritch
 * Knights and Arcane Tricksters (from level 3) use it at a third, rounded up.
 * Warlocks return all zeros: see [pactSlotCount].
 */
fun maxSpellSlots(casterType: CasterType, level: Int): List<Int> {
    val lvl = level.coerceIn(1, 20)
    return when (casterType) {
        CasterType.FULL -> fullTable(lvl)
        CasterType.HALF -> fullTable((lvl + 1) / 2)
        CasterType.THIRD -> if (lvl < 3) fullTable(0) else fullTable((lvl + 2) / 3)
        CasterType.NONE, CasterType.PACT -> List(9) { 0 }
    }
}

/**
 * 2024 multiclass spellcaster level: all levels of full casters, half (rounded
 * up) of Paladin and Ranger levels, a third (rounded down) of Eldritch Knight
 * and Arcane Trickster levels. Warlock levels don't count.
 */
fun multiclassCasterLevel(classes: List<ClassLevel>): Int = classes.sumOf {
    when (it.effectiveCasterType) {
        CasterType.FULL -> it.level
        CasterType.HALF -> (it.level + 1) / 2
        CasterType.THIRD -> it.level / 3
        CasterType.NONE, CasterType.PACT -> 0
    }
}

/**
 * Spell slots for a character's classes: a single spellcasting class uses its
 * own table; two or more combine on the Multiclass Spellcaster table.
 */
fun maxSpellSlots(classes: List<ClassLevel>): List<Int> {
    val casters = classes.filter { it.effectiveCasterType in setOf(CasterType.FULL, CasterType.HALF, CasterType.THIRD) }
    return when (casters.size) {
        0 -> List(9) { 0 }
        1 -> maxSpellSlots(casters[0].effectiveCasterType, casters[0].level)
        else -> fullTable(multiclassCasterLevel(casters))
    }
}

/** Highest spell level a class can prepare at [classLevel] (as if single-classed). 0: none. */
fun maxSpellLevelFor(casterType: CasterType, classLevel: Int): Int = when (casterType) {
    CasterType.PACT -> pactSlotLevel(classLevel)
    else -> maxSpellSlots(casterType, classLevel).indexOfLast { it > 0 } + 1
}

fun pactSlotCount(level: Int): Int = when (level.coerceIn(1, 20)) {
    1 -> 1
    in 2..10 -> 2
    in 11..16 -> 3
    else -> 4
}

fun pactSlotLevel(level: Int): Int = ((level.coerceIn(1, 20) + 1) / 2).coerceAtMost(5)

val Character.maxSpellSlots: List<Int> get() = maxSpellSlots(classes)

/** Levels in classes with Pact Magic (Warlock). */
val Character.pactCasterLevel: Int get() = classes.filter { it.effectiveCasterType == CasterType.PACT }.sumOf { it.level }

/** Has Pact Magic slots (possibly alongside regular slots when multiclassed). */
val Character.hasPactMagic: Boolean get() = pactCasterLevel > 0

/** Only Pact Magic: every leveled spell uses a Pact slot. */
val Character.isPactCaster: Boolean get() = hasPactMagic && maxSpellSlots.all { it == 0 }

val Character.pactSlotsMax: Int get() = if (hasPactMagic) pactSlotCount(pactCasterLevel) else 0

val Character.pactSlotsLevel: Int get() = if (hasPactMagic) pactSlotLevel(pactCasterLevel) else 0

fun Character.slotsRemaining(spellLevel: Int): Int {
    if (spellLevel !in 1..9) return 0
    return (maxSpellSlots[spellLevel - 1] - spellSlotsUsed.getOrElse(spellLevel - 1) { 0 }).coerceAtLeast(0)
}

val Character.pactSlotsRemaining: Int get() = (pactSlotsMax - pactSlotsUsed).coerceAtLeast(0)

/** Highest spell level this character has slots for. */
val Character.highestSlotLevel: Int
    get() = maxOf(pactSlotsLevel, maxSpellSlots.indexOfLast { it > 0 } + 1)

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
 * spells use a slot of [slotLevel]; with [usePactSlot] (always, for a
 * Warlock without other slots) they use a Pact Magic slot instead.
 * Returns null if no slot is available. Concentration spells replace the
 * current concentration.
 */
fun Character.castSpell(
    spell: Spell,
    slotLevel: Int = spell.level,
    asRitual: Boolean = false,
    usePactSlot: Boolean = isPactCaster,
): Character? {
    val afterSlot: Character = when {
        spell.level == 0 -> this
        asRitual && spell.ritual -> this
        usePactSlot -> if (spell.level <= pactSlotsLevel) expendPactSlot() else null
        slotLevel < spell.level -> null
        else -> expendSlot(slotLevel)
    } ?: return null
    return if (spell.concentration) afterSlot.copy(concentratingOn = spell.name) else afterSlot
}

/**
 * Moves a character saved before multiclassing (one `characterClass`, `level`
 * and `subclass`) into [Character.classes].
 */
fun Character.migrated(): Character {
    if (classes.isNotEmpty() && legacyClass == null && legacyHitDiceSpent == null) return this
    var c = this
    if (classes.isEmpty()) {
        val entry = legacyClass?.let { BuiltInClasses.named(it) } ?: BuiltInClasses.FIGHTER
        c = c.copy(classes = listOf(entry.toClassLevel(legacyLevel ?: 1, legacySubclass ?: "", first = true)))
    }
    val spent = legacyHitDiceSpent
    if (spent != null && spent > 0 && c.spentHitDice.isEmpty()) {
        c = c.copy(spentHitDice = mapOf(c.primaryClass.hitDie to spent))
    }
    return c.copy(legacyClass = null, legacySubclass = null, legacyLevel = null, legacyHitDiceSpent = null)
}

/** Keeps levels, slot usage and HP valid after a level or class change. */
fun Character.normalized(): Character {
    var c = migrated()
    // At most 20 character levels in total; drop extra levels from the last classes.
    var budget = 20
    val fixedClasses = c.classes.mapNotNull { cl ->
        val lvl = cl.level.coerceIn(1, 20).coerceAtMost(budget)
        budget -= lvl
        if (lvl <= 0) null else cl.copy(level = lvl)
    }
    c = c.copy(classes = fixedClasses.ifEmpty { listOf(BuiltInClasses.FIGHTER.toClassLevel()) })
    val max = c.maxSpellSlots
    val used = List(9) { i -> c.spellSlotsUsed.getOrElse(i) { 0 }.coerceIn(0, max[i]) }
    val pools = c.hitDicePools
    return c.copy(
        spellSlotsUsed = used,
        pactSlotsUsed = c.pactSlotsUsed.coerceIn(0, c.pactSlotsMax),
        spentHitDice = c.spentHitDice.filterKeys { it in pools }.mapValues { (die, n) -> n.coerceIn(0, pools[die] ?: 0) }
            .filterValues { it > 0 },
        currentHp = c.currentHp.coerceIn(0, c.maxHp),
        exhaustion = c.exhaustion.coerceIn(0, 6),
    )
}
