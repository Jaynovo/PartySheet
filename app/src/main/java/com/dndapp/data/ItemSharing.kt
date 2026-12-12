package com.dndapp.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.dndapp.core.Compendium
import com.dndapp.core.ContentPack
import com.dndapp.core.Item
import java.io.File

/**
 * Sends items to other players as a content pack file (for example from the
 * DM's phone through a chat app). The other player opens the file with Party
 * Sheet, or imports it from the Items tab.
 */
object ItemSharing {
    fun share(context: Context, items: List<Item>, title: String) {
        if (items.isEmpty()) return
        val pack = ContentPack(
            id = "items-${slug(title)}",
            name = title,
            items = items.map { it.copy(equipped = false, attuned = false, proficient = null) },
        )
        send(context, pack, slug(title), title)
    }

    /**
     * Sends a whole pack (e.g. the player's custom content). It gets its own id
     * so it doesn't replace the receiver's own custom content when imported.
     */
    fun sharePack(context: Context, pack: ContentPack, title: String) {
        val stamp = System.currentTimeMillis().toString(36)
        send(context, pack.copy(id = "shared-${slug(title)}-$stamp", name = "$title (shared)"), slug(title), title)
    }

    private fun slug(title: String) = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifEmpty { "items" }

    private fun send(context: Context, pack: ContentPack, slug: String, title: String) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "$slug.json")
        file.writeText(Compendium.encodePack(pack))
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Send $title"))
    }
}
