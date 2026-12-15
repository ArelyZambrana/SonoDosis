import json
from pathlib import Path

import pytest

from app.domain.dose import (
    NTS_002_17,
    OSHA_PEL,
    MicProfile,
    QualityPolicy,
    Segment,
    SegmentFlag,
    Status,
    evaluate,
    remaining_hours,
)

VECTORS = json.loads(
    (Path(__file__).parents[2] / "shared" / "test-vectors" / "dose_vectors.json").read_text(encoding="utf-8")
)
CRITERIA = {"nts_002_17": NTS_002_17, "osha_pel": OSHA_PEL}


def _segments(raw):
    return [
        Segment(s["duration_s"], s["level_dba"], frozenset(SegmentFlag(f) for f in s.get("flags", [])))
        for s in raw
    ]


@pytest.mark.parametrize("case", VECTORS["cases"], ids=lambda c: c["name"])
def test_shared_vectors(case):
    mic = MicProfile(**case["mic"]) if "mic" in case else MicProfile()
    result = evaluate(
        _segments(case["segments"]),
        mic=mic,
        criterion=CRITERIA[case["criterion"]],
        expected_duration_s=case.get("expected_duration_s"),
    )
    tol = VECTORS["tolerance"]
    for key, want in case["expected"].items():
        got = getattr(result, key)
        if want is None:
            if key in ("dose_pct_low", "dose_pct_high"):
                continue  # `null` = no se fija en este caso
            assert got is None, key
        elif isinstance(want, str):
            assert got == Status(want), key
        else:
            assert got == pytest.approx(want, abs=tol), key


def test_range_always_ordered():
    segs = [Segment(1800, 82.0), Segment(1800, 91.0, frozenset({SegmentFlag.IN_POCKET}))]
    r = evaluate(segs)
    assert r.dose_pct_low <= r.dose_pct <= r.dose_pct_high


def test_no_data_is_insufficient_not_zero_determined():
    r = evaluate([], expected_duration_s=28800)
    assert r.status is Status.INSUFFICIENT_DATA
    assert r.coverage == 0.0
    assert r.twa_db is None


def test_min_coverage_is_configurable():
    segs = [Segment(14400, 85.0), Segment(14400, None)]
    strict = evaluate(segs, policy=QualityPolicy(min_coverage=0.8))
    lenient = evaluate(segs, policy=QualityPolicy(min_coverage=0.4))
    assert strict.status is Status.INSUFFICIENT_DATA
    assert lenient.status is Status.DETERMINED


def test_remaining_hours():
    # Con 50 % de dosis y 88 dBA (permitido 4 h con la NTS-002/17), quedan 2 h.
    assert remaining_hours(50.0, 88.0, NTS_002_17) == pytest.approx(2.0)
    assert remaining_hours(120.0, 88.0, NTS_002_17) == 0.0
