# Content packs

Party Sheet gets its spells, custom classes, class features, subclasses,
species, backgrounds, feats and items from **content packs**: JSON files in
the format below.

- The app ships with one pack, `core/src/main/resources/packs/srd-5.2.json`:
  the free System Reference Document 5.2 (see Attribution below).
- Each player can import more packs on their phone: gear icon on the character
  list (**Settings**) > **Import pack**.
- Players can also make their own classes, subclasses, species and backgrounds
  in the app (**Settings > Custom content**). They're stored as a pack with the
  id `my-custom-content` and can be sent to others with the share button. Imported packs are stored in the app's private files
  and never leave the phone.
- When two packs have an entry with the same name, the one imported last wins.
  Spells the book names after a wizard count as the SRD spell they match
  ("Melf's Acid Arrow" replaces "Acid Arrow"), so they don't show up twice.
  Class features match on class + subclass + level + name.

## Sending items to your players (DM)

Magic items, loot or a homebrew weapon go in a pack with just an `items` list
(see [the example](examples/loot.json)). Three ways to make one:

- **DM tool (recommended):** open [`dm-tool/index.html`](../dm-tool/index.html)
  in a desktop browser. It makes items, spells, feats, subclasses, species,
  origins and new classes with forms, checks them, and exports the pack file.
  See [dm-tool/README.md](../dm-tool/README.md).
- **In the app:** add the item to any character (a "DM" character works fine),
  tap it, then **Send as file**. Android's share sheet sends a `.json` file
  through any chat or email app.
- **By hand:** copy `docs/examples/loot.json`, change it, send the file.

