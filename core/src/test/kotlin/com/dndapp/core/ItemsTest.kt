package com.dndapp.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ItemsTest {
    private val srd = Compendium(listOf(Compendium.bundledPack()))
    private fun srdItem(name: String) = assertNotNull(srd.items.firstOrNull { it.name == name }, name).newCopy()
    private fun Character.give(name: String, equipped: Boolean = true, attuned: Boolean = false): Character {
        val item = srdItem(name).copy(equipped = equipped, attuned = attuned)
        return copy(inventory = inventory + item)
    }

    private val fighter = newCharacter(
        "Brakka", BuiltInClasses.FIGHTER, level = 5,
        abilities = AbilityScores(str = 16, dex = 14, con = 14, int = 10, wis = 12, cha = 8),
    )

    @Test
    fun bundledPackHasWeaponsArmorAndMagicItems() {
        assertEquals(38, srd.items.count { it.kind == ItemKind.WEAPON && it.rarity.isBlank() })
        assertEquals(12, srd.items.count { it.kind == ItemKind.ARMOR && it.rarity.isBlank() })
        val longsword = srdItem("Longsword")
        assertEquals(WeaponCategory.MARTIAL, longsword.weaponCategory)
        assertEquals("1d10", longsword.versatileDamage)
        assertEquals("Sap", longsword.mastery)
        assertEquals(1, srdItem("Ring of Protection").acBonus)
        assertTrue(srdItem("Weapon +1").needsBaseItem)
        assertEquals(2, srdItem("Dwarven Plate").magicBonus)
    }

    @Test
    fun unarmoredAcAndClassFeatures() {
        assertEquals(12, fighter.calculateArmorClass().total)
        val barbarian = newCharacter("Ug", BuiltInClasses.BARBARIAN, abilities = AbilityScores(dex = 14, con = 16))
        assertEquals(15, barbarian.calculateArmorClass().total) // 10 + 2 + 3
        assertEquals(17, barbarian.give("Shield").calculateArmorClass().total)
        val monk = newCharacter("Li", BuiltInClasses.MONK, abilities = AbilityScores(dex = 16, wis = 14))
        assertEquals(15, monk.calculateArmorClass().total) // 10 + 3 + 2
        // Monks lose Unarmored Defense with a shield (and aren't trained with one).
        assertEquals(13, monk.give("Shield").calculateArmorClass().total)
    }

    @Test
    fun armorAndShieldAc() {
        assertEquals(18, fighter.give("Chain Mail").give("Shield").calculateArmorClass().total)
        assertEquals(17, fighter.give("Half-Plate Armor").copy(abilities = fighter.abilities.with(Ability.DEX, 18)).calculateArmorClass().total) // 15 + Dex max 2
        assertEquals(13, fighter.give("Leather Armor").calculateArmorClass().total) // 11 + 2
        assertEquals(21, fighter.give("Plate Armor").give("Shield +1").calculateArmorClass().total) // 18 + 3
        // Unequipped armor doesn't count.
        assertEquals(12, fighter.give("Plate Armor", equipped = false).calculateArmorClass().total)
    }

    @Test
    fun defenseFightingStyleAndMagicItems() {
        val withDefense = fighter.copy(feats = listOf("Defense"))
        assertEquals(12, withDefense.calculateArmorClass().total) // no armor, no bonus
        assertEquals(17, withDefense.give("Chain Mail").calculateArmorClass().total)
        val ring = fighter.give("Chain Mail").give("Ring of Protection")
        assertEquals(16, ring.calculateArmorClass().total) // not attuned
        assertEquals(1, ring.calculateArmorClass().warnings.size)
        val attuned = fighter.give("Chain Mail").give("Ring of Protection", attuned = true)
        assertEquals(17, attuned.calculateArmorClass().total)
        assertEquals(fighter.savingThrowBonus(Ability.WIS) + 1, attuned.savingThrowBonus(Ability.WIS))
    }

    @Test
    fun untrainedArmorAndShield() {
        val wizard = newCharacter("Zed", BuiltInClasses.WIZARD, abilities = AbilityScores(str = 10, dex = 14))
        val plate = wizard.give("Plate Armor").calculateArmorClass()
        assertEquals(18, plate.total)
        assertEquals(2, plate.warnings.size) // untrained + Strength 15
        assertEquals(20, wizard.give("Plate Armor").effectiveSpeed)
        assertEquals(12, wizard.give("Shield").calculateArmorClass().total) // no shield training
        assertEquals(14, wizard.copy(extraTraining = setOf(Training.SHIELDS)).give("Shield").calculateArmorClass().total)
    }

    @Test
    fun effectiveAcUsesManualValueUnlessAuto() {
        val manual = fighter.copy(autoArmorClass = false, armorClass = 19)
        assertEquals(19, manual.effectiveArmorClass)
        assertEquals(12, manual.copy(autoArmorClass = true).effectiveArmorClass)
    }

    @Test
    fun onlyOneArmorAndOneShieldEquipped() {
        val c = fighter.give("Chain Mail").give("Leather Armor", equipped = false).give("Longsword").give("Dagger")
        val leatherId = c.inventory.first { it.name == "Leather Armor" }.id
        val after = c.setEquipped(leatherId, true)
        assertEquals(listOf("Leather Armor"), after.inventory.filter { it.kind == ItemKind.ARMOR && it.equipped }.map { it.name })
        assertEquals(2, after.inventory.count { it.kind == ItemKind.WEAPON && it.equipped })
    }

    @Test
    fun attunementLimitIsThree() {
        var c = fighter
        repeat(4) { c = c.copy(inventory = c.inventory + Item(name = "Trinket $it", requiresAttunement = true)) }
        c.inventory.take(3).forEach { c = c.setAttuned(it.id, true)!! }
        assertNull(c.setAttuned(c.inventory[3].id, true))
        assertNotNull(c.setAttuned(c.inventory[0].id, false))
    }

    @Test
    fun proficiencyByClass() {
        val rogue = newCharacter("Vex", BuiltInClasses.ROGUE)
        assertTrue(rogue.isProficientWith(srdItem("Rapier")))
        assertTrue(rogue.isProficientWith(srdItem("Scimitar")))
        assertFalse(rogue.isProficientWith(srdItem("Longsword")))
        val monk = newCharacter("Li", BuiltInClasses.MONK)
        assertTrue(monk.isProficientWith(srdItem("Shortsword")))
        assertFalse(monk.isProficientWith(srdItem("Rapier")))
        val wizard = newCharacter("Zed", BuiltInClasses.WIZARD)
        assertTrue(wizard.isProficientWith(srdItem("Dagger")))
        assertFalse(wizard.isProficientWith(srdItem("Longbow")))
        assertTrue(wizard.isProficientWith(srdItem("Longbow").copy(proficient = true)))
    }

    @Test
    fun meleeRangedAndFinesseAttacks() {
        // Fighter 5: STR +3, DEX +2, PB +3.
        val c = fighter.give("Longsword").give("Longbow").give("Rapier")
        val sword = c.attacks.first { it.name == "Longsword" }
        assertEquals(Ability.STR, sword.ability)
        assertEquals(6, sword.toHit)
        assertEquals("1d8 + 3", sword.damage.toString())
        assertEquals("1d10 + 3", sword.versatileDamage.toString())
        val bow = c.attacks.first { it.name == "Longbow" }
        assertEquals(Ability.DEX, bow.ability)
        assertEquals(5, bow.toHit)
        assertEquals("1d8 + 2", bow.damage.toString())
        val rapier = c.attacks.first { it.name == "Rapier" }
        assertEquals(Ability.STR, rapier.ability) // STR is higher
        val dexy = c.copy(abilities = c.abilities.with(Ability.DEX, 18))
        assertEquals(Ability.DEX, dexy.attacks.first { it.name == "Rapier" }.ability)
        assertEquals(7, dexy.attacks.first { it.name == "Rapier" }.toHit)
    }

    @Test
    fun magicWeaponFightingStylesAndUntrained() {
        val plusOne = srdItem("Weapon +1").withBase(srdItem("Longbow")).copy(name = "Longbow +1", equipped = true)
        val archer = fighter.copy(feats = listOf("Archery"), inventory = listOf(plusOne))
        val atk = archer.attacks.first()
        assertEquals(2 + 3 + 1 + 2, atk.toHit)
        assertEquals("1d8 + 3", atk.damage.toString())

        val dueling = fighter.copy(feats = listOf("Dueling")).give("Longsword")
        assertEquals("1d8 + 5", dueling.attacks.first().damage.toString())
        val gwf = fighter.copy(feats = listOf("Great Weapon Fighting")).give("Greatsword")
        assertTrue(gwf.attacks.first().greatWeaponFighting)

        val wizard = newCharacter("Zed", BuiltInClasses.WIZARD, abilities = AbilityScores(str = 10)).give("Longsword")
        assertEquals(0, wizard.attacks.first().toHit)
        assertFalse(wizard.attacks.first().proficient)
    }

    @Test
    fun classFeaturesOnAttacks() {
        val rogue = newCharacter("Vex", BuiltInClasses.ROGUE, level = 5, abilities = AbilityScores(dex = 16)).give("Shortsword").give("Club")
        assertEquals(3, rogue.attacks.first { it.name == "Shortsword" }.sneakAttackDice)
        assertEquals(0, rogue.attacks.first { it.name == "Club" }.sneakAttackDice)

        val barbarian = newCharacter("Ug", BuiltInClasses.BARBARIAN, level = 9, abilities = AbilityScores(str = 18)).give("Greataxe")
        assertEquals(3, barbarian.attacks.first().rageDamage)

        val monk = newCharacter("Li", BuiltInClasses.MONK, level = 5, abilities = AbilityScores(str = 10, dex = 16)).give("Quarterstaff")
        val staff = monk.attacks.first { it.name == "Quarterstaff" }
        assertEquals(Ability.DEX, staff.ability)
        assertEquals("1d8 + 3", staff.damage.toString()) // Martial Arts d8 at level 5
        assertEquals("1d8 + 3", monk.unarmedStrike().damage.toString())
        assertEquals("2", fighter.copy(abilities = AbilityScores(str = 12)).unarmedStrike().damage.toString())
    }

    @Test
    fun parsesDice() {
        assertEquals("2d6 + 3", DiceExpression.parse("2d6+3").toString())
        assertEquals("1d20", DiceExpression.parse("d20").toString())
        assertEquals("3d6 + 1d4 − 1", DiceExpression.parse("1d6 + 2d6 + 1d4 - 1").toString())
        assertNull(DiceExpression.parse("fireball"))
        assertNull(DiceExpression.parse("2d6 fire"))
        assertEquals("2d6", DiceExpression.find("deals 2d6 Fire damage").toString())
        assertEquals("1d4 + 1", DiceExpression.find("A dart deals 1d4 + 1 Force damage").toString())
    }

    @Test
    fun rollsWithinRangeAndCritsDoubleDice() {
        val r = Random(42)
        val expr = DiceExpression.parse("2d6+3")!!
        repeat(200) {
            val roll = expr.roll(r)
            assertTrue(roll.total in 5..15)
            assertEquals(2, roll.dice.size)
        }
        assertEquals(4, expr.roll(r, critical = true).dice.size)
        repeat(100) { assertTrue(expr.roll(r, minFace = 3).dice.all { it.value >= 3 }) }
        repeat(100) {
            val adv = rollD20(5, RollMode.ADVANTAGE, r)
            assertEquals(adv.rolls.max(), adv.kept)
            val dis = rollD20(5, RollMode.DISADVANTAGE, r)
            assertEquals(dis.rolls.min(), dis.kept)
        }
    }

    @Test
    fun spellDiceFromDescriptions() {
        val wizard = newCharacter("Zed", BuiltInClasses.WIZARD, level = 5, abilities = AbilityScores(int = 16))
        fun spell(name: String) = srd.spell(name)!!.toSpell()
        val fireball = wizard.spellDice(spell("Fireball"))!!
        assertEquals("8d6", fireball.dice.toString())
        assertEquals("Fire damage", fireball.effect)
        assertEquals(Ability.DEX, fireball.save)
        assertEquals("10d6", wizard.spellDice(spell("Fireball"), slotLevel = 5)!!.dice.toString())

        val fireBolt = wizard.spellDice(spell("Fire Bolt"))!!
        assertEquals("2d10", fireBolt.dice.toString()) // level 5 cantrip
        assertTrue(fireBolt.attackRoll)

        val cleric = newCharacter("Ama", BuiltInClasses.CLERIC, level = 3, abilities = AbilityScores(wis = 16))
        val cure = cleric.spellDice(spell("Cure Wounds"), slotLevel = 2)!!
        assertEquals("4d8 + 3", cure.dice.toString())
        assertEquals("healing", cure.effect)

        val missile = wizard.spellDice(spell("Magic Missile"), slotLevel = 3)!!
        assertEquals("1d4 + 1", missile.dice.toString())
        assertEquals(1, missile.notes.size)

        assertNull(wizard.spellDice(spell("Mage Hand")))
        assertEquals("3d6", wizard.spellDice(spell("Mage Hand").copy(dice = "3d6"))!!.dice.toString())
    }

    @Test
    fun itemPacksAndSavesRoundTrip() {
        val loot = """
            {"format":"party-sheet-pack","id":"loot-1","name":"Crypt loot","items":[
              {"name":"Frostbite","kind":"weapon","weaponCategory":"martial","damage":"1d8","damageType":"Slashing",
               "versatileDamage":"1d10","properties":["Versatile"],"magicBonus":1,"extraDamage":"1d6 Cold",
               "rarity":"Rare","requiresAttunement":true},
              {"name":"Mystery thing","kind":"teapot"}
            ]}
        """.trimIndent()
        val pack = Compendium.parsePack(loot)
        assertTrue(pack.problems().isEmpty(), pack.problems().toString())
        assertEquals(ItemKind.GEAR, pack.items[1].kind) // unknown kind falls back
        val merged = Compendium(listOf(Compendium.bundledPack(), pack))
        assertEquals("Crypt loot", merged.packOf(merged.items.first { it.name == "Frostbite" })?.name)

        val c = fighter.addItem(pack.items[0])
        val id = c.inventory[0].id
        val ready = c.setEquipped(id, true).setAttuned(id, true)!!
        val atk = ready.attacks.first()
        assertEquals(7, atk.toHit)
        assertEquals("1d6", atk.extraDamage.toString())

        val back = CharacterCodec.decodeOne(CharacterCodec.encodeOne(ready.copy(coins = Coins(gp = 12))))
        assertEquals(ready.inventory, back.inventory)
        assertEquals(12, back.coins.gp)
        // Old saves without the new fields still load, with typed-in AC.
        val old = CharacterCodec.decodeOne("""{"name":"Old","characterClass":"BARD","armorClass":14}""")
        assertFalse(old.autoArmorClass)
        assertEquals(14, old.effectiveArmorClass)
    }
}
