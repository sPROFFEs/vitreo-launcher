"""Build supplemental profiles and offline dictionaries. See THIRD_PARTY_NOTICES.md.

Run after import_keyboard.py. Pass the extracted cldr-misc-full 49.1.0 package
directory and a directory containing the FrequencyWords 2018 files (flat).
Use --fetch to download missing word lists at build-data time only.
"""
import argparse
from collections import Counter, defaultdict
import json
from pathlib import Path
import re
import unicodedata as ud
from urllib.request import urlopen

from import_keyboard import read, write

ROOT = Path(__file__).resolve().parents[1] / "app/src/main/assets/keyboard"
REV = "525f9b560de45753a5ea01069454e72e9aa541c6"
# Exclude unsegmented and incorrectly encoded source lists.
CODES = """af ar bg bn br bs ca cs da de el en eo es et eu fa fi fr gl he hi hr hu hy
id it kk ko lt lv mk ml ms nl no pl pt pt_br ro ru si sk sl sq sr sv ta te tl tr uk ur vi""".split()
FULL = "tl hi si af hy ta eo ur kk br te".split()
LATIN_BASES = {
    key: base for base, chars in {
        "a": "æ", "b": "ɓ", "c": "ǀǁǂǃ", "d": "ðđɖɗ", "e": "ǝəɛ", "f": "ƒ",
        "g": "ɣ", "h": "ħ", "i": "ıɨɩ", "k": "ƙ", "l": "ł·", "n": "ŋɲ", "o": "øœɔ",
        "s": "ß", "t": "þŧ", "u": "ʉʊ", "v": "ʋ", "w": "ʷ", "y": "ƴ", "x": "ʔʻʼ’ꞌ-",
    }.items() for key in chars
}


