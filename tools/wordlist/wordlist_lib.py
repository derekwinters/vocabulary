"""Shared helpers for the offline vocabulary word-list pipeline.

Everything here is pure and deterministic so it can be unit tested without the
Open English WordNet download:

* level banding on wordfreq Zipf values (``levels.json``),
* the controlled tag vocabulary (``tags.json``) and the lexfile/keyword based
  tag suggestions used to pre-fill curation,
* the offensive-word filters (definition markers + ``blocklist.txt``),
* regular English inflection generation (used both to drop lemmas that are
  just inflections of another lemma and to check that authored examples
  actually use the word),
* the default ``placementEligible`` heuristic.
"""

from __future__ import annotations

import json
import re
from pathlib import Path

HERE = Path(__file__).resolve().parent
REPO_ROOT = HERE.parent.parent
LEVELS_PATH = HERE / "levels.json"
TAGS_PATH = HERE / "tags.json"
BLOCKLIST_PATH = HERE / "blocklist.txt"
OPAQUE_PATH = HERE / "opaque_derivatives.txt"

TOPIC_GROUP = "topic"
REGISTER_GROUP = "register"

# --------------------------------------------------------------------------
# Levels
# --------------------------------------------------------------------------


def load_levels(path: Path = LEVELS_PATH) -> list[dict]:
    """Return the level band table sorted by level number."""
    with open(path, encoding="utf-8") as fh:
        levels = json.load(fh)["levels"]
    return sorted(levels, key=lambda lv: lv["level"])


def level_for_zipf(zipf: float, levels: list[dict]) -> int | None:
    """Map a Zipf frequency to a level number, or None if below every band.

    ``zipfMin`` is inclusive, ``zipfMax`` exclusive (null = unbounded).
    """
    for lv in levels:
        lo, hi = lv["zipfMin"], lv["zipfMax"]
        if zipf >= lo and (hi is None or zipf < hi):
            return lv["level"]
    return None


# --------------------------------------------------------------------------
# Tags
# --------------------------------------------------------------------------


def load_tags(path: Path = TAGS_PATH) -> list[dict]:
    with open(path, encoding="utf-8") as fh:
        return json.load(fh)


def tag_ids_by_group(tags: list[dict]) -> dict[str, set[str]]:
    groups: dict[str, set[str]] = {}
    for t in tags:
        groups.setdefault(t["group"], set()).add(t["id"])
    return groups


# Primary topic suggestion per WordNet lexicographer file. Order matters: the
# first entries are the strongest suggestion. Empty list = rely on keywords.
LEXFILE_TOPICS: dict[str, list[str]] = {
    "adj.all": [],
    "adj.pert": ["science"],
    "adj.ppl": [],
    "adv.all": [],
    "noun.Tops": [],
    "noun.act": [],
    "noun.animal": ["nature"],
    "noun.artifact": ["home"],
    "noun.attribute": [],
    "noun.body": ["body"],
    "noun.cognition": ["school"],
    "noun.communication": ["communication"],
    "noun.event": [],
    "noun.feeling": ["emotions"],
    "noun.food": ["food"],
    "noun.group": ["social"],
    "noun.location": ["travel"],
    "noun.motive": ["emotions"],
    "noun.object": ["nature"],
    "noun.person": ["social"],
    "noun.phenomenon": ["nature"],
    "noun.plant": ["nature"],
    "noun.possession": ["money"],
    "noun.process": ["science"],
    "noun.quantity": [],
    "noun.relation": [],
    "noun.shape": [],
    "noun.state": [],
    "noun.substance": ["science"],
    "noun.time": ["time"],
    "verb.body": ["body"],
    "verb.change": [],
    "verb.cognition": ["school"],
    "verb.communication": ["communication"],
    "verb.competition": ["sports"],
    "verb.consumption": ["food"],
    "verb.contact": [],
    "verb.creation": ["arts"],
    "verb.emotion": ["emotions"],
    "verb.motion": ["travel"],
    "verb.perception": [],
    "verb.possession": ["money"],
    "verb.social": ["social"],
    "verb.stative": [],
    "verb.weather": ["weather"],
}

