#!/usr/bin/env python3
"""Make a Party Sheet content pack from your own copy of the 2024 Player's Handbook PDF.

The app ships with the free SRD 5.2 content. This script reads the PDF on your
own computer and writes the spells, class and subclass features, species,
backgrounds and feats that the SRD leaves out into one JSON file. Import that
file on a phone with Rules content (gear icon) > Import pack.

The output contains text from your book: keep it to yourself and your table,
and don't commit it to the repository (*.pack.json is in .gitignore).

Setup (once):
    pip install pymupdf

Usage:
    python3 tools/import_rulebook.py "Players Handbook 2024.pdf" -o my-phb.pack.json

Useful options:
    --pages 100-380      only read these pages (1-based, inclusive; commas allowed)
    --keep-srd           also keep entries the bundled SRD already has
    --dump-lines out.txt write the text lines the parser saw, to debug a bad import

PDF layouts differ between printings, so the parser works from patterns in the
text (for example "Level 3 Evocation (Sorcerer, Wizard)" under each spell name,
and "Level 3: Feature Name" headings in class chapters) and reports what it
found. Check the summary it prints, and the entries in the app, before relying
on them. docs/content-packs.md describes the JSON format if you'd rather fix
or add entries by hand.
"""
import argparse
import json
import re
import sys
from dataclasses import dataclass
from pathlib import Path

CLASSES = ["Barbarian", "Bard", "Cleric", "Druid", "Fighter", "Monk", "Paladin",
           "Ranger", "Rogue", "Sorcerer", "Warlock", "Wizard"]

# Subclass names from the 2024 Player's Handbook, used to tell which subclass a
# "Level N: Feature" heading belongs to. Add names here for other books.
SUBCLASSES = {
    "Barbarian": ["Path of the Berserker", "Path of the Wild Heart", "Path of the World Tree", "Path of the Zealot"],
    "Bard": ["College of Dance", "College of Glamour", "College of Lore", "College of Valor"],
    "Cleric": ["Life Domain", "Light Domain", "Trickery Domain", "War Domain"],
    "Druid": ["Circle of the Land", "Circle of the Moon", "Circle of the Sea", "Circle of the Stars"],
    "Fighter": ["Battle Master", "Champion", "Eldritch Knight", "Psi Warrior"],
    "Monk": ["Warrior of Mercy", "Warrior of Shadow", "Warrior of the Elements", "Warrior of the Open Hand"],
    "Paladin": ["Oath of Devotion", "Oath of Glory", "Oath of the Ancients", "Oath of Vengeance"],
    "Ranger": ["Beast Master", "Fey Wanderer", "Gloom Stalker", "Hunter"],
    "Rogue": ["Arcane Trickster", "Assassin", "Soulknife", "Thief"],
    "Sorcerer": ["Aberrant Sorcery", "Clockwork Sorcery", "Draconic Sorcery", "Wild Magic Sorcery"],
    "Warlock": ["Archfey Patron", "Celestial Patron", "Fiend Patron", "Great Old One Patron"],
    "Wizard": ["Abjurer", "Diviner", "Evoker", "Illusionist"],
}

SPECIES = ["Aasimar", "Dragonborn", "Dwarf", "Elf", "Gnome", "Goliath", "Halfling", "Human", "Orc", "Tiefling"]

