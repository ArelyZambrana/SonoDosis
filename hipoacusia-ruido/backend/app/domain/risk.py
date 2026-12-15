"""Nivel de riesgo de un trabajador a partir de sus jornadas (panel de empresas y sindicatos, RF08).

El criterio es una PROPUESTA (hay que confirmarla con la docente): no sale de la norma, que solo define el
límite de la dosis diaria. Se apoya en la mediana de las jornadas con datos suficientes del período, y respeta
el rango de la estimación (cota baja y alta) en vez de fingir exactitud:

- alto:   incluso la cota baja de la jornada típica llega al 100 % de la dosis.
- medio:  la jornada típica llega al 50 % (valor central) o su cota alta llega al 100 %.
- bajo:   el resto.
- sin_datos: ninguna jornada con datos suficientes en el período.

Es una estimación hecha con teléfonos, no una evaluación de cumplimiento legal.
"""

from __future__ import annotations

import statistics
from dataclasses import dataclass

from app.domain.aggregate import ShiftSummary
from app.domain.dose import Status

NIVELES = ("alto", "medio", "bajo", "sin_datos")


@dataclass(frozen=True)
class WorkerRisk:
    nivel: str
    n_determined: int
    n_insufficient: int
    median_dose_pct: float | None
    median_low_pct: float | None
    median_high_pct: float | None
    shifts_over_limit: int  # cota baja >= 100 %


def classify_worker(shifts: list[ShiftSummary]) -> WorkerRisk:
    determined = [s for s in shifts if s.status is Status.DETERMINED]
    insufficient = len(shifts) - len(determined)
    if not determined:
        return WorkerRisk("sin_datos", 0, insufficient, None, None, None, 0)

    med = statistics.median(s.dose_pct for s in determined)
    low = statistics.median(s.dose_pct_low for s in determined)
    high = statistics.median(s.dose_pct_high for s in determined)
    if low >= 100.0:
        nivel = "alto"
    elif med >= 50.0 or high >= 100.0:
        nivel = "medio"
    else:
        nivel = "bajo"
    return WorkerRisk(
        nivel=nivel,
        n_determined=len(determined),
        n_insufficient=insufficient,
        median_dose_pct=med,
        median_low_pct=low,
        median_high_pct=high,
        shifts_over_limit=sum(s.dose_pct_low >= 100.0 for s in determined),
    )
