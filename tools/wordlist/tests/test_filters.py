"""Offensive-definition markers, blocklist, inflections and example matching."""

import pytest

import wordlist_lib as wl


@pytest.mark.parametrize(
    "definition",
    [
        "(ethnic slur) offensive term for a person of some descent",
        "(offensive) of or relating to a condition",
        "the trait of being effeminate (derogatory of a man)",
        "a disparaging term for a woman",
        "obscene terms for female genitals",
        "an offensive name for a laborer",
        "a stupid person; vulgar",
    ],
)
def test_offensive_definitions(definition):
    assert wl.is_offensive_definition(definition)


@pytest.mark.parametrize(
    "definition",
    [
        "take the initiative and go on the offensive",
        "very unpleasant or offensive",
        "flashy and vulgar",
        "(music) a group of notes connected by a slur",
        "a happy state of mind",
    ],
)
def test_ordinary_uses_are_not_flagged(definition):
    assert not wl.is_offensive_definition(definition)


def test_blocklist_file_loads_and_matches():
    bl = wl.load_blocklist()
    assert "bastard" in bl and "*fuck" in bl
    assert all(e == e.lower() and not e.startswith("#") for e in bl)
    assert wl.is_blocked("bastard", bl)
    assert wl.is_blocked("bastards", bl)  # regular inflection of an entry
    assert wl.is_blocked("motherfucker", bl)  # '*' substring entry
    assert not wl.is_blocked("happy", bl)
    assert not wl.is_blocked("class", bl)  # contains "ass" but "ass" is not a substring entry


def test_inflections():
    assert {"glasses"} <= wl.inflections("glass", "n")
    assert {"stopped", "stopping", "stops"} <= wl.inflections("stop", "v")
    assert {"hoped", "hoping"} <= wl.inflections("hope", "v")
    assert {"tried", "tries"} <= wl.inflections("try", "v")
    assert {"happier", "happiest"} <= wl.inflections("happy", "a")
    assert "glass" not in wl.inflections("glass")


@pytest.mark.parametrize(
    "text,word,forms,ok",
    [
        ("She was Happy all day.", "happy", (), True),
        ("He tried again.", "try", (), True),
        ("They spoke softly.", "speak", ("spoke", "spoken"), True),
        ("They spoke softly.", "speak", (), False),
        ("We did it happily.", "happy", (), True),
        ("Nothing to see here.", "glass", (), False),
    ],
)
def test_text_uses_word(text, word, forms, ok):
    assert wl.text_uses_word(text, word, forms) is ok


def test_default_placement_eligible():
    assert wl.default_placement_eligible(2, "feeling or showing pleasure")
    assert not wl.default_placement_eligible(5, "feeling or showing pleasure")
    assert not wl.default_placement_eligible(1, "short")
    assert not wl.default_placement_eligible(1, "x" * 141)


@pytest.mark.parametrize(
    "text,word,forms,hit",
    [
        ("feeling happy", "happy", (), True),
        ("happier than before", "happy", (), True),
        ("a state of happiness", "happy", (), False),
        ("words that were spoken", "speak", ("spoke", "spoken"), True),
        ("to talk", "speak", (), False),
    ],
)
def test_mentions_headword(text, word, forms, hit):
    assert wl.mentions_headword(text, word, forms) is hit
