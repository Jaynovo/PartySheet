package com.dndapp.core

/*
 * Weapon attacks under the 2024 rules: attack bonus = ability modifier +
 * Proficiency Bonus (if trained) + magic bonus; damage = weapon dice + the
 * same ability modifier + magic bonus. Class features and fighting styles that
 * change the numbers are applied here.
 */

data class Attack(
    val name: String,
    /** The inventory item, or null for an Unarmed Strike. */
    val itemId: String?,
    val ability: Ability,
    val toHit: Int,
    val damage: DiceExpression,
    /** Two-handed damage for Versatile weapons. */
    val versatileDamage: DiceExpression?,
    val damageType: String,
    /** Extra damage on a hit, e.g. "2d6 Fire" from a magic weapon. */
    val extraDamage: DiceExpression?,
    val extraDamageText: String,
    val ranged: Boolean,
    val range: String,
    val proficient: Boolean,
    val notes: List<String>,
    /** Rogue Sneak Attack dice (d6) this weapon can add once per turn; 0 if none. */
    val sneakAttackDice: Int = 0,
    /** Barbarian Rage damage bonus this attack gets while raging; 0 if none. */
    val rageDamage: Int = 0,
    /** Great Weapon Fighting: treat 1s and 2s on damage dice as 3s. */
    val greatWeaponFighting: Boolean = false,
)

private fun Character.hasFeatNamed(vararg names: String): Boolean =
    feats.any { f -> names.any { f.trim().equals(it, ignoreCase = true) } }

/** 2024 Monk Martial Arts die: d6, d8 at 5, d10 at 11, d12 at 17. */
fun martialArtsDie(level: Int): Int = when {
    level >= 17 -> 12
    level >= 11 -> 10
    level >= 5 -> 8
    else -> 6
}

/** 2024 Barbarian Rage damage: +2, +3 at 9, +4 at 16. */
fun rageDamageBonus(level: Int): Int = when {
    level >= 16 -> 4
    level >= 9 -> 3
    else -> 2
}

/** 2024 Rogue Sneak Attack: 1d6 at level 1, +1d6 every odd level. */
fun sneakAttackDice(level: Int): Int = (level.coerceIn(1, 20) + 1) / 2

/** Monk weapons (2024): Simple Melee weapons and Martial Melee weapons with the Light property. */
fun isMonkWeapon(item: Item): Boolean =
    item.kind == ItemKind.WEAPON && !item.ranged &&
        (item.weaponCategory == WeaponCategory.SIMPLE || item.isLight)

/** Martial Arts works only with no armor and no shield. */
private val Character.canUseMartialArts: Boolean
    get() = characterClass == CharacterClass.MONK && wornArmor == null && heldShield == null

fun Character.attackFor(item: Item): Attack {
    val str = modifier(Ability.STR)
    val dex = modifier(Ability.DEX)
    val notes = mutableListOf<String>()
    val monk = canUseMartialArts && isMonkWeapon(item)

    val ability = when {
        item.ranged -> Ability.DEX
        item.isFinesse || monk -> if (dex > str) Ability.DEX else Ability.STR
        else -> Ability.STR
    }
    val mod = modifier(ability)
    val proficient = isProficientWith(item)
    val magic = if (item.isActive || !item.requiresAttunement) item.magicBonus else 0
    if (item.requiresAttunement && !item.attuned && item.magicBonus != 0) notes += "Not attuned: no magic bonus."

    var toHit = mod + magic + if (proficient) proficiencyBonus else 0
    if (!proficient) notes += "Not proficient: no Proficiency Bonus to hit."
    if (item.ranged && hasFeatNamed("Archery")) {
        toHit += 2
        notes += "Archery +2 to hit."
    }

    var damageBonus = mod + magic
    if (!item.ranged && !item.isTwoHanded && hasFeatNamed("Dueling")) {
        damageBonus += 2
        notes += "Dueling +2 damage when it's your only weapon, held in one hand."
    }

    var dice = DiceExpression.parse(item.damage) ?: DiceExpression.of(1, 1)
    if (monk) {
        val ma = martialArtsDie(level)
        val single = dice.dice.singleOrNull()
        if (single == null || (single.count == 1 && single.sides < ma)) {
            dice = DiceExpression.of(1, ma)
            notes += "Martial Arts die d$ma."
        }
    }
    val versatile = DiceExpression.parse(item.versatileDamage)?.takeIf { item.has("Versatile") }

    val extraParts = item.extraDamage.trim()
    val extraDice = DiceExpression.find(extraParts)

    val sneak = if (characterClass == CharacterClass.ROGUE && (item.isFinesse || item.ranged)) sneakAttackDice(level) else 0
    val rage = if (characterClass == CharacterClass.BARBARIAN && ability == Ability.STR) rageDamageBonus(level) else 0
    val gwf = !item.ranged && (item.isTwoHanded || versatile != null) && hasFeatNamed("Great Weapon Fighting")

    return Attack(
        name = item.name,
        itemId = item.id,
        ability = ability,
        toHit = toHit,
        damage = dice.plusModifier(damageBonus),
        versatileDamage = versatile?.plusModifier(damageBonus),
        damageType = item.damageType,
        extraDamage = extraDice,
        extraDamageText = extraParts,
        ranged = item.ranged,
        range = item.range,
        proficient = proficient,
        notes = notes,
        sneakAttackDice = sneak,
        rageDamage = rage,
        greatWeaponFighting = gwf,
    )
}

/**
 * 2024 Unarmed Strike: Strength + Proficiency Bonus to hit, 1 + Strength
 * Bludgeoning damage. Monks use Dexterity if it's higher and roll their Martial Arts die.
 */
fun Character.unarmedStrike(): Attack {
    val monk = characterClass == CharacterClass.MONK && canUseMartialArts
    val ability = if (monk && modifier(Ability.DEX) > modifier(Ability.STR)) Ability.DEX else Ability.STR
    val mod = modifier(ability)
    val damage = if (monk) DiceExpression.of(1, martialArtsDie(level), mod) else DiceExpression(emptyList(), (1 + mod).coerceAtLeast(0))
    return Attack(
        name = "Unarmed Strike",
        itemId = null,
        ability = ability,
        toHit = mod + proficiencyBonus,
        damage = damage,
        versatileDamage = null,
        damageType = "Bludgeoning",
        extraDamage = null,
        extraDamageText = "",
        ranged = false,
        range = "",
        proficient = true,
        notes = if (monk) listOf("Martial Arts die d${martialArtsDie(level)}.") else emptyList(),
        rageDamage = if (characterClass == CharacterClass.BARBARIAN && ability == Ability.STR) rageDamageBonus(level) else 0,
    )
}

/** Equipped weapons, then the Unarmed Strike. */
val Character.attacks: List<Attack>
    get() = inventory.filter { it.kind == ItemKind.WEAPON && it.equipped && !it.needsBaseItem }.map { attackFor(it) } +
        unarmedStrike()
