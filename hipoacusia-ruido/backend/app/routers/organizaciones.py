"""Panel de organizaciones (sindicatos / empresas), RF08.

Dos niveles de información, según lo que cada persona aceptó:

- Estadísticas de GRUPO (general, por puesto, por turno): incluyen a todos los trabajadores de la organización y
  solo se publican con un mínimo de personas (k-anonimato), sin nombres ni dosis individuales.
- Lista INDIVIDUAL (nombre, puesto, turno, riesgo, jornadas): solo de quienes aceptaron expresamente compartirla
  y mientras no retiren ese consentimiento.
"""

import csv
import io
import secrets
from collections import defaultdict
from dataclasses import asdict
from datetime import date, datetime, time, timezone

from fastapi import APIRouter, Depends, HTTPException, Query
from fastapi.responses import Response
from pydantic import BaseModel, Field
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.db import get_db
from app.deps import current_web_user, require_admin
from app.domain.aggregate import GroupReport, ShiftSummary, SuppressedReport, build_group_report, partition_for_publication
from app.domain.dose import Status
from app.domain.risk import NIVELES, classify_worker
from app.models import Alerta, Auditoria, Jornada, Organizacion, Trabajador, UsuarioWeb

router = APIRouter(prefix="/api/v1", tags=["organizaciones"])

AVISO = "Estimación con teléfonos; no es una medición certificada ni prueba de cumplimiento legal."
AVISO_DEMO = "DATOS DE PRUEBA: organización de demostración. Los trabajadores y jornadas son inventados; no son mediciones reales."
SIN_TURNO = "sin turno"


class OrganizacionIn(BaseModel):
    nombre: str = Field(min_length=1, max_length=120)
    tipo: str = Field(pattern="^(sindicato|empresa)$")
    min_group_size: int = Field(default=5, ge=3, le=50)  # no se permite bajar de 3


def _check_access(user: UsuarioWeb, org_id: int) -> None:
    if user.rol == "admin":
        return
    if user.rol == "organizacion" and user.organizacion_id == org_id:
        return
    raise HTTPException(403, "Sin acceso a esta organización")


def _org(db: Session, user: UsuarioWeb, org_id: int) -> Organizacion:
    _check_access(user, org_id)
    org = db.get(Organizacion, org_id)
    if org is None:
        raise HTTPException(404, "Organización no encontrada")
    return org


def _serialize(r: GroupReport | SuppressedReport) -> dict:
    if isinstance(r, SuppressedReport):
        return {"publicado": False, "motivo": r.reason, "min_group_size": r.min_group_size}
    return {"publicado": True, **asdict(r)}


def _summary(j: Jornada) -> ShiftSummary:
    return ShiftSummary(
        worker_id=j.trabajador_id, day=j.inicio.date(),
        dose_pct_low=j.dosis_low, dose_pct=j.dosis, dose_pct_high=j.dosis_high,
        status=Status(j.estado), coverage=j.cobertura,
    )


def _jornadas(db: Session, org_id: int, desde: date | None, hasta: date | None) -> list[tuple[Jornada, Trabajador]]:
    q = (
        select(Jornada, Trabajador)
        .join(Trabajador, Trabajador.id == Jornada.trabajador_id)
        .where(Trabajador.organizacion_id == org_id)
        .order_by(Jornada.inicio)
    )
    if desde:
        q = q.where(Jornada.inicio >= datetime.combine(desde, time.min, tzinfo=timezone.utc))
    if hasta:
        q = q.where(Jornada.inicio <= datetime.combine(hasta, time.max, tzinfo=timezone.utc))
    return [(j, w) for j, w in db.execute(q)]


def _n_comparten(db: Session, org_id: int) -> int:
    return db.query(Trabajador).filter(
        Trabajador.organizacion_id == org_id, Trabajador.comparte_con_organizacion.is_(True)
    ).count()


def _lista_oculta(db: Session, org: Organizacion) -> bool:
    """La lista individual solo se muestra si comparten al menos `min_group_size` personas.

    Con muy pocas fichas visibles, una sola persona (o dos) quedaría expuesta con nombre en una organización que
    todavía no alcanza el mínimo de anonimato que se exige a los reportes de grupo. No es la solución completa
    contra la inferencia por resta (ver docs/01-arquitectura.md, sección 4.0)."""
    return _n_comparten(db, org.id) < org.min_group_size