SCHOOLS = "Abjuration|Conjuration|Divination|Enchantment|Evocation|Illusion|Necromancy|Transmutation"
SPELL_HEAD = re.compile(rf"^(?:Level ([1-9]) ({SCHOOLS})|({SCHOOLS}) Cantrip)\s*\((.+)\)$")
SPELL_HEAD_START = re.compile(rf"^(?:Level [1-9] (?:{SCHOOLS})|(?:{SCHOOLS}) Cantrip)\s*\(")
SPELL_FIELDS = ("Casting Time:", "Range:", "Components:", "Duration:")
FEAT_HEAD = re.compile(r"^(Origin|General|Fighting Style|Epic Boon) Feat(?:\s*\((?:Prerequisite:\s*)?(.+)\))?$")
FEATURE_HEAD = re.compile(r"^Level (\d{1,2}):\s*(.+)$")
CLASS_INTRO = re.compile(r"you gain the following class features when you reach the specified (\w+) levels", re.I)
CLASS_FEATURES_TITLE = re.compile(rf"^({'|'.join(CLASSES)}) Class Features$", re.I)
SUBCLASSES_TITLE = re.compile(rf"^({'|'.join(CLASSES)}) Subclasses$", re.I)
SPECIES_INTRO = re.compile(r"^As an? ([A-Z][\w'’ -]+?), you have these special traits\.?$")
CHAPTER = re.compile(r"^(chapter \d+\b|appendix [a-z]\b)", re.I)
HIGHER = "Using a Higher-Level Spell Slot."


@dataclass
class Line:
    text: str
    lead: str  # bold text at the start of the line, if any
    page: int


# ---------------------------------------------------------------- PDF reading

def parse_pages(spec, count):
    if not spec:
        return list(range(count))
    pages = []
    for part in spec.split(","):
        a, _, b = part.partition("-")
        start, end = int(a), int(b or a)
        pages.extend(range(start - 1, min(end, count)))
    return pages


def read_lines(pdf_path, page_spec):
    try:
        import pymupdf
    except ImportError:
        try:
            import fitz as pymupdf
        except ImportError:
            sys.exit("PyMuPDF is missing. Install it with:  pip install pymupdf")
    doc = pymupdf.open(pdf_path)
    lines = []
    for pno in parse_pages(page_spec, doc.page_count):
        page = doc[pno]
        width, height = page.rect.width, page.rect.height
        raw = []
        for block in page.get_text("dict")["blocks"]:
            for ln in block.get("lines", []):
                spans = [s for s in ln["spans"] if s["text"].strip()]
                if not spans:
                    continue
                x0, y0 = ln["bbox"][0], ln["bbox"][1]
                if y0 < height * 0.04 or y0 > height * 0.95:
                    continue  # running headers, footers, page numbers
                text = " ".join("".join(s["text"] for s in ln["spans"]).split())
                lead = ""
                for s in spans:
                    bold = bool(s["flags"] & 16) or "bold" in s["font"].lower()
                    if not bold:
                        break
                    lead += s["text"]
                raw.append((0 if x0 < width / 2 else 1, y0, x0, text, " ".join(lead.split())))
        raw.sort(key=lambda r: (r[0], round(r[1]), r[2]))
        for _, _, _, text, lead in raw:
            if re.fullmatch(r"\d{1,3}", text):
                continue
            lines.append(Line(text, lead, pno + 1))
    return merge_split_lines(lines)


def merge_split_lines(lines):
    """Joins a line that the PDF broke inside a word ("ex-" / "pended")."""
    out = []
    for ln in lines:
        if out and out[-1].text.endswith("-") and ln.text[:1].islower() and not ln.lead:
            prev = out[-1]
            out[-1] = Line(prev.text[:-1] + ln.text, prev.lead, prev.page)
        else:
            out.append(ln)
    return out


def paragraphs(lines):
    """Joins lines into text, starting a new paragraph at bold lead-ins ("Name.")."""
    parts = []
    for ln in lines:
        if parts and ln.lead and ln.lead.rstrip().endswith((".", ":")):
            parts.append("\n" + ln.text)
        elif parts:
            parts.append(" " + ln.text)
        else:
            parts.append(ln.text)
    return "".join(parts).strip()


def section_end(lines, start, stop_at):
    """Index of the first line at or after start that ends a section."""
    for i in range(start, len(lines)):
        if CHAPTER.match(lines[i].text) or stop_at(i):
            return i
    return len(lines)


def join_open_paren(lines, i):
    """A heading like "Level 2 Evocation (Sorcerer," may continue on the next line."""
    text = lines[i].text
    j = i
    while "(" in text and ")" not in text and j + 1 < len(lines) and j - i < 2:
        j += 1
        text += " " + lines[j].text
    return text, j


