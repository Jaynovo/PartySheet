package com.dndapp.core

import kotlinx.serialization.Serializable

/*
 * Classes are data, so a content pack can add a custom class (a DM's homebrew)
 * next to the twelve 2024 Player's Handbook classes defined below. A character
 * has one or more [ClassLevel]s (multiclassing); each keeps a copy of the
 * numbers the rules need (hit die, spellcasting), so a character still works on
 * a phone that doesn't have the pack its class came from.
 */

/**
 * A class as it appears in a content pack (`"classes": [...]`). Ability, skill
 * and training names are plain text so a pack stays readable; see the helper
 * properties for the parsed values.
 */
@Serializable
data class ClassEntry(
    val name: String,
    val hitDie: Int = 8,
    val casterType: CasterType = CasterType.NONE,
    /** "Intelligence" or "INT"; null for classes without spellcasting. */
    val spellcastingAbility: String? = null,
    val savingThrows: List<String> = emptyList(),
    /** Ability or abilities that need 13+ to multiclass into or out of this class. */
    val primaryAbility: List<String> = emptyList(),
    /** True: every [primaryAbility] needs 13 (Monk: Dex and Wis). False: any one of them (Fighter: Str or Dex). */
    val primaryAbilityAll: Boolean = false,
    val skillChoices: Int = 2,
    /** Skills to choose from at level 1. Empty means any skill. */
    val skillOptions: List<String> = emptyList(),
    /** "Simple weapons", "Martial weapons". */
    val weaponTraining: List<String> = emptyList(),
    /** "Light armor", "Medium armor", "Heavy armor", "Shields". */
    val armorTraining: List<String> = emptyList(),
    /** Training you get when you take this class as a second (or later) class. */
    val multiclassTraining: List<String> = emptyList(),
    /** Skills you pick when multiclassing into this class (Bard, Ranger, Rogue: 1). */
    val multiclassSkillChoices: Int = 0,
    /** Class level at which you choose a subclass. */
    val subclassLevel: Int = 3,
    /** Class levels that give the Ability Score Improvement feat (or another feat). 19 is the Epic Boon. */
    val featLevels: List<Int> = listOf(4, 8, 12, 16, 19),
    /** Cantrips known at class levels 1..20. Empty: no cantrips. */
    val cantripsKnown: List<Int> = emptyList(),
    /** Prepared spells at class levels 1..20. Empty: not a spellcaster or not tracked. */
    val preparedSpells: List<Int> = emptyList(),
    val description: String = "",
) {
    val spellAbility: Ability? get() = spellcastingAbility?.let(::abilityFromName)
    val saves: Set<Ability> get() = savingThrows.mapNotNull(::abilityFromName).toSet()
    val primaryAbilities: List<Ability> get() = primaryAbility.mapNotNull(::abilityFromName)
    val training: Set<Training> get() = (weaponTraining + armorTraining).mapNotNull(::trainingFromName).toSet()
    val multiclassTrainingSet: Set<Training> get() = multiclassTraining.mapNotNull(::trainingFromName).toSet()
    val skillOptionSet: Set<Skill>
        get() = skillOptions.mapNotNull(::skillFromName).toSet().ifEmpty { Skill.entries.toSet() }

    /** "STR 13", "STR or DEX 13", "DEX and WIS 13". */
    val multiclassRequirementText: String
        get() {
            val abilities = primaryAbilities
            if (abilities.isEmpty()) return "no requirement"
            return abilities.joinToString(if (primaryAbilityAll) " and " else " or ") { it.short } + " 13"
        }

    fun meetsMulticlassRequirement(scores: AbilityScores): Boolean {
        val abilities = primaryAbilities
        if (abilities.isEmpty()) return true
        return if (primaryAbilityAll) abilities.all { scores[it] >= 13 } else abilities.any { scores[it] >= 13 }
    }

    fun cantripsAt(classLevel: Int): Int = cantripsKnown.getOrElse(classLevel.coerceIn(1, 20) - 1) { 0 }
    fun preparedAt(classLevel: Int): Int = preparedSpells.getOrElse(classLevel.coerceIn(1, 20) - 1) { 0 }

    /**
     * A character's level in this class. [first] is true for the class taken at
     * character level 1, which gives saving throws and full training; later
     * classes give only [multiclassTraining].
     */
    fun toClassLevel(level: Int = 1, subclass: String = "", first: Boolean = true): ClassLevel = ClassLevel(
        name = name,
        level = level.coerceIn(1, 20),
        subclass = subclass,
        hitDie = hitDie,
        casterType = casterType,
        spellcastingAbility = spellAbility,
        savingThrows = if (first) saves else emptySet(),
        training = if (first) training else multiclassTrainingSet,
    )
}

