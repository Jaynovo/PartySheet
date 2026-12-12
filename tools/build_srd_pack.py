#!/usr/bin/env python3
"""Builds core/src/main/resources/packs/srd-5.2.json from the 5e-bits/5e-database
2024 JSON files (https://github.com/5e-bits/5e-database, src/2024/en/).

The rules text is from the System Reference Document 5.2 by Wizards of the
Coast LLC, licensed under CC BY 4.0. Usage:

    python3 tools/build_srd_pack.py <folder with 5e-SRD-*.json> <output.json>
"""
import json
import re
import sys
from pathlib import Path

ATTRIBUTION = (
    "This work includes material from the System Reference Document 5.2 (\"SRD 5.2\") "
    "by Wizards of the Coast LLC, available at https://www.dndbeyond.com/srd. "
    "The SRD 5.2 is licensed under the Creative Commons Attribution 4.0 International "
    "License, available at https://creativecommons.org/licenses/by/4.0/legalcode."
)

# Words split across lines in the source PDF ("ex- pended"). A hyphen followed by a
# space and a lowercase letter never occurs in real 2024 rules text otherwise,
# except the suspended-hyphen forms listed here.
KEEP_HYPHEN = {"one", "two", "three", "four", "five", "short", "long", "time"}


def clean(text):
    if not text:
        return ""
    def join(m):
        return m.group(0) if m.group(2) in KEEP_HYPHEN else m.group(1) + m.group(2)
    text = re.sub(r"([A-Za-z]+)- ([a-z]+)", join, text)
    text = re.sub(r"\n +", "\n", text)
    return text.strip()


def load(folder, name):
    return json.loads((Path(folder) / f"5e-SRD-{name}.json").read_text(encoding="utf-8"))


def spells(folder):
    out = []
    for s in load(folder, "Spells"):
        comps = ", ".join(s.get("components", []))
        if s.get("material"):
            comps += f" ({s['material']})"
        desc = clean(s.get("description", ""))
        out.append({
            "name": s["name"],
            "level": s["level"],
            "school": s["school"]["name"],
            "castingTime": s.get("casting_time", ""),
            "range": s.get("range", ""),
            "components": comps,
            "duration": s.get("duration", ""),
            "concentration": bool(s.get("concentration")),
            "ritual": bool(s.get("ritual")),
            "classes": sorted(c["name"] for c in s.get("classes", [])),
            "description": desc,
            "higherLevels": clean(s.get("higher_level", "")),
        })
    return sorted(out, key=lambda x: (x["level"], x["name"]))


def features(folder):
    out = []
    for f in load(folder, "Features"):
        level = int(f["level"]["index"].rsplit("-", 1)[1])
        out.append({
            "className": f["class"]["name"],
            "subclass": f["subclass"]["name"] if f.get("subclass") else None,
            "level": level,
            "name": f["name"],
            "description": clean(f.get("description", "")),
        })
    return out


def subclasses(folder):
    return [{
        "className": s["class"]["name"],
        "name": s["name"],
        "summary": s.get("summary", ""),
        "description": clean(s.get("description", "")),
    } for s in load(folder, "Subclasses")]


def species(folder):
    spell_names = {s["name"] for s in load(folder, "Spells")}
    traits = load(folder, "Traits")
    out = []
    for sp in load(folder, "Species"):
        mine = [t for t in traits if any(x["name"] == sp["name"] for x in t.get("species", []))]
        base, options = [], []
        for t in mine:
            if t["name"] in spell_names:
                continue  # lineage spell lists are described in the lineage trait itself
            entry = {"name": t["name"], "description": clean(t.get("description", ""))}
            (options if t.get("subspecies") or ":" in t["name"] else base).append(entry)
        out.append({
            "name": sp["name"],
            "size": sp.get("size", ""),
            "speed": sp.get("speed", 30),
            "traits": base,
            "options": options,
        })
    return out


def backgrounds(folder):
    out = []
    for b in load(folder, "Backgrounds"):
        profs = [p["name"] for p in b.get("proficiencies", [])]
        feat = b.get("feat", {})
        out.append({
            "name": b["name"],
            "abilityScores": [a["name"] for a in b.get("ability_scores", [])],
            "feat": feat.get("name", "") + (f" ({feat['note']})" if feat.get("note") else ""),
            "skills": [p.removeprefix("Skill: ") for p in profs if p.startswith("Skill: ")],
            "tools": [p.removeprefix("Tool: ") for p in profs if p.startswith("Tool: ")],
            "equipment": "; ".join(e.get("desc", "") for e in b.get("equipment_options", [])),
        })
    return out


CATEGORY = {"origin": "Origin", "general": "General", "fighting-style": "Fighting Style", "epic-boon": "Epic Boon"}


def feats(folder):
    out = []
    for f in load(folder, "Feats"):
        pre = []
        lvl = (f.get("prerequisites") or {}).get("minimum_level")
        if lvl:
            pre.append(f"Level {lvl}+")
        if f.get("prerequisite_options", {}).get("desc"):
            pre.append(f["prerequisite_options"]["desc"])
        out.append({
            "name": f["name"],
            "category": CATEGORY.get(f.get("type"), f.get("type", "")),
            "prerequisite": ", ".join(pre),
            "repeatable": bool(f.get("repeatable")),
            "description": clean(f.get("description", "")),
        })
    return out


