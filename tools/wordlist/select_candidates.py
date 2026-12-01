"""Select level-banded vocabulary candidates from Open English WordNet + wordfreq.

Usage::

    python -I tools/wordlist/select_candidates.py [--oewn PATH] [--out DIR]

Inputs
    * Open English WordNet 2024 (LMF XML, gzip), fetched by ``fetch_sources.sh``
      into ``tools/wordlist/.cache/``. CC BY 4.0.
    * ``wordfreq`` 3.1.1 English Zipf frequencies. Data CC BY-SA 4.0.

Output
    ``data/candidates/level-XX.jsonl``: one JSON object per line, sorted by
    curation score (best first). These are *suggestions* for curators who then
    write ``data/authored/level-XX.jsonl``; ``build_dataset.py`` merges both.

Selection rules (all deterministic; ties break on the word itself)
    1. Lemmas only: lowercase, letters only, length >= 3, POS n/v/a/s/r with
       satellite adjectives (s) merged into adjectives (a). Capitalised lemmas
       (proper nouns) never match. Closed-class words (modals, pronouns,
       determiners, prepositions, conjunctions) are skipped because their
       surface frequency comes from the function-word use, not the WordNet
       sense ("can" the container).
    2. Inflection cover: a POS is dropped when the word is a regular or
       OEWN-listed irregular inflection of a *different* lemma with that same
       POS ("glasses" noun -> plural of "glass"). The whole word is dropped
       when it is an irregular form of a different lemma that is at least
       about as frequent ("saw" <- "see", "felt" <- "feel"), since its Zipf
       value then measures the inflection, not this lemma.
    3. Technical vocabulary: words whose senses are *all* in
       noun.animal / noun.plant / noun.substance are dropped (taxonomy and
       chemistry). noun.body and noun.food are kept: they matter in everyday
       talk. Other concrete lexfiles are only penalised in the score.
    4. Offensive words: dropped when any sense definition carries an
       offensive/vulgar/obscene/derogatory/disparaging/slur usage label
       (``wordlist_lib.is_offensive_definition``) or the word is listed in
       ``blocklist.txt``.
    5. Level = Zipf band from ``levels.json``; Zipf < 1.4 is dropped.
    6. Primary POS = POS with most senses (tie: n, v, a, r). Primary sense =
       its first sense in OEWN order whose definition does not contain the
       headword or an inflection of it (falling back through later senses and
       POS). Circular definitions are never emitted; if all are circular the
       candidate gets ``definition: null`` + ``needsDefinitionOverride`` and
       ``build_dataset.py`` drops it unless an authored definition exists.
    7. Score = conversational usefulness (see ``score_candidate``); top 300 per
       level (150 for L1 and L2, which mainly feed the placement test), with a
       part-of-speech mix (``POS_MIX``: 40% adjectives, 30% verbs, 25% nouns,
       5% adverbs; shortfalls filled by score).
"""

from __future__ import annotations

import argparse
import gzip
import json
import re
import sys
import time
import xml.etree.ElementTree as ET
from collections import defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import wordlist_lib as wl  # noqa: E402

DEFAULT_OEWN = wl.HERE / ".cache" / "english-wordnet-2024.xml.gz"
DEFAULT_OUT = wl.REPO_ROOT / "data" / "candidates"

POS_ORDER = ("n", "v", "a", "r")
PER_LEVEL_DEFAULT = 300
PER_LEVEL_OVERRIDES = {1: 150, 2: 150}
# Share of each level's slots reserved per part of speech (rest filled by score).
POS_MIX = {"adjective": 0.40, "verb": 0.30, "noun": 0.25, "adverb": 0.05}
SYNONYM_MIN_ZIPF = 2.0
MAX_SYNONYMS = 5
MAX_OTHER_DEFS = 2
MAX_WORDNET_EXAMPLES = 3

TECHNICAL_LEXFILES = frozenset({"noun.animal", "noun.plant", "noun.substance"})
CONCRETE_LEXFILES = frozenset(
    {"noun.animal", "noun.plant", "noun.substance", "noun.artifact", "noun.object", "noun.body", "noun.food"}
)

