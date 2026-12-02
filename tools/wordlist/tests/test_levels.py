"""Level banding on Zipf frequency."""

import pytest

import wordlist_lib as wl

LEVELS = wl.load_levels()


def test_twelve_contiguous_bands():
    # Levels 2-10 are 0.4 Zipf wide; 11 and 12 split 1.0-1.4, the bottom of
    # wordfreq's list, so each still has enough words.
    assert [lv["level"] for lv in LEVELS] == list(range(1, 13))
    assert LEVELS[0]["zipfMin"] == 5.0 and LEVELS[0]["zipfMax"] == 8.0
    assert LEVELS[-1]["zipfMin"] == 1.0
    for upper, lower in zip(LEVELS, LEVELS[1:]):
        assert lower["zipfMax"] == upper["zipfMin"]
        width = 0.4 if lower["level"] <= 10 else 0.2
        assert round(lower["zipfMax"] - lower["zipfMin"], 6) == width
    assert [lv["cefr"] for lv in LEVELS] == [
        "A1", "A2", "B1", "B1", "B2", "B2", "C1", "C1", "C2", "C2", "C2+", "C2+"
    ]
    assert all(lv["name"] for lv in LEVELS)
    assert len({lv["name"] for lv in LEVELS}) == len(LEVELS)


@pytest.mark.parametrize(
    "zipf,level",
    [(7.3, 1), (5.0, 1), (4.99, 2), (4.6, 2), (4.2, 3), (3.8, 4), (3.4, 5), (3.0, 6), (2.6, 7), (2.2, 8), (1.8, 9), (1.4, 10), (1.39, 11), (1.2, 11), (1.19, 12), (1.0, 12), (0.99, None), (0.0, None), (8.0, None)],
)
def test_level_for_zipf(zipf, level):
    assert wl.level_for_zipf(zipf, LEVELS) == level
