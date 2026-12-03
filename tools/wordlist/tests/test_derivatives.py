"""Transparent derivatives: spelling splits, the base checks and the demotion
(WORD-013; select_candidates rule 8, docs/data/levels.md "Easier than their frequency")."""

import gzip

import pytest

import select_candidates as sc
import wordlist_lib as wl

# Real wordfreq 3.1.1 values for the words the rule is about.
ZIPF = {
    "dishearten": 1.63, "hearten": 1.54, "heart": 5.31,
    "cheerless": 1.76, "cheer": 4.06,
    "fearfulness": 1.65, "fearful": 3.3, "fear": 4.95,
    "babyish": 1.78, "baby": 5.26,
    "filthiness": 1.71, "filthy": 3.8,
    "barehanded": 1.72, "bare": 4.18, "hand": 5.6,
    "backdate": 1.59, "back": 6.3, "date": 5.22,
    "finagle": 1.76, "obsequious": 2.14, "pusillanimous": 1.78,
    "remiss": 2.62, "miss": 5.22,
    "repose": 2.75, "pose": 4.1,
    "liver": 4.18, "live": 5.54,
    "bashful": 2.54, "bash": 3.81,
    "nosiness": 1.39, "nosy": 2.3,
    "happiness": 4.44, "happy": 5.35,
}

LEMMA_POS = {
    "dishearten": {"v"}, "hearten": {"v"}, "heart": {"n"},
    "cheerless": {"a"}, "cheer": {"n", "v"},
    "fearfulness": {"n"}, "fearful": {"a"}, "fear": {"n", "v"},
    "babyish": {"a"}, "baby": {"n"},
    "filthiness": {"n"}, "filthy": {"a"},
    "barehanded": {"a"}, "bare": {"a", "v"}, "hand": {"n", "v"},
    "backdate": {"v"}, "back": {"n", "v", "a", "r"}, "date": {"n", "v"},
    "finagle": {"v"}, "obsequious": {"a"}, "pusillanimous": {"a"},
    "remiss": {"a"}, "miss": {"n", "v"},
    "repose": {"n", "v"}, "pose": {"n", "v"},
    "liver": {"n"}, "live": {"v", "a"},
    "bashful": {"a"}, "bash": {"n", "v"},
    "nosiness": {"n"}, "nosy": {"a"},
    "happiness": {"n"}, "happy": {"a"},
}

DEFS = {
    "dishearten": ["take away the enthusiasm of"],
    "cheerless": ["causing sad feelings of gloom and inadequacy"],
    "fearfulness": ["experiencing fear"],
    "repose": ["freedom from activity (work or strain or responsibility)"],
    "liver": ["large and complicated reddish-brown glandular organ", "someone who lives in a place"],
    "backdate": ["date before the actual or correct date"],
}


def base_of(word, opaque=frozenset()):
    return sc.transparent_base(
        word, LEMMA_POS[word], lambda w: ZIPF.get(w, 0.0), LEMMA_POS, lambda w: DEFS.get(w, []), opaque
    )


def demoted_level(word, zipf_level):
    found = base_of(word)
    return zipf_level if found is None else max(1, zipf_level - sc.demotion_steps(found["baseZipf"]))


# --- Spelling (wordlist_lib) ---------------------------------------------------------------


@pytest.mark.parametrize(
    "word,suffix,base",
    [
        ("happiness", "ness", "happy"),
        ("cheerless", "less", "cheer"),
        ("fearful", "ful", "fear"),
        ("babyish", "ish", "baby"),
        ("reddish", "ish", "red"),
        ("bluish", "ish", "blue"),
        ("gently", "ly", "gentle"),
        ("basically", "ly", "basic"),
        ("happily", "ly", "happy"),
        ("lovable", "able", "love"),
        ("reliable", "able", "rely"),
        ("curiosity", "ity", "curious"),
        ("capability", "ity", "capable"),
        ("scarcity", "ity", "scarce"),
        ("memorize", "ize", "memory"),
        ("runner", "er", "run"),
        ("baker", "er", "bake"),
        ("hearten", "en", "heart"),
        ("sadden", "en", "sad"),
    ],
)
def test_suffix_bases_undo_spelling_changes(word, suffix, base):
    assert base in wl.suffix_bases(word, suffix)


def test_suffix_bases_need_the_suffix_and_a_real_stem():
    assert wl.suffix_bases("finagle", "ness") == []
    assert wl.suffix_bases("only", "ly") == []  # "on" is too short to be a base


def test_prefixes_and_compounds():
    assert ("hearten", "dis-") in wl.derivation_bases("dishearten")
    assert wl.prefix_base("embitter", "em") == "bitter"
    assert wl.prefix_base("emotion", "em") is None  # "em" only before b, m, p
    assert ("bare", "handed") in wl.compound_splits("barehanded")
    assert ("back", "date") in wl.compound_splits("backdate")
    assert ("car", "pet") not in wl.compound_splits("carpet")


# --- The rule (select_candidates) ----------------------------------------------------------


def test_owner_examples_are_demoted():
    # dishearten (Zipf 1.63, level 12) -> hearten -> heart: a very common base, four levels down.
    assert base_of("dishearten")["base"] == "heart"
    assert demoted_level("dishearten", 12) == 8
    # cheerless: "cheer" is common but under 4.5, so two levels.
    assert base_of("cheerless")["base"] == "cheer"
    assert demoted_level("cheerless", 12) == 10
    # fearfulness -> fearful -> fear.
    assert base_of("fearfulness")["base"] == "fear"
    assert demoted_level("fearfulness", 12) == 8
    assert base_of("babyish")["base"] == "baby"
    assert base_of("filthiness")["base"] == "filthy"
    assert demoted_level("filthiness", 12) == 10


