# Party Sheet

An Android app for D&D players to manage their characters, built on the
**2024 Player's Handbook** rules. Kotlin + Jetpack Compose, everything stored
on the phone (no account, no internet).

## What's in version 0.3

- **Characters**: create, edit and delete. Name, class (all 12 from the 2024 PHB),
  subclass, level 1–20, species, background, ability scores, AC, speed and skill
  proficiencies/expertise.
- **HP tracker**: current / max / temporary HP, damage and heal buttons, quick +1/+5/+10 amounts.
  - Temp HP absorbs damage first and doesn't stack (keeps the higher value).
  - Dropping to 0 HP starts death saves. Damage at 0 HP adds a failure (2 on a crit),
    and massive damage kills outright.
  - Concentration check prompt with the 2024 DC (10 or half the damage, max 30).
  - Hit Point Dice (enter your roll or let the app roll), short rest, long rest.
  - Exhaustion 0–6 with the 2024 penalties (−2 per level to D20 Tests, −5 ft speed).
- **Stats**: each ability with its saving throw and its skills underneath, initiative,
  passive Perception, proficiency bonus, spell save DC and spell attack bonus, notes.
- **Items**: weapons, armor, shields and magic items (all SRD 5.2 weapons, armor and
  magic items built in), coins, equip and attune (max 3).
  - AC worked out from armor, shield, magic items, Barbarian/Monk Unarmored Defense
    and the Defense fighting style, with warnings for untrained armor. Or type it in.
  - Attacks for every equipped weapon plus Unarmed Strike: to-hit from STR, DEX
    (ranged) or the better of the two (Finesse), proficiency from class training,
    magic bonus, Archery, Dueling, Great Weapon Fighting, Monk Martial Arts,
    Rogue Sneak Attack and Barbarian Rage damage.
  - The DM can send items as a file; players open it with Party Sheet and add the
    items to a character.
- **Dice**: optional rolls for attacks (advantage, crits), spell damage and healing
  (with upcasting and cantrip scaling read from the spell text), and a free dice tray.
- **Spells**: spell slots for full casters, half casters (Paladin and Ranger cast
  from level 1 in 2024) and Warlock Pact Magic. Browse the spell list (search,
  filter by class and level) or add spells by hand, mark them prepared, cast them
  (pick an upcast level or cast as a ritual), and track concentration.
- **Features**: class and subclass features up to your level (or all 20), species
  traits, background details and feats.
- **Rules content**: the free SRD 5.2 is built in (339 spells, all 12 classes with
  one subclass each, 9 species, 4 backgrounds, 17 feats). Import more as content
  packs, including one made from your own Player's Handbook with
  `tools/import_rulebook.py`. See [docs/content-packs.md](docs/content-packs.md).
- **DM tool** (outside the app): `dm-tool/index.html` is a web page for the DM to
  make magic items, spells, feats, subclasses, species, origins and classes and
  export them as a pack file for the players. See [dm-tool/README.md](dm-tool/README.md).

Max HP uses the fixed value per level (max die at level 1, then die/2 + 1, plus CON).
Tick "custom max HP" on the edit screen for rolled HP or the Tough feat.

## Project layout

- `core/`: the rules engine in plain Kotlin (no Android), with unit tests.
- `app/`: the Android app (Compose UI, JSON storage in the app's private files).
- `dm-tool/`: the DM's content editor, one offline HTML page.

## Building

Open the folder in Android Studio (Narwhal or newer) and press Run, or:

```
./gradlew :core:test          # rules tests
./gradlew :app:assembleDebug  # APK in app/build/outputs/apk/debug/
```

Requires JDK 17+ and the Android SDK (compileSdk 36).

## Not in this version yet

Multiclassing, Eldritch Knight / Arcane Trickster slots, Warlock Mystic Arcanum,
inventory, attacks, tracking uses of class features (Rage, Channel Divinity),
and sharing a sheet with the DM.

## Attribution

This work includes material from the System Reference Document 5.2 ("SRD 5.2")
by Wizards of the Coast LLC, available at https://www.dndbeyond.com/srd. The
SRD 5.2 is licensed under the Creative Commons Attribution 4.0 International
License, available at https://creativecommons.org/licenses/by/4.0/legalcode.
The SRD data was converted from [5e-bits/5e-database](https://github.com/5e-bits/5e-database) (MIT).
