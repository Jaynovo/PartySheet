package com.dndapp.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The example files in docs/examples (hand-written and DM-tool output) must import cleanly. */
class ExamplePacksTest {
    private fun examples(): List<File> {
        val dir = listOf(File("../docs/examples"), File("docs/examples")).first { it.isDirectory }
        return dir.listFiles { f -> f.extension == "json" }!!.sortedBy { it.name }
    }

    @Test
    fun everyExamplePackParsesWithoutProblems() {
        val files = examples()
        assertTrue(files.size >= 2, "expected the example packs, found ${files.map { it.name }}")
        for (f in files) {
            val pack = Compendium.parsePack(f.readText())
            assertEquals(emptyList(), pack.problems(), f.name)
            assertTrue(pack.entryCount > 0, f.name)
        }
    }

    @Test
    fun dmToolSampleKeepsEveryKindOfEntry() {
        val pack = Compendium.parsePack(File(examples().first().parentFile, "dm-tool-sample.json").readText())
        val c = Compendium(listOf(Compendium.bundledPack(), pack))

        val sword = c.items.first { it.name == "Frostbite" }
        assertEquals(ItemKind.WEAPON, sword.kind)
        assertEquals(WeaponCategory.MARTIAL, sword.weaponCategory)
        assertEquals("1d10", sword.versatileDamage)
        assertEquals(1, sword.magicBonus)
        assertTrue(sword.requiresAttunement)

        val plate = c.items.first { it.name == "Ashen Plate" }
        assertEquals(ArmorCategory.HEAVY, plate.armorCategory)
        assertEquals(18, plate.baseAc)
        assertTrue(plate.stealthDisadvantage)

        assertEquals(1, c.items.first { it.name == "Ring of Warding" }.acBonus)
        assertEquals(2, c.spells.first { it.name == "Frost Lance" }.level)
        assertTrue(c.spells.first { it.name == "Frost Lance" }.isOnListOf(CharacterClass.WIZARD))

        val ashFeatures = c.featuresFor(CharacterClass.BARBARIAN, "Ash", upToLevel = 3)
        assertTrue(ashFeatures.any { it.name == "Ash Rage" }, ashFeatures.map { it.name }.toString())
        assertTrue(c.featuresFor(CharacterClass.FIGHTER, "", upToLevel = 5).any { it.name == "Battle Cry" })

        assertEquals("Grave Touched", c.backgrounds.first { it.name == "Gravedigger" }.feat)
        assertEquals("Origin", c.featNamed("Grave Touched")?.category)
        assertEquals(1, c.species.first { it.name == "Emberkin" }.traits.size)
    }
}