# Closed-class words that WordNet happens to list as nouns/verbs/adverbs.
FUNCTION_WORDS = frozenset(
    """
    about above across after again against all also although among and any are because been before behind
    below beneath beside besides between beyond both but can could did does doing done down during each
    either else ever every few for from had has have having her here hers herself him himself his how
    into its itself many may might mine more most much must neither nor not now off once one only onto
    other our ours out over own per same shall she should since some such than that the their theirs them
    then there these they this those though through thus till too toward towards under unless until upon
    very was were what whatever when where whether which while who whom whose why will with within without
    would yet you your yours
    """.split()
)

# Conversational-usefulness weight per lexfile (higher = more useful in talk).
LEXFILE_WEIGHT = {
    "adj.all": 3.0, "adj.ppl": 2.0, "adj.pert": 0.5, "adv.all": 2.0,
    "verb.communication": 3.0, "verb.social": 3.0, "verb.emotion": 3.0, "verb.cognition": 2.5,
    "verb.perception": 2.0, "verb.change": 2.0, "verb.stative": 2.0, "verb.possession": 2.0,
    "verb.motion": 1.5, "verb.competition": 1.5, "verb.creation": 1.5, "verb.consumption": 1.5,
    "verb.contact": 1.0, "verb.body": 1.0, "verb.weather": 0.5,
    "noun.feeling": 3.0, "noun.act": 2.5, "noun.attribute": 2.5, "noun.communication": 2.5,
    "noun.cognition": 2.5, "noun.state": 2.5, "noun.motive": 2.5,
    "noun.event": 1.5, "noun.time": 1.5, "noun.relation": 1.5,
    "noun.person": 1.0, "noun.possession": 1.0, "noun.group": 1.0,
    "noun.food": 0.75, "noun.body": 0.5, "noun.quantity": 0.5, "noun.Tops": 0.5, "noun.shape": 0.5,
    "noun.phenomenon": 0.5, "noun.process": 0.5, "noun.location": 0.5, "noun.artifact": 0.25,
    "noun.object": 0.0, "noun.animal": -1.0, "noun.plant": -1.0, "noun.substance": -1.0,
}

CANDIDATE_RE = re.compile(r"^[a-z]{3,}$")
SYNONYM_RE = re.compile(r"^[a-z][a-z \-]*[a-z]$")


# --------------------------------------------------------------------------
# OEWN parsing
# --------------------------------------------------------------------------


def norm_pos(pos: str) -> str:
    return "a" if pos == "s" else pos


def parse_oewn(path: Path) -> tuple[list[dict], dict[str, dict]]:
    """Stream-parse an OEWN LMF XML(.gz) file.

    Returns (entries, synsets). Entries keep document order. The parser only
    reads elements and attributes; expat does not fetch the external DTD.
    """
    entries: list[dict] = []
    synsets: dict[str, dict] = {}
    opener = gzip.open if str(path).endswith(".gz") else open
    with opener(path, "rb") as fh:
        for _event, el in ET.iterparse(fh, events=("end",)):
            tag = el.tag
            if tag == "LexicalEntry":
                lemma = el.find("Lemma")
                prons = [(p.get("variety") or "", (p.text or "").strip()) for p in lemma.findall("Pronunciation")]
                entries.append(
                    {
                        "id": el.get("id"),
                        "lemma": lemma.get("writtenForm"),
                        "pos": norm_pos(lemma.get("partOfSpeech")),
                        "prons": prons,
                        "forms": [f.get("writtenForm") for f in el.findall("Form")],
                        "senses": [s.get("synset") for s in el.findall("Sense")],
                    }
                )
                el.clear()
            elif tag == "Synset":
                synsets[el.get("id")] = {
                    "lexfile": el.get("lexfile"),
                    "definitions": [(d.text or "").strip() for d in el.findall("Definition")],
                    "examples": [(e.text or "").strip() for e in el.findall("Example")],
                    "members": (el.get("members") or "").split(),
                }
                el.clear()
    return entries, synsets


def check_lexicon_version(path: Path, expected: str = "2024") -> None:
    """Fail fast if the file is not the expected OEWN edition."""
    opener = gzip.open if str(path).endswith(".gz") else open
    with opener(path, "rt", encoding="utf-8") as fh:
        head = fh.read(4096)
    m = re.search(r'<Lexicon[^>]*\bversion="([^"]+)"', head)
    if not m or m.group(1) != expected:
        raise SystemExit(f"{path}: expected OEWN version {expected}, found {m.group(1) if m else 'unknown'}")


# --------------------------------------------------------------------------
# Candidate construction
# --------------------------------------------------------------------------