# Keyword stems found in a definition (word-prefix match) -> topic tag.
KEYWORD_TOPICS: list[tuple[str, tuple[str, ...]]] = [
    ("money", ("money", "pay", "price", "cost", "financ", "bank", "debt", "wealth", "tax", "fund", "cash", "income")),
    ("shopping", ("buy", "sell", "shop", "store", "purchas", "customer", "goods", "merchandise")),
    ("law", ("law", "legal", "court", "crime", "criminal", "judge", "illegal", "lawsuit", "police")),
    ("politics", ("government", "politic", "election", "vote", "parliament", "state power", "nation")),
    ("weather", ("weather", "rain", "wind", "snow", "storm", "temperature", "sunny", "cloud", "climate")),
    ("travel", ("travel", "journey", "trip", "vehicle", "road", "abroad", "tourist", "voyage", "destination")),
    ("health", ("disease", "illness", "ill", "medical", "medicine", "health", "injur", "pain", "sick", "doctor", "patient")),
    ("tech", ("computer", "electronic", "software", "digital", "machine", "technolog", "device", "internet")),
    ("arts", ("music", "art", "paint", "artist", "poem", "poetry", "literary", "sculpt", "design", "creative")),
    ("entertainment", ("film", "movie", "theater", "theatre", "game", "play", "amusement", "entertain", "fun", "show", "joke")),
    ("sports", ("sport", "team", "athlet", "ball", "race", "compet", "match", "exercise")),
    ("school", ("school", "student", "teach", "study", "learn", "knowledge", "educat", "lesson", "academic")),
    ("family", ("family", "parent", "child", "mother", "father", "marri", "spouse", "sibling", "relative", "baby")),
    ("relationships", ("love", "friend", "partner", "romantic", "affection", "trust", "relationship")),
    ("emotions", ("emotion", "feeling", "fear", "anger", "angry", "joy", "happy", "sad", "anxi", "afraid", "pleasure", "mood")),
    ("work", ("job", "work", "employ", "business", "office", "career", "profession", "occupation", "task", "manag")),
    ("food", ("food", "eat", "drink", "cook", "meal", "taste", "flavor", "dish", "beverage")),
    ("home", ("house", "home", "room", "furniture", "household", "kitchen", "domestic")),
    ("time", ("time", "day", "year", "hour", "moment", "period", "future", "past", "schedule", "late", "early")),
    ("nature", ("plant", "animal", "sea", "forest", "river", "mountain", "earth", "natural", "tree")),
    ("science", ("science", "scientific", "chemical", "physics", "biolog", "experiment", "theory")),
    ("communication", ("speak", "talk", "say", "word", "language", "message", "express", "conversation", "tell", "writ")),
    ("social", ("person", "people", "social", "society", "group", "community", "public", "manners", "polite")),
    ("body", ("body", "muscle", "skin", "bone", "hand", "face", "physical")),
]

MAX_TOPIC_TAGS = 3

_WORD_RE = re.compile(r"[a-z]+")


def _definition_tokens(text: str) -> list[str]:
    return _WORD_RE.findall(text.lower())


def keyword_topics(text: str) -> list[str]:
    """Topics whose keyword stems prefix some token of ``text``, in table order."""
    tokens = _definition_tokens(text)
    found = []
    for topic, stems in KEYWORD_TOPICS:
        for stem in stems:
            if " " in stem:
                if stem in text.lower():
                    found.append(topic)
                    break
                continue
            # Short stems must match the whole token to avoid "ill" -> "illusion".
            if any(tok == stem or (len(stem) >= 4 and tok.startswith(stem)) for tok in tokens):
                found.append(topic)
                break
    return found


def suggest_register(zipf: float, definitions: list[str], lexfiles: list[str]) -> list[str]:
    """Suggest register tags. Heuristic, meant to be reviewed by a curator.

    * WordNet usage labels win: "slang" -> slang, "informal"/"colloquial" ->
      casual, "formal"/"literary"/"archaic" -> written.
    * Otherwise frequency decides: common words (Zipf >= 3.8) are casual,
      mid-frequency words formal, rare words (Zipf < 2.6) written.
    """
    joined = " ".join(definitions).lower()
    tags: list[str] = []
    if re.search(r"\bslang\b", joined):
        tags.append("slang")
    if re.search(r"\b(informal|colloquial)", joined):
        tags.append("casual")
    if re.search(r"\b(literary|archaic|poetic|formal)\b", joined):
        tags.append("written")
    if tags:
        return tags
    if zipf >= 3.8:
        return ["casual"]
    if zipf >= 2.6:
        return ["formal"] if any(lf.startswith(("noun.", "adj.pert")) for lf in lexfiles[:1]) else ["casual"]
    return ["written"]


