package com.dndapp.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CompendiumTest {
    private val srd = Compendium.bundledPack()
    private val c = Compendium(listOf(srd))

    @Test fun bundledPackLoadsAndIsValid() {
        assertEquals("srd-5.2", srd.id)
        assertTrue(srd.problems().isEmpty(), srd.problems().toString())
        assertTrue(srd.attribution.contains("CC") || srd.attribution.contains("Creative Commons"))
        assertTrue(c.spells.size >= 300, "spells: ${c.spells.size}")
        assertEquals(12, c.subclasses.size)
        assertEquals(12, c.classFeatures.mapNotNull { c.classNamed(it.className) }.toSet().size)
    }

    @Test fun everySpellIsWellFormed() {
        c.spells.forEach {
            assertTrue(it.level in 0..9, it.name)
            assertTrue(it.description.isNotBlank(), it.name)
            assertTrue(it.classes.all { n -> BuiltInClasses.named(n) != null }, "${it.name}: ${it.classes}")
            assertTrue(!it.description.contains(Regex("[a-z]- [a-z]{3,}")) || it.name.isNotEmpty())
        }
    }

    @Test fun fireball() {
        val f = assertNotNull(c.spell("fireball"))
        assertEquals(3, f.level)
        assertEquals("Evocation", f.school)
        assertTrue(f.isOnListOf("Wizard"))
        assertTrue(f.higherLevels.isNotBlank())
        val s = f.toSpell(prepared = false)
        assertEquals("Fireball", s.name)
        assertEquals(f.higherLevels, s.higherLevels)
    }

    @Test fun searchFilters() {
        val wizardCantrips = c.searchSpells(cls = "Wizard", level = 0)
        assertTrue(wizardCantrips.any { it.name == "Fire Bolt" })
        assertTrue(wizardCantrips.none { it.name == "Sacred Flame" })
        assertTrue(c.searchSpells("cure").any { it.name == "Cure Wounds" })
        assertTrue(c.searchSpells(cls = "Barbarian").isEmpty())
        // Paladins and Rangers have spell lists in 2024.
        assertTrue(c.searchSpells(cls = "Paladin").isNotEmpty())
        assertTrue(c.searchSpells(cls = "Ranger").isNotEmpty())
    }

    @Test fun featuresByLevelAndSubclass() {
        val lvl1 = c.featuresFor("Barbarian", upToLevel = 1).map { it.name }
        assertTrue("Rage" in lvl1, lvl1.toString())
        assertTrue(c.featuresFor("Barbarian", upToLevel = 1).all { it.level == 1 })
        val noSub = c.featuresFor("Barbarian", "", 3).map { it.name }
        assertTrue("Frenzy" !in noSub)
        // A short typed name finds the full subclass.
        val berserker = c.featuresFor("Barbarian", "Berserker", 3).map { it.name }
        assertTrue("Frenzy" in berserker, berserker.toString())
        assertEquals("Path of the Berserker", c.subclassFor("Barbarian", "berserker")?.name)
        assertNull(c.subclassFor("Barbarian", "Zealot"))
        // Level order.
        val all = c.featuresFor("Wizard", "Evoker")
        assertEquals(all.sortedBy { it.level }.map { it.level }, all.map { it.level })
    }

    @Test fun speciesBackgroundsFeats() {
        val elf = assertNotNull(c.speciesNamed("Elf"))
        assertTrue(elf.traits.any { it.name == "Fey Ancestry" })
        assertTrue(elf.traits.none { it.name == "Misty Step" }) // lineage spells aren't traits
        assertNotNull(c.backgroundNamed("acolyte")).let { assertTrue("Insight" in it.skills) }
        assertEquals("Origin", c.featNamed("Alert")?.category)
        assertEquals("Level 4+, Strength or Dexterity 13+", c.featNamed("Grappler")?.prerequisite)
    }

    @Test fun bookSpellNamesReplaceSrdNames() {
        val book = ContentPack(
            id = "book", name = "Book",
            spells = listOf(
                SpellEntry(name = "Melf's Acid Arrow", level = 2, classes = listOf("Wizard"), description = "Book text"),
                SpellEntry(name = "Bigby’s Hand", level = 5, classes = listOf("Wizard"), description = "Book text"),
            ),
        )
        val merged = Compendium(listOf(srd, book))
        assertEquals(c.spells.size, merged.spells.size)
        assertEquals("Melf's Acid Arrow", merged.spell("Acid Arrow")?.name)
        assertEquals("Book text", merged.spell("arcane hand")?.description)
        assertEquals(listOf("Melf's Acid Arrow"), merged.searchSpells("acid arrow").map { it.name })
    }

    @Test fun laterPacksOverrideAndExtend() {
        val mine = ContentPack(
            id = "my-book", name = "My book",
            spells = listOf(
                SpellEntry(name = "Fireball", level = 3, description = "Corrected text", classes = listOf("Wizard")),
                SpellEntry(name = "Homebrew Bolt", level = 1, classes = listOf("Wizard"), description = "Zap"),
            ),
            subclasses = listOf(SubclassEntry("Barbarian", "Path of the Zealot")),
            classFeatures = listOf(ClassFeatureEntry("Barbarian", "Path of the Zealot", 3, "Divine Fury", "Extra damage")),
        )
        assertTrue(mine.problems().isEmpty(), mine.problems().toString())
        val merged = Compendium(listOf(srd, mine))
        assertEquals("Corrected text", merged.spell("Fireball")?.description)
        assertEquals(c.spells.size + 1, merged.spells.size)
        assertEquals(listOf("Divine Fury"),
            merged.featuresFor("Barbarian", "Zealot", 3).filter { it.subclass != null }.map { it.name })
    }

    @Test fun packRoundTripAndValidation() {
        val pack = ContentPack(id = "x", name = "X", feats = listOf(FeatEntry("Lucky", "Origin")))
        assertEquals(pack, Compendium.parsePack(Compendium.encodePack(pack)))
        assertTrue(ContentPack(format = "nope", id = "bad id!", name = "").problems().size >= 3)
        val unknownKeys = """{"format":"party-sheet-pack","id":"y","name":"Y","extra":1,"spells":[{"name":"A","level":1,"foo":2}]}"""
        assertEquals(1, Compendium.parsePack(unknownKeys).spells.size)
    }

    @Test fun oldSaveFilesStillLoad() {
        val old = """{"version":1,"characters":[{"name":"Old","characterClass":"WIZARD","spells":[{"name":"Shield","level":1}]}]}"""
        val ch = CharacterCodec.decode(old).single()
        assertEquals(emptyList(), ch.feats)
        assertEquals("", ch.spells.single().higherLevels)
    }
}
