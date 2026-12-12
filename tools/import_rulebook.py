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
    --debug              show where missing subclasses and class feature lists appear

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

# The levels at which each class's subclasses gain features in the 2024 rules.
SUBCLASS_LEVELS = {
    "Barbarian": [3, 6, 10, 14], "Bard": [3, 6, 14], "Cleric": [3, 6, 17], "Druid": [3, 6, 10, 14],
    "Fighter": [3, 7, 10, 15, 18], "Monk": [3, 6, 11, 17], "Paladin": [3, 7, 15, 20], "Ranger": [3, 7, 11, 15],
    "Rogue": [3, 9, 13, 17], "Sorcerer": [3, 6, 14, 18], "Warlock": [3, 6, 10, 14], "Wizard": [3, 6, 10, 14],
}

SPECIES = ["Aasimar", "Dragonborn", "Dwarf", "Elf", "Gnome", "Goliath", "Halfling", "Human", "Orc", "Tiefling"]

SCHOOLS = "Abjuration|Conjuration|Divination|Enchantment|Evocation|Illusion|Necromancy|Transmutation"
SPELL_HEAD = re.compile(rf"^(?:Level ([1-9]) ({SCHOOLS})|({SCHOOLS}) Cantrip)\s*\((.+)\)$")
SPELL_HEAD_START = re.compile(rf"^(?:Level [1-9] (?:{SCHOOLS})|(?:{SCHOOLS}) Cantrip)\s*\(")
SPELL_FIELDS = ("Casting Time:", "Range:", "Components:", "Duration:")
SPELL_FIELD_RE = re.compile(r"^\s*(C\s*a\s*s\s*t\s*i\s*n\s*g\s*T\s*i\s*m\s*e|R\s*a\s*n\s*g\s*e|"
                            r"C\s*o\s*m\s*p\s*o\s*n\s*e\s*n\s*t\s*s|D\s*u\s*r\s*a\s*t\s*i\s*o\s*n)\s*[:;]\s*", re.I)
SPELL_FIELD_NAMES = {"CASTINGTIME": "Casting Time:", "RANGE": "Range:", "COMPONENTS": "Components:", "DURATION": "Duration:"}
FEAT_HEAD = re.compile(r"^(Origin|General|Fighting Style|Epic Boon) Feat(?:\s*\((?:Prerequisite:\s*)?(.+)\))?$")
SUBCLASSES_TITLE = re.compile(rf"^({'|'.join(CLASSES)}) Subclasses$", re.I)
SPECIES_INTRO = re.compile(r"^As an? ([A-Z][\w'’ -]+?), you have these special traits\.?$")
HIGHER = "Using a Higher-Level Spell Slot."


@dataclass
class Line:
    text: str
    lead: str  # bold text at the start of the line, if any
    page: int


def squash(text):
    """Letters and digits only, upper case: "L EVEL 3 : C I RCLE" -> "LEVEL3CIRCLE"."""
    return re.sub(r"[^A-Za-z0-9]", "", text).upper()


def is_junk(text):
    """Page decorations and scanning noise such as "~ z 0 .." or "< ~"."""
    visible = text.replace(" ", "")
    if len(visible) > 12:
        return False
    return any(ch in "~<>^|=" for ch in visible) or not any(ch.isalnum() for ch in visible)


SMALL_WORDS = {"of", "the", "and", "a", "an", "to", "in", "on", "for", "with", "or", "at", "by", "from"}


def fix_heading_name(name):
    """Tidies an all-caps, letter-spaced heading: "C I RCLE FORMS" -> "Circle Forms"."""
    name = " ".join(name.split()).strip(" :.")
    if sum(ch.isupper() for ch in name) < sum(ch.islower() for ch in name):
        return name  # already in normal case
    words, buf = [], ""
    for tok in name.split(" "):
        if len(tok) == 1 and tok.isalpha():
            buf += tok  # a letter split off its word
            continue
        words.append(buf + tok)
        buf = ""
    if buf:
        words.append(buf)
    out = []
    for i, w in enumerate(words):
        low = w.lower()
        out.append(low if i and low in SMALL_WORDS else low[:1].upper() + low[1:])
    return re.sub(r"'S\b", "'s", " ".join(out))


