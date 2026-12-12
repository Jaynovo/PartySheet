package com.dndapp.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

/**
 * A backup file: characters, plus (for a full backup) the content packs the
 * player imported and their own custom content, so a new phone gets the same
 * spells, classes and species back.
 */
@Serializable
data class Backup(
    val format: String = FORMAT,
    val version: Int = CURRENT_VERSION,
    /** When the backup was made, as epoch milliseconds. */
    val createdAt: Long = 0,
    val characters: List<Character> = emptyList(),
    /** Imported and custom packs. Never the bundled SRD pack, which every install has. */
    val packs: List<ContentPack> = emptyList(),
) {
    companion object {
        const val FORMAT = "party-sheet-backup"
        const val CURRENT_VERSION = 1
    }
}

/** What to do with a character from a backup when one with the same id is already on the phone. */
enum class ConflictChoice(val label: String) {
    KEEP_BOTH("Keep both"),
    REPLACE("Replace"),
    SKIP("Skip"),
}

/** One character in a backup, and the character on this phone it clashes with, if any. */
data class IncomingCharacter(val character: Character, val existing: Character?) {
    val isConflict get() = existing != null
}

/** The result of restoring characters: the new list, and counts for the message shown to the player. */
data class RestoreResult(
    val characters: List<Character>,
    val added: Int,
    val replaced: Int,
    val skipped: Int,
    val unchanged: Int,
)

object BackupCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(backup: Backup): String = json.encodeToString(Backup.serializer(), backup)

    /**
     * Reads a backup. Also accepts the app's own save file (`characters.json`)
     * and a single exported character, so any of those can be restored.
     */
    fun decode(text: String): Backup {
        val root = json.parseToJsonElement(text).jsonObject
        val format = root["format"]?.jsonPrimitive?.content
        return when {
            format == Backup.FORMAT -> {
                val backup = json.decodeFromJsonElement(Backup.serializer(), root)
                require(backup.version <= Backup.CURRENT_VERSION) {
                    "This backup was made by a newer version of Party Sheet. Update the app, then try again."
                }
                backup.copy(characters = backup.characters.map { it.normalized() })
            }
            "characters" in root -> Backup(characters = CharacterCodec.decode(text))
            "name" in root && format == null -> Backup(characters = listOf(CharacterCodec.decodeOne(text)))
            else -> throw IllegalArgumentException("That file isn't a Party Sheet backup.")
        }
    }

    /** True when [text] looks like a backup, rather than a content pack. Cheap enough to call on any opened file. */
    fun isBackup(text: String): Boolean = runCatching {
        json.parseToJsonElement(text).jsonObject["format"]?.jsonPrimitive?.content == Backup.FORMAT
    }.getOrDefault(false)

    /** Pairs each character in [backup] with the one on this phone that has the same id. */
    fun plan(existing: List<Character>, backup: Backup): List<IncomingCharacter> {
        val byId = existing.associateBy { it.id }
        return backup.characters.map { IncomingCharacter(it, byId[it.id]) }
    }

    /**
     * Merges the backup's characters into [existing]. Characters that aren't on
     * the phone are added. A character identical to the one on the phone is left
     * alone. Other clashes follow [choice]: replace the phone's copy, skip, or
     * keep both (the backup's copy gets a new id and "(restored)" after its name).
     */
    fun restore(existing: List<Character>, backup: Backup, choice: ConflictChoice): RestoreResult {
        val result = existing.toMutableList()
        var added = 0
        var replaced = 0
        var skipped = 0
        var unchanged = 0
        for (incoming in plan(existing, backup)) {
            val old = incoming.existing
            val c = incoming.character
            when {
                old == null -> { result += c; added++ }
                old == c -> unchanged++
                choice == ConflictChoice.REPLACE -> {
                    result[result.indexOfFirst { it.id == c.id }] = c
                    replaced++
                }
                choice == ConflictChoice.SKIP -> skipped++
                else -> {
                    result += c.copy(id = UUID.randomUUID().toString(), name = "${c.name} (restored)")
                    added++
                }
            }
        }
        return RestoreResult(result, added, replaced, skipped, unchanged)
    }

    /**
     * Which of the backup's packs to write to this phone. Packs the phone doesn't
     * have are added. A pack the phone already has is kept as it is, except the
     * player's own custom content: if the backup's copy differs, it comes back as
     * a separate "(restored)" pack so neither version is lost.
     */
    fun packsToRestore(
        existing: List<ContentPack>,
        backup: Backup,
        bundledId: String,
        customId: String,
        stamp: String,
    ): List<ContentPack> {
        val byId = existing.associateBy { it.id }
        return backup.packs.mapNotNull { pack ->
            val mine = byId[pack.id]
            when {
                pack.id == bundledId -> null
                mine == null -> pack
                pack.id == customId && mine != pack ->
                    pack.copy(id = "$customId-restored-$stamp", name = "${pack.name} (restored)")
                else -> null
            }
        }
    }

    /** A short, player-facing summary of a restore, e.g. "Restored 2 characters, replaced 1." */
    fun describe(result: RestoreResult, packsAdded: Int): String {
        val parts = mutableListOf<String>()
        if (result.added > 0) parts += "added ${plural(result.added, "character")}"
        if (result.replaced > 0) parts += "replaced ${plural(result.replaced, "character")}"
        if (result.skipped > 0) parts += "skipped ${result.skipped}"
        if (result.unchanged > 0) parts += "${result.unchanged} already up to date"
        if (packsAdded > 0) parts += "added ${plural(packsAdded, "content pack")}"
        if (parts.isEmpty()) return "Nothing to restore."
        return parts.joinToString(", ").replaceFirstChar { it.uppercase() } + "."
    }

    private fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
}
