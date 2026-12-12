package com.dndapp.data

import android.content.Context
import android.net.Uri
import com.dndapp.core.Compendium
import com.dndapp.core.ContentPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The rules content on this phone: the SRD 5.2 pack bundled with the app, plus
 * any packs the player imported (kept as JSON files in the app's private storage,
 * never shared or uploaded).
 */
class ContentRepository(private val context: Context) {
    private val dir = File(context.filesDir, "packs")

    /** Bundled pack first, so imported packs override it. */
    suspend fun loadAll(): List<ContentPack> = withContext(Dispatchers.IO) {
        val imported = (dir.listFiles { f -> f.extension == "json" } ?: emptyArray())
            .sortedBy { it.lastModified() }
            .mapNotNull { f -> runCatching { Compendium.parsePack(f.readText()) }.getOrNull() }
        listOf(Compendium.bundledPack()) + imported
    }

    /** Reads a pack file the player picked. Returns the pack, or throws with a readable message. */
    suspend fun importPack(uri: Uri): ContentPack = importPackText(readText(uri))

    /** Reads a file the player picked or opened with the app. */
    suspend fun readText(uri: Uri): String = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IllegalArgumentException("Couldn't open that file.")
    }

    /** Checks and saves a pack from its JSON text. Returns the pack, or throws with a readable message. */
    suspend fun importPackText(text: String): ContentPack = withContext(Dispatchers.IO) {
        val pack = try {
            Compendium.parsePack(text)
        } catch (e: Exception) {
            throw IllegalArgumentException("That file isn't a Party Sheet content pack (${e.message?.take(120)}).")
        }
        val problems = pack.problems()
        require(problems.isEmpty()) { "That pack has problems: " + problems.joinToString("; ") }
        require(pack.id != BUNDLED_ID) { "That pack has the same id as the built-in SRD pack." }
        require(pack.id != CUSTOM_ID) { "That pack has the same id as your own custom content. Ask the sender to share it again." }
        dir.mkdirs()
        File(dir, "${pack.id}.json").writeText(text)
        pack
    }

    /** Saves the player's own custom content (made in the app) as a pack. */
    suspend fun saveCustom(pack: ContentPack) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        File(dir, "$CUSTOM_ID.json").writeText(Compendium.encodePack(pack.copy(id = CUSTOM_ID)))
    }

    /** Every pack except the bundled one: what goes into a full backup. */
    suspend fun backupPacks(): List<ContentPack> = loadAll().filter { it.id != BUNDLED_ID }

    /** Writes packs from a backup (already checked by BackupCodec.packsToRestore). Returns how many were written. */
    suspend fun restorePacks(packs: List<ContentPack>): Int = withContext(Dispatchers.IO) {
        dir.mkdirs()
        var written = 0
        for (pack in packs) {
            if (pack.id == BUNDLED_ID || pack.problems().isNotEmpty()) continue
            File(dir, "${pack.id}.json").writeText(Compendium.encodePack(pack))
            written++
        }
        written
    }

    suspend fun remove(id: String) = withContext(Dispatchers.IO) {
        File(dir, "$id.json").delete()
    }

    companion object {
        const val BUNDLED_ID = "srd-5.2"

        /** The pack holding content made in the app's custom content screen. */
        const val CUSTOM_ID = "my-custom-content"
        const val CUSTOM_NAME = "My custom content"
    }
}