# ---------------------------------------------------------------------------
# Items: the 2024 weapon and armor tables, plus the SRD magic items.
# ---------------------------------------------------------------------------

def _cost(e):
    c = e.get("cost") or {}
    return f"{c['quantity']} {c['unit']}" if c.get("quantity") is not None else ""


def _range(e):
    parts = []
    for key in ("range", "throw_range"):
        r = e.get(key) or {}
        if r.get("long"):
            parts.append(f"{r['normal']}/{r['long']} ft")
    return parts[0] if parts else ""


def mundane_items(folder):
    out = []
    for e in load(folder, "Equipment"):
        cats = {c["index"] for c in e.get("equipment_categories", [])}
        if "damage" in e:
            props = [p["name"] for p in e.get("properties", [])]
            out.append({
                "name": e["name"],
                "kind": "weapon",
                "weaponCategory": "martial" if "martial-weapons" in cats else "simple",
                "ranged": "ranged-weapons" in cats,
                "damage": e["damage"]["damage_dice"],
                "damageType": e["damage"]["damage_type"]["name"],
                "versatileDamage": (e.get("two_handed_damage") or {}).get("damage_dice", ""),
                "properties": props,
                "mastery": (e.get("mastery") or {}).get("name", ""),
                "range": _range(e),
                "weight": e.get("weight", 0),
                "cost": _cost(e),
            })
        elif "armor_class" in e:
            shield = e["name"] == "Shield"
            cat = next((c for c in ("light", "medium", "heavy") if f"{c}-armor" in cats), "light")
            out.append({
                "name": e["name"],
                "kind": "shield" if shield else "armor",
                **({} if shield else {"armorCategory": cat}),
                "baseAc": e["armor_class"]["base"],
                "strengthRequirement": e.get("str_minimum") or 0,
                "stealthDisadvantage": bool(e.get("stealth_disadvantage")),
                "weight": e.get("weight", 0),
                "cost": _cost(e),
            })
    return sorted(out, key=lambda i: i["name"])


MAGIC_KIND = {"Weapons": "weapon", "Armor": "armor"}


def magic_items(folder, mundane):
    """Magic items. Where the item names one base weapon or armor ("Armor (Plate Armor)"),
    that item's stats are filled in; otherwise the player picks the base in the app."""
    base_by_name = {i["name"].lower(): i for i in mundane}
    out = []
    for m in load(folder, "Magic-Items"):
        if m.get("variants"):
            continue  # the "+1, +2 or +3" parent; its variants are listed separately
        name = m["name"]
        desc = clean(m.get("desc", "")).replace("  \n", "\n")
        category = m.get("equipment_category", {}).get("name", "")
        kind = MAGIC_KIND.get(category, "gear")
        if "Shield" in name and category == "Armor":
            kind = "shield"
        base_line = re.match(r"(?:Weapon|Armor) \(([^)]*)\)", desc)
        base = base_by_name.get(base_line.group(1).lower()) if base_line else None
        if base is None and base_line:
            base = base_by_name.get(base_line.group(1).lower() + " armor")
        bonus = re.search(r"\+(\d)$", name)
        item = {
            "name": name,
            "kind": kind,
            "rarity": (m.get("rarity") or {}).get("name", ""),
            "requiresAttunement": bool(m.get("attunement")),
            "description": desc,
        }
        if base is not None and base["kind"] == kind:
            item = {**{k: v for k, v in base.items() if k not in ("name", "cost")}, **item}
        if bonus and kind in ("weapon", "armor", "shield"):
            item["magicBonus"] = int(bonus.group(1))
        armor_bonus = re.search(r"(?i:you) (?:gain|have) a \+(\d) bonus to Armor Class(?! if)", desc)
        if armor_bonus and kind == "armor" and "magicBonus" not in item:
            item["magicBonus"] = int(armor_bonus.group(1))
        if kind == "shield":
            item["baseAc"] = 2
            item.pop("armorCategory", None)
        ac = re.search(r"(?m)^You gain a \+(\d) bonus to Armor Class and saving throws", desc)
        if ac and category in ("Rings", "Wondrous Items"):
            item["acBonus"] = item["saveBonus"] = int(ac.group(1))
        out.append(item)
    return sorted(out, key=lambda i: i["name"])


def main():
    folder, target = sys.argv[1], sys.argv[2]
    mundane = mundane_items(folder)
    pack = {
        "format": "party-sheet-pack",
        "version": 1,
        "id": "srd-5.2",
        "name": "System Reference Document 5.2",
        "attribution": ATTRIBUTION,
        "spells": spells(folder),
        "classFeatures": features(folder),
        "subclasses": subclasses(folder),
        "species": species(folder),
        "backgrounds": backgrounds(folder),
        "feats": feats(folder),
        "items": mundane + magic_items(folder, mundane),
    }
    Path(target).parent.mkdir(parents=True, exist_ok=True)
    Path(target).write_text(json.dumps(pack, ensure_ascii=False, indent=1), encoding="utf-8")
    print({k: len(v) for k, v in pack.items() if isinstance(v, list)})


if __name__ == "__main__":
    main()