def _motivo_oculta(org: Organizacion) -> str:
    return (
        f"La lista de trabajadores se muestra cuando al menos {org.min_group_size} personas aceptan compartir "
        "su nombre con la organización. Todavía no se alcanza ese mínimo."
    )


def _alertas_por_jornada(db: Session, jornada_ids: list[int]) -> dict[int, list[Alerta]]:
    """Alertas (50 % y 100 %) de esas jornadas. Solo existen de quienes comparten sus datos."""
    por_jornada: dict[int, list[Alerta]] = defaultdict(list)
    if jornada_ids:
        for a in db.scalars(select(Alerta).where(Alerta.jornada_id.in_(jornada_ids)).order_by(Alerta.hora)):
            por_jornada[a.jornada_id].append(a)
    return por_jornada


def _filas_individuales(db: Session, org_id: int, desde: date | None, hasta: date | None) -> list[dict]:
    """Una fila por trabajador que aceptó compartir. Quien no aceptó no aparece, ni siquiera sin nombre.

    Quien llama debe comprobar antes `_lista_oculta`."""
    pares = _jornadas(db, org_id, desde, hasta)
    q = select(Trabajador).where(Trabajador.organizacion_id == org_id, Trabajador.comparte_con_organizacion.is_(True))
    trabajadores = list(db.scalars(q))
    ids_comparten = {w.id for w in trabajadores}
    alertas = _alertas_por_jornada(db, [j.id for j, t in pares if t.id in ids_comparten])
    filas = []
    for w in trabajadores:
        suyas = [(j, _summary(j)) for j, t in pares if t.id == w.id]
        r = classify_worker([s for _, s in suyas])
        umbrales = [a.umbral for j, _ in suyas for a in alertas.get(j.id, [])]
        filas.append(
            {
                "id": w.id,
                "nombre": w.nombre,
                "puesto": w.ocupacion,
                "turno": w.turno or SIN_TURNO,
                "riesgo": r.nivel,
                "n_jornadas": r.n_determined,
                "n_insuficientes": r.n_insufficient,
                "dosis_mediana": r.median_dose_pct,
                "dosis_baja": r.median_low_pct,
                "dosis_alta": r.median_high_pct,
                "jornadas_sobre_limite": r.shifts_over_limit,
                # Alertas que recibió en el celular en el período (una por umbral y jornada como máximo).
                "alertas_50": umbrales.count(50),
                "alertas_100": umbrales.count(100),
                "ultima_jornada": max((j.inicio for j, _ in suyas), default=None),
            }
        )
    orden = {n: i for i, n in enumerate(NIVELES)}
    filas.sort(key=lambda f: (orden[f["riesgo"]], -(f["dosis_mediana"] or 0), (f["nombre"] or "").lower()))
    return filas


@router.post("/admin/organizaciones", status_code=201)
def crear_organizacion(body: OrganizacionIn, db: Session = Depends(get_db), admin: UsuarioWeb = Depends(require_admin)):
    org = Organizacion(
        nombre=body.nombre, tipo=body.tipo, min_group_size=body.min_group_size,
        codigo_invitacion=secrets.token_urlsafe(9),
    )
    db.add(org)
    db.flush()
    db.add(Auditoria(usuario_id=admin.id, entidad="organizacion", entidad_id=org.id, accion="crear", detalle=body.model_dump()))
    db.commit()
    return {"id": org.id, "nombre": org.nombre, "codigo_invitacion": org.codigo_invitacion}


@router.get("/admin/organizaciones")
def listar_organizaciones(db: Session = Depends(get_db), _: UsuarioWeb = Depends(require_admin)):
    return [
        {
            "id": o.id, "nombre": o.nombre, "tipo": o.tipo, "codigo_invitacion": o.codigo_invitacion,
            "min_group_size": o.min_group_size, "es_demo": o.es_demo,
        }
        for o in db.scalars(select(Organizacion).order_by(Organizacion.nombre))
    ]


