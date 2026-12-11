package com.dndapp.data

import android.content.Context
import com.dndapp.core.Character
import com.dndapp.core.CharacterCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Stores every character in one JSON file in the app's private storage. */
class CharacterRepository(context: Context) {
    private val file = File(context.filesDir, "characters.json")

    suspend fun load(): List<Character> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        try {
            CharacterCodec.decode(file.readText())
        } catch (e: Exception) {
            // Keep the unreadable file so nothing is lost, and start fresh.
            file.copyTo(File(file.parentFile, "characters.broken.json"), overwrite = true)
            emptyList()
        }
    }

    suspend fun save(characters: List<Character>) = withContext(Dispatchers.IO) {
        val tmp = File(file.parentFile, "characters.json.tmp")
        tmp.writeText(CharacterCodec.encode(characters))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }
}