def feature_head(text):
    """(level, name) for a "Level 3: Feature Name" heading, tolerating scan noise."""
    m = re.match(r"^\s*L?\s*E\s*V\s*E\s*L\s*([\dIl|\]O])\s*([\dIl|\]O]?)\s*[:;]\s*(.+)$", text, re.I)
    if not m:
        return None
    digits = (m.group(1) + m.group(2)).translate(str.maketrans("Il|]Oo", "111100"))
    if not digits.isdigit():
        return None
    level = int(digits)
    name = fix_heading_name(m.group(3))
    return (level, name) if 1 <= level <= 20 and name else None


def is_chapter(text):
    return bool(re.match(r"^(CHAPTER\d|APPENDIX[A-Z]?$)", squash(text)))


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
        # MuPDF's own lines. (Regrouping spans by baseline was tried and mixed up
        # the text of scanned books, so headings are matched loosely instead.)
        for block in page.get_text("dict")["blocks"]:
            for ln in block.get("lines", []):
                spans = [sp for sp in ln["spans"] if sp["text"].strip()]
                if not spans:
                    continue
                x0, y0 = ln["bbox"][0], ln["bbox"][1]
                if y0 < height * 0.04 or y0 > height * 0.95:
                    continue  # running headers, footers, page numbers
                text = " ".join("".join(sp["text"] for sp in ln["spans"]).split())
                lead = ""
                for sp in spans:
                    bold = bool(sp["flags"] & 16) or "bold" in sp["font"].lower()
                    if not bold:
                        break
                    lead += sp["text"]
                raw.append((0 if x0 < width / 2 else 1, y0, x0, text, " ".join(lead.split())))
        raw.sort(key=lambda r: (r[0], round(r[1]), r[2]))
        for _, _, _, text, lead in raw:
            if re.fullmatch(r"\d{1,3}", text) or len(text) == 1 or is_junk(text):
                continue  # page numbers, a heading's split-off first letter, decorations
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
        if is_chapter(lines[i].text) or stop_at(i):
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
            fm = SPELL_FIELD_RE.match(t)
            label = SPELL_FIELD_NAMES[squash(fm.group(1))] if fm else None
            if label:
                current = label
                fields[label] = t[fm.end():].strip()
            elif current and current != "Duration:" and not lines[k].lead:
                fields[current] += " " + t  # wrapped field, usually Components
            elif "Duration:" not in fields and any(SPELL_FIELD_RE.match(x.text) for x in lines[k + 1:min(end, k + 4)]):
                # A stray line between the fields (layout order); more fields follow.
                # A lowercase start usually continues a long casting time.
                target = "Casting Time:" if t[:1].islower() and "Casting Time:" in fields else current
                if target:
                    fields[target] += " " + t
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

SUB_OWNER = {squash(s): (c, s) for c, subs in SUBCLASSES.items() for s in subs}
CLASS_SQUASHED = {squash(c): c for c in CLASSES}


def closest_class(word):
    """A class name, allowing for a scanning typo ("CIERIC" -> "Cleric")."""
    import difflib
    hit = difflib.get_close_matches(squash(word), list(CLASS_SQUASHED), n=1, cutoff=0.75)
    return CLASS_SQUASHED[hit[0]] if hit else None


def class_start(lines, k):
    """The class whose feature list starts at line k ("As a Cleric, you gain the following class
    features when you reach the specified Cleric levels" or a "Cleric Class Features" title)."""
    sq = squash(lines[k].text)
    m = re.fullmatch(r"([A-Z]{4,10})CLASSFEATURES", sq)
    if m:
        return closest_class(m.group(1))
    window = squash(" ".join(x.text for x in lines[k:k + 3]))
    m = re.search(r"FOLLOWINGCLASSFEATURES.{0,30}?SPECIFIED([A-Z]{4,10}?)LEVELS", window)
    if not m or m.start() >= len(sq):
        return None  # only on the line where the sentence begins
    return closest_class(m.group(1))


