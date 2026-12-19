#!/usr/bin/env python3
"""Offline inventory of Android text resources. No translations are generated."""
from __future__ import annotations

import argparse
import collections
import json
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[1]
ANDROID = "{http://schemas.android.com/apk/res/android}"
KINDS = {"string", "string-array", "plurals"}
FORMAT = re.compile(r"%(?:(\d+)\$)?([-#+ 0,(<]*)(?:\d+)?(?:\.\d+)?([tT]?[a-zA-Z%])")
HARD = re.compile(r'\b(?:Text|setContentTitle|setContentText|setTitle|contentDescription)\s*\(\s*(?:text\s*=\s*)?"([^"\n]{6,})"')
REFERENCE = re.compile(r"(?:R\.(?:string|plurals|array)\.|@(?:string|plurals|array)/)([a-zA-Z0-9_]+)")


def read_tree(path, problems):
    try:
        return ET.parse(path).getroot()
    except (OSError, ET.ParseError, UnicodeError, ValueError) as exc:
        problems.add(f"invalid XML: {path.name}: {exc}")
        return None


def values_locale(folder: str):
    if folder == "values":
        return "en", ""
    suffix = folder.removeprefix("values-")
    pieces = suffix.split("-")
    if re.fullmatch(r"[a-z]{2,3}", pieces[0]) and pieces[0] not in {"car"}:
        locale = pieces.pop(0)
        if pieces and re.fullmatch(r"r[A-Z]{2}", pieces[0]):
            locale += "-" + pieces.pop(0)[1:]
        return locale, "-".join(pieces)
    if pieces[0].startswith("b+"):
        return pieces.pop(0)[2:].replace("+", "-"), "-".join(pieces)
    return "en", suffix


def format_signature(value):
    ordinal = 0
    last = None
    result = collections.Counter()
    for match in FORMAT.finditer(value):
        pos, flags, kind = match.groups()
        # Interpret Java Formatter types, not URL escapes such as %2F or percentages
        # followed by a word. Android's common literal % and line breaks consume no args.
        if kind in "%n" or kind not in {
            "b", "B", "h", "H", "s", "S", "c", "C", "d", "o", "x", "X",
            "e", "E", "f", "g", "G", "a", "A"
        } and not (len(kind) == 2 and kind[0] in "tT"):
            continue
        if pos is None and match.group(0)[1:2] == " ":
            continue  # e.g. "30% higher", not a format placeholder
        if pos is not None:
            index = int(pos)
        elif "<" in flags:
            index = last
        else:
            ordinal += 1
            index = ordinal
        if index is None:
            result[(-1, kind.lower())] += 1
        else:
            result[(index, kind.lower())] += 1
        last = index
    return result


def pieces_for(element):
    if element.tag == "string":
        return {"": "".join(element.itertext())}
    if element.tag == "plurals":
        return {item.get("quantity", ""): "".join(item.itertext()) for item in element.findall("item")}
    return {str(i): "".join(item.itertext()) for i, item in enumerate(element.findall("item"))}