/** One class a character has levels in. */
@Serializable
data class ClassLevel(
    val name: String,
    val level: Int = 1,
    val subclass: String = "",
    val hitDie: Int = 8,
    /** The class's own caster type. A subclass like Eldritch Knight makes it [CasterType.THIRD]. */
    val casterType: CasterType = CasterType.NONE,
    val spellcastingAbility: Ability? = null,
    /** Only the first class gives saving throw proficiencies. */
    val savingThrows: Set<Ability> = emptySet(),
    val training: Set<Training> = emptySet(),
) {
    /** "Fighter 5" or "Fighter 5 (Champion)". */
    val label: String get() = "$name $level" + if (subclass.isNotBlank()) " ($subclass)" else ""

    fun isNamed(className: String): Boolean = name.trim().equals(className.trim(), ignoreCase = true)

    /** Caster type taking the subclass into account. */
    val effectiveCasterType: CasterType
        get() = if (casterType == CasterType.NONE && THIRD_CASTER_SUBCLASSES.any { subclassMatches(subclass, it) }) CasterType.THIRD
        else casterType

    val effectiveSpellAbility: Ability?
        get() = spellcastingAbility ?: if (effectiveCasterType == CasterType.THIRD) Ability.INT else null
}

/** 2024 PHB subclasses that cast spells from a class that otherwise doesn't (Intelligence, one-third caster). */
val THIRD_CASTER_SUBCLASSES = listOf("Eldritch Knight", "Arcane Trickster")

fun abilityFromName(name: String): Ability? {
    val n = name.trim()
    return Ability.entries.firstOrNull { it.short.equals(n, ignoreCase = true) || it.fullName.equals(n, ignoreCase = true) }
}

fun skillFromName(name: String): Skill? {
    val n = name.trim()
    return Skill.entries.firstOrNull { it.displayName.equals(n, ignoreCase = true) || it.name.equals(n, ignoreCase = true) }
}

fun trainingFromName(name: String): Training? {
    val n = name.trim().lowercase().removeSuffix(" training").removeSuffix("s")
    return Training.entries.firstOrNull {
        val d = it.displayName.lowercase().removeSuffix("s")
        d == n || it.name.lowercase() == n.replace(' ', '_')
    } ?: when (n) {
        "simple weapon", "simple" -> Training.SIMPLE_WEAPONS
        "martial weapon", "martial" -> Training.MARTIAL_WEAPONS
        "light" -> Training.LIGHT_ARMOR
        "medium" -> Training.MEDIUM_ARMOR
        "heavy" -> Training.HEAVY_ARMOR
        "shield" -> Training.SHIELDS
        "all armor" -> null
        else -> null
    }
}

private val FULL_PREPARED = listOf(4, 5, 6, 7, 9, 10, 11, 12, 14, 15, 16, 16, 17, 17, 18, 18, 19, 20, 21, 22)
private val HALF_PREPARED = listOf(2, 3, 4, 5, 6, 6, 7, 7, 9, 9, 10, 10, 11, 11, 12, 12, 14, 14, 15, 15)
private fun cantrips(first: Int): List<Int> = List(20) { i -> first + when { i >= 9 -> 2; i >= 3 -> 1; else -> 0 } }
private val WEAPONS_SIMPLE = listOf("Simple weapons")
private val WEAPONS_ALL = listOf("Simple weapons", "Martial weapons")