@router.get("/organizaciones/{org_id}/reporte")
def reporte(
    org_id: int,
    desde: date | None = None,
    hasta: date | None = None,
    user: UsuarioWeb = Depends(current_web_user),
    db: Session = Depends(get_db),
):
    org = _org(db, user, org_id)
    todas: list[ShiftSummary] = []
    por_puesto: dict[str, list[ShiftSummary]] = defaultdict(list)
    por_turno: dict[str, list[ShiftSummary]] = defaultdict(list)
    for j, w in _jornadas(db, org_id, desde, hasta):
        s = _summary(j)
        todas.append(s)
        por_puesto[w.ocupacion.strip().lower()].append(s)
        por_turno[(w.turno or SIN_TURNO)].append(s)

    k = org.min_group_size
    n_total = db.query(Trabajador).filter(Trabajador.organizacion_id == org_id).count()
    n_comparten = _n_comparten(db, org_id)

    def desglose(grupos, otros="otras ocupaciones"):
        pub = partition_for_publication(grupos, k, otros)
        return {name: _serialize(build_group_report(s, k)) for name, s in sorted(pub.items())}

    return {
        "organizacion": org.nombre,
        "codigo_invitacion": org.codigo_invitacion,
        "es_demo": org.es_demo,
        "criterio": "NTS-002/17",
        "aviso": AVISO,
        "aviso_demo": AVISO_DEMO if org.es_demo else None,
        "general": _serialize(build_group_report(todas, k)),
        "por_ocupacion": desglose(por_puesto),
        "por_turno": desglose(por_turno, "otros turnos"),
        "trabajadores_registrados": n_total,
        # Coherente con la lista: mientras esté oculta no se dice cuántas personas comparten.
        "trabajadores_que_comparten": None if n_comparten < k else n_comparten,
    }


@router.get("/organizaciones/{org_id}/trabajadores")
def lista_trabajadores(
    org_id: int,
    desde: date | None = None,
    hasta: date | None = None,
    user: UsuarioWeb = Depends(current_web_user),
    db: Session = Depends(get_db),
):
    """Riesgo por trabajador, solo de quienes aceptaron compartir sus datos con la organización."""
    org = _org(db, user, org_id)
    n_total = db.query(Trabajador).filter(Trabajador.organizacion_id == org_id).count()
    oculta = _lista_oculta(db, org)
    filas = [] if oculta else _filas_individuales(db, org_id, desde, hasta)
    return {
        "organizacion": org.nombre,
        "codigo_invitacion": org.codigo_invitacion,
        "es_demo": org.es_demo,
        "aviso": AVISO,
        "aviso_demo": AVISO_DEMO if org.es_demo else None,
        "lista_oculta": oculta,
        "motivo_lista_oculta": _motivo_oculta(org) if oculta else None,
        "min_group_size": org.min_group_size,
        "criterio_riesgo": (
            "Propuesta, a confirmar. Alto: incluso la cota baja de la jornada típica llega al 100 %. "
            "Medio: la jornada típica llega al 50 % o su cota alta llega al 100 %. Bajo: el resto. "
            "'Típica' = mediana de las jornadas con datos suficientes del período."
        ),
        # Si la lista está oculta no se dice cuántas personas comparten (sería otra pista); solo el total y el mínimo.
        "no_comparten": None if oculta else n_total - len(filas),
        "trabajadores": filas,
    }


@router.get("/organizaciones/{org_id}/trabajadores/{trabajador_id}")
def detalle_trabajador(
    org_id: int,
    trabajador_id: int,
    desde: date | None = None,
    hasta: date | None = None,
    user: UsuarioWeb = Depends(current_web_user),
    db: Session = Depends(get_db),
):
    org = _org(db, user, org_id)
    w = db.get(Trabajador, trabajador_id)
    # Mismo 404 si no existe, es de otra organización o no aceptó compartir: no se revela cuál de los tres es.
    # Tampoco se abre la ficha si la lista está oculta por no alcanzar el mínimo de personas que comparten.
    if w is None or w.organizacion_id != org_id or not w.comparte_con_organizacion or _lista_oculta(db, org):
        raise HTTPException(404, "Trabajador no disponible")
    suyas = [j for j, t in _jornadas(db, org_id, desde, hasta) if t.id == w.id]
    r = classify_worker([_summary(j) for j in suyas])
    alertas = _alertas_por_jornada(db, [j.id for j in suyas])
    umbrales = [a.umbral for j in suyas for a in alertas.get(j.id, [])]
    return {
        "organizacion": org.nombre,
        "es_demo": org.es_demo,
        "aviso": AVISO,
        "aviso_demo": AVISO_DEMO if org.es_demo else None,
        "trabajador": {"id": w.id, "nombre": w.nombre, "puesto": w.ocupacion, "turno": w.turno or SIN_TURNO},
        "riesgo": r.nivel,
        "dosis_mediana": r.median_dose_pct,
        "dosis_baja": r.median_low_pct,
        "dosis_alta": r.median_high_pct,
        "jornadas_sobre_limite": r.shifts_over_limit,
        "alertas_50": umbrales.count(50),
        "alertas_100": umbrales.count(100),
        "jornadas": [
            {
                "inicio": j.inicio, "fin": j.fin, "laeq_db": j.laeq_db, "dosis": j.dosis,
                "dosis_baja": j.dosis_low, "dosis_alta": j.dosis_high, "estado": j.estado,
                "cobertura": j.cobertura, "segundos_en_bolsillo": j.n_bolsillo, "sin_calibrar": j.sin_calibrar,
                "alertas": [{"umbral": a.umbral, "hora": a.hora} for a in alertas.get(j.id, [])],
            }
            for j in reversed(suyas)
        ],
    }