# ---------------------------------------------------------------- spells

def parse_spells(lines):
    heads = []
    i = 0
    while i < len(lines):
        if SPELL_HEAD_START.match(lines[i].text):
            text, j = join_open_paren(lines, i)
            m = SPELL_HEAD.match(text)
            if m and i > 0:
                heads.append((i, j, m))
                i = j
        i += 1
    spells = []
    for n, (i, j, m) in enumerate(heads):
        name = lines[i - 1].text
        next_name = heads[n + 1][0] - 1 if n + 1 < len(heads) else len(lines)
        end = section_end(lines, j + 1, lambda k: k >= next_name)
        fields, k, current = {}, j + 1, None
        while k < end:
            t = lines[k].text
            label = next((f for f in SPELL_FIELDS if t.startswith(f)), None)
            if label:
                current = label
                fields[label] = t[len(label):].strip()
            elif current and current != "Duration:" and not lines[k].lead:
                fields[current] += " " + t  # wrapped field, usually Components
            else:
                break
            if current == "Duration:":
                k += 1
                break
            k += 1
        body = paragraphs(lines[k:end])
        higher = ""
        if HIGHER in body:
            body, _, higher = body.partition(HIGHER)
        cast = fields.get("Casting Time:", "")
        duration = fields.get("Duration:", "")
        level = int(m.group(1)) if m.group(1) else 0
        spells.append({
            "name": name,
            "level": level,
            "school": m.group(2) or m.group(3),
            "castingTime": re.sub(r"\s+or Ritual$", "", cast),
            "range": fields.get("Range:", ""),
            "components": fields.get("Components:", ""),
            "duration": re.sub(r"^Concentration,\s*", "", duration),
            "concentration": duration.startswith("Concentration"),
            "ritual": "Ritual" in cast,
            "classes": [c.strip() for c in m.group(4).split(",") if c.strip() in CLASSES],
            "description": body.strip(),
            "higherLevels": higher.strip(),
        })
    return spells


# ---------------------------------------------------------------- class features

def parse_features(lines):
    sub_owner = {s.lower(): c for c, subs in SUBCLASSES.items() for s in subs}
    features, subclasses = [], []
    cls, sub = None, None
    open_feature = None  # (dict, start line)

    def close(k):
        nonlocal open_feature
        if open_feature:
            f, start = open_feature
            f["description"] = paragraphs(lines[start:k])
            features.append(f)
            open_feature = None

    for k, ln in enumerate(lines):
        t = ln.text
        window = " ".join(x.text for x in lines[k:k + 3])
        intro = CLASS_INTRO.search(window)
        title = CLASS_FEATURES_TITLE.match(t)
        if (intro and intro.group(1).capitalize() in CLASSES) or title:
            close(k)
            cls, sub = (intro.group(1) if intro else title.group(1)).capitalize(), None
            continue
        if t.strip().capitalize() in CLASSES:
            # The next class's chapter starts; its intro text isn't part of any feature.
            close(k)
            sub = None
            continue
        if CHAPTER.match(t) or SUBCLASSES_TITLE.match(t):
            close(k)
            if CHAPTER.match(t):
                cls, sub = None, None
            continue
        owner = sub_owner.get(t.lower())
        if owner and (cls is None or owner == cls):
            close(k)
            cls, sub = owner, next(s for s in SUBCLASSES[owner] if s.lower() == t.lower())
            summary = lines[k + 1].text if k + 1 < len(lines) and len(lines[k + 1].text) < 70 and not lines[k + 1].text.endswith(".") else ""
            desc_lines = []
            for nxt in lines[k + 2 if summary else k + 1:]:
                if FEATURE_HEAD.match(nxt.text) or len(desc_lines) > 12:
                    break
                desc_lines.append(nxt)
            if not any(s["name"] == sub for s in subclasses):
                subclasses.append({"className": cls, "name": sub, "summary": summary, "description": paragraphs(desc_lines)})
            continue
        m = FEATURE_HEAD.match(t)
        if m and cls and 1 <= int(m.group(1)) <= 20:
            close(k)
            open_feature = ({"className": cls, "subclass": sub, "level": int(m.group(1)), "name": m.group(2).strip()}, k + 1)
    close(len(lines))
    return features, subclasses


