package com.dndapp.core

import kotlinx.serialization.SerialName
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
@Serializable
enum class CasterType(val displayName: String) {
    @SerialName("none") NONE("No spellcasting"),
    @SerialName("full") FULL("Full caster (Wizard)"),
    @SerialName("half") HALF("Half caster (Paladin)"),
    /** Eldritch Knight, Arcane Trickster. */
    @SerialName("third") THIRD("Third caster (Eldritch Knight)"),
    @SerialName("pact") PACT("Pact Magic (Warlock)"),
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
    /** Class this spell is prepared for, so its DC uses that class's ability. Blank: the first spellcasting class. */
    val sourceClass: String = "",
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
    /** Every class the character has levels in, the starting class first. */
    val classes: List<ClassLevel> = emptyList(),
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
    /** Rolled HP at level up minus the fixed value (negative if the rolls were low). */
    val hpRollAdjustment: Int = 0,
    /** Extra max HP per character level (Tough feat, Dwarven Toughness, Draconic Resilience). */
    val hpPerLevelBonus: Int = 0,
    val currentHp: Int = 0,
    val tempHp: Int = 0,
    /** Spent Hit Point Dice by die size (8 -> 2 means two d8s spent). */
    val spentHitDice: Map<Int, Int> = emptyMap(),
    val deathSaves: DeathSaves = DeathSaves(),
    /** 2024 exhaustion: 0..6, level 6 is death. */
    val exhaustion: Int = 0,
    /** Conditions other than exhaustion (which has levels, see [exhaustion]). */
    val conditions: Set<Condition> = emptySet(),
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
    /** Weapon and armor training on top of the classes' (from species, feats or subclass). */
    val extraTraining: Set<Training> = emptySet(),
    val notes: String = "",
    // Saved by app versions before multiclassing; moved into [classes] by normalized().
    @SerialName("characterClass") val legacyClass: String? = null,
    @SerialName("subclass") val legacySubclass: String? = null,
    @SerialName("level") val legacyLevel: Int? = null,
    @SerialName("hitDiceSpent") val legacyHitDiceSpent: Int? = null,
) {
    /** Character level: the sum of all class levels. */
    val level: Int get() = classes.sumOf { it.level }.coerceAtLeast(1)

    /** The starting class (the one taken at character level 1). */
    val primaryClass: ClassLevel get() = classes.firstOrNull() ?: BuiltInClasses.FIGHTER.toClassLevel()

    /** "Fighter 5 / Wizard 2". */
    val classSummary: String
        get() = if (classes.size <= 1) "Level $level ${primaryClass.name}" + primaryClass.subclass.let { if (it.isBlank()) "" else " ($it)" }
        else "Level $level · " + classes.joinToString(" / ") { "${it.name} ${it.level}" }

    fun hasClass(name: String): Boolean = classes.any { it.isNamed(name) }

    fun classNamed(name: String): ClassLevel? = classes.firstOrNull { it.isNamed(name) }

    /** Levels in the named class (0 if none). Class features scale with this, not character level. */
    fun classLevel(name: String): Int = classes.filter { it.isNamed(name) }.sumOf { it.level }
}

/** Creates a new character at full HP. */
fun newCharacter(
    name: String,
    characterClass: ClassEntry,
    level: Int = 1,
    abilities: AbilityScores = AbilityScores(),
    subclass: String = "",
): Character {
    val c = Character(
        name = name,
        classes = listOf(characterClass.toClassLevel(level, subclass, first = true)),
        abilities = abilities,
        armorClass = 10 + abilityModifier(abilities.dex),
        autoArmorClass = true,
    )
    return c.copy(currentHp = c.maxHp)
}