def _celda(valor) -> str:
    """Evita la inyección de fórmulas: Excel ejecuta una celda de texto que empiece con = + - @."""
    texto = "" if valor is None else str(valor)
    return "'" + texto if texto[:1] in ("=", "+", "-", "@", "\t", "\r") else texto


@router.get("/organizaciones/{org_id}/reporte.csv")
def reporte_csv(
    org_id: int,
    tipo: str = Query(default="trabajadores", pattern="^(trabajadores|grupos)$"),
    desde: date | None = None,
    hasta: date | None = None,
    user: UsuarioWeb = Depends(current_web_user),
    db: Session = Depends(get_db),
):
    """Reporte descargable. `trabajadores`: una fila por persona que compartió; `grupos`: estadísticas de grupo."""
    org = _org(db, user, org_id)
    buf = io.StringIO()
    w = csv.writer(buf)
    w.writerow([_celda(f"Organización: {org.nombre}")])
    w.writerow([f"Criterio: NTS-002/17 (85 dB(A) en 8 h, 3 dB)"])
    w.writerow([f"Período: {desde or 'inicio'} a {hasta or 'hoy'}"])
    w.writerow([AVISO])
    if org.es_demo:
        w.writerow([AVISO_DEMO])
    w.writerow([])

    if tipo == "trabajadores":
        w.writerow(["nombre", "puesto", "turno", "riesgo", "jornadas_con_datos", "jornadas_datos_insuficientes",
                    "dosis_mediana_pct", "dosis_cota_baja_pct", "dosis_cota_alta_pct", "jornadas_sobre_limite",
                    "alertas_del_50_por_ciento", "alertas_del_100_por_ciento",
                    "ultima_jornada"])
        oculta = _lista_oculta(db, org)
        if oculta:
            w.writerow([_motivo_oculta(org)])
        for f in ([] if oculta else _filas_individuales(db, org_id, desde, hasta)):
            w.writerow([_celda(f["nombre"]), _celda(f["puesto"]), f["turno"], f["riesgo"], f["n_jornadas"],
                        f["n_insuficientes"], _num(f["dosis_mediana"]), _num(f["dosis_baja"]), _num(f["dosis_alta"]),
                        f["jornadas_sobre_limite"], f["alertas_50"], f["alertas_100"], f["ultima_jornada"].date().isoformat() if f["ultima_jornada"] else ""])
    else:
        rep = reporte(org_id, desde, hasta, user, db)
        w.writerow(["ambito", "grupo", "publicado", "trabajadores", "jornadas_con_datos", "jornadas_datos_insuficientes",
                    "dosis_mediana_pct", "sobre_limite", "posible", "dentro_del_limite", "al_menos_50_pct"])
        for ambito, grupos in (("general", {"todos": rep["general"]}), ("puesto", rep["por_ocupacion"]), ("turno", rep["por_turno"])):
            for nombre, g in grupos.items():
                if g["publicado"]:
                    w.writerow([ambito, _celda(nombre), "si", g["n_workers"], g["n_shifts_determined"],
                                g["n_shifts_insufficient"], _num(g["median_dose_pct"]), g["shifts_over_limit"],
                                g["shifts_possibly_over"], g["shifts_under_limit"], g["shifts_over_half"]])
                else:
                    w.writerow([ambito, _celda(nombre), "no (grupo menor al mínimo)", "", "", "", "", "", "", "", ""])

    sufijo = "_DATOS-DE-PRUEBA" if org.es_demo else ""
    nombre_archivo = f"reporte_{tipo}_org{org.id}{sufijo}.csv"
    # utf-8-sig: Excel abre bien las tildes.
    return Response(
        content=buf.getvalue().encode("utf-8-sig"),
        media_type="text/csv; charset=utf-8",
        headers={"Content-Disposition": f'attachment; filename="{nombre_archivo}"'},
    )


def _num(v) -> str:
    return "" if v is None else f"{v:.1f}"
