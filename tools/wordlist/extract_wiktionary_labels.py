"""Extract English Wiktionary register labels for the word-list pipeline.

Usage::

    python -I tools/wordlist/extract_wiktionary_labels.py KAIKKI_JSONL[.gz] \\
        --source-url URL --retrieved YYYY-MM-DD [--oewn PATH] [--out PATH]

Input
    The Kaikki.org wiktextract extract of English Wiktionary (one JSON object
    per line, gzip or plain), CC BY-SA 4.0. It is several gigabytes and is
    only ever downloaded by ``.github/workflows/extract-wiktionary-labels.yml``.

Output
    ``data/wiktionary-labels.tsv``: a small, committed, pinned input of
    ``select_candidates.py`` (rule 9, WORD-015). Header lines start with ``#``
    and record the source URL, the retrieval date, the SHA-256 and size of the
    file read, and the licence. Then one tab-separated row per sense::

        word  pos  sense  labels  gloss

    ``pos`` is noun/verb/adjective/adverb, ``sense`` the sense's number among
    the word's senses of that part of speech (from 1, Wiktionary order),
    ``labels`` the register labels it carries (comma-separated, possibly
    empty) and ``gloss`` its gloss, cut to ``MAX_GLOSS`` characters.

What is kept (so the file stays small)
    * English entries (``lang_code`` ``en``) of a noun, verb, adjective or
      adverb whose word is candidate-shaped (lowercase letters, length >= 3)
      and, when ``--oewn`` is given, an Open English WordNet lemma;
    * whose wordfreq Zipf is at least the floor of the hardest level and
      below level 1's floor (a level-1 word cannot move easier);
    * and only word + part-of-speech groups where at least one sense carries
      a label in ``STORED_LABELS``. Every sense of such a group is written,
      labelled or not, so the matching and the majority of rule 9 see them all.
    * Senses that only point at another entry (form-of, alt-of) or have no
      gloss are skipped and do not count.

The output is a pure function of the input file, the OEWN lemmas, the
wordfreq version and the header arguments.
"""

from __future__ import annotations

import argparse
import gzip
import hashlib
import json
import re
import sys
from collections import defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import wordlist_lib as wl  # noqa: E402

DEFAULT_OUT = wl.REPO_ROOT / "data" / "wiktionary-labels.tsv"
DEFAULT_OEWN = wl.HERE / ".cache" / "english-wordnet-2024.xml.gz"

# Labels written to the file. Only wl.REGISTER_EASIER_LABELS move words (WORD-015);
# the rest are kept for later use and move nothing.
STORED_LABELS = ("informal", "colloquial", "slang", "formal", "literary", "archaic", "dated")
POS_MAP = {"noun": "noun", "verb": "verb", "adj": "adjective", "adv": "adverb"}
SKIP_SENSE_TAGS = frozenset({"form-of", "alt-of", "no-gloss", "abbreviation-of"})
MAX_GLOSS = 160
WORD_RE = re.compile(r"^[a-z]{3,}$")
LEADING_QUALIFIER_RE = re.compile(r"^\(([^()]*)\)")


def open_maybe_gzip(path: Path):
    """Open ``path`` as text, gunzipping when it starts with the gzip magic bytes."""
    with open(path, "rb") as fh:
        magic = fh.read(2)
    if magic == b"\x1f\x8b":
        return gzip.open(path, "rt", encoding="utf-8")
    return open(path, encoding="utf-8")


def file_digest(path: Path) -> tuple[str, int]:
    h = hashlib.sha256()
    size = 0
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            h.update(chunk)
            size += len(chunk)
    return h.hexdigest(), size


def sense_labels(sense: dict) -> list[str]:
    """The STORED_LABELS a wiktextract sense carries, in STORED_LABELS order.

    Read from its normalised ``tags``, its ``raw_tags`` and a leading
    parenthesised qualifier of its ``raw_glosses`` ("(informal, US) To ...")."""
    found: set[str] = set()
    words: list[str] = []
    for key in ("tags", "raw_tags"):
        words += [str(t) for t in sense.get(key) or []]
    for raw in sense.get("raw_glosses") or []:
        m = LEADING_QUALIFIER_RE.match(str(raw).strip())
        if m:
            words += re.split(r"[,;]", m.group(1))
    for w in words:
        w = w.strip().lower()
        for label in STORED_LABELS:
            if w == label or w.split() and w.split()[-1] == label:  # "Internet slang", "US informal"
                found.add(label)
    return [lb for lb in STORED_LABELS if lb in found]


