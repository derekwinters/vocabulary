"""Validate the bundled vocabulary dataset (``words.json``).

Usage::

    python -I tools/wordlist/validate_dataset.py [PATH] [--min-per-level N]
        [--min-placement N] [--check-reproducible]

Checks
    * top-level schema: keys, schemaVersion, datasetVersion (YYYY.MM.DD),
      license, attribution entries;
    * levels 1-N present (N = the levels in ``levels.json``, 15) with their
      bands; tag vocabulary well formed
      (groups ``topic`` and ``register`` only, unique ids);
    * every word: required keys only, unique id, valid level / POS, Zipf inside
      its level band, or, for a demoted transparent derivative, inside the band
      of its ``frequencyLevel`` (one to four levels above ``level``),
      >= 1 topic tag and >= 1 register tag (all known ids),
      usage tip present, examples are ``{text, contexts}`` objects whose text
      uses the word (or an inflection / listed form) and whose contexts are
      topic tag ids; level 1 needs >= 1 example, levels 2 and up need >= 3;
    * definitions and otherDefinitions never contain the headword or an
      obvious inflection; all four register tags exist;
    * per level: at least ``--min-per-level`` (150) words and
      ``--min-placement`` (30) placement-eligible words, warning below 40;
    * ``--check-reproducible``: rebuilds the dataset and fixture with
      ``build_dataset.build`` and byte-compares them with the files on disk.

Exits 1 and lists every problem when validation fails.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import build_dataset  # noqa: E402
import wordlist_lib as wl  # noqa: E402

TOP_KEYS = ["schemaVersion", "datasetVersion", "license", "attribution", "levels", "tags", "words"]
WORD_REQUIRED = {
    "id", "word", "level", "zipf", "pos", "definition", "otherDefinitions", "examples",
    "usageTip", "synonyms", "forms", "tags", "placementEligible",
}
WORD_OPTIONAL = {"ipa", "frequencyLevel"}
# WORD-013: two levels, or four for a very common base (fewer only where level 1 stops it).
MAX_DEMOTION = 4
POS_VALUES = {"noun", "verb", "adjective", "adverb"}
TAG_GROUPS = {wl.TOPIC_GROUP, wl.REGISTER_GROUP}
VERSION_RE = re.compile(r"^\d{4}\.\d{2}\.\d{2}$")
MAX_EXAMPLES = 5
REQUIRED_REGISTER_TAGS = ("casual", "formal", "written", "slang")
DEFAULT_MIN_PER_LEVEL = 150  # WORD-005
DEFAULT_MIN_PLACEMENT = 30
WARN_MIN_PLACEMENT = 40


def min_examples(level: int) -> int:
    """Level 1 (the old levels 1-3) needs one example, every other level three."""
    return 1 if level <= 1 else 3


def validate(
    data: dict,
    min_per_level: int = DEFAULT_MIN_PER_LEVEL,
    min_placement: int = DEFAULT_MIN_PLACEMENT,
    warn_placement: int = WARN_MIN_PLACEMENT,
    warnings: list[str] | None = None,
) -> list[str]:
    """Return a list of human-readable problems (empty = valid).

    Soft issues (placement pool below ``warn_placement``) are appended to
    ``warnings`` when a list is given.
    """
    errors: list[str] = []
    err = errors.append
    warnings = warnings if warnings is not None else []

    if not isinstance(data, dict):
        return ["top level must be an object"]
    if list(data.keys()) != TOP_KEYS:
        err(f"top-level keys must be {TOP_KEYS}, got {list(data.keys())}")
    if data.get("schemaVersion") != build_dataset.SCHEMA_VERSION:
        err(f"schemaVersion must be {build_dataset.SCHEMA_VERSION}")
    if not isinstance(data.get("datasetVersion"), str) or not VERSION_RE.match(data["datasetVersion"]):
        err("datasetVersion must look like YYYY.MM.DD")
    if not data.get("license"):
        err("license is required")
    attribution = data.get("attribution") or []
    if not attribution:
        err("attribution must not be empty")
    for i, a in enumerate(attribution):
        if not isinstance(a, dict) or not all(isinstance(a.get(k), str) and a[k] for k in ("name", "url", "license", "note")):
            err(f"attribution[{i}] needs non-empty name, url, license, note")

    levels = {lv.get("level"): lv for lv in data.get("levels") or [] if isinstance(lv, dict)}
    expected_levels = [lv["level"] for lv in wl.load_levels()]
    if sorted(levels) != expected_levels:
        err(
            f"levels must be exactly {expected_levels[0]}-{expected_levels[-1]}, "
            f"got {sorted(k for k in levels if k is not None)}"
        )
    for n, lv in levels.items():
        for k in ("name", "cefr", "zipfMin"):
            if lv.get(k) in (None, ""):
                err(f"level {n}: missing {k}")
        if "zipfMax" not in lv:
            err(f"level {n}: missing zipfMax")

    tag_group: dict[str, str] = {}
    for t in data.get("tags") or []:
        tid = t.get("id")
        if not tid or not t.get("label"):
            err(f"tag {t!r}: id and label required")
        elif tid in tag_group:
            err(f"duplicate tag id '{tid}'")
        elif t.get("group") not in TAG_GROUPS:
            err(f"tag '{tid}': group must be one of {sorted(TAG_GROUPS)}")
        else:
            tag_group[tid] = t["group"]
    topic_ids = {t for t, g in tag_group.items() if g == wl.TOPIC_GROUP}
    for rid in REQUIRED_REGISTER_TAGS:
        if tag_group.get(rid) != wl.REGISTER_GROUP:
            err(f"register tag '{rid}' must exist in tags[]")

    ids: set[str] = set()
    per_level: dict[int, int] = {}
    placement: dict[int, int] = {}
    for i, w in enumerate(data.get("words") or []):
        where = f"words[{i}] '{w.get('id', '?')}'" if isinstance(w, dict) else f"words[{i}]"
        if not isinstance(w, dict):
            err(f"{where}: must be an object")
            continue
        keys = set(w)
        if WORD_REQUIRED - keys:
            err(f"{where}: missing keys {sorted(WORD_REQUIRED - keys)}")
            continue
        if keys - WORD_REQUIRED - WORD_OPTIONAL:
            err(f"{where}: unknown keys {sorted(keys - WORD_REQUIRED - WORD_OPTIONAL)}")
        wid, word, level = w["id"], w["word"], w["level"]
        if wid in ids:
            err(f"{where}: duplicate id")
        ids.add(wid)
        if not isinstance(word, str) or not re.fullmatch(r"[a-z]+", word):
            err(f"{where}: word must be lowercase letters")
            continue
        if level not in levels:
            err(f"{where}: unknown level {level}")
            continue
        band_level = w.get("frequencyLevel", level)
        if "frequencyLevel" in w and (
            not isinstance(band_level, int) or band_level not in levels or not 1 <= band_level - level <= MAX_DEMOTION
        ):
            err(f"{where}: frequencyLevel {band_level!r} must be 1 to {MAX_DEMOTION} levels above level {level}")
            band_level = level
        lv = levels[band_level]
        z = w["zipf"]
        if not isinstance(z, (int, float)) or z < lv["zipfMin"] or (lv["zipfMax"] is not None and z >= lv["zipfMax"]):
            err(f"{where}: zipf {z} outside level {band_level} band")
        if w["pos"] not in POS_VALUES:
            err(f"{where}: pos must be one of {sorted(POS_VALUES)}")
        forms = w["forms"] if isinstance(w["forms"], list) else []
        if not isinstance(w["definition"], str) or not w["definition"].strip():
            err(f"{where}: empty definition")
        elif wl.mentions_headword(w["definition"], word, forms):
            err(f"{where}: definition contains the headword: {w['definition']!r}")
        for d in w["otherDefinitions"] if isinstance(w["otherDefinitions"], list) else []:
            if isinstance(d, str) and wl.mentions_headword(d, word, forms):
                err(f"{where}: otherDefinitions entry contains the headword: {d!r}")
        if not isinstance(w["usageTip"], str) or not w["usageTip"].strip():
            err(f"{where}: empty usageTip")
        if not isinstance(w["placementEligible"], bool):
            err(f"{where}: placementEligible must be boolean")
        for k in ("otherDefinitions", "synonyms", "forms"):
            if not isinstance(w[k], list) or not all(isinstance(x, str) for x in w[k]):
                err(f"{where}: {k} must be a list of strings")

        tags = w["tags"]
        if not isinstance(tags, list) or len(set(tags)) != len(tags):
            err(f"{where}: tags must be a list without duplicates")
            tags = []
        unknown = [t for t in tags if t not in tag_group]
        if unknown:
            err(f"{where}: unknown tags {unknown}")
        groups = {tag_group.get(t) for t in tags}
        if wl.TOPIC_GROUP not in groups:
            err(f"{where}: needs at least one topic tag")
        if wl.REGISTER_GROUP not in groups:
            err(f"{where}: needs at least one register tag")

        examples = w["examples"]
        if not isinstance(examples, list):
            err(f"{where}: examples must be a list")
            examples = []
        need = min_examples(level)
        if not need <= len(examples) <= MAX_EXAMPLES:
            err(f"{where}: level {level} needs {need}-{MAX_EXAMPLES} examples, has {len(examples)}")
        for j, ex in enumerate(examples):
            if not isinstance(ex, dict) or set(ex) != {"text", "contexts"}:
                err(f"{where}: examples[{j}] must be {{text, contexts}}")
                continue
            if not isinstance(ex["text"], str) or not wl.text_uses_word(ex["text"], word, forms):
                err(f"{where}: examples[{j}] does not use the word: {ex.get('text')!r}")
            ctx = ex["contexts"]
            if not isinstance(ctx, list) or any(c not in topic_ids for c in ctx):
                err(f"{where}: examples[{j}] contexts must be topic tag ids, got {ctx!r}")

        per_level[level] = per_level.get(level, 0) + 1
        if w["placementEligible"] is True:
            placement[level] = placement.get(level, 0) + 1

    words = data.get("words") or []
    order = [(w.get("level", 0), w.get("word", "")) for w in words if isinstance(w, dict)]
    if order != sorted(order):
        err("words must be sorted by level then word")
    for n in sorted(levels):
        if per_level.get(n, 0) < min_per_level:
            err(f"level {n}: {per_level.get(n, 0)} words, need >= {min_per_level}")
        if placement.get(n, 0) < min_placement:
            err(f"level {n}: {placement.get(n, 0)} placement-eligible words, need >= {min_placement}")
        elif placement.get(n, 0) < warn_placement:
            warnings.append(f"level {n}: only {placement.get(n, 0)} placement-eligible words (recommended >= {warn_placement})")
    return errors


def check_reproducible(
    dataset_path: Path,
    fixture_path: Path,
    version: str,
    candidates_dir: Path = build_dataset.CANDIDATES_DIR,
    authored_dir: Path = build_dataset.AUTHORED_DIR,
) -> list[str]:
    """Rebuild from the inputs and byte-compare with the files on disk."""
    try:
        dataset, fixture = build_dataset.build(version, candidates_dir, authored_dir)
    except build_dataset.BuildError as e:
        return [f"rebuild failed: {e}"]
    errors = []
    for path, obj in ((dataset_path, dataset), (fixture_path, fixture)):
        expected = build_dataset.serialize(obj)
        actual = path.read_text(encoding="utf-8") if path.exists() else None
        if actual != expected:
            errors.append(f"{path} is not reproducible; run tools/wordlist/build_dataset.py --dataset-version {version}")
    return errors


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("path", nargs="?", type=Path, default=build_dataset.OUTPUT_PATH)
    ap.add_argument("--min-per-level", type=int, default=DEFAULT_MIN_PER_LEVEL, help="minimum words per level (default %(default)s)")
    ap.add_argument("--min-placement", type=int, default=DEFAULT_MIN_PLACEMENT, help="minimum placement-eligible words per level (default %(default)s)")
    ap.add_argument("--warn-placement", type=int, default=WARN_MIN_PLACEMENT, help="warn below this many placement-eligible words per level (default %(default)s)")
    ap.add_argument("--check-reproducible", action="store_true", help="rebuild and byte-compare words.json and the fixture")
    ap.add_argument("--fixture", type=Path, default=build_dataset.FIXTURE_PATH, help="fixture path for --check-reproducible")
    ap.add_argument("--candidates", type=Path, default=build_dataset.CANDIDATES_DIR)
    ap.add_argument("--authored", type=Path, default=build_dataset.AUTHORED_DIR)
    args = ap.parse_args(argv)

    try:
        data = json.loads(args.path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as e:
        print(f"error: cannot read {args.path}: {e}", file=sys.stderr)
        return 1
    warnings: list[str] = []
    errors = validate(data, args.min_per_level, args.min_placement, args.warn_placement, warnings)
    for w in warnings:
        print(f"warning: {w}", file=sys.stderr)
    if args.check_reproducible and isinstance(data, dict):
        errors += check_reproducible(
            args.path, args.fixture, str(data.get("datasetVersion")), args.candidates, args.authored
        )
    for e in errors:
        print(f"error: {e}", file=sys.stderr)
    if errors:
        print(f"{len(errors)} problem(s) in {args.path}", file=sys.stderr)
        return 1
    print(f"ok: {len(data['words'])} words in {args.path}", file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())
