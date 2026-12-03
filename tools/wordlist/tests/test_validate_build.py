"""build_dataset merging and validate_dataset rules on small synthetic inputs."""

import copy
import json

import pytest

import build_dataset
import validate_dataset
import wordlist_lib as wl

LEVELS = wl.load_levels()


def candidate(word, level, **kw):
    lv = LEVELS[level - 1]
    row = {
        "word": word, "level": level, "zipf": round(lv["zipfMin"] + 0.1, 2), "pos": "adjective",
        "otherPos": [], "ipa": None, "definition": "showing a pleasant and cheerful mood",
        "needsDefinitionOverride": False, "oewnDefinition": "showing a pleasant and cheerful mood",
        "otherDefinitions": [], "wordnetExamples": [], "synonyms": [], "forms": [], "lexfiles": ["adj.all"],
        "synsetCount": 1, "placementEligible": True, "suggestedTags": ["everyday", "casual"],
        "frequencyCaveats": [], "score": 1.0,
    }
    row.update(kw)
    return row


def authored(word, n_examples, **kw):
    row = {
        "word": word, "keep": True,
        "examples": [{"text": f"Example {i}: so {word} today.", "contexts": ["everyday"]} for i in range(n_examples)],
        "usageTip": f"Use {word} in a chat.", "tags": ["everyday", "casual"],
    }
    row.update(kw)
    return row


def letters(i):
    """Distinct lowercase pseudo-words: aaa, aab, ..."""
    s = ""
    for _ in range(3):
        s = chr(ord("a") + i % 26) + s
        i //= 26
    return "w" + s


@pytest.fixture
def repo(tmp_path):
    cand_dir, auth_dir = tmp_path / "candidates", tmp_path / "authored"
    cand_dir.mkdir()
    auth_dir.mkdir()
    for lv in LEVELS:
        n = lv["level"]
        words = [letters(n * 1000 + i) for i in range(12)]
        need = validate_dataset.min_examples(n)
        with open(cand_dir / f"level-{n:02d}.jsonl", "w") as fh:
            for w in words:
                fh.write(json.dumps(candidate(w, n)) + "\n")
        with open(auth_dir / f"level-{n:02d}.jsonl", "w") as fh:
            for w in words:
                fh.write(json.dumps(authored(w, need)) + "\n")
    return cand_dir, auth_dir


def build(repo):
    return build_dataset.build("2026.12.01", *repo)


def test_build_shape_and_fixture(repo):
    data, fixture = build(repo)
    assert list(data) == validate_dataset.TOP_KEYS
    assert len(data["words"]) == 12 * len(LEVELS)
    assert len(fixture["words"]) == 10 * len(LEVELS)
    assert validate_dataset.validate(data, min_per_level=12, min_placement=10, warn_placement=0) == []
    assert validate_dataset.validate(fixture, min_per_level=10, min_placement=10, warn_placement=0) == []
    first = fixture["words"][0]
    assert first["examples"][0] == {"text": f"Example 0: so {first['word']} today.", "contexts": ["everyday"]}


def test_build_is_deterministic(repo):
    a, b = build(repo), build(repo)
    assert build_dataset.serialize(a[0]) == build_dataset.serialize(b[0])


def test_build_skips_keep_false_and_circular_without_override(repo):
    cand_dir, auth_dir = repo
    with open(cand_dir / "level-05.jsonl", "a") as fh:
        fh.write(json.dumps(candidate("zzzcirc", 5, definition=None, needsDefinitionOverride=True)) + "\n")
        fh.write(json.dumps(candidate("zzzfixed", 5, definition=None, needsDefinitionOverride=True)) + "\n")
        fh.write(json.dumps(candidate("zzzdrop", 5)) + "\n")
    with open(auth_dir / "level-05.jsonl", "a") as fh:
        fh.write(json.dumps(authored("zzzcirc", 3)) + "\n")
        fh.write(json.dumps(authored("zzzfixed", 3, definition="mended by hand")) + "\n")
        fh.write(json.dumps(authored("zzzdrop", 3, keep=False)) + "\n")
    words = {w["word"]: w for w in build(repo)[0]["words"]}
    assert "zzzcirc" not in words and "zzzdrop" not in words
    assert words["zzzfixed"]["definition"] == "mended by hand"


def test_build_rejects_unknown_and_duplicate_words(repo):
    _cand_dir, auth_dir = repo
    with open(auth_dir / "level-03.jsonl", "a") as fh:
        fh.write(json.dumps(authored("notacandidate", 1)) + "\n")
    with pytest.raises(build_dataset.BuildError):
        build(repo)


@pytest.fixture
def valid(repo):
    return build(repo)[0]


def problems(data):
    return validate_dataset.validate(data, min_per_level=12, min_placement=10, warn_placement=0)


def test_rejects_bad_tags(valid):
    d = copy.deepcopy(valid)
    d["words"][0]["tags"] = ["everyday"]
    assert any("register tag" in p for p in problems(d))
    d["words"][0]["tags"] = ["casual"]
    assert any("topic tag" in p for p in problems(d))
    d["words"][0]["tags"] = ["everyday", "casual", "nope"]
    assert any("unknown tags" in p for p in problems(d))


