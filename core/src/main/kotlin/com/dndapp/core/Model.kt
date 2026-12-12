package com.dndapp.core

import kotlinx.serialization.Serializable
import java.util.UUID

/** The six abilities, in sheet order. */
enum class Ability(val short: String, val fullName: String) {
    STR("STR", "Strength"),
    DEX("DEX", "Dexterity"),
    CON("CON", "Constitution"),
    INT("INT", "Intelligence"),
    WIS("WIS", "Wisdom"),
    CHA("CHA", "Charisma"),
}

@Serializable
data class AbilityScores(
    val str: Int = 10,
    val dex: Int = 10,
    val con: Int = 10,
    val int: Int = 10,
    val wis: Int = 10,
    val cha: Int = 10,
) {
    operator fun get(ability: Ability): Int = when (ability) {
        Ability.STR -> str
        Ability.DEX -> dex
        Ability.CON -> con
        Ability.INT -> int
        Ability.WIS -> wis
        Ability.CHA -> cha
    }

    fun with(ability: Ability, score: Int): AbilityScores {
        val s = score.coerceIn(1, 30)
        return when (ability) {
            Ability.STR -> copy(str = s)
            Ability.DEX -> copy(dex = s)
            Ability.CON -> copy(con = s)
            Ability.INT -> copy(int = s)
            Ability.WIS -> copy(wis = s)
            Ability.CHA -> copy(cha = s)
        }
    }

    fun modifier(ability: Ability): Int = abilityModifier(get(ability))
}

/** How a class gains spell slots under the 2024 Player's Handbook. */
enum class CasterType { NONE, FULL, HALF, PACT }

/**
 * The twelve 2024 PHB classes. Subclass casters (Eldritch Knight, Arcane Trickster)
 * are not modelled yet.
 */
enum class CharacterClass(
    val displayName: String,
    val hitDie: Int,
    val casterType: CasterType,
    val spellcastingAbility: Ability?,
    val savingThrows: Set<Ability>,
) {
    BARBARIAN("Barbarian", 12, CasterType.NONE, null, setOf(Ability.STR, Ability.CON)),
    BARD("Bard", 8, CasterType.FULL, Ability.CHA, setOf(Ability.DEX, Ability.CHA)),
    CLERIC("Cleric", 8, CasterType.FULL, Ability.WIS, setOf(Ability.WIS, Ability.CHA)),
    DRUID("Druid", 8, CasterType.FULL, Ability.WIS, setOf(Ability.INT, Ability.WIS)),
    FIGHTER("Fighter", 10, CasterType.NONE, null, setOf(Ability.STR, Ability.CON)),
    MONK("Monk", 8, CasterType.NONE, null, setOf(Ability.STR, Ability.DEX)),
    PALADIN("Paladin", 10, CasterType.HALF, Ability.CHA, setOf(Ability.WIS, Ability.CHA)),
    RANGER("Ranger", 10, CasterType.HALF, Ability.WIS, setOf(Ability.STR, Ability.DEX)),
    ROGUE("Rogue", 8, CasterType.NONE, null, setOf(Ability.DEX, Ability.INT)),
    SORCERER("Sorcerer", 6, CasterType.FULL, Ability.CHA, setOf(Ability.CON, Ability.CHA)),
    WARLOCK("Warlock", 8, CasterType.PACT, Ability.CHA, setOf(Ability.WIS, Ability.CHA)),
    WIZARD("Wizard", 6, CasterType.FULL, Ability.INT, setOf(Ability.INT, Ability.WIS)),
}

enum class Skill(val displayName: String, val ability: Ability) {
    ACROBATICS("Acrobatics", Ability.DEX),
    ANIMAL_HANDLING("Animal Handling", Ability.WIS),
    ARCANA("Arcana", Ability.INT),
    ATHLETICS("Athletics", Ability.STR),
    DECEPTION("Deception", Ability.CHA),
    HISTORY("History", Ability.INT),
    INSIGHT("Insight", Ability.WIS),
    INTIMIDATION("Intimidation", Ability.CHA),
    INVESTIGATION("Investigation", Ability.INT),
    MEDICINE("Medicine", Ability.WIS),
    NATURE("Nature", Ability.INT),
    PERCEPTION("Perception", Ability.WIS),
    PERFORMANCE("Performance", Ability.CHA),
    PERSUASION("Persuasion", Ability.CHA),
    RELIGION("Religion", Ability.INT),
    SLEIGHT_OF_HAND("Sleight of Hand", Ability.DEX),
    STEALTH("Stealth", Ability.DEX),
    SURVIVAL("Survival", Ability.WIS),
}

@Serializable
data class Spell(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    /** 0 = cantrip, 1..9 = spell level. */
    val level: Int = 0,
    val school: String = "",
    val castingTime: String = "Action",
    val range: String = "",
    val components: String = "",
    val duration: String = "",
    val concentration: Boolean = false,
    val ritual: Boolean = false,
    val prepared: Boolean = false,
    val description: String = "",
    /** "Using a Higher-Level Spell Slot" / "Cantrip Upgrade" text. */
    val higherLevels: String = "",
    /** Dice to roll, e.g. "8d6". Blank: worked out from the description. */
    val dice: String = "",
)

@Serializable
data class DeathSaves(val successes: Int = 0, val failures: Int = 0) {
    val isStable: Boolean get() = successes >= 3
    val isDead: Boolean get() = failures >= 3
}

@Serializable
data class Character(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val characterClass: CharacterClass,
    val subclass: String = "",
    val level: Int = 1,
    val species: String = "",
    val background: String = "",
    val abilities: AbilityScores = AbilityScores(),
    /** AC typed in by the player. Used when [autoArmorClass] is off. */
    val armorClass: Int = 10,
    /** Work out AC from equipped armor, shield and items instead of [armorClass]. */
    val autoArmorClass: Boolean = false,
    val speed: Int = 30,
    /** When set, replaces the calculated maximum HP (for rolled HP or unusual features). */
    val maxHpOverride: Int? = null,
    val currentHp: Int = 0,
    val tempHp: Int = 0,
    val hitDiceSpent: Int = 0,
    val deathSaves: DeathSaves = DeathSaves(),
    /** 2024 exhaustion: 0..6, level 6 is death. */
    val exhaustion: Int = 0,
    val skillProficiencies: Set<Skill> = emptySet(),
    val expertise: Set<Skill> = emptySet(),
    /** Expended slots, index 0 = 1st-level slots. Always 9 entries. */
    val spellSlotsUsed: List<Int> = List(9) { 0 },
    val pactSlotsUsed: Int = 0,
    val spells: List<Spell> = emptyList(),
    /** Name of the spell the character is concentrating on, if any. */
    val concentratingOn: String? = null,
    /** Feat names, looked up in the loaded content packs. */
    val feats: List<String> = emptyList(),
    val inventory: List<Item> = emptyList(),
    val coins: Coins = Coins(),
    /** Weapon and armor training on top of the class's (from species, feats or subclass). */
    val extraTraining: Set<Training> = emptySet(),
    val notes: String = "",
)

/** Creates a new character at full HP. */
fun newCharacter(
    name: String,
    characterClass: CharacterClass,
    level: Int = 1,
    abilities: AbilityScores = AbilityScores(),
): Character {
    val c = Character(
        name = name,
        characterClass = characterClass,
        level = level.coerceIn(1, 20),
        abilities = abilities,
        armorClass = 10 + abilityModifier(abilities.dex),
        autoArmorClass = true,
    )
    return c.copy(currentHp = c.maxHp)
}
