"""Spoken-register words: Wiktionary informal, colloquial and slang labels move a
word easier (WORD-015; select_candidates rule 9, docs/data/levels.md
"Easier than their frequency: spoken-register words")."""

import select_candidates as sc


def senses(*rows):
    """(labels, gloss) pairs as load_register_labels returns them."""
    return [(tuple(labels.split(",")) if labels else (), gloss) for labels, gloss in rows]


NITPICK = senses(
    ("informal", "To correct or criticize trivial details; to be overly fussy."),
    ("", "To remove nits (lice eggs) from hair."),
)


def test_matched_informal_sense_moves_the_word():
    # WORD-015: the sense whose gloss matches the primary definition decides.
    got = sc.register_label(NITPICK, "be overly critical about trivial details", ["quibble"], "nitpick")
    assert got == {"labels": ["informal"], "match": "sense", "gloss": NITPICK[0][1]}


def test_matched_unlabelled_sense_does_not_move_the_word():
    got = sc.register_label(NITPICK, "remove nits or lice eggs from hair", [], "nitpick")
    assert got is None


def test_unmatched_falls_back_to_the_majority_of_senses():
    rows = senses(("slang", "To chat idly."), ("colloquial", "To offer unwanted advice."), ("", "A spectator."))
    got = sc.register_label(rows, "look on and comment at a card game", [], "kibitz")
    assert got == {"labels": ["colloquial", "slang"], "match": "majority", "gloss": None}
    # Half is not a majority.
    rows = senses(("slang", "To chat idly."), ("", "A spectator at games."))
    assert sc.register_label(rows, "make an unrelated sound", [], "kibitz") is None


def test_other_labels_move_nothing():
    for label in ("formal", "literary", "archaic", "dated"):
        rows = senses((label, "To reprimand severely."))
        assert sc.register_label(rows, "reprimand severely", [], "castigate") is None


def test_no_entry_moves_nothing():
    assert sc.register_label([], "anything", [], "word") is None


def test_steps_stack_cap_at_four_and_never_raise():
    assert sc.level_steps(None, None) == 0
    reg = {"labels": ["informal"], "match": "sense", "gloss": "x"}
    assert sc.level_steps(None, reg) == sc.REGISTER_STEPS == 2
    assert sc.level_steps({"baseZipf": 3.0}, reg) == 4
    assert sc.level_steps({"baseZipf": 5.0}, reg) == sc.MAX_TOTAL_STEPS == 4
    assert sc.level_steps({"baseZipf": 5.0}, None) == 4


def test_load_register_labels(tmp_path):
    p = tmp_path / "labels.tsv"
    p.write_text(
        "# url: https://example.org\n# columns: word\tpos\tsense\tlabels\tgloss\n"
        "nitpick\tverb\t1\tinformal\tTo criticize trivial details.\n"
        "nitpick\tverb\t2\t\tTo remove nits.\n"
        "kibitz\tverb\t1\tcolloquial,slang\tTo chat.\n",
        encoding="utf-8",
    )
    got = sc.load_register_labels(p)
    assert got[("nitpick", "verb")] == [(("informal",), "To criticize trivial details."), ((), "To remove nits.")]
    assert got[("kibitz", "verb")] == [(("colloquial", "slang"), "To chat.")]
    assert sc.load_register_labels(tmp_path / "missing.tsv") == {}


# ---- Through build_candidates ------------------------------------------------------------

LEVELS = [
    {"level": n, "name": f"L{n}", "cefr": "x", "zipfMin": lo, "zipfMax": hi}
    for n, lo, hi in [(1, 4.2, 8.0), (2, 3.8, 4.2), (3, 3.4, 3.8)]
    + [(n, round(3.4 - 0.2 * (n - 3), 1), round(3.6 - 0.2 * (n - 3), 1)) for n in range(4, 16)]
]

ZIPF = {"nitpick": 2.1, "kibitz": 1.3, "castigate": 1.9, "chummy": 4.0, "nitpicker": 1.1, "nit": 2.6, "pick": 4.9}


def oewn(word, pos, definition, lexfile="verb.communication"):
    sid = f"s-{word}-{pos}"
    entry = {"id": f"e-{word}-{pos}", "lemma": word, "pos": pos, "prons": [], "forms": [], "senses": [sid]}
    synset = {"lexfile": lexfile, "definitions": [definition], "examples": [], "members": [entry["id"]]}
    return entry, sid, synset


def build(labels):
    rows = [
        oewn("nitpick", "v", "be overly critical about trivial details"),
        oewn("kibitz", "v", "make unwanted and intrusive comments"),
        oewn("castigate", "v", "reprimand severely"),
        oewn("chummy", "a", "very friendly", "adj.all"),
    ]
    entries = [e for e, _s, _y in rows]
    synsets = {s: y for _e, s, y in rows}
    by_level, stats = sc.build_candidates(entries, synsets, lambda w: ZIPF.get(w, 0.0), LEVELS, set(), frozenset(), labels)
    return {c["word"]: c for cands in by_level.values() for c in cands}, stats


def test_build_moves_only_labelled_words_and_drops_none():
    labels = {
        ("nitpick", "verb"): NITPICK,
        ("kibitz", "verb"): senses(("informal", "To make unwanted, intrusive comments.")),
        ("castigate", "verb"): senses(("formal", "To reprimand severely.")),
        ("chummy", "adjective"): senses(("informal", "Very friendly.")),
    }
    with_labels, stats = build(labels)
    without, _ = build({})
    # WORD-015 invariant: never removes a word, never makes one harder.
    assert set(with_labels) == set(without)
    for w in without:
        assert with_labels[w]["level"] <= without[w]["level"]
        assert with_labels[w]["frequencyLevel"] == without[w]["frequencyLevel"]
    assert with_labels["nitpick"]["level"] == 8 and with_labels["nitpick"]["frequencyLevel"] == 10
    assert with_labels["kibitz"]["level"] == 12 and with_labels["kibitz"]["frequencyLevel"] == 14
    assert with_labels["kibitz"]["registerLabel"]["match"] == "sense"
    assert with_labels["castigate"]["level"] == 11 and with_labels["castigate"]["registerLabel"] is None
    # Level 2 moves two levels easier only as far as level 1.
    assert with_labels["chummy"]["level"] == 1 and with_labels["chummy"]["frequencyLevel"] == 2
    assert stats["register_label_moved"] == 3


def test_relocate_authored_moves_rows_unchanged(tmp_path):
    # docs/data/pipeline.md: a word whose level changes moves to its new level's file as is.
    (tmp_path / "level-10.jsonl").write_text('{"word": "nitpick", "keep": true}\n{"word": "stay"}\n', encoding="utf-8")
    (tmp_path / "level-08.jsonl").write_text('{"word": "other"}\n', encoding="utf-8")
    assert sc.relocate_authored(tmp_path, {"nitpick": 8, "stay": 10}) == 1
    assert (tmp_path / "level-10.jsonl").read_text(encoding="utf-8") == '{"word": "stay"}\n'
    assert (tmp_path / "level-08.jsonl").read_text(encoding="utf-8") == '{"word": "other"}\n{"word": "nitpick", "keep": true}\n'


def test_one_shared_word_is_not_a_match():
    # "give a benediction to" shares only "give" with a slang sense: not a reliable match, so the
    # majority decides, and most senses are unlabelled.
    rows = senses(("", "To make holy by a religious rite."), ("slang", "To give or send."), ("", "To praise."))
    assert sc.register_label(rows, "give a benediction to", [], "bless") is None