Players open the file from the chat or their Files app and pick Party Sheet
(or use **Import** on a character's Items tab). The app then offers to give
the items to one of their characters. The items also stay in **Add item**,
listed first, so a player can add them later.

## Making a pack from your own Player's Handbook

`tools/import_rulebook.py` reads your PDF on your own computer and writes the
content the SRD leaves out (the other 36 subclasses, about 50 more spells, the
remaining backgrounds and feats, Aasimar and so on) into a pack file:

```
pip install pymupdf
python3 tools/import_rulebook.py "path/to/Players Handbook.pdf" -o my-phb.pack.json
```

It prints what it found per class. Copy `my-phb.pack.json` to your phone (or
your players' phones) and import it. It contains text from your book, so keep
it out of the repository: `*.pack.json` is git-ignored.

PDF layouts vary, so the importer works from text patterns and can miss or
mangle an entry. It copes with scanned (OCR) PDFs, including letter-spaced
headings like "L EVEL 3: C I RCLE FORMS", but OCR typos stay as they are. If it does:

- `--dump-lines lines.txt` shows the text it read, page by page, with bold
  lead-ins in `[brackets]`.
- `--debug` lists, for each subclass or class feature list it couldn't find,
  the lines that mention it. Paste that output when reporting a problem.
- `--pages 50-120` limits it to part of the book (e.g. skip the index).
- You can edit the JSON by hand. Anything you fix there wins over the SRD.

## Format

```json
{
  "format": "party-sheet-pack",
  "version": 1,
  "id": "my-homebrew",
  "name": "Our homebrew",
  "attribution": "",
  "classes": [
    {
      "name": "Blood Hunter",
      "hitDie": 10,
      "casterType": "none",
      "spellcastingAbility": null,
      "savingThrows": ["Strength", "Intelligence"],
      "primaryAbility": ["Strength", "Dexterity"],
      "primaryAbilityAll": false,
      "skillChoices": 3,
      "skillOptions": ["Acrobatics", "Arcana", "Athletics", "Insight", "Investigation", "Survival"],
      "weaponTraining": ["Simple weapons", "Martial weapons"],
      "armorTraining": ["Light armor", "Medium armor", "Shields"],
      "multiclassTraining": ["Martial weapons", "Light armor", "Shields"],
      "multiclassSkillChoices": 0,
      "subclassLevel": 3,
      "featLevels": [4, 8, 12, 16, 19],
      "cantripsKnown": [],
      "preparedSpells": [],
      "description": "..."
    }
  ],
  "spells": [
    {
      "name": "Frost Lance",
      "level": 2,
      "school": "Evocation",
      "castingTime": "Action",
      "range": "60 feet",
      "components": "V, S, M (a shard of ice)",
      "duration": "Instantaneous",
      "concentration": false,
      "ritual": false,
      "classes": ["Sorcerer", "Wizard"],
      "description": "A lance of ice ...",
      "higherLevels": "The damage increases by 1d8 for each spell slot level above 2."
    }
  ],
  "classFeatures": [
    { "className": "Barbarian", "subclass": null, "level": 1, "name": "Rage", "description": "..." },
    { "className": "Barbarian", "subclass": "Path of the Zealot", "level": 3, "name": "Divine Fury", "description": "..." }
  ],
  "subclasses": [
    { "className": "Barbarian", "name": "Path of the Zealot", "summary": "Rage in Ecstatic Union with a God", "description": "..." },
    { "className": "Blood Hunter", "name": "Order of the Mutant", "casterType": "third", "spellcastingAbility": "Wisdom" }
  ],
  "species": [
    {
      "name": "Aasimar", "size": "Medium or Small", "speed": 30,
      "traits": [{ "name": "Healing Hands", "description": "..." }],
      "options": []
    }
  ],
  "backgrounds": [
    {
      "name": "Sage", "abilityScores": ["Constitution", "Intelligence", "Wisdom"],
      "feat": "Magic Initiate (Wizard)", "skills": ["Arcana", "History"],
      "tools": ["Calligrapher's Supplies"], "equipment": "Choose A or B: ...", "description": ""
    }
  ],
  "feats": [
    { "name": "Lucky", "category": "Origin", "prerequisite": "", "repeatable": false, "description": "..." }
  ],
  "items": [
    {
      "name": "Frostbite", "kind": "weapon", "weaponCategory": "martial", "ranged": false,
      "damage": "1d8", "damageType": "Slashing", "versatileDamage": "1d10",
      "properties": ["Versatile"], "mastery": "Sap", "magicBonus": 1, "extraDamage": "1d6 Cold",
      "rarity": "Rare", "requiresAttunement": true, "description": "..."
    },
    {
      "name": "Mithral Shirt", "kind": "armor", "armorCategory": "medium", "baseAc": 13,
      "stealthDisadvantage": false, "rarity": "Uncommon", "description": "..."
    },
    { "name": "Shield of the Dawn", "kind": "shield", "baseAc": 2, "magicBonus": 1 },
    {
      "name": "Ring of Protection", "kind": "gear", "acBonus": 1, "saveBonus": 1,
      "rarity": "Rare", "requiresAttunement": true, "description": "..."
    }
  ]
}
```

Rules:

- `format` must be `party-sheet-pack`; `id` is 1–64 letters, digits, `.`, `-` or `_`,
  and can't be `srd-5.2`. Importing a pack with the same `id` again replaces it.
- Every list is optional. Unknown fields are ignored.
- `level` is 0 for cantrips. `classes` and `className` use the 12 class names
  or the name of a custom class (from this or another pack).
- `subclass: null` means every member of the class gets the feature.
  The character's typed subclass matches loosely ("Zealot" finds "Path of the Zealot").
- `concentration` is separate from `duration` ("up to 1 minute"), and casting
  time doesn't include "or Ritual" (use `ritual: true`).
- Descriptions are plain text; `**bold**` markers are shown as plain text.

Classes:

- The twelve 2024 classes are built in; list only new classes. A pack class
  with the same name as a built-in one replaces it.
- `hitDie` is 6, 8, 10 or 12. `casterType` is `none`, `full` (Wizard),
  `half` (Paladin), `third` (Eldritch Knight) or `pact` (Warlock).
- Ability names can be full (`"Intelligence"`) or short (`"INT"`).
- `savingThrows` only apply to the class a character starts with (2024
  multiclassing). `multiclassTraining` and `multiclassSkillChoices` are what
  a character gets when taking the class later.
- `primaryAbility` is what needs 13 to multiclass: with `primaryAbilityAll`
  false any one is enough (Fighter: Strength or Dexterity), with true all of
  them are needed (Monk: Dexterity and Wisdom).
- Training names: `Simple weapons`, `Martial weapons`, `Light armor`,
  `Medium armor`, `Heavy armor`, `Shields`.
- `featLevels` are class levels with an Ability Score Improvement (19 is the
  Epic Boon). `cantripsKnown` and `preparedSpells` are optional lists of 20
  numbers (class levels 1 to 20) used by the level up screen.
- Class features go in `classFeatures` with `"subclass": null`.
- A subclass with `casterType` (`"third"`) and `spellcastingAbility` adds
  spellcasting to a class that has none.

Items:

- `kind` is `weapon`, `armor`, `shield` or `gear` (anything else: rings,
  wondrous items, potions). Unknown kinds become `gear`.
- Weapons: `weaponCategory` is `simple` or `martial`; `ranged: true` for bows,
  crossbows, slings and the like. `damage` and `versatileDamage` are dice like
  `1d8`. `properties` uses the 2024 names: Finesse, Light, Heavy, Thrown,
  Two-Handed, Versatile, Reach, Ammunition, Loading. `extraDamage` (e.g.
  `"2d6 Fire"`) is rolled with every hit.
- `magicBonus` is the +1/+2/+3: to attack and damage rolls for weapons, to AC
  for armor and shields.
- Armor: `armorCategory` is `light`, `medium` or `heavy`, `baseAc` its AC
  (Dex is added for light, up to +2 for medium). Shields: `baseAc` is the
  shield's bonus, normally 2.
- `acBonus` and `saveBonus` work on any item, while it's equipped (and attuned,
  if `requiresAttunement`).
- A weapon or armor with no `damage` / `baseAc` (like the SRD's "Weapon +1")
  asks the player which weapon or armor it is when they add it.

## Rebuilding the SRD pack

`tools/build_srd_pack.py` converts the 2024 data from
[5e-bits/5e-database](https://github.com/5e-bits/5e-database) (`src/2024/en/`)
into `srd-5.2.json`, including the 2024 weapon and armor tables and the SRD
magic items.

## Attribution

This work includes material from the System Reference Document 5.2 ("SRD 5.2")
by Wizards of the Coast LLC, available at https://www.dndbeyond.com/srd. The
SRD 5.2 is licensed under the Creative Commons Attribution 4.0 International
License, available at https://creativecommons.org/licenses/by/4.0/legalcode.
