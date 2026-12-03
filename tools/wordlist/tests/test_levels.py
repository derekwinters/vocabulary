"""Level banding on Zipf frequency."""

import pytest

import wordlist_lib as wl

LEVELS = wl.load_levels()


def test_fifteen_contiguous_bands():
    # WORD-002: level 1 is Zipf 4.2 and up, levels 2 and 3 are 0.4 Zipf wide
    # and levels 4-15 0.2 wide, down to 1.0, the bottom of wordfreq's list.
    assert [lv["level"] for lv in LEVELS] == list(range(1, 16))
    assert LEVELS[0]["zipfMin"] == 4.2 and LEVELS[0]["zipfMax"] == 8.0
    assert LEVELS[-1]["zipfMin"] == 1.0
    for upper, lower in zip(LEVELS, LEVELS[1:]):
        assert lower["zipfMax"] == upper["zipfMin"]
        width = 0.4 if lower["level"] <= 3 else 0.2
        assert round(lower["zipfMax"] - lower["zipfMin"], 6) == width
    assert [lv["cefr"] for lv in LEVELS] == [
        "A1–B1", "B1", "B2", "B2", "B2", "C1", "C1", "C1", "C1", "C2", "C2", "C2", "C2", "C2+", "C2+"
    ]
    assert all(lv["name"] for lv in LEVELS)
    assert len({lv["name"] for lv in LEVELS}) == len(LEVELS)


@pytest.mark.parametrize(
    "zipf,level",
    [(7.3, 1), (5.0, 1), (4.2, 1), (4.19, 2), (3.8, 2), (3.79, 3), (3.4, 3), (3.39, 4), (3.2, 4), (3.0, 5), (2.8, 6), (2.6, 7), (2.4, 8), (2.2, 9), (2.0, 10), (1.8, 11), (1.6, 12), (1.4, 13), (1.39, 14), (1.2, 14), (1.19, 15), (1.0, 15), (0.99, None), (0.0, None), (8.0, None)],
)
def test_level_for_zipf(zipf, level):
    assert wl.level_for_zipf(zipf, LEVELS) == level
