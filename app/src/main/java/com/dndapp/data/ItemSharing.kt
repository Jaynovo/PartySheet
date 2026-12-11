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
        val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifEmpty { "items" }
        val pack = ContentPack(
            id = "items-$slug",
            name = title,
            items = items.map { it.copy(equipped = false, attuned = false, proficient = null) },
        )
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