def test_compounds_of_two_common_words_are_demoted():
    assert base_of("barehanded") == {"base": "bare+hand", "affix": "compound", "baseZipf": 4.18}
    assert base_of("backdate")["affix"] == "compound"
    assert demoted_level("backdate", 13) == 9


@pytest.mark.parametrize("word", ["finagle", "obsequious", "pusillanimous"])
def test_opaque_rare_words_are_not_demoted(word):
    assert base_of(word) is None


def test_look_alikes_are_not_derivatives():
    assert base_of("remiss") is None  # an adjective is not "miss" (noun, verb) again
    assert base_of("repose") is None  # re- must mean "again" in the first definition
    assert base_of("liver") is None  # -er must name a person or device in the first definition
    assert base_of("bashful") is not None
    assert base_of("bashful", opaque=frozenset({"bashful"})) is None  # opaque_derivatives.txt


def test_base_must_be_much_more_common():
    assert base_of("nosiness") is None  # "nosy" is under DERIVATIVE_BASE_MIN_ZIPF
    assert base_of("happiness") is None  # "happy" is less than a whole Zipf point more common


def test_demotion_steps():
    # WORD-013: two levels of the 15-level scale (0.4 Zipf in levels 4-15), four for a very common base.
    assert sc.demotion_steps(4.49) == 2
    assert sc.demotion_steps(4.5) == 4


def test_opaque_list_is_sorted_lowercase_words():
    words = sorted(wl.load_opaque())
    assert words and all(w.isalpha() and w.islower() for w in words)
    assert "bashful" in words


# --- Wired into the candidate build --------------------------------------------------------

XML = """<?xml version="1.0" encoding="UTF-8"?>
<LexicalResource><Lexicon id="oewn" version="2024">
<LexicalEntry id="e-fear-n"><Lemma writtenForm="fear" partOfSpeech="n"/><Sense synset="s-fear"/></LexicalEntry>
<LexicalEntry id="e-fearful-a"><Lemma writtenForm="fearful" partOfSpeech="a"/><Sense synset="s-fearful"/></LexicalEntry>
<LexicalEntry id="e-fearfulness-n"><Lemma writtenForm="fearfulness" partOfSpeech="n"/><Sense synset="s-fearfulness"/></LexicalEntry>
<LexicalEntry id="e-finagle-v"><Lemma writtenForm="finagle" partOfSpeech="v"/><Sense synset="s-finagle"/></LexicalEntry>
<Synset id="s-fear" lexfile="noun.feeling" members="e-fear-n"><Definition>an emotion experienced in anticipation of danger</Definition></Synset>
<Synset id="s-fearful" lexfile="adj.all" members="e-fearful-a"><Definition>experiencing or showing dread</Definition></Synset>
<Synset id="s-fearfulness" lexfile="noun.feeling" members="e-fearfulness-n"><Definition>experiencing dread</Definition></Synset>
<Synset id="s-finagle" lexfile="verb.social" members="e-finagle-v"><Definition>achieve something by means of trickery or devious methods</Definition></Synset>
</Lexicon></LexicalResource>
"""


def test_build_candidates_sets_level_and_frequency_level(tmp_path):
    path = tmp_path / "mini.xml.gz"
    with gzip.open(path, "wt", encoding="utf-8") as fh:
        fh.write(XML)
    entries, synsets = sc.parse_oewn(path)
    by_level, stats = sc.build_candidates(entries, synsets, lambda w: ZIPF.get(w, 0.0), wl.load_levels(), set())
    words = {c["word"]: c for cands in by_level.values() for c in cands}
    f = words["fearfulness"]
    assert (f["level"], f["frequencyLevel"]) == (8, 12)
    assert f["derivedFrom"] == {"base": "fear", "affix": "-ness+-ful", "baseZipf": 4.95}
    g = words["finagle"]
    assert (g["level"], g["frequencyLevel"], g["derivedFrom"]) == (12, 12, None)
    # Never below level 1: four levels down from 4 stops at 1.
    assert (words["fearful"]["level"], words["fearful"]["frequencyLevel"]) == (1, 4)
    assert stats["demoted_derivative"] == 2


def test_pinned_words_stay_selected_and_fill_the_rest():
    rows = [{"word": f"w{i:02d}", "score": float(i), "pos": "noun"} for i in range(30)]
    sc.PER_LEVEL_OVERRIDES[98] = 10
    try:
        top = sc.select_top({98: rows}, pos_mix={"noun": 1.0}, pinned={"w00", "w01"})
        many = sc.select_top({98: rows}, pos_mix={"noun": 1.0}, pinned={f"w{i:02d}" for i in range(12)})
    finally:
        del sc.PER_LEVEL_OVERRIDES[98]
    words = [r["word"] for r in top[98]]
    assert len(words) == 10 and "w00" in words and "w01" in words
    assert words[:8] == [f"w{i}" for i in range(29, 21, -1)]
    # More pinned words than slots: all kept, nothing new added.
    assert sorted(r["word"] for r in many[98]) == sorted(f"w{i:02d}" for i in range(12))
