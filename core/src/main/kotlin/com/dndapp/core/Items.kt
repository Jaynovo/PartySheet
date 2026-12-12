package com.dndapp.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

/*
 * Equipment: weapons, armor, shields and everything else (magic rings, potions,
 * wondrous items). The same [Item] shape is used in a character's inventory and
 * in content packs, so a DM can send a pack file with loot and players add the
 * items straight to their sheet.
 */

@Serializable
enum class ItemKind(val displayName: String) {
    @SerialName("weapon") WEAPON("Weapon"),
    @SerialName("armor") ARMOR("Armor"),
    @SerialName("shield") SHIELD("Shield"),
    @SerialName("gear") GEAR("Other"),
}

@Serializable
enum class WeaponCategory(val displayName: String) {
    @SerialName("simple") SIMPLE("Simple"),
    @SerialName("martial") MARTIAL("Martial"),
}

@Serializable
enum class ArmorCategory(val displayName: String) {
    @SerialName("light") LIGHT("Light"),
    @SerialName("medium") MEDIUM("Medium"),
    @SerialName("heavy") HEAVY("Heavy"),
}

/** Weapon and armor training (2024 PHB). */
@Serializable
enum class Training(val displayName: String) {
    SIMPLE_WEAPONS("Simple weapons"),
    MARTIAL_WEAPONS("Martial weapons"),
    LIGHT_ARMOR("Light armor"),
    MEDIUM_ARMOR("Medium armor"),
    HEAVY_ARMOR("Heavy armor"),
    SHIELDS("Shields"),
}

