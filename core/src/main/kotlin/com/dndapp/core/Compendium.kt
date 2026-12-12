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
    /** Custom classes. The twelve 2024 classes are built in and don't need to be listed. */
    val classes: List<ClassEntry> = emptyList(),
    val classFeatures: List<ClassFeatureEntry> = emptyList(),
    val subclasses: List<SubclassEntry> = emptyList(),
    val species: List<SpeciesEntry> = emptyList(),
    val backgrounds: List<BackgroundEntry> = emptyList(),
    val feats: List<FeatEntry> = emptyList(),
    /** Weapons, armor and magic items. A DM can send a pack with only items in it. */
    val items: List<Item> = emptyList(),
) {
    val entryCount: Int
        get() = spells.size + classes.size + classFeatures.size + subclasses.size + species.size + backgrounds.size + feats.size + items.size

    fun summary(): String = listOf(
        spells.size to "spells", classes.size to "classes", classFeatures.size to "features", subclasses.size to "subclasses",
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
        classFeatures.filter { it.name.isBlank() || it.level !in 1..20 || it.className.isBlank() }.take(3)
            .forEach { add("feature \"${it.name}\" needs a name, a level from 1 to 20 and a class name") }
        classes.filter { it.name.isBlank() || it.hitDie !in listOf(4, 6, 8, 10, 12, 20) }.take(3)
            .forEach { add("class \"${it.name}\" needs a name and a hit die of 6, 8, 10 or 12") }
        classes.filter { c -> c.cantripsKnown.isNotEmpty() && c.cantripsKnown.size != 20 || c.preparedSpells.isNotEmpty() && c.preparedSpells.size != 20 }
            .take(3).forEach { add("class \"${it.name}\": cantripsKnown and preparedSpells need 20 numbers (levels 1 to 20)") }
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

    fun isOnListOf(className: String): Boolean = classes.any { it.trim().equals(className.trim(), ignoreCase = true) }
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
    /** Set for a subclass that adds spellcasting to a class without it ("third" for Eldritch Knight). */
    val casterType: CasterType? = null,
    /** "Intelligence" or "INT", for a subclass with [casterType]. */
    val spellcastingAbility: String? = null,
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
/**
 * The Player's Handbook names some spells after wizards ("Melf's Acid Arrow")
 * where the SRD uses a plain name ("Acid Arrow"). Both refer to one spell.
 */
val SPELL_ALIASES: Map<String, String> = mapOf(
    "bigby's hand" to "arcane hand",
    "drawmij's instant summons" to "instant summons",
    "evard's black tentacles" to "black tentacles",
    "leomund's secret chest" to "secret chest",
    "leomund's tiny hut" to "tiny hut",
    "melf's acid arrow" to "acid arrow",
    "mordenkainen's faithful hound" to "faithful hound",
    "mordenkainen's magnificent mansion" to "magnificent mansion",
    "mordenkainen's private sanctum" to "private sanctum",
    "mordenkainen's sword" to "arcane sword",
    "nystul's magic aura" to "arcanist's magic aura",
    "otiluke's freezing sphere" to "freezing sphere",
    "otiluke's resilient sphere" to "resilient sphere",
    "otto's irresistible dance" to "irresistible dance",
    "rary's telepathic bond" to "telepathic bond",
    "tasha's hideous laughter" to "hideous laughter",
    "tenser's floating disk" to "floating disk",
)

/** Key that treats a spell's book name and SRD name as the same spell. */
fun spellKey(name: String): String {
    val k = name.trim().lowercase().replace('’', '\'')
    return SPELL_ALIASES[k] ?: k
}

class Compendium(val packs: List<ContentPack>) {
    val spells: List<SpellEntry> = merge(packs.flatMap { it.spells }) { spellKey(it.name) }
        .sortedWith(compareBy({ it.level }, { it.name.lowercase() }))

    /** The twelve built-in classes, then custom classes from packs (a pack can also replace a built-in one). */
    val classes: List<ClassEntry> = merge(BuiltInClasses.all + packs.flatMap { it.classes }) { it.name.key() }

    /** Classes that came from packs rather than the Player's Handbook. */
    val customClasses: List<ClassEntry> get() = classes.filter { c -> BuiltInClasses.named(c.name) == null }

    fun classNamed(name: String): ClassEntry? = classes.firstOrNull { it.name.key() == name.key() }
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
    fun searchSpells(query: String = "", cls: String? = null, level: Int? = null, maxLevel: Int? = null): List<SpellEntry> {
        val q = query.trim().lowercase()
        val filtered = spells.filter { s ->
            (cls == null || s.isOnListOf(cls)) && (level == null || s.level == level) && (maxLevel == null || s.level <= maxLevel)
        }
        if (q.isEmpty()) return filtered
        val byName = filtered.filter { it.name.lowercase().contains(q) }
        return byName.ifEmpty { filtered.filter { it.description.lowercase().contains(q) } }
    }

    fun spell(name: String): SpellEntry? = spells.firstOrNull { spellKey(it.name) == spellKey(name) }

    fun subclassesOf(cls: String): List<SubclassEntry> =
        subclasses.filter { it.className.key() == cls.key() }.sortedBy { it.name }

    /** The pack's subclass that the character's typed subclass refers to, if any. */
    fun subclassFor(cls: String, typed: String): SubclassEntry? = if (typed.isBlank()) null else
        subclassesOf(cls).firstOrNull { it.name.equals(typed.trim(), ignoreCase = true) }
            ?: subclassesOf(cls).firstOrNull { subclassMatches(typed, it.name) }

    /**
     * Class and subclass features up to [upToLevel] (all 20 levels by default),
     * in level order. Subclass features are those whose subclass matches [subclass].
     */
    fun featuresFor(cls: String, subclass: String = "", upToLevel: Int = 20): List<ClassFeatureEntry> {
        val sub = subclassFor(cls, subclass)?.name ?: subclass
        return classFeatures
            .filter { it.className.key() == cls.key() && it.level <= upToLevel }
            .filter { it.subclass == null || (sub.isNotBlank() && subclassMatches(sub, it.subclass)) }
            .sortedWith(compareBy({ it.level }, { it.subclass != null }))
    }

    /** Features gained at exactly [classLevel] in a class (and subclass). */
    fun featuresAt(cls: String, subclass: String, classLevel: Int): List<ClassFeatureEntry> =
        featuresFor(cls, subclass, classLevel).filter { it.level == classLevel }

    /**
     * A class level for a character, from this compendium's class entry, with
     * the subclass's spellcasting if it has any. Null if the class isn't loaded.
     */
    fun classLevelFor(className: String, level: Int, subclass: String, first: Boolean): ClassLevel? {
        val entry = classNamed(className) ?: return null
        val base = entry.toClassLevel(level, subclass, first)
        val sub = subclassFor(className, subclass)
        return if (sub?.casterType != null && base.casterType == CasterType.NONE) {
            base.copy(casterType = sub.casterType, spellcastingAbility = sub.spellcastingAbility?.let(::abilityFromName) ?: Ability.INT)
        } else base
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