def test_requires_all_register_tags(valid):
    d = copy.deepcopy(valid)
    d["tags"] = [t for t in d["tags"] if t["id"] != "slang"]
    assert any("'slang' must exist" in p for p in problems(d))


def test_example_rules(valid):
    d = copy.deepcopy(valid)
    hi = next(w for w in d["words"] if w["level"] == 6)
    hi["examples"] = hi["examples"][:2]
    assert any("needs 3-5 examples" in p for p in problems(d))
    # Only level 1 may have fewer than 3 examples (old levels 4 and 5 are now 2 and 3).
    assert validate_dataset.min_examples(1) == 1
    assert validate_dataset.min_examples(2) == 3
    d = copy.deepcopy(valid)
    d["words"][0]["examples"][0]["text"] = "Nothing relevant here."
    assert any("does not use the word" in p for p in problems(d))
    d = copy.deepcopy(valid)
    d["words"][0]["examples"][0]["contexts"] = ["casual"]
    assert any("contexts must be topic" in p for p in problems(d))


def test_definition_must_not_contain_headword(valid):
    d = copy.deepcopy(valid)
    w = d["words"][0]
    w["definition"] = f"being {w['word']}s"
    assert any("definition contains the headword" in p for p in problems(d))


def test_duplicate_ids_levels_and_counts(valid):
    d = copy.deepcopy(valid)
    d["words"].insert(1, copy.deepcopy(d["words"][0]))
    assert any("duplicate id" in p for p in problems(d))
    d = copy.deepcopy(valid)
    d["levels"] = d["levels"][:-1]
    assert any("levels must be exactly 1-15" in p for p in problems(d))
    # WORD-005: at least 150 words per level by default.
    assert validate_dataset.DEFAULT_MIN_PER_LEVEL == 150
    errs = validate_dataset.validate(valid)
    assert any("need >= 150" in p for p in errs)
    assert any("placement-eligible words, need >= 30" in p for p in errs)


def test_placement_warning(valid):
    warnings = []
    assert validate_dataset.validate(valid, min_per_level=12, min_placement=10, warn_placement=40, warnings=warnings) == []
    assert len(warnings) == len(LEVELS)


def test_pos_and_zipf_band(valid):
    d = copy.deepcopy(valid)
    d["words"][0]["pos"] = "preposition"
    d["words"][1]["zipf"] = 0.5
    errs = problems(d)
    assert any("pos must be" in p for p in errs)
    assert any("outside level" in p for p in errs)


def test_check_reproducible(repo, tmp_path):
    cand_dir, auth_dir = repo
    data, fixture = build(repo)
    out, fix = tmp_path / "words.json", tmp_path / "fixture.json"
    build_dataset.write(out, data)
    build_dataset.write(fix, fixture)
    assert validate_dataset.check_reproducible(out, fix, "2026.12.01", cand_dir, auth_dir) == []
    out.write_text(out.read_text().replace("Example 0", "Changed 0", 1))
    assert validate_dataset.check_reproducible(out, fix, "2026.12.01", cand_dir, auth_dir)


# WORD-004, docs/data/levels.md: a demoted transparent derivative keeps its
# frequency level, and its Zipf must lie in that level's band.
def test_frequency_level_of_a_demoted_word(repo):
    cand_dir, auth_dir = repo
    lv10 = LEVELS[9]
    with open(cand_dir / "level-09.jsonl", "a") as fh:
        fh.write(json.dumps(candidate("zzzdemoted", 9, zipf=round(lv10["zipfMin"] + 0.1, 2), frequencyLevel=10)) + "\n")
    with open(auth_dir / "level-09.jsonl", "a") as fh:
        fh.write(json.dumps(authored("zzzdemoted", 3)) + "\n")
    data = build(repo)[0]
    word = next(w for w in data["words"] if w["word"] == "zzzdemoted")
    assert word["level"] == 9 and word["frequencyLevel"] == 10
    plain = next(w for w in data["words"] if w["word"] != "zzzdemoted")
    assert "frequencyLevel" not in plain
    assert problems(data) == []
    d = copy.deepcopy(data)
    # WORD-004: up to four levels above (a very common base, WORD-013), never five.
    next(w for w in d["words"] if w["word"] == "zzzdemoted")["frequencyLevel"] = 13
    d["words"].sort(key=lambda w: (w["level"], w["word"]))
    assert not any("frequencyLevel" in p for p in problems(d))
    next(w for w in d["words"] if w["word"] == "zzzdemoted")["frequencyLevel"] = 14  # five levels
    assert any("frequencyLevel 14 must be 1 to 4 levels above" in p for p in problems(d))
    d = copy.deepcopy(data)
    del next(w for w in d["words"] if w["word"] == "zzzdemoted")["frequencyLevel"]
    assert any("outside level 9 band" in p for p in problems(d))