def suggest_tags(zipf: float, primary_lexfile: str, lexfiles: list[str], definitions: list[str]) -> list[str]:
    """Suggest tag ids: up to MAX_TOPIC_TAGS topics followed by register tags.

    Topics come from the primary sense's lexfile, then keywords in the primary
    definition, then keywords in the other definitions, then other lexfiles.
    Falls back to "everyday" so every word has at least one topic.
    """
    topics: list[str] = []

    def add(ts):
        for t in ts:
            if t not in topics and len(topics) < MAX_TOPIC_TAGS:
                topics.append(t)

    add(LEXFILE_TOPICS.get(primary_lexfile, []))
    if definitions:
        add(keyword_topics(definitions[0]))
        for d in definitions[1:]:
            add(keyword_topics(d))
    for lf in lexfiles:
        add(LEXFILE_TOPICS.get(lf, []))
    if not topics:
        topics = ["everyday"]
    return topics + suggest_register(zipf, definitions, lexfiles)


# --------------------------------------------------------------------------
# Offensive filters
# --------------------------------------------------------------------------

_MARKER = r"(?:offensive|vulgar|obscene|derogatory|disparaging|ethnic slur|slur)"
OFFENSIVE_PATTERNS = [
    # Usage label in parentheses, e.g. "(ethnic slur) ...", "(offensive) ...",
    # "(derogatory of a man)".
    re.compile(r"\(\s*" + _MARKER + r"\b[^)]*\)", re.I),
    # "offensive term for ...", "disparaging name for ...", "vulgar slang".
    re.compile(r"\b" + _MARKER + r"\s+(?:slang\s+)?(?:terms?|names?|words?|expressions?|slang)\b", re.I),
    # Definitions that are only a usage label, e.g. "...; vulgar".
    re.compile(r"[;:]\s*" + _MARKER + r"\s*$", re.I),
    re.compile(r"\bobscene or offensive\b", re.I),
]


def is_offensive_definition(text: str) -> bool:
    """True when a WordNet definition carries an offensive/vulgar usage label.

    Plain uses of the adjectives ("very unpleasant or offensive", "go on the
    offensive") are deliberately *not* matched; only usage-label phrasings are.
    """
    return any(p.search(text) for p in OFFENSIVE_PATTERNS)


def load_blocklist(path: Path = BLOCKLIST_PATH) -> set[str]:
    """Read blocklist entries (lowercased; '*'-prefixed entries kept as-is)."""
    words = set()
    with open(path, encoding="utf-8") as fh:
        for line in fh:
            line = line.split("#", 1)[0].strip().lower()
            if line:
                words.add(line)
    return words


def load_opaque(path: Path = OPAQUE_PATH) -> frozenset[str]:
    """Read ``opaque_derivatives.txt``: words that look like a transparent
    derivative but are not ("bashful" is not full of bashing)."""
    return frozenset(load_blocklist(path))


def is_blocked(word: str, blocklist: set[str]) -> bool:
    """True if ``word`` is blocked: exact entry, a regular inflection of an
    entry, or containing a '*'-prefixed substring entry."""
    word = word.lower()
    if word in blocklist:
        return True
    for entry in blocklist:
        if entry.startswith("*"):
            if entry[1:] in word:
                return True
        elif word.startswith(entry[:3]) and word in inflections(entry):
            return True
    return False


# --------------------------------------------------------------------------
# Inflections
# --------------------------------------------------------------------------

_VOWELS = set("aeiou")


def _double_final(word: str) -> bool:
    """CVC ending that typically doubles before -ed/-ing/-er (stop -> stopped)."""
    return (
        len(word) >= 3
        and word[-1] not in _VOWELS | set("wxy")
        and word[-2] in _VOWELS
        and word[-3] not in _VOWELS
    )