def subclass_heading(ln, cls):
    """((class, subclass), rest) when line ln is a subclass's heading.

    The heading can share its line with other text (a tagline, a label such as
    "Barbarian Subclass:"), so a known name at the start or end of the line
    counts when it is printed in capitals or bold."""
    sq = squash(ln.text)
    owner = SUB_OWNER.get(sq)
    if owner:
        return owner, ""  # a line that is exactly a subclass name, whatever the current class
    if 6 <= len(sq) <= 30 and (ln.text.upper() == ln.text or squash(ln.lead) == sq):
        # A heading with a scanning typo ("PATH OF THE WlLD HEART").
        import difflib
        hit = difflib.get_close_matches(sq, list(SUB_OWNER), n=1, cutoff=0.85)
        if hit and (cls is None or SUB_OWNER[hit[0]][0] == cls):
            return SUB_OWNER[hit[0]], ""
    for key, owner in SUB_OWNER.items():
        if cls is not None and owner[0] != cls and len(key) < 12:
            continue  # short names ("Hunter", "Thief") only within their own class
        if sq.startswith(key) or sq.endswith(key):
            # Find the name in the original text, allowing stray spaces between letters.
            pattern = r"\s*".join(re.escape(ch) for ch in key)
            m = re.search(pattern, ln.text, re.I)
            if not m:
                continue
            after = ln.text[m.end():m.end() + 2]
            glued_word = len(after) == 2 and after[0].isupper() and after[1].islower()  # "DOMAINWield"
            if after and (after[0] in "'’" or (after[0].isalpha() and not glued_word)):
                continue  # "HUNTER'S MARK" or "HUNTERS" isn't the Hunter subclass
            part = m.group(0)
            emphasised = part.upper() == part or squash(ln.lead).startswith(key) or squash(ln.lead).endswith(key)
            extra = len(sq) - len(key)
            if emphasised and extra <= 70:
                rest = (ln.text[m.end():] if sq.startswith(key) else "").strip(" :-–—")
                if squash(rest) in CLASS_SQUASHED or squash(rest).endswith("SUBCLASS"):
                    rest = ""  # a label next to the heading, not the tagline
                return owner, rest
    return None


def subclass_from_intro(lines, k, cls, sub, seen):
    """A subclass named once in line k, when that subclass hasn't started yet and
    the next feature heading is its level 3 feature."""
    if not cls:
        return None
    sq = squash(lines[k].text)
    named = [owner for key, owner in SUB_OWNER.items() if key in sq]
    if len(named) != 1 or named[0][0] != cls or named[0][1] in seen or named[0][1] == sub:
        return None
    for nxt in lines[k + 1:k + 25]:
        head = feature_head(nxt.text)
        if head:
            return named[0][1] if head[0] == 3 else None
    return None


