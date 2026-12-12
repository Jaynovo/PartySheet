package com.dndapp.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LevelUpTest {
    private val srd = Compendium(listOf(Compendium.bundledPack()))

    @Test fun levelUpSameClassAddsFixedHpAndFeatures() {
        val c = newCharacter("F", BuiltInClasses.FIGHTER, 1, AbilityScores(con = 14))
        val plan = c.planLevelUp("Fighter", srd)
        assertTrue(plan.allowed)
        assertEquals(2, plan.newClassLevel)
        assertEquals(8, plan.fixedHp)
        assertTrue(plan.features.any { it.name == "Action Surge" }, plan.features.map { it.name }.toString())
        val up = c.levelUp("Fighter", srd)
        assertEquals(2, up.level)
        assertEquals(c.maxHp + 8, up.maxHp)
        assertEquals(up.maxHp, up.currentHp)
    }

    @Test fun woundedCharacterStaysWounded() {
        val c = newCharacter("F", BuiltInClasses.FIGHTER, 1, AbilityScores(con = 14)).copy(currentHp = 3)
        assertEquals(11, c.levelUp("Fighter", srd).currentHp)
    }

    @Test fun rolledHpIsKept() {
        val c = newCharacter("F", BuiltInClasses.FIGHTER, 1, AbilityScores(con = 14))
        val up = c.levelUp("Fighter", srd, LevelUpChoices(hpRoll = 9))
        assertEquals(c.maxHp + 11, up.maxHp)
        val low = c.levelUp("Fighter", srd, LevelUpChoices(hpRoll = 1))
        assertEquals(c.maxHp + 3, low.maxHp)
    }

    @Test fun subclassAndFeatLevels() {
        val c = newCharacter("F", BuiltInClasses.FIGHTER, 2)
        val plan = c.planLevelUp("Fighter", srd)
        assertTrue(plan.choosesSubclass)
        assertTrue(plan.subclassOptions.any { it.name == "Champion" })
        val three = c.levelUp("Fighter", srd, LevelUpChoices(subclass = "Champion"))
        assertEquals("Champion", three.primaryClass.subclass)
        assertTrue(three.planLevelUp("Fighter", srd).getsFeat)
        val four = three.levelUp("Fighter", srd, LevelUpChoices(abilityIncreases = mapOf(Ability.STR to 2), feat = "Ability Score Improvement"))
        assertEquals(12, four.abilities.str)
        assertEquals(listOf("Ability Score Improvement"), four.feats)
        // Fighters get an extra feat at 6.
        assertTrue(newCharacter("F", BuiltInClasses.FIGHTER, 5).planLevelUp("Fighter", srd).getsFeat)
        assertFalse(newCharacter("W", BuiltInClasses.WIZARD, 5).planLevelUp("Wizard", srd).getsFeat)
    }

    @Test fun abilityScoresCapAt20() {
        val c = newCharacter("F", BuiltInClasses.FIGHTER, 3, AbilityScores(str = 19))
        assertEquals(20, c.levelUp("Fighter", srd, LevelUpChoices(abilityIncreases = mapOf(Ability.STR to 2))).abilities.str)
    }

    @Test fun spellPicksAndSlots() {
        val w = newCharacter("W", BuiltInClasses.WIZARD, 2, AbilityScores(int = 16))
        val plan = w.planLevelUp("Wizard", srd)
        assertEquals(1, plan.newPreparedSpells)
        assertEquals(0, plan.newCantrips)
        assertEquals(2, plan.maxSpellLevel)
        assertEquals(listOf(1, 2, 0, 0, 0, 0, 0, 0, 0), plan.slotChanges)
        assertEquals(1, newCharacter("W", BuiltInClasses.WIZARD, 3).planLevelUp("Wizard", srd).newCantrips)
        val up = w.levelUp("Wizard", srd, LevelUpChoices(newSpells = listOf(srd.spell("Misty Step")!!.toSpell())))
        assertEquals("Wizard", up.spells.single().sourceClass)
    }

    @Test fun multiclassNeedsThirteenInPrimaryAbilities() {
        val weak = newCharacter("F", BuiltInClasses.FIGHTER, 3, AbilityScores(str = 15, int = 12))
        val plan = weak.planLevelUp("Wizard", srd)
        assertFalse(plan.allowed)
        assertTrue(plan.problems.single().contains("INT 13"))
        assertEquals(weak, weak.levelUp("Wizard", srd))

        val strong = weak.copy(abilities = weak.abilities.with(Ability.INT, 13))
        val ok = strong.planLevelUp("Wizard", srd)
        assertTrue(ok.allowed)
        assertTrue(ok.isNewClass)
        assertEquals(4, ok.fixedHp)
        val mc = strong.levelUp("Wizard", srd)
        assertEquals(listOf("Fighter", "Wizard"), mc.classes.map { it.name })
        assertEquals(4, mc.level)
        // Wizard gives no saves when multiclassed.
        assertEquals(setOf(Ability.STR, Ability.CON), mc.savingThrowProficiencies)
        // Monk needs both Dex and Wis.
        val monkPlan = strong.copy(abilities = strong.abilities.with(Ability.DEX, 14)).planLevelUp("Monk", srd)
        assertTrue(monkPlan.problems.single().contains("DEX and WIS 13"))
    }

    @Test fun multiclassingOutAlsoNeedsTheCurrentClassesAbility() {
        val c = newCharacter("W", BuiltInClasses.WIZARD, 3, AbilityScores(int = 12, str = 16))
        assertTrue(c.planLevelUp("Fighter", srd).problems.single().contains("multiclass out of"))
    }

    @Test fun newClassGivesMulticlassTrainingAndSkillPicks() {
        val c = newCharacter("W", BuiltInClasses.WIZARD, 3, AbilityScores(int = 14, dex = 14, wis = 13))
        val plan = c.planLevelUp("Ranger", srd)
        assertTrue(Training.MARTIAL_WEAPONS in plan.newTraining)
        assertEquals(1, plan.skillChoices)
        val up = c.levelUp("Ranger", srd, LevelUpChoices(newSkills = setOf(Skill.SURVIVAL)))
        assertTrue(Skill.SURVIVAL in up.skillProficiencies)
        assertTrue(Training.MARTIAL_WEAPONS in up.allTraining)
    }

    @Test fun cantLevelPast20() {
        assertFalse(newCharacter("F", BuiltInClasses.FIGHTER, 20).planLevelUp("Fighter", srd).allowed)
    }

    @Test fun removeLevelUndoesALevel() {
        val c = newCharacter("F", BuiltInClasses.FIGHTER, 3, AbilityScores(int = 13))
        val mc = c.levelUp("Wizard", srd)
        assertEquals(c.classes, mc.removeLevel("Wizard").classes)
        assertEquals(c.maxHp, mc.removeLevel("Wizard").maxHp)
        assertEquals(newCharacter("F", BuiltInClasses.FIGHTER, 1).classes, newCharacter("F", BuiltInClasses.FIGHTER, 1).removeLevel("Fighter").classes)
    }

    @Test fun customClassFromAPackLevelsUp() {
        val pack = Compendium.parsePack(
            """
            {"format":"party-sheet-pack","id":"hb","name":"Homebrew",
             "classes":[{"name":"Blood Hunter","hitDie":10,"casterType":"none","savingThrows":["Strength","Intelligence"],
               "primaryAbility":["Strength","Dexterity"],"weaponTraining":["Simple weapons","Martial weapons"],
               "armorTraining":["Light armor","Medium armor","Shields"],"multiclassTraining":["Martial weapons"],
               "featLevels":[4,8,12,16,19]}],
             "classFeatures":[{"className":"Blood Hunter","level":2,"name":"Crimson Rite"}],
             "subclasses":[{"className":"Blood Hunter","name":"Order of the Mutant","casterType":"third","spellcastingAbility":"WIS"}]}
            """.trimIndent(),
        )
        assertEquals(emptyList(), pack.problems())
        val comp = Compendium(listOf(Compendium.bundledPack(), pack))
        assertEquals(1, comp.customClasses.size)
        val entry = comp.classNamed("blood hunter")!!
        val c = newCharacter("B", entry, 1, AbilityScores(con = 12))
        assertEquals(setOf(Ability.STR, Ability.INT), c.savingThrowProficiencies)
        assertEquals(11, c.maxHp)
        assertEquals("Crimson Rite", c.planLevelUp("Blood Hunter", comp).features.single().name)
        val three = c.levelUp("Blood Hunter", comp).levelUp("Blood Hunter", comp, LevelUpChoices(subclass = "Order of the Mutant"))
        assertEquals(CasterType.THIRD, three.primaryClass.casterType)
        assertEquals(Ability.WIS, three.spellcastingAbility)
        assertEquals(2, three.maxSpellSlots[0])
    }

    @Test fun conditionsTrackIncapacitationAndSpeed() {
        val c = newCharacter("C", BuiltInClasses.CLERIC, 3).copy(concentratingOn = "Bless")
        val grappled = c.toggleCondition(Condition.GRAPPLED)
        assertEquals(0, grappled.effectiveSpeed)
        assertEquals("Bless", grappled.concentratingOn)
        val stunned = c.toggleCondition(Condition.STUNNED)
        assertTrue(stunned.isIncapacitated)
        assertEquals(null, stunned.concentratingOn)
        assertTrue(stunned.conditionReminders().any { it.contains("Strength and Dexterity") })
        assertTrue(Condition.UNCONSCIOUS in c.copy(currentHp = 0).activeConditions)
        assertEquals(emptySet(), stunned.toggleCondition(Condition.STUNNED).conditions)
    }
}
