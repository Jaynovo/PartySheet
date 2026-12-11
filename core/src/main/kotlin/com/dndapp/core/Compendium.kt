package com.dndapp.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/*
 * Rules content (spells, class features, species, backgrounds, feats) comes in
 * "content packs": JSON files in the format below. The app bundles the free
 * SRD 5.2 pack and lets each player import more packs (for example one made
 * from their own Player's Handbook with tools/import_rulebook.py).
 * The format is documented in docs/content-packs.md.
 */

const val PACK_FORMAT = "party-sheet-pack"

@Serializable
data class ContentPack(
    val format: String = PACK_FORMAT,
    val version: Int = 1,
    /** Unique id, used as the file name when imported. Letters, digits, '.', '-' and '_'. */
    val id: String,
    val name: String,
    val attribution: String = "",
    val spells: List<SpellEntry> = emptyList(),
    val classFeatures: List<ClassFeatureEntry> = emptyList(),
    val subclasses: List<SubclassEntry> = emptyList(),
    val species: List<SpeciesEntry> = emptyList(),
    val backgrounds: List<BackgroundEntry> = emptyList(),
    val feats: List<FeatEntry> = emptyList(),
    /** Weapons, armor and magic items. A DM can send a pack with only items in it. */
    val items: List<Item> = emptyList(),
) {
    val entryCount: Int
        get() = spells.size + classFeatures.size + subclasses.size + species.size + backgrounds.size + feats.size + items.size

    fun summary(): String = listOf(
        spells.size to "spells", classFeatures.size to "features", subclasses.size to "subclasses",
        species.size to "species", backgrounds.size to "backgrounds", feats.size to "feats",
        items.size to "items",
    ).filter { it.first > 0 }.joinToString(", ") { "${it.first} ${it.second}" }.ifEmpty { "empty" }

    /** Problems that would make the pack misbehave in the app. Empty means it's fine. */
    fun problems(): List<String> = buildList {
        if (format != PACK_FORMAT) add("\"format\" must be \"$PACK_FORMAT\"")
        if (version > 1) add("made for a newer version of the app (pack version $version)")
        if (!id.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}"))) add("\"id\" must be 1–64 letters, digits, '.', '-' or '_', starting with a letter or digit")
        if (name.isBlank()) add("\"name\" is empty")
        spells.filter { it.name.isBlank() || it.level !in 0..9 }.take(3)
            .forEach { add("spell \"${it.name}\" needs a name and a level from 0 to 9") }
        classFeatures.filter { it.name.isBlank() || it.level !in 1..20 || classFromName(it.className) == null }.take(3)
            .forEach { add("feature \"${it.name}\" needs a name, a level from 1 to 20 and one of the 12 class names") }
        items.filter { it.name.isBlank() }.take(1).forEach { _ -> add("every item needs a \"name\"") }
        items.filter { it.damage.isNotBlank() && DiceExpression.parse(it.damage) == null }.take(3)
            .forEach { add("item \"${it.name}\": \"damage\" should look like \"1d8\"") }
    }
}

@Serializable
data class SpellEntry(
    val name: String,
    val level: Int,
    val school: String = "",
    val castingTime: String = "",
    val range: String = "",
    val components: String = "",
    val duration: String = "",
    val concentration: Boolean = false,
    val ritual: Boolean = false,
    /** Class names whose spell list includes this spell, e.g. ["Sorcerer", "Wizard"]. */
    val classes: List<String> = emptyList(),
    val description: String = "",
    val higherLevels: String = "",
) {
    /** A copy for a character's spell list. */
    fun toSpell(prepared: Boolean = true): Spell = Spell(
        name = name,
        level = level,
        school = school,
        castingTime = castingTime,
        range = range,
        components = components,
        duration = duration,
        concentration = concentration,
        ritual = ritual,
        prepared = prepared || level == 0,
        description = description,
        higherLevels = higherLevels,
    )

    fun isOnListOf(cls: CharacterClass): Boolean = classes.any { it.equals(cls.displayName, ignoreCase = true) }
}

@Serializable
data class ClassFeatureEntry(
    val className: String,
    /** Null for features every member of the class gets. */
    val subclass: String? = null,
    val level: Int,
    val name: String,
    val description: String = "",
)

@Serializable
data class SubclassEntry(
    val className: String,
    val name: String,
    val summary: String = "",
    val description: String = "",
)

@Serializable
data class Trait(val name: String, val description: String = "")

@Serializable
data class SpeciesEntry(
    val name: String,
    val size: String = "",
    val speed: Int = 30,
    val traits: List<Trait> = emptyList(),
    /** Traits you get only from a choice (lineage, ancestry, legacy). */
    val options: List<Trait> = emptyList(),
)

@Serializable
data class BackgroundEntry(
    val name: String,
    val abilityScores: List<String> = emptyList(),
    val feat: String = "",
    val skills: List<String> = emptyList(),
    val tools: List<String> = emptyList(),
    val equipment: String = "",
    val description: String = "",
)

@Serializable
data class FeatEntry(
    val name: String,
    /** Origin, General, Fighting Style or Epic Boon. */
    val category: String = "",
    val prerequisite: String = "",
    val repeatable: Boolean = false,
    val description: String = "",
)

fun classFromName(name: String): CharacterClass? =
    CharacterClass.entries.firstOrNull { it.displayName.equals(name.trim(), ignoreCase = true) }

/** Loosely matches a typed subclass ("Berserker") with a pack's name ("Path of the Berserker"). */
fun subclassMatches(typed: String, packName: String): Boolean {
    fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9 ]"), "").trim()
    val a = norm(typed)
    val b = norm(packName)
    if (a.isEmpty() || b.isEmpty()) return false
    return a == b || b.contains(a) || a.contains(b)
}