def parse_features(lines):
    class_names = CLASS_SQUASHED
    seen_subs = set()
    in_subclasses = False  # past the "<Class> Subclasses" title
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
        sq = squash(t)
        started = class_start(lines, k)
        if started:
            close(k)
            cls, sub, in_subclasses = started, None, False
            continue
        if sq in class_names:
            # A class chapter's title: what follows is its introduction, not a feature.
            close(k)
            cls, sub, in_subclasses = class_names[sq], None, False
            continue
        if (re.match(r"^(ASAMULTICLASSCHARACTER|BECOMINGA|CORE[A-Z]+TRAITS|ABILITYSCORES)", sq)
                or SPELL_HEAD_START.match(t) or "special traits" in t):
            # A sidebar or another section starts; it isn't part of any feature.
            close(k)
            sub = None
            continue
        if is_chapter(t) or SUBCLASSES_TITLE.match(t) or re.fullmatch(r"[A-Z]+SUBCLASSES", sq):
            close(k)
            in_subclasses = not is_chapter(t)
            if is_chapter(t):
                cls, sub = None, None
            continue
        found = subclass_heading(ln, cls)
        if found:
            close(k)
            (cls, sub), rest = found
            seen_subs.add(sub)
            nxt_text = lines[k + 1].text if k + 1 < len(lines) else ""
            summary = rest or (nxt_text if len(nxt_text) < 70 and not nxt_text.endswith(".") and not feature_head(nxt_text)
                               and squash(sub) not in squash(nxt_text) else "")
            desc_lines = []
            for nxt in lines[k + 2 if summary and not rest else k + 1:]:
                if feature_head(nxt.text) or len(desc_lines) > 12:
                    break
                desc_lines.append(nxt)
            if not any(s["name"] == sub for s in subclasses):
                subclasses.append({"className": cls, "name": sub, "summary": fix_heading_name(summary) if summary else "",
                                   "description": paragraphs(desc_lines)})
            continue
        intro_sub = subclass_from_intro(lines, k, cls, sub, seen_subs) if (sub or in_subclasses) else None
        if intro_sub:
            # The heading itself didn't survive extraction, but its first sentence
            # ("Barbarians who follow the Path of the Wild Heart ...") names it.
            close(k)
            sub = intro_sub
            seen_subs.add(sub)
            if not any(s["name"] == sub for s in subclasses):
                desc_lines = []
                for nxt in lines[k:]:
                    if feature_head(nxt.text) or len(desc_lines) > 12:
                        break
                    desc_lines.append(nxt)
                subclasses.append({"className": cls, "name": sub, "summary": "", "description": paragraphs(desc_lines)})
            continue
        head = feature_head(t)
        if head and cls:
            close(k)
            open_feature = ({"className": cls, "subclass": sub, "level": head[0], "name": head[1]}, k + 1)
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


def background_heading(lines, i):
    """Index of the background's heading: the nearest short, name-like line above "Ability Scores:"."""
    for back in range(i - 1, max(-1, i - 5), -1):
        t = lines[back].text.strip()
        if (2 < len(t) < 40 and not re.search(r"[\d.,;:()]", t) and t[:1].isupper()
                and not t.lower().startswith(("choose", "feat", "tool", "skill", "equipment"))):
            return back
    return i - 1


def background_name(lines, i):
    t = lines[background_heading(lines, i)].text.strip()
    return fix_heading_name(t) if t.upper() == t else t


def parse_backgrounds(lines):
    anchors = [i for i, ln in enumerate(lines) if ln.text.startswith("Ability Scores:") and i > 0]
    out = []
    for n, i in enumerate(anchors):
        next_name = background_heading(lines, anchors[n + 1]) if n + 1 < len(anchors) else len(lines)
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
            "name": background_name(lines, i),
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
        import difflib
        snap = difflib.get_close_matches(name.title(), SPECIES, n=1, cutoff=0.6)
        name = snap[0] if snap else name  # "Ore" -> "Orc"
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
        "spells": {spell_key(s["name"]) for s in pack["spells"]},
        "classFeatures": {(low(f["className"]), low(f["subclass"] or ""), f["level"], low(f["name"])) for f in pack["classFeatures"]},
        "subclasses": {low(s["name"]) for s in pack["subclasses"]},
        "species": {low(s["name"]) for s in pack["species"]},
        "backgrounds": {low(s["name"]) for s in pack["backgrounds"]},
        "feats": {low(s["name"]) for s in pack["feats"]},
    }


# Book names for spells the SRD lists under plain names. Keep in step with
# SPELL_ALIASES in core/src/main/kotlin/com/dndapp/core/Compendium.kt.
SPELL_ALIASES = {
    "bigby's hand": "arcane hand", "drawmij's instant summons": "instant summons",
    "evard's black tentacles": "black tentacles", "leomund's secret chest": "secret chest",
    "leomund's tiny hut": "tiny hut", "melf's acid arrow": "acid arrow",
    "mordenkainen's faithful hound": "faithful hound", "mordenkainen's magnificent mansion": "magnificent mansion",
    "mordenkainen's private sanctum": "private sanctum", "mordenkainen's sword": "arcane sword",
    "nystul's magic aura": "arcanist's magic aura", "otiluke's freezing sphere": "freezing sphere",
    "otiluke's resilient sphere": "resilient sphere", "otto's irresistible dance": "irresistible dance",
    "rary's telepathic bond": "telepathic bond", "tasha's hideous laughter": "hideous laughter",
    "tenser's floating disk": "floating disk",
}


