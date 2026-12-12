package com.dndapp.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The on-disk format. Bump [version] when the shape changes in a breaking way. */
@Serializable
data class SaveFile(
    val version: Int = CURRENT_VERSION,
    val characters: List<Character> = emptyList(),
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

object CharacterCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(characters: List<Character>): String =
        json.encodeToString(SaveFile.serializer(), SaveFile(characters = characters))

    fun decode(text: String): List<Character> =
        if (text.isBlank()) emptyList()
        else json.decodeFromString(SaveFile.serializer(), text).characters.map { it.normalized() }

    /** One character as JSON, for sharing a sheet with the DM or another device. */
    fun encodeOne(character: Character): String = json.encodeToString(Character.serializer(), character)

    fun decodeOne(text: String): Character = json.decodeFromString(Character.serializer(), text).normalized()
}