@Serializable
data class Item(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val kind: ItemKind = ItemKind.GEAR,
    val quantity: Int = 1,
    /** Worn or in hand. Only equipped items count for AC and show up as attacks. */
    val equipped: Boolean = false,
    val attuned: Boolean = false,
    val requiresAttunement: Boolean = false,
    val rarity: String = "",
    val description: String = "",
    val weight: Double = 0.0,
    val cost: String = "",
    /** +1/+2/+3: to attack and damage rolls for weapons, to AC for armor and shields. */
    val magicBonus: Int = 0,

    // Weapons
    val weaponCategory: WeaponCategory = WeaponCategory.SIMPLE,
    val ranged: Boolean = false,
    /** Damage dice, e.g. "1d8". */
    val damage: String = "",
    val damageType: String = "",
    /** Two-handed damage for Versatile weapons, e.g. "1d10". */
    val versatileDamage: String = "",
    /** Finesse, Light, Heavy, Thrown, Two-Handed, Versatile, Reach, Ammunition, Loading. */
    val properties: List<String> = emptyList(),
    val mastery: String = "",
    /** Normal/long range, e.g. "80/320 ft". */
    val range: String = "",
    /** Extra damage on a hit, e.g. "2d6 Fire". Rolled with the weapon's damage. */
    val extraDamage: String = "",

    // Armor and shields
    val armorCategory: ArmorCategory = ArmorCategory.LIGHT,
    /** Armor: base AC (e.g. 16 for Chain Mail). Shield: its AC bonus (2). */
    val baseAc: Int = 0,
    val strengthRequirement: Int = 0,
    val stealthDisadvantage: Boolean = false,

    // Anything
    /** Bonus to AC while equipped (and attuned, if needed), e.g. Ring of Protection. */
    val acBonus: Int = 0,
    /** Bonus to all saving throws while equipped (and attuned, if needed). */
    val saveBonus: Int = 0,
    /** Null: proficiency comes from class training. True/false overrides it. */
    val proficient: Boolean? = null,
) {
    fun has(property: String): Boolean = properties.any { it.equals(property, ignoreCase = true) }

    val isFinesse: Boolean get() = has("Finesse")
    val isLight: Boolean get() = has("Light")
    val isThrown: Boolean get() = has("Thrown")
    val isTwoHanded: Boolean get() = has("Two-Handed")

    /** Magic bonuses and AC/save bonuses apply only when this is true. */
    val isActive: Boolean get() = equipped && (!requiresAttunement || attuned)

    /** A weapon or armor entry that names no base stats yet ("Weapon +1", "Flame Tongue"). */
    val needsBaseItem: Boolean
        get() = when (kind) {
            ItemKind.WEAPON -> damage.isBlank()
            ItemKind.ARMOR -> baseAc <= 0
            else -> false
        }

    /** A fresh copy for a character's inventory. */
    fun newCopy(): Item = copy(id = UUID.randomUUID().toString(), equipped = false, attuned = false)

    /**
     * Takes the combat stats of a mundane [base] item (Longsword, Plate Armor),
     * keeping this item's name, magic bonus, rarity and description.
     */
    fun withBase(base: Item): Item = when (kind) {
        ItemKind.WEAPON -> copy(
            weaponCategory = base.weaponCategory, ranged = base.ranged, damage = base.damage,
            damageType = base.damageType, versatileDamage = base.versatileDamage,
            properties = base.properties, mastery = base.mastery, range = base.range,
            weight = if (weight == 0.0) base.weight else weight,
        )
        ItemKind.ARMOR -> copy(
            armorCategory = base.armorCategory, baseAc = base.baseAc,
            strengthRequirement = base.strengthRequirement, stealthDisadvantage = base.stealthDisadvantage,
            weight = if (weight == 0.0) base.weight else weight,
        )
        else -> this
    }

    /** One line summing up the item, e.g. "Martial weapon · 1d8 Slashing · Versatile (1d10)". */
    fun summary(): String = buildList {
        when (kind) {
            ItemKind.WEAPON -> {
                add("${weaponCategory.displayName} ${if (ranged) "ranged" else "melee"} weapon")
                if (damage.isNotBlank()) add("$damage $damageType".trim())
                properties.forEach { p ->
                    add(if (p.equals("Versatile", true) && versatileDamage.isNotBlank()) "$p ($versatileDamage)" else p)
                }
                if (range.isNotBlank()) add(range)
                if (mastery.isNotBlank()) add("Mastery: $mastery")
            }
            ItemKind.ARMOR -> {
                add("${armorCategory.displayName} armor")
                if (baseAc > 0) add(
                    "AC $baseAc" + when (armorCategory) {
                        ArmorCategory.LIGHT -> " + Dex"
                        ArmorCategory.MEDIUM -> " + Dex (max 2)"
                        ArmorCategory.HEAVY -> ""
                    },
                )
                if (strengthRequirement > 0) add("Str $strengthRequirement")
                if (stealthDisadvantage) add("Stealth disadvantage")
            }
            ItemKind.SHIELD -> add("Shield, +${baseAc.takeIf { it > 0 } ?: 2} AC")
            ItemKind.GEAR -> {}
        }
        if (magicBonus != 0) add(formatModifier(magicBonus))
        if (acBonus != 0) add("${formatModifier(acBonus)} AC")
        if (saveBonus != 0) add("${formatModifier(saveBonus)} saves")
        if (rarity.isNotBlank()) add(rarity)
        if (requiresAttunement) add("Attunement")
    }.joinToString(" · ")
}

@Serializable
data class Coins(
    val cp: Int = 0,
    val sp: Int = 0,
    val ep: Int = 0,
    val gp: Int = 0,
    val pp: Int = 0,
)

/** 2024 rules: a creature can be attuned to at most three magic items. */
const val MAX_ATTUNED = 3

// ---------------------------------------------------------------------------
// Training (proficiency) with weapons and armor
// ---------------------------------------------------------------------------