# ---------------------------------------------------------------- feats

def parse_feats(lines):
    heads = []
    for i in range(1, len(lines)):
        if re.match(r"^(Origin|General|Fighting Style|Epic Boon) Feat", lines[i].text):
            text, j = join_open_paren(lines, i)
            m = FEAT_HEAD.match(text)
            if m:
                heads.append((i, j, m))
    feats = []
    for n, (i, j, m) in enumerate(heads):
        next_name = heads[n + 1][0] - 1 if n + 1 < len(heads) else len(lines)
        end = section_end(lines, j + 1, lambda k: k >= next_name)
        body = paragraphs(lines[j + 1:end])
        feats.append({
            "name": lines[i - 1].text,
            "category": m.group(1),
            "prerequisite": (m.group(2) or "").strip(),
            "repeatable": "Repeatable." in body,
            "description": body,
        })
    return feats


# ---------------------------------------------------------------- backgrounds

BACKGROUND_FIELDS = ("Ability Scores:", "Feat:", "Skill Proficiencies:", "Tool Proficiency:", "Equipment:")


def parse_backgrounds(lines):
    anchors = [i for i, ln in enumerate(lines) if ln.text.startswith("Ability Scores:") and i > 0]
    out = []
    for n, i in enumerate(anchors):
        next_name = anchors[n + 1] - 1 if n + 1 < len(anchors) else len(lines)
        end = section_end(lines, i + 1, lambda k: k >= next_name or lines[k].text in SPECIES)
        fields, current, k = {}, None, i
        while k < end:
            t = lines[k].text
            label = next((f for f in BACKGROUND_FIELDS if t.startswith(f)), None)
            if label:
                current = label
                fields[label] = t[len(label):].strip()
            elif current == "Equipment:" and not fields[current].rstrip().endswith("GP"):
                fields[current] += " " + t
            elif current and current != "Equipment:" and not t.endswith(".") and len(fields[current]) < 80:
                fields[current] += " " + t
            else:
                break
            k += 1
        def split(v):
            return [x.strip() for x in re.split(r",| and ", v) if x.strip()]
        out.append({
            "name": lines[i - 1].text,
            "abilityScores": split(fields.get("Ability Scores:", "")),
            "feat": fields.get("Feat:", ""),
            "skills": split(fields.get("Skill Proficiencies:", "")),
            "tools": split(fields.get("Tool Proficiency:", "")),
            "equipment": fields.get("Equipment:", ""),
            "description": paragraphs(lines[k:end]),
        })
    return out


# ---------------------------------------------------------------- species

def parse_species(lines):
    out = []
    for i, ln in enumerate(lines):
        text = ln.text
        if "special traits" in text and not SPECIES_INTRO.match(text) and i > 0:
            text = lines[i - 1].text + " " + text
        m = SPECIES_INTRO.match(text)
        if not m:
            continue
        name = m.group(1).strip()
        size, speed = "", 30
        for back in lines[max(0, i - 12):i]:
            if back.text.startswith("Size:"):
                size = back.text[5:].strip()
            elif back.text.startswith("Speed:"):
                found = re.search(r"\d+", back.text)
                speed = int(found.group()) if found else 30
        end = section_end(lines, i + 1, lambda k: lines[k].text in SPECIES or lines[k].text.startswith("Creature Type:")
                          or bool(SPECIES_INTRO.match(lines[k].text)))
        traits, current = [], None
        for ln2 in lines[i + 1:end]:
            lead = ln2.lead.rstrip()
            if lead.endswith(".") and 2 < len(lead) < 60 and not re.match(r"^(Level \d|You\b)", lead):
                current = {"name": lead[:-1].strip(), "lines": [Line(ln2.text[len(ln2.lead):].strip(), "", ln2.page)]}
                traits.append(current)
            elif current:
                current["lines"].append(ln2)
        out.append({
            "name": name,
            "size": size,
            "speed": speed,
            "traits": [{"name": t["name"], "description": paragraphs(t["lines"])} for t in traits],
            "options": [],
        })
    return out


