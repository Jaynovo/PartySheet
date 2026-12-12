package com.dndapp.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MulticlassTest {
    private val compendium = Compendium(listOf(Compendium.bundledPack()))

    private fun multi(vararg parts: Pair<ClassEntry, Int>, abilities: AbilityScores = AbilityScores(con = 14)): Character {
        val classes = parts.mapIndexed { i, (e, lvl) -> e.toClassLevel(lvl, first = i == 0) }
        val c = Character(name = "M", classes = classes, abilities = abilities)
        return c.copy(currentHp = c.maxHp)
    }

    @Test fun characterLevelIsTheSumOfClassLevels() {
        val c = multi(BuiltInClasses.FIGHTER to 5, BuiltInClasses.WIZARD to 2)
        assertEquals(7, c.level)
        assertEquals(3, c.proficiencyBonus)
        assertEquals("Level 7 · Fighter 5 / Wizard 2", c.classSummary)
    }

    @Test fun hpUsesEachClassDieAndOnlyTheFirstLevelIsMax() {
        // Fighter 1: 10 + 2. Fighter 2-5: 4 x (6 + 2). Wizard 1-2: 2 x (4 + 2).
        val c = multi(BuiltInClasses.FIGHTER to 5, BuiltInClasses.WIZARD to 2)
        assertEquals(12 + 32 + 12, c.maxHp)
        assertEquals(mapOf(10 to 5, 6 to 2), c.hitDicePools)
    }

    @Test fun hitDiceAreSpentPerDieSize() {
        val c = multi(BuiltInClasses.FIGHTER to 2, BuiltInClasses.WIZARD to 1).copy(currentHp = 1)
        val after = c.spendHitDie(4, die = 6)
        assertEquals(0, after.hitDiceAvailable(6))
        assertEquals(2, after.hitDiceAvailable(10))
        assertEquals(1 + 4 + 2, after.currentHp)
        // Default: the biggest die left.
        assertEquals(1, c.spendHitDie(5).hitDiceAvailable(10))
        assertEquals(3, after.longRest().hitDiceAvailable)
    }

    @Test fun savesAndFullTrainingComeOnlyFromTheFirstClass() {
        val c = multi(BuiltInClasses.WIZARD to 1, BuiltInClasses.FIGHTER to 1)
        assertEquals(setOf(Ability.INT, Ability.WIS), c.savingThrowProficiencies)
        assertTrue(Training.MARTIAL_WEAPONS in c.allTraining)
        assertTrue(Training.MEDIUM_ARMOR in c.allTraining)
        assertFalse(Training.HEAVY_ARMOR in c.allTraining)
    }

    @Test fun singleCasterUsesItsOwnTable() {
        // Paladin 5 alone: half caster table = full caster level 3.
        assertEquals(listOf(4, 2, 0, 0, 0, 0, 0, 0, 0), multi(BuiltInClasses.PALADIN to 5).maxSpellSlots)
        // Fighter 3 / Paladin 2: only one spellcasting class, so Paladin 2's own table.
        assertEquals(listOf(2, 0, 0, 0, 0, 0, 0, 0, 0), multi(BuiltInClasses.FIGHTER to 3, BuiltInClasses.PALADIN to 2).maxSpellSlots)
    }

    @Test fun multipleCastersCombineOnTheMulticlassTable() {
        // Wizard 3 + Cleric 2 = caster level 5.
        assertEquals(listOf(4, 3, 2, 0, 0, 0, 0, 0, 0), multi(BuiltInClasses.WIZARD to 3, BuiltInClasses.CLERIC to 2).maxSpellSlots)
        // Paladin 3 (rounds up to 2) + Sorcerer 1 = 3.
        assertEquals(3, multiclassCasterLevel(multi(BuiltInClasses.PALADIN to 3, BuiltInClasses.SORCERER to 1).classes))
        assertEquals(listOf(4, 2, 0, 0, 0, 0, 0, 0, 0), multi(BuiltInClasses.PALADIN to 3, BuiltInClasses.SORCERER to 1).maxSpellSlots)
    }

    @Test fun eldritchKnightIsAThirdCaster() {
        val ek = BuiltInClasses.FIGHTER.toClassLevel(7, "Eldritch Knight")
        assertEquals(CasterType.THIRD, ek.effectiveCasterType)
        assertEquals(listOf(4, 2, 0, 0, 0, 0, 0, 0, 0), maxSpellSlots(listOf(ek)))
        // EK 7 (7 / 3 = 2) + Wizard 1 = caster level 3.
        val c = Character(name = "E", classes = listOf(ek, BuiltInClasses.WIZARD.toClassLevel(1, first = false)))
        assertEquals(3, multiclassCasterLevel(c.classes))
        assertEquals(Ability.INT, c.spellcastingAbility)
    }

    @Test fun warlockPactSlotsStaySeparate() {
        val c = multi(BuiltInClasses.WARLOCK to 3, BuiltInClasses.SORCERER to 2)
        assertEquals(listOf(3, 0, 0, 0, 0, 0, 0, 0, 0), c.maxSpellSlots)
        assertEquals(2, c.pactSlotsMax)
        assertEquals(2, c.pactSlotsLevel)
        assertFalse(c.isPactCaster)
        val hex = Spell(name = "Hex", level = 1)
        assertEquals(1, c.castSpell(hex, 1, usePactSlot = true)!!.pactSlotsUsed)
        assertEquals(1, c.castSpell(hex, 1)!!.spellSlotsUsed[0])
        assertTrue(multi(BuiltInClasses.WARLOCK to 3).isPactCaster)
    }

    @Test fun spellDcFollowsTheSpellsClass() {
        val c = multi(BuiltInClasses.CLERIC to 1, BuiltInClasses.WIZARD to 1, abilities = AbilityScores(int = 18, wis = 14))
        assertEquals(Ability.WIS, c.spellcastingAbility)
        assertEquals(Ability.INT, c.spellcastingAbilityFor(Spell(name = "Shield", level = 1, sourceClass = "Wizard")))
        assertEquals(14, c.spellSaveDc(Ability.INT))
    }

    @Test fun classFeaturesUseClassLevel() {
        val c = multi(BuiltInClasses.FIGHTER to 8, BuiltInClasses.ROGUE to 1, abilities = AbilityScores(dex = 16))
        val armed = c.copy(inventory = listOf(compendium.items.first { it.name == "Rapier" }.copy(equipped = true)))
        assertEquals(1, armed.attacks.first { it.name == "Rapier" }.sneakAttackDice)
    }

    @Test fun oldSingleClassSavesMigrate() {
        val old = """{"version":1,"characters":[{"name":"Old","characterClass":"PALADIN","subclass":"Devotion","level":6,"hitDiceSpent":2,"currentHp":30}]}"""
        val ch = CharacterCodec.decode(old).single()
        assertEquals(listOf("Paladin"), ch.classes.map { it.name })
        assertEquals(6, ch.level)
        assertEquals("Devotion", ch.primaryClass.subclass)
        assertEquals(4, ch.hitDiceAvailable)
        assertEquals(setOf(Ability.WIS, Ability.CHA), ch.savingThrowProficiencies)
        assertNull(ch.legacyClass)
        // Round trip keeps it.
        val again = CharacterCodec.decode(CharacterCodec.encode(listOf(ch))).single()
        assertEquals(ch, again)
    }

    @Test fun normalizedCapsTotalLevelAt20() {
        val c = multi(BuiltInClasses.FIGHTER to 15, BuiltInClasses.WIZARD to 10).normalized()
        assertEquals(20, c.level)
        assertEquals(5, c.classNamed("Wizard")!!.level)
    }
}
