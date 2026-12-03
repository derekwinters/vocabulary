"""select_candidates rules on a tiny synthetic WordNet (no download needed)."""

import gzip

import select_candidates as sc
import wordlist_lib as wl

XML = """<?xml version="1.0" encoding="UTF-8"?>
<LexicalResource><Lexicon id="oewn" version="2024">
<LexicalEntry id="e-glass-n"><Lemma writtenForm="glass" partOfSpeech="n"/><Sense synset="s-glass"/></LexicalEntry>
<LexicalEntry id="e-glasses-n"><Lemma writtenForm="glasses" partOfSpeech="n"/><Sense synset="s-specs"/></LexicalEntry>
<LexicalEntry id="e-happy-a"><Lemma writtenForm="happy" partOfSpeech="a"><Pronunciation variety="GB">gb</Pronunciation><Pronunciation variety="US">us</Pronunciation></Lemma>
  <Sense synset="s-happy1"/><Sense synset="s-happy2"/></LexicalEntry>
<LexicalEntry id="e-glad-s"><Lemma writtenForm="glad" partOfSpeech="s"/><Sense synset="s-happy2"/></LexicalEntry>
<LexicalEntry id="e-oak-n"><Lemma writtenForm="oak" partOfSpeech="n"/><Sense synset="s-oak"/></LexicalEntry>
<LexicalEntry id="e-boor-n"><Lemma writtenForm="boor" partOfSpeech="n"/><Sense synset="s-boor"/></LexicalEntry>
<LexicalEntry id="e-Paris-n"><Lemma writtenForm="Paris" partOfSpeech="n"/><Sense synset="s-paris"/></LexicalEntry>
<LexicalEntry id="e-see-v"><Lemma writtenForm="see" partOfSpeech="v"/><Form writtenForm="saw"/><Sense synset="s-see"/></LexicalEntry>
<LexicalEntry id="e-saw-n"><Lemma writtenForm="saw" partOfSpeech="n"/><Sense synset="s-saw"/></LexicalEntry>
<LexicalEntry id="e-loop-n"><Lemma writtenForm="loop" partOfSpeech="n"/><Sense synset="s-loop"/></LexicalEntry>
<Synset id="s-glass" lexfile="noun.substance" members="e-glass-n"><Definition>a brittle transparent solid</Definition></Synset>
<Synset id="s-specs" lexfile="noun.artifact" members="e-glasses-n"><Definition>optical lenses worn on the face</Definition></Synset>
<Synset id="s-happy1" lexfile="adj.all" members="e-happy-a"><Definition>happy and content</Definition><Example>a happy smile</Example></Synset>
<Synset id="s-happy2" lexfile="adj.all" members="e-happy-a e-glad-s"><Definition>enjoying or showing joy</Definition><Example>happy to help</Example></Synset>
<Synset id="s-oak" lexfile="noun.plant" members="e-oak-n"><Definition>a tree of the genus Quercus</Definition></Synset>
<Synset id="s-boor" lexfile="noun.person" members="e-boor-n"><Definition>(offensive) a rude person</Definition></Synset>
<Synset id="s-paris" lexfile="noun.location" members="e-Paris-n"><Definition>the capital of France</Definition></Synset>
<Synset id="s-see" lexfile="verb.perception" members="e-see-v"><Definition>perceive by sight</Definition></Synset>
<Synset id="s-saw" lexfile="noun.artifact" members="e-saw-n"><Definition>a hand tool for cutting</Definition></Synset>
<Synset id="s-loop" lexfile="noun.shape" members="e-loop-n"><Definition>a loop of string</Definition></Synset>
</Lexicon></LexicalResource>
"""

ZIPF = {"glass": 4.6, "glasses": 4.4, "happy": 5.4, "glad": 4.8, "oak": 3.9, "boor": 2.0,
        "paris": 5.0, "see": 6.5, "saw": 5.4, "loop": 4.0}


def run(tmp_path):
    path = tmp_path / "mini.xml.gz"
    with gzip.open(path, "wt", encoding="utf-8") as fh:
        fh.write(XML)
    sc.check_lexicon_version(path)
    entries, synsets = sc.parse_oewn(path)
    by_level, stats = sc.build_candidates(entries, synsets, lambda w: ZIPF.get(w, 0.0), wl.load_levels(), set())
    return {c["word"]: c for cands in by_level.values() for c in cands}, stats


def test_selection_rules(tmp_path):
    words, stats = run(tmp_path)
    assert "glasses" not in words          # plural of another noun lemma
    assert "oak" not in words              # all senses technical (noun.plant)
    assert "boor" not in words             # offensive usage label
    assert "paris" not in words            # proper noun (capitalised lemma)
    assert "saw" not in words              # irregular form of the more frequent "see"
    assert "glass" not in words            # only sense is noun.substance
    assert stats["drop_offensive_definition"] == 1


def test_primary_sense_skips_circular_definition(tmp_path):
    words, stats = run(tmp_path)
    happy = words["happy"]
    assert happy["level"] == 1 and happy["pos"] == "adjective"
    assert happy["definition"] == "enjoying or showing joy"
    assert happy["otherDefinitions"] == []
    assert happy["ipa"] == "us"
    assert happy["synonyms"] == ["glad"]
    assert happy["wordnetExamples"] == ["happy to help", "a happy smile"]
    assert happy["placementEligible"] is True
    assert stats["primary_sense_fallback"] >= 1


def test_all_circular_needs_override(tmp_path):
    words, _ = run(tmp_path)
    loop = words["loop"]
    assert loop["definition"] is None and loop["needsDefinitionOverride"] is True
    assert loop["placementEligible"] is False


def test_select_top_is_sorted_and_capped():
    rows = [{"word": w, "score": s, "pos": "noun"} for w, s in [("b", 1.0), ("a", 1.0), ("c", 2.0)]]
    top = sc.select_top({1: rows})
    assert [r["word"] for r in top[1]] == ["c", "a", "b"]
    many = [{"word": f"w{i:04d}", "score": float(i), "pos": "noun"} for i in range(1000)]
    assert 3 not in sc.PER_LEVEL_OVERRIDES
    assert len(sc.select_top({3: many})[3]) == sc.PER_LEVEL_DEFAULT


def test_select_top_reserves_pos_quota():
    adjs = [{"word": f"a{i:03d}", "score": 10.0, "pos": "adjective"} for i in range(20)]
    verbs = [{"word": f"v{i:03d}", "score": 1.0, "pos": "verb"} for i in range(20)]
    top = sc.select_top({3: adjs + verbs}, pos_mix={"adjective": 0.5, "verb": 0.5})
    # limit 300 > pool, so everything is taken; with a small limit the quota holds:
    assert len(top[3]) == 40
    sc.PER_LEVEL_OVERRIDES[99] = 10
    try:
        top = sc.select_top({99: adjs + verbs}, pos_mix={"adjective": 0.5, "verb": 0.5})
    finally:
        del sc.PER_LEVEL_OVERRIDES[99]
    assert sum(r["pos"] == "verb" for r in top[99]) == 5
