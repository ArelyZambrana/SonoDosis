"""Cálculo de un perfil de calibración a partir de mediciones contra un sonómetro (informe, incremento 2).

Procedimiento (ver docs/03-protocolo-calibracion.md): cada teléfono de un grupo mide, junto a un sonómetro
de referencia, el mismo ruido estable a varios niveles. La app se usa SIN corrección (offset 0), así que
`app_dba` es lo que el teléfono "cree" medir y `referencia_dba`, lo que el sonómetro midió.

Este módulo NO decide nada por su cuenta: devuelve el perfil propuesto y las advertencias, y una persona
lo revisa y lo carga (con auditoría, RF08). Los criterios de ajuste son una PROPUESTA a confirmar con la
docente; están aquí, con nombre, para poder discutirlos y cambiarlos.
"""

from __future__ import annotations

import csv
import math
import statistics
from dataclasses import dataclass, field
from pathlib import Path

# --- criterios de ajuste (PROPUESTOS, no vienen del informe) ---------------------------------------------
MIN_LEVEL_DBA = 50.0  # por debajo, domina el ruido propio del micrófono y el ajuste lineal no vale
SATURATION_TOLERANCE_DB = 3.0  # error (tras corregir) a partir del cual se considera que el micrófono saturó
COVERAGE_K = 2.0  # factor de cobertura (~95 %) para convertir la dispersión en incertidumbre ±
REFERENCE_UNCERTAINTY_DB = 1.0  # del sonómetro (clase 2 suele declarar ±1,0 a ±1,5 dB): se SUMA en cuadratura
MIN_PHONES_RECOMMENDED = 3  # con menos teléfonos no se puede estimar bien la dispersión entre equipos
MIN_LEVELS_PER_PHONE = 4
# límites que acepta el servidor (PerfilIn)
OFFSET_LIMIT, UNCERTAINTY_LIMIT, SATURATION_LIMITS = 30.0, 20.0, (60.0, 140.0)


@dataclass(frozen=True)
class Measurement:
    phone: str
    reference_dba: float
    app_dba: float


@dataclass
class FitResult:
    offset_db: float
    uncertainty_db: float
    saturation_db: float
    error_medido_db: float  # error máximo que quedaría tras aplicar el offset, en el rango lineal
    n_phones: int
    n_points: int
    saturation_observed: bool
    warnings: list[str] = field(default_factory=list)

    def as_profile_body(self, grupo_id: int) -> dict:
        """Cuerpo para `POST /api/v1/admin/perfiles` (o para el formulario del panel)."""
        return {
            "grupo_id": grupo_id,
            "offset_db": round(self.offset_db, 2),
            "uncertainty_db": round(self.uncertainty_db, 2),
            "saturation_db": round(self.saturation_db, 1),
            "error_medido_db": round(self.error_medido_db, 2),
        }


def read_csv(path: str | Path) -> list[Measurement]:
    """Columnas: telefono, referencia_dba, app_dba (coma decimal admitida)."""
    out: list[Measurement] = []
    with open(path, newline="", encoding="utf-8-sig") as f:
        for i, row in enumerate(csv.DictReader(f), start=2):
            try:
                out.append(
                    Measurement(
                        row["telefono"].strip(),
                        float(row["referencia_dba"].replace(",", ".")),
                        float(row["app_dba"].replace(",", ".")),
                    )
                )
            except (KeyError, ValueError, AttributeError) as e:
                raise ValueError(f"Línea {i} del CSV no válida: {e!r}") from e
    return out