def pick_ipa(prons: list[tuple[str, str]]) -> str | None:
    """Prefer US, then unlabelled, then GB, then any other variety."""
    rank = {"US": 0, "": 1, "GB": 2}
    best = sorted((rank.get(v, 3), i, t) for i, (v, t) in enumerate(prons) if t)
    return best[0][2] if best else None


def score_candidate(c: dict, level_min: float) -> float:
    """Conversational-usefulness score used to rank candidates within a level.

    + weight of the primary sense's lexfile (adjectives, social/communication/
      emotion verbs and abstract nouns score highest)
    + half the mean weight over the first 10 senses
    - 0.3 per concrete/taxonomic sense (capped at 2.0): "very many technical senses"
    + up to 0.5 for being higher in the Zipf band
    + 0.3 if WordNet has an example sentence that uses the word
    + 0.75 if the word is a fair placement item (unambiguous definition)
    - 2.0 per frequency caveat (Zipf inflated by a verb form or proper noun)
    - 1.0 if every definition uses the headword (needs an authored override)
    """
    lexfiles = c["_senseLexfiles"]
    primary = LEXFILE_WEIGHT.get(c["_primaryLexfile"], 0.0)
    head = lexfiles[:10]
    mean = sum(LEXFILE_WEIGHT.get(lf, 0.0) for lf in head) / len(head)
    concrete = min(2.0, 0.3 * sum(1 for lf in lexfiles if lf in CONCRETE_LEXFILES))
    band = min(1.0, max(0.0, (c["zipf"] - level_min) / 0.4)) * 0.5
    examples = 0.3 if c["wordnetExamples"] else 0.0
    placement = 0.75 if c["placementEligible"] else 0.0
    caveats = 2.0 * len(c["frequencyCaveats"])
    override = 1.0 if c["needsDefinitionOverride"] else 0.0
    return round(primary + 0.5 * mean - concrete + band + examples + placement - caveats - override, 4)


