import math

import pytest

from app.domain.calibration_fit import Measurement, fit_profile, main, read_csv

LEVELS = [55, 65, 75, 85, 95, 105]


def _phone(name, true_offset, saturates_at=None, noise=0.0):
    """Teléfono que lee `ref − true_offset` hasta saturar; desde `saturates_at` se queda corto 8 dB y 14 dB."""
    out = []
    for i, ref in enumerate(LEVELS):
        app = ref - true_offset + (noise if i % 2 else -noise)
        if saturates_at is not None and ref >= saturates_at:
            app -= 8.0 + 6.0 * (ref - saturates_at) / 10
        out.append(Measurement(name, float(ref), app))
    return out


def test_recovers_offset_of_a_homogeneous_group():
    ms = _phone("a", 4.0) + _phone("b", 4.0) + _phone("c", 4.0)
    r = fit_profile(ms)
    assert r.offset_db == pytest.approx(4.0)
    assert r.n_phones == 3
    # sin dispersión, solo queda la del sonómetro: ±2·1,0
    assert r.uncertainty_db == pytest.approx(2.0)
    assert r.error_medido_db == pytest.approx(0.0, abs=1e-9)


def test_uncertainty_grows_with_spread_between_phones():
    tight = fit_profile(_phone("a", 4.0) + _phone("b", 4.2) + _phone("c", 3.8))
    loose = fit_profile(_phone("a", 1.0) + _phone("b", 4.0) + _phone("c", 7.0))
    assert loose.uncertainty_db > tight.uncertainty_db * 3
    assert loose.error_medido_db == pytest.approx(3.0)  # el más desviado queda a 3 dB del offset del grupo


def test_saturation_is_detected_and_excluded_from_the_offset():
    ms = _phone("a", 4.0, saturates_at=95) + _phone("b", 4.0, saturates_at=95) + _phone("c", 4.0, saturates_at=105)
    r = fit_profile(ms)
    assert r.saturation_observed
    assert r.saturation_db == 95.0
    assert r.offset_db == pytest.approx(4.0)  # los puntos saturados no arrastran el offset
    assert r.error_medido_db == pytest.approx(0.0, abs=1e-9)  # el error medido es el del rango lineal, no el de la saturación


def test_without_saturation_the_highest_tested_level_is_the_limit_and_it_warns():
    r = fit_profile(_phone("a", 2.0) + _phone("b", 2.0) + _phone("c", 2.0))
    assert not r.saturation_observed
    assert r.saturation_db == 105.0
    assert any("saturó" in w for w in r.warnings)


def test_few_phones_warn_that_the_uncertainty_is_optimistic():
    r = fit_profile(_phone("a", 3.0))
    assert any("al menos 3" in w for w in r.warnings)


def test_phone_with_too_few_usable_levels_is_ignored_with_a_warning():
    few = [Measurement("d", 60.0, 55.0), Measurement("d", 70.0, 65.0)]
    r = fit_profile(_phone("a", 3.0) + _phone("b", 3.0) + _phone("c", 3.0) + few)
    assert r.n_phones == 3
    assert any(w.startswith("d:") for w in r.warnings)


def test_low_levels_below_the_noise_floor_do_not_count():
    # 40 dB(A): el micrófono lee ruido propio (+10 dB de error); no debe mover el offset.
    ms = _phone("a", 4.0) + [Measurement("a", 40.0, 50.0)]
    r = fit_profile(ms)
    assert r.offset_db == pytest.approx(4.0)


def test_rejects_empty_nonfinite_and_out_of_range_inputs():
    with pytest.raises(ValueError):
        fit_profile([])
    with pytest.raises(ValueError):
        fit_profile([Measurement("a", math.nan, 70.0)])
    with pytest.raises(ValueError, match="fuera de lo que acepta"):
        fit_profile(_phone("a", 40.0) + _phone("b", 40.0) + _phone("c", 40.0))  # offset de 40 dB: algo anda mal


def test_proposed_body_matches_what_the_server_accepts(tmp_path):
    r = fit_profile(_phone("a", 4.0) + _phone("b", 4.5) + _phone("c", 3.5))
    body = r.as_profile_body(grupo_id=9)
    assert set(body) == {"grupo_id", "offset_db", "uncertainty_db", "saturation_db", "error_medido_db"}
    assert -30 <= body["offset_db"] <= 30 and 0 <= body["uncertainty_db"] <= 20 and 60 <= body["saturation_db"] <= 140


def test_csv_with_decimal_comma_and_cli(tmp_path, capsys):
    csv_ok = tmp_path / "m.csv"
    lines = ["telefono,referencia_dba,app_dba"]
    for name in "abc":
        for m in _phone(name, 4.0):
            lines.append(f'{name},"{str(m.reference_dba).replace(".", ",")}","{str(m.app_dba).replace(".", ",")}"')
    csv_ok.write_text("\n".join(lines), encoding="utf-8")
    assert len(read_csv(csv_ok)) == 18

    assert main([str(csv_ok), "--grupo", "2"]) == 0
    out = capsys.readouterr().out
    assert '"grupo_id": 2' in out and "propuesta" in out

    bad = tmp_path / "bad.csv"
    bad.write_text("telefono,referencia_dba,app_dba\na,abc,70\n", encoding="utf-8")
    with pytest.raises(ValueError, match="Línea 2"):
        read_csv(bad)