def noun_plurals(word: str) -> set[str]:
    out = {word + "s"}
    if word.endswith(("s", "x", "z", "ch", "sh", "o")):
        out.add(word + "es")
    if word.endswith("y") and len(word) > 1 and word[-2] not in _VOWELS:
        out.add(word[:-1] + "ies")
    if word.endswith("f"):
        out.add(word[:-1] + "ves")
    if word.endswith("fe"):
        out.add(word[:-2] + "ves")
    return out


def verb_forms(word: str) -> set[str]:
    out = {word + "s", word + "ed", word + "ing"}
    if word.endswith(("s", "x", "z", "ch", "sh", "o")):
        out.add(word + "es")
    if word.endswith("e"):
        out |= {word + "d", word[:-1] + "ing"}
        out.discard(word + "ed")
    if word.endswith("ie"):
        out.add(word[:-2] + "ying")
    if word.endswith("y") and len(word) > 1 and word[-2] not in _VOWELS:
        out |= {word[:-1] + "ies", word[:-1] + "ied"}
    if _double_final(word):
        out |= {word + word[-1] + "ed", word + word[-1] + "ing"}
    return out


def adjective_forms(word: str) -> set[str]:
    out = {word + "er", word + "est"}
    if word.endswith("e"):
        out |= {word + "r", word + "st"}
    if word.endswith("y") and len(word) > 1 and word[-2] not in _VOWELS:
        out |= {word[:-1] + "ier", word[:-1] + "iest"}
    if _double_final(word):
        out |= {word + word[-1] + "er", word + word[-1] + "est"}
    return out


def inflections(word: str, pos: str | None = None) -> set[str]:
    """Regular inflected forms of ``word`` for ``pos`` (n/v/a/r) or all POS."""
    out: set[str] = set()
    if pos in (None, "n"):
        out |= noun_plurals(word)
    if pos in (None, "v"):
        out |= verb_forms(word)
    if pos in (None, "a"):
        out |= adjective_forms(word)
    out.discard(word)
    return out


def text_uses_word(text: str, word: str, forms: list[str] | tuple[str, ...] = ()) -> bool:
    """True when ``text`` contains ``word`` or an inflection of it.

    Matching is case-insensitive on whole alphabetic tokens. A token counts if
    it equals the word, one of its regular inflections, one of the extra
    (irregular) ``forms``, or starts with the word / its e- or y-less stem
    (covers -ly, -ness and other derived spellings like "happily").
    """
    word = word.lower()
    tokens = set(re.findall(r"[a-z]+", text.lower()))
    allowed = {word} | inflections(word) | {f.lower() for f in forms}
    if tokens & allowed:
        return True
    stems = {word}
    if len(word) > 3 and word[-1] in "ey":
        stems.add(word[:-1])
    return any(tok.startswith(s) for tok in tokens for s in stems)


def mentions_headword(text: str, word: str, forms: list[str] | tuple[str, ...] = ()) -> bool:
    """True when ``text`` contains the headword itself or an obvious inflection
    (regular inflections plus the given irregular ``forms``) as a whole word.

    Used to reject circular definitions ("happy: feeling happy"). Derived words
    such as "happiness" are allowed.
    """
    word = word.lower()
    banned = {word} | inflections(word) | {f.lower() for f in forms}
    return bool(set(re.findall(r"[a-z]+", text.lower())) & banned)


# --------------------------------------------------------------------------
# Transparent derivatives
# --------------------------------------------------------------------------

# Affixes whose derivatives are usually guessable from their base. Longest
# first, so "under" is tried before "un". The checks on what a base must be
# (a WordNet lemma of the right part of speech, much more common than the
# word) live in select_candidates.transparent_base(); here is only spelling.
DERIVATION_PREFIXES = ("under", "over", "out", "dis", "mis", "un", "re", "en", "em")
DERIVATION_SUFFIXES = ("ness", "less", "ment", "able", "ful", "ish", "ity", "ize", "ly", "er", "en")

MIN_BASE_LENGTH = 3
MIN_COMPOUND_PART_LENGTH = 4