def fit_profile(measurements: list[Measurement]) -> FitResult:
    if not measurements:
        raise ValueError("No hay mediciones")
    for m in measurements:
        if not (math.isfinite(m.reference_dba) and math.isfinite(m.app_dba)):
            raise ValueError(f"Medición no finita en {m.phone}")

    warnings: list[str] = []
    by_phone: dict[str, list[Measurement]] = {}
    for m in measurements:
        by_phone.setdefault(m.phone, []).append(m)

    # 1) Saturación por teléfono: el primer nivel de referencia (de menor a mayor) donde, con el offset del
    #    tramo anterior, el error supera la tolerancia. Se calcula iterando: el offset se estima con los puntos
    #    "buenos" y luego se busca dónde deja de cumplirse.
    phone_offsets: dict[str, float] = {}
    phone_resid: list[float] = []  # desviaciones dentro de cada teléfono, tras su propio offset
    phone_sat: list[float] = []
    max_tested = max(m.reference_dba for m in measurements)
    for phone, ms in by_phone.items():
        usable = sorted((m for m in ms if m.reference_dba >= MIN_LEVEL_DBA), key=lambda m: m.reference_dba)
        if len(usable) < MIN_LEVELS_PER_PHONE:
            warnings.append(f"{phone}: solo {len(usable)} niveles ≥ {MIN_LEVEL_DBA:.0f} dB(A) (se recomiendan {MIN_LEVELS_PER_PHONE}); se ignora")
            continue
        good = list(usable)
        while True:
            off = statistics.median(m.reference_dba - m.app_dba for m in good)
            bad = [m for m in good if abs(m.app_dba + off - m.reference_dba) > SATURATION_TOLERANCE_DB]
            if not bad or len(good) <= MIN_LEVELS_PER_PHONE:
                break
            # Se descarta el nivel más alto fuera de tolerancia (la saturación se nota arriba) y se recalcula.
            good.remove(max(bad, key=lambda m: m.reference_dba))
        phone_offsets[phone] = off
        phone_resid += [m.app_dba + off - m.reference_dba for m in good]
        first_bad = [m.reference_dba for m in usable if m not in good and m.reference_dba > good[-1].reference_dba]
        if first_bad:
            phone_sat.append(min(first_bad))

    if not phone_offsets:
        raise ValueError("Ningún teléfono tiene mediciones suficientes")
    if len(phone_offsets) < MIN_PHONES_RECOMMENDED:
        warnings.append(
            f"Solo {len(phone_offsets)} teléfono(s): se recomiendan al menos {MIN_PHONES_RECOMMENDED} del grupo para "
            "estimar cuánto varían entre sí. La incertidumbre calculada es optimista."
        )

    # 2) Offset del grupo y dispersión.
    offsets = list(phone_offsets.values())
    offset = statistics.mean(offsets)
    s_between = statistics.stdev(offsets) if len(offsets) > 1 else 0.0
    s_within = math.sqrt(sum(r * r for r in phone_resid) / max(len(phone_resid) - len(offsets), 1)) if phone_resid else 0.0
    uncertainty = COVERAGE_K * math.sqrt(s_between**2 + s_within**2 + REFERENCE_UNCERTAINTY_DB**2)

    # 3) Error máximo observado tras aplicar el offset DEL GRUPO (lo que sentiría un teléfono del grupo), solo en
    #    el rango lineal: el nivel donde se detectó saturación ya no cuenta (ahí el error es la saturación misma).
    in_range = [
        m for ms in by_phone.values() for m in ms
        if MIN_LEVEL_DBA <= m.reference_dba < (min(phone_sat) if phone_sat else math.inf)
    ]
    error_medido = max((abs(m.app_dba + offset - m.reference_dba) for m in in_range), default=0.0)

    # 4) Saturación: el menor nivel donde algún teléfono dejó de seguir al sonómetro. Si ninguno saturó, no se
    #    puede afirmar nada por encima del nivel más alto probado.
    observed = bool(phone_sat)
    saturation = min(phone_sat) if observed else max_tested
    if not observed:
        warnings.append(
            f"Ningún teléfono saturó hasta {max_tested:.0f} dB(A): se usa ese nivel como límite. "
            "Probar a niveles más altos (con protección auditiva) para conocer la saturación real."
        )

    # 5) Límites del servidor.
    if abs(offset) > OFFSET_LIMIT or uncertainty > UNCERTAINTY_LIMIT:
        raise ValueError(
            f"Offset {offset:.1f} dB o incertidumbre ±{uncertainty:.1f} dB fuera de lo que acepta el servidor; "
            "revisar las mediciones o el grupo."
        )
    saturation = min(max(saturation, SATURATION_LIMITS[0]), SATURATION_LIMITS[1])
    if uncertainty > 6.0:
        warnings.append(f"Incertidumbre ±{uncertainty:.1f} dB: peor que el ±6 dB supuesto sin calibrar. Revisar si el grupo es homogéneo.")

    return FitResult(
        offset_db=offset,
        uncertainty_db=uncertainty,
        saturation_db=saturation,
        error_medido_db=error_medido,
        n_phones=len(phone_offsets),
        n_points=len(in_range),
        saturation_observed=observed,
        warnings=warnings,
    )


def main(argv: list[str] | None = None) -> int:
    """`python -m app.domain.calibration_fit mediciones.csv --grupo 1`: imprime el perfil propuesto."""
    import argparse
    import json

    ap = argparse.ArgumentParser(description="Propone un perfil de calibración a partir de mediciones contra un sonómetro.")
    ap.add_argument("csv", help="columnas: telefono, referencia_dba, app_dba")
    ap.add_argument("--grupo", type=int, required=True, help="id del grupo de micrófono en el servidor")
    args = ap.parse_args(argv)

    try:
        r = fit_profile(read_csv(args.csv))
    except ValueError as e:
        print(f"No se pudo calcular el perfil: {e}")
        return 1
    print(f"Teléfonos usados: {r.n_phones} · puntos en rango lineal: {r.n_points}")
    print(f"Offset: {r.offset_db:+.2f} dB · incertidumbre: ±{r.uncertainty_db:.2f} dB · saturación: {r.saturation_db:.0f} dB(A)"
          f"{'' if r.saturation_observed else ' (no observada)'} · error máximo tras corregir: {r.error_medido_db:.2f} dB")
    for w in r.warnings:
        print(f"AVISO: {w}")
    print("\nCuerpo para POST /api/v1/admin/perfiles (o el formulario del panel; es una propuesta, revisarla antes de cargar):")
    print(json.dumps(r.as_profile_body(args.grupo), indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
