# Party Sheet

An Android app for D&D players to manage their characters, built on the
**2024 Player's Handbook** rules. Kotlin + Jetpack Compose, everything stored
on the phone (no account, no internet).

## What's in version 0.1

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
- **Stats**: modifiers, saving throws, skills, initiative, passive Perception,
  proficiency bonus, spell save DC and spell attack bonus, notes.
- **Spells**: spell slots for full casters, half casters (Paladin and Ranger cast
  from level 1 in 2024) and Warlock Pact Magic. Add spells by hand, mark them
  prepared, cast them (pick an upcast level or cast as a ritual), and track concentration.

Max HP uses the fixed value per level (max die at level 1, then die/2 + 1, plus CON).
Tick "custom max HP" on the edit screen for rolled HP or the Tough feat.

## Project layout

- `core/`: the rules engine in plain Kotlin (no Android), with unit tests.
- `app/`: the Android app (Compose UI, JSON storage in the app's private files).

## Building

Open the folder in Android Studio (Narwhal or newer) and press Run, or:

```
./gradlew :core:test          # rules tests
./gradlew :app:assembleDebug  # APK in app/build/outputs/apk/debug/
```

Requires JDK 17+ and the Android SDK (compileSdk 36).

## Not in this version yet

Multiclassing, Eldritch Knight / Arcane Trickster slots, Warlock Mystic Arcanum,
a built-in spell list (the 2024 SRD 5.2 is CC BY 4.0, so it can be bundled later),
inventory, attacks, class features, and sharing a sheet with the DM.