def inventory(root=ROOT):
    app = root / "app/src/main"
    res = app / "res"
    problems = set()
    buckets = collections.defaultdict(dict)
    total_xml = 0
    for directory in sorted(res.glob("values*")):
        locale, variant = values_locale(directory.name)
        for path in sorted(directory.glob("*.xml")):
            total_xml += 1
            top = read_tree(path, problems)
            if top is None:
                continue
            if top.tag != "resources":
                problems.add(f"invalid resources root: {directory.name}/{path.name}")
                continue
            for node in top:
                if node.tag not in KINDS:
                    continue
                key = node.get("name")
                if not key:
                    problems.add(f"unnamed {node.tag}: {directory.name}/{path.name}")
                    continue
                identity = (node.tag, key)
                bucket = buckets[(locale, variant)]
                if identity in bucket:
                    problems.add(f"duplicate: {directory.name}/{node.tag}:{key}")
                if node.tag == "plurals":
                    quantities = [e.get("quantity") for e in node.findall("item")]
                    if "other" not in quantities or len(set(quantities)) != len(quantities) or not set(quantities) <= {"zero", "one", "two", "few", "many", "other"}:
                        problems.add(f"invalid plurals: {directory.name}/{key}")
                bucket[identity] = node
    supported_xml = read_tree(res / "xml/locales_config.xml", problems)
    supported = {entry.get(ANDROID + "name", "") for entry in supported_xml.findall("locale")} if supported_xml is not None else set()
    language_source = (app / "java/com/orqen/harness/ui/theme/AppLanguage.kt").read_text(encoding="utf-8")
    available = set(re.findall(r'\b[A-Z_]+\("([a-zA-Z-]+)",', language_source)) - {"system"}
    if supported != available:
        problems.add(f"locale configuration mismatch: menu={sorted(available)} xml={sorted(supported)}")
    base = buckets["en", ""]
    keys = {key for key, node in base.items() if node.get("translatable") != "false"}
    locales = {}
    for locale in sorted(available | {locale for locale, _ in buckets}):
        current = buckets[locale, ""]
        if locale != "en" and not current:
            problems.add(f"missing locale resources: {locale}")
        shared = set(current) & keys
        identical = []
        for (tag, name), node in current.items():
            original = base.get((tag, name))
            if original is None:
                if not any(key_name == name for _, key_name in base):
                    problems.add(f"extra key: {locale}/{tag}:{name}")
                else:
                    problems.add(f"type mismatch: {locale}/{name}")
                continue
            if locale != "en" and original.get("translatable") == "false":
                continue
            original_items = pieces_for(original)
            translated_items = pieces_for(node)
            if locale != "en" and original_items == translated_items:
                identical.append(name)
            if tag == "string-array" and original_items.keys() != translated_items.keys():
                problems.add(f"array length mismatch: {locale}/{name}")
            if original.get("formatted") == "false" or node.get("formatted") == "false":
                continue
            for item, translated in translated_items.items():
                expected = format_signature(original_items.get(item, original_items.get("other", "")))
                actual = format_signature(translated)
                if expected != actual:
                    problems.add(f"placeholder mismatch: {locale}/{name}/{item or 'string'}")
        locales[locale] = {
            "keys": len(current),
            "translated_keys": len(shared),
            "missing": [f"{tag}:{name}" for tag, name in sorted(keys - set(current))],
            "identical_to_default_review_only": sorted(identical),
        }
    # Check translated overrides too; regional locales can legitimately fall back.
    for (locale, variant), nodes in sorted(buckets.items()):
        if not variant:
            continue
        for (tag, name), node in nodes.items():
            original = base.get((tag, name))
            if original is None or original.get("formatted") == "false" or node.get("formatted") == "false":
                continue
            reference = pieces_for(original)
            for item, translated in pieces_for(node).items():
                if format_signature(translated) != format_signature(reference.get(item, reference.get("other", ""))):
                    problems.add(f"placeholder mismatch: {locale}-{variant}/{name}/{item or 'string'}")
    hardcoded = []
    references = set()
    candidates = list(app.rglob("*.kt")) + list(app.rglob("*.java")) + list(app.rglob("*.xml")) + list(app.rglob("*.js")) + list(app.rglob("*.html"))
    for path in sorted(candidates):
        if path.suffix == ".xml" and path.parent.name.startswith("values"):
            continue
        for i, line in enumerate(path.read_text(encoding="utf-8", errors="strict").splitlines(), 1):
            references.update(REFERENCE.findall(line))
            match = HARD.search(line)
            if match and re.search(r"[^\W\d_]{4}", match[1]) and "$" not in match[1]:
                # No raw text is exposed in reports (example commands etc may be hardcoded).
                hardcoded.append(f"{path.relative_to(root)}:{i}")
    return {
        "total_xml_files": total_xml, "default_translatable": len(keys), "locales": locales,
        "structural_findings": sorted(problems), "hardcoded_candidates": hardcoded,
        "unreferenced_candidates": sorted({name for _, name in base} - references),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--json", type=pathlib.Path, help="write full inventory and review candidates")
    parser.add_argument("--baseline", type=pathlib.Path,
                        help="review baseline JSON; fail if structural issues or missing locale keys are newly introduced")
    parser.add_argument("--strict", action="store_true", help="require complete translations and no structural issues")
    args = parser.parse_args()
    report = inventory()
    if args.json:
        args.json.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"{report['total_xml_files']} values XML files; {report['default_translatable']} translatable keys")
    for locale, data in report["locales"].items():
        print(f"{locale}: {data['keys']} resource keys, {len(data['missing'])} missing, "
              f"{len(data['identical_to_default_review_only'])} identical (review only)")
    print(f"{len(report['structural_findings'])} structural findings; "
          f"{len(report['hardcoded_candidates'])} possible hardcoded UI locations; "
          f"{len(report['unreferenced_candidates'])} possibly unreferenced keys")
    for item in report["structural_findings"][:30]:
        print(item)
    if args.strict:
        return int(bool(report["structural_findings"] or any(x["missing"] for x in report["locales"].values())))
    if args.baseline:
        baseline = json.loads(args.baseline.read_text(encoding="utf-8"))
        new = set(report["structural_findings"]) - set(baseline["structural_findings"])
        for locale, data in report["locales"].items():
            previous = baseline["locales"].get(locale, {}).get("missing", [])
            new.update(f"missing: {locale}/{key}" for key in set(data["missing"]) - set(previous))
        for finding in sorted(new):
            print("REGRESSION:", finding, file=sys.stderr)
        return int(bool(new))
    return 0


if __name__ == "__main__":
    sys.exit(main())