/**
 * All loaded packs, merged. When two packs have an entry with the same name
 * (for features: same class, subclass, level and name), the pack later in the
 * list wins, so imported packs can correct the bundled one.
 */
class Compendium(val packs: List<ContentPack>) {
    val spells: List<SpellEntry> = merge(packs.flatMap { it.spells }) { it.name.key() }
        .sortedWith(compareBy({ it.level }, { it.name.lowercase() }))
    val classFeatures: List<ClassFeatureEntry> =
        merge(packs.flatMap { it.classFeatures }) { "${it.className.key()}|${it.subclass?.key()}|${it.level}|${it.name.key()}" }
    val subclasses: List<SubclassEntry> = merge(packs.flatMap { it.subclasses }) { "${it.className.key()}|${it.name.key()}" }
    val species: List<SpeciesEntry> = merge(packs.flatMap { it.species }) { it.name.key() }.sortedBy { it.name }
    val backgrounds: List<BackgroundEntry> = merge(packs.flatMap { it.backgrounds }) { it.name.key() }.sortedBy { it.name }
    val feats: List<FeatEntry> = merge(packs.flatMap { it.feats }) { it.name.key() }.sortedBy { it.name }
    val items: List<Item> = merge(packs.flatMap { it.items }) { it.name.key() }.sortedBy { it.name.lowercase() }

    /** Which pack each item came from (the last one, if several have it). */
    private val itemPack: Map<String, ContentPack> =
        packs.flatMap { p -> p.items.map { it.name.key() to p } }.toMap()

    fun packOf(item: Item): ContentPack? = itemPack[item.name.key()]

    /** Items matching [query] (name, then description) and [kind]. */
    fun searchItems(query: String = "", kind: ItemKind? = null, magicOnly: Boolean = false): List<Item> {
        val q = query.trim().lowercase()
        val filtered = items.filter { (kind == null || it.kind == kind) && (!magicOnly || it.rarity.isNotBlank()) }
        if (q.isEmpty()) return filtered
        val byName = filtered.filter { it.name.lowercase().contains(q) }
        return byName.ifEmpty { filtered.filter { it.description.lowercase().contains(q) } }
    }

    /** Mundane weapons or armor a magic item can be based on ("Weapon +1" → Longsword). */
    fun baseItemsFor(kind: ItemKind): List<Item> =
        items.filter { it.kind == kind && it.rarity.isBlank() && !it.needsBaseItem }

    /**
     * Spells matching all the filters. [query] matches the name (or, failing
     * that, the description); [cls] limits to that class's spell list.
     */
    fun searchSpells(query: String = "", cls: CharacterClass? = null, level: Int? = null): List<SpellEntry> {
        val q = query.trim().lowercase()
        val filtered = spells.filter { s ->
            (cls == null || s.isOnListOf(cls)) && (level == null || s.level == level)
        }
        if (q.isEmpty()) return filtered
        val byName = filtered.filter { it.name.lowercase().contains(q) }
        return byName.ifEmpty { filtered.filter { it.description.lowercase().contains(q) } }
    }

    fun spell(name: String): SpellEntry? = spells.firstOrNull { it.name.key() == name.key() }

    fun subclassesOf(cls: CharacterClass): List<SubclassEntry> =
        subclasses.filter { classFromName(it.className) == cls }.sortedBy { it.name }

    /** The pack's subclass that the character's typed subclass refers to, if any. */
    fun subclassFor(cls: CharacterClass, typed: String): SubclassEntry? =
        subclassesOf(cls).firstOrNull { it.name.equals(typed.trim(), ignoreCase = true) }
            ?: subclassesOf(cls).firstOrNull { subclassMatches(typed, it.name) }

    /**
     * Class and subclass features up to [upToLevel] (all 20 levels by default),
     * in level order. Subclass features are those whose subclass matches [subclass].
     */
    fun featuresFor(cls: CharacterClass, subclass: String = "", upToLevel: Int = 20): List<ClassFeatureEntry> {
        val sub = subclassFor(cls, subclass)?.name ?: subclass
        return classFeatures
            .filter { classFromName(it.className) == cls && it.level <= upToLevel }
            .filter { it.subclass == null || (sub.isNotBlank() && subclassMatches(sub, it.subclass)) }
            .sortedWith(compareBy({ it.level }, { it.subclass != null }))
    }

    fun speciesNamed(name: String): SpeciesEntry? = species.firstOrNull { it.name.key() == name.key() }
    fun backgroundNamed(name: String): BackgroundEntry? = backgrounds.firstOrNull { it.name.key() == name.key() }
    fun featNamed(name: String): FeatEntry? = feats.firstOrNull { it.name.key() == name.key() }

    companion object {
        const val BUNDLED_RESOURCE = "/packs/srd-5.2.json"

        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            encodeDefaults = true
            prettyPrint = true
        }

        fun parsePack(text: String): ContentPack = json.decodeFromString(ContentPack.serializer(), text)

        fun encodePack(pack: ContentPack): String = json.encodeToString(ContentPack.serializer(), pack)

        /** The SRD 5.2 pack shipped inside the app. */
        fun bundledPack(): ContentPack {
            val stream = Compendium::class.java.getResourceAsStream(BUNDLED_RESOURCE)
                ?: error("Missing $BUNDLED_RESOURCE")
            return stream.bufferedReader(Charsets.UTF_8).use { parsePack(it.readText()) }
        }

        private fun String.key() = trim().lowercase()

        private fun <T> merge(items: List<T>, key: (T) -> String): List<T> {
            val map = LinkedHashMap<String, T>()
            items.forEach { map[key(it)] = it }
            return map.values.toList()
        }
    }
}
