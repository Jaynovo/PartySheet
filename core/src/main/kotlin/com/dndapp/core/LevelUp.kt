package com.dndapp.core

/*
 * Guided level up (2024 rules): pick a class (the same one, or a new one if
 * the multiclass prerequisites are met), gain HP (fixed value or a roll),
 * see the new class features, and make the choices the new level asks for:
 * subclass, Ability Score Improvement / feat, new cantrips and spells.
 */

/** What gaining one level in [className] gives. Built by [planLevelUp]. */
data class LevelUpPlan(
    val className: String,
    /** The class level after this level up (1 for a new class). */
    val newClassLevel: Int,
    val newCharacterLevel: Int,
    val isNewClass: Boolean,
    val hitDie: Int,
    /** 2024 fixed HP for this level: die / 2 + 1 + CON. */
    val fixedHp: Int,
    val features: List<ClassFeatureEntry>,
    /** This level is the class's subclass level and no subclass is chosen yet. */
    val choosesSubclass: Boolean,
    val subclassOptions: List<SubclassEntry>,
    /** Ability Score Improvement or another feat at this level. */
    val getsFeat: Boolean,
    /** Level 19: Epic Boon feat (scores can go up to 30). */
    val epicBoon: Boolean,
    val newCantrips: Int,
    val newPreparedSpells: Int,
    /** Highest spell level the class can prepare after this level (0: none). */
    val maxSpellLevel: Int,
    /** Spell slots after this level minus before (index 0 = 1st level). */
    val slotChanges: List<Int>,
    val pactSlotsAfter: Int,
    val pactSlotLevelAfter: Int,
    /** Proficiency bonus goes up at this character level. */
    val proficiencyBonusAfter: Int,
    /** Weapon and armor training a new class gives. */
    val newTraining: Set<Training>,
    /** Skills to pick from a new class (multiclass) or empty. */
    val skillChoices: Int,
    val skillOptions: Set<Skill>,
    /** Why this level up isn't allowed (character level 20, multiclass prerequisites). Empty: allowed. */
    val problems: List<String>,
) {
    val allowed: Boolean get() = problems.isEmpty()
}

/** The choices the player made in the level up screen. */
data class LevelUpChoices(
    /** Rolled hit die result, or null to take the fixed value. */
    val hpRoll: Int? = null,
    val subclass: String = "",
    /** Ability score increases (2024 ASI: +2 to one or +1 to two). */
    val abilityIncreases: Map<Ability, Int> = emptyMap(),
    /** A feat taken instead of (or as) the ASI, by name. */
    val feat: String = "",
    val newSkills: Set<Skill> = emptySet(),
    val newSpells: List<Spell> = emptyList(),
)

/** 2024 multiclass rule: 13+ in the primary ability of every current class and of the new one. */
fun Character.multiclassProblems(newClass: ClassEntry, compendium: Compendium): List<String> = buildList {
    if (!newClass.meetsMulticlassRequirement(abilities)) {
        add("${newClass.name} needs ${newClass.multiclassRequirementText} to multiclass into.")
    }
    classes.forEach { cl ->
        val entry = compendium.classNamed(cl.name) ?: return@forEach
        if (!entry.meetsMulticlassRequirement(abilities)) {
            add("${entry.name} needs ${entry.multiclassRequirementText} to multiclass out of.")
        }
    }
}

fun Character.planLevelUp(className: String, compendium: Compendium): LevelUpPlan {
    val entry = compendium.classNamed(className)
        ?: classNamed(className)?.let { cl ->
            // Class from a pack that's no longer loaded: level it with what the character remembers.
            ClassEntry(name = cl.name, hitDie = cl.hitDie, casterType = cl.casterType, spellcastingAbility = cl.spellcastingAbility?.short)
        }
        ?: ClassEntry(name = className)
    val existing = classNamed(entry.name)
    val isNew = existing == null
    val newClassLevel = (existing?.level ?: 0) + 1
    val newLevel = level + 1
    val subclass = existing?.subclass ?: ""

    val problems = buildList {
        if (level >= 20) add("Level 20 is the highest character level.")
        if (isNew) addAll(multiclassProblems(entry, compendium))
    }

    val after = existing?.copy(level = newClassLevel)
        ?: compendium.classLevelFor(entry.name, 1, "", first = false)
        ?: entry.toClassLevel(1, "", first = false)
    val afterClasses = if (isNew) classes + after else classes.map { if (it.isNamed(entry.name)) after else it }
    val slotsBefore = maxSpellSlots
    val slotsAfter = maxSpellSlots(afterClasses)
    val pactLevelAfter = afterClasses.filter { it.effectiveCasterType == CasterType.PACT }.sumOf { it.level }

    val featLevel = newClassLevel in entry.featLevels
    return LevelUpPlan(
        className = entry.name,
        newClassLevel = newClassLevel,
        newCharacterLevel = newLevel,
        isNewClass = isNew,
        hitDie = entry.hitDie,
        fixedHp = fixedHpPerLevel(entry.hitDie, abilities.con) + hpPerLevelBonus,
        features = compendium.featuresAt(entry.name, subclass, newClassLevel),
        choosesSubclass = newClassLevel == entry.subclassLevel && subclass.isBlank(),
        subclassOptions = compendium.subclassesOf(entry.name),
        getsFeat = featLevel,
        epicBoon = featLevel && newClassLevel == 19,
        newCantrips = (entry.cantripsAt(newClassLevel) - if (isNew) 0 else entry.cantripsAt(newClassLevel - 1)).coerceAtLeast(0),
        newPreparedSpells = (entry.preparedAt(newClassLevel) - if (isNew) 0 else entry.preparedAt(newClassLevel - 1)).coerceAtLeast(0),
        maxSpellLevel = maxSpellLevelFor(after.effectiveCasterType, newClassLevel),
        slotChanges = List(9) { i -> slotsAfter[i] - slotsBefore[i] },
        pactSlotsAfter = if (pactLevelAfter > 0) pactSlotCount(pactLevelAfter) else 0,
        pactSlotLevelAfter = if (pactLevelAfter > 0) pactSlotLevel(pactLevelAfter) else 0,
        proficiencyBonusAfter = proficiencyBonus(newLevel),
        newTraining = if (isNew) entry.multiclassTrainingSet - allTraining else emptySet(),
        skillChoices = if (isNew) entry.multiclassSkillChoices else 0,
        skillOptions = entry.skillOptionSet - skillProficiencies,
        problems = problems,
    )
}