def build_candidates(entries: list[dict], synsets: dict[str, dict], zipf_fn, levels: list[dict], blocklist: set[str]):
    """Return (candidates_by_level, stats). ``zipf_fn(word) -> float``."""
    entry_by_id = {e["id"]: e for e in entries}
    lemma_pos: dict[str, set[str]] = defaultdict(set)
    by_word: dict[str, list[dict]] = defaultdict(list)
    irregular_of: dict[str, list[tuple[str, str]]] = defaultdict(list)  # form -> [(base, pos)]
    for e in entries:
        lemma_pos[e["lemma"]].add(e["pos"])
        by_word[e["lemma"]].append(e)
        for f in e["forms"]:
            irregular_of[f].append((e["lemma"], e["pos"]))

    # Regular inflection index: form -> {(base, pos)}; only for plausible bases.
    regular_of: dict[str, set[tuple[str, str]]] = defaultdict(set)
    for lemma, poses in lemma_pos.items():
        if not CANDIDATE_RE.match(lemma):
            continue
        for pos in poses:
            if pos in ("n", "v", "a"):
                for form in wl.inflections(lemma, pos):
                    regular_of[form].add((lemma, pos))

    # Lowercased spellings of capitalised lemmas ("August", "Pacific").
    capitalised = {lm.lower() for lm in lemma_pos if lm != lm.lower() and lm.isalpha()}

    zipf_cache: dict[str, float] = {}

    def zipf(w: str) -> float:
        if w not in zipf_cache:
            zipf_cache[w] = float(zipf_fn(w))
        return zipf_cache[w]

    stats = defaultdict(int)
    level_min = {lv["level"]: lv["zipfMin"] for lv in levels}
    by_level: dict[int, list[dict]] = defaultdict(list)

    for word in sorted(by_word):
        if not CANDIDATE_RE.match(word):
            continue
        stats["lemmas_considered"] += 1
        if word in FUNCTION_WORDS:
            stats["drop_function_word"] += 1
            continue
        if wl.is_blocked(word, blocklist):
            stats["drop_blocklist"] += 1
            continue
        word_entries = by_word[word]
        all_defs = [d for e in word_entries for sid in e["senses"] for d in synsets[sid]["definitions"]]
        if any(wl.is_offensive_definition(d) for d in all_defs):
            stats["drop_offensive_definition"] += 1
            continue

        z = zipf(word)
        level = wl.level_for_zipf(z, levels)
        if level is None:
            stats["drop_low_frequency"] += 1
            continue

        # A POS is "covered" when the word is an inflection of another lemma
        # with that POS ("glasses" n <- "glass" n, "found" v <- "find" v).
        irr_bases = [(b, p) for b, p in irregular_of.get(word, []) if b != word]
        reg_bases = [(b, p) for b, p in regular_of.get(word, ()) if b != word and zipf(b) >= 2.0]
        covered = {p for _b, p in irr_bases + reg_bases}
        senses_by_pos: dict[str, list[str]] = defaultdict(list)
        for e in word_entries:
            if e["pos"] in covered:
                continue
            for sid in e["senses"]:
                if sid not in senses_by_pos[e["pos"]]:
                    senses_by_pos[e["pos"]].append(sid)
        if not senses_by_pos:
            stats["drop_inflection_of_other_lemma"] += 1
            continue
        # Irregular form of a different, about-as-frequent lemma: Zipf measures
        # the inflection ("saw" <- "see", "felt" <- "feel"), so drop the word,
        # unless it is participle-shaped or has adjective senses ("broken",
        # "drunk", "swimming"), which are real words learners use.
        if (
            any(zipf(b) >= z - 0.3 for b, _ in irr_bases)
            and not word.endswith(("ing", "ed", "en"))
            and "a" not in senses_by_pos
        ):
            stats["drop_irregular_inflection"] += 1
            continue

        # Frequency caveats: the Zipf value is inflated by another use of the
        # same spelling, so the word is penalised in the score and flagged.
        caveats: list[str] = []
        # Past forms are flagged when the verb is nearly as frequent; -ing forms
        # only when the verb is clearly more frequent, since gerunds and -ing
        # adjectives are often words in their own right ("interesting").
        margin = 0.2 if word.endswith("ing") else -0.5
        verb_bases = sorted({b for b, p in irr_bases + reg_bases if p == "v" and zipf(b) >= z + margin})
        if verb_bases:
            caveats.append("verb-form-of:" + verb_bases[0])
        if word in capitalised:
            caveats.append("proper-noun-homograph")

        pos_order = sorted(senses_by_pos, key=lambda p: (-len(senses_by_pos[p]), POS_ORDER.index(p)))
        ordered = [sid for p in pos_order for sid in senses_by_pos[p]]
        sense_lexfiles = [synsets[sid]["lexfile"] for sid in ordered]
        if all(lf in TECHNICAL_LEXFILES for lf in sense_lexfiles):
            stats["drop_technical"] += 1
            continue

        forms = sorted({f for e in word_entries if e["pos"] not in covered for f in e["forms"]})

        # Primary sense: first sense (most frequent POS first, OEWN order) whose
        # definition does not use the headword. If every definition is
        # circular, keep the first sense and flag it: the word then needs an
        # authored definition override or build_dataset.py excludes it.
        sense_pos = {sid: p for p in pos_order for sid in senses_by_pos[p]}
        first_defs = {sid: (synsets[sid]["definitions"] or [""])[0] for sid in ordered}
        if not first_defs[ordered[0]]:
            stats["drop_no_definition"] += 1
            continue
        clean = [sid for sid in ordered if first_defs[sid] and not wl.mentions_headword(first_defs[sid], word, forms)]
        primary_sid = clean[0] if clean else ordered[0]
        primary_pos = sense_pos[primary_sid]
        primary = synsets[primary_sid]
        definition = first_defs[primary_sid] if clean else None
        if primary_sid != ordered[0]:
            stats["primary_sense_fallback"] += 1
        if definition is None:
            stats["needs_definition_override"] += 1

        other_defs: list[str] = []
        for sid in clean:
            d = first_defs[sid]
            if sid != primary_sid and d != definition and d not in other_defs:
                other_defs.append(d)
            if len(other_defs) >= MAX_OTHER_DEFS:
                break

        examples: list[str] = []
        for sid in [primary_sid] + [x for x in senses_by_pos[primary_pos] if x != primary_sid]:
            for ex in synsets[sid]["examples"]:
                if ex not in examples and wl.text_uses_word(ex, word, forms):
                    examples.append(ex)
        examples = examples[:MAX_WORDNET_EXAMPLES]

        synonyms: list[str] = []
        for mid in primary["members"]:
            m = entry_by_id.get(mid)
            if not m:
                continue
            s = m["lemma"]
            if s != word and s not in synonyms and SYNONYM_RE.match(s) and zipf(s) >= SYNONYM_MIN_ZIPF:
                synonyms.append(s)
        synonyms = synonyms[:MAX_SYNONYMS]

        prim_entry = next(e for e in word_entries if e["pos"] == primary_pos)
        ipa = pick_ipa(prim_entry["prons"]) or next(
            (pick_ipa(e["prons"]) for e in word_entries if pick_ipa(e["prons"])), None
        )
        lexfiles = list(dict.fromkeys(sense_lexfiles))
        pos_name = {"n": "noun", "v": "verb", "a": "adjective", "r": "adverb"}

        cand = {
            "word": word,
            "level": level,
            "zipf": round(z, 2),
            "pos": pos_name[primary_pos],
            "otherPos": [pos_name[p] for p in pos_order if p != primary_pos],
            "ipa": ipa,
            "definition": definition,
            "needsDefinitionOverride": definition is None,
            "oewnDefinition": first_defs[primary_sid],
            "otherDefinitions": other_defs,
            "wordnetExamples": examples,
            "synonyms": synonyms,
            "forms": forms,
            "lexfiles": lexfiles,
            "synsetCount": len(ordered),
            "placementEligible": definition is not None and wl.default_placement_eligible(len(ordered), definition),
            "suggestedTags": wl.suggest_tags(z, primary["lexfile"], lexfiles, [first_defs[primary_sid]] + other_defs),
            "frequencyCaveats": caveats,
            "_primaryLexfile": primary["lexfile"],
            "_senseLexfiles": sense_lexfiles,
        }
        cand["score"] = score_candidate(cand, level_min[level])
        del cand["_primaryLexfile"], cand["_senseLexfiles"]
        by_level[level].append(cand)
        stats["eligible"] += 1

    return by_level, dict(stats)