def _undouble(stem: str) -> str | None:
    """"redd" -> "red", "runn" -> "run" (a doubled final consonant)."""
    if len(stem) >= 4 and stem[-1] == stem[-2] and stem[-1] not in _VOWELS | set("lsz"):
        return stem[:-1]
    return None


def suffix_bases(word: str, suffix: str) -> list[str]:
    """Possible bases of ``word`` with ``suffix`` removed, undoing the usual
    spelling changes: happiness -> happy, lovable -> love, reddish -> red,
    gently -> gentle, basically -> basic, curiosity -> curious,
    capability -> capable. Empty when ``word`` does not end in ``suffix`` or
    nothing of at least MIN_BASE_LENGTH letters is left."""
    if not word.endswith(suffix) or len(word) - len(suffix) < MIN_BASE_LENGTH:
        return []
    stem = word[: -len(suffix)]
    out = [stem]
    if stem.endswith("i"):
        out.append(stem[:-1] + "y")
    if suffix in ("ish", "able", "ity", "er", "ize", "ment", "en", "ly"):
        out.append(stem + "e")
    if suffix in ("ish", "able", "er", "en", "ize"):
        und = _undouble(stem)
        if und:
            out.append(und)
    if suffix == "ize":
        out.append(stem + "y")
    if suffix == "ly":
        if stem.endswith("ical"):
            out.append(stem[:-2])  # basically -> basic
        if word.endswith(("bly", "ply", "tly", "dly", "gly", "kly", "zly")) and not stem.endswith("l"):
            out.append(stem + "le")  # gently -> gentle, probably -> probable
        if stem.endswith("l") and not stem.endswith("ll"):
            out.append(stem + "l")  # fully -> full
    if suffix == "ity":
        if stem.endswith(("abil", "ibil")):
            out.append(stem[:-2] + "le")  # capability -> capable
        if stem.endswith("os"):
            out.append(stem[:-2] + "ous")  # curiosity -> curious
    seen: list[str] = []
    for b in out:
        if len(b) >= MIN_BASE_LENGTH and b != word and b not in seen:
            seen.append(b)
    return seen


def prefix_base(word: str, prefix: str) -> str | None:
    """``word`` without ``prefix`` (dishearten -> hearten), or None. "em" only
    stands before b, m or p (embitter), as a spelling of "en"."""
    if not word.startswith(prefix) or len(word) - len(prefix) < MIN_BASE_LENGTH:
        return None
    base = word[len(prefix):]
    if prefix == "em" and base[0] not in "bmp":
        return None
    return base


def derivation_bases(word: str) -> list[tuple[str, str]]:
    """Every (base, affix) spelling split of ``word`` by the affixes above.

    Affixes are written "dis-" for a prefix and "-ness" for a suffix. These
    are only spelling candidates: whether the base is a real, more common
    word of the right part of speech is checked by the caller."""
    out: list[tuple[str, str]] = []
    for p in DERIVATION_PREFIXES:
        b = prefix_base(word, p)
        if b:
            out.append((b, ("en" if p == "em" else p) + "-"))
    for s in DERIVATION_SUFFIXES:
        for b in suffix_bases(word, s):
            out.append((b, "-" + s))
    return out


def compound_splits(word: str) -> list[tuple[str, str]]:
    """Splits of ``word`` into two parts of at least MIN_COMPOUND_PART_LENGTH
    letters (barehanded -> bare + handed, backdate -> back + date)."""
    n = MIN_COMPOUND_PART_LENGTH
    return [(word[:i], word[i:]) for i in range(n, len(word) - n + 1)]


# --------------------------------------------------------------------------
# Placement heuristic
# --------------------------------------------------------------------------

PLACEMENT_MAX_SYNSETS = 4
PLACEMENT_DEF_MIN = 15
PLACEMENT_DEF_MAX = 140


def default_placement_eligible(synset_count: int, definition: str) -> bool:
    """A word is a fair placement-test item when its meaning is unambiguous:
    few synsets overall and a primary definition of reasonable length."""
    return synset_count <= PLACEMENT_MAX_SYNSETS and PLACEMENT_DEF_MIN <= len(definition) <= PLACEMENT_DEF_MAX
