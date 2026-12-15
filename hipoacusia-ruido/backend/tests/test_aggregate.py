from datetime import date

from app.domain.aggregate import (
    GroupReport,
    partition_for_publication,
    ShiftSummary,
    SuppressedReport,
    build_group_report,
)
from app.domain.dose import Status


def shift(worker, mid, spread=0.0, status=Status.DETERMINED):
    return ShiftSummary(worker, date(2026, 11, 9), mid * (1 - spread), mid, mid * (1 + spread), status, 1.0)


def test_small_group_is_suppressed():
    shifts = [shift(i, 80) for i in range(4)]
    r = build_group_report(shifts, min_group_size=5)
    assert isinstance(r, SuppressedReport)
    assert r.reason == "grupo_demasiado_pequeno"


def test_many_shifts_of_few_workers_is_still_suppressed():
    shifts = [shift(1, 80) for _ in range(30)] + [shift(2, 90) for _ in range(30)]
    assert isinstance(build_group_report(shifts, min_group_size=5), SuppressedReport)


def test_over_limit_uses_uncertainty_bounds():
    shifts = [
        shift(1, 150, spread=0.2),  # cota baja 120 -> supera
        shift(2, 105, spread=0.2),  # baja 84, alta 126 -> posible
        shift(3, 60, spread=0.2),  # alta 72 -> no supera
        shift(4, 40),
        shift(5, 70),
    ]
    r = build_group_report(shifts, min_group_size=5)
    assert isinstance(r, GroupReport)
    assert (r.shifts_over_limit, r.shifts_possibly_over, r.shifts_under_limit) == (1, 1, 3)
    assert r.shifts_over_half == 4  # 150, 105, 60, 70
    assert r.median_dose_pct == 70


def test_insufficient_shifts_are_reported_not_averaged():
    shifts = [shift(i, 50) for i in range(5)] + [shift(6, 999, status=Status.INSUFFICIENT_DATA)]
    r = build_group_report(shifts, min_group_size=5)
    assert isinstance(r, GroupReport)
    assert r.n_shifts_insufficient == 1
    assert r.median_dose_pct == 50
    assert r.n_workers == 6


def test_group_with_only_insufficient_data_is_suppressed():
    shifts = [shift(i, 50, status=Status.INSUFFICIENT_DATA) for i in range(5)]
    r = build_group_report(shifts, min_group_size=5)
    assert isinstance(r, SuppressedReport)
    assert r.reason == "sin_jornadas_con_datos_suficientes"


def test_partition_merges_small_groups_and_absorbs_until_safe():
    groups = {
        "a": [shift(i, 50) for i in range(10)],
        "b": [shift(100 + i, 50) for i in range(6)],
        "c": [shift(200 + i, 50) for i in range(2)],
    }
    out = partition_for_publication(groups, 5)
    assert set(out) == {"a", "otras ocupaciones"}
    assert {s.worker_id for s in out["otras ocupaciones"]} >= {200, 201, 100}


def test_partition_returns_empty_when_nothing_safe_to_split():
    groups = {"a": [shift(i, 50) for i in range(3)], "b": [shift(10 + i, 50) for i in range(3)]}
    assert partition_for_publication(groups, 5) == {}
    assert partition_for_publication({"a": [shift(i, 50) for i in range(9)]}, 5) == {}