def spell_key(name):
    k = name.strip().lower().replace("’", "'")
    return SPELL_ALIASES.get(k, k)


def near_srd(kind, e, srd):
    """True when e is an SRD entry with a scanning typo in its name ("Abi Lity Score Improvement")."""
    import difflib
    name = squash(spell_key(e["name"]) if kind == "spells" else e["name"])
    if kind == "classFeatures":
        cls, sub = e["className"].lower(), (e["subclass"] or "").lower()
        pool = [squash(n) for c, sb, lvl, n in srd[kind] if c == cls and sb == sub and lvl == e["level"]]
        cutoff = 0.75
    else:
        pool = [squash(n) for n in srd[kind]]
        if kind == "spells":
            pool += [squash(n) for n in SPELL_ALIASES]  # book names of SRD spells
        cutoff = 0.85
    # Same length give or take two letters, so "Thrown Weapon Fighting" isn't taken for "Two Weapon Fighting".
    pool = [n for n in pool if abs(len(n) - len(name)) <= 2]
    return bool(name) and bool(difflib.get_close_matches(name, pool, n=1, cutoff=cutoff))


def key_of(kind, e):
    if kind == "spells":
        return spell_key(e["name"])
    if kind == "classFeatures":
        return (e["className"].lower(), (e["subclass"] or "").lower(), e["level"], e["name"].lower())
    return e["name"].lower()


def print_debug(lines, found, skip_subclasses=()):
    """Shows where the missing subclasses and class feature lists appear in the text."""
    have_subs = {s["name"] for s in found["subclasses"]} | {f["subclass"] for f in found["classFeatures"] if f["subclass"]}
    have_base = {f["className"] for f in found["classFeatures"] if not f["subclass"]}
    squashed = [squash(ln.text) for ln in lines]

    def show(label, test):
        hits = [i for i, sq in enumerate(squashed) if test(sq)][:4]
        print(f"  {label}: " + ("not in the text at all" if not hits else ""))
        for i in hits:
            lead = f" [bold: {lines[i].lead[:40]}]" if lines[i].lead else ""
            print(f"      p{lines[i].page}: {lines[i].text[:100]}{lead}")

    print("\nDebug (paste this into the chat if something is missing):")
    for cls, subs in SUBCLASSES.items():
        for sub in subs:
            if sub not in have_subs and sub.lower() not in skip_subclasses:
                key = squash(sub)
                show(f"subclass {sub}", lambda sq, key=key: key in sq)
    for cls, subs in SUBCLASSES.items():
        for sub in subs:
            if sub.lower() in skip_subclasses or sub not in have_subs:
                continue
            got = {f["level"] for f in found["classFeatures"] if f["subclass"] == sub}
            missing = [lvl for lvl in SUBCLASS_LEVELS[cls] if lvl not in got]
            if missing:
                print(f"  subclass {sub}: no feature found for level {', '.join(map(str, missing))}")
    for cls in CLASSES:
        if cls not in have_base:
            key = squash(cls)
            show(f"{cls} feature list start", lambda sq, key=key: "CLASSFEATURES" in sq and (key in sq or "SPECIFIED" in sq))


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
    ap.add_argument("--debug", action="store_true",
                    help="for each subclass or class it couldn't find, show the lines that mention it")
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
            if k in seen or (srd and (k in srd[kind] or near_srd(kind, e, srd))):
                continue
            if kind != "classFeatures" and e["name"].upper() == e["name"]:
                e["name"] = fix_heading_name(e["name"])  # "ARCANE VIGOR" -> "Arcane Vigor"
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
    if args.debug:
        print_debug(lines, found, (srd or {}).get("subclasses", set()))
    empty = [s["name"] for s in found["spells"] if not s["description"]]
    if empty:
        print(f"Warning: {len(empty)} spells have no description, e.g. {', '.join(empty[:5])}")

    Path(args.output).write_text(json.dumps(pack, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"Wrote {args.output}. Import it in the app: Rules content (gear icon) > Import pack.")


if __name__ == "__main__":
    main()