# ---------------------------------------------------------------- main

def srd_keys(path):
    try:
        pack = json.loads(Path(path).read_text(encoding="utf-8"))
    except OSError:
        return None
    low = str.lower
    return {
        "spells": {low(s["name"]) for s in pack["spells"]},
        "classFeatures": {(low(f["className"]), low(f["subclass"] or ""), f["level"], low(f["name"])) for f in pack["classFeatures"]},
        "subclasses": {low(s["name"]) for s in pack["subclasses"]},
        "species": {low(s["name"]) for s in pack["species"]},
        "backgrounds": {low(s["name"]) for s in pack["backgrounds"]},
        "feats": {low(s["name"]) for s in pack["feats"]},
    }


def key_of(kind, e):
    if kind == "classFeatures":
        return (e["className"].lower(), (e["subclass"] or "").lower(), e["level"], e["name"].lower())
    return e["name"].lower()


def main():
    here = Path(__file__).resolve().parent
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("pdf", help="your Player's Handbook PDF")
    ap.add_argument("-o", "--output", default="my-phb.pack.json")
    ap.add_argument("--pages", help="pages to read, e.g. 40-120,230-380")
    ap.add_argument("--keep-srd", action="store_true", help="keep entries the bundled SRD pack already has")
    ap.add_argument("--srd", default=str(here.parent / "core/src/main/resources/packs/srd-5.2.json"))
    ap.add_argument("--id", default="phb-2024-own-copy")
    ap.add_argument("--name", default="Player's Handbook 2024 (my copy)")
    ap.add_argument("--dump-lines", help="write the parsed text lines here, for debugging")
    args = ap.parse_args()

    lines = read_lines(args.pdf, args.pages)
    if args.dump_lines:
        Path(args.dump_lines).write_text(
            "\n".join(f"p{ln.page}\t{'[' + ln.lead + '] ' if ln.lead else ''}{ln.text}" for ln in lines), encoding="utf-8")

    features, subclasses = parse_features(lines)
    found = {
        "spells": parse_spells(lines),
        "classFeatures": features,
        "subclasses": subclasses,
        "species": parse_species(lines),
        "backgrounds": parse_backgrounds(lines),
        "feats": parse_feats(lines),
    }

    srd = None if args.keep_srd else srd_keys(args.srd)
    if srd is None and not args.keep_srd:
        print(f"Note: couldn't read the SRD pack at {args.srd}, so nothing is skipped.")
    pack = {
        "format": "party-sheet-pack",
        "version": 1,
        "id": args.id,
        "name": args.name,
        "attribution": "Imported from the owner's own copy of the Player's Handbook (2024) for personal use. Not for distribution.",
    }
    for kind, entries in found.items():
        seen, kept = set(), []
        for e in entries:
            k = key_of(kind, e)
            if k in seen or (srd and k in srd[kind]):
                continue
            seen.add(k)
            kept.append(e)
        pack[kind] = kept
        print(f"{kind:14} found {len(entries):4}   new (not in SRD): {len(kept):4}")

    by_class = {}
    for f in found["classFeatures"]:
        by_class.setdefault(f["className"], set()).add(f["subclass"] or "-")
    for c in CLASSES:
        subs = sorted(s for s in by_class.get(c, set()) if s != "-")
        print(f"  {c:9} {'base features' if '-' in by_class.get(c, set()) else 'NO base features'}; subclasses: {', '.join(subs) or 'none'}")
    empty = [s["name"] for s in found["spells"] if not s["description"]]
    if empty:
        print(f"Warning: {len(empty)} spells have no description, e.g. {', '.join(empty[:5])}")

    Path(args.output).write_text(json.dumps(pack, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"Wrote {args.output}. Import it in the app: Rules content (gear icon) > Import pack.")


if __name__ == "__main__":
    main()
