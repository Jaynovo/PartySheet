package com.dndapp.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RulesTest {
    private fun fighter(level: Int = 1, con: Int = 14) =
        newCharacter("Test", BuiltInClasses.FIGHTER, level, AbilityScores(con = con))

    @Test fun modifiers() {
        assertEquals(-5, abilityModifier(1))
        assertEquals(-1, abilityModifier(9))
        assertEquals(0, abilityModifier(10))
        assertEquals(0, abilityModifier(11))
        assertEquals(5, abilityModifier(20))
    }

    @Test fun proficiency() {
        assertEquals(listOf(2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 6, 6, 6, 6), (1..20).map(::proficiencyBonus))
    }

    @Test fun maxHpFixedValues() {
        // Fighter d10, CON 14 (+2): 12 at level 1, +8 per level.
        assertEquals(12, fighter(1).maxHp)
        assertEquals(44, fighter(5).maxHp)
        // Wizard d6, CON 8 (-1): 5, then +3 per level.
        assertEquals(8, calculatedMaxHp(BuiltInClasses.WIZARD, 2, 8))
        // Override wins.
        assertEquals(50, fighter(5).copy(maxHpOverride = 50).maxHp)
    }

    @Test fun damageHitsTempHpFirst() {
        val c = fighter(5).grantTempHp(5)
        val r = c.takeDamage(8).character
        assertEquals(0, r.tempHp)
        assertEquals(41, r.currentHp)
    }

    @Test fun tempHpDoesNotStack() {
        assertEquals(8, fighter().grantTempHp(8).grantTempHp(5).tempHp)
        assertEquals(10, fighter().grantTempHp(8).grantTempHp(10).tempHp)
    }

    @Test fun healCapsAtMaxAndResetsDeathSaves() {
        val down = fighter().takeDamage(12).character
        assertEquals(0, down.currentHp)
        val failing = down.takeDamage(1).character
        assertEquals(1, failing.deathSaves.failures)
        val healed = failing.heal(100)
        assertEquals(12, healed.currentHp)
        assertEquals(DeathSaves(), healed.deathSaves)
    }

    @Test fun massiveDamageKills() {
        val r = fighter().takeDamage(24) // 12 to drop, 12 overflow >= max 12
        assertTrue(r.instantDeath)
        assertTrue(r.character.deathSaves.isDead)
        assertFalse(fighter().takeDamage(23).instantDeath)
    }

    @Test fun critAtZeroIsTwoFailures() {
        val r = fighter().takeDamage(12).character.takeDamage(3, critical = true).character
        assertEquals(2, r.deathSaves.failures)
    }

    @Test fun deathSaves() {
        val down = fighter().takeDamage(12).character
        val stable = down.rollDeathSave(DeathSaveRoll.SUCCESS).rollDeathSave(DeathSaveRoll.SUCCESS).rollDeathSave(DeathSaveRoll.SUCCESS)
        assertTrue(stable.deathSaves.isStable)
        assertEquals(1, down.rollDeathSave(DeathSaveRoll.NAT_20).currentHp)
        assertEquals(2, down.rollDeathSave(DeathSaveRoll.NAT_1).deathSaves.failures)
    }

    @Test fun concentration() {
        val wiz = newCharacter("W", BuiltInClasses.WIZARD, 5, AbilityScores(int = 16, con = 14))
        val bless = Spell(name = "Bless", level = 1, concentration = true)
        val casting = wiz.castSpell(bless)!!
        assertEquals("Bless", casting.concentratingOn)
        assertEquals(10, casting.takeDamage(7).concentrationSaveDc)
        assertEquals(15, casting.takeDamage(30).concentrationSaveDc)
        assertEquals(30, concentrationDc(100))
        // Dropping to 0 ends concentration.
        val down = casting.takeDamage(1000)
        assertNull(down.character.concentratingOn)
        assertNull(down.concentrationSaveDc)
    }

    @Test fun fullCasterSlots() {
        assertEquals(listOf(2, 0, 0, 0, 0, 0, 0, 0, 0), maxSpellSlots(CasterType.FULL, 1))
        assertEquals(listOf(4, 3, 2, 0, 0, 0, 0, 0, 0), maxSpellSlots(CasterType.FULL, 5))
        assertEquals(listOf(4, 3, 3, 3, 3, 2, 2, 1, 1), maxSpellSlots(CasterType.FULL, 20))
    }

    @Test fun halfCasterSlots2024() {
        assertEquals(listOf(2, 0, 0, 0, 0, 0, 0, 0, 0), maxSpellSlots(CasterType.HALF, 1))
        assertEquals(listOf(4, 2, 0, 0, 0, 0, 0, 0, 0), maxSpellSlots(CasterType.HALF, 5))
        assertEquals(listOf(4, 3, 3, 3, 2, 0, 0, 0, 0), maxSpellSlots(CasterType.HALF, 20))
    }

    @Test fun pactMagic() {
        assertEquals(listOf(1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 3, 3, 3, 3, 3, 3, 4, 4, 4, 4), (1..20).map(::pactSlotCount))
        assertEquals(listOf(1, 1, 2, 2, 3, 3, 4, 4, 5, 5), (1..10).map(::pactSlotLevel))
        assertEquals(5, pactSlotLevel(20))
        val lock = newCharacter("L", BuiltInClasses.WARLOCK, 3, AbilityScores(cha = 16))
        val hex = Spell(name = "Hex", level = 1, concentration = true)
        val once = lock.castSpell(hex)!!
        val twice = once.castSpell(hex)!!
        assertNull(twice.castSpell(hex))
        assertEquals(2, twice.shortRest().pactSlotsRemaining)
    }

    @Test fun slotUseAndUpcast() {
        val cleric = newCharacter("C", BuiltInClasses.CLERIC, 3, AbilityScores(wis = 16))
        val cure = Spell(name = "Cure Wounds", level = 1)
        val up = cleric.castSpell(cure, slotLevel = 2)!!
        assertEquals(1, up.slotsRemaining(2))
        assertEquals(4, up.slotsRemaining(1))
        assertNull(cleric.castSpell(cure, slotLevel = 3))
        assertNotNull(cleric.castSpell(Spell(name = "Guidance", level = 0)))
        assertEquals(2, up.restoreSlot(2).slotsRemaining(2))
    }

    @Test fun longRest() {
        val c = fighter(5).copy(exhaustion = 2).takeDamage(30).character.grantTempHp(4).spendHitDie(6)
        val rested = c.longRest()
        assertEquals(rested.maxHp, rested.currentHp)
        assertEquals(0, rested.tempHp)
        assertEquals(rested.level, rested.hitDiceAvailable)
        assertEquals(1, rested.exhaustion)
    }

    @Test fun hitDice() {
        val hurt = fighter(3).takeDamage(10).character
        val healed = hurt.spendHitDie(5)
        assertEquals(hurt.currentHp + 7, healed.currentHp)
        assertEquals(2, healed.hitDiceAvailable)
    }

    @Test fun spellDcAndSaves() {
        val wiz = newCharacter("W", BuiltInClasses.WIZARD, 1, AbilityScores(int = 16))
        assertEquals(13, wiz.spellSaveDc)
        assertEquals(5, wiz.spellAttackBonus)
        assertEquals(5, wiz.savingThrowBonus(Ability.INT))
        assertNull(fighter().spellSaveDc)
    }

    @Test fun roundTrip() {
        val c = newCharacter("Round", BuiltInClasses.BARD, 4, AbilityScores(cha = 18))
            .copy(spells = listOf(Spell(name = "Healing Word", level = 1, prepared = true)), skillProficiencies = setOf(Skill.PERSUASION))
        val decoded = CharacterCodec.decode(CharacterCodec.encode(listOf(c)))
        assertEquals(listOf(c), decoded)
        assertEquals(c, CharacterCodec.decodeOne(CharacterCodec.encodeOne(c)))
    }
}
