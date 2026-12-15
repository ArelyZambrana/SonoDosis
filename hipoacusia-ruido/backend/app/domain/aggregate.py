"""Reportes agregados para organizaciones (sindicatos / empresas).

Regla de diseño: la organización recibe estadísticas de grupo, nunca la dosis de una persona.
Para que "agregado y anónimo" sea verdad y no solo una etiqueta, un grupo con menos de
`min_group_size` trabajadores NO se publica (k-anonimato mínimo).

Además, el reporte respeta la incertidumbre de la estimación: una jornada cuenta como
"supera el límite" solo si incluso su cota baja lo supera; si solo la cota alta lo supera,
es "posible".
"""

from __future__ import annotations

import statistics
from dataclasses import dataclass
from datetime import date

from app.domain.dose import Status

DEFAULT_MIN_GROUP_SIZE = 5  # PROVISIONAL: a acordar con la docente / sindicato


@dataclass(frozen=True)
class ShiftSummary:
    """Resumen de una jornada tal como lo sube la app (RF07: solo datos agregados)."""

    worker_id: int
    day: date
    dose_pct_low: float
    dose_pct: float
    dose_pct_high: float
    status: Status
    coverage: float


@dataclass(frozen=True)
class GroupReport:
    n_workers: int
    n_shifts_determined: int
    n_shifts_insufficient: int  # no entran en las estadísticas; se informan aparte
    median_dose_pct: float
    shifts_over_limit: int  # cota baja >= 100 %
    shifts_possibly_over: int  # cota baja < 100 % <= cota alta
    shifts_under_limit: int  # cota alta < 100 %
    shifts_over_half: int  # dosis central >= 50 % (umbral del primer aviso)


@dataclass(frozen=True)
class SuppressedReport:
    reason: str
    min_group_size: int


def build_group_report(
    shifts: list[ShiftSummary], min_group_size: int = DEFAULT_MIN_GROUP_SIZE
) -> GroupReport | SuppressedReport:
    workers = {s.worker_id for s in shifts}
    if len(workers) < min_group_size:
        return SuppressedReport(reason="grupo_demasiado_pequeno", min_group_size=min_group_size)

    determined = [s for s in shifts if s.status is Status.DETERMINED]
    insufficient = len(shifts) - len(determined)
    if not determined:
        return SuppressedReport(reason="sin_jornadas_con_datos_suficientes", min_group_size=min_group_size)

    over = sum(s.dose_pct_low >= 100.0 for s in determined)
    under = sum(s.dose_pct_high < 100.0 for s in determined)
    return GroupReport(
        n_workers=len(workers),
        n_shifts_determined=len(determined),
        n_shifts_insufficient=insufficient,
        median_dose_pct=statistics.median(s.dose_pct for s in determined),
        shifts_over_limit=over,
        shifts_possibly_over=len(determined) - over - under,
        shifts_under_limit=under,
        shifts_over_half=sum(s.dose_pct >= 50.0 for s in determined),
    )


OTHERS_LABEL = "otras ocupaciones"


def partition_for_publication(
    groups: dict[str, list[ShiftSummary]],
    min_group_size: int = DEFAULT_MIN_GROUP_SIZE,
    others_label: str = OTHERS_LABEL,
) -> dict[str, list[ShiftSummary]]:
    """Agrupa por clave (p. ej. ocupación) sin que restar grupos publicados del total revele a otro.

    Si solo se ocultara el grupo chico, "total - grupos publicados" daría sus cifras. Por eso los
    grupos chicos se juntan en `OTHERS_LABEL`, y si ese conjunto sigue siendo menor que
    `min_group_size` se le suma el grupo publicable más pequeño hasta alcanzarlo. Si no se logra
    o todo termina en un solo grupo, no hay desglose (devuelve `{}`): el total ya lo cubre.
    """

    def size(shifts: list[ShiftSummary]) -> int:
        return len({s.worker_id for s in shifts})

    publishable = {k: v for k, v in groups.items() if size(v) >= min_group_size}
    pool = [s for k, v in groups.items() if k not in publishable for s in v]
    if pool:
        while size(pool) < min_group_size and publishable:
            smallest = min(publishable, key=lambda k: size(publishable[k]))
            pool += publishable.pop(smallest)
        if size(pool) < min_group_size:
            return {}
        publishable[others_label] = pool
    return publishable if len(publishable) > 1 else {}