def sense_gloss(sense: dict) -> str | None:
    """The sense's own gloss (the last of ``glosses``: earlier ones are a parent sense's)."""
    glosses = [str(g).strip() for g in sense.get("glosses") or [] if str(g).strip()]
    if not glosses:
        return None
    gloss = re.sub(r"\s+", " ", glosses[-1])
    return gloss[:MAX_GLOSS]


def usable_sense(sense: dict) -> bool:
    tags = set(sense.get("tags") or [])
    if tags & SKIP_SENSE_TAGS or sense.get("form_of") or sense.get("alt_of"):
        return False
    return sense_gloss(sense) is not None


def extract(lines, zipf_fn, zipf_min: float, zipf_max: float, lemmas: set[str] | None = None) -> list[tuple]:
    """Return sorted rows ``(word, pos, sense, labels, gloss)`` from wiktextract JSON lines.

    ``zipf_fn(word)`` gives a word's Zipf; words outside ``[zipf_min, zipf_max)``
    are skipped, as are words not in ``lemmas`` when it is given."""
    senses: dict[tuple[str, str], list[tuple[list[str], str]]] = defaultdict(list)
    zipf_cache: dict[str, bool] = {}
    for line in lines:
        line = line.strip()
        if not line:
            continue
        entry = json.loads(line)
        if entry.get("lang_code") != "en":
            continue
        word = entry.get("word")
        pos = POS_MAP.get(entry.get("pos"))
        if pos is None or not isinstance(word, str) or not WORD_RE.match(word):
            continue
        if lemmas is not None and word not in lemmas:
            continue
        if word not in zipf_cache:
            z = float(zipf_fn(word))
            zipf_cache[word] = zipf_min <= z < zipf_max
        if not zipf_cache[word]:
            continue
        for sense in entry.get("senses") or []:
            if usable_sense(sense):
                senses[(word, pos)].append((sense_labels(sense), sense_gloss(sense)))
    rows = []
    for (word, pos), group in senses.items():
        if not any(labels for labels, _ in group):
            continue
        for n, (labels, gloss) in enumerate(group, 1):
            rows.append((word, pos, n, ",".join(labels), gloss))
    rows.sort(key=lambda r: (r[0], r[1], r[2]))
    return rows


def write_tsv(path: Path, rows: list[tuple], header: dict[str, str]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as fh:
        for k, v in header.items():
            fh.write(f"# {k}: {v}\n")
        fh.write("# columns: word\tpos\tsense\tlabels\tgloss\n")
        for word, pos, n, labels, gloss in rows:
            gloss = gloss.replace("\t", " ")
            fh.write(f"{word}\t{pos}\t{n}\t{labels}\t{gloss}\n")


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("input", type=Path, help="Kaikki.org English JSONL (gzip or plain)")
    ap.add_argument("--source-url", required=True)
    ap.add_argument("--retrieved", required=True, help="YYYY-MM-DD the file was downloaded")
    ap.add_argument("--oewn", type=Path, default=None, help="OEWN 2024 LMF XML(.gz); restricts to its lemmas")
    ap.add_argument("--out", type=Path, default=DEFAULT_OUT)
    args = ap.parse_args(argv)
    if not re.fullmatch(r"\d{4}-\d{2}-\d{2}", args.retrieved):
        ap.error("--retrieved must look like YYYY-MM-DD")

    from wordfreq import zipf_frequency  # imported lazily so tests need no wordfreq data

    levels = wl.load_levels()
    zipf_min = min(lv["zipfMin"] for lv in levels)
    zipf_max = next(lv["zipfMin"] for lv in levels if lv["level"] == 1)
    lemmas = None
    if args.oewn is not None:
        import select_candidates as sc

        entries, _synsets = sc.parse_oewn(args.oewn)
        lemmas = {e["lemma"] for e in entries}
    sha, size = file_digest(args.input)
    with open_maybe_gzip(args.input) as fh:
        rows = extract(fh, lambda w: zipf_frequency(w, "en"), zipf_min, zipf_max, lemmas)
    header = {
        "source": "English Wiktionary, via the Kaikki.org wiktextract English extract",
        "url": args.source_url,
        "retrieved": args.retrieved,
        "sha256": sha,
        "bytes": str(size),
        "license": "CC BY-SA 4.0 (https://creativecommons.org/licenses/by-sa/4.0/); Wiktionary contributors",
        "filter": f"OEWN lemmas, Zipf {zipf_min} to {zipf_max}, groups with a label in {','.join(STORED_LABELS)}",
    }
    write_tsv(args.out, rows, header)
    groups = len({(r[0], r[1]) for r in rows})
    print(f"wrote {len(rows)} senses of {groups} word/part-of-speech groups -> {args.out}", file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())
