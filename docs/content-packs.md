# Content packs

Party Sheet gets its spells, class features, subclasses, species, backgrounds
and feats from **content packs**: JSON files in the format below.

- The app ships with one pack, `core/src/main/resources/packs/srd-5.2.json`:
  the free System Reference Document 5.2 (see Attribution below).
- Each player can import more packs on their phone: gear icon on the character
  list > **Import pack**. Imported packs are stored in the app's private files
  and never leave the phone.
- When two packs have an entry with the same name, the one imported last wins.
  Class features match on class + subclass + level + name.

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
mangle an entry. If it does:

- `--dump-lines lines.txt` shows the text it read, page by page, with bold
  lead-ins in `[brackets]`.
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
    { "className": "Barbarian", "name": "Path of the Zealot", "summary": "Rage in Ecstatic Union with a God", "description": "..." }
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
  ]
}
```

Rules:

- `format` must be `party-sheet-pack`; `id` is 1–64 letters, digits, `.`, `-` or `_`,
  and can't be `srd-5.2`. Importing a pack with the same `id` again replaces it.
- Every list is optional. Unknown fields are ignored.
- `level` is 0 for cantrips. `classes` and `className` use the 12 class names.
- `subclass: null` means every member of the class gets the feature.
  The character's typed subclass matches loosely ("Zealot" finds "Path of the Zealot").
- `concentration` is separate from `duration` ("up to 1 minute"), and casting
  time doesn't include "or Ritual" (use `ritual: true`).
- Descriptions are plain text; `**bold**` markers are shown as plain text.

## Rebuilding the SRD pack

`tools/build_srd_pack.py` converts the 2024 data from
[5e-bits/5e-database](https://github.com/5e-bits/5e-database) (`src/2024/en/`)
into `srd-5.2.json`.

## Attribution

This work includes material from the System Reference Document 5.2 ("SRD 5.2")
by Wizards of the Coast LLC, available at https://www.dndbeyond.com/srd. The
SRD 5.2 is licensed under the Creative Commons Attribution 4.0 International
License, available at https://creativecommons.org/licenses/by/4.0/legalcode.
