from datetime import date

from app.domain.aggregate import ShiftSummary
from app.domain.dose import Status
from app.domain.risk import classify_worker


def s(dosis, low=None, high=None, estado=Status.DETERMINED, worker=1):
    return ShiftSummary(
        worker_id=worker, day=date(2026, 11, 3),
        dose_pct_low=dosis * 0.8 if low is None else low, dose_pct=dosis,
        dose_pct_high=dosis * 1.25 if high is None else high, status=estado, coverage=0.95,
    )


def test_no_shifts_is_no_data():
    r = classify_worker([])
    assert r.nivel == "sin_datos" and r.median_dose_pct is None


def test_only_insufficient_shifts_is_no_data_and_counts_them():
    r = classify_worker([s(300, estado=Status.INSUFFICIENT_DATA)])
    assert r.nivel == "sin_datos" and r.n_insufficient == 1 and r.n_determined == 0


def test_high_needs_the_lower_bound_of_the_typical_shift_to_reach_100():
    assert classify_worker([s(150, low=105)] * 3).nivel == "alto"
    # el valor central pasa de 100 pero la cota baja no: solo "medio" (no se afirma de más)
    assert classify_worker([s(120, low=80)] * 3).nivel == "medio"


def test_medium_by_half_dose_or_by_upper_bound():
    assert classify_worker([s(55, high=70)]).nivel == "medio"  # llega al 50 %
    assert classify_worker([s(30, low=10, high=110)]).nivel == "medio"  # el rango incluye el 100 %


def test_low():
    assert classify_worker([s(30, high=60)]).nivel == "bajo"


def test_uses_median_so_one_bad_day_does_not_flip_the_level():
    shifts = [s(30, high=60)] * 4 + [s(400, low=300, high=500)]
    r = classify_worker(shifts)
    assert r.nivel == "bajo" and r.shifts_over_limit == 1  # el día malo se cuenta aparte
    assert r.median_dose_pct == 30


def test_insufficient_shifts_do_not_count_in_the_level():
    r = classify_worker([s(30, high=60), s(500, estado=Status.INSUFFICIENT_DATA)])
    assert r.nivel == "bajo" and r.n_insufficient == 1