def supplemental(cldr):
    existing = {p[0].split("-")[0] for p in read(ROOT / "profiles.json")}
    profiles, layouts, popups = [], {}, {}
    for path in sorted((cldr / "main").glob("*/characters.json")):
        tag = path.parent.name
        if "-" in tag or tag in existing or tag in ("no", "zh", "yue", "ii", "vai"):
            continue
        characters = read(path)["main"][tag]["characters"]
        exemplars = characters["exemplarCharacters"]
        if tag == "ml":
            # CLDR lists Malayalam vowel signs in the auxiliary set.
            auxiliary = re.sub(r"\\u[0-9A-Fa-f]{4}", "", characters["auxiliary"])
            exemplars = exemplars[:-1] + " " + auxiliary[1:]
        chars = list(dict.fromkeys(ud.normalize("NFC", token.strip("{}")) for token in
                                   re.findall(r"\{[^}]+\}|[^\s{}\\]", exemplars[1:-1])))
        common = Counter(ud.name(c, "?").split()[0] for c in exemplars if c.isalpha())
        script = common.most_common(1)[0][0]
        if script == "LATIN":
            popup = defaultdict(list)
            for key in chars:
                base = ud.normalize("NFD", key)[0].lower()
                if key == base and base.isascii() and base.isalpha():
                    continue
                if len(key) > 1 and key.isascii():
                    continue  # Digraphs can be typed directly.
                base = LATIN_BASES.get(base, base)
                if ud.category(base).startswith("M"):
                    base = "x"
                assert base in "abcdefghijklmnopqrstuvwxyz", (tag, key)
                popup[base].append(key)
            popups[tag] = popup
            profiles.append([tag, "qwerty", "QWERTY", tag])
        else:
            # Compact alphabetic layouts. Keep marks available even with Shift off.
            keys = list(dict.fromkeys(c for token in chars for c in token if ud.category(c)[0] in "LM"))
            popup = defaultdict(list)
            if script == "ETHIOPIC":
                groups = defaultdict(list)
                for c in keys:
                    groups[ord(c) // 8].append(c)
                keys = [g[0] for g in groups.values()]
                popup.update({g[0]: g[1:] for g in groups.values() if len(g) > 1})
            if script == "TIBETAN":
                for c in keys.copy():
                    base = chr(ord(c) - 0x50)
                    if ord(c) >= 0x0F90 and base in keys:
                        popup[base].append(c)
                        keys.remove(c)
            if len(keys) > 88 or len(keys) < 15:
                continue
            if script == "CYRILLIC":
                keys = [c for c in "йцукенгшщзхъфывапролджэячсмитьбюё" if c in keys] + [
                    c for c in keys if c not in "йцукенгшщзхъфывапролджэячсмитьбюё"]
            name = "compact_" + tag
            if len(keys) > 42:
                # Keep vowel signs and viramas directly accessible. Group other
                # characters with their nearest preceding letter on long press.
                marks = [c for c in keys if ud.category(c).startswith("M")]
                letters = [c for c in keys if c not in marks]
                for c in marks[20:]:
                    popup[marks[marks.index(c) % 20]].append(c)
                marks = marks[:20]
                slots = min(len(letters), 42 - len(marks))
                heads = [letters[i * len(letters) // slots] for i in range(slots)]
                for c in letters:
                    if c in heads:
                        parent = c
                    else:
                        popup[parent].extend([c, *popup.pop(c, [])])
                keys = heads + marks
            count = 3 if len(keys) <= 31 else 4
            width, remainder = divmod(len(keys), count)
            offsets = [i * width + min(i, remainder) for i in range(count + 1)]
            rows = [keys[left:right] for left, right in zip(offsets, offsets[1:])]
            assert set(popup) <= set(keys), tag
            layouts[name] = dict(rows=rows, shift={}, popup=popup)
            profiles.append([tag, name, script.title() + " · Compact", tag])
    return dict(profiles=profiles, layouts=layouts, popups=popups)


def words(source, code):
    seen = set()
    scripts = {"ar": "ARABIC", "fa": "ARABIC", "ur": "ARABIC", "he": "HEBREW", "el": "GREEK",
               "ko": "HANGUL", "bn": "BENGALI", "hi": "DEVANAGARI", "hy": "ARMENIAN",
               "ta": "TAMIL", "te": "TELUGU", "si": "SINHALA", "ml": "MALAYALAM"}
    script = "CYRILLIC" if code in ("kk", "bg", "ru", "uk", "mk") else scripts.get(code, "LATIN")
    for line in source:
        token, _, count = line.rstrip().rpartition(" ")
        token = ud.normalize("NFC", token.lower().replace("’", "'"))
        if not count.isdigit() or int(count) < 2 or not 2 <= len(token) <= 25 or token in seen:
            continue
        if not all(part and part[0].isalpha() and all(ud.category(c)[0] in "LM" for c in part)
                   for part in token.split("'")):
            continue
        if not all(ud.name(c, "").startswith(script) for c in token if c.isalpha()):
            continue
        seen.add(token)
        yield token
        if len(seen) == (20000 if code in ("es", "en") else 8000):
            return


def generate(cldr, folder, fetch):
    assert read(cldr / "package.json")["version"] == "49.1.0"
    extra = supplemental(cldr)
    destination = ROOT / "words"
    destination.mkdir(exist_ok=True)
    for code in CODES:
        path = folder / (code + ("_full" if code in FULL else "_50k") + ".txt")
        if fetch and not path.exists():
            folder.mkdir(parents=True, exist_ok=True)
            url = f"https://raw.githubusercontent.com/hermitdave/FrequencyWords/{REV}/content/2018/{code}/{path.name}"
            with urlopen(url, timeout=30) as data:
                path.write_bytes(data.read())
        with path.open(encoding="utf-8") as source:
            data = list(words(source, code))
        assert len(data) >= 100, code
        (destination / f"{code}.txt").write_text("\n".join(data) + "\n", encoding="utf-8")
    extra["dictionaries"] = CODES
    write(ROOT / "extra.json", extra)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cldr", type=Path)
    parser.add_argument("words", type=Path)
    parser.add_argument("--fetch", action="store_true")
    args = parser.parse_args()
    generate(args.cldr, args.words, args.fetch)
