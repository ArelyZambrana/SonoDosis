"""Motor de dosis de ruido ocupacional.

Núcleo puro (sin dependencias, sin I/O). Es la *referencia* del cálculo: la app Android
implementa lo mismo en Kotlin y ambas se validan contra `shared/test-vectors/dose_vectors.json`.

Qué es y qué NO es
------------------
- Es una ESTIMACIÓN de exposición hecha con un teléfono. No es una medición conforme a
  IEC 61672 ni sustituye a un sonómetro/dosímetro certificado.
- Toda salida lleva un rango (bajo / central / alto) y un estado explícito. Si no hay datos
  suficientes, el resultado lo dice (`INSUFFICIENT_DATA`) en vez de inventar un número.
- Los parámetros marcados "PROVISIONAL" son hipótesis a medir en los experimentos de
  calibración; no son hechos confirmados.
"""

from __future__ import annotations

import math
from dataclasses import dataclass
from enum import Enum


@dataclass(frozen=True)
class Criterion:
    """Criterio normativo de exposición (nivel de criterio, tasa de intercambio, umbral)."""

    name: str
    criterion_db: float  # nivel que agota el 100 % de dosis en `criterion_hours`
    exchange_db: float  # dB que reducen a la mitad el tiempo permitido
    criterion_hours: float = 8.0
    threshold_db: float | None = None  # por debajo, no se acumula dosis

    def permissible_hours(self, level_dba: float) -> float:
        return self.criterion_hours / 2 ** ((level_dba - self.criterion_db) / self.exchange_db)


# NTS-002/17 (Ministerio de Trabajo, Bolivia): 85 dB(A) en 8 h, tasa de intercambio 3 dB
# (según el informe del proyecto, sec. 4.5). La norma no define umbral inferior en ese resumen.
NTS_002_17 = Criterion("NTS-002/17", criterion_db=85.0, exchange_db=3.0)

# Solo para comparar y para probar la lógica de umbral inferior; no es la norma del proyecto.
OSHA_PEL = Criterion("OSHA PEL (comparación)", criterion_db=90.0, exchange_db=5.0, threshold_db=80.0)


class SegmentFlag(str, Enum):
    IN_POCKET = "in_pocket"  # el teléfono estaba tapado (bolsillo/bolso): lo medido es una cota baja


@dataclass(frozen=True)
class Segment:
    """Tramo de tiempo con un LAeq medido por el teléfono (ya ponderado A)."""

    duration_s: float
    level_dba: float | None  # None = sin medición válida (app en pausa, sin permiso, etc.)
    flags: frozenset[SegmentFlag] = frozenset()


@dataclass(frozen=True)
class MicProfile:
    """Corrección por grupo de micrófono (modelos con respuesta similar)."""

    group_id: str = "generico"
    offset_db: float = 0.0  # se suma al nivel medido
    uncertainty_db: float = 6.0  # PROVISIONAL: banda ± hasta calibrar contra un sonómetro
    saturation_db: float = 100.0  # PROVISIONAL: por encima, el micrófono satura


@dataclass(frozen=True)
class QualityPolicy:
    """Cómo tratar tramos de calidad dudosa. Todos los valores son PROVISIONALES."""

    pocket_offset_db: float = 0.0  # corrección central para tramos en bolsillo
    pocket_max_extra_db: float = 10.0  # máxima atenuación supuesta (cota alta del rango)
    saturation_extra_db: float = 10.0  # cuánto más alto pudo ser el nivel si saturó
    min_coverage: float = 0.8  # bajo esto, el estado es INSUFFICIENT_DATA


class Status(str, Enum):
    DETERMINED = "determined"
    INSUFFICIENT_DATA = "insufficient_data"


@dataclass(frozen=True)
class DoseResult:
    status: Status
    dose_pct_low: float
    dose_pct: float
    dose_pct_high: float
    twa_db: float | None  # nivel equivalente a la jornada de referencia, desde la dosis central
    coverage: float  # fracción del tiempo esperado con medición válida (0..1)
    observed_hours: float
    n_pocket_segments: int
    n_saturated_segments: int


def _bounds(seg: Segment, mic: MicProfile, policy: QualityPolicy) -> tuple[float, float, float, bool]:
    """Devuelve (bajo, central, alto, saturado) del nivel real estimado para un tramo."""
    assert seg.level_dba is not None
    raw = seg.level_dba + mic.offset_db
    low, central, high = raw - mic.uncertainty_db, raw, raw + mic.uncertainty_db

    saturated = raw >= mic.saturation_db
    if saturated:  # el nivel real es >= lo medido
        low = max(low, raw - mic.uncertainty_db)
        high = max(high, raw + policy.saturation_extra_db)

    if SegmentFlag.IN_POCKET in seg.flags:  # atenuación >= 0: el nivel real es >= lo medido
        central += policy.pocket_offset_db
        high += policy.pocket_max_extra_db
    return low, central, high, saturated


def _dose_pct(level_dba: float, hours: float, criterion: Criterion) -> float:
    if criterion.threshold_db is not None and level_dba < criterion.threshold_db:
        return 0.0
    return 100.0 * hours / criterion.permissible_hours(level_dba)


def twa_from_dose(dose_pct: float, criterion: Criterion) -> float | None:
    """Nivel equivalente a `criterion_hours` que produce esa dosis (misma tasa de intercambio)."""
    if dose_pct <= 0:
        return None
    return criterion.criterion_db + criterion.exchange_db / math.log10(2) * math.log10(dose_pct / 100.0)


def evaluate(
    segments: list[Segment],
    mic: MicProfile = MicProfile(),
    criterion: Criterion = NTS_002_17,
    policy: QualityPolicy = QualityPolicy(),
    expected_duration_s: float | None = None,
) -> DoseResult:
    """Acumula la dosis de `segments`.

    `expected_duration_s` es la duración esperada de la jornada; si se omite, se usa la suma
    de los tramos entregados (en ese caso solo los tramos sin medición bajan la cobertura).
    """
    total_s = sum(s.duration_s for s in segments)
    valid_s = sum(s.duration_s for s in segments if s.level_dba is not None)
    expected_s = expected_duration_s if expected_duration_s is not None else total_s
    coverage = min(1.0, valid_s / expected_s) if expected_s > 0 else 0.0

    d_low = d_mid = d_high = 0.0
    n_pocket = n_sat = 0
    for seg in segments:
        if seg.level_dba is None or seg.duration_s <= 0:
            continue
        low, mid, high, saturated = _bounds(seg, mic, policy)
        hours = seg.duration_s / 3600.0
        d_low += _dose_pct(low, hours, criterion)
        d_mid += _dose_pct(mid, hours, criterion)
        d_high += _dose_pct(high, hours, criterion)
        n_pocket += SegmentFlag.IN_POCKET in seg.flags
        n_sat += saturated

    status = Status.DETERMINED if coverage >= policy.min_coverage else Status.INSUFFICIENT_DATA
    return DoseResult(
        status=status,
        dose_pct_low=d_low,
        dose_pct=d_mid,
        dose_pct_high=d_high,
        twa_db=twa_from_dose(d_mid, criterion),
        coverage=coverage,
        observed_hours=valid_s / 3600.0,
        n_pocket_segments=n_pocket,
        n_saturated_segments=n_sat,
    )


def remaining_hours(current_dose_pct: float, level_dba: float, criterion: Criterion = NTS_002_17) -> float:
    """Horas que se pueden seguir a `level_dba` antes de llegar al 100 % (base de los avisos)."""
    remaining = max(0.0, 100.0 - current_dose_pct) / 100.0
    return remaining * criterion.permissible_hours(level_dba)