/** The twelve classes of the 2024 Player's Handbook. */
object BuiltInClasses {
    val BARBARIAN = ClassEntry(
        name = "Barbarian", hitDie = 12, savingThrows = listOf("STR", "CON"), primaryAbility = listOf("STR"),
        skillOptions = listOf("Animal Handling", "Athletics", "Intimidation", "Nature", "Perception", "Survival"),
        weaponTraining = WEAPONS_ALL, armorTraining = listOf("Light armor", "Medium armor", "Shields"),
        multiclassTraining = listOf("Martial weapons", "Shields"),
    )
    val BARD = ClassEntry(
        name = "Bard", hitDie = 8, casterType = CasterType.FULL, spellcastingAbility = "CHA",
        savingThrows = listOf("DEX", "CHA"), primaryAbility = listOf("CHA"), skillChoices = 3,
        weaponTraining = WEAPONS_SIMPLE, armorTraining = listOf("Light armor"),
        multiclassTraining = listOf("Light armor"), multiclassSkillChoices = 1,
        cantripsKnown = cantrips(2), preparedSpells = FULL_PREPARED,
    )
    val CLERIC = ClassEntry(
        name = "Cleric", hitDie = 8, casterType = CasterType.FULL, spellcastingAbility = "WIS",
        savingThrows = listOf("WIS", "CHA"), primaryAbility = listOf("WIS"),
        skillOptions = listOf("History", "Insight", "Medicine", "Persuasion", "Religion"),
        weaponTraining = WEAPONS_SIMPLE, armorTraining = listOf("Light armor", "Medium armor", "Shields"),
        multiclassTraining = listOf("Light armor", "Medium armor", "Shields"),
        cantripsKnown = cantrips(3), preparedSpells = FULL_PREPARED,
    )
    val DRUID = ClassEntry(
        name = "Druid", hitDie = 8, casterType = CasterType.FULL, spellcastingAbility = "WIS",
        savingThrows = listOf("INT", "WIS"), primaryAbility = listOf("WIS"),
        skillOptions = listOf("Arcana", "Animal Handling", "Insight", "Medicine", "Nature", "Perception", "Religion", "Survival"),
        weaponTraining = WEAPONS_SIMPLE, armorTraining = listOf("Light armor", "Shields"),
        multiclassTraining = listOf("Light armor", "Shields"),
        cantripsKnown = cantrips(2), preparedSpells = FULL_PREPARED,
    )
    val FIGHTER = ClassEntry(
        name = "Fighter", hitDie = 10, savingThrows = listOf("STR", "CON"), primaryAbility = listOf("STR", "DEX"),
        skillOptions = listOf(
            "Acrobatics", "Animal Handling", "Athletics", "History", "Insight", "Intimidation",
            "Persuasion", "Perception", "Survival",
        ),
        weaponTraining = WEAPONS_ALL, armorTraining = listOf("Light armor", "Medium armor", "Heavy armor", "Shields"),
        multiclassTraining = listOf("Martial weapons", "Light armor", "Medium armor", "Shields"),
        featLevels = listOf(4, 6, 8, 12, 14, 16, 19),
    )
    val MONK = ClassEntry(
        name = "Monk", hitDie = 8, savingThrows = listOf("STR", "DEX"),
        primaryAbility = listOf("DEX", "WIS"), primaryAbilityAll = true,
        skillOptions = listOf("Acrobatics", "Athletics", "History", "Insight", "Religion", "Stealth"),
        weaponTraining = WEAPONS_SIMPLE,
    )
    val PALADIN = ClassEntry(
        name = "Paladin", hitDie = 10, casterType = CasterType.HALF, spellcastingAbility = "CHA",
        savingThrows = listOf("WIS", "CHA"), primaryAbility = listOf("STR", "CHA"), primaryAbilityAll = true,
        skillOptions = listOf("Athletics", "Insight", "Intimidation", "Medicine", "Persuasion", "Religion"),
        weaponTraining = WEAPONS_ALL, armorTraining = listOf("Light armor", "Medium armor", "Heavy armor", "Shields"),
        multiclassTraining = listOf("Martial weapons", "Light armor", "Medium armor", "Shields"),
        preparedSpells = HALF_PREPARED,
    )
    val RANGER = ClassEntry(
        name = "Ranger", hitDie = 10, casterType = CasterType.HALF, spellcastingAbility = "WIS",
        savingThrows = listOf("STR", "DEX"), primaryAbility = listOf("DEX", "WIS"), primaryAbilityAll = true,
        skillChoices = 3,
        skillOptions = listOf("Animal Handling", "Athletics", "Insight", "Investigation", "Nature", "Perception", "Stealth", "Survival"),
        weaponTraining = WEAPONS_ALL, armorTraining = listOf("Light armor", "Medium armor", "Shields"),
        multiclassTraining = listOf("Martial weapons", "Light armor", "Medium armor", "Shields"), multiclassSkillChoices = 1,
        preparedSpells = HALF_PREPARED,
    )
    val ROGUE = ClassEntry(
        name = "Rogue", hitDie = 8, savingThrows = listOf("DEX", "INT"), primaryAbility = listOf("DEX"), skillChoices = 4,
        skillOptions = listOf(
            "Acrobatics", "Athletics", "Deception", "Insight", "Intimidation", "Investigation",
            "Perception", "Persuasion", "Sleight of Hand", "Stealth",
        ),
        weaponTraining = WEAPONS_SIMPLE, armorTraining = listOf("Light armor"),
        multiclassTraining = listOf("Light armor"), multiclassSkillChoices = 1,
        featLevels = listOf(4, 8, 10, 12, 16, 19),
    )
    val SORCERER = ClassEntry(
        name = "Sorcerer", hitDie = 6, casterType = CasterType.FULL, spellcastingAbility = "CHA",
        savingThrows = listOf("CON", "CHA"), primaryAbility = listOf("CHA"),
        skillOptions = listOf("Arcana", "Deception", "Insight", "Intimidation", "Persuasion", "Religion"),
        weaponTraining = WEAPONS_SIMPLE,
        cantripsKnown = cantrips(4),
        preparedSpells = listOf(2, 4, 6, 7, 9, 10, 11, 12, 14, 15, 16, 16, 17, 17, 18, 18, 19, 20, 21, 22),
    )
    val WARLOCK = ClassEntry(
        name = "Warlock", hitDie = 8, casterType = CasterType.PACT, spellcastingAbility = "CHA",
        savingThrows = listOf("WIS", "CHA"), primaryAbility = listOf("CHA"),
        skillOptions = listOf("Arcana", "Deception", "History", "Intimidation", "Investigation", "Nature", "Religion"),
        weaponTraining = WEAPONS_SIMPLE, armorTraining = listOf("Light armor"),
        multiclassTraining = listOf("Light armor"),
        cantripsKnown = cantrips(2),
        preparedSpells = listOf(2, 3, 4, 5, 6, 7, 8, 9, 10, 10, 11, 11, 12, 12, 13, 13, 14, 14, 15, 15),
    )
    val WIZARD = ClassEntry(
        name = "Wizard", hitDie = 6, casterType = CasterType.FULL, spellcastingAbility = "INT",
        savingThrows = listOf("INT", "WIS"), primaryAbility = listOf("INT"),
        skillOptions = listOf("Arcana", "History", "Insight", "Investigation", "Medicine", "Nature", "Religion"),
        weaponTraining = WEAPONS_SIMPLE,
        cantripsKnown = cantrips(3),
        preparedSpells = listOf(4, 5, 6, 7, 9, 10, 11, 12, 14, 15, 16, 16, 17, 18, 19, 21, 22, 23, 24, 25),
    )

    val all: List<ClassEntry> = listOf(
        BARBARIAN, BARD, CLERIC, DRUID, FIGHTER, MONK, PALADIN, RANGER, ROGUE, SORCERER, WARLOCK, WIZARD,
    )

    /** Accepts the class name ("Fighter") or the old saved form ("FIGHTER"). */
    fun named(name: String): ClassEntry? = all.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
}
