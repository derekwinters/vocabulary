"""Controlled tag vocabulary and lexfile/keyword tag suggestions."""

import wordlist_lib as wl

TAGS = wl.load_tags()
GROUPS = wl.tag_ids_by_group(TAGS)


def test_vocabulary_shape():
    ids = [t["id"] for t in TAGS]
    assert len(ids) == len(set(ids))
    assert set(GROUPS) == {"topic", "register"}
    assert GROUPS["register"] == {"casual", "formal", "written", "slang"}
    assert {"everyday", "family", "school", "work", "emotions"} <= GROUPS["topic"]


def test_lexfile_map_only_uses_known_topics():
    for topics in wl.LEXFILE_TOPICS.values():
        assert set(topics) <= GROUPS["topic"]
    for topic, _stems in wl.KEYWORD_TOPICS:
        assert topic in GROUPS["topic"]


def test_suggest_tags_from_lexfile_and_keywords():
    tags = wl.suggest_tags(4.5, "noun.feeling", ["noun.feeling"], ["a feeling of great happiness"])
    assert tags[0] == "emotions"
    assert tags[-1] == "casual"
    tags = wl.suggest_tags(3.0, "verb.possession", ["verb.possession"], ["pay money in exchange for goods"])
    assert tags[:2] == ["money", "shopping"]


def test_every_suggestion_has_topic_and_register():
    for zipf in (6.0, 4.0, 3.0, 2.0):
        tags = wl.suggest_tags(zipf, "adj.all", ["adj.all"], ["of a kind"])
        assert any(t in GROUPS["topic"] for t in tags)
        assert any(t in GROUPS["register"] for t in tags)
        assert set(tags) <= GROUPS["topic"] | GROUPS["register"]


def test_register_from_usage_labels():
    assert wl.suggest_register(3.0, ["(slang) excellent"], ["adj.all"]) == ["slang"]
    assert wl.suggest_register(3.0, ["(informal) very good"], ["adj.all"]) == ["casual"]
    assert wl.suggest_register(3.0, ["(literary) of the night"], ["adj.all"]) == ["written"]
    assert wl.suggest_register(2.0, ["plain"], ["adj.all"]) == ["written"]


def test_short_keyword_requires_whole_token():
    assert "health" not in wl.keyword_topics("an illusion of grandeur")
    assert "health" in wl.keyword_topics("feeling ill")