def select_top(by_level: dict[int, list[dict]], pos_mix: dict[str, float] | None = None) -> dict[int, list[dict]]:
    """Pick the best candidates per level with a part-of-speech mix.

    Scores alone favour adjectives (few, clean senses), so each POS first gets
    its quota of the level's slots (``POS_MIX``), best score first; unused
    slots are then filled from the best remaining candidates of any POS.
    Output is sorted by score, ties broken by word.
    """
    pos_mix = POS_MIX if pos_mix is None else pos_mix
    key = lambda c: (-c["score"], c["word"])  # noqa: E731
    out = {}
    for level, cands in by_level.items():
        limit = PER_LEVEL_OVERRIDES.get(level, PER_LEVEL_DEFAULT)
        ranked = sorted(cands, key=key)
        chosen: list[dict] = []
        for pos, share in pos_mix.items():
            chosen += [c for c in ranked if c["pos"] == pos][: int(limit * share)]
        picked = {c["word"] for c in chosen}
        chosen += [c for c in ranked if c["word"] not in picked][: limit - len(chosen)]
        out[level] = sorted(chosen, key=key)
    return out


def write_jsonl(path: Path, rows: list[dict]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as fh:
        for r in rows:
            fh.write(json.dumps(r, ensure_ascii=False, separators=(",", ":")) + "\n")


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("--oewn", type=Path, default=DEFAULT_OEWN, help="OEWN 2024 LMF XML(.gz)")
    ap.add_argument("--out", type=Path, default=DEFAULT_OUT, help="output directory for level-XX.jsonl")
    args = ap.parse_args(argv)

    from wordfreq import zipf_frequency  # imported lazily so tests need no wordfreq data

    t0 = time.monotonic()
    check_lexicon_version(args.oewn)
    entries, synsets = parse_oewn(args.oewn)
    t1 = time.monotonic()
    levels = wl.load_levels()
    by_level, stats = build_candidates(
        entries, synsets, lambda w: zipf_frequency(w, "en"), levels, wl.load_blocklist()
    )
    selected = select_top(by_level)
    for lv in levels:
        n = lv["level"]
        write_jsonl(args.out / f"level-{n:02d}.jsonl", selected.get(n, []))
    t2 = time.monotonic()

    for k in sorted(stats):
        print(f"{k}: {stats[k]}", file=sys.stderr)
    for lv in levels:
        n = lv["level"]
        rows = selected.get(n, [])
        pe = sum(1 for r in rows if r["placementEligible"])
        print(f"L{n:<2} pool={len(by_level.get(n, [])):5d} selected={len(rows):3d} placementEligible={pe}", file=sys.stderr)
    print(f"parse {t1 - t0:.1f}s, select {t2 - t1:.1f}s, total {t2 - t0:.1f}s", file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())