val CharacterClass.training: Set<Training>
    get() = when (this) {
        CharacterClass.BARBARIAN, CharacterClass.RANGER -> setOf(
            Training.SIMPLE_WEAPONS, Training.MARTIAL_WEAPONS,
            Training.LIGHT_ARMOR, Training.MEDIUM_ARMOR, Training.SHIELDS,
        )
        CharacterClass.FIGHTER, CharacterClass.PALADIN -> Training.entries.toSet()
        CharacterClass.CLERIC -> setOf(Training.SIMPLE_WEAPONS, Training.LIGHT_ARMOR, Training.MEDIUM_ARMOR, Training.SHIELDS)
        CharacterClass.DRUID -> setOf(Training.SIMPLE_WEAPONS, Training.LIGHT_ARMOR, Training.SHIELDS)
        CharacterClass.BARD, CharacterClass.ROGUE, CharacterClass.WARLOCK -> setOf(Training.SIMPLE_WEAPONS, Training.LIGHT_ARMOR)
        CharacterClass.MONK, CharacterClass.SORCERER, CharacterClass.WIZARD -> setOf(Training.SIMPLE_WEAPONS)
    }

/** Class training plus anything from species, feats or subclass the player ticked. */
val Character.allTraining: Set<Training> get() = characterClass.training + extraTraining

fun Character.isProficientWith(item: Item): Boolean {
    item.proficient?.let { return it }
    val t = allTraining
    return when (item.kind) {
        ItemKind.WEAPON -> when (item.weaponCategory) {
            WeaponCategory.SIMPLE -> Training.SIMPLE_WEAPONS in t
            WeaponCategory.MARTIAL -> Training.MARTIAL_WEAPONS in t ||
                // 2024: Monks are trained with Martial weapons that have the Light property,
                // Rogues with those that have Finesse or Light.
                (characterClass == CharacterClass.MONK && item.isLight) ||
                (characterClass == CharacterClass.ROGUE && (item.isLight || item.isFinesse))
        }
        ItemKind.ARMOR -> when (item.armorCategory) {
            ArmorCategory.LIGHT -> Training.LIGHT_ARMOR in t
            ArmorCategory.MEDIUM -> Training.MEDIUM_ARMOR in t
            ArmorCategory.HEAVY -> Training.HEAVY_ARMOR in t
        }
        ItemKind.SHIELD -> Training.SHIELDS in t
        ItemKind.GEAR -> true
    }
}

// ---------------------------------------------------------------------------
// Armor Class
// ---------------------------------------------------------------------------

private fun Character.hasFeat(name: String): Boolean = feats.any { it.trim().equals(name, ignoreCase = true) }

val Character.wornArmor: Item?
    get() = inventory.filter { it.kind == ItemKind.ARMOR && it.equipped && it.baseAc > 0 }.maxByOrNull { it.baseAc + it.magicBonus }

val Character.heldShield: Item?
    get() = inventory.filter { it.kind == ItemKind.SHIELD && it.equipped }.maxByOrNull { it.baseAc + it.magicBonus }

data class ArmorClassResult(
    val total: Int,
    /** How the total is made up, e.g. ["Chain Mail 16", "Shield +2"]. */
    val parts: List<String>,
    /** Rules the player should know about, e.g. untrained armor. */
    val warnings: List<String>,
)

