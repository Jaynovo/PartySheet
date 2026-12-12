# Party Sheet DM Tool

A single web page for the DM to make content for Party Sheet on a computer:
magic items, weapons and armor, spells, feats, subclasses (with their
features), extra class features, species, origins (backgrounds) and new
classes. It exports a content pack file (`.json`, format in
[docs/content-packs.md](../docs/content-packs.md)) that players import on
their phones.

It is not part of the Android app and needs no install or internet: open
`dm-tool/index.html` in Chrome, Edge, Firefox or Safari (double-click the file).

## Using it

1. Give the pack a **name** (players see it). The **id** fills in from the
   name. Importing a pack with the same id replaces the earlier one on the
   phone, so use a new id for each handout and the same id when you send an
   updated version of the same content.
2. Pick a section on the left, **+ New**, fill in the form. The card under the
   form shows the entry the way players will see it (attack and damage for
   weapons, AC for armor, the spell block for spells), the checks, and the
   exact JSON that goes into the file.
   - Weapons and armor: **Start from a base item** fills in the 2024 stats
     (Longsword, Plate Armor, ...) so you only add the magic.
   - Leave a weapon's damage or an armor's base AC empty for "any weapon"
     items like *Weapon +1*: the player picks the base weapon when adding it.
3. **Check & export** lists anything the app would refuse (red) or that
   looks off (yellow). **Export pack file** saves `<id>.json`.
4. Send the file through any chat or email. Players open it and pick
   Party Sheet.

**Open pack file…** loads an existing pack (one you exported earlier, or
`docs/examples/loot.json`) for editing. **Add entries from file…** merges
another pack into the current one. You can also drop files onto the page.

Your work is kept in the browser's local storage, per browser. Export the file
to keep a copy.

## Notes

- Fields left at the app's default are left out of the file to keep it short.
- New classes (the **Classes (new)** section) and spellcasting subclasses need
  the app version with custom class support. The page warns when a pack uses
  them.
- `docs/examples/dm-tool-sample.json` is a pack made with this page; the
  `core` tests check that every example pack imports without problems.
