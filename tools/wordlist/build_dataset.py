"""Build the app's bundled vocabulary dataset from candidates + authored content.

Usage::

    python -I tools/wordlist/build_dataset.py [--dataset-version YYYY.MM.DD]

Inputs
    * ``data/candidates/level-XX.jsonl`` from ``select_candidates.py``
      (frequency, part of speech, WordNet definitions, synonyms, IPA, forms).
    * ``data/authored/level-XX.jsonl``: one object per line written by
      curators::

        {"word": "...", "keep": true,
         "examples": [{"text": "...", "contexts": ["work", ...]}, ...],
         "usageTip": "...", "tags": ["work", "casual", ...],
         "definition": "optional override",
         "placementEligible": optional bool}

      Candidates flagged ``needsDefinitionOverride`` (every WordNet definition
      contains the headword) are skipped unless ``definition`` is authored.

Outputs
    * ``app/src/main/assets/vocabulary/words.json``: every authored word with
      ``keep: true``, sorted by level then word. A word demoted as a
      transparent derivative also carries ``frequencyLevel``, the level its
      Zipf value alone would give it. So does a spoken-register word
      (select_candidates rule 9, WORD-015); why a word moved is recorded in
      its candidate row (``derivedFrom``, ``registerLabel``), not here.
    * ``app/src/test/resources/vocabulary/words-fixture.json``: same schema,
      the first 10 placement-eligible words (alphabetical) of each level, for
      fast app unit tests.

The build is a pure function of its inputs and ``--dataset-version`` (never
the clock), so ``validate_dataset.py --check-reproducible`` can rebuild and
byte-compare.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import wordlist_lib as wl  # noqa: E402

SCHEMA_VERSION = 1
DATASET_VERSION = "2026.12.04"
LICENSE = "CC BY-SA 4.0"
FIXTURE_WORDS_PER_LEVEL = 10

CANDIDATES_DIR = wl.REPO_ROOT / "data" / "candidates"
AUTHORED_DIR = wl.REPO_ROOT / "data" / "authored"
OUTPUT_PATH = wl.REPO_ROOT / "app" / "src" / "main" / "assets" / "vocabulary" / "words.json"
FIXTURE_PATH = wl.REPO_ROOT / "app" / "src" / "test" / "resources" / "vocabulary" / "words-fixture.json"

ATTRIBUTION = [
    {
        "name": "wordfreq",
        "url": "https://github.com/rspeer/wordfreq",
        "license": "CC BY-SA 4.0",
        "note": "Word frequencies (Zipf scale, wordfreq 3.1.1 by Robyn Speer) used to assign levels.",
    },
    {
        "name": "Open English WordNet 2024",
        "url": "https://github.com/globalwordnet/english-wordnet",
        "license": "CC BY 4.0",
        "note": "Definitions, parts of speech, synonyms, word forms and pronunciations; some definitions edited.",
    },
    {
        "name": "Princeton WordNet 3.0",
        "url": "https://wordnet.princeton.edu/",
        "license": "WordNet 3.0 License",
        "note": "Open English WordNet is derived from Princeton WordNet. WordNet 3.0 Copyright 2006 by Princeton University.",
    },
    {
        "name": "English Wiktionary",
        "url": "https://en.wiktionary.org/",
        "license": "CC BY-SA 4.0",
        "note": "Informal, colloquial and slang labels, extracted by Kaikki.org (wiktextract), used to move spoken words to easier levels.",
    },
]


class BuildError(Exception):
    pass


def read_jsonl(path: Path) -> list[dict]:
    rows = []
    with open(path, encoding="utf-8") as fh:
        for n, line in enumerate(fh, 1):
            line = line.strip()
            if not line:
                continue
            try:
                rows.append(json.loads(line))
            except json.JSONDecodeError as e:
                raise BuildError(f"{path}:{n}: invalid JSON: {e}") from e
    return rows


def load_candidates(candidates_dir: Path) -> dict[str, dict]:
    by_word: dict[str, dict] = {}
    for path in sorted(candidates_dir.glob("level-*.jsonl")):
        for row in read_jsonl(path):
            by_word[row["word"]] = row
    return by_word


def word_record(cand: dict, authored: dict) -> dict:
    """Merge one candidate with its authored row into the published shape."""
    definition = authored.get("definition") or cand["definition"]
    placement = authored.get("placementEligible")
    if placement is None:
        placement = wl.default_placement_eligible(cand["synsetCount"], definition)
    rec = {
        "id": cand["word"],
        "word": cand["word"],
        "level": cand["level"],
        "zipf": cand["zipf"],
    }
    # A transparent derivative or a spoken-register word sits below the level
    # its Zipf gives it (select_candidates rules 8 and 9); the frequency level is kept so the band
    # check still holds.
    freq_level = cand.get("frequencyLevel", cand["level"])
    if freq_level != cand["level"]:
        rec["frequencyLevel"] = freq_level
    rec["pos"] = cand["pos"]
    if cand.get("ipa"):
        rec["ipa"] = cand["ipa"]
    rec.update(
        {
            "definition": definition,
            "otherDefinitions": list(cand.get("otherDefinitions", [])),
            "examples": [
                {"text": ex["text"], "contexts": list(ex.get("contexts", []))} for ex in authored.get("examples", [])
            ],
            "usageTip": authored.get("usageTip", ""),
            "synonyms": list(cand.get("synonyms", [])),
            "forms": list(cand.get("forms", [])),
            "tags": list(authored.get("tags", [])),
            "placementEligible": bool(placement),
        }
    )
    return rec


def build(
    dataset_version: str = DATASET_VERSION,
    candidates_dir: Path = CANDIDATES_DIR,
    authored_dir: Path = AUTHORED_DIR,
) -> tuple[dict, dict]:
    """Return (dataset, fixture) dicts. Raises BuildError on bad input."""
    candidates = load_candidates(candidates_dir)
    levels = wl.load_levels()
    tags = wl.load_tags()

    words: list[dict] = []
    skipped: list[str] = []
    seen: dict[str, Path] = {}
    for path in sorted(authored_dir.glob("level-*.jsonl")):
        for row in read_jsonl(path):
            w = row.get("word")
            if not isinstance(w, str):
                raise BuildError(f"{path}: row without a word: {row!r}")
            if w in seen:
                raise BuildError(f"{path}: '{w}' already authored in {seen[w]}")
            seen[w] = path
            if not row.get("keep", False):
                continue
            cand = candidates.get(w)
            if cand is None:
                raise BuildError(f"{path}: '{w}' is not in data/candidates; re-run select_candidates.py")
            if not (row.get("definition") or cand.get("definition")):
                # Every OEWN definition uses the headword; an authored override is required.
                skipped.append(w)
                continue
            words.append(word_record(cand, row))
    words.sort(key=lambda r: (r["level"], r["word"]))

    def dataset(word_list: list[dict]) -> dict:
        return {
            "schemaVersion": SCHEMA_VERSION,
            "datasetVersion": dataset_version,
            "license": LICENSE,
            "attribution": ATTRIBUTION,
            "levels": [
                {k: lv[k] for k in ("level", "name", "cefr", "zipfMin", "zipfMax")} for lv in levels
            ],
            "tags": [{k: t[k] for k in ("id", "label", "group")} for t in tags],
            "words": word_list,
        }

    fixture_words: list[dict] = []
    for lv in levels:
        eligible = [w for w in words if w["level"] == lv["level"] and w["placementEligible"]]
        fixture_words.extend(eligible[:FIXTURE_WORDS_PER_LEVEL])
    if skipped:
        print(f"warning: skipped {len(skipped)} word(s) needing a definition override: {', '.join(sorted(skipped))}", file=sys.stderr)
    return dataset(words), dataset(fixture_words)


def serialize(obj: dict) -> str:
    """Compact, deterministic JSON (insertion-ordered keys, UTF-8, trailing newline)."""
    return json.dumps(obj, ensure_ascii=False, separators=(",", ":")) + "\n"


def write(path: Path, obj: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as fh:
        fh.write(serialize(obj))


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("--dataset-version", default=DATASET_VERSION, help="YYYY.MM.DD (default: %(default)s)")
    ap.add_argument("--candidates", type=Path, default=CANDIDATES_DIR)
    ap.add_argument("--authored", type=Path, default=AUTHORED_DIR)
    ap.add_argument("--out", type=Path, default=OUTPUT_PATH)
    ap.add_argument("--fixture-out", type=Path, default=FIXTURE_PATH)
    args = ap.parse_args(argv)
    if not re.fullmatch(r"\d{4}\.\d{2}\.\d{2}", args.dataset_version):
        ap.error("--dataset-version must look like YYYY.MM.DD")
    try:
        dataset, fixture = build(args.dataset_version, args.candidates, args.authored)
    except BuildError as e:
        print(f"error: {e}", file=sys.stderr)
        return 1
    write(args.out, dataset)
    write(args.fixture_out, fixture)
    counts = {}
    for w in dataset["words"]:
        counts[w["level"]] = counts.get(w["level"], 0) + 1
    print(f"wrote {len(dataset['words'])} words {dict(sorted(counts.items()))} -> {args.out}", file=sys.stderr)
    print(f"wrote {len(fixture['words'])} fixture words -> {args.fixture_out}", file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())