/** AC worked out from equipped armor, shield, magic items, class features and the Defense fighting style. */
fun Character.calculateArmorClass(): ArmorClassResult {
    val dex = modifier(Ability.DEX)
    val parts = mutableListOf<String>()
    val warnings = mutableListOf<String>()
    val armor = wornArmor
    val shield = heldShield
    var total: Int

    if (armor == null) {
        val options = buildList {
            add(Triple(10 + dex, "Unarmored 10 + Dex ${formatModifier(dex)}", true))
            if (characterClass == CharacterClass.BARBARIAN) {
                val con = modifier(Ability.CON)
                add(Triple(10 + dex + con, "Unarmored Defense 10 + Dex ${formatModifier(dex)} + Con ${formatModifier(con)}", true))
            }
            if (characterClass == CharacterClass.MONK && shield == null) {
                val wis = modifier(Ability.WIS)
                add(Triple(10 + dex + wis, "Unarmored Defense 10 + Dex ${formatModifier(dex)} + Wis ${formatModifier(wis)}", true))
            }
        }
        val best = options.maxBy { it.first }
        total = best.first
        parts += best.second
    } else {
        val dexPart = when (armor.armorCategory) {
            ArmorCategory.LIGHT -> dex
            ArmorCategory.MEDIUM -> minOf(dex, 2)
            ArmorCategory.HEAVY -> 0
        }
        total = armor.baseAc + dexPart + armor.magicBonus
        parts += buildString {
            append("${armor.name} ${armor.baseAc}")
            if (armor.armorCategory != ArmorCategory.HEAVY) append(" + Dex ${formatModifier(dexPart)}")
            if (armor.magicBonus != 0) append(" ${formatModifier(armor.magicBonus)}")
        }
        if (!isProficientWith(armor)) {
            warnings += "No training with ${armor.armorCategory.displayName.lowercase()} armor: Disadvantage on " +
                "Strength and Dexterity D20 Tests, and you can't cast spells."
        }
        if (armor.armorCategory == ArmorCategory.HEAVY && armor.strengthRequirement > abilities.str) {
            warnings += "Strength below ${armor.strengthRequirement}: your Speed drops by 10 feet."
        }
        if (hasFeat("Defense")) {
            total += 1
            parts += "Defense +1"
        }
    }

    if (shield != null) {
        if (isProficientWith(shield)) {
            val bonus = (shield.baseAc.takeIf { it > 0 } ?: 2) + shield.magicBonus
            total += bonus
            parts += "${shield.name} ${formatModifier(bonus)}"
        } else {
            warnings += "No Shield training: the shield gives no AC."
        }
    }

    inventory.filter { it.isActive && it.acBonus != 0 }.forEach {
        total += it.acBonus
        parts += "${it.name} ${formatModifier(it.acBonus)}"
    }
    inventory.filter { it.equipped && it.requiresAttunement && !it.attuned && (it.acBonus != 0 || it.magicBonus != 0) }
        .forEach { warnings += "${it.name} needs attunement before its bonus counts." }

    return ArmorClassResult(total, parts, warnings)
}

/** The AC to show: calculated from gear, or the number the player typed in. */
val Character.effectiveArmorClass: Int get() = if (autoArmorClass) calculateArmorClass().total else armorClass

/** Saving throw bonus from equipped magic items (Ring or Cloak of Protection). */
val Character.itemSaveBonus: Int get() = inventory.filter { it.isActive }.sumOf { it.saveBonus }

/** True if heavy armor's Strength requirement isn't met (Speed −10 ft). */
val Character.armorSlowsYou: Boolean
    get() = wornArmor?.let { it.armorCategory == ArmorCategory.HEAVY && it.strengthRequirement > abilities.str } ?: false

val Character.attunedCount: Int get() = inventory.count { it.attuned }

// ---------------------------------------------------------------------------
// Inventory changes
// ---------------------------------------------------------------------------

/** Equips or unequips an item. Only one suit of armor and one shield can be equipped. */
fun Character.setEquipped(itemId: String, equipped: Boolean): Character {
    val target = inventory.firstOrNull { it.id == itemId } ?: return this
    return copy(
        inventory = inventory.map {
            when {
                it.id == itemId -> it.copy(equipped = equipped)
                equipped && target.kind in setOf(ItemKind.ARMOR, ItemKind.SHIELD) && it.kind == target.kind -> it.copy(equipped = false)
                else -> it
            }
        },
    )
}

/** Attunes to an item. Returns null if the character is already attuned to three items. */
fun Character.setAttuned(itemId: String, attuned: Boolean): Character? {
    if (attuned && attunedCount >= MAX_ATTUNED && inventory.none { it.id == itemId && it.attuned }) return null
    return copy(inventory = inventory.map { if (it.id == itemId) it.copy(attuned = attuned) else it })
}

fun Character.addItem(item: Item): Character = copy(inventory = inventory + item.newCopy())

fun Character.updateItem(item: Item): Character =
    copy(inventory = inventory.map { if (it.id == item.id) item else it })

fun Character.removeItem(itemId: String): Character = copy(inventory = inventory.filterNot { it.id == itemId })

fun Character.changeQuantity(itemId: String, delta: Int): Character =
    copy(inventory = inventory.map { if (it.id == itemId) it.copy(quantity = (it.quantity + delta).coerceAtLeast(0)) else it })
