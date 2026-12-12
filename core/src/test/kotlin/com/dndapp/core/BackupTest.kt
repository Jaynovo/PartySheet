package com.dndapp.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class BackupTest {
    private val ayla = newCharacter("Ayla", BuiltInClasses.WIZARD, 3, AbilityScores(int = 16))
    private val brom = newCharacter("Brom", BuiltInClasses.FIGHTER, 5, AbilityScores(str = 16, con = 14))
    private val custom = ContentPack(id = "my-custom-content", name = "My custom content", spells = listOf(SpellEntry(name = "Zap", level = 0)))
    private val loot = ContentPack(id = "items-loot", name = "Loot")

    private fun backupOf(vararg c: Character, packs: List<ContentPack> = emptyList()) =
        Backup(createdAt = 1L, characters = c.toList(), packs = packs)

    @Test fun roundTripKeepsCharactersAndPacks() {
        val backup = backupOf(ayla, brom, packs = listOf(custom, loot))
        val text = BackupCodec.encode(backup)
        assertTrue(BackupCodec.isBackup(text))
        assertEquals(backup, BackupCodec.decode(text))
    }

    @Test fun packsAndSaveFilesAreNotBackups() {
        assertFalse(BackupCodec.isBackup(Compendium.encodePack(loot)))
        assertFalse(BackupCodec.isBackup(CharacterCodec.encode(listOf(ayla))))
        assertFalse(BackupCodec.isBackup("not json"))
    }

    @Test fun readsTheAppSaveFileAndASingleCharacter() {
        assertEquals(listOf(ayla, brom), BackupCodec.decode(CharacterCodec.encode(listOf(ayla, brom))).characters)
        assertEquals(listOf(brom), BackupCodec.decode(CharacterCodec.encodeOne(brom)).characters)
    }

    @Test fun rejectsOtherFilesAndNewerVersions() {
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode(Compendium.encodePack(loot)) }
        val newer = BackupCodec.encode(backupOf(ayla)).replace("\"version\": 1", "\"version\": 99")
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode(newer) }
    }

    @Test fun restoreOnAnEmptyPhoneAddsEverything() {
        val r = BackupCodec.restore(emptyList(), backupOf(ayla, brom), ConflictChoice.KEEP_BOTH)
        assertEquals(listOf(ayla, brom), r.characters)
        assertEquals(2, r.added)
        assertEquals("Added 2 characters.", BackupCodec.describe(r, 0))
    }

    @Test fun identicalCharactersAreLeftAlone() {
        val r = BackupCodec.restore(listOf(ayla), backupOf(ayla), ConflictChoice.KEEP_BOTH)
        assertEquals(listOf(ayla), r.characters)
        assertEquals(1, r.unchanged)
    }

    @Test fun conflictChoices() {
        val older = ayla.copy(currentHp = 1)
        val plan = BackupCodec.plan(listOf(ayla, brom), backupOf(older))
        assertTrue(plan.single().isConflict)

        val replaced = BackupCodec.restore(listOf(ayla, brom), backupOf(older), ConflictChoice.REPLACE)
        assertEquals(listOf(older, brom), replaced.characters)
        assertEquals(1, replaced.replaced)

        val skipped = BackupCodec.restore(listOf(ayla, brom), backupOf(older), ConflictChoice.SKIP)
        assertEquals(listOf(ayla, brom), skipped.characters)
        assertEquals(1, skipped.skipped)

        val both = BackupCodec.restore(listOf(ayla, brom), backupOf(older), ConflictChoice.KEEP_BOTH)
        assertEquals(3, both.characters.size)
        val copy = both.characters.last()
        assertEquals("Ayla (restored)", copy.name)
        assertNotEquals(ayla.id, copy.id)
        assertEquals(1, copy.currentHp)
    }

    @Test fun packRestore() {
        val backup = backupOf(packs = listOf(custom, loot, ContentPack(id = "srd-5.2", name = "SRD")))
        // New phone: everything but the bundled pack comes back as is.
        assertEquals(
            listOf(custom, loot),
            BackupCodec.packsToRestore(emptyList(), backup, "srd-5.2", "my-custom-content", "x"),
        )
        // Phone already has the same packs: nothing to do.
        assertEquals(
            emptyList(),
            BackupCodec.packsToRestore(listOf(custom, loot), backup, "srd-5.2", "my-custom-content", "x"),
        )
        // Phone has different custom content: the backup's comes back separately.
        val mine = custom.copy(spells = emptyList())
        val restored = BackupCodec.packsToRestore(listOf(mine, loot), backup, "srd-5.2", "my-custom-content", "x")
        assertEquals(listOf("my-custom-content-restored-x"), restored.map { it.id })
        assertEquals("My custom content (restored)", restored.single().name)
        assertTrue(restored.single().problems().isEmpty())
    }
}
