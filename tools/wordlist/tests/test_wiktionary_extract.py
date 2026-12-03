"""Extracting Wiktionary register labels from a tiny Kaikki.org fixture
(WORD-015; select_candidates rule 9, extract_wiktionary_labels.py)."""

import gzip
import json

import extract_wiktionary_labels as ex

ZIPF = {"nitpick": 2.1, "kibitz": 1.3, "castigate": 1.9, "house": 5.5, "rare": 0.5, "finagle": 1.76}


def entry(word, pos, senses, lang_code="en"):
    return json.dumps({"word": word, "pos": pos, "lang_code": lang_code, "senses": senses})


FIXTURE = [
    entry("nitpick", "verb", [
        {"glosses": ["To correct or criticize trivial details."], "tags": ["informal", "intransitive"]},
        {"glosses": ["To remove nits from."], "tags": ["transitive"]},
    ]),
    entry("nitpick", "noun", [{"glosses": ["A minor flaw."]}]),
    # A label read from a leading qualifier of raw_glosses, and a subsense whose
    # own gloss is the last of its glosses.
    entry("kibitz", "verb", [
        {"glosses": ["To chat."], "raw_glosses": ["(US, colloquial) To chat."]},
        {"glosses": ["To chat.", "To give unwanted advice."], "raw_tags": ["Internet slang"]},
    ]),
    entry("castigate", "verb", [{"glosses": ["To punish or criticize severely."], "tags": ["formal"]}]),
    entry("betwixt", "adv", [{"glosses": ["Between."], "tags": ["archaic"]}]),
    # Too common, too rare, not English, not candidate-shaped, not a covered part of speech.
    entry("house", "noun", [{"glosses": ["A dwelling."], "tags": ["informal"]}]),
    entry("rare", "adj", [{"glosses": ["x"], "tags": ["slang"]}]),
    entry("nitpick", "verb", [{"glosses": ["x"], "tags": ["slang"]}], lang_code="fr"),
    entry("Kibitz", "verb", [{"glosses": ["x"], "tags": ["slang"]}]),
    entry("finagle", "name", [{"glosses": ["x"], "tags": ["slang"]}]),
    # Form-of and gloss-less senses neither count nor are written.
    entry("finagle", "verb", [
        {"glosses": ["To obtain by trickery."], "tags": ["informal"]},
        {"glosses": ["Alternative form of fenagle."], "tags": ["alt-of"]},
        {"glosses": ["plural of x"], "form_of": [{"word": "x"}]},
        {"tags": ["no-gloss"]},
    ]),
]


def run(lines, lemmas=None, zipf=ZIPF):
    return ex.extract(lines, lambda w: zipf.get(w, 0.0), 1.0, 4.2, lemmas)


def test_keeps_every_sense_of_a_labelled_group_and_nothing_else():
    rows = run(FIXTURE)
    assert rows == [
        ("castigate", "verb", 1, "formal", "To punish or criticize severely."),
        ("finagle", "verb", 1, "informal", "To obtain by trickery."),
        ("kibitz", "verb", 1, "colloquial", "To chat."),
        ("kibitz", "verb", 2, "slang", "To give unwanted advice."),
        ("nitpick", "verb", 1, "informal", "To correct or criticize trivial details."),
        ("nitpick", "verb", 2, "", "To remove nits from."),
    ]


def test_other_stored_labels_are_kept_and_lemmas_restrict():
    assert run(FIXTURE, lemmas={"betwixt"}) == []  # betwixt: no Zipf here, below the floor
    rows = run(FIXTURE, lemmas={"betwixt", "castigate"}, zipf={**ZIPF, "betwixt": 2.0})
    assert [(r[0], r[3]) for r in rows] == [("betwixt", "archaic"), ("castigate", "formal")]


def test_labels_and_gloss_are_normalised():
    assert ex.sense_labels({"tags": ["slang", "informal", "US"]}) == ["informal", "slang"]
    assert ex.sense_labels({"raw_glosses": ["(dated; literary) Of old."]}) == ["literary", "dated"]
    assert ex.sense_labels({"glosses": ["(informal) not a qualifier in glosses"]}) == []
    long = "word " * 100
    assert len(ex.sense_gloss({"glosses": [long]})) == ex.MAX_GLOSS
    assert ex.sense_gloss({"glosses": ["a\tb\n c"]}) == "a b c"


def test_writes_header_and_rows(tmp_path):
    out = tmp_path / "labels.tsv"
    ex.write_tsv(out, run(FIXTURE), {"url": "https://example.org/x.jsonl", "sha256": "abc"})
    text = out.read_text(encoding="utf-8").splitlines()
    assert text[0] == "# url: https://example.org/x.jsonl"
    assert text[1] == "# sha256: abc"
    assert text[2].startswith("# columns:")
    assert text[3] == "castigate\tverb\t1\tformal\tTo punish or criticize severely."


def test_reads_gzip_and_plain(tmp_path):
    plain, gz = tmp_path / "k.jsonl", tmp_path / "k.jsonl.gz"
    plain.write_text("\n".join(FIXTURE) + "\n", encoding="utf-8")
    with gzip.open(gz, "wt", encoding="utf-8") as fh:
        fh.write("\n".join(FIXTURE) + "\n")
    with ex.open_maybe_gzip(plain) as a, ex.open_maybe_gzip(gz) as b:
        assert run(a) == run(b) == run(FIXTURE)
