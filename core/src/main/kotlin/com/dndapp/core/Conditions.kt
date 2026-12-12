package com.dndapp.core

import kotlinx.serialization.Serializable

/*
 * The 2024 conditions (SRD 5.2 rules glossary). Exhaustion has levels and is
 * tracked separately in Character.exhaustion. Text from the SRD 5.2, CC-BY-4.0.
 */

@Serializable
enum class Condition(val displayName: String, val effects: List<String>) {
    BLINDED("Blinded", listOf(
        "You can't see and automatically fail any ability check that requires sight.",
        "Attack rolls against you have Advantage, and your attack rolls have Disadvantage.",
    )),
    CHARMED("Charmed", listOf(
        "You can't attack the charmer or target the charmer with damaging abilities or magical effects.",
        "The charmer has Advantage on ability checks to interact socially with you.",
    )),
    DEAFENED("Deafened", listOf(
        "You can't hear and automatically fail any ability check that requires hearing.",
    )),
    FRIGHTENED("Frightened", listOf(
        "Disadvantage on ability checks and attack rolls while the source of fear is within line of sight.",
        "You can't willingly move closer to the source of your fear.",
    )),
    GRAPPLED("Grappled", listOf(
        "Your Speed is 0 and can't increase.",
        "Disadvantage on attack rolls against any target other than the grappler.",
        "The grappler can drag or carry you; each foot costs it 1 extra foot unless you're Tiny or two or more sizes smaller.",
    )),
    INCAPACITATED("Incapacitated", listOf(
        "You can't take any action, Bonus Action, or Reaction.",
        "Your Concentration is broken.",
        "You can't speak.",
        "If you're Incapacitated when you roll Initiative, you have Disadvantage on the roll.",
    )),
    INVISIBLE("Invisible", listOf(
        "Advantage on Initiative if you're Invisible when you roll it.",
        "You aren't affected by effects that require their target to be seen, unless the creator can see you. Your gear is concealed too.",
        "Attack rolls against you have Disadvantage, and your attack rolls have Advantage (not against creatures that can see you).",
    )),
    PARALYZED("Paralyzed", listOf(
        "You have the Incapacitated condition.",
        "Your Speed is 0 and can't increase.",
        "You automatically fail Strength and Dexterity saving throws.",
        "Attack rolls against you have Advantage.",
        "Any attack roll that hits you is a Critical Hit if the attacker is within 5 feet of you.",
    )),
    PETRIFIED("Petrified", listOf(
        "You turn to stone (with nonmagical gear): weight ×10, you stop aging.",
        "You have the Incapacitated condition.",
        "Your Speed is 0 and can't increase.",
        "Attack rolls against you have Advantage.",
        "You automatically fail Strength and Dexterity saving throws.",
        "Resistance to all damage, and Immunity to the Poisoned condition.",
    )),
    POISONED("Poisoned", listOf(
        "Disadvantage on attack rolls and ability checks.",
    )),
    PRONE("Prone", listOf(
        "You can only crawl, or spend half your Speed (round down) to stand up. With Speed 0 you can't stand up.",
        "Disadvantage on your attack rolls.",
        "Attack rolls against you have Advantage within 5 feet, Disadvantage from farther away.",
    )),
    RESTRAINED("Restrained", listOf(
        "Your Speed is 0 and can't increase.",
        "Attack rolls against you have Advantage, and your attack rolls have Disadvantage.",
        "Disadvantage on Dexterity saving throws.",
    )),
    STUNNED("Stunned", listOf(
        "You have the Incapacitated condition.",
        "You automatically fail Strength and Dexterity saving throws.",
        "Attack rolls against you have Advantage.",
    )),
    UNCONSCIOUS("Unconscious", listOf(
        "You have the Incapacitated and Prone conditions, and you drop whatever you're holding. When it ends, you stay Prone.",
        "Your Speed is 0 and can't increase.",
        "Attack rolls against you have Advantage.",
        "You automatically fail Strength and Dexterity saving throws.",
        "Any attack roll that hits you is a Critical Hit if the attacker is within 5 feet of you.",
        "You're unaware of your surroundings.",
    ));

    /** Conditions this one gives you as well (Stunned → Incapacitated). */
    val includes: Set<Condition>
        get() = when (this) {
            PARALYZED, PETRIFIED, STUNNED -> setOf(INCAPACITATED)
            UNCONSCIOUS -> setOf(INCAPACITATED, PRONE)
            else -> emptySet()
        }
}

/**
 * Every condition in effect: the ones the player set, what they imply, and
 * Unconscious while at 0 HP (2024: dying creatures are Unconscious).
 */
val Character.activeConditions: Set<Condition>
    get() {
        val base = conditions + if (currentHp == 0 && !deathSaves.isDead) setOf(Condition.UNCONSCIOUS) else emptySet()
        return base + base.flatMap { it.includes }
    }

val Character.isIncapacitated: Boolean get() = Condition.INCAPACITATED in activeConditions

/** Grappled, Restrained, Paralyzed, Petrified and Unconscious set Speed to 0. */
val Character.speedIsZero: Boolean
    get() = activeConditions.any {
        it in setOf(Condition.GRAPPLED, Condition.RESTRAINED, Condition.PARALYZED, Condition.PETRIFIED, Condition.UNCONSCIOUS)
    }

/** Roll modifiers to show the player: "Disadvantage on attack rolls (Poisoned)". */
fun Character.conditionReminders(): List<String> = buildList {
    val active = activeConditions
    fun from(vararg c: Condition) = c.filter { it in active }.joinToString(", ") { it.displayName }
    from(Condition.BLINDED, Condition.FRIGHTENED, Condition.POISONED, Condition.PRONE, Condition.RESTRAINED)
        .takeIf { it.isNotEmpty() }?.let { add("Disadvantage on your attack rolls ($it)") }
    from(Condition.INVISIBLE).takeIf { it.isNotEmpty() }?.let { add("Advantage on your attack rolls ($it)") }
    from(Condition.FRIGHTENED, Condition.POISONED).takeIf { it.isNotEmpty() }?.let { add("Disadvantage on ability checks ($it)") }
    from(Condition.PARALYZED, Condition.PETRIFIED, Condition.STUNNED, Condition.UNCONSCIOUS)
        .takeIf { it.isNotEmpty() }?.let { add("Automatically fail Strength and Dexterity saves ($it)") }
    from(Condition.RESTRAINED).takeIf { it.isNotEmpty() }?.let { add("Disadvantage on Dexterity saves ($it)") }
    if (isIncapacitated) add("No actions, Bonus Actions or Reactions; Concentration breaks")
    if (speedIsZero) add("Speed 0")
}

/**
 * Adds or removes a condition. Becoming Incapacitated (directly or through
 * Stunned, Paralyzed, Petrified, Unconscious) ends concentration.
 */
fun Character.toggleCondition(condition: Condition): Character {
    val next = if (condition in conditions) copy(conditions = conditions - condition) else copy(conditions = conditions + condition)
    return if (next.isIncapacitated) next.copy(concentratingOn = null) else next
}
