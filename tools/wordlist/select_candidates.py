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
    5. Frequency level = Zipf band from ``levels.json``; Zipf < 1.0 (below
       wordfreq's list) is dropped.
    6. Primary POS = POS with most senses (tie: n, v, a, r). Primary sense =
       its first sense in OEWN order whose definition does not contain the
       headword or an inflection of it (falling back through later senses and
       POS). Circular definitions are never emitted; if all are circular the
       candidate gets ``definition: null`` + ``needsDefinitionOverride`` and
       ``build_dataset.py`` drops it unless an authored definition exists.
    7. Score = conversational usefulness (see ``score_candidate``); top
       ``PER_LEVEL_DEFAULT`` per level, more where ``PER_LEVEL_OVERRIDES`` says
       so (enough for 150 published words per level once writers drop the
       unsuitable ones), with a part-of-speech mix (``POS_MIX``: 40% adjectives,
       30% verbs, 25% nouns, 5% adverbs; shortfalls filled by score). Words
       already in ``data/authored/`` are always selected and count towards
       those slots (``select_top``).
    8. Level = frequency level, moved two levels easier for a transparent
       derivative of a much more common base, four when the base is very common
       (``transparent_base``, ``demotion_steps``), never below level 1:
       "dishearten" (Zipf 1.63, level 12) is built on "heart" (5.31) and lands
       on level 8. Candidates carry ``frequencyLevel`` and ``derivedFrom``
       ({base, affix, baseZipf} or null). Look-alikes listed in
       ``opaque_derivatives.txt`` are never demoted.
    9. Spoken-register words (WORD-015): a word that English Wiktionary labels
       informal, colloquial or slang in its primary sense moves
       ``REGISTER_STEPS`` (2) levels easier (``register_label``). The primary
       sense is the Wiktionary sense of the word's primary POS whose gloss best
       matches its primary OEWN definition (and synonyms), when one matches
       clearly (two shared content words, ``GLOSS_MATCH_MIN``, no tie); otherwise more than half of that
       POS's senses must carry such a label. It stacks with rule 8, but the
       total move is capped at ``MAX_TOTAL_STEPS`` (4) and never goes below
       level 1. Labels only ever move a word easier and never add or drop a
       candidate. Candidates carry ``registerLabel`` ({labels, match, gloss} or
       null). The labels are the pinned input ``data/wiktionary-labels.tsv``
       (``extract_wiktionary_labels.py``); formal, literary, archaic and dated
       labels in it move nothing.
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
DEFAULT_AUTHORED = wl.REPO_ROOT / "data" / "authored"
DEFAULT_LABELS = wl.REPO_ROOT / "data" / "wiktionary-labels.tsv"

POS_ORDER = ("n", "v", "a", "r")
PER_LEVEL_DEFAULT = 150
# Slots per level, authored words included. Splitting the old 0.4-wide bands
# left the harder half of each (levels 5, 7, 9, 11, 13) with few authored
# words, and writers drop more of the rarest words (archaic, technical,
# spelling variants), so those levels offer more candidates until each
# publishes at least 150 words (WORD-005). Levels whose authored words already
# exceed their slots keep all of them (pinned) and gain no new candidates.
# Levels 4 to 13 offer enough slots that, after writers' drops, each publishes
# about 300 words (issues #57, #58 and #59). Levels 14 and 15 offer their whole
# pool: most of their rarest words are technical, archaic or spelling variants,
# so even every suitable one falls short of 300.
PER_LEVEL_OVERRIDES = {4: 360, 5: 350, 6: 350, 7: 355, 8: 400, 9: 425, 10: 450, 11: 530, 12: 750, 13: 900, 14: 1850, 15: 1650}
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


# --------------------------------------------------------------------------
# Transparent derivatives (effective level)
# --------------------------------------------------------------------------

# A word is a transparent derivative when it is its base plus a productive
# affix (or two common words joined) and the base is much more common. Its
# Zipf frequency then over-rates its difficulty, so it is placed two levels
# easier, or four when the base is very common.
DERIVATIVE_MIN_GAP = 1.0        # base Zipf at least this much above the word's
DERIVATIVE_BASE_MIN_ZIPF = 2.5  # and at least this (level 8 or easier: a word adults know)
DERIVATIVE_VERY_COMMON_ZIPF = 4.5  # base this common: DEMOTION_VERY_COMMON levels easier
DEMOTION_DEFAULT = 2            # levels a transparent derivative moves down (0.4 Zipf in levels 4-15)
DEMOTION_VERY_COMMON = 4        # ... when its base is very common
COMPOUND_PART_MIN_ZIPF = 3.5    # both halves of a compound at least this common
MAX_DERIVATION_STEPS = 2        # fearfulness -> fearful -> fear

# Which parts of speech the word and its base must have for each affix
# (word POS, allowed base POS). Prefixes keep the POS of their base.
SAME_POS = None
AFFIX_POS: dict[str, tuple[frozenset[str], frozenset[str] | None]] = {
    "un-": (frozenset("nva"), SAME_POS), "dis-": (frozenset("nva"), SAME_POS),
    "mis-": (frozenset("nva"), SAME_POS), "re-": (frozenset("v"), SAME_POS),
    "over-": (frozenset("nva"), SAME_POS), "under-": (frozenset("nva"), SAME_POS),
    "out-": (frozenset("nva"), SAME_POS), "en-": (frozenset("v"), frozenset("na")),
    "-ness": (frozenset("n"), frozenset("a")), "-less": (frozenset("a"), frozenset("nv")),
    "-ful": (frozenset("a"), frozenset("nv")), "-ish": (frozenset("a"), frozenset("na")),
    "-ly": (frozenset("ra"), frozenset("an")), "-ment": (frozenset("n"), frozenset("v")),
    "-able": (frozenset("a"), frozenset("vn")), "-ity": (frozenset("n"), frozenset("a")),
    "-ize": (frozenset("v"), frozenset("na")), "-er": (frozenset("n"), frozenset("v")),
    "-en": (frozenset("v"), frozenset("na")),
}

# Affixes whose look-alikes are common ("repose" is not "pose" again, "liver"
# is not someone who lives, "entail" is not about a tail): a definition of the
# word's first (most common) definition must carry the affix's meaning or use
# the base itself.
AFFIX_GLOSS = {
    "re-": re.compile(r"\b(again|anew|once more)\b"),
    "en-": re.compile(r"\b(make|put|cause to)\b"),
    "-er": re.compile(r"\b(person|someone|somebody|one who|one that|whoever|device|machine)\b"),
}
# "-ly" making an adjective from a noun (friendly, cowardly) must mean "like a ...".
LY_ADJECTIVE_GLOSS = re.compile(r"\b(like|befitting|characteristic|typical|suitable|manner)\b")


def _uses_base(definitions: list[str], base: str) -> bool:
    """True when a definition uses ``base``, an inflection of it, or a word
    built on it ("not cheerful" uses "cheer")."""
    return any(wl.text_uses_word(d, base) for d in definitions)


def _step_ok(affix: str, word_pos: set[str], base: str, base_pos: set[str], definitions: list[str]) -> bool:
    """The part-of-speech and meaning checks for one derivation step.

    ``definitions`` are the derived word's, most common sense first."""
    allowed_word, allowed_base = AFFIX_POS[affix]
    if affix == "-ly":
        # An adverb from an adjective (sadly), or an adjective from a noun
        # that means "like a ..." (cowardly), never a look-alike (comely).
        if "r" in word_pos and "a" in base_pos:
            return True
        first = definitions[:1]
        return "a" in word_pos and "n" in base_pos and (
            _uses_base(first, base) or any(LY_ADJECTIVE_GLOSS.search(d.lower()) for d in first)
        )
    if not word_pos & allowed_word:
        return False
    if allowed_base is SAME_POS:
        if not word_pos & base_pos & allowed_word:
            return False
    elif not base_pos & allowed_base:
        return False
    gloss = AFFIX_GLOSS.get(affix)
    if gloss is not None:
        first = definitions[:1]
        return _uses_base(first, base) or any(gloss.search(d.lower()) for d in first)
    return True


def transparent_base(word, word_pos, zipf_fn, lemma_pos, definitions_of, opaque=frozenset()):
    """The most common base ``word`` is a transparent derivative of, or None.

    Returns ``{"base", "affix", "baseZipf"}``. ``word_pos`` is the word's set
    of POS letters, ``lemma_pos`` maps every WordNet lemma to its POS letters,
    ``definitions_of(w)`` returns a lemma's definitions and ``zipf_fn(w)`` its
    Zipf frequency. A base must be a WordNet lemma (lowercase, not a function
    word), pass the affix's POS and meaning checks, be at least
    DERIVATIVE_BASE_MIN_ZIPF and DERIVATIVE_MIN_GAP more common than the word.
    A derivation may take up to MAX_DERIVATION_STEPS steps (fearfulness ->
    fearful -> fear, dishearten -> hearten -> heart); the intermediate word need
    not be common. Compounds (barehanded, backdate) count when both halves are
    common lemmas; their base frequency is the rarer half's. Words listed in
    ``opaque`` (look-alikes such as "remiss") are never derivatives.
    """
    if word in opaque:
        return None
    z = zipf_fn(word)
    best = None

    def consider(base, affix, base_zipf):
        nonlocal best
        if base_zipf < DERIVATIVE_BASE_MIN_ZIPF or base_zipf < z + DERIVATIVE_MIN_GAP:
            return
        key = (-round(base_zipf, 2), base, affix)
        if best is None or key < best["_key"]:
            best = {"base": base, "affix": affix, "baseZipf": round(base_zipf, 2), "_key": key}

    def is_lemma(w):
        return w in lemma_pos and w not in FUNCTION_WORDS and CANDIDATE_RE.match(w)

    frontier = [(word, set(word_pos), definitions_of(word), [])]
    for _step in range(MAX_DERIVATION_STEPS):
        nxt = []
        for current, cur_pos, cur_defs, affixes in frontier:
            for base, affix in wl.derivation_bases(current):
                if base == word or not is_lemma(base) or base in opaque:
                    continue
                if not _step_ok(affix, cur_pos, base, lemma_pos[base], cur_defs):
                    continue
                chain = affixes + [affix]
                consider(base, "+".join(chain), zipf_fn(base))
                nxt.append((base, set(lemma_pos[base]), definitions_of(base), chain))
        frontier = nxt
    for a, b in wl.compound_splits(word):
        parts = [a, b]
        if not is_lemma(a):
            continue
        if not is_lemma(b):
            # "handed" in "barehanded": a noun plus -ed.
            stem = b[:-2] if b.endswith("ed") else None
            if not (stem and len(stem) >= 3 and is_lemma(stem) and "n" in lemma_pos[stem]):
                continue
            parts = [a, stem]
        za, zb = zipf_fn(parts[0]), zipf_fn(parts[1])
        if min(za, zb) >= COMPOUND_PART_MIN_ZIPF:
            consider(f"{parts[0]}+{parts[1]}", "compound", min(za, zb))
    if best is not None:
        del best["_key"]
    return best


def demotion_steps(base_zipf: float) -> int:
    """Levels a transparent derivative is moved down: 4 for a very common base, else 2.

    Two levels of the 15-level scale are 0.4 Zipf, one level of the old 12-level scale."""
    return DEMOTION_VERY_COMMON if base_zipf >= DERIVATIVE_VERY_COMMON_ZIPF else DEMOTION_DEFAULT


# --------------------------------------------------------------------------
# Spoken-register words (rule 9, WORD-015)
# --------------------------------------------------------------------------

REGISTER_EASIER_LABELS = frozenset({"informal", "colloquial", "slang"})
REGISTER_STEPS = 2       # levels a spoken-register word moves easier
MAX_TOTAL_STEPS = 4      # rules 8 and 9 together never move a word further (WORD-004 frequencyLevel bound)
GLOSS_MATCH_MIN = 0.25   # Dice overlap of content words for a gloss to match the primary definition
GLOSS_MATCH_MIN_SHARED = 2  # ... sharing at least this many content words (one shared word is chance)

GLOSS_STOPWORDS = frozenset(
    """
    a an the of to or and in on at by for from with as into onto about that which who whom whose this
    these those it its be is are was were been being have has had do does did not no one ones some any
    something someone somebody especially esp usually often very more most so such than other another
    used use also etc way manner state quality act
    """.split()
)


def _stem(tok: str) -> str:
    for suf in ("ing", "ed", "es", "ly", "s"):
        if tok.endswith(suf) and len(tok) - len(suf) >= 3:
            tok = tok[: -len(suf)]
            break
    return tok.rstrip("e")


def gloss_tokens(text: str, headword: str = "") -> set[str]:
    """Content-word stems of a definition or gloss (stopwords and the headword left out)."""
    toks = re.findall(r"[a-z]+", text.lower())
    return {_stem(t) for t in toks if len(t) >= 3 and t not in GLOSS_STOPWORDS and t != headword}


def _dice(a: set[str], b: set[str]) -> float:
    return 2 * len(a & b) / (len(a) + len(b)) if a and b else 0.0


def register_label(senses, definition: str, synonyms, word: str = ""):
    """Rule 9: the spoken-register labels of a word's primary sense, or None.

    ``senses`` are the word's Wiktionary senses for its primary POS, as
    ``(labels, gloss)`` pairs in Wiktionary order. Returns
    ``{"labels", "match", "gloss"}``: ``match`` is ``"sense"`` when one gloss
    matches ``definition`` (plus ``synonyms``) clearly (shares at least
    GLOSS_MATCH_MIN_SHARED content words, Dice at least GLOSS_MATCH_MIN, and
    scores higher than every other gloss) and carries an
    informal, colloquial or slang label, ``"majority"`` when none matches
    clearly and more than half of the senses carry one. Other labels never
    count. A clearly matched unlabelled sense means no move."""
    if not senses:
        return None
    target = gloss_tokens(definition, word)
    for syn in synonyms or []:
        target |= gloss_tokens(syn, word)
    scores = []
    for _labels, gloss in senses:
        toks = gloss_tokens(gloss, word)
        scores.append(_dice(target, toks) if len(target & toks) >= GLOSS_MATCH_MIN_SHARED else 0.0)
    best = max(scores)
    if best >= GLOSS_MATCH_MIN and scores.count(best) == 1:
        labels, gloss = senses[scores.index(best)]
        easier = sorted(REGISTER_EASIER_LABELS & set(labels))
        return {"labels": easier, "match": "sense", "gloss": gloss} if easier else None
    labelled = [set(labels) & REGISTER_EASIER_LABELS for labels, _gloss in senses]
    if 2 * sum(1 for lb in labelled if lb) > len(senses):
        return {"labels": sorted(set().union(*labelled)), "match": "majority", "gloss": None}
    return None


def level_steps(derived, register) -> int:
    """Levels a candidate moves easier under rules 8 and 9 together, capped at MAX_TOTAL_STEPS."""
    steps = demotion_steps(derived["baseZipf"]) if derived is not None else 0
    if register is not None:
        steps += REGISTER_STEPS
    return min(steps, MAX_TOTAL_STEPS)


def load_register_labels(path: Path = DEFAULT_LABELS) -> dict[tuple[str, str], list[tuple[tuple[str, ...], str]]]:
    """Read ``data/wiktionary-labels.tsv``: (word, pos) -> [(labels, gloss)] in sense order.

    A missing file means no labels (every word keeps its other levels)."""
    out: dict[tuple[str, str], list[tuple[tuple[str, ...], str]]] = defaultdict(list)
    if not Path(path).is_file():
        return {}
    with open(path, encoding="utf-8") as fh:
        for line in fh:
            line = line.rstrip("\n")
            if not line or line.startswith("#"):
                continue
            word, pos, _n, labels, gloss = line.split("\t", 4)
            out[(word, pos)].append((tuple(lb for lb in labels.split(",") if lb), gloss))
    return dict(out)


def build_candidates(
    entries: list[dict],
    synsets: dict[str, dict],
    zipf_fn,
    levels: list[dict],
    blocklist: set[str],
    opaque: frozenset[str] | set[str] = frozenset(),
    register_labels: dict | None = None,
):
    """Return (candidates_by_level, stats). ``zipf_fn(word) -> float``.

    ``opaque`` lists words that look like derivatives but are not
    (``opaque_derivatives.txt``); they keep their frequency level.
    ``register_labels`` is ``load_register_labels()``'s map (rule 9)."""
    register_labels = register_labels or {}
    entry_by_id = {e["id"]: e for e in entries}
    lemma_pos: dict[str, set[str]] = defaultdict(set)
    by_word: dict[str, list[dict]] = defaultdict(list)
    irregular_of: dict[str, list[tuple[str, str]]] = defaultdict(list)  # form -> [(base, pos)]
    defs_by_lemma: dict[str, list[str]] = defaultdict(list)  # first definition per sense, OEWN order
    for e in entries:
        lemma_pos[e["lemma"]].add(e["pos"])
        by_word[e["lemma"]].append(e)
        for f in e["forms"]:
            irregular_of[f].append((e["lemma"], e["pos"]))
        for sid in e["senses"]:
            d = synsets[sid]["definitions"] if sid in synsets else []
            if d and d[0]:
                defs_by_lemma[e["lemma"]].append(d[0])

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
        zipf_level = wl.level_for_zipf(z, levels)
        if zipf_level is None:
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

        # Effective level: a transparent derivative of a much more common base
        # is easier than its frequency says (rule 8).
        derived = transparent_base(
            word, set(senses_by_pos), zipf, lemma_pos, lambda w: defs_by_lemma.get(w, []), opaque
        )
        # A spoken-register word is easier than its written frequency says (rule 9).
        register = register_label(
            register_labels.get((word, pos_name[primary_pos]), []), first_defs[primary_sid], synonyms, word
        )
        level = max(levels[0]["level"], zipf_level - level_steps(derived, register))
        if derived is not None and zipf_level - level > 0:
            stats["demoted_derivative"] += 1
        if register is not None and level < max(levels[0]["level"], zipf_level - level_steps(derived, None)):
            stats["register_label_moved"] += 1

        cand = {
            "word": word,
            "level": level,
            "frequencyLevel": zipf_level,
            "derivedFrom": derived,
            "registerLabel": register,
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


def select_top(
    by_level: dict[int, list[dict]],
    pos_mix: dict[str, float] | None = None,
    pinned: frozenset[str] | set[str] = frozenset(),
) -> dict[int, list[dict]]:
    """Pick the best candidates per level with a part-of-speech mix.

    Scores alone favour adjectives (few, clean senses), so each POS first gets
    its quota of the level's slots (``POS_MIX``), best score first; unused
    slots are then filled from the best remaining candidates of any POS.

    ``pinned`` words (already authored in ``data/authored/``) are always
    selected, at whatever level they now fall in, and count towards the
    level's slots and POS quotas, so authored content is never orphaned and
    re-running the selection after authoring changes nothing.
    Output is sorted by score, ties broken by word.
    """
    pos_mix = POS_MIX if pos_mix is None else pos_mix
    key = lambda c: (-c["score"], c["word"])  # noqa: E731
    out = {}
    for level, cands in by_level.items():
        limit = PER_LEVEL_OVERRIDES.get(level, PER_LEVEL_DEFAULT)
        ranked = sorted(cands, key=key)
        chosen: list[dict] = [c for c in ranked if c["word"] in pinned]
        picked = {c["word"] for c in chosen}
        for pos, share in pos_mix.items():
            have = sum(1 for c in chosen if c["pos"] == pos)
            room = max(0, min(int(limit * share) - have, limit - len(chosen)))
            chosen += [c for c in ranked if c["pos"] == pos and c["word"] not in picked][:room]
        picked = {c["word"] for c in chosen}
        chosen += [c for c in ranked if c["word"] not in picked][: max(0, limit - len(chosen))]
        out[level] = sorted(chosen, key=key)
    return out


def load_authored_words(authored_dir: Path) -> set[str]:
    """Every word with a row in ``data/authored/level-*.jsonl`` (kept or not)."""
    words: set[str] = set()
    for path in sorted(authored_dir.glob("level-*.jsonl")):
        with open(path, encoding="utf-8") as fh:
            for line in fh:
                line = line.strip()
                if line:
                    words.add(json.loads(line)["word"])
    return words


def relocate_authored(authored_dir: Path, level_of: dict[str, int]) -> int:
    """Move each authored row to ``level-XX.jsonl`` of its word's current level.

    A moved line is appended to its new file byte for byte, so its content is
    unchanged; rows whose word has no level in ``level_of`` stay put. Returns
    how many rows moved."""
    files = {int(p.stem.split("-")[1]): p for p in sorted(authored_dir.glob("level-*.jsonl"))}
    lines = {lv: p.read_text(encoding="utf-8").splitlines() for lv, p in files.items()}
    moved: dict[int, list[str]] = defaultdict(list)
    count = 0
    for lv in sorted(lines):
        keep = []
        for line in lines[lv]:
            target = level_of.get(json.loads(line)["word"], lv) if line.strip() else lv
            if target == lv:
                keep.append(line)
            else:
                moved[target].append(line)
                count += 1
        lines[lv] = keep
    for lv, extra in moved.items():
        lines.setdefault(lv, [])
        lines[lv] += extra
    for lv, rows in lines.items():
        path = files.get(lv, authored_dir / f"level-{lv:02d}.jsonl")
        path.write_text("".join(r + "\n" for r in rows), encoding="utf-8", newline="\n")
    return count


def write_jsonl(path: Path, rows: list[dict]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as fh:
        for r in rows:
            fh.write(json.dumps(r, ensure_ascii=False, separators=(",", ":")) + "\n")


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("--oewn", type=Path, default=DEFAULT_OEWN, help="OEWN 2024 LMF XML(.gz)")
    ap.add_argument("--out", type=Path, default=DEFAULT_OUT, help="output directory for level-XX.jsonl")
    ap.add_argument(
        "--authored", type=Path, default=DEFAULT_AUTHORED, help="authored rows whose words stay selected (pinned)"
    )
    ap.add_argument("--labels", type=Path, default=DEFAULT_LABELS, help="Wiktionary register labels (rule 9)")
    args = ap.parse_args(argv)

    from wordfreq import zipf_frequency  # imported lazily so tests need no wordfreq data

    t0 = time.monotonic()
    check_lexicon_version(args.oewn)
    entries, synsets = parse_oewn(args.oewn)
    t1 = time.monotonic()
    levels = wl.load_levels()
    by_level, stats = build_candidates(
        entries, synsets, lambda w: zipf_frequency(w, "en"), levels, wl.load_blocklist(), wl.load_opaque(),
        load_register_labels(args.labels),
    )
    pinned = load_authored_words(args.authored) if args.authored.is_dir() else set()
    selected = select_top(by_level, pinned=pinned)
    missing = sorted(pinned - {c["word"] for rows in selected.values() for c in rows})
    if missing:
        print(f"warning: {len(missing)} authored word(s) are no longer candidates: {', '.join(missing)}", file=sys.stderr)
    for lv in levels:
        n = lv["level"]
        write_jsonl(args.out / f"level-{n:02d}.jsonl", selected.get(n, []))
    if args.authored.is_dir():
        level_of = {c["word"]: n for n, rows in selected.items() for c in rows}
        moved = relocate_authored(args.authored, level_of)
        print(f"moved {moved} authored row(s) to their new level's file", file=sys.stderr)
    t2 = time.monotonic()

    for k in sorted(stats):
        print(f"{k}: {stats[k]}", file=sys.stderr)
    for lv in levels:
        n = lv["level"]
        rows = selected.get(n, [])
        pe = sum(1 for r in rows if r["placementEligible"])
        new = sum(1 for r in rows if r["word"] not in pinned)
        dem = sum(1 for r in rows if r["level"] != r["frequencyLevel"])
        reg = sum(1 for r in rows if r.get("registerLabel"))
        print(
            f"L{n:<2} pool={len(by_level.get(n, [])):5d} selected={len(rows):3d} new={new:3d} "
            f"demoted={dem:3d} register={reg:3d} placementEligible={pe}",
            file=sys.stderr,
        )
    print(f"parse {t1 - t0:.1f}s, select {t2 - t1:.1f}s, total {t2 - t0:.1f}s", file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())