/**
 * Applies a level up. Current HP goes up by the same amount as max HP, so a
 * wounded character stays wounded. Returns the character unchanged if the
 * level up isn't allowed.
 */
fun Character.levelUp(className: String, compendium: Compendium, choices: LevelUpChoices = LevelUpChoices()): Character {
    val plan = planLevelUp(className, compendium)
    if (!plan.allowed) return this

    val subclass = choices.subclass.trim()
    val existing = classNamed(plan.className)
    val newClasses = if (existing == null) {
        val cl = compendium.classLevelFor(plan.className, 1, subclass, first = false)
            ?: ClassEntry(name = plan.className, hitDie = plan.hitDie).toClassLevel(1, subclass, first = false)
        classes + cl
    } else {
        classes.map { cl ->
            if (!cl.isNamed(plan.className)) cl
            else {
                val sub = if (subclass.isNotBlank()) subclass else cl.subclass
                // A subclass can add spellcasting (Eldritch Knight); refresh from the pack.
                val refreshed = compendium.classLevelFor(cl.name, cl.level + 1, sub, first = cl === classes.first())
                cl.copy(
                    level = cl.level + 1,
                    subclass = sub,
                    casterType = refreshed?.casterType ?: cl.casterType,
                    spellcastingAbility = refreshed?.spellcastingAbility ?: cl.spellcastingAbility,
                )
            }
        }
    }

    val cap = if (plan.epicBoon) 30 else 20
    var scores = abilities
    choices.abilityIncreases.forEach { (a, n) ->
        if (n > 0) scores = scores.with(a, (scores[a] + n).coerceAtMost(maxOf(cap, scores[a])))
    }

    val hpAdjust = choices.hpRoll?.let { roll ->
        val gained = (roll.coerceIn(1, plan.hitDie) + abilityModifier(scores.con)).coerceAtLeast(1)
        gained - fixedHpPerLevel(plan.hitDie, scores.con)
    } ?: 0

    val feat = choices.feat.trim()
    val sourceClass = plan.className
    val updated = copy(
        classes = newClasses,
        abilities = scores,
        hpRollAdjustment = hpRollAdjustment + hpAdjust,
        feats = if (feat.isNotEmpty() && (feat !in feats || compendium.featNamed(feat)?.repeatable == true)) feats + feat else feats,
        skillProficiencies = skillProficiencies + choices.newSkills,
        spells = spells + choices.newSpells
            .filter { s -> spells.none { it.name.equals(s.name, ignoreCase = true) } }
            .map { if (it.sourceClass.isBlank()) it.copy(sourceClass = sourceClass) else it },
    )
    val delta = updated.maxHp - maxHp
    return updated.copy(currentHp = (currentHp + delta.coerceAtLeast(0)).coerceAtMost(updated.maxHp)).normalized()
}

/** Removes the last level gained in [className] (for fixing mistakes). HP gained from a roll isn't undone. */
fun Character.removeLevel(className: String): Character {
    val cl = classNamed(className) ?: return this
    if (cl === classes.first() && cl.level <= 1) return this
    val newClasses = if (cl.level <= 1) classes.filterNot { it.isNamed(className) } else classes.map { if (it.isNamed(className)) it.copy(level = it.level - 1) else it }
    val updated = copy(classes = newClasses)
    val delta = updated.maxHp - maxHp
    return updated.copy(currentHp = (currentHp + delta).coerceIn(0, updated.maxHp)).normalized()
}
